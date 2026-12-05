package com.madhumangal.plugins.stt.android

import android.app.Application
import android.speech.RecognizerIntent
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.stt.AudioStreamConfig
import com.madhumangal.core.pluginapi.stt.SttCapability
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AndroidSpeechSttPluginTest {

    private val appContext: Application
        get() = RuntimeEnvironment.getApplication()

    @Test
    fun `metadata and transcribeFile contract match LIVE_ONLY spec`() = runTest {
        val plugin = AndroidSpeechSttPlugin(appContext)
        assertEquals("google_speech", plugin.pluginId)
        assertEquals(SttCapability.LIVE_ONLY, plugin.capability)
        assertEquals(setOf("hi-IN", "en-IN", "hi-Latn", "en-US"), plugin.supportedLanguages)

        val fileResult = plugin.transcribeFile("/tmp/sample.wav", AudioStreamConfig())
        assertTrue(fileResult.isFailure)
        assertTrue(fileResult.exceptionOrNull() is UnsupportedOperationException)
    }

    @Test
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

    @Test
    fun `healthCheck returns Unavailable when RECORD_AUDIO permission is missing`() = runTest {
        val plugin = AndroidSpeechSttPlugin(appContext)
        val health = plugin.healthCheck()
        assertFalse(health is PluginHealth.Healthy)
    }
}
