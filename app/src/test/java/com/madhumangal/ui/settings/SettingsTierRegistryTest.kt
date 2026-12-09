package com.madhumangal.ui.settings

import com.madhumangal.data.SettingsMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTierRegistryTest {

    @Test
    fun `smart, advanced, and developer modes expose strictly distinct progressive section sets`() {
        val smartKeys = SettingsTierRegistry.sectionsForMode(SettingsMode.SMART).map { it.key }.toSet()
        val advancedKeys = SettingsTierRegistry.sectionsForMode(SettingsMode.ADVANCED).map { it.key }.toSet()
        val devKeys = SettingsTierRegistry.sectionsForMode(SettingsMode.DEVELOPER).map { it.key }.toSet()

        assertTrue("SMART must be a strict subset of ADVANCED", advancedKeys.containsAll(smartKeys) && advancedKeys.size > smartKeys.size)
        assertTrue("ADVANCED must be a strict subset of DEVELOPER", devKeys.containsAll(advancedKeys) && devKeys.size > advancedKeys.size)

        // Smart essentials
        assertTrue(SettingsSectionKey.APP_AND_BOT_LANGUAGE in smartKeys)
        assertTrue(SettingsSectionKey.ASSISTANT_AND_BUBBLE_TOGGLES in smartKeys)
        assertTrue(SettingsSectionKey.AUTO_SPEAK_AND_TTS in smartKeys)
        assertTrue(SettingsSectionKey.BASIC_PERMISSIONS in smartKeys)
        assertFalse(SettingsSectionKey.LLM_ROUTING_AND_ENDPOINTS in smartKeys)
        assertFalse(SettingsSectionKey.CAPTURE_OVERLAY_TUNER in smartKeys)

        // Advanced power-user controls
        assertTrue(SettingsSectionKey.LLM_ROUTING_AND_ENDPOINTS in advancedKeys)
        assertTrue(SettingsSectionKey.SCREEN_CAPTURE_DEFAULTS in advancedKeys)
        assertTrue(SettingsSectionKey.PC_PAIRING_AND_QR in advancedKeys)
        assertTrue(SettingsSectionKey.BACKUP_EXPORT_IMPORT in advancedKeys)
        assertFalse(SettingsSectionKey.CAPTURE_OVERLAY_TUNER in advancedKeys)
        assertFalse(SettingsSectionKey.LIVE_DEBUG_INFO in advancedKeys)
        assertFalse(SettingsSectionKey.BUILD_METADATA_DIAGNOSTICS in advancedKeys)

        // Developer experimental & diagnostic controls
        assertTrue(SettingsSectionKey.CAPTURE_OVERLAY_TUNER in devKeys)
        assertTrue(SettingsSectionKey.LIVE_DEBUG_INFO in devKeys)
        assertTrue(SettingsSectionKey.BUILD_METADATA_DIAGNOSTICS in devKeys)
    }

    @Test
    fun `zero duplicate setting keys exist in any tier view or across hubs`() {
        SettingsMode.entries.forEach { mode ->
            val duplicates = SettingsTierRegistry.duplicateKeysForMode(mode)
            assertTrue("Expected zero duplicate keys in $mode but found $duplicates", duplicates.isEmpty())

            val hubKeys = SettingsTierRegistry.hubsForMode(mode)
                .flatMap { hubId -> SettingsTierRegistry.sectionsForHub(hubId, mode).map { it.key } }
            assertEquals("Hubs must not duplicate any section key in $mode", hubKeys.distinct().size, hubKeys.size)
        }
    }

    @Test
    fun `smart mode shows only essential hubs while advanced and developer unlock all 6 hubs`() {
        val smartHubs = SettingsTierRegistry.hubsForMode(SettingsMode.SMART)
        val advHubs = SettingsTierRegistry.hubsForMode(SettingsMode.ADVANCED)
        val devHubs = SettingsTierRegistry.hubsForMode(SettingsMode.DEVELOPER)

        assertEquals(
            listOf(SettingsHubId.LANGUAGE_VOICE, SettingsHubId.ASSISTANT_SCAN, SettingsHubId.PRIVACY_PERMISSIONS),
            smartHubs
        )
        assertEquals(6, advHubs.size)
        assertEquals(6, devHubs.size)
    }
}
