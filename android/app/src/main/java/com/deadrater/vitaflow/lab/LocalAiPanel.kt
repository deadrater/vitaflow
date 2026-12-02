package com.deadrater.vitaflow.lab

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import java.util.Locale

@Composable
internal fun LocalAiPanel(showFood: Boolean) {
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
    var photos by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var description by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<LocalMealModel.Analysis?>(null) }
    val supported = LocalMealModel.supported()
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
            result = null
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(Modifier.fillMaxWidth()) {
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
            Text(stringResource(R.string.ai_food_note), style = MaterialTheme.typography.bodyMedium)
            Button(enabled = !busy, onClick = {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) { Text(stringResource(R.string.ai_select_photos, photos.size)) }
            if (photos.isNotEmpty()) TextButton(enabled = !busy, onClick = { photos = emptyList(); result = null }) { Text(stringResource(R.string.ai_clear_photos)) }
            OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(1500); result = null },
                label = { Text(stringResource(R.string.ai_meal_description)) },
                enabled = !busy && !downloading,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !gpu, enabled = !busy, onClick = { gpu = false }, label = { Text("CPU") })
                FilterChip(selected = gpu, enabled = !busy, onClick = { gpu = true }, label = { Text("GPU") })
            }
            Button(enabled = ready && supported && !busy && !downloading && (photos.isNotEmpty() || description.isNotBlank()), onClick = {
                busy = true
                error = null
                result = null
                scope.launch {
                    try {
                        result = LocalMealModel.analyze(context, photos, description, gpu, Locale.getDefault().language == "ru")
                    } catch (e: CancellationException) { throw e }
                    catch (e: Exception) { error = e.message ?: e.javaClass.simpleName }
                    catch (e: LinkageError) { error = e.toString() }
                    finally { busy = false }
                }
            }) { Text(stringResource(if (busy && !downloading) R.string.ai_analyzing else R.string.ai_analyze)) }
            if (busy && !downloading) LinearProgressIndicator(Modifier.fillMaxWidth())
            result?.let { analysis ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.ai_elapsed, analysis.elapsedMs / 1000.0))
                        val meal = analysis.estimated
                        if (meal == null) {
                            Text(stringResource(R.string.ai_invalid_result), color = MaterialTheme.colorScheme.error)
                        } else {
                            Text(meal.name, style = MaterialTheme.typography.titleLarge)
                            meal.items.forEach { item ->
                                Text(item.name, style = MaterialTheme.typography.titleMedium)
                                Text(item.method + " · " + (item.grams?.let { stringResource(R.string.ai_grams, it) } ?: stringResource(R.string.ai_unknown_mass)))
                            }
                            if (meal.uncertainties.isNotEmpty()) Text(meal.uncertainties.joinToString("\n"), style = MaterialTheme.typography.bodySmall)
                        }
                        var raw by remember(analysis) { mutableStateOf(false) }
                        TextButton(onClick = { raw = !raw }) { Text(stringResource(R.string.ai_raw)) }
                        if (raw || meal == null) Text(analysis.raw, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        transfer?.takeIf { it.phase == DownloadPhase.FAILED }?.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}
