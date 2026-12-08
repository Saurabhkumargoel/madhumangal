package com.madhumangal.assist

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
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
        val metrics = appCtx.resources.displayMetrics
        val screenW = metrics.widthPixels.coerceAtLeast(1)
        val screenH = metrics.heightPixels.coerceAtLeast(1)
        val accessibility = MadhumangalAccessibilityService.instance

        if (accessibility != null) {
            val textBlocks = accessibility.extractVisibleTextBlocks(screenW, screenH)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                accessibility.captureScreenBitmap { bitmap ->
                    val result = try {
                        ScreenQrOcrProcessor.process(
                            bitmap = bitmap,
                            structuredTextBlocks = textBlocks,
                            targetWidth = screenW,
                            targetHeight = screenH,
                            captureBackend = "accessibility_dual"
                        )
                    } finally {
                        bitmap?.recycle()
                    }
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

            // API 26-29: reuse MediaProjection consent if granted for QR bitmap, else present Accessibility text.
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
                    captureBackend = "accessibility_text_only"
                )
                presentScanResult(appCtx, result, scanIntent, voiceAssistantManager, isHindi, true)
                return
            }
        }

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

        // Prompt cleanly for screen-capture consent only when not yet granted.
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
        ScreenCaptureConsentStore.latestScanResult = result
        ScreenQrOcrProcessor.routeToAssistant(
            result = result,
            voiceAssistantManager = voiceAssistantManager,
            shouldSpeakDetails = scanIntent.shouldSpeakSummary,
            isHindi = isHindi,
            accessibilityEnabled = accessibilityEnabled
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
