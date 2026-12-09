package com.madhumangal.assist

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.KeyEvent
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher

internal class BackDismissFrameLayout(
    context: Context,
    private val onBackDismiss: () -> Unit
) : FrameLayout(context) {
    private var backCallback: OnBackInvokedCallback? = null

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                onBackDismiss()
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        requestFocus()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val cb = OnBackInvokedCallback { onBackDismiss() }
            backCallback = cb
            findOnBackInvokedDispatcher()?.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                cb
            )
        }
    }

    override fun onDetachedFromWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backCallback?.let { cb ->
                runCatching { findOnBackInvokedDispatcher()?.unregisterOnBackInvokedCallback(cb) }
            }
            backCallback = null
        }
        super.onDetachedFromWindow()
    }
}

internal fun assistPillDrawable(fillHex: String, strokeHex: String, density: Float): GradientDrawable =
    GradientDrawable().apply {
        setColor(Color.parseColor(fillHex))
        cornerRadius = 16 * density
        setStroke((1 * density).toInt(), Color.parseColor(strokeHex))
    }

internal fun assistActionChip(
    context: Context,
    label: String,
    density: Float,
    onClick: () -> Unit
): TextView {
    val hPad = (12 * density).toInt()
    val vPad = (8 * density).toInt()
    return TextView(context).apply {
        text = label
        setTextColor(Color.parseColor("#E0F2FE"))
        textSize = 13f
        setTypeface(typeface, Typeface.BOLD)
        setPadding(hPad, vPad, hPad, vPad)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, 0, (8 * density).toInt(), 0) }
        background = assistPillDrawable("#332563EB", "#6660A5FA", density)
        setOnClickListener { onClick() }
    }
}
