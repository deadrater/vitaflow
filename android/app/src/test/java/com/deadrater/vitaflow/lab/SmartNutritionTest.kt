package com.deadrater.vitaflow.lab

import org.junit.Assert.*
import org.junit.Test

class SmartNutritionTest {
    private val catalog = listOf("11367","03096","06172","06170","06174","06700","05014","13364","10061").map { FoodEntry(it, it, "", emptyList()) }
    @Test fun potatoNeverMatchesBabyFood() {
        val match = smartMatch(MealIngredient("картошка",null,"варка"), catalog)
        assertTrue(match.automatic)
        assertEquals("11367", match.choices.single().id)
    }
    @Test fun genericMeatRequiresChoice() {
        val match = smartMatch(MealIngredient("мясо",null,"варка"), catalog)
        assertFalse(match.automatic)
        assertEquals(3, match.choices.size)
    }
    @Test fun servingIsNotDoubleCounted() {
        val meal = MealEstimate("Суп", listOf(
            MealIngredient("бульон",400.0,"варка"),
            MealIngredient("мясо",null,"варка"),
            MealIngredient("картофель",null,"варка")
        ), emptyList(), MassRange(300.0,500.0))
        val plan = smartPlan(meal,catalog)
        assertEquals(400.0, plan.rows.sumOf { it.grams!! }, 0.001)
        assertTrue(plan.rows.all { it.grams!! > 0 })
        assertTrue(plan.inferredShares)
    }
    @Test fun unknownDishMassNotInvented() {
        val meal = MealEstimate("Неизвестное блюдо", listOf(MealIngredient("неизвестный продукт",null,"")), emptyList())
        val plan = smartPlan(meal,catalog)
        assertNull(plan.portion)
        assertNull(plan.rows.single().grams)
    }
    @Test fun reserveDoesNotChangeBase() {
        assertEquals(110.0,budgetCalories(100.0,true)!!,0.001)
        assertEquals(100.0,budgetCalories(100.0,false)!!,0.001)
        assertNull(budgetCalories(null,true))
    }
}
