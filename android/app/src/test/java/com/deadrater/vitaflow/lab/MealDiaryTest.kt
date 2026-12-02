package com.deadrater.vitaflow.lab

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class MealDiaryTest {
    private val food=FoodEntry("11367","POTATO","Картофель",List(Nutrient.entries.size){if(it==0)100.0 else null})
    @Test fun savesBaseAndReserveSeparately() {
        val meal=diaryMeal("Картофель",MealType.LUNCH,listOf(WeighedFood(food,200.0)),listOf("Картофель"),true,true)
        assertEquals(200.0,meal.energy.amount!!,0.001)
        assertEquals(220.0,meal.budget!!,0.001)
        assertEquals("11367",meal.ingredients.single().foodId)
        assertEquals(200.0,meal.portion!!,0.001)
    }
    @Test fun preservesIncompleteDailyTotals() {
        val meal=diaryMeal("Суп",MealType.LUNCH,listOf(WeighedFood(food,100.0),WeighedFood(null,null)),listOf("Картофель","Мясо"),true,true)
        val day=summarizeDay(listOf(meal))
        assertEquals(110.0,day.budget.amount!!,0.001)
        assertFalse(day.budget.complete)
        assertNull(day.totals.getValue(Nutrient.PROTEIN).amount)
    }
    @Test fun localDayUsesTimeZone() {
        val meal=diaryMeal("Еда",MealType.SNACK,listOf(WeighedFood(food,100.0)),listOf("Картофель"),false,false,
            now=Instant.parse("2026-12-01T22:30:00Z").toEpochMilli(),zone=ZoneId.of("Europe/Moscow"))
        assertEquals("2026-12-02",meal.day)
    }
    @Test fun emptyDayHasNoInventedTotals() {
        assertNull(summarizeDay(emptyList()).budget.amount)
    }
}
