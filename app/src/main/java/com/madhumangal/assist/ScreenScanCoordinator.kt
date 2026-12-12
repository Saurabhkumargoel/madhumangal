package com.madhumangal.assist

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import com.madhumangal.audio.VoiceAssistantManager
import com.madhumangal.plugins.external.ExternalPluginBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Coordinates hands-free voice-triggered and bubble-triggered screen scan across:
 * VoiceInteractionSession screenshot -> opt-in MadhuAccessibilityService -> Shizuku screencap -p
 * -> same-screen translucent MediaProjection -> AssistStructure text fusion, without opening MainActivity.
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
        val appCtx = context.applicationContext ?: context
        ScreenScanOverlayService.dismissOverlay(appCtx)
        ScreenCaptureConsentStore.pendingScanIntent = scanIntent

        if (scanIntent.prioritizeQr &&
            ExternalPluginBridge.fromContext(appCtx).tryLaunchExternalScreenQr(
                context = appCtx,
                hints = mapOf(
                    "source" to "madhumangal_voice_scan",
                    "lang" to if (isHindi) "hi" else "en"
                )
            )
        ) {
            return
        }

        FloatingAssistBubbleService.setTemporarilyHidden(true)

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
                val a11yEnabled = MadhuAccessibilityService.isEnabled(appCtx)
                if (outcome == null) {
                    FloatingAssistBubbleService.setTemporarilyHidden(false)
                    val msg = ScreenCaptureFallbackChain.resolveFailureToastMessage(a11yEnabled, isHindi)
                    if (scanIntent.shouldSpeakSummary) voiceAssistantManager?.speak(msg)
                    Toast.makeText(
                        appCtx,
                        msg,
                        if (!a11yEnabled) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
                    ).show()
                    return@withContext
                }
                if (!outcome.launchedMediaProjection) {
                    FloatingAssistBubbleService.setTemporarilyHidden(false)
                    val treeBlocks = outcome.result.textBlocks.filter {
                        it.source != TextBlockSource.LOCAL_OCR
                    }.ifEmpty { assistBlocks }
                    ScreenCaptureConsentStore.cacheCapturedLayers(
                        result = outcome.result,
                        treeBlocks = treeBlocks
                    )
                    presentScanResult(
                        context = appCtx,
                        result = outcome.result,
                        scanIntent = scanIntent,
                        voiceAssistantManager = voiceAssistantManager,
                        isHindi = isHindi,
                        accessibilityEnabled = a11yEnabled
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
