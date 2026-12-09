package com.madhumangal.assist

import kotlin.math.max
import kotlin.math.min

/**
 * Pure coordinate geometry utilities for mapping ZXing ResultPoints, bitmap coordinates,
 * and Accessibility/AssistStructure screen coordinates into overlay pixel space.
 */
object ScreenCoordinateScaler {

    fun boundsFromResultPoints(
        points: List<Pair<Float, Float>>,
        imageWidth: Int,
        imageHeight: Int,
        paddingRatio: Float = 0.16f,
        minSizePx: Float = 44f
    ): ScreenBox? {
        if (points.isEmpty() || imageWidth <= 0 || imageHeight <= 0) return null

        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE

        for ((x, y) in points) {
            if (x.isNaN() || y.isNaN()) continue
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
            if (y > maxY) maxY = y
        }
        if (minX == Float.MAX_VALUE || minY == Float.MAX_VALUE) return null

        val rawW = (maxX - minX).coerceAtLeast(1f)
        val rawH = (maxY - minY).coerceAtLeast(1f)

        var padX = rawW * paddingRatio
        var padY = rawH * paddingRatio

        // 1D barcodes often return 2 collinear points with near-zero height or width.
        if (rawH < minSizePx && rawW >= minSizePx) {
            val targetH = max(minSizePx, rawW * 0.28f)
            padY = max(padY, (targetH - rawH) * 0.5f)
        } else if (rawW < minSizePx && rawH >= minSizePx) {
            val targetW = max(minSizePx, rawH * 0.28f)
            padX = max(padX, (targetW - rawW) * 0.5f)
        } else {
            padX = max(padX, minSizePx * 0.2f)
            padY = max(padY, minSizePx * 0.2f)
        }

        val left = (minX - padX).coerceIn(0f, imageWidth.toFloat())
        val top = (minY - padY).coerceIn(0f, imageHeight.toFloat())
        val right = (maxX + padX).coerceIn(0f, imageWidth.toFloat())
        val bottom = (maxY + padY).coerceIn(0f, imageHeight.toFloat())
        val box = ScreenBox(left, top, right, bottom)
        return box.takeIf { it.isValid }
    }

    fun scaleBox(
        box: ScreenBox,
        sourceWidth: Int,
        sourceHeight: Int,
        targetWidth: Int,
        targetHeight: Int,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        minWidth: Float = 16f,
        minHeight: Float = 16f
    ): ScreenBox {
        if (sourceWidth <= 0 || sourceHeight <= 0 || targetWidth <= 0 || targetHeight <= 0) {
            return box
        }
        val scaleX = targetWidth.toFloat() / sourceWidth.toFloat()
        val scaleY = targetHeight.toFloat() / sourceHeight.toFloat()

        val scaledLeft = (box.left * scaleX - offsetX).coerceIn(0f, targetWidth.toFloat())
        val scaledTop = (box.top * scaleY - offsetY).coerceIn(0f, targetHeight.toFloat())
        var scaledRight = (box.right * scaleX - offsetX).coerceIn(0f, targetWidth.toFloat())
        var scaledBottom = (box.bottom * scaleY - offsetY).coerceIn(0f, targetHeight.toFloat())

        if (scaledRight - scaledLeft < minWidth) {
            scaledRight = min(targetWidth.toFloat(), scaledLeft + minWidth)
        }
        if (scaledBottom - scaledTop < minHeight) {
            scaledBottom = min(targetHeight.toFloat(), scaledTop + minHeight)
        }
        return ScreenBox(scaledLeft, scaledTop, scaledRight, scaledBottom)
    }

    fun scaleResultToSpace(
        result: DualScreenScanResult,
        targetWidth: Int,
        targetHeight: Int,
        offsetX: Float = 0f,
        offsetY: Float = 0f
    ): DualScreenScanResult {
        if (targetWidth <= 0 || targetHeight <= 0) return result
        val srcW = result.sourceWidth.takeIf { it > 0 } ?: targetWidth
        val srcH = result.sourceHeight.takeIf { it > 0 } ?: targetHeight
        return result.copy(
            qrCodes = result.qrCodes.map { qr ->
                qr.copy(
                    bounds = scaleBox(qr.bounds, srcW, srcH, targetWidth, targetHeight, offsetX, offsetY, minWidth = 44f, minHeight = 44f)
                )
            },
            textBlocks = result.textBlocks.map { block ->
                block.copy(
                    bounds = scaleBox(block.bounds, srcW, srcH, targetWidth, targetHeight, offsetX, offsetY, minWidth = 28f, minHeight = 20f)
                )
            },
            sourceWidth = targetWidth,
            sourceHeight = targetHeight
        )
    }

    fun intersectionOverMinArea(a: ScreenBox, b: ScreenBox): Float {
        val overlapW = (min(a.right, b.right) - max(a.left, b.left)).coerceAtLeast(0f)
        val overlapH = (min(a.bottom, b.bottom) - max(a.top, b.top)).coerceAtLeast(0f)
        val intersection = overlapW * overlapH
        val minArea = min(a.area, b.area)
        return if (minArea <= 0f) 0f else intersection / minArea
    }

    fun deduplicateTextBlocks(blocks: List<DetectedTextBlock>): List<DetectedTextBlock> {
        val kept = mutableListOf<DetectedTextBlock>()
        for (candidate in blocks) {
            val normalized = candidate.text.trim().replace(WHITESPACE_REGEX, " ")
            if (normalized.isEmpty() || !candidate.bounds.isValid) continue
            val isDuplicate = kept.any { existing ->
                val existingNorm = existing.text.trim().replace(WHITESPACE_REGEX, " ")
                existingNorm.equals(normalized, ignoreCase = true) &&
                    intersectionOverMinArea(existing.bounds, candidate.bounds) >= 0.7f
            }
            if (!isDuplicate) {
                kept.add(candidate.copy(text = normalized))
            }
        }
        return kept
    }

    /**
     * Merges System Tree blocks and Pixel OCR blocks with bounding-box and text-context
     * alignment so Hybrid mode preserves complementary blocks without duplicating overlapping text.
     */
    fun mergeHybridTextBlocks(
        treeBlocks: List<DetectedTextBlock>,
        ocrBlocks: List<DetectedTextBlock>
    ): List<DetectedTextBlock> {
        val merged = mutableListOf<DetectedTextBlock>()
        for (block in deduplicateTextBlocks(treeBlocks)) {
            merged.add(block)
        }
        for (ocr in deduplicateTextBlocks(ocrBlocks)) {
            val ocrNorm = ocr.text.trim().replace(WHITESPACE_REGEX, " ")
            val matchIndex = merged.indexOfFirst { existing ->
                val existingNorm = existing.text.trim().replace(WHITESPACE_REGEX, " ")
                val overlap = intersectionOverMinArea(existing.bounds, ocr.bounds)
                overlap >= 0.55f && (
                    existingNorm.equals(ocrNorm, ignoreCase = true) ||
                        existingNorm.contains(ocrNorm, ignoreCase = true) ||
                        ocrNorm.contains(existingNorm, ignoreCase = true)
                    )
            }
            if (matchIndex < 0) {
                merged.add(ocr)
            } else {
                val existing = merged[matchIndex]
                if (ocrNorm.length > existing.text.length && ocr.bounds.area >= existing.bounds.area * 0.8f) {
                    merged[matchIndex] = ocr.copy(text = ocrNorm)
                }
            }
        }
        return merged.sortedWith(compareBy<DetectedTextBlock>({ it.bounds.top }, { it.bounds.left }))
    }

    private val WHITESPACE_REGEX = Regex("\\s+")
}
