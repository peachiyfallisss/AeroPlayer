package com.peach.aeroplayer.data.concert

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.StatFs
import androidx.annotation.Keep
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Keep
internal object NativeConcertWhisper {
    val available by lazy {
        Build.SUPPORTED_ABIS.firstOrNull() == "arm64-v8a" &&
            try { System.loadLibrary("aero_lyrics"); true } catch (_: LinkageError) { false }
    }
    external fun createCancellation(): Long
    external fun cancel(handle: Long)
    external fun disposeCancellation(handle: Long)
    external fun infer(model: String, pcm: FloatArray, handle: Long, threads: Int): ByteArray?
}

@Singleton
internal class ConcertLyricsEngine @Inject constructor(@ApplicationContext private val context: Context) {
    private val serial = Executors.newSingleThreadExecutor { Thread(it, "AeroPlayer-Whisper") }
    private val mutex = Mutex()
    private val model get() = File(context.noBackupFilesDir, "concert_lyrics/ggml-large-v3.bin")
    val installed: Boolean get() = model.isFile && model.length() == MODEL_BYTES

    suspend fun install(uri: Uri) = mutex.withLock {
        withContext(Dispatchers.IO) {
            val target = model
            val folder = requireNotNull(target.parentFile)
            check(folder.isDirectory || folder.mkdirs())
            if (installed) return@withContext
            check(StatFs(folder.absolutePath).availableBytes > MODEL_BYTES + 64 * 1024 * 1024) { "Not enough space for the 3.1 GB model" }
            val part = File(folder, "${UUID.randomUUID()}.part")
            val digest = MessageDigest.getInstance("SHA-256")
            try {
                var total = 0L
                val input = context.contentResolver.openInputStream(uri) ?: error("Cannot open the model file")
                input.use { src -> part.outputStream().use { dst ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = src.read(buffer)
                        if (n < 0) break
                        total += n
                        require(total <= MODEL_BYTES) { "This is not the supported Large-v3 F16 checkpoint" }
                        digest.update(buffer, 0, n)
                        dst.write(buffer, 0, n)
                    }
                } }
                val sha = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
                require(total == MODEL_BYTES && sha == MODEL_SHA256) { "Model checksum did not match. Choose the official ggml-large-v3.bin file." }
                check(part.renameTo(target)) { "Could not install the model" }
            } finally { part.delete() }
        }
    }

    suspend fun generate(uri: Uri, startMs: Long, endMs: Long, knownLyrics: String?, onStage: (String) -> Unit): String = mutex.withLock {
        check(NativeConcertWhisper.available) { "This APK has no arm64 Whisper engine. See the build instructions." }
        check(installed) { "Install Whisper Large-v3 F16 first" }
        val memory = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(it) }
        check(!memory.lowMemory && memory.availMem > 4_200_000_000) { "Not enough available RAM for F16 right now. Close other apps and try again." }
        onStage("Decoding clip audio…")
        val pcm = withContext(Dispatchers.IO) { ConcertAudioDecoder.decode(context, uri, startMs, endMs) }
        onStage("Transcribing locally with Large-v3 F16…")
        val raw = infer(pcm)
        onStage(if (knownLyrics.isNullOrBlank()) "Building word timestamps…" else "Matching your lyrics to recognized words…")
        withContext(Dispatchers.Default) { ConcertLyricTiming.format(raw, knownLyrics) }
    }

    private suspend fun infer(pcm: FloatArray): String = suspendCancellableCoroutine { callback ->
        val handle = NativeConcertWhisper.createCancellation()
        if (handle == 0L) {
            callback.resumeWithException(IllegalStateException("Could not allocate native cancellation state"))
            return@suspendCancellableCoroutine
        }
        val lock = Any()
        var freed = false
        callback.invokeOnCancellation { synchronized(lock) { if (!freed) NativeConcertWhisper.cancel(handle) } }
        serial.execute {
            try {
                if (!callback.isActive) return@execute
                val bytes = NativeConcertWhisper.infer(model.absolutePath, pcm, handle, Runtime.getRuntime().availableProcessors())
                if (callback.isActive) {
                    if (bytes == null || bytes.isEmpty()) callback.resumeWithException(IllegalStateException("No timed words could be recognized"))
                    else callback.resume(bytes.toString(Charsets.UTF_8))
                }
            } catch (e: LinkageError) {
                if (callback.isActive) callback.resumeWithException(IllegalStateException("The Whisper library could not start", e))
            } catch (e: Exception) {
                if (callback.isActive) callback.resumeWithException(e)
            } finally {
                synchronized(lock) { NativeConcertWhisper.disposeCancellation(handle); freed = true }
            }
        }
    }

    companion object {
        const val MODEL_URL = "https://huggingface.co/ggerganov/whisper.cpp/resolve/362722b3fdcd2300b58a8286933ead1c48619667/ggml-large-v3.bin"
        const val MODEL_SHA256 = "64d182b440b98d5203c4f9bd541544d84c605196c4f7b845dfa11fb23594d1e2"
        const val MODEL_BYTES = 3_095_033_483L
    }
}
