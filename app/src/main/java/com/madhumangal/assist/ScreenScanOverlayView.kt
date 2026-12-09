package com.madhumangal.assist

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import kotlin.math.roundToInt

/**
 * Builds the simultaneous dual-layer on-screen overlay displaying BOTH positioned text blocks
 * (similar to dev.davidv.translator) and positioned QR/barcode highlight boxes with copy,
 * open-link, read-aloud, and Close controls.
 */
internal class ScreenScanOverlayView(
    context: Context,
    private val rawResult: DualScreenScanResult,
    private val isHindi: Boolean,
    private val accessibilityEnabled: Boolean,
    private val onCopyText: (String) -> Unit,
    private val onOpenLink: (String) -> Unit,
    private val onSpeakText: (String) -> Unit,
    private val onSpeakAll: () -> Unit,
    private val onCopyAll: () -> Unit,
    private val onOpenAccessibilitySettings: () -> Unit,
    private val onScreenRecord: (() -> Unit)? = null,
    overlayBackgroundColor: Int = Color.parseColor("#52090D16"),
    private val onClose: () -> Unit
) : FrameLayout(context) {

    private val density = context.resources.displayMetrics.density
    private val textLayer = FrameLayout(context)
    private val qrLayer = FrameLayout(context)
    private val actionLayer = FrameLayout(context)
    private var selectedTextView: TextView? = null
    private var layoutPopulated = false
    private var backCallback: OnBackInvokedCallback? = null

    init {
        setBackgroundColor(overlayBackgroundColor)
        isClickable = true
        isFocusable = true
        isFocusableInTouchMode = true
        requestFocus()
        addView(textLayer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(qrLayer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(actionLayer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(buildTopControlBar())

        addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
            val w = right - left
            val h = bottom - top
            if (!layoutPopulated && w > 0 && h > 0) {
                layoutPopulated = true
                post { populatePositionedLayers(w, h) }
            }
        }
    }

    private fun populatePositionedLayers(overlayW: Int, overlayH: Int) {
        val loc = IntArray(2)
        getLocationOnScreen(loc)
        val scaled = ScreenCoordinateScaler.scaleResultToSpace(
            result = rawResult,
            targetWidth = overlayW,
            targetHeight = overlayH,
            offsetX = loc[0].toFloat(),
            offsetY = loc[1].toFloat()
        )

        textLayer.removeAllViews()
        qrLayer.removeAllViews()
        actionLayer.removeAllViews()

        scaled.textBlocks.forEach { block ->
            textLayer.addView(buildTextBlockView(block, overlayW, overlayH))
        }
        scaled.qrCodes.forEach { qr ->
            addQrOverlayViews(qr, overlayW, overlayH)
        }
    }

    private fun buildTextBlockView(block: DetectedTextBlock, maxW: Int, maxH: Int): View {
        val box = block.bounds
        val minW = dp(48)
        val minH = dp(24)
        val w = box.width.roundToInt().coerceAtLeast(minW).coerceAtMost(maxW)
        val h = box.height.roundToInt().coerceAtLeast(minH).coerceAtMost(maxH)
        val left = box.left.roundToInt().coerceIn(0, (maxW - w).coerceAtLeast(0))
        val top = box.top.roundToInt().coerceIn(0, (maxH - h).coerceAtLeast(0))

        val tv = TextView(context).apply {
            text = block.text
            setTextColor(Color.parseColor("#F8FAFC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (h < dp(32)) 10f else 12f)
            ellipsize = TextUtils.TruncateAt.END
            maxLines = ((h - dp(6)) / dp(15)).coerceIn(1, 8)
            setPadding(dp(6), dp(3), dp(6), dp(3))
            gravity = Gravity.CENTER_VERTICAL
            background = createBoxDrawable(fillHex = "#DE0F172A", strokeHex = "#60A5FA", strokeDp = 1.5f, radiusDp = 6f)
        }
        tv.setOnClickListener {
            showTextActionPopup(block, tv, left, top, w, h, maxW, maxH)
        }
        tv.setOnLongClickListener {
            onCopyText(block.text)
            true
        }
        tv.layoutParams = LayoutParams(w, h).apply {
            leftMargin = left
            topMargin = top
        }
        return tv
    }

    private fun showTextActionPopup(
        block: DetectedTextBlock,
        anchor: TextView,
        boxLeft: Int,
        boxTop: Int,
        boxW: Int,
        boxH: Int,
        maxW: Int,
        maxH: Int
    ) {
        selectedTextView?.background = createBoxDrawable("#DE0F172A", "#60A5FA", 1.5f, 6f)
        selectedTextView = anchor
        anchor.background = createBoxDrawable("#EB1E293B", "#38BDF8", 2.5f, 6f)

        actionLayer.removeAllViews()
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = createBoxDrawable("#F50F172A", "#38BDF8", 1.5f, 16f)
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        bar.addView(pillButton(if (isHindi) "कॉपी" else "Copy", "#2563EB") {
            onCopyText(block.text)
            actionLayer.removeAllViews()
        })
        bar.addView(horizontalSpacer(6))
        bar.addView(pillButton(if (isHindi) "सुनें" else "Read Aloud", "#0D9488") {
            onSpeakText(block.text)
        })
        bar.addView(horizontalSpacer(6))
        bar.addView(pillButton("✕", "#475569") {
            anchor.background = createBoxDrawable("#DE0F172A", "#60A5FA", 1.5f, 6f)
            actionLayer.removeAllViews()
        })

        val estW = dp(210)
        val estH = dp(40)
        val popupX = (boxLeft + (boxW - estW) / 2).coerceIn(dp(8), (maxW - estW - dp(8)).coerceAtLeast(dp(8)))
        val belowY = boxTop + boxH + dp(4)
        val popupY = if (belowY + estH <= maxH - dp(12)) belowY else (boxTop - estH - dp(4)).coerceAtLeast(dp(88))

        bar.layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            leftMargin = popupX
            topMargin = popupY
        }
        actionLayer.addView(bar)
    }

    private fun addQrOverlayViews(qr: DetectedQrCode, maxW: Int, maxH: Int) {
        val box = qr.bounds
        val minSize = dp(52)
        val w = box.width.roundToInt().coerceAtLeast(minSize).coerceAtMost(maxW)
        val h = box.height.roundToInt().coerceAtLeast(minSize).coerceAtMost(maxH)
        val left = box.left.roundToInt().coerceIn(0, (maxW - w).coerceAtLeast(0))
        val top = box.top.roundToInt().coerceIn(0, (maxH - h).coerceAtLeast(0))

        val frameView = View(context).apply {
            background = createBoxDrawable(fillHex = "#3310B981", strokeHex = "#10B981", strokeDp = 3f, radiusDp = 10f)
            setOnClickListener { onCopyText(qr.payload) }
        }
        frameView.layoutParams = LayoutParams(w, h).apply {
            leftMargin = left
            topMargin = top
        }
        qrLayer.addView(frameView)

        val cardWidth = dp(248).coerceAtMost(maxW - dp(16))
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = createBoxDrawable(fillHex = "#F2064E3B", strokeHex = "#34D399", strokeDp = 1.5f, radiusDp = 12f)
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        val payloadLabel = TextView(context).apply {
            text = "${qr.formatName}: ${qr.payload}"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(null, Typeface.BOLD)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        card.addView(payloadLabel)

        val actions = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.START
            setPadding(0, dp(6), 0, 0)
        }
        actions.addView(pillButton(if (isHindi) "कॉपी" else "Copy", "#10B981") {
            onCopyText(qr.payload)
        })
        if (qr.isUrl) {
            actions.addView(horizontalSpacer(6))
            actions.addView(pillButton(if (isHindi) "लिंक खोलें" else "Open Link", "#0284C7") {
                onOpenLink(qr.payload)
            })
        }
        actions.addView(horizontalSpacer(6))
        actions.addView(pillButton(if (isHindi) "सुनें" else "Read", "#0F766E") {
            onSpeakText(qr.payload)
        })
        card.addView(actions)

        val estCardH = dp(86)
        val cardX = left.coerceIn(dp(8), (maxW - cardWidth - dp(8)).coerceAtLeast(dp(8)))
        val belowY = top + h + dp(6)
        val cardY = if (belowY + estCardH <= maxH - dp(16)) belowY else (top - estCardH - dp(6)).coerceAtLeast(dp(92))

        card.layoutParams = LayoutParams(cardWidth, LayoutParams.WRAP_CONTENT).apply {
            leftMargin = cardX
            topMargin = cardY
        }
        qrLayer.addView(card)
    }

    private fun buildTopControlBar(): View {
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = createBoxDrawable("#F0111827", "#475569", 1.2f, 22f)
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }

        val countBadge = TextView(context).apply {
            val qrCount = rawResult.qrCodes.size
            val txtCount = rawResult.textBlocks.size
            text = if (isHindi) "$qrCount क्यूआर • $txtCount टेक्स्ट" else "$qrCount QR • $txtCount Text"
            setTextColor(Color.parseColor("#93C5FD"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(4), 0, dp(8), 0)
        }
        bar.addView(countBadge)

        if (!rawResult.isEmpty) {
            bar.addView(pillButton(if (isHindi) "सब सुनें" else "Read All", "#0D9488") { onSpeakAll() })
            bar.addView(horizontalSpacer(6))
            bar.addView(pillButton(if (isHindi) "सब कॉपी" else "Copy All", "#2563EB") { onCopyAll() })
            bar.addView(horizontalSpacer(6))
        }
        if (!rawResult.hasTextBlocks && !accessibilityEnabled) {
            bar.addView(pillButton(if (isHindi) "टेक्स्ट रीडर" else "Enable Text", "#D97706") {
                onOpenAccessibilitySettings()
            })
            bar.addView(horizontalSpacer(6))
        }
        if (onScreenRecord != null) {
            bar.addView(pillButton(if (isHindi) "स्क्रीन रिकॉर्ड" else "Screen Record", "#7C3AED") {
                onScreenRecord.invoke()
            })
            bar.addView(horizontalSpacer(6))
        }
        bar.addView(pillButton(if (isHindi) "✕ बंद करें" else "✕ Close", "#DC2626") { onClose() })

        return HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(bar)
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                topMargin = dp(42)
                leftMargin = dp(8)
                rightMargin = dp(8)
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                onClose()
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        requestFocus()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val cb = OnBackInvokedCallback { onClose() }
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

    private fun pillButton(label: String, bgHex: String, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = dp(14).toFloat()
            }
            setOnClickListener { onClick() }
        }

    private fun createBoxDrawable(
        fillHex: String,
        strokeHex: String,
        strokeDp: Float,
        radiusDp: Float
    ): GradientDrawable = GradientDrawable().apply {
        setColor(Color.parseColor(fillHex))
        cornerRadius = radiusDp * density
        setStroke((strokeDp * density).roundToInt().coerceAtLeast(1), Color.parseColor(strokeHex))
    }

    private fun horizontalSpacer(widthDp: Int): View = View(context).apply {
        layoutParams = LinearLayout.LayoutParams(dp(widthDp), 1)
    }

    private fun dp(value: Int): Int = (value * density).roundToInt()
}
