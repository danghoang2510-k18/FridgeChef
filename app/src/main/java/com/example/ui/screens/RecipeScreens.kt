package com.example.ui.screens

import android.net.Uri
import com.example.ui.components.BepSwitch
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.RecipeIngredient
import com.example.data.model.RecipeStep
import com.example.data.model.UiState
import com.example.data.model.UserRecipe
import com.example.data.model.canManageRecipe
import com.example.data.model.ratingTarget
import com.example.data.repository.CatalogData
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.example.ui.components.BepCard
import com.example.ui.components.BepFilterChip
import com.example.ui.components.BepIcon
import com.example.ui.components.BepTopBar
import com.example.ui.components.ChoiceChipRow
import com.example.ui.components.EmptyState
import com.example.ui.components.Pill
import com.example.ui.components.PrimaryButton
import com.example.ui.components.RecipeImage
import com.example.ui.components.RoundIconButton
import com.example.ui.components.ScreenPadding
import com.example.ui.components.SecondaryButton
import com.example.ui.navigation.AppNavigator
import com.example.ui.theme.BepColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

// ---------------------------------------------------------------- Recipe detail

@Composable
fun RecipeDetailScreen(nav: AppNavigator) {
    val vm = nav.viewModel
    val selected by vm.selectedRecipe.collectAsStateWithLifecycle()
    val changingVisibility by vm.changingVisibility.collectAsStateWithLifecycle()
    val deleting by vm.recipeDeleting.collectAsStateWithLifecycle()
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showVisibility by remember { mutableStateOf(false) }
    var publicChoice by remember { mutableStateOf(false) }
    var showReport by remember { mutableStateOf(false) }
    val recipe = selected ?: run {
        EmptyState("Chưa chọn công thức.")
        return
    }
    val canReportRecipe = !recipe.canManageRecipe(vm.uid) && recipe.visibility == "public" && recipe.userId.isNotBlank()
    // Servings reset only when a different recipe is opened (not on favourite toggles).
    var servings by rememberSaveable(recipe.id) { mutableIntStateOf(recipe.servings.coerceAtLeast(1)) }
    val ratio = servings / recipe.servings.coerceAtLeast(1).toFloat()
    val pantryState by vm.pantryState.collectAsStateWithLifecycle()
    val pantry = (pantryState as? UiState.Success)?.data.orEmpty().filter { it.selected }
    val available = pantry.map { it.name }
    val required = recipe.ingredients.distinctBy { com.example.data.model.ingredientLabelKey(it.name) }
        .filter { it.name.trim().lowercase() !in setOf("nước", "nước lọc") }
    val matches = required.count { com.example.data.ai.ingredientAvailable(it.name, available) }
    // Rows the user ticked or unticked by hand; every other row follows the fridge.
    val ticks = remember(recipe.id) { androidx.compose.runtime.mutableStateMapOf<Int, Boolean>() }
    val hasIngredient = { index: Int -> ticks[index] ?: com.example.data.ai.ingredientAvailable(recipe.ingredients[index].name, available) }

    if (showVisibility) AlertDialog(onDismissRequest = { showVisibility = false },
        title = { Text("Chia sẻ công thức") },
        text = { Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (publicChoice) "Công khai" else "Riêng tư", Modifier.weight(1f))
                BepSwitch(publicChoice, { publicChoice = it })
            }
        } },
        confirmButton = { TextButton(onClick = { showVisibility = false; vm.changeRecipeVisibility(recipe, publicChoice) }) { Text("Lưu") } },
        dismissButton = { TextButton(onClick = { showVisibility = false }) { Text("Hủy") } })

    if (confirmDelete) AlertDialog(onDismissRequest = { if (!deleting) confirmDelete = false },
        title = { Text("Xóa công thức?") }, text = { Text("Xóa “${recipe.title}” khỏi kho của bạn và danh mục công khai? Không thể khôi phục sau khi xóa.") },
        confirmButton = { TextButton(enabled = !deleting, onClick = { vm.deleteRecipe(recipe) { confirmDelete = false; nav.popBack() } }) { Text(if (deleting) "Đang xóa…" else "Xóa công thức", color = BepColors.Error) } },
        dismissButton = { TextButton(enabled = !deleting, onClick = { confirmDelete = false }) { Text("Hủy") } })

    if (showReport) ReportRecipeDialog(recipe, nav) { showReport = false }

    Column(
        Modifier
            .fillMaxSize()
            .background(BepColors.Background)
    ) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
            item {
                Box {
                    RecipeImage(recipe.imageKey, Modifier.fillMaxWidth().height(280.dp), recipe.title)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        RoundIconButton(R.drawable.ic_back, "Quay lại", nav::popBack)
                        Spacer(Modifier.weight(1f))
                        if (canReportRecipe) {
                            RoundIconButton(R.drawable.ic_flag, "Báo cáo công thức", { showReport = true })
                            Spacer(Modifier.width(8.dp))
                        }
                        Box {
                            RoundIconButton(R.drawable.ic_recipe_settings, "Tùy chọn công thức", { menuOpen = true })
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false },
                                tonalElevation = 0.dp, shadowElevation = 0.dp, containerColor = BepColors.Surface) {
                                if (recipe.canManageRecipe(vm.uid)) {
                                    DropdownMenuItem(text = { Text("Chỉnh sửa công thức") }, enabled = !deleting && !changingVisibility,
                                        onClick = { menuOpen = false; nav.openEditRecipe(recipe) })
                                    DropdownMenuItem(text = { Text(if (recipe.visibility == "public") "Chia sẻ: Công khai" else "Chia sẻ: Riêng tư") }, enabled = !deleting && !changingVisibility,
                                        onClick = { menuOpen = false; publicChoice = recipe.visibility == "public"; showVisibility = true })
                                    DropdownMenuItem(text = { Text("Xóa công thức", color = BepColors.Error) }, enabled = !deleting && !changingVisibility,
                                        onClick = { menuOpen = false; confirmDelete = true })
                                }
                                DropdownMenuItem(text = { Text(if (recipe.favorite) "Loại khỏi Đã lưu" else "Lưu vào danh sách") }, enabled = !deleting,
                                    onClick = { menuOpen = false; vm.toggleFavorite(recipe) })
                                if (canReportRecipe) {
                                    DropdownMenuItem(text = { Text("Báo cáo công thức", color = BepColors.Error) }, enabled = !deleting,
                                        onClick = { menuOpen = false; showReport = true })
                                }
                            }
                        }
                    }
                    if (pantryState is UiState.Success && required.isNotEmpty()) Pill(
                        "Có $matches/${required.size} loại nguyên liệu",
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(12.dp),
                        container = BepColors.SecondaryLight,
                        content = BepColors.Secondary
                    )
                }
            }
            item {
                Column(Modifier.padding(ScreenPadding)) {
                    Text("${recipe.category} • ${recipe.difficulty}", color = BepColors.Primary, style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(4.dp))
                    Text(recipe.title, style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(4.dp))
                    val authorId = recipe.takeIf { it.source == "user" }?.ratingTarget()?.ownerId?.takeIf { it.isNotBlank() }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (recipe.source == "catalog") "Công thức biên soạn sẵn • ${recipe.authorName}" else "Bởi ${recipe.authorName}",
                            color = if (authorId != null) BepColors.Primary else BepColors.TextSecondary, style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f).clickable(enabled = authorId != null) { authorId?.let { nav.openAuthor(it, recipe.authorName) } })
                        if (canReportRecipe) {
                            TextButton(onClick = { showReport = true }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                                BepIcon(R.drawable.ic_flag, null, Modifier.size(16.dp), tint = BepColors.Error)
                                Spacer(Modifier.width(4.dp))
                                Text("Báo cáo", color = BepColors.Error, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    RecipeRatingSection(recipe, vm)
                    Spacer(Modifier.height(10.dp))
                    if (recipe.story.isNotBlank()) Text(
                        recipe.story,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SpecTile("Sơ chế", "${recipe.prepMinutes}p", Modifier.weight(1f))
                        SpecTile("Nấu", "${recipe.cookMinutes}p", Modifier.weight(1f))
                        if (recipe.calories > 0) SpecTile("Kcal (ước tính)", "${recipe.calories}", Modifier.weight(1f))
                        SpecTile("Độ khó", recipe.difficulty, Modifier.weight(1f))
                    }
                    if (recipe.aiTip.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        TipBox(recipe.aiTip)
                    }
                    Spacer(Modifier.height(20.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.detail_ingredients_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(stringResource(R.string.detail_servings_label), color = BepColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.width(8.dp))
                        RoundIconButton(R.drawable.ic_back, "Bớt khẩu phần", { if (servings > 1) servings-- }, size = 32.dp)
                        Text("$servings phần", modifier = Modifier.padding(horizontal = 8.dp), fontWeight = FontWeight.SemiBold)
                        RoundIconButton(R.drawable.ic_add, "Thêm khẩu phần", { if (servings < 20) servings++ }, size = 32.dp)
                    }
                    Spacer(Modifier.height(8.dp))
                    recipe.ingredients.forEachIndexed { index, ing -> IngredientRow(ing, ratio, hasIngredient(index)) { ticks[index] = it } }
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton(
                        stringResource(R.string.detail_add_shopping),
                        onClick = { vm.addMissingIngredientsToShoppingList(recipe, recipe.ingredients.filterIndexed { index, _ -> !hasIngredient(index) }) },
                        icon = R.drawable.ic_shopping_cart,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(20.dp))
                    Text(stringResource(R.string.detail_steps_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    recipe.steps.forEach { step -> StepCard(step) }
                }
            }
        }
        Surface(shadowElevation = 0.dp, color = Color.White) {
            PrimaryButton(
                stringResource(R.string.detail_start_cooking),
                onClick = nav::openLiveCooking,
                icon = R.drawable.ic_play,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(ScreenPadding)
            )
        }
    }
}

@Composable
private fun SpecTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(BepColors.SurfaceContainerLow)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        Text(label, color = BepColors.TextSecondary, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun TipBox(text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(BepColors.BackgroundWarm)
            .padding(12.dp)
    ) {
        BepIcon(R.drawable.ic_lightbulb, null, Modifier.size(20.dp), tint = BepColors.Tertiary)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun IngredientRow(ing: RecipeIngredient, ratio: Float, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked, onCheckedChange, colors = CheckboxDefaults.colors(checkedColor = BepColors.Secondary))
        Text(ing.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text("${scaleAmount(ing.amount, ratio)} ${ing.unit}".trim(), color = BepColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun StepCard(step: RecipeStep) {
    BepCard(modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 5.dp)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill("Bước ${step.stepNumber}")
                Spacer(Modifier.width(8.dp))
                Text(step.title.ifBlank { "Thực hiện" }, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text(
                    stepDurationLabel(step.durationSeconds),
                    color = BepColors.TextSecondary,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(step.instruction, style = MaterialTheme.typography.bodyMedium)
            if (step.tip.isNotBlank()) TipBox("Mẹo: ${step.tip}")
        }
    }
}

private fun scaleAmount(raw: String, ratio: Float): String {
    val parsed = raw.trim().replace(",", ".").toFloatOrNull() ?: return raw
    val scaled = parsed * ratio
    return if (scaled % 1.0f == 0f || scaled >= 10f) {
        scaled.roundToInt().toString()
    } else {
        String.format(Locale.US, "%.1f", scaled).trimEnd('0').trimEnd('.')
    }
}

// ---------------------------------------------------------------- Live cooking

@Composable
fun LiveCookingScreen(nav: AppNavigator) {
    val vm = nav.viewModel
    val context = LocalContext.current
    val view = LocalView.current
    // Snapshot of the recipe when the screen opens, as in the old fragment.
    val recipe = remember { vm.selectedRecipe.value } ?: run { EmptyState("Chưa chọn công thức."); return }
    val steps = remember(recipe) { recipe.steps }
    if (steps.isEmpty()) {
        Column(Modifier.fillMaxSize()) {
            BepTopBar(recipe?.title ?: "Hướng dẫn nấu", nav::popBack)
            Text("Công thức chưa có bước nấu chi tiết.", Modifier.padding(ScreenPadding))
        }
        return
    }

    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    val step = steps[stepIndex]

    val timer = remember(vm.uid, recipe.id, stepIndex) { com.example.util.CookingTimer(context.applicationContext,
        com.example.util.CookingTimer.key(vm.uid, recipe.id, stepIndex), "${recipe.title} — Bước ${stepIndex + 1}: ${step.title}") }
    var clock by remember(timer) { mutableStateOf(timer.read(step.durationSeconds.coerceAtLeast(0))) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    val totalSeconds = clock.total
    val remaining = clock.remaining(now)
    val running = clock.deadline > now
    val finishedOnce = clock.finished || (clock.deadline > 0 && remaining == 0)
    LaunchedEffect(timer) {
        while (true) { now = System.currentTimeMillis(); clock = timer.read(step.durationSeconds.coerceAtLeast(0)); delay(500) }
    }
    var exactPermission by remember { mutableStateOf(timer.exactAllowed()) }
    val timerLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(timerLifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) exactPermission = timer.exactAllowed()
        }
        timerLifecycle.lifecycle.addObserver(observer)
        onDispose { timerLifecycle.lifecycle.removeObserver(observer) }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) nav.showMessage("Chưa được phép hiển thị thông báo hết giờ. Bạn có thể bật trong cài đặt ứng dụng.")
    }
    // Text-to-speech, Vietnamese when available.
    val ttsHolder = remember { arrayOfNulls<TextToSpeech>(1) }
    var ttsReady by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = ttsHolder[0]
                val vi = engine?.setLanguage(Locale.forLanguageTag("vi-VN"))
                if (vi == TextToSpeech.LANG_MISSING_DATA || vi == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine?.language = Locale.getDefault()
                }
                ttsReady = true
            }
        }
        ttsHolder[0] = tts
        onDispose {
            tts.stop()
            tts.shutdown()
        }
    }

    DisposableEffect(view) {
        val previous = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = previous }
    }

    fun speak() {
        val script = "Bước ${stepIndex + 1}. ${step.title}. ${step.instruction}"
        val tts = ttsHolder[0]
        if (ttsReady && tts != null) tts.speak(script, TextToSpeech.QUEUE_FLUSH, null, "step_$stepIndex")
        else nav.showMessage("Đang đọc: ${step.title}")
    }

    val cookingPrefs = remember { context.getSharedPreferences("cooking_settings", android.content.Context.MODE_PRIVATE) }
    var autoRead by remember { mutableStateOf(cookingPrefs.getBoolean("auto_read", false)) }
    LaunchedEffect(stepIndex, autoRead, ttsReady) { if (autoRead && ttsReady) speak() }

    fun addSeconds(delta: Int) { clock = timer.add(clock, delta); now = System.currentTimeMillis() }

    Column(
        Modifier
            .fillMaxSize()
            .background(BepColors.Background)
    ) {
        BepTopBar(recipe?.title ?: stringResource(R.string.live_title), nav::popBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ScreenPadding)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Bước ${stepIndex + 1} / ${steps.size}", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (stepIndex + 1f) / steps.size },
                color = BepColors.PrimaryContainer,
                trackColor = BepColors.PrimaryFixed,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
            )
            Spacer(Modifier.height(14.dp))
            RecipeImage(
                recipe?.imageKey,
                Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(20.dp))
            )
            Spacer(Modifier.height(14.dp))
            Text("Bước ${stepIndex + 1}: ${step.title.ifBlank { "Thực hiện" }}", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Text(step.instruction, style = MaterialTheme.typography.bodyLarge)
            if (step.tip.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                TipBox("Mẹo: ${step.tip}")
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SecondaryButton(stringResource(R.string.live_read_step), ::speak, icon = R.drawable.ic_volume_up)
                Text(stringResource(R.string.live_auto_read), Modifier.weight(1f).padding(horizontal = 12.dp),
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End)
                val label = stringResource(R.string.live_auto_read)
                BepSwitch(autoRead, { on ->
                    autoRead = on
                    cookingPrefs.edit().putBoolean("auto_read", on).apply()
                    if (!on) ttsHolder[0]?.stop()
                }, Modifier.semantics { contentDescription = label })
            }

            // Timer card
            Spacer(Modifier.height(16.dp))
            if (totalSeconds > 0) BepCard(color = BepColors.BackgroundWarm, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            progress = { if (totalSeconds > 0) remaining.toFloat() / totalSeconds else 0f },
                            modifier = Modifier.size(140.dp),
                            color = BepColors.PrimaryContainer,
                            trackColor = BepColors.PrimaryFixed,
                            strokeWidth = 8.dp
                        )
                        Text(
                            String.format(Locale.US, "%02d:%02d", remaining / 60, remaining % 60),
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PrimaryButton(
                            when {
                                running -> "Tạm dừng"
                                finishedOnce -> "Bắt đầu lại"
                                remaining < totalSeconds -> "Tiếp tục"
                                else -> "Bắt đầu"
                            },
                            onClick = {
                                if (android.os.Build.VERSION.SDK_INT >= 33 && !com.example.util.AppNotifications.allowed(context)) permissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                clock = timer.toggle(clock)
                                now = System.currentTimeMillis()
                            },
                            icon = if (running) R.drawable.ic_pause else R.drawable.ic_play,
                            modifier = Modifier.weight(1f)
                        )
                        SecondaryButton("Đặt lại", { clock = timer.reset(step.durationSeconds); now = System.currentTimeMillis() })
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SecondaryButton("-1p", { addSeconds(-60) }, Modifier.weight(1f), enabled = remaining > 60)
                        SecondaryButton("-30s", { addSeconds(-30) }, Modifier.weight(1f), enabled = remaining > 30)
                        SecondaryButton("+30s", { addSeconds(30) }, Modifier.weight(1f))
                        SecondaryButton("+1p", { addSeconds(60) }, Modifier.weight(1f))
                    }
                    if (!exactPermission && android.os.Build.VERSION.SDK_INT >= 31) {
                        TextButton(onClick = {
                            context.startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                android.net.Uri.parse("package:${context.packageName}")))
                        }) { Text("Cho phép hẹn giờ chính xác") }
                    }

                }
            }
            Spacer(Modifier.height(16.dp))
        }
        Surface(shadowElevation = 0.dp, color = Color.White) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(ScreenPadding),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SecondaryButton(
                    stringResource(R.string.live_prev),
                    onClick = { if (stepIndex > 0) stepIndex-- },
                    enabled = stepIndex > 0,
                    modifier = Modifier.weight(1f)
                )
                val isLast = stepIndex == steps.lastIndex
                PrimaryButton(
                    stringResource(if (isLast) R.string.live_finish else R.string.live_next),
                    onClick = {
                        if (!isLast) {
                            stepIndex++
                        } else {
                            nav.openCookingDone()
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Cooking done

@Composable
fun CookingDoneScreen(nav: AppNavigator) {
    val recipe = remember { nav.viewModel.selectedRecipe.value }
    BackHandler { nav.finishCooking() }
    Column(
        Modifier
            .fillMaxSize()
            .background(BepColors.Background)
    ) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(ScreenPadding),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(contentAlignment = Alignment.BottomCenter) {
                RecipeImage(
                    recipe?.imageKey,
                    Modifier
                        .padding(bottom = 36.dp)
                        .fillMaxWidth()
                        .height(300.dp)
                        .clip(RoundedCornerShape(28.dp))
                )
                Surface(shape = CircleShape, color = BepColors.BackgroundWarm, border = BorderStroke(4.dp, BepColors.Background), modifier = Modifier.size(72.dp)) {
                    Box(contentAlignment = Alignment.Center) { Text("🎉", fontSize = 32.sp) }
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("Bạn đã nấu xong", style = MaterialTheme.typography.titleMedium, color = BepColors.TextSecondary)
            Spacer(Modifier.height(4.dp))
            Text(
                recipe?.title ?: "Món ăn",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = BepColors.Primary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "Chụp lại thành phẩm và khoe với cộng đồng nhé.",
                style = MaterialTheme.typography.bodyMedium,
                color = BepColors.TextSecondary,
                textAlign = TextAlign.Center
            )
        }
        Surface(color = Color.White) {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(ScreenPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrimaryButton("Chia sẻ thành phẩm", { nav.openCooksnap(recipe) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_gallery)
                SecondaryButton("Về trang chủ", nav::finishCooking, Modifier.fillMaxWidth(), icon = R.drawable.ic_home)
            }
        }
    }
}

// ---------------------------------------------------------------- Create recipe

@Composable
fun CreateRecipeScreen(nav: AppNavigator) {
    val vm = nav.viewModel
    val editingRecipe by vm.editingRecipe.collectAsStateWithLifecycle()
    val edit = editingRecipe
    val editId by rememberSaveable { mutableStateOf(edit?.id) }
    if (editId != null && edit == null) {
        Column { BepTopBar("Chỉnh sửa công thức", nav::popBack); Text("Phiên chỉnh sửa đã kết thúc. Hãy mở lại công thức.", Modifier.padding(ScreenPadding)) }
        return
    }
    val autofillState by vm.aiAutofillState.collectAsStateWithLifecycle()
    val profileState by vm.profileState.collectAsStateWithLifecycle()

    var title by rememberSaveable { mutableStateOf(edit?.title.orEmpty()) }
    var publicRecipe by rememberSaveable { mutableStateOf(edit?.visibility == "public") }
    var story by rememberSaveable { mutableStateOf(edit?.story.orEmpty()) }
    var prep by rememberSaveable { mutableStateOf((edit?.prepMinutes ?: 10).toString()) }
    var cook by rememberSaveable { mutableStateOf((edit?.cookMinutes ?: 20).toString()) }
    var servings by rememberSaveable { mutableStateOf((edit?.servings ?: 2).toString()) }
    var category by rememberSaveable {
        mutableStateOf(
            edit?.category?.takeIf { it in CatalogData.recipeCategories }
                ?: CatalogData.recipeCategories.first()
        )
    }
    var difficulty by rememberSaveable { mutableStateOf(edit?.difficulty ?: "Dễ") }
    var ingredientRows by rememberSaveable(stateSaver = IngredientRowsSaver) { mutableStateOf(edit?.ingredients?.map { IngredientEditorRow(name = it.name, amount = it.amount, unit = it.unit) }?.ifEmpty { listOf(IngredientEditorRow()) } ?: listOf(IngredientEditorRow())) }
    var stepRows by rememberSaveable(stateSaver = StepRowsSaver) { mutableStateOf(edit?.steps?.map { StepEditorRow(title = it.title, instruction = it.instruction, durationSeconds = it.durationSeconds.toString(), heatLevel = it.heatLevel, tip = it.tip) }?.ifEmpty { listOf(StepEditorRow()) } ?: listOf(StepEditorRow())) }
    var tip by rememberSaveable { mutableStateOf(edit?.aiTip.orEmpty()) }
    var coverUri by rememberSaveable { mutableStateOf<String?>(null) }
    val publishState by vm.recipePublishState.collectAsStateWithLifecycle()
    val publishing = publishState is UiState.Loading
    var appliedAutofill by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = publishing) { }

    LaunchedEffect(Unit) { vm.resetAutofillState(); vm.resetPublishStates() }

    // Fill the form once when the AI draft arrives.
    LaunchedEffect(autofillState) {
        val draft = (autofillState as? UiState.Success)?.data ?: return@LaunchedEffect
        val signature = draft.toString()
        if (signature == appliedAutofill) return@LaunchedEffect
        appliedAutofill = signature
        story = draft.story
        prep = draft.prepMinutes.toString()
        cook = draft.cookMinutes.toString()
        servings = draft.servings.toString()
        tip = draft.aiTip
        if (draft.category in CatalogData.recipeCategories) {
            category = draft.category
        }
        difficulty = draft.normalizedDifficulty()
        ingredientRows = draft.ingredients.map { IngredientEditorRow(name = it.name, amount = it.amount, unit = it.unit) }
            .ifEmpty { listOf(IngredientEditorRow()) }
        stepRows = draft.steps.map { StepEditorRow(title = it.title, instruction = it.instruction,
            durationSeconds = it.durationSeconds.toString(), heatLevel = it.heatLevel, tip = it.tip) }
            .ifEmpty { listOf(StepEditorRow()) }
    }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) coverUri = uri.toString()
    }
    val autofilling = autofillState is UiState.Loading

    fun publish() {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            nav.showMessage("Vui lòng nhập tên món ăn.")
            return
        }
        val ingredients: List<RecipeIngredient>
        val steps: List<RecipeStep>
        try {
            ingredients = recipeIngredients(ingredientRows)
            steps = recipeSteps(stepRows)
        } catch (e: IllegalArgumentException) {
            nav.showMessage(e.message ?: "Vui lòng kiểm tra nguyên liệu và các bước nấu.")
            return
        }
        val recipe = UserRecipe(
            id = edit?.id.orEmpty(),
            userId = edit?.userId.orEmpty(),
            title = cleanTitle,
            story = story.trim(),
            category = category,
            difficulty = difficulty,
            prepMinutes = prep.toIntOrNull()?.coerceIn(0, 600) ?: 10,
            cookMinutes = cook.toIntOrNull()?.coerceIn(0, 600) ?: 20,
            servings = servings.toIntOrNull()?.coerceIn(1, 30) ?: 2,
            calories = edit?.calories ?: 0,
            rating = 0.0,
            matchPercent = 0,
            imageKey = edit?.imageKey ?: "illustration",
            authorName = edit?.authorName ?: (profileState as? UiState.Success)?.data?.displayName ?: "Tôi",
            aiTip = tip.trim(),
            source = "user",
            visibility = if (publicRecipe) "public" else "private",
            favorite = edit?.favorite ?: true,
            collectionId = edit?.collectionId.orEmpty(),
            ingredients = ingredients,
            steps = steps,
            tags = edit?.tags ?: listOf("Tự nấu", "Cơm nhà")
        )
        vm.publishRecipe(recipe, coverUri) { savedRecipe ->
            vm.selectRecipe(savedRecipe)
            nav.popBack()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(BepColors.Background)
            .imePadding()
    ) {
        BepTopBar(if (edit == null) stringResource(R.string.create_title) else "Chỉnh sửa công thức", { if (!publishing) nav.popBack() })
        Row(Modifier.fillMaxWidth().padding(horizontal = ScreenPadding), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (publicRecipe) "Công khai" else "Riêng tư", style = MaterialTheme.typography.titleSmall)
            }
            BepSwitch(publicRecipe, { publicRecipe = it }, enabled = !publishing)
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Cover picker
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(BepColors.BackgroundWarm)
                    .clickable(enabled = !publishing) { coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                contentAlignment = Alignment.Center
            ) {
                if (coverUri == null && edit != null) {
                    RecipeImage(edit.imageKey, Modifier.fillMaxSize(), "Ảnh bìa hiện tại")
                } else if (coverUri != null) {
                    AsyncImage(coverUri, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        BepIcon(R.drawable.ic_gallery, null, Modifier.size(40.dp), tint = BepColors.PrimaryContainer)
                        Text("Chọn ảnh bìa món ăn", color = BepColors.TextSecondary)
                    }
                }
            }

            FormField(title, { title = it.take(120) }, "Tên món ăn *")
            PrimaryButton(
                stringResource(R.string.create_ai_autofill),
                onClick = { vm.autofillRecipeFromTitle(title.trim()) },
                loading = autofilling,
                icon = R.drawable.ic_sparkle,
                modifier = Modifier.fillMaxWidth()
            )
            FormField(story, { story = it.take(500) }, "Câu chuyện / giới thiệu món", singleLine = false)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FormField(prep, { prep = it.filter(Char::isDigit) }, "Sơ chế (phút)", Modifier.weight(1f), numeric = true)
                FormField(cook, { cook = it.filter(Char::isDigit) }, "Nấu (phút)", Modifier.weight(1f), numeric = true)
                FormField(servings, { servings = it.filter(Char::isDigit) }, "Khẩu phần", Modifier.weight(1f), numeric = true)
            }
            Text("Danh mục món", style = MaterialTheme.typography.titleSmall)
            ChoiceChipRow(CatalogData.recipeCategories, category, { category = it })
            Text("Độ khó", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Dễ", "Trung bình", "Khó").forEach { d ->
                    BepFilterChip(d, difficulty == d, { difficulty = d })
                }
            }
            IngredientRowsEditor(ingredientRows) { ingredientRows = it }
            StepRowsEditor(stepRows) { stepRows = it }
            FormField(tip, { tip = it.take(500) }, "Mẹo nhỏ của bạn", singleLine = false)
            if (publishState is UiState.Error) {
                Text((publishState as UiState.Error).message, color = BepColors.Error, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(8.dp))
        }
        Surface(shadowElevation = 0.dp, color = Color.White) {
            PrimaryButton(
                if (edit == null) stringResource(R.string.create_publish) else "Lưu thay đổi",
                onClick = ::publish,
                loading = publishing,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(ScreenPadding)
            )
        }
    }
}

@Composable
private fun FormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    singleLine: Boolean = true,
    minLines: Int = 1,
    numeric: Boolean = false
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        minLines = minLines,
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = if (numeric) KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number) else KeyboardOptions.Default,
        modifier = modifier
    )
}

@Composable
private fun ReportRecipeDialog(recipe: UserRecipe, nav: AppNavigator, onDismiss: () -> Unit) {
    val reasons = listOf(
        "spam" to "Spam hoặc quảng cáo",
        "inappropriate" to "Nội dung không phù hợp",
        "misinformation" to "Thông tin sai lệch",
        "harassment" to "Quấy rối hoặc xúc phạm",
        "other" to "Lý do khác"
    )
    var reason by remember { mutableStateOf(reasons.first().first) }
    var details by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Báo cáo công thức") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                reasons.forEach { (id, label) ->
                    Row(
                        Modifier.fillMaxWidth().clickable(enabled = !busy) { reason = id },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = reason == id, onClick = { reason = id }, enabled = !busy)
                        Text(label)
                    }
                }
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it.take(500) },
                    enabled = !busy,
                    label = { Text("Chi tiết (tùy chọn)") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(it, color = BepColors.Error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    try {
                        nav.social.reportRecipe(recipe, reason, details)
                        onDismiss()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        error = "Không gửi được báo cáo. Hãy thử lại."
                    } finally {
                        busy = false
                    }
                }
            }) { Text(if (busy) "Đang gửi…" else "Gửi báo cáo") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Hủy") } }
    )
}
