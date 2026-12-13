package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.AppNotification
import com.example.data.model.CommunityPost
import com.example.data.model.PantryIngredient
import com.example.data.model.RecipeCollection
import com.example.data.model.ShoppingItem
import com.example.data.model.UserProfile
import com.example.data.model.UserRecipe
import com.example.util.OperationType
import com.example.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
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
                    )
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
            combine(postsFlow, likedIdsFlow, bookmarkedIdsFlow) { posts, likedIds, bookmarkedIds ->
                posts.map { post ->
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
            userDoc(uid).collection("notifications")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        AppNotification::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun ensureUserSeeded(): Result<Unit> {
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
                    bio = "Yêu nấu ăn gia đình và khám phá công thức chuẩn vị Việt cùng AI.",
                    avatarUrl = user.photoUrl?.toString().orEmpty(),
                    levelTitle = "BếpAI Master",
                    recipesCount = 1,
                    cooksnapsCount = 3,
                    savedCount = 2,
                    aiScansCount = 4
                )
                batch.set(profileRef, profile.toCreateMap(uid))

                CatalogData.starterPantry(uid).forEach { ing ->
                    batch.set(userDoc(uid).collection("pantry_items").document(), ing.toCreateMap(uid))
                }
                CatalogData.starterCollections(uid).forEach { col ->
                    batch.set(userDoc(uid).collection("collections").document(), col.toCreateMap(uid))
                }
                // The feed is shared now, so starter posts are only seeded once, by the first user,
                // instead of being copied for every new account.
                val feedIsEmpty = communityPosts().limit(1).get().await().isEmpty
                if (feedIsEmpty) {
                    CatalogData.starterCommunityPosts(uid).forEach { post ->
                        batch.set(communityPosts().document(), post.toCreateMap(uid))
                    }
                }
                CatalogData.starterNotifications(uid).forEach { notif ->
                    batch.set(userDoc(uid).collection("notifications").document(), notif.toCreateMap(uid))
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(displayName: String, bio: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            path = ref.path
            ref.update(
                mapOf(
                    "displayName" to displayName.trim().take(60).ifBlank { "Đầu Bếp BếpAI" },
                    "bio" to bio.trim().take(200),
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

    suspend fun addPantryIngredient(ingredient: PantryIngredient): Result<Unit> {
        var path = "users/pantry_items"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("pantry_items").document()
            path = ref.path
            ref.set(ingredient.toCreateMap(uid)).await()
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
            val batch = db.batch()
            items.forEach { item ->
                val ref = userDoc(uid).collection("pantry_items").document()
                batch.set(ref, item.toCreateMap(uid))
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
            ref.delete().await()
            Result.success(Unit)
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
                    mapOf(
                        "favorite" to makeFavorite,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val toSave = recipe.copy(favorite = makeFavorite, userId = uid)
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

    suspend fun deleteShoppingItem(itemId: String): Result<Unit> {
        var path = "users/shopping_items/$itemId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("shopping_items").document(itemId)
            path = ref.path
            ref.delete().await()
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

    suspend fun createCommunityPost(caption: String, hashtag: String, recipeTitle: String, imageKey: String): Result<Unit> {
        var path = COMMUNITY_POSTS
        return try {
            val uid = requireUserId()
            // Prefer the profile name (anonymous demo users have no Firebase displayName).
            val profileName = userDoc(uid).get().await().getString("displayName")
            val authorName = profileName?.takeIf { it.isNotBlank() }
                ?: auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
                ?: "Đầu Bếp BếpAI"
            val ref = communityPosts().document()
            path = ref.path
            val post = CommunityPost(
                userId = uid,
                authorName = authorName,
                authorBadge = "Cooksnap Mới",
                caption = caption,
                hashtag = hashtag.ifBlank { "#BuaCom20Phut" },
                recipeTitle = recipeTitle,
                imageKey = imageKey.ifBlank { "banh_xeo_rau_muong" },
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
