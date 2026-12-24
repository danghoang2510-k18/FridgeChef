package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.AppNotification
import com.example.data.model.CommunityPost
import com.example.data.model.PantryIngredient
import com.example.data.model.RecipeCollection
import com.example.data.ai.usedUpIngredients
import com.example.data.model.ShoppingItem
import com.example.data.model.UserProfile
import com.example.data.model.UserRecipe
import com.example.data.model.*
import com.example.data.model.ingredientLabelKey
import com.example.util.OperationType
import com.example.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class BepRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Vui lòng đăng nhập Google trước khi truy cập dữ liệu bếp.")
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    /** Shared feed: every signed-in user reads the same root collection. */
    private fun communityPosts() = db.collection(COMMUNITY_POSTS)

    fun observePublicRecipes(): Flow<List<UserRecipe>> = db.collection("public_recipes")
        .orderBy("updatedAt", Query.Direction.DESCENDING).snapshots().map { it.toObjects(UserRecipe::class.java) }

    /** Công thức mẫu từ Firestore; collection trống thì dùng danh sách cũ trong CatalogData. */
    fun observeCatalogRecipes(): Flow<List<UserRecipe>> =
        db.collection("catalog_recipes").snapshots().map { snap ->
            val remote = snap.toObjects(UserRecipe::class.java).map { it.copy(source = "catalog") }
            remote.ifEmpty { CatalogData.catalogRecipes }
        }

    /** Admin bấm 1 lần để chép 6 món mẫu lên Firestore. */
    suspend fun seedCatalogRecipes(): Result<Unit> = try {
        val uid = requireUserId()
        val batch = db.batch()
        CatalogData.catalogRecipes.forEach { recipe ->
            batch.set(db.collection("catalog_recipes").document(recipe.id), recipe.toCreateMap(uid))
        }
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }

    private fun publicRecipeRef(uid: String, recipeId: String) = db.collection("public_recipes").document("${uid}_$recipeId")

    private fun publicRecipeMap(recipe: UserRecipe, uid: String, recipeId: String): Map<String, Any> =
        recipe.copy(visibility = "public", favorite = false, collectionId = "", originalRecipeId = "").toCreateMap(uid) + ("originalRecipeId" to recipeId)

    fun observeRecipeRating(target: RecipeRatingTarget): Flow<RecipeRatingSummary> {
        val uid = requireUserId()
        val stats = db.collection("recipe_ratings").document(target.key)
        return combine(stats.snapshots(), stats.collection("ratings").document(uid).snapshots()) { total, mine ->
            RecipeRatingSummary(total.getLong("sum") ?: 0L, total.getLong("count") ?: 0L, mine.getLong("stars")?.toInt() ?: 0)
        }
    }

    suspend fun rateRecipe(target: RecipeRatingTarget, stars: Int): Result<Unit> = try {
        require(stars in 1..5)
        val uid = requireUserId()
        val stats = db.collection("recipe_ratings").document(target.key)
        val mine = stats.collection("ratings").document(uid)
        db.runTransaction { tx ->
            val vote = tx.get(mine)
            val delta = nextRecipeRating(RecipeRatingSummary(myStars = vote.getLong("stars")?.toInt() ?: 0), stars)
            tx.set(stats, mapOf("ownerId" to target.ownerId, "recipeId" to target.recipeId, "catalog" to target.catalog,
                "sum" to FieldValue.increment(delta.sum), "count" to FieldValue.increment(delta.count), "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge())
            tx.set(mine, mapOf("stars" to stars, "updatedAt" to FieldValue.serverTimestamp()))
            Unit
        }.await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e
    } catch (e: Exception) { Result.failure(e) }

    suspend fun updateUserRecipe(recipe: UserRecipe): Result<Unit> = try {
        val uid = requireUserId()
        val id = recipe.managedRecipeId()
        val ref = userDoc(uid).collection("recipes").document(id)
        val old = requireNotNull(ref.get().await().toObject(UserRecipe::class.java))
        val publicationExists = publicRecipeRef(uid, id).get().await().exists()
        require(old.canManageRecipe(uid)) { "Bạn chỉ được sửa công thức gốc của mình." }
        val clean = recipe.copy(id = id, userId = uid, originalRecipeId = "", source = "user", authorName = old.authorName, favorite = old.favorite, collectionId = old.collectionId)
        val cover = clean.imageKey.takeIf { it.startsWith(PhotoRepository.PHOTO_PREFIX) }?.let {
            db.collection("shared_photos").document(it.removePrefix(PhotoRepository.PHOTO_PREFIX)).get().await()
        }
        val values = clean.toCreateMap(uid).toMutableMap().apply { remove("createdAt"); remove("userId"); remove("source"); remove("authorName") }
        db.batch().apply {
            update(ref, values)
            if (clean.visibility == "public") set(publicRecipeRef(uid, id), publicRecipeMap(clean, uid, id))
            else if (publicationExists) delete(publicRecipeRef(uid, id))
            if (cover?.getString("userId") == uid) update(cover.reference, "public", clean.visibility == "public")
        }.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e
    } catch (e: Exception) { Result.failure(e) }

    suspend fun deleteUserRecipe(recipe: UserRecipe): Result<Unit> = try {
        val uid = requireUserId()
        val ref = userDoc(uid).collection("recipes").document(recipe.managedRecipeId())
        val profile = userDoc(uid)
        db.runTransaction { tx ->
            val current = tx.get(ref).toObject(UserRecipe::class.java)
            val ownerProfile = tx.get(profile)
            val publication = tx.get(publicRecipeRef(uid, ref.id))
            if (current != null) {
                require(current.canManageRecipe(uid)) { "Bạn chỉ được xóa công thức gốc của mình." }
                tx.delete(ref)
                if (publication.exists()) tx.delete(publicRecipeRef(uid, ref.id))
                if (ownerProfile.exists()) tx.update(profile, mapOf("recipesCount" to ((ownerProfile.getLong("recipesCount") ?: 0) - 1).coerceAtLeast(0), "updatedAt" to FieldValue.serverTimestamp()))
            }
            Unit
        }.await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e
    } catch (e: Exception) { Result.failure(e) }

    suspend fun changeRecipeVisibility(recipeId: String, makePublic: Boolean): Result<Unit> = try {
        val uid = requireUserId()
        val privateRef = userDoc(uid).collection("recipes").document(recipeId)
        val snapshot = privateRef.get().await()
        val publicationExists = publicRecipeRef(uid, recipeId).get().await().exists()
        val recipe = requireNotNull(snapshot.toObject(UserRecipe::class.java)) { "Không tìm thấy công thức." }
        val photo = recipe.imageKey.takeIf { it.startsWith(PhotoRepository.PHOTO_PREFIX) }?.let {
            db.collection("shared_photos").document(it.removePrefix(PhotoRepository.PHOTO_PREFIX)).get().await()
        }
        val batch = db.batch()
        batch.update(privateRef, mapOf("visibility" to if (makePublic) "public" else "private", "updatedAt" to FieldValue.serverTimestamp()))
        if (makePublic) batch.set(publicRecipeRef(uid, recipeId), publicRecipeMap(recipe, uid, recipeId))
        else if (publicationExists) batch.delete(publicRecipeRef(uid, recipeId))
        if (photo?.getString("userId") == uid) batch.update(photo.reference, "public", makePublic)
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e
    } catch (e: Exception) { Result.failure(e) }

    /**
     * Admin chỉ xóa được bản công khai, nên bản gốc của chủ công thức vẫn ghi "public" và rules sẽ từ chối
     * mọi thay đổi trên nó. Chuyển các bản gốc đó về riêng tư. Trả về số công thức đã chuyển.
     */
    suspend fun makeOrphanedRecipesPrivate(): Int {
        val uid = requireUserId()
        // Đọc thẳng từ máy chủ: cache thiếu dữ liệu khi mất mạng sẽ làm chuyển nhầm. Đọc bản gốc trước bản công khai.
        val own = userDoc(uid).collection("recipes").whereEqualTo("visibility", "public")
            .get(Source.SERVER).await().toObjects(UserRecipe::class.java)
        if (own.isEmpty()) return 0
        val publishedIds = db.collection("public_recipes").whereEqualTo("userId", uid)
            .get(Source.SERVER).await().documents.map { it.id }.toSet()
        return orphanedPublicRecipeIds(own, publishedIds, uid).count { changeRecipeVisibility(it, makePublic = false).isSuccess }
    }

    /** Đếm bài thật, không dùng users/{uid}.cooksnapsCount vì số đó sai khi admin xóa bài. */
    fun observeMyCooksnapsCount(): Flow<Int> = flow {
        emitAll(communityPosts().whereEqualTo("userId", requireUserId()).snapshots().map { it.size() })
    }

    suspend fun migrateLegacyCooksnapLinks() {
        val uid = requireUserId()
        var last: DocumentSnapshot? = null
        do {
            var query = communityPosts().whereEqualTo("userId", uid).limit(100)
            last?.let { query = query.startAfter(it) }
            val page = query.get().await()
            val batch = db.batch()
            for (post in page.documents) {
                if (!post.contains("linkedRecipe")) continue
                val id = post.getString("recipeId").orEmpty()
                val recipe = if (id.isNotBlank()) userDoc(uid).collection("recipes").document(id).get().await() else null
                val linkedId = if (recipe?.getString("visibility") == "public") "${uid}_$id" else ""
                batch.update(post.reference, mapOf("linkedRecipe" to FieldValue.delete(), "recipeId" to linkedId, "updatedAt" to FieldValue.serverTimestamp()))
            }
            batch.commit().await()
            last = page.documents.lastOrNull()
        } while (page.size() == 100)
    }

    /** Public recipe snapshots only; never reads another user's private recipe collection. */
    internal suspend fun loadRecommendationRecipes(): List<com.example.data.ai.RecipeCandidate> {
        val uid = requireUserId()
        val own = userDoc(uid).collection("recipes").get().await().toObjects(UserRecipe::class.java)
        val public = db.collection("public_recipes").get().await().toObjects(UserRecipe::class.java)
        return own.map { com.example.data.ai.RecipeCandidate(it, "Kho công thức của bạn") } +
            public.filterNot { it.userId == uid && own.any { r -> r.id == it.originalRecipeId } }
                .map { com.example.data.ai.RecipeCandidate(it, "Cộng đồng · ${it.authorName}") }
    }

    /** Per-user like / bookmark state, kept outside the shared post document. */
    private fun postLikes(uid: String) = userDoc(uid).collection("post_likes")
    private fun postBookmarks(uid: String) = userDoc(uid).collection("post_bookmarks")

    fun observeProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observePantry(): Flow<List<PantryIngredient>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/pantry_items"
        emitAll(
            userDoc(uid).collection("pantry_items")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        PantryIngredient::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).distinctBy { ingredientLabelKey(it.name) }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeUserRecipes(): Flow<List<UserRecipe>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/recipes"
        emitAll(
            userDoc(uid).collection("recipes")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        UserRecipe::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeCollections(): Flow<List<RecipeCollection>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/collections"
        emitAll(
            userDoc(uid).collection("collections")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        RecipeCollection::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeShoppingList(): Flow<List<ShoppingItem>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/shopping_items"
        emitAll(
            userDoc(uid).collection("shopping_items")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        ShoppingItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeBlockedUserIds(): Flow<Set<String>> = flow {
        val uid = requireUserId()
        emitAll(userDoc(uid).collection("blocked_users").snapshots().map { it.documents.map { doc -> doc.id }.toSet() })
    }

    fun observeCommunityPosts(): Flow<List<CommunityPost>> = flow {
        val uid = requireUserId()
        val path = COMMUNITY_POSTS
        val postsFlow = communityPosts()
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(COMMUNITY_FEED_LIMIT)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    CommunityPost::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
        val likedIdsFlow = postLikes(uid).snapshots().map { snap -> snap.documents.map { it.id }.toSet() }
        val bookmarkedIdsFlow = postBookmarks(uid).snapshots().map { snap -> snap.documents.map { it.id }.toSet() }
        emitAll(
            combine(postsFlow, likedIdsFlow, bookmarkedIdsFlow, observeBlockedUserIds()) { posts, likedIds, bookmarkedIds, blockedIds ->
                posts.filterNot { it.userId in blockedIds }.map { post ->
                    post.copy(liked = post.id in likedIds, bookmarked = post.id in bookmarkedIds)
                }
            }.catch { error ->
                unwrapAndLog(error, OperationType.LIST, path, uid)
                throw error
            }
        )
    }

    fun observeNotifications(): Flow<List<AppNotification>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/notifications"
        emitAll(
            combine(userDoc(uid).collection("notifications")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        AppNotification::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                , observeBlockedUserIds()) { notifications, blocked ->
                    notifications.filter { it.category != "challenge" && it.actorId !in blocked }
                }.catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(): Result<Unit> {
        var path = "users"
        return try {
            val user = auth.currentUser ?: return Result.failure(IllegalStateException("Chưa đăng nhập"))
            val uid = user.uid
            val profileRef = userDoc(uid)
            path = profileRef.path
            val snap = profileRef.get().await()
            if (!snap.exists()) {
                val batch = db.batch()
                val profile = UserProfile(
                    userId = uid,
                    displayName = when {
                        user.isAnonymous -> "Admin"
                        else -> user.displayName?.takeIf { it.isNotBlank() } ?: "Đầu Bếp BếpAI"
                    },
                    bio = "",
                    avatarUrl = user.photoUrl?.toString().orEmpty(),
                    levelTitle = "Thành viên",
                    recipesCount = 0,
                    cooksnapsCount = 0,
                    savedCount = 0,
                    aiScansCount = 0
                )
                val privateData = profile.toCreateMap(uid)
                batch.set(profileRef, privateData)
                batch.set(db.collection("public_profiles").document(uid), publicProfileProjection(uid, privateData))
                batch.commit().await()
            } else {
                val data = requireNotNull(snap.data)
                val projection = publicProfileProjection(uid, data)
                val publicRef = db.collection("public_profiles").document(uid)
                val oldPublic = publicRef.get().await()
                if (!oldPublic.exists() || listOf("userId", "displayName", "bio", "avatarUrl").any { oldPublic.get(it) != projection[it] }) {
                    publicRef.set(projection).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(displayName: String, bio: String, avatarUrl: String? = null): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            path = ref.path
            val current = requireNotNull(ref.get().await().data) { "Hồ sơ chưa sẵn sàng. Vui lòng thử lại." }
            val changes = mapOf("displayName" to displayName.trim().take(60).ifBlank { "Đầu Bếp BếpAI" },
                "bio" to bio.trim().take(200), "updatedAt" to FieldValue.serverTimestamp()) +
                (if (avatarUrl != null) mapOf("avatarUrl" to avatarUrl) else emptyMap())
            db.batch().apply {
                update(ref, changes)
                set(db.collection("public_profiles").document(uid), publicProfileProjection(uid, current + changes))
            }.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addPantryIngredient(ingredient: PantryIngredient): Result<Unit> {
        var path = "users/pantry_items"
        return try {
            val uid = requireUserId()
            val pantry = userDoc(uid).collection("pantry_items")
            val existing = pantry.orderBy("createdAt", Query.Direction.DESCENDING).get().await().documents
                .firstOrNull { ingredientLabelKey(it.getString("name").orEmpty()) == ingredientLabelKey(ingredient.name) }
            val ref = existing?.reference ?: pantry.document()
            path = ref.path
            if (existing == null) ref.set(ingredient.toCreateMap(uid)).await()
            else ref.update(mapOf("selected" to true, "updatedAt" to FieldValue.serverTimestamp())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addScannedIngredients(items: List<PantryIngredient>): Result<Unit> {
        var path = "users/pantry_items"
        return try {
            val uid = requireUserId()
            path = "users/$uid/pantry_items"
            val uniqueItems = items.distinctBy { ingredientLabelKey(it.name) }
            if (uniqueItems.isEmpty()) return Result.success(Unit)
            val pantry = userDoc(uid).collection("pantry_items")
            // Match the display ordering so a rescan updates the visible record, including
            // accounts that already have duplicate documents from older app versions.
            val existingByName = pantry.orderBy("createdAt", Query.Direction.DESCENDING)
                .get().await().documents
                .groupBy { ingredientLabelKey(it.getString("name").orEmpty()) }
            val batch = db.batch()
            uniqueItems.forEach { item ->
                val existing = existingByName[ingredientLabelKey(item.name)]?.firstOrNull()
                if (existing != null) {
                    // Box counts are not reliable quantities; keep the user's saved amount.
                    batch.update(existing.reference, mapOf(
                        "selected" to true,
                        "freshness" to item.freshness,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ))
                } else {
                    batch.set(pantry.document(), item.toCreateMap(uid))
                }
            }
            batch.update(
                userDoc(uid),
                mapOf(
                    "aiScansCount" to FieldValue.increment(1),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun togglePantrySelection(itemId: String, selected: Boolean): Result<Unit> {
        var path = "users/pantry_items/$itemId"
        return try {
            val uid = requireUserId()
            require(itemId.isNotBlank())
            val ref = userDoc(uid).collection("pantry_items").document(itemId)
            path = ref.path
            ref.update(
                mapOf(
                    "selected" to selected,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePantryIngredient(itemId: String): Result<Unit> {
        var path = "users/pantry_items/$itemId"
        return try {
            val uid = requireUserId()
            require(itemId.isNotBlank())
            val ref = userDoc(uid).collection("pantry_items").document(itemId)
            path = ref.path
            val name = ref.get().await().getString("name")
            val matches = if (name.isNullOrBlank()) listOf(ref) else
                userDoc(uid).collection("pantry_items").get().await().documents
                    .filter { ingredientLabelKey(it.getString("name").orEmpty()) == ingredientLabelKey(name) }
                    .map { it.reference }
            // Remove legacy duplicates too, otherwise another hidden copy reappears in the UI.
            matches.chunked(450).forEach { refs ->
                val batch = db.batch()
                refs.forEach { batch.delete(it) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /** Deletes only the fridge ingredients the cooked dish used and returns their names. */
    suspend fun removeUsedIngredients(recipe: UserRecipe): Result<List<String>> {
        var path = "users/pantry_items"
        return try {
            val uid = requireUserId()
            path = "users/$uid/pantry_items"
            val pantry = userDoc(uid).collection("pantry_items")
            val used = usedUpIngredients(recipe, pantry.get().await().toObjects(PantryIngredient::class.java))
            used.chunked(450).forEach { items ->
                val batch = db.batch()
                items.forEach { batch.delete(pantry.document(it.id)) }
                batch.commit().await()
            }
            Result.success(used.map { it.name })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveOrToggleFavoriteRecipe(recipe: UserRecipe, makeFavorite: Boolean): Result<Unit> {
        var path = "users/recipes"
        return try {
            val uid = requireUserId()
            val safeDocId = recipe.id.takeIf {
                it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) && it.length <= 128
            } ?: userDoc(uid).collection("recipes").document().id
            val ref = userDoc(uid).collection("recipes").document(safeDocId)
            path = ref.path
            val existing = ref.get().await()
            if (existing.exists()) {
                ref.update(
                    buildMap {
                        put("favorite", makeFavorite)
                        if (!makeFavorite) put("collectionId", "")
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                ).await()
            } else {
                val toSave = recipe.copy(favorite = makeFavorite, userId = uid, visibility = "private")
                ref.set(toSave.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun publishUserRecipe(recipe: UserRecipe): Result<String> {
        var path = "users/recipes"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("recipes").document()
            path = ref.path
            val batch = db.batch()
            val clean = recipe.copy(source = "user", favorite = true, userId = uid)
            batch.set(ref, clean.toCreateMap(uid))
            if (clean.visibility == "public") batch.set(publicRecipeRef(uid, ref.id), publicRecipeMap(clean, uid, ref.id))
            batch.update(
                userDoc(uid),
                mapOf(
                    "recipesCount" to FieldValue.increment(1),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun setRecipeCollection(recipeId: String, collectionId: String): Result<Unit> = try {
        val uid = requireUserId()
        if (collectionId.isNotEmpty()) require(userDoc(uid).collection("collections").document(collectionId).get().await().exists())
        // Keep updatedAt: recipes are sorted by it, so touching it makes the picker list jump on every tick.
        userDoc(uid).collection("recipes").document(recipeId).update("collectionId", collectionId).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e
    } catch (e: Exception) { Result.failure(e) }

    suspend fun updatePantryDetails(itemId: String, quantity: String, category: String, freshness: String): Result<Unit> = try {
        val uid = requireUserId()
        userDoc(uid).collection("pantry_items").document(itemId).update(mapOf(
            "quantity" to quantity.trim().take(40).ifBlank { "Chưa nhập" },
            "category" to category.trim().take(40).ifBlank { "Khác" },
            "freshness" to freshness.trim().take(40).ifBlank { "Chưa đánh giá" },
            "updatedAt" to FieldValue.serverTimestamp()
        )).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e
    } catch (e: Exception) { Result.failure(e) }

    suspend fun deleteCollection(collectionId: String): Result<Unit> = try {
        val uid = requireUserId()
        val recipes = userDoc(uid).collection("recipes").whereEqualTo("collectionId", collectionId).get().await()
        // Keep the recipes and their favorite status; unlink members before deleting the group.
        // Chunking also supports legacy groups larger than a single write batch.
        recipes.documents.chunked(450).forEach { chunk ->
            db.batch().apply {
                chunk.forEach { recipe -> update(recipe.reference, mapOf(
                    "collectionId" to "", "updatedAt" to FieldValue.serverTimestamp()
                )) }
            }.commit().await()
        }
        userDoc(uid).collection("collections").document(collectionId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e
    } catch (e: Exception) { Result.failure(e) }

    suspend fun createCollection(title: String, subtitle: String): Result<Unit> {
        var path = "users/collections"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("collections").document()
            path = ref.path
            val col = RecipeCollection(
                userId = uid,
                title = title,
                subtitle = subtitle,
                coverKey = "mam_com_ca_kho",
                recipeCount = 0
            )
            ref.set(col.toCreateMap(uid)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addShoppingItems(items: List<ShoppingItem>): Result<Unit> {
        var path = "users/shopping_items"
        return try {
            val uid = requireUserId()
            path = "users/$uid/shopping_items"
            val batch = db.batch()
            items.forEach { item ->
                val ref = userDoc(uid).collection("shopping_items").document()
                batch.set(ref, item.toCreateMap(uid))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleShoppingChecked(itemId: String, checked: Boolean): Result<Unit> {
        var path = "users/shopping_items/$itemId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("shopping_items").document(itemId)
            path = ref.path
            ref.update(
                mapOf(
                    "checked" to checked,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /** Adds bought items to the fridge and removes them from the shopping list in one atomic write. */
    suspend fun moveShoppingToPantry(bought: List<ShoppingItem>): Result<Unit> {
        var path = "users/pantry_items"
        return try {
            val uid = requireUserId()
            val pantry = userDoc(uid).collection("pantry_items")
            path = pantry.path
            val existingByName = pantry.orderBy("createdAt", Query.Direction.DESCENDING).get().await().documents
                .groupBy { ingredientLabelKey(it.getString("name").orEmpty()) }
            val batch = db.batch()
            purchasedIngredients(bought).forEach { item ->
                val existing = existingByName[ingredientLabelKey(item.name)]?.firstOrNull()
                if (existing == null) batch.set(pantry.document(), item.toCreateMap(uid))
                else batch.update(existing.reference, mapOf("selected" to true, "updatedAt" to FieldValue.serverTimestamp()) +
                    // Never overwrite an amount the user typed.
                    if (existing.getString("quantity") == "Chưa nhập") mapOf("quantity" to item.quantity.take(40)) else emptyMap())
            }
            bought.forEach { batch.delete(userDoc(uid).collection("shopping_items").document(it.id)) }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteShoppingItems(itemIds: List<String>): Result<Unit> {
        var path = "users/shopping_items"
        return try {
            val uid = requireUserId()
            val items = userDoc(uid).collection("shopping_items")
            path = items.path
            itemIds.chunked(450).forEach { ids ->
                val batch = db.batch()
                ids.forEach { batch.delete(items.document(it)) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun togglePostLike(post: CommunityPost): Result<Unit> {
        var path = "$COMMUNITY_POSTS/${post.id}"
        return try {
            val uid = requireUserId()
            val postRef = communityPosts().document(post.id)
            val likeRef = postLikes(uid).document(post.id)
            path = postRef.path
            // The like marker and the counter change in one batch; firestore.rules checks both
            // so a user can only add or remove exactly one like.
            val actorName = userDoc(uid).get().await().getString("displayName").orEmpty().ifBlank { "Thành viên" }
            val batch = db.batch()
            if (post.liked) {
                batch.delete(likeRef)
            } else {
                batch.set(
                    likeRef,
                    mapOf("postId" to post.id, "createdAt" to FieldValue.serverTimestamp())
                )
            }
            batch.update(
                postRef,
                mapOf(
                    "likesCount" to FieldValue.increment(if (post.liked) -1L else 1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (!post.liked && post.userId != uid) {
                batch.set(userDoc(post.userId).collection("notifications").document("like_${post.id}_$uid"),
                    interactionNotification(post.userId, uid, actorName, post.id, "like"))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun togglePostBookmark(post: CommunityPost): Result<Unit> {
        var path = "users/post_bookmarks/${post.id}"
        return try {
            val uid = requireUserId()
            val ref = postBookmarks(uid).document(post.id)
            path = ref.path
            if (post.bookmarked) {
                ref.delete().await()
            } else {
                ref.set(
                    mapOf("postId" to post.id, "createdAt" to FieldValue.serverTimestamp())
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createCommunityPost(caption: String, hashtag: String, recipeTitle: String, imageKey: String, recipe: UserRecipe? = null, linkedRecipeId: String = ""): Result<Unit> {
        var path = COMMUNITY_POSTS
        return try {
            val uid = requireUserId()
            // Prefer the profile name (anonymous demo users have no Firebase displayName).
            val authorProfile = userDoc(uid).get().await()
            val profileName = authorProfile.getString("displayName")
            val authorName = profileName?.takeIf { it.isNotBlank() }
                ?: auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
                ?: "Đầu Bếp BếpAI"
            val ref = communityPosts().document()
            path = ref.path
            val post = CommunityPost(
                userId = uid,
                authorName = authorName,
                authorAvatarUrl = authorProfile.getString("avatarUrl").orEmpty(),
                caption = caption,
                hashtag = hashtag,
                recipeTitle = recipeTitle,
                recipeId = linkedRecipeId.ifBlank { recipe?.let { if (it.source == "catalog") it.id else if (it.originalRecipeId.isNotBlank()) it.id else "${it.userId}_${it.id}" }.orEmpty() },
                imageKey = imageKey,
                likesCount = 0,
                commentsCount = 0
            )
            val batch = db.batch()
            batch.set(ref, post.toCreateMap(uid))
            batch.update(
                userDoc(uid),
                mapOf(
                    "cooksnapsCount" to FieldValue.increment(1),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCommunityPost(postId: String, caption: String, title: String, imageKey: String, recipeId: String): Result<Unit> = try {
        val uid = requireUserId()
        require(caption.isNotBlank() && title.isNotBlank() && imageKey.isNotBlank())
        val ref = communityPosts().document(postId)
        db.runTransaction { tx ->
            val old = tx.get(ref)
            require(old.getString("userId") == uid) { "Bạn chỉ được sửa bài đăng của mình." }
            tx.update(ref, mapOf("caption" to caption.trim().take(600), "recipeTitle" to title.trim().take(120),
                "imageKey" to imageKey, "recipeId" to recipeId, "linkedRecipe" to FieldValue.delete(), "updatedAt" to FieldValue.serverTimestamp()))
        }.await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e
    } catch (e: Exception) { Result.failure(e) }

    suspend fun deleteCommunityPost(postId: String): Result<Unit> {
        val path = "$COMMUNITY_POSTS/$postId"
        return try {
            val uid = requireUserId()
            val postRef = communityPosts().document(postId)
            val profileRef = userDoc(uid)
            db.runTransaction { transaction ->
                val post = transaction.get(postRef)
                if (post.exists()) {
                    require(post.getString("userId") == uid) { "Bạn chỉ có thể xóa bài đăng của mình." }
                    val profile = transaction.get(profileRef)
                    transaction.delete(postRef)
                    if (profile.exists()) transaction.update(profileRef, mapOf(
                        "cooksnapsCount" to ((profile.getLong("cooksnapsCount") ?: 0L) - 1L).coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ))
                }
                // Photos may also be referenced by saved content; deleting a post does not delete shared media.
                Unit
            }.await()
            // Like rules inspect the existing post. Remove markers only after post deletion commits.
            try {
                db.batch().apply {
                    delete(postLikes(uid).document(postId))
                    delete(postBookmarks(uid).document(postId))
                }.commit().await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.DELETE, "users/$uid/post_markers/$postId")
                // The post is already deleted; stale private markers are ignored by the feed.
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        var path = "users/notifications/$notificationId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("notifications").document(notificationId)
            path = ref.path
            ref.update(
                mapOf(
                    "unread" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsRead(unreadIds: List<String>): Result<Unit> {
        var path = "users/notifications"
        return try {
            val uid = requireUserId()
            if (unreadIds.isEmpty()) return Result.success(Unit)
            path = "users/$uid/notifications"
            val batch = db.batch()
            unreadIds.forEach { id ->
                val ref = userDoc(uid).collection("notifications").document(id)
                batch.update(
                    ref,
                    mapOf(
                        "unread" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun unwrapAndLog(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) {
            throw error
        }
        val toLog = firestoreError ?: (error as? Exception)
        if (toLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(toLog, op, path)
        }
    }

    private companion object {
        const val COMMUNITY_POSTS = "community_posts"
        const val COMMUNITY_FEED_LIMIT = 50L
    }
}
