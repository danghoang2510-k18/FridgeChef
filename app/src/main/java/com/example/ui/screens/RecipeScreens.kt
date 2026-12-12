package com.example.ui.screens

import android.net.Uri
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.RecipeIngredient
import com.example.data.model.RecipeStep
import com.example.data.model.UiState
import com.example.data.model.UserRecipe
import com.example.ui.components.BepCard
import com.example.ui.components.BepFilterChip
import com.example.ui.components.BepIcon
import com.example.ui.components.BepTopBar
import com.example.ui.components.EmptyState
import com.example.ui.components.Pill
import com.example.ui.components.PrimaryButton
import com.example.ui.components.RecipeImage
import com.example.ui.components.RoundIconButton
import com.example.ui.components.ScreenPadding
import com.example.ui.components.SecondaryButton
import com.example.ui.navigation.AppNavigator
import com.example.ui.theme.BepColors
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

// ---------------------------------------------------------------- Recipe detail

@Composable
fun RecipeDetailScreen(nav: AppNavigator) {
    val vm = nav.viewModel
    val selected by vm.selectedRecipe.collectAsStateWithLifecycle()
    val recipe = selected ?: run {
        EmptyState("Chưa chọn công thức.")
        return
    }
    // Servings reset only when a different recipe is opened (not on favourite toggles).
    var servings by rememberSaveable(recipe.id) { mutableIntStateOf(recipe.servings.coerceAtLeast(1)) }
    val ratio = servings / recipe.servings.coerceAtLeast(1).toFloat()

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
                        RoundIconButton(
                            if (recipe.favorite) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline,
                            if (recipe.favorite) "Bỏ lưu" else "Lưu món",
                            { vm.toggleFavorite(recipe) },
                            tint = if (recipe.favorite) BepColors.Error else BepColors.TextPrimary
                        )
                    }
                    Pill(
                        "Khớp ${recipe.matchPercent}% tủ lạnh",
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
                    Text("⭐ ${recipe.rating} • Bởi ${recipe.authorName}", color = BepColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        recipe.story.ifBlank { "Công thức chuẩn vị Việt Nam được tối ưu bởi BếpAI." },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SpecTile("Sơ chế", "${recipe.prepMinutes}p", Modifier.weight(1f))
                        SpecTile("Nấu", "${recipe.cookMinutes}p", Modifier.weight(1f))
                        SpecTile("Kcal", "${recipe.calories}", Modifier.weight(1f))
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
                    recipe.ingredients.forEach { ing -> IngredientRow(ing, ratio) }
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton(
                        stringResource(R.string.detail_add_shopping),
                        onClick = { vm.addMissingIngredientsToShoppingList(recipe) },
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
        Surface(shadowElevation = 8.dp, color = Color.White) {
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
private fun IngredientRow(ing: RecipeIngredient, ratio: Float) {
    var checked by remember(ing) { mutableStateOf(ing.owned) }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { checked = !checked },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked, { checked = it }, colors = CheckboxDefaults.colors(checkedColor = BepColors.Secondary))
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
                    "${(step.durationSeconds / 60).coerceAtLeast(1)}p • ${step.heatLevel}",
                    color = BepColors.TextSecondary,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(step.instruction, style = MaterialTheme.typography.bodyMedium)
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

private val fallbackSteps = listOf(
    RecipeStep(1, "Sơ chế nguyên liệu", "Chuẩn bị đầy đủ nguyên liệu đã chọn.", 180, "Không bật lửa", "Cắt thái đều tay để chín đồng đều."),
    RecipeStep(2, "Chế biến chính", "Thực hiện nấu theo hướng dẫn và nêm nếm vừa ăn.", 300, "Lửa vừa", "Giữ lửa ổn định.")
)

@Composable
fun LiveCookingScreen(nav: AppNavigator) {
    val vm = nav.viewModel
    val context = LocalContext.current
    val view = LocalView.current
    // Snapshot of the recipe when the screen opens, as in the old fragment.
    val recipe = remember { vm.selectedRecipe.value }
    val steps = remember(recipe) { recipe?.steps.orEmpty().ifEmpty { fallbackSteps } }

    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    var keepScreenOn by rememberSaveable { mutableStateOf(true) }
    val step = steps[stepIndex]

    // Timer state, reset whenever the step changes.
    var totalSeconds by remember(stepIndex) { mutableIntStateOf(step.durationSeconds.coerceAtLeast(30)) }
    var remaining by remember(stepIndex) { mutableIntStateOf(totalSeconds) }
    var running by remember(stepIndex) { mutableStateOf(false) }
    var finishedOnce by remember(stepIndex) { mutableStateOf(false) }

    LaunchedEffect(running, stepIndex) {
        while (running && remaining > 0) {
            delay(1000L)
            remaining--
        }
        if (running && remaining <= 0) {
            running = false
            finishedOnce = true
            nav.showMessage("Hết giờ bước ${stepIndex + 1}!")
        }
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

    DisposableEffect(keepScreenOn) {
        view.keepScreenOn = keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    fun speak() {
        val script = "Bước ${stepIndex + 1}. ${step.title}. ${step.instruction}"
        val tts = ttsHolder[0]
        if (ttsReady && tts != null) tts.speak(script, TextToSpeech.QUEUE_FLUSH, null, "step_$stepIndex")
        else nav.showMessage("Đang đọc: ${step.title}")
    }

    fun addSeconds(delta: Int) {
        remaining += delta
        totalSeconds = maxOf(totalSeconds, remaining)
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(BepColors.Background)
    ) {
        BepTopBar(recipe?.title ?: stringResource(R.string.live_title), nav::popBack) {
            Pill(
                if (keepScreenOn) "Đang sáng" else "Sáng màn hình",
                Modifier.clickable { keepScreenOn = !keepScreenOn },
                container = if (keepScreenOn) BepColors.SecondaryLight else BepColors.SurfaceContainer,
                content = if (keepScreenOn) BepColors.Secondary else BepColors.TextSecondary
            )
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ScreenPadding)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Bước ${stepIndex + 1} / ${steps.size}", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Pill(step.heatLevel.ifBlank { "Lửa vừa" }, icon = R.drawable.ic_flame)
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
                TipBox("Mẹo BếpAI: ${step.tip}")
            }
            Spacer(Modifier.height(10.dp))
            SecondaryButton(stringResource(R.string.live_read_step), ::speak, icon = R.drawable.ic_volume_up)

            // Timer card
            Spacer(Modifier.height(16.dp))
            BepCard(color = BepColors.BackgroundWarm, modifier = Modifier.fillMaxWidth()) {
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
                                if (!running && remaining <= 0) {
                                    remaining = totalSeconds
                                    finishedOnce = false
                                }
                                running = !running
                            },
                            icon = if (running) R.drawable.ic_pause else R.drawable.ic_play
                        )
                        SecondaryButton("+30s", { addSeconds(30) })
                        SecondaryButton("+1p", { addSeconds(60) })
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        Surface(shadowElevation = 8.dp, color = Color.White) {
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
                            nav.showMessage("Chúc mừng! Bạn đã hoàn thành món ${recipe?.title.orEmpty()} 🎉")
                            nav.popBack()
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Create recipe

@Composable
fun CreateRecipeScreen(nav: AppNavigator) {
    val vm = nav.viewModel
    val autofillState by vm.aiAutofillState.collectAsStateWithLifecycle()
    val profileState by vm.profileState.collectAsStateWithLifecycle()

    var title by rememberSaveable { mutableStateOf("") }
    var story by rememberSaveable { mutableStateOf("") }
    var prep by rememberSaveable { mutableStateOf("10") }
    var cook by rememberSaveable { mutableStateOf("20") }
    var servings by rememberSaveable { mutableStateOf("2") }
    var difficulty by rememberSaveable { mutableStateOf("Dễ") }
    var ingredientsText by rememberSaveable { mutableStateOf("") }
    var stepsText by rememberSaveable { mutableStateOf("") }
    var tip by rememberSaveable { mutableStateOf("") }
    var coverUri by rememberSaveable { mutableStateOf<String?>(null) }
    var publishing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.resetAutofillState() }

    // Fill the form once when the AI draft arrives.
    LaunchedEffect(autofillState) {
        val draft = (autofillState as? UiState.Success)?.data ?: return@LaunchedEffect
        story = draft.story
        prep = draft.prepMinutes.toString()
        cook = draft.cookMinutes.toString()
        servings = draft.servings.toString()
        tip = draft.aiTip
        difficulty = draft.normalizedDifficulty()
        ingredientsText = draft.ingredients.joinToString("\n") { "${it.name} - ${it.amount} ${it.unit}".trim() }
        stepsText = draft.steps.joinToString("\n") { "${it.stepNumber}. ${it.instruction}" }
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
        val ingredients = ingredientsText.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
            val parts = line.split("-", limit = 2)
            RecipeIngredient(
                name = parts[0].trim(),
                amount = parts.getOrNull(1)?.trim().orEmpty().ifBlank { "1" },
                unit = "",
                owned = true
            )
        }
        val steps = stepsText.lines().map { it.trim() }.filter { it.isNotEmpty() }.mapIndexed { idx, line ->
            RecipeStep(
                stepNumber = idx + 1,
                title = "Bước ${idx + 1}",
                instruction = line.removePrefix("${idx + 1}.").trim(),
                durationSeconds = 180,
                heatLevel = "Lửa vừa"
            )
        }
        val recipe = UserRecipe(
            title = cleanTitle,
            story = story.trim(),
            category = "Món mặn",
            difficulty = difficulty,
            prepMinutes = prep.toIntOrNull()?.coerceIn(1, 300) ?: 10,
            cookMinutes = cook.toIntOrNull()?.coerceIn(1, 300) ?: 20,
            servings = servings.toIntOrNull()?.coerceIn(1, 20) ?: 2,
            calories = 420,
            rating = 5.0,
            matchPercent = 100,
            // Keep a compact catalog key in Firestore; the picked image is only previewed (same as before).
            imageKey = "banh_xeo_rau_muong",
            authorName = (profileState as? UiState.Success)?.data?.displayName ?: "Tôi",
            aiTip = tip.trim(),
            source = "user",
            favorite = true,
            ingredients = ingredients.ifEmpty { listOf(RecipeIngredient("Nguyên liệu chính", "1", "phần", true)) },
            steps = steps.ifEmpty { listOf(RecipeStep(1, "Chế biến", "Chế biến theo khẩu vị gia đình.", 300, "Lửa vừa")) },
            tags = listOf("Tự nấu", "Cơm nhà")
        )
        publishing = true
        vm.publishRecipe(recipe) {
            vm.selectRecipe(recipe)
            nav.popBack()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(BepColors.Background)
            .imePadding()
    ) {
        BepTopBar(stringResource(R.string.create_title), nav::popBack)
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
                    .clickable { coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                contentAlignment = Alignment.Center
            ) {
                if (coverUri != null) {
                    AsyncImage(coverUri, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        BepIcon(R.drawable.ic_gallery, null, Modifier.size(40.dp), tint = BepColors.PrimaryContainer)
                        Text("Chọn ảnh bìa món ăn", color = BepColors.TextSecondary)
                    }
                }
            }

            FormField(title, { title = it }, "Tên món ăn *")
            // AI autofill banner
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(listOf(BepColors.PrimaryFixed, BepColors.BackgroundWarm)))
                    .padding(14.dp)
            ) {
                Text("Nhập tên món rồi để BếpAI điền sẵn nguyên liệu & các bước nấu.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                PrimaryButton(
                    stringResource(R.string.create_ai_autofill),
                    onClick = { vm.autofillRecipeFromTitle(title.trim()) },
                    loading = autofilling,
                    icon = R.drawable.ic_sparkle,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            FormField(story, { story = it }, "Câu chuyện / giới thiệu món", singleLine = false)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FormField(prep, { prep = it.filter(Char::isDigit) }, "Sơ chế (phút)", Modifier.weight(1f), numeric = true)
                FormField(cook, { cook = it.filter(Char::isDigit) }, "Nấu (phút)", Modifier.weight(1f), numeric = true)
                FormField(servings, { servings = it.filter(Char::isDigit) }, "Khẩu phần", Modifier.weight(1f), numeric = true)
            }
            Text("Độ khó", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Dễ", "Trung bình", "Khó").forEach { d ->
                    BepFilterChip(d, difficulty == d, { difficulty = d })
                }
            }
            FormField(ingredientsText, { ingredientsText = it }, "Nguyên liệu (mỗi dòng: Tên - Định lượng)", singleLine = false, minLines = 4)
            FormField(stepsText, { stepsText = it }, "Các bước (mỗi dòng một bước)", singleLine = false, minLines = 4)
            FormField(tip, { tip = it }, "Mẹo nhỏ của bạn", singleLine = false)
            Spacer(Modifier.height(8.dp))
        }
        Surface(shadowElevation = 8.dp, color = Color.White) {
            PrimaryButton(
                stringResource(R.string.create_publish),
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
