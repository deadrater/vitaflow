package com.deadrater.vitaflow.lab

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.*
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.reflect.KClass

private data class Metric(val label: Int, val type: KClass<out Record>)
private val metrics = listOf(
    Metric(R.string.metric_steps, StepsRecord::class),
    Metric(R.string.metric_active, ActiveCaloriesBurnedRecord::class),
    Metric(R.string.metric_total, TotalCaloriesBurnedRecord::class),
    Metric(R.string.metric_sleep, SleepSessionRecord::class),
    Metric(R.string.metric_heart, HeartRateRecord::class),
    Metric(R.string.metric_hrv, HeartRateVariabilityRmssdRecord::class),
    Metric(R.string.metric_oxygen, OxygenSaturationRecord::class),
    Metric(R.string.metric_weight, WeightRecord::class),
    Metric(R.string.metric_exercise, ExerciseSessionRecord::class),
    Metric(R.string.metric_distance, DistanceRecord::class),
    Metric(R.string.metric_pressure, BloodPressureRecord::class),
    Metric(R.string.metric_water, HydrationRecord::class)
)
private data class MetricResult(val count: Int, val sources: List<String>, val examples: List<String>, val error: String? = null, val limited: Boolean = false)

private suspend fun <T : Record> readMetric(
    client: HealthConnectClient, type: KClass<T>, range: TimeRangeFilter
): MetricResult {
    var page: String? = null
    var count = 0
    var pages = 0
    val sources = linkedSetOf<String>()
    val examples = mutableListOf<String>()
    do {
        val response = client.readRecords(ReadRecordsRequest(recordType = type, timeRangeFilter = range, ascendingOrder = false, pageSize = 100, pageToken = page))
        count += response.records.size
        for (record in response.records) {
            val source = record.metadata.dataOrigin.packageName
            sources.add(source)
            if (examples.size < 3) examples.add(source + "\n" + describeRecord(record))
        }
        page = response.pageToken
        pages++
    } while (page != null && pages < 20)
    return MetricResult(count, sources.sorted(), examples, limited = page != null)
}

private fun describeRecord(record: Record): String = when (record) {
    is StepsRecord -> "${record.startTime} — ${record.endTime}: ${record.count} steps"
    is ActiveCaloriesBurnedRecord -> "${record.startTime}: ${record.energy.inKilocalories} kcal"
    is TotalCaloriesBurnedRecord -> "${record.startTime}: ${record.energy.inKilocalories} kcal"
    is SleepSessionRecord -> "${record.startTime} — ${record.endTime}; stages: ${record.stages.groupingBy { it.stage }.eachCount()}"
    is HeartRateRecord -> "${record.startTime}: ${record.samples.take(5).joinToString { it.beatsPerMinute.toString() }} bpm"
    is HeartRateVariabilityRmssdRecord -> "${record.time}: ${record.heartRateVariabilityMillis} ms"
    is OxygenSaturationRecord -> "${record.time}: ${record.percentage.value}%"
    is WeightRecord -> "${record.time}: ${record.weight.inKilograms} kg"
    is ExerciseSessionRecord -> "${record.startTime} — ${record.endTime}; type: ${record.exerciseType}"
    is DistanceRecord -> "${record.startTime}: ${record.distance.inMeters} m"
    is BloodPressureRecord -> "${record.time}: ${record.systolic.inMillimetersOfMercury}/${record.diastolic.inMillimetersOfMercury} mmHg"
    is HydrationRecord -> "${record.startTime}: ${record.volume.inLiters} L"
    else -> record.javaClass.simpleName
}

@Composable
internal fun HealthInspector() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val available = HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
    val client = remember(available) { if (available) HealthConnectClient.getOrCreate(context) else null }
    var days by remember { mutableIntStateOf(7) }
    var permissions by remember { mutableStateOf<Set<String>>(emptySet()) }
    var results by remember { mutableStateOf<Map<Int, MetricResult>>(emptyMap()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val requested = remember { metrics.map { HealthPermission.getReadPermission(it.type) }.toSet() }

    fun refresh() {
        val service = client ?: return
        if (busy) return
        busy = true
        error = null
        results = emptyMap()
        scope.launch {
            try {
                permissions = service.permissionController.getGrantedPermissions()
                val now = Instant.now()
                val range = TimeRangeFilter.between(now.minus(days.toLong(), ChronoUnit.DAYS), now)
                for (metric in metrics) {
                    if (HealthPermission.getReadPermission(metric.type) !in permissions) continue
                    val result = try {
                        readMetric(service, metric.type, range)
                    } catch (e: CancellationException) { throw e }
                    catch (e: Exception) { MetricResult(0, emptyList(), emptyList(), error = e.javaClass.simpleName) }
                    results = results + (metric.label to result)
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.javaClass.simpleName }
            finally { busy = false }
        }
    }
    val launcher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        permissions = granted
        refresh()
    }
    LaunchedEffect(client) { if (client != null) refresh() }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.health_rationale), style = MaterialTheme.typography.bodySmall)
        if (!available) {
            Text(stringResource(R.string.health_unavailable))
            TextButton(onClick = {
                runCatching { context.startActivity(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)) }
            }) { Text(stringResource(R.string.health_settings)) }
            return@Column
        }
        Text(stringResource(R.string.health_granted, permissions.intersect(requested).size, requested.size))
        Button(enabled = !busy, onClick = {
            try { launcher.launch(requested) } catch (e: Exception) { error = e.javaClass.simpleName }
        }) { Text(stringResource(R.string.health_permissions)) }
        TextButton(onClick = {
            runCatching { context.startActivity(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)) }
        }) { Text(stringResource(R.string.health_settings)) }
        for (period in listOf(1, 7, 30)) {
            FilterChip(selected = days == period, enabled = !busy, onClick = {
                days = period
                refresh()
            }, label = { Text(stringResource(R.string.health_days, period)) })
        }
        Button(onClick = { refresh() }, enabled = !busy) {
            Text(stringResource(if (busy) R.string.health_loading else R.string.refresh))
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Text(stringResource(R.string.health_raw_note), style = MaterialTheme.typography.bodySmall)
        for (metric in metrics) {
            val result = results[metric.label]
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(metric.label), style = MaterialTheme.typography.titleMedium)
                    if (HealthPermission.getReadPermission(metric.type) !in permissions) {
                        Text(stringResource(R.string.health_not_granted))
                    } else if (result == null) {
                        Text(stringResource(R.string.health_loading))
                    } else if (result.error != null) {
                        Text(result.error, color = MaterialTheme.colorScheme.error)
                    } else {
                        Text(stringResource(R.string.health_records, result.count, result.sources.size))
                        if (result.limited) Text(stringResource(R.string.health_limit))
                        if (result.sources.isNotEmpty()) Text(result.sources.joinToString("\n"), style = MaterialTheme.typography.labelSmall)
                        result.examples.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
    }
}
