package com.madhumangal.assist

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import com.madhumangal.audio.VoiceAssistantManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Coordinates hands-free voice-triggered and bubble-triggered screen scan across
 * VoiceInteractionSession screenshot -> Shizuku screencap -p -> same-screen translucent
 * MediaProjection -> AssistStructure text fusion, without ever opening MainActivity.
 */
object ScreenScanCoordinator {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val coordinatorScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun triggerHandsFreeScan(
        context: Context,
        scanIntent: ScreenScanIntent,
        voiceAssistantManager: VoiceAssistantManager?,
        isHindi: Boolean = false
    ) {
        val appCtx = context.applicationContext
        ScreenScanOverlayService.dismissOverlay(appCtx)
        FloatingAssistBubbleService.setTemporarilyHidden(true)
        ScreenCaptureConsentStore.pendingScanIntent = scanIntent

        // Short delay ensures any previous overlay finishes detaching before capture.
        mainHandler.postDelayed({
            executeCaptureFlow(appCtx, scanIntent, voiceAssistantManager, isHindi)
        }, OVERLAY_DETACH_DELAY_MS)
    }

    private fun executeCaptureFlow(
        appCtx: Context,
        scanIntent: ScreenScanIntent,
        voiceAssistantManager: VoiceAssistantManager?,
        isHindi: Boolean
    ) {
        val metrics = appCtx.resources.displayMetrics
        val screenW = metrics.widthPixels.coerceAtLeast(1)
        val screenH = metrics.heightPixels.coerceAtLeast(1)
        val accessibility = MadhumangalAccessibilityService.instance

        if (scanIntent.captureMode == ScreenScanCaptureMode.ACCESSIBILITY_ONLY && accessibility != null) {
            val textBlocks = accessibility.extractVisibleTextBlocks(screenW, screenH)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                accessibility.captureScreenBitmap { bitmap ->
                    if (bitmap != null || textBlocks.isNotEmpty()) {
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
                        ScreenCaptureConsentStore.clearPendingAssistContext()
                        ScreenCaptureConsentStore.cacheCapturedLayers(result, treeBlocks = textBlocks)
                        FloatingAssistBubbleService.setTemporarilyHidden(false)
                        presentScanResult(appCtx, result, scanIntent, voiceAssistantManager, isHindi, true)
                    } else {
                        runFallbackChainAsync(appCtx, scanIntent, voiceAssistantManager, isHindi, screenW, screenH)
                    }
                }
                return
            } else if (textBlocks.isNotEmpty()) {
                val result = ScreenQrOcrProcessor.fuseLayers(
                    qrCodes = emptyList(),
                    textBlocks = textBlocks,
                    sourceWidth = screenW,
                    sourceHeight = screenH,
                    captureBackend = "accessibility_text_only",
                    readingMode = ScreenReadingMode.SYSTEM_TREE
                )
                ScreenCaptureConsentStore.clearPendingAssistContext()
                ScreenCaptureConsentStore.cacheCapturedLayers(result, treeBlocks = textBlocks)
                FloatingAssistBubbleService.setTemporarilyHidden(false)
                presentScanResult(appCtx, result, scanIntent, voiceAssistantManager, isHindi, true)
                return
            }
        }

        runFallbackChainAsync(appCtx, scanIntent, voiceAssistantManager, isHindi, screenW, screenH)
    }

    private fun runFallbackChainAsync(
        appCtx: Context,
        scanIntent: ScreenScanIntent,
        voiceAssistantManager: VoiceAssistantManager?,
        isHindi: Boolean,
        screenW: Int,
        screenH: Int
    ) {
        val assistBitmap = ScreenCaptureConsentStore.consumePendingAssistBitmap()
        val assistBlocks = ScreenCaptureConsentStore.consumePendingAssistBlocks()
        val readingMode = ScreenReadingMode.fromCaptureMode(scanIntent.captureMode)

        coordinatorScope.launch {
            val backend = AndroidScreenCaptureBackend(
                context = appCtx,
                scanIntent = scanIntent,
                isHindi = isHindi,
                assistBitmap = assistBitmap,
                targetWidth = screenW,
                targetHeight = screenH
            )
            val outcome = ScreenCaptureFallbackChain(backend).execute(
                assistTextBlocks = assistBlocks,
                readingMode = readingMode,
                fallbackWidth = screenW,
                fallbackHeight = screenH
            )
            withContext(Dispatchers.Main) {
                if (outcome == null) {
                    FloatingAssistBubbleService.setTemporarilyHidden(false)
                    val msg = if (isHindi) "स्क्रीन पर कोई QR कोड या पढ़ने योग्य टेक्स्ट नहीं मिला।"
                    else "No QR codes or readable text detected on screen."
                    if (scanIntent.shouldSpeakSummary) voiceAssistantManager?.speak(msg)
                    Toast.makeText(appCtx, msg, Toast.LENGTH_SHORT).show()
                    return@withContext
                }
                if (!outcome.launchedMediaProjection) {
                    FloatingAssistBubbleService.setTemporarilyHidden(false)
                    ScreenCaptureConsentStore.cacheCapturedLayers(
                        result = outcome.result,
                        treeBlocks = assistBlocks
                    )
                    presentScanResult(
                        context = appCtx,
                        result = outcome.result,
                        scanIntent = scanIntent,
                        voiceAssistantManager = voiceAssistantManager,
                        isHindi = isHindi,
                        accessibilityEnabled = MadhumangalAccessibilityService.isEnabled(appCtx)
                    )
                }
            }
        }
    }

    internal fun presentScanResult(
        context: Context,
        result: DualScreenScanResult,
        scanIntent: ScreenScanIntent,
        voiceAssistantManager: VoiceAssistantManager?,
        isHindi: Boolean,
        accessibilityEnabled: Boolean
    ) {
        if (!ExternalAssistantTriggerCoordinator.shared.canShowAssistantOverlay()) {
            return
        }
        ScreenCaptureConsentStore.cacheCapturedLayers(result)
        if (voiceAssistantManager != null) {
            ScreenQrOcrProcessor.routeToAssistant(
                result = result,
                voiceAssistantManager = voiceAssistantManager,
                shouldSpeakDetails = scanIntent.shouldSpeakSummary,
                isHindi = isHindi,
                accessibilityEnabled = accessibilityEnabled,
                shouldSpeak = scanIntent.shouldSpeakSummary
            )
        }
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
