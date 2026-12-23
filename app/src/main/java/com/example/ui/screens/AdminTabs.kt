package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AdminMember
import com.example.data.model.AdminReportItem
import com.example.data.model.AdminUser
import com.example.data.model.CommunityPost
import com.example.data.model.ReportStatus
import com.example.data.model.ReportTarget
import com.example.data.model.UiState
import com.example.data.model.UserRecipe
import com.example.data.model.reportReasonLabel
import com.example.data.repository.AdminRepository
import com.example.ui.components.BepCard
import com.example.ui.components.EmptyState
import com.example.ui.components.PrimaryButton
import com.example.ui.components.RecipeImage
import com.example.ui.theme.BepColors
import com.example.ui.viewmodel.CATEGORY_ORDER
import com.example.ui.viewmodel.SOURCE_LABELS
import com.example.ui.viewmodel.normalizeCategory
import com.example.ui.viewmodel.normalizeSource

private const val ALL = "all"

/** Chứa từ khóa ở một trong các trường, không phân biệt hoa thường. Từ khóa trống thì luôn khớp. */
internal fun matchesQuery(query: String, vararg fields: String): Boolean =
    query.trim().let { q -> q.isEmpty() || fields.any { it.contains(q, ignoreCase = true) } }

// ---------- Tab Người dùng ----------

@Composable
internal fun UsersTab(
    state: UiState<List<AdminUser>>,
    adminsState: UiState<List<AdminMember>>,
    reports: List<AdminReportItem>,
    busy: Set<String>,
    actions: AdminActions
) {
    var query by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf(ALL) }
    val userCounts by actions.admin.userCounts.collectAsStateWithLifecycle()
    val adminIds = adminsState.dataOrEmpty().map { it.id }.toSet()
    val reportCounts = remember(reports) { reports.groupingBy { it.ownerId }.eachCount() }

    AdminList {
        item(key = "users_filter") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AdminSearchField(query, { query = it }, "Tìm theo tên hoặc UID")
                AdminFilterRow(listOf(ALL to "Tất cả", "active" to "Đang hoạt động", "banned" to "Đã khóa"), status) { status = it }
            }
        }
        stateContent(state, "Chưa có người dùng nào.") { list ->
            val shown = list.filter {
                (status == ALL || it.banned == (status == "banned")) && matchesQuery(query, it.displayName, it.id)
            }
            if (shown.isEmpty()) item { EmptyState("Không tìm thấy tài khoản phù hợp.") }
            items(shown, key = { it.id }) { u ->
                LaunchedEffect(u.id) { actions.admin.loadUserCounts(u.id) }
                val counts = userCounts[u.id]
                val reported = reportCounts[u.id] ?: 0
                val isMe = u.id == actions.myUid
                val isMemberAdmin = u.id in adminIds
                val working = "user:${u.id}" in busy
                BepCard(Modifier.fillMaxWidth(), onClick = { actions.openUser(u.id) }) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                u.displayName.ifBlank { "Người dùng" } + if (isMe) " (bạn)" else "",
                                style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f)
                            )
                            if (isMemberAdmin) SmallBadge("Admin", BepColors.Secondary, BepColors.SecondaryLight)
                            if (u.banned) SmallBadge("Đã khóa", BepColors.Error, BepColors.ErrorContainer)
                        }
                        Text(
                            "${counts?.recipes ?: "—"} công thức công khai · ${counts?.cooksnaps ?: "—"} Cooksnap · $reported báo cáo",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (reported > 0) BepColors.Error else BepColors.TextSecondary
                        )
                        Text("Tham gia ${formatTime(u.createdAt)}", style = MaterialTheme.typography.labelSmall, color = BepColors.TextSecondary)
                        if (!isMe) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(enabled = !working, onClick = { actions.toggleBan(u) }) {
                                Text(if (u.banned) "Mở khóa" else "Khóa", color = if (u.banned) BepColors.Secondary else BepColors.Error)
                            }
                            TextButton(enabled = !working, onClick = {
                                if (isMemberAdmin) actions.revokeAdmin(u.id, u.displayName)
                                else actions.grantAdmin(u.id, "", u.displayName)
                            }) { Text(if (isMemberAdmin) "Gỡ admin" else "Cấp admin") }
                        }
                    }
                }
            }
        }
    }
}

// ---------- Tab Công thức ----------

@Composable
internal fun RecipesTab(
    state: UiState<List<UserRecipe>>,
    reports: List<AdminReportItem>,
    busy: Set<String>,
    actions: AdminActions
) {
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf(ALL) }
    var source by rememberSaveable { mutableStateOf(ALL) }
    var status by rememberSaveable { mutableStateOf(ALL) }
    val pending = remember(reports) {
        reports.filter { it.isPending && it.target == ReportTarget.RECIPE }.groupingBy { it.targetId }.eachCount()
    }

    AdminList {
        item(key = "recipes_filter") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AdminSearchField(query, { query = it }, "Tìm theo tên công thức hoặc tác giả")
                AdminFilterRow(listOf(ALL to "Mọi trạng thái", "reported" to "Có báo cáo chờ xử lý"), status) { status = it }
                AdminFilterRow(listOf(ALL to "Mọi danh mục") + CATEGORY_ORDER.map { it to it }, category) { category = it }
                AdminFilterRow(listOf(ALL to "Mọi nguồn") + SOURCE_LABELS.toList(), source) { source = it }
            }
        }
        stateContent(state, "Chưa có công thức công khai nào.") { list ->
            val shown = list.filter {
                (status == ALL || it.id in pending) &&
                    (category == ALL || normalizeCategory(it.category) == category) &&
                    (source == ALL || normalizeSource(it.source) == source) &&
                    matchesQuery(query, it.title, it.authorName)
            }.sortedByDescending { it.updatedAt?.seconds ?: 0L }
            if (shown.isEmpty()) item { EmptyState("Không tìm thấy công thức phù hợp.") }
            items(shown, key = { it.id }) { r ->
                BepCard(Modifier.fillMaxWidth(), onClick = { actions.openRecipe(r.id) }) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        RecipeImage(r.imageKey, Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(r.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${r.authorName.ifBlank { "Người dùng" }} · ${normalizeCategory(r.category)}",
                                style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${SOURCE_LABELS[normalizeSource(r.source)]} · ${r.totalMinutes} phút · ${r.servings} phần",
                                style = MaterialTheme.typography.labelSmall, color = BepColors.TextSecondary
                            )
                            pending[r.id]?.let { SmallBadge("$it báo cáo chờ xử lý", BepColors.Error, BepColors.ErrorContainer) }
                        }
                        TextButton(enabled = r.id !in busy, onClick = { actions.deleteRecipe(r) }) { Text("Xóa", color = BepColors.Error) }
                    }
                }
            }
        }
    }
}

// ---------- Tab Cooksnap ----------

@Composable
internal fun CooksnapsTab(
    state: UiState<List<CommunityPost>>,
    reportsState: UiState<List<AdminReportItem>>,
    busy: Set<String>,
    actions: AdminActions
) {
    var view by rememberSaveable { mutableStateOf(ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    val commentCounts by actions.admin.commentCounts.collectAsStateWithLifecycle()
    val pending = reportsState.dataOrEmpty().filter { it.isPending && it.target == ReportTarget.COOKSNAP }
    val pendingByPost = pending.groupingBy { it.targetId }.eachCount()

    AdminList {
        item(key = "posts_filter") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AdminFilterRow(listOf(ALL to "Tất cả bài", "reports" to "Báo cáo chờ xử lý (${pending.size})"), view) { view = it }
                if (view == ALL) AdminSearchField(query, { query = it }, "Tìm chú thích, hashtag hoặc tác giả")
            }
        }
        if (view == "reports") {
            stateContent(reportsState, "Tất cả báo cáo đã được xử lý xong.") {
                if (pending.isEmpty()) item { EmptyState("Tất cả báo cáo đã được xử lý xong.") }
                items(pending, key = { it.key }) { ReportCard(it, busy, actions) }
            }
        } else stateContent(state, "Chưa có bài đăng nào.") { list ->
            val shown = list.filter { matchesQuery(query, it.caption, it.hashtag, it.authorName) }
            if (shown.isEmpty()) item { EmptyState("Không tìm thấy bài phù hợp.") }
            items(shown, key = { it.id }) { post ->
                LaunchedEffect(post.id) { actions.admin.loadCommentCount(post.id) }
                val comments = commentCounts[post.id]?.let { if (it >= AdminRepository.COMMENT_COUNT_LIMIT) "$it+" else "$it" } ?: "—"
                BepCard(Modifier.fillMaxWidth(), onClick = { actions.openPost(post.id) }) {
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
                            pendingByPost[post.id]?.let { SmallBadge("$it báo cáo chờ xử lý", BepColors.Error, BepColors.ErrorContainer) }
                        }
                        TextButton(enabled = post.id !in busy, onClick = { actions.deletePost(post) }) { Text("Xóa", color = BepColors.Error) }
                    }
                }
            }
        }
    }
}

// ---------- Tab Báo cáo ----------

/** Toàn bộ phiếu báo cáo bài và công thức, kể cả phiếu đã xử lý hoặc nội dung đã bị xóa. */
@Composable
internal fun ReportsTab(state: UiState<List<AdminReportItem>>, busy: Set<String>, actions: AdminActions) {
    var status by rememberSaveable { mutableStateOf(ALL) }
    var type by rememberSaveable { mutableStateOf(ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    val all = state.dataOrEmpty()
    fun count(s: ReportStatus) = all.count { it.status == s }

    AdminList {
        item(key = "reports_filter") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AdminSearchField(query, { query = it }, "Tìm lý do, nội dung hoặc người báo cáo")
                AdminFilterRow(
                    listOf(
                        ALL to "Tất cả (${all.size})",
                        ReportStatus.PENDING.name to "Chờ xử lý (${count(ReportStatus.PENDING)})",
                        ReportStatus.RESOLVED.name to "Đã xử lý (${count(ReportStatus.RESOLVED)})",
                        ReportStatus.DISMISSED.name to "Đã bỏ qua (${count(ReportStatus.DISMISSED)})"
                    ), status
                ) { status = it }
                AdminFilterRow(listOf(ALL to "Mọi loại") + ReportTarget.entries.map { it.name to it.label }, type) { type = it }
            }
        }
        stateContent(state, "Chưa có báo cáo nào.") { list ->
            val shown = list.filter {
                (status == ALL || it.status.name == status) && (type == ALL || it.target.name == type) &&
                    matchesQuery(query, reportReasonLabel(it.report.reason), it.report.details, it.title, it.authorName, it.reporterName)
            }
            if (shown.isEmpty()) item { EmptyState("Không có phiếu báo cáo nào khớp với bộ lọc.") }
            items(shown, key = { it.key }) { ReportCard(it, busy, actions) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReportCard(item: AdminReportItem, busy: Set<String>, actions: AdminActions, showTarget: Boolean = true) {
    val r = item.report
    BepCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusBadge(item.status)
                if (showTarget) {
                    SmallBadge(item.target.label, BepColors.OnSurfaceVariant, BepColors.SurfaceContainer)
                    if (!item.targetExists) SmallBadge("Nội dung đã bị xóa", BepColors.TextSecondary, BepColors.SurfaceContainerHigh)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("Lý do: ${reportReasonLabel(r.reason)}", style = MaterialTheme.typography.titleSmall)
            if (r.details.isNotBlank()) Text("Ghi chú: ${r.details}", style = MaterialTheme.typography.bodyMedium)
            Text(
                "Báo bởi ${item.reporterName} · ${formatTime(r.createdAt)}",
                style = MaterialTheme.typography.labelSmall, color = BepColors.TextSecondary
            )
            if (showTarget) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (r.imageSnapshot.isNotBlank()) {
                        RecipeImage(r.imageSnapshot, Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)))
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(
                        "${if (item.target == ReportTarget.RECIPE) "Công thức" else "Bài"} của ${item.authorName}: “${item.title}”",
                        style = MaterialTheme.typography.bodyMedium, color = BepColors.OnSurfaceVariant,
                        maxLines = 4, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!item.isPending) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Xử lý bởi ${item.handlerName}" + (r.handledAt?.let { " · ${formatTime(it)}" } ?: ""),
                    style = MaterialTheme.typography.labelMedium, color = BepColors.Secondary
                )
            }
            val canOpen = showTarget && item.targetExists
            if (canOpen || item.isPending) {
                val enabled = item.key !in busy
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (canOpen) TextButton({ actions.openTarget(item) }) { Text("Mở nội dung") }
                    if (item.isPending) {
                        TextButton(enabled = enabled, onClick = { actions.dismissReport(item) }) { Text("Bỏ qua") }
                        if (item.targetExists) TextButton(enabled = enabled, onClick = { actions.deleteReported(item) }) {
                            Text(if (item.target == ReportTarget.RECIPE) "Xóa công thức" else "Xóa bài", color = BepColors.Error)
                        } else TextButton(enabled = enabled, onClick = { actions.closeReport(item) }) {
                            Text("Đóng báo cáo", color = BepColors.Secondary)
                        }
                    }
                }
            }
        }
    }
}

// ---------- Tab Quản trị viên ----------

/** Khớp isValidId trong firestore.rules. */
private val ValidUid = Regex("^[a-zA-Z0-9_-]{1,128}$")

/** Trả về câu báo lỗi, hoặc null nếu thêm được. */
internal fun newAdminError(uid: String, currentAdminIds: Set<String>): String? = when {
    !ValidUid.matches(uid) -> "UID không hợp lệ (chỉ gồm chữ, số, _, - và tối đa 128 ký tự)."
    uid in currentAdminIds -> "UID này đã là quản trị viên."
    else -> null
}

@Composable
internal fun AdminsTab(
    state: UiState<List<AdminMember>>,
    busy: Set<String>,
    actions: AdminActions,
    onOpenUsers: () -> Unit
) {
    AdminList {
        item(key = "admins_form") { AddAdminCard(state, busy, actions, onOpenUsers) }
        stateContent(state, "Chưa có quản trị viên.") { list ->
            items(list, key = { it.id }) { m ->
                val isMe = m.id == actions.myUid
                BepCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m.displayName.ifBlank { "Quản trị viên" } + if (isMe) " (bạn)" else "", style = MaterialTheme.typography.titleSmall)
                            if (m.email.isNotBlank()) Text(m.email, style = MaterialTheme.typography.bodySmall)
                            Text("UID: ${m.id}", style = MaterialTheme.typography.labelSmall, color = BepColors.TextSecondary)
                            Text("Từ ${formatTime(m.createdAt)}", style = MaterialTheme.typography.labelSmall, color = BepColors.TextSecondary)
                        }
                        if (!isMe) TextButton(enabled = "user:${m.id}" !in busy, onClick = { actions.revokeAdmin(m.id, m.displayName.ifBlank { m.email }) }) {
                            Text("Gỡ quyền", color = BepColors.Error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddAdminCard(state: UiState<List<AdminMember>>, busy: Set<String>, actions: AdminActions, onOpenUsers: () -> Unit) {
    var uid by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val adminIds = state.dataOrEmpty().map { it.id }.toSet()

    // Người vừa nhập đã có trong danh sách nghĩa là cấp quyền xong, dọn ô nhập
    LaunchedEffect(adminIds) {
        if (uid.trim() in adminIds && error == null) { uid = ""; email = ""; name = "" }
    }

    BepCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Thêm quản trị viên", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                uid, { uid = it; error = null }, Modifier.fillMaxWidth(), label = { Text("UID tài khoản") },
                singleLine = true, isError = error != null, supportingText = error?.let { message -> @Composable { Text(message) } }
            )
            OutlinedTextField(email, { email = it.take(120) }, Modifier.fillMaxWidth(), label = { Text("Email (tùy chọn)") }, singleLine = true)
            OutlinedTextField(name, { name = it.take(80) }, Modifier.fillMaxWidth(), label = { Text("Tên hiển thị") }, singleLine = true)
            PrimaryButton(
                "Cấp quyền", enabled = state is UiState.Success && uid.isNotBlank() && "user:${uid.trim()}" !in busy,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    error = newAdminError(uid.trim(), adminIds)
                    if (error == null) actions.grantAdmin(uid.trim(), email, name)
                }
            )
            TextButton(onOpenUsers) { Text("Hoặc chọn từ danh sách người dùng") }
        }
    }
}
