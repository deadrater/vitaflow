package com.deadrater.vitaflow.lab

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

internal enum class MealType(val label: Int) {
    BREAKFAST(R.string.diary_breakfast), LUNCH(R.string.diary_lunch),
    DINNER(R.string.diary_dinner), SNACK(R.string.diary_snack)
}

internal data class DiaryIngredient(
    val name: String, val foodId: String?, val grams: Double?
)

internal data class DiaryMeal(
    val id: String,
    val name: String,
    val epochMillis: Long,
    val day: String,
    val type: MealType,
    val ingredients: List<DiaryIngredient>,
    val portion: Double?,
    val totals: Map<String, NutrientTotal>,
    val reserve: Boolean,
    val estimated: Boolean,
    val signatures: List<VisualSignature>? = null
) {
    val energy: NutrientTotal get() = totals[Nutrient.ENERGY.name] ?: NutrientTotal(null,0,ingredients.size)
    val budget: Double? get() = budgetCalories(energy.amount,reserve)
}

internal fun diaryMeal(
    name: String, type: MealType, foods: List<WeighedFood>, names: List<String>,
    reserve: Boolean, estimated: Boolean, portion: Double? = null,
    now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault(),
    id: String = UUID.randomUUID().toString(), signatures: List<VisualSignature> = emptyList()
): DiaryMeal {
    require(name.isNotBlank() && name.length <= 160)
    require(foods.isNotEmpty() && foods.size <= 30 && names.size == foods.size)
    val ingredients = foods.mapIndexed { i, food ->
        DiaryIngredient(names[i].take(160), food.food?.id, food.grams?.takeIf { it.isFinite() && it > 0 && it <= 5000 })
    }
    val totalMass = portion?.takeIf { it.isFinite() && it > 0 && it <= 5000 }
        ?: if (ingredients.all { it.grams != null }) ingredients.sumOf { it.grams!! } else null
    return DiaryMeal(id,name.trim(),now,Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toString(),type,
        ingredients,totalMass,calculateNutrition(foods).mapKeys { it.key.name },reserve,estimated,signatures.take(5))
}

internal data class DiaryDay(val totals: Map<Nutrient,NutrientTotal>, val budget: NutrientTotal)

internal fun summarizeDay(meals: List<DiaryMeal>): DiaryDay {
    fun combine(n: Nutrient): NutrientTotal {
        val known = meals.mapNotNull { it.totals[n.name] }
        val amounts = known.mapNotNull { it.amount }
        return NutrientTotal(amounts.takeIf { it.isNotEmpty() }?.sum(),
            known.sumOf { it.known }, meals.sumOf { it.ingredients.size })
    }
    val totals = Nutrient.entries.associateWith(::combine)
    val energy = totals.getValue(Nutrient.ENERGY)
    val amounts = meals.mapNotNull { it.budget }
    return DiaryDay(totals,NutrientTotal(amounts.takeIf { it.isNotEmpty() }?.sum(),energy.known,energy.expected))
}

private class DiaryDatabase(context: Context, owner: String) : SQLiteOpenHelper(context, "vitaflow_diary_$owner.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE meals (id TEXT PRIMARY KEY NOT NULL, day TEXT NOT NULL, timestamp INTEGER NOT NULL, payload TEXT NOT NULL)")
        db.execSQL("CREATE INDEX meals_day_time ON meals(day,timestamp)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("Unsupported diary migration: $oldVersion -> $newVersion")
    }
}

internal object MealDiary {
    private val gson = Gson()
    private val databases = mutableMapOf<String,DiaryDatabase>()
    private val changes = MutableStateFlow(0L)
    val revision = changes.asStateFlow()

    @Synchronized private fun database(context: Context, owner: String): DiaryDatabase =
        databases.getOrPut(owner) { DiaryDatabase(context.applicationContext, owner) }

    suspend fun save(context: Context, meal: DiaryMeal) {
        val owner = AccountAuth.owner()
        withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("id",meal.id); put("day",meal.day); put("timestamp",meal.epochMillis)
            put("payload",gson.toJson(meal))
        }
        val database = database(context,owner).writableDatabase
        val row = database.insertWithOnConflict("meals",null,values,SQLiteDatabase.CONFLICT_IGNORE)
        if (row == -1L) {
            // Only a duplicate of this ID may be treated as an idempotent success.
            val exists = database.query("meals",arrayOf("id"),"id=?",arrayOf(meal.id),null,null,null).use { it.moveToFirst() }
            check(exists) { "Unable to save meal" }
        }
        changes.update { it + 1 }
        Unit
        }
    }

    suspend fun forDay(context: Context, day: LocalDate): List<DiaryMeal> {
        val owner = AccountAuth.owner()
        return withContext(Dispatchers.IO) {
        database(context,owner).readableDatabase.query("meals",arrayOf("payload"),"day=?",arrayOf(day.toString()),null,null,"timestamp DESC").use { cursor ->
            buildList { while (cursor.moveToNext()) add(gson.fromJson(cursor.getString(0),DiaryMeal::class.java)) }
        }
        }
    }

    suspend fun recent(context: Context): List<DiaryMeal> {
        val owner = AccountAuth.owner()
        return withContext(Dispatchers.IO) {
        database(context,owner).readableDatabase.query("meals",arrayOf("payload"),null,null,null,null,"timestamp DESC","200").use { cursor ->
            buildList { while(cursor.moveToNext()) add(gson.fromJson(cursor.getString(0),DiaryMeal::class.java)) }
        }
        }
    }

    suspend fun delete(context: Context, id: String) {
        val owner = AccountAuth.owner()
        withContext(Dispatchers.IO) {
        database(context,owner).writableDatabase.delete("meals","id=?",arrayOf(id))
        changes.update { it + 1 }
        Unit
        }
    }
}
