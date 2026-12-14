package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.*
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.tasks.await

data class PostComment(
    @DocumentId val id: String = "", val userId: String = "", val authorName: String = "",
    val text: String = "", val createdAt: com.google.firebase.Timestamp? = null
)

class CommunityRepository(context: Context) {
    private val db = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
    private val uid get() = requireNotNull(Firebase.auth.currentUser?.uid)
    fun observePost(postId: String): Flow<CommunityPost?> = db.collection("community_posts").document(postId).snapshots().map { it.toObject(CommunityPost::class.java) }
    fun observeComments(postId: String): Flow<List<PostComment>> = db.collection("community_posts").document(postId).collection("comments")
        .orderBy("createdAt", Query.Direction.DESCENDING).limit(100).snapshots().map { it.toObjects(PostComment::class.java) }

    suspend fun comment(postId: String, text: String) {
        val content = text.trim()
        require(content.isNotBlank() && content.length <= 600)
        val actor = uid
        val profile = db.collection("users").document(actor).get().await()
        val authorName = profile.getString("displayName").orEmpty().ifBlank { "Thành viên" }
        val post = db.collection("community_posts").document(postId)
        val ref = post.collection("comments").document()
        db.runTransaction { tx ->
            val owner = requireNotNull(tx.get(post).getString("userId")) { "Bài đăng đã bị xóa." }
            tx.set(ref, mapOf("userId" to actor, "authorName" to authorName, "text" to content, "createdAt" to FieldValue.serverTimestamp()))
            if (owner != actor) tx.set(db.collection("users").document(owner).collection("notifications").document("comment_${ref.id}"),
                interactionNotification(owner, actor, authorName, postId, "comment", ref.id))
        }.await()
    }
    suspend fun deleteComment(postId: String, commentId: String) {
        db.collection("community_posts").document(postId).collection("comments").document(commentId).delete().await()
    }
}

internal fun interactionNotification(owner: String, actor: String, name: String, postId: String, type: String, commentId: String = ""): Map<String, Any> = mapOf(
    "userId" to owner, "actorId" to actor, "eventType" to type, "postId" to postId, "commentId" to commentId,
    "title" to if (type == "like") "Cooksnap có lượt thích mới" else "Cooksnap có bình luận mới",
    "body" to "$name ${if (type == "like") "đã thích" else "đã bình luận về"} Cooksnap của bạn.",
    "category" to "community", "targetType" to "post", "targetId" to postId, "actionLabel" to "Xem bài đăng",
    "unread" to true, "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp()
)
