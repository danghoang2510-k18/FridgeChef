package com.example.data.repository

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.data.model.CommunityPost
import com.example.data.model.UserRecipe
import com.google.firebase.Timestamp
import com.google.firebase.firestore.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class PublicProfile(val userId: String = "", val displayName: String = "", val bio: String = "", val avatarUrl: String = "", val updatedAt: Timestamp? = null)
data class PublicProfileCounts(val cooksnaps: Long, val recipes: Long)
data class PublicRecipeCursor(val timestamp: Timestamp, val id: String)
data class PublicRecipePage(val recipes: List<UserRecipe>, val cursor: PublicRecipeCursor?, val hasMore: Boolean)

internal fun profileRecipeForViewer(shared: UserRecipe, own: List<UserRecipe>, viewerUid: String): UserRecipe? {
    if (shared.userId == viewerUid) {
        val original = own.firstOrNull { it.id == shared.originalRecipeId }
        if (original != null) return original.takeIf { it.visibility == "public" }
        return shared.copy(id = shared.originalRecipeId.ifBlank { shared.id }, originalRecipeId = "")
    }
    val saved = own.firstOrNull { it.id == shared.id }
    return shared.copy(favorite = saved?.favorite == true, collectionId = saved?.collectionId.orEmpty())
}

/** Explicit allow-list: account credentials, private counters and private content never enter this map. */
internal fun publicProfileProjection(uid: String, privateData: Map<String, Any?>): Map<String, Any> = mapOf(
    "userId" to uid,
    "displayName" to (privateData["displayName"] as? String).orEmpty(),
    "bio" to (privateData["bio"] as? String).orEmpty(),
    "avatarUrl" to (privateData["avatarUrl"] as? String).orEmpty(),
    "updatedAt" to FieldValue.serverTimestamp()
)

class PublicProfileRepository(context: Context) {
    private val db = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(uid: String, fallbackName: String): Flow<PublicProfile> = db.collection("public_profiles").document(uid).snapshots().mapLatest { snapshot ->
        snapshot.toObject(PublicProfile::class.java) ?: fallback(uid, fallbackName)
    }
    private suspend fun fallback(uid: String, name: String): PublicProfile {
        // Accounts which have not opened this app version yet still have author snapshots on public content.
        val post = db.collection("community_posts").whereEqualTo("userId", uid).orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(1).get(Source.SERVER).await().toObjects(CommunityPost::class.java).firstOrNull()
        if (post != null) return PublicProfile(uid, post.authorName, avatarUrl = post.authorAvatarUrl)
        val recipe = db.collection("public_recipes").whereEqualTo("userId", uid).limit(1).get(Source.SERVER).await().toObjects(UserRecipe::class.java).firstOrNull()
        return PublicProfile(uid, recipe?.authorName?.ifBlank { name } ?: name)
    }
    suspend fun counts(uid: String): PublicProfileCounts = coroutineScope {
        val posts = async { db.collection("community_posts").whereEqualTo("userId", uid).count().get(AggregateSource.SERVER).await().count }
        val recipes = async { db.collection("public_recipes").whereEqualTo("userId", uid).count().get(AggregateSource.SERVER).await().count }
        PublicProfileCounts(posts.await(), recipes.await())
    }
    suspend fun recipes(uid: String, cursor: PublicRecipeCursor?, size: Int = 20): PublicRecipePage {
        var query = db.collection("public_recipes").whereEqualTo("userId", uid)
            .orderBy("updatedAt", Query.Direction.DESCENDING).orderBy(FieldPath.documentId(), Query.Direction.DESCENDING)
        if (cursor != null) query = query.startAfter(cursor.timestamp, cursor.id)
        val snapshot = query.limit(size.toLong()).get(Source.SERVER).await()
        val values = snapshot.toObjects(UserRecipe::class.java)
        val last = values.lastOrNull()
        return PublicRecipePage(values, last?.updatedAt?.let { PublicRecipeCursor(it, last.id) } ?: cursor, snapshot.size() == size)
    }
}
