package com.madhumangal.assist

import android.content.Intent
import android.os.Build

/**
 * Thread-safe in-memory store for MediaProjection screen-capture consent and the latest
 * [DualScreenScanResult] handed to the overlay service or fallback activity.
 * Zero disk persistence for privacy.
 */
object ScreenCaptureConsentStore {

    private val lock = Any()
    private var grantedResultCode: Int? = null
    private var grantedDataIntent: Intent? = null

    @Volatile
    var latestScanResult: DualScreenScanResult? = null

    @Volatile
    var pendingScanIntent: ScreenScanIntent? = null

    fun saveConsent(resultCode: Int, data: Intent) {
        synchronized(lock) {
            grantedResultCode = resultCode
            grantedDataIntent = Intent(data)
        }
    }

    fun consumeConsentIfNeeded(): Pair<Int, Intent>? {
        synchronized(lock) {
            val code = grantedResultCode ?: return null
            val intent = grantedDataIntent ?: return null
            val copy = Intent(intent)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                // Android 14+ treats MediaProjection consent tokens as single-use.
                grantedResultCode = null
                grantedDataIntent = null
            }
            return code to copy
        }
    }

    fun hasValidConsent(): Boolean = synchronized(lock) {
        grantedResultCode != null && grantedDataIntent != null
    }

    fun clearConsent() {
        synchronized(lock) {
            grantedResultCode = null
            grantedDataIntent = null
        }
    }
}
