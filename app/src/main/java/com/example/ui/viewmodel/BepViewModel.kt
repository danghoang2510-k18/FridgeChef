package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.ai.BepAiRepository
import com.example.data.ai.YoloVn24Detector
import com.example.data.model.AiDishSuggestion
import com.example.data.model.AppNotification
import com.example.data.model.ChefChatMessage
import com.example.data.model.CommunityPost
import com.example.data.model.PantryIngredient
import com.example.data.model.RecipeCollection
import com.example.data.model.ScannedIngredientDraft
import com.example.data.model.ShoppingItem
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.UserRecipe
import com.example.data.repository.BepRepository
import com.example.data.repository.CatalogData
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.flow.map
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

    val notificationsState: StateFlow<UiState<List<AppNotification>>> = repository.observeNotifications()
        .asUiState("Không thể tải thông báo")

    val allRecipes: StateFlow<List<UserRecipe>> = userRecipesState
        .map { state ->
            val cloudRecipes = (state as? UiState.Success)?.data.orEmpty()
            val cloudById = cloudRecipes.associateBy { it.id }
            val mergedCatalog = CatalogData.catalogRecipes.map { cat ->
                cloudById[cat.id] ?: cat
            }
            val customAndAi = cloudRecipes.filter { r ->
                CatalogData.catalogRecipes.none { it.id == r.id }
            }
            customAndAi + mergedCatalog
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CatalogData.catalogRecipes)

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

    private val _selectedSpices = MutableStateFlow(
        setOf("Nước mắm", "Tỏi", "Hành tím", "Hành lá", "Tiêu xay", "Dầu ăn")
    )
    val selectedSpices: StateFlow<Set<String>> = _selectedSpices.asStateFlow()

    private val _selectedRecipe = MutableStateFlow<UserRecipe?>(CatalogData.catalogRecipes.first())
    val selectedRecipe: StateFlow<UserRecipe?> = _selectedRecipe.asStateFlow()

    private val _chefChatMessages = MutableStateFlow(
        listOf(
            ChefChatMessage(
                id = "welcome",
                senderIsUser = false,
                text = "Xin chào! Tôi là Trợ lý BếpAI. Bạn muốn biến tấu món gì, thay thế gia vị hay điều chỉnh thời gian nấu?"
            )
        )
    )
    val chefChatMessages: StateFlow<List<ChefChatMessage>> = _chefChatMessages.asStateFlow()

    private val _isChatStreaming = MutableStateFlow(false)
    val isChatStreaming: StateFlow<Boolean> = _isChatStreaming.asStateFlow()

    private val _exploreFilterPantryOnly = MutableStateFlow(false)
    val exploreFilterPantryOnly: StateFlow<Boolean> = _exploreFilterPantryOnly.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserSeeded().onFailure { err ->
                Log.w(TAG, "User seed check failed: ${err.message}")
            }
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

            result.onSuccess { drafts ->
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

    fun generateAiSuggestions(onSuccessNavigate: () -> Unit) {
        val currentPantry = (pantryState.value as? UiState.Success)?.data.orEmpty()
        val chosen = currentPantry.filter { it.selected && !it.pantryItem }.map { "${it.name} (${it.quantity})" }
        val fallbackList = if (chosen.isNotEmpty()) chosen else listOf("Thịt ba chỉ", "Trứng gà", "Cà chua")
        val spices = _selectedSpices.value.toList()
        val taste = _selectedTasteFilter.value

        viewModelScope.launch {
            _aiSuggestionsState.value = UiState.Loading
            val res = aiRepository.suggestRecipesFromIngredients(fallbackList, spices, taste)
            res.onSuccess { list ->
                _aiSuggestionsState.value = UiState.Success(list)
                onSuccessNavigate()
            }.onFailure { err ->
                _aiSuggestionsState.value = UiState.Error(
                    err.localizedMessage ?: "Không thể tạo gợi ý món ăn lúc này."
                )
                _toastEvent.tryEmit(err.localizedMessage ?: "Gợi ý AI thất bại.")
            }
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

    fun sendChefChatMessage(message: String) {
        val trimmed = message.trim()
        if (trimmed.isEmpty() || _isChatStreaming.value) return

        val currentPantry = (pantryState.value as? UiState.Success)?.data.orEmpty()
        val pantrySummary = currentPantry.filter { it.selected }.joinToString(", ") { it.name }
            .ifBlank { "Thịt ba chỉ, Trứng gà, Cà chua" }

        val userMsg = ChefChatMessage(id = "u_${System.currentTimeMillis()}", senderIsUser = true, text = trimmed)
        val botId = "ai_${System.currentTimeMillis() + 1}"
        val botMsg = ChefChatMessage(id = botId, senderIsUser = false, text = "", streaming = true)
        _chefChatMessages.value = _chefChatMessages.value + userMsg + botMsg
        _isChatStreaming.value = true

        viewModelScope.launch {
            try {
                aiRepository.streamChefChat(trimmed, pantrySummary).collect { partial ->
                    _chefChatMessages.value = _chefChatMessages.value.map { msg ->
                        if (msg.id == botId) msg.copy(text = partial, streaming = true) else msg
                    }
                }
                _chefChatMessages.value = _chefChatMessages.value.map { msg ->
                    if (msg.id == botId) msg.copy(streaming = false) else msg
                }
            } catch (e: TimeoutCancellationException) {
                _chefChatMessages.value = _chefChatMessages.value.map { msg ->
                    if (msg.id == botId) msg.copy(text = "Kết nối Trợ lý BếpAI quá thời gian (60s). Vui lòng thử lại.", streaming = false) else msg
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chef chat error", e)
                _chefChatMessages.value = _chefChatMessages.value.map { msg ->
                    if (msg.id == botId) msg.copy(text = "Không thể trả lời lúc này: ${e.localizedMessage ?: "Lỗi mạng"}", streaming = false) else msg
                }
            } finally {
                _isChatStreaming.value = false
            }
        }
    }

    fun addManualIngredient(name: String, quantity: String, category: String = "Tươi sống") {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val ing = PantryIngredient(
                userId = uid,
                name = clean,
                quantity = quantity.trim().ifBlank { "1 phần" },
                category = category,
                freshness = "Tươi mới",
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
        }
    }

    fun toggleFavorite(recipe: UserRecipe) {
        viewModelScope.launch {
            val nextFav = !recipe.favorite
            repository.saveOrToggleFavoriteRecipe(recipe, nextFav).onSuccess {
                if (_selectedRecipe.value?.id == recipe.id) {
                    _selectedRecipe.value = recipe.copy(favorite = nextFav)
                }
                _toastEvent.tryEmit(if (nextFav) "Đã lưu '${recipe.title}'" else "Đã bỏ lưu '${recipe.title}'")
            }.onFailure { err ->
                _toastEvent.tryEmit(err.localizedMessage ?: "Không thể cập nhật yêu thích")
            }
        }
    }

    fun addMissingIngredientsToShoppingList(recipe: UserRecipe) {
        val missing = recipe.ingredients.filter { !it.owned }.ifEmpty { recipe.ingredients }
        if (missing.isEmpty()) return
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

    fun deleteShoppingItem(item: ShoppingItem) {
        viewModelScope.launch {
            repository.deleteShoppingItem(item.id)
        }
    }

    fun publishRecipe(recipe: UserRecipe, onSuccess: () -> Unit) {
        viewModelScope.launch {
            repository.publishUserRecipe(recipe).onSuccess {
                _toastEvent.tryEmit("Đã đăng công thức '${recipe.title}' thành công!")
                onSuccess()
            }.onFailure { err ->
                _toastEvent.tryEmit(err.localizedMessage ?: "Không thể đăng công thức")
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
            repository.togglePostLike(post)
        }
    }

    fun toggleCommunityBookmark(post: CommunityPost) {
        viewModelScope.launch {
            repository.togglePostBookmark(post)
        }
    }

    fun createCommunityPost(caption: String, recipeTitle: String) {
        if (caption.isBlank()) return
        viewModelScope.launch {
            repository.createCommunityPost(
                caption = caption.trim(),
                hashtag = "#BuaCom20Phut",
                recipeTitle = recipeTitle.trim(),
                imageKey = "banh_xeo_rau_muong"
            ).onSuccess {
                _toastEvent.tryEmit("Đã chia sẻ Cooksnap lên Cộng đồng!")
            }.onFailure { err ->
                _toastEvent.tryEmit(err.localizedMessage ?: "Không thể đăng bài viết")
            }
        }
    }

    fun updateProfile(displayName: String, bio: String) {
        viewModelScope.launch {
            repository.updateProfile(displayName, bio)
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

    private fun <T> Flow<T>.asUiState(defaultErrorMsg: String): StateFlow<UiState<T>> {
        return map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                emit(UiState.Error(root.localizedMessage ?: defaultErrorMsg))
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
