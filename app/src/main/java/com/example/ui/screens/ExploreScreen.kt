package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.CommunityPost
import com.example.data.model.UiState
import com.example.data.repository.CatalogData
import com.example.ui.components.BepCard
import com.example.ui.components.BepIcon
import com.example.ui.components.ChoiceChipRow
import com.example.ui.components.EmptyState
import com.example.ui.components.PrimaryButton
import com.example.ui.components.RecipeImage
import com.example.ui.components.ScreenPadding
import com.example.ui.components.TwoFieldDialog
import com.example.ui.components.recipeGrid
import com.example.ui.navigation.AppNavigator
import com.example.ui.theme.BepColors

@Composable
fun ExploreScreen(nav: AppNavigator, openCommunity: Boolean) {
    val vm = nav.viewModel
    val recipes by vm.allRecipes.collectAsStateWithLifecycle()
    val pantryState by vm.pantryState.collectAsStateWithLifecycle()
    val postsState by vm.communityPostsState.collectAsStateWithLifecycle()
    val pantryOnly by vm.exploreFilterPantryOnly.collectAsStateWithLifecycle()

    var communityMode by rememberSaveable(openCommunity) { mutableStateOf(openCommunity) }
    var selectedCategory by rememberSaveable { mutableStateOf(CatalogData.featuredCategories.first()) }
    var query by rememberSaveable { mutableStateOf("") }
    var showShareDialog by remember { mutableStateOf(false) }

    val pantryNames = (pantryState as? UiState.Success)?.data
        ?.filter { it.selected && !it.pantryItem }
        ?.map { it.name.lowercase() }
        .orEmpty()
    val q = query.trim().lowercase()
    val filtered = recipes.filter { recipe ->
        val matchesQuery = q.isEmpty() ||
            recipe.title.lowercase().contains(q) ||
            recipe.ingredients.any { it.name.lowercase().contains(q) } ||
            recipe.tags.any { it.lowercase().contains(q) }
        val matchesPantry = !pantryOnly || pantryNames.isEmpty() ||
            recipe.ingredients.any { ing ->
                val n = ing.name.lowercase()
                pantryNames.any { p -> n.contains(p) || p.contains(n) }
            }
        matchesQuery && recipe.matchesCategory(selectedCategory) && matchesPantry
    }
    val posts = (postsState as? UiState.Success)?.data.orEmpty()

    Box(
        Modifier
            .fillMaxSize()
            .background(BepColors.Background)
    ) {
        LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
            item {
                Text(
                    if (communityMode) "Bảng tin cộng đồng" else "Khám phá món ngon",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 12.dp)
                )
                ModeSwitcher(communityMode, onChange = { communityMode = it })
                Spacer(Modifier.height(14.dp))
            }

            if (!communityMode) {
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Tìm món, nguyên liệu, tag...") },
                        leadingIcon = { BepIcon(R.drawable.ic_search, null, Modifier.size(20.dp), tint = BepColors.TextSecondary) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = BepColors.SurfaceContainerLow,
                            focusedContainerColor = Color.White,
                            unfocusedBorderColor = Color.Transparent,
                            focusedBorderColor = BepColors.PrimaryContainer
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ScreenPadding)
                    )
                    Spacer(Modifier.height(10.dp))
                    ChoiceChipRow(CatalogData.featuredCategories, selectedCategory, { selectedCategory = it })
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ScreenPadding, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Chỉ món nấu được từ tủ lạnh", style = MaterialTheme.typography.titleSmall)
                            Text("${pantryNames.size} nguyên liệu đang chọn", style = MaterialTheme.typography.bodySmall, color = BepColors.TextSecondary)
                        }
                        Switch(
                            checked = pantryOnly,
                            onCheckedChange = vm::setExplorePantryOnly,
                            colors = SwitchDefaults.colors(checkedTrackColor = BepColors.PrimaryContainer)
                        )
                    }
                    Text(
                        "${filtered.size} kết quả",
                        style = MaterialTheme.typography.labelMedium,
                        color = BepColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp)
                    )
                }
                recipeGrid(filtered, nav::openRecipeDetail, vm::toggleFavorite)
                if (filtered.isEmpty()) {
                    item { EmptyState("Không tìm thấy món phù hợp. Thử từ khóa hoặc bộ lọc khác nhé!", icon = R.drawable.ic_search) }
                }
            } else {
                item {
                    PrimaryButton(
                        "Chia sẻ Cooksnap của bạn",
                        onClick = { showShareDialog = true },
                        icon = R.drawable.ic_camera_ai,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ScreenPadding)
                    )
                    Spacer(Modifier.height(12.dp))
                }
                items(posts, key = { it.id }) { post ->
                    CommunityPostCard(
                        post = post,
                        onLike = { vm.toggleCommunityLike(post) },
                        onBookmark = { vm.toggleCommunityBookmark(post) },
                        onRecipe = {
                            val recipe = vm.selectRecipeById(post.recipeId)
                            if (recipe != null) nav.openRecipeDetail(recipe)
                            else nav.showMessage("Món '${post.recipeTitle}' chưa có chi tiết.")
                        },
                        modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp)
                    )
                }
                if (posts.isEmpty()) {
                    item { EmptyState("Chưa có bài đăng nào trong cộng đồng.") }
                }
            }
        }

        if (!communityMode) {
            FloatingActionButton(
                onClick = nav::openCreateRecipe,
                containerColor = BepColors.PrimaryContainer,
                contentColor = Color.White,
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
            ) {
                BepIcon(R.drawable.ic_add, "Đăng công thức", tint = Color.White)
            }
        }
    }

    if (showShareDialog) {
        TwoFieldDialog(
            title = "Chia sẻ Cooksnap #BuaCom20Phut",
            firstLabel = "Tên món bạn vừa nấu (vd: Thịt kho tàu)",
            secondLabel = "Chia sẻ cảm nhận với cộng đồng...",
            confirmText = "Đăng bài",
            onConfirm = { dish, caption ->
                if (caption.isNotBlank()) vm.createCommunityPost(caption.trim(), dish.trim())
            },
            onDismiss = { showShareDialog = false }
        )
    }
}

@Composable
private fun ModeSwitcher(community: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .padding(horizontal = ScreenPadding)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(BepColors.SurfaceContainerLow)
            .padding(4.dp)
    ) {
        listOf(false to "Tìm kiếm & Lọc", true to "Cộng đồng").forEach { (isCommunity, label) ->
            val selected = community == isCommunity
            Text(
                label,
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) Color.White else BepColors.Primary,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (selected) BepColors.PrimaryContainer else Color.Transparent)
                    .clickable { onChange(isCommunity) }
                    .padding(vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun CommunityPostCard(
    post: CommunityPost,
    onLike: () -> Unit,
    onBookmark: () -> Unit,
    onRecipe: () -> Unit,
    modifier: Modifier = Modifier
) {
    BepCard(modifier = modifier.fillMaxWidth()) {
        Column {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(BepColors.PrimaryFixed),
                    contentAlignment = Alignment.Center
                ) {
                    Text(post.authorName.take(1).uppercase(), color = BepColors.Primary, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(post.authorName, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${post.authorBadge} • ${post.hashtag}".trim(),
                        style = MaterialTheme.typography.bodySmall,
                        color = BepColors.TextSecondary
                    )
                }
            }
            RecipeImage(
                post.imageKey,
                Modifier
                    .fillMaxWidth()
                    .height(220.dp)
            )
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(post.caption, style = MaterialTheme.typography.bodyMedium)
                if (post.recipeTitle.isNotBlank()) {
                    Text(
                        "Công thức: ${post.recipeTitle}",
                        color = BepColors.Primary,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onRecipe)
                            .padding(vertical = 4.dp)
                    )
                }
            }
            Row(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onLike) {
                    BepIcon(
                        if (post.liked) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline,
                        null,
                        Modifier.size(20.dp),
                        tint = if (post.liked) BepColors.Error else BepColors.TextSecondary
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("${post.likesCount} Yêu thích", color = BepColors.TextPrimary)
                }
                Spacer(Modifier.weight(1f))
                com.example.ui.components.SmallIconAction(
                    R.drawable.ic_bookmark,
                    if (post.bookmarked) "Bỏ lưu bài" else "Lưu bài",
                    onBookmark,
                    tint = if (post.bookmarked) BepColors.Primary else BepColors.TextSecondary
                )
            }
        }
    }
}
