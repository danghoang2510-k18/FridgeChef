package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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
import com.example.data.model.AdminContributor
import com.example.data.model.AdminDayPoint
import com.example.data.model.AdminReportItem
import com.example.data.model.AdminStats
import com.example.data.model.AdminUser
import com.example.data.model.CommunityPost
import com.example.data.model.ReportStatus
import com.example.data.model.ReportTarget
import com.example.data.model.UiState
import com.example.data.model.UserRecipe
import com.example.data.model.reportReasonLabel
import com.example.data.repository.PostComment
import com.example.ui.components.BepCard
import com.example.ui.components.BepFilterChip
import com.example.ui.components.BepTopBar
import com.example.ui.components.EmptyState
import com.example.ui.components.ScreenPadding
import com.example.ui.navigation.AppNavigator
import com.example.ui.theme.BepColors
import com.example.ui.viewmodel.AdminViewModel
import com.example.ui.viewmodel.AdminViewModelFactory
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToInt

/** Hộp thoại xác nhận dùng chung cho các thao tác không hoàn tác được. */
internal data class AdminConfirm(val title: String, val text: String, val confirmLabel: String, val action: () -> Unit)

/** Thứ tự và tên tab giống thanh bên của web admin. */
internal enum class AdminTab(val title: String) {
    OVERVIEW("Tổng quan"), USERS("Người dùng"), RECIPES("Công thức"),
    COOKSNAPS("Cooksnap"), REPORTS("Báo cáo"), ADMINS("Quản trị viên")
}

/** Những thao tác các tab và bảng chi tiết dùng chung, để chỗ nào cũng hỏi xác nhận giống nhau. */
internal class AdminActions(
    val nav: AppNavigator,
    val admin: AdminViewModel,
    val myUid: String,
    val confirm: (AdminConfirm) -> Unit,
    val openPost: (String) -> Unit,
    val openRecipe: (String) -> Unit,
    val openUser: (String) -> Unit
) {
    fun dismissReport(item: AdminReportItem) = admin.resolveReport(item, "rejected", deleteTarget = false)

    /** Nội dung đã bị xóa từ trước: chỉ còn việc đóng phiếu. */
    fun closeReport(item: AdminReportItem) = admin.resolveReport(item, "resolved", deleteTarget = false)

    fun deleteReported(item: AdminReportItem) {
        val isRecipe = item.target == ReportTarget.RECIPE
        confirm(
            AdminConfirm(
                if (isRecipe) "Xóa công thức bị báo cáo?" else "Xóa bài bị báo cáo?",
                if (isRecipe) "Công thức sẽ bị xóa vĩnh viễn khỏi danh mục công khai và phiếu báo cáo được lưu lại với trạng thái đã xử lý."
                else "Bài đăng sẽ bị xóa vĩnh viễn và phiếu báo cáo được lưu lại với trạng thái đã xử lý.",
                if (isRecipe) "Xóa công thức" else "Xóa bài"
            ) { admin.resolveReport(item, "resolved", deleteTarget = true) }
        )
    }

    fun deletePost(post: CommunityPost) = confirm(
        AdminConfirm(
            "Xóa bài đăng?", "Bài của ${post.authorName.ifBlank { "người dùng" }} sẽ bị xóa vĩnh viễn.", "Xóa bài"
        ) { admin.deletePost(post.id) }
    )

    fun deleteRecipe(recipe: UserRecipe) = confirm(
        AdminConfirm(
            "Xóa công thức “${recipe.title}”?", "Công thức sẽ bị gỡ vĩnh viễn khỏi danh mục công khai.", "Xóa công thức"
        ) { admin.deleteRecipe(recipe.id) }
    )

    fun deleteComment(postId: String, comment: PostComment) = confirm(
        AdminConfirm(
            "Xóa bình luận?", "Bình luận của ${comment.authorName.ifBlank { "người dùng" }} sẽ bị xóa vĩnh viễn.", "Xóa"
        ) { admin.deleteComment(postId, comment.id) }
    )

    fun toggleBan(user: AdminUser) {
        val action = if (user.banned) "Mở khóa" else "Khóa"
        val name = user.displayName.ifBlank { "Người dùng" }
        confirm(
            AdminConfirm(
                "$action tài khoản “$name”?",
                if (user.banned) "$name sẽ dùng lại app bình thường."
                else "$name sẽ không thể đăng bài, bình luận hay chỉnh sửa dữ liệu.",
                action
            ) { admin.setBanned(user, !user.banned) }
        )
    }

    fun grantAdmin(userId: String, email: String, displayName: String) = confirm(
        AdminConfirm(
            "Cấp quyền quản trị?",
            "${displayName.ifBlank { userId }} sẽ xem được báo cáo, xóa nội dung và quản lý người dùng.",
            "Cấp quyền"
        ) { admin.grantAdmin(userId, email, displayName) }
    )

    fun revokeAdmin(userId: String, name: String) = confirm(
        AdminConfirm(
            "Gỡ quyền quản trị?", "${name.ifBlank { userId }} sẽ trở thành người dùng thường.", "Gỡ quyền"
        ) { admin.revokeAdmin(userId) }
    )
}

/**
 * Trang quản trị: các tab dùng chung một AdminViewModel.
 * Dữ liệu lắng nghe realtime nên thay đổi từ web admin hiện ngay ở đây.
 */
@Composable
fun AdminScreen(nav: AppNavigator) {
    val isAdmin by nav.viewModel.isAdmin.collectAsStateWithLifecycle()
    if (!isAdmin) {
        Column(Modifier.fillMaxSize().background(BepColors.Background)) {
            BepTopBar("Quản trị", nav::popBack)
            EmptyState("Tài khoản này không có quyền quản trị.")
        }
        return
    }

    val myUid = nav.viewModel.uid
    val admin: AdminViewModel = viewModel(
        key = "admin_$myUid",
        factory = AdminViewModelFactory(nav.viewModel.getApplication(), myUid)
    )
    val reports by admin.reports.collectAsStateWithLifecycle()
    val posts by admin.posts.collectAsStateWithLifecycle()
    val olderPosts by admin.olderPosts.collectAsStateWithLifecycle()
    val recipes by admin.recipes.collectAsStateWithLifecycle()
    val users by admin.users.collectAsStateWithLifecycle()
    val admins by admin.admins.collectAsStateWithLifecycle()
    val stats by admin.stats.collectAsStateWithLifecycle()
    val busy by admin.busy.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableStateOf(AdminTab.OVERVIEW) }
    var confirm by remember { mutableStateOf<AdminConfirm?>(null) }
    var openPostId by rememberSaveable { mutableStateOf<String?>(null) }
    var openRecipeId by rememberSaveable { mutableStateOf<String?>(null) }
    var openUserId by rememberSaveable { mutableStateOf<String?>(null) }
    val tabStates = rememberSaveableStateHolder()

    val actions = remember(nav, admin) {
        AdminActions(
            nav, admin, myUid,
            confirm = { confirm = it },
            openPost = { openPostId = it },
            openRecipe = { openRecipeId = it },
            openUser = { openUserId = it }
        )
    }

    LaunchedEffect(admin) { admin.messages.collect { nav.showMessage(it) } }

    val allReports = reports.dataOrEmpty()
    val pendingPosts = allReports.count { it.isPending && it.target == ReportTarget.COOKSNAP }
    val pendingRecipes = allReports.count { it.isPending && it.target == ReportTarget.RECIPE }

    Column(Modifier.fillMaxSize().background(BepColors.Background)) {
        BepTopBar("Quản trị", nav::popBack)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = ScreenPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AdminTab.entries.forEach { item ->
                val badge = when (item) {
                    AdminTab.RECIPES -> pendingRecipes
                    AdminTab.COOKSNAPS -> pendingPosts
                    AdminTab.REPORTS -> pendingPosts + pendingRecipes
                    else -> 0
                }
                FilterChip(
                    selected = tab == item,
                    onClick = { tab = item },
                    label = { Text(if (badge > 0) "${item.title} ($badge)" else item.title) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        // Giữ lại ô tìm kiếm, bộ lọc và vị trí cuộn của từng tab khi chuyển qua lại
        tabStates.SaveableStateProvider(tab.name) {
            when (tab) {
                AdminTab.OVERVIEW -> OverviewTab(stats, actions, onOpenTab = { tab = it })
                AdminTab.USERS -> UsersTab(users, admins, allReports, busy, actions)
                AdminTab.RECIPES -> RecipesTab(recipes, allReports, busy, actions)
                AdminTab.COOKSNAPS -> CooksnapsTab(posts, reports, busy, actions)
                AdminTab.REPORTS -> ReportsTab(reports, busy, actions)
                AdminTab.ADMINS -> AdminsTab(admins, busy, actions, onOpenUsers = { tab = AdminTab.USERS })
            }
        }
    }

    val userList = users.dataOrEmpty()
    val postList = posts.dataOrEmpty()
    val recipeList = recipes.dataOrEmpty()

    // Nội dung bị xóa thì không còn tìm thấy ở đây nữa, bảng chi tiết tự đóng
    userList.firstOrNull { it.id == openUserId }?.let { user ->
        UserSheet(
            user, recipeList.filter { it.userId == user.id }, postList.filter { it.userId == user.id },
            allReports.count { it.ownerId == user.id }, busy, actions, onDismiss = { openUserId = null }
        )
    }
    recipeList.firstOrNull { it.id == openRecipeId }?.let { recipe ->
        RecipeSheet(
            recipe, allReports.filter { it.target == ReportTarget.RECIPE && it.targetId == recipe.id },
            busy, actions, onDismiss = { openRecipeId = null }
        )
    }
    openPostId?.let { id -> postList.firstOrNull { it.id == id } ?: olderPosts[id] }?.let { post ->
        CooksnapSheet(
            post, userList.firstOrNull { it.id == post.userId },
            allReports.filter { it.target == ReportTarget.COOKSNAP && it.targetId == post.id },
            busy, actions, onDismiss = { openPostId = null }
        )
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

/** Giống trang Tổng quan của web admin: 4 thẻ số liệu, biểu đồ, báo cáo mới, nguồn công thức, thành viên tích cực. */
@Composable
private fun OverviewTab(state: UiState<AdminStats>, actions: AdminActions, onOpenTab: (AdminTab) -> Unit) = AdminList {
    when (state) {
        is UiState.Success -> {
            val s = state.data
            item(key = "ov_kpi") { KpiGrid(s, onOpenTab) }
            item(key = "ov_growth") { GrowthCard(s.last7Days) }
            item(key = "ov_category") { CategoryCard(s.categories) }
            item(key = "ov_reports") { RecentReportsCard(s.recentPending, actions, onOpenTab) }
            item(key = "ov_sources") { SourceCard(s.sources) }
            item(key = "ov_top") { ContributorsCard(s.topContributors, actions) }
        }
        is UiState.Error -> item { Text(state.message, color = BepColors.Error) }
        else -> item {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
    }
}

@Composable
private fun KpiGrid(s: AdminStats, onOpenTab: (AdminTab) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiCard(
                "Tổng người dùng", s.usersCount.toString(),
                if (s.bannedCount > 0) "${s.bannedCount} tài khoản đang bị khóa" else "Không có tài khoản bị khóa",
                BepColors.Primary, Modifier.weight(1f)
            ) { onOpenTab(AdminTab.USERS) }
            KpiCard(
                "Công thức công khai", s.publicRecipesCount.toString(), "${s.userRecipesCount} do người dùng tạo",
                BepColors.Secondary, Modifier.weight(1f)
            ) { onOpenTab(AdminTab.RECIPES) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiCard(
                "Bài Cooksnap", if (s.postsCapped) "${s.postsCount}+" else s.postsCount.toString(),
                if (s.postsCapped) "Chỉ đếm 100 bài mới nhất" else "Trong cộng đồng",
                BepColors.Tertiary, Modifier.weight(1f)
            ) { onOpenTab(AdminTab.COOKSNAPS) }
            KpiCard(
                "Báo cáo chờ xử lý", (s.pendingPostReports + s.pendingRecipeReports).toString(),
                "${s.pendingPostReports} bài · ${s.pendingRecipeReports} công thức",
                BepColors.Error, Modifier.weight(1f)
            ) { onOpenTab(AdminTab.REPORTS) }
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
private fun RecentReportsCard(reports: List<AdminReportItem>, actions: AdminActions, onOpenTab: (AdminTab) -> Unit) {
    BepCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Báo cáo mới cần duyệt", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton({ onOpenTab(AdminTab.REPORTS) }) { Text("Xem tất cả") }
            }
            if (reports.isEmpty()) {
                Text("Không có báo cáo nào đang chờ.", style = MaterialTheme.typography.bodySmall, color = BepColors.TextSecondary)
            }
            reports.forEach { r ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(reportReasonLabel(r.report.reason), style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${r.target.label}: ${r.title}",
                            style = MaterialTheme.typography.bodySmall, color = BepColors.OnSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "Báo bởi ${r.reporterName} · ${formatTime(r.report.createdAt)}",
                            style = MaterialTheme.typography.labelSmall, color = BepColors.TextSecondary
                        )
                    }
                    TextButton({
                        if (r.targetExists) actions.openTarget(r) else onOpenTab(AdminTab.REPORTS)
                    }) { Text("Xử lý") }
                }
            }
        }
    }
}

@Composable
private fun SourceCard(sources: List<Pair<String, Int>>) {
    BepCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Nguồn công thức", style = MaterialTheme.typography.titleMedium)
            val total = sources.sumOf { it.second }
            sources.forEachIndexed { i, (name, count) ->
                val fraction = if (total == 0) 0f else count.toFloat() / total
                Column {
                    Row {
                        Text(name, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                        Text("$count (${(fraction * 100).roundToInt()}%)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(BepColors.SurfaceContainer)) {
                        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(CategoryColors[i % CategoryColors.size]))
                    }
                }
            }
        }
    }
}

@Composable
private fun ContributorsCard(people: List<AdminContributor>, actions: AdminActions) {
    BepCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("Thành viên tích cực nhất", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            if (people.isEmpty()) {
                Text("Chưa có ai đăng bài.", style = MaterialTheme.typography.bodySmall, color = BepColors.TextSecondary)
            }
            people.forEach { p ->
                Row(
                    Modifier.fillMaxWidth().clickable { actions.openUser(p.userId) }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(p.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${p.recipes} công thức · ${p.cooksnaps} Cooksnap", style = MaterialTheme.typography.labelSmall, color = BepColors.TextSecondary)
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

// ---------- Thành phần dùng chung ----------

internal val ReportTarget.label: String get() = if (this == ReportTarget.RECIPE) "Công thức" else "Cooksnap"

internal fun AdminActions.openTarget(item: AdminReportItem) =
    if (item.target == ReportTarget.RECIPE) openRecipe(item.targetId) else openPost(item.targetId)

internal fun <T> UiState<List<T>>.dataOrEmpty(): List<T> = (this as? UiState.Success)?.data.orEmpty()

@Composable
internal fun AdminList(content: LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
internal fun AdminSearchField(value: String, onChange: (String) -> Unit, hint: String) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(),
        placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true, shape = RoundedCornerShape(16.dp)
    )
}

/** Một hàng nút chọn; mỗi lựa chọn là cặp (giá trị, nhãn hiển thị). */
@Composable
internal fun AdminFilterRow(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) -> BepFilterChip(label, value == selected, { onSelect(value) }) }
    }
}

/** Hiện loading / lỗi / danh sách rỗng giống nhau cho mọi tab. */
internal fun <T> LazyListScope.stateContent(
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
internal fun StatusBadge(status: ReportStatus) = when (status) {
    ReportStatus.RESOLVED -> SmallBadge("Đã xử lý", BepColors.Secondary, BepColors.SecondaryLight)
    ReportStatus.DISMISSED -> SmallBadge("Đã bỏ qua", BepColors.TextSecondary, BepColors.SurfaceContainer)
    ReportStatus.PENDING -> SmallBadge("Chờ xử lý", BepColors.Tertiary, BepColors.TertiaryFixed)
}

@Composable
internal fun SmallBadge(text: String, color: Color, background: Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = color,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(background).padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

internal fun formatTime(ts: Timestamp?): String =
    ts?.toDate()?.let { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("vi", "VN")).format(it) } ?: "--"
