package com.deadrater.vitaflow.lab

import org.junit.Assert.*
import org.junit.Test

class MealResultTest {
    @Test fun parsesUnknownAndKnownMass() {
        val result = parseMealEstimate("""{"schema_version":1,"meal_name":"Soup","items":[{"name":"Potato","grams":80,"method":"boiled"},{"name":"Oil","grams":null,"method":"unknown"}],"uncertainties":["no scale"]}""")
        assertEquals(2, result.items.size)
        assertEquals(80.0, result.items[0].grams!!, 0.001)
        assertNull(result.items[1].grams)
    }
    @Test(expected = IllegalArgumentException::class)
    fun rejectsNegativeMass() {
        parseMealEstimate("""{"schema_version":1,"meal_name":"Soup","items":[{"name":"Oil","grams":-2,"method":"unknown"}],"uncertainties":[]}""")
    }
    @Test(expected = IllegalArgumentException::class)
    fun rejectsWrongSchema() {
        parseMealEstimate("""{"schema_version":99,"meal_name":"Soup","items":[],"uncertainties":[]}""")
    }

    @Test fun parsesRangesAndAlternatives() {
        val result = parseMealEstimate("""{"schema_version":2,"meal_name":"Бульон","portion_min":200,"portion_max":450,"items":[{"name":"Бульон","grams":null,"grams_min":null,"grams_max":null,"method":"варка","evidence":"видна жидкость"}],"alternatives":["куриный бульон"],"uncertainties":["нет масштаба"],"question":"Что внутри?"}""")
        assertEquals(MassRange(200.0, 450.0), result.portion)
        assertEquals("куриный бульон", result.alternatives.single())
        assertNull(result.items.single().range)
        assertEquals("Что внутри?", result.question)
    }
    @Test(expected = IllegalArgumentException::class)
    fun rejectsReversedRange() {
        parseMealEstimate("""{"schema_version":2,"meal_name":"Soup","portion_min":500,"portion_max":100,"items":[],"uncertainties":[]}""")
    }
    @Test(expected = IllegalArgumentException::class)
    fun rejectsIncompleteRange() {
        parseMealEstimate("""{"schema_version":2,"meal_name":"Soup","portion_min":100,"portion_max":null,"items":[],"uncertainties":[]}""")
    }
    @Test fun russianPromptRequiresRussianValues() {
        assertTrue(mealPrompt("", true).contains("только по-русски"))
        assertTrue(mealPrompt("", false).contains("must be in English"))
    }

    @Test fun repairsExtraQuestionBracketFromDevice() {
        val raw = """{"schema_version":2,"meal_name":"Суп","portion_min":300,"portion_max":500,"items":[{"name":"Бульон/Жидкость","grams":null,"grams_min":300,"grams_max":500,"method":"Варка","evidence":"Прозрачная жидкость"}],"alternatives":[],"uncertainties":[],"question":"Каков основной ингредиент супа (мясо, картофель или что-то другое)?"]}"""
        val meal = parseMealEstimate(raw)
        assertEquals("Суп", meal.name)
        assertEquals(MassRange(300.0, 500.0), meal.portion)
        assertTrue(meal.question!!.contains("картофель"))
    }
    @Test fun keepsConfirmedAnswersSeparate() {
        val prompt = mealPrompt("Суп", true, listOf(MealClarification("Каков состав?", "мясо картошка")))
        assertTrue(prompt.contains("<description>Суп</description>"))
        assertTrue(prompt.contains("Confirmed user answer: мясо картошка"))
        assertTrue(prompt.contains("Не задавай повторно"))
    }
    @Test fun doesNotRepairUnrelatedMalformedJson() {
        val raw = """{"schema_version":2,"meal_name":"Суп","items":[}"""
        assertEquals(raw, repairMealJson(raw))
    }
}
