package com.madhumangal.assist

import android.content.Context
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ScreenScanOverlayBackAndModeTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
    }

    @Test(timeout = 15_000)
    fun `overlay view dismisses cleanly on Back key without passing through`() {
        var closed = false
        val view = ScreenScanOverlayView(
            context = context,
            rawResult = DualScreenScanResult(),
            isHindi = false,
            accessibilityEnabled = true,
            onCopyText = {},
            onOpenLink = {},
            onSpeakText = {},
            onSpeakAll = {},
            onCopyAll = {},
            onOpenAccessibilitySettings = {},
            onScreenRecord = {},
            onClose = { closed = true }
        )

        val downHandled = view.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
        assertTrue(downHandled)
        assertFalse(closed)

        val upHandled = view.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
        assertTrue(upHandled)
        assertTrue(closed)
    }

    @Test(timeout = 15_000)
    fun `voice interaction overlay exposes Screen Capture, Screen Record, and Start Bubble buttons and dismisses on Back`() {
        var closed = false
        var captured = false
        var recorded = false
        var startedBubble = false
        val overlay = VoiceInteractionSessionOverlay.build(
            context = context,
            initialTitle = "Assistant",
            onClose = { closed = true },
            onScreenCapture = { captured = true },
            onScreenRecord = { recorded = true },
            onStartBubble = { startedBubble = true },
            onOpenApp = {}
        )

        val labels = collectTextViews(overlay.root).associateBy { it.text.toString() }
        assertTrue(labels.containsKey("Screen Capture"))
        assertTrue(labels.containsKey("Screen Record"))
        assertTrue(labels.containsKey("Start Bubble"))

        labels.getValue("Screen Capture").performClick()
        assertTrue(captured)

        labels.getValue("Screen Record").performClick()
        assertTrue(recorded)

        labels.getValue("Start Bubble").performClick()
        assertTrue(startedBubble)

        assertTrue(overlay.root.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK)))
        assertTrue(overlay.root.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)))
        assertTrue(closed)
    }

    @Test
    fun `screen scan intent defaults to AUTO and supports explicit capture modes`() {
        val defaultIntent = ScreenScanIntent(ScreenScanAction.READ_AND_OVERLAY, shouldSpeakSummary = true, prioritizeQr = false)
        assertEquals(ScreenScanCaptureMode.AUTO, defaultIntent.captureMode)

        val captureIntent = defaultIntent.copy(captureMode = ScreenScanCaptureMode.ACCESSIBILITY_ONLY)
        val recordIntent = defaultIntent.copy(captureMode = ScreenScanCaptureMode.MEDIA_PROJECTION_PIXEL)
        assertEquals(ScreenScanCaptureMode.ACCESSIBILITY_ONLY, captureIntent.captureMode)
        assertEquals(ScreenScanCaptureMode.MEDIA_PROJECTION_PIXEL, recordIntent.captureMode)
    }

    private fun collectTextViews(root: android.view.View): List<TextView> {
        val out = mutableListOf<TextView>()
        if (root is TextView) out.add(root)
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                out.addAll(collectTextViews(root.getChildAt(i)))
            }
        }
        return out
    }
}
