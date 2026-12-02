package com.deadrater.vitaflow.lab

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal enum class DownloadKind { MODEL, APK }
internal enum class DownloadPhase { RUNNING, COMPLETE, FAILED, CANCELLED }
internal data class DownloadState(
    val kind: DownloadKind,
    val phase: DownloadPhase,
    val bytes: Long = 0,
    val total: Long = 0,
    val version: Int = 0,
    val error: String? = null
) {
    val running get() = phase == DownloadPhase.RUNNING
    val fraction get() = if (total > 0) (bytes.toDouble() / total).toFloat().coerceIn(0f, 1f) else 0f
}

internal object LabDownloads {
    private val mutable = MutableStateFlow<Map<DownloadKind, DownloadState>>(emptyMap())
    val states = mutable.asStateFlow()
    fun publish(state: DownloadState) { mutable.update { it + (state.kind to state) } }
    fun clear(kind: DownloadKind) { mutable.update { it - kind } }
    fun startModel(context: Context, uri: Uri?) = start(context, DownloadKind.MODEL, Intent(context, LabDownloadService::class.java).apply {
        action = "model"
        if (uri != null) {
            data = uri
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    })
    fun startApk(context: Context, update: LabUpdate) = start(context, DownloadKind.APK, Intent(context, LabDownloadService::class.java).apply {
        action = "apk"
        putExtra("code", update.code)
        putExtra("name", update.name)
        putExtra("url", update.url)
        putExtra("hash", update.sha256)
    }, update.code)
    private fun start(context: Context, kind: DownloadKind, intent: Intent, version: Int = 0) {
        if (states.value[kind]?.running == true) return
        publish(DownloadState(kind, DownloadPhase.RUNNING, total = if (kind == DownloadKind.MODEL) LocalMealModel.SIZE else 0, version = version))
        try { ContextCompat.startForegroundService(context, intent) }
        catch (e: Exception) { publish(DownloadState(kind, DownloadPhase.FAILED, version = version, error = e.message ?: e.javaClass.simpleName)) }
    }
    fun cancel(context: Context, kind: DownloadKind) {
        if (states.value[kind]?.running == true) {
            context.startService(Intent(context, LabDownloadService::class.java).setAction("cancel").putExtra("kind", kind.name))
        }
    }
}

class LabDownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val jobs = mutableMapOf<DownloadKind, Job>()
    private val manager get() = getSystemService(NotificationManager::class.java)
    private val channel = "vitaflow_downloads"
    private val resultChannel = "vitaflow_download_results"
    private val foregroundId = 7701
    private var lastNotification = 0L
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onCreate() {
        super.onCreate()
        manager.createNotificationChannel(NotificationChannel(channel, getString(R.string.download_channel), NotificationManager.IMPORTANCE_LOW))
        manager.createNotificationChannel(NotificationChannel(resultChannel, getString(R.string.download_results_channel), NotificationManager.IMPORTANCE_DEFAULT))
    }
    private fun label(kind: DownloadKind) = getString(if (kind == DownloadKind.MODEL) R.string.download_model else R.string.download_apk)
    private fun openApp(): PendingIntent = PendingIntent.getActivity(this, 7700,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun notification(): Notification {
        val active = LabDownloads.states.value.values.filter { it.running }
        val text = active.joinToString(" · ") { state ->
            label(state.kind) + if (state.total > 0) " ${(state.fraction * 100).toInt()}%" else "…"
        }.ifBlank { getString(R.string.download_preparing) }
        val builder = NotificationCompat.Builder(this, channel)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(getString(R.string.download_channel))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        val total = active.sumOf { it.total }
        val bytes = active.sumOf { it.bytes }
        if (active.isEmpty() || active.any { it.total <= 0 }) builder.setProgress(100, 0, true)
        else builder.setProgress(100, (100.0 * bytes / total).toInt().coerceIn(0, 100), false)
        active.forEach {
            val cancel = PendingIntent.getService(this, 7710 + it.kind.ordinal,
                Intent(this, LabDownloadService::class.java).setAction("cancel").putExtra("kind", it.kind.name),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            builder.addAction(0, getString(R.string.download_cancel_kind, label(it.kind)), cancel)
        }
        return builder.build()
    }
    private fun notifyProgress(force: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        if (force || now - lastNotification >= 500) {
            lastNotification = now
            manager.notify(foregroundId, notification())
        }
    }
    private fun notifyResult(state: DownloadState) {
        if (state.phase == DownloadPhase.CANCELLED) return
        val success = state.phase == DownloadPhase.COMPLETE
        val message = if (success && state.kind == DownloadKind.APK) getString(R.string.download_install_ready)
            else if (success) getString(R.string.download_complete) else state.error ?: getString(R.string.download_failed)
        manager.notify(7720 + state.kind.ordinal, NotificationCompat.Builder(this, resultChannel)
            .setSmallIcon(if (success) android.R.drawable.stat_sys_download_done else android.R.drawable.stat_notify_error)
            .setContentTitle(label(state.kind))
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(openApp())
            .setAutoCancel(true)
            .build())
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "cancel" -> {
                val kind = runCatching { DownloadKind.valueOf(intent.getStringExtra("kind").orEmpty()) }.getOrNull()
                jobs[kind]?.cancel()
                if (jobs.isEmpty()) stopSelf()
                return START_NOT_STICKY
            }
            "model", "apk" -> Unit
            else -> { if (jobs.isEmpty()) stopSelf(); return START_NOT_STICKY }
        }
        val kind = if (intent.action == "model") DownloadKind.MODEL else DownloadKind.APK
        if (jobs[kind]?.isActive == true) return START_NOT_STICKY
        val code = intent.getIntExtra("code", 0)
        LabDownloads.publish(DownloadState(kind, DownloadPhase.RUNNING, total = if (kind == DownloadKind.MODEL) LocalMealModel.SIZE else 0, version = code))
        ServiceCompat.startForeground(this, foregroundId, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        manager.cancel(7720 + kind.ordinal)
        val job = scope.launch(start = CoroutineStart.LAZY) {
            var terminal: DownloadState
            fun progress(bytes: Long, total: Long) {
                LabDownloads.publish(DownloadState(kind, DownloadPhase.RUNNING, bytes, total, code))
                // Transfer callbacks run on IO; notification updates are dispatched to the main thread.
                scope.launch { if (LabDownloads.states.value[kind]?.running == true) notifyProgress() }
            }
            try {
                if (kind == DownloadKind.MODEL) {
                    LocalMealModel.install(applicationContext, intent.data) { progress(it, LocalMealModel.SIZE) }
                } else {
                    val update = LabUpdate(code, intent.getStringExtra("name").orEmpty(), intent.getStringExtra("url").orEmpty(), intent.getStringExtra("hash").orEmpty())
                    downloadUpdate(applicationContext, update, ::progress)
                }
                val last = LabDownloads.states.value.getValue(kind)
                terminal = last.copy(phase = DownloadPhase.COMPLETE)
            } catch (e: CancellationException) {
                terminal = DownloadState(kind, DownloadPhase.CANCELLED, version = code)
            } catch (e: Exception) {
                terminal = DownloadState(kind, DownloadPhase.FAILED, version = code, error = e.message ?: e.javaClass.simpleName)
            }
            LabDownloads.publish(terminal)
            notifyResult(terminal)
            jobs.remove(kind)
            if (jobs.isEmpty()) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            } else notifyProgress(true)
        }
        jobs[kind] = job
        job.start()
        return START_NOT_STICKY
    }
    override fun onTimeout(startId: Int, fgsType: Int) {
        jobs.values.forEach { it.cancel() }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
    override fun onDestroy() {
        scope.cancel()
        LabDownloads.states.value.values.filter { it.running }.forEach {
            LabDownloads.publish(it.copy(phase = DownloadPhase.CANCELLED))
        }
        super.onDestroy()
    }
}

@Composable
internal fun rememberDownloadPermission(): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    return {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
internal fun GlobalDownloadBar() {
    val context = LocalContext.current
    val states by LabDownloads.states.collectAsState()
    val active = states.values.filter { it.running }
    if (active.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        active.forEach { state ->
            val label = stringResource(if (state.kind == DownloadKind.MODEL) R.string.download_model else R.string.download_apk)
            Text(label + if (state.total > 0) " · ${(state.fraction * 100).toInt()}%" else "…", style = MaterialTheme.typography.labelMedium)
            if (state.total > 0) {
                LinearProgressIndicator(progress = { state.fraction }, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.ai_progress, state.bytes / 1048576, state.total / 1048576), style = MaterialTheme.typography.labelSmall)
            } else LinearProgressIndicator(Modifier.fillMaxWidth())
            TextButton(onClick = { LabDownloads.cancel(context, state.kind) }) { Text(stringResource(R.string.ai_cancel)) }
        }
    }
}
