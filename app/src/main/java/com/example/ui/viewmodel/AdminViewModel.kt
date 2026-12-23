package com.example.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.AdminContributor
import com.example.data.model.AdminDayPoint
import com.example.data.model.AdminReportItem
import com.example.data.model.AdminStats
import com.example.data.model.AdminUser
import com.example.data.model.CommunityPost
import com.example.data.model.ReportTarget
import com.example.data.model.UiState
import com.example.data.model.UserRecipe
import com.example.data.model.buildReportItems
import com.google.firebase.Timestamp
import java.util.Calendar
import com.example.data.repository.AdminRepository
import com.example.data.repository.CommunityRepository
import com.example.data.repository.PostComment
import com.example.data.repository.PublicProfileCounts
import com.example.data.repository.PublicProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AdminViewModel(application: Application, val uid: String) : AndroidViewModel(application) {
    private val repo = AdminRepository(application)
    private val profiles = PublicProfileRepository(application)
    private val community = CommunityRepository(application)

    private fun <T> Flow<T>.asUi(error: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { emit(UiState.Error(error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

    val posts = repo.observePosts().asUi("Không tải được bài đăng.")
    val recipes = repo.observePublicRecipes().asUi("Không tải được công thức.")
    val users = repo.observeUsers().asUi("Không tải được danh sách người dùng.")
    val admins = repo.observeAdmins().asUi("Không tải được danh sách quản trị viên.")

    /**
     * Bài bị báo cáo nhưng nằm ngoài 100 bài mới nhất, tra riêng theo id (null = đã bị xóa).
     * Nhờ vậy bài cũ không bị hiểu nhầm là đã xóa.
     */
    private val _olderPosts = MutableStateFlow<Map<String, CommunityPost?>>(emptyMap())
    val olderPosts: StateFlow<Map<String, CommunityPost?>> = _olderPosts.asStateFlow()
    private val lookingUp = mutableSetOf<String>()

    /** Phiếu báo cáo của cả bài đăng lẫn công thức, gồm cả phiếu đã xử lý. */
    val reports: StateFlow<UiState<List<AdminReportItem>>> = combine(
        combine(repo.observeReports(), repo.observeRecipeReports(), ::Pair),
        combine(repo.observePosts(), _olderPosts, ::Pair),
        repo.observePublicRecipes(),
        repo.observeUsers(),
        repo.observeAdmins()
    ) { (postReports, recipeReports), (posts, older), recipes, users, admins ->
        val capped = posts.size >= AdminRepository.POSTS_LIMIT
        if (capped) {
            val known = posts.mapTo(mutableSetOf()) { it.id } + older.keys
            lookUpPosts(postReports.map { it.postId }.filter { it.isNotBlank() && it !in known }.toSet())
        }
        buildReportItems(postReports, recipeReports, posts, older, capped, recipes, users, admins)
    }.asUi("Không tải được báo cáo.")

    private fun lookUpPosts(ids: Set<String>) = ids.filter(lookingUp::add).forEach { id ->
        viewModelScope.launch {
            quietly {
                val post = repo.findPost(id)
                _olderPosts.update { it + (id to post) }
            }
            lookingUp -= id
        }
    }

    /** Số liệu tab Tổng quan, tự cập nhật khi có bài, công thức, báo cáo hay người dùng mới. */
    val stats: StateFlow<UiState<AdminStats>> = combine(
        reports.filterNot { it is UiState.Loading }.map { state ->
            (state as? UiState.Success)?.data ?: error("Không tải được báo cáo.")
        },
        repo.observePosts(),
        repo.observePublicRecipes(),
        repo.observeUsers()
    ) { reports, posts, recipes, users ->
        buildStats(reports, posts, recipes, users)
    }.asUi("Không tải được số liệu tổng quan.")

    fun comments(postId: String): Flow<List<PostComment>> = community.observeComments(postId)

    /** Số công thức công khai và Cooksnap đếm thật của từng người, tải khi dòng đó hiện trên màn hình. */
    private val _userCounts = MutableStateFlow<Map<String, PublicProfileCounts>>(emptyMap())
    val userCounts: StateFlow<Map<String, PublicProfileCounts>> = _userCounts.asStateFlow()

    private val _commentCounts = MutableStateFlow<Map<String, Long>>(emptyMap())
    val commentCounts: StateFlow<Map<String, Long>> = _commentCounts.asStateFlow()

    suspend fun loadUserCounts(userId: String) = quietly {
        val counts = profiles.counts(userId)
        _userCounts.update { it + (userId to counts) }
    }

    suspend fun loadCommentCount(postId: String) = quietly {
        val count = repo.countComments(postId)
        _commentCounts.update { it + (postId to count) }
    }

    /** Dữ liệu phụ (số đếm, bài cũ) lỗi thì giữ giá trị cũ, không làm hỏng cả màn hình. */
    private suspend fun quietly(action: suspend () -> Unit) {
        try { action() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { Log.w("AdminViewModel", "Không đọc được dữ liệu phụ", e) }
    }

    /** Các mục đang xử lý, để làm mờ nút tránh bấm 2 lần. */
    private val _busy = MutableStateFlow<Set<String>>(emptySet())
    val busy: StateFlow<Set<String>> = _busy.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    private fun run(key: String, success: String, action: suspend () -> Unit) {
        if (key in _busy.value) return
        _busy.value += key
        viewModelScope.launch {
            try {
                action()
                _messages.emit(success)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.emit(e.localizedMessage ?: "Không thực hiện được thao tác.")
            } finally {
                _busy.value -= key
            }
        }
    }

    /** Giữ lại phiếu và ghi người xử lý. [deleteTarget]: xóa luôn bài hoặc công thức bị báo cáo. */
    fun resolveReport(item: AdminReportItem, status: String, deleteTarget: Boolean) {
        val isRecipe = item.target == ReportTarget.RECIPE
        val message = when {
            deleteTarget && isRecipe -> "Đã xóa công thức và đóng báo cáo."
            deleteTarget -> "Đã xóa bài và đóng báo cáo."
            status == "resolved" -> "Đã đóng báo cáo."
            else -> "Đã bỏ qua báo cáo."
        }
        run(item.key, message) {
            if (deleteTarget) {
                if (isRecipe) repo.deletePublicRecipe(item.targetId) else removePost(item.targetId)
            }
            repo.closeReport(item.target, item.report.id, status)
        }
    }

    private suspend fun removePost(postId: String) {
        repo.deletePost(postId)
        _olderPosts.update { it + (postId to null) }
    }

    fun deletePost(postId: String) = run(postId, "Đã xóa bài Cooksnap.") { removePost(postId) }

    fun deleteRecipe(recipeId: String) = run(recipeId, "Đã xóa công thức.") { repo.deletePublicRecipe(recipeId) }

    fun deleteComment(postId: String, commentId: String) = run(commentId, "Đã xóa bình luận.") {
        community.deleteComment(postId, commentId)
        loadCommentCount(postId)
    }

    fun grantAdmin(userId: String, email: String, displayName: String) =
        run("user:$userId", "Đã cấp quyền quản trị cho ${displayName.ifBlank { userId }}.") {
            repo.grantAdmin(userId, email, displayName)
        }

    fun revokeAdmin(userId: String) = run("user:$userId", "Đã gỡ quyền quản trị.") { repo.revokeAdmin(userId) }

    fun setBanned(user: AdminUser, banned: Boolean) =
        run("user:${user.id}", if (banned) "Đã khóa ${user.displayName}." else "Đã mở khóa ${user.displayName}.") {
            repo.setBanned(user.id, banned)
        }
}

class AdminViewModelFactory(private val app: Application, private val uid: String) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = AdminViewModel(app, uid) as T
}

internal val CATEGORY_ORDER = listOf("Món mặn", "Món chay", "Món xào", "Món canh", "Món tráng miệng")

/** Danh mục cũ trước khi đổi sang 5 nhóm mới, giống cách web admin quy đổi. */
private val LEGACY_CATEGORY = mapOf(
    "Canh & Lẩu" to "Món canh",
    "Healthy" to "Món chay",
    "Chay" to "Món chay",
    "Ăn vặt" to "Món tráng miệng",
    "Tráng miệng" to "Món tráng miệng"
)

internal fun normalizeCategory(raw: String): String =
    raw.trim().let { if (it in CATEGORY_ORDER) it else LEGACY_CATEGORY[it] ?: "Món mặn" }

/** Khóa ngày dạng yyyyMMdd theo giờ máy, để gom bài/công thức vào từng cột. */
private fun dayKey(cal: Calendar): Int =
    cal.get(Calendar.YEAR) * 10000 + (cal.get(Calendar.MONTH) + 1) * 100 + cal.get(Calendar.DAY_OF_MONTH)

private fun dayKey(ts: Timestamp?): Int? = ts?.let { dayKey(Calendar.getInstance().apply { time = it.toDate() }) }

/** Nguồn công thức, quy đổi giống web admin: khác "ai" và "catalog" thì coi là người dùng tự tạo. */
internal val SOURCE_LABELS = linkedMapOf("user" to "Người dùng", "ai" to "Gợi ý AI", "catalog" to "Catalog mẫu")
internal fun normalizeSource(raw: String): String = if (raw == "ai" || raw == "catalog") raw else "user"

internal fun buildStats(
    reports: List<AdminReportItem>,
    posts: List<CommunityPost>,
    recipes: List<UserRecipe>,
    users: List<AdminUser>
): AdminStats {
    // 7 cột, cột cuối là hôm nay
    val days = (6 downTo 0).map { back ->
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -back) }
        dayKey(cal) to "%02d/%02d".format(cal.get(Calendar.DAY_OF_MONTH), cal.get(Calendar.MONTH) + 1)
    }
    val postsByDay = posts.mapNotNull { dayKey(it.createdAt) }.groupingBy { it }.eachCount()
    val recipesByDay = recipes.mapNotNull { dayKey(it.createdAt ?: it.updatedAt) }.groupingBy { it }.eachCount()

    val byCategory = recipes.groupingBy { normalizeCategory(it.category) }.eachCount()

    val bySource = recipes.groupingBy { normalizeSource(it.source) }.eachCount()

    val recipesByOwner = recipes.groupingBy { it.userId }.eachCount()
    val postsByOwner = posts.groupingBy { it.userId }.eachCount()
    val pending = reports.filter { it.isPending }

    return AdminStats(
        usersCount = users.size,
        bannedCount = users.count { it.banned },
        publicRecipesCount = recipes.size,
        userRecipesCount = bySource["user"] ?: 0,
        postsCount = posts.size,
        postsCapped = posts.size >= AdminRepository.POSTS_LIMIT,
        pendingPostReports = pending.count { it.target == ReportTarget.COOKSNAP },
        pendingRecipeReports = pending.count { it.target == ReportTarget.RECIPE },
        last7Days = days.map { (key, label) ->
            AdminDayPoint(label, cooksnaps = postsByDay[key] ?: 0, recipes = recipesByDay[key] ?: 0)
        },
        categories = CATEGORY_ORDER.map { it to (byCategory[it] ?: 0) },
        sources = SOURCE_LABELS.map { (key, label) -> label to (bySource[key] ?: 0) },
        topContributors = users
            .map { AdminContributor(it.id, it.displayName.ifBlank { "Người dùng" }, recipesByOwner[it.id] ?: 0, postsByOwner[it.id] ?: 0) }
            .filter { it.recipes + it.cooksnaps > 0 }
            .sortedByDescending { it.recipes + it.cooksnaps }
            .take(3),
        recentPending = pending.sortedByDescending { it.report.createdAt?.seconds ?: 0L }.take(5)
    )
}
