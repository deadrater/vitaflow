package com.deadrater.vitaflow.lab

import java.util.Locale

internal data class SmartChoice(val id: String, val ru: String, val en: String)
internal data class SmartMatch(val choices: List<SmartChoice>, val automatic: Boolean)
internal data class SmartRow(val ingredient: MealIngredient, val grams: Double?, val match: SmartMatch)
internal data class SmartPlan(val portion: Double?, val assumedPortion: Boolean, val rows: List<SmartRow>, val inferredShares: Boolean)

private fun norm(s: String) = s.lowercase(Locale.ROOT).replace('ё','е')
private fun has(s: String, vararg words: String) = words.any { s.contains(it) }
private fun choice(id: String, ru: String, en: String) = SmartChoice(id, ru, en)
private fun single(id: String, ru: String, en: String) = SmartMatch(listOf(choice(id, ru, en)), true)
private fun ambiguous(vararg choices: SmartChoice) = SmartMatch(choices.toList(), false)

internal fun smartMatch(item: MealIngredient, catalog: List<FoodEntry>): SmartMatch {
    val n = norm(item.name)
    val m = norm(item.method)
    val raw = has(n+" "+m, "сырой","сырая","сырое","raw","необработ")
    val fried = has(n+" "+m, "жарен","жарка","fried","frying")
    val roasted = has(n+" "+m, "запеч","запек","roast","baked")
    // Only curated, single-food records can be automatically assigned.
    // Composite dishes and unusual preparations remain explicitly unresolved.
    val dry = has(n+" "+m,"сух","dry","uncooked","неварен")
    val noodle = has(n,"лапш","noodle","вермишел","spaghetti","спагет","соба","soba")
    val local = exactLocalFood(catalog,item.name)?.takeIf { f ->
        // Explicit preparation must not be silently overridden by an alias.
        val en=norm(f.english)
        (!raw || has(en,"raw") || has(n,"сырой","сырая","сырое","raw")) &&
        (!dry || has(en,"dry","unckd","uncooked") || f.id=="06583") &&
        (!fried || f.isRecipe || has(en,"fried","frying","pan-brown","stir-fried") || has(n,"жарен","жарка","fried")) &&
        (!roasted || f.isRecipe || has(en,"rstd","roast","bkd","baked","dry heat") || has(n,"запеч","baked","roast"))
    }
    val match = when {
        local!=null -> SmartMatch(listOf(choice(local.id,local.display(true),local.display(false))),true)
        noodle && !raw && !dry && !fried && !roasted &&
            !has(n,"суп","soup","бульон","broth","соус","sauce","фунчоз","glass noodle","стеклян","быстрого","instant","рамен","ramen","доширак","роллтон","с мясом","with meat","с овощ","with veg") -> {
            val wheat=choice("20121","Пшеничная лапша, варёная","Wheat pasta, cooked")
            val egg=choice("20110","Яичная лапша, варёная","Egg noodles, cooked")
            val rice=choice("20134","Рисовая лапша, варёная","Rice noodles, cooked")
            val soba=choice("20115","Гречневая лапша соба, варёная","Soba noodles, cooked")
            when {
                has(n,"рисов","rice")->SmartMatch(listOf(rice),true)
                has(n,"греч","соба","soba","buckwheat")->SmartMatch(listOf(soba),true)
                has(n,"яич","egg")->SmartMatch(listOf(egg),true)
                else->SmartMatch(listOf(wheat,egg,rice,soba),true)
            }
        }
        has(n, "бульон","broth","stock") && !has(n,"лапш","noodle","с мясом","with meat","концентрат","кубик","cube","dry") -> {
            val chicken = choice("06172","Куриный бульон, домашний","Chicken stock, homemade")
            val beef = choice("06170","Говяжий бульон, домашний","Beef stock, homemade")
            val fish = choice("06174","Рыбный бульон, домашний","Fish stock, homemade")
            val veg = choice("06700","Овощной бульон, готовый","Vegetable broth, ready to serve")
            when {
                has(n,"кур","chick") -> SmartMatch(listOf(chicken), true)
                has(n,"говяд","beef") -> SmartMatch(listOf(beef), true)
                has(n,"рыб","fish") -> SmartMatch(listOf(fish), true)
                has(n,"овощ","veg") -> SmartMatch(listOf(veg), true)
                else -> ambiguous(chicken, beef, veg, fish)
            }
        }
        has(n,"карто","potato") && !has(n,"пюре","mashed","фри","fries","чипс","chips","суп","soup","салат","salad","крахмал","starch") && !raw && !fried && !roasted ->
            single("11367","Картофель отварной без кожи","Potatoes, boiled, without skin")
        has(n,"кур","chicken") && !has(n,"суп","soup","бульон","broth","котлет","nugget","крыл","wing","печен","liver","кожа","skin on") && !raw && !fried -> when {
            has(n,"груд","филе","breast") -> if (roasted) single("05064","Куриная грудка запечённая","Chicken breast, roasted") else single("05065","Куриная грудка тушёная","Chicken breast, stewed")
            has(n,"бедр","thigh") -> if (roasted) single("05098","Куриное бедро запечённое","Chicken thigh, roasted") else single("05099","Куриное бедро тушёное","Chicken thigh, stewed")
            else -> if (roasted) single("05013","Курица запечённая, мясо","Chicken meat, roasted") else single("05014","Курица тушёная, мясо","Chicken meat, stewed")
        }
        has(n,"говяд","beef") && !raw && !fried && !has(n,"фарш","ground","котлет","суп","soup","бульон") ->
            single("13364","Говядина приготовленная, постная","Beef, cooked, lean")
        has(n,"свин","pork") && roasted && !raw && !fried && has(n,"вырезк","tenderloin") ->
            single("10061","Свиная вырезка запечённая","Pork tenderloin, roasted")
        n in listOf("мясо","meat","мясо вареное","вареное мясо","кусочки мяса") -> ambiguous(
            choice("05014","Курица, тушёное мясо","Chicken, stewed meat"),
            choice("13364","Говядина, приготовленная","Beef, cooked"),
            choice("10061","Свинина, запечённая вырезка","Pork tenderloin, roasted"))
        has(n,"морков","carrot") && !fried && !roasted && !has(n,"салат","salad","сок","juice") -> if(raw) single("11124","Морковь сырая","Carrots, raw") else single("11125","Морковь варёная","Carrots, boiled")
        has(n,"лук","onion") && !fried && !roasted && !has(n,"зелен","green","порей","leek","чеснок","garlic") -> if(raw) single("11282","Лук репчатый сырой","Onions, raw") else single("11283","Лук репчатый варёный","Onions, boiled")
        has(n,"греч","buckwheat") && !raw && !has(n,"сух","dry","мука","flour") -> single("20010","Гречка варёная","Buckwheat groats, cooked")
        has(n,"рис","rice") && !raw && !dry && !fried && !noodle && !has(n,"бур","brown","дикий","wild","сух","dry","плов","pilaf","мука","flour") -> single("20045","Рис белый варёный","White rice, cooked")
        has(n,"макарон","паста","pasta","macaroni") && !raw && !dry && !fried && !has(n,"соус","sauce","сух","dry","начин","stuffed") -> single("20121","Макароны варёные","Pasta, cooked")
        has(n,"яйц","egg") && !raw && !fried && has(n+" "+m,"вар","boil") -> single("01129","Яйцо варёное","Egg, hard-boiled")
        has(n,"яблок","apple") && !has(n,"сок","juice","пюре","суш","dried","запеч","baked","пирог","pie") -> single("09003","Яблоко с кожурой","Apple, raw, with skin")
        has(n,"банан","banana") && !has(n,"суш","dried","чипс","chips","жар","fried") -> single("09040","Банан","Banana, raw")
        has(n,"огур","cucumber") && !has(n,"солен","марин","pickle","салат","salad") -> single("11205","Огурец свежий","Cucumber, raw")
        has(n,"помидор","томат","tomato") && !has(n,"соус","sauce","паста","paste","сок","juice","суп","soup","консерв","canned") && !fried && !roasted -> single("11529","Помидор свежий","Tomato, raw")
        has(n,"масло олив","оливковое масло","olive oil") -> single("04053","Масло оливковое","Olive oil")
        has(n,"подсолнеч","sunflower oil") -> single("04060","Масло подсолнечное","Sunflower oil")
        has(n,"сливочное масло","butter") && !has(n,"арахис","peanut","орех","nut") -> single("01145","Масло сливочное несолёное","Butter, unsalted")
        n in listOf("вода","water") -> single("14411","Вода","Water")
        else -> {
            val exact = catalog.singleOrNull { norm(it.english) == n || (it.russian.isNotBlank() && norm(it.russian) == n) }
            if (exact != null && !has(norm(exact.english),"babyfood","infant formula")) SmartMatch(listOf(choice(exact.id, exact.russian.ifBlank { item.name }, exact.english)), true)
            else SmartMatch(emptyList(), false)
        }
    }
    val available = match.choices.filter { c -> catalog.any { it.id == c.id } }
    return SmartMatch(available, match.automatic && available.isNotEmpty() && available.first().id == match.choices.firstOrNull()?.id)
}

private fun nominal(item: MealIngredient): Double? = item.grams ?: item.range?.let { (it.min + it.max) / 2.0 }
private fun share(item: MealIngredient): Double {
    val n = norm(item.name)
    return when {
        has(n,"бульон","broth","stock","жидкость") -> 5.0
        has(n,"масло","oil","butter") -> 0.2
        has(n,"соль","salt","специ","spice") -> 0.03
        has(n,"лук","onion","морков","carrot") -> 0.7
        else -> 2.0
    }
}

internal fun typicalPortion(meal:MealEstimate,catalog:List<FoodEntry>):Double? {
    val n=norm(meal.name)
    if(has(n,"сух","dry","uncooked","неварен","быстрого","instant","рамен","ramen","доширак","роллтон")&&!has(n,"суп","soup"))return null
    if(meal.items.size==1){
        val item=meal.items.single()
        if(has(norm(item.name+" "+item.method),"сух","dry","uncooked","неварен","быстрого","instant","рамен","ramen"))return null
        val match=smartMatch(item,catalog)
        if(match.automatic)catalog.firstOrNull{it.id==match.choices.firstOrNull()?.id}?.typicalGrams?.let{return it}
    }
    exactLocalFood(catalog,meal.name)?.typicalGrams?.let{return it}
    if(has(n,"суп","бульон","soup","broth"))return 350.0
    if(has(n,"лапш","noodle","вермишел","паста","pasta","макарон","macaroni","спагет","spaghetti","соба","soba","рис","rice","греч","buckwheat"))return 200.0
    if(has(n,"салат","salad"))return 180.0
    return null
}

internal fun smartPlan(meal: MealEstimate, catalog: List<FoodEntry>): SmartPlan {
    val items = meal.items
    if (items.isEmpty()) return SmartPlan(null, false, emptyList(), false)
    val known = items.map(::nominal)
    val estimated = meal.portion?.let { (it.min + it.max) / 2 }
    val allKnown = known.all { it != null }
    // A total with no scale is a hypothesis, never a measurement.
    val fallback = typicalPortion(meal,catalog)
    val portion = estimated ?: (if (allKnown) known.filterNotNull().sum() else fallback)
    val valid = portion?.takeIf { it.isFinite() && it > 0 && it <= 5000 }
    val knownSum = known.filterNotNull().sum()
    val missing = known.count { it == null }
    val weights = if (valid == null) known else if (missing == 0) {
        known.map { if (knownSum > 0) it!! * valid / knownSum else null }
    } else {
        // Preserve known masses when there is room; if they fill the whole
        // serving, allocate a heuristic reserve to missing components.
        val unknownShares = items.indices.filter { known[it] == null }.sumOf { share(items[it]) }
        val reserve = when {
            knownSum == 0.0 -> valid
            knownSum < valid * 0.90 -> valid - knownSum
            else -> valid * (unknownShares / (unknownShares + items.indices.filter { known[it] != null }.sumOf { share(items[it]) })).coerceIn(0.10, 0.65)
        }
        items.indices.map { i ->
            if (known[i] == null) reserve * share(items[i]) / unknownShares
            else if (knownSum > 0) known[i]!! * (valid - reserve) / knownSum else null
        }
    }
    return SmartPlan(valid, estimated == null && !allKnown && valid != null,
        items.mapIndexed { i, item -> SmartRow(item, weights[i], smartMatch(item, catalog)) },
        missing > 0 || (valid != null && kotlin.math.abs(knownSum - valid) > 0.01))
}

internal fun budgetCalories(base: Double?, reserve: Boolean): Double? =
    base?.let { if (reserve) it * 1.10 else it }
