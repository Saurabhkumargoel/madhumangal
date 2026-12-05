package com.madhumangal.plugins.action.alarm

import android.content.Intent
import com.madhumangal.core.database.ScheduledTrigger
import com.madhumangal.core.database.ScheduledTriggerDao
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.automation.ActionRequest
import com.madhumangal.core.pluginapi.automation.ActionResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AlarmActionPluginTest {

    private class FakeScheduledTriggerDao : ScheduledTriggerDao {
        val items = linkedMapOf<String, ScheduledTrigger>()
        private val flow = MutableStateFlow<List<ScheduledTrigger>>(emptyList())

        override suspend fun upsert(trigger: ScheduledTrigger) {
            items[trigger.id] = trigger
            flow.value = items.values.toList()
        }

        override suspend fun getById(id: String): ScheduledTrigger? = items[id]
        override fun getEnabledFlow(): Flow<List<ScheduledTrigger>> = flow
        override suspend fun getDueTriggers(nowMs: Long): List<ScheduledTrigger> = emptyList()
        override suspend fun setEnabled(id: String, enabled: Boolean) {
            items[id]?.let { items[id] = it.copy(enabled = enabled) }
        }

        override suspend fun updateLastFired(id: String, firedAtMs: Long, nextFireAtMs: Long?) {
            items[id]?.let { items[id] = it.copy(lastFiredAtMs = firedAtMs, nextFireAtMs = nextFireAtMs) }
        }

        override suspend fun deleteById(id: String) {
            items.remove(id)
        }
    }

    private class FakeAlarmGateway(
        var exactPermitted: Boolean = true
    ) : AlarmSchedulerGateway {
        var exactCalls = 0
        var inexactCalls = 0
        var clockIntentCalls = 0

        override fun canScheduleExactAlarms(): Boolean = exactPermitted
        override fun scheduleExact(triggerId: String, title: String, triggerAtMs: Long) {
            exactCalls++
        }

        override fun scheduleInexact(triggerId: String, title: String, triggerAtMs: Long) {
            inexactCalls++
        }

        override fun launchSystemAlarmClockIntent(hour: Int, minute: Int, title: String): Boolean {
            clockIntentCalls++
            return true
        }
    }

    @Test
    fun `execute schedules exact alarm and persists ScheduledTrigger when permitted`() = runTest {
        val dao = FakeScheduledTriggerDao()
        val gateway = FakeAlarmGateway(exactPermitted = true)
        val plugin = AlarmActionPlugin(gateway, dao)

        val result = plugin.execute(
            ActionRequest(
                actionType = "ALARM_SET",
                payloadJson = """{"triggerId":"alm-1","title":"Morning Chai","triggerAtMs":1800000000000}"""
            )
        )

        assertTrue(result is ActionResult.Executed)
        assertEquals("alm-1", (result as ActionResult.Executed).externalRefId)
        assertEquals(1, gateway.exactCalls)
        assertEquals(0, gateway.inexactCalls)
        val stored = dao.getById("alm-1")
        assertEquals("SCHEDULE", stored?.triggerType)
        assertEquals("Morning Chai", stored?.title)
        assertEquals(true, stored?.enabled)
    }

    @Test
    fun `execute falls back to inexact alarm when exact permission denied`() = runTest {
        val dao = FakeScheduledTriggerDao()
        val gateway = FakeAlarmGateway(exactPermitted = false)
        val plugin = AlarmActionPlugin(gateway, dao)

        val result = plugin.execute(
            ActionRequest(
                actionType = "ALARM_SET",
                payloadJson = """{"triggerId":"alm-2","title":"Standup","triggerAtMs":1800000000000,"launchClockIntentIfInexact":true}"""
            )
        )

        assertTrue(result is ActionResult.Executed)
        assertEquals(0, gateway.exactCalls)
        assertEquals(1, gateway.inexactCalls)
        assertEquals(1, gateway.clockIntentCalls)
        assertTrue(plugin.healthCheck() is PluginHealth.Degraded)
    }

    @Test
    fun `healthCheck returns Healthy when exact alarms permitted`() = runTest {
        val plugin = AlarmActionPlugin(FakeAlarmGateway(exactPermitted = true), FakeScheduledTriggerDao())
        assertEquals(PluginHealth.Healthy, plugin.healthCheck())
    }

    @Test
    fun `AlarmTriggerReceiver handles broadcast intent cleanly`() {
        val receiver = AlarmTriggerReceiver()
        val intent = Intent(AlarmTriggerReceiver.ACTION_ALARM_TRIGGERED).apply {
            putExtra(AlarmTriggerReceiver.EXTRA_TRIGGER_ID, "alm-rx")
            putExtra(AlarmTriggerReceiver.EXTRA_TITLE, "Test Alarm")
        }
        receiver.onReceive(RuntimeEnvironment.getApplication(), intent)
    }
}
