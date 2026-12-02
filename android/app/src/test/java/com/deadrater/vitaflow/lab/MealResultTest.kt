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
        parseMealEstimate("""{"schema_version":2,"meal_name":"Soup","items":[],"uncertainties":[]}""")
    }
}
