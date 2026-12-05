package com.madhumangal.plugins.action.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.madhumangal.core.database.ScheduledTriggerDao
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Hilt EntryPoint allowing AlarmTriggerReceiver to mark fired triggers in Room. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface AlarmReceiverEntryPoint {
    fun scheduledTriggerDao(): ScheduledTriggerDao
}

/** Handles scheduled alarm broadcasts emitted by AlarmManager and marks them fired in Room. */
class AlarmTriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent?.action != ACTION_ALARM_TRIGGERED) return
        val triggerId = intent.getStringExtra(EXTRA_TRIGGER_ID).orEmpty()
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val firedAtMs = System.currentTimeMillis()
        Log.i(TAG, "Alarm triggered: id=$triggerId title=$title at $firedAtMs")

        if (triggerId.isBlank()) return
        val appContext = context.applicationContext ?: return
        val dao = runCatching {
            EntryPointAccessors.fromApplication(appContext, AlarmReceiverEntryPoint::class.java)
                .scheduledTriggerDao()
        }.getOrNull() ?: return

        val pendingResult = runCatching { goAsync() }.getOrNull()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                dao.updateLastFired(id = triggerId, firedAtMs = firedAtMs, nextFireAtMs = null)
                dao.setEnabled(id = triggerId, enabled = false)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to mark alarm trigger $triggerId fired: ${e.message}")
            } finally {
                pendingResult?.finish()
            }
        }
    }

    companion object {
        private const val TAG = "AlarmTriggerReceiver"
        const val ACTION_ALARM_TRIGGERED = "com.madhumangal.ALARM_TRIGGERED"
        const val EXTRA_TRIGGER_ID = "trigger_id"
        const val EXTRA_TITLE = "title"
    }
}
