package com.deadrater.vitaflow.lab

import org.junit.Assert.*
import org.junit.Test

class MealMemoryTest {
    private val bits="01".repeat(32)
    private val sig=VisualSignature(bits,100,100,100)
    private val food=FoodEntry("11367","POTATO","Картофель",List(Nutrient.entries.size){if(it==0)100.0 else null})
    @Test fun exactSimilarSignatureMatches() {
        assertEquals(0,signatureDistance(sig,sig))
        assertEquals(1,signatureDistance(sig,sig.copy(bits="1"+bits.drop(1))))
        assertNull(signatureDistance(sig,sig.copy(red=200)))
        assertNull(signatureDistance(sig,sig.copy(bits="0".repeat(64))))
    }
    @Test fun recipeRequiresExplicitNewMass() {
        val meal=diaryMeal("Картофель",MealType.LUNCH,listOf(WeighedFood(food,200.0)),listOf("Картофель"),true,true,signatures=listOf(sig))
        assertEquals(meal,memoryMatches(listOf(sig),listOf(meal)).single().meal)
        assertEquals(300.0,memoryFoods(meal,300.0,listOf(food))!!.single().grams!!,0.001)
        assertNull(memoryFoods(meal,0.0,listOf(food)))
        assertNull(memoryFoods(meal,300.0,emptyList()))
    }
    @Test fun partialRecipeNotReused() {
        val meal=diaryMeal("Суп",MealType.LUNCH,listOf(WeighedFood(food,100.0),WeighedFood(null,null)),listOf("Картофель","Мясо"),true,true,signatures=listOf(sig))
        assertTrue(memoryMatches(listOf(sig),listOf(meal)).isEmpty())
    }
}
