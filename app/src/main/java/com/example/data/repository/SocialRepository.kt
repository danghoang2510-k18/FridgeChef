package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.CommunityPost
import com.google.firebase.Timestamp
import com.google.firebase.firestore.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.tasks.await

@androidx.annotation.Keep
@IgnoreExtraProperties
data class PersonEdge(@DocumentId val id: String = "", val userId: String = "", val displayName: String = "", val createdAt: Timestamp? = null)
@androidx.annotation.Keep
@IgnoreExtraProperties
data class PostMarker(@DocumentId val id: String = "", val createdAt: Timestamp? = null)
data class SocialContext(val ready: Boolean = false, val likes: Set<String> = emptySet(), val saved: List<PostMarker> = emptyList(),
    val following: List<PersonEdge> = emptyList(), val blocked: List<PersonEdge> = emptyList(), val error: String? = null) {
    val blockedIds get() = blocked.map { it.id }.toSet()
}
enum class FeedKind { ALL, FOLLOWING, SAVED, AUTHOR }
data class FeedSpec(val kind: FeedKind, val authorId: String = "")
data class FeedCursor(val timestamp: Timestamp, val id: String)
data class FeedPage(val posts: List<CommunityPost>, val cursor: FeedCursor?, val offset: Int, val hasMore: Boolean)

internal val postOrder = compareByDescending<CommunityPost> { it.createdAt }.thenByDescending { it.id }
internal fun mergeFeedPosts(old: List<CommunityPost>, next: List<CommunityPost>): List<CommunityPost> =
    (old.associateBy { it.id } + next.associateBy { it.id }).values.sortedWith(postOrder)
internal fun visibleFeedPosts(posts: List<CommunityPost>, context: SocialContext, savedOnly: Boolean): List<CommunityPost> {
    val saved = context.saved.map { it.id }.toSet()
    return posts.filter { it.userId !in context.blockedIds && (!savedOnly || it.id in saved) }
        .map { it.copy(liked = it.id in context.likes, bookmarked = it.id in saved) }
}

interface SocialFeedSource {
    suspend fun page(spec: FeedSpec, context: SocialContext, cursor: FeedCursor?, offset: Int, size: Int = 20): FeedPage
    fun newest(spec: FeedSpec, context: SocialContext): Flow<CommunityPost?>
    fun observePost(id: String): Flow<CommunityPost?>
}

class SocialRepository(context: Context, private val uid: String) : SocialFeedSource {
    private val db = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
    private fun mine(collection: String) = db.collection("users").document(uid).collection(collection)
    private fun posts() = db.collection("community_posts")
    fun observeContext(): Flow<SocialContext> = combine(
        mine("post_likes").snapshots(), mine("post_bookmarks").orderBy("createdAt", Query.Direction.DESCENDING).snapshots(),
        mine("following").snapshots(), mine("blocked_users").snapshots()
    ) { likes, saved, following, blocked -> SocialContext(true, likes.documents.map { it.id }.toSet(),
        saved.toObjects(PostMarker::class.java), following.toObjects(PersonEdge::class.java), blocked.toObjects(PersonEdge::class.java)) }

    private fun ordered(query: Query): Query = query.orderBy("createdAt", Query.Direction.DESCENDING).orderBy(FieldPath.documentId(), Query.Direction.DESCENDING)
    private fun queries(spec: FeedSpec, context: SocialContext): List<Query> = when (spec.kind) {
        FeedKind.ALL -> listOf(ordered(posts()))
        FeedKind.AUTHOR -> listOf(ordered(posts().whereEqualTo("userId", spec.authorId)))
        FeedKind.FOLLOWING -> context.following.map { it.id }.filterNot { it in context.blockedIds }.chunked(10)
            .map { ordered(posts().whereIn("userId", it)) }
        FeedKind.SAVED -> emptyList()
    }
    override suspend fun page(spec: FeedSpec, context: SocialContext, cursor: FeedCursor?, offset: Int, size: Int): FeedPage = coroutineScope {
        if (spec.kind == FeedKind.SAVED) {
            val slice = context.saved.drop(offset).take(size)
            val items = slice.map { marker -> async { posts().document(marker.id).get(Source.SERVER).await().toObject(CommunityPost::class.java) } }.awaitAll().filterNotNull()
            FeedPage(items, null, offset + slice.size, offset + slice.size < context.saved.size)
        } else {
            val snapshots = queries(spec, context).map { base -> async {
                val query = if (cursor == null) base else base.startAfter(cursor.timestamp, cursor.id)
                query.limit(size.toLong()).get(Source.SERVER).await()
            } }.awaitAll()
            val merged = snapshots.flatMap { it.toObjects(CommunityPost::class.java) }.distinctBy { it.id }.sortedWith(postOrder)
            val items = merged.take(size)
            val last = items.lastOrNull()
            FeedPage(items, last?.createdAt?.let { FeedCursor(it, last.id) } ?: cursor, 0,
                merged.size > size || snapshots.any { it.size() == size })
        }
    }
    override fun newest(spec: FeedSpec, context: SocialContext): Flow<CommunityPost?> {
        val queries = queries(spec, context)
        if (queries.isEmpty()) return flowOf(null)
        return combine(queries.map { query -> query.limit(1).snapshots().map { it.toObjects(CommunityPost::class.java).firstOrNull() } }) {
            it.filterNotNull().sortedWith(postOrder).firstOrNull()
        }
    }
    override fun observePost(id: String): Flow<CommunityPost?> = posts().document(id).snapshots().map { it.toObject(CommunityPost::class.java) }

    suspend fun follow(other: String, name: String, value: Boolean) {
        require(other != uid && other.isNotBlank())
        val ref = mine("following").document(other)
        if (value) db.runTransaction { tx ->
            if (!tx.get(ref).exists()) tx.set(ref, mapOf("userId" to other, "displayName" to name.take(80), "createdAt" to FieldValue.serverTimestamp()))
        }.await()
        else ref.delete().await()
    }
    suspend fun block(other: String, name: String) {
        require(other != uid && other.isNotBlank())
        val ref = mine("blocked_users").document(other)
        db.runTransaction { tx ->
            if (!tx.get(ref).exists()) {
                tx.set(ref, mapOf("userId" to other, "displayName" to name.take(80), "createdAt" to FieldValue.serverTimestamp()))
                tx.delete(db.collection("users").document(other).collection("following").document(uid))
            }
            tx.delete(mine("following").document(other))
        }.await()
    }
    suspend fun unblock(other: String) { mine("blocked_users").document(other).delete().await() }
    suspend fun report(postId: String, reason: String, details: String): Boolean {
        require(reason in setOf("spam", "inappropriate", "misinformation", "harassment", "other"))
        val report = db.collection("community_reports").document("${uid}_$postId")
        return db.runTransaction { tx ->
            val old = tx.get(report)
            if (old.exists()) false else {
                val post = tx.get(posts().document(postId))
                val owner = requireNotNull(post.getString("userId")) { "Bài đăng không còn tồn tại." }
                require(owner != uid)
                tx.set(report, mapOf("userId" to uid, "postId" to postId, "postOwnerId" to owner,
                    "reason" to reason, "details" to details.trim().take(500), "status" to "pending",
                    "captionSnapshot" to post.getString("caption").orEmpty(), "imageSnapshot" to post.getString("imageKey").orEmpty(),
                    "createdAt" to FieldValue.serverTimestamp()))
                true
            }
        }.await()
    }
    suspend fun reportRecipe(publicRecipeId: String, reason: String, details: String): Boolean {
        require(reason in setOf("spam", "inappropriate", "misinformation", "harassment", "other"))
        val report = db.collection("recipe_reports").document("${uid}_$publicRecipeId")
        return db.runTransaction { tx ->
            val old = tx.get(report)
            if (old.exists()) false else {
                val recipe = tx.get(db.collection("public_recipes").document(publicRecipeId))
                val owner = requireNotNull(recipe.getString("userId")) { "Công thức không còn tồn tại." }
                require(owner != uid)
                tx.set(report, mapOf("userId" to uid, "recipeId" to publicRecipeId, "recipeOwnerId" to owner,
                    "reason" to reason, "details" to details.trim().take(500), "status" to "pending",
                    "titleSnapshot" to recipe.getString("title").orEmpty(), "imageSnapshot" to recipe.getString("imageKey").orEmpty(),
                    "createdAt" to FieldValue.serverTimestamp()))
                true
            }
        }.await()
    }
}

data class FeedState(val posts: List<CommunityPost> = emptyList(), val loading: Boolean = false, val initialized: Boolean = false,
    val hasMore: Boolean = true, val error: String? = null, val newPosts: Boolean = false)

/** Cursor pages retain scroll position. Live listeners cover only visible posts and a new-post indicator. */
class CommunityFeed(private val repository: SocialFeedSource, val spec: FeedSpec, private val scope: CoroutineScope, private val context: StateFlow<SocialContext>) {
    private val _state = MutableStateFlow(FeedState())
    val state = _state.asStateFlow()
    private var cursor: FeedCursor? = null
    private var offset = 0
    private var loadJob: Job? = null
    private var contextJob: Job? = null
    private var newestJob: Job? = null
    private val visibleJobs = mutableMapOf<String, Job>()
    private var generation = 0
    private var inputKey: Any? = null
    private var requested = false
    private var lastContextError: String? = null
    private var active = false
    private var liveIds: Set<String> = emptySet()
    fun attach() {
        active = true
        contextJob?.cancel()
        contextJob = scope.launch {
            context.collect { social ->
                if (social.error != null) { lastContextError = social.error; _state.value = _state.value.copy(error = social.error); return@collect }
                if (!social.ready) return@collect
                if (lastContextError != null && _state.value.error == lastContextError) _state.value = _state.value.copy(error = null)
                lastContextError = null
                val key: Any = when (spec.kind) {
                    FeedKind.FOLLOWING -> social.following.map { it.id }.filterNot { it in social.blockedIds }.sorted()
                    FeedKind.SAVED -> social.saved.map { it.id }
                    else -> spec
                }
                if (!requested || key != inputKey) { inputKey = key; refresh() }
                else if (newestJob == null) watchNewest(social)
            }
        }
    }
    fun detach() {
        active = false; contextJob?.cancel(); newestJob?.cancel(); newestJob = null
        visibleJobs.values.forEach { it.cancel() }; visibleJobs.clear(); liveIds = emptySet()
    }
    fun invalidate() { requested = false; if (active) refresh() }
    fun refresh() {
        if (!context.value.ready) return
        requested = true
        generation++; loadJob?.cancel(); newestJob?.cancel(); newestJob = null
        cursor = null; offset = 0
        visibleJobs.values.forEach { it.cancel() }; visibleJobs.clear(); liveIds = emptySet()
        _state.value = FeedState(posts = _state.value.posts, loading = true)
        load(reset = true)
    }
    fun loadMore() {
        if (!_state.value.initialized || _state.value.loading || !_state.value.hasMore || _state.value.error != null) return
        load(reset = false)
    }
    fun retry() { if (!_state.value.initialized) refresh() else { _state.value = _state.value.copy(error = null); load(false) } }
    private fun load(reset: Boolean) {
        val token = generation
        val social = context.value
        _state.value = _state.value.copy(loading = true, error = null)
        loadJob = scope.launch {
            try {
                val page = repository.page(spec, social, cursor, offset)
                if (token != generation) return@launch
                cursor = page.cursor; offset = page.offset
                val merged = if (spec.kind == FeedKind.SAVED) ((_state.value.posts + page.posts).distinctBy { it.id }) else mergeFeedPosts(if (reset) emptyList() else _state.value.posts, page.posts)
                _state.value = FeedState(merged, initialized = true, hasMore = page.hasMore)
                if (active && newestJob == null) watchNewest(social)
            } catch (e: CancellationException) { throw e
            } catch (_: Exception) {
                if (token == generation) _state.value = _state.value.copy(loading = false, error = "Không tải được Cooksnap. Vui lòng thử lại.")
            }
        }
    }
    private fun watchNewest(social: SocialContext) {
        if (spec.kind == FeedKind.SAVED || !active) return
        newestJob?.cancel()
        newestJob = scope.launch {
            repository.newest(spec, social).catch { /* Refresh and paged reads still expose errors. */ }.collect { post ->
                if (post != null && post.userId !in context.value.blockedIds && !_state.value.loading && _state.value.initialized && _state.value.posts.none { it.id == post.id })
                    _state.value = _state.value.copy(newPosts = true)
            }
        }
    }
    fun watchVisible(ids: Set<String>) {
        if (!active || ids == liveIds) return
        liveIds = ids
        visibleJobs.keys.filter { it !in ids }.toList().forEach { visibleJobs.remove(it)?.cancel() }
        ids.filterNot { it in visibleJobs }.forEach { id ->
            visibleJobs[id] = scope.launch {
                repository.observePost(id).catch { }.collect { post ->
                    val current = _state.value
                    if (current.posts.none { it.id == id }) return@collect
                    _state.value = current.copy(posts = if (post == null) current.posts.filterNot { it.id == id } else current.posts.map { if (it.id == id) post else it })
                }
            }
        }
    }
    fun remove(id: String) { _state.value = _state.value.copy(posts = _state.value.posts.filterNot { it.id == id }) }
}
