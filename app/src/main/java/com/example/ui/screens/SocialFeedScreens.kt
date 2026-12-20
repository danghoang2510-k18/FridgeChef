package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.CommunityPost
import com.example.data.repository.*
import com.example.ui.components.*
import com.example.ui.navigation.AppNavigator
import com.example.ui.theme.BepColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityFeedContent(nav: AppNavigator, spec: FeedSpec, modifier: Modifier = Modifier, onRefreshExtra: () -> Unit = {}, header: @Composable () -> Unit = {}) {
    val feed = remember(nav.social, spec) { nav.social.feed(spec) }
    val state by feed.state.collectAsStateWithLifecycle()
    val social by nav.social.context.collectAsStateWithLifecycle()
    val visible = remember(state.posts, social) { if (social.ready) visibleFeedPosts(state.posts, social, spec.kind == FeedKind.SAVED) else emptyList() }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    DisposableEffect(feed) { feed.attach(); onDispose { feed.detach() } }
    LaunchedEffect(feed, list) {
        snapshotFlow {
            val info = list.layoutInfo
            state.initialized && !state.loading && state.error == null && state.hasMore &&
                (info.totalItemsCount == 0 || (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 3)
        }.distinctUntilChanged().collect { if (it) feed.loadMore() }
    }
    LaunchedEffect(feed, list) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.mapNotNull { (it.key as? String)?.takeIf { key -> key.startsWith("post:") }?.removePrefix("post:") }.toSet() }
            .distinctUntilChanged().collect { feed.watchVisible(it) }
    }
    PullToRefreshBox(isRefreshing = state.loading && !state.initialized, onRefresh = { feed.refresh(); onRefreshExtra() }, modifier = modifier.fillMaxSize()) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
            item(key = "header") { header() }
            if (state.newPosts) item(key = "new") {
                TextButton(onClick = { feed.refresh(); onRefreshExtra(); scope.launch { list.scrollToItem(0) } }, modifier = Modifier.fillMaxWidth()) { Text("Có Cooksnap mới · Xem ngay") }
            }
            items(visible, key = { "post:${it.id}" }) { post ->
                SocialPostCard(post, nav)
                Spacer(Modifier.fillMaxWidth().height(8.dp).background(BepColors.SurfaceContainerLow))
            }
            item(key = "footer") {
                Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if ((state.loading && state.initialized) || (!social.ready && social.error == null)) CircularProgressIndicator(color = BepColors.Primary)
                    val error = social.error ?: state.error
                    if (error != null) { Text(error, color = BepColors.Error); TextButton(onClick = { if (social.error != null) nav.social.retryContext() else feed.retry() }) { Text("Thử lại") } }
                    else if (state.initialized && !state.loading && visible.isEmpty()) Text(when (spec.kind) {
                        FeedKind.SAVED -> "Chưa có Cooksnap đã lưu."
                        FeedKind.FOLLOWING -> if (social.following.isEmpty()) "Bạn chưa theo dõi ai." else "Chưa có Cooksnap từ người bạn theo dõi."
                        else -> "Chưa có Cooksnap."
                    }, color = BepColors.TextSecondary)
                    if (state.initialized && state.hasMore && !state.loading && error == null) TextButton(onClick = { feed.loadMore() }) { Text("Xem thêm Cooksnap") }
                }
            }
        }
    }
}

@Composable
internal fun SocialPostCard(post: CommunityPost, nav: AppNavigator, modifier: Modifier = Modifier, showCommentAction: Boolean = true) {
    val social by nav.social.context.collectAsStateWithLifecycle()
    val busy by nav.social.busy.collectAsStateWithLifecycle()
    val recipes by nav.viewModel.allRecipes.collectAsStateWithLifecycle()
    val mine = post.userId == nav.social.uid
    val following = social.following.any { it.id == post.userId }
    var expanded by rememberSaveable(post.id) { mutableStateOf(false) }
    var captionOverflow by remember(post.id, post.caption) { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf(false) }
    val disabled = post.id in busy || "person:${post.userId}" in busy
    Surface(color = BepColors.Surface, shadowElevation = 0.dp, modifier = modifier.fillMaxWidth()) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(CircleShape).background(BepColors.PrimaryFixed)
                    .clickable { nav.openAuthor(post.userId, post.authorName) }, contentAlignment = Alignment.Center) {
                    if (post.authorAvatarUrl.isNotBlank()) RecipeImage(post.authorAvatarUrl, Modifier.fillMaxSize())
                    else Text(post.authorName.take(1).uppercase(), color = BepColors.Primary, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f).clickable { nav.openAuthor(post.userId, post.authorName) }) {
                    Text(post.authorName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    post.createdAt?.let { Text(SimpleDateFormat("dd/MM · HH:mm", Locale.forLanguageTag("vi-VN")).format(it.toDate()), style = MaterialTheme.typography.labelSmall, color = BepColors.TextSecondary) }
                }
                Box {
                    IconButton(onClick = { menu = true }, modifier = Modifier.semantics { contentDescription = "Tùy chọn Cooksnap" }) { Text("⋯", fontSize = 26.sp) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, tonalElevation = 0.dp, shadowElevation = 0.dp, containerColor = BepColors.Surface) {
                        if (mine) {
                            DropdownMenuItem(text = { Text("Chỉnh sửa Cooksnap") }, enabled = !disabled, onClick = { menu = false; nav.editCooksnap(post) })
                            DropdownMenuItem(text = { Text("Xóa Cooksnap", color = BepColors.Error) }, enabled = !disabled, onClick = { menu = false; confirmDelete = true })
                        } else {
                            DropdownMenuItem(text = { Text(if (following) "Bỏ theo dõi" else "Theo dõi ${post.authorName}") }, enabled = !disabled,
                                onClick = { menu = false; nav.social.follow(post.userId, post.authorName, !following) })
                            DropdownMenuItem(text = { Text("Báo cáo bài đăng") }, enabled = !disabled, onClick = { menu = false; report = true })
                            DropdownMenuItem(text = { Text("Chặn tài khoản", color = BepColors.Error) }, enabled = !disabled, onClick = { menu = false; confirmBlock = true })
                        }
                    }
                }
            }
            if (post.recipeId.isBlank() && post.recipeTitle.isNotBlank()) Text(post.recipeTitle, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            Text(post.caption, maxLines = if (expanded) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis, onTextLayout = { if (!expanded) captionOverflow = it.hasVisualOverflow }, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            if (expanded || captionOverflow) TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(horizontal = 16.dp)) { Text(if (expanded) "Thu gọn" else "Xem thêm") }
            RecipeImage(post.imageKey, Modifier.fillMaxWidth().aspectRatio(4f / 3f), post.recipeTitle)
            if (post.recipeId.isNotBlank()) TextButton(onClick = {
                val recipe = recipes.firstOrNull { it.id == post.recipeId || (it.visibility == "public" && "${it.userId}_${it.id}" == post.recipeId) }
                if (recipe != null) nav.openRecipeDetail(recipe) else nav.showMessage("Công thức đã chuyển riêng tư hoặc không còn tồn tại.")
            }, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) { Text("Công thức: ${post.recipeTitle}", modifier = Modifier.fillMaxWidth()) }
            if (post.likesCount > 0) Text("${post.likesCount} lượt thích", style = MaterialTheme.typography.bodySmall, color = BepColors.TextSecondary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            HorizontalDivider(color = BepColors.SurfaceContainerLow)
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                TextButton(enabled = !disabled, onClick = { nav.social.like(post) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) {
                    BepIcon(if (post.liked) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline, null, Modifier.size(18.dp), tint = if (post.liked) BepColors.Error else BepColors.TextSecondary)
                    Spacer(Modifier.width(4.dp)); Text("Thích", maxLines = 1, color = if (post.liked) BepColors.Error else BepColors.TextSecondary)
                }
                if (showCommentAction) TextButton(onClick = { nav.openPost(post.id) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) { Text("Bình luận", maxLines = 1, color = BepColors.TextSecondary) }
                TextButton(enabled = !disabled, onClick = { nav.social.save(post) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) {
                    BepIcon(R.drawable.ic_bookmark, null, Modifier.size(18.dp), tint = if (post.bookmarked) BepColors.Primary else BepColors.TextSecondary)
                    Spacer(Modifier.width(4.dp)); Text(if (post.bookmarked) "Đã lưu" else "Lưu", maxLines = 1, color = if (post.bookmarked) BepColors.Primary else BepColors.TextSecondary)
                }
                if (!mine) {
                    TextButton(enabled = !disabled, onClick = { report = true }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) {
                        BepIcon(R.drawable.ic_flag, "Báo cáo bài viết", Modifier.size(18.dp), tint = BepColors.Error)
                        Spacer(Modifier.width(4.dp)); Text("Báo cáo", maxLines = 1, color = BepColors.Error)
                    }
                }
            }
        }
    }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text("Xóa Cooksnap?") }, text = { Text("Bài đăng sẽ bị xóa và không thể khôi phục. Công thức gốc vẫn được giữ.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; nav.social.delete(post) }) { Text("Xóa", color = BepColors.Error) } }, dismissButton = { TextButton({ confirmDelete = false }) { Text("Hủy") } })
    if (confirmBlock) AlertDialog(onDismissRequest = { confirmBlock = false }, title = { Text("Chặn ${post.authorName}?") }, text = { Text("Ẩn Cooksnap, bình luận và ngăn tương tác mới giữa hai bên.") },
        confirmButton = { TextButton(onClick = { confirmBlock = false; nav.social.block(post.userId, post.authorName) }) { Text("Chặn", color = BepColors.Error) } }, dismissButton = { TextButton({ confirmBlock = false }) { Text("Hủy") } })
    if (report) ReportPostDialog(post, nav) { report = false }
}

@Composable
private fun ReportPostDialog(post: CommunityPost, nav: AppNavigator, onDismiss: () -> Unit) {
    val reasons = listOf("spam" to "Spam hoặc quảng cáo", "inappropriate" to "Nội dung không phù hợp", "misinformation" to "Thông tin sai lệch", "harassment" to "Quấy rối hoặc xúc phạm", "other" to "Lý do khác")
    var reason by remember { mutableStateOf(reasons.first().first) }
    var details by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(onDismissRequest = { if (!busy) onDismiss() }, title = { Text("Báo cáo Cooksnap") }, text = {
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            reasons.forEach { (id, label) -> Row(Modifier.fillMaxWidth().clickable(enabled = !busy) { reason = id }, verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = reason == id, onClick = { reason = id }, enabled = !busy); Text(label)
            } }
            OutlinedTextField(details, { details = it.take(500) }, enabled = !busy, label = { Text("Chi tiết (tùy chọn)") }, maxLines = 4)
            error?.let { Text(it, color = BepColors.Error) }
        }
    }, confirmButton = { TextButton(enabled = !busy, onClick = {
        busy = true
        scope.launch {
            try { nav.social.report(post, reason, details); onDismiss() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = "Không gửi được báo cáo. Hãy thử lại." }
            finally { busy = false }
        }
    }) { Text(if (busy) "Đang gửi…" else "Gửi báo cáo") } }, dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Hủy") } })
}

@Composable
fun SavedCooksnapsScreen(nav: AppNavigator) {
    Column(Modifier.fillMaxSize()) { BepTopBar("Cooksnap đã lưu", nav::popBack); CommunityFeedContent(nav, FeedSpec(FeedKind.SAVED), Modifier.weight(1f)) }
}

@Composable
fun AuthorCooksnapsScreen(nav: AppNavigator, id: String, name: String) {
    PublicUserProfileScreen(nav, id, name)
}

@Composable
fun SocialSettingsScreen(nav: AppNavigator) {
    val social by nav.social.context.collectAsStateWithLifecycle()
    val busy by nav.social.busy.collectAsStateWithLifecycle()
    var blockedTab by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        BepTopBar("Quản lý cộng đồng", nav::popBack)
        Row(Modifier.padding(horizontal = ScreenPadding), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !blockedTab, onClick = { blockedTab = false }, label = { Text("Đang theo dõi") })
            FilterChip(selected = blockedTab, onClick = { blockedTab = true }, label = { Text("Đã chặn") })
        }
        LazyColumn(contentPadding = PaddingValues(ScreenPadding)) {
            val people = if (blockedTab) social.blocked else social.following
            if (!social.ready && social.error == null) item { CircularProgressIndicator() }
            social.error?.let { item { Text(it, color = BepColors.Error) } }
            items(people, key = { it.id }) { person -> Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(person.displayName, modifier = Modifier.weight(1f).clickable { nav.openAuthor(person.id, person.displayName) })
                TextButton(enabled = "person:${person.id}" !in busy, onClick = {
                    if (blockedTab) nav.social.unblock(person.id) else nav.social.follow(person.id, person.displayName, false)
                }) { Text(if (blockedTab) "Bỏ chặn" else "Bỏ theo dõi") }
            } }
            if (social.ready && people.isEmpty()) item { EmptyState(if (blockedTab) "Bạn chưa chặn tài khoản nào." else "Bạn chưa theo dõi ai.") }
        }
    }
}
