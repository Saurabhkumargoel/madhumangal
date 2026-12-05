package com.madhumangal.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import com.madhumangal.MadhumangalApplication
import com.madhumangal.core.audio.AudioRecordingState
import com.madhumangal.core.audio.DualBusAudioSplitter
import com.madhumangal.core.kernel.PluginRegistry
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.events.MadhuEvent
import com.madhumangal.core.pluginapi.mode.OperatingMode
import com.madhumangal.core.pluginapi.stt.AudioStreamConfig
import com.madhumangal.core.pluginapi.stt.SttCapability as PluginSttCapability
import com.madhumangal.core.pluginapi.stt.SttPlugin
import com.madhumangal.data.AudioSegment
import com.madhumangal.data.UserPreferences
import com.madhumangal.plugins.mode.ModeEngineEntryPoint
import com.madhumangal.plugins.stt.vosk.VoskModelLocator
import com.madhumangal.stt.LiveSpeechRecognizer
import com.madhumangal.stt.VoskLiveTranscriber
import com.madhumangal.stt.VoskSTTEngine
import com.madhumangal.util.AppLogger
import com.madhumangal.util.AppStorageManager
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs
import kotlin.math.log10

/**
 * Cohesive hardware capture, level-metering, and segment-persistence helpers
 * extracted from [AudioRecordingService] to keep service lifecycle logic focused and <= 400 lines.
 */
internal object AudioLivePipelineHelper {

    @SuppressLint("MissingPermission")
    fun createAudioRecord(preferredRate: Int): Pair<AudioRecord, Int>? {
        val sources = listOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.DEFAULT
        )
        val rates = listOf(16000, preferredRate, 44100, 48000, 8000).distinct()

        for (source in sources) {
            for (rate in rates) {
                val minBuf = AudioRecord.getMinBufferSize(
                    rate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBuf <= 0) continue
                try {
                    val record = AudioRecord(
                        source,
                        rate,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        (minBuf * 2).coerceAtLeast(4096)
                    )
                    if (record.state == AudioRecord.STATE_INITIALIZED) {
                        return Pair(record, rate)
                    }
                    record.release()
                } catch (_: Exception) {
                }
            }
        }
        return null
    }

    fun resolvePluginRegistry(context: Context): PluginRegistry? {
        val app = context.applicationContext as? MadhumangalApplication ?: return null
        return runCatching { app.pluginRegistry }.getOrNull()
    }

    suspend fun resolveLiveSttPlugin(context: Context, selectedSttModel: String): SttPlugin? {
        val registry = resolvePluginRegistry(context) ?: return null
        val preferredPluginId = when {
            selectedSttModel == UserPreferences.STT_MODEL_GOOGLE_SPEECH -> "google_speech"
            selectedSttModel.startsWith("vosk") -> "vosk_stt"
            else -> selectedSttModel
        }
        val plugin = registry.findById(preferredPluginId) as? SttPlugin ?: return null
        val supportsLive = plugin.capability == PluginSttCapability.LIVE_ONLY ||
            plugin.capability == PluginSttCapability.BOTH
        if (!supportsLive) return null

        val isHealthy = runCatching { plugin.healthCheck() == PluginHealth.Healthy }.getOrDefault(false)
        return if (isHealthy) plugin else null
    }

    fun startFallbackLiveStt(
        context: Context,
        prefs: UserPreferences,
        mainHandler: Handler,
        isStillRecording: () -> Boolean,
        onPartial: (String) -> Unit,
        onFinal: (String) -> Unit,
        onGoogleReady: (LiveSpeechRecognizer) -> Unit
    ): VoskLiveTranscriber? {
        if (prefs.selectedSttModel == UserPreferences.STT_MODEL_GOOGLE_SPEECH) {
            AppLogger.i("STT", "Starting LiveSpeechRecognizer (${prefs.selectedLanguage})")
            mainHandler.post {
                if (!isStillRecording()) return@post
                try {
                    val recognizer = LiveSpeechRecognizer(
                        context = context,
                        initialLanguage = prefs.selectedLanguage,
                        onPartialResult = onPartial,
                        onFinalResult = onFinal
                    ).apply { startListening() }
                    onGoogleReady(recognizer)
                } catch (e: Exception) {
                    AppLogger.e("STT", "Failed to start LiveSpeechRecognizer", e)
                }
            }
            return null
        }

        val voskModelDir = resolveVoskModelDir(context)
        if (voskModelDir != null) {
            AppLogger.i("STT", "Starting VoskLiveTranscriber (${voskModelDir.name}) at 16000Hz")
            return VoskLiveTranscriber(
                modelDir = voskModelDir,
                sampleRate = DualBusAudioSplitter.ANALYSIS_SAMPLE_RATE_HZ.toFloat(),
                onPartial = onPartial,
                onFinal = onFinal
            )
        }

        AppLogger.e("STT", "No Vosk offline speech model installed; live transcription inactive.")
        val missingMsg = "Offline Vosk model not installed — tap to download in Settings or Recorder"
        AudioRecordingState.liveSttError.value = missingMsg
        AudioRecordingState.liveTranscript.value = "[ERROR] $missingMsg"
        return null
    }

    fun resolveVoskModelDir(context: Context): File? {
        val modelsRoot = AppStorageManager.getModelsDirectory(context)
        VoskModelLocator.resolvePreferredModelDir(modelsRoot.absolutePath)?.let { return it }

        val candidates = listOf(
            VoskSTTEngine.MODEL_DIR_NAME,
            VoskSTTEngine.MODEL_DIR_EN_IN,
            VoskSTTEngine.MODEL_DIR_HINDI_LARGE
        )
        for (dirName in candidates) {
            if (VoskSTTEngine.ModelStatus.isInstalled(context, dirName)) {
                return VoskSTTEngine.ModelStatus.getModelDir(context, dirName)
            }
        }
        return null
    }

    fun updateLevelMeters(audioBuffer: ByteArray, length: Int) {
        var maxAmp = 0
        var i = 0
        while (i < length - 1) {
            val sample = (audioBuffer[i].toInt() and 0xFF) or (audioBuffer[i + 1].toInt() shl 8)
            val absSample = abs(sample.toShort().toInt())
            if (absSample > maxAmp) maxAmp = absSample
            i += 2
        }
        AudioRecordingState.currentAmplitude.value = (maxAmp / 32768f).coerceIn(0f, 1f)
        val db = if (maxAmp > 0) (20 * log10(maxAmp.toDouble() / 32768.0)).toInt().coerceIn(-60, 0) else -60
        AudioRecordingState.currentDb.value = db
        AudioRecordingState.isSpeechDetected.value = db > -40
    }

    suspend fun persistSegmentAndEnqueue(
        appContext: Context,
        sessionTimestamp: String,
        file: File,
        startTimeMillis: Long,
        endTimeMillis: Long,
        durationSeconds: Int,
        overlapSeconds: Int,
        speechCaptured: String,
        customTranscriptionDir: String?
    ) {
        val app = appContext as MadhumangalApplication
        val segment = AudioSegment(
            filePath = file.absolutePath,
            startTimeMillis = startTimeMillis,
            endTimeMillis = endTimeMillis,
            durationSeconds = durationSeconds,
            overlapSeconds = overlapSeconds,
            status = AudioSegment.STATUS_PENDING,
            sessionId = "session_$sessionTimestamp"
        )
        val segmentId = app.database.audioSegmentDao().insertSegment(segment)
        AudioRecordingState.createdSegmentsCount.value = AudioRecordingState.createdSegmentsCount.value + 1

        AppLogger.i("AUDIO", "Created segment #$segmentId: ${file.name} (${durationSeconds}s)")

        if (speechCaptured.isNotBlank()) {
            AppStorageManager.saveChunkSrt(
                context = appContext,
                audioFileName = file.name,
                text = speechCaptured,
                durationSeconds = durationSeconds,
                customDir = customTranscriptionDir
            )
        }

        app.transcriptionManager.enqueueTranscription(segmentId, speechCaptured.ifBlank { null })
    }

    fun releaseSilently(action: () -> Unit) {
        try {
            action()
        } catch (_: Throwable) {
        }
    }

    fun startModeEngineObserver(appContext: Context, scope: CoroutineScope) {
        runCatching {
            val entry = EntryPointAccessors.fromApplication(appContext, ModeEngineEntryPoint::class.java)
            entry.modeEngine().startObservingEventBus(scope)
        }
    }

    fun publishModeChanged(
        appContext: Context,
        scope: CoroutineScope,
        previous: OperatingMode,
        current: OperatingMode
    ) {
        scope.launch {
            runCatching {
                val app = appContext as? MadhumangalApplication ?: return@runCatching
                app.eventBus.publish(
                    MadhuEvent.ModeChanged(
                        previous = previous,
                        current = current,
                        timestampMs = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    fun publishFinalTranscriptEvent(
        appContext: Context,
        scope: CoroutineScope,
        segmentId: Long,
        text: String,
        timestampMs: Long,
        speakerLabelOverride: String? = null
    ) {
        if (text.isBlank()) return
        scope.launch {
            runCatching {
                val app = appContext as? MadhumangalApplication ?: return@runCatching
                val resolvedSpeaker = speakerLabelOverride?.takeIf { it.isNotBlank() }
                    ?: resolveLatestActiveSpeakerLabel(app)
                    ?: "SPEAKER_000"
                app.eventBus.publish(
                    MadhuEvent.TranscriptCaptured(
                        segmentId = segmentId,
                        text = text,
                        speakerLabel = resolvedSpeaker,
                        isFinal = true,
                        timestampMs = timestampMs
                    )
                )
            }
        }
    }

    private suspend fun resolveLatestActiveSpeakerLabel(app: MadhumangalApplication): String? {
        val registry = runCatching { app.pluginRegistry }.getOrNull() ?: return null
        val hasHealthyDiarizer = registry.diarizationPlugins().any { plugin ->
            runCatching { plugin.healthCheck() == PluginHealth.Healthy }.getOrDefault(false)
        }
        if (!hasHealthyDiarizer) return null
        val latest = app.database.speakerProfileDao()
            .getActiveProfiles()
            .maxByOrNull { it.updatedAtMs } ?: return null
        return latest.displayName?.trim()?.takeIf { it.isNotEmpty() } ?: latest.label
    }

    fun syncOperatingModeChange(
        appContext: Context,
        scope: CoroutineScope,
        previousMode: OperatingMode,
        rawMode: String
    ): OperatingMode {
        val next = runCatching { OperatingMode.valueOf(rawMode.uppercase()) }
            .getOrDefault(OperatingMode.REPLY)
        if (next != previousMode) {
            publishModeChanged(appContext, scope, previousMode, next)
        }
        return next
    }
}

internal class LiveSttPluginSession(
    val plugin: SttPlugin,
    scope: CoroutineScope,
    config: AudioStreamConfig,
    onPartial: (String) -> Unit,
    onFinal: (String) -> Unit
) {
    private val frameChannel = Channel<ByteArray>(
        capacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    private val collectorJob: Job = scope.launch {
        try {
            plugin.streamLive(frameChannel.receiveAsFlow(), config).collect { chunk ->
                if (chunk.text.isBlank()) return@collect
                if (chunk.isFinal) onFinal(chunk.text) else onPartial(chunk.text)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            AppLogger.e("STT", "Live STT plugin stream closed with error (${plugin.pluginId}): ${e.message}", e)
            AudioRecordingState.liveSttError.value = e.message ?: "Live STT (${plugin.pluginId}) failed"
        }
    }

    fun feedAudio(pcm16k: ByteArray, length: Int) {
        val safeLen = length.coerceAtMost(pcm16k.size)
        if (safeLen <= 0) return
        val copy = if (safeLen == pcm16k.size) pcm16k.copyOf() else pcm16k.copyOf(safeLen)
        frameChannel.trySend(copy)
    }

    fun close() {
        frameChannel.close()
        collectorJob.cancel()
    }
}

internal class SpeechCycleAccumulator {
    private val currentCycleSpeech = StringBuilder()
    private var lastPartialSpeech = ""
    private val lock = Any()

    fun onPartial(partial: String) {
        synchronized(lock) { lastPartialSpeech = partial }
        AudioRecordingState.liveTranscript.value = partial
    }

    fun onFinal(text: String) {
        synchronized(lock) {
            if (currentCycleSpeech.isNotEmpty()) currentCycleSpeech.append(" ")
            currentCycleSpeech.append(text)
            lastPartialSpeech = ""
        }
        AudioRecordingState.liveTranscript.value = text
    }

    fun consumeCycleSpeech(): String = synchronized(lock) {
        val finalized = currentCycleSpeech.toString().trim()
        currentCycleSpeech.clear()
        if (finalized.isNotBlank()) {
            lastPartialSpeech = ""
            finalized
        } else if (lastPartialSpeech.isNotBlank()) {
            val partial = lastPartialSpeech.trim()
            lastPartialSpeech = ""
            partial
        } else {
            ""
        }
    }
}
