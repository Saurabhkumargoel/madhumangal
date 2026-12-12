package com.madhumangal.assist

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView

internal data class FloatingBubbleViews(
    val rootContainer: LinearLayout,
    val minimizedPill: LinearLayout,
    val pillBodyHandle: LinearLayout,
    val pillMicButton: TextView,
    val pillInterruptButton: TextView,
    val pillOcrButton: TextView,
    val pillExpandButton: TextView,
    val expandedCard: LinearLayout,
    val expandedStatusView: TextView,
    val expandedListenButton: TextView,
    val expandedMuteButton: TextView,
    val expandedInterruptButton: TextView,
    val expandedMinimizeButton: TextView,
    val expandedAccessibilityButton: TextView
) {
    fun updateAccessibilityEnabled(enabled: Boolean) {
        expandedAccessibilityButton.visibility = if (enabled) View.GONE else View.VISIBLE
    }
    fun updateState(
        isListening: Boolean,
        isMuted: Boolean,
        isBotSpeaking: Boolean,
        isAiThinking: Boolean
    ) {
        val density = rootContainer.resources.displayMetrics.density
        val isInterruptible = isBotSpeaking || isAiThinking

        pillMicButton.text = if (isListening) "Stop" else "Mic"
        pillMicButton.background = pillDrawable(
            fillHex = if (isListening) "#44EF4444" else "#3310B981",
            strokeHex = if (isListening) "#88EF4444" else "#8810B981",
            radiusDp = 22f,
            density = density
        )
        pillMicButton.setTextColor(Color.parseColor(if (isListening) "#FECACA" else "#A7F3D0"))

        pillInterruptButton.isEnabled = isInterruptible
        pillInterruptButton.alpha = if (isInterruptible) 1f else 0.5f
        pillInterruptButton.background = pillDrawable(
            fillHex = if (isInterruptible) "#55F59E0B" else "#22475569",
            strokeHex = if (isInterruptible) "#AAF59E0B" else "#4464748B",
            radiusDp = 22f,
            density = density
        )
        pillInterruptButton.setTextColor(Color.parseColor(if (isInterruptible) "#FEF3C7" else "#94A3B8"))

        expandedStatusView.text = when {
            !isListening -> "Mic stopped"
            isMuted -> "Mic muted"
            isBotSpeaking -> "Speaking… (tap Interrupt)"
            isAiThinking -> "Thinking…"
            else -> "Listening…"
        }

        expandedListenButton.text = if (isListening) "Stop Mic" else "Start Mic"
        expandedListenButton.background = pillDrawable(
            fillHex = if (isListening) "#44EF4444" else "#3310B981",
            strokeHex = if (isListening) "#88EF4444" else "#8810B981",
            radiusDp = 16f,
            density = density
        )
        expandedListenButton.setTextColor(Color.parseColor(if (isListening) "#FECACA" else "#A7F3D0"))

        expandedMuteButton.text = if (isMuted) "Unmute" else "Mute"
        expandedMuteButton.isEnabled = isListening
        expandedMuteButton.alpha = if (isListening) 1f else 0.45f
        expandedMuteButton.background = pillDrawable(
            fillHex = if (isMuted) "#44F59E0B" else "#332563EB",
            strokeHex = if (isMuted) "#AAF59E0B" else "#6660A5FA",
            radiusDp = 16f,
            density = density
        )
        expandedMuteButton.setTextColor(Color.parseColor(if (isMuted) "#FDE68A" else "#E0F2FE"))

        expandedInterruptButton.isEnabled = isInterruptible
        expandedInterruptButton.alpha = if (isInterruptible) 1f else 0.45f
        expandedInterruptButton.background = pillDrawable(
            fillHex = if (isInterruptible) "#55F59E0B" else "#22475569",
            strokeHex = if (isInterruptible) "#AAF59E0B" else "#4464748B",
            radiusDp = 16f,
            density = density
        )
        expandedInterruptButton.setTextColor(Color.parseColor(if (isInterruptible) "#FEF3C7" else "#94A3B8"))
    }
}

internal object FloatingAssistBubbleViewBuilder {

    const val MIN_PILL_HEIGHT_DP = 52
    const val MIN_HIT_TARGET_DP = 48

    fun build(
        context: Context,
        title: String,
        screenWidthPx: Int,
        onBackPressed: () -> Unit,
        onToggleMic: () -> Unit,
        onToggleMute: () -> Unit,
        onInterrupt: () -> Unit,
        onOcr: () -> Unit,
        onExpand: () -> Unit,
        onCollapse: () -> Unit,
        onScreenRecord: () -> Unit,
        onAsk: () -> Unit,
        onOpenApp: () -> Unit,
        onStopBubble: () -> Unit,
        onOpenAccessibilitySettings: () -> Unit = {}
    ): FloatingBubbleViews {
        val density = context.resources.displayMetrics.density
        val root = object : LinearLayout(context) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                        onBackPressed()
                    }
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            orientation = LinearLayout.VERTICAL
            isFocusable = true
            isFocusableInTouchMode = true
        }

        val pillPadH = (6 * density).toInt()
        val pillPadV = (2 * density).toInt()
        val minPillHeightPx = (MIN_PILL_HEIGHT_DP * density).toInt()
        val minimizedPill = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = minPillHeightPx
            background = pillDrawable("#EE141820", "#6693C5FD", 28f, density)
            setPadding(pillPadH, pillPadV, pillPadH, pillPadV)
        }

        val hitTargetPx = (MIN_HIT_TARGET_DP * density).toInt()
        val pillBodyHandle = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            minimumWidth = (44 * density).toInt()
            minimumHeight = hitTargetPx
            setPadding((8 * density).toInt(), 0, (6 * density).toInt(), 0)
            contentDescription = "Move or expand assistant pill"
        }
        val badgeView = TextView(context).apply {
            text = "M"
            setTextColor(Color.WHITE)
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            val badgeSize = (32 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(badgeSize, badgeSize)
            background = pillDrawable("#333B82F6", "#8860A5FA", 16f, density)
        }
        pillBodyHandle.addView(badgeView)

        val pillMicButton = pillButton(context, "Mic", "#3310B981", "#8810B981", "#A7F3D0", density, "Toggle microphone listening", onToggleMic)
        val pillInterruptButton = pillButton(context, "Interrupt", "#22475569", "#4464748B", "#94A3B8", density, "Interrupt assistant", onInterrupt).apply {
            isEnabled = false
            alpha = 0.5f
        }
        val pillOcrButton = pillButton(context, "OCR", "#332563EB", "#6660A5FA", "#E0F2FE", density, "Scan screen OCR", onOcr)
        val pillExpandButton = pillButton(context, "Expand", "#22FFFFFF", "#55FFFFFF", "#F8FAFC", density, "Expand overlay", onExpand)

        minimizedPill.addView(pillBodyHandle)
        minimizedPill.addView(pillMicButton)
        minimizedPill.addView(pillInterruptButton)
        minimizedPill.addView(pillOcrButton)
        minimizedPill.addView(pillExpandButton)
        root.addView(minimizedPill)

        val maxCardWidthPx = (screenWidthPx - (24 * density).toInt())
            .coerceAtLeast((260 * density).toInt())
            .coerceAtMost((360 * density).toInt())
        val cardPad = (14 * density).toInt()
        val expandedCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(maxCardWidthPx, LinearLayout.LayoutParams.WRAP_CONTENT)
            background = pillDrawable("#F5141820", "#6693C5FD", 22f, density)
            setPadding(cardPad, cardPad, cardPad, cardPad)
        }

        val titleView = TextView(context).apply {
            text = title
            setTextColor(Color.WHITE)
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val expandedStatusView = TextView(context).apply {
            text = "Mic stopped"
            setTextColor(Color.parseColor("#93C5FD"))
            textSize = 12f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val headerTextCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(titleView)
            addView(expandedStatusView)
        }
        val expandedMinimizeButton = TextView(context).apply {
            text = "Minimize"
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            minWidth = hitTargetPx
            minHeight = hitTargetPx
            minimumWidth = hitTargetPx
            minimumHeight = hitTargetPx
            setPadding((10 * density).toInt(), 0, (10 * density).toInt(), 0)
            background = pillDrawable("#22FFFFFF", "#44FFFFFF", 14f, density)
            contentDescription = "Minimize overlay to pill"
            setOnClickListener { onCollapse() }
        }
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, (10 * density).toInt())
            addView(headerTextCol)
            addView(expandedMinimizeButton)
        }
        expandedCard.addView(headerRow)

        val expandedListenButton = cardChip(context, "Start Mic", "#3310B981", "#8810B981", "#A7F3D0", density, onToggleMic)
        val expandedMuteButton = cardChip(context, "Mute", "#332563EB", "#6660A5FA", "#E0F2FE", density, onToggleMute).apply {
            isEnabled = false
            alpha = 0.45f
        }
        val expandedInterruptButton = cardChip(context, "Interrupt", "#22475569", "#4464748B", "#94A3B8", density, onInterrupt).apply {
            isEnabled = false
            alpha = 0.45f
        }
        val voiceRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.START
            addView(expandedListenButton)
            addView(expandedMuteButton)
            addView(expandedInterruptButton)
        }
        expandedCard.addView(HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 0, 0, (8 * density).toInt())
            addView(voiceRow)
        })

        val expandedAccessibilityButton = cardChip(
            context, "Accessibility", "#33D97706", "#88F59E0B", "#FDE68A", density, onOpenAccessibilitySettings
        )
        val actionsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.START
            addView(cardChip(context, "OCR Scan", "#332563EB", "#6660A5FA", "#E0F2FE", density, onOcr))
            addView(cardChip(context, "Record", "#332563EB", "#6660A5FA", "#E0F2FE", density, onScreenRecord))
            addView(expandedAccessibilityButton)
            addView(cardChip(context, "Ask", "#332563EB", "#6660A5FA", "#E0F2FE", density, onAsk))
            addView(cardChip(context, "Open App", "#332563EB", "#6660A5FA", "#E0F2FE", density, onOpenApp))
            addView(cardChip(context, "Stop Bubble", "#44EF4444", "#88EF4444", "#FECACA", density, onStopBubble))
        }
        expandedCard.addView(HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(actionsRow)
        })
        root.addView(expandedCard)

        return FloatingBubbleViews(
            rootContainer = root,
            minimizedPill = minimizedPill,
            pillBodyHandle = pillBodyHandle,
            pillMicButton = pillMicButton,
            pillInterruptButton = pillInterruptButton,
            pillOcrButton = pillOcrButton,
            pillExpandButton = pillExpandButton,
            expandedCard = expandedCard,
            expandedStatusView = expandedStatusView,
            expandedListenButton = expandedListenButton,
            expandedMuteButton = expandedMuteButton,
            expandedInterruptButton = expandedInterruptButton,
            expandedMinimizeButton = expandedMinimizeButton,
            expandedAccessibilityButton = expandedAccessibilityButton
        )
    }

    private fun pillButton(
        context: Context,
        label: String,
        fillHex: String,
        strokeHex: String,
        textHex: String,
        density: Float,
        description: String,
        onClick: () -> Unit
    ): TextView {
        val hitPx = (MIN_HIT_TARGET_DP * density).toInt()
        val hPad = (8 * density).toInt()
        val marginStart = (4 * density).toInt()
        return TextView(context).apply {
            text = label
            setTextColor(Color.parseColor(textHex))
            textSize = 11.5f
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            minWidth = (44 * density).toInt()
            minHeight = hitPx
            minimumWidth = (44 * density).toInt()
            minimumHeight = hitPx
            setPadding(hPad, 0, hPad, 0)
            contentDescription = description
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                hitPx
            ).apply { setMargins(marginStart, 0, 0, 0) }
            background = pillDrawable(fillHex, strokeHex, 22f, density)
            setOnClickListener { onClick() }
        }
    }

    private fun cardChip(
        context: Context,
        label: String,
        fillHex: String,
        strokeHex: String,
        textHex: String,
        density: Float,
        onClick: () -> Unit
    ): TextView {
        val minHeightPx = (44 * density).toInt()
        val hPad = (12 * density).toInt()
        return TextView(context).apply {
            text = label
            setTextColor(Color.parseColor(textHex))
            textSize = 12.5f
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            minHeight = minHeightPx
            minimumHeight = minHeightPx
            setPadding(hPad, 0, hPad, 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                minHeightPx
            ).apply { setMargins(0, 0, (8 * density).toInt(), 0) }
            background = pillDrawable(fillHex, strokeHex, 16f, density)
            setOnClickListener { onClick() }
        }
    }
}

private fun pillDrawable(fillHex: String, strokeHex: String, radiusDp: Float, density: Float): GradientDrawable =
    GradientDrawable().apply {
        setColor(Color.parseColor(fillHex))
        cornerRadius = radiusDp * density
        setStroke((1 * density).toInt().coerceAtLeast(1), Color.parseColor(strokeHex))
    }
