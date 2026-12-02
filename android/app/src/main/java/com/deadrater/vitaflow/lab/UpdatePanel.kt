package com.deadrater.vitaflow.lab

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

private const val RELEASE_API = "https://api.github.com/repos/deadrater/vitaflow/releases/latest"
private const val DOWNLOAD_PREFIX = "https://github.com/deadrater/vitaflow/releases/download/"
private const val MAX_APK = 150L * 1024 * 1024
internal data class LabUpdate(val code: Int, val name: String, val url: String, val sha256: String)

internal fun parseAssetCode(name: String): Int? =
    Regex("^vitaflow-lab-([0-9]+)\\.apk$").matchEntire(name)?.groupValues?.get(1)?.toIntOrNull()

private fun connection(url: String): HttpURLConnection =
    (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000
        readTimeout = 30000
        setRequestProperty("User-Agent", "VITAFLOW-LAB")
    }

private suspend fun checkRelease(): LabUpdate? = withContext(Dispatchers.IO) {
    val connection = connection(RELEASE_API)
    try {
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        if (connection.responseCode == 404) return@withContext null
        check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
        val release = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        val assets = release.getJSONArray("assets")
        var candidate: LabUpdate? = null
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            val name = asset.getString("name")
            val code = parseAssetCode(name) ?: continue
            val url = asset.getString("browser_download_url")
            val digest = asset.optString("digest")
            if (code > BuildConfig.VERSION_CODE && url.startsWith(DOWNLOAD_PREFIX) &&
                digest.matches(Regex("sha256:[a-fA-F0-9]{64}")) &&
                (candidate == null || code > candidate.code)) {
                candidate = LabUpdate(code, release.optString("name", name), url, digest.substringAfter(':'))
            }
        }
        candidate
    } finally { connection.disconnect() }
}

@Suppress("DEPRECATION")
private fun verifyApk(context: Context, file: File, update: LabUpdate) {
    val pm = context.packageManager
    val archive = pm.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
        ?: error("Invalid APK")
    check(archive.packageName == context.packageName) { "Unexpected package" }
    check(archive.longVersionCode == update.code.toLong()) { "Unexpected version" }
    val installed = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
    fun signatures(info: android.content.pm.PackageInfo): Set<String> =
        info.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet().orEmpty()
    val trusted = signatures(installed)
    check(trusted.isNotEmpty() && trusted == signatures(archive)) { "APK signature differs; install signed baseline once" }
}

internal fun updateFile(context: Context, code: Int) = File(File(context.cacheDir, "updates"), "update-$code.apk")

internal suspend fun downloadUpdate(context: Context, update: LabUpdate, progress: (Long, Long) -> Unit): File = withContext(Dispatchers.IO) {
    val directory = File(context.cacheDir, "updates").apply { mkdirs() }
    val file = updateFile(context, update.code)
    require(update.code > BuildConfig.VERSION_CODE && update.url.startsWith(DOWNLOAD_PREFIX) && update.sha256.matches(Regex("[a-fA-F0-9]{64}")))
    val temp = File(directory, "update-${update.code}.tmp.apk")
    file.delete()
    temp.delete()
    val digest = MessageDigest.getInstance("SHA-256")
    val connection = connection(update.url)
    try {
        check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
        check(connection.contentLengthLong <= MAX_APK) { "APK too large" }
        val length = connection.contentLengthLong
        var total = 0L
        var reported = 0L
        progress(0, length)
        connection.inputStream.use { input ->
            temp.outputStream().use { output ->
                val buffer = ByteArray(65536)
                while (true) {
                    coroutineContext.ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    check(total <= MAX_APK) { "APK too large" }
                    digest.update(buffer, 0, count)
                    output.write(buffer, 0, count)
                    if (total - reported >= 262144) { progress(total, length); reported = total }
                }
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
        check(actual.equals(update.sha256, ignoreCase = true)) { "SHA-256 mismatch" }
        verifyApk(context, temp, update)
        check(temp.renameTo(file)) { "Cannot save update" }
        progress(total, total)
        file
    } finally {
        connection.disconnect()
        temp.delete()
    }
}

private fun installUpdate(context: Context, file: File): Boolean {
    if (!context.packageManager.canRequestPackageInstalls()) {
        context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName)))
        return false
    }
    val uri = FileProvider.getUriForFile(context, context.packageName + ".updates", file)
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(intent)
    return true
}

@Composable
internal fun UpdatePanel() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val states by LabDownloads.states.collectAsState()
    val transfer = states[DownloadKind.APK]
    val requestingPermission = rememberDownloadPermission()
    var update by remember { mutableStateOf<LabUpdate?>(null) }
    var status by remember { mutableIntStateOf(R.string.update_checking) }
    var checking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun checkNow() {
        if (checking) return
        checking = true
        error = null
        status = R.string.update_checking
        scope.launch {
            try {
                update = checkRelease()
                status = if (update == null) R.string.update_current else R.string.update_found
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.javaClass.simpleName; status = R.string.update_error }
            finally { checking = false }
        }
    }
    LaunchedEffect(Unit) { checkNow() }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.update_title))
            Text(stringResource(if (transfer?.running == true) R.string.update_downloading else status))
            update?.let { Text(it.name) }
            error?.let { Text(it) }
            transfer?.takeIf { it.phase == DownloadPhase.FAILED }?.error?.let { Text(it) }
            TextButton(enabled = !checking && transfer?.running != true, onClick = { checkNow() }) { Text(stringResource(R.string.update_check)) }
            val candidate = update
            if (candidate != null) {
                val file = updateFile(context, candidate.code)
                val available = file.isFile
                Button(enabled = !checking && transfer?.running != true, onClick = {
                    error = null
                    if (available) {
                        try {
                            verifyApk(context, file, candidate)
                            status = if (installUpdate(context, file)) R.string.update_install else R.string.update_allow
                        } catch (e: Exception) {
                            file.delete()
                            error = e.message ?: e.javaClass.simpleName
                            status = R.string.update_error
                        }
                    } else {
                        LabDownloads.startApk(context, candidate)
                        requestingPermission()
                    }
                }) { Text(stringResource(if (available) R.string.download_install_now else R.string.update_button)) }
            }
        }
    }
}
