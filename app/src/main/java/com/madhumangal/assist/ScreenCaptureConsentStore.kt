package com.madhumangal.assist

import android.content.Intent
import android.os.Build

/**
 * Thread-safe in-memory store for MediaProjection screen-capture consent and the latest
 * [DualScreenScanResult] handed to the overlay service or fallback activity.
 * Zero disk persistence for privacy.
 */
object ScreenCaptureConsentStore {

    private val lock = Any()
    private var grantedResultCode: Int? = null
    private var grantedDataIntent: Intent? = null

    @Volatile
    var latestScanResult: DualScreenScanResult? = null

    @Volatile
    var latestTreeBlocks: List<DetectedTextBlock> = emptyList()

    @Volatile
    var latestOcrBlocks: List<DetectedTextBlock> = emptyList()

    @Volatile
    var latestQrCodes: List<DetectedQrCode> = emptyList()

    @Volatile
    var activeReadingMode: ScreenReadingMode = ScreenReadingMode.HYBRID

    @Volatile
    var pendingScanIntent: ScreenScanIntent? = null

    fun cacheCapturedLayers(
        result: DualScreenScanResult,
        treeBlocks: List<DetectedTextBlock> = result.textBlocks.filter { it.source != TextBlockSource.LOCAL_OCR },
        ocrBlocks: List<DetectedTextBlock> = result.textBlocks.filter { it.source == TextBlockSource.LOCAL_OCR }
    ) {
        latestScanResult = result
        latestQrCodes = result.qrCodes
        if (treeBlocks.isNotEmpty()) latestTreeBlocks = treeBlocks
        if (ocrBlocks.isNotEmpty()) latestOcrBlocks = ocrBlocks
        activeReadingMode = result.readingMode
    }

    fun buildResultForMode(mode: ScreenReadingMode): DualScreenScanResult? {
        val base = latestScanResult ?: return null
        val mergedText = when (mode) {
            ScreenReadingMode.SYSTEM_TREE -> ScreenCoordinateScaler.deduplicateTextBlocks(latestTreeBlocks)
            ScreenReadingMode.PIXEL_OCR -> ScreenCoordinateScaler.deduplicateTextBlocks(latestOcrBlocks)
            ScreenReadingMode.HYBRID -> ScreenCoordinateScaler.mergeHybridTextBlocks(latestTreeBlocks, latestOcrBlocks)
        }
        activeReadingMode = mode
        return base.copy(
            textBlocks = mergedText,
            readingMode = mode,
            ocrEngineAvailable = mode == ScreenReadingMode.SYSTEM_TREE ||
                latestOcrBlocks.isNotEmpty() ||
                ScreenQrOcrProcessor.optionalLocalOcrExtractor != null
        ).also { latestScanResult = it }
    }

    fun saveConsent(resultCode: Int, data: Intent) {
        synchronized(lock) {
            grantedResultCode = resultCode
            grantedDataIntent = Intent(data)
        }
    }

    fun consumeConsentIfNeeded(): Pair<Int, Intent>? {
        synchronized(lock) {
            val code = grantedResultCode ?: return null
            val intent = grantedDataIntent ?: return null
            val copy = Intent(intent)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                // Android 14+ treats MediaProjection consent tokens as single-use.
                grantedResultCode = null
                grantedDataIntent = null
            }
            return code to copy
        }
    }

    fun hasValidConsent(): Boolean = synchronized(lock) {
        grantedResultCode != null && grantedDataIntent != null
    }

    fun clearConsent() {
        synchronized(lock) {
            grantedResultCode = null
            grantedDataIntent = null
        }
    }
}
