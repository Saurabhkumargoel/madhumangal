package com.madhumangal.audio

import android.content.Context
import com.madhumangal.MadhumangalApplication
import com.madhumangal.core.audio.AudioRecordingState
import com.madhumangal.core.audio.DualBusAudioSplitter
import com.madhumangal.core.audio.LiveMicDecision
import com.madhumangal.core.audio.LiveTranscriptBus
import com.madhumangal.core.pluginapi.stt.AudioStreamConfig
import com.madhumangal.core.pluginapi.stt.SttPlugin
import com.madhumangal.data.UserPreferences
import com.madhumangal.stt.LiveSpeechRecognizer
import com.madhumangal.stt.VoskLiveTranscriber
import com.madhumangal.util.AppLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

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
            LiveTranscriptBus.onError(e.message ?: "Live STT (${plugin.pluginId}) failed")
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
    @Volatile var syncToLiveTranscriptBus: Boolean = true

    fun onPartial(partial: String) {
        synchronized(lock) { lastPartialSpeech = partial }
        if (syncToLiveTranscriptBus) {
            LiveTranscriptBus.onPartial(partial)
        } else {
            AudioRecordingState.liveTranscript.value = partial
        }
    }

    fun onFinal(text: String) {
        synchronized(lock) {
            if (currentCycleSpeech.isNotEmpty()) currentCycleSpeech.append(" ")
            currentCycleSpeech.append(text)
            lastPartialSpeech = ""
        }
        if (syncToLiveTranscriptBus) {
            LiveTranscriptBus.onFinal(text)
        } else {
            AudioRecordingState.liveTranscript.value = text
        }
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

internal object LiveSessionFinalizer {

    suspend fun startLiveSttEngine(
        appContext: Context,
        prefs: UserPreferences,
        micDecision: LiveMicDecision,
        serviceScope: CoroutineScope,
        mainHandler: android.os.Handler,
        isStillRecording: () -> Boolean,
        onPartial: (String) -> Unit,
        onFinal: (String) -> Unit,
        onPluginSession: (LiveSttPluginSession) -> Unit,
        onVoskReady: (VoskLiveTranscriber?) -> Unit,
        onGoogleReady: (LiveSpeechRecognizer) -> Unit
    ) {
        if (!prefs.liveTranscribe) return
        val plugin = AudioLivePipelineHelper.resolveLiveSttPlugin(appContext, prefs.selectedSttModel)
        if (plugin != null) {
            AppLogger.i("STT", "Starting live STT via PluginRegistry: ${plugin.pluginId} (${prefs.selectedLanguage})")
            onPluginSession(
                LiveSttPluginSession(
                    plugin = plugin,
                    scope = serviceScope,
                    config = AudioStreamConfig(
                        sampleRateHz = DualBusAudioSplitter.ANALYSIS_SAMPLE_RATE_HZ,
                        channels = 1,
                        bitsPerSample = 16,
                        languageTag = prefs.selectedLanguage,
                        muteRecognizerBeepsAfterFirstStart = prefs.muteRecognizerBeepsAfterFirstStart
                    ),
                    onPartial = onPartial,
                    onFinal = onFinal
                )
            )
            return
        }
        if (micDecision.useExternalSpeechRecognizer || prefs.selectedSttModel != UserPreferences.STT_MODEL_GOOGLE_SPEECH) {
            onVoskReady(
                AudioLivePipelineHelper.startFallbackLiveStt(
                    context = appContext,
                    prefs = prefs,
                    mainHandler = mainHandler,
                    isStillRecording = isStillRecording,
                    onPartial = onPartial,
                    onFinal = onFinal,
                    onGoogleReady = onGoogleReady
                )
            )
        }
    }

    fun resumeExternalSttAfterTts(
        appContext: Context,
        prefs: UserPreferences?,
        micDecision: LiveMicDecision,
        serviceScope: CoroutineScope,
        mainHandler: android.os.Handler,
        isStillActive: () -> Boolean,
        liveSpeechRecognizer: LiveSpeechRecognizer?,
        liveSttPluginSession: LiveSttPluginSession?,
        onPartial: (String) -> Unit,
        onFinal: (String) -> Unit,
        onPluginSession: (LiveSttPluginSession) -> Unit,
        onVoskReady: (VoskLiveTranscriber?) -> Unit,
        onGoogleReady: (LiveSpeechRecognizer) -> Unit
    ) {
        if (!isStillActive() || !micDecision.useExternalSpeechRecognizer) return
        mainHandler.post {
            if (!isStillActive()) return@post
            if (liveSpeechRecognizer != null) {
                liveSpeechRecognizer.startListening()
            } else if (liveSttPluginSession == null && prefs != null) {
                serviceScope.launch {
                    if (!isStillActive()) return@launch
                    startLiveSttEngine(
                        appContext = appContext,
                        prefs = prefs,
                        micDecision = micDecision,
                        serviceScope = serviceScope,
                        mainHandler = mainHandler,
                        isStillRecording = isStillActive,
                        onPartial = onPartial,
                        onFinal = onFinal,
                        onPluginSession = onPluginSession,
                        onVoskReady = onVoskReady,
                        onGoogleReady = onGoogleReady
                    )
                }
            }
        }
    }

    fun persistStopOutcome(
        appContext: Context,
        micDecision: LiveMicDecision,
        flushBuffer: () -> Unit,
        sessionTimestamp: String,
        startTimeMillis: Long,
        accumulatedLiveText: String,
        selectedSttModel: String,
        activeGoogleError: String?,
        checkpointSegmentId: Long?
    ) {
        if (micDecision.shouldCaptureAudioRecord) {
            AudioLivePipelineHelper.releaseSilently(flushBuffer)
            return
        }
        (appContext as? MadhumangalApplication)?.transcriptionManager?.persistLiveOnlySession(
            sessionId = "session_$sessionTimestamp",
            sessionTimestamp = sessionTimestamp,
            startTimeMillis = startTimeMillis,
            endTimeMillis = System.currentTimeMillis(),
            liveTranscript = accumulatedLiveText,
            selectedSttModel = selectedSttModel,
            activeGoogleError = activeGoogleError,
            existingSegmentId = checkpointSegmentId
        )
    }
}
