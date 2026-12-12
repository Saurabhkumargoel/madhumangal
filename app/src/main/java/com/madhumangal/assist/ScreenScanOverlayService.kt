package com.madhumangal.assist

import android.app.Activity
import android.app.Notification
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.madhumangal.MadhumangalApplication
import com.madhumangal.R

/**
 * Displays the dismissible system overlay directly over detected QR codes and text blocks,
 * and hosts foreground MediaProjection execution on Android 14+ when needed.
 */
class ScreenScanOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var overlayView: ScreenScanOverlayView? = null
    private val captureManager by lazy { ScreenCaptureManager(this) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISMISS -> {
                removeOverlayView()
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SHOW_OVERLAY -> {
                val isHindi = intent.getBooleanExtra(EXTRA_IS_HINDI, false)
                val shouldSpeakDetails = intent.getBooleanExtra(EXTRA_SPEAK_DETAILS, false)
                val result = ScreenCaptureConsentStore.latestScanResult
                if (result != null) {
                    renderOverlay(result, isHindi)
                } else {
                    notifyEmptyScan(isHindi, shouldSpeakDetails)
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_CAPTURE_MEDIA_PROJECTION -> {
                if (!startMediaProjectionForeground()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_DATA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_DATA_INTENT)
                }
                val shouldSpeakDetails = intent.getBooleanExtra(EXTRA_SPEAK_DETAILS, false)
                val isHindi = intent.getBooleanExtra(EXTRA_IS_HINDI, false)
                if (resultCode != Activity.RESULT_OK || data == null) {
                    stopForegroundCompat()
                    stopSelf()
                    return START_NOT_STICKY
                }
                executeMediaProjectionCapture(resultCode, data, shouldSpeakDetails, isHindi)
                return START_NOT_STICKY
            }
            else -> return START_NOT_STICKY
        }
    }

    override fun onDestroy() {
        removeOverlayView()
        stopForegroundCompat()
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun executeMediaProjectionCapture(
        resultCode: Int,
        data: Intent,
        shouldSpeakDetails: Boolean,
        isHindi: Boolean
    ) {
        val metrics = resources.displayMetrics
        val screenW = metrics.widthPixels.coerceAtLeast(1)
        val screenH = metrics.heightPixels.coerceAtLeast(1)
        val assistBlocks = ScreenCaptureConsentStore.consumePendingAssistBlocks()
        val accessibilityService = MadhuAccessibilityService.instance
        val accessibilityBlocks = accessibilityService?.extractVisibleTextBlocks(screenW, screenH).orEmpty()
        val structuredBlocks = ScreenCoordinateScaler.deduplicateTextBlocks(assistBlocks + accessibilityBlocks)

        captureManager.captureOnce(
            resultCode = resultCode,
            data = data,
            onCaptured = { bitmap ->
                stopForegroundCompat()
                FloatingAssistBubbleService.setTemporarilyHidden(false)
                val result = ScreenQrOcrProcessor.process(
                    bitmap = bitmap,
                    structuredTextBlocks = structuredBlocks,
                    targetWidth = screenW,
                    targetHeight = screenH,
                    captureBackend = "media_projection_dual",
                    readingMode = ScreenCaptureConsentStore.activeReadingMode
                )
                ScreenCaptureConsentStore.cacheCapturedLayers(result, treeBlocks = structuredBlocks)
                val vm = (applicationContext as? MadhumangalApplication)?.voiceAssistantManager
                val a11yEnabled = MadhuAccessibilityService.isEnabled(this)
                if (vm != null) {
                    ScreenQrOcrProcessor.routeToAssistant(
                        result = result,
                        voiceAssistantManager = vm,
                        shouldSpeakDetails = shouldSpeakDetails,
                        isHindi = isHindi,
                        accessibilityEnabled = a11yEnabled,
                        shouldSpeak = shouldSpeakDetails
                    )
                }
                if (!result.isEmpty) {
                    if (Settings.canDrawOverlays(this)) {
                        renderOverlay(result, isHindi)
                    } else {
                        ScreenScanFallbackActivity.launch(this, isHindi)
                        stopSelf()
                    }
                } else {
                    notifyEmptyScan(isHindi, shouldSpeakDetails)
                    stopSelf()
                }
            },
            onError = { msg ->
                stopForegroundCompat()
                FloatingAssistBubbleService.setTemporarilyHidden(false)
                val a11yEnabled = MadhuAccessibilityService.isEnabled(this)
                val toastMsg = if (!a11yEnabled) {
                    ScreenCaptureFallbackChain.ACCESSIBILITY_FALLBACK_TOAST
                } else {
                    msg
                }
                Toast.makeText(this, toastMsg, Toast.LENGTH_LONG).show()
                (applicationContext as? MadhumangalApplication)?.voiceAssistantManager?.speak(toastMsg)
                stopSelf()
            },
            onSecurityRevoked = {
                ScreenCaptureConsentStore.clearConsent()
                ScreenCapturePermissionActivity.launch(applicationContext)
            }
        )
    }

    private fun renderOverlay(result: DualScreenScanResult, isHindi: Boolean) {
        if (!Settings.canDrawOverlays(this)) {
            ScreenScanFallbackActivity.launch(this, isHindi)
            stopSelf()
            return
        }
        removeOverlayView()
        val a11yEnabled = MadhuAccessibilityService.isEnabled(this)
        val vm = (applicationContext as? MadhumangalApplication)?.voiceAssistantManager
        val prefs = vm?.currentPreferences ?: com.madhumangal.data.UserPreferences()
        val appearance = ScreenTextSystemActions.resolveOverlayAppearance(
            centerColorHex = prefs.captureOverlayCenterColorHex,
            borderColorHex = prefs.captureOverlayBorderColorHex,
            opacity = prefs.captureOverlayOpacity
        )

        val view = ScreenScanOverlayView(
            context = this,
            rawResult = result,
            isHindi = isHindi,
            accessibilityEnabled = a11yEnabled,
            onCopyText = { copyToClipboard(it) },
            onOpenLink = { openUri(it) },
            onSpeakText = { vm?.speak(it) },
            onSpeakAll = {
                val latest = ScreenCaptureConsentStore.latestScanResult ?: result
                val summary = ScreenScanIntentDetector.buildSpokenSummary(
                    result = latest,
                    shouldSpeakDetails = true,
                    isHindi = isHindi,
                    accessibilityEnabled = a11yEnabled
                )
                vm?.speak(summary)
            },
            onCopyAll = {
                val latest = ScreenCaptureConsentStore.latestScanResult ?: result
                val combined = buildCombinedCopyText(latest)
                if (combined.isNotBlank()) copyToClipboard(combined)
            },
            onOpenAccessibilitySettings = {
                removeOverlayView()
                runCatching {
                    startActivity(
                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
                stopSelf()
            },
            onScreenRecord = {
                removeOverlayView()
                if (vm != null) {
                    ScreenScanCoordinator.triggerHandsFreeScan(
                        context = applicationContext,
                        scanIntent = ScreenScanIntent(
                            action = ScreenScanAction.SCAN_AND_OVERLAY,
                            shouldSpeakSummary = prefs.autoSpeakOnScreenCapture,
                            prioritizeQr = true,
                            matchedPhrase = "overlay_screen_record",
                            captureMode = ScreenScanCaptureMode.MEDIA_PROJECTION_PIXEL
                        ),
                        voiceAssistantManager = vm,
                        isHindi = isHindi
                    )
                }
                stopSelf()
            },
            onSwitchReadingMode = { mode ->
                val updated = ScreenCaptureConsentStore.buildResultForMode(mode)
                if (updated != null) {
                    overlayView?.updateResultLive(updated)
                }
            },
            onMoreTextActions = { selected ->
                ScreenTextSystemActions.launchSystemTextActions(this, selected)
            },
            overlayBackgroundColor = appearance.centerTintColorInt,
            overlayBorderColor = appearance.borderColorInt,
            onClose = {
                vm?.stopSpeech()
                removeOverlayView()
                stopSelf()
            }
        )

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        overlayView = view
        runCatching { windowManager?.addView(view, params) }.onFailure {
            overlayView = null
            ScreenScanFallbackActivity.launch(this, isHindi)
            stopSelf()
        }
    }

    private fun removeOverlayView() {
        overlayView?.let { runCatching { windowManager?.removeView(it) } }
        overlayView = null
    }

    private fun copyToClipboard(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Madhumangal Screen Scan", text))
        Toast.makeText(this, "Copied to clipboard", Toast.LENGTH_SHORT).show()
    }

    private fun openUri(rawUrl: String) {
        val opened = runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(rawUrl.trim())).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        }.isSuccess
        if (!opened) {
            Toast.makeText(this, "No app found to open link", Toast.LENGTH_SHORT).show()
        }
    }

    private fun notifyEmptyScan(isHindi: Boolean, shouldSpeakDetails: Boolean) {
        val a11yEnabled = MadhuAccessibilityService.isEnabled(this)
        val emptyMsg = ScreenCaptureFallbackChain.resolveFailureToastMessage(a11yEnabled, isHindi)
        Toast.makeText(
            this,
            emptyMsg,
            if (!a11yEnabled) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
        ).show()
        if (shouldSpeakDetails) {
            (applicationContext as? MadhumangalApplication)?.voiceAssistantManager?.speak(emptyMsg)
        }
    }

    private fun buildCombinedCopyText(result: DualScreenScanResult): String = buildString {
        result.qrCodes.forEach { appendLine("${it.formatName}: ${it.payload}") }
        result.textBlocks.forEach { appendLine(it.text) }
    }.trim()

    private fun startMediaProjectionForeground(): Boolean = runCatching {
        val notif: Notification = NotificationCompat.Builder(this, MadhumangalApplication.NOTIFICATION_CHANNEL_ID)
            .setContentTitle("Scanning Screen")
            .setContentText("Capturing screen in memory (FOSS QR + Text)")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, notif)
        }
        true
    }.getOrDefault(false)

    private fun stopForegroundCompat() {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
    }

    companion object {
        private const val NOTIFICATION_ID = 1042
        private const val ACTION_SHOW_OVERLAY = "com.madhumangal.assist.ACTION_SHOW_OVERLAY"
        private const val ACTION_CAPTURE_MEDIA_PROJECTION = "com.madhumangal.assist.ACTION_CAPTURE_MP"
        private const val ACTION_DISMISS = "com.madhumangal.assist.ACTION_DISMISS_OVERLAY"
        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_DATA_INTENT = "data_intent"
        private const val EXTRA_SPEAK_DETAILS = "speak_details"
        private const val EXTRA_IS_HINDI = "is_hindi"

        @Volatile
        var instance: ScreenScanOverlayService? = null
            private set

        fun showResult(context: Context, result: DualScreenScanResult, isHindi: Boolean = false) {
            ScreenCaptureConsentStore.latestScanResult = result
            val intent = Intent(context, ScreenScanOverlayService::class.java).apply {
                action = ACTION_SHOW_OVERLAY
                putExtra(EXTRA_IS_HINDI, isHindi)
            }
            runCatching { context.startService(intent) }.onFailure {
                ScreenScanFallbackActivity.launch(context, isHindi)
            }
        }

        fun startMediaProjectionCapture(
            context: Context,
            resultCode: Int,
            data: Intent,
            scanIntent: ScreenScanIntent,
            isHindi: Boolean = false
        ) {
            val intent = Intent(context, ScreenScanOverlayService::class.java).apply {
                action = ACTION_CAPTURE_MEDIA_PROJECTION
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_DATA_INTENT, data)
                putExtra(EXTRA_SPEAK_DETAILS, scanIntent.shouldSpeakSummary)
                putExtra(EXTRA_IS_HINDI, isHindi)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun dismissOverlay(context: Context) {
            if (instance != null) {
                runCatching {
                    context.startService(
                        Intent(context, ScreenScanOverlayService::class.java).apply {
                            action = ACTION_DISMISS
                        }
                    )
                }
            }
        }
    }
}
