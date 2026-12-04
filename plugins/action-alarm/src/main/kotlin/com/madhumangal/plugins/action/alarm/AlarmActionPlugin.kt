package com.madhumangal.plugins.action.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.AlarmClock
import com.madhumangal.core.database.ScheduledTrigger
import com.madhumangal.core.database.ScheduledTriggerDao
import com.madhumangal.core.pluginapi.PluginCategory
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.automation.ActionExecutorPlugin
import com.madhumangal.core.pluginapi.automation.ActionRequest
import com.madhumangal.core.pluginapi.automation.ActionResult
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Gateway abstracting AlarmManager and system alarm clock intents for testability. */
interface AlarmSchedulerGateway {
    fun canScheduleExactAlarms(): Boolean
    fun scheduleExact(triggerId: String, title: String, triggerAtMs: Long)
    fun scheduleInexact(triggerId: String, title: String, triggerAtMs: Long)
    fun launchSystemAlarmClockIntent(hour: Int, minute: Int, title: String): Boolean
}

internal class AndroidAlarmSchedulerGateway(
    private val context: Context
) : AlarmSchedulerGateway {

    private val alarmManager: AlarmManager?
        get() = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    override fun canScheduleExactAlarms(): Boolean {
        val manager = alarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            manager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    override fun scheduleExact(triggerId: String, title: String, triggerAtMs: Long) {
        val manager = alarmManager ?: throw IllegalStateException("AlarmManager unavailable")
        val pendingIntent = buildPendingIntent(triggerId, title)
        manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
    }

    override fun scheduleInexact(triggerId: String, title: String, triggerAtMs: Long) {
        val manager = alarmManager ?: throw IllegalStateException("AlarmManager unavailable")
        val pendingIntent = buildPendingIntent(triggerId, title)
        manager.set(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
    }

    override fun launchSystemAlarmClockIntent(hour: Int, minute: Int, title: String): Boolean {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            putExtra(AlarmClock.EXTRA_MESSAGE, title)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun buildPendingIntent(triggerId: String, title: String): PendingIntent {
        val intent = Intent(context, AlarmTriggerReceiver::class.java).apply {
            action = AlarmTriggerReceiver.ACTION_ALARM_TRIGGERED
            putExtra(AlarmTriggerReceiver.EXTRA_TRIGGER_ID, triggerId)
            putExtra(AlarmTriggerReceiver.EXTRA_TITLE, title)
        }
        return PendingIntent.getBroadcast(
            context,
            triggerId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

/**
 * Alarm executor plugin scheduling exact alarms when permitted on API 31+ and
 * falling back cleanly to inexact alarms (+ optional AlarmClock intent) otherwise.
 */
@Singleton
class AlarmActionPlugin internal constructor(
    private val gateway: AlarmSchedulerGateway,
    private val scheduledTriggerDao: ScheduledTriggerDao
) : ActionExecutorPlugin {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        scheduledTriggerDao: ScheduledTriggerDao
    ) : this(AndroidAlarmSchedulerGateway(context), scheduledTriggerDao)

    override val pluginId: String = PLUGIN_ID
    override val displayName: String = "Alarm & Schedule"
    override val category: PluginCategory = PluginCategory.ACTION
    override val supportedActionTypes: Set<String> = setOf(ACTION_ALARM_SET)

    override suspend fun healthCheck(): PluginHealth {
        return if (gateway.canScheduleExactAlarms()) {
            PluginHealth.Healthy
        } else {
            PluginHealth.Degraded("Exact alarm permission denied; fallback active")
        }
    }

    override suspend fun execute(request: ActionRequest): ActionResult = withContext(Dispatchers.IO) {
        if (request.actionType !in supportedActionTypes) {
            return@withContext ActionResult.Failed("Unsupported action type: ${request.actionType}")
        }
        val payload = runCatching { JSONObject(request.payloadJson) }.getOrElse { err ->
            return@withContext ActionResult.Failed("Invalid alarm payload JSON: ${err.message}")
        }
        val nowMs = System.currentTimeMillis()
        val triggerId = payload.optString("triggerId").trim().ifBlank { "alarm_${UUID.randomUUID()}" }
        val title = payload.optString("title").trim()
            .ifBlank { payload.optString("message").trim() }
            .ifBlank { "Scheduled Alarm" }

        val triggerAtMs = resolveTriggerTimeMs(payload, nowMs)
            ?: return@withContext ActionResult.Failed("Alarm triggerAtMs or hour/minute is required")

        val exactPermitted = gateway.canScheduleExactAlarms()
        val scheduleOutcome = runCatching {
            if (exactPermitted) {
                gateway.scheduleExact(triggerId, title, triggerAtMs)
            } else {
                gateway.scheduleInexact(triggerId, title, triggerAtMs)
                if (payload.optBoolean("launchClockIntentIfInexact", false)) {
                    val cal = Calendar.getInstance().apply { timeInMillis = triggerAtMs }
                    gateway.launchSystemAlarmClockIntent(
                        hour = cal.get(Calendar.HOUR_OF_DAY),
                        minute = cal.get(Calendar.MINUTE),
                        title = title
                    )
                }
            }
        }
        if (scheduleOutcome.isFailure) {
            return@withContext ActionResult.Failed(
                "Failed to schedule alarm: ${scheduleOutcome.exceptionOrNull()?.message}"
            )
        }

        val conditionJson = JSONObject().apply {
            put("triggerAtMs", triggerAtMs)
            put("exact", exactPermitted)
        }.toString()

        scheduledTriggerDao.upsert(
            ScheduledTrigger(
                id = triggerId,
                triggerType = "SCHEDULE",
                title = title,
                conditionJson = conditionJson,
                actionPayloadJson = request.payloadJson,
                nextFireAtMs = triggerAtMs,
                enabled = true,
                createdAtMs = nowMs
            )
        )

        val modeLabel = if (exactPermitted) "exact" else "inexact fallback"
        ActionResult.Executed(
            externalRefId = triggerId,
            summary = "Scheduled $modeLabel alarm '$title'"
        )
    }

    private fun resolveTriggerTimeMs(payload: JSONObject, nowMs: Long): Long? {
        val explicitMs = payload.optLong("triggerAtMs", -1L)
        if (explicitMs > 0L) return explicitMs
        if (payload.has("hour") && payload.has("minute")) {
            val hour = payload.optInt("hour", -1)
            val minute = payload.optInt("minute", -1)
            if (hour in 0..23 && minute in 0..59) {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = nowMs
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    if (timeInMillis <= nowMs) {
                        add(Calendar.DAY_OF_YEAR, 1)
                    }
                }
                return cal.timeInMillis
            }
        }
        return null
    }

    companion object {
        const val PLUGIN_ID = "action_alarm"
        const val ACTION_ALARM_SET = "ALARM_SET"
    }
}
