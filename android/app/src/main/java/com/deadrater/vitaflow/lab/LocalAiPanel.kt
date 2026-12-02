package com.deadrater.vitaflow.lab

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import android.graphics.ImageDecoder
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable

@Composable
internal fun LocalAiPanel(showFood: Boolean, studioMode: Boolean = false, onSaved: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var ready by remember { mutableStateOf(LocalMealModel.ready(context)) }
    var busy by remember { mutableStateOf(false) }
    val states by LabDownloads.states.collectAsState()
    val transfer = states[DownloadKind.MODEL]
    val downloading = transfer?.running == true
    val progress = transfer?.bytes ?: 0L
    val requestPermission = rememberDownloadPermission()
    LaunchedEffect(transfer?.phase) { ready = LocalMealModel.ready(context) }
    var error by remember { mutableStateOf<String?>(null) }
    var gpu by remember { mutableStateOf(false) }
    val defaultRussian = stringResource(R.string.ai_output_locale) == "ru"
    var russian by rememberSaveable(defaultRussian) { mutableStateOf(defaultRussian) }
    var photos by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var description by remember { mutableStateOf("") }
    var showDescription by remember { mutableStateOf(false) }
    var browseCatalog by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<LocalMealModel.Analysis?>(null) }
    var clarification by remember { mutableStateOf("") }
    var answers by remember { mutableStateOf<List<MealClarification>>(emptyList()) }
    var signatures by remember(photos) { mutableStateOf<List<VisualSignature>>(emptyList()) }
    var memory by remember(photos) { mutableStateOf<List<MemoryMatch>>(emptyList()) }
    var reused by remember(photos) { mutableStateOf<DiaryMeal?>(null) }
    var memoryChecking by remember(photos) { mutableStateOf(false) }
    var advanced by remember { mutableStateOf(false) }
    LaunchedEffect(photos) {
        if (photos.isNotEmpty()) {
            memoryChecking = true
            try {
                signatures = mealSignatures(context, photos)
                memory = memoryMatches(signatures, MealDiary.recent(context))
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { memory = emptyList() }
            finally { memoryChecking = false }
        }
    }
    val supported = LocalMealModel.supported()
    fun analyze(input: String, confirmed: List<MealClarification> = answers) {
        if (busy || downloading || !ready || !supported) return
        busy = true
        error = null
        scope.launch {
            try {
                result = LocalMealModel.analyze(context, photos, input, gpu, russian, confirmed)
                clarification = ""
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: e.javaClass.simpleName }
            catch (e: LinkageError) { error = e.toString() }
            finally { busy = false }
        }
    }
    fun install(uri: Uri?) {
        if (busy || downloading) return
        error = null
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        LabDownloads.startModel(context, uri)
        requestPermission()
    }
    val modelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { install(it) } }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) { selected ->
        if (selected.isNotEmpty()) {
            photos = selected.take(5)
            answers = emptyList()
            clarification = ""
            result = null
        }
    }
    var cameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    val camera=rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()){ok->
        val uri=cameraUri?.let(Uri::parse)
        if(ok&&uri!=null){photos=(photos+uri).take(5);answers=emptyList();clarification="";result=null}
        cameraUri=null
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (!showFood || !ready || advanced) Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(LocalMealModel.NAME, style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.ai_model_size))
                Text(stringResource(if (ready) R.string.ai_ready else R.string.ai_missing))
                if (!supported) Text(stringResource(R.string.ai_unsupported), color = MaterialTheme.colorScheme.error)
                Text(stringResource(R.string.ai_model_privacy), style = MaterialTheme.typography.bodySmall)
                if (downloading) {
                    LinearProgressIndicator(progress = { (progress.toDouble() / LocalMealModel.SIZE).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    Text(stringResource(R.string.ai_progress, progress / (1024 * 1024), LocalMealModel.SIZE / (1024 * 1024)))
                    TextButton(onClick = { LabDownloads.cancel(context, DownloadKind.MODEL) }) { Text(stringResource(R.string.ai_cancel)) }
                } else if (!ready) {
                    Button(enabled = supported && !busy, onClick = { install(null) }) { Text(stringResource(R.string.ai_download)) }
                    TextButton(enabled = supported && !busy, onClick = { modelPicker.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.ai_import)) }
                } else {
                    TextButton(enabled = !busy && !downloading, onClick = {
                        busy = true
                        scope.launch {
                            try { LocalMealModel.remove(context); ready = false; result = null }
                            catch (e: CancellationException) { throw e }
                            catch (e: Exception) { error = e.message }
                            finally { busy = false }
                        }
                    }) { Text(stringResource(R.string.ai_remove)) }
                }
                TextButton(onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm"))) }
                }) { Text(stringResource(R.string.ai_model_source)) }
            }
        }
        if (showFood) {
            if(!studioMode) ChoiceTiles(listOf(VisualChoice("photo",stringResource(R.string.choice_photo_mode),"📷"),VisualChoice("catalog",stringResource(R.string.choice_catalog_mode),"🍽️")),selected=setOf(if(browseCatalog)"catalog" else "photo"),enabled=!busy){browseCatalog=it=="catalog"}
            if(!studioMode&&browseCatalog){NutritionEditor();return@Column}
            TextButton(onClick = { advanced = !advanced }) { Text(stringResource(if (advanced) R.string.diary_hide else R.string.food_advanced)) }
            if (advanced) Text(stringResource(R.string.ai_food_note), style = MaterialTheme.typography.bodyMedium)
            if(result==null) Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(28.dp),colors=androidx.compose.material3.CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer)){
                Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp),horizontalAlignment=Alignment.CenterHorizontally){
                    FlowIcon("camera",Modifier.size(54.dp),MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.flow_food_hero),style=MaterialTheme.typography.headlineSmall)
                    Text(stringResource(R.string.flow_food_hint),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    if(photos.isNotEmpty()){
                        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                            photos.forEach { uri ->
                                var thumb by remember(uri){mutableStateOf<android.graphics.Bitmap?>(null)}
                                LaunchedEffect(uri){
                                    thumb=withContext(Dispatchers.IO){
                                        runCatching{ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver,uri)){d,info,_->val f=minOf(1.0,160.0/maxOf(info.size.width,info.size.height));d.setTargetSize((info.size.width*f).toInt().coerceAtLeast(1),(info.size.height*f).toInt().coerceAtLeast(1));d.allocator=ImageDecoder.ALLOCATOR_SOFTWARE}}.getOrNull()
                                    }
                                }
                                thumb?.let{Image(it.asImageBitmap(),null,Modifier.weight(1f).height(72.dp).clip(RoundedCornerShape(10.dp)),contentScale=ContentScale.Crop)}
                            }
                        }
                    }
                    Button(enabled=!busy&&photos.size<5,onClick={
                        try{
                            val dir=File(context.cacheDir,"meal-camera").apply{mkdirs()}
                            val file=File.createTempFile("meal-",".jpg",dir)
                            val uri=FileProvider.getUriForFile(context,context.packageName+".updates",file)
                            cameraUri=uri.toString();camera.launch(uri)
                        }catch(e:Exception){error=e.javaClass.simpleName}
                    },modifier=Modifier.fillMaxWidth().height(52.dp)){
                        FlowIcon("camera",tint=MaterialTheme.colorScheme.onPrimary);Text("  "+stringResource(R.string.flow_take_photo))
                    }
                    androidx.compose.material3.OutlinedButton(enabled=!busy,onClick={
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },modifier=Modifier.fillMaxWidth()){
                        FlowIcon("gallery",tint=MaterialTheme.colorScheme.primary);Text("  "+stringResource(R.string.ai_select_photos,photos.size))
                    }
                    if(photos.isNotEmpty())TextButton(enabled=!busy,onClick={photos=emptyList();answers=emptyList();clarification="";result=null}){Text(stringResource(R.string.ai_clear_photos))}
                }
            }
            if (memoryChecking) Text(stringResource(R.string.memory_searching))
            if (memory.isNotEmpty() && result == null && reused == null && !busy) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.memory_found), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.memory_caution), style = MaterialTheme.typography.bodySmall)
                        memory.forEach { match ->
                            Button(onClick = { reused = match.meal }, modifier = Modifier.fillMaxWidth()) { Text(match.meal.name) }
                        }
                    }
                }
            }
            reused?.let { saved -> key(saved.id) { MemoryRecipePanel(saved, signatures, onDiscard = { reused = null; memory = emptyList() }) } }
            if (reused == null) {
            if(result==null) TextButton(enabled=!busy,onClick={showDescription=!showDescription}){Text(stringResource(R.string.choice_add_description))}
            if(result==null&&(showDescription || description.isNotBlank())) OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(1500); answers = emptyList(); clarification = ""; result = null },
                label = { Text(stringResource(R.string.ai_meal_description)) },
                enabled = !busy && !downloading,
                modifier = Modifier.fillMaxWidth()
            )
            if (answers.isNotEmpty()) {
                Text(stringResource(R.string.nutr_confirmed_answers), style = MaterialTheme.typography.titleSmall)
                answers.forEach { entry ->
                    Text(entry.question, style = MaterialTheme.typography.bodySmall)
                    Text(entry.answer, style = MaterialTheme.typography.bodyMedium)
                }
                TextButton(enabled = !busy, onClick = {
                    answers = emptyList()
                    clarification = ""
                    result = null
                }) { Text(stringResource(R.string.nutr_clear_answers)) }
            }
            if (advanced) {
            Text(stringResource(R.string.ai_output_language), style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = russian, enabled = !busy, onClick = { russian = true; result = null }, label = { Text("Русский") })
                FilterChip(selected = !russian, enabled = !busy, onClick = { russian = false; result = null }, label = { Text("English") })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !gpu, enabled = !busy, onClick = { gpu = false }, label = { Text("CPU") })
                FilterChip(selected = gpu, enabled = !busy, onClick = { gpu = true }, label = { Text("GPU") })
            }
            }
            if(result==null) Button(modifier=Modifier.fillMaxWidth().height(54.dp), enabled = ready && supported && !busy && !downloading && !memoryChecking && (photos.isNotEmpty() || description.isNotBlank()), onClick = {
                clarification = ""
                result = null
                analyze(description)
            }) { Text(stringResource(if (busy && !downloading) R.string.ai_analyzing else R.string.ai_analyze)) }
            if (busy && !downloading) LinearProgressIndicator(Modifier.fillMaxWidth())
            result?.let { analysis ->
                if(studioMode) TextButton(enabled=!busy,onClick={result=null;photos=emptyList();answers=emptyList();description="";clarification=""}){Text(stringResource(R.string.studio_new_photo))}
                Card(Modifier.fillMaxWidth().animateContentSize(),colors=androidx.compose.material3.CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if(advanced) Text(stringResource(R.string.ai_elapsed, analysis.elapsedMs / 1000.0))
                        val meal = analysis.estimated
                        if (meal == null) {
                            Text(stringResource(R.string.ai_invalid_result), color = MaterialTheme.colorScheme.error)
                        } else {
                            Text(meal.name, style = MaterialTheme.typography.titleLarge)
                            val portion = meal.portion
                            Text(stringResource(R.string.ai_portion) + ": " + if (portion != null) stringResource(R.string.ai_mass_range, portion.min, portion.max) else stringResource(R.string.ai_unknown_mass))
                            var expanded by remember(analysis) { mutableStateOf(false) }
                            TextButton(onClick = { expanded = !expanded }) { Text(stringResource(if (expanded) R.string.diary_hide else R.string.diary_technical)) }
                            if (expanded) {
                            meal.items.forEach { item ->
                                Text(item.name, style = MaterialTheme.typography.titleMedium)
                                val range = item.range
                                val mass = when {
                                    range != null -> stringResource(R.string.ai_mass_range, range.min, range.max)
                                    item.grams != null -> stringResource(R.string.ai_grams, item.grams)
                                    else -> stringResource(R.string.ai_unknown_mass)
                                }
                                Text(item.method + " · " + mass)
                                item.evidence?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                            }
                            if (meal.alternatives.isNotEmpty()) {
                                Text(stringResource(R.string.ai_alternatives), style = MaterialTheme.typography.titleSmall)
                                Text(meal.alternatives.joinToString("\n"), style = MaterialTheme.typography.bodySmall)
                            }
                            if (meal.uncertainties.isNotEmpty()) {
                                Text(stringResource(R.string.ai_uncertainties), style = MaterialTheme.typography.titleSmall)
                                Text(meal.uncertainties.joinToString("\n"), style = MaterialTheme.typography.bodySmall)
                            }
                            }
                            meal.question?.let { question ->
                                Text(stringResource(R.string.ai_question), style = MaterialTheme.typography.titleSmall)
                                Text(question)
                                val choices=remember(question){questionChoices(question)}
                                var picked by remember(analysis,question){mutableStateOf<Set<String>>(emptySet())}
                                var custom by remember(analysis,question){mutableStateOf(false)}
                                fun submit(answer:String){
                                    val updated=(answers+MealClarification(question,answer)).takeLast(5)
                                    answers=updated
                                    analyze(description,updated)
                                }
                                if(choices.options.isNotEmpty()){
                                    ChoiceTiles(choices.options.mapIndexed{i,o->VisualChoice(i.toString(),if(russian)o.ru else o.en,o.icon)},picked,enabled=!busy){
                                        picked=if(choices.multiple){if(it in picked)picked-it else picked+it}else setOf(it)
                                        clarification=""
                                    }
                                    Button(enabled=!busy&&picked.isNotEmpty(),onClick={
                                        submit(choices.options.filterIndexed{i,_->i.toString() in picked}.joinToString(", "){if(russian)it.ru else it.en})
                                    },modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.choice_confirm))}
                                }
                                TextButton(enabled=!busy,onClick={custom=!custom}){Text(stringResource(R.string.choice_other_answer))}
                                if(custom){
                                    OutlinedTextField(clarification,{clarification=it.take(600)},enabled=!busy,label={Text(stringResource(R.string.nutr_answer))},modifier=Modifier.fillMaxWidth())
                                    Button(enabled=!busy&&clarification.isNotBlank(),onClick={submit(clarification.trim())}){Text(stringResource(R.string.nutr_reanalyze))}
                                }
                                TextButton(enabled=!busy,onClick={submit(if(russian)"Не знаю; оставь неизвестным, не считай это подтверждением состава." else "Unknown; leave unknown, not confirmation of ingredients.")}){Text(stringResource(R.string.choice_unknown))}

                            }
                        }
                        var raw by remember(analysis) { mutableStateOf(false) }
                        if(advanced || meal==null) TextButton(onClick = { raw = !raw }) { Text(stringResource(R.string.ai_raw)) }
                        if (raw || meal == null) Text(analysis.raw, style = MaterialTheme.typography.bodySmall)
                    }
                }
                // A formatting error must not block manual food entry.
                val estimated = analysis.estimated
                if (estimated != null && estimated.items.isNotEmpty()) key(analysis) { SmartNutritionPanel(estimated, enabled = !busy, signatures = signatures, onSaved=onSaved) }
                else NutritionEditor(estimated, enabled = !busy)
            }
            }
        }
        transfer?.takeIf { it.phase == DownloadPhase.FAILED }?.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}
