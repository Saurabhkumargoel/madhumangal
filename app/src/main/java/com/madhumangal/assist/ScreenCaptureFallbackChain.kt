package com.madhumangal.assist

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color

enum class CaptureLayerSource {
    VOICE_INTERACTION_SCREENSHOT,
    SHIZUKU_SCREENCAP,
    TRANSLUCENT_MEDIA_PROJECTION,
    ASSIST_STRUCTURE_ONLY
}

data class CapturedBitmapFrame<B>(
    val bitmap: B,
    val width: Int,
    val height: Int,
    val isNonBlank: Boolean
)

data class FallbackCaptureOutcome(
    val source: CaptureLayerSource,
    val result: DualScreenScanResult,
    val launchedMediaProjection: Boolean = false
)

interface ScreenCaptureBackend<B> {
    fun consumeAssistScreenshot(): CapturedBitmapFrame<B>?
    fun isShizukuScreencapAvailable(): Boolean
    fun captureViaShizukuScreencap(): CapturedBitmapFrame<B>?
    fun launchTranslucentMediaProjection(assistTextBlocks: List<DetectedTextBlock>): Boolean
    fun processBitmapWithAssistText(
        frame: CapturedBitmapFrame<B>,
        assistTextBlocks: List<DetectedTextBlock>,
        captureBackend: String,
        readingMode: ScreenReadingMode
    ): DualScreenScanResult
    fun recycleFrame(frame: CapturedBitmapFrame<B>) {}
}

/**
 * Deterministic multi-layer screen capture fallback chain (zero AccessibilityService):
 * (a) VoiceInteractionSession.onHandleScreenshot(bitmap) if non-null & non-blank;
 * (b) Shizuku `screencap -p` as shell UID when Shizuku is alive & permitted;
 * (c) Same-screen translucent MediaProjection capture (only if (a) & (b) are unavailable);
 * (d) Combine extracted bitmap OCR/QR with any non-empty AssistStructure text.
 */
class ScreenCaptureFallbackChain<B>(
    private val backend: ScreenCaptureBackend<B>
) {

    fun execute(
        assistTextBlocks: List<DetectedTextBlock> = emptyList(),
        readingMode: ScreenReadingMode = ScreenReadingMode.HYBRID,
        fallbackWidth: Int = 1080,
        fallbackHeight: Int = 2400
    ): FallbackCaptureOutcome? {
        val assistFrame = runCatching { backend.consumeAssistScreenshot() }.getOrNull()
        if (assistFrame != null) {
            if (assistFrame.isNonBlank && assistFrame.width > 0 && assistFrame.height > 0) {
                val result = try {
                    backend.processBitmapWithAssistText(
                        frame = assistFrame,
                        assistTextBlocks = assistTextBlocks,
                        captureBackend = BACKEND_VOICE_SESSION,
                        readingMode = readingMode
                    )
                } finally {
                    runCatching { backend.recycleFrame(assistFrame) }
                }
                return FallbackCaptureOutcome(
                    source = CaptureLayerSource.VOICE_INTERACTION_SCREENSHOT,
                    result = result,
                    launchedMediaProjection = false
                )
            }
            runCatching { backend.recycleFrame(assistFrame) }
        }

        if (runCatching { backend.isShizukuScreencapAvailable() }.getOrDefault(false)) {
            val shizukuFrame = runCatching { backend.captureViaShizukuScreencap() }.getOrNull()
            if (shizukuFrame != null) {
                if (shizukuFrame.isNonBlank && shizukuFrame.width > 0 && shizukuFrame.height > 0) {
                    val result = try {
                        backend.processBitmapWithAssistText(
                            frame = shizukuFrame,
                            assistTextBlocks = assistTextBlocks,
                            captureBackend = BACKEND_SHIZUKU_SCREENCAP,
                            readingMode = readingMode
                        )
                    } finally {
                        runCatching { backend.recycleFrame(shizukuFrame) }
                    }
                    return FallbackCaptureOutcome(
                        source = CaptureLayerSource.SHIZUKU_SCREENCAP,
                        result = result,
                        launchedMediaProjection = false
                    )
                }
                runCatching { backend.recycleFrame(shizukuFrame) }
            }
        }

        val launchedMp = runCatching { backend.launchTranslucentMediaProjection(assistTextBlocks) }
            .getOrDefault(false)
        if (launchedMp) {
            return FallbackCaptureOutcome(
                source = CaptureLayerSource.TRANSLUCENT_MEDIA_PROJECTION,
                result = DualScreenScanResult(
                    textBlocks = ScreenCoordinateScaler.deduplicateTextBlocks(assistTextBlocks),
                    sourceWidth = fallbackWidth,
                    sourceHeight = fallbackHeight,
                    captureBackend = BACKEND_MEDIA_PROJECTION_PENDING,
                    readingMode = readingMode
                ),
                launchedMediaProjection = true
            )
        }

        if (assistTextBlocks.isNotEmpty()) {
            val fused = ScreenQrOcrProcessor.fuseLayers(
                qrCodes = emptyList(),
                textBlocks = assistTextBlocks,
                sourceWidth = fallbackWidth,
                sourceHeight = fallbackHeight,
                captureBackend = BACKEND_ASSIST_TEXT_ONLY,
                readingMode = readingMode
            )
            return FallbackCaptureOutcome(
                source = CaptureLayerSource.ASSIST_STRUCTURE_ONLY,
                result = fused,
                launchedMediaProjection = false
            )
        }

        return null
    }

    companion object {
        const val BACKEND_VOICE_SESSION = "voice_session_screenshot"
        const val BACKEND_SHIZUKU_SCREENCAP = "shizuku_screencap"
        const val BACKEND_MEDIA_PROJECTION_PENDING = "translucent_media_projection_pending"
        const val BACKEND_ASSIST_TEXT_ONLY = "assist_structure_only"
    }
}

object ScreenBitmapValidator {
    private const val GRID_SAMPLES = 12
    private val PNG_MAGIC = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

    fun isBitmapNonBlank(bitmap: Bitmap?): Boolean {
        if (bitmap == null || bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
            return false
        }
        val stepX = (bitmap.width / GRID_SAMPLES).coerceAtLeast(1)
        val stepY = (bitmap.height / GRID_SAMPLES).coerceAtLeast(1)
        var firstVisiblePixel: Int? = null
        var sawColorVariance = false

        var y = stepY / 2
        while (y < bitmap.height) {
            var x = stepX / 2
            while (x < bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                if (Color.alpha(pixel) > 0) {
                    if (firstVisiblePixel == null) {
                        firstVisiblePixel = pixel
                    } else if (pixel != firstVisiblePixel) {
                        sawColorVariance = true
                        break
                    }
                }
                x += stepX
            }
            if (sawColorVariance) break
            y += stepY
        }
        return sawColorVariance
    }

    fun decodeScreencapPng(bytes: ByteArray): Bitmap? {
        if (bytes.size <= PNG_MAGIC.size) return null
        for (i in PNG_MAGIC.indices) {
            if (bytes[i] != PNG_MAGIC[i]) return null
        }
        return runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }
}

internal class AndroidScreenCaptureBackend(
    private val context: Context,
    private val scanIntent: ScreenScanIntent,
    private val isHindi: Boolean,
    private val assistBitmap: Bitmap?,
    private val targetWidth: Int,
    private val targetHeight: Int
) : ScreenCaptureBackend<Bitmap> {

    private var assistConsumed = false

    override fun consumeAssistScreenshot(): CapturedBitmapFrame<Bitmap>? {
        if (assistConsumed) return null
        assistConsumed = true
        val bmp = assistBitmap ?: return null
        if (bmp.isRecycled) return null
        return CapturedBitmapFrame(
            bitmap = bmp,
            width = bmp.width,
            height = bmp.height,
            isNonBlank = ScreenBitmapValidator.isBitmapNonBlank(bmp)
        )
    }

    override fun isShizukuScreencapAvailable(): Boolean =
        ShizukuReflectionBridge.pingBinder() && ShizukuReflectionBridge.isPermissionGranted()

    override fun captureViaShizukuScreencap(): CapturedBitmapFrame<Bitmap>? {
        val outcome = ShizukuReflectionBridge.executeAllowlistedCommandBytes(listOf("screencap", "-p"))
        if (!outcome.success || outcome.stdoutBytes.isEmpty()) return null
        val bmp = ScreenBitmapValidator.decodeScreencapPng(outcome.stdoutBytes) ?: return null
        return CapturedBitmapFrame(
            bitmap = bmp,
            width = bmp.width,
            height = bmp.height,
            isNonBlank = ScreenBitmapValidator.isBitmapNonBlank(bmp)
        )
    }

    override fun launchTranslucentMediaProjection(assistTextBlocks: List<DetectedTextBlock>): Boolean {
        ScreenCaptureConsentStore.setPendingAssistContext(null, assistTextBlocks)
        ScreenCaptureConsentStore.pendingScanIntent = scanIntent
        val savedConsent = ScreenCaptureConsentStore.consumeConsentIfNeeded()
        if (savedConsent != null) {
            ScreenScanOverlayService.startMediaProjectionCapture(
                context = context,
                resultCode = savedConsent.first,
                data = savedConsent.second,
                scanIntent = scanIntent,
                isHindi = isHindi
            )
            return true
        }
        ScreenCapturePermissionActivity.launch(context)
        return true
    }

    override fun processBitmapWithAssistText(
        frame: CapturedBitmapFrame<Bitmap>,
        assistTextBlocks: List<DetectedTextBlock>,
        captureBackend: String,
        readingMode: ScreenReadingMode
    ): DualScreenScanResult = ScreenQrOcrProcessor.process(
        bitmap = frame.bitmap,
        structuredTextBlocks = assistTextBlocks,
        targetWidth = targetWidth,
        targetHeight = targetHeight,
        captureBackend = captureBackend,
        readingMode = readingMode
    )

    override fun recycleFrame(frame: CapturedBitmapFrame<Bitmap>) {
        if (!frame.bitmap.isRecycled) {
            frame.bitmap.recycle()
        }
    }
}
