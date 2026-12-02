package com.deadrater.vitaflow.lab

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.roundToInt

internal data class VisualChoice(val id:String,val title:String,val icon:String,val subtitle:String?=null)

@Composable
internal fun ChoiceTiles(options:List<VisualChoice>,selected:Set<String> = emptySet(),enabled:Boolean=true,onSelect:(String)->Unit){
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        options.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                pair.forEach { option ->
                    val active=option.id in selected
                    Card(onClick={onSelect(option.id)},enabled=enabled,modifier=Modifier.weight(1f),
                        shape=RoundedCornerShape(18.dp),
                        colors=CardDefaults.cardColors(containerColor=if(active)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer),
                        border=androidx.compose.foundation.BorderStroke(1.dp,if(active)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)){
                        Column(Modifier.fillMaxWidth().heightIn(min=94.dp).padding(10.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(5.dp)){
                            if(option.icon in setOf("🍲","🍝","🍜","🥣","🍚","🍛","🥗","🥕","🥩","🥓","🍗","🐟","🍳","🥚","🥟","🥔","🍔","🍕","🍰","🥐","🍞","🍎","🍌","☕","🍵","🥛","🍽️")) FoodArtwork(option.icon,Modifier.size(68.dp)) else Text(option.icon,style=MaterialTheme.typography.headlineMedium)
                            Text(option.title,style=MaterialTheme.typography.labelLarge,textAlign=TextAlign.Center)
                            option.subtitle?.let{Text(it,style=MaterialTheme.typography.labelSmall,textAlign=TextAlign.Center)}
                        }
                    }
                }
                if(pair.size==1)Spacer(Modifier.weight(1f))
            }
        }
    }
}

internal fun portionChoices(base:Double?):List<Int>{
    if(base==null || !base.isFinite() || base<=0)return listOf(100,200,350)
    return listOf(base*.65,base,base*1.5).map{it.roundToInt().coerceIn(1,5000)}
}

@Composable
internal fun PortionPicker(value:String,base:Double?,enabled:Boolean=true,onChange:(String)->Unit){
    var custom by remember{mutableStateOf(false)}
    val amounts=portionChoices(base)
    val titles=listOf(R.string.choice_small,R.string.choice_regular,R.string.choice_large)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        amounts.forEachIndexed{i,g->
            val active=parseGrams(value)?.let{kotlin.math.abs(it-g)<0.51}==true
            Card(onClick={onChange(g.toString());custom=false},enabled=enabled,modifier=Modifier.weight(1f),shape=RoundedCornerShape(16.dp),
                border=androidx.compose.foundation.BorderStroke(1.dp,if(active)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                colors=CardDefaults.cardColors(containerColor=if(active)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)){
                Column(Modifier.fillMaxWidth().padding(6.dp),horizontalAlignment=Alignment.CenterHorizontally){
                    Box(Modifier.height(62.dp),contentAlignment=Alignment.Center){FoodArtwork("🍲",Modifier.size(listOf(39.dp,51.dp,62.dp)[i]))}
                    Text(stringResource(titles[i]),style=MaterialTheme.typography.labelMedium,textAlign=TextAlign.Center,maxLines=2)
                    Text(stringResource(R.string.choice_grams,g),style=MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
    TextButton(enabled=enabled,onClick={custom=!custom}){Text(stringResource(R.string.choice_exact_weight))}
    AnimatedVisibility(custom){
        OutlinedTextField(value,{onChange(it.take(12))},label={Text(stringResource(R.string.nutr_weight))},
            enabled=enabled,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),
            isError=value.isNotBlank()&&parseGrams(value)==null,modifier=Modifier.fillMaxWidth())
    }
}

internal data class FoodGroup(val label:Int,val icon:String,val ids:List<String>)
internal val groups=listOf(
    FoodGroup(R.string.choice_soups,"🍲",listOf("R0001","R0003","R0004","R0005","R0006","R0010","R0011","R0012","R0014","R0017")),
    FoodGroup(R.string.choice_mains,"🍛",listOf("R0031","R0032","R0036","R0037","R0044","R0051","R0053","R0055","R0056","R0078","R0100")),
    FoodGroup(R.string.choice_sides,"🍝",listOf("20121","20110","20134","20115","20045","20010","11367","11371","R0045","R0047")),
    FoodGroup(R.string.choice_meats,"🥩",listOf("05064","05065","13364","10061","23569","07024","15016","15151","15121")),
    FoodGroup(R.string.choice_salads,"🥗",listOf("R0018","R0019","R0020","R0021","R0022","R0023","R0026","R0028","R0030")),
    FoodGroup(R.string.choice_breakfast,"🍳",listOf("01129","01130","08121","R0060","R0062","R0064","01015","01116","R0067","R0070")),
    FoodGroup(R.string.choice_fruit,"🍎",listOf("09003","09040","09200","09218","09252","09316","09132","09037","11205","11529","11081","11124")),
    FoodGroup(R.string.choice_sweets,"🍰",listOf("18239","18293","18367","18178","18159","18096","19120","19270","R0095")),
    FoodGroup(R.string.choice_drinks,"☕",listOf("14411","14355","14209","R0083","R0084","R0085","R0086","R0087","09206","01289")),
    FoodGroup(R.string.choice_fastfood,"🍔",listOf("R0072","R0073","R0074","R0075","R0076","R0077","R0078"))
)

@Composable
internal fun FoodTiles(foods:List<FoodEntry>,ru:Boolean,enabled:Boolean=true,onSelect:(FoodEntry)->Unit){
    ChoiceTiles(foods.distinctBy{it.id}.map{f->VisualChoice(f.id,f.display(ru),ingredientIcon(f.russian.ifBlank{f.english}))},
        enabled=enabled){id->foods.firstOrNull{it.id==id}?.let(onSelect)}
}

@Composable
internal fun CatalogChoices(foods:List<FoodEntry>,ru:Boolean,enabled:Boolean=true,onSelect:(FoodEntry)->Unit){
    var group by remember{mutableStateOf<Int?>(null)}
    val byId=remember(foods){foods.associateBy{it.id}}
    if(group==null)ChoiceTiles(groups.mapIndexed{i,g->VisualChoice(i.toString(),stringResource(g.label),g.icon)},enabled=enabled){group=it.toIntOrNull()}
    else{
        TextButton(onClick={group=null}){Text(stringResource(R.string.choice_categories))}
        FoodTiles(groups[group!!].ids.mapNotNull{byId[it]},ru,enabled,onSelect)
    }
}

internal data class AnswerChoice(val ru:String,val en:String,val icon:String)
internal data class QuestionChoices(val options:List<AnswerChoice>,val multiple:Boolean=false)
internal fun questionChoices(question:String):QuestionChoices{
    val q=foodNorm(question)
    fun has(vararg words:String)=words.any{q.contains(it)}
    fun o(ru:String,en:String,icon:String)=AnswerChoice(ru,en,icon)
    return when{
        has("объем","масса","вес","размер порции","portion size","weight","how much","volume","грамм","how many grams")->
            QuestionChoices(listOf(o("Небольшая порция, около 150 г","Small serving, about 150 g","◔"),o("Средняя порция, около 250 г","Medium serving, about 250 g","◑"),o("Большая порция, около 400 г","Large serving, about 400 g","●")))
        has("вид мяса","тип мяса","какое мясо","какой вид мяса","type of meat","kind of meat","which meat","what meat","курица или","chicken or","говядина или")->
            QuestionChoices(listOf(o("Курица","Chicken","🍗"),o("Говядина","Beef","🥩"),o("Свинина","Pork","🥓"),o("Индейка","Turkey","🍗"),o("Рыба","Fish","🐟")))
        has("вид лапши","какая лапша","тип лапши","type of noodle","kind of noodle","which noodle")->
            QuestionChoices(listOf(o("Пшеничная","Wheat noodles","🍝"),o("Яичная","Egg noodles","🍜"),o("Рисовая","Rice noodles","🍜"),o("Гречневая","Soba noodles","🍜")))
        has("способ приготов","как приготов","как было приготов","cooking method","how was","how is it cooked")->
            QuestionChoices(listOf(o("Варка","Boiled","🍲"),o("Жарка","Fried","🍳"),o("Запекание","Baked","♨"),o("На пару","Steamed","♨"),o("Сырое","Raw","🥗")))
        has("ингредиент","состав","ingredient","composition","что входит","что содерж")->
            QuestionChoices(listOf(o("Мясо","Meat","🥩"),o("Курица","Chicken","🍗"),o("Картофель","Potatoes","🥔"),o("Овощи","Vegetables","🥕"),o("Лапша","Noodles","🍜"),o("Крупа / рис","Grains / rice","🍚"),o("Рыба","Fish","🐟"),o("Яйца","Eggs","🥚")),true)
        else -> QuestionChoices(emptyList())
    }
}
