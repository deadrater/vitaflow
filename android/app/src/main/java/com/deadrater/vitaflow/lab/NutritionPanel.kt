package com.deadrater.vitaflow.lab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class DraftFood(val key: Int, val query: String, val grams: String, val selected: FoodEntry? = null, val estimated: Boolean = false)

@Composable
internal fun NutritionEditor(meal: MealEstimate? = null, enabled: Boolean = true, initial: List<WeighedFood>? = null) {
    val context = LocalContext.current
    val ru = stringResource(R.string.ai_output_locale) == "ru"
    var catalog by remember { mutableStateOf<List<FoodEntry>?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(retry) {
        try { catalog = NutritionCatalog.load(context) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { loadError = e.message ?: e.javaClass.simpleName }
    }
    val rows = remember(meal, initial) {
        mutableStateListOf<DraftFood>().apply {
            meal?.items?.forEachIndexed { index, item ->
                val seed = initial?.getOrNull(index)
                val estimate = if (initial != null) seed?.grams else item.grams ?: item.range?.let { (it.min + it.max) / 2.0 }
                add(DraftFood(index, seed?.food?.display(ru) ?: item.name, estimate?.let { String.format(java.util.Locale.US, "%.1f", it) }.orEmpty(), selected = seed?.food, estimated = estimate != null))
            }
            if (isEmpty()) add(DraftFood(0, "", ""))
        }
    }
    var nextKey by remember(meal, initial) { mutableIntStateOf(rows.size) }
    val totals = remember(rows.toList()) { calculateNutrition(rows.map { WeighedFood(it.selected, parseGrams(it.grams)) }) }
    val confirmed = rows.count { it.selected != null && parseGrams(it.grams) != null }
    var showMicros by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.nutr_editor), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.nutr_explain), style = MaterialTheme.typography.bodySmall)
        if (loadError != null) {
            Text(loadError.orEmpty(), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { loadError = null; retry++ }) { Text(stringResource(R.string.refresh)) }
        } else if (catalog == null) {
            Text(stringResource(R.string.nutr_loading))
        } else {
            Text(stringResource(R.string.nutr_catalog_count, catalog!!.size), style = MaterialTheme.typography.labelMedium)
        }
        rows.toList().forEachIndexed { index, row ->
            key(row.key) {
                val foods = catalog.orEmpty()
                var matches by remember { mutableStateOf<List<FoodEntry>>(emptyList()) }
                LaunchedEffect(row.query, row.selected, foods) {
                    matches = if (row.selected == null && row.query.length >= 2) withContext(Dispatchers.Default) {
                        NutritionCatalog.search(foods, row.query)
                    } else emptyList()
                }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = row.query,
                            onValueChange = { rows[index] = row.copy(query = it.take(160), selected = null) },
                            label = { Text(stringResource(R.string.nutr_search)) },
                            enabled = enabled,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (row.selected == null) {
                            Text(stringResource(R.string.nutr_pick), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                            matches.forEach { food ->
                                TextButton(enabled = enabled, onClick = {
                                    rows[index] = row.copy(selected = food, query = food.display(ru))
                                }) {
                                    Column(Modifier.fillMaxWidth()) {
                                        Text(food.display(ru))
                                        if (ru && food.russian.isNotBlank()) Text(food.english, style = MaterialTheme.typography.labelSmall)
                                        Text((if(food.isRecipe) stringResource(R.string.smart_recipe_source) else "USDA SR28") + " " + food.id + " · " + (food.values[0]?.toString() ?: "—") + " kcal / 100 g", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                            if (row.query.length >= 2 && matches.isEmpty() && catalog != null) Text(stringResource(R.string.nutr_no_match))
                        } else {
                            Text(row.selected.english, style = MaterialTheme.typography.bodySmall)
                            Text((if(row.selected.isRecipe) stringResource(R.string.smart_recipe_source) else "USDA SR28") + " · " + row.selected.id, style = MaterialTheme.typography.labelSmall)
                            TextButton(enabled = enabled, onClick = { rows[index] = row.copy(selected = null) }) { Text(stringResource(R.string.nutr_change)) }
                        }
                        OutlinedTextField(
                            value = row.grams,
                            onValueChange = { rows[index] = row.copy(grams = it.take(12), estimated = false) },
                            label = { Text(stringResource(R.string.nutr_weight)) },
                            enabled = enabled,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            isError = row.grams.isNotBlank() && parseGrams(row.grams) == null,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (row.estimated) Text(stringResource(R.string.nutr_estimated_mass), style = MaterialTheme.typography.labelSmall)
                        TextButton(enabled = enabled, onClick = { rows.removeAt(index) }) { Text(stringResource(R.string.nutr_remove)) }
                    }
                }
            }
        }
        Button(enabled = enabled && rows.size < 30, onClick = { rows.add(DraftFood(nextKey++, "", "")) }) { Text(stringResource(R.string.nutr_add)) }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.nutr_totals), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.nutr_coverage, confirmed, rows.size))
                if (rows.any { it.estimated }) Text(stringResource(R.string.nutr_estimated_total), style = MaterialTheme.typography.bodySmall)
                if (confirmed != rows.size || rows.isEmpty()) Text(stringResource(R.string.nutr_partial), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                Nutrient.entries.take(6).forEach { nutrient -> NutrientLine(nutrient, totals.getValue(nutrient)) }
                TextButton(onClick = { showMicros = !showMicros }) {
                    Text(stringResource(if (showMicros) R.string.nutr_hide_micros else R.string.nutr_show_micros))
                }
                if (showMicros) Nutrient.entries.drop(6).forEach { nutrient -> NutrientLine(nutrient, totals.getValue(nutrient)) }
                Text(stringResource(R.string.nutr_source), style = MaterialTheme.typography.bodySmall)
                DiarySaveButton(meal?.name ?: rows.firstOrNull()?.selected?.display(ru) ?: stringResource(R.string.diary_manual_name),
                    rows.map { WeighedFood(it.selected, parseGrams(it.grams)) }, rows.map { it.query },
                    reserve = false, estimated = rows.any { it.estimated }, enabled = enabled)
            }
        }
    }
}

@Composable
internal fun NutrientLine(nutrient: Nutrient, total: NutrientTotal) {
    val value = total.amount
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(nutrient.label), modifier = Modifier.weight(1f))
        Text(if (value == null) "—" else stringResource(R.string.nutr_number, value) + " " + nutrient.unit + if (total.complete) "" else " *")
    }
    HorizontalDivider()
}
