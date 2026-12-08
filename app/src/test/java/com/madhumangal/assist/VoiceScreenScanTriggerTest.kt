package com.madhumangal.assist

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.madhumangal.audio.VoiceAssistantManager
import com.madhumangal.core.audio.AudioRecordingState
import com.madhumangal.core.audio.LiveTranscriptBus
import com.madhumangal.data.PreferencesRepository
import com.madhumangal.data.UserPreferences
import org.junit.After
import org.junit.Assert.assertEquals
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
class VoiceScreenScanTriggerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        AudioRecordingState.reset()
        LiveTranscriptBus.reset()
    }

    @After
    fun tearDown() {
        LiveTranscriptBus.reset()
        AudioRecordingState.reset()
    }

    @Test(timeout = 15_000)
    fun `voice commands in English, Hinglish, and Hindi activate Assistant Mode and trigger screen scan hands-free`() {
        var nowMs = 50_000L
        val manager = VoiceAssistantManager(context, PreferencesRepository(context), clockMs = { nowMs })
        manager.setPreferencesForTest(UserPreferences(customBotName = "Madhu", appLanguage = "en", aiLanguage = "en"))

        val triggeredIntents = mutableListOf<ScreenScanIntent>()
        manager.screenScanTriggerForTest = { triggeredIntents.add(it) }

        AudioRecordingState.isRunning.value = true
        manager.onRecordingSessionStarted()
        manager.setBotListeningSessionActive(false)

        assertTrue(manager.processTranscriptIfAllowed("Madhu read screen", isRecording = true))
        assertTrue(manager.isBotListeningSessionActive.value)
        assertTrue(manager.isWaitingForFollowUpQuery.value)
        assertEquals(1, triggeredIntents.size)
        assertEquals(ScreenScanAction.READ_AND_OVERLAY, triggeredIntents[0].action)
        assertTrue(triggeredIntents[0].shouldSpeakSummary)

        nowMs += 4_000L
        assertTrue(manager.processTranscriptIfAllowed("Madhu screen scan karo", isRecording = true))
        assertEquals(2, triggeredIntents.size)
        assertEquals(ScreenScanAction.SCAN_AND_OVERLAY, triggeredIntents[1].action)

        nowMs += 4_000L
        assertTrue(manager.processTranscriptIfAllowed("मधु स्क्रीन पढ़ो", isRecording = true))
        assertEquals(3, triggeredIntents.size)
        assertEquals(ScreenScanAction.READ_AND_OVERLAY, triggeredIntents[2].action)
    }

    @Test(timeout = 15_000)
    fun `single pass processor decodes real ZXing QR bitmap with bounds while keeping screen text blocks`() {
        val payload = "https://github.com/madhumangal/foss"
        val qrBitmap = renderQrOnWhiteCanvas(payload = payload, canvasWidth = 600, canvasHeight = 900, qrOffsetX = 150, qrOffsetY = 120, qrSize = 260)
        val screenTexts = listOf(
            DetectedTextBlock(
                text = "Open Source Assistant",
                bounds = ScreenBox(80f, 520f, 520f, 600f),
                source = TextBlockSource.ACCESSIBILITY
            )
        )

        val result = ScreenQrOcrProcessor.process(
            bitmap = qrBitmap,
            structuredTextBlocks = screenTexts,
            targetWidth = 1080,
            targetHeight = 1620,
            captureBackend = "robolectric_dual_test"
        )
        qrBitmap.recycle()

        assertEquals(1, result.qrCodes.size)
        assertEquals(payload, result.qrCodes[0].payload)
        assertTrue(result.qrCodes[0].isUrl)
        assertNotNull(result.qrCodes[0].bounds)
        // Scaled from 600x900 to 1080x1620 (1.8x)
        assertTrue(result.qrCodes[0].bounds.left >= 180f)
        assertTrue(result.qrCodes[0].bounds.right <= 850f)

        assertEquals(1, result.textBlocks.size)
        assertEquals("Open Source Assistant", result.textBlocks[0].text)
    }

    private fun renderQrOnWhiteCanvas(
        payload: String,
        canvasWidth: Int,
        canvasHeight: Int,
        qrOffsetX: Int,
        qrOffsetY: Int,
        qrSize: Int
    ): Bitmap {
        val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, qrSize, qrSize)
        val bitmap = Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        for (x in 0 until qrSize) {
            for (y in 0 until qrSize) {
                if (matrix.get(x, y)) {
                    bitmap.setPixel(qrOffsetX + x, qrOffsetY + y, Color.BLACK)
                }
            }
        }
        return bitmap
    }
}
