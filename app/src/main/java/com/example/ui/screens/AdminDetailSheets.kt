package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AdminReportItem
import com.example.data.model.AdminUser
import com.example.data.model.CommunityPost
import com.example.data.model.UiState
import com.example.data.model.UserRecipe
import com.example.data.repository.PostComment
import com.example.ui.components.RecipeImage
import com.example.ui.components.ScreenPadding
import com.example.ui.theme.BepColors
import com.example.ui.viewmodel.SOURCE_LABELS
import com.example.ui.viewmodel.normalizeCategory
import com.example.ui.viewmodel.normalizeSource
import kotlinx.coroutines.flow.catch
import kotlin.math.roundToInt

/** Bảng trượt từ dưới lên, tương ứng ngăn chi tiết bên phải của web admin. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = BepColors.Background
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(horizontal = ScreenPadding).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

@Composable
private fun SheetSection(title: String) =
    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = BepColors.OnSurfaceVariant)

@Composable
private fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = BepColors.TextSecondary)

@Composable
private fun ReportsSection(reports: List<AdminReportItem>, busy: Set<String>, actions: AdminActions) {
    SheetSection("Báo cáo vi phạm (${reports.size})")
    if (reports.isEmpty()) Hint("Chưa có báo cáo nào.")
    reports.forEach { ReportCard(it, busy, actions, showTarget = false) }
}

@Composable
internal fun UserSheet(
    user: AdminUser,
    recipes: List<UserRecipe>,
    posts: List<CommunityPost>,
    reportCount: Int,
    busy: Set<String>,
    actions: AdminActions,
    onDismiss: () -> Unit
) = AdminSheet(onDismiss) {
    val userCounts by actions.admin.userCounts.collectAsStateWithLifecycle()
    LaunchedEffect(user.id) { actions.admin.loadUserCounts(user.id) }
    val counts = userCounts[user.id]
    val name = user.displayName.ifBlank { "Người dùng" }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (user.banned) SmallBadge("Đã khóa", BepColors.Error, BepColors.ErrorContainer)
        else SmallBadge("Hoạt động", BepColors.Secondary, BepColors.SecondaryLight)
    }
    Hint("UID: ${user.id}\nTham gia ${formatTime(user.createdAt)}")
    Text(user.bio.ifBlank { "Người dùng chưa thêm giới thiệu." }, style = MaterialTheme.typography.bodyMedium)
    Text(
        "${counts?.recipes ?: "—"} công thức công khai · ${counts?.cooksnaps ?: "—"} Cooksnap · $reportCount báo cáo",
        style = MaterialTheme.typography.titleSmall
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({ actions.nav.openAuthor(user.id, name) }) { Text("Trang cá nhân") }
        if (user.id != actions.myUid) OutlinedButton(enabled = "user:${user.id}" !in busy, onClick = { actions.toggleBan(user) }) {
            Text(if (user.banned) "Mở khóa" else "Khóa tài khoản", color = if (user.banned) BepColors.Secondary else BepColors.Error)
        }
    }

    SheetSection("Công thức công khai (${recipes.size})")
    if (recipes.isEmpty()) Hint("Chưa có công thức công khai.")
    recipes.forEach { LinkRow(it.title, normalizeCategory(it.category)) { actions.openRecipe(it.id) } }

    SheetSection("Cooksnap gần đây (${posts.size})")
    if (posts.isEmpty()) Hint("Chưa có bài đăng gần đây.")
    posts.forEach { LinkRow(it.caption, "${formatTime(it.createdAt)} · ${it.likesCount} thích") { actions.openPost(it.id) } }
}

@Composable
private fun LinkRow(title: String, note: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp)) {
        Text(title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(note, style = MaterialTheme.typography.labelSmall, color = BepColors.TextSecondary)
    }
}

@Composable
internal fun RecipeSheet(
    recipe: UserRecipe,
    reports: List<AdminReportItem>,
    busy: Set<String>,
    actions: AdminActions,
    onDismiss: () -> Unit
) = AdminSheet(onDismiss) {
    Text(recipe.title, style = MaterialTheme.typography.titleLarge)
    Hint(
        "${recipe.authorName.ifBlank { "Người dùng" }} · ${normalizeCategory(recipe.category)} · " +
            "${SOURCE_LABELS[normalizeSource(recipe.source)]}\nCập nhật ${formatTime(recipe.updatedAt)}"
    )
    RecipeImage(recipe.imageKey, Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(16.dp)), recipe.title)
    if (recipe.story.isNotBlank()) Text(recipe.story, style = MaterialTheme.typography.bodyMedium)
    Text(
        "${recipe.totalMinutes} phút · ${recipe.servings} phần · ${recipe.calories} kcal · ${recipe.normalizedDifficulty()}",
        style = MaterialTheme.typography.titleSmall
    )
    OutlinedButton(enabled = recipe.id !in busy, onClick = { actions.deleteRecipe(recipe) }) { Text("Xóa công thức", color = BepColors.Error) }

    ReportsSection(reports, busy, actions)

    SheetSection("Nguyên liệu (${recipe.ingredients.size})")
    recipe.ingredients.forEach { ing ->
        Row {
            Text(ing.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text("${ing.amount} ${ing.unit}".trim(), style = MaterialTheme.typography.bodyMedium, color = BepColors.OnSurfaceVariant)
        }
    }

    SheetSection("Các bước nấu (${recipe.steps.size})")
    recipe.steps.forEach { step ->
        Column {
            Text("Bước ${step.stepNumber}: ${step.title}", style = MaterialTheme.typography.titleSmall)
            val note = listOfNotNull(
                step.heatLevel.ifBlank { null },
                step.durationSeconds.takeIf { it > 0 }?.let { if (it < 60) "$it giây" else "${(it / 60f).roundToInt()} phút" }
            ).joinToString(" · ")
            if (note.isNotEmpty()) Hint(note)
            Text(step.instruction, style = MaterialTheme.typography.bodyMedium)
            if (step.tip.isNotBlank()) Text("Mẹo: ${step.tip}", style = MaterialTheme.typography.bodySmall, color = BepColors.Secondary)
        }
    }
}

@Composable
internal fun CooksnapSheet(
    post: CommunityPost,
    author: AdminUser?,
    reports: List<AdminReportItem>,
    busy: Set<String>,
    actions: AdminActions,
    onDismiss: () -> Unit
) = AdminSheet(onDismiss) {
    val comments by produceState<UiState<List<PostComment>>>(UiState.Loading, post.id) {
        actions.admin.comments(post.id)
            .catch { value = UiState.Error("Không tải được bình luận.") }
            .collect { value = UiState.Success(it) }
    }
    val authorName = post.authorName.ifBlank { "Người dùng" }

    Text("Cooksnap của $authorName", style = MaterialTheme.typography.titleLarge)
    Hint("${formatTime(post.createdAt)} · ${post.likesCount} thích")
    RecipeImage(post.imageKey, Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp)), post.caption)
    Text(post.caption, style = MaterialTheme.typography.bodyMedium)
    if (post.hashtag.isNotBlank()) Text(post.hashtag, style = MaterialTheme.typography.labelMedium, color = BepColors.Primary)
    if (post.recipeTitle.isNotBlank()) Text("Công thức liên kết: ${post.recipeTitle}", style = MaterialTheme.typography.labelMedium, color = BepColors.Secondary)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (author != null && author.id != actions.myUid) {
            OutlinedButton(enabled = "user:${author.id}" !in busy, onClick = { actions.toggleBan(author) }) {
                Text(if (author.banned) "Mở khóa tác giả" else "Khóa tác giả", color = if (author.banned) BepColors.Secondary else BepColors.Error)
            }
        }
        OutlinedButton(enabled = post.id !in busy, onClick = { actions.deletePost(post) }) { Text("Xóa bài", color = BepColors.Error) }
    }

    ReportsSection(reports, busy, actions)

    when (val state = comments) {
        is UiState.Success -> {
            SheetSection("Bình luận (${state.data.size})")
            if (state.data.isEmpty()) Hint("Chưa có bình luận nào.")
            state.data.forEach { c ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(c.authorName.ifBlank { "Người dùng" }, style = MaterialTheme.typography.titleSmall)
                        Text(c.text, style = MaterialTheme.typography.bodyMedium)
                        Text(formatTime(c.createdAt), style = MaterialTheme.typography.labelSmall, color = BepColors.TextSecondary)
                    }
                    TextButton(enabled = c.id !in busy, onClick = { actions.deleteComment(post.id, c) }) { Text("Xóa", color = BepColors.Error) }
                }
            }
        }
        is UiState.Error -> Text(state.message, color = BepColors.Error)
        else -> CircularProgressIndicator()
    }
}
