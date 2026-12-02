package com.deadrater.vitaflow.lab

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.google.ai.edge.litertlm.ResponseFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

internal object LocalMealModel {
    const val NAME = "Gemma 4 E2B IT"
    const val SIZE = 2588147712L
    const val HASH = "181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c"
    const val URL = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/b3ca0d2f076785a8f4b2219ddbd2bdb99954eae1/gemma-4-E2B-it.litertlm"
    private val lock = Mutex()
    private fun directory(context: Context) = File(context.noBackupFilesDir, "models").apply { mkdirs() }
    fun file(context: Context) = File(directory(context), "gemma-4-E2B-it-${HASH.take(12)}.litertlm")
    fun ready(context: Context) = file(context).let { it.isFile && it.length() == SIZE }
    fun supported() = Build.SUPPORTED_64_BIT_ABIS.contains("arm64-v8a")

    suspend fun install(context: Context, source: Uri?, progress: (Long) -> Unit) = withContext(Dispatchers.IO) {
        lock.withLock {
            if (ready(context)) return@withLock
            val target = file(context)
            val temp = File(target.parentFile, "gemma-download.part")
            temp.delete()
            check(directory(context).usableSpace > SIZE + 512L * 1024 * 1024) { "Not enough storage" }
            var connection: HttpURLConnection? = null
            try {
                val input: InputStream = if (source != null) {
                    context.contentResolver.openInputStream(source) ?: error("Cannot open model file")
                } else {
                    val conn = (java.net.URL(URL).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 20000
                        readTimeout = 60000
                        setRequestProperty("User-Agent", "VITAFLOW-LAB")
                    }
                    connection = conn
                    check(conn.responseCode == 200) { "Model download HTTP ${conn.responseCode}" }
                    check(conn.contentLengthLong == -1L || conn.contentLengthLong == SIZE) { "Unexpected model size" }
                    conn.inputStream
                }
                val digest = MessageDigest.getInstance("SHA-256")
                var bytes = 0L
                var last = 0L
                input.use { stream ->
                    temp.outputStream().buffered().use { out ->
                        val buffer = ByteArray(256 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = stream.read(buffer)
                            if (n < 0) break
                            bytes += n
                            check(bytes <= SIZE) { "Unexpected model size" }
                            digest.update(buffer, 0, n)
                            out.write(buffer, 0, n)
                            if (bytes - last >= 4L * 1024 * 1024) {
                                progress(bytes)
                                last = bytes
                            }
                        }
                    }
                }
                check(bytes == SIZE) { "Incomplete model" }
                val hash = digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
                check(hash == HASH) { "Model SHA-256 mismatch" }
                check(temp.renameTo(target)) { "Cannot save model" }
                progress(SIZE)
            } finally {
                connection?.disconnect()
                temp.delete()
            }
        }
    }

    suspend fun remove(context: Context) = withContext(Dispatchers.IO) {
        lock.withLock {
            val model = file(context)
            check(!model.exists() || model.delete()) { "Cannot remove model" }
        }
    }

    private fun image(context: Context, uri: Uri): ByteArray {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val scale = minOf(1.0, 1024.0 / maxOf(w, h))
            decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        try {
            return ByteArrayOutputStream().use { out ->
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)) { "Cannot encode photo" }
                out.toByteArray()
            }
        } finally { bitmap.recycle() }
    }

    data class Analysis(val raw: String, val elapsedMs: Long, val estimated: MealEstimate?)

    suspend fun analyze(context: Context, photos: List<Uri>, description: String, gpu: Boolean, russian: Boolean, clarifications: List<MealClarification> = emptyList()): Analysis =
        withContext(Dispatchers.IO) {
            lock.withLock {
                require(photos.size <= 5 && (photos.isNotEmpty() || description.isNotBlank()))
                check(ready(context)) { "Model is not installed" }
                check(supported()) { "64-bit ARM device required" }
                val start = SystemClock.elapsedRealtime()
                val contents = photos.map { Content.ImageBytes(image(context, it)) }.toMutableList<Content>()
                contents.add(Content.Text(mealPrompt(description, russian, clarifications)))
                val backend = if (gpu) Backend.GPU() else Backend.CPU()
                val engine = Engine(EngineConfig(
                    modelPath = file(context).absolutePath,
                    backend = backend,
                    visionBackend = Backend.CPU(),
                    maxNumImages = 5,
                    maxNumTokens = 8192,
                    cacheDir = context.cacheDir.absolutePath
                ))
                try {
                    engine.initialize()
                    fun generate(constrained: Boolean): String =
                        engine.createConversation(ConversationConfig(
                            automaticToolCalling = false,
                            maxOutputToken = 1536,
                            thinkingConfig = ThinkingConfig(enableThinking = false),
                            enableResponseFormat = constrained
                        )).use { conversation ->
                            conversation.sendMessage(
                                Contents.of(contents),
                                responseFormat = if (constrained) ResponseFormat.json(MEAL_JSON_SCHEMA) else null
                            ).toString()
                        }
                    val raw = try {
                        generate(true)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // Some runtime/backend combinations do not support constrained decoding.
                        // Retry once in a fresh conversation, retaining validation.
                        android.util.Log.w("VITAFLOW", "Constrained decoding failed: " + e.javaClass.simpleName)
                        coroutineContext.ensureActive()
                        generate(false)
                    }
                    Analysis(raw, SystemClock.elapsedRealtime() - start, runCatching { parseMealEstimate(raw) }.getOrNull())
                } finally {
                    if (engine.isInitialized()) engine.close()
                }
            }
        }
}
