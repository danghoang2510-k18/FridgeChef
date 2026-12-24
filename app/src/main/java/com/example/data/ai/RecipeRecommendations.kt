package com.example.data.ai

import com.example.data.model.AiDishSuggestion
import com.example.data.model.PantryIngredient
import com.example.data.model.UserRecipe
import com.example.data.model.ingredientLabelKey

private fun ingredientKey(value: String): String = when (val key = ingredientLabelKey(value).replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()) {
    "trứng gà", "trứng vịt" -> "trứng"
    else -> key
}

internal fun ingredientAvailable(name: String, available: List<String>): Boolean {
    val wanted = ingredientKey(name)
    return wanted.isNotEmpty() && available.any {
        val have = ingredientKey(it)
        have.isNotEmpty() && (wanted == have || " $wanted ".contains(" $have ") || " $have ".contains(" $wanted "))
    }
}

internal fun suggestionRequestKey(ingredients: List<String>, spices: List<String>, style: String): String =
    listOf(ingredients.map(::ingredientLabelKey).distinct().sorted(), spices.map(::ingredientLabelKey).distinct().sorted(), listOf(ingredientLabelKey(style))).toString()

internal data class RecipeCandidate(val recipe: UserRecipe, val sourceLabel: String)

/** Availability counts ingredient types, never guesses quantities or nutrition. Null means not loaded. */
internal fun withPantryAvailability(recipe: UserRecipe, available: List<String>?): UserRecipe {
    val required = recipe.ingredients.distinctBy { ingredientKey(it.name) }
        .filter { ingredientKey(it.name) !in setOf("nước", "nước lọc", "") }
    val percent = if (available == null || required.isEmpty()) -1 else
        required.count { ingredientAvailable(it.name, available) } * 100 / required.size
    return recipe.copy(matchPercent = percent, ingredients = recipe.ingredients.map {
        it.copy(owned = available != null && ingredientAvailable(it.name, available))
    })
}

/** Recipes using at least one of the fridge ingredients, best match first. */
internal fun recipesUsingPantry(recipes: List<UserRecipe>, ingredients: List<String>): List<UserRecipe> =
    recipes.filter { recipe -> recipe.ingredients.any { ingredientAvailable(it.name, ingredients) } }
        .sortedByDescending { it.matchPercent }

/** Fridge entries a cooked dish used up: selected, not a spice, and listed in the recipe. */
internal fun usedUpIngredients(recipe: UserRecipe, pantry: List<PantryIngredient>): List<PantryIngredient> =
    pantry.filter { item -> item.selected && !item.pantryItem && recipe.ingredients.any { ingredientAvailable(it.name, listOf(item.name)) } }

/** Small per-account, in-memory cache. Incomplete AI responses are never cached. */
internal class RecipeDetailCache(private val capacity: Int = 24) {
    private val entries = object : LinkedHashMap<String, UserRecipe>(capacity, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, UserRecipe>?): Boolean = size > capacity
    }
    fun get(id: String): UserRecipe? = entries[id]
    suspend fun resolve(suggestion: AiDishSuggestion, create: suspend (UserRecipe) -> UserRecipe): UserRecipe {
        if (!suggestion.needsDetails) return suggestion.recipe
        entries[suggestion.recipe.id]?.let { return it }
        val full = create(suggestion.recipe)
        require(full.steps.isNotEmpty() && full.steps.all { it.instruction.isNotBlank() } &&
            full.ingredients.isNotEmpty() && full.ingredients.all { it.name.isNotBlank() }) { "AI chưa trả đủ hướng dẫn. Vui lòng thử lại." }
        entries[suggestion.recipe.id] = full
        return full
    }
}

internal fun matchRecipeCandidates(candidates: List<RecipeCandidate>, ingredients: List<String>, spices: List<String>, style: String): List<AiDishSuggestion> {
    val available = ingredients + spices
    return candidates.distinctBy { it.recipe.id }.mapNotNull { candidate ->
        val recipe = candidate.recipe
        if (recipe.steps.isEmpty() || recipe.ingredients.isEmpty()) return@mapNotNull null
        val required = recipe.ingredients.distinctBy { ingredientKey(it.name) }.filter { ingredientKey(it.name) !in setOf("nước", "nước lọc") }
        if (required.isEmpty() || required.none { ingredientAvailable(it.name, ingredients) }) return@mapNotNull null
        val owned = required.count { ingredientAvailable(it.name, available) }
        val missing = required.filterNot { ingredientAvailable(it.name, available) }.map { it.name }
        AiDishSuggestion(
            recipe.copy(matchPercent = owned * 100 / required.size, ingredients = recipe.ingredients.map { it.copy(owned = ingredientAvailable(it.name, available)) }),
            "Có $owned/${required.size} nguyên liệu",
            if (missing.isEmpty()) "Có đủ loại nguyên liệu; kiểm tra thêm định lượng." else "Cần thêm: ${missing.joinToString(", ")}",
            "", candidate.sourceLabel
        )
    }.sortedWith(compareByDescending<AiDishSuggestion> { it.recipe.matchPercent }
        .thenByDescending { style.contains("20") && it.recipe.totalMinutes <= 20 }
        .thenBy { it.recipe.totalMinutes }).take(5)
}
