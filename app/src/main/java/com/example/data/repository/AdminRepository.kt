package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.AdminMember
import com.example.data.model.AdminReport
import com.example.data.model.AdminUser
import com.example.data.model.CommunityPost
import com.example.data.model.ReportTarget
import com.example.data.model.UserRecipe
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Mọi thao tác của admin. Rules trên Firebase mới là nơi kiểm tra quyền thật:
 * nếu tài khoản không có document admins/{uid}, các hàm dưới đây sẽ bị từ chối.
 */
class AdminRepository(context: Context) {
    private val db = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
    private val auth = FirebaseAuth.getInstance()
    private fun myUid(): String = requireNotNull(auth.currentUser?.uid) { "Bạn chưa đăng nhập." }

    /** Realtime: cấp hoặc gỡ quyền là app biết ngay, không cần đăng nhập lại. */
    fun observeIsAdmin(uid: String): Flow<Boolean> =
        db.collection("admins").document(uid).snapshots()
            .map { it.exists() }
            .catch { e ->
                Log.w("AdminRepository", "Không kiểm tra được quyền admin", e)
                emit(false)
            }

    // ---- Đọc dữ liệu (realtime: web sửa gì, app thấy ngay) ----

    fun observeReports(): Flow<List<AdminReport>> =
        db.collection("community_reports")
            .orderBy("createdAt", Query.Direction.DESCENDING).limit(200)
            .snapshots().map { it.toObjects(AdminReport::class.java) }

    // Rules của community_posts chỉ cho list tối đa 100 bài một lần (POSTS_LIMIT)
    fun observePosts(): Flow<List<CommunityPost>> =
        db.collection("community_posts")
            .orderBy("createdAt", Query.Direction.DESCENDING).limit(POSTS_LIMIT.toLong())
            .snapshots().map { it.toObjects(CommunityPost::class.java) }

    /** Đọc một bài theo id, null nếu bài đã bị xóa. Dùng khi bài bị báo cáo cũ hơn [POSTS_LIMIT] bài mới nhất. */
    suspend fun findPost(postId: String): CommunityPost? =
        db.collection("community_posts").document(postId).get().await().toObject(CommunityPost::class.java)

    fun observeUsers(): Flow<List<AdminUser>> =
        db.collection("users").limit(500)
            .snapshots().map { snap -> snap.toObjects(AdminUser::class.java).sortedBy { it.displayName.lowercase() } }

    /** Công thức công khai, dùng cho tab Công thức và số liệu ở tab Tổng quan. */
    fun observePublicRecipes(): Flow<List<UserRecipe>> =
        db.collection("public_recipes").limit(500)
            .snapshots().map { it.toObjects(UserRecipe::class.java) }

    fun observeRecipeReports(): Flow<List<AdminReport>> =
        db.collection("recipe_reports")
            .orderBy("createdAt", Query.Direction.DESCENDING).limit(200)
            .snapshots().map { it.toObjects(AdminReport::class.java) }

    fun observeAdmins(): Flow<List<AdminMember>> =
        db.collection("admins").snapshots().map { it.toObjects(AdminMember::class.java) }

    /** Đếm bình luận thật, tối đa [COMMENT_COUNT_LIMIT] vì rules chỉ cho đọc 100 bình luận một lần. */
    suspend fun countComments(postId: String): Long =
        db.collection("community_posts").document(postId).collection("comments")
            .limit(COMMENT_COUNT_LIMIT).count().get(AggregateSource.SERVER).await().count

    // ---- Ghi dữ liệu ----

    suspend fun deletePost(postId: String) {
        db.collection("community_posts").document(postId).delete().await()
    }

    /** Gỡ khỏi danh mục công khai. Bản gốc trong sổ tay của tác giả vẫn còn. */
    suspend fun deletePublicRecipe(recipeId: String) {
        db.collection("public_recipes").document(recipeId).delete().await()
    }

    /** Đóng phiếu báo cáo. status: "resolved" (đã xử lý) hoặc "rejected" (bỏ qua). */
    suspend fun closeReport(target: ReportTarget, reportId: String, status: String) {
        val collection = if (target == ReportTarget.RECIPE) "recipe_reports" else "community_reports"
        db.collection(collection).document(reportId).update(
            mapOf(
                "status" to status,
                "handledBy" to myUid(),
                "handledAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun grantAdmin(uid: String, email: String, displayName: String) {
        db.collection("admins").document(uid).set(
            mapOf(
                "email" to email.trim(),
                "displayName" to displayName.trim().ifBlank { "Quản trị viên" },
                "createdAt" to FieldValue.serverTimestamp(),
                "addedBy" to myUid()
            )
        ).await()
    }

    suspend fun revokeAdmin(uid: String) {
        require(uid != myUid()) { "Không thể tự gỡ quyền của chính mình." }
        db.collection("admins").document(uid).delete().await()
    }

    /** Cần Rules ở bước 3.1 mới chạy được. */
    suspend fun setBanned(userId: String, banned: Boolean) {
        require(userId != myUid()) { "Không thể tự khóa tài khoản của mình." }
        db.collection("users").document(userId).update("banned", banned).await()
    }

    companion object {
        const val COMMENT_COUNT_LIMIT = 100L
        const val POSTS_LIMIT = 100
    }
}
