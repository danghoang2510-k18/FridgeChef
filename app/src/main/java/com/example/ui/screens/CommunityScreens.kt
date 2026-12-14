package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.UiState
import com.example.data.repository.CommunityRepository
import com.example.data.repository.PostComment
import com.example.ui.components.*
import com.example.ui.navigation.AppNavigator
import com.example.ui.theme.BepColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun PostDiscussionScreen(nav: AppNavigator, postId: String) {
    val repo = remember { CommunityRepository(nav.viewModel.getApplication()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var post by remember(postId) { mutableStateOf<com.example.data.model.CommunityPost?>(null) }
    val social by nav.social.context.collectAsStateWithLifecycle()
    val isBlocked = post?.userId in social.blockedIds
    var comments by remember(postId) { mutableStateOf<List<PostComment>>(emptyList()) }
    var commentsLoading by remember(postId) { mutableStateOf(true) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(postId, retry) {
        loaded = false; error = null
        repo.observePost(postId).catch { error = "Không tải được bài đăng."; loaded = true }.collect { post = it; loaded = true }
    }
    LaunchedEffect(post?.id, retry, isBlocked) {
        if (post == null || isBlocked) return@LaunchedEffect
        commentsLoading = true
        repo.observeComments(postId).catch { error = "Không tải được bình luận. Hãy thử lại."; commentsLoading = false }.collect {
            comments = it; commentsLoading = false
        }
    }
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<PostComment?>(null) }
    Column(Modifier.fillMaxSize().imePadding()) {
        BepTopBar("Bình luận Cooksnap", nav::popBack)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(ScreenPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                if (!loaded) CircularProgressIndicator()
                else if (post == null && error == null) Text("Bài đăng đã được tác giả xóa.")
                if (isBlocked) Text("Bạn đã chặn tài khoản này.")
                else if (social.ready) post?.let {
                    SocialPostCard(it.copy(liked = it.id in social.likes, bookmarked = social.saved.any { marker -> marker.id == it.id }), nav, showCommentAction = false)
                    Text("Bình luận", style = MaterialTheme.typography.titleSmall)
                }
                if (commentsLoading && post != null && !isBlocked) CircularProgressIndicator()
                error?.let { Text(it, color = BepColors.Error); TextButton({ retry++ }) { Text("Thử lại") } }
            }
            if (post != null && !isBlocked && social.ready) items(comments.filterNot { it.userId in social.blockedIds }, key = { it.id }) { comment ->
                BepCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(comment.authorName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.clickable { nav.openAuthor(comment.userId, comment.authorName) })
                        Text(comment.text)
                        comment.createdAt?.let { Text(SimpleDateFormat("dd/MM HH:mm", Locale.forLanguageTag("vi-VN")).format(it.toDate()), style = MaterialTheme.typography.labelSmall, color = BepColors.TextSecondary) }
                        if (comment.userId == nav.viewModel.uid) TextButton(enabled = !busy, onClick = { deleting = comment }) { Text("Xóa bình luận", color = BepColors.Error) }
                    }
                }
            }
        }
        if (post != null && !isBlocked && social.ready) Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(ScreenPadding)) {
            OutlinedTextField(text, { text = it.take(600) }, label = { Text("Viết bình luận") }, enabled = !busy, maxLines = 4, modifier = Modifier.fillMaxWidth())
            PrimaryButton("Gửi bình luận", enabled = text.isNotBlank() && !busy, loading = busy, onClick = {
                busy = true; error = null
                scope.launch {
                    try { repo.comment(postId, text); text = "" }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) { error = "Không gửi được bình luận. Vui lòng thử lại." }
                    finally { busy = false }
                }
            })
        }
    }
    deleting?.let { comment -> AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Xóa bình luận?") }, text = { Text("Bình luận sẽ bị xóa và không thể khôi phục.") },
        confirmButton = { TextButton(enabled = !busy, onClick = {
            busy = true
            scope.launch {
                try { repo.deleteComment(postId, comment.id); deleting = null }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { error = "Không xóa được bình luận." }
                finally { busy = false }
            }
        }) { Text("Xóa") } }, dismissButton = { TextButton({ deleting = null }) { Text("Hủy") } }) }
}
