package com.example.data.model

import java.text.Normalizer
import java.util.Locale

/** Compare ingredient names without changing Vietnamese accents or the display name. */
internal fun ingredientLabelKey(name: String): String =
    Normalizer.normalize(name, Normalizer.Form.NFC)
        .trim()
        .lowercase(Locale.ROOT)
        .replace(Regex("\\s+"), " ")
