package com.example.data.repository

import com.example.data.model.ShoppingItem
import org.junit.Assert.*
import org.junit.Test

class ShoppingToPantryTest {
    @Test fun `bought items become one fridge entry each and spices are kept apart`() {
        val result = purchasedIngredients(listOf(
            ShoppingItem(name = "Thịt bò", amount = "200 g"), ShoppingItem(name = " THỊT BÒ ", amount = "300 g"),
            ShoppingItem(name = "Cà chua"), ShoppingItem(name = "Muối", amount = "1 muỗng"), ShoppingItem(name = " ")))
        assertEquals(listOf("Thịt bò", "Cà chua", "Muối"), result.map { it.name })
        assertEquals(listOf("200 g + 300 g", "Chưa nhập", "1 muỗng"), result.map { it.quantity })
        assertEquals(listOf(false, false, true), result.map { it.pantryItem })
        assertTrue(result.all { it.selected })
    }
    @Test fun `ingredients whose name only contains a spice word are not spices`() {
        listOf("Dưa muối", "Ớt chuông", "Thịt heo băm", "Nước dừa").forEach { assertFalse(it, isSpice(it)) }
        listOf("Tỏi băm", "Đường phèn", "Tiêu xay", "Nước mắm").forEach { assertTrue(it, isSpice(it)) }
    }
}
