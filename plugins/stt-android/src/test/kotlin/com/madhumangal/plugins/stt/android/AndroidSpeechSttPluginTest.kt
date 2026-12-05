package com.madhumangal.plugins.stt.android

import android.app.Application
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.madhumangal.core.audio.AudioRecordingState
import com.madhumangal.core.audio.DiagnosticLogBridge
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.stt.AudioStreamConfig
import com.madhumangal.core.pluginapi.stt.SttCapability
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AndroidSpeechSttPluginTest {

    private val appContext: Application
        get() = RuntimeEnvironment.getApplication()

    @Test(timeout = 15_000)
    fun `metadata and transcribeFile contract match LIVE_ONLY spec`() = runTest {
        val plugin = AndroidSpeechSttPlugin(appContext)
        assertEquals("google_speech", plugin.pluginId)
        assertEquals(SttCapability.LIVE_ONLY, plugin.capability)
        assertEquals(setOf("hi-IN", "en-IN", "hi-Latn", "en-US"), plugin.supportedLanguages)

        val fileResult = plugin.transcribeFile("/tmp/sample.wav", AudioStreamConfig())
        assertTrue(fileResult.isFailure)
        assertTrue(fileResult.exceptionOrNull() is UnsupportedOperationException)
    }

    @Test(timeout = 15_000)
    fun `buildRecognizerIntent includes exact multilingual detection extras`() {
        val plugin = AndroidSpeechSttPlugin(appContext)
        val intent = plugin.buildRecognizerIntent("hi-IN")

        assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH, intent.action)
        assertEquals("hi-IN", intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertEquals(true, intent.getBooleanExtra("android.speech.extra.ENABLE_LANGUAGE_DETECTION", false))
        assertEquals(true, intent.getBooleanExtra("android.speech.extra.DICTATION_MODE", false))
        assertEquals(false, intent.getBooleanExtra("android.speech.extra.PREFER_OFFLINE", true))

        val allowed = intent.getStringArrayExtra("android.speech.extra.LANGUAGE_DETECTION_ALLOWED_LANGUAGES")
        assertArrayEquals(arrayOf("hi-IN", "en-IN", "hi-Latn", "en-US"), allowed)

        val additional = intent.getStringArrayExtra("android.speech.extra.ADDITIONAL_LANGUAGES")
        assertArrayEquals(arrayOf("en-IN", "hi-Latn", "en-US"), additional)
    }

    @Test(timeout = 15_000)
    fun `healthCheck returns Unavailable when RECORD_AUDIO permission is missing`() = runTest {
        val plugin = AndroidSpeechSttPlugin(appContext)
        val health = plugin.healthCheck()
        assertFalse(health is PluginHealth.Healthy)
    }

    @Test(timeout = 15_000)
    fun `mapErrorCodeToName maps all SpeechRecognizer error codes cleanly`() {
        val cases = mapOf(
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT to "ERROR_NETWORK_TIMEOUT",
            SpeechRecognizer.ERROR_NETWORK to "ERROR_NETWORK",
            SpeechRecognizer.ERROR_AUDIO to "ERROR_AUDIO",
            SpeechRecognizer.ERROR_SERVER to "ERROR_SERVER",
            SpeechRecognizer.ERROR_CLIENT to "ERROR_CLIENT",
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT to "ERROR_SPEECH_TIMEOUT",
            SpeechRecognizer.ERROR_NO_MATCH to "ERROR_NO_MATCH",
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY to "ERROR_RECOGNIZER_BUSY",
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS to "ERROR_INSUFFICIENT_PERMISSIONS",
            10 to "ERROR_TOO_MANY_REQUESTS",
            11 to "ERROR_SERVER_DISCONNECTED",
            12 to "ERROR_LANGUAGE_NOT_SUPPORTED",
            13 to "ERROR_LANGUAGE_UNAVAILABLE"
        )
        cases.forEach { (code, expectedName) ->
            val (name, description) = AndroidSpeechSttPlugin.mapErrorCodeToName(code)
            assertEquals(expectedName, name)
            assertTrue("Description for $code must be non-empty", description.isNotBlank())
        }
        val (unknownName, unknownDesc) = AndroidSpeechSttPlugin.mapErrorCodeToName(999)
        assertEquals("ERROR_UNKNOWN_999", unknownName)
        assertTrue(unknownDesc.isNotBlank())
    }

    @Test(timeout = 15_000)
    fun `streamLive reports non-empty failure and diagnostic log when recognizer unavailable`() = runTest {
        AudioRecordingState.reset()
        val capturedLogs = mutableListOf<Triple<String, String, String>>()
        DiagnosticLogBridge.registerSink { level, tag, msg, _ ->
            capturedLogs += Triple(level, tag, msg)
        }

        val plugin = AndroidSpeechSttPlugin(appContext)
        var failure: Throwable? = null
        try {
            plugin.streamLive(emptyFlow(), AudioStreamConfig(languageTag = "hi-IN")).toList()
        } catch (t: Throwable) {
            failure = t
        }

        assertNotNull("Unavailable recognizer must fail rather than silently returning blank", failure)
        assertTrue((failure?.message ?: "").isNotBlank())
        assertTrue(
            "Expected non-empty liveSttError banner or diagnostic ERROR log",
            !AudioRecordingState.liveSttError.value.isNullOrBlank() ||
                capturedLogs.any { it.first == "ERROR" && it.second == "STT" }
        )
    }
}
