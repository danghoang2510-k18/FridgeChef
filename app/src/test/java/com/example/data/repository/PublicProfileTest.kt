package com.example.data.repository

import com.example.data.model.UserRecipe
import org.junit.Assert.*
import org.junit.Test

class PublicProfileTest {
    @Test fun projectionNeverIncludesPrivateAccountFields() {
        val data = mapOf("displayName" to "Đầu bếp Nam", "bio" to "Cơm nhà", "avatarUrl" to "https://example.com/photo",
            "email" to "private@example.test", "recipesCount" to 99, "savedCount" to 34, "aiScansCount" to 20,
            "levelTitle" to "Old badge", "userId" to "wrong_user", "pantry" to listOf("private"))
        val projection = publicProfileProjection("owner", data)
        assertEquals(setOf("userId", "displayName", "bio", "avatarUrl", "updatedAt"), projection.keys)
        assertEquals("owner", projection["userId"])
        assertEquals("Cơm nhà", projection["bio"])
        assertFalse(projection.containsKey("email"))
        assertEquals("", publicProfileProjection("owner", mapOf("displayName" to "Nam"))["bio"])
    }
    @Test fun ownerUsesOriginalPrivateDocumentIdentityAndPrivateRecipesDisappear() {
        val shared = UserRecipe(id = "alice_original", userId = "alice", originalRecipeId = "original", visibility = "public", source = "user")
        val original = shared.copy(id = "original", originalRecipeId = "", favorite = true)
        assertEquals(original, profileRecipeForViewer(shared, listOf(original), "alice"))
        assertNull(profileRecipeForViewer(shared, listOf(original.copy(visibility = "private")), "alice"))
        val early = profileRecipeForViewer(shared, emptyList(), "alice")!!
        assertEquals("original", early.id); assertEquals("", early.originalRecipeId)
    }
    @Test fun visitorFavoriteStateDoesNotTransferOwnershipOrExposeTheirPrivateCopy() {
        val shared = UserRecipe(id = "alice_original", userId = "alice", originalRecipeId = "original", visibility = "public", source = "user", story = "Public story")
        val saved = shared.copy(userId = "bob", favorite = true, collectionId = "bob_private_collection", visibility = "private", story = "Private edited story")
        val visible = profileRecipeForViewer(shared, listOf(saved), "bob")!!
        assertTrue(visible.favorite)
        assertEquals("alice", visible.userId)
        assertEquals("public", visible.visibility)
        assertEquals("Public story", visible.story)
        assertEquals("original", visible.originalRecipeId)
    }
}
