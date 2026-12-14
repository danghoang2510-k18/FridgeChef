package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.RecipeIngredient
import com.example.data.model.RecipeStep
import com.example.ui.components.BepCard
import com.example.ui.components.SecondaryButton
import com.example.ui.components.SmallIconAction
import java.util.UUID

internal data class IngredientEditorRow(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "", val amount: String = "", val unit: String = ""
)

internal data class StepEditorRow(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "", val instruction: String = "", val durationSeconds: String = "180",
    val heatLevel: String = "Lửa vừa", val tip: String = ""
)

internal val IngredientRowsSaver = listSaver<List<IngredientEditorRow>, String>(
    save = { rows -> rows.flatMap { listOf(it.id, it.name, it.amount, it.unit) } },
    restore = { data -> data.chunked(4).map { IngredientEditorRow(it[0], it[1], it[2], it[3]) } }
)
internal val StepRowsSaver = listSaver<List<StepEditorRow>, String>(
    save = { rows -> rows.flatMap { listOf(it.id, it.title, it.instruction, it.durationSeconds, it.heatLevel, it.tip) } },
    restore = { data -> data.chunked(6).map { StepEditorRow(it[0], it[1], it[2], it[3], it[4], it[5]) } }
)

internal fun recipeIngredients(rows: List<IngredientEditorRow>): List<RecipeIngredient> {
    val filled = rows.filter { it.name.isNotBlank() || it.amount.isNotBlank() || it.unit.isNotBlank() }
    require(filled.isNotEmpty()) { "Vui lòng thêm ít nhất một nguyên liệu." }
    require(filled.all { it.name.isNotBlank() }) { "Vui lòng nhập tên cho từng nguyên liệu." }
    require(filled.size <= 40 && filled.all { it.name.trim().length <= 80 && it.amount.trim().length <= 30 && it.unit.trim().length <= 30 }) {
        "Tối đa 40 nguyên liệu; tên tối đa 80 ký tự, định lượng và đơn vị tối đa 30 ký tự."
    }
    return filled.map { RecipeIngredient(it.name.trim(), it.amount.trim().ifBlank { "1" }, it.unit.trim(), true) }
}

internal fun recipeSteps(rows: List<StepEditorRow>): List<RecipeStep> {
    val filled = rows.filter { it.title.isNotBlank() || it.instruction.isNotBlank() }
    require(filled.isNotEmpty()) { "Vui lòng thêm ít nhất một bước nấu." }
    require(filled.all { it.instruction.isNotBlank() }) { "Vui lòng nhập hướng dẫn cho từng bước." }
    require(filled.size <= 30 && filled.all { it.title.trim().length <= 80 && it.instruction.trim().length <= 400 }) {
        "Tối đa 30 bước; tên bước tối đa 80 ký tự và hướng dẫn tối đa 400 ký tự."
    }
    require(filled.all { it.tip.trim().length <= 200 }) { "Mẹo của từng bước tối đa 200 ký tự." }
    return filled.mapIndexed { index, row ->
        RecipeStep(index + 1, row.title.trim().ifBlank { "Bước ${index + 1}" }, row.instruction.trim(),
            row.durationSeconds.toIntOrNull()?.coerceIn(0, 14400) ?: 180, row.heatLevel, row.tip.trim())
    }
}

@Composable
internal fun IngredientRowsEditor(rows: List<IngredientEditorRow>, onChange: (List<IngredientEditorRow>) -> Unit) {
    Text("Nguyên liệu", style = MaterialTheme.typography.titleMedium)
    rows.forEachIndexed { index, row -> key(row.id) {
        BepCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Nguyên liệu ${index + 1}", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    SmallIconAction(R.drawable.ic_delete, "Xóa nguyên liệu ${index + 1}", {
                        onChange(rows.filterNot { it.id == row.id }.ifEmpty { listOf(IngredientEditorRow()) })
                    })
                }
                OutlinedTextField(row.name, { value -> onChange(rows.map { if (it.id == row.id) it.copy(name = value) else it }) },
                    label = { Text("Tên nguyên liệu *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(row.amount, { value -> onChange(rows.map { if (it.id == row.id) it.copy(amount = value) else it }) },
                        label = { Text("Định lượng") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(row.unit, { value -> onChange(rows.map { if (it.id == row.id) it.copy(unit = value) else it }) },
                        label = { Text("Đơn vị (g, quả...)") }, singleLine = true, modifier = Modifier.weight(1f))
                }
            }
        }
    } }
    SecondaryButton("Thêm nguyên liệu", { onChange(rows + IngredientEditorRow()) }, enabled = rows.size < 40,
        icon = R.drawable.ic_add, modifier = Modifier.fillMaxWidth())
}

@Composable
internal fun StepRowsEditor(rows: List<StepEditorRow>, onChange: (List<StepEditorRow>) -> Unit) {
    Text("Các bước nấu", style = MaterialTheme.typography.titleMedium)
    rows.forEachIndexed { index, row -> key(row.id) {
        BepCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Bước ${index + 1}", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    SmallIconAction(R.drawable.ic_delete, "Xóa bước ${index + 1}", {
                        onChange(rows.filterNot { it.id == row.id }.ifEmpty { listOf(StepEditorRow()) })
                    })
                }
                OutlinedTextField(row.title, { value -> onChange(rows.map { if (it.id == row.id) it.copy(title = value) else it }) },
                    label = { Text("Tên bước") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(row.instruction, { value -> onChange(rows.map { if (it.id == row.id) it.copy(instruction = value) else it }) },
                    label = { Text("Hướng dẫn thực hiện *") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(row.durationSeconds, { value -> onChange(rows.map { if (it.id == row.id) it.copy(durationSeconds = value.filter(Char::isDigit)) else it }) },
                    label = { Text("Hẹn giờ (giây)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(row.tip, { value -> onChange(rows.map { if (it.id == row.id) it.copy(tip = value.take(200)) else it }) },
                    label = { Text("Mẹo cho bước này") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            }
        }
    } }
    SecondaryButton("Thêm bước nấu", { onChange(rows + StepEditorRow()) }, enabled = rows.size < 30,
        icon = R.drawable.ic_add, modifier = Modifier.fillMaxWidth())
}
