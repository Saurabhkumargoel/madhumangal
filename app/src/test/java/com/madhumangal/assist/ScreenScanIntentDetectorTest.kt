package com.madhumangal.assist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenScanIntentDetectorTest {

    @Test
    fun `detects English screen read and scan phrases with and without wake prefix`() {
        val cases = listOf(
            "read screen" to Pair(ScreenScanAction.READ_AND_OVERLAY, true),
            "Madhu, read screen" to Pair(ScreenScanAction.READ_AND_OVERLAY, true),
            "what is on my screen" to Pair(ScreenScanAction.READ_AND_OVERLAY, true),
            "hey madhu what's on my screen?" to Pair(ScreenScanAction.READ_AND_OVERLAY, true),
            "what’s on the screen?" to Pair(ScreenScanAction.READ_AND_OVERLAY, true),
            "screenshot and read" to Pair(ScreenScanAction.READ_AND_OVERLAY, true),
            "scan screen" to Pair(ScreenScanAction.SCAN_AND_OVERLAY, false),
            "Madhu scan qr on screen" to Pair(ScreenScanAction.SCAN_AND_OVERLAY, false)
        )

        for ((phrase, expected) in cases) {
            val intent = ScreenScanIntentDetector.detect(
                query = phrase,
                botName = "Madhu",
                wakeAliases = setOf("madhu", "मधु")
            )
            assertEquals("Action mismatch for '$phrase'", expected.first, intent.action)
            assertEquals("Speak flag mismatch for '$phrase'", expected.second, intent.shouldSpeakSummary)
        }
        assertTrue(
            ScreenScanIntentDetector.detect("scan qr on screen").prioritizeQr
        )
    }

    @Test
    fun `detects Hinglish screen read and scan phrases`() {
        val readIntent = ScreenScanIntentDetector.detect(
            query = "Madhu screen padho",
            botName = "Madhu",
            wakeAliases = setOf("madhu")
        )
        assertEquals(ScreenScanAction.READ_AND_OVERLAY, readIntent.action)
        assertTrue(readIntent.shouldSpeakSummary)

        val scanIntent = ScreenScanIntentDetector.detect(
            query = "screen scan karo",
            botName = "Madhu",
            wakeAliases = setOf("madhu")
        )
        assertEquals(ScreenScanAction.SCAN_AND_OVERLAY, scanIntent.action)
        assertFalse(scanIntent.shouldSpeakSummary)

        val whatsOnIntent = ScreenScanIntentDetector.detect("mere screen pe kya hai")
        assertEquals(ScreenScanAction.READ_AND_OVERLAY, whatsOnIntent.action)
        assertTrue(whatsOnIntent.shouldSpeakSummary)
    }

    @Test
    fun `detects Hindi Devanagari screen read and scan phrases`() {
        val readHindi = ScreenScanIntentDetector.detect(
            query = "मधु स्क्रीन पढ़ो",
            botName = "Madhu",
            wakeAliases = setOf("madhu", "मधु")
        )
        assertEquals(ScreenScanAction.READ_AND_OVERLAY, readHindi.action)
        assertTrue(readHindi.shouldSpeakSummary)

        val scanHindi = ScreenScanIntentDetector.detect("स्क्रीन स्कैन करो")
        assertEquals(ScreenScanAction.SCAN_AND_OVERLAY, scanHindi.action)

        val whatsOnHindi = ScreenScanIntentDetector.detect("स्क्रीन पर क्या है")
        assertEquals(ScreenScanAction.READ_AND_OVERLAY, whatsOnHindi.action)
        assertTrue(whatsOnHindi.shouldSpeakSummary)
    }

    @Test
    fun `strips custom assistant name dynamically and ignores unrelated commands`() {
        val customWake = ScreenScanIntentDetector.detect(
            query = "Jarvis, screen padho",
            botName = "Jarvis",
            wakeAliases = setOf("jarvis")
        )
        assertEquals(ScreenScanAction.READ_AND_OVERLAY, customWake.action)

        val nonScanQueries = listOf(
            "turn off screen",
            "increase screen brightness",
            "read my grocery notes",
            "what is the time",
            "set an alarm for 7 am"
        )
        for (query in nonScanQueries) {
            val result = ScreenScanIntentDetector.detect(query, botName = "Madhu", wakeAliases = setOf("madhu"))
            assertEquals("Unexpected match for '$query'", ScreenScanAction.NONE, result.action)
        }
    }

    @Test
    fun `spoken summary includes both QR and text when present simultaneously`() {
        val fused = DualScreenScanResult(
            qrCodes = listOf(
                DetectedQrCode(
                    payload = "https://f-droid.org",
                    formatName = "QR_CODE",
                    bounds = ScreenBox(100f, 100f, 300f, 300f)
                )
            ),
            textBlocks = listOf(
                DetectedTextBlock(
                    text = "Install FOSS App",
                    bounds = ScreenBox(80f, 340f, 420f, 400f),
                    source = TextBlockSource.ACCESSIBILITY
                )
            ),
            sourceWidth = 1080,
            sourceHeight = 2400
        )

        val summary = ScreenScanIntentDetector.buildSpokenSummary(
            result = fused,
            shouldSpeakDetails = true,
            isHindi = false
        )
        assertTrue(summary.contains("https://f-droid.org"))
        assertTrue(summary.contains("Install FOSS App"))
    }
}
