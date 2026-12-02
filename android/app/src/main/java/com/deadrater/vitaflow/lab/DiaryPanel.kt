package com.deadrater.vitaflow.lab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.UUID

internal fun ingredientIcon(label: String): String {
    val s = label.lowercase(java.util.Locale.ROOT).replace('ё','е')
    return when {
        listOf("борщ","щи","рассольник","солянк","уха","бульон","суп","broth","stock","soup").any { s.contains(it) } -> "🍲"
        listOf("лапш","noodle","паста","pasta","макарон","спагет") .any { s.contains(it) } -> "🍝"
        listOf("пельмен","вареник","манты","хинкал","dumpling").any{s.contains(it)} -> "🥟"
        listOf("пицц","pizza").any{s.contains(it)} -> "🍕"
        listOf("бургер","burger","шаурм","shawarma").any{s.contains(it)} -> "🍔"
        listOf("овся","каша","porridge","oatmeal").any{s.contains(it)} -> "🥣"
        listOf("кофе","латте","капучино","coffee","espresso").any{s.contains(it)} -> "☕"
        listOf("чай","tea").any{s.contains(it)} -> "🍵"
        listOf("торт","печень","шоколад","cake","cookie").any{s.contains(it)} -> "🍰"
        listOf("карто","potato").any { s.contains(it) } -> "🥔"
        listOf("кур","chick").any { s.contains(it) } -> "🍗"
        listOf("говяд","beef","свин","pork","мяс","meat").any { s.contains(it) } -> "🥩"
        listOf("рыб","fish","лосос","salmon").any { s.contains(it) } -> "🐟"
        listOf("морков","carrot").any { s.contains(it) } -> "🥕"
        listOf("лук","onion").any { s.contains(it) } -> "🧅"
        listOf("яйц","egg").any { s.contains(it) } -> "🥚"
        listOf("рис","rice").any { s.contains(it) } -> "🍚"
        listOf("хлеб","bread").any { s.contains(it) } -> "🍞"
        listOf("яблок","apple").any { s.contains(it) } -> "🍎"
        listOf("банан","banana").any { s.contains(it) } -> "🍌"
        listOf("молок","milk").any { s.contains(it) } -> "🥛"
        listOf("сыр","cheese").any { s.contains(it) } -> "🧀"
        listOf("овощ","veg","салат","salad").any { s.contains(it) } -> "🥗"
        else -> "🍽️"
    }
}

private fun defaultMealType(): MealType = when(LocalTime.now().hour) {
    in 5..10 -> MealType.BREAKFAST
    in 11..15 -> MealType.LUNCH
    in 16..21 -> MealType.DINNER
    else -> MealType.SNACK
}

@Composable
internal fun DiarySaveButton(
    suggestedName: String, foods: List<WeighedFood>, names: List<String>,
    reserve: Boolean, estimated: Boolean, portion: Double? = null, enabled: Boolean = true,
    signatures: List<VisualSignature> = emptyList(), onSaved: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var saved by rememberSaveable { mutableStateOf(false) }
    val id = rememberSaveable { UUID.randomUUID().toString() }
    var error by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf(suggestedName.take(160)) }
    var rename by remember { mutableStateOf(false) }
    var type by remember { mutableStateOf(defaultMealType()) }
    val energy = calculateNutrition(foods).getValue(Nutrient.ENERGY)
    Button(enabled = enabled && !saving && !saved && foods.isNotEmpty() && names.size == foods.size,
        onClick = { name = suggestedName.take(160); rename=false; open = true }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(if (saved) R.string.diary_saved else R.string.diary_save))
    }
    error?.let { Text(it,color = MaterialTheme.colorScheme.error) }
    if (open) AlertDialog(
        onDismissRequest = { if (!saving) open = false },
        title = { Text(stringResource(R.string.diary_save)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(name,style=MaterialTheme.typography.titleMedium)
                TextButton(enabled=!saving,onClick={rename=!rename}){Text(stringResource(R.string.choice_rename))}
                if(rename||name.isBlank())OutlinedTextField(name,{name=it.take(160)},label={Text(stringResource(R.string.diary_name))},enabled=!saving,singleLine=true)
                ChoiceTiles(MealType.entries.map{option->VisualChoice(option.name,stringResource(option.label),when(option){MealType.BREAKFAST->"🍳";MealType.LUNCH->"🍲";MealType.DINNER->"🍽️";MealType.SNACK->"🍎"})},setOf(type.name),!saving){type=MealType.valueOf(it)}
                if (!energy.complete) Text(stringResource(R.string.diary_partial_save),color=MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(enabled = !saving && name.isNotBlank(),onClick = {
                saving=true; error=null
                val snapshot = diaryMeal(name,type,foods,names,reserve,estimated,portion,id=id,signatures=signatures)
                scope.launch {
                    try {
                        MealDiary.save(context,snapshot)
                        saved=true; open=false; onSaved()
                    } catch(e: CancellationException) { throw e }
                    catch(e: Exception) { error=e.message ?: e.javaClass.simpleName; open=false }
                    finally { saving=false }
                }
            }) { Text(stringResource(R.string.diary_confirm)) }
        },
        dismissButton = { TextButton(enabled=!saving,onClick={open=false}){Text(stringResource(R.string.ai_cancel))} }
    )
}

@Composable
internal fun DiaryPanel(onAdd: () -> Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val prefs=remember(context){context.getSharedPreferences("flow_goals_"+AccountAuth.owner(),android.content.Context.MODE_PRIVATE)}
    var goal by remember { mutableStateOf(prefs.getInt("kcal",0).takeIf{it>0}) }
    var goalOpen by remember { mutableStateOf(false) }
    var goalText by remember { mutableStateOf("") }
    var dateString by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val day=LocalDate.parse(dateString)
    val revision by MealDiary.revision.collectAsState()
    var meals by remember(day) { mutableStateOf<List<DiaryMeal>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var pendingDelete by remember { mutableStateOf<DiaryMeal?>(null) }
    var deleting by remember { mutableStateOf(false) }
    LaunchedEffect(day,revision,retry) {
        error=null
        try { meals=MealDiary.forDay(context,day) }
        catch(e: CancellationException) {throw e}
        catch(e: Exception) { error=e.message ?: e.javaClass.simpleName }
    }
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            TextButton(onClick={dateString=day.minusDays(1).toString()}) {Text("‹")}
            Text(day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),modifier=Modifier.padding(top=12.dp),style=MaterialTheme.typography.titleMedium)
            TextButton(enabled=day.isBefore(LocalDate.now()),onClick={dateString=day.plusDays(1).toString()}) {Text("›")}
        }
        if(day!=LocalDate.now()) TextButton(onClick={dateString=LocalDate.now().toString()}) {Text(stringResource(R.string.diary_today))}
        error?.let {
            Text(it,color=MaterialTheme.colorScheme.error)
            TextButton(onClick={retry++}){Text(stringResource(R.string.refresh))}
        }
        val entries=meals
        if(entries==null) Text(stringResource(R.string.diary_loading))
        else {
            val summary=summarizeDay(entries)
            FlowCalorieCard(summary,entries.isEmpty(),goal){goalText=goal?.toString().orEmpty();goalOpen=true}
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(stringResource(R.string.flow_meals),style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f));TextButton(onClick=onAdd){Text("+ "+stringResource(R.string.nav_food))}}
            if(entries.isEmpty()) {
                Card(Modifier.fillMaxWidth(),colors=androidx.compose.material3.CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer)){
                    Column(Modifier.fillMaxWidth().padding(16.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)){
                        FoodArtwork("🍲",Modifier.size(72.dp))
                        Text(stringResource(R.string.diary_empty),style=MaterialTheme.typography.bodyMedium)
                        Button(onClick=onAdd,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.diary_add))}
                    }
                }
            }
            entries.forEach{ meal -> key(meal.id){
                var expanded by remember {mutableStateOf(false)}
                Card(Modifier.fillMaxWidth(),colors=androidx.compose.material3.CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer)){
                    Column(Modifier.padding(10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                        val time=Instant.ofEpochMilli(meal.epochMillis).atZone(ZoneId.systemDefault()).toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm"))
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            FoodArtwork(ingredientIcon(meal.name),Modifier.size(64.dp))
                            Column(Modifier.weight(1f).padding(horizontal=8.dp)){
                                Text(stringResource(meal.type.label)+" · "+time,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(meal.name,style=MaterialTheme.typography.titleMedium)
                                Text(meal.portion?.let{stringResource(R.string.ai_grams,it)}?:stringResource(R.string.ai_unknown_mass),style=MaterialTheme.typography.labelSmall)
                            }
                            Text((meal.budget?.let{stringResource(R.string.smart_kcal,it)}?:"—")+if(meal.energy.complete)"" else " *",style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.primary)
                        }
                        if(meal.estimated) Text(stringResource(R.string.diary_estimated),style=MaterialTheme.typography.labelSmall)
                        Row {
                            TextButton(onClick={expanded=!expanded}){Text(stringResource(if(expanded)R.string.diary_hide else R.string.diary_details))}
                            TextButton(onClick={pendingDelete=meal}){Text(stringResource(R.string.diary_delete))}
                        }
                        AnimatedVisibility(expanded){
                          Column(verticalArrangement=Arrangement.spacedBy(5.dp)){
                            meal.ingredients.forEach { ing ->
                                Text(ingredientIcon(ing.name)+" "+ing.name+" · "+(ing.grams?.let{stringResource(R.string.ai_grams,it)} ?: "—"))
                            }
                            Nutrient.entries.forEach { n -> NutrientLine(n,meal.totals[n.name] ?: NutrientTotal(null,0,meal.ingredients.size)) }
                            if(meal.reserve) Text(stringResource(R.string.smart_reserve_note),style=MaterialTheme.typography.bodySmall)
                          }
                        }
                    }
                }
            }}
        }
    }
    if(goalOpen)AlertDialog(onDismissRequest={goalOpen=false},title={Text(stringResource(R.string.flow_goal))},
        text={Column{Text(stringResource(R.string.flow_goal_note));OutlinedTextField(goalText,{goalText=it.filter{c->c.isDigit()}.take(5)},label={Text(stringResource(R.string.flow_kcal))},singleLine=true)}},
        confirmButton={TextButton(enabled=goalText.isBlank()||goalText.toIntOrNull()?.let{it in 500..10000}==true,onClick={
            goal=goalText.toIntOrNull();prefs.edit().putInt("kcal",goal?:0).apply();goalOpen=false
        }){Text(stringResource(R.string.diary_confirm))}},dismissButton={TextButton(onClick={goalOpen=false}){Text(stringResource(R.string.ai_cancel))}})
    pendingDelete?.let{ meal -> AlertDialog(
        onDismissRequest={if(!deleting)pendingDelete=null},
        title={Text(stringResource(R.string.diary_delete))},
        text={Text(meal.name)},
        confirmButton={TextButton(enabled=!deleting,onClick={
            deleting=true
            scope.launch {
                try{MealDiary.delete(context,meal.id);pendingDelete=null}
                catch(e:CancellationException){throw e}
                catch(e:Exception){error=e.message ?: e.javaClass.simpleName;pendingDelete=null}
                finally{deleting=false}
            }
        }){Text(stringResource(R.string.diary_delete))}},
        dismissButton={TextButton(enabled=!deleting,onClick={pendingDelete=null}){Text(stringResource(R.string.ai_cancel))}}
    )}
}
