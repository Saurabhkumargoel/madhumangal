package com.madhumangal.assist

import android.speech.RecognitionService
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSessionService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceInteractionConfigTest {

    @Test(timeout = 15_000)
    fun `assistant and recognition services extend required Android base classes`() {
        assertTrue(RecognitionService::class.java.isAssignableFrom(MadhumangalRecognitionService::class.java))
        assertTrue(VoiceInteractionService::class.java.isAssignableFrom(MadhumangalVoiceInteractionService::class.java))
        assertTrue(
            VoiceInteractionSessionService::class.java.isAssignableFrom(
                MadhumangalVoiceInteractionSessionService::class.java
            )
        )
    }

    @Test(timeout = 15_000)
    fun `buildPreviewSummary formats empty, QR, text, and dual results`() {
        assertEquals(
            "Ready for voice command or screen scan",
            MadhumangalVoiceInteractionSession.buildPreviewSummary(DualScreenScanResult())
        )

        val qrOnly = DualScreenScanResult(
            qrCodes = listOf(
                DetectedQrCode(
                    payload = "https://example.org/pay",
                    formatName = "QR_CODE",
                    bounds = ScreenBox(0f, 0f, 100f, 100f)
                )
            )
        )
        assertEquals(
            "QR detected: https://example.org/pay",
            MadhumangalVoiceInteractionSession.buildPreviewSummary(qrOnly)
        )

        val textOnly = DualScreenScanResult(
            textBlocks = listOf(
                DetectedTextBlock(
                    text = "Hello",
                    bounds = ScreenBox(0f, 0f, 50f, 20f),
                    source = TextBlockSource.ASSIST_STRUCTURE
                )
            )
        )
        assertEquals(
            "1 screen text block(s) ready",
            MadhumangalVoiceInteractionSession.buildPreviewSummary(textOnly)
        )

        val dual = qrOnly.copy(textBlocks = textOnly.textBlocks)
        assertEquals(
            "1 QR code(s) & 1 text block(s) ready",
            MadhumangalVoiceInteractionSession.buildPreviewSummary(dual)
        )
    }
}
