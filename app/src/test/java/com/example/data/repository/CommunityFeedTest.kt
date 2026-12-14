package com.example.data.repository

import com.example.data.model.CommunityPost
import com.google.firebase.Timestamp
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CommunityFeedTest {
    private fun post(number: Int, author: String = "alice") = CommunityPost(id = "p${number.toString().padStart(3, '0')}", userId = author, caption = "Món $number", createdAt = Timestamp(1000, 0))
    private class Source(var data: List<CommunityPost>) : SocialFeedSource {
        val latest = MutableStateFlow(data.sortedWith(postOrder).firstOrNull())
        val live = mutableMapOf<String, MutableStateFlow<CommunityPost?>>()
        var wait = 0L
        override suspend fun page(spec: FeedSpec, context: SocialContext, cursor: FeedCursor?, offset: Int, size: Int): FeedPage {
            val snapshot = data.toList()
            delay(wait)
            val candidates = snapshot.filter { post -> spec.kind != FeedKind.FOLLOWING || context.following.any { it.id == post.userId && it.id !in context.blockedIds } }
                .sortedWith(postOrder).filter { cursor == null || it.createdAt!! < cursor.timestamp || (it.createdAt == cursor.timestamp && it.id < cursor.id) }
            val page = candidates.take(size)
            return FeedPage(page, page.lastOrNull()?.let { FeedCursor(it.createdAt!!, it.id) } ?: cursor, 0, candidates.size > size)
        }
        override fun newest(spec: FeedSpec, context: SocialContext): Flow<CommunityPost?> = latest
        override fun observePost(id: String): Flow<CommunityPost?> = live.getOrPut(id) { MutableStateFlow(data.firstOrNull { it.id == id }) }
    }
    @Test fun pagesPastFiftyKeepTimestampTiesWithoutDuplicates() = runTest {
        val source = Source((0..62).map { post(it) })
        val feed = CommunityFeed(source, FeedSpec(FeedKind.ALL), backgroundScope, MutableStateFlow(SocialContext(ready = true)))
        feed.attach(); runCurrent()
        assertEquals(20, feed.state.value.posts.size)
        repeat(3) { feed.loadMore(); runCurrent() }
        val ids = feed.state.value.posts.map { it.id }
        assertEquals(63, ids.size); assertEquals(63, ids.toSet().size)
        assertEquals("p062", ids.first()); assertEquals("p000", ids.last())
        assertFalse(feed.state.value.hasMore)
        feed.detach()
    }
    @Test fun liveVisiblePostsReflectEditsAndDeletions() = runTest {
        val source = Source((0..30).map { post(it) })
        val feed = CommunityFeed(source, FeedSpec(FeedKind.ALL), backgroundScope, MutableStateFlow(SocialContext(ready = true)))
        feed.attach(); runCurrent(); feed.watchVisible(setOf("p030")); runCurrent()
        source.live.getValue("p030").value = post(30).copy(caption = "Đã sửa", likesCount = 4)
        runCurrent(); assertEquals("Đã sửa", feed.state.value.posts.first().caption)
        assertEquals(4, feed.state.value.posts.first().likesCount)
        source.live.getValue("p030").value = null
        runCurrent(); assertFalse(feed.state.value.posts.any { it.id == "p030" })
        feed.detach()
    }
    @Test fun newPostsShowIndicatorUntilRefreshAndOldRequestCannotOverwriteRefresh() = runTest {
        val source = Source((0..30).map { post(it) })
        val feed = CommunityFeed(source, FeedSpec(FeedKind.ALL), backgroundScope, MutableStateFlow(SocialContext(ready = true)))
        feed.attach(); runCurrent()
        val added = post(99)
        source.latest.value = added; runCurrent()
        assertTrue(feed.state.value.newPosts)
        assertEquals("p030", feed.state.value.posts.first().id)
        source.wait = 1000
        feed.loadMore(); runCurrent()
        source.data = source.data + added
        feed.refresh(); runCurrent(); advanceTimeBy(1000); runCurrent()
        assertEquals("p099", feed.state.value.posts.first().id)
        assertEquals(20, feed.state.value.posts.size)
        assertFalse(feed.state.value.newPosts)
        feed.detach()
    }
    @Test fun followingChangesAndBlocksRefreshTheFollowingFeed() = runTest {
        val source = Source((0..30).map { post(it, if (it % 2 == 0) "alice" else "bob") })
        val context = MutableStateFlow(SocialContext(ready = true, following = listOf(PersonEdge(id = "bob"))))
        val feed = CommunityFeed(source, FeedSpec(FeedKind.FOLLOWING), backgroundScope, context)
        feed.attach(); runCurrent(); assertTrue(feed.state.value.posts.all { it.userId == "bob" })
        context.value = context.value.copy(blocked = listOf(PersonEdge(id = "bob")))
        runCurrent(); assertTrue(feed.state.value.posts.isEmpty())
        feed.detach()
    }
    @Test fun savedAndBlockedStateOverrideOldPostFlagsWithoutMutatingOtherPeople() {
        val posts = listOf(post(1, "blocked"), post(2, "bob"), post(3, "alice"))
        val context = SocialContext(ready = true, likes = setOf("p002"), saved = listOf(PostMarker("p001"), PostMarker("p002")), blocked = listOf(PersonEdge(id = "blocked")))
        val saved = visibleFeedPosts(posts, context, savedOnly = true)
        assertEquals(listOf("p002"), saved.map { it.id })
        assertTrue(saved.single().liked); assertTrue(saved.single().bookmarked)
        assertEquals(2, visibleFeedPosts(posts, context, savedOnly = false).size)
        val merged = mergeFeedPosts(posts, listOf(post(2, "bob").copy(caption = "Sửa nội dung")))
        assertEquals(3, merged.size); assertEquals("Sửa nội dung", merged.first { it.id == "p002" }.caption)
    }
}
