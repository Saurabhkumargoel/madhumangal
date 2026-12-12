package com.madhumangal.assist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenCaptureFallbackChainTest {

    private class FakeCaptureBackend(
        var assistFrame: CapturedBitmapFrame<String>? = null,
        var shizukuAvailable: Boolean = false,
        var shizukuFrame: CapturedBitmapFrame<String>? = null,
        var mediaProjectionCanLaunch: Boolean = true
    ) : ScreenCaptureBackend<String> {
        val callSequence = mutableListOf<String>()
        val recycledFrames = mutableListOf<String>()
        var lastMpAssistBlocks: List<DetectedTextBlock> = emptyList()

        override fun consumeAssistScreenshot(): CapturedBitmapFrame<String>? {
            callSequence += "assist_screenshot"
            return assistFrame
        }

        override fun isShizukuScreencapAvailable(): Boolean {
            callSequence += "shizuku_check"
            return shizukuAvailable
        }

        override fun captureViaShizukuScreencap(): CapturedBitmapFrame<String>? {
            callSequence += "shizuku_screencap"
            return shizukuFrame
        }

        override fun launchTranslucentMediaProjection(assistTextBlocks: List<DetectedTextBlock>): Boolean {
            callSequence += "translucent_mediaprojection"
            lastMpAssistBlocks = assistTextBlocks
            return mediaProjectionCanLaunch
        }

        override fun processBitmapWithAssistText(
            frame: CapturedBitmapFrame<String>,
            assistTextBlocks: List<DetectedTextBlock>,
            captureBackend: String,
            readingMode: ScreenReadingMode
        ): DualScreenScanResult {
            callSequence += "process:$captureBackend"
            val ocrBlock = DetectedTextBlock(
                text = "OCR:${frame.bitmap}",
                bounds = ScreenBox(10f, 100f, 500f, 160f),
                source = TextBlockSource.LOCAL_OCR
            )
            return DualScreenScanResult(
                qrCodes = listOf(DetectedQrCode("https://madhumangal.org", "QR_CODE", ScreenBox(20f, 200f, 180f, 360f))),
                textBlocks = ScreenCoordinateScaler.mergeHybridTextBlocks(assistTextBlocks, listOf(ocrBlock)),
                sourceWidth = frame.width,
                sourceHeight = frame.height,
                captureBackend = captureBackend,
                readingMode = readingMode
            )
        }

        override fun recycleFrame(frame: CapturedBitmapFrame<String>) {
            recycledFrames += frame.bitmap
        }
    }

    @Test(timeout = 15_000)
    fun `uses VoiceInteractionSession screenshot first and combines with AssistStructure text`() {
        val backend = FakeCaptureBackend(
            assistFrame = CapturedBitmapFrame("assist_bmp", 1080, 2400, isNonBlank = true),
            shizukuAvailable = true,
            shizukuFrame = CapturedBitmapFrame("shizuku_bmp", 1080, 2400, isNonBlank = true)
        )
        val assistBlocks = listOf(
            DetectedTextBlock("Assist Label", ScreenBox(10f, 20f, 300f, 60f), TextBlockSource.ASSIST_STRUCTURE)
        )

        val outcome = ScreenCaptureFallbackChain(backend).execute(assistTextBlocks = assistBlocks)

        assertNotNull(outcome)
        assertEquals(CaptureLayerSource.VOICE_INTERACTION_SCREENSHOT, outcome!!.source)
        assertFalse(outcome.launchedMediaProjection)
        assertEquals(listOf("assist_screenshot", "process:voice_session_screenshot"), backend.callSequence)
        assertTrue(outcome.result.textBlocks.any { it.text == "Assist Label" })
        assertTrue(outcome.result.textBlocks.any { it.text == "OCR:assist_bmp" })
        assertEquals(listOf("assist_bmp"), backend.recycledFrames)
    }

    @Test(timeout = 15_000)
    fun `app info null or blank screenshot falls back to Shizuku screencap without MediaProjection`() {
        val nullAssistBackend = FakeCaptureBackend(
            assistFrame = null,
            shizukuAvailable = true,
            shizukuFrame = CapturedBitmapFrame("app_info_shizuku", 1080, 2400, isNonBlank = true)
        )
        val assistBlocks = listOf(
            DetectedTextBlock("App info", ScreenBox(24f, 60f, 320f, 110f), TextBlockSource.ASSIST_STRUCTURE)
        )

        val outcome = ScreenCaptureFallbackChain(nullAssistBackend).execute(assistTextBlocks = assistBlocks)

        assertNotNull(outcome)
        assertEquals(CaptureLayerSource.SHIZUKU_SCREENCAP, outcome!!.source)
        assertFalse(outcome.launchedMediaProjection)
        assertEquals(
            listOf("assist_screenshot", "shizuku_check", "shizuku_screencap", "process:shizuku_screencap"),
            nullAssistBackend.callSequence
        )
        assertTrue(outcome.result.textBlocks.any { it.text == "App info" })
        assertTrue(outcome.result.textBlocks.any { it.text == "OCR:app_info_shizuku" })

        val blankAssistBackend = FakeCaptureBackend(
            assistFrame = CapturedBitmapFrame("blank_black", 1080, 2400, isNonBlank = false),
            shizukuAvailable = true,
            shizukuFrame = CapturedBitmapFrame("app_info_shizuku_2", 1080, 2400, isNonBlank = true)
        )
        val blankOutcome = ScreenCaptureFallbackChain(blankAssistBackend).execute()
        assertEquals(CaptureLayerSource.SHIZUKU_SCREENCAP, blankOutcome!!.source)
        assertTrue("blank_black" in blankAssistBackend.recycledFrames)
    }

    @Test(timeout = 15_000)
    fun `falls back to same-screen translucent MediaProjection only when screenshot and Shizuku are unavailable`() {
        val backend = FakeCaptureBackend(
            assistFrame = null,
            shizukuAvailable = false,
            mediaProjectionCanLaunch = true
        )
        val assistBlocks = listOf(
            DetectedTextBlock("Permissions", ScreenBox(20f, 200f, 300f, 260f), TextBlockSource.ASSIST_STRUCTURE)
        )

        val outcome = ScreenCaptureFallbackChain(backend).execute(assistTextBlocks = assistBlocks)

        assertNotNull(outcome)
        assertEquals(CaptureLayerSource.TRANSLUCENT_MEDIA_PROJECTION, outcome!!.source)
        assertTrue(outcome.launchedMediaProjection)
        assertEquals(
            listOf("assist_screenshot", "shizuku_check", "translucent_mediaprojection"),
            backend.callSequence
        )
        assertEquals(assistBlocks, backend.lastMpAssistBlocks)
    }
}
