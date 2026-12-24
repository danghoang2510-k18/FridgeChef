package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.AppNotification
import com.example.data.model.ShoppingItem
import com.example.data.model.UiState
import com.example.data.model.canManageRecipe
import com.example.ui.components.BepCard
import com.example.ui.components.BepIcon
import com.example.ui.components.BepTopBar
import com.example.ui.components.ChoiceChipRow
import com.example.ui.components.CollectionCard
import com.example.ui.components.CollectionDeleteButton
import com.example.ui.components.EmptyState
import com.example.ui.components.RecipeImage
import com.example.ui.components.RoundIconButton
import com.example.ui.components.ScreenPadding
import com.example.ui.components.SecondaryButton
import com.example.ui.components.SmallIconAction
import com.example.ui.components.TwoFieldDialog
import com.example.ui.components.recipeGrid
import com.example.ui.navigation.AppNavigator
import com.example.ui.navigation.MainTab
import com.example.ui.theme.BepColors

@Composable
private fun ProfileAvatar(imageKey: String, name: String) {
    Box(Modifier.size(88.dp).clip(CircleShape).background(BepColors.PrimaryFixed), contentAlignment = Alignment.Center) {
        if (imageKey.isNotBlank()) RecipeImage(imageKey, Modifier.fillMaxSize(), "Ảnh đại diện")
        else Text(name.take(1).uppercase(), style = MaterialTheme.typography.headlineMedium, color = BepColors.Primary)
    }
}

@Composable
private fun BepTabs(titles: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val indicator: @Composable (List<androidx.compose.material3.TabPosition>) -> Unit = { positions ->
        TabRowDefaults.SecondaryIndicator(Modifier.tabIndicatorOffset(positions[selected]), color = BepColors.PrimaryContainer)
    }
    val tabs: @Composable () -> Unit = {
        titles.forEachIndexed { index, title ->
            Tab(selected = selected == index, onClick = { onSelect(index) }, text = { Text(title, fontWeight = FontWeight.SemiBold) },
                selectedContentColor = BepColors.Primary, unselectedContentColor = BepColors.TextSecondary)
        }
    }
    if (titles.size > 3) androidx.compose.material3.ScrollableTabRow(selectedTabIndex = selected, edgePadding = ScreenPadding,
        containerColor = Color.Transparent, contentColor = BepColors.Primary, indicator = indicator, tabs = tabs)
    else TabRow(selectedTabIndex = selected, containerColor = Color.Transparent, contentColor = BepColors.Primary,
        indicator = indicator, modifier = Modifier.padding(horizontal = ScreenPadding), tabs = tabs)
}

// ---------------------------------------------------------------- Saved

@Composable
fun SavedScreen(nav: AppNavigator) {
    val vm = nav.viewModel
    val recipes by vm.allRecipes.collectAsStateWithLifecycle()
    val collectionsState by vm.collectionsState.collectAsStateWithLifecycle()
    val shoppingState by vm.shoppingListState.collectAsStateWithLifecycle()
    val activeCollectionId by vm.activeCollectionId.collectAsStateWithLifecycle()
    val deletingCollections by vm.deletingCollectionIds.collectAsStateWithLifecycle()
    var manageCollection by remember { mutableStateOf(false) }

    var tab by rememberSaveable { mutableIntStateOf(0) } // 0 recipes, 1 collections, 2 shopping
    var showCollectionDialog by remember { mutableStateOf(false) }
    var showShoppingDialog by remember { mutableStateOf(false) }
    LaunchedEffect(activeCollectionId) { if (activeCollectionId != null) tab = 2 }

    val favorites = recipes.filter { it.favorite }
    val collections = (collectionsState as? UiState.Success)?.data.orEmpty()
    val shopping = (shoppingState as? UiState.Success)?.data.orEmpty()

    val checkedShopping = shopping.filter { it.checked }
    var confirmClearShopping by remember { mutableStateOf(false) }

    if (tab == 1) {
        Column(Modifier.fillMaxSize().background(BepColors.Background)) {
            Text("Đã lưu", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 12.dp))
            BepTabs(listOf("Công thức", "Cooksnap", "Bộ sưu tập", "Đi chợ"), tab) { tab = it }
            CommunityFeedContent(nav, com.example.data.repository.FeedSpec(com.example.data.repository.FeedKind.SAVED), Modifier.weight(1f))
        }
        return
    }

    LazyColumn(
        Modifier
            .fillMaxSize()
            .background(BepColors.Background),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Row(
                Modifier.padding(horizontal = ScreenPadding, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Đã lưu", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                SecondaryButton(
                    when (tab) {
                        2 -> "+ Bộ sưu tập"
                        3 -> "+ Cần mua"
                        else -> "+ Viết công thức"
                    },
                    onClick = {
                        when (tab) {
                            2 -> showCollectionDialog = true
                            3 -> showShoppingDialog = true
                            else -> nav.openCreateRecipe()
                        }
                    }
                )
            }
            BepTabs(listOf("Công thức", "Cooksnap", "Bộ sưu tập", "Đi chợ"), tab) { tab = it }
            Spacer(Modifier.height(10.dp))
        }
        when (tab) {
            0 -> {
                recipeGrid(favorites, nav::openRecipeDetail, vm::toggleFavorite)
                if (favorites.isEmpty()) {
                    item { EmptyState("Chưa có món đã lưu.", icon = R.drawable.ic_heart_outline) }
                }
            }
            2 -> {
                val active = collections.firstOrNull { it.id == activeCollectionId }
                if (active != null) {
                    item {
                        Column(Modifier.padding(horizontal = ScreenPadding)) {
                            TextButton(onClick = { vm.selectCollection(null) }) { Text("‹ Tất cả bộ sưu tập") }
                            Text(active.title, style = MaterialTheme.typography.titleLarge)
                            TextButton(onClick = { manageCollection = true }) { Text("Chọn / Bỏ món trong nhóm") }
                            CollectionDeleteButton(active.title, active.id in deletingCollections, { vm.deleteCollection(active.id) })
                        }
                    }
                    val members = favorites.filter { it.collectionId == active.id }
                    recipeGrid(members, nav::openRecipeDetail, vm::toggleFavorite)
                    if (members.isEmpty()) item { EmptyState("Bộ sưu tập chưa có món.") }
                } else {
                items(collections, key = { it.id }) { col ->
                    CollectionCard(
                        col.copy(recipeCount = favorites.count { it.collectionId == col.id }),
                        onClick = { vm.selectCollection(col.id) },
                        onDelete = { vm.deleteCollection(col.id) }, deleting = col.id in deletingCollections,
                        modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 6.dp)
                    )
                }
                if (collections.isEmpty()) item { EmptyState("Chưa có bộ sưu tập nào.", icon = R.drawable.ic_bookmark) }
                }
            }
            else -> {
                if (checkedShopping.isNotEmpty()) item {
                    SecondaryButton("Đã mua, cho vào tủ lạnh (${checkedShopping.size})", { vm.moveShoppingToPantry(checkedShopping) },
                        Modifier.fillMaxWidth().padding(horizontal = ScreenPadding), icon = R.drawable.ic_check_circle)
                    TextButton(onClick = { confirmClearShopping = true }, modifier = Modifier.padding(horizontal = ScreenPadding)) {
                        BepIcon(R.drawable.ic_delete, null, Modifier.size(18.dp), tint = BepColors.Error)
                        Spacer(Modifier.width(6.dp))
                        Text("Xóa ${checkedShopping.size} thành phần đã chọn", color = BepColors.Error)
                    }
                }
                items(shopping, key = { it.id }) { item ->
                    ShoppingRow(item, { vm.toggleShoppingChecked(item) }, { vm.deleteShoppingItems(listOf(item)) })
                }
                if (shopping.isEmpty()) {
                    item {
                        EmptyState(
                            "Danh sách đi chợ trống.",
                            icon = R.drawable.ic_shopping_cart
                        )
                    }
                }
            }
        }
    }

    if (manageCollection && activeCollectionId != null) {
        AlertDialog(onDismissRequest = { manageCollection = false },
            title = { Text("Chọn món đã lưu") },
            text = {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                    if (favorites.isEmpty()) item { Text("Hãy nhấn tim để lưu món trước.") }
                    items(favorites, key = { it.id }) { recipe ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(recipe.collectionId == activeCollectionId, { checked ->
                                vm.setRecipeCollection(recipe, if (checked) activeCollectionId.orEmpty() else "")
                            })
                            Column {
                                Text(recipe.title)
                                if (recipe.collectionId.isNotBlank() && recipe.collectionId != activeCollectionId)
                                    Text("Sẽ chuyển từ nhóm khác", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { manageCollection = false }) { Text("Xong") } })
    }
    if (showCollectionDialog) {
        TwoFieldDialog(
            title = "Tạo bộ sưu tập mới",
            firstLabel = "Tên bộ sưu tập (vd: Món chay ngày rằm)",
            secondLabel = "Mô tả ngắn",
            confirmText = "Tạo",
            onConfirm = vm::createCollection,
            onDismiss = { showCollectionDialog = false }
        )
    }
    if (confirmClearShopping) AlertDialog(onDismissRequest = { confirmClearShopping = false },
        title = { Text("Xóa ${checkedShopping.size} món đã tick?") },
        text = { Text("Các món này sẽ bị xóa khỏi danh sách đi chợ. Món chưa tick vẫn được giữ.") },
        confirmButton = { TextButton(onClick = { vm.deleteShoppingItems(checkedShopping); confirmClearShopping = false }) { Text("Xóa", color = BepColors.Error) } },
        dismissButton = { TextButton(onClick = { confirmClearShopping = false }) { Text("Hủy") } })
    if (showShoppingDialog) {
        TwoFieldDialog(
            title = "Thêm vào danh sách đi chợ",
            firstLabel = "Tên nguyên liệu cần mua",
            secondLabel = "Số lượng (vd: 500g)",
            confirmText = "Thêm",
            onConfirm = vm::addShoppingItemManual,
            onDismiss = { showShoppingDialog = false }
        )
    }
}

@Composable
private fun ShoppingRow(item: ShoppingItem, onToggle: () -> Unit, onDelete: () -> Unit) {
    BepCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ScreenPadding, vertical = 5.dp)
    ) {
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(item.checked, { onToggle() }, colors = CheckboxDefaults.colors(checkedColor = BepColors.Secondary))
            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                Text(
                    item.name,
                    style = MaterialTheme.typography.titleSmall,
                    textDecoration = if (item.checked) TextDecoration.LineThrough else null,
                    color = if (item.checked) BepColors.TextSecondary else BepColors.TextPrimary
                )
                Text(
                    listOf(item.amount, item.recipeTitle).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "Cần mua" },
                    style = MaterialTheme.typography.bodySmall,
                    color = BepColors.TextSecondary
                )
            }
            SmallIconAction(R.drawable.ic_delete, "Xóa ${item.name}", onDelete)
        }
    }
}

// ---------------------------------------------------------------- Profile

@Composable
fun ProfileScreen(nav: AppNavigator) {
    val vm = nav.viewModel
    val deletingCollections by vm.deletingCollectionIds.collectAsStateWithLifecycle()
    val profileState by vm.profileState.collectAsStateWithLifecycle()
    val recipes by vm.allRecipes.collectAsStateWithLifecycle()
    val collectionsState by vm.collectionsState.collectAsStateWithLifecycle()

    val isAdmin by vm.isAdmin.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableIntStateOf(0) } // 0 my recipes, 1 collections, 2 saved
    var accountOpen by remember { mutableStateOf(false) }
    var notificationPermission by remember { mutableStateOf(com.example.util.AppNotifications.allowed(nav.viewModel.getApplication())) }
    val appContext = androidx.compose.ui.platform.LocalContext.current
    val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {
        notificationPermission = it
        if (it) com.example.util.AppNotifications.schedule(appContext)
    }
    var showEdit by remember { mutableStateOf(false) }
    var newAvatar by remember { mutableStateOf<String?>(null) }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) newAvatar = uri.toString()
    }
    var confirmSignOut by remember { mutableStateOf(false) }

    val profile = (profileState as? UiState.Success)?.data
    val mine = recipes.filter { it.canManageRecipe(vm.uid) }
    // Đếm dữ liệu thật thay vì recipesCount/cooksnapsCount lưu sẵn trong hồ sơ. null = chưa tải xong.
    val ownRecipesState by vm.userRecipesState.collectAsStateWithLifecycle()
    val cooksnapsState by vm.myCooksnapsCount.collectAsStateWithLifecycle()
    val recipesTotal = mine.size.takeIf { ownRecipesState is UiState.Success }
    val recipesPublic = mine.count { it.visibility == "public" }
    val cooksnapsTotal = (cooksnapsState as? UiState.Success)?.data
    val saved = recipes.filter { it.favorite }
    val collections = (collectionsState as? UiState.Success)?.data.orEmpty()

    LazyColumn(
        Modifier
            .fillMaxSize()
            .background(BepColors.Background),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Row(
                Modifier.padding(horizontal = ScreenPadding, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Cá nhân", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                RoundIconButton(R.drawable.ic_bell, "Thông báo", nav::openNotifications)
                Spacer(Modifier.width(8.dp))
                RoundIconButton(R.drawable.ic_logout, "Đăng xuất", { confirmSignOut = true }, tint = BepColors.Error)
            }
        }
        item {
            Column(
                Modifier
                    .padding(horizontal = ScreenPadding)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.verticalGradient(listOf(BepColors.BackgroundWarm, Color.White)))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ProfileAvatar(profile?.avatarUrl.orEmpty(), profile?.displayName.orEmpty())
                Spacer(Modifier.height(10.dp))
                if (profile != null) {
                    Text(profile.displayName, style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        profile.bio.ifBlank { "Yêu bếp Việt mỗi ngày" },
                        style = MaterialTheme.typography.bodySmall,
                        color = BepColors.TextSecondary,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth()) {
                        Stat("Công thức", recipesTotal, Modifier.weight(1f), note = recipesTotal?.let { "$recipesPublic công khai" })
                        Stat("Cooksnap", cooksnapsTotal, Modifier.weight(1f))
                        Stat("Lượt quét AI", profile.aiScansCount, Modifier.weight(1f))
                    }
                } else if (profileState is UiState.Error) {
                    Text("Không tải được hồ sơ", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = vm::retryLoad) { Text("Thử lại", color = BepColors.Primary) }
                } else {
                    CircularProgressIndicator(Modifier.size(24.dp), color = BepColors.PrimaryContainer, strokeWidth = 2.dp)
                    Spacer(Modifier.height(8.dp))
                    Text("Đang tải hồ sơ…", style = MaterialTheme.typography.bodySmall, color = BepColors.TextSecondary)
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("Sửa hồ sơ", { showEdit = true }, Modifier.weight(1f), enabled = profile != null, icon = R.drawable.ic_edit)
                    SecondaryButton("Đăng món", nav::openCreateRecipe, Modifier.weight(1f), icon = R.drawable.ic_add)
                }
            }
            Row(Modifier.padding(horizontal = ScreenPadding)) {
                TextButton({ accountOpen = true }) { Text("Tài khoản") }
                TextButton({ nav.openAuthor(vm.uid, profile?.displayName ?: "Cooksnap của tôi") }) { Text("Cooksnap của tôi") }
                if (isAdmin) {
                    TextButton({ nav.openAdmin() }) {
                        Text("Quản trị", color = BepColors.Primary)
                    }
                }
            }
            Column(Modifier.padding(horizontal = ScreenPadding)) {
                TextButton(onClick = {
                    if (android.os.Build.VERSION.SDK_INT >= 33 && !com.example.util.AppNotifications.allowed(appContext)) permissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    else appContext.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, appContext.packageName))
                }) { Text(if (notificationPermission) "Cài đặt thông báo" else "Bật thông báo") }
            }
            Spacer(Modifier.height(12.dp))
            BepTabs(listOf("Món của tôi", "Bộ sưu tập", "Đã lưu"), tab) { tab = it }
            Spacer(Modifier.height(10.dp))
        }
        when (tab) {
            1 -> {
                items(collections, key = { it.id }) { col ->
                    CollectionCard(
                        col.copy(recipeCount = saved.count { it.collectionId == col.id }),
                        onClick = { vm.selectCollection(col.id); nav.switchTab(MainTab.SAVED) },
                        onDelete = { vm.deleteCollection(col.id) }, deleting = col.id in deletingCollections,
                        modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 6.dp)
                    )
                }
                if (collections.isEmpty()) item { EmptyState("Chưa có bộ sưu tập nào.", icon = R.drawable.ic_bookmark) }
            }
            else -> {
                val list = if (tab == 0) mine else saved
                recipeGrid(list, nav::openRecipeDetail, vm::toggleFavorite)
                if (list.isEmpty()) item { EmptyState("Chưa có công thức nào.") }
            }
        }
    }

    if (accountOpen) AccountSecurityDialog { accountOpen = false }
    if (showEdit) {
        TwoFieldDialog(
            title = "Chỉnh sửa hồ sơ",
            firstLabel = "Tên hiển thị",
            secondLabel = "Giới thiệu ngắn",
            confirmText = "Lưu",
            initialFirst = profile?.displayName.orEmpty(),
            initialSecond = profile?.bio.orEmpty(),
            onConfirm = { name, bio -> vm.updateProfile(name, bio, newAvatar) },
            onDismiss = { showEdit = false; newAvatar = null },
            header = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    ProfileAvatar(newAvatar ?: profile?.avatarUrl.orEmpty(), profile?.displayName.orEmpty())
                    TextButton(onClick = { avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Text("Đổi ảnh đại diện", color = BepColors.Primary)
                    }
                }
            }
        )
    }
    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Đăng xuất") },
            text = { Text("Bạn muốn đăng xuất khỏi tài khoản BếpAI?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmSignOut = false
                    nav.signOut()
                }) { Text("Đăng xuất", color = BepColors.Error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmSignOut = false }) { Text("Ở lại", color = BepColors.TextSecondary) }
            }
        )
    }
}

@Composable
private fun Stat(label: String, value: Int?, modifier: Modifier = Modifier, note: String? = null) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value?.toString() ?: "—", style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.labelSmall, color = BepColors.TextSecondary)
        if (note != null) Text(note, style = MaterialTheme.typography.labelSmall, color = BepColors.TextSecondary)
    }
}

// ---------------------------------------------------------------- Notifications

private val notificationFilters = listOf("Tất cả" to "all", "AI" to "ai", "Cộng đồng" to "community")

@Composable
fun NotificationsScreen(nav: AppNavigator) {
    val vm = nav.viewModel
    val state by vm.notificationsState.collectAsStateWithLifecycle()
    var filterLabel by rememberSaveable { mutableStateOf(notificationFilters.first().first) }
    val category = notificationFilters.first { it.first == filterLabel }.second

    val all = (state as? UiState.Success)?.data.orEmpty()
    val list = if (category == "all") all else all.filter { it.category == category }

    Column(
        Modifier
            .fillMaxSize()
            .background(BepColors.Background)
    ) {
        BepTopBar("Thông báo", nav::popBack) {
            TextButton(onClick = vm::markAllNotificationsRead) {
                Text("Đọc tất cả", color = BepColors.Primary)
            }
        }
        ChoiceChipRow(notificationFilters.map { it.first }, filterLabel, { filterLabel = it })
        LazyColumn(
            contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(list, key = { it.id }) { notif ->
                NotificationCard(notif) {
                    vm.markNotificationRead(notif)
                    when (notif.targetType) {
                        "post" -> nav.openPost(notif.targetId)
                        "ai_scan" -> nav.switchTab(MainTab.AI_SCAN)
                        "community" -> nav.switchTab(MainTab.EXPLORE, exploreCommunity = true)
                        "recipe" -> vm.selectRecipeById(notif.targetId)?.let(nav::openRecipeDetail)
                    }
                }
            }
            if (list.isEmpty()) item { EmptyState("Không có thông báo nào.", icon = R.drawable.ic_bell) }
        }
    }
}

@Composable
private fun NotificationCard(item: AppNotification, onClick: () -> Unit) {
    BepCard(
        onClick = onClick,
        color = if (item.unread) BepColors.BackgroundWarm else Color.White,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(14.dp)) {
            Box(
                Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(BepColors.PrimaryFixed),
                contentAlignment = Alignment.Center
            ) {
                BepIcon(
                    when (item.category) {
                        "community" -> R.drawable.ic_heart_filled
                        else -> R.drawable.ic_sparkle
                    },
                    null, Modifier.size(20.dp), tint = BepColors.Primary
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    if (item.unread) {
                        Box(
                            Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(BepColors.PrimaryContainer)
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(item.body, style = MaterialTheme.typography.bodySmall, color = BepColors.TextSecondary)
                if (item.actionLabel.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text("${item.actionLabel} →", color = BepColors.Primary, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
