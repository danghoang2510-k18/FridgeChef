package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.*
import com.example.data.repository.*
import com.example.ui.components.*
import com.example.ui.navigation.AppNavigator
import com.example.ui.theme.BepColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Composable
fun PublicUserProfileScreen(nav: AppNavigator, uid: String, fallbackName: String) {
    val social by nav.social.context.collectAsStateWithLifecycle()
    val busy by nav.social.busy.collectAsStateWithLifecycle()
    if (!social.ready) {
        Column(Modifier.fillMaxSize()) {
            BepTopBar("Trang cá nhân", nav::popBack)
            if (social.error != null) { Text(social.error!!, Modifier.padding(ScreenPadding), color = BepColors.Error); TextButton(onClick = nav.social::retryContext) { Text("Thử lại") } }
            else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
        return
    }
    if (uid in social.blockedIds) {
        Column(Modifier.fillMaxSize()) {
            BepTopBar(fallbackName.ifBlank { "Trang cá nhân" }, nav::popBack)
            EmptyState("Bạn đã chặn tài khoản này.")
            TextButton(enabled = "person:$uid" !in busy, onClick = { nav.social.unblock(uid) }) { Text("Bỏ chặn") }
        }
        return
    }
    PublicProfileContent(nav, uid, fallbackName)
}

@Composable
private fun PublicProfileContent(nav: AppNavigator, uid: String, name: String) {
    val repository = remember { PublicProfileRepository(nav.viewModel.getApplication()) }
    val social by nav.social.context.collectAsStateWithLifecycle()
    val busy by nav.social.busy.collectAsStateWithLifecycle()
    var profileState by remember(uid) { mutableStateOf<UiState<PublicProfile>>(UiState.Loading) }
    var countsState by remember(uid) { mutableStateOf<UiState<PublicProfileCounts>>(UiState.Loading) }
    var retry by remember { mutableIntStateOf(0) }
    var statsRetry by remember { mutableIntStateOf(0) }
    var tab by rememberSaveable(uid) { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    LaunchedEffect(uid, retry) {
        profileState = UiState.Loading
        repository.observe(uid, name).catch { profileState = UiState.Error("Không xem được hồ sơ này. Hãy thử lại sau.") }
            .collect { profileState = UiState.Success(it) }
    }
    LaunchedEffect(uid, retry, statsRetry) {
        countsState = UiState.Loading
        try { countsState = UiState.Success(repository.counts(uid)) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { countsState = UiState.Error("Không tải được thống kê.") }
    }
    val profile = (profileState as? UiState.Success)?.data
    val counts = (countsState as? UiState.Success)?.data
    val following = social.following.any { it.id == uid }
    val own = uid == nav.social.uid
    val header: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().background(BepColors.Surface).padding(ScreenPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(80.dp).clip(CircleShape).background(BepColors.PrimaryFixed), contentAlignment = Alignment.Center) {
                    if (profile?.avatarUrl?.isNotBlank() == true) RecipeImage(profile.avatarUrl, Modifier.fillMaxSize())
                    else Text(profile?.displayName.orEmpty().take(1).uppercase(), style = MaterialTheme.typography.headlineMedium, color = BepColors.Primary)
                }
                Spacer(Modifier.width(16.dp))
                Text(profile?.displayName.orEmpty(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            }
            if (profile?.bio?.isNotBlank() == true) Text(profile.bio, style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth()) {
                ProfileCount(counts?.cooksnaps, "Cooksnap", Modifier.weight(1f)) { tab = 0 }
                ProfileCount(counts?.recipes, "Công thức công khai", Modifier.weight(1f)) { tab = 1 }
            }
            if (countsState is UiState.Error) TextButton(onClick = { statsRetry++ }) { Text("Tải lại thống kê") }
            if (!own) PrimaryButton(if (following) "Đang theo dõi" else "Theo dõi", enabled = "person:$uid" !in busy,
                onClick = { nav.social.follow(uid, profile?.displayName.orEmpty(), !following) }, modifier = Modifier.fillMaxWidth())
        }
        TabRow(selectedTabIndex = tab, containerColor = BepColors.Surface, contentColor = BepColors.Primary) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Cooksnap") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Công thức") })
        }
    }
    Column(Modifier.fillMaxSize().background(BepColors.Background)) {
        BepTopBar("Trang cá nhân", nav::popBack) {
            if (!own && profile != null) Box {
                IconButton(onClick = { menu = true }) { Text("⋯", style = MaterialTheme.typography.titleLarge) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, tonalElevation = 0.dp, shadowElevation = 0.dp) {
                    DropdownMenuItem(text = { Text("Chặn tài khoản", color = BepColors.Error) }, enabled = "person:$uid" !in busy,
                        onClick = { menu = false; confirmBlock = true })
                }
            }
        }
        when (val state = profileState) {
            is UiState.Loading, UiState.Idle -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is UiState.Error -> Column(Modifier.padding(ScreenPadding)) { Text(state.message, color = BepColors.Error); TextButton(onClick = { retry++ }) { Text("Thử lại") } }
            else -> if (tab == 0) CommunityFeedContent(nav, FeedSpec(FeedKind.AUTHOR, uid), Modifier.weight(1f), onRefreshExtra = { statsRetry++ }, header = header)
                else PublicRecipesContent(nav, uid, repository, Modifier.weight(1f), onRefresh = { statsRetry++ }, header = header)
        }
    }
    if (confirmBlock) AlertDialog(onDismissRequest = { confirmBlock = false }, title = { Text("Chặn ${profile?.displayName.orEmpty()}?") },
        text = { Text("Ẩn Cooksnap, bình luận và ngăn tương tác mới giữa hai bên.") },
        confirmButton = { TextButton(onClick = { confirmBlock = false; nav.social.block(uid, profile?.displayName.orEmpty()) }) { Text("Chặn", color = BepColors.Error) } },
        dismissButton = { TextButton(onClick = { confirmBlock = false }) { Text("Hủy") } })
}

@Composable
private fun ProfileCount(value: Long?, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clickable(onClick = onClick).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value?.toString() ?: "—", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelMedium, color = BepColors.TextSecondary)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PublicRecipesContent(nav: AppNavigator, uid: String, repository: PublicProfileRepository, modifier: Modifier, onRefresh: () -> Unit, header: @Composable () -> Unit) {
    val ownState by nav.viewModel.userRecipesState.collectAsStateWithLifecycle()
    val own = (ownState as? UiState.Success)?.data.orEmpty()
    var rows by remember(uid) { mutableStateOf<List<UserRecipe>>(emptyList()) }
    var cursor by remember(uid) { mutableStateOf<PublicRecipeCursor?>(null) }
    var initialized by remember(uid) { mutableStateOf(false) }
    var loading by remember(uid) { mutableStateOf(false) }
    var hasMore by remember(uid) { mutableStateOf(true) }
    var error by remember(uid) { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    LaunchedEffect(uid, refresh) {
        loading = true; initialized = false; error = null
        try {
            val page = repository.recipes(uid, null)
            rows = page.recipes; cursor = page.cursor; hasMore = page.hasMore; initialized = true
        } catch (e: CancellationException) { throw e
        } catch (_: Exception) { error = "Không tải được công thức công khai."
        } finally { loading = false }
    }
    fun loadMore() {
        if (loading || !initialized || !hasMore || error != null) return
        loading = true
        scope.launch {
            try {
                val page = repository.recipes(uid, cursor)
                rows = (rows + page.recipes).distinctBy { it.id }; cursor = page.cursor; hasMore = page.hasMore
            } catch (e: CancellationException) { throw e
            } catch (_: Exception) { error = "Không tải được công thức. Hãy thử lại."
            } finally { loading = false }
        }
    }
    LaunchedEffect(list) {
        snapshotFlow { initialized && !loading && hasMore && error == null && (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= list.layoutInfo.totalItemsCount - 3 }
            .distinctUntilChanged().collect { if (it) loadMore() }
    }
    val visible = rows.mapNotNull { profileRecipeForViewer(it, own, nav.social.uid) }
    PullToRefreshBox(isRefreshing = loading && !initialized, onRefresh = { refresh++; onRefresh() }, modifier = modifier.fillMaxSize()) {
        LazyColumn(state = list, contentPadding = PaddingValues(bottom = 20.dp)) {
            item { header(); Spacer(Modifier.height(12.dp)) }
            recipeGrid(visible, nav::openRecipeDetail, nav.viewModel::toggleFavorite)
            item {
                Column(Modifier.fillMaxWidth().padding(ScreenPadding), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (loading && initialized) CircularProgressIndicator()
                    error?.let { Text(it, color = BepColors.Error); TextButton(onClick = { if (!initialized) refresh++ else { error = null; loadMore() } }) { Text("Thử lại") } }
                    if (initialized && !loading && visible.isEmpty() && error == null) Text("Chưa có công thức công khai.", color = BepColors.TextSecondary)
                    if (initialized && hasMore && !loading && error == null) TextButton(onClick = { loadMore() }) { Text("Xem thêm công thức") }
                }
            }
        }
    }
}
