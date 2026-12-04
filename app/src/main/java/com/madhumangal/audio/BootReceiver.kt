package com.madhumangal.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.madhumangal.util.AppLogger

/**
 * Opt-in boot receiver that restarts [AudioRecordingService] after device reboot
 * only when the user has explicitly enabled `auto_start_on_boot` in preferences.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val shouldAutoStart = prefs.getBoolean(KEY_AUTO_START_ON_BOOT, false)
        if (!shouldAutoStart) {
            AppLogger.d("BOOT", "BOOT_COMPLETED received; auto_start_on_boot is disabled.")
            return
        }

        try {
            val serviceIntent = Intent(context, AudioRecordingService::class.java).apply {
                action = AudioRecordingService.ACTION_START
            }
            ContextCompat.startForegroundService(context, serviceIntent)
            AppLogger.i("BOOT", "Started AudioRecordingService on BOOT_COMPLETED.")
        } catch (e: Exception) {
            AppLogger.w("BOOT", "Unable to auto-start AudioRecordingService on boot: ${e.message}")
        }
    }

    companion object {
        const val PREFS_NAME = "madhumangal_boot_prefs"
        const val KEY_AUTO_START_ON_BOOT = "auto_start_on_boot"
    }
}
