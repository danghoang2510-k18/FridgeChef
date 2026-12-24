package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.UiState
import com.example.data.model.UserRecipe
import com.example.ui.components.BepTopBar
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.ScreenPadding
import com.example.ui.navigation.AppNavigator
import com.example.ui.theme.BepColors

@Composable
internal fun CooksnapComposer(nav: AppNavigator, recipes: List<UserRecipe>, onDismiss: () -> Unit) {
    val vm = nav.viewModel
    val state by vm.communityPublishState.collectAsStateWithLifecycle()
    val edit by vm.editingPost.collectAsStateWithLifecycle()
    val editId = edit?.id
    val originalEditId by rememberSaveable { mutableStateOf(editId) }
    if (originalEditId != null && editId != originalEditId) {
        com.example.ui.components.EmptyState("Phiên chỉnh sửa đã kết thúc. Hãy mở lại bài đăng."); return
    }
    var linkChanged by rememberSaveable(editId) { mutableStateOf(false) }
    val publishing = state is UiState.Loading
    var photoUri by rememberSaveable(editId) { mutableStateOf<String?>(null) }
    var caption by rememberSaveable(editId) { mutableStateOf(edit?.caption.orEmpty()) }
    var dish by rememberSaveable(editId) { mutableStateOf((edit?.recipeTitle ?: vm.cookedRecipe?.title).orEmpty().take(120)) }
    var query by rememberSaveable { mutableStateOf("") }
    val linkable = recipes.filter { it.visibility == "public" || it.source == "catalog" }
    var selectedId by rememberSaveable(editId) {
        mutableStateOf(if (edit != null) edit?.recipeId?.takeIf { it.isNotBlank() }
            else vm.cookedRecipe?.id?.takeIf { id -> linkable.any { it.id == id } })
    }
    val selected = linkable.firstOrNull { it.id == selectedId }
    val aiRecipe = vm.cookedRecipe?.takeIf { edit == null && it.source == "ai" }
    var saveAiRecipe by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.resetPublishStates() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) photoUri = uri.toString()
    }

    BackHandler(enabled = publishing) { /* Wait for the active upload before leaving. */ }
        Surface(color = BepColors.Background, modifier = Modifier.fillMaxSize().imePadding()) {
            Column(Modifier.fillMaxSize()) {
                BepTopBar(if (edit == null) "Chia sẻ Cooksnap" else "Chỉnh sửa Cooksnap", onBack = { if (!publishing) onDismiss() })
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (photoUri == null && edit != null) com.example.ui.components.RecipeImage(edit!!.imageKey, Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(18.dp)))
                    if (photoUri != null) {
                        AsyncImage(photoUri, "Ảnh món ăn đã chọn", contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(18.dp)))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton(if (photoUri == null && edit == null) "Thêm ảnh món ăn *" else "Đổi ảnh", {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }, enabled = !publishing, icon = R.drawable.ic_gallery, modifier = Modifier.weight(1f))
                        if (photoUri != null) TextButton(onClick = { photoUri = null }, enabled = !publishing) { Text("Bỏ ảnh") }
                    }
                    OutlinedTextField(dish, { dish = it.take(120) }, label = { Text("Tên món ăn *") },
                        enabled = !publishing && selectedId == null, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(caption, { caption = it.take(600) }, label = { Text("Chia sẻ cảm nhận *") },
                        enabled = !publishing, minLines = 3, supportingText = { Text("${caption.length}/600") },
                        modifier = Modifier.fillMaxWidth())
                    Text(if (aiRecipe != null) "Công thức từ BếpAI" else "Liên kết công thức", style = MaterialTheme.typography.titleMedium)
                    if (aiRecipe != null) {
                        Row(Modifier.fillMaxWidth().background(BepColors.SecondaryLight, RoundedCornerShape(12.dp))
                            .toggleable(saveAiRecipe, enabled = !publishing, role = Role.Checkbox) { saveAiRecipe = it }.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(saveAiRecipe, onCheckedChange = null, enabled = !publishing)
                            Column {
                                Text("Lưu công thức này vào Món của tôi", style = MaterialTheme.typography.titleSmall)
                                Text("Công thức sẽ ở chế độ công khai và gắn vào bài đăng để mọi người nấu theo. Bạn có thể chuyển sang riêng tư sau.",
                                    style = MaterialTheme.typography.bodySmall, color = BepColors.TextSecondary)
                            }
                        }
                    } else if (selectedId != null) {
                        Text(selected?.title ?: edit?.recipeTitle.orEmpty(), style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.fillMaxWidth().background(BepColors.SecondaryLight, RoundedCornerShape(12.dp)).padding(14.dp))
                        TextButton({ selectedId = null; linkChanged = true }, enabled = !publishing) { Text("Bỏ liên kết / Chọn công thức khác") }
                    } else {
                        OutlinedTextField(query, { query = it }, label = { Text("Tìm công thức để đính kèm") },
                            enabled = !publishing, singleLine = true, modifier = Modifier.fillMaxWidth())
                        val matches = linkable.filter { it.title.contains(query.trim(), ignoreCase = true) }.take(6)
                        if (matches.isEmpty()) Text("Không tìm thấy công thức.", style = MaterialTheme.typography.bodySmall)
                        matches.forEach { recipe ->
                            TextButton(onClick = { selectedId = recipe.id; dish = recipe.title; linkChanged = true }, enabled = !publishing) { Text(recipe.title) }
                        }
                    }
                    if (state is UiState.Error) Text((state as UiState.Error).message, color = BepColors.Error)
                    Spacer(Modifier.height(8.dp))
                }
                Surface(color = BepColors.Background) {
                    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = ScreenPadding, vertical = 12.dp)) {
                        PrimaryButton(if (publishing) "Đang lưu..." else if (edit != null) "Lưu thay đổi" else "Đăng Cooksnap", {
                            val recipeId = selected?.let { if (it.source == "catalog" || it.originalRecipeId.isNotBlank()) it.id else "${it.userId}_${it.id}" }
                                ?: if (!linkChanged) edit?.recipeId.orEmpty() else ""
                            vm.publishCooksnap(caption, dish, photoUri, recipeId, saveRecipe = aiRecipe.takeIf { saveAiRecipe }, onSuccess = { if (edit == null) nav.social.postsChanged(); if (vm.cookedRecipe != null) nav.finishCooking(shared = true) else onDismiss() })
                        }, loading = publishing, enabled = (photoUri != null || edit != null) && caption.isNotBlank() && dish.isNotBlank(),
                            modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
}
