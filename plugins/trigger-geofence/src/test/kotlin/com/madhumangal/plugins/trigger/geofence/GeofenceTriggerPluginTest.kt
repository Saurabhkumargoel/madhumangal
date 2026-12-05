package com.madhumangal.plugins.trigger.geofence

import com.madhumangal.core.database.ScheduledTrigger
import com.madhumangal.core.database.ScheduledTriggerDao
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.automation.TriggerFiredEvent
import com.madhumangal.core.pluginapi.automation.TriggerSpec
import com.madhumangal.core.pluginapi.automation.TriggerType
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GeofenceTriggerPluginTest {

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

    private class FakeLocationEngine(
        var locationGranted: Boolean = true,
        var backgroundGranted: Boolean = true,
        var coord: GeoCoordinate? = null
    ) : LocationEngine {
        override suspend fun currentLocation(): GeoCoordinate? = coord
        override fun hasLocationPermission(): Boolean = locationGranted
        override fun hasBackgroundLocationPermission(): Boolean = backgroundGranted
    }

    @Test
    fun `register evaluateLocation and unregister manage geofence lifecycle`() = runTest {
        val dao = FakeScheduledTriggerDao()
        val plugin = GeofenceTriggerPlugin(FakeLocationEngine(), dao)

        val spec = TriggerSpec(
            triggerId = "geo-home",
            type = TriggerType.GEOFENCE,
            conditionJson = """{"latitude":28.6139,"longitude":77.2090,"radiusMeters":200.0,"placeLabel":"India Gate"}""",
            actionPayloadJson = """{"note":"Remind keys"}"""
        )
        assertTrue(plugin.register(spec).isSuccess)
        assertEquals("GEOFENCE", dao.getById("geo-home")?.triggerType)
        assertTrue(plugin.activeTriggerIds().contains("geo-home"))

        // Outside radius (~10km away)
        val outside = plugin.evaluateLocation(28.7041, 77.1025, nowMs = 1000L)
        assertTrue(outside.isEmpty())

        // Collect emitted flow event on inside evaluation
        var emittedEvent: TriggerFiredEvent? = null
        val collectJob = launch(start = CoroutineStart.UNDISPATCHED) {
            emittedEvent = plugin.firedEvents().first()
        }

        // ~50m from target
        val inside = plugin.evaluateLocation(28.6142, 77.2092, nowMs = 2000L)
        collectJob.join()

        assertEquals(1, inside.size)
        assertEquals("geo-home", inside.first().triggerId)
        assertEquals("geo-home", emittedEvent?.triggerId)
        assertEquals(2000L, dao.getById("geo-home")?.lastFiredAtMs)

        // Unregister removes from memory and disables in DAO
        assertTrue(plugin.unregister("geo-home").isSuccess)
        assertFalse(plugin.activeTriggerIds().contains("geo-home"))
        assertEquals(false, dao.getById("geo-home")?.enabled)
        assertTrue(plugin.evaluateLocation(28.6139, 77.2090, nowMs = 3000L).isEmpty())
    }

    @Test
    fun `healthCheck reports Unavailable, Degraded, and Healthy accurately`() = runTest {
        val dao = FakeScheduledTriggerDao()

        val noPerm = GeofenceTriggerPlugin(FakeLocationEngine(locationGranted = false, backgroundGranted = false), dao)
        assertTrue(noPerm.healthCheck() is PluginHealth.Unavailable)

        val fgOnly = GeofenceTriggerPlugin(FakeLocationEngine(locationGranted = true, backgroundGranted = false), dao)
        assertTrue(fgOnly.healthCheck() is PluginHealth.Degraded)

        val full = GeofenceTriggerPlugin(FakeLocationEngine(locationGranted = true, backgroundGranted = true), dao)
        assertEquals(PluginHealth.Healthy, full.healthCheck())
    }
}
