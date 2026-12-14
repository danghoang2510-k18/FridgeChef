package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.*
import com.example.ui.theme.BepColors
import com.example.ui.viewmodel.BepViewModel
import java.util.Locale

@Composable
internal fun RecipeRatingSection(recipe: UserRecipe, vm: BepViewModel) {
    val state by vm.ratingState.collectAsStateWithLifecycle()
    val saving by vm.ratingSaving.collectAsStateWithLifecycle()
    val summary = (state as? UiState.Success)?.data
    var stars by rememberSaveable(recipe.id) { mutableIntStateOf(0) }
    DisposableEffect(recipe.ratingTarget()) {
        vm.observeRating(recipe)
        onDispose { vm.stopObservingRating() }
    }
    LaunchedEffect(summary?.myStars) { stars = summary?.myStars ?: 0 }
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(when {
            recipe.ratingTarget() == null -> "Lưu công thức để đánh giá món này."
            state is UiState.Error -> "Chưa tải được đánh giá. Hãy kiểm tra kết nối."
            summary == null -> "Đang tải đánh giá…"
            summary.count == 0L -> "Chưa có đánh giá"
            else -> "★ ${String.format(Locale.forLanguageTag("vi-VN"), "%.1f", summary.average)} · ${summary.count} lượt đánh giá"
        }, style = MaterialTheme.typography.bodyMedium)
        if (recipe.ratingTarget() != null) {
            Row {
                (1..5).forEach { value ->
                    TextButton(onClick = { stars = value }, enabled = summary != null && !saving,
                        modifier = Modifier.size(48.dp).semantics { contentDescription = "Chọn $value sao" }, contentPadding = PaddingValues(0.dp)) {
                        Text(if (value <= stars) "★" else "☆", fontSize = 30.sp,
                            color = if (value <= stars) BepColors.Primary else BepColors.TextSecondary)
                    }
                }
            }
            TextButton(onClick = { vm.rateRecipe(recipe, stars) }, enabled = summary != null && stars in 1..5 && stars != summary.myStars && !saving) {
                Text(if (saving) "Đang lưu…" else if ((summary?.myStars ?: 0) > 0) "Cập nhật đánh giá" else "Gửi đánh giá")
            }
            if (state is UiState.Error) TextButton(onClick = { vm.observeRating(recipe) }) { Text("Tải lại đánh giá") }
        }
    }
}
