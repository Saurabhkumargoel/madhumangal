package com.madhumangal.assist

import android.graphics.Bitmap
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.Result
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.multi.GenericMultipleBarcodeReader
import com.madhumangal.audio.VoiceAssistantManager
import java.util.EnumMap

/**
 * Optional pure-FOSS local OCR hook for extracting text blocks from a bitmap when
 * Accessibility / AssistStructure bounds are unavailable.
 */
fun interface ScreenBitmapOcrExtractor {
    fun extractTextBlocks(bitmap: Bitmap): List<DetectedTextBlock>
}

/**
 * Offline FOSS ZXing multi-QR/barcode decoder and dual-layer screen text fusion engine
 * operating strictly on in-memory Bitmaps and FOSS Android node bounds (zero disk writes,
 * zero proprietary SDKs). Always preserves BOTH QR codes and text blocks simultaneously.
 */
object ScreenQrOcrProcessor {

    @Volatile
    var optionalLocalOcrExtractor: ScreenBitmapOcrExtractor? = LocalBitmapOcrEngine()

    fun processBitmap(bitmap: Bitmap): DualScreenScanResult =
        process(
            bitmap = bitmap,
            structuredTextBlocks = emptyList(),
            targetWidth = bitmap.width,
            targetHeight = bitmap.height,
            captureBackend = "bitmap_only"
        )

    fun process(
        bitmap: Bitmap?,
        structuredTextBlocks: List<DetectedTextBlock> = emptyList(),
        targetWidth: Int = bitmap?.width ?: 0,
        targetHeight: Int = bitmap?.height ?: 0,
        captureBackend: String = "dual_foss",
        localOcrExtractor: ScreenBitmapOcrExtractor? = optionalLocalOcrExtractor,
        readingMode: ScreenReadingMode = ScreenReadingMode.HYBRID
    ): DualScreenScanResult {
        val rawQrCodes = if (bitmap != null && bitmap.width > 0 && bitmap.height > 0) {
            decodeAllQrCodesFromBitmap(bitmap)
        } else {
            emptyList()
        }

        val scaledQrCodes = if (bitmap != null && targetWidth > 0 && targetHeight > 0 &&
            (bitmap.width != targetWidth || bitmap.height != targetHeight)
        ) {
            rawQrCodes.map { qr ->
                qr.copy(
                    bounds = ScreenCoordinateScaler.scaleBox(
                        box = qr.bounds,
                        sourceWidth = bitmap.width,
                        sourceHeight = bitmap.height,
                        targetWidth = targetWidth,
                        targetHeight = targetHeight,
                        minWidth = 44f,
                        minHeight = 44f
                    )
                )
            }
        } else {
            rawQrCodes
        }

        val shouldRunOcr = readingMode != ScreenReadingMode.SYSTEM_TREE &&
            bitmap != null && bitmap.width > 0 && bitmap.height > 0 && localOcrExtractor != null
        val ocrTextBlocks = if (shouldRunOcr) {
            val extracted = runCatching { localOcrExtractor!!.extractTextBlocks(bitmap!!) }.getOrDefault(emptyList())
            val scaled = if (targetWidth > 0 && targetHeight > 0 && (bitmap!!.width != targetWidth || bitmap.height != targetHeight)) {
                extracted.map { block ->
                    block.copy(
                        bounds = ScreenCoordinateScaler.scaleBox(
                            box = block.bounds,
                            sourceWidth = bitmap.width,
                            sourceHeight = bitmap.height,
                            targetWidth = targetWidth,
                            targetHeight = targetHeight,
                            minWidth = 28f,
                            minHeight = 20f
                        )
                    )
                }
            } else {
                extracted
            }
            if (scaledQrCodes.isEmpty()) {
                scaled
            } else {
                scaled.filterNot { block ->
                    scaledQrCodes.any { qr ->
                        ScreenCoordinateScaler.intersectionOverMinArea(block.bounds, qr.bounds) >= 0.5f
                    }
                }
            }
        } else {
            emptyList()
        }

        val fusedText = when (readingMode) {
            ScreenReadingMode.SYSTEM_TREE -> ScreenCoordinateScaler.deduplicateTextBlocks(structuredTextBlocks)
            ScreenReadingMode.PIXEL_OCR -> ScreenCoordinateScaler.deduplicateTextBlocks(ocrTextBlocks)
            ScreenReadingMode.HYBRID -> ScreenCoordinateScaler.mergeHybridTextBlocks(structuredTextBlocks, ocrTextBlocks)
        }
        return fuseLayers(
            qrCodes = scaledQrCodes,
            textBlocks = fusedText,
            sourceWidth = targetWidth,
            sourceHeight = targetHeight,
            captureBackend = captureBackend,
            readingMode = readingMode,
            ocrEngineAvailable = readingMode == ScreenReadingMode.SYSTEM_TREE || localOcrExtractor != null
        )
    }

    /**
     * Combines QR code detections and text block detections into a single unified scan result
     * without ever dropping text when QR codes exist or dropping QR codes when text exists.
     */
    fun fuseLayers(
        qrCodes: List<DetectedQrCode>,
        textBlocks: List<DetectedTextBlock>,
        sourceWidth: Int,
        sourceHeight: Int,
        captureBackend: String = "dual_foss",
        readingMode: ScreenReadingMode = ScreenReadingMode.HYBRID,
        ocrEngineAvailable: Boolean = true
    ): DualScreenScanResult {
        val cleanQrs = deduplicateQrCodes(qrCodes)
        val cleanText = ScreenCoordinateScaler.deduplicateTextBlocks(textBlocks)
        return DualScreenScanResult(
            qrCodes = cleanQrs,
            textBlocks = cleanText,
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
            captureBackend = captureBackend,
            readingMode = readingMode,
            ocrEngineAvailable = ocrEngineAvailable
        )
    }

    fun decodeAllQrCodesFromBitmap(bitmap: Bitmap): List<DetectedQrCode> {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return emptyList()

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val source = RGBLuminanceSource(width, height, pixels)
        val binaryBitmap = BinaryBitmap(HybridBinarizer(source))

        val hints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java).apply {
            put(DecodeHintType.TRY_HARDER, true)
            put(DecodeHintType.ALSO_INVERTED, true)
        }

        val multiResults = runCatching {
            GenericMultipleBarcodeReader(MultiFormatReader()).decodeMultiple(binaryBitmap, hints).toList()
        }.getOrNull().orEmpty()

        val rawResults: List<Result> = if (multiResults.isNotEmpty()) {
            multiResults
        } else {
            runCatching {
                listOf(MultiFormatReader().decode(binaryBitmap, hints))
            }.getOrNull().orEmpty()
        }

        val detected = rawResults.mapNotNull { res ->
            val payload = res.text?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val pts = res.resultPoints?.mapNotNull { pt ->
                pt?.let { it.x to it.y }
            }.orEmpty()
            val box = ScreenCoordinateScaler.boundsFromResultPoints(pts, width, height)
                ?: ScreenBox(
                    left = (width * 0.25f),
                    top = (height * 0.25f),
                    right = (width * 0.75f),
                    bottom = (height * 0.55f)
                )
            DetectedQrCode(
                payload = payload,
                formatName = res.barcodeFormat?.name ?: "QR_CODE",
                bounds = box
            )
        }
        return deduplicateQrCodes(detected)
    }

    fun decodeQrFromBitmap(bitmap: Bitmap): String? =
        decodeAllQrCodesFromBitmap(bitmap).firstOrNull()?.payload

    private fun deduplicateQrCodes(qrs: List<DetectedQrCode>): List<DetectedQrCode> {
        val kept = mutableListOf<DetectedQrCode>()
        for (qr in qrs) {
            if (qr.payload.isBlank() || !qr.bounds.isValid) continue
            val isDuplicate = kept.any { existing ->
                existing.payload == qr.payload &&
                    ScreenCoordinateScaler.intersectionOverMinArea(existing.bounds, qr.bounds) >= 0.6f
            }
            if (!isDuplicate) kept.add(qr)
        }
        return kept
    }

    fun routeToAssistant(
        result: DualScreenScanResult,
        voiceAssistantManager: VoiceAssistantManager,
        shouldSpeakDetails: Boolean = true,
        isHindi: Boolean = false,
        accessibilityEnabled: Boolean = true,
        shouldSpeak: Boolean = true
    ) {
        if (!shouldSpeak) return
        val summary = ScreenScanIntentDetector.buildSpokenSummary(
            result = result,
            shouldSpeakDetails = shouldSpeakDetails,
            isHindi = isHindi,
            accessibilityEnabled = accessibilityEnabled
        )
        voiceAssistantManager.speak(summary)
    }
}
