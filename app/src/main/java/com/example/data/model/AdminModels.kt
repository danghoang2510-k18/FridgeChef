package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

/** Một báo cáo trong community_reports, admin đọc để kiểm duyệt. */
data class AdminReport(
    @DocumentId val id: String = "",
    val userId: String = "",          // người báo cáo
    val postId: String = "",
    val postOwnerId: String = "",     // chủ bài bị báo cáo
    val reason: String = "",          // spam | inappropriate | misinformation | harassment | other
    val details: String = "",
    val status: String = "pending",   // pending | resolved | rejected
    val captionSnapshot: String = "",
    val imageSnapshot: String = "",
    val handledBy: String = "",
    val adminNote: String = "",
    val createdAt: Timestamp? = null,
    val handledAt: Timestamp? = null
)

/** Một tài khoản trong collection users, kèm cờ banned (bước 3). */
data class AdminUser(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val avatarUrl: String = "",
    val recipesCount: Int = 0,
    val cooksnapsCount: Int = 0,
    val banned: Boolean = false,
    val createdAt: Timestamp? = null
)

/** Một document trong collection admins. */
data class AdminMember(
    @DocumentId val id: String = "",
    val email: String = "",
    val displayName: String = "",
    val addedBy: String = "",
    val createdAt: Timestamp? = null
)

fun reportReasonLabel(reason: String): String = when (reason) {
    "spam" -> "Spam hoặc quảng cáo"
    "inappropriate" -> "Nội dung không phù hợp"
    "misinformation" -> "Thông tin sai lệch"
    "harassment" -> "Quấy rối hoặc xúc phạm"
    else -> "Lý do khác"
}

/** Mọi trạng thái chưa phải "resolved"/"rejected" đều coi là đang chờ (kể cả dữ liệu mẫu ghi khác chữ). */
fun AdminReport.isPending(): Boolean = status.trim().lowercase() !in setOf("resolved", "rejected")

/** Số nội dung mới của một ngày, dùng cho biểu đồ cột ở tab Tổng quan. */
data class AdminDayPoint(val label: String, val cooksnaps: Int, val recipes: Int)

/** Toàn bộ số liệu của tab Tổng quan, tính từ các luồng realtime trong AdminViewModel. */
data class AdminStats(
    val usersCount: Int,
    val bannedCount: Int,
    val publicRecipesCount: Int,
    val postsCount: Int,
    val postsCapped: Boolean,          // true khi đã chạm giới hạn 100 bài mà rules cho phép đọc một lần
    val pendingPostReports: Int,
    val pendingRecipeReports: Int,
    val last7Days: List<AdminDayPoint>,
    val categories: List<Pair<String, Int>>,
    val recentPending: List<AdminReport>
)
