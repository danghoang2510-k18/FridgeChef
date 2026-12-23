package com.example.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.AdminDayPoint
import com.example.data.model.AdminMember
import com.example.data.model.AdminReport
import com.example.data.model.AdminStats
import com.example.data.model.AdminUser
import com.example.data.model.CommunityPost
import com.example.data.model.UiState
import com.example.data.model.UserRecipe
import com.example.data.model.isPending
import com.google.firebase.Timestamp
import java.util.Calendar
import com.example.data.repository.AdminRepository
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AdminViewModel(application: Application, val uid: String) : AndroidViewModel(application) {
    private val repo = AdminRepository(application)
    private val profiles = PublicProfileRepository(application)

    private fun <T> Flow<T>.asUi(error: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { emit(UiState.Error(error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

    val reports = repo.observeReports().asUi("Không tải được báo cáo.")
    val posts = repo.observePosts().asUi("Không tải được bài đăng.")
    val users = repo.observeUsers().asUi("Không tải được danh sách người dùng.")
    val admins = repo.observeAdmins().asUi("Không tải được danh sách quản trị viên.")

    /** Số liệu tab Tổng quan, tự cập nhật khi có bài, công thức, báo cáo hay người dùng mới. */
    val stats: StateFlow<UiState<AdminStats>> = combine(
        repo.observeReports(),
        repo.observeRecipeReports(),
        repo.observePosts(),
        repo.observePublicRecipes(),
        repo.observeUsers()
    ) { postReports, recipeReports, posts, recipes, users ->
        buildStats(postReports, recipeReports, posts, recipes, users)
    }.asUi("Không tải được số liệu tổng quan.")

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

    /** Đếm lỗi thì giữ số cũ, màn hình hiện dấu "—" nếu chưa có số nào. */
    private suspend fun quietly(action: suspend () -> Unit) {
        try { action() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { Log.w("AdminViewModel", "Không đếm được dữ liệu", e) }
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

    fun resolveReport(report: AdminReport, status: String, deletePost: Boolean) =
        run(report.id, if (deletePost) "Đã xóa bài và đóng báo cáo." else "Đã bỏ qua báo cáo.") {
            repo.resolveReport(report, status, deletePost)
        }

    fun deletePost(postId: String) = run(postId, "Đã xóa bài đăng.") { repo.deletePost(postId) }

    fun grantAdmin(user: AdminUser) = run("user:${user.id}", "Đã cấp quyền quản trị cho ${user.displayName}.") { repo.grantAdmin(user) }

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

private val CATEGORY_ORDER = listOf("Món mặn", "Món chay", "Món xào", "Món canh", "Món tráng miệng")

/** Danh mục cũ trước khi đổi sang 5 nhóm mới, giống cách web admin quy đổi. */
private val LEGACY_CATEGORY = mapOf(
    "Canh & Lẩu" to "Món canh",
    "Healthy" to "Món chay",
    "Chay" to "Món chay",
    "Ăn vặt" to "Món tráng miệng",
    "Tráng miệng" to "Món tráng miệng"
)

private fun normalizeCategory(raw: String): String =
    raw.trim().let { if (it in CATEGORY_ORDER) it else LEGACY_CATEGORY[it] ?: "Món mặn" }

/** Khóa ngày dạng yyyyMMdd theo giờ máy, để gom bài/công thức vào từng cột. */
private fun dayKey(cal: Calendar): Int =
    cal.get(Calendar.YEAR) * 10000 + (cal.get(Calendar.MONTH) + 1) * 100 + cal.get(Calendar.DAY_OF_MONTH)

private fun dayKey(ts: Timestamp?): Int? = ts?.let { dayKey(Calendar.getInstance().apply { time = it.toDate() }) }

internal fun buildStats(
    postReports: List<AdminReport>,
    recipeReports: List<AdminReport>,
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

    return AdminStats(
        usersCount = users.size,
        bannedCount = users.count { it.banned },
        publicRecipesCount = recipes.size,
        postsCount = posts.size,
        postsCapped = posts.size >= 100,
        pendingPostReports = postReports.count { it.isPending() },
        pendingRecipeReports = recipeReports.count { it.isPending() },
        last7Days = days.map { (key, label) ->
            AdminDayPoint(label, cooksnaps = postsByDay[key] ?: 0, recipes = recipesByDay[key] ?: 0)
        },
        categories = CATEGORY_ORDER.map { it to (byCategory[it] ?: 0) },
        recentPending = postReports.filter { it.isPending() }
            .sortedByDescending { it.createdAt?.seconds ?: 0L }
            .take(3)
    )
}
