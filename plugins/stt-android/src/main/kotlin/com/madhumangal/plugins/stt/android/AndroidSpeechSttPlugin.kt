package com.madhumangal.plugins.stt.android

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.madhumangal.core.audio.AudioRecordingState
import com.madhumangal.core.audio.DiagnosticLogBridge
import com.madhumangal.core.pluginapi.PluginCategory
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.stt.AudioStreamConfig
import com.madhumangal.core.pluginapi.stt.SttCapability
import com.madhumangal.core.pluginapi.stt.SttPlugin
import com.madhumangal.core.pluginapi.stt.TranscriptChunk
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Live-only [SttPlugin] wrapping Android's native [SpeechRecognizer] with hybrid
 * Hindi/English/Hinglish language detection extras dispatched on the main Looper.
 */
@Singleton
class AndroidSpeechSttPlugin @Inject constructor(
    @param:ApplicationContext private val context: Context
) : SttPlugin {

    override val pluginId: String = PLUGIN_ID
    override val displayName: String = "Google Speech Recognizer"
    override val category: PluginCategory = PluginCategory.STT
    override val capability: SttCapability = SttCapability.LIVE_ONLY
    override val supportedLanguages: Set<String> = setOf("hi-IN", "en-IN", "hi-Latn", "en-US")

    private val mainHandler = Handler(Looper.getMainLooper())

    override suspend fun healthCheck(): PluginHealth {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            return PluginHealth.Unavailable(
                reason = "Android SpeechRecognizer service is unavailable on this device",
                actionRequired = "Enable Google Speech Services in system settings"
            )
        }
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPermission) {
            return PluginHealth.Unavailable(
                reason = "Microphone permission (RECORD_AUDIO) is not granted",
                actionRequired = "Grant microphone permission"
            )
        }
        return PluginHealth.Healthy
    }

    override suspend fun transcribeFile(
        audioFilePath: String,
        config: AudioStreamConfig
    ): Result<List<TranscriptChunk>> = Result.failure(
        UnsupportedOperationException("Android SpeechRecognizer supports live mic streaming only")
    )

    override fun streamLive(
        audioFrames: Flow<ByteArray>,
        config: AudioStreamConfig
    ): Flow<TranscriptChunk> = callbackFlow {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            val msg = "SpeechRecognizer service unavailable on device"
            DiagnosticLogBridge.e(TAG, msg)
            AudioRecordingState.liveSttError.value = msg
            close(IllegalStateException(msg))
            return@callbackFlow
        }

        val active = AtomicBoolean(true)
        val micContentionHits = AtomicInteger(0)
        var recognizer: SpeechRecognizer? = null
        var activeLanguage = resolveLanguageTag(config.languageTag)
        var hasFallenBackLanguage = false
        val sessionStartMs = System.currentTimeMillis()
        var utteranceStartOffsetMs = 0L

        fun restartListening(delayMs: Long, recreate: Boolean) {
            mainHandler.postDelayed({
                if (!active.get()) return@postDelayed
                if (recreate) {
                    try {
                        recognizer?.cancel()
                        recognizer?.destroy()
                    } catch (_: Throwable) {
                    }
                    recognizer = null
                }
                val current = recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also { created ->
                    recognizer = created
                }
                try {
                    current.startListening(buildRecognizerIntent(activeLanguage))
                } catch (t: Throwable) {
                    DiagnosticLogBridge.e(TAG, "SpeechRecognizer restartListening failed: ${t.message}", t)
                    try {
                        current.destroy()
                    } catch (_: Throwable) {
                    }
                    recognizer = null
                }
            }, delayMs)
        }

        val listener = object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                DiagnosticLogBridge.i(TAG, "onReadyForSpeech (lang=$activeLanguage)")
            }

            override fun onBeginningOfSpeech() {
                utteranceStartOffsetMs = (System.currentTimeMillis() - sessionStartMs).coerceAtLeast(0L)
                DiagnosticLogBridge.i(TAG, "onBeginningOfSpeech (offsetMs=$utteranceStartOffsetMs, lang=$activeLanguage)")
            }

            override fun onRmsChanged(rmsdB: Float) {}

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                DiagnosticLogBridge.d(TAG, "onEndOfSpeech (lang=$activeLanguage)")
            }

            override fun onError(error: Int) {
                if (!active.get()) return
                val (codeName, detail) = mapErrorCodeToName(error)
                val audioRecordActive = AudioRecordingState.isRunning.value

                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        micContentionHits.set(0)
                        DiagnosticLogBridge.d(TAG, "onError($error): $codeName — $detail")
                        restartListening(delayMs = 150L, recreate = false)
                    }
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        val msg = "onError($error): $codeName — $detail"
                        DiagnosticLogBridge.e(TAG, msg)
                        AudioRecordingState.liveSttError.value = "ERROR: $codeName ($detail)"
                        AudioRecordingState.statusMessage.value = "ERROR: Missing Permission"
                        active.set(false)
                        close(SecurityException(msg))
                    }
                    ERROR_LANGUAGE_NOT_SUPPORTED, ERROR_LANGUAGE_UNAVAILABLE -> {
                        DiagnosticLogBridge.e(TAG, "onError($error): $codeName — $detail (lang=$activeLanguage)")
                        if (!hasFallenBackLanguage && activeLanguage.startsWith("hi", ignoreCase = true)) {
                            hasFallenBackLanguage = true
                            activeLanguage = "en-IN"
                            DiagnosticLogBridge.w(TAG, "Falling back Google Speech language to $activeLanguage")
                            restartListening(delayMs = 300L, recreate = true)
                        } else {
                            AudioRecordingState.liveSttError.value = "Google Speech error ($codeName): $detail"
                            restartListening(delayMs = 4000L, recreate = true)
                        }
                    }
                    SpeechRecognizer.ERROR_AUDIO, SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                        val hits = micContentionHits.incrementAndGet()
                        val contentionHint = if (audioRecordActive) {
                            "Mic held by AudioRecord on Android 14 (hits=$hits). Switch to Vosk offline STT for concurrent recording."
                        } else {
                            "$detail (hits=$hits)"
                        }
                        DiagnosticLogBridge.e(TAG, "onError($error): $codeName — $contentionHint")
                        AudioRecordingState.liveSttError.value = "Google Speech $codeName: $contentionHint"
                        AudioRecordingState.statusMessage.value = "ERROR: Google Speech $codeName"
                        if (hits >= MAX_MIC_CONTENTION_RETRIES && audioRecordActive) {
                            DiagnosticLogBridge.e(
                                TAG,
                                "Stopping Google Speech retry loop after $hits mic-contention errors ($codeName); audio capture continues for offline decoding."
                            )
                            active.set(false)
                            close(IllegalStateException("Google Speech blocked by Android 14 mic contention ($codeName)"))
                        } else {
                            val delay = if (error == SpeechRecognizer.ERROR_AUDIO) 600L else 900L
                            restartListening(delayMs = delay, recreate = error == SpeechRecognizer.ERROR_AUDIO)
                        }
                    }
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, ERROR_SERVER_DISCONNECTED -> {
                        DiagnosticLogBridge.w(TAG, "onError($error): $codeName — $detail")
                        AudioRecordingState.liveSttError.value = "Google Speech network issue ($codeName)"
                        restartListening(delayMs = 3000L, recreate = false)
                    }
                    SpeechRecognizer.ERROR_CLIENT -> {
                        DiagnosticLogBridge.e(TAG, "onError($error): $codeName — $detail")
                        restartListening(delayMs = 300L, recreate = true)
                    }
                    else -> {
                        DiagnosticLogBridge.e(TAG, "onError($error): $codeName — $detail")
                        AudioRecordingState.liveSttError.value = "Google Speech error ($codeName): $detail"
                        restartListening(delayMs = 500L, recreate = false)
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                micContentionHits.set(0)
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = matches?.firstOrNull()?.trim().orEmpty()
                val scores = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                val confidence = scores?.firstOrNull()?.takeIf { it in 0f..1f } ?: 0.90f
                val endOffsetMs = (System.currentTimeMillis() - sessionStartMs)
                    .coerceAtLeast(utteranceStartOffsetMs + 1L)

                DiagnosticLogBridge.i(
                    TAG,
                    "onResults: finalLength=${text.length}, matches=${matches?.size ?: 0}, confidence=$confidence, lang=$activeLanguage"
                )
                if (text.isNotBlank()) {
                    AudioRecordingState.liveSttError.value = null
                    trySend(
                        TranscriptChunk(
                            text = text,
                            startMs = utteranceStartOffsetMs,
                            endMs = endOffsetMs,
                            isFinal = true,
                            confidence = confidence,
                            languageTag = activeLanguage
                        )
                    )
                }
                utteranceStartOffsetMs = endOffsetMs
                if (active.get()) {
                    restartListening(delayMs = 100L, recreate = false)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                micContentionHits.set(0)
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val partial = matches?.firstOrNull()?.trim().orEmpty()
                val wordCount = if (partial.isBlank()) 0 else partial.split(WHITESPACE_REGEX).count { it.isNotBlank() }
                DiagnosticLogBridge.d(
                    TAG,
                    "onPartialResults: words=$wordCount, chars=${partial.length}, lang=$activeLanguage"
                )
                if (partial.isNotBlank()) {
                    AudioRecordingState.liveSttError.value = null
                    val nowOffsetMs = (System.currentTimeMillis() - sessionStartMs)
                        .coerceAtLeast(utteranceStartOffsetMs + 1L)
                    trySend(
                        TranscriptChunk(
                            text = partial,
                            startMs = utteranceStartOffsetMs,
                            endMs = nowOffsetMs,
                            isFinal = false,
                            confidence = 0.55f,
                            languageTag = activeLanguage
                        )
                    )
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        }

        mainHandler.post {
            if (!active.get()) return@post
            try {
                val instance = SpeechRecognizer.createSpeechRecognizer(context).apply {
                    setRecognitionListener(listener)
                }
                recognizer = instance
                DiagnosticLogBridge.i(TAG, "Starting SpeechRecognizer.startListening(lang=$activeLanguage)")
                instance.startListening(buildRecognizerIntent(activeLanguage))
            } catch (t: Throwable) {
                DiagnosticLogBridge.e(TAG, "Failed creating/starting SpeechRecognizer: ${t.message}", t)
                AudioRecordingState.liveSttError.value = "Failed starting Google Speech: ${t.message}"
                active.set(false)
                close(t)
            }
        }

        awaitClose {
            active.set(false)
            mainHandler.removeCallbacksAndMessages(null)
            mainHandler.post {
                try {
                    recognizer?.stopListening()
                    recognizer?.cancel()
                    recognizer?.destroy()
                } catch (_: Throwable) {
                } finally {
                    recognizer = null
                }
            }
        }
    }

    internal fun buildRecognizerIntent(languageTag: String): Intent {
        val resolvedLang = resolveLanguageTag(languageTag)
        val additionalLangs = when (resolvedLang) {
            "hi-IN" -> arrayOf("en-IN", "hi-Latn", "en-US")
            "en-IN" -> arrayOf("hi-IN", "hi-Latn", "en-US")
            "hi-Latn" -> arrayOf("hi-IN", "en-IN", "en-US")
            else -> ALLOWED_DETECTION_LANGUAGES
        }
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, resolvedLang)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, resolvedLang)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(EXTRA_ADDITIONAL_LANGUAGES, additionalLangs)
            putExtra(EXTRA_ENABLE_LANGUAGE_DETECTION, true)
            putExtra(EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES, ALLOWED_DETECTION_LANGUAGES)
            putExtra(EXTRA_LANGUAGE_SWITCH_INITIAL_ACTIVE_DURATION_TIME_MILLIS, 15_000L)
            putExtra(EXTRA_DICTATION_MODE, true)
            putExtra(EXTRA_PREFER_OFFLINE, false)
        }
    }

    internal fun resolveLanguageTag(rawLanguage: String): String {
        val clean = rawLanguage.trim()
        return when {
            clean.equals("hi", ignoreCase = true) ||
                clean.equals("hin", ignoreCase = true) ||
                clean.equals("hi-IN", ignoreCase = true) -> "hi-IN"
            clean.equals("en", ignoreCase = true) ||
                clean.equals("eng", ignoreCase = true) ||
                clean.equals("en-IN", ignoreCase = true) -> "en-IN"
            clean.equals("hi-Latn", ignoreCase = true) -> "hi-Latn"
            clean.equals("en-US", ignoreCase = true) -> "en-US"
            clean.equals("hinglish", ignoreCase = true) ||
                clean.equals("hybrid", ignoreCase = true) ||
                clean.equals("auto", ignoreCase = true) ||
                clean.isBlank() -> "hi-IN"
            else -> clean
        }
    }

    companion object {
        const val PLUGIN_ID = "google_speech"
        private const val TAG = "STT"
        private const val MAX_MIC_CONTENTION_RETRIES = 3
        private val WHITESPACE_REGEX = Regex("\\s+")

        const val EXTRA_ADDITIONAL_LANGUAGES = "android.speech.extra.ADDITIONAL_LANGUAGES"
        const val EXTRA_ENABLE_LANGUAGE_DETECTION = "android.speech.extra.ENABLE_LANGUAGE_DETECTION"
        const val EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES = "android.speech.extra.LANGUAGE_DETECTION_ALLOWED_LANGUAGES"
        const val EXTRA_LANGUAGE_SWITCH_INITIAL_ACTIVE_DURATION_TIME_MILLIS =
            "android.speech.extra.LANGUAGE_SWITCH_INITIAL_ACTIVE_DURATION_TIME_MILLIS"
        const val EXTRA_DICTATION_MODE = "android.speech.extra.DICTATION_MODE"
        const val EXTRA_PREFER_OFFLINE = "android.speech.extra.PREFER_OFFLINE"

        val ALLOWED_DETECTION_LANGUAGES = arrayOf("hi-IN", "en-IN", "hi-Latn", "en-US")

        private const val ERROR_TOO_MANY_REQUESTS = 10
        private const val ERROR_SERVER_DISCONNECTED = 11
        private const val ERROR_LANGUAGE_NOT_SUPPORTED = 12
        private const val ERROR_LANGUAGE_UNAVAILABLE = 13
        private const val ERROR_CANNOT_CHECK_SUPPORT = 14
        private const val ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS = 15

        /** Maps any Android [SpeechRecognizer] error code to `(ERROR_CONSTANT, humanReadableDescription)`. */
        fun mapErrorCodeToName(error: Int): Pair<String, String> = when (error) {
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                "ERROR_NETWORK_TIMEOUT" to "Network operation timed out"
            SpeechRecognizer.ERROR_NETWORK ->
                "ERROR_NETWORK" to "Network error or no internet connection"
            SpeechRecognizer.ERROR_AUDIO ->
                "ERROR_AUDIO" to "Audio recording error (microphone may be held by active AudioRecord)"
            SpeechRecognizer.ERROR_SERVER ->
                "ERROR_SERVER" to "Speech server returned an error"
            SpeechRecognizer.ERROR_CLIENT ->
                "ERROR_CLIENT" to "Client-side SpeechRecognizer error"
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                "ERROR_SPEECH_TIMEOUT" to "No speech input detected before timeout"
            SpeechRecognizer.ERROR_NO_MATCH ->
                "ERROR_NO_MATCH" to "No recognition match in utterance slice"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                "ERROR_RECOGNIZER_BUSY" to "Recognizer service busy (concurrent mic capture conflict)"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                "ERROR_INSUFFICIENT_PERMISSIONS" to "Missing RECORD_AUDIO permission"
            ERROR_TOO_MANY_REQUESTS ->
                "ERROR_TOO_MANY_REQUESTS" to "Too many recognition requests from client"
            ERROR_SERVER_DISCONNECTED ->
                "ERROR_SERVER_DISCONNECTED" to "Recognition server disconnected"
            ERROR_LANGUAGE_NOT_SUPPORTED ->
                "ERROR_LANGUAGE_NOT_SUPPORTED" to "Requested recognition language is not supported"
            ERROR_LANGUAGE_UNAVAILABLE ->
                "ERROR_LANGUAGE_UNAVAILABLE" to "Offline language pack not downloaded for requested language"
            ERROR_CANNOT_CHECK_SUPPORT ->
                "ERROR_CANNOT_CHECK_SUPPORT" to "Recognizer does not support language availability checks"
            ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS ->
                "ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS" to "Cannot listen to model download events"
            else ->
                "ERROR_UNKNOWN_$error" to "Unrecognized SpeechRecognizer error code ($error)"
        }
    }
}
