package com.deadrater.vitaflow.lab
import org.junit.Assert.*
import org.junit.Test
class CatalogAdditionsTest {
    private val base=listOf(
        FoodEntry("20121","PASTA,CKD","","".let{listOf(158.0,5.8)}),
        FoodEntry("20110","NOODLES,EGG,CKD","",listOf(138.0,4.54)),
        FoodEntry("20134","RICE NOODLES,CKD","",listOf(108.0)),
        FoodEntry("20115","NOODLES,SOBA,CKD","",listOf(99.0)),
        FoodEntry("06583","SOUP,RAMEN NOODLE,DRY","",listOf(440.0))
    )
    private val catalog=enrichCatalog(base,listOf("20121|Макароны варёные|макароны;паста|200","20110|Яичная лапша|яичная лапша|200"),listOf("R0001|Тестовый рецепт|Test recipe|250|тестовое блюдо|20121:60,20134:40"))
    @Test fun recipeDerivedWithoutInventingUnknownNutrients(){
        val recipe=catalog.last()
        assertTrue(recipe.isRecipe)
        assertEquals(138.0,recipe.values[0]!!,0.001)
        assertNull(recipe.values[1])
        assertEquals(recipe,exactLocalFood(catalog,"тестовое блюдо"))
        assertEquals("R0001",NutritionCatalog.search(catalog,"тестовое блюдо").first().id)
    }
    @Test fun genericNoodlesCalculateAutomatically(){
        val plan=smartPlan(MealEstimate("Лапша",listOf(MealIngredient("Лапша",null,"")),emptyList()),catalog)
        assertEquals(200.0,plan.portion!!,0.001)
        assertTrue(plan.assumedPortion)
        assertTrue(plan.rows.single().match.automatic)
        assertEquals(4,plan.rows.single().match.choices.size)
        assertEquals("20121",plan.rows.single().match.choices.first().id)
    }
    @Test fun dryNoodlesNotAutoMatchedAsCooked(){
        val plan=smartPlan(MealEstimate("Лапша сухая",listOf(MealIngredient("Лапша сухая",null,"")),emptyList()),catalog)
        assertNull(plan.portion)
        assertFalse(plan.rows.single().match.automatic)
    }
    @Test fun searchRussianNoodles(){
        assertTrue(NutritionCatalog.search(catalog,"лапша").any{it.id=="20110"})
    }
}
