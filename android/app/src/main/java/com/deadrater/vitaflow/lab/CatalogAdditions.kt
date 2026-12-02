package com.deadrater.vitaflow.lab

import android.content.Context
import java.util.Locale

internal fun foodNorm(s:String):String = s.lowercase(Locale.ROOT).replace('ё','е').replace(Regex("[^\\p{L}\\p{N}]+")," ").trim()

internal fun enrichCatalog(base:List<FoodEntry>, products:List<String>, recipes:List<String>):List<FoodEntry>{
    val byId=base.associateBy{it.id}
    val additions=products.filter{it.isNotBlank()}.associate{line->
        val p=line.split('|')
        require(p.size==4)
        val old=byId.getValue(p[0])
        val mass=p[3].toDouble()
        require(mass in 1.0..5000.0)
        old.id to old.copy(russian=p[1],aliases=p[2].split(';'),typicalGrams=mass)
    }
    val derived=recipes.filter{it.isNotBlank()}.map{line->
        val p=line.split('|')
        require(p.size==6 && p[0].matches(Regex("R[0-9]{4}")))
        val portion=p[3].toDouble()
        require(portion in 1.0..5000.0)
        val parts=p[5].split(',').map{part->
            val v=part.split(':')
            require(v.size==2)
            val weight=v[1].toDouble()
            require(weight.isFinite()&&weight>0)
            byId.getValue(v[0]) to weight
        }
        require(kotlin.math.abs(parts.sumOf{it.second}-100.0)<0.001)
        // Each component is already in its prepared edible state or is a
        // documented proxy. Unknown micronutrients remain unknown.
        val values=Nutrient.entries.map{n->
            val amounts=parts.map{(food,g)->food.values.getOrNull(n.ordinal)?.times(g/100.0)}
            if(amounts.any{it==null})null else amounts.filterNotNull().sum()
        }
        FoodEntry(p[0],p[2],p[1],values,p[4].split(';'),portion)
    }
    require(derived.map{it.id}.distinct().size==derived.size)
    return base.map{additions[it.id]?:it}+derived
}

internal fun loadCatalogAdditions(context:Context,base:List<FoodEntry>):List<FoodEntry> {
    fun read(name:String)=context.assets.open("nutrition/"+name).bufferedReader(Charsets.UTF_8).use{it.readLines()}
    return enrichCatalog(base,read("local-foods.txt"),read("local-recipes.txt"))
}

internal fun exactLocalFood(foods:List<FoodEntry>,name:String):FoodEntry? {
    val n=foodNorm(name)
    if(n.isBlank())return null
    return foods.singleOrNull { f ->
        f.typicalGrams!=null && (foodNorm(f.russian)==n||foodNorm(f.english)==n||f.aliases.any{foodNorm(it)==n})
    }
}
