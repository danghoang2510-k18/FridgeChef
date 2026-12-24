package com.example.data.ai

import com.example.data.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class RecipeRecommendationsTest {
    @Test fun `pantry availability replaces stale percentages and distinguishes loading from empty pantry`() {
        val recipe = UserRecipe(matchPercent = 100, ingredients = listOf(
            RecipeIngredient("Trứng", owned = true), RecipeIngredient("Cà chua", owned = true), RecipeIngredient("Nước")))
        assertEquals(-1, withPantryAvailability(recipe, null).matchPercent)
        val empty = withPantryAvailability(recipe, emptyList())
        assertEquals(0, empty.matchPercent)
        assertFalse(empty.ingredients.first().owned)
        assertEquals(50, withPantryAvailability(recipe, listOf("Trứng gà")).matchPercent)
        assertEquals(100, withPantryAvailability(recipe, listOf("Trứng gà", "Cà chua")).matchPercent)
    }
    private fun recipe(id: String, vararg names: String) = UserRecipe(id = id, title = id,
        ingredients = names.map { RecipeIngredient(name = it) },
        steps = listOf(RecipeStep(instruction = "Nấu chín")))
    private fun suggestion(recipe: UserRecipe, preview: Boolean) = AiDishSuggestion(recipe, "", "", "", needsDetails = preview)

    @Test fun `matching keeps authors and excludes unrelated recipes and duplicates`() {
        val community = recipe("shared", "Cà chua", "Trứng", "Muối").copy(authorName = "Minh Anh")
        val matches = matchRecipeCandidates(listOf(
            RecipeCandidate(community, "Cộng đồng"), RecipeCandidate(community, "Trùng"),
            RecipeCandidate(recipe("fish", "Cá"), "Cộng đồng"),
            RecipeCandidate(recipe("empty", "Cà chua").copy(steps = emptyList()), "Cộng đồng")
        ), listOf("CÀ CHUA", "Trứng gà"), emptyList(), "")
        assertEquals(1, matches.size)
        assertEquals("Minh Anh", matches.single().recipe.authorName)
        assertEquals(66, matches.single().recipe.matchPercent)
        assertFalse(matches.single().recipe.ingredients.last().owned)
        assertFalse(matches.single().needsDetails)
    }
    @Test fun `matching keeps only the five best recipes`() {
        val recipes = (1..8).map { n -> recipe("r$n", "Cà chua", *Array(n) { "Món thiếu $it" }) }
        val matches = matchRecipeCandidates(recipes.reversed().map { RecipeCandidate(it, "") }, listOf("Cà chua"), emptyList(), "")
        assertEquals(listOf("r1", "r2", "r3", "r4", "r5"), matches.map { it.recipe.id })
    }
    @Test fun `fridge filter keeps recipes using any ingredient and puts the best match first`() {
        val all = listOf(recipe("one", "Thịt bò", "Hành", "Tỏi"), recipe("none", "Cá"), recipe("both", "Cà chua", "Thịt bò"))
            .map { withPantryAvailability(it, listOf("Cà chua", "Thịt bò")) }
        assertEquals(listOf("both", "one"), recipesUsingPantry(all, listOf("Cà chua", "Thịt bò")).map { it.id })
        assertTrue(recipesUsingPantry(all, emptyList()).isEmpty())
    }
    @Test fun `cooking uses up only selected ingredients that the recipe lists`() {
        val pantry = listOf(PantryIngredient(name = "Rau muống"), PantryIngredient(name = "Thịt ba chỉ"), PantryIngredient(name = "Trứng gà"),
            PantryIngredient(name = "Đậu hũ", selected = false), PantryIngredient(name = "Hành lá", pantryItem = true))
        val dish = recipe("banh xeo", "Bột bánh xèo pha sẵn", "Tôm tươi bóc vỏ", "Thịt ba chỉ thái mỏng", "Rau muống nhặt khúc", "Giá đỗ & hành lá", "Đậu hũ")
        assertEquals(listOf("Rau muống", "Thịt ba chỉ"), usedUpIngredients(dish, pantry).map { it.name })
    }
    @Test fun `Vietnamese ingredient names keep meaningful accents`() {
        assertFalse(ingredientAvailable("Cá", listOf("Cà")))
        assertFalse(ingredientAvailable("Cá", listOf("Cà chua")))
        assertTrue(ingredientAvailable("Trứng", listOf("Trứng gà")))
    }
    @Test fun `cache request key ignores ordering but respects quantities spices style and accents`() {
        val key = suggestionRequestKey(listOf("Cà chua (2 quả)", "Trứng (1 quả)"), listOf("Muối"), "Nhanh")
        assertEquals(key, suggestionRequestKey(listOf("TRỨNG (1 QUẢ)", "Cà chua (2 quả)"), listOf("Muối"), "Nhanh"))
        assertNotEquals(key, suggestionRequestKey(listOf("Cà chua (3 quả)", "Trứng (1 quả)"), listOf("Muối"), "Nhanh"))
        assertNotEquals(key, suggestionRequestKey(listOf("Cà chua (2 quả)", "Trứng (1 quả)"), emptyList(), "Nhanh"))
        assertNotEquals(suggestionRequestKey(listOf("Cá"), emptyList(), ""), suggestionRequestKey(listOf("Cà"), emptyList(), ""))
    }
    @Test fun `known recipes never call AI and a selected preview generates details once`() = runBlocking {
        val cache = RecipeDetailCache()
        var calls = 0
        val full = recipe("full", "Trứng")
        cache.resolve(suggestion(full, false)) { calls++; error("Should not generate known recipes") }
        assertEquals(0, calls)
        val preview = suggestion(full.copy(steps = emptyList()), true)
        cache.resolve(preview) { calls++; full }
        cache.resolve(preview) { calls++; full }
        assertEquals(1, calls)
    }
    @Test fun `failed or incomplete details can be retried and are not cached`() = runBlocking {
        val cache = RecipeDetailCache()
        val full = recipe("full", "Trứng")
        val preview = suggestion(full.copy(steps = emptyList()), true)
        try { cache.resolve(preview) { error("offline") }; fail() } catch (_: IllegalStateException) { }
        try { cache.resolve(preview) { it }; fail() } catch (_: IllegalArgumentException) { }
        assertNull(cache.get("full"))
        assertEquals(full, cache.resolve(preview) { full })
    }
}
