package com.madhumangal.assist

import android.app.assist.AssistContent
import android.app.assist.AssistStructure
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import com.madhumangal.MadhumangalApplication
import com.madhumangal.MainActivity

/**
 * Session service for system Digital Assistant invocations (home button hold / corner swipe).
 * Fuses AssistStructure positioned text blocks with onHandleScreenshot ZXing QR decoding
 * to display the simultaneous dual overlay when overlay permission is granted.
 */
class MadhumangalVoiceInteractionSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession {
        return MadhumangalVoiceInteractionSession(this)
    }
}

class MadhumangalVoiceInteractionSession(
    context: Context
) : VoiceInteractionSession(context) {

    private val handler = Handler(Looper.getMainLooper())
    private var pendingAssistBlocks: List<DetectedTextBlock> = emptyList()
    private var pendingFlatText: String = ""
    private var pendingScreenshot: Bitmap? = null
    private var assistReceived = false
    private var screenshotReceived = false
    private var dispatched = false

    private val dispatchTimeoutRunnable = Runnable { dispatchFusedAssistResult() }

    override fun onHandleAssist(
        data: Bundle?,
        structure: AssistStructure?,
        content: AssistContent?
    ) {
        super.onHandleAssist(data, structure, content)
        val metrics = context.resources.displayMetrics
        pendingAssistBlocks = structure?.let {
            AssistStructureTextExtractor.extractBlocks(it, metrics.widthPixels, metrics.heightPixels)
        }.orEmpty()
        pendingFlatText = structure?.let { extractAssistText(it) }.orEmpty()
        assistReceived = true
        scheduleOrDispatch()
    }

    override fun onHandleScreenshot(screenshot: Bitmap?) {
        super.onHandleScreenshot(screenshot)
        pendingScreenshot?.recycle()
        pendingScreenshot = screenshot?.copy(Bitmap.Config.ARGB_8888, false)
        screenshotReceived = true
        scheduleOrDispatch()
    }

    override fun onHide() {
        handler.removeCallbacks(dispatchTimeoutRunnable)
        pendingScreenshot?.recycle()
        pendingScreenshot = null
        super.onHide()
    }

    private fun scheduleOrDispatch() {
        if (dispatched) return
        if (assistReceived && screenshotReceived) {
            handler.removeCallbacks(dispatchTimeoutRunnable)
            dispatchFusedAssistResult()
        } else {
            handler.removeCallbacks(dispatchTimeoutRunnable)
            handler.postDelayed(dispatchTimeoutRunnable, ASSIST_MERGE_WINDOW_MS)
        }
    }

    private fun dispatchFusedAssistResult() {
        if (dispatched) return
        dispatched = true
        handler.removeCallbacks(dispatchTimeoutRunnable)

        val metrics = context.resources.displayMetrics
        val bitmap = pendingScreenshot
        pendingScreenshot = null
        val blocks = pendingAssistBlocks
        val flatText = pendingFlatText

        val result = try {
            ScreenQrOcrProcessor.process(
                bitmap = bitmap,
                structuredTextBlocks = blocks,
                targetWidth = metrics.widthPixels,
                targetHeight = metrics.heightPixels,
                captureBackend = "assist_session"
            )
        } finally {
            bitmap?.recycle()
        }

        val voiceManager = (context.applicationContext as? MadhumangalApplication)?.voiceAssistantManager
        if (!result.isEmpty && Settings.canDrawOverlays(context)) {
            voiceManager?.activateAssistantMode(speakPrompt = false)
            ScreenScanOverlayService.showResult(context, result)
            if (voiceManager != null) {
                ScreenQrOcrProcessor.routeToAssistant(
                    result = result,
                    voiceAssistantManager = voiceManager,
                    shouldSpeakDetails = true,
                    isHindi = false,
                    accessibilityEnabled = true
                )
            }
            finish()
            return
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_ASSIST
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_ASSIST_LAUNCH, true)
            if (flatText.isNotBlank()) {
                putExtra(EXTRA_ASSIST_TEXT, flatText)
            }
        }
        context.startActivity(intent)
        finish()
    }

    companion object {
        const val EXTRA_ASSIST_LAUNCH = "com.madhumangal.EXTRA_ASSIST_LAUNCH"
        const val EXTRA_ASSIST_TEXT = "com.madhumangal.EXTRA_ASSIST_TEXT"
        private const val ASSIST_MERGE_WINDOW_MS = 280L

        internal fun extractAssistText(structure: AssistStructure): String =
            AssistStructureTextExtractor.extractFlatText(structure)
    }
}
