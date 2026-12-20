package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.*
import com.example.data.model.CommunityPost
import com.example.data.repository.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class SocialViewModel(application: Application, val uid: String) : AndroidViewModel(application) {
    private val repository = SocialRepository(application, uid)
    private val core = BepRepository(application)
    private val contextRefresh = MutableStateFlow(0)
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val context = contextRefresh.flatMapLatest { repository.observeContext().catch { emit(SocialContext(error = "Không tải được dữ liệu cộng đồng.")) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(1000), SocialContext())
    fun retryContext() { contextRefresh.value++ }
    private val feeds = mutableMapOf<FeedSpec, CommunityFeed>()
    fun feed(spec: FeedSpec) = feeds.getOrPut(spec) { CommunityFeed(repository, spec, viewModelScope, context) }
    fun postsChanged() { feeds.values.forEach { it.invalidate() } }
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 10)
    val messages = _messages.asSharedFlow()
    private val _busy = MutableStateFlow<Set<String>>(emptySet())
    val busy = _busy.asStateFlow()
    private fun mutate(key: String, action: suspend () -> Unit) {
        if (key in _busy.value) return
        _busy.value += key
        viewModelScope.launch {
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { _messages.emit("Không thực hiện được thao tác. Tài khoản có thể đã bị chặn hoặc kết nối bị gián đoạn.") }
            finally { _busy.value -= key }
        }
    }
    fun like(post: CommunityPost) = mutate(post.id) { core.togglePostLike(post).getOrThrow() }
    fun save(post: CommunityPost) = mutate(post.id) {
        core.togglePostBookmark(post).getOrThrow()
        _messages.emit(if (post.bookmarked) "Đã bỏ lưu Cooksnap." else "Đã lưu Cooksnap.")
    }
    fun follow(id: String, name: String, value: Boolean) = mutate("person:$id") {
        repository.follow(id, name, value)
        _messages.emit(if (value) "Đã theo dõi $name." else "Đã bỏ theo dõi $name.")
    }
    fun block(id: String, name: String) = mutate("person:$id") { repository.block(id, name); _messages.emit("Đã chặn $name.") }
    fun unblock(id: String) = mutate("person:$id") { repository.unblock(id); _messages.emit("Đã bỏ chặn tài khoản.") }
    fun delete(post: CommunityPost) = mutate(post.id) {
        require(post.userId == uid)
        core.deleteCommunityPost(post.id).getOrThrow()
        feeds.values.forEach { it.remove(post.id) }
        _messages.emit("Đã xóa Cooksnap.")
    }
    suspend fun report(post: CommunityPost, reason: String, details: String) {
        val created = repository.report(post.id, reason, details)
        _messages.emit(if (created) "Đã gửi báo cáo để quản trị viên xem xét." else "Bạn đã báo cáo bài đăng này.")
    }
    suspend fun reportRecipe(recipe: com.example.data.model.UserRecipe, reason: String, details: String) {
        val publicRecipeId = if (recipe.id.startsWith("${recipe.userId}_")) recipe.id else "${recipe.userId}_${recipe.id}"
        val created = repository.reportRecipe(publicRecipeId, reason, details)
        _messages.emit(if (created) "Đã gửi báo cáo công thức để quản trị viên xem xét." else "Bạn đã báo cáo công thức này.")
    }
}

class SocialViewModelFactory(private val app: Application, private val uid: String) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST") override fun <T : ViewModel> create(modelClass: Class<T>): T = SocialViewModel(app, uid) as T
}
