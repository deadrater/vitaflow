package com.deadrater.vitaflow.lab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import java.util.Locale

@Composable
internal fun SmartNutritionPanel(meal: MealEstimate, enabled: Boolean, signatures: List<VisualSignature> = emptyList(), onSaved: () -> Unit = {}) {
    val context = LocalContext.current
    val ru = stringResource(R.string.ai_output_locale) == "ru"
    var catalog by remember { mutableStateOf<List<FoodEntry>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var plan by remember(meal) { mutableStateOf<SmartPlan?>(null) }
    LaunchedEffect(meal) {
        try {
            val foods = NutritionCatalog.load(context)
            catalog = foods
            plan = withContext(Dispatchers.Default) { smartPlan(meal, foods) }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { error = e.message ?: e.javaClass.simpleName }
    }
    val current = plan
    if (current == null) {
        Text(error ?: stringResource(R.string.nutr_loading))
        return
    }
    val foods = catalog.orEmpty()
    val byId = remember(foods) { foods.associateBy { it.id } }
    val prefs = remember(context) { context.getSharedPreferences("smart_nutrition", android.content.Context.MODE_PRIVATE) }
    var reserve by remember { mutableStateOf(prefs.getBoolean("reserve", true)) }
    var portionText by remember(current) { mutableStateOf(current.portion?.let { String.format(Locale.US,"%.0f",it) }.orEmpty()) }
    var editingPortion by remember(current) { mutableStateOf(false) }
    var step by remember(current){mutableIntStateOf(0)}
    var manual by remember(current) { mutableStateOf(false) }
    var micros by remember { mutableStateOf(false) }
    var technical by remember(current) { mutableStateOf(false) }
    val selected = remember(current) {
        mutableStateListOf<String?>().apply { addAll(current.rows.map { it.match.choices.firstOrNull()?.takeIf { _ -> it.match.automatic }?.id }) }
    }
    val portion = parseGrams(portionText)
    val scale = if (portion != null && current.portion != null) portion / current.portion else null
    val weights = current.rows.map { row -> if (scale != null && row.grams != null) row.grams * scale else row.grams.takeIf { current.portion == null && portion == null } }
    // If the original plan lacks a total, a user-supplied total allows
    // redistributing masses using the same transparent heuristic.
    val finalWeights = if (current.portion == null && portion != null)
        smartPlan(meal.copy(portion = MassRange(portion, portion)), foods).rows.map { it.grams }
        else weights
    val weighed = current.rows.indices.map { i -> WeighedFood(byId[selected[i]], finalWeights[i]) }
    val totals = calculateNutrition(weighed)
    val energy = totals.getValue(Nutrient.ENERGY)
    val fullyCalculated = energy.complete && current.rows.isNotEmpty()
    Card(Modifier.fillMaxWidth().animateContentSize(),colors=androidx.compose.material3.CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            LinearProgressIndicator(progress={ (step+1)/3f },modifier=Modifier.fillMaxWidth())
            Text(stringResource(listOf(R.string.studio_step_ingredients,R.string.studio_portion,R.string.studio_step_result)[step]),style=MaterialTheme.typography.titleLarge)
            if(step==0){
            if (technical && current.inferredShares) Text(stringResource(R.string.smart_shares), style = MaterialTheme.typography.bodySmall)
            current.rows.forEachIndexed { index, row ->
                val selectedId = selected[index]
                val entry = byId[selectedId]
                val picked = row.match.choices.firstOrNull { it.id == selectedId }
                Text(ingredientIcon(row.ingredient.name) + " " + row.ingredient.name, style = MaterialTheme.typography.titleMedium)
                val mass = finalWeights[index]
                Text((picked?.let { if (ru) it.ru else it.en } ?: entry?.display(ru) ?: stringResource(R.string.smart_unresolved)) +
                    " · " + (mass?.let { stringResource(R.string.ai_grams,it) } ?: stringResource(R.string.ai_unknown_mass)), style = MaterialTheme.typography.bodyMedium)
                if(entry?.isRecipe == true) Text(stringResource(R.string.smart_recipe_note),style=MaterialTheme.typography.bodySmall)
                if(row.match.automatic && row.match.choices.size>1) Text(stringResource(R.string.smart_default_type),style=MaterialTheme.typography.bodySmall)
                var choosing by remember(current, index) { mutableStateOf(!row.match.automatic) }
                if (!choosing) TextButton(enabled = enabled, onClick = { choosing = true }) { Text(stringResource(R.string.nutr_change)) }
                if (choosing) {
                    if(row.match.choices.isNotEmpty()){
                        ChoiceTiles(row.match.choices.map{option->VisualChoice(option.id,if(ru)option.ru else option.en,ingredientIcon(option.ru))},
                            selected=setOfNotNull(selectedId),enabled=enabled){selected[index]=it;choosing=false}
                    }
                    var query by remember(current,index){mutableStateOf(row.ingredient.name)}
                    var searching by remember(current,index){mutableStateOf(false)}
                    var browse by remember(current,index){mutableStateOf(false)}
                    var matches by remember(current,index){mutableStateOf<List<FoodEntry>>(emptyList())}
                    LaunchedEffect(query,foods){
                        matches=withContext(Dispatchers.Default){NutritionCatalog.search(foods,query,6)}
                    }
                    if(row.match.choices.isEmpty() || searching){
                        FoodTiles(matches,ru,enabled){selected[index]=it.id;choosing=false}
                    }
                    TextButton(enabled=enabled,onClick={browse=!browse}){Text(stringResource(R.string.choice_categories))}
                    if(browse) CatalogChoices(foods,ru,enabled){selected[index]=it.id;choosing=false}
                    TextButton(enabled=enabled,onClick={searching=!searching}){Text(stringResource(R.string.smart_other))}
                    if(searching){
                        OutlinedTextField(query,{query=it.take(160)},label={Text(stringResource(R.string.nutr_search))},enabled=enabled,modifier=Modifier.fillMaxWidth())
                        if(matches.isEmpty()&&query.isNotBlank())Text(stringResource(R.string.smart_no_matches),style=MaterialTheme.typography.bodySmall)
                    }
                    TextButton(enabled = enabled, onClick = { selected[index] = null; choosing = false }) { Text(stringResource(R.string.smart_unknown)) }
                }
            }
            Button(onClick={step=1},enabled=enabled,modifier=Modifier.fillMaxWidth().height(52.dp)){Text(stringResource(R.string.studio_next))}
            }
            if(step==1){
                Text(stringResource(R.string.ai_portion)+": "+(portion?.let{stringResource(R.string.ai_grams,it)}?:stringResource(R.string.ai_unknown_mass)))
                if(current.assumedPortion)Text(stringResource(R.string.smart_assumed_mass,current.portion?:0.0),style=MaterialTheme.typography.bodySmall)
                PortionPicker(portionText,current.portion,enabled){portionText=it}
                Button(onClick={step=2},enabled=enabled&&portion!=null,modifier=Modifier.fillMaxWidth().height(52.dp)){Text(stringResource(R.string.studio_calculate))}
                TextButton(onClick={step=0}){Text(stringResource(R.string.back))}
            }
            if(step==2){
            Text(meal.name,style=MaterialTheme.typography.titleMedium)
            Text(portion?.let{stringResource(R.string.ai_grams,it)}?:stringResource(R.string.ai_unknown_mass))
            if (!fullyCalculated) Text(stringResource(R.string.nutr_partial), color = MaterialTheme.colorScheme.error)
            val base = energy.amount
            val adjusted = budgetCalories(base, reserve)
            FlowNutritionSummary(totals,reserve)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.smart_reserve), modifier = Modifier.weight(1f))
                Switch(checked = reserve, onCheckedChange = { reserve = it; prefs.edit().putBoolean("reserve",it).apply() }, enabled = enabled)
            }
            if (technical) Text(stringResource(R.string.smart_reserve_note), style = MaterialTheme.typography.bodySmall)
            Nutrient.entries.drop(4).take(2).forEach { NutrientLine(it, totals.getValue(it)) }
            TextButton(onClick = { micros = !micros }) { Text(stringResource(if (micros) R.string.nutr_hide_micros else R.string.nutr_show_micros)) }
            if (micros) Nutrient.entries.drop(6).forEach { NutrientLine(it, totals.getValue(it)) }
            TextButton(onClick = { technical = !technical }) { Text(stringResource(if (technical) R.string.diary_hide else R.string.diary_technical)) }
            if (technical) Text(stringResource(R.string.nutr_source), style = MaterialTheme.typography.bodySmall)
            if (!manual && energy.amount != null) DiarySaveButton(meal.name, weighed, current.rows.mapIndexed { i, row ->
                val picked = row.match.choices.firstOrNull { it.id == selected[i] }
                picked?.let { if (ru) it.ru else it.en } ?: weighed[i].food?.display(ru) ?: row.ingredient.name
            }, reserve, true, portion, enabled, signatures, onSaved)
            if(energy.amount==null) Text(stringResource(R.string.smart_need_estimate),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick={step=1;manual=false}){Text(stringResource(R.string.back))}
            }
            TextButton(onClick = { manual = !manual }) { Text(stringResource(if (manual) R.string.smart_close_manual else R.string.smart_manual)) }
        }
    }
    if (manual) NutritionEditor(meal, enabled, weighed)
}
