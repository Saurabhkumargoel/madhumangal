package com.madhumangal.ui.screens

import com.madhumangal.core.database.PendingLlmJob
import com.madhumangal.core.pluginapi.PluginHealth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PluginAndLanJobsUiStateTest {

    @Test
    fun `mapPluginHealthBadge maps Healthy, Degraded, and Unavailable with actionRequired`() {
        val healthy = mapPluginHealthBadge(PluginHealth.Healthy)
        assertEquals("Healthy", healthy.label)
        assertNull(healthy.detail)
        assertEquals(HealthTone.HEALTHY, healthy.tone)

        val degraded = mapPluginHealthBadge(PluginHealth.Degraded("LAN PC unreachable"))
        assertEquals("Degraded", degraded.label)
        assertEquals("LAN PC unreachable", degraded.detail)
        assertEquals(HealthTone.DEGRADED, degraded.tone)

        val unavailable = mapPluginHealthBadge(
            PluginHealth.Unavailable(
                reason = "Model weights missing",
                actionRequired = "Download ONNX weights"
            )
        )
        assertEquals("Unavailable", unavailable.label)
        assertEquals("Model weights missing • Download ONNX weights", unavailable.detail)
        assertEquals(HealthTone.UNAVAILABLE, unavailable.tone)
    }

    @Test
    fun `mapPendingJobUiStatus maps all Room job statuses cleanly`() {
        assertEquals(PendingJobUiStatus.QUEUED, mapPendingJobUiStatus(PendingLlmJob.STATUS_PENDING))
        assertEquals(PendingJobUiStatus.QUEUED, mapPendingJobUiStatus("QUEUED"))
        assertEquals(PendingJobUiStatus.RUNNING, mapPendingJobUiStatus(PendingLlmJob.STATUS_IN_PROGRESS))
        assertEquals(PendingJobUiStatus.RUNNING, mapPendingJobUiStatus("RUNNING"))
        assertEquals(PendingJobUiStatus.COMPLETED, mapPendingJobUiStatus(PendingLlmJob.STATUS_COMPLETED))
        assertEquals(PendingJobUiStatus.FAILED, mapPendingJobUiStatus(PendingLlmJob.STATUS_FAILED))
    }
}
