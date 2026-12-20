package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.AdminMember
import com.example.data.model.AdminReport
import com.example.data.model.AdminUser
import com.example.data.model.CommunityPost
import com.example.data.model.UiState
import com.example.data.repository.AdminRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AdminViewModel(application: Application, val uid: String) : AndroidViewModel(application) {
    private val repo = AdminRepository(application)

    private fun <T> Flow<T>.asUi(error: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { emit(UiState.Error(error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

    val reports = repo.observeReports().asUi("Không tải được báo cáo.")
    val posts = repo.observePosts().asUi("Không tải được bài đăng.")
    val users = repo.observeUsers().asUi("Không tải được danh sách người dùng.")
    val admins = repo.observeAdmins().asUi("Không tải được danh sách quản trị viên.")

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