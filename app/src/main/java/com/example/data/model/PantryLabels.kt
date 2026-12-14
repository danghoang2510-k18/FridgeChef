package com.example.data.model

/** Hide legacy detection confidence without rewriting the user's stored pantry data. */
fun pantryFreshnessLabel(value: String): String {
    if (Regex("^YOLO\\S*\\s*\\([^)]*%\\)$", RegexOption.IGNORE_CASE).matches(value.trim())) {
        return "Chưa đánh giá"
    }
    return value.replace(Regex("\\s*\\(AI\\s+\\d+(?:[.,]\\d+)?\\s*%\\)\\s*$", RegexOption.IGNORE_CASE), "")
        .trim().ifBlank { "Chưa đánh giá" }
}
