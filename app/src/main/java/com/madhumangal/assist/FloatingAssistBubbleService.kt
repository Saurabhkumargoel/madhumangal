package com.madhumangal.assist

import android.Manifest
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Floating collapsible assistant overlay (SYSTEM_ALERT_WINDOW, opt-in via Settings or Assistant Mode).
 * Defaults to a >= 48dp minimized floating pill with Mic, Interrupt, OCR, and Expand controls,
 * and expands on touch into a full action card while keeping FLAG_NOT_FOCUSABLE when minimized.
 */
class FloatingAssistBubbleService : Service() {

    private var windowManager: WindowManager? = null
    private var bubbleViews: FloatingBubbleViews? = null
    private var isExpanded = false
    private var backCallback: OnBackInvokedCallback? = null
    private lateinit var layoutParams: WindowManager.LayoutParams
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateObserverJob: Job? = null
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        ExternalAssistantTriggerCoordinator.bindApplicationContext(applicationContext)
        if (!Settings.canDrawOverlays(this)) {
            FloatingBubbleState.markStopped()
            stopSelf()
            return
        }
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm
        val density = resources.displayMetrics.density
        val defaultPillWidthPx = (280 * density).toInt()
        val defaultPillHeightPx = (FloatingAssistBubbleViewBuilder.MIN_PILL_HEIGHT_DP * density).toInt()
        val marginPx = (16 * density).toInt()
        val bounds = FloatingBubblePositioner.resolveDisplayBounds(wm, resources)
        val initialPos = FloatingBubblePositioner.computeDefaultBottomRightPosition(
            screenWidthPx = bounds.widthPx,
            screenHeightPx = bounds.heightPx,
            bubbleWidthPx = defaultPillWidthPx,
            bubbleHeightPx = defaultPillHeightPx,
            marginPx = marginPx,
            navBarHeightPx = bounds.navBarHeightPx
        )
        layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = initialPos.x; y = initialPos.y }

        val appTitle = runCatching { getString(R.string.app_name) }.getOrDefault("Assistant")
        val views = FloatingAssistBubbleViewBuilder.build(
            context = this,
            title = appTitle,
            screenWidthPx = bounds.widthPx,
            onBackPressed = { if (isExpanded) setExpanded(false) },
            onToggleMic = { toggleListening() },
            onToggleMute = { toggleMuteMic() },
            onInterrupt = { interruptAssistant() },
            onOcr = { triggerAction(ACTION_SCREEN_CAPTURE, collapseAfter = isExpanded) },
            onExpand = { setExpanded(true) },
            onCollapse = { setExpanded(false) },
            onScreenRecord = { triggerAction(ACTION_SCREEN_RECORD, collapseAfter = true) },
            onAsk = { triggerAction(ACTION_ASK, collapseAfter = true) },
            onOpenApp = { triggerAction(ACTION_OPEN_APP, collapseAfter = true) },
            onStopBubble = { stopBubbleCleanly() },
            onOpenAccessibilitySettings = { openAccessibilitySettings() }
        )
        views.updateAccessibilityEnabled(MadhuAccessibilityService.isEnabled(this))
        attachDragAndTap(views.pillBodyHandle)
        bubbleViews = views
        applyHiddenVisibility()
        wm.addView(views.rootContainer, layoutParams)
        startObservingAssistantState()
        FloatingBubbleState.markStarted()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this) || bubbleViews == null) {
            stopBubbleCleanly()
            return START_NOT_STICKY
        }
        if (!ExternalAssistantTriggerCoordinator.shared.canShowAssistantOverlay()) {
            hiddenForExternalApp = true
        }
        applyHiddenVisibility()
        FloatingBubbleState.markStarted()
        return START_STICKY
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        stateObserverJob?.cancel()
        serviceScope.cancel()
        removeOverlayViews()
        FloatingBubbleState.markStopped()
        super.onDestroy()
    }

    private fun applyHiddenVisibility() {
        val shouldHide = temporarilyHiddenForCapture || hiddenForExternalApp
        bubbleViews?.rootContainer?.visibility = if (shouldHide) View.GONE else View.VISIBLE
    }

    private fun startObservingAssistantState() {
        stateObserverJob?.cancel()
        val vm = (applicationContext as? MadhumangalApplication)?.voiceAssistantManager
        val speakingFlow = vm?.isBotSpeaking ?: MutableStateFlow(false)
        val thinkingFlow = vm?.isAiThinking ?: MutableStateFlow(false)
        stateObserverJob = serviceScope.launch {
            combine(
                AudioRecordingState.isRunning, AudioRecordingState.isMicMuted, speakingFlow, thinkingFlow
            ) { running, muted, speaking, thinking -> listOf(running, muted, speaking, thinking) }
                .collect { s -> bubbleViews?.updateState(s[0], s[1], s[2], s[3]) }
        }
    }

    private fun toggleListening() {
        val vm = (applicationContext as? MadhumangalApplication)?.voiceAssistantManager
        if (AudioRecordingState.isRunning.value) {
            vm?.stopBotListening(stopService = true)
            return
        }
        val hasMicPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMicPermission) {
            AudioRecordingService.start(applicationContext)
            vm?.activateAssistantMode(speakPrompt = false)
        } else {
            triggerAction(ACTION_LISTEN, collapseAfter = true)
        }
    }

    private fun toggleMuteMic() {
        val vm = (applicationContext as? MadhumangalApplication)?.voiceAssistantManager ?: return
        vm.setMicMuted(!AudioRecordingState.isMicMuted.value)
    }

    private fun interruptAssistant() {
        val vm = (applicationContext as? MadhumangalApplication)?.voiceAssistantManager ?: return
        vm.interruptAi()
    }

    private fun attachDragAndTap(handle: View) {
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        handle.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = layoutParams.x
                    initialY = layoutParams.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) moved = true
                    layoutParams.x = initialX + dx
                    layoutParams.y = initialY + dy
                    bubbleViews?.rootContainer?.let {
                        runCatching { windowManager?.updateViewLayout(it, layoutParams) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        setExpanded(!isExpanded)
                    } else {
                        snapToEdge()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun snapToEdge() {
        val wm = windowManager ?: return
        val view = bubbleViews?.rootContainer ?: return
        val density = resources.displayMetrics.density
        val marginPx = (16 * density).toInt()
        val defaultW = (280 * density).toInt()
        val defaultH = (FloatingAssistBubbleViewBuilder.MIN_PILL_HEIGHT_DP * density).toInt()
        val bubbleW = view.width.takeIf { it > 0 } ?: defaultW
        val bubbleH = view.height.takeIf { it > 0 } ?: defaultH
        val bounds = FloatingBubblePositioner.resolveDisplayBounds(wm, resources)
        val snapped = FloatingBubblePositioner.snapToNearestHorizontalEdge(
            currentX = layoutParams.x,
            currentY = layoutParams.y,
            screenWidthPx = bounds.widthPx,
            screenHeightPx = bounds.heightPx,
            bubbleWidthPx = bubbleW,
            bubbleHeightPx = bubbleH,
            marginPx = marginPx,
            navBarHeightPx = bounds.navBarHeightPx,
            statusBarHeightPx = bounds.statusBarHeightPx
        )
        layoutParams.x = snapped.x
        layoutParams.y = snapped.y
        runCatching { wm.updateViewLayout(view, layoutParams) }
    }

    private fun clampExpandedInsideScreen() {
        val wm = windowManager ?: return
        val view = bubbleViews?.rootContainer ?: return
        val density = resources.displayMetrics.density
        val marginPx = (12 * density).toInt()
        val bounds = FloatingBubblePositioner.resolveDisplayBounds(wm, resources)
        val w = view.width.takeIf { it > 0 } ?: (320 * density).toInt()
        val h = view.height.takeIf { it > 0 } ?: (220 * density).toInt()
        val maxX = (bounds.widthPx - w - marginPx).coerceAtLeast(marginPx)
        val minY = (bounds.statusBarHeightPx + marginPx).coerceAtLeast(marginPx)
        val maxY = (bounds.heightPx - h - bounds.navBarHeightPx - marginPx).coerceAtLeast(minY)
        layoutParams.x = layoutParams.x.coerceIn(marginPx, maxX)
        layoutParams.y = layoutParams.y.coerceIn(minY, maxY)
        runCatching { wm.updateViewLayout(view, layoutParams) }
    }

    internal fun setExpanded(expanded: Boolean) {
        isExpanded = expanded
        val views = bubbleViews ?: return
        views.minimizedPill.visibility = if (expanded) View.GONE else View.VISIBLE
        views.expandedCard.visibility = if (expanded) View.VISIBLE else View.GONE
        if (expanded) {
            views.updateAccessibilityEnabled(MadhuAccessibilityService.isEnabled(this))
            layoutParams.flags = layoutParams.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
            runCatching { windowManager?.updateViewLayout(views.rootContainer, layoutParams) }
            views.rootContainer.requestFocus()
            registerBackCallback()
            views.rootContainer.post { clampExpandedInsideScreen() }
        } else {
            unregisterBackCallback()
            layoutParams.flags = layoutParams.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            runCatching { windowManager?.updateViewLayout(views.rootContainer, layoutParams) }
            views.rootContainer.post { snapToEdge() }
        }
    }

    private fun stopBubbleCleanly() {
        setExpanded(false)
        removeOverlayViews()
        FloatingBubbleState.markStopped()
        stopSelf()
    }

    private fun removeOverlayViews() {
        unregisterBackCallback()
        isExpanded = false
        bubbleViews?.rootContainer?.let { view ->
            runCatching { windowManager?.removeViewImmediate(view) }
                .onFailure { runCatching { windowManager?.removeView(view) } }
        }
        bubbleViews = null
    }

    private fun registerBackCallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && backCallback == null) {
            val cb = OnBackInvokedCallback { setExpanded(false) }
            backCallback = cb
            bubbleViews?.rootContainer?.findOnBackInvokedDispatcher()?.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb)
        }
    }

    private fun unregisterBackCallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backCallback?.let { cb -> runCatching { bubbleViews?.rootContainer?.findOnBackInvokedDispatcher()?.unregisterOnBackInvokedCallback(cb) } }
            backCallback = null
        }
    }

    private fun openAccessibilitySettings() {
        setExpanded(false)
        runCatching {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun triggerAction(action: String, collapseAfter: Boolean) {
        if (collapseAfter) setExpanded(false)
        if (action == ACTION_SCREEN_CAPTURE || action == ACTION_SCREEN_RECORD || action == ACTION_SCAN) {
            val vm = (applicationContext as? MadhumangalApplication)?.voiceAssistantManager
            val captureMode = if (action == ACTION_SCREEN_RECORD) ScreenScanCaptureMode.MEDIA_PROJECTION_PIXEL else ScreenScanCaptureMode.AUTO
            ScreenScanCoordinator.triggerHandsFreeScan(
                context = applicationContext,
                scanIntent = ScreenScanIntent(
                    action = if (action == ACTION_SCREEN_CAPTURE) ScreenScanAction.READ_AND_OVERLAY else ScreenScanAction.SCAN_AND_OVERLAY,
                    shouldSpeakSummary = vm?.currentPreferences?.autoSpeakOnScreenCapture == true,
                    prioritizeQr = action != ACTION_SCREEN_CAPTURE,
                    matchedPhrase = "bubble_$action",
                    captureMode = captureMode
                ),
                voiceAssistantManager = vm
            )
            return
        }
        if (action == ACTION_OPEN_APP || action == ACTION_ASK || action == ACTION_LISTEN) {
            ExternalAssistantTriggerCoordinator.shared.onUserReinvokedAssistant()
        }
        startActivity(Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_BUBBLE_ACTION, action)
        })
    }

    companion object {
        const val EXTRA_BUBBLE_ACTION = "com.madhumangal.EXTRA_BUBBLE_ACTION"
        const val ACTION_LISTEN = "listen"
        const val ACTION_SCAN = "scan"
        const val ACTION_SCREEN_CAPTURE = "screen_capture"
        const val ACTION_SCREEN_RECORD = "screen_record"
        const val ACTION_ASK = "ask"
        const val ACTION_OPEN_APP = "open_app"

        @Volatile
        private var instance: FloatingAssistBubbleService? = null

        @Volatile
        private var temporarilyHiddenForCapture: Boolean = false

        @Volatile
        private var hiddenForExternalApp: Boolean = false

        val isActive: StateFlow<Boolean>
            get() = FloatingBubbleState.isActive

        fun setTemporarilyHidden(hidden: Boolean) {
            temporarilyHiddenForCapture = hidden
            instance?.let { svc -> svc.mainHandler.post { svc.applyHiddenVisibility() } }
        }

        fun setHiddenForExternalApp(hidden: Boolean) {
            hiddenForExternalApp = hidden
            instance?.let { svc -> svc.mainHandler.post { svc.applyHiddenVisibility() } }
        }

        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            if (!ExternalAssistantTriggerCoordinator.shared.canShowAssistantOverlay()) return
            context.startService(Intent(context, FloatingAssistBubbleService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingAssistBubbleService::class.java))
            FloatingBubbleState.markStopped()
        }
    }
}
