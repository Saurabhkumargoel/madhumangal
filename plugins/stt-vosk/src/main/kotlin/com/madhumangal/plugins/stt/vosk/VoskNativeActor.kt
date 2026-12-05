package com.madhumangal.plugins.stt.vosk

import com.madhumangal.core.audio.PcmResampler
import com.madhumangal.core.pluginapi.stt.TranscriptChunk
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/** Emitted partial or final transcript unit from the streaming Vosk recognizer. */
data class VoskStreamOutput(
    val text: String,
    val isFinal: Boolean,
    val startMs: Long,
    val endMs: Long
)

/**
 * Single-threaded, mutex-guarded native actor managing `org.vosk.Model` and `Recognizer`
 * lifecycles. Loads a model directory once and reuses it across file decodes and live chunks.
 */
@Singleton
class VoskNativeActor @Inject constructor() {

    private val isClosed = AtomicBoolean(false)
    private val actorThreadRef = ThreadLocal<Boolean>()
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread({
            actorThreadRef.set(true)
            runnable.run()
        }, ACTOR_THREAD_NAME).apply { isDaemon = true }
    }
    private val actorDispatcher = executor.asCoroutineDispatcher()
    private val mutex = Mutex()

    private var loadedModelPath: String? = null
    private var loadedModel: Model? = null
    private var streamRecognizer: Recognizer? = null
    private var streamRateHz: Int = DEFAULT_SAMPLE_RATE_HZ
    private var streamTotalSamples: Long = 0L
    private var streamUtteranceStartSample: Long = 0L

    /**
     * Transcribes a WAV file using the cached [Model] for [modelDir], resampling non-16kHz
     * PCM cleanly through [PcmResampler]. Returns an empty list for silent audio.
     */
    suspend fun transcribeWav(
        modelDir: File,
        audioFile: File,
        targetRateHz: Int = DEFAULT_SAMPLE_RATE_HZ,
        languageTag: String = DEFAULT_LANGUAGE_TAG
    ): Result<List<TranscriptChunk>> {
        if (isClosed.get()) {
            return Result.failure(IllegalStateException("VoskNativeActor is closed"))
        }
        if (!audioFile.exists() || !audioFile.isFile) {
            return Result.failure(IllegalArgumentException("Audio file missing: ${audioFile.absolutePath}"))
        }
        val wavInfo = WavPcmReader.parseHeader(audioFile)
        if (audioFile.length() <= wavInfo.dataOffset || WavPcmReader.isSilentWav(audioFile, wavInfo)) {
            return Result.success(emptyList())
        }

        return withContext(actorDispatcher) {
            mutex.withLock {
                if (isClosed.get()) {
                    return@withLock Result.failure(IllegalStateException("VoskNativeActor is closed"))
                }
                decodeFileLocked(modelDir, audioFile, wavInfo, targetRateHz, languageTag)
            }
        }
    }

    /** Convenience overload reusing the currently loaded model directory. */
    suspend fun transcribeWav(
        audioFile: File,
        targetRateHz: Int = DEFAULT_SAMPLE_RATE_HZ
    ): Result<List<TranscriptChunk>> {
        val modelPath = loadedModelPath
            ?: return Result.failure(IllegalStateException("No Vosk model loaded"))
        return transcribeWav(File(modelPath), audioFile, targetRateHz)
    }

    /** Feeds a 16 kHz mono 16-bit PCM frame into the persistent streaming [Recognizer]. */
    suspend fun feedStreamFrame(
        modelDir: File,
        pcm16kBytes: ByteArray,
        sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ
    ): VoskStreamOutput? {
        if (isClosed.get() || pcm16kBytes.isEmpty()) return null
        return withContext(actorDispatcher) {
            mutex.withLock {
                if (isClosed.get()) return@withLock null
                try {
                    val model = ensureModelLocked(modelDir)
                    val recognizer = ensureStreamRecognizerLocked(model, sampleRateHz)
                    val frameSamples = (pcm16kBytes.size / 2).coerceAtLeast(0)
                    val startMs = samplesToMs(streamUtteranceStartSample, sampleRateHz)
                    streamTotalSamples += frameSamples
                    val endMs = samplesToMs(streamTotalSamples, sampleRateHz).coerceAtLeast(startMs + 1L)

                    if (recognizer.acceptWaveForm(pcm16kBytes, pcm16kBytes.size)) {
                        val text = parseJsonField(recognizer.result, KEY_TEXT)
                        streamUtteranceStartSample = streamTotalSamples
                        text.takeIf { it.isNotBlank() }?.let {
                            VoskStreamOutput(it, isFinal = true, startMs = startMs, endMs = endMs)
                        }
                    } else {
                        val partial = parseJsonField(recognizer.partialResult, KEY_PARTIAL)
                        partial.takeIf { it.isNotBlank() }?.let {
                            VoskStreamOutput(it, isFinal = false, startMs = startMs, endMs = endMs)
                        }
                    }
                } catch (_: Throwable) {
                    null
                }
            }
        }
    }

    /** Flushes any trailing speech buffered in the active streaming recognizer. */
    suspend fun flushStream(): VoskStreamOutput? {
        if (isClosed.get()) return null
        return withContext(actorDispatcher) {
            mutex.withLock {
                val recognizer = streamRecognizer ?: return@withLock null
                try {
                    val startMs = samplesToMs(streamUtteranceStartSample, streamRateHz)
                    val endMs = samplesToMs(streamTotalSamples, streamRateHz).coerceAtLeast(startMs + 1L)
                    val text = parseJsonField(recognizer.finalResult, KEY_TEXT)
                    streamUtteranceStartSample = streamTotalSamples
                    text.takeIf { it.isNotBlank() }?.let {
                        VoskStreamOutput(it, isFinal = true, startMs = startMs, endMs = endMs)
                    }
                } catch (_: Throwable) {
                    null
                }
            }
        }
    }

    /** Releases cached native Vosk handles and shuts down the single-thread actor executor. */
    fun close() {
        if (isClosed.getAndSet(true)) return
        if (actorThreadRef.get() == true) {
            releaseHandlesLocked()
            executor.shutdownNow()
            return
        }
        try {
            val future = executor.submit { releaseHandlesLocked() }
            future.get(1500L, TimeUnit.MILLISECONDS)
        } catch (_: Throwable) {
        } finally {
            executor.shutdownNow()
        }
    }

    private fun decodeFileLocked(
        modelDir: File,
        audioFile: File,
        wavInfo: WavHeaderInfo,
        targetRateHz: Int,
        languageTag: String
    ): Result<List<TranscriptChunk>> {
        var fileRecognizer: Recognizer? = null
        return try {
            val model = ensureModelLocked(modelDir)
            val rate = targetRateHz.coerceAtLeast(8_000)
            fileRecognizer = Recognizer(model, rate.toFloat()).apply {
                setMaxAlternatives(0)
                setWords(false)
            }
            val resampler = if (wavInfo.sampleRateHz != rate) {
                PcmResampler(wavInfo.sampleRateHz, rate)
            } else {
                null
            }
            val chunks = streamFileThroughRecognizer(
                audioFile = audioFile,
                wavInfo = wavInfo,
                recognizer = fileRecognizer,
                resampler = resampler,
                targetRateHz = rate,
                languageTag = languageTag
            )
            Result.success(chunks)
        } catch (t: Throwable) {
            Result.failure(IllegalStateException("Vosk decoding failed: ${t.message}", t))
        } finally {
            try {
                fileRecognizer?.close()
            } catch (_: Throwable) {
            }
        }
    }

    private fun streamFileThroughRecognizer(
        audioFile: File,
        wavInfo: WavHeaderInfo,
        recognizer: Recognizer,
        resampler: PcmResampler?,
        targetRateHz: Int,
        languageTag: String
    ): List<TranscriptChunk> {
        val chunks = mutableListOf<TranscriptChunk>()
        val buffer = ByteArray(FILE_READ_BUFFER_BYTES)
        var processedTargetSamples = 0L
        var segmentStartSample = 0L

        FileInputStream(audioFile).use { fis ->
            WavPcmReader.skipBytesFully(fis, wavInfo.dataOffset)
            var bytesRead: Int
            while (fis.read(buffer).also { bytesRead = it } != -1) {
                if (bytesRead <= 0) continue
                val monoBytes = WavPcmReader.downmixToMonoIfNeeded(buffer, bytesRead, wavInfo.channels)
                val pcmTarget = resampler?.resample(monoBytes, monoBytes.size) ?: monoBytes
                if (pcmTarget.isEmpty()) continue

                processedTargetSamples += pcmTarget.size / 2
                if (recognizer.acceptWaveForm(pcmTarget, pcmTarget.size)) {
                    val text = parseJsonField(recognizer.result, KEY_TEXT)
                    val startMs = samplesToMs(segmentStartSample, targetRateHz)
                    val endMs = samplesToMs(processedTargetSamples, targetRateHz).coerceAtLeast(startMs + 1L)
                    segmentStartSample = processedTargetSamples
                    if (text.isNotBlank()) {
                        chunks.add(TranscriptChunk(text, startMs, endMs, true, DEFAULT_CONFIDENCE, languageTag))
                    }
                }
            }
        }

        val trailingText = parseJsonField(recognizer.finalResult, KEY_TEXT)
        if (trailingText.isNotBlank()) {
            val startMs = samplesToMs(segmentStartSample, targetRateHz)
            val endMs = samplesToMs(processedTargetSamples, targetRateHz).coerceAtLeast(startMs + 1L)
            chunks.add(TranscriptChunk(trailingText, startMs, endMs, true, DEFAULT_CONFIDENCE, languageTag))
        }
        return chunks
    }

    private fun ensureModelLocked(modelDir: File): Model {
        val canonicalPath = modelDir.canonicalPath
        val existing = loadedModel
        if (existing != null && loadedModelPath == canonicalPath) return existing
        releaseHandlesLocked()
        val model = Model(canonicalPath)
        loadedModel = model
        loadedModelPath = canonicalPath
        return model
    }

    private fun ensureStreamRecognizerLocked(model: Model, sampleRateHz: Int): Recognizer {
        val existing = streamRecognizer
        if (existing != null && streamRateHz == sampleRateHz) return existing
        try {
            existing?.close()
        } catch (_: Throwable) {
        }
        val recognizer = Recognizer(model, sampleRateHz.toFloat()).apply {
            setMaxAlternatives(0)
            setWords(false)
        }
        streamRecognizer = recognizer
        streamRateHz = sampleRateHz
        streamTotalSamples = 0L
        streamUtteranceStartSample = 0L
        return recognizer
    }

    private fun releaseHandlesLocked() {
        try {
            streamRecognizer?.close()
        } catch (_: Throwable) {
        }
        streamRecognizer = null
        try {
            loadedModel?.close()
        } catch (_: Throwable) {
        }
        loadedModel = null
        loadedModelPath = null
        streamTotalSamples = 0L
        streamUtteranceStartSample = 0L
    }

    internal fun parseJsonField(json: String?, key: String): String {
        if (json.isNullOrBlank()) return ""
        return try {
            JSONObject(json).optString(key, "").trim()
        } catch (_: Exception) {
            ""
        }
    }

    private fun samplesToMs(samples: Long, sampleRateHz: Int): Long =
        (samples * 1000L) / sampleRateHz.coerceAtLeast(1)

    companion object {
        const val DEFAULT_SAMPLE_RATE_HZ = 16_000
        private const val DEFAULT_LANGUAGE_TAG = "hi-IN"
        private const val ACTOR_THREAD_NAME = "Madhumangal-VoskActor"
        private const val FILE_READ_BUFFER_BYTES = 4096
        private const val DEFAULT_CONFIDENCE = 0.90f
        private const val KEY_TEXT = "text"
        private const val KEY_PARTIAL = "partial"
    }
}
