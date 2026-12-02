package com.deadrater.vitaflow.lab

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.*
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.Instant

@Composable
internal fun HealthOverview(){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val available=HealthConnectClient.getSdkStatus(context)==HealthConnectClient.SDK_AVAILABLE
    val client=remember(available){if(available)HealthConnectClient.getOrCreate(context) else null}
    val types=listOf(StepsRecord::class,DistanceRecord::class,ActiveCaloriesBurnedRecord::class,TotalCaloriesBurnedRecord::class,SleepSessionRecord::class,HeartRateRecord::class,HeartRateVariabilityRmssdRecord::class,OxygenSaturationRecord::class,WeightRecord::class,ExerciseSessionRecord::class,BloodPressureRecord::class,HydrationRecord::class)
    val permissions=remember{types.map{HealthPermission.getReadPermission(it)}.toSet()}
    var granted by remember{mutableStateOf<Set<String>>(emptySet())}
    var steps by remember{mutableStateOf<Long?>(null)}
    var distance by remember{mutableStateOf<Double?>(null)}
    var active by remember{mutableStateOf<Double?>(null)}
    var sleep by remember{mutableStateOf<Double?>(null)}
    var pulse by remember{mutableStateOf<Long?>(null)}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf<String?>(null)}
    fun refresh(){
        val service=client?:return
        if(busy)return
        busy=true;error=null
        scope.launch{
            try{
                granted=service.permissionController.getGrantedPermissions()
                val now=Instant.now()
                val start=LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant()
                val range=TimeRangeFilter.between(start,now)
                steps=if(HealthPermission.getReadPermission(StepsRecord::class) in granted)service.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL),range))[StepsRecord.COUNT_TOTAL] else null
                distance=if(HealthPermission.getReadPermission(DistanceRecord::class) in granted)service.aggregate(AggregateRequest(setOf(DistanceRecord.DISTANCE_TOTAL),range))[DistanceRecord.DISTANCE_TOTAL]?.inKilometers else null
                active=if(HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class) in granted)service.aggregate(AggregateRequest(setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),range))[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories else null
                sleep=if(HealthPermission.getReadPermission(SleepSessionRecord::class) in granted)service.aggregate(AggregateRequest(setOf(SleepSessionRecord.SLEEP_DURATION_TOTAL),range))[SleepSessionRecord.SLEEP_DURATION_TOTAL]?.toMinutes()?.div(60.0) else null
                pulse=if(HealthPermission.getReadPermission(HeartRateRecord::class) in granted)service.aggregate(AggregateRequest(setOf(HeartRateRecord.BPM_AVG),range))[HeartRateRecord.BPM_AVG] else null
            }catch(e:CancellationException){throw e}
            catch(e:Exception){error=e.javaClass.simpleName}
            finally{busy=false}
        }
    }
    val launcher=rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()){refresh()}
    LaunchedEffect(client){refresh()}
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text(stringResource(R.string.flow_activity),style=MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.flow_health_today),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        Card(Modifier.fillMaxWidth()){
            Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text(stringResource(R.string.metric_steps),style=MaterialTheme.typography.titleMedium)
                Text(steps?.toString()?:"—",style=MaterialTheme.typography.displayMedium,color=MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.flow_health_steps),style=MaterialTheme.typography.labelMedium)
            }
        }
        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
            HealthTile(stringResource(R.string.metric_distance),distance?.let{stringResource(R.string.flow_km,it)}?:"—",Modifier.weight(1f))
            HealthTile(stringResource(R.string.metric_active),active?.let{stringResource(R.string.smart_kcal,it)}?:"—",Modifier.weight(1f))
        }
        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
            HealthTile(stringResource(R.string.metric_sleep),sleep?.let{stringResource(R.string.flow_hours,it)}?:"—",Modifier.weight(1f))
            HealthTile(stringResource(R.string.metric_heart),pulse?.let{stringResource(R.string.flow_bpm,it)}?:"—",Modifier.weight(1f))
        }
        error?.let{Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)}
        if(!available)Text(stringResource(R.string.health_unavailable))
        else if(!granted.containsAll(permissions))Button(onClick={runCatching{launcher.launch(permissions)}},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.health_permissions))}
        TextButton(onClick={refresh()},enabled=!busy&&available){Text(stringResource(R.string.refresh))}
        TextButton(onClick={runCatching{context.startActivity(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS))}}){Text(stringResource(R.string.health_settings))}
    }
}

@Composable
private fun HealthTile(title:String,value:String,modifier:Modifier){
    Card(modifier){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(title,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value,style=MaterialTheme.typography.headlineSmall)
        }
    }
}
