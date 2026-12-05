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
            close(IllegalStateException("SpeechRecognizer service unavailable"))
            return@callbackFlow
        }

        val active = AtomicBoolean(true)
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
                } catch (_: Throwable) {
                    try {
                        current.destroy()
                    } catch (_: Throwable) {
                    }
                    recognizer = null
                }
            }, delayMs)
        }

        val listener = object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}

            override fun onBeginningOfSpeech() {
                utteranceStartOffsetMs = (System.currentTimeMillis() - sessionStartMs).coerceAtLeast(0L)
            }

            override fun onRmsChanged(rmsdB: Float) {}

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {}

            override fun onError(error: Int) {
                if (!active.get()) return
                when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        active.set(false)
                        close(SecurityException("Missing RECORD_AUDIO permission for SpeechRecognizer"))
                    }
                    ERROR_LANGUAGE_NOT_SUPPORTED, ERROR_LANGUAGE_UNAVAILABLE -> {
                        if (!hasFallenBackLanguage && activeLanguage.startsWith("hi", ignoreCase = true)) {
                            hasFallenBackLanguage = true
                            activeLanguage = "en-IN"
                            restartListening(delayMs = 300L, recreate = true)
                        } else {
                            restartListening(delayMs = 4000L, recreate = true)
                        }
                    }
                    SpeechRecognizer.ERROR_CLIENT, SpeechRecognizer.ERROR_AUDIO -> {
                        val delay = if (error == SpeechRecognizer.ERROR_AUDIO) 500L else 300L
                        restartListening(delayMs = delay, recreate = true)
                    }
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, ERROR_SERVER_DISCONNECTED -> {
                        restartListening(delayMs = 3000L, recreate = false)
                    }
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                        restartListening(delayMs = 800L, recreate = false)
                    }
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        restartListening(delayMs = 150L, recreate = false)
                    }
                    else -> {
                        restartListening(delayMs = 500L, recreate = false)
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = matches?.firstOrNull()?.trim().orEmpty()
                val scores = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                val confidence = scores?.firstOrNull()?.takeIf { it in 0f..1f } ?: 0.90f
                val endOffsetMs = (System.currentTimeMillis() - sessionStartMs)
                    .coerceAtLeast(utteranceStartOffsetMs + 1L)

                if (text.isNotBlank()) {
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
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val partial = matches?.firstOrNull()?.trim().orEmpty()
                if (partial.isNotBlank()) {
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
                instance.startListening(buildRecognizerIntent(activeLanguage))
            } catch (t: Throwable) {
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
        const val EXTRA_ADDITIONAL_LANGUAGES = "android.speech.extra.ADDITIONAL_LANGUAGES"
        const val EXTRA_ENABLE_LANGUAGE_DETECTION = "android.speech.extra.ENABLE_LANGUAGE_DETECTION"
        const val EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES = "android.speech.extra.LANGUAGE_DETECTION_ALLOWED_LANGUAGES"
        const val EXTRA_LANGUAGE_SWITCH_INITIAL_ACTIVE_DURATION_TIME_MILLIS =
            "android.speech.extra.LANGUAGE_SWITCH_INITIAL_ACTIVE_DURATION_TIME_MILLIS"
        const val EXTRA_DICTATION_MODE = "android.speech.extra.DICTATION_MODE"
        const val EXTRA_PREFER_OFFLINE = "android.speech.extra.PREFER_OFFLINE"

        val ALLOWED_DETECTION_LANGUAGES = arrayOf("hi-IN", "en-IN", "hi-Latn", "en-US")

        private const val ERROR_SERVER_DISCONNECTED = 11
        private const val ERROR_LANGUAGE_NOT_SUPPORTED = 12
        private const val ERROR_LANGUAGE_UNAVAILABLE = 13
    }
}
