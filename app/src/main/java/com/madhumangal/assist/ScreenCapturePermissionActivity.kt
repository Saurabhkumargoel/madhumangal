package com.madhumangal.assist

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.madhumangal.MadhumangalApplication

/**
 * Transparent trampoline Activity invoked ONLY when MediaProjection consent has not yet been
 * granted. Immediately finishes after consent so the user's underlying app is visible for capture.
 */
class ScreenCapturePermissionActivity : ComponentActivity() {

    private val captureManager by lazy { ScreenCaptureManager(this) }

    private val consentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        val scanIntent = ScreenCaptureConsentStore.pendingScanIntent
            ?: ScreenScanIntent(ScreenScanAction.READ_AND_OVERLAY, shouldSpeakSummary = true, prioritizeQr = false)
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            ScreenCaptureConsentStore.saveConsent(result.resultCode, data)
            val appCtx = applicationContext
            finish()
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
            val vm = (applicationContext as? MadhumangalApplication)?.voiceAssistantManager
            vm?.speak("Screen capture permission cancelled.")
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            consentLauncher.launch(captureManager.createScreenCaptureIntent())
        }
    }

    companion object {
        private const val CONSENT_DISMISS_DELAY_MS = 320L

        fun launch(context: Context) {
            val intent = Intent(context, ScreenCapturePermissionActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            context.startActivity(intent)
        }
    }
}
