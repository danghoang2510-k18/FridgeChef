package com.example.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RecipeEditorRowsTest {
    @Test
    fun `ingredients keep names with hyphens and separate amount from unit`() {
        val result = recipeIngredients(listOf(IngredientEditorRow(name = "Hành - tỏi", amount = "1/2", unit = "củ"), IngredientEditorRow()))
        assertEquals(1, result.size)
        assertEquals("Hành - tỏi", result.single().name)
        assertEquals("1/2", result.single().amount)
        assertEquals("củ", result.single().unit)
    }

    @Test
    fun `newline stays inside a step and numbering closes gaps after removal`() {
        val first = StepEditorRow(instruction = "Rửa rau.\nĐể ráo.", durationSeconds = "90")
        val removed = StepEditorRow(instruction = "Không dùng bước này")
        val last = StepEditorRow(title = "Hoàn thiện", instruction = "Bày ra đĩa", heatLevel = "Tắt bếp", tip = "Ăn nóng")
        val result = recipeSteps(listOf(first, removed, last).filterNot { it.id == removed.id })
        assertEquals(listOf(1, 2), result.map { it.stepNumber })
        assertEquals("Rửa rau.\nĐể ráo.", result.first().instruction)
        assertEquals(90, result.first().durationSeconds)
        assertEquals("Tắt bếp", result.last().heatLevel)
        assertEquals("Ăn nóng", result.last().tip)
    }

    @Test
    fun `missing ingredient names and empty steps cannot be published`() {
        assertThrows(IllegalArgumentException::class.java) { recipeIngredients(listOf(IngredientEditorRow())) }
        assertThrows(IllegalArgumentException::class.java) { recipeIngredients(listOf(IngredientEditorRow(amount = "200"))) }
        assertThrows(IllegalArgumentException::class.java) { recipeSteps(listOf(StepEditorRow())) }
        assertThrows(IllegalArgumentException::class.java) { recipeSteps(listOf(StepEditorRow(title = "Sơ chế"))) }
    }

    @Test
    fun `step time and optional tip match the cooking screen without inventing a minimum time`() {
        val steps = recipeSteps(listOf(StepEditorRow(instruction = "Trộn", durationSeconds = "15", tip = "  Trộn nhẹ  "),
            StepEditorRow(instruction = "Bày ra đĩa", durationSeconds = "0")))
        assertEquals(15, steps.first().durationSeconds)
        assertEquals("Trộn nhẹ", steps.first().tip)
        assertEquals("15 giây", stepDurationLabel(steps.first().durationSeconds))
        assertEquals("Không đặt hẹn giờ", stepDurationLabel(steps.last().durationSeconds))
        assertEquals("1 phút 30 giây", stepDurationLabel(90))
        assertThrows(IllegalArgumentException::class.java) {
            recipeSteps(listOf(StepEditorRow(instruction = "Nấu", tip = "x".repeat(201))))
        }
    }
}
