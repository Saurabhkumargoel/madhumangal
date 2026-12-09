package com.madhumangal.assist

import android.content.res.Resources
import android.os.Build
import android.view.WindowInsets
import android.view.WindowManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class BubblePoint(val x: Int, val y: Int)

internal data class BubbleDisplayBounds(
    val widthPx: Int,
    val heightPx: Int,
    val navBarHeightPx: Int,
    val statusBarHeightPx: Int
)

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

    internal fun resolveDisplayBounds(wm: WindowManager, resources: Resources): BubbleDisplayBounds {
        val metrics = resources.displayMetrics
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            val insets = wm.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.navigationBars() or WindowInsets.Type.statusBars()
            )
            val navInsets = wm.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.navigationBars()
            )
            val statusInsets = wm.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.statusBars()
            )
            return BubbleDisplayBounds(
                widthPx = bounds.width(),
                heightPx = bounds.height(),
                navBarHeightPx = navInsets.bottom.coerceAtLeast(insets.bottom - statusInsets.top),
                statusBarHeightPx = statusInsets.top
            )
        }
        val navResId = resources.getIdentifier("navigation_bar_height", "dimen", "android")
        val navH = if (navResId > 0) resources.getDimensionPixelSize(navResId) else 0
        val statusResId = resources.getIdentifier("status_bar_height", "dimen", "android")
        val statusH = if (statusResId > 0) resources.getDimensionPixelSize(statusResId) else 0
        return BubbleDisplayBounds(
            widthPx = metrics.widthPixels,
            heightPx = metrics.heightPixels,
            navBarHeightPx = navH,
            statusBarHeightPx = statusH
        )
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
