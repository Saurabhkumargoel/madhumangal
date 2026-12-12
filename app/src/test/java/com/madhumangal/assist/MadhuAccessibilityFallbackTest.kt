package com.madhumangal.assist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MadhuAccessibilityFallbackTest {

    private class FakeAccessibilityFallbackBackend(
        var assistFrame: CapturedBitmapFrame<String>? = null,
        var accessibilityActive: Boolean = false,
        var accessibilityEnabled: Boolean = accessibilityActive,
        var accessibilityResult: DualScreenScanResult? = null,
        var shizukuAvailable: Boolean = false,
        var shizukuFrame: CapturedBitmapFrame<String>? = null,
        var mediaProjectionCanLaunch: Boolean = false
    ) : ScreenCaptureBackend<String> {
        val callSequence = mutableListOf<String>()
        val recycledFrames = mutableListOf<String>()
        var failurePromptCount = 0

        override fun consumeAssistScreenshot(): CapturedBitmapFrame<String>? {
            callSequence += "assist_screenshot"
            return assistFrame
        }

        override fun isAccessibilityServiceActive(): Boolean {
            callSequence += "accessibility_check"
            return accessibilityActive
        }

        override fun isAccessibilityPermissionEnabled(): Boolean = accessibilityEnabled

        override fun captureViaAccessibility(
            assistTextBlocks: List<DetectedTextBlock>,
            readingMode: ScreenReadingMode
        ): DualScreenScanResult? {
            callSequence += "accessibility_capture"
            return accessibilityResult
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
            return mediaProjectionCanLaunch
        }

        override fun processBitmapWithAssistText(
            frame: CapturedBitmapFrame<String>,
            assistTextBlocks: List<DetectedTextBlock>,
            captureBackend: String,
            readingMode: ScreenReadingMode
        ): DualScreenScanResult {
            callSequence += "process:$captureBackend"
            return DualScreenScanResult(
                textBlocks = assistTextBlocks + DetectedTextBlock(
                    text = "OCR:${frame.bitmap}",
                    bounds = ScreenBox(10f, 100f, 400f, 160f),
                    source = TextBlockSource.LOCAL_OCR
                ),
                sourceWidth = frame.width,
                sourceHeight = frame.height,
                captureBackend = captureBackend,
                readingMode = readingMode
            )
        }

        override fun onCaptureFailedWithoutAccessibility() {
            failurePromptCount++
        }

        override fun recycleFrame(frame: CapturedBitmapFrame<String>) {
            recycledFrames += frame.bitmap
        }
    }

    @Test(timeout = 15_000)
    fun `tries VoiceInteractionSession screenshot BEFORE Accessibility even when Accessibility is active`() {
        val backend = FakeAccessibilityFallbackBackend(
            assistFrame = CapturedBitmapFrame("assist_bmp", 1080, 2400, isNonBlank = true),
            accessibilityActive = true,
            accessibilityResult = DualScreenScanResult(
                textBlocks = listOf(DetectedTextBlock("A11y Text", ScreenBox(0f, 0f, 100f, 40f), TextBlockSource.ACCESSIBILITY))
            ),
            shizukuAvailable = true
        )

        val outcome = ScreenCaptureFallbackChain(backend).execute()

        assertNotNull(outcome)
        assertEquals(CaptureLayerSource.VOICE_INTERACTION_SCREENSHOT, outcome!!.source)
        assertEquals(listOf("assist_screenshot", "process:voice_session_screenshot"), backend.callSequence)
        assertEquals(0, backend.failurePromptCount)
    }

    @Test(timeout = 15_000)
    fun `uses MadhuAccessibilityService second when VoiceInteraction screenshot is null or blank`() {
        val a11yResult = DualScreenScanResult(
            textBlocks = listOf(
                DetectedTextBlock("App info", ScreenBox(24f, 48f, 300f, 96f), TextBlockSource.ACCESSIBILITY)
            ),
            sourceWidth = 1080,
            sourceHeight = 2400,
            captureBackend = ScreenCaptureFallbackChain.BACKEND_ACCESSIBILITY_SERVICE
        )
        val backend = FakeAccessibilityFallbackBackend(
            assistFrame = CapturedBitmapFrame("blank_frame", 1080, 2400, isNonBlank = false),
            accessibilityActive = true,
            accessibilityResult = a11yResult,
            shizukuAvailable = true,
            shizukuFrame = CapturedBitmapFrame("shizuku_bmp", 1080, 2400, isNonBlank = true)
        )

        val outcome = ScreenCaptureFallbackChain(backend).execute()

        assertNotNull(outcome)
        assertEquals(CaptureLayerSource.ACCESSIBILITY_SERVICE, outcome!!.source)
        assertFalse(outcome.launchedMediaProjection)
        assertEquals(
            listOf("assist_screenshot", "accessibility_check", "accessibility_capture"),
            backend.callSequence
        )
        assertTrue("blank_frame" in backend.recycledFrames)
    }

    @Test(timeout = 15_000)
    fun `falls back from Accessibility to Shizuku then translucent MediaProjection in exact order`() {
        val shizukuBackend = FakeAccessibilityFallbackBackend(
            assistFrame = null,
            accessibilityActive = true,
            accessibilityResult = DualScreenScanResult(),
            shizukuAvailable = true,
            shizukuFrame = CapturedBitmapFrame("shizuku_ok", 1080, 2400, isNonBlank = true),
            mediaProjectionCanLaunch = true
        )

        val shizukuOutcome = ScreenCaptureFallbackChain(shizukuBackend).execute()
        assertEquals(CaptureLayerSource.SHIZUKU_SCREENCAP, shizukuOutcome!!.source)
        assertEquals(
            listOf(
                "assist_screenshot",
                "accessibility_check",
                "accessibility_capture",
                "shizuku_check",
                "shizuku_screencap",
                "process:shizuku_screencap"
            ),
            shizukuBackend.callSequence
        )

        val mpBackend = FakeAccessibilityFallbackBackend(
            assistFrame = null,
            accessibilityActive = false,
            shizukuAvailable = false,
            mediaProjectionCanLaunch = true
        )
        val mpOutcome = ScreenCaptureFallbackChain(mpBackend).execute()
        assertEquals(CaptureLayerSource.TRANSLUCENT_MEDIA_PROJECTION, mpOutcome!!.source)
        assertTrue(mpOutcome.launchedMediaProjection)
        assertEquals(
            listOf("assist_screenshot", "accessibility_check", "shizuku_check", "translucent_mediaprojection"),
            mpBackend.callSequence
        )
    }

    @Test(timeout = 15_000)
    fun `prompts Accessibility permission ONLY when all layers fail and Accessibility is OFF`() {
        val a11yOffBackend = FakeAccessibilityFallbackBackend(
            assistFrame = null,
            accessibilityActive = false,
            accessibilityEnabled = false,
            shizukuAvailable = false,
            mediaProjectionCanLaunch = false
        )
        assertNull(ScreenCaptureFallbackChain(a11yOffBackend).execute())
        assertEquals(1, a11yOffBackend.failurePromptCount)

        val a11yOnBackend = FakeAccessibilityFallbackBackend(
            assistFrame = null,
            accessibilityActive = false,
            accessibilityEnabled = true,
            shizukuAvailable = false,
            mediaProjectionCanLaunch = false
        )
        assertNull(ScreenCaptureFallbackChain(a11yOnBackend).execute())
        assertEquals(0, a11yOnBackend.failurePromptCount)
    }

    @Test(timeout = 15_000)
    fun `resolveFailureToastMessage returns exact Accessibility prompt when OFF`() {
        val expectedToast =
            "Could not read this screen automatically. Enable Madhu Accessibility permission to read protected screens."
        assertEquals(
            expectedToast,
            ScreenCaptureFallbackChain.resolveFailureToastMessage(accessibilityEnabled = false, isHindi = false)
        )
        assertEquals(
            expectedToast,
            ScreenCaptureFallbackChain.resolveFailureToastMessage(accessibilityEnabled = false, isHindi = true)
        )
        assertEquals(
            "No QR codes or readable text detected on screen.",
            ScreenCaptureFallbackChain.resolveFailureToastMessage(accessibilityEnabled = true, isHindi = false)
        )
    }
}
