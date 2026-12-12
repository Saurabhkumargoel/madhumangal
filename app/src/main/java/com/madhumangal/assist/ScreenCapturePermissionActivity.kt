package com.madhumangal.assist

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.madhumangal.MadhumangalApplication

/**
 * Dedicated translucent trampoline Activity (singleInstance, taskAffinity="", excludeFromRecents,
 * noHistory) invoked ONLY when MediaProjection consent is needed. Immediately finishes after
 * handing consent to ScreenScanOverlayService so MainActivity is never brought forward.
 */
class ScreenCapturePermissionActivity : ComponentActivity() {

    private val captureManager by lazy { ScreenCaptureManager(this) }

    private val consentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        val scanIntent = ScreenCaptureConsentStore.pendingScanIntent
            ?: ScreenScanIntent(ScreenScanAction.READ_AND_OVERLAY, shouldSpeakSummary = false, prioritizeQr = false)
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            ScreenCaptureConsentStore.saveConsent(result.resultCode, data)
            val appCtx = applicationContext
            finishWithoutTransition()
            // Brief delay allows system consent dialog to finish dismissing before VirtualDisplay capture.
            Handler(Looper.getMainLooper()).postDelayed({
                val pair = ScreenCaptureConsentStore.consumeConsentIfNeeded()
                if (pair != null) {
                    ScreenScanOverlayService.startMediaProjectionCapture(
                        context = appCtx,
                        resultCode = pair.first,
                        data = pair.second,
                        scanIntent = scanIntent
                    )
                }
            }, CONSENT_DISMISS_DELAY_MS)
        } else {
            ScreenCaptureConsentStore.clearPendingAssistContext()
            val a11yEnabled = MadhuAccessibilityService.isEnabled(this)
            if (!a11yEnabled) {
                Toast.makeText(
                    applicationContext,
                    ScreenCaptureFallbackChain.ACCESSIBILITY_FALLBACK_TOAST,
                    Toast.LENGTH_LONG
                ).show()
            }
            val vm = (applicationContext as? MadhumangalApplication)?.voiceAssistantManager
            if (scanIntent.shouldSpeakSummary) {
                vm?.speak(
                    if (!a11yEnabled) ScreenCaptureFallbackChain.ACCESSIBILITY_FALLBACK_TOAST
                    else "Screen capture permission cancelled."
                )
            }
            finishWithoutTransition()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        suppressTransitions()
        if (savedInstanceState == null) {
            consentLauncher.launch(captureManager.createScreenCaptureIntent())
        }
    }

    private fun finishWithoutTransition() {
        finish()
        suppressTransitions()
    }

    @Suppress("DEPRECATION")
    private fun suppressTransitions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching {
                overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
                overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
            }
        } else {
            runCatching { overridePendingTransition(0, 0) }
        }
    }

    companion object {
        private const val CONSENT_DISMISS_DELAY_MS = 320L

        fun launch(context: Context) {
            val intent = Intent(context, ScreenCapturePermissionActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
            }
            context.startActivity(intent)
        }
    }
}
