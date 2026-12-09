package com.madhumangal.assist

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class BubblePoint(val x: Int, val y: Int)

/**
 * Pure coordinate math for [FloatingAssistBubbleService] spawn and edge-snapping.
 */
object FloatingBubblePositioner {

    fun computeDefaultBottomRightPosition(
        screenWidthPx: Int,
        screenHeightPx: Int,
        bubbleWidthPx: Int,
        bubbleHeightPx: Int,
        marginPx: Int,
        navBarHeightPx: Int
    ): BubblePoint {
        val safeMarginX = marginPx.coerceAtLeast(0).coerceAtMost(screenWidthPx.coerceAtLeast(0))
        val safeMarginY = marginPx.coerceAtLeast(0).coerceAtMost(screenHeightPx.coerceAtLeast(0))
        val x = (screenWidthPx - bubbleWidthPx - safeMarginX).coerceAtLeast(safeMarginX)
        val y = (screenHeightPx - bubbleHeightPx - navBarHeightPx.coerceAtLeast(0) - safeMarginY)
            .coerceAtLeast(safeMarginY)
        return BubblePoint(x = x, y = y)
    }

    fun snapToNearestHorizontalEdge(
        currentX: Int,
        currentY: Int,
        screenWidthPx: Int,
        screenHeightPx: Int,
        bubbleWidthPx: Int,
        bubbleHeightPx: Int,
        marginPx: Int,
        navBarHeightPx: Int,
        statusBarHeightPx: Int = 0
    ): BubblePoint {
        val safeMargin = marginPx.coerceAtLeast(0)
        val maxX = (screenWidthPx - bubbleWidthPx - safeMargin).coerceAtLeast(safeMargin)
        val minX = safeMargin.coerceAtMost(maxX)
        val centerX = currentX + (bubbleWidthPx / 2)
        val snappedX = if (centerX < screenWidthPx / 2) minX else maxX

        val minY = (statusBarHeightPx.coerceAtLeast(0) + safeMargin).coerceAtLeast(0)
        val maxY = (screenHeightPx - bubbleHeightPx - navBarHeightPx.coerceAtLeast(0) - safeMargin)
            .coerceAtLeast(minY)
        val clampedY = currentY.coerceIn(minY, maxY)
        return BubblePoint(x = snappedX, y = clampedY)
    }
}

/**
 * Observable lifecycle state for [FloatingAssistBubbleService].
 */
object FloatingBubbleState {
    private val _isActive = MutableStateFlow(false)
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

    fun markStarted() {
        _isActive.value = true
    }

    fun markStopped() {
        _isActive.value = false
    }
}
