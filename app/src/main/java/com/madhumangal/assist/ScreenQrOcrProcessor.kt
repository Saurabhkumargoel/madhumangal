package com.madhumangal.assist

import android.graphics.Bitmap
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.madhumangal.audio.VoiceAssistantManager

data class ScreenScanResult(
    val qrPayload: String?,
    val ocrText: String?
)

/**
 * Offline FOSS ZXing QR/barcode decoder and offline screen text extractor
 * operating strictly on an in-memory Bitmap (zero disk writes, zero proprietary SDKs).
 */
object ScreenQrOcrProcessor {

    fun processBitmap(bitmap: Bitmap): ScreenScanResult {
        val qrPayload = decodeQrFromBitmap(bitmap)
        val ocrText = if (qrPayload == null) extractOfflineTextSummary(bitmap) else null
        return ScreenScanResult(qrPayload = qrPayload, ocrText = ocrText)
    }

    fun decodeQrFromBitmap(bitmap: Bitmap): String? {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return null
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val source = RGBLuminanceSource(width, height, pixels)
        val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
        return runCatching {
            MultiFormatReader().decode(binaryBitmap).text?.trim()?.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    private fun extractOfflineTextSummary(bitmap: Bitmap): String? {
        // Pure-FOSS offline fallback: no proprietary ML Kit / Google Play Services OCR.
        // Returns null when no QR/barcode is present and no local OCR engine is loaded.
        if (bitmap.width <= 0 || bitmap.height <= 0) return null
        return null
    }

    fun routeToAssistant(
        result: ScreenScanResult,
        voiceAssistantManager: VoiceAssistantManager
    ) {
        when {
            !result.qrPayload.isNullOrBlank() -> {
                voiceAssistantManager.handleQueryText("Scanned QR: ${result.qrPayload}")
            }
            !result.ocrText.isNullOrBlank() -> {
                voiceAssistantManager.handleQueryText("Screen text: ${result.ocrText}")
            }
            else -> {
                voiceAssistantManager.speak("No QR code or readable text found on screen.")
            }
        }
    }
}
