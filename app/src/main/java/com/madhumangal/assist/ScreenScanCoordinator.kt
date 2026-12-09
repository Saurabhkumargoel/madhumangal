package com.madhumangal.assist

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import com.madhumangal.audio.VoiceAssistantManager

/**
 * Coordinates hands-free voice-triggered and bubble-triggered screen scan across
 * FOSS Android APIs (AccessibilityService -> cached MediaProjection -> consent prompt).
 */
object ScreenScanCoordinator {

    private val mainHandler = Handler(Looper.getMainLooper())

    fun triggerHandsFreeScan(
        context: Context,
        scanIntent: ScreenScanIntent,
        voiceAssistantManager: VoiceAssistantManager,
        isHindi: Boolean = false
    ) {
        val appCtx = context.applicationContext
        ScreenScanOverlayService.dismissOverlay(appCtx)
        ScreenCaptureConsentStore.pendingScanIntent = scanIntent

        // Short delay ensures any previous overlay finishes detaching before capture.
        mainHandler.postDelayed({
            executeCaptureFlow(appCtx, scanIntent, voiceAssistantManager, isHindi)
        }, OVERLAY_DETACH_DELAY_MS)
    }

    private fun executeCaptureFlow(
        appCtx: Context,
        scanIntent: ScreenScanIntent,
        voiceAssistantManager: VoiceAssistantManager,
        isHindi: Boolean
    ) {
        if (scanIntent.captureMode == ScreenScanCaptureMode.MEDIA_PROJECTION_PIXEL) {
            triggerMediaProjectionFlow(appCtx, scanIntent, isHindi)
            return
        }

        val metrics = appCtx.resources.displayMetrics
        val screenW = metrics.widthPixels.coerceAtLeast(1)
        val screenH = metrics.heightPixels.coerceAtLeast(1)
        val accessibility = MadhumangalAccessibilityService.instance

        if (accessibility != null) {
            val textBlocks = accessibility.extractVisibleTextBlocks(screenW, screenH)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                accessibility.captureScreenBitmap { bitmap ->
                    val mode = ScreenReadingMode.fromCaptureMode(scanIntent.captureMode)
                    val result = try {
                        ScreenQrOcrProcessor.process(
                            bitmap = bitmap,
                            structuredTextBlocks = textBlocks,
                            targetWidth = screenW,
                            targetHeight = screenH,
                            captureBackend = "accessibility_dual",
                            readingMode = mode
                        )
                    } finally {
                        bitmap?.recycle()
                    }
                    ScreenCaptureConsentStore.cacheCapturedLayers(result, treeBlocks = textBlocks)
                    presentScanResult(
                        context = appCtx,
                        result = result,
                        scanIntent = scanIntent,
                        voiceAssistantManager = voiceAssistantManager,
                        isHindi = isHindi,
                        accessibilityEnabled = true
                    )
                }
                return
            }

            if (scanIntent.captureMode == ScreenScanCaptureMode.ACCESSIBILITY_ONLY) {
                if (textBlocks.isNotEmpty()) {
                    val result = ScreenQrOcrProcessor.fuseLayers(
                        qrCodes = emptyList(),
                        textBlocks = textBlocks,
                        sourceWidth = screenW,
                        sourceHeight = screenH,
                        captureBackend = "accessibility_text_only",
                        readingMode = ScreenReadingMode.SYSTEM_TREE
                    )
                    ScreenCaptureConsentStore.cacheCapturedLayers(result, treeBlocks = textBlocks)
                    presentScanResult(appCtx, result, scanIntent, voiceAssistantManager, isHindi, true)
                } else {
                    val msg = if (isHindi) "स्क्रीन पर टेक्स्ट नोड्स नहीं मिले। कैनवास/इमेज के लिए Screen Record आज़माएं।"
                    else "No readable text nodes found. Try Screen Record for canvas/image OCR & QR."
                    if (scanIntent.shouldSpeakSummary) voiceAssistantManager.speak(msg)
                    Toast.makeText(appCtx, msg, Toast.LENGTH_SHORT).show()
                }
                return
            }

            // API 26-29 AUTO: reuse MediaProjection consent if granted for QR bitmap, else present Accessibility text.
            val consent = ScreenCaptureConsentStore.consumeConsentIfNeeded()
            if (consent != null) {
                ScreenScanOverlayService.startMediaProjectionCapture(
                    context = appCtx,
                    resultCode = consent.first,
                    data = consent.second,
                    scanIntent = scanIntent,
                    isHindi = isHindi
                )
                return
            }
            if (!scanIntent.prioritizeQr && textBlocks.isNotEmpty()) {
                val result = ScreenQrOcrProcessor.fuseLayers(
                    qrCodes = emptyList(),
                    textBlocks = textBlocks,
                    sourceWidth = screenW,
                    sourceHeight = screenH,
                    captureBackend = "accessibility_text_only",
                    readingMode = ScreenReadingMode.SYSTEM_TREE
                )
                ScreenCaptureConsentStore.cacheCapturedLayers(result, treeBlocks = textBlocks)
                presentScanResult(appCtx, result, scanIntent, voiceAssistantManager, isHindi, true)
                return
            }
        } else if (scanIntent.captureMode == ScreenScanCaptureMode.ACCESSIBILITY_ONLY) {
            val msg = if (isHindi) "प्रॉम्प्ट-मुक्त Screen Capture के लिए Accessibility Text Reader चालू करें, या Screen Record उपयोग करें।"
            else "Enable Accessibility Text Reader for prompt-free Screen Capture, or use Screen Record."
            if (scanIntent.shouldSpeakSummary) voiceAssistantManager.speak(msg)
            Toast.makeText(appCtx, msg, Toast.LENGTH_LONG).show()
            return
        }

        triggerMediaProjectionFlow(appCtx, scanIntent, isHindi)
    }

    private fun triggerMediaProjectionFlow(appCtx: Context, scanIntent: ScreenScanIntent, isHindi: Boolean) {
        val savedConsent = ScreenCaptureConsentStore.consumeConsentIfNeeded()
        if (savedConsent != null) {
            ScreenScanOverlayService.startMediaProjectionCapture(
                context = appCtx,
                resultCode = savedConsent.first,
                data = savedConsent.second,
                scanIntent = scanIntent,
                isHindi = isHindi
            )
            return
        }
        // Prompt cleanly for MediaProjection screen-capture/recording consent.
        ScreenCapturePermissionActivity.launch(appCtx)
    }

    internal fun presentScanResult(
        context: Context,
        result: DualScreenScanResult,
        scanIntent: ScreenScanIntent,
        voiceAssistantManager: VoiceAssistantManager,
        isHindi: Boolean,
        accessibilityEnabled: Boolean
    ) {
        ScreenCaptureConsentStore.cacheCapturedLayers(result)
        ScreenQrOcrProcessor.routeToAssistant(
            result = result,
            voiceAssistantManager = voiceAssistantManager,
            shouldSpeakDetails = scanIntent.shouldSpeakSummary,
            isHindi = isHindi,
            accessibilityEnabled = accessibilityEnabled,
            shouldSpeak = scanIntent.shouldSpeakSummary
        )
        if (!result.isEmpty) {
            if (Settings.canDrawOverlays(context)) {
                ScreenScanOverlayService.showResult(context, result, isHindi)
            } else {
                ScreenScanFallbackActivity.launch(context, isHindi)
            }
        }
    }

    private const val OVERLAY_DETACH_DELAY_MS = 120L
}
