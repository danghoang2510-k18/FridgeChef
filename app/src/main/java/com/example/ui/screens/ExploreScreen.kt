package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.ai.recipesUsingPantry
import com.example.data.model.UiState
import com.example.data.repository.CatalogData
import com.example.data.repository.FeedKind
import com.example.data.repository.FeedSpec
import com.example.ui.components.*
import com.example.ui.navigation.AppNavigator
import com.example.ui.theme.BepColors

@Composable
fun ExploreScreen(nav: AppNavigator, openCommunity: Boolean) {
    val vm = nav.viewModel
    val recipes by vm.allRecipes.collectAsStateWithLifecycle()
    val pantryState by vm.pantryState.collectAsStateWithLifecycle()
    val pantryOnly by vm.exploreFilterPantryOnly.collectAsStateWithLifecycle()
    var communityMode by rememberSaveable(openCommunity) { mutableStateOf(openCommunity) }
    LaunchedEffect(openCommunity) { communityMode = openCommunity }
    var following by rememberSaveable { mutableStateOf(false) }
    var selectedCategory by rememberSaveable { mutableStateOf(CatalogData.featuredCategories.first()) }
    var query by rememberSaveable { mutableStateOf("") }
    val pantryNames = (pantryState as? UiState.Success)?.data?.filter { it.selected && !it.pantryItem }?.map { it.name }.orEmpty()
    val q = query.trim().lowercase()
    val source = remember(recipes, pantryNames, pantryOnly) { if (pantryOnly) recipesUsingPantry(recipes, pantryNames) else recipes }
    val filtered = source.filter { recipe ->
        val matchesQuery = q.isEmpty() || recipe.title.lowercase().contains(q) || recipe.ingredients.any { it.name.lowercase().contains(q) } || recipe.tags.any { it.lowercase().contains(q) }
        matchesQuery && recipe.matchesCategory(selectedCategory)
    }
    Column(Modifier.fillMaxSize().background(BepColors.Background)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (communityMode) "Cooksnap" else "Khám phá món ngon", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            if (communityMode) SmallIconAction(R.drawable.ic_recipe_settings, "Quản lý cộng đồng", nav::openSocialSettings)
        }
        ModeSwitcher(communityMode) { communityMode = it }
        if (communityMode) {
            CommunityFeedContent(nav, FeedSpec(if (following) FeedKind.FOLLOWING else FeedKind.ALL), Modifier.weight(1f)) {
                Column(Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp)) {
                    SecondaryButton("Bạn vừa nấu món gì?", nav::openCooksnap, icon = R.drawable.ic_gallery, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !following, onClick = { following = false }, label = { Text("Mới nhất") })
                        FilterChip(selected = following, onClick = { following = true }, label = { Text("Đang theo dõi") })
                    }
                }
            }
        } else Box(Modifier.weight(1f)) {
            LazyColumn(contentPadding = PaddingValues(top = 14.dp, bottom = 96.dp)) {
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
                            Text("Món dùng nguyên liệu trong tủ lạnh", style = MaterialTheme.typography.titleSmall)
                            Text("${pantryNames.size} nguyên liệu đang chọn", style = MaterialTheme.typography.bodySmall, color = BepColors.TextSecondary)
                        }
                        BepSwitch(
                            checked = pantryOnly,
                            onCheckedChange = vm::setExplorePantryOnly,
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
                    item { EmptyState(if (pantryOnly && pantryNames.isEmpty()) "Chưa có nguyên liệu nào được chọn. Hãy thêm nguyên liệu ở AI Bếp nhé!"
                        else "Không tìm thấy món phù hợp. Thử từ khóa hoặc bộ lọc khác nhé!", icon = R.drawable.ic_search) }
                }
            }
            FloatingActionButton(onClick = nav::openCreateRecipe, containerColor = BepColors.PrimaryContainer, contentColor = Color.White,
                shape = CircleShape, modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp)) {
                BepIcon(R.drawable.ic_add, "Đăng công thức", tint = Color.White)
            }
        }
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
