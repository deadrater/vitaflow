package com.deadrater.vitaflow.lab

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale

internal enum class Nutrient(val unit: String, val label: Int) {
    ENERGY("kcal", R.string.nutr_energy), PROTEIN("g", R.string.nutr_protein),
    FAT("g", R.string.nutr_fat), CARBS("g", R.string.nutr_carbs),
    FIBER("g", R.string.nutr_fiber), SUGAR("g", R.string.nutr_sugar),
    CALCIUM("mg", R.string.nutr_calcium), IRON("mg", R.string.nutr_iron),
    MAGNESIUM("mg", R.string.nutr_magnesium), PHOSPHORUS("mg", R.string.nutr_phosphorus),
    POTASSIUM("mg", R.string.nutr_potassium), SODIUM("mg", R.string.nutr_sodium),
    ZINC("mg", R.string.nutr_zinc), SELENIUM("µg", R.string.nutr_selenium),
    VIT_C("mg", R.string.nutr_vit_c), B1("mg", R.string.nutr_b1),
    B2("mg", R.string.nutr_b2), B3("mg", R.string.nutr_b3),
    B6("mg", R.string.nutr_b6), FOLATE("µg", R.string.nutr_folate),
    B12("µg", R.string.nutr_b12), VIT_A("µg RAE", R.string.nutr_vit_a),
    VIT_E("mg", R.string.nutr_vit_e), VIT_D("µg", R.string.nutr_vit_d),
    VIT_K("µg", R.string.nutr_vit_k), SAT_FAT("g", R.string.nutr_sat_fat),
    CHOLESTEROL("mg", R.string.nutr_cholesterol)
}

internal data class FoodEntry(val id: String, val english: String, val russian: String, val values: List<Double?>, val aliases: List<String> = emptyList(), val typicalGrams: Double? = null) {
    val isRecipe get() = id.startsWith("R")
    fun display(ru: Boolean): String = (if (ru && russian.isNotBlank()) russian else english) +
        if(isRecipe) { if(ru) " · типовой рецепт" else " · recipe estimate" } else ""
}

internal fun parseFoodRow(line: String): FoodEntry {
    val fields = line.split('\t')
    require(fields.size == 3 + Nutrient.entries.size)
    require(fields[0].matches(Regex("[0-9]{5}")))
    val values = fields.drop(3).map { v ->
        if (v.isBlank()) null else v.toDouble().also { require(it.isFinite() && it >= 0) }
    }
    return FoodEntry(fields[0], fields[1], fields[2], values)
}

internal fun parseGrams(value: String): Double? = value.trim().replace(',', '.').toDoubleOrNull()
    ?.takeIf { it.isFinite() && it > 0 && it <= 5000 }

internal data class WeighedFood(val food: FoodEntry?, val grams: Double?)
internal data class NutrientTotal(val amount: Double?, val known: Int, val expected: Int) {
    val complete get() = expected > 0 && known == expected
}
internal fun calculateNutrition(foods: List<WeighedFood>): Map<Nutrient, NutrientTotal> =
    Nutrient.entries.associateWith { nutrient ->
        val known = foods.mapNotNull { item ->
            val g = item.grams?.takeIf { it.isFinite() && it > 0 && it <= 5000 }
            val v = item.food?.values?.getOrNull(nutrient.ordinal)
            if (g != null && v != null) v * g / 100.0 else null
        }
        NutrientTotal(if (known.isEmpty()) null else known.sum(), known.size, foods.size)
    }

internal object NutritionCatalog {
    private val lock = Mutex()
    private var cached: List<FoodEntry>? = null
    suspend fun load(context: Context): List<FoodEntry> = withContext(Dispatchers.IO) {
        lock.withLock {
            cached ?: run {
                val names = context.assets.list("nutrition").orEmpty().filter { it.endsWith(".tsv") }.sorted()
                val foods = names.flatMap { name ->
                    context.assets.open("nutrition/$name").bufferedReader(Charsets.UTF_8).useLines { lines ->
                        lines.filter { it.isNotBlank() }.map(::parseFoodRow).toList()
                    }
                }
                check(foods.size == 8790 && foods.map { it.id }.toSet().size == foods.size) { "Invalid USDA catalog" }
                loadCatalogAdditions(context,foods).also { cached = it }
            }
        }
    }

    private fun norm(s: String) = s.lowercase(Locale.ROOT).replace('ё', 'е')
    private val synonyms = listOf(
        "бульон" to listOf("broth", "stock", "bouillon"),
        "суп" to listOf("soup"), "кур" to listOf("chick"), "говяд" to listOf("beef", "bf "),
        "свин" to listOf("pork"), "рыб" to listOf("fish"), "овощ" to listOf("veg"),
        "карто" to listOf("potato"), "морков" to listOf("carrot"), "лук" to listOf("onion"),
        "капуст" to listOf("cabbage"), "помидор" to listOf("tomato"), "томат" to listOf("tomato"),
        "огур" to listOf("cucumber"), "рис" to listOf("rice"), "греч" to listOf("buckwheat"),
        "овся" to listOf("oat"), "макарон" to listOf("pasta", "macaroni"), "лапш" to listOf("noodle", "pasta"), "вермишел" to listOf("noodle", "pasta"), "спагет" to listOf("spaghetti", "pasta"), "фунчоз" to listOf("noodle"), "соба" to listOf("soba"), "яйц" to listOf("egg"),
        "молок" to listOf("milk"), "сыр" to listOf("cheese"), "творог" to listOf("cottage cheese"),
        "сметан" to listOf("sour cream"), "сливк" to listOf("cream"), "йогур" to listOf("yogurt"),
        "масл" to listOf("oil", "butter"), "хлеб" to listOf("bread"), "яблок" to listOf("apple"),
        "банан" to listOf("banana"), "сахар" to listOf("sugar"), "мед" to listOf("honey"),
        "соль" to listOf("salt"), "вода" to listOf("water"), "фасол" to listOf("bean"),
        "горох" to listOf("pea"), "гриб" to listOf("mushroom"), "лосос" to listOf("salmon"),
        "чеснок" to listOf("garlic"), "перец" to listOf("pepper")
    )
    fun search(foods: List<FoodEntry>, query: String, limit: Int = 12): List<FoodEntry> {
        val q = norm(query.trim())
        if (q.isEmpty()) return emptyList()
        val words = q.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 2 }.take(8)
        val normalized = foodNorm(q)
        if(normalized.isEmpty())return emptyList()
        val noodleQuery = listOf("лапш", "вермишел", "спагет", "макарон", "noodle", "pasta").any { q.contains(it) }
        val wantsDry = listOf("сух", "dry", "uncooked", "неварен").any { q.contains(it) }
        return foods.mapNotNull { food ->
            val ru = norm(food.russian)
            val en = norm(food.english)
            val aliasExact = food.aliases.any { foodNorm(it) == normalized }
            val exact = food.id.lowercase(Locale.ROOT) == q || ru == q || en == q || aliasExact
            val direct = ru.contains(q) || en.contains(q) || food.aliases.any { foodNorm(it).contains(normalized) }
            val baby = en.contains("babyfood") || en.contains("infant formula")
            val wantsBaby = q.contains("baby") || q.contains("infant") || q.contains("детск")
            val matched = words.count { word ->
                ru.contains(word) || en.contains(word) || food.aliases.any { foodNorm(it).contains(word) } ||
                    synonyms.any { (stem, terms) -> word.startsWith(stem) && terms.any { en.contains(it) } }
            }
            if (!exact && !direct && matched == 0) null
            else food to ((if (aliasExact) 250 else if (exact) 180 else if (direct) 40 else 0) + (if(food.typicalGrams != null) 25 else 0) + (if(noodleQuery && !wantsDry && (en.contains(",dry") || en.contains("unckd") || en.contains("uncooked"))) -90 else 0) + matched * 10 + (if (ru.isNotBlank()) 3 else 0) - (if (baby && !wantsBaby) 100 else 0))
        }.sortedWith(compareByDescending<Pair<FoodEntry, Int>> { it.second }.thenBy { it.first.id })
            .take(limit).map { it.first }
    }
}
