package com.madhumangal.assist

import android.content.Context
import android.content.Intent
import android.graphics.Color
import com.madhumangal.data.UserPreferences
import kotlin.math.roundToInt

data class OverlayAppearance(
    val centerTintColorInt: Int,
    val borderColorInt: Int
)

/**
 * Builds Android system text-processing and share chooser intents for selected captured text,
 * plus overlay color/opacity resolution from UserPreferences.
 */
object ScreenTextSystemActions {

    fun buildProcessTextIntent(selectedText: String): Intent =
        Intent(Intent.ACTION_PROCESS_TEXT).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_PROCESS_TEXT, selectedText)
            putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun buildShareTextIntent(selectedText: String): Intent =
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, selectedText)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun buildSystemTextActionChooser(
        selectedText: String,
        chooserTitle: String = "Text actions"
    ): Intent {
        val cleanText = selectedText.trim()
        val shareIntent = buildShareTextIntent(cleanText)
        val processTextIntent = buildProcessTextIntent(cleanText)
        return Intent.createChooser(shareIntent, chooserTitle).apply {
            putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(processTextIntent))
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun launchSystemTextActions(
        context: Context,
        selectedText: String,
        chooserTitle: String = "Text actions"
    ): Boolean {
        val cleanText = selectedText.trim()
        if (cleanText.isEmpty()) return false
        return runCatching {
            context.startActivity(buildSystemTextActionChooser(cleanText, chooserTitle))
        }.isSuccess
    }

    fun resolveOverlayAppearance(
        centerColorHex: String = UserPreferences.DEFAULT_CAPTURE_OVERLAY_COLOR_HEX,
        borderColorHex: String = UserPreferences.DEFAULT_CAPTURE_BORDER_COLOR_HEX,
        opacity: Float = UserPreferences.DEFAULT_CAPTURE_OVERLAY_OPACITY
    ): OverlayAppearance {
        val clampedOpacity = UserPreferences.normalizeCaptureOverlayOpacity(opacity)
        val baseCenter = runCatching {
            Color.parseColor(UserPreferences.normalizeCaptureColorHex(centerColorHex))
        }.getOrDefault(Color.parseColor(UserPreferences.DEFAULT_CAPTURE_OVERLAY_COLOR_HEX))
        val alpha = (clampedOpacity * 255f).roundToInt().coerceIn(0, 255)
        val centerWithAlpha = Color.argb(
            alpha,
            Color.red(baseCenter),
            Color.green(baseCenter),
            Color.blue(baseCenter)
        )
        val borderColor = runCatching {
            Color.parseColor(
                UserPreferences.normalizeCaptureColorHex(
                    borderColorHex,
                    UserPreferences.DEFAULT_CAPTURE_BORDER_COLOR_HEX
                )
            )
        }.getOrDefault(Color.parseColor(UserPreferences.DEFAULT_CAPTURE_BORDER_COLOR_HEX))
        return OverlayAppearance(
            centerTintColorInt = centerWithAlpha,
            borderColorInt = borderColor
        )
    }
}
