package com.example.data.ai

import com.example.data.model.ingredientLabelKey
import com.example.data.model.pantryFreshnessLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.text.Normalizer

class IngredientLabelTest {
    private fun box(label: String, confidence: Float, left: Float = 0f) =
        YoloVn24Detector.Detection(label, confidence, left, 0f, left + 0.1f, 0.1f)

    @Test
    fun `separate objects of the same class produce one ingredient`() {
        val ingredients = YoloVn24Detector.ingredientDrafts(listOf(
            box("tomato", 0.7f), box("tomato", 0.95f, 0.4f), box("tomato", 0.8f, 0.8f)
        ))
        assertEquals(1, ingredients.size)
        assertEquals("Cà chua", ingredients.single().name)
        assertEquals("Chưa đánh giá", ingredients.single().freshness)
        // Duplicate bounding boxes must not be interpreted as three portions.
        assertEquals("Chưa nhập", ingredients.single().quantity)
    }

    @Test
    fun `different classes remain separate and sorted by best confidence`() {
        val ingredients = YoloVn24Detector.ingredientDrafts(listOf(
            box("egg", 0.6f), box("tomato", 0.8f), box("egg", 0.9f)
        ))
        assertEquals(listOf("Trứng", "Cà chua"), ingredients.map { it.name })
    }

    @Test
    fun `empty detections produce no ingredients`() {
        assertEquals(emptyList<Any>(), YoloVn24Detector.ingredientDrafts(emptyList()))
    }

    @Test
    fun `legacy confidence is hidden while the user freshness status is preserved`() {
        assertEquals("Chưa đánh giá", pantryFreshnessLabel("Chưa đánh giá (AI 68%)"))
        assertEquals("Chưa đánh giá", pantryFreshnessLabel("YOLO11n (95%)"))
        assertEquals("Dùng sớm", pantryFreshnessLabel("Dùng sớm"))
        assertEquals("Chưa đánh giá", pantryFreshnessLabel(""))
    }

    @Test
    fun `ingredient matching handles case whitespace and composed Vietnamese accents`() {
        val decomposed = Normalizer.normalize("Cà chua", Normalizer.Form.NFD)
        assertEquals(ingredientLabelKey("Cà chua"), ingredientLabelKey("  CÀ   CHUA  "))
        assertEquals(ingredientLabelKey("Cà chua"), ingredientLabelKey(decomposed))
        assertNotEquals(ingredientLabelKey("Cá"), ingredientLabelKey("Cà"))
    }
}
