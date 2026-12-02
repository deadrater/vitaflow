package com.deadrater.vitaflow.lab

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun FoodStudio(onDone:()->Unit){
    val context=LocalContext.current
    val ru=stringResource(R.string.ai_output_locale)=="ru"
    var stage by rememberSaveable{mutableStateOf("catalog")}
    var category by rememberSaveable{mutableStateOf(-1)}
    var selectedId by rememberSaveable{mutableStateOf<String?>(null)}
    var search by rememberSaveable{mutableStateOf(false)}
    var query by rememberSaveable{mutableStateOf("")}
    var catalog by remember{mutableStateOf<List<FoodEntry>>(emptyList())}
    var error by remember{mutableStateOf<String?>(null)}
    var results by remember{mutableStateOf<List<FoodEntry>>(emptyList())}
    val byId=remember(catalog){catalog.associateBy{it.id}}
    LaunchedEffect(Unit){
        try{catalog=NutritionCatalog.load(context)}
        catch(e:CancellationException){throw e}
        catch(e:Exception){error=e.message?:e.javaClass.simpleName}
    }
    LaunchedEffect(query,catalog){
        results=withContext(Dispatchers.Default){NutritionCatalog.search(catalog,query,24)}
    }
    fun back(){
        if(stage!="catalog"){stage="catalog";selectedId=null}
        else {category=-1;search=false;query=""}
    }
    BackHandler(enabled=stage!="catalog"||category>=0||search){back()}
    AnimatedContent(stage,transitionSpec={(fadeIn(tween(220))+slideInHorizontally(tween(280)){it/8}) togetherWith fadeOut(tween(120))},label="food stage"){target->
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)){
            when(target){
                "photo"->{TextButton(onClick={back()}){Text(stringResource(R.string.back))};LocalAiPanel(showFood=true,studioMode=true,onSaved={stage="catalog";selectedId=null;onDone()})}
                "custom"->{TextButton(onClick={back()}){Text(stringResource(R.string.back))};NutritionEditor()}
                "detail"->{
                    TextButton(onClick={back()}){Text(stringResource(R.string.back))}
                    val food=byId[selectedId]
                    if(food!=null)key(food.id){FoodDetail(food,ru){stage="catalog";selectedId=null;onDone()}}
                    else Text(error?:stringResource(R.string.nutr_loading))
                }
                else->{
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        Button(onClick={stage="photo"},modifier=Modifier.weight(1f).height(54.dp)){
                            FlowIcon("camera",Modifier.size(22.dp),MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(6.dp));Text(stringResource(R.string.flow_take_photo))
                        }
                        OutlinedButton(onClick={stage="custom"},modifier=Modifier.weight(1f).height(54.dp)){Text(stringResource(R.string.studio_custom))}
                    }
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        Text(stringResource(if(category<0)R.string.studio_categories else groups[category].label),style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
                        TextButton(onClick={search=!search;query=""}){Text(stringResource(R.string.studio_search))}
                    }
                    if(search)OutlinedTextField(query,{query=it.take(160)},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text(stringResource(R.string.nutr_search))})
                    error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
                    if(catalog.isEmpty()&&error==null)LinearProgressIndicator(Modifier.fillMaxWidth())
                    if(search&&query.isNotBlank()){
                        StudioGrid(results,ru){selectedId=it.id;stage="detail"}
                        if(results.isEmpty())Text(stringResource(R.string.smart_no_matches))
                    }else if(category<0){
                        groups.chunked(3).forEachIndexed{row,groupRow->
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                groupRow.forEachIndexed{col,g->
                                    StudioTile(stringResource(g.label),g.icon,Modifier.weight(1f)){category=row*3+col}
                                }
                                repeat(3-groupRow.size){Spacer(Modifier.weight(1f))}
                            }
                        }
                        Text(stringResource(R.string.studio_popular),style=MaterialTheme.typography.titleLarge)
                        StudioGrid(listOf("R0001","R0018","R0031","R0055","R0036","R0078").mapNotNull{byId[it]},ru){selectedId=it.id;stage="detail"}
                    }else{
                        TextButton(onClick={category=-1}){Text(stringResource(R.string.choice_categories))}
                        StudioGrid(groups[category].ids.mapNotNull{byId[it]},ru){selectedId=it.id;stage="detail"}
                    }
                }
            }
        }
    }
}
@Composable
private fun StudioTile(label:String,art:String,modifier:Modifier,onClick:()->Unit){
    Card(onClick=onClick,modifier=modifier,shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer)){
        Column(Modifier.fillMaxWidth().height(116.dp).padding(6.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
            FoodArtwork(art,Modifier.size(70.dp))
            Text(label,style=MaterialTheme.typography.labelMedium,textAlign=TextAlign.Center,maxLines=2)
        }
    }
}
@Composable
private fun StudioGrid(foods:List<FoodEntry>,ru:Boolean,onPick:(FoodEntry)->Unit){
    foods.chunked(3).forEach{row->
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            row.forEach{food->StudioTile(food.display(ru).substringBefore(" · "),ingredientIcon(food.russian.ifBlank{food.english}),Modifier.weight(1f)){onPick(food)}}
            repeat(3-row.size){Spacer(Modifier.weight(1f))}
        }
    }
}
@Composable
private fun FoodDetail(food:FoodEntry,ru:Boolean,onDone:()->Unit){
    val context=LocalContext.current
    val prefs=remember{context.getSharedPreferences("smart_nutrition",android.content.Context.MODE_PRIVATE)}
    var reserve by remember{mutableStateOf(prefs.getBoolean("reserve",true))}
    var mass by rememberSaveable{mutableStateOf(food.typicalGrams?.toInt()?.toString().orEmpty())}
    val portion=parseGrams(mass)
    val weighed=listOf(WeighedFood(food,portion))
    val totals=calculateNutrition(weighed)
    val energy=totals.getValue(Nutrient.ENERGY)
    var micros by remember{mutableStateOf(false)}
    Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer)){
        Column(Modifier.fillMaxWidth().padding(16.dp),horizontalAlignment=Alignment.CenterHorizontally){
            FoodArtwork(ingredientIcon(food.russian.ifBlank{food.english}),Modifier.size(150.dp))
            Text(food.display(ru).substringBefore(" · "),style=MaterialTheme.typography.headlineSmall,textAlign=TextAlign.Center)
            if(food.isRecipe)Text(stringResource(R.string.smart_recipe_note),style=MaterialTheme.typography.bodySmall,textAlign=TextAlign.Center)
        }
    }
    Text(stringResource(R.string.studio_portion),style=MaterialTheme.typography.titleLarge)
    PortionPicker(mass,food.typicalGrams){mass=it}
    FlowNutritionSummary(totals,reserve)
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Text(stringResource(R.string.smart_reserve),modifier=Modifier.weight(1f));Switch(reserve,{reserve=it;prefs.edit().putBoolean("reserve",it).apply()})
    }
    if(!energy.complete)Text(stringResource(R.string.nutr_partial),style=MaterialTheme.typography.bodySmall)
    TextButton(onClick={micros=!micros}){Text(stringResource(if(micros)R.string.nutr_hide_micros else R.string.nutr_show_micros))}
    AnimatedVisibility(micros){Column{Nutrient.entries.drop(6).forEach{NutrientLine(it,totals.getValue(it))}}}
    if(energy.amount!=null)DiarySaveButton(food.display(ru).substringBefore(" · "),weighed,listOf(food.display(ru)),reserve,true,portion,onSaved=onDone)
}

@Composable
internal fun FlowNutritionSummary(totals:Map<Nutrient,NutrientTotal>,reserve:Boolean){
    val energy=totals.getValue(Nutrient.ENERGY)
    Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer),shape=RoundedCornerShape(24.dp)){
        Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Text(stringResource(R.string.studio_estimate),style=MaterialTheme.typography.labelLarge)
            Text(budgetCalories(energy.amount,reserve)?.let{stringResource(R.string.smart_kcal,it)+if(energy.complete)"" else " *"}?:"—",style=MaterialTheme.typography.displaySmall,color=MaterialTheme.colorScheme.onPrimaryContainer)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                listOf(Nutrient.PROTEIN to FlowProtein,Nutrient.FAT to FlowFat,Nutrient.CARBS to FlowCarbs).forEach{(n,color)->
                    val total=totals.getValue(n)
                    Column(Modifier.weight(1f).background(MaterialTheme.colorScheme.surface,RoundedCornerShape(12.dp)).padding(8.dp)){
                        Text(stringResource(n.label),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(total.amount?.let{stringResource(R.string.flow_grams,it)+if(total.complete)"" else "*"}?:"—",style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            if(reserve&&energy.amount!=null)Text(stringResource(R.string.smart_base_kcal,energy.amount),style=MaterialTheme.typography.labelSmall)
        }
    }
}
