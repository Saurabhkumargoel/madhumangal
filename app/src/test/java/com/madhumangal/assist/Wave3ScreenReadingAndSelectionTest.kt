package com.madhumangal.assist

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.view.ViewGroup
import android.widget.TextView
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.madhumangal.data.PreferencesRepository
import com.madhumangal.data.UserPreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Wave3ScreenReadingAndSelectionTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
    }

    @Test
    fun `live capture mode enum cycles and maps capture modes cleanly`() {
        assertEquals(ScreenReadingMode.PIXEL_OCR, ScreenReadingMode.SYSTEM_TREE.next())
        assertEquals(ScreenReadingMode.HYBRID, ScreenReadingMode.PIXEL_OCR.next())
        assertEquals(ScreenReadingMode.SYSTEM_TREE, ScreenReadingMode.HYBRID.next())

        assertEquals(ScreenScanCaptureMode.ACCESSIBILITY_ONLY, ScreenReadingMode.SYSTEM_TREE.toCaptureMode())
        assertEquals(ScreenScanCaptureMode.MEDIA_PROJECTION_PIXEL, ScreenReadingMode.PIXEL_OCR.toCaptureMode())
        assertEquals(ScreenScanCaptureMode.AUTO, ScreenReadingMode.HYBRID.toCaptureMode())

        assertEquals(ScreenReadingMode.SYSTEM_TREE, ScreenReadingMode.fromCaptureMode(ScreenScanCaptureMode.ACCESSIBILITY_ONLY))
        assertEquals(ScreenReadingMode.PIXEL_OCR, ScreenReadingMode.fromCaptureMode(ScreenScanCaptureMode.MEDIA_PROJECTION_PIXEL))
        assertEquals(ScreenReadingMode.HYBRID, ScreenReadingMode.fromCaptureMode(ScreenScanCaptureMode.AUTO))
    }

    @Test(timeout = 15_000)
    fun `overlay live mode switcher updates active mode and cached layers`() {
        val treeBlock = DetectedTextBlock("Tree Label", ScreenBox(10f, 10f, 200f, 60f), TextBlockSource.ACCESSIBILITY)
        val ocrBlock = DetectedTextBlock("Canvas OCR Text", ScreenBox(10f, 120f, 300f, 180f), TextBlockSource.LOCAL_OCR)
        val initial = DualScreenScanResult(
            qrCodes = listOf(DetectedQrCode("https://foss.org", "QR_CODE", ScreenBox(20f, 200f, 160f, 340f))),
            textBlocks = listOf(treeBlock, ocrBlock),
            sourceWidth = 1080,
            sourceHeight = 2400,
            readingMode = ScreenReadingMode.HYBRID
        )
        ScreenCaptureConsentStore.cacheCapturedLayers(initial, treeBlocks = listOf(treeBlock), ocrBlocks = listOf(ocrBlock))

        val switchedModes = mutableListOf<ScreenReadingMode>()
        val overlay = ScreenScanOverlayView(
            context = context,
            rawResult = initial,
            isHindi = false,
            accessibilityEnabled = true,
            onCopyText = {},
            onOpenLink = {},
            onSpeakText = {},
            onSpeakAll = {},
            onCopyAll = {},
            onOpenAccessibilitySettings = {},
            onSwitchReadingMode = { mode -> switchedModes.add(mode) },
            onClose = {}
        )

        val buttons = collectTextViews(overlay).associateBy { it.text.toString() }
        assertTrue(buttons.containsKey("Tree"))
        assertTrue(buttons.containsKey("OCR"))
        assertTrue(buttons.containsKey("Hybrid"))

        buttons.getValue("OCR").performClick()
        assertEquals(listOf(ScreenReadingMode.PIXEL_OCR), switchedModes)

        val ocrOnly = ScreenCaptureConsentStore.buildResultForMode(ScreenReadingMode.PIXEL_OCR)
        assertNotNull(ocrOnly)
        assertEquals(1, ocrOnly!!.textBlocks.size)
        assertEquals("Canvas OCR Text", ocrOnly.textBlocks[0].text)
        assertEquals(1, ocrOnly.qrCodes.size)

        val treeOnly = ScreenCaptureConsentStore.buildResultForMode(ScreenReadingMode.SYSTEM_TREE)
        assertEquals(1, treeOnly!!.textBlocks.size)
        assertEquals("Tree Label", treeOnly.textBlocks[0].text)
    }

    @Test(timeout = 15_000)
    fun `autoSpeakOnScreenCapture defaults to OFF and persists across updates`() = runTest {
        assertFalse(UserPreferences().autoSpeakOnScreenCapture)
        val repo = PreferencesRepository(context)
        assertFalse(repo.userPreferencesFlow.first().autoSpeakOnScreenCapture)

        repo.updateAutoSpeakOnScreenCapture(true)
        assertTrue(repo.userPreferencesFlow.first().autoSpeakOnScreenCapture)

        repo.updateAutoSpeakOnScreenCapture(false)
        assertFalse(repo.userPreferencesFlow.first().autoSpeakOnScreenCapture)
    }

    @Test(timeout = 15_000)
    fun `hybrid processor extracts both QR and full text without short-circuiting`() {
        val payload = "https://f-droid.org/packages/io.github.fossrevive.madhumangal"
        val qrBitmap = renderQrBitmap(payload)
        val treeBlocks = listOf(
            DetectedTextBlock("System Title", ScreenBox(20f, 40f, 300f, 90f), TextBlockSource.ACCESSIBILITY)
        )
        val ocrExtractor = ScreenBitmapOcrExtractor {
            listOf(
                DetectedTextBlock("System Title", ScreenBox(22f, 42f, 298f, 88f), TextBlockSource.LOCAL_OCR),
                DetectedTextBlock("Image Banner Text", ScreenBox(20f, 520f, 400f, 580f), TextBlockSource.LOCAL_OCR)
            )
        }

        val result = ScreenQrOcrProcessor.process(
            bitmap = qrBitmap,
            structuredTextBlocks = treeBlocks,
            targetWidth = 600,
            targetHeight = 800,
            captureBackend = "hybrid_test",
            localOcrExtractor = ocrExtractor,
            readingMode = ScreenReadingMode.HYBRID
        )
        qrBitmap.recycle()

        assertTrue(result.hasQrCodes)
        assertEquals(payload, result.qrCodes.first().payload)
        assertTrue(result.hasTextBlocks)
        assertEquals(2, result.textBlocks.size)
        assertTrue(result.textBlocks.any { it.text == "System Title" })
        assertTrue(result.textBlocks.any { it.text == "Image Banner Text" })
    }

    @Test
    fun `selected text system action builds ACTION_PROCESS_TEXT and ACTION_SEND chooser`() {
        val sample = "Madhumangal FOSS screen text"
        val processIntent = ScreenTextSystemActions.buildProcessTextIntent(sample)
        assertEquals(Intent.ACTION_PROCESS_TEXT, processIntent.action)
        assertEquals("text/plain", processIntent.type)
        assertEquals(sample, processIntent.getStringExtra(Intent.EXTRA_PROCESS_TEXT))
        assertTrue(processIntent.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, false))

        val shareIntent = ScreenTextSystemActions.buildShareTextIntent(sample)
        assertEquals(Intent.ACTION_SEND, shareIntent.action)
        assertEquals(sample, shareIntent.getStringExtra(Intent.EXTRA_TEXT))

        val chooser = ScreenTextSystemActions.buildSystemTextActionChooser(sample, "Text actions")
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        @Suppress("DEPRECATION")
        val initialIntents = chooser.getParcelableArrayExtra(Intent.EXTRA_INITIAL_INTENTS)
        assertNotNull(initialIntents)
        assertEquals(1, initialIntents!!.size)
        val embeddedProcess = initialIntents[0] as Intent
        assertEquals(Intent.ACTION_PROCESS_TEXT, embeddedProcess.action)
        assertEquals(sample, embeddedProcess.getStringExtra(Intent.EXTRA_PROCESS_TEXT))
    }

    private fun renderQrBitmap(payload: String): Bitmap {
        val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 200, 200)
        val bitmap = Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        for (x in 0 until 200) {
            for (y in 0 until 200) {
                if (matrix.get(x, y)) bitmap.setPixel(100 + x, 150 + y, Color.BLACK)
            }
        }
        return bitmap
    }

    private fun collectTextViews(root: android.view.View): List<TextView> {
        val out = mutableListOf<TextView>()
        if (root is TextView) out.add(root)
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                out.addAll(collectTextViews(root.getChildAt(i)))
            }
        }
        return out
    }
}
