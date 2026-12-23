package com.example.data.model

import com.example.ui.screens.matchesQuery
import com.example.ui.screens.newAdminError
import com.example.ui.viewmodel.buildStats
import com.google.firebase.Timestamp
import org.junit.Assert.*
import org.junit.Test

class AdminReportItemsTest {
    private val users = listOf(AdminUser(id = "alice", displayName = "Alice"), AdminUser(id = "bob", displayName = "Bob", banned = true))
    private val admins = listOf(AdminMember(id = "boss", email = "boss@example.test"))

    private fun postReport(id: String, postId: String, status: String = "pending", seconds: Long = 1, handledBy: String = "") =
        AdminReport(id = id, userId = "bob", postId = postId, postOwnerId = "alice", captionSnapshot = "Ảnh chụp lúc báo cáo",
            status = status, handledBy = handledBy, createdAt = Timestamp(seconds, 0))

    private fun build(
        postReports: List<AdminReport> = emptyList(), recipeReports: List<AdminReport> = emptyList(),
        posts: List<CommunityPost> = emptyList(), older: Map<String, CommunityPost?> = emptyMap(),
        capped: Boolean = false, recipes: List<UserRecipe> = emptyList()
    ) = buildReportItems(postReports, recipeReports, posts, older, capped, recipes, users, admins)

    @Test fun mergesBothCollectionsWithPendingFirstThenNewest() {
        val items = build(
            postReports = listOf(postReport("a", "p1", "resolved", 9), postReport("b", "p1", "pending", 1)),
            recipeReports = listOf(AdminReport(id = "b", recipeId = "r1", recipeOwnerId = "alice", createdAt = Timestamp(5, 0))),
            posts = listOf(CommunityPost(id = "p1", caption = "Canh chua", authorName = "Alice")),
            recipes = listOf(UserRecipe(id = "r1", title = "Phở bò", authorName = "Alice"))
        )
        assertEquals(listOf("RECIPE:b", "COOKSNAP:b", "COOKSNAP:a"), items.map { it.key })
        assertEquals(listOf("Phở bò", "Canh chua", "Canh chua"), items.map { it.title })
        assertEquals("r1", items.first().targetId)
        assertEquals("alice", items.first().ownerId)
    }

    @Test fun deletedContentKeepsSnapshotAndNames() {
        val item = build(postReports = listOf(postReport("a", "gone", "resolved", handledBy = "boss"))).single()
        assertFalse(item.targetExists)
        assertEquals("Ảnh chụp lúc báo cáo", item.title)
        assertEquals("Alice", item.authorName)
        assertEquals("Bob", item.reporterName)
        assertEquals("boss@example.test", item.handlerName)
    }

    @Test fun oldPostOutsideNewest100IsNotTreatedAsDeleted() {
        val reports = listOf(postReport("a", "old"))
        assertTrue(build(reports, capped = true).single().targetExists)
        assertTrue(build(reports, capped = true, older = mapOf("old" to CommunityPost(id = "old"))).single().targetExists)
        assertFalse(build(reports, capped = true, older = mapOf("old" to null)).single().targetExists)
        assertFalse(build(reports, capped = false).single().targetExists)
    }

    @Test fun statusMatchesWebAdmin() {
        assertEquals(ReportStatus.RESOLVED, reportStatusOf("resolved"))
        assertEquals(ReportStatus.DISMISSED, reportStatusOf("rejected"))
        assertEquals(ReportStatus.DISMISSED, reportStatusOf("dismissed"))
        assertEquals(ReportStatus.PENDING, reportStatusOf("Chờ duyệt"))
    }

    @Test fun overviewCountsReportsSourcesAndContributors() {
        val recipes = listOf(
            UserRecipe(id = "r1", userId = "alice", source = "user"), UserRecipe(id = "r2", userId = "alice", source = "ai"),
            UserRecipe(id = "r3", userId = "bob", source = "")
        )
        val reports = build(
            postReports = listOf(postReport("a", "p1"), postReport("b", "p1", "rejected")),
            recipeReports = listOf(AdminReport(id = "c", recipeId = "r1")), recipes = recipes
        )
        val stats = buildStats(reports, emptyList(), recipes, users)
        assertEquals(1, stats.pendingPostReports)
        assertEquals(1, stats.pendingRecipeReports)
        assertEquals(1, stats.bannedCount)
        assertEquals(2, stats.userRecipesCount)
        assertEquals(listOf("Người dùng" to 2, "Gợi ý AI" to 1, "Catalog mẫu" to 0), stats.sources)
        assertEquals(listOf("alice", "bob"), stats.topContributors.map { it.userId })
        assertEquals(2, stats.recentPending.size)
    }

    @Test fun searchAndNewAdminValidation() {
        assertTrue(matchesQuery("  ", "Phở"))
        assertTrue(matchesQuery("phở", "Canh", "PHỞ bò"))
        assertFalse(matchesQuery("bún", "Phở bò"))
        assertNull(newAdminError("abc_1-2", setOf("boss")))
        assertNotNull(newAdminError("boss", setOf("boss")))
        assertNotNull(newAdminError("a b", emptySet()))
        assertNotNull(newAdminError("", emptySet()))
    }
}
