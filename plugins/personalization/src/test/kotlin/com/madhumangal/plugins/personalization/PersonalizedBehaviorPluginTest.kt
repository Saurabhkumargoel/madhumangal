package com.madhumangal.plugins.personalization

import com.madhumangal.core.database.AdaptationLog
import com.madhumangal.core.database.AdaptationLogDao
import com.madhumangal.core.database.BehaviorSignal
import com.madhumangal.core.database.BehaviorSignalDao
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.automation.PersonalizationPreferencesStore
import com.madhumangal.core.pluginapi.automation.PersonalizationSettingsSnapshot
import com.madhumangal.core.pluginapi.automation.SignalSample
import com.madhumangal.core.pluginapi.mode.ModeRuntimeConfigProvider
import com.madhumangal.core.pluginapi.mode.OperatingMode
import com.madhumangal.core.pluginapi.mode.RegisteredReminderTrigger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalizedBehaviorPluginTest {

    private class FakeSignalDao : BehaviorSignalDao {
        val items = mutableListOf<BehaviorSignal>()
        private val flow = MutableStateFlow<List<BehaviorSignal>>(emptyList())
        override suspend fun insert(signal: BehaviorSignal): Long {
            val row = signal.copy(id = (items.size + 1).toLong())
            items += row
            flow.value = items.toList()
            return row.id
        }
        override suspend fun getByTypeSince(signalType: String, sinceMs: Long): List<BehaviorSignal> =
            items.filter { it.signalType == signalType && it.timestampMs >= sinceMs }
        override suspend fun getAllSince(sinceMs: Long): List<BehaviorSignal> =
            items.filter { it.timestampMs >= sinceMs }
        override fun getRecentFlow(limit: Int): Flow<List<BehaviorSignal>> = flow
        override suspend fun deleteOlderThan(beforeMs: Long) = Unit
    }

    private class FakeAdaptationLogDao : AdaptationLogDao {
        val logs = mutableListOf<AdaptationLog>()
        private val flow = MutableStateFlow<List<AdaptationLog>>(emptyList())
        override suspend fun insert(log: AdaptationLog): Long {
            val row = log.copy(id = (logs.size + 1).toLong())
            logs += row
            flow.value = logs.toList()
            return row.id
        }
        override fun getAllFlow(): Flow<List<AdaptationLog>> = flow
        override suspend fun getActiveByParameter(parameterKey: String): List<AdaptationLog> =
            logs.filter { it.parameterKey == parameterKey && !it.reverted }
        override suspend fun getActiveLogs(): List<AdaptationLog> = logs.filter { !it.reverted }
        override suspend fun markReverted(id: Long) {
            logs.replaceAll { if (it.id == id) it.copy(reverted = true) else it }
        }
        override suspend fun markAllReverted() {
            logs.replaceAll { it.copy(reverted = true) }
        }
    }

    private class FakeStore(initial: PersonalizationSettingsSnapshot) : PersonalizationPreferencesStore {
        private val baseline = initial
        var current = initial
        override suspend fun readSnapshot(): PersonalizationSettingsSnapshot = current
        override suspend fun applyAdaptedSnapshot(snapshot: PersonalizationSettingsSnapshot) {
            current = snapshot
        }
        override suspend fun resetToBaseline(): PersonalizationSettingsSnapshot {
            current = baseline
            return current
        }
    }

    @Test
    fun `records signals, runs bounded daily tuning, logs AdaptationLog, and rolls back on 1-tap reset`() = runTest {
        val baseline = PersonalizationSettingsSnapshot(
            noiseGateDb = -20,
            conflictConfidenceFloor = 0.80f,
            ttsSpeed = 1.0f,
            preferredLanguage = "hi-IN",
            quietHoursStartHour = 23,
            quietHoursEndHour = 7
        )
        val signalDao = FakeSignalDao()
        val logDao = FakeAdaptationLogDao()
        val store = FakeStore(baseline)
        var enabled = true
        val modeConfig = object : ModeRuntimeConfigProvider {
            override suspend fun currentOperatingMode(): OperatingMode = OperatingMode.INTERRUPT
            override suspend fun isPersonalizedModeEnabled(): Boolean = enabled
            override suspend fun registeredReminderTriggers(): List<RegisteredReminderTrigger> = emptyList()
        }

        val plugin = PersonalizedBehaviorPlugin(signalDao, logDao, store, modeConfig)
        assertEquals(PluginHealth.Healthy, plugin.healthCheck())

        val now = 100_000_000L
        plugin.recordSignal(SignalSample(BehaviorAdapter.SIGNAL_INTERRUPTION_DISMISSED, 1.0, "{}", now - 20_000))
        plugin.recordSignal(SignalSample(BehaviorAdapter.SIGNAL_INTERRUPTION_DISMISSED, 1.0, "{}", now - 15_000))
        plugin.recordSignal(SignalSample(BehaviorAdapter.SIGNAL_FALSE_WAKE, 1.0, "{}", now - 10_000))
        plugin.recordSignal(SignalSample(BehaviorAdapter.SIGNAL_FALSE_WAKE, 1.0, "{}", now - 9_000))
        plugin.recordSignal(SignalSample(BehaviorAdapter.SIGNAL_TTS_SPEED_PREF, 1.25, "{}", now - 5_000))

        val proposals = plugin.runDailyTuning(now)
        assertTrue(proposals.size >= 3)
        assertEquals(-18, store.current.noiseGateDb)
        assertEquals(0.83f, store.current.conflictConfidenceFloor, 0.001f)
        assertEquals(1.25f, store.current.ttsSpeed, 0.01f)
        assertEquals(proposals.size, logDao.getActiveLogs().size)

        val rollback = plugin.resetLearnedAdaptations()
        assertTrue(rollback.isSuccess)
        assertEquals(baseline, store.current)
        assertTrue(logDao.getActiveLogs().isEmpty())
        assertTrue(logDao.logs.all { it.reverted })

        enabled = false
        assertTrue(plugin.healthCheck() is PluginHealth.Degraded)
    }

    @Test
    fun `bounded clamps prevent out-of-range noise gate and TTS speed tuning`() {
        val extremeCurrent = PersonalizationSettingsSnapshot(noiseGateDb = -10, conflictConfidenceFloor = 0.95f, ttsSpeed = 1.40f)
        val signals = listOf(
            BehaviorSignal(signalType = BehaviorAdapter.SIGNAL_FALSE_WAKE, value = 1.0, metadataJson = "{}", timestampMs = 1L),
            BehaviorSignal(signalType = BehaviorAdapter.SIGNAL_FALSE_WAKE, value = 1.0, metadataJson = "{}", timestampMs = 2L),
            BehaviorSignal(signalType = BehaviorAdapter.SIGNAL_TTS_SPEED_PREF, value = 3.5, metadataJson = "{}", timestampMs = 3L)
        )
        val plan = BehaviorAdapter.computeBoundedAdaptations(extremeCurrent, signals)
        assertEquals(-10, plan.nextSnapshot.noiseGateDb)
        assertEquals(0.95f, plan.nextSnapshot.conflictConfidenceFloor, 0.001f)
        assertEquals(1.40f, plan.nextSnapshot.ttsSpeed, 0.001f)
    }
}
