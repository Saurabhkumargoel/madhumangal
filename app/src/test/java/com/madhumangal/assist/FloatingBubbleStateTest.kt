package com.madhumangal.assist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingBubbleStateTest {

    @Test(timeout = 15_000)
    fun `default bubble spawn position places bubble in bottom-right above navigation bar`() {
        val pos = FloatingBubblePositioner.computeDefaultBottomRightPosition(
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            bubbleWidthPx = 156,
            bubbleHeightPx = 156,
            marginPx = 48,
            navBarHeightPx = 144
        )
        assertEquals(1080 - 156 - 48, pos.x)
        assertEquals(2400 - 156 - 144 - 48, pos.y)
    }

    @Test(timeout = 15_000)
    fun `edge snapping snaps to nearest horizontal edge and clamps vertical bounds`() {
        val leftSnap = FloatingBubblePositioner.snapToNearestHorizontalEdge(
            currentX = 200,
            currentY = 10,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            bubbleWidthPx = 156,
            bubbleHeightPx = 156,
            marginPx = 48,
            navBarHeightPx = 144,
            statusBarHeightPx = 96
        )
        assertEquals(48, leftSnap.x)
        assertEquals(96 + 48, leftSnap.y)

        val rightSnap = FloatingBubblePositioner.snapToNearestHorizontalEdge(
            currentX = 700,
            currentY = 2350,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            bubbleWidthPx = 156,
            bubbleHeightPx = 156,
            marginPx = 48,
            navBarHeightPx = 144,
            statusBarHeightPx = 96
        )
        assertEquals(1080 - 156 - 48, rightSnap.x)
        assertEquals(2400 - 156 - 144 - 48, rightSnap.y)
    }

    @Test(timeout = 15_000)
    fun `stop bubble teardown transitions active state to false`() {
        FloatingBubbleState.markStopped()
        assertFalse(FloatingBubbleState.isActive.value)

        FloatingBubbleState.markStarted()
        assertTrue(FloatingBubbleState.isActive.value)

        FloatingBubbleState.markStopped()
        assertFalse(FloatingBubbleState.isActive.value)
    }
}
