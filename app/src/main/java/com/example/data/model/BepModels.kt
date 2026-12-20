package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Streaming(val partialText: String) : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Đầu Bếp BếpAI",
    val bio: String = "",
    val avatarUrl: String = "",
    val levelTitle: String = "Thành viên",
    val recipesCount: Int = 0,
    val cooksnapsCount: Int = 0,
    val savedCount: Int = 0,
    val aiScansCount: Int = 0,
    val banned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("displayName", displayName.trim().take(60).ifBlank { "Đầu Bếp BếpAI" })
        if (bio.isNotBlank()) put("bio", bio.trim().take(200))
        if (avatarUrl.isNotBlank()) put("avatarUrl", avatarUrl.trim().take(500))
        put("levelTitle", levelTitle.trim().take(40).ifBlank { "Thành viên" })
        put("recipesCount", recipesCount.coerceAtLeast(0))
        put("cooksnapsCount", cooksnapsCount.coerceAtLeast(0))
        put("savedCount", savedCount.coerceAtLeast(0))
        put("aiScansCount", aiScansCount.coerceAtLeast(0))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class PantryIngredient(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val quantity: String = "1 phần",
    val category: String = "Tươi sống",
    val freshness: String = "Tươi mới",
    val pantryItem: Boolean = false,
    val selected: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "name" to name.trim().take(80).ifBlank { "Nguyên liệu" },
        "quantity" to quantity.trim().take(40).ifBlank { "Vừa đủ" },
        "category" to category.trim().take(40).ifBlank { "Tươi sống" },
        "freshness" to freshness.trim().take(40).ifBlank { "Tươi mới" },
        "pantryItem" to pantryItem,
        "selected" to selected,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class RecipeIngredient(
    val name: String = "",
    val amount: String = "",
    val unit: String = "",
    val owned: Boolean = false
) {
    fun toMap(): Map<String, Any> = mapOf(
        "name" to name.trim().take(80),
        "amount" to amount.trim().take(30),
        "unit" to unit.trim().take(30),
        "owned" to owned
    )
}

@Keep
@IgnoreExtraProperties
data class RecipeStep(
    val stepNumber: Int = 1,
    val title: String = "",
    val instruction: String = "",
    val durationSeconds: Int = 0,
    val heatLevel: String = "",
    val tip: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "stepNumber" to stepNumber.coerceAtLeast(1),
        "title" to title.trim().take(80),
        "instruction" to instruction.trim().take(400),
        "durationSeconds" to durationSeconds.coerceIn(0, 14400),
        "heatLevel" to heatLevel.trim().take(40),
        "tip" to tip.trim().take(200)
    )
}

@Keep
@IgnoreExtraProperties
data class UserRecipe(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val story: String = "",
    val category: String = "Món mặn",
    val difficulty: String = "Dễ",
    val prepMinutes: Int = 10,
    val cookMinutes: Int = 20,
    val servings: Int = 2,
    val calories: Int = 0,
    val rating: Double = 0.0,
    val matchPercent: Int = 92,
    val imageKey: String = "mam_com_ca_kho",
    val authorName: String = "BếpAI",
    val aiTip: String = "",
    val source: String = "catalog", // "catalog" | "ai" | "user"
    val visibility: String = "private",
    val originalRecipeId: String = "",
    val favorite: Boolean = false,
    val collectionId: String = "",
    val ingredients: List<RecipeIngredient> = emptyList(),
    val steps: List<RecipeStep> = emptyList(),
    val tags: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val totalMinutes: Int
        get() = prepMinutes + cookMinutes

    fun normalizedDifficulty(): String = when (difficulty.trim()) {
        "Dễ", "Trung bình", "Khó" -> difficulty.trim()
        else -> "Dễ"
    }

    fun normalizedSource(): String = when (source.trim()) {
        "catalog", "ai", "user" -> source.trim()
        else -> "user"
    }

    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("title", title.trim().take(120).ifBlank { "Món ngon BếpAI" })
        if (story.isNotBlank()) put("story", story.trim().take(500))
        put("category", category.trim().take(50).ifBlank { "Món mặn" })
        put("difficulty", normalizedDifficulty())
        put("prepMinutes", prepMinutes.coerceIn(0, 600))
        put("cookMinutes", cookMinutes.coerceIn(0, 600))
        put("servings", servings.coerceIn(1, 30))
        put("calories", calories.coerceIn(0, 5000))
        put("rating", rating.coerceIn(0.0, 5.0))
        put("matchPercent", matchPercent.coerceIn(0, 100))
        if (imageKey.isNotBlank()) put("imageKey", imageKey.trim().take(500))
        put("authorName", authorName.trim().take(80).ifBlank { "BếpAI" })
        if (aiTip.isNotBlank()) put("aiTip", aiTip.trim().take(500))
        put("source", normalizedSource())
        put("visibility", if (visibility == "public") "public" else "private")
        if (originalRecipeId.isNotBlank()) put("originalRecipeId", originalRecipeId)
        put("favorite", favorite)
        if (collectionId.isNotBlank()) put("collectionId", collectionId.trim().take(128))
        put("ingredients", ingredients.take(40).map { it.toMap() })
        put("steps", steps.take(30).map { it.toMap() })
        put("tags", tags.map { it.trim().take(30) }.filter { it.isNotEmpty() }.take(15))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class RecipeCollection(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val subtitle: String = "",
    val coverKey: String = "mam_com_ca_kho",
    val recipeCount: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("title", title.trim().take(80).ifBlank { "Bộ sưu tập mới" })
        if (subtitle.isNotBlank()) put("subtitle", subtitle.trim().take(160))
        if (coverKey.isNotBlank()) put("coverKey", coverKey.trim().take(500))
        put("recipeCount", recipeCount.coerceIn(0, 500))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class ShoppingItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val amount: String = "",
    val recipeTitle: String = "",
    val checked: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("name", name.trim().take(100).ifBlank { "Nguyên liệu" })
        if (amount.isNotBlank()) put("amount", amount.trim().take(60))
        if (recipeTitle.isNotBlank()) put("recipeTitle", recipeTitle.trim().take(120))
        put("checked", checked)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class CommunityPost(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorName: String = "",
    val authorBadge: String = "", // legacy, not displayed
    val authorAvatarUrl: String = "",
    val caption: String = "",
    val hashtag: String = "",
    val recipeTitle: String = "",
    val recipeId: String = "",
    val linkedRecipe: UserRecipe? = null,
    val imageKey: String = "banh_xeo_rau_muong",
    val likesCount: Int = 0,
    val commentsCount: Int = 0,
    val liked: Boolean = false,
    val bookmarked: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("authorName", authorName.trim().take(80).ifBlank { "Đầu Bếp BếpAI" })
        if (authorAvatarUrl.isNotBlank()) put("authorAvatarUrl", authorAvatarUrl.take(500))
        put("caption", caption.trim().take(600).ifBlank { "Vào bếp hôm nay!" })
        if (hashtag.isNotBlank()) put("hashtag", hashtag.trim().take(60))
        if (recipeTitle.isNotBlank()) put("recipeTitle", recipeTitle.trim().take(120))
        if (recipeId.isNotBlank()) put("recipeId", recipeId.trim().take(128))
        linkedRecipe?.let { put("linkedRecipe", it.toCreateMap(uid)) }
        if (imageKey.isNotBlank()) put("imageKey", imageKey.trim().take(500))
        put("likesCount", likesCount.coerceIn(0, 1000000))
        put("commentsCount", commentsCount.coerceIn(0, 100000))
        // liked / bookmarked are per-user state (users/{uid}/post_likes, post_bookmarks),
        // filled in by BepRepository.observeCommunityPosts(), so they are not stored on the shared post.
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val actorId: String = "",
    val title: String = "",
    val body: String = "",
    val category: String = "ai", // "ai" | "community" | "challenge"
    val actionLabel: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val unread: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun normalizedCategory(): String = when (category.trim()) {
        "ai", "community", "challenge" -> category.trim()
        else -> "ai"
    }

    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("title", title.trim().take(120).ifBlank { "Thông báo BếpAI" })
        put("body", body.trim().take(400).ifBlank { "Có cập nhật mới trong căn bếp của bạn." })
        put("category", normalizedCategory())
        if (actionLabel.isNotBlank()) put("actionLabel", actionLabel.trim().take(60))
        if (targetType.isNotBlank()) put("targetType", targetType.trim().take(40))
        if (targetId.isNotBlank()) put("targetId", targetId.trim().take(128))
        put("unread", unread)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

data class ScannedIngredientDraft(
    val name: String,
    val quantity: String,
    val category: String,
    val freshness: String
)

data class AiDishSuggestion(
    val recipe: UserRecipe,
    val savingsLabel: String,
    val missingIngredientsText: String,
    val substitutionTip: String,
    val sourceLabel: String = "AI gợi ý",
    val needsDetails: Boolean = false
)

data class ChefChatMessage(
    val id: String,
    val senderIsUser: Boolean,
    val text: String,
    val streaming: Boolean = false
)
