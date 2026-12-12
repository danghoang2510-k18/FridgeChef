package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.AiDishSuggestion
import com.example.data.model.ChefChatMessage
import com.example.data.model.PantryIngredient
import com.example.data.model.UiState
import com.example.data.repository.CatalogData
import com.example.ui.components.BepCard
import com.example.ui.components.BepFilterChip
import com.example.ui.components.BepIcon
import com.example.ui.components.BepTopBar
import com.example.ui.components.FavoriteButton
import com.example.ui.components.Pill
import com.example.ui.components.PrimaryButton
import com.example.ui.components.RecipeImage
import com.example.ui.components.ScreenPadding
import com.example.ui.components.SecondaryButton
import com.example.ui.components.SmallIconAction
import com.example.ui.components.TwoFieldDialog
import com.example.ui.navigation.AppNavigator
import com.example.ui.theme.BepColors

// ---------------------------------------------------------------- AI Scan

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiScanScreen(nav: AppNavigator) {
    val vm = nav.viewModel
    val context = LocalContext.current
    val scannedBitmap by vm.scannedBitmap.collectAsStateWithLifecycle()
    val scanState by vm.aiScanState.collectAsStateWithLifecycle()
    val pantryState by vm.pantryState.collectAsStateWithLifecycle()
    var manualText by rememberSaveable { mutableStateOf("") }

    val analyze: (Bitmap) -> Unit = { bitmap ->
        vm.analyzeFridgePhoto(bitmap) { nav.openConfirmIngredients() }
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp != null) analyze(bmp)
    }
    val pickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val bmp = decodeUriBitmap(context, uri)
            if (bmp != null) analyze(bmp) else nav.showMessage("Không đọc được ảnh đã chọn.")
        }
    }

    val loading = scanState is UiState.Loading
    val freshItems = (pantryState as? UiState.Success)?.data?.filter { !it.pantryItem }.orEmpty()

    Column(
        Modifier
            .fillMaxSize()
            .background(BepColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(ScreenPadding)
    ) {
        Text(stringResource(R.string.ai_scan_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.ai_scan_subtitle), color = BepColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(16.dp))

        // Preview / placeholder with loading overlay
        Box(
            Modifier
                .fillMaxWidth()
                .height(240.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(BepColors.BackgroundWarm)
                .border(BorderStroke(2.dp, BepColors.PrimaryFixed), RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center
        ) {
            val bmp = scannedBitmap
            if (bmp != null) {
                Image(bmp.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    BepIcon(R.drawable.ic_camera_ai, null, Modifier.size(48.dp), tint = BepColors.PrimaryContainer)
                    Spacer(Modifier.height(8.dp))
                    Text("Chưa có ảnh nguyên liệu", color = BepColors.TextSecondary)
                }
            }
            if (loading) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.White)
                        Spacer(Modifier.height(10.dp))
                        Text("BếpAI đang nhận diện nguyên liệu...", color = Color.White)
                    }
                }
            }
        }
        if (scanState is UiState.Error) {
            Spacer(Modifier.height(8.dp))
            Text((scanState as UiState.Error).message, color = BepColors.Error, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton(
                stringResource(R.string.ai_scan_take_photo),
                onClick = { cameraLauncher.launch(null) },
                enabled = !loading,
                icon = R.drawable.ic_camera_ai,
                modifier = Modifier.weight(1f)
            )
            SecondaryButton(
                stringResource(R.string.ai_scan_pick_gallery),
                onClick = { pickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = !loading,
                icon = R.drawable.ic_gallery,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(20.dp))
        Text("Thêm nhanh nguyên liệu", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = manualText,
                onValueChange = { manualText = it },
                placeholder = { Text(stringResource(R.string.ai_scan_manual_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            PrimaryButton(stringResource(R.string.ai_scan_add_btn), onClick = {
                val text = manualText.trim()
                if (text.isNotEmpty()) {
                    vm.addManualIngredient(text, "1 phần")
                    manualText = ""
                }
            })
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CatalogData.quickScanIngredients.forEach { name ->
                AssistChip(
                    onClick = { vm.addManualIngredient(name, "Vừa đủ") },
                    label = { Text("+ $name") },
                    shape = RoundedCornerShape(50),
                    colors = AssistChipDefaults.assistChipColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, BepColors.BorderSubtle)
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        BepCard(color = BepColors.SecondaryLight, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    "Tủ lạnh hiện có ${freshItems.size} nguyên liệu sẵn sàng",
                    style = MaterialTheme.typography.titleSmall,
                    color = BepColors.Secondary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (freshItems.isEmpty()) "Chưa có nguyên liệu nào. Hãy chụp ảnh hoặc chạm nhanh bên trên."
                    else freshItems.take(8).joinToString(", ") { it.name },
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        PrimaryButton(
            stringResource(R.string.ai_scan_find_recipes),
            onClick = nav::openConfirmIngredients,
            enabled = !loading,
            icon = R.drawable.ic_sparkle,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

private fun decodeUriBitmap(context: Context, uri: Uri): Bitmap? = try {
    val resolver = context.contentResolver
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, _, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        @Suppress("DEPRECATION")
        MediaStore.Images.Media.getBitmap(resolver, uri)
    }
} catch (_: Exception) {
    null
}

// ---------------------------------------------------------------- Confirm ingredients

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConfirmIngredientsScreen(nav: AppNavigator) {
    val vm = nav.viewModel
    val scannedBitmap by vm.scannedBitmap.collectAsStateWithLifecycle()
    val pantryState by vm.pantryState.collectAsStateWithLifecycle()
    val selectedSpices by vm.selectedSpices.collectAsStateWithLifecycle()
    val selectedStyle by vm.selectedTasteFilter.collectAsStateWithLifecycle()
    val suggestionsState by vm.aiSuggestionsState.collectAsStateWithLifecycle()
    var showAddDialog by remember { mutableStateOf(false) }

    val items = (pantryState as? UiState.Success)?.data?.filter { !it.pantryItem }.orEmpty()
    val selectedCount = items.count { it.selected }
    val generating = suggestionsState is UiState.Loading

    Column(
        Modifier
            .fillMaxSize()
            .background(BepColors.Background)
    ) {
        BepTopBar(stringResource(R.string.confirm_title), nav::popBack) {
            SmallIconAction(R.drawable.ic_add, "Thêm nguyên liệu", { showAddDialog = true }, tint = BepColors.Primary)
        }
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                BepCard(color = BepColors.BackgroundWarm, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        val bmp = scannedBitmap
                        if (bmp != null) {
                            Image(
                                bmp.asImageBitmap(), null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                        } else {
                            RecipeImage("mam_com_ca_kho", Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(stringResource(R.string.confirm_banner), style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Đã chọn $selectedCount/${items.size} nguyên liệu tươi cho gợi ý AI",
                                style = MaterialTheme.typography.bodySmall,
                                color = BepColors.TextSecondary
                            )
                        }
                    }
                }
            }
            items(items, key = { it.id }) { item ->
                PantryRow(item, { vm.togglePantryItemSelection(item) }, { vm.deletePantryItem(item) })
            }
            item {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.confirm_spices_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CatalogData.pantryStapleSpices.forEach { spice ->
                        BepFilterChip(spice, spice in selectedSpices, { vm.toggleSpice(spice) })
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.confirm_style_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CatalogData.cookingStyleFilters.forEach { style ->
                        BepFilterChip(style, style == selectedStyle, { vm.setTasteFilter(style) })
                    }
                }
            }
        }
        Surface(shadowElevation = 8.dp, color = Color.White) {
            PrimaryButton(
                if (generating) "BếpAI đang sáng tạo thực đơn..." else stringResource(R.string.confirm_cta),
                onClick = { vm.generateAiSuggestions { nav.openAiSuggestions() } },
                loading = generating,
                icon = R.drawable.ic_sparkle,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(ScreenPadding)
            )
        }
    }

    if (showAddDialog) {
        TwoFieldDialog(
            title = "Thêm nguyên liệu",
            firstLabel = "Tên nguyên liệu (vd: Sườn non)",
            secondLabel = "Định lượng (vd: 350g)",
            confirmText = "Thêm",
            onConfirm = { name, qty -> if (name.isNotBlank()) vm.addManualIngredient(name.trim(), qty.trim()) },
            onDismiss = { showAddDialog = false }
        )
    }
}

@Composable
private fun PantryRow(item: PantryIngredient, onToggle: () -> Unit, onDelete: () -> Unit) {
    BepCard(modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = item.selected,
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(checkedColor = BepColors.PrimaryContainer)
            )
            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                Text(item.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    "${item.quantity} • ${item.category} • ${item.freshness}",
                    style = MaterialTheme.typography.bodySmall,
                    color = BepColors.TextSecondary
                )
            }
            SmallIconAction(R.drawable.ic_delete, "Xóa ${item.name}", onDelete)
        }
    }
}

// ---------------------------------------------------------------- AI suggestions + chef chat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiSuggestionsScreen(nav: AppNavigator) {
    val vm = nav.viewModel
    val state by vm.aiSuggestionsState.collectAsStateWithLifecycle()
    val style by vm.selectedTasteFilter.collectAsStateWithLifecycle()
    val allRecipes by vm.allRecipes.collectAsStateWithLifecycle()
    var showChat by rememberSaveable { mutableStateOf(false) }

    val suggestions = (state as? UiState.Success)?.data.orEmpty()
    val summary = when (val s = state) {
        is UiState.Success -> "BếpAI đã gợi ý ${s.data.size} món theo phong cách '$style'"
        is UiState.Error -> s.message
        else -> "Đang chuẩn bị gợi ý..."
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(BepColors.Background)
    ) {
        BepTopBar(stringResource(R.string.suggestions_title), nav::popBack)
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Pill(summary, icon = R.drawable.ic_sparkle)
            }
            items(suggestions) { suggestion ->
                // Reflect favourite toggles made after the suggestion was generated.
                val live = allRecipes.firstOrNull { it.id.isNotBlank() && it.id == suggestion.recipe.id }
                SuggestionCard(
                    suggestion = if (live != null) suggestion.copy(recipe = suggestion.recipe.copy(favorite = live.favorite)) else suggestion,
                    onDetail = { nav.openRecipeDetail(it) },
                    onCook = {
                        vm.selectRecipe(it)
                        nav.openLiveCooking()
                    },
                    onFavorite = vm::toggleFavorite
                )
            }
        }
        Surface(shadowElevation = 8.dp, color = Color.White) {
            SecondaryButton(
                stringResource(R.string.suggestions_open_chat),
                onClick = { showChat = true },
                icon = R.drawable.ic_sparkle,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(ScreenPadding)
            )
        }
    }

    if (showChat) {
        ModalBottomSheet(onDismissRequest = { showChat = false }, containerColor = Color.White) {
            ChefChatSheet(nav)
        }
    }
}

@Composable
private fun SuggestionCard(
    suggestion: AiDishSuggestion,
    onDetail: (com.example.data.model.UserRecipe) -> Unit,
    onCook: (com.example.data.model.UserRecipe) -> Unit,
    onFavorite: (com.example.data.model.UserRecipe) -> Unit
) {
    val recipe = suggestion.recipe
    BepCard(onClick = { onDetail(recipe) }, modifier = Modifier.fillMaxWidth()) {
        Column {
            Box {
                RecipeImage(recipe.imageKey, Modifier.fillMaxWidth().height(170.dp))
                Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("Khớp ${recipe.matchPercent}%", container = BepColors.SecondaryLight, content = BepColors.Secondary)
                    Pill(suggestion.savingsLabel.ifBlank { "Tận dụng tủ lạnh" }, container = BepColors.TertiaryFixed, content = BepColors.Tertiary)
                }
                FavoriteButton(recipe.favorite, { onFavorite(recipe) }, Modifier.align(Alignment.TopEnd).padding(8.dp))
            }
            Column(Modifier.padding(14.dp)) {
                Text(recipe.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    "⏱ ${recipe.totalMinutes}p • ${recipe.difficulty} • ${recipe.calories} Kcal",
                    style = MaterialTheme.typography.bodySmall,
                    color = BepColors.TextSecondary
                )
                if (suggestion.missingIngredientsText.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(suggestion.missingIngredientsText, style = MaterialTheme.typography.bodySmall, color = BepColors.Primary)
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(BepColors.BackgroundWarm)
                        .padding(10.dp)
                ) {
                    BepIcon(R.drawable.ic_lightbulb, null, Modifier.size(18.dp), tint = BepColors.Tertiary)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (suggestion.substitutionTip.isNotBlank()) "Mẹo thay thế AI: ${suggestion.substitutionTip}"
                        else "Bí quyết BếpAI: ${recipe.aiTip.ifBlank { "Nấu lửa vừa để giữ trọn hương vị." }}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("Xem chi tiết", { onDetail(recipe) }, Modifier.weight(1f))
                    PrimaryButton("Nấu ngay", { onCook(recipe) }, Modifier.weight(1f), icon = R.drawable.ic_play)
                }
            }
        }
    }
}

@Composable
private fun ChefChatSheet(nav: AppNavigator) {
    val vm = nav.viewModel
    val messages by vm.chefChatMessages.collectAsStateWithLifecycle()
    val streaming by vm.isChatStreaming.collectAsStateWithLifecycle()
    var input by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    Column(
        Modifier
            .fillMaxWidth()
            .imePadding()
            .padding(horizontal = ScreenPadding)
            .padding(bottom = 16.dp)
    ) {
        Text("Trợ lý BếpAI", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(10.dp))
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 200.dp, max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages, key = { it.id }) { ChatBubble(it) }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text(stringResource(R.string.suggestions_ask_ai_hint)) },
                shape = RoundedCornerShape(16.dp),
                maxLines = 3,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            com.example.ui.components.RoundIconButton(
                R.drawable.ic_send, "Gửi",
                onClick = {
                    val text = input.trim()
                    if (text.isNotEmpty() && !streaming) {
                        input = ""
                        vm.sendChefChatMessage(text)
                    }
                },
                container = if (streaming) BepColors.SurfaceContainerHigh else BepColors.PrimaryContainer,
                tint = Color.White,
                size = 50.dp
            )
        }
    }
}

@Composable
private fun ChatBubble(message: ChefChatMessage) {
    val fromUser = message.senderIsUser
    Box(Modifier.fillMaxWidth(), contentAlignment = if (fromUser) Alignment.CenterEnd else Alignment.CenterStart) {
        Text(
            if (message.streaming && message.text.isEmpty()) "BếpAI đang trả lời..." else message.text,
            color = if (fromUser) Color.White else BepColors.TextPrimary,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 18.dp, topEnd = 18.dp,
                        bottomStart = if (fromUser) 18.dp else 4.dp,
                        bottomEnd = if (fromUser) 4.dp else 18.dp
                    )
                )
                .background(if (fromUser) BepColors.PrimaryContainer else BepColors.BackgroundWarm)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        )
    }
}
