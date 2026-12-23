package com.example.data.ai

import com.example.data.model.*
import org.junit.Assert.*
import org.junit.Test

class RecipeAccessTest {
    @Test fun `private public and saved copies share a rating identity but not management rights`() {
        val original = UserRecipe(id = "dish", userId = "alice", source = "user")
        val shared = original.copy(id = "alice_dish", originalRecipeId = "dish", visibility = "public")
        val saved = shared.copy(userId = "bob", visibility = "private")
        assertEquals(original.ratingTarget(), shared.ratingTarget())
        assertEquals(original.ratingTarget(), saved.ratingTarget())
        assertTrue(original.canManageRecipe("alice"))
        assertTrue(shared.canManageRecipe("alice"))
        assertFalse(saved.canManageRecipe("bob"))
        assertFalse(original.canManageRecipe("bob"))
        assertEquals("dish", shared.managedRecipeId())
    }
    @Test fun `a changed vote replaces the old stars without adding another voter`() {
        val first = nextRecipeRating(RecipeRatingSummary(), 4)
        assertEquals(RecipeRatingSummary(4, 1, 4), first)
        val changed = nextRecipeRating(first, 2)
        assertEquals(RecipeRatingSummary(2, 1, 2), changed)
        assertEquals(2.0, changed.average, 0.001)
        assertEquals(0.0, RecipeRatingSummary().average, 0.001)
        assertThrows(IllegalArgumentException::class.java) { nextRecipeRating(first, 6) }
    }
    @Test fun `unsaved AI drafts are not rateable and catalog identities survive saving`() {
        assertNull(UserRecipe(id = "ai_draft", source = "ai").ratingTarget())
        val catalog = UserRecipe(id = "catalog_thit_kho_tau", source = "catalog")
        assertEquals(catalog.ratingTarget(), catalog.copy(userId = "bob").ratingTarget())
        assertFalse(catalog.copy(userId = "bob").canManageRecipe("bob"))
    }
    @Test fun `only originals whose public copy is gone are orphaned`() {
        val live = UserRecipe(id = "live", visibility = "public")
        val removed = UserRecipe(id = "removed", visibility = "public")
        val hidden = UserRecipe(id = "private", visibility = "private")
        assertEquals(listOf("removed"), orphanedPublicRecipeIds(listOf(live, removed, hidden), setOf("alice_live"), "alice"))
    }
}
