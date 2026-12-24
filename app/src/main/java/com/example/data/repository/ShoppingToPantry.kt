package com.example.data.repository

import com.example.data.model.PantryIngredient
import com.example.data.model.ShoppingItem
import com.example.data.model.ingredientLabelKey

private val spiceKeys = (CatalogData.pantryStapleSpices +
    listOf("Muối", "Tiêu", "Hạt tiêu", "Hạt nêm", "Bột ngọt", "Bột canh", "Dầu hào", "Dầu mè", "Giấm", "Ớt bột", "Ớt hiểm")).map(::ingredientLabelKey)

/** Matches whole leading words only, so "Dưa muối" and "Ớt chuông" stay ingredients. */
internal fun isSpice(name: String): Boolean =
    ingredientLabelKey(name).let { key -> spiceKeys.any { key == it || key.startsWith("$it ") } }

/** One fridge entry per ingredient; the same ingredient bought for two recipes keeps both amounts. */
internal fun purchasedIngredients(items: List<ShoppingItem>): List<PantryIngredient> =
    items.filter { it.name.isNotBlank() }.groupBy { ingredientLabelKey(it.name) }.values.map { same ->
        val spice = isSpice(same.first().name)
        PantryIngredient(
            name = same.first().name.trim(),
            quantity = same.map { it.amount.trim() }.filter { it.isNotBlank() }.joinToString(" + ").ifBlank { "Chưa nhập" },
            category = if (spice) "Gia vị" else "Khác",
            freshness = "Chưa đánh giá",
            pantryItem = spice
        )
    }
