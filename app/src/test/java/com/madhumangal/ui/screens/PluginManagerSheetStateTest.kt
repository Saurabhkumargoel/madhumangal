package com.madhumangal.ui.screens

import com.madhumangal.core.pluginapi.PluginCategory
import com.madhumangal.core.pluginapi.PluginHealth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginManagerSheetStateTest {

    @Test
    fun `expansion state transitions smoothly between peek and expanded on swipe and toggle`() {
        assertEquals(PluginSheetExpansionState.EXPANDED, PluginSheetExpansionState.PEEK.toggle())
        assertEquals(PluginSheetExpansionState.PEEK, PluginSheetExpansionState.EXPANDED.toggle())

        // Swipe up (negative Y beyond threshold) expands from PEEK -> EXPANDED
        assertEquals(
            PluginSheetExpansionState.EXPANDED,
            PluginSheetExpansionState.resolveDragTransition(PluginSheetExpansionState.PEEK, -80f)
        )
        // Small jitter below threshold keeps PEEK
        assertEquals(
            PluginSheetExpansionState.PEEK,
            PluginSheetExpansionState.resolveDragTransition(PluginSheetExpansionState.PEEK, -20f)
        )
        // Swipe down (positive Y beyond threshold) collapses EXPANDED -> PEEK
        assertEquals(
            PluginSheetExpansionState.PEEK,
            PluginSheetExpansionState.resolveDragTransition(PluginSheetExpansionState.EXPANDED, 80f)
        )
        assertTrue(
            PluginSheetExpansionState.EXPANDED.sheetHeightFraction() >
                PluginSheetExpansionState.PEEK.sheetHeightFraction()
        )
    }

    @Test
    fun `buildPluginIssueHelp provides actionable steps and tailored actions for degraded and unavailable plugins`() {
        val lanHelp = buildPluginIssueHelp(
            pluginId = "lan_pc_openai",
            displayName = "LAN PC LLM",
            category = PluginCategory.LLM,
            health = PluginHealth.Degraded("LAN PC unreachable on port 11434"),
            isEnabled = true
        )
        assertEquals("Degraded", lanHelp.statusTitle)
        assertTrue(lanHelp.issueReason.contains("LAN PC unreachable"))
        assertTrue(lanHelp.steps.isNotEmpty())
        assertTrue(lanHelp.actions.any { it.kind == PluginActionKind.OPEN_LAN_QUEUE })
        assertTrue(lanHelp.actions.any { it.kind == PluginActionKind.RECHECK_HEALTH && it.isPrimary })

        val alarmHelp = buildPluginIssueHelp(
            pluginId = "action_alarm",
            displayName = "Alarm & Reminders",
            category = PluginCategory.ACTION,
            health = PluginHealth.Unavailable("Exact alarm permission missing", "Grant SCHEDULE_EXACT_ALARM"),
            isEnabled = true
        )
        assertEquals("Unavailable", alarmHelp.statusTitle)
        assertTrue(alarmHelp.issueReason.contains("SCHEDULE_EXACT_ALARM"))
        assertTrue(alarmHelp.actions.any { it.kind == PluginActionKind.OPEN_PERMISSIONS })

        val diarizationHelp = buildPluginIssueHelp(
            pluginId = "sherpa_diarization",
            displayName = "Sherpa Speaker Diarization",
            category = PluginCategory.DIARIZATION,
            health = PluginHealth.Healthy,
            isEnabled = true
        )
        assertEquals("Healthy & Active", diarizationHelp.statusTitle)
        assertTrue(diarizationHelp.actions.any { it.kind == PluginActionKind.OPEN_SPEAKERS })

        val disabledHelp = buildPluginIssueHelp(
            pluginId = "action_bot_bridge",
            displayName = "PC Bot Bridge",
            category = PluginCategory.ACTION,
            health = PluginHealth.Healthy,
            isEnabled = false
        )
        assertEquals("Disabled by User", disabledHelp.statusTitle)
        assertTrue(disabledHelp.actions.any { it.kind == PluginActionKind.TOGGLE_ENABLED && it.isPrimary })
        assertTrue(disabledHelp.actions.any { it.kind == PluginActionKind.SYNC_BOT_COMMANDS })
    }
}
