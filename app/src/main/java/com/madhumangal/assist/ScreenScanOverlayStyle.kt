package com.madhumangal.assist

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal object ScreenScanOverlayStyle {

    fun resolveSelectedOrFullText(anchor: TextView, fallback: String): String {
        val start = anchor.selectionStart
        val end = anchor.selectionEnd
        if (start >= 0 && end >= 0 && start != end) {
            val lo = min(start, end)
            val hi = max(start, end)
            val slice = anchor.text?.subSequence(lo, hi)?.toString()?.trim()
            if (!slice.isNullOrEmpty()) return slice
        }
        return fallback
    }

    fun iconPillButton(
        context: Context,
        drawableRes: Int,
        description: String,
        bgHex: String,
        density: Float,
        onClick: () -> Unit
    ): ImageButton = ImageButton(context).apply {
        setImageResource(drawableRes)
        scaleType = ImageView.ScaleType.FIT_CENTER
        contentDescription = description
        setPadding(dp(8, density), dp(4, density), dp(8, density), dp(4, density))
        background = GradientDrawable().apply {
            setColor(Color.parseColor(bgHex))
            cornerRadius = dp(14, density).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(dp(34, density), dp(28, density))
        setOnClickListener { onClick() }
    }

    fun pillButton(
        context: Context,
        label: String,
        bgHex: String,
        density: Float,
        onClick: () -> Unit
    ): TextView = TextView(context).apply {
        text = label
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        setTypeface(null, Typeface.BOLD)
        setPadding(dp(10, density), dp(5, density), dp(10, density), dp(5, density))
        background = GradientDrawable().apply {
            setColor(Color.parseColor(bgHex))
            cornerRadius = dp(14, density).toFloat()
        }
        setOnClickListener { onClick() }
    }

    fun createBoxDrawable(
        fillHex: String,
        strokeHex: String,
        strokeDp: Float,
        radiusDp: Float,
        density: Float
    ): GradientDrawable = GradientDrawable().apply {
        setColor(Color.parseColor(fillHex))
        cornerRadius = radiusDp * density
        setStroke((strokeDp * density).roundToInt().coerceAtLeast(1), Color.parseColor(strokeHex))
    }

    fun horizontalSpacer(context: Context, widthDp: Int, density: Float): View = View(context).apply {
        layoutParams = LinearLayout.LayoutParams(dp(widthDp, density), 1)
    }

    fun dp(value: Int, density: Float): Int = (value * density).roundToInt()
}
