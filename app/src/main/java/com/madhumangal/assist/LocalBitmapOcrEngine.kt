package com.madhumangal.assist

import android.graphics.Bitmap

/**
 * Pure-FOSS offline bitmap OCR extractor using adaptive Otsu binarization,
 * horizontal/vertical projection segmentation, and normalized 5x7 glyph matching.
 */
class LocalBitmapOcrEngine : ScreenBitmapOcrExtractor {

    override fun extractTextBlocks(bitmap: Bitmap): List<DetectedTextBlock> {
        val srcW = bitmap.width
        val srcH = bitmap.height
        if (srcW < 8 || srcH < 8) return emptyList()

        val maxDim = 960
        val scale = if (srcW > maxDim || srcH > maxDim) {
            maxOf(srcW.toFloat() / maxDim, srcH.toFloat() / maxDim)
        } else {
            1f
        }
        val workW = (srcW / scale).toInt().coerceAtLeast(1)
        val workH = (srcH / scale).toInt().coerceAtLeast(1)
        val workBitmap = if (scale > 1f) Bitmap.createScaledBitmap(bitmap, workW, workH, true) else bitmap

        return try {
            val luma = extractLuminance(workBitmap, workW, workH)
            val threshold = computeOtsuThreshold(luma)
            val darkInk = buildBinaryMask(luma, threshold, invert = false)
            val lightInk = buildBinaryMask(luma, threshold, invert = true)

            val darkBlocks = extractFromMask(darkInk, workW, workH, scale)
            val lightBlocks = extractFromMask(lightInk, workW, workH, scale)
            val chosen = if (scoreBlocks(lightBlocks) > scoreBlocks(darkBlocks)) lightBlocks else darkBlocks
            ScreenCoordinateScaler.deduplicateTextBlocks(chosen)
        } finally {
            if (workBitmap !== bitmap) workBitmap.recycle()
        }
    }

    private fun extractLuminance(bitmap: Bitmap, w: Int, h: Int): IntArray {
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val luma = IntArray(w * h)
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            luma[i] = (r * 77 + g * 150 + b * 29) shr 8
        }
        return luma
    }

    private fun computeOtsuThreshold(luma: IntArray): Int {
        val hist = IntArray(256)
        for (v in luma) hist[v]++
        val total = luma.size
        var sum = 0L
        for (i in 0..255) sum += i.toLong() * hist[i]
        var sumB = 0L
        var wB = 0
        var maxVar = -1.0
        var best = 128
        for (t in 0..255) {
            wB += hist[t]
            if (wB == 0) continue
            val wF = total - wB
            if (wF == 0) break
            sumB += t.toLong() * hist[t]
            val mB = sumB.toDouble() / wB
            val mF = (sum - sumB).toDouble() / wF
            val diff = mB - mF
            val between = wB.toDouble() * wF * diff * diff
            if (between > maxVar) {
                maxVar = between
                best = t
            }
        }
        return best
    }

    private fun buildBinaryMask(luma: IntArray, threshold: Int, invert: Boolean): BooleanArray {
        val mask = BooleanArray(luma.size)
        for (i in luma.indices) {
            mask[i] = if (invert) luma[i] > threshold else luma[i] <= threshold
        }
        return mask
    }

    private fun extractFromMask(mask: BooleanArray, w: Int, h: Int, scale: Float): List<DetectedTextBlock> {
        val rowCounts = IntArray(h)
        for (y in 0 until h) {
            var count = 0
            val offset = y * w
            for (x in 0 until w) {
                if (mask[offset + x]) count++
            }
            rowCounts[y] = count
        }

        val bands = mutableListOf<IntRange>()
        var y = 0
        while (y < h) {
            if (rowCounts[y] in 2..(w * 85 / 100)) {
                val start = y
                while (y < h && rowCounts[y] in 1..(w * 90 / 100)) y++
                val end = y - 1
                if (end - start + 1 in 5..140) bands.add(start..end)
            } else {
                y++
            }
        }

        val blocks = mutableListOf<DetectedTextBlock>()
        for (band in bands) {
            blocks.addAll(extractLineWords(mask, w, band, scale))
        }
        return blocks
    }

    private fun extractLineWords(
        mask: BooleanArray,
        w: Int,
        band: IntRange,
        scale: Float
    ): List<DetectedTextBlock> {
        val lineH = band.last - band.first + 1
        val colHasInk = BooleanArray(w)
        for (x in 0 until w) {
            for (y in band) {
                if (mask[y * w + x]) {
                    colHasInk[x] = true
                    break
                }
            }
        }

        val charBoxes = mutableListOf<IntArray>()
        var x = 0
        while (x < w) {
            if (colHasInk[x]) {
                val cLeft = x
                while (x < w && colHasInk[x]) x++
                val cRight = x - 1
                val cW = cRight - cLeft + 1
                if (cW in 1..(lineH * 2).coerceAtLeast(12)) {
                    val trimmed = trimVerticalBounds(mask, w, cLeft, cRight, band)
                    if (trimmed != null) charBoxes.add(trimmed)
                }
            } else {
                x++
            }
        }
        if (charBoxes.isEmpty()) return emptyList()

        val wordGap = (lineH * 0.45f).toInt().coerceAtLeast(3)
        val result = mutableListOf<DetectedTextBlock>()
        var groupStart = 0
        for (i in 1..charBoxes.size) {
            val isEnd = i == charBoxes.size || (charBoxes[i][0] - charBoxes[i - 1][2]) > wordGap
            if (isEnd) {
                val slice = charBoxes.subList(groupStart, i)
                val wordText = decodeWord(mask, w, slice)
                if (wordText.any { it.isLetterOrDigit() }) {
                    val left = slice.minOf { it[0] } * scale
                    val top = slice.minOf { it[1] } * scale
                    val right = (slice.maxOf { it[2] } + 1) * scale
                    val bottom = (slice.maxOf { it[3] } + 1) * scale
                    val box = ScreenBox(left, top, right, bottom)
                    if (box.isValid) {
                        result.add(DetectedTextBlock(wordText, box, TextBlockSource.LOCAL_OCR))
                    }
                }
                groupStart = i
            }
        }
        return result
    }

    private fun trimVerticalBounds(
        mask: BooleanArray,
        w: Int,
        left: Int,
        right: Int,
        band: IntRange
    ): IntArray? {
        var top = band.last + 1
        var bottom = band.first - 1
        for (y in band) {
            for (x in left..right) {
                if (mask[y * w + x]) {
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                    break
                }
            }
        }
        if (bottom < top) return null
        val h = bottom - top + 1
        if (h < 3) return null
        return intArrayOf(left, top, right, bottom)
    }

    private fun decodeWord(mask: BooleanArray, w: Int, charBoxes: List<IntArray>): String {
        val sb = StringBuilder(charBoxes.size)
        for (box in charBoxes) {
            val cL = box[0]
            val cT = box[1]
            val cR = box[2]
            val cB = box[3]
            val cW = cR - cL + 1
            val cH = cB - cT + 1
            val grid = BooleanArray(LocalOcrGlyphTemplates.GRID_W * LocalOcrGlyphTemplates.GRID_H)
            for (gy in 0 until LocalOcrGlyphTemplates.GRID_H) {
                val y0 = cT + (gy * cH) / LocalOcrGlyphTemplates.GRID_H
                val y1 = (cT + ((gy + 1) * cH) / LocalOcrGlyphTemplates.GRID_H - 1).coerceAtLeast(y0)
                for (gx in 0 until LocalOcrGlyphTemplates.GRID_W) {
                    val x0 = cL + (gx * cW) / LocalOcrGlyphTemplates.GRID_W
                    val x1 = (cL + ((gx + 1) * cW) / LocalOcrGlyphTemplates.GRID_W - 1).coerceAtLeast(x0)
                    var hits = 0
                    var total = 0
                    for (py in y0..y1) {
                        for (px in x0..x1) {
                            total++
                            if (mask[py * w + px]) hits++
                        }
                    }
                    grid[gy * LocalOcrGlyphTemplates.GRID_W + gx] = hits * 2 >= total
                }
            }
            LocalOcrGlyphTemplates.matchGlyph(grid, cW, cH)?.let { sb.append(it) }
        }
        return sb.toString()
    }

    private fun scoreBlocks(blocks: List<DetectedTextBlock>): Int =
        blocks.sumOf { block -> block.text.count { it.isLetterOrDigit() } }
}
