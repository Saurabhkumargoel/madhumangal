package com.madhumangal.assist

import android.Manifest
import android.app.assist.AssistContent
import android.app.assist.AssistStructure
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.view.View
import androidx.core.content.ContextCompat
import com.madhumangal.MadhumangalApplication
import com.madhumangal.MainActivity
import com.madhumangal.R
import com.madhumangal.audio.AudioRecordingService
import com.madhumangal.core.audio.AudioRecordingState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Session service for system Digital Assistant invocations (power button / corner swipe).
 * Hosts an in-session VoiceInteractionSession UI overlay that works under Android 14+ BAL
 * restrictions without requiring SYSTEM_ALERT_WINDOW or background activity launches.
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
    private val sessionScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var uiObserverJob: Job? = null

    private var pendingAssistBlocks: List<DetectedTextBlock> = emptyList()
    private var pendingFlatText: String = ""
    private var pendingScreenshot: Bitmap? = null
    private var latestFusedResult: DualScreenScanResult? = null
    private var assistReceived = false
    private var screenshotReceived = false
    private var dispatched = false
    private var overlay: VoiceInteractionSessionOverlay? = null
    private var activeBotName: String = "Assistant"

    private val dispatchTimeoutRunnable = Runnable { dispatchFusedAssistResult() }

    override fun onCreateContentView(): View {
        val app = context.applicationContext as? MadhumangalApplication
        val created = VoiceInteractionSessionOverlay.build(
            context = context,
            initialTitle = "${resolveFallbackName()} Assistant",
            onClose = { dismissSessionCleanly() },
            onToggleMuteMic = {
                val nextMuted = !AudioRecordingState.isMicMuted.value
                app?.voiceAssistantManager?.setMicMuted(nextMuted)
            },
            onStopListening = {
                app?.voiceAssistantManager?.stopBotListening(stopService = true)
                overlay?.statusView?.text = VoiceInteractionSessionOverlay.resolveAssistantStatusText(
                    hasMicPermission = hasMicPermission(), isRunning = false, isMicMuted = false,
                    isBotSpeaking = false, isAiThinking = false, isSpeechDetected = false
                )
                overlay?.waveformView?.updateAudioState(0f, isActive = false, isMuted = false)
                overlay?.updateMicControls(isCapturing = false, isMuted = false)
            },
            onScreenCapture = {
                val speakOnCapture = (context.applicationContext as? MadhumangalApplication)
                    ?.voiceAssistantManager?.currentPreferences?.autoSpeakOnScreenCapture == true
                triggerScreenAction(
                    action = ScreenScanAction.READ_AND_OVERLAY,
                    prioritizeQr = false,
                    speakSummary = speakOnCapture,
                    captureMode = ScreenScanCaptureMode.ACCESSIBILITY_ONLY
                )
            },
            onScreenRecord = {
                val speakOnCapture = (context.applicationContext as? MadhumangalApplication)
                    ?.voiceAssistantManager?.currentPreferences?.autoSpeakOnScreenCapture == true
                triggerScreenAction(
                    action = ScreenScanAction.SCAN_AND_OVERLAY,
                    prioritizeQr = true,
                    speakSummary = speakOnCapture,
                    captureMode = ScreenScanCaptureMode.MEDIA_PROJECTION_PIXEL
                )
            },
            onStartBubble = { launchOrRequestFloatingBubble() },
            onOpenApp = { launchAssistActivity() }
        )
        overlay = created
        return created.root
    }

    override fun onBackPressed() {
        dismissSessionCleanly()
    }

    private fun dismissSessionCleanly() {
        val app = context.applicationContext as? MadhumangalApplication
        app?.voiceAssistantManager?.stopSpeech()
        finish()
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        resetSessionState()

        val app = context.applicationContext as? MadhumangalApplication
        val micGranted = hasMicPermission()
        if (micGranted) {
            if (!AudioRecordingState.isRunning.value) {
                AudioRecordingService.start(context.applicationContext)
            }
            app?.voiceAssistantManager?.activateAssistantMode(speakPrompt = false)
        } else {
            overlay?.waveformView?.updateAudioState(0f, isActive = false, isMuted = false)
        }

        val capturing = micGranted && AudioRecordingState.isRunning.value
        val muted = AudioRecordingState.isMicMuted.value
        overlay?.statusView?.text = VoiceInteractionSessionOverlay.resolveAssistantStatusText(
            hasMicPermission = micGranted, isRunning = capturing, isMicMuted = muted,
            isBotSpeaking = app?.voiceAssistantManager?.isBotSpeaking?.value == true,
            isAiThinking = app?.voiceAssistantManager?.isAiThinking?.value == true,
            isSpeechDetected = AudioRecordingState.isSpeechDetected.value
        )
        overlay?.updateMicControls(isCapturing = capturing, isMuted = muted)
        overlay?.previewView?.text = "Ready for voice command or screen scan"
        startUiObservers(app)
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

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
        uiObserverJob?.cancel()
        uiObserverJob = null
        pendingScreenshot?.recycle()
        pendingScreenshot = null
        super.onHide()
    }

    override fun onDestroy() {
        handler.removeCallbacks(dispatchTimeoutRunnable)
        uiObserverJob?.cancel()
        sessionScope.cancel()
        pendingScreenshot?.recycle()
        pendingScreenshot = null
        overlay = null
        super.onDestroy()
    }

    private fun resetSessionState() {
        handler.removeCallbacks(dispatchTimeoutRunnable)
        dispatched = false
        assistReceived = false
        screenshotReceived = false
        pendingAssistBlocks = emptyList()
        pendingFlatText = ""
        latestFusedResult = null
        pendingScreenshot?.recycle()
        pendingScreenshot = null
    }

    private fun startUiObservers(app: MadhumangalApplication?) {
        uiObserverJob?.cancel()
        if (app == null) return
        uiObserverJob = sessionScope.launch {
            launch {
                app.preferencesRepository.userPreferencesFlow.collectLatest { prefs ->
                    val name = prefs.customBotName.trim().ifBlank { resolveFallbackName() }
                    activeBotName = name
                    overlay?.titleView?.text = "$name Assistant"
                    overlay?.renderConversationHistory(app.voiceAssistantManager.conversationEntries.value, name)
                }
            }
            launch {
                combine(
                    AudioRecordingState.isRunning,
                    AudioRecordingState.isMicMuted,
                    AudioRecordingState.isSpeechDetected,
                    app.voiceAssistantManager.isBotSpeaking,
                    app.voiceAssistantManager.isAiThinking
                ) { isRunning, isMuted, isSpeech, isSpeaking, isThinking ->
                    AssistantStatusTuple(isRunning, isMuted, isSpeech, isSpeaking, isThinking)
                }.collectLatest { snap ->
                    val micGranted = hasMicPermission()
                    val activeRunning = micGranted && snap.first
                    overlay?.statusView?.text = VoiceInteractionSessionOverlay.resolveAssistantStatusText(
                        hasMicPermission = micGranted, isRunning = activeRunning, isMicMuted = snap.second,
                        isBotSpeaking = snap.fourth, isAiThinking = snap.fifth, isSpeechDetected = snap.third
                    )
                    overlay?.updateMicControls(isCapturing = activeRunning, isMuted = snap.second)
                    if (!activeRunning || snap.second) {
                        overlay?.waveformView?.updateAudioState(0f, isActive = activeRunning, isMuted = snap.second)
                    }
                }
            }
            launch {
                AudioRecordingState.currentAmplitude.collectLatest { amp ->
                    val activeRunning = hasMicPermission() && AudioRecordingState.isRunning.value
                    overlay?.waveformView?.updateAudioState(amp, isActive = activeRunning, isMuted = AudioRecordingState.isMicMuted.value)
                }
            }
            launch {
                app.voiceAssistantManager.conversationEntries.collectLatest { entries ->
                    overlay?.renderConversationHistory(entries, activeBotName)
                }
            }
        }
    }

    private data class AssistantStatusTuple(
        val first: Boolean, val second: Boolean, val third: Boolean, val fourth: Boolean, val fifth: Boolean
    )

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

        latestFusedResult = result
        if (!result.isEmpty) {
            ScreenCaptureConsentStore.latestScanResult = result
        }
        overlay?.previewView?.text = buildPreviewSummary(result)
    }

    private fun triggerScreenAction(
        action: ScreenScanAction,
        prioritizeQr: Boolean,
        speakSummary: Boolean,
        captureMode: ScreenScanCaptureMode = ScreenScanCaptureMode.AUTO
    ) {
        val app = context.applicationContext as? MadhumangalApplication
        val voiceManager = app?.voiceAssistantManager
        val scanIntent = ScreenScanIntent(
            action = action,
            shouldSpeakSummary = speakSummary,
            prioritizeQr = prioritizeQr,
            matchedPhrase = "assist_session",
            captureMode = captureMode
        )
        val cached = latestFusedResult
        if (captureMode != ScreenScanCaptureMode.MEDIA_PROJECTION_PIXEL &&
            cached != null && !cached.isEmpty && voiceManager != null
        ) {
            ScreenScanCoordinator.presentScanResult(
                context = context.applicationContext,
                result = cached,
                scanIntent = scanIntent,
                voiceAssistantManager = voiceManager,
                isHindi = false,
                accessibilityEnabled = true
            )
        } else if (voiceManager != null) {
            ScreenScanCoordinator.triggerHandsFreeScan(
                context = context.applicationContext,
                scanIntent = scanIntent,
                voiceAssistantManager = voiceManager
            )
        } else {
            launchAssistActivity()
            return
        }
        finish()
    }

    private fun launchOrRequestFloatingBubble() {
        if (Settings.canDrawOverlays(context)) {
            FloatingAssistBubbleService.start(context.applicationContext)
            overlay?.previewView?.text = "Floating bubble started"
            finish()
            return
        }
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching {
            startAssistantActivity(intent)
        }.onFailure {
            runCatching { context.startActivity(intent) }
        }
        finish()
    }

    private fun launchAssistActivity() {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_ASSIST
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_ASSIST_LAUNCH, true)
            if (pendingFlatText.isNotBlank()) {
                putExtra(EXTRA_ASSIST_TEXT, pendingFlatText)
            }
        }
        runCatching {
            startAssistantActivity(intent)
        }.onFailure {
            context.startActivity(intent)
        }
        finish()
    }

    private fun resolveFallbackName(): String =
        runCatching { context.getString(R.string.app_name) }.getOrDefault("Assistant")

    companion object {
        const val EXTRA_ASSIST_LAUNCH = "com.madhumangal.EXTRA_ASSIST_LAUNCH"
        const val EXTRA_ASSIST_TEXT = "com.madhumangal.EXTRA_ASSIST_TEXT"
        private const val ASSIST_MERGE_WINDOW_MS = 280L

        internal fun extractAssistText(structure: AssistStructure): String =
            AssistStructureTextExtractor.extractFlatText(structure)

        internal fun buildPreviewSummary(result: DualScreenScanResult): String {
            if (result.isEmpty) {
                return "Ready for voice command or screen scan"
            }
            val qrCount = result.qrCodes.size
            val textCount = result.textBlocks.size
            return when {
                qrCount > 0 && textCount > 0 ->
                    "$qrCount QR code(s) & $textCount text block(s) ready"
                qrCount > 0 ->
                    "QR detected: ${result.primaryQrPayload?.take(48).orEmpty()}"
                else ->
                    "$textCount screen text block(s) ready"
            }
        }
    }
}
