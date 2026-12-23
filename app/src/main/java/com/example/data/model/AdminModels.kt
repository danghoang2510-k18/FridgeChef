package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

/**
 * Một báo cáo admin đọc để kiểm duyệt. Dùng chung cho community_reports (điền nhóm post...)
 * và recipe_reports (điền nhóm recipe...), nhóm còn lại để trống.
 */
data class AdminReport(
    @DocumentId val id: String = "",
    val userId: String = "",          // người báo cáo
    val postId: String = "",
    val postOwnerId: String = "",     // chủ bài bị báo cáo
    val reason: String = "",          // spam | inappropriate | misinformation | harassment | other
    val details: String = "",
    val status: String = "pending",   // pending | resolved | rejected
    val captionSnapshot: String = "",
    val recipeId: String = "",
    val recipeOwnerId: String = "",   // chủ công thức bị báo cáo
    val titleSnapshot: String = "",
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
    val bio: String = "",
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

enum class ReportStatus { PENDING, RESOLVED, DISMISSED }

/** Quy đổi giống web admin: trạng thái lạ (dữ liệu mẫu cũ) coi là đang chờ. */
fun reportStatusOf(raw: String): ReportStatus = when (raw.trim().lowercase()) {
    "resolved" -> ReportStatus.RESOLVED
    "rejected", "dismissed" -> ReportStatus.DISMISSED
    else -> ReportStatus.PENDING
}

enum class ReportTarget { COOKSNAP, RECIPE }

/** Một phiếu báo cáo đã ghép sẵn tên người liên quan và nội dung bị báo cáo, để màn hình chỉ việc hiển thị. */
data class AdminReportItem(
    val report: AdminReport,
    val target: ReportTarget,
    val title: String,
    val authorName: String,
    val targetExists: Boolean,
    val reporterName: String,
    val handlerName: String
) {
    // Hai collection có thể trùng id nên phải kèm loại
    val key: String get() = "$target:${report.id}"
    val targetId: String get() = if (target == ReportTarget.RECIPE) report.recipeId else report.postId
    val ownerId: String get() = if (target == ReportTarget.RECIPE) report.recipeOwnerId else report.postOwnerId
    val status: ReportStatus get() = reportStatusOf(report.status)
    val isPending: Boolean get() = status == ReportStatus.PENDING
}

/**
 * Gộp báo cáo bài và báo cáo công thức thành một danh sách: phiếu đang chờ lên trước, rồi tới mới nhất.
 *
 * @param olderPosts bài cũ tra riêng theo id; giá trị null nghĩa là bài đã bị xóa.
 * @param postsCapped true khi [posts] chỉ là phần mới nhất, nên bài không có trong đó chưa chắc đã bị xóa.
 */
fun buildReportItems(
    postReports: List<AdminReport>,
    recipeReports: List<AdminReport>,
    posts: List<CommunityPost>,
    olderPosts: Map<String, CommunityPost?>,
    postsCapped: Boolean,
    recipes: List<UserRecipe>,
    users: List<AdminUser>,
    admins: List<AdminMember>
): List<AdminReportItem> {
    val userNames = users.filter { it.displayName.isNotBlank() }.associate { it.id to it.displayName.trim() }
    val adminNames = admins.associate { it.id to it.displayName.ifBlank { it.email }.trim() }.filterValues { it.isNotBlank() }
    val postsById = posts.associateBy { it.id }
    val recipesById = recipes.associateBy { it.id }

    fun item(
        r: AdminReport, target: ReportTarget, exists: Boolean, liveTitle: String?, snapshot: String,
        liveAuthor: String?, ownerId: String
    ) = AdminReportItem(
        report = r,
        target = target,
        title = liveTitle?.ifBlank { null } ?: snapshot.ifBlank { if (exists) "(Không có chú thích)" else "(Nội dung đã bị xóa)" },
        authorName = liveAuthor?.ifBlank { null } ?: userNames[ownerId] ?: "Người dùng",
        targetExists = exists,
        reporterName = userNames[r.userId] ?: r.userId.take(12).ifBlank { "Người dùng" },
        handlerName = r.handledBy.let { adminNames[it] ?: userNames[it] ?: it.take(14) }.ifBlank { "Quản trị viên" }
    )

    val fromPosts = postReports.map { r ->
        val post = postsById[r.postId] ?: olderPosts[r.postId]
        val exists = post != null || (postsCapped && r.postId !in olderPosts)
        item(r, ReportTarget.COOKSNAP, exists, post?.caption, r.captionSnapshot, post?.authorName, r.postOwnerId)
    }
    val fromRecipes = recipeReports.map { r ->
        val recipe = recipesById[r.recipeId]
        item(r, ReportTarget.RECIPE, recipe != null, recipe?.title, r.titleSnapshot, recipe?.authorName, r.recipeOwnerId)
    }
    return (fromPosts + fromRecipes)
        .sortedWith(compareBy<AdminReportItem> { !it.isPending }.thenByDescending { it.report.createdAt?.seconds ?: 0L })
}

/** Số nội dung mới của một ngày, dùng cho biểu đồ cột ở tab Tổng quan. */
data class AdminDayPoint(val label: String, val cooksnaps: Int, val recipes: Int)

/** Toàn bộ số liệu của tab Tổng quan, tính từ các luồng realtime trong AdminViewModel. */
data class AdminStats(
    val usersCount: Int,
    val bannedCount: Int,
    val publicRecipesCount: Int,
    val userRecipesCount: Int,         // công thức công khai do người dùng tự tạo
    val postsCount: Int,
    val postsCapped: Boolean,          // true khi đã chạm giới hạn 100 bài mà rules cho phép đọc một lần
    val pendingPostReports: Int,
    val pendingRecipeReports: Int,
    val last7Days: List<AdminDayPoint>,
    val categories: List<Pair<String, Int>>,
    val sources: List<Pair<String, Int>>,
    val topContributors: List<AdminContributor>,
    val recentPending: List<AdminReportItem>
)

/** Một dòng ở mục "Thành viên tích cực nhất". */
data class AdminContributor(val userId: String, val name: String, val recipes: Int, val cooksnaps: Int)
