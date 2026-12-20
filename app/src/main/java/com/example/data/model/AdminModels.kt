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
