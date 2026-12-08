package com.madhumangal.assist

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

internal class VoiceInteractionSessionOverlay(
    val root: View,
    val titleView: TextView,
    val statusView: TextView,
    val previewView: TextView
) {
    companion object {
        fun build(
            context: Context,
            initialTitle: String,
            onClose: () -> Unit,
            onScanScreen: () -> Unit,
            onReadScreen: () -> Unit,
            onOpenApp: () -> Unit
        ): VoiceInteractionSessionOverlay {
            val density = context.resources.displayMetrics.density
            val root = FrameLayout(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
                setOnClickListener { onClose() }
            }

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                val margin = (16 * density).toInt()
                val pad = (16 * density).toInt()
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM
                ).apply { setMargins(margin, margin, margin, margin * 2) }
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#F2141820"))
                    cornerRadius = 24 * density
                    setStroke((1 * density).toInt(), Color.parseColor("#6693C5FD"))
                }
                setPadding(pad, pad, pad, pad)
                isClickable = true
            }

            val title = TextView(context).apply {
                text = initialTitle
                setTextColor(Color.WHITE)
                textSize = 17f
                setTypeface(typeface, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val closeBtn = TextView(context).apply {
                text = "✕"
                setTextColor(Color.parseColor("#CBD5E1"))
                textSize = 18f
                setPadding((10 * density).toInt(), (4 * density).toInt(), (10 * density).toInt(), (4 * density).toInt())
                contentDescription = "Close assistant"
                setOnClickListener { onClose() }
            }
            val header = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(title)
                addView(closeBtn)
            }
            card.addView(header)

            val status = TextView(context).apply {
                text = "Listening…"
                setTextColor(Color.parseColor("#93C5FD"))
                textSize = 14f
                maxLines = 3
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, (8 * density).toInt(), 0, (6 * density).toInt())
            }
            card.addView(status)

            val preview = TextView(context).apply {
                text = "Ready for voice command or screen scan"
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 13f
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, 0, 0, (12 * density).toInt())
            }
            card.addView(preview)

            val actions = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.START
                addView(actionChip(context, "Scan Screen", density, onScanScreen))
                addView(actionChip(context, "Read Screen", density, onReadScreen))
                addView(actionChip(context, "Open App", density, onOpenApp))
            }
            card.addView(actions)
            root.addView(card)

            return VoiceInteractionSessionOverlay(root, title, status, preview)
        }

        private fun actionChip(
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
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#332563EB"))
                    cornerRadius = 16 * density
                    setStroke((1 * density).toInt(), Color.parseColor("#6660A5FA"))
                }
                setOnClickListener { onClick() }
            }
        }
    }
}
