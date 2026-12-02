package com.deadrater.vitaflow.lab

import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import java.io.StringReader
import com.google.gson.JsonParser

internal data class MassRange(val min: Double, val max: Double)
internal data class MealIngredient(
    val name: String, val grams: Double?, val method: String,
    val range: MassRange? = null, val evidence: String? = null
)
internal data class MealEstimate(
    val name: String, val items: List<MealIngredient>, val uncertainties: List<String>,
    val portion: MassRange? = null, val alternatives: List<String> = emptyList(),
    val question: String? = null
)

private fun JsonObject.optionalText(key: String, max: Int): String? =
    get(key)?.takeUnless { it.isJsonNull }?.asString?.trim()?.take(max)?.takeIf { it.isNotBlank() }

private fun JsonObject.mass(key: String): Double? {
    val value = get(key)?.takeUnless { it.isJsonNull }?.asDouble ?: return null
    require(value.isFinite() && value > 0 && value <= 5000) { "Invalid mass" }
    return value
}
private fun JsonObject.range(low: String, high: String): MassRange? {
    val a = mass(low)
    val b = mass(high)
    require((a == null) == (b == null)) { "Incomplete mass range" }
    if (a == null || b == null) return null
    require(a <= b) { "Reversed mass range" }
    return MassRange(a, b)
}
private fun JsonObject.strings(key: String, limit: Int): List<String> =
    get(key)?.takeUnless { it.isJsonNull }?.asJsonArray?.take(limit)?.map { it.asString.trim().take(400) } ?: emptyList()

private fun parseStrictObject(text: String): JsonObject {
    val reader = JsonReader(StringReader(text)).apply { strictness = Strictness.STRICT }
    val parsed = JsonParser.parseReader(reader)
    require(reader.peek() == com.google.gson.stream.JsonToken.END_DOCUMENT) { "Unexpected trailing JSON data" }
    return parsed.asJsonObject
}

// Repair only a known syntactic defect: a stray closing square bracket after
// the final question string. Never manufacture missing ingredients or values.
internal fun repairMealJson(text: String): String {
    val match = Regex("""("question"\s*:\s*"(?:\\.|[^"\\])*")\s*\]\s*\}\s*$""").find(text)
        ?: return text
    return text.substring(0, match.range.first) + match.groupValues[1] + "}"
}

internal fun parseMealEstimate(raw: String): MealEstimate {
    val cleaned = raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
    require(cleaned.length <= 64000) { "Response too long" }
    val json = try {
        parseStrictObject(cleaned)
    } catch (e: JsonParseException) {
        val repaired = repairMealJson(cleaned)
        if (repaired == cleaned) throw e
        parseStrictObject(repaired)
    }
    val version = json.get("schema_version").asInt
    require(version == 1 || version == 2) { "Unsupported schema" }
    val name = json.get("meal_name").asString.trim()
    require(name.isNotEmpty() && name.length <= 160)
    val items = json.getAsJsonArray("items")
    require(items.size() <= 30)
    val ingredients = items.map {
        val item = it.asJsonObject
        val label = item.get("name").asString.trim()
        require(label.isNotEmpty() && label.length <= 160)
        val grams = item.mass("grams")
        val range = item.range("grams_min", "grams_max")
        require(grams == null || range == null || grams in range.min..range.max)
        val method = item.get("method").asString.take(160)
        MealIngredient(label, grams, method, range, item.optionalText("evidence", 300))
    }
    return MealEstimate(
        name, ingredients, json.strings("uncertainties", 15),
        json.range("portion_min", "portion_max"),
        json.strings("alternatives", 5),
        json.optionalText("question", 300)
    )
}
