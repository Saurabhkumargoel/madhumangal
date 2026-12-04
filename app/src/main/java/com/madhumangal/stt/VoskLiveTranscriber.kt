package com.madhumangal.stt

import com.madhumangal.util.AppLogger
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.IOException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit

/**
 * VoskLiveTranscriber
 *
 * Real-time, 100% offline streaming speech recognition powered by Vosk.
 * Accepts continuous 16 kHz mono 16-bit PCM chunks from the analysis bus,
 * avoiding hardware microphone contention and AudioPolicy muting.
 */
class VoskLiveTranscriber(
    private val modelDir: File,
    private val sampleRate: Float = 16000f,
    private val onPartial: (String) -> Unit,
    private val onFinal: (String) -> Unit,
    private val onInitFailed: ((Throwable) -> Unit)? = null
) {
    private var model: Model? = null
    private var recognizer: Recognizer? = null
    private val executor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "Madhumangal-VoskLive").apply { isDaemon = true }
    }
    @Volatile private var isClosed = false
    @Volatile private var isReady = false
    private val nativeLock = Any()

    init {
        try {
            executor.execute {
                if (isClosed) return@execute
                try {
                    val validDir = VoskSTTEngine.findValidModelDir(modelDir)
                    if (validDir == null) {
                        val err = IOException(
                            "Vosk model files (am, conf, graph) not found in ${modelDir.absolutePath}"
                        )
                        AppLogger.e("VOSK_LIVE", err.message ?: "Vosk model files not found", err)
                        onInitFailed?.invoke(err)
                        return@execute
                    }
                    AppLogger.i(
                        "VOSK_LIVE",
                        "Initializing Vosk Live Transcriber from ${validDir.absolutePath} at ${sampleRate}Hz..."
                    )
                    val loadedModel = Model(validDir.absolutePath)
                    val loadedRecognizer = Recognizer(loadedModel, sampleRate).apply {
                        setMaxAlternatives(0)
                        setWords(false)
                    }
                    synchronized(nativeLock) {
                        if (isClosed) {
                            try { loadedRecognizer.close() } catch (_: Throwable) {}
                            try { loadedModel.close() } catch (_: Throwable) {}
                            return@execute
                        }
                        model = loadedModel
                        recognizer = loadedRecognizer
                        isReady = true
                    }
                    AppLogger.i("VOSK_LIVE", "Vosk Live Transcriber initialized successfully.")
                } catch (e: Throwable) {
                    AppLogger.e("VOSK_LIVE", "Failed to initialize Vosk Live Transcriber: ${e.message}", e)
                    onInitFailed?.invoke(e)
                }
            }
        } catch (_: RejectedExecutionException) {
        }
    }

    /**
     * Feeds raw 16 kHz PCM bytes (mono, 16-bit) to the Vosk streaming recognizer.
     */
    fun feedAudio(pcmBytes: ByteArray, length: Int) {
        val safeLength = length.coerceAtMost(pcmBytes.size)
        if (isClosed || !isReady || safeLength <= 0 || executor.isShutdown) return
        val chunk = if (pcmBytes.size == safeLength) pcmBytes.clone() else pcmBytes.copyOf(safeLength)
        try {
            executor.execute {
                if (isClosed) return@execute
                try {
                    var finalUtterance = ""
                    var partialUtterance = ""

                    synchronized(nativeLock) {
                        if (isClosed) return@execute
                        val rec = recognizer ?: return@execute
                        if (rec.acceptWaveForm(chunk, chunk.size)) {
                            finalUtterance = parseText(rec.result)
                        } else {
                            partialUtterance = parsePartial(rec.partialResult)
                        }
                    }

                    if (finalUtterance.isNotBlank()) {
                        AppLogger.d("VOSK_LIVE", "Live utterance finalized: \"$finalUtterance\"")
                        onFinal(finalUtterance)
                    } else if (partialUtterance.isNotBlank()) {
                        onPartial(partialUtterance)
                    }
                } catch (e: Throwable) {
                    AppLogger.w("VOSK_LIVE", "Error processing audio chunk in Vosk: ${e.message}")
                }
            }
        } catch (_: RejectedExecutionException) {
            // Transcriber shutting down; drop trailing chunk gracefully
        } catch (e: Throwable) {
            AppLogger.w("VOSK_LIVE", "feedAudio exception: ${e.message}")
        }
    }

    /**
     * Flushes any remaining speech in the recognizer buffer when a segment rotates or recording stops.
     */
    fun flushRemaining(): String {
        if (isClosed) return ""
        var finalResult = ""
        try {
            synchronized(nativeLock) {
                if (isClosed) return ""
                val rec = recognizer ?: return ""
                finalResult = parseText(rec.finalResult)
            }
            if (finalResult.isNotBlank()) {
                AppLogger.i("VOSK_LIVE", "Flushed final audio buffer speech: \"$finalResult\"")
                onFinal(finalResult)
            }
        } catch (e: Throwable) {
            AppLogger.w("VOSK_LIVE", "Error flushing Vosk final result: ${e.message}")
        }
        return finalResult
    }

    /**
     * Synchronously awaits worker executor termination and releases native C++ Vosk handles
     * without leaking threads.
     */
    fun close() {
        if (isClosed) return
        isClosed = true
        isReady = false

        try {
            executor.shutdown()
            if (!executor.awaitTermination(1500, TimeUnit.MILLISECONDS)) {
                executor.shutdownNow()
                executor.awaitTermination(500, TimeUnit.MILLISECONDS)
            }
        } catch (_: InterruptedException) {
            executor.shutdownNow()
            Thread.currentThread().interrupt()
        } catch (_: Throwable) {
        }

        try {
            synchronized(nativeLock) {
                try { recognizer?.close() } catch (_: Throwable) {}
                try { model?.close() } catch (_: Throwable) {}
                recognizer = null
                model = null
            }
            AppLogger.d("VOSK_LIVE", "Vosk Live Transcriber closed and native memory freed.")
        } catch (e: Throwable) {
            AppLogger.w("VOSK_LIVE", "Error closing Vosk native handles: ${e.message}")
        }
    }

    companion object {
        fun parseText(json: String?): String = parseField(json, "text")

        fun parsePartial(json: String?): String = parseField(json, "partial")

        private fun parseField(json: String?, key: String): String {
            if (json.isNullOrBlank()) return ""
            return try {
                JSONObject(json).optString(key, "").trim()
            } catch (_: Exception) {
                ""
            }
        }
    }
}
