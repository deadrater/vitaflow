package com.deadrater.vitaflow.lab

import com.google.gson.JsonParser

internal data class MealIngredient(val name: String, val grams: Double?, val method: String)
internal data class MealEstimate(val name: String, val items: List<MealIngredient>, val uncertainties: List<String>)

internal fun parseMealEstimate(raw: String): MealEstimate {
    val cleaned = raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
    val json = JsonParser.parseString(cleaned).asJsonObject
    require(json.get("schema_version").asInt == 1) { "Unsupported schema" }
    val name = json.get("meal_name").asString.trim()
    require(name.isNotEmpty() && name.length <= 160)
    val items = json.getAsJsonArray("items")
    require(items.size() <= 30)
    val ingredients = items.map {
        val item = it.asJsonObject
        val label = item.get("name").asString.trim()
        require(label.isNotEmpty() && label.length <= 160)
        val mass = item.get("grams")
        val grams = if (mass == null || mass.isJsonNull) null else mass.asDouble
        require(grams == null || (grams.isFinite() && grams > 0 && grams <= 5000))
        val method = item.get("method").asString.take(160)
        MealIngredient(label, grams, method)
    }
    val uncertainties = json.getAsJsonArray("uncertainties").take(15).map { it.asString.take(400) }
    return MealEstimate(name, ingredients, uncertainties)
}
