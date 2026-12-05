package com.madhumangal.plugins.telemetry

import com.madhumangal.core.pluginapi.PluginCategory
import com.madhumangal.core.pluginapi.PluginHealth
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TelemetryScrubberAndBufferTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class FakeTelemetryPreferenceStore : TelemetryPreferenceStore {
        private var consent = TelemetryConsentState()
        private var session: EphemeralSessionId? = null

        override fun readConsent(): TelemetryConsentState = consent
        override fun writeConsent(state: TelemetryConsentState) { consent = state }
        override fun readEphemeralId(): EphemeralSessionId? = session
        override fun writeEphemeralId(sessionId: EphemeralSessionId) { session = sessionId }
        override fun clearEphemeralId() { session = null }
    }

    @Test(timeout = 15_000)
    fun `all three consent toggles default to false and recording is no-op when disabled`() = runTest {
        val store = FakeTelemetryPreferenceStore()
        val buffer = LocalTelemetryBuffer(tempFolder.newFolder("telemetry"))
        val plugin = OptInTelemetryPlugin(store, buffer) { 1_700_000_000_000L }

        val defaults = plugin.consentState.value
        assertFalse(defaults.crashDiagnosticsEnabled)
        assertFalse(defaults.sttHealthEnabled)
        assertFalse(defaults.coarseUxCountsEnabled)
        assertFalse(defaults.anyEnabled)
        assertEquals(PluginCategory.TELEMETRY, plugin.category)
        assertEquals(PluginHealth.Degraded(OptInTelemetryPlugin.DISABLED_OPT_IN_REASON), plugin.healthCheck())

        assertFalse(
            plugin.recordCrashDiagnostic(
                throwable = RuntimeException("Boom"),
                appVersion = "0.1.0-alpha.2",
                apiLevel = 34,
                cpuAbi = "arm64-v8a",
                freeRamMb = 1024,
                freeDiskMb = 4096
            )
        )
        assertFalse(
            plugin.recordSttHealth(
                oemModel = "Pixel",
                rmsEnergyBucket = "mid",
                speechRecognizerErrorCode = 7,
                voskLatencyMs = 120L,
                modelDownloadSuccess = true
            )
        )
        assertFalse(plugin.recordCoarseUxCount("mode_switch", "REPLY"))

        assertEquals(0, buffer.eventCount())
        assertEquals(0, plugin.eventCount.value)
    }

    @Test(timeout = 15_000)
    fun `ephemeral UUID persists within 7 days and rotates after 7 days`() {
        val store = FakeTelemetryPreferenceStore()
        var counter = 0
        val uuidProvider = { "ephemeral-uuid-${++counter}" }
        val startMs = 1_700_000_000_000L

        val first = TelemetryPiiScrubber.getOrRotateEphemeralId(store, startMs, uuidProvider)
        val withinWindow = TelemetryPiiScrubber.getOrRotateEphemeralId(
            store,
            startMs + TelemetryPiiScrubber.ROTATION_WINDOW_MS - 1_000L,
            uuidProvider
        )
        assertEquals(first.id, withinWindow.id)

        val rotated = TelemetryPiiScrubber.getOrRotateEphemeralId(
            store,
            startMs + TelemetryPiiScrubber.ROTATION_WINDOW_MS,
            uuidProvider
        )
        assertNotEquals(first.id, rotated.id)
        assertEquals("ephemeral-uuid-2", rotated.id)
    }

    @Test(timeout = 15_000)
    fun `pii scrubber strips android paths, windows paths, emails, phones, tokens, and transcripts`() {
        val dirty = "Failed reading /storage/emulated/0/Download/secret.wav and C:\\Users\\alice\\notes.txt " +
            "for user@example.com phone +91 9876543210 with Authorization: Bearer ya29.secret_token_123 " +
            "and AIzaSyDemoKeyValue1234567890123 transcript=\"call mom at 5pm\""

        val cleaned = TelemetryPiiScrubber.sanitizeText(dirty)

        assertFalse(cleaned.contains("/storage/emulated/0"))
        assertFalse(cleaned.contains("C:\\Users\\alice"))
        assertFalse(cleaned.contains("user@example.com"))
        assertFalse(cleaned.contains("9876543210"))
        assertFalse(cleaned.contains("ya29.secret_token_123"))
        assertFalse(cleaned.contains("AIzaSyDemoKeyValue1234567890123"))
        assertFalse(cleaned.contains("call mom at 5pm"))
        assertTrue(cleaned.contains("[REDACTED_PATH]"))
        assertTrue(cleaned.contains("[REDACTED_EMAIL]"))
        assertTrue(cleaned.contains("[REDACTED_PHONE]"))
        assertTrue(cleaned.contains("[REDACTED_TOKEN]"))
        assertTrue(cleaned.contains("[REDACTED_KEY]"))
        assertTrue(cleaned.contains("[REDACTED_TRANSCRIPT]"))
    }

    @Test(timeout = 15_000)
    fun `buffer caps at 200 events, exports inspectable JSON, and eraseAll empties completely`() = runTest {
        val store = FakeTelemetryPreferenceStore()
        val buffer = LocalTelemetryBuffer(tempFolder.newFolder("telemetry_cap"))
        var now = 1_700_000_000_000L
        val plugin = OptInTelemetryPlugin(store, buffer) { ++now }

        plugin.setSttHealthEnabled(true)
        assertEquals(PluginHealth.Healthy, plugin.healthCheck())

        repeat(210) { idx ->
            assertTrue(
                plugin.recordSttHealth(
                    oemModel = "OEM-$idx",
                    rmsEnergyBucket = "low",
                    voskLatencyMs = idx.toLong()
                )
            )
        }

        assertEquals(LocalTelemetryBuffer.MAX_EVENTS, buffer.eventCount())
        assertEquals(LocalTelemetryBuffer.MAX_EVENTS, plugin.eventCount.value)

        val exported = plugin.exportInspectableJson()
        assertTrue(exported.contains("\"sttHealthEnabled\": true"))
        assertTrue(exported.contains("\"eventCount\": 200"))
        assertFalse(exported.contains("OEM-0"))
        assertTrue(exported.contains("OEM-209"))

        plugin.eraseAll()
        assertEquals(0, buffer.eventCount())
        assertEquals(0, plugin.eventCount.value)
        assertTrue(buffer.readEvents().isEmpty())
        val afterErase = plugin.exportInspectableJson()
        assertTrue(afterErase.contains("\"eventCount\": 0"))
    }
}
