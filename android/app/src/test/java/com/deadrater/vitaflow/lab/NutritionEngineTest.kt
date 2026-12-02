package com.deadrater.vitaflow.lab

import org.junit.Assert.*
import org.junit.Test

class NutritionEngineTest {
    private fun food(kcal: Double, protein: Double?) = FoodEntry("12345", "FOOD", "", List(Nutrient.entries.size) { i -> when(i) { 0 -> kcal; 1 -> protein; else -> null } })
    @Test fun scalesByWeight() {
        val result = calculateNutrition(listOf(WeighedFood(food(120.0, 10.0), 250.0)))
        assertEquals(300.0, result.getValue(Nutrient.ENERGY).amount!!, 0.001)
        assertEquals(25.0, result.getValue(Nutrient.PROTEIN).amount!!, 0.001)
        assertTrue(result.getValue(Nutrient.ENERGY).complete)
    }
    @Test fun unknownIsNotZero() {
        val result = calculateNutrition(listOf(WeighedFood(food(100.0, null), 50.0), WeighedFood(null, 100.0)))
        assertEquals(50.0, result.getValue(Nutrient.ENERGY).amount!!, 0.001)
        assertFalse(result.getValue(Nutrient.ENERGY).complete)
        assertNull(result.getValue(Nutrient.PROTEIN).amount)
    }
    @Test fun validatesMass() {
        assertEquals(125.5, parseGrams("125,5")!!, 0.001)
        assertNull(parseGrams("-1"))
        assertNull(parseGrams("NaN"))
        assertNull(parseGrams("0"))
    }
    @Test fun preservesMissingFields() {
        val line = (listOf("01001", "BUTTER", "Масло") + List(Nutrient.entries.size) { if (it == 0) "717" else "" }).joinToString("\t")
        val item = parseFoodRow(line)
        assertEquals(717.0, item.values[0]!!, 0.001)
        assertNull(item.values.last())
    }
    @Test fun searchesRussianBroth() {
        val a = FoodEntry("06172", "SOUP,STOCK,CHICK,HOME-PREPARED", "Бульон куриный домашний", emptyList())
        val b = FoodEntry("01001", "BUTTER", "Масло", emptyList())
        assertEquals(a, NutritionCatalog.search(listOf(b,a), "бульон").single())
    }
}
