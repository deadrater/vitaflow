package com.deadrater.vitaflow.lab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import java.util.Locale

@Composable
internal fun MemoryRecipePanel(meal: DiaryMeal, signatures: List<VisualSignature>, onDiscard: () -> Unit) {
    val context=LocalContext.current
    var catalog by remember(meal.id){mutableStateOf<List<FoodEntry>?>(null)}
    var error by remember(meal.id){mutableStateOf<String?>(null)}
    LaunchedEffect(meal.id){
        try {catalog=NutritionCatalog.load(context)}
        catch(e:CancellationException){throw e}
        catch(e:Exception){error=e.message ?: e.javaClass.simpleName}
    }
    var mass by remember(meal.id){mutableStateOf("")}
    val prefs=remember(context){context.getSharedPreferences("smart_nutrition",android.content.Context.MODE_PRIVATE)}
    var reserve by remember{mutableStateOf(prefs.getBoolean("reserve",true))}
    val portion=parseGrams(mass)
    val foods=if(portion!=null && catalog!=null) memoryFoods(meal,portion,catalog.orEmpty()) else null
    Card(Modifier.fillMaxWidth()){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(stringResource(R.string.memory_reuse),style=MaterialTheme.typography.titleMedium)
            Text(meal.name,style=MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.memory_caution))
            meal.ingredients.forEach{Text(ingredientIcon(it.name)+" "+it.name)}
            TextButton(onClick={
                mass=meal.portion?.let{String.format(Locale.US,"%.1f",it)}.orEmpty()
            }){Text(stringResource(R.string.memory_same_portion,meal.portion ?: 0.0))}
            OutlinedTextField(mass,{mass=it.take(12)},label={Text(stringResource(R.string.memory_new_mass))},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),modifier=Modifier.fillMaxWidth(),isError=mass.isNotBlank()&&portion==null)
            error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
            if(foods!=null){
                val totals=calculateNutrition(foods)
                val energy=totals.getValue(Nutrient.ENERGY)
                Text(budgetCalories(energy.amount,reserve)?.let{stringResource(R.string.smart_kcal,it)} ?: "—",style=MaterialTheme.typography.headlineMedium)
                Row(Modifier.fillMaxWidth()){
                    Text(stringResource(R.string.smart_reserve),modifier=Modifier.weight(1f))
                    Switch(checked=reserve,onCheckedChange={reserve=it;prefs.edit().putBoolean("reserve",it).apply()})
                }
                Nutrient.entries.drop(1).take(3).forEach{NutrientLine(it,totals.getValue(it))}
                DiarySaveButton(meal.name,foods,meal.ingredients.map{it.name},reserve,true,portion,signatures=signatures)
            } else if(portion!=null && catalog!=null) Text(stringResource(R.string.memory_unavailable),color=MaterialTheme.colorScheme.error)
            TextButton(onClick=onDiscard){Text(stringResource(R.string.memory_new_analysis))}
        }
    }
}
