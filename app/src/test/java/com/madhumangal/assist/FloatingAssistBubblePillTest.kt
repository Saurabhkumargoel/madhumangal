package com.madhumangal.assist

import android.content.Context
import android.view.KeyEvent
import android.view.View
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
class FloatingAssistBubblePillTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
    }

    @Test(timeout = 15_000)
    fun `minimized pill defaults visible with 48dp+ touch targets and high-frequency buttons`() {
        val density = context.resources.displayMetrics.density
        val views = FloatingAssistBubbleViewBuilder.build(
            context = context,
            title = "Assistant",
            screenWidthPx = (360 * density).toInt(),
            onBackPressed = {},
            onToggleMic = {},
            onToggleMute = {},
            onInterrupt = {},
            onOcr = {},
            onExpand = {},
            onCollapse = {},
            onScreenRecord = {},
            onAsk = {},
            onOpenApp = {},
            onStopBubble = {}
        )

        assertEquals(View.VISIBLE, views.minimizedPill.visibility)
        assertEquals(View.GONE, views.expandedCard.visibility)
        assertTrue(views.minimizedPill.minimumHeight >= (48 * density).toInt())

        val buttons = listOf(
            views.pillMicButton,
            views.pillInterruptButton,
            views.pillOcrButton,
            views.pillExpandButton
        )
        buttons.forEach { btn ->
            assertTrue("${btn.text} height < 44dp", btn.minimumHeight >= (44 * density).toInt())
            assertTrue("${btn.text} width < 44dp", btn.minimumWidth >= (44 * density).toInt())
        }
        assertTrue(views.expandedMinimizeButton.minimumHeight >= (48 * density).toInt())
        assertTrue(views.expandedCard.layoutParams.width <= (360 * density).toInt())
    }

    @Test(timeout = 15_000)
    fun `pill buttons trigger callbacks and live state updates toggle mic and interrupt`() {
        var micClicked = false
        var interruptClicked = false
        var ocrClicked = false
        var expandClicked = false
        var backPressed = false

        val views = FloatingAssistBubbleViewBuilder.build(
            context = context,
            title = "Assistant",
            screenWidthPx = 1080,
            onBackPressed = { backPressed = true },
            onToggleMic = { micClicked = true },
            onToggleMute = {},
            onInterrupt = { interruptClicked = true },
            onOcr = { ocrClicked = true },
            onExpand = { expandClicked = true },
            onCollapse = {},
            onScreenRecord = {},
            onAsk = {},
            onOpenApp = {},
            onStopBubble = {}
        )

        assertFalse(views.pillInterruptButton.isEnabled)
        assertEquals("Mic", views.pillMicButton.text.toString())

        views.updateState(
            isListening = true,
            isMuted = false,
            isBotSpeaking = true,
            isAiThinking = false
        )
        assertEquals("Stop", views.pillMicButton.text.toString())
        assertTrue(views.pillInterruptButton.isEnabled)

        views.pillMicButton.performClick()
        views.pillInterruptButton.performClick()
        views.pillOcrButton.performClick()
        views.pillExpandButton.performClick()

        assertTrue(micClicked)
        assertTrue(interruptClicked)
        assertTrue(ocrClicked)
        assertTrue(expandClicked)

        val backEvent = KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)
        assertTrue(views.rootContainer.dispatchKeyEvent(backEvent))
        assertTrue(backPressed)
    }
}
