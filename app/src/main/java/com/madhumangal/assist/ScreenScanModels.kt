package com.madhumangal.assist

import android.graphics.RectF

enum class TextBlockSource {
    ACCESSIBILITY,
    ASSIST_STRUCTURE,
    LOCAL_OCR,
    VIEW_HIERARCHY
}

/**
 * Axis-aligned bounding box in pixel coordinates of a source space (captured bitmap or screen).
 * Kept pure-Kotlin/float-based so coordinate scaling is deterministically unit-tested on JVM.
 */
data class ScreenBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
    val area: Float get() = width * height
    val isValid: Boolean get() = width > 0f && height > 0f

    fun toRectF(): RectF = RectF(left, top, right, bottom)
}

data class DetectedQrCode(
    val payload: String,
    val formatName: String,
    val bounds: ScreenBox,
    val isUrl: Boolean = isActionableQrLink(payload)
)

data class DetectedTextBlock(
    val text: String,
    val bounds: ScreenBox,
    val source: TextBlockSource
)

/**
 * Unified dual-layer screen scan output preserving BOTH QR/barcode bounding boxes
 * and on-screen text block bounding boxes simultaneously.
 */
data class DualScreenScanResult(
    val qrCodes: List<DetectedQrCode> = emptyList(),
    val textBlocks: List<DetectedTextBlock> = emptyList(),
    val sourceWidth: Int = 0,
    val sourceHeight: Int = 0,
    val captureBackend: String = ""
) {
    val hasQrCodes: Boolean get() = qrCodes.isNotEmpty()
    val hasTextBlocks: Boolean get() = textBlocks.isNotEmpty()
    val isEmpty: Boolean get() = qrCodes.isEmpty() && textBlocks.isEmpty()

    val primaryQrPayload: String? get() = qrCodes.firstOrNull()?.payload
    val combinedText: String?
        get() = textBlocks.joinToString("\n") { it.text.trim() }
            .trim()
            .takeIf { it.isNotEmpty() }
}

enum class ScreenScanAction {
    NONE,
    SCAN_AND_OVERLAY,
    READ_AND_OVERLAY
}

enum class ScreenScanCaptureMode {
    AUTO,
    ACCESSIBILITY_ONLY,
    MEDIA_PROJECTION_PIXEL
}

data class ScreenScanIntent(
    val action: ScreenScanAction,
    val shouldSpeakSummary: Boolean,
    val prioritizeQr: Boolean,
    val matchedPhrase: String = "",
    val captureMode: ScreenScanCaptureMode = ScreenScanCaptureMode.AUTO
)

internal fun isActionableQrLink(payload: String): Boolean {
    val trimmed = payload.trim().lowercase()
    return trimmed.startsWith("http://") ||
        trimmed.startsWith("https://") ||
        trimmed.startsWith("upi://") ||
        trimmed.startsWith("mailto:") ||
        trimmed.startsWith("tel:")
}
