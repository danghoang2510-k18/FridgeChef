package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.AdminDayPoint
import com.example.data.model.AdminMember
import com.example.data.model.AdminReport
import com.example.data.model.AdminStats
import com.example.data.model.AdminUser
import com.example.data.model.CommunityPost
import com.example.data.model.UiState
import com.example.data.model.isPending
import com.example.data.model.reportReasonLabel
import com.example.data.repository.AdminRepository
import com.example.ui.components.BepCard
import com.example.ui.components.BepTopBar
import com.example.ui.components.EmptyState
import com.example.ui.components.RecipeImage
import com.example.ui.components.ScreenPadding
import com.example.ui.navigation.AppNavigator
import com.example.ui.theme.BepColors
import com.example.ui.viewmodel.AdminViewModel
import com.example.ui.viewmodel.AdminViewModelFactory
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

/** Hộp thoại xác nhận dùng chung cho các thao tác không hoàn tác được. */
private data class AdminConfirm(val title: String, val text: String, val confirmLabel: String, val action: () -> Unit)

private val adminTabs = listOf("Tổng quan", "Báo cáo", "Bài đăng", "Người dùng", "Quản trị viên")

/**
 * Trang quản trị: 5 tab dùng chung một AdminViewModel.
 * Dữ liệu lắng nghe realtime nên thay đổi từ web admin hiện ngay ở đây và ngược lại.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminScreen(nav: AppNavigator) {
    val isAdmin by nav.viewModel.isAdmin.collectAsStateWithLifecycle()
    val myUid = nav.viewModel.uid
    val admin: AdminViewModel = viewModel(
        key = "admin_$myUid",
        factory = AdminViewModelFactory(nav.viewModel.getApplication(), myUid)
    )
    val reports by admin.reports.collectAsStateWithLifecycle()
    val posts by admin.posts.collectAsStateWithLifecycle()
    val users by admin.users.collectAsStateWithLifecycle()
    val admins by admin.admins.collectAsStateWithLifecycle()
    val stats by admin.stats.collectAsStateWithLifecycle()
    val busy by admin.busy.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf<AdminConfirm?>(null) }

    LaunchedEffect(admin) { admin.messages.collect { nav.showMessage(it) } }

    Column(Modifier.fillMaxSize().background(BepColors.Background)) {
        BepTopBar("Quản trị", nav::popBack)

        if (!isAdmin) {
            EmptyState("Tài khoản này không có quyền quản trị.")
            return@Column
        }

        val pendingCount = (reports as? UiState.Success)?.data?.count { it.isPending() } ?: 0
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = ScreenPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            adminTabs.forEachIndexed { index, title ->
                FilterChip(
                    selected = tab == index,
                    onClick = { tab = index },
                    label = { Text(if (index == 1 && pendingCount > 0) "$title ($pendingCount)" else title) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (tab) {
                0 -> overviewTab(stats, onOpenTab = { tab = it })
                1 -> reportsTab(reports, busy, nav,
                    onReject = { r -> admin.resolveReport(r, status = "rejected", deletePost = false) },
                    onDelete = { r ->
                        confirm = AdminConfirm(
                            "Xóa bài bị báo cáo?",
                            "Bài đăng sẽ bị xóa vĩnh viễn và báo cáo được đánh dấu đã xử lý.",
                            "Xóa bài"
                        ) { admin.resolveReport(r, status = "resolved", deletePost = true) }
                    })
                2 -> postsTab(posts, admin, busy, nav) { post ->
                    confirm = AdminConfirm(
                        "Xóa bài đăng?",
                        "Bài của ${post.authorName.ifBlank { "người dùng" }} sẽ bị xóa vĩnh viễn.",
                        "Xóa"
                    ) { admin.deletePost(post.id) }
                }
                3 -> usersTab(users, admins, admin, busy, myUid, nav,
                    onToggleBan = { u ->
                        val action = if (u.banned) "Mở khóa" else "Khóa"
                        confirm = AdminConfirm(
                            "$action tài khoản?",
                            if (u.banned) "${u.displayName} sẽ dùng lại app bình thường."
                            else "${u.displayName} sẽ không thể đăng bài, bình luận hay chỉnh sửa dữ liệu.",
                            action
                        ) { admin.setBanned(u, !u.banned) }
                    },
                    onToggleAdmin = { u, isMemberAdmin ->
                        confirm = if (isMemberAdmin) AdminConfirm(
                            "Gỡ quyền quản trị?", "${u.displayName} sẽ trở thành người dùng thường.", "Gỡ quyền"
                        ) { admin.revokeAdmin(u.id) }
                        else AdminConfirm(
                            "Cấp quyền quản trị?", "${u.displayName} sẽ xem được báo cáo, xóa bài và quản lý người dùng.", "Cấp quyền"
                        ) { admin.grantAdmin(u) }
                    })
                else -> adminsTab(admins, busy, myUid) { m ->
                    confirm = AdminConfirm(
                        "Gỡ quyền quản trị?", "${m.displayName.ifBlank { m.email }} sẽ trở thành người dùng thường.", "Gỡ quyền"
                    ) { admin.revokeAdmin(m.id) }
                }
            }
        }
    }

    confirm?.let { c ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(c.title) },
            text = { Text(c.text) },
            confirmButton = {
                TextButton(onClick = { confirm = null; c.action() }) { Text(c.confirmLabel, color = BepColors.Error) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = null }) { Text("Hủy", color = BepColors.TextSecondary) }
            }
        )
    }
}

// ---------- Tab Tổng quan ----------

private val CooksnapColor = BepColors.Primary
private val RecipeColor = BepColors.Secondary
private val CategoryColors = listOf(
    Color(0xFFA23F09), Color(0xFF366945), Color(0xFF845400), Color(0xFF4F5D75), Color(0xFF8F4F3F)
)

/** Giống trang Tổng quan của web admin: 4 thẻ số liệu, 2 biểu đồ, báo cáo mới cần duyệt. */
private fun LazyListScope.overviewTab(state: UiState<AdminStats>, onOpenTab: (Int) -> Unit) {
    when (state) {
        is UiState.Success -> {
            val s = state.data
            item(key = "ov_kpi") { KpiGrid(s, onOpenTab) }
            item(key = "ov_growth") { GrowthCard(s.last7Days) }
            item(key = "ov_category") { CategoryCard(s.categories) }
            item(key = "ov_reports") { RecentReportsCard(s.recentPending, onOpenTab) }
        }
        is UiState.Error -> item { Text(state.message, color = BepColors.Error) }
        else -> item {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
    }
}

@Composable
private fun KpiGrid(s: AdminStats, onOpenTab: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiCard(
                "Tổng người dùng", s.usersCount.toString(),
                if (s.bannedCount > 0) "${s.bannedCount} tài khoản đang bị khóa" else "Không có tài khoản bị khóa",
                BepColors.Primary, Modifier.weight(1f)
            ) { onOpenTab(3) }
            KpiCard(
                "Công thức công khai", s.publicRecipesCount.toString(), "Đang hiện ở Khám phá",
                BepColors.Secondary, Modifier.weight(1f), onClick = null
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiCard(
                "Bài Cooksnap", if (s.postsCapped) "${s.postsCount}+" else s.postsCount.toString(),
                if (s.postsCapped) "Chỉ đếm 100 bài mới nhất" else "Trong cộng đồng",
                BepColors.Tertiary, Modifier.weight(1f)
            ) { onOpenTab(2) }
            KpiCard(
                "Báo cáo chờ xử lý", (s.pendingPostReports + s.pendingRecipeReports).toString(),
                "${s.pendingPostReports} bài · ${s.pendingRecipeReports} công thức",
                BepColors.Error, Modifier.weight(1f)
            ) { onOpenTab(1) }
        }
    }
}

@Composable
private fun KpiCard(
    label: String,
    value: String,
    note: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)?
) {
    BepCard(modifier, onClick = onClick) {
        Column(Modifier.padding(14.dp)) {
            Box(Modifier.size(width = 24.dp, height = 4.dp).clip(RoundedCornerShape(50)).background(accent))
            Spacer(Modifier.height(8.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = BepColors.OnSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(note, style = MaterialTheme.typography.labelSmall, color = BepColors.TextSecondary, maxLines = 2)
        }
    }
}

@Composable
private fun GrowthCard(days: List<AdminDayPoint>) {
    BepCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("Nội dung mới 7 ngày gần nhất", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            val maxValue = (days.maxOfOrNull { maxOf(it.cooksnaps, it.recipes) } ?: 0).coerceAtLeast(1)
            Canvas(Modifier.fillMaxWidth().height(150.dp)) {
                // Đường nền ở đáy biểu đồ
                drawLine(BepColors.SurfaceContainer, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 2f)
                if (days.isEmpty()) return@Canvas
                val slot = size.width / days.size
                val barWidth = slot * 0.3f
                val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                days.forEachIndexed { i, day ->
                    val center = i * slot + slot / 2
                    listOf(day.cooksnaps to CooksnapColor, day.recipes to RecipeColor).forEachIndexed { j, (value, color) ->
                        if (value == 0) return@forEachIndexed
                        val h = size.height * value / maxValue
                        val left = center - barWidth + j * barWidth + 1.dp.toPx()
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(left, size.height - h),
                            size = Size(barWidth - 2.dp.toPx(), h),
                            cornerRadius = radius
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth()) {
                days.forEach {
                    Text(
                        it.label, Modifier.weight(1f), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall, color = BepColors.TextSecondary
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                LegendDot(CooksnapColor, "Cooksnap (${days.sumOf { it.cooksnaps }})")
                LegendDot(RecipeColor, "Công thức (${days.sumOf { it.recipes }})")
            }
        }
    }
}

@Composable
private fun CategoryCard(categories: List<Pair<String, Int>>) {
    BepCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("Phân bố danh mục món", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            val total = categories.sumOf { it.second }
            if (total == 0) {
                Text("Chưa có công thức công khai nào.", style = MaterialTheme.typography.bodySmall, color = BepColors.TextSecondary)
                return@Column
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(120.dp)) {
                    val stroke = 22.dp.toPx()
                    val inset = stroke / 2
                    var start = -90f
                    categories.forEachIndexed { i, (_, count) ->
                        if (count == 0) return@forEachIndexed
                        val sweep = 360f * count / total
                        drawArc(
                            color = CategoryColors[i % CategoryColors.size],
                            startAngle = start, sweepAngle = sweep, useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = Size(size.width - stroke, size.height - stroke),
                            style = Stroke(width = stroke)
                        )
                        start += sweep
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.forEachIndexed { i, (name, count) ->
                        val percent = count * 100 / total
                        LegendDot(CategoryColors[i % CategoryColors.size], "$name: $count ($percent%)")
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentReportsCard(reports: List<AdminReport>, onOpenTab: (Int) -> Unit) {
    BepCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Báo cáo mới cần duyệt", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton({ onOpenTab(1) }) { Text("Xem tất cả") }
            }
            if (reports.isEmpty()) {
                Text("Không có báo cáo nào đang chờ.", style = MaterialTheme.typography.bodySmall, color = BepColors.TextSecondary)
            }
            reports.forEach { r ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(reportReasonLabel(r.reason), style = MaterialTheme.typography.titleSmall)
                        Text(
                            r.captionSnapshot.ifBlank { "(Bài không có chú thích)" },
                            style = MaterialTheme.typography.bodySmall, color = BepColors.OnSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Text(formatTime(r.createdAt), style = MaterialTheme.typography.labelSmall, color = BepColors.TextSecondary)
                    }
                    StatusBadge(r.status)
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(color))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}

// ---------- Tab Báo cáo ----------

private fun LazyListScope.reportsTab(
    state: UiState<List<AdminReport>>,
    busy: Set<String>,
    nav: AppNavigator,
    onReject: (AdminReport) -> Unit,
    onDelete: (AdminReport) -> Unit
) = stateContent(state, "Chưa có báo cáo nào.") { list ->
    val sorted = list.sortedWith(compareBy<AdminReport> { !it.isPending() }.thenByDescending { it.createdAt?.seconds ?: 0L })
    items(sorted, key = { it.id }) { r ->
        BepCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(reportReasonLabel(r.reason), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    StatusBadge(r.status)
                }
                Text(formatTime(r.createdAt), style = MaterialTheme.typography.bodySmall, color = BepColors.TextSecondary)
                if (r.details.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text("Ghi chú của người báo cáo: ${r.details}", style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(10.dp))
                Row {
                    if (r.imageSnapshot.isNotBlank()) {
                        RecipeImage(r.imageSnapshot, Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)))
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(
                        r.captionSnapshot.ifBlank { "(Bài không có chú thích)" },
                        style = MaterialTheme.typography.bodyMedium, color = BepColors.OnSurfaceVariant,
                        maxLines = 4, overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton({ nav.openPost(r.postId) }) { Text("Xem bài") }
                    if (r.isPending()) {
                        val working = r.id in busy
                        TextButton(enabled = !working, onClick = { onReject(r) }) { Text("Bỏ qua") }
                        TextButton(enabled = !working, onClick = { onDelete(r) }) { Text("Xóa bài", color = BepColors.Error) }
                    }
                }
            }
        }
    }
}

// ---------- Tab Bài đăng ----------

private fun LazyListScope.postsTab(
    state: UiState<List<CommunityPost>>,
    admin: AdminViewModel,
    busy: Set<String>,
    nav: AppNavigator,
    onDelete: (CommunityPost) -> Unit
) = stateContent(state, "Chưa có bài đăng nào.") { list ->
    items(list, key = { it.id }) { post ->
        val commentCounts by admin.commentCounts.collectAsStateWithLifecycle()
        LaunchedEffect(post.id) { admin.loadCommentCount(post.id) }
        val comments = commentCounts[post.id]?.let { if (it >= AdminRepository.COMMENT_COUNT_LIMIT) "$it+" else "$it" } ?: "—"
        BepCard(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                RecipeImage(post.imageKey, Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(post.authorName.ifBlank { "Người dùng" }, style = MaterialTheme.typography.titleSmall)
                    Text(post.caption, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${formatTime(post.createdAt)} · ${post.likesCount} thích · $comments bình luận",
                        style = MaterialTheme.typography.labelSmall, color = BepColors.TextSecondary
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    TextButton({ nav.openPost(post.id) }) { Text("Xem") }
                    TextButton(enabled = post.id !in busy, onClick = { onDelete(post) }) { Text("Xóa", color = BepColors.Error) }
                }
            }
        }
    }
}

// ---------- Tab Người dùng ----------

private fun LazyListScope.usersTab(
    state: UiState<List<AdminUser>>,
    adminsState: UiState<List<AdminMember>>,
    admin: AdminViewModel,
    busy: Set<String>,
    myUid: String,
    nav: AppNavigator,
    onToggleBan: (AdminUser) -> Unit,
    onToggleAdmin: (AdminUser, Boolean) -> Unit
) {
    val adminIds = (adminsState as? UiState.Success)?.data?.map { it.id }?.toSet().orEmpty()
    item(key = "users_search") { UsersTabHint() }
    stateContent(state, "Chưa có người dùng nào.") { list ->
        items(list, key = { it.id }) { u ->
            val userCounts by admin.userCounts.collectAsStateWithLifecycle()
            LaunchedEffect(u.id) { admin.loadUserCounts(u.id) }
            val counts = userCounts[u.id]
            val isMe = u.id == myUid
            val isMemberAdmin = u.id in adminIds
            val working = "user:${u.id}" in busy
            BepCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            u.displayName.ifBlank { "Người dùng" } + if (isMe) " (bạn)" else "",
                            style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f)
                        )
                        if (isMemberAdmin) SmallBadge("Admin", BepColors.Secondary, BepColors.SecondaryLight)
                        if (u.banned) { Spacer(Modifier.width(6.dp)); SmallBadge("Đã khóa", BepColors.Error, BepColors.ErrorContainer) }
                    }
                    Text(
                        "${counts?.recipes ?: "—"} công thức công khai · ${counts?.cooksnaps ?: "—"} Cooksnap · tham gia ${formatTime(u.createdAt)}",
                        style = MaterialTheme.typography.labelSmall, color = BepColors.TextSecondary
                    )
                    Text("UID: ${u.id}", style = MaterialTheme.typography.labelSmall, color = BepColors.TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton({ nav.openAuthor(u.id, u.displayName.ifBlank { "Người dùng" }) }) { Text("Trang cá nhân") }
                        if (!isMe) {
                            TextButton(enabled = !working, onClick = { onToggleBan(u) }) {
                                Text(if (u.banned) "Mở khóa" else "Khóa", color = if (u.banned) BepColors.Secondary else BepColors.Error)
                            }
                            TextButton(enabled = !working, onClick = { onToggleAdmin(u, isMemberAdmin) }) {
                                Text(if (isMemberAdmin) "Gỡ admin" else "Cấp admin")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UsersTabHint() {
    Text(
        "Khóa tài khoản chặn người đó ghi dữ liệu. Không thể tự khóa hoặc tự gỡ quyền của chính mình.",
        style = MaterialTheme.typography.bodySmall, color = BepColors.TextSecondary
    )
}

// ---------- Tab Quản trị viên ----------

private fun LazyListScope.adminsTab(
    state: UiState<List<AdminMember>>,
    busy: Set<String>,
    myUid: String,
    onRevoke: (AdminMember) -> Unit
) {
    item(key = "admins_hint") {
        Text(
            "Muốn cấp quyền cho ai, vào tab Người dùng và bấm \"Cấp admin\".",
            style = MaterialTheme.typography.bodySmall, color = BepColors.TextSecondary
        )
    }
    stateContent(state, "Chưa có quản trị viên.") { list ->
        items(list, key = { it.id }) { m ->
            BepCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(m.displayName.ifBlank { "Quản trị viên" } + if (m.id == myUid) " (bạn)" else "", style = MaterialTheme.typography.titleSmall)
                        if (m.email.isNotBlank()) Text(m.email, style = MaterialTheme.typography.bodySmall)
                        Text("Từ ${formatTime(m.createdAt)}", style = MaterialTheme.typography.labelSmall, color = BepColors.TextSecondary)
                    }
                    if (m.id != myUid) {
                        TextButton(enabled = "user:${m.id}" !in busy, onClick = { onRevoke(m) }) { Text("Gỡ quyền", color = BepColors.Error) }
                    }
                }
            }
        }
    }
}

// ---------- Thành phần dùng chung ----------

/** Hiện loading / lỗi / danh sách rỗng giống nhau cho mọi tab. */
private fun <T> LazyListScope.stateContent(
    state: UiState<List<T>>,
    emptyText: String,
    content: LazyListScope.(List<T>) -> Unit
) {
    when (state) {
        is UiState.Success -> if (state.data.isEmpty()) item { EmptyState(emptyText) } else content(state.data)
        is UiState.Error -> item { Text(state.message, color = BepColors.Error) }
        else -> item {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
    }
}

@Composable
private fun StatusBadge(status: String) = when (status.trim().lowercase()) {
    "resolved" -> SmallBadge("Đã xử lý", BepColors.Secondary, BepColors.SecondaryLight)
    "rejected" -> SmallBadge("Đã bỏ qua", BepColors.TextSecondary, BepColors.SurfaceContainer)
    else -> SmallBadge("Chờ xử lý", BepColors.Tertiary, BepColors.TertiaryFixed)
}

@Composable
private fun SmallBadge(text: String, color: Color, background: Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = color,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(background).padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

private fun formatTime(ts: Timestamp?): String =
    ts?.toDate()?.let { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("vi", "VN")).format(it) } ?: "--"
