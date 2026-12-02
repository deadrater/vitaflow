package com.deadrater.vitaflow.lab

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Version 1: center-cropped luminance difference hash plus RGB means.
// This is near-duplicate retrieval, not a semantic food embedding.
internal data class VisualSignature(val bits: String, val red: Int, val green: Int, val blue: Int)
internal data class MemoryMatch(val meal: DiaryMeal, val distance: Int)

internal fun signatureFromPixels(pixels: IntArray): VisualSignature {
    require(pixels.size == 72)
    fun r(p: Int) = (p ushr 16) and 255
    fun g(p: Int) = (p ushr 8) and 255
    fun b(p: Int) = p and 255
    fun l(p: Int) = 299*r(p)+587*g(p)+114*b(p)
    val bits = buildString {
        for(y in 0 until 8) for(x in 0 until 8) append(if(l(pixels[y*9+x]) > l(pixels[y*9+x+1])) '1' else '0')
    }
    return VisualSignature(bits,pixels.sumOf(::r)/72,pixels.sumOf(::g)/72,pixels.sumOf(::b)/72)
}
internal fun signatureDistance(a: VisualSignature,b: VisualSignature): Int? {
    if(a.bits.length!=64 || b.bits.length!=64) return null
    if(a.bits.any{it!='0'&&it!='1'} || b.bits.any{it!='0'&&it!='1'}) return null
    // Reject low-detail images and substantial color differences.
    if(a.bits.count{it=='1'} !in 8..56 || b.bits.count{it=='1'} !in 8..56) return null
    if(listOf(kotlin.math.abs(a.red-b.red),kotlin.math.abs(a.green-b.green),kotlin.math.abs(a.blue-b.blue)).any{it>35}) return null
    return a.bits.indices.count{a.bits[it]!=b.bits[it]}
}
internal fun memoryMatches(signatures: List<VisualSignature>, meals: List<DiaryMeal>): List<MemoryMatch> =
    meals.filter { meal -> meal.energy.complete && meal.ingredients.isNotEmpty() &&
        meal.ingredients.all { it.foodId != null && it.grams != null && it.grams.isFinite() && it.grams > 0 } &&
        meal.portion?.let { it.isFinite() && it > 0 && it <= 5000 } == true }
        .mapNotNull { meal ->
            val d = signatures.flatMap { a -> meal.signatures.orEmpty().mapNotNull { b -> signatureDistance(a,b) } }.minOrNull()
            if(d != null && d <= 6) MemoryMatch(meal,d) else null
        }.sortedWith(compareBy<MemoryMatch>{it.distance}.thenByDescending{it.meal.epochMillis})
        .distinctBy { it.meal.name.lowercase() + ":" + it.meal.ingredients.joinToString(","){i->i.foodId.orEmpty()} }.take(3)

internal suspend fun mealSignatures(context: Context, photos: List<Uri>): List<VisualSignature> = withContext(Dispatchers.IO) {
    photos.take(5).mapNotNull { uri ->
        try {
            val bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver,uri)){ decoder, info, _ ->
                val factor=minOf(1.0,256.0/maxOf(info.size.width,info.size.height))
                decoder.setTargetSize((info.size.width*factor).toInt().coerceAtLeast(1),(info.size.height*factor).toInt().coerceAtLeast(1))
                decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
            }
            try {
                val w=(bitmap.width*0.8).toInt().coerceAtLeast(1)
                val h=(bitmap.height*0.8).toInt().coerceAtLeast(1)
                val cropped=Bitmap.createBitmap(bitmap,(bitmap.width-w)/2,(bitmap.height-h)/2,w,h)
                try {
                    val small=Bitmap.createScaledBitmap(cropped,9,8,true)
                    try {
                        val pixels=IntArray(72)
                        small.getPixels(pixels,0,9,0,0,9,8)
                        signatureFromPixels(pixels)
                    } finally { if(small!==cropped && small!==bitmap) small.recycle() }
                } finally { if(cropped!==bitmap) cropped.recycle() }
            } finally { bitmap.recycle() }
        } catch(e: CancellationException){throw e}
        catch(_: Exception){null}
    }
}
internal fun memoryFoods(meal: DiaryMeal, portion: Double, catalog: List<FoodEntry>): List<WeighedFood>? {
    if(!portion.isFinite() || portion<=0 || portion>5000 || meal.ingredients.isEmpty()) return null
    val byId=catalog.associateBy{it.id}
    val weights=meal.ingredients.map{it.grams?.takeIf{g->g.isFinite()&&g>0} ?: return null}
    val sum=weights.sum()
    if(sum<=0 || !sum.isFinite()) return null
    return meal.ingredients.mapIndexed { i, ing ->
        WeighedFood(byId[ing.foodId] ?: return null,portion*weights[i]/sum)
    }
}
