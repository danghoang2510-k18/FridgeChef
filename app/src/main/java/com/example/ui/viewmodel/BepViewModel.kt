package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.ai.RecipeCandidate
import com.example.data.ai.RecipeDetailCache
import com.example.data.ai.matchRecipeCandidates
import com.example.data.ai.ingredientAvailable
import com.example.data.ai.suggestionRequestKey
import android.util.LruCache
import kotlinx.coroutines.Job
import kotlinx.coroutines.withTimeout
import com.example.data.ai.BepAiRepository
import com.example.data.ai.YoloVn24Detector
import com.example.data.model.AiDishSuggestion
import com.example.data.model.AppNotification
import com.example.data.model.CommunityPost
import com.example.data.model.PantryIngredient
import com.example.data.model.RecipeCollection
import com.example.data.model.ScannedIngredientDraft
import com.example.data.model.ShoppingItem
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.UserRecipe
import com.example.data.model.*
import com.example.data.repository.AdminRepository
import com.example.data.repository.BepRepository
import com.example.data.repository.CatalogData
import com.example.data.repository.PhotoRepository
import com.example.util.AuthHelper
import com.example.util.switchOnSignIn
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class BepViewModel(
    application: Application,
    val uid: String
) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "BepViewModel"
    }

    private val repository = BepRepository(application)
    private val aiRepository = BepAiRepository()

    /** true khi đúng tài khoản của ViewModel này đang đăng nhập (ViewModel vẫn sống sau khi đăng xuất). */
    private val signedIn: Flow<Boolean> = AuthHelper.authStateFlow().map { it?.uid == uid }.distinctUntilChanged()
    private val reloadCount = MutableStateFlow(0)

    private val adminRepository = AdminRepository(application)
    val isAdmin: StateFlow<Boolean> = signedIn
        .switchOnSignIn(flowOf(false)) { adminRepository.observeIsAdmin(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    private val photoRepository = PhotoRepository(application)
    private val _editingRecipe = MutableStateFlow<UserRecipe?>(null)
    val editingRecipe = _editingRecipe.asStateFlow()
    fun beginCreateRecipe() { _editingRecipe.value = null; resetAutofillState(); resetPublishStates() }
    fun beginEditRecipe(recipe: UserRecipe) {
        require(recipe.canManageRecipe(uid))
        _editingRecipe.value = recipe.copy(id = recipe.managedRecipeId(), originalRecipeId = "")
        resetAutofillState()
        resetPublishStates()
    }
    private val _ratingState = MutableStateFlow<UiState<RecipeRatingSummary>>(UiState.Idle)
    val ratingState = _ratingState.asStateFlow()
    private val _ratingSaving = MutableStateFlow(false)
    val ratingSaving = _ratingSaving.asStateFlow()
    private var ratingJob: Job? = null
    fun observeRating(recipe: UserRecipe) {
        ratingJob?.cancel()
        val target = recipe.ratingTarget()
        if (target == null) { _ratingState.value = UiState.Idle; return }
        _ratingState.value = UiState.Loading
        ratingJob = viewModelScope.launch {
            repository.observeRecipeRating(target)
                .catch { e -> _ratingState.value = UiState.Error(e.localizedMessage ?: "Không tải được đánh giá") }
                .collect { _ratingState.value = UiState.Success(it) }
        }
    }
    fun stopObservingRating() { ratingJob?.cancel() }
    fun rateRecipe(recipe: UserRecipe, stars: Int) {
        val target = recipe.ratingTarget() ?: return
        if (_ratingSaving.value || stars !in 1..5) return
        _ratingSaving.value = true
        viewModelScope.launch {
            try {
                repository.rateRecipe(target, stars)
                    .onSuccess { _toastEvent.tryEmit("Đã lưu đánh giá $stars sao.") }
                    .onFailure { _toastEvent.tryEmit(it.localizedMessage ?: "Không thể lưu đánh giá.") }
            } finally { _ratingSaving.value = false }
        }
    }
    private val _recipeDeleting = MutableStateFlow(false)
    val recipeDeleting = _recipeDeleting.asStateFlow()
    fun deleteRecipe(recipe: UserRecipe, onSuccess: () -> Unit) {
        if (_recipeDeleting.value || !recipe.canManageRecipe(uid)) return
        _recipeDeleting.value = true
        viewModelScope.launch {
            try {
                repository.deleteUserRecipe(recipe)
                    .onSuccess { _toastEvent.tryEmit("Đã xóa công thức."); onSuccess() }
                    .onFailure { _toastEvent.tryEmit(it.localizedMessage ?: "Không thể xóa công thức.") }
            } finally { _recipeDeleting.value = false }
        }
    }
    private val _activeCollectionId = MutableStateFlow<String?>(null)
    val activeCollectionId = _activeCollectionId.asStateFlow()
    fun selectCollection(id: String?) { _activeCollectionId.value = id }
    private val _deletingCollectionIds = MutableStateFlow<Set<String>>(emptySet())
    val deletingCollectionIds = _deletingCollectionIds.asStateFlow()
    fun deleteCollection(id: String) {
        if (id in _deletingCollectionIds.value) return
        _deletingCollectionIds.value += id
        viewModelScope.launch {
            try {
                repository.deleteCollection(id)
                    .onSuccess {
                        if (_activeCollectionId.value == id) selectCollection(null)
                        _toastEvent.tryEmit("Đã xóa bộ sưu tập. Các món vẫn ở trong Đã lưu.")
                    }
                    .onFailure { _toastEvent.tryEmit(it.localizedMessage ?: "Không thể xóa bộ sưu tập. Vui lòng thử lại.") }
            } finally { _deletingCollectionIds.value -= id }
        }
    }
    fun setRecipeCollection(recipe: UserRecipe, collectionId: String) {
        viewModelScope.launch {
            repository.setRecipeCollection(recipe.id, collectionId)
                .onSuccess { _toastEvent.tryEmit(if (collectionId.isBlank()) "Đã bỏ món khỏi bộ sưu tập." else "Đã thêm món vào bộ sưu tập.") }
                .onFailure { _toastEvent.tryEmit(it.localizedMessage ?: "Không thể cập nhật bộ sưu tập.") }
        }
    }
    fun updatePantryDetails(item: PantryIngredient, quantity: String, category: String, freshness: String) {
        viewModelScope.launch {
            repository.updatePantryDetails(item.id, quantity, category, freshness)
                .onSuccess { _toastEvent.tryEmit("Đã cập nhật nguyên liệu.") }
                .onFailure { _toastEvent.tryEmit(it.localizedMessage ?: "Không thể cập nhật nguyên liệu.") }
        }
    }
    private val _recipePublishState = MutableStateFlow<UiState<Unit>>(UiState.Idle)
    val recipePublishState = _recipePublishState.asStateFlow()
    private val _communityPublishState = MutableStateFlow<UiState<Unit>>(UiState.Idle)
    val communityPublishState = _communityPublishState.asStateFlow()
    private val _deletingPostIds = MutableStateFlow<Set<String>>(emptySet())
    val deletingPostIds = _deletingPostIds.asStateFlow()
    fun resetPublishStates() {
        if (_recipePublishState.value !is UiState.Loading) _recipePublishState.value = UiState.Idle
        if (_communityPublishState.value !is UiState.Loading) _communityPublishState.value = UiState.Idle
    }
    private val yoloDetector = YoloVn24Detector(application)

    private val _toastEvent = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val toastEvent: SharedFlow<String> = _toastEvent.asSharedFlow()

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeProfile()
        .asUiState("Không thể tải hồ sơ đầu bếp")

    val pantryState: StateFlow<UiState<List<PantryIngredient>>> = repository.observePantry()
        .asUiState("Không thể tải nguyên liệu tủ lạnh")

    val userRecipesState: StateFlow<UiState<List<UserRecipe>>> = repository.observeUserRecipes()
        .asUiState("Không thể tải công thức đã lưu")

    val collectionsState: StateFlow<UiState<List<RecipeCollection>>> = repository.observeCollections()
        .asUiState("Không thể tải bộ sưu tập")

    val shoppingListState: StateFlow<UiState<List<ShoppingItem>>> = repository.observeShoppingList()
        .asUiState("Không thể tải danh sách đi chợ")

    val communityPostsState: StateFlow<UiState<List<CommunityPost>>> = repository.observeCommunityPosts()
        .asUiState("Không thể tải bảng tin cộng đồng")

    val myCooksnapsCount: StateFlow<UiState<Int>> = repository.observeMyCooksnapsCount()
        .asUiState("Không thể đếm Cooksnap")

    val notificationsState: StateFlow<UiState<List<AppNotification>>> = repository.observeNotifications()
        .asUiState("Không thể tải thông báo")

    val catalogRecipes: StateFlow<List<UserRecipe>> = signedIn
        .switchOnSignIn(emptyFlow()) {
            repository.observeCatalogRecipes().catch { emit(CatalogData.catalogRecipes) }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, CatalogData.catalogRecipes)

    val publicRecipesState = repository.observePublicRecipes().asUiState("Không thể tải công thức công khai")
    val allRecipes: StateFlow<List<UserRecipe>> = combine(userRecipesState, publicRecipesState, pantryState, catalogRecipes) { ownState, publicState, pantry, catalogList ->
        val own = (ownState as? UiState.Success)?.data.orEmpty()
        val public = (publicState as? UiState.Success)?.data.orEmpty().filterNot { shared ->
            shared.userId == uid && own.any { it.id == shared.originalRecipeId }
        }
        val byId = own.associateBy { it.id }
        val catalog = catalogList.map { byId[it.id] ?: it.copy(favorite = false, collectionId = "") }
        (own.filter { recipe -> catalog.none { it.id == recipe.id } } + public.filter { shared -> own.none { it.id == shared.id } } + catalog).map { recipe ->
            val available = (pantry as? UiState.Success)?.data?.filter { it.selected }?.map { it.name }
            com.example.data.ai.withPantryAvailability(recipe, available)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CatalogData.catalogRecipes.map { it.copy(favorite = false, matchPercent = -1) })

    private val _changingVisibility = MutableStateFlow(false)
    val changingVisibility = _changingVisibility.asStateFlow()
    fun changeRecipeVisibility(recipe: UserRecipe, makePublic: Boolean) {
        if (_changingVisibility.value || !recipe.canManageRecipe(uid)) return
        _changingVisibility.value = true
        viewModelScope.launch {
            try {
                repository.changeRecipeVisibility(recipe.managedRecipeId(), makePublic).getOrThrow()
                if (_selectedRecipe.value?.id == recipe.id) _selectedRecipe.value = recipe.copy(visibility = if (makePublic) "public" else "private")
                repository.migrateLegacyCooksnapLinks()
                _toastEvent.tryEmit(if (makePublic) "Công thức đã công khai cho mọi tài khoản." else "Công thức đã chuyển riêng tư.")
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { _toastEvent.tryEmit(e.localizedMessage ?: "Không thể cập nhật chia sẻ.")
            } finally { _changingVisibility.value = false }
        }
    }

    val unreadNotificationsCount: StateFlow<Int> = notificationsState
        .map { state ->
            (state as? UiState.Success)?.data?.count { it.unread } ?: 0
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    private val _scannedBitmap = MutableStateFlow<Bitmap?>(null)
    val scannedBitmap: StateFlow<Bitmap?> = _scannedBitmap.asStateFlow()

    private val _aiScanState = MutableStateFlow<UiState<List<ScannedIngredientDraft>>>(UiState.Idle)
    val aiScanState: StateFlow<UiState<List<ScannedIngredientDraft>>> = _aiScanState.asStateFlow()

    private val _aiSuggestionsState = MutableStateFlow<UiState<List<AiDishSuggestion>>>(UiState.Idle)
    val aiSuggestionsState: StateFlow<UiState<List<AiDishSuggestion>>> = _aiSuggestionsState.asStateFlow()

    private val _aiAutofillState = MutableStateFlow<UiState<UserRecipe>>(UiState.Idle)
    val aiAutofillState: StateFlow<UiState<UserRecipe>> = _aiAutofillState.asStateFlow()

    private val _selectedTasteFilter = MutableStateFlow(CatalogData.cookingStyleFilters.first())
    val selectedTasteFilter: StateFlow<String> = _selectedTasteFilter.asStateFlow()

    private val _selectedSpices = MutableStateFlow<Set<String>>(emptySet())
    val selectedSpices: StateFlow<Set<String>> = _selectedSpices.asStateFlow()

    private val _selectedRecipe = MutableStateFlow<UserRecipe?>(CatalogData.catalogRecipes.first())
    val selectedRecipe: StateFlow<UserRecipe?> = _selectedRecipe.asStateFlow()

    private val _exploreFilterPantryOnly = MutableStateFlow(false)
    val exploreFilterPantryOnly: StateFlow<Boolean> = _exploreFilterPantryOnly.asStateFlow()

    init {
        ensureProfile()
        viewModelScope.launch {
            signedIn.filter { it }.collect { fixOrphanedRecipes() }
        }
    }

    private suspend fun fixOrphanedRecipes() {
        try {
            val count = repository.makeOrphanedRecipesPrivate()
            if (count > 0) _toastEvent.emit("$count công thức đã chuyển về riêng tư vì bản công khai không còn.")
        } catch (e: CancellationException) { throw e
        } catch (e: Exception) { Log.w(TAG, "Orphaned recipe check failed", e) }
    }

    private fun ensureProfile() {
        viewModelScope.launch {
            repository.ensureUserProfile().onSuccess {
                try { repository.migrateLegacyCooksnapLinks() }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { Log.w(TAG, "Cooksnap link migration failed", e) }
            }.onFailure { err ->
                Log.w(TAG, "User seed check failed: ${err.message}")
            }
        }
    }

    /** Nút "Thử lại" khi không tải được hồ sơ: mở lại mọi kết nối dữ liệu của tài khoản. */
    fun retryLoad() {
        reloadCount.value++
        ensureProfile()
    }

    suspend fun syncNotifications() {
        val app = getApplication<Application>()
        com.example.util.AppNotifications.schedule(app)
        repository.observeNotifications().catch { Log.w(TAG, "Notification sync unavailable") }.collect {
            com.example.util.AppNotifications.deliver(app, uid, it)
        }
    }

    fun selectRecipe(recipe: UserRecipe) {
        _selectedRecipe.value = recipe
    }

    fun selectRecipeById(recipeId: String): UserRecipe? {
        val found = allRecipes.value.firstOrNull { it.id == recipeId }
        if (found != null) _selectedRecipe.value = found
        return found
    }

    fun setTasteFilter(filter: String) {
        _selectedTasteFilter.value = filter
    }

    fun toggleSpice(spice: String) {
        val current = _selectedSpices.value.toMutableSet()
        if (!current.add(spice)) current.remove(spice)
        _selectedSpices.value = current
    }

    fun setExplorePantryOnly(enabled: Boolean) {
        _exploreFilterPantryOnly.value = enabled
    }

    fun analyzeFridgePhoto(bitmap: Bitmap, onCompleteNavigate: () -> Unit) {
        _scannedBitmap.value = bitmap
        viewModelScope.launch {
            _aiScanState.value = UiState.Loading
            // isReady loads the model on first use, so keep it off the main thread
            val localDrafts = withContext(Dispatchers.Default) {
                if (yoloDetector.isReady) {
                    yoloDetector.detectIngredients(bitmap)
                        .onSuccess { Log.d(TAG, "On-device YOLO VN-24 detected ${it.size} ingredient(s)") }
                        .onFailure { err ->
                            Log.w(TAG, "On-device YOLO VN-24 failed, falling back to Gemini: ${err.message}")
                        }
                        .getOrNull().orEmpty()
                } else {
                    Log.w(TAG, "On-device YOLO VN-24 not ready, falling back to Gemini")
                    emptyList()
                }
            }

            val result = if (localDrafts.isNotEmpty()) {
                Result.success(localDrafts)
            } else {
                aiRepository.analyzeIngredientsFromImage(bitmap)
            }

            result.onSuccess { parsedDrafts ->
                val drafts = parsedDrafts.distinctBy {
                    com.example.data.model.ingredientLabelKey(it.name)
                }
                _aiScanState.value = UiState.Success(drafts)
                val entities = drafts.map { d ->
                    PantryIngredient(
                        userId = uid,
                        name = d.name,
                        quantity = d.quantity,
                        category = d.category,
                        freshness = d.freshness,
                        pantryItem = d.category == "Gia vị",
                        selected = true
                    )
                }
                repository.addScannedIngredients(entities)
                    .onFailure { err ->
                        _toastEvent.tryEmit("Đã nhận diện nguyên liệu nhưng lỗi đồng bộ: ${err.localizedMessage}")
                    }
                onCompleteNavigate()
            }.onFailure { err ->
                _aiScanState.value = UiState.Error(
                    err.localizedMessage ?: "Không thể phân tích ảnh nguyên liệu."
                )
                _toastEvent.tryEmit(err.localizedMessage ?: "Phân tích ảnh thất bại.")
            }
        }
    }

    private val _matchedSuggestions = MutableStateFlow<List<AiDishSuggestion>>(emptyList())
    val matchedSuggestions = _matchedSuggestions.asStateFlow()
    private val _matchingRecipes = MutableStateFlow(false)
    val matchingRecipes = _matchingRecipes.asStateFlow()
    private val _matchWarning = MutableStateFlow<String?>(null)
    val matchWarning = _matchWarning.asStateFlow()
    private val _preparingRecipeId = MutableStateFlow<String?>(null)
    val preparingRecipeId = _preparingRecipeId.asStateFlow()
    private val previewCache = LruCache<String, List<AiDishSuggestion>>(8)
    private val detailCache = RecipeDetailCache()
    private val previewContexts = LruCache<String, String>(24)
    private var suggestionJob: Job? = null
    private var matchingJob: Job? = null
    private var detailJob: Job? = null
    private var suggestionIngredients = emptyList<String>()
    private var suggestionSpices = emptyList<String>()
    private var suggestionContext = ""
    private var recommendationRun = 0L

    fun cancelSuggestionWork() {
        recommendationRun++
        suggestionJob?.cancel()
        matchingJob?.cancel()
        detailJob?.cancel()
        _preparingRecipeId.value = null
        _matchingRecipes.value = false
        if (_aiSuggestionsState.value is UiState.Loading) _aiSuggestionsState.value = UiState.Idle
    }

    /** Back to the initial AI Bếp state: photo, suggestions, chosen spices and style. The fridge is kept. */
    fun resetAiKitchen() {
        cancelSuggestionWork()
        _scannedBitmap.value = null
        _aiScanState.value = UiState.Idle
        _aiSuggestionsState.value = UiState.Idle
        _matchedSuggestions.value = emptyList()
        _matchWarning.value = null
        _selectedSpices.value = emptySet()
        _selectedTasteFilter.value = CatalogData.cookingStyleFilters.first()
    }

    fun useUpIngredients(recipe: UserRecipe) {
        viewModelScope.launch {
            repository.removeUsedIngredients(recipe)
                .onSuccess { if (it.isNotEmpty()) _toastEvent.tryEmit("Đã trừ khỏi tủ lạnh: ${it.joinToString(", ")}") }
                .onFailure { _toastEvent.tryEmit(it.localizedMessage ?: "Không thể cập nhật tủ lạnh") }
        }
    }

    fun seedCatalog() = viewModelScope.launch {
        repository.seedCatalogRecipes()
            .onSuccess { _toastEvent.tryEmit("Đã thêm công thức mẫu") }
            .onFailure { _toastEvent.tryEmit(it.localizedMessage ?: "Không thể thêm công thức mẫu lên.") }
    }

    fun generateAiSuggestions(onSuccessNavigate: () -> Unit) {
        val pantry = (pantryState.value as? UiState.Success)?.data.orEmpty().filter { it.selected && !it.pantryItem }
        if (pantry.isEmpty()) { _toastEvent.tryEmit("Hãy chọn ít nhất một nguyên liệu."); return }
        cancelSuggestionWork()
        val run = recommendationRun
        val names = pantry.map { it.name }
        val amounts = pantry.map { "${it.name} (${it.quantity})" }
        val spices = _selectedSpices.value.toList()
        val style = _selectedTasteFilter.value
        suggestionIngredients = names
        suggestionSpices = spices
        val key = suggestionRequestKey(amounts, spices, style)
        val context = "Nguyên liệu người dùng có: ${amounts.joinToString()}. Gia vị đã xác nhận: ${spices.joinToString().ifBlank { "chưa xác nhận" }}. Phong cách: $style. Giữ đúng món đã chọn; không mặc định các nguyên liệu khác là có sẵn."
        suggestionContext = context
        val own = (userRecipesState.value as? UiState.Success)?.data.orEmpty()
        val initial = own.map { RecipeCandidate(it, "Kho công thức của bạn") } + catalogRecipes.value.map { RecipeCandidate(it, "Công thức có sẵn") }
        _matchedSuggestions.value = matchRecipeCandidates(initial, names, spices, style)
        _matchWarning.value = null
        _matchingRecipes.value = true
        val cached = previewCache.get(key)
        _aiSuggestionsState.value = cached?.let { UiState.Success(it) } ?: UiState.Loading
        onSuccessNavigate()
        matchingJob = viewModelScope.launch {
            try {
                val loaded = withTimeout(8_000) { repository.loadRecommendationRecipes() }
                _matchedSuggestions.value = matchRecipeCandidates(loaded + initial, names, spices, style)
            } catch (e: TimeoutCancellationException) {
                _matchWarning.value = "Tải công thức cộng đồng quá thời gian. Bạn vẫn xem được món có sẵn và gợi ý AI."
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                _matchWarning.value = "Chưa tải được công thức cộng đồng. Kiểm tra kết nối mạng."
            } finally { if (run == recommendationRun) _matchingRecipes.value = false }
        }
        if (cached == null) suggestionJob = viewModelScope.launch {
            aiRepository.suggestRecipesFromIngredients(amounts, spices, style)
                .onSuccess { previews ->
                    val prepared = previews.map { suggestion ->
                        previewContexts.put(suggestion.recipe.id, context)
                        val required = suggestion.recipe.ingredients
                        val missing = required.filterNot { ingredientAvailable(it.name, names + spices) }
                        suggestion.copy(missingIngredientsText = if (missing.isEmpty()) "Kiểm tra định lượng khi mở công thức." else "Cần thêm: ${missing.joinToString { it.name }}")
                    }
                    previewCache.put(key, prepared)
                    _aiSuggestionsState.value = UiState.Success(prepared)
                }.onFailure { _aiSuggestionsState.value = UiState.Error(it.localizedMessage ?: "Chưa tải được gợi ý AI. Bạn vẫn có thể chọn công thức có sẵn.") }
        }
    }

    fun openSuggestedRecipe(suggestion: AiDishSuggestion, onReady: (UserRecipe) -> Unit) {
        if (_preparingRecipeId.value != null) return
        if (!suggestion.needsDetails) { onReady(suggestion.recipe); return }
        val preview = suggestion.recipe
        detailCache.get(preview.id)?.let { cached ->
            val live = allRecipes.value.firstOrNull { it.id == cached.id }
            onReady(cached.copy(favorite = live?.favorite ?: cached.favorite))
            return
        }
        _preparingRecipeId.value = preview.id
        val run = recommendationRun
        detailJob = viewModelScope.launch {
            try {
                val ready = detailCache.resolve(suggestion) {
                  val full = aiRepository.autofillRecipeDraft(preview.title, previewContexts.get(preview.id) ?: suggestionContext).getOrThrow()
                  full.copy(id = preview.id, title = preview.title, imageKey = preview.imageKey,
                    authorName = "Trợ lý BếpAI", source = "ai", favorite = false, rating = 0.0,
                    ingredients = full.ingredients.map { it.copy(owned = ingredientAvailable(it.name, suggestionIngredients + suggestionSpices)) })
                }
                onReady(ready)
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { _toastEvent.tryEmit(e.localizedMessage ?: "Không tạo được hướng dẫn. Vui lòng thử lại.")
            } finally { if (run == recommendationRun) _preparingRecipeId.value = null }
        }
    }

    fun autofillRecipeFromTitle(dishTitle: String) {
        if (dishTitle.isBlank()) {
            _toastEvent.tryEmit("Hãy nhập tên món ăn trước khi tự động điền với BếpAI.")
            return
        }
        viewModelScope.launch {
            _aiAutofillState.value = UiState.Loading
            val res = aiRepository.autofillRecipeDraft(dishTitle.trim())
            res.onSuccess { draft ->
                _aiAutofillState.value = UiState.Success(draft)
                _toastEvent.tryEmit("BếpAI đã điền sẵn nguyên liệu & các bước nấu!")
            }.onFailure { err ->
                _aiAutofillState.value = UiState.Error(err.localizedMessage ?: "Tự động điền thất bại.")
                _toastEvent.tryEmit(err.localizedMessage ?: "Tự động điền thất bại.")
            }
        }
    }

    fun resetAutofillState() {
        _aiAutofillState.value = UiState.Idle
    }

    fun addManualIngredient(name: String, quantity: String, category: String = "Khác") {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val ing = PantryIngredient(
                userId = uid,
                name = clean,
                quantity = quantity.trim().ifBlank { "Chưa nhập" },
                category = category,
                freshness = "Chưa đánh giá",
                pantryItem = category == "Gia vị",
                selected = true
            )
            repository.addPantryIngredient(ing).onSuccess {
                _toastEvent.tryEmit("Đã thêm $clean vào tủ lạnh")
            }.onFailure { err ->
                _toastEvent.tryEmit(err.localizedMessage ?: "Không thể thêm nguyên liệu")
            }
        }
    }

    fun togglePantryItemSelection(item: PantryIngredient) {
        viewModelScope.launch {
            repository.togglePantrySelection(item.id, !item.selected)
        }
    }

    fun deletePantryItem(item: PantryIngredient) {
        viewModelScope.launch {
            repository.deletePantryIngredient(item.id)
                .onSuccess { _toastEvent.tryEmit("Đã xóa ${item.name}") }
                .onFailure { _toastEvent.tryEmit(it.localizedMessage ?: "Không thể xóa nguyên liệu") }
        }
    }

    fun toggleFavorite(recipe: UserRecipe) {
        viewModelScope.launch {
            val nextFav = !recipe.favorite
            repository.saveOrToggleFavoriteRecipe(recipe, nextFav).onSuccess {
                if (_selectedRecipe.value?.id == recipe.id) {
                    _selectedRecipe.value = recipe.copy(favorite = nextFav, userId = recipe.userId.ifBlank { uid })
                }
                _toastEvent.tryEmit(if (nextFav) "Đã lưu '${recipe.title}'" else "Đã bỏ lưu '${recipe.title}'")
            }.onFailure { err ->
                _toastEvent.tryEmit(err.localizedMessage ?: "Không thể cập nhật yêu thích")
            }
        }
    }

    fun addMissingIngredientsToShoppingList(recipe: UserRecipe, unticked: List<com.example.data.model.RecipeIngredient>) {
        if (pantryState.value !is UiState.Success) { _toastEvent.tryEmit("Hãy chờ tải xong tủ lạnh trước khi thêm đồ thiếu."); return }
        val missing = unticked.filter { it.name.trim().lowercase() !in setOf("nước", "nước lọc") }
        if (missing.isEmpty()) { _toastEvent.tryEmit("Bạn đã có đủ loại nguyên liệu. Hãy kiểm tra thêm định lượng."); return }
        viewModelScope.launch {
            val items = missing.map { ing ->
                ShoppingItem(
                    userId = uid,
                    name = ing.name,
                    amount = "${ing.amount} ${ing.unit}".trim(),
                    recipeTitle = recipe.title,
                    checked = false
                )
            }
            repository.addShoppingItems(items).onSuccess {
                _toastEvent.tryEmit("Đã thêm ${items.size} nguyên liệu vào Danh sách đi chợ")
            }.onFailure { err ->
                _toastEvent.tryEmit(err.localizedMessage ?: "Không thể thêm vào danh sách đi chợ")
            }
        }
    }

    fun addShoppingItemManual(name: String, amount: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.addShoppingItems(
                listOf(ShoppingItem(userId = uid, name = name.trim(), amount = amount.trim(), recipeTitle = "Tự thêm"))
            ).onSuccess {
                _toastEvent.tryEmit("Đã thêm vào Danh sách đi chợ")
            }
        }
    }

    fun toggleShoppingChecked(item: ShoppingItem) {
        viewModelScope.launch {
            repository.toggleShoppingChecked(item.id, !item.checked)
        }
    }

    private var movingToPantry = false

    fun moveShoppingToPantry(items: List<ShoppingItem>) {
        if (movingToPantry || items.isEmpty()) return
        movingToPantry = true
        // shortcut: 200 items per tap keeps one atomic batch under Firestore's 500 writes; the rest stay ticked.
        val bought = items.take(200)
        viewModelScope.launch {
            try {
                repository.moveShoppingToPantry(bought).onSuccess {
                    _toastEvent.tryEmit("Đã cho ${bought.size} thành phần vào tủ lạnh" +
                        if (bought.any { com.example.data.repository.isSpice(it.name) }) ". Gia vị được lưu riêng, không hiện ở AI Bếp." else "")
                }.onFailure { _toastEvent.tryEmit(it.localizedMessage ?: "Không thể cho vào tủ lạnh. Vui lòng thử lại.") }
            } finally { movingToPantry = false }
        }
    }

    fun deleteShoppingItems(items: List<ShoppingItem>) {
        viewModelScope.launch {
            repository.deleteShoppingItems(items.map { it.id })
                .onFailure { _toastEvent.tryEmit(it.localizedMessage ?: "Không thể xóa khỏi danh sách đi chợ.") }
        }
    }

    fun publishRecipe(recipe: UserRecipe, coverUri: String?, onSuccess: (UserRecipe) -> Unit) {
        if (_recipePublishState.value is UiState.Loading) return
        _recipePublishState.value = UiState.Loading
        viewModelScope.launch {
            try {
                val prepared = if (coverUri == null) recipe else recipe.copy(imageKey = photoRepository.upload(Uri.parse(coverUri), public = recipe.visibility == "public"))
                val editing = _editingRecipe.value
                val id = if (editing != null) {
                    require(prepared.id == editing.id) { "Bản nháp chỉnh sửa không còn hợp lệ." }
                    repository.updateUserRecipe(prepared).getOrThrow()
                    editing.id
                } else repository.publishUserRecipe(prepared).getOrThrow()
                _recipePublishState.value = UiState.Success(Unit)
                _toastEvent.tryEmit(if (editing == null) "Đã đăng công thức '${prepared.title}' thành công!" else "Đã cập nhật công thức.")
                _editingRecipe.value = null
                onSuccess(prepared.copy(id = id, userId = uid))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _recipePublishState.value = UiState.Error(e.localizedMessage ?: "Không thể đăng công thức")
            }
        }
    }

    fun createCollection(title: String, subtitle: String) {
        if (title.isBlank()) return
        viewModelScope.launch {
            repository.createCollection(title.trim(), subtitle.trim())
                .onSuccess { _toastEvent.tryEmit("Đã tạo bộ sưu tập '$title'") }
        }
    }

    fun toggleCommunityLike(post: CommunityPost) {
        viewModelScope.launch {
            repository.togglePostLike(post).onFailure { _toastEvent.tryEmit("Không cập nhật được lượt thích. Hãy thử lại.") }
        }
    }

    fun toggleCommunityBookmark(post: CommunityPost) {
        viewModelScope.launch {
            repository.togglePostBookmark(post)
        }
    }

    fun deleteCommunityPost(post: CommunityPost) {
        if (post.userId != uid || post.id in _deletingPostIds.value) return
        _deletingPostIds.value += post.id
        viewModelScope.launch {
            try {
                repository.deleteCommunityPost(post.id)
                    .onSuccess { _toastEvent.tryEmit("Đã xóa bài đăng.") }
                    .onFailure { _toastEvent.tryEmit(it.localizedMessage ?: "Không thể xóa bài đăng. Vui lòng thử lại.") }
            } finally {
                _deletingPostIds.value -= post.id
            }
        }
    }

    private val _editingPost = MutableStateFlow<CommunityPost?>(null)
    val editingPost = _editingPost.asStateFlow()
    /** Recipe just cooked, used to prefill a new Cooksnap. */
    var cookedRecipe: UserRecipe? = null
        private set
    private var savedCookedId = ""

    /** Copies the cooked AI recipe into "Món của tôi" as a public recipe and returns its public id. */
    private suspend fun saveCookedRecipe(recipe: UserRecipe): String {
        // Kept across retries: if only the post failed, trying again must not save the recipe twice.
        if (savedCookedId.isBlank()) {
            val bookmarked = (userRecipesState.value as? UiState.Success)?.data?.firstOrNull { it.id == recipe.id }
            val author = (profileState.value as? UiState.Success)?.data?.displayName?.takeIf { it.isNotBlank() } ?: recipe.authorName
            savedCookedId = repository.publishUserRecipe(recipe.copy(visibility = "public", originalRecipeId = "",
                authorName = author, collectionId = bookmarked?.collectionId.orEmpty())).getOrThrow()
            // The new copy replaces the bookmarked AI recipe, otherwise the dish shows twice in "Đã lưu".
            if (bookmarked?.favorite == true) repository.saveOrToggleFavoriteRecipe(bookmarked, false)
        }
        return "${uid}_$savedCookedId"
    }
    fun beginCooksnap(post: CommunityPost? = null, cooked: UserRecipe? = null) {
        require(post == null || post.userId == uid)
        _editingPost.value = post
        cookedRecipe = cooked
        savedCookedId = ""
        resetPublishStates()
    }
    fun publishCooksnap(caption: String, dish: String, photoUri: String?, recipeId: String, saveRecipe: UserRecipe? = null, onSuccess: () -> Unit) {
        if (caption.isBlank() || dish.isBlank() || _communityPublishState.value is UiState.Loading) return
        val edit = _editingPost.value
        _communityPublishState.value = UiState.Loading
        viewModelScope.launch {
            try {
                val image = if (photoUri != null) photoRepository.upload(Uri.parse(photoUri)) else requireNotNull(edit).imageKey
                if (edit == null) repository.createCommunityPost(caption.trim(), "", dish.trim(), image,
                    linkedRecipeId = if (saveRecipe != null) saveCookedRecipe(saveRecipe) else recipeId).getOrThrow()
                else repository.updateCommunityPost(edit.id, caption.trim(), dish.trim(), image, recipeId).getOrThrow()
                _communityPublishState.value = UiState.Success(Unit)
                _editingPost.value = null
                _toastEvent.tryEmit(if (saveRecipe != null) "Đã đăng Cooksnap và lưu công thức vào Món của tôi." else if (edit == null) "Đã đăng Cooksnap." else "Đã cập nhật Cooksnap.")
                onSuccess()
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { _communityPublishState.value = UiState.Error(e.localizedMessage ?: "Không lưu được Cooksnap.") }
        }
    }

    fun updateProfile(displayName: String, bio: String, photoUri: String? = null) {
        viewModelScope.launch {
            val avatar = try {
                photoUri?.let { _toastEvent.tryEmit("Đang tải ảnh đại diện…"); photoRepository.upload(Uri.parse(it)) }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                _toastEvent.tryEmit("Mạng chậm, chưa cập nhật được hồ sơ. Vui lòng thử lại."); return@launch
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                _toastEvent.tryEmit(e.localizedMessage ?: "Không tải được ảnh đại diện."); return@launch
            }
            repository.updateProfile(displayName, bio, avatar)
                .onSuccess { _toastEvent.tryEmit("Đã cập nhật hồ sơ") }
                .onFailure { err -> _toastEvent.tryEmit(err.localizedMessage ?: "Cập nhật thất bại") }
        }
    }

    fun markNotificationRead(notification: AppNotification) {
        if (!notification.unread) return
        viewModelScope.launch {
            repository.markNotificationRead(notification.id)
        }
    }

    fun markAllNotificationsRead() {
        val list = (notificationsState.value as? UiState.Success)?.data.orEmpty()
        val unreadIds = list.filter { it.unread }.map { it.id }
        if (unreadIds.isEmpty()) return
        viewModelScope.launch {
            repository.markAllNotificationsRead(unreadIds)
                .onSuccess { _toastEvent.tryEmit("Đã đánh dấu tất cả là đã đọc") }
        }
    }

    override fun onCleared() {
        yoloDetector.close()
        super.onCleared()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun <T> Flow<T>.asUiState(defaultErrorMsg: String): StateFlow<UiState<T>> {
        val source = map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                emit(UiState.Error(root.localizedMessage ?: defaultErrorMsg))
            }
        var lastReload = 0
        return signedIn
            .switchOnSignIn(flowOf<UiState<T>>(UiState.Loading)) {
                reloadCount.flatMapLatest { reload ->
                    source.onStart {
                        // Chỉ hiện "đang tải" khi người dùng bấm Thử lại, không nháy mỗi lần mở lại màn hình.
                        if (reload != lastReload) {
                            lastReload = reload
                            emit(UiState.Loading)
                        }
                    }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )
    }
}

class BepViewModelFactory(
    private val application: Application,
    private val uid: String
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(BepViewModel::class.java)) {
            return BepViewModel(application, uid) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
