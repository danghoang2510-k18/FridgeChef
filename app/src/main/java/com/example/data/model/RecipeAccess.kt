package com.example.data.model

data class RecipeRatingTarget(val key: String, val ownerId: String, val recipeId: String, val catalog: Boolean)
data class RecipeRatingSummary(val sum: Long = 0, val count: Long = 0, val myStars: Int = 0) {
    val average: Double get() = if (count == 0L) 0.0 else sum.toDouble() / count
}

fun UserRecipe.ratingTarget(): RecipeRatingTarget? = when {
    source == "catalog" -> RecipeRatingTarget(id, "", id, true)
    originalRecipeId.isNotBlank() -> {
        val owner = id.removeSuffix("_$originalRecipeId")
        RecipeRatingTarget(id, owner, originalRecipeId, false)
    }
    userId.isNotBlank() -> RecipeRatingTarget("${userId}_$id", userId, id, false)
    else -> null
}

fun UserRecipe.canManageRecipe(uid: String): Boolean = source == "user" &&
    ratingTarget()?.ownerId == uid && userId == uid

fun UserRecipe.managedRecipeId(): String = originalRecipeId.ifBlank { id }

/** Bản gốc còn ghi "public" nhưng document trong public_recipes đã mất (ví dụ admin đã xóa). */
internal fun orphanedPublicRecipeIds(own: List<UserRecipe>, publishedIds: Set<String>, uid: String): List<String> =
    own.filter { it.visibility == "public" && "${uid}_${it.id}" !in publishedIds }.map { it.id }

/** A changed vote replaces its old value rather than incrementing the number of voters. */
fun nextRecipeRating(previous: RecipeRatingSummary, stars: Int): RecipeRatingSummary {
    require(stars in 1..5)
    return RecipeRatingSummary(previous.sum - previous.myStars + stars,
        previous.count + if (previous.myStars == 0) 1 else 0, stars)
}
