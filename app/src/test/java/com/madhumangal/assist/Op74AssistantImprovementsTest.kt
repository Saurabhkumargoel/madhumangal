package com.madhumangal.assist

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.madhumangal.audio.AppLaunchTarget
import com.madhumangal.audio.VoiceAppLaunchHelper
import com.madhumangal.audio.VoiceAssistantManager
import com.madhumangal.audio.VoiceAssistantQueryHelpers
import com.madhumangal.core.audio.AudioRecordingState
import com.madhumangal.data.PreferencesRepository
import com.madhumangal.data.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Op74AssistantImprovementsTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        AudioRecordingState.isRunning.value = false
        AudioRecordingState.isMicMuted.value = false
    }

    @Test(timeout = 15_000)
    fun `default OCR engine is wired and extracts text from synthetic bitmap`() {
        assertNotNull(ScreenQrOcrProcessor.optionalLocalOcrExtractor)
        val bitmap = renderWordBitmap("OK", scale = 4)
        val result = ScreenQrOcrProcessor.process(
            bitmap = bitmap,
            readingMode = ScreenReadingMode.PIXEL_OCR
        )
        bitmap.recycle()
        assertTrue(result.ocrEngineAvailable)
        assertTrue(result.textBlocks.isNotEmpty())
        assertTrue(result.textBlocks.any { it.text.contains("OK") })
    }

    @Test(timeout = 15_000)
    fun `open app and open madhumangal resolve to Self while named apps resolve to NamedApp`() {
        assertEquals(AppLaunchTarget.Self, VoiceAppLaunchHelper.parseAppLaunchTarget("open app", "Madhu"))
        assertEquals(AppLaunchTarget.Self, VoiceAppLaunchHelper.parseAppLaunchTarget("open madhumangal", "Madhu"))
        assertEquals(AppLaunchTarget.Self, VoiceAppLaunchHelper.parseAppLaunchTarget("open Nova", "Nova"))
        assertEquals(
            AppLaunchTarget.NamedApp("WhatsApp"),
            VoiceAppLaunchHelper.parseAppLaunchTarget("open WhatsApp", "Madhu")
        )
    }

    @Test(timeout = 15_000)
    fun `interrupt button and barge-in cancel AI thinking and keep listening active`() {
        var interrupted = false
        val overlay = VoiceInteractionSessionOverlay.build(
            context = context,
            initialTitle = "Assistant",
            onClose = {},
            onInterruptAi = { interrupted = true },
            onScreenCapture = {},
            onScreenRecord = {},
            onOpenApp = {}
        )
        overlay.updateStatus(true, true, false, isBotSpeaking = false, isAiThinking = false, isSpeechDetected = false)
        assertFalse(overlay.interruptButton.isEnabled)

        overlay.updateStatus(true, true, false, isBotSpeaking = false, isAiThinking = true, isSpeechDetected = false)
        assertTrue(overlay.interruptButton.isEnabled)
        overlay.interruptButton.performClick()
        assertTrue(interrupted)

        val manager = VoiceAssistantManager(context, PreferencesRepository(context), clockMs = { 5_000L })
        manager.setPreferencesForTest(UserPreferences(botInterruptionNoiseGateDb = -20))
        var lateReplyCalled = false
        manager.setDelegate(object : VoiceAssistantManager.AssistantDelegate {
            override fun onAskAi(query: String, onResponse: (String) -> Unit) {
                manager.interruptAi()
                onResponse("late response")
                lateReplyCalled = manager.lastAiResponse.value == "late response"
            }
            override fun onCreateReminder(title: String, dueText: String) = Unit
            override fun onToggleRecording() = Unit
        })
        manager.handleQueryText("explain quantum physics")
        assertFalse(manager.isAiThinking.value)
        assertFalse(lateReplyCalled)
    }

    @Test(timeout = 15_000)
    fun `customisable wake greeting defaults to kahiye and supports standard and custom modes`() {
        val defaultPrefs = UserPreferences()
        assertEquals(UserPreferences.GREETING_MODE_KAHIYE, defaultPrefs.wakeGreetingMode)
        assertEquals("Kahiye", VoiceAssistantQueryHelpers.buildListeningAck(defaultPrefs))

        val standardEn = defaultPrefs.copy(wakeGreetingMode = UserPreferences.GREETING_MODE_STANDARD, aiLanguage = "en")
        assertTrue(VoiceAssistantQueryHelpers.buildListeningAck(standardEn).contains("listening"))

        val custom = defaultPrefs.copy(
            wakeGreetingMode = UserPreferences.GREETING_MODE_CUSTOM,
            customWakeGreeting = "Ji boliye"
        )
        assertEquals("Ji boliye", VoiceAssistantQueryHelpers.buildListeningAck(custom))
    }

    private fun renderWordBitmap(word: String, scale: Int): Bitmap {
        val charW = LocalOcrGlyphTemplates.GRID_W * scale
        val charH = LocalOcrGlyphTemplates.GRID_H * scale
        val gap = 4 * scale
        val pad = 8 * scale
        val totalW = pad * 2 + word.length * charW + (word.length - 1) * gap
        val totalH = pad * 2 + charH
        val bmp = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        word.forEachIndexed { idx, ch ->
            val rows = LocalOcrGlyphTemplates.rowsFor(ch) ?: return@forEachIndexed
            val baseX = pad + idx * (charW + gap)
            for (gy in 0 until LocalOcrGlyphTemplates.GRID_H) {
                for (gx in 0 until LocalOcrGlyphTemplates.GRID_W) {
                    val on = ((rows[gy] shr (LocalOcrGlyphTemplates.GRID_W - 1 - gx)) and 1) == 1
                    if (on) {
                        for (dy in 0 until scale) {
                            for (dx in 0 until scale) {
                                bmp.setPixel(baseX + gx * scale + dx, pad + gy * scale + dy, Color.BLACK)
                            }
                        }
                    }
                }
            }
        }
        return bmp
    }
}
