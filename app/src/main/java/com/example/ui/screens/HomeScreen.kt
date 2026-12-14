package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.UiState
import com.example.data.model.UserRecipe
import com.example.data.repository.CatalogData
import com.example.ui.components.BepCard
import com.example.ui.components.BepIcon
import com.example.ui.components.ChoiceChipRow
import com.example.ui.components.FeaturedRecipeCard
import com.example.ui.components.Pill
import com.example.ui.components.PrimaryButton
import com.example.ui.components.RecipeImage
import com.example.ui.components.RoundIconButton
import com.example.ui.components.ScreenPadding
import com.example.ui.components.SectionHeader
import com.example.ui.components.recipeGrid
import com.example.ui.navigation.AppNavigator
import com.example.ui.navigation.MainTab
import com.example.ui.theme.BepColors

/** Category filter shared by Home and Explore. */
internal fun UserRecipe.matchesCategory(category: String): Boolean = when (category) {
    "Tất cả" -> true
    "Dưới 20 phút" -> totalMinutes <= 20 || this.category == "Dưới 20 phút"
    else -> this.category.equals(category, ignoreCase = true) ||
        tags.any { it.equals(category, ignoreCase = true) }
}

@Composable
fun HomeScreen(nav: AppNavigator) {
    val vm = nav.viewModel
    val profileState by vm.profileState.collectAsStateWithLifecycle()
    val recipes by vm.allRecipes.collectAsStateWithLifecycle()
    val pantryState by vm.pantryState.collectAsStateWithLifecycle()
    val unread by vm.unreadNotificationsCount.collectAsStateWithLifecycle()
    val postsState by vm.communityPostsState.collectAsStateWithLifecycle()

    var selectedCategory by rememberSaveable { mutableStateOf(CatalogData.featuredCategories.first()) }

    val profile = (profileState as? UiState.Success)?.data
    val greeting = when {
        profile != null -> "Chào ${profile.displayName}!"
        else -> "Chào bạn!"
    }
    val pantryCount = (pantryState as? UiState.Success)?.data?.count { it.selected && !it.pantryItem } ?: 0
    val featured = recipes.filter { it.matchesCategory(selectedCategory) }
    val pantryPicks = recipes.sortedByDescending { it.matchPercent }.take(4)
    val topPost = (postsState as? UiState.Success)?.data?.firstOrNull()

    LazyColumn(
        Modifier
            .fillMaxSize()
            .background(BepColors.Background),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        // Header: greeting, bell with unread badge, avatar
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ScreenPadding, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(greeting, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.home_greeting_sub), color = BepColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
                }
                Box {
                    RoundIconButton(R.drawable.ic_bell, "Thông báo", nav::openNotifications)
                    if (unread > 0) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 2.dp, y = (-2).dp)
                                .heightIn(min = 18.dp)
                                .widthIn(min = 18.dp)
                                .clip(CircleShape)
                                .background(BepColors.Error)
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                unread.toString(),
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    lineHeight = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    lineHeightStyle = LineHeightStyle(
                                        alignment = LineHeightStyle.Alignment.Center,
                                        trim = LineHeightStyle.Trim.None
                                    )
                                )
                            )
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                RoundIconButton(
                    R.drawable.ic_person, "Hồ sơ", { nav.switchTab(MainTab.PROFILE) },
                    container = BepColors.PrimaryFixed, tint = BepColors.Primary
                )
            }
        }

        // Search bar (opens Explore) + quick camera
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ScreenPadding),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .height(50.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(BepColors.SurfaceContainerLow)
                        .clickable { nav.openRecipeSearch() }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BepIcon(R.drawable.ic_search, null, Modifier.size(20.dp), tint = BepColors.TextSecondary)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.home_search_hint), color = BepColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(10.dp))
                RoundIconButton(
                    R.drawable.ic_camera_ai, "Quét nguyên liệu", { nav.switchTab(MainTab.AI_SCAN) },
                    container = BepColors.PrimaryContainer, tint = Color.White, size = 50.dp
                )
            }
        }

        // Hero AI card
        item {
            Column(
                Modifier
                    .padding(ScreenPadding)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(BepColors.PrimaryContainer, BepColors.PrimaryDark)))
                    .padding(20.dp)
            ) {
                Pill(stringResource(R.string.home_hero_badge), container = Color.White.copy(alpha = 0.2f), content = Color.White, icon = R.drawable.ic_sparkle)
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.home_hero_title), color = Color.White, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(14.dp))
                PrimaryButton(
                    stringResource(R.string.home_hero_cta),
                    onClick = { nav.switchTab(MainTab.AI_SCAN) },
                    icon = R.drawable.ic_camera_ai,
                    container = BepColors.Primary
                )
            }
        }

        // Featured recipes
        item {
            SectionHeader(
                stringResource(R.string.home_featured_title),
                Modifier.padding(horizontal = ScreenPadding),
                actionText = stringResource(R.string.home_see_all),
                onAction = { nav.switchTab(MainTab.EXPLORE) }
            )
            Spacer(Modifier.height(8.dp))
            ChoiceChipRow(CatalogData.featuredCategories, selectedCategory, { selectedCategory = it })
            Spacer(Modifier.height(12.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = ScreenPadding),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(featured) { recipe ->
                    FeaturedRecipeCard(recipe, { nav.openRecipeDetail(recipe) }, { vm.toggleFavorite(recipe) })
                }
            }
            if (featured.isEmpty()) {
                Text(
                    "Chưa có món nào trong mục này.",
                    color = BepColors.TextSecondary,
                    modifier = Modifier.padding(horizontal = ScreenPadding)
                )
            }
        }

        // Pantry-based picks
        item {
            Spacer(Modifier.height(20.dp))
            Row(
                Modifier.padding(horizontal = ScreenPadding),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.home_pantry_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Pill("$pantryCount nguyên liệu sẵn", container = BepColors.SecondaryLight, content = BepColors.Secondary)
            }
            Spacer(Modifier.height(6.dp))
        }
        recipeGrid(pantryPicks, nav::openRecipeDetail, vm::toggleFavorite)

        // Community cooksnap
        if (topPost != null) {
            item {
                Spacer(Modifier.height(16.dp))
                SectionHeader(stringResource(R.string.home_cooksnap_title), Modifier.padding(horizontal = ScreenPadding), actionText = stringResource(R.string.home_see_all), onAction = { nav.switchTab(MainTab.EXPLORE, exploreCommunity = true) })
                Spacer(Modifier.height(8.dp))
                BepCard(
                    onClick = { nav.openPost(topPost.id) },
                    modifier = Modifier
                        .padding(horizontal = ScreenPadding)
                        .fillMaxWidth()
                ) {
                    Column {
                        RecipeImage(
                            topPost.imageKey,
                            Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                        )
                        Column(Modifier.padding(14.dp)) {
                            Text(
                                topPost.authorName,
                                color = BepColors.Primary,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.clickable { nav.openAuthor(topPost.userId, topPost.authorName) }
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(topPost.caption, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
