package com.madhumangal.assist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DualScreenScanFusionAndScalingTest {

    @Test
    fun `dual fusion preserves both QR codes and text blocks simultaneously even when overlapping`() {
        val qrList = listOf(
            DetectedQrCode(
                payload = "upi://pay?pa=demo@upi",
                formatName = "QR_CODE",
                bounds = ScreenBox(200f, 400f, 600f, 800f)
            ),
            DetectedQrCode(
                payload = "https://madhumangal.example.org",
                formatName = "QR_CODE",
                bounds = ScreenBox(220f, 900f, 520f, 1200f)
            )
        )
        val textList = listOf(
            DetectedTextBlock(
                text = "Pay Merchant",
                bounds = ScreenBox(220f, 420f, 580f, 480f), // overlaps QR bounds intentionally
                source = TextBlockSource.ACCESSIBILITY
            ),
            DetectedTextBlock(
                text = "Amount: Rs 250",
                bounds = ScreenBox(120f, 1300f, 720f, 1380f),
                source = TextBlockSource.ASSIST_STRUCTURE
            )
        )

        val result = ScreenQrOcrProcessor.fuseLayers(
            qrCodes = qrList,
            textBlocks = textList,
            sourceWidth = 1080,
            sourceHeight = 2400
        )

        assertTrue(result.hasQrCodes)
        assertTrue(result.hasTextBlocks)
        assertEquals(2, result.qrCodes.size)
        assertEquals(2, result.textBlocks.size)
        assertEquals("upi://pay?pa=demo@upi", result.qrCodes[0].payload)
        assertTrue(result.qrCodes[0].isUrl)
        assertEquals("Pay Merchant", result.textBlocks[0].text)
        assertEquals("Amount: Rs 250", result.textBlocks[1].text)
    }

    @Test
    fun `deduplicates repeated QR and text detections while preserving distinct items`() {
        val qrs = listOf(
            DetectedQrCode("https://example.com", "QR_CODE", ScreenBox(100f, 100f, 300f, 300f)),
            DetectedQrCode("https://example.com", "QR_CODE", ScreenBox(105f, 105f, 295f, 295f)),
            DetectedQrCode("https://example.com", "QR_CODE", ScreenBox(600f, 600f, 800f, 800f))
        )
        val texts = listOf(
            DetectedTextBlock("Hello   World", ScreenBox(40f, 40f, 300f, 90f), TextBlockSource.ACCESSIBILITY),
            DetectedTextBlock("Hello World", ScreenBox(42f, 42f, 298f, 88f), TextBlockSource.ACCESSIBILITY),
            DetectedTextBlock("Second Line", ScreenBox(40f, 120f, 300f, 170f), TextBlockSource.ACCESSIBILITY)
        )

        val result = ScreenQrOcrProcessor.fuseLayers(qrs, texts, 1080, 2400)
        assertEquals(2, result.qrCodes.size)
        assertEquals(2, result.textBlocks.size)
    }

    @Test
    fun `boundsFromResultPoints expands QR finder corners and 1D barcode lines safely`() {
        val qrPoints = listOf(120f to 300f, 120f to 140f, 280f to 140f)
        val qrBox = ScreenCoordinateScaler.boundsFromResultPoints(qrPoints, imageWidth = 1080, imageHeight = 2400)
        assertNotNull(qrBox)
        assertTrue(qrBox!!.left < 120f)
        assertTrue(qrBox.top < 140f)
        assertTrue(qrBox.right > 280f)
        assertTrue(qrBox.bottom > 300f)

        val barcodeLine = listOf(100f to 500f, 500f to 500f)
        val barcodeBox = ScreenCoordinateScaler.boundsFromResultPoints(barcodeLine, imageWidth = 1080, imageHeight = 2400)
        assertNotNull(barcodeBox)
        assertTrue(barcodeBox!!.height >= 44f)

        assertNull(ScreenCoordinateScaler.boundsFromResultPoints(emptyList(), 1080, 2400))
    }

    @Test
    fun `scaleResultToSpace scales coordinates accurately and subtracts overlay offset`() {
        val sourceResult = DualScreenScanResult(
            qrCodes = listOf(
                DetectedQrCode("https://foss.org", "QR_CODE", ScreenBox(100f, 200f, 200f, 300f))
            ),
            textBlocks = listOf(
                DetectedTextBlock("Scan me", ScreenBox(50f, 400f, 250f, 450f), TextBlockSource.ACCESSIBILITY)
            ),
            sourceWidth = 540,
            sourceHeight = 1200
        )

        val scaled = ScreenCoordinateScaler.scaleResultToSpace(
            result = sourceResult,
            targetWidth = 1080,
            targetHeight = 2400,
            offsetX = 0f,
            offsetY = 60f
        )

        val qrBox = scaled.qrCodes.first().bounds
        assertEquals(200f, qrBox.left, 0.01f)
        assertEquals(340f, qrBox.top, 0.01f)
        assertEquals(400f, qrBox.right, 0.01f)
        assertEquals(540f, qrBox.bottom, 0.01f)

        val textBox = scaled.textBlocks.first().bounds
        assertEquals(100f, textBox.left, 0.01f)
        assertEquals(740f, textBox.top, 0.01f)
        assertEquals(500f, textBox.right, 0.01f)
        assertEquals(840f, textBox.bottom, 0.01f)
    }
}
