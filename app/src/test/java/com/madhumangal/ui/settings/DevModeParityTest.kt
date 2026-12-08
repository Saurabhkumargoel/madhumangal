package com.madhumangal.ui.settings

import com.madhumangal.data.SettingsMode
import com.madhumangal.data.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DevModeParityTest {

    @Test
    fun `developer mode enables hasDeveloperAccess without double-gating`() {
        val devPrefs = UserPreferences(settingsMode = SettingsMode.DEVELOPER)
        assertTrue(devPrefs.isDeveloperMode)
        assertTrue(devPrefs.hasDeveloperAccess)
        assertTrue(devPrefs.isAdvancedOrDev)
    }

    @Test
    fun `smart mode keeps background bot listening off by default`() {
        val defaultPrefs = UserPreferences()
        assertEquals(SettingsMode.SMART, defaultPrefs.settingsMode)
        assertFalse(defaultPrefs.isDeveloperMode)
        assertFalse(defaultPrefs.allowBackgroundBotListening)
    }

    @Test
    fun `all 6 material 3 settings hubs are registered`() {
        assertEquals(6, SettingsHubId.entries.size)
        assertTrue(SettingsHubId.entries.contains(SettingsHubId.LANGUAGE_VOICE))
        assertTrue(SettingsHubId.entries.contains(SettingsHubId.ASSISTANT_SCAN))
        assertTrue(SettingsHubId.entries.contains(SettingsHubId.AI_SPEECH))
        assertTrue(SettingsHubId.entries.contains(SettingsHubId.PLUGINS_AUTOMATION))
        assertTrue(SettingsHubId.entries.contains(SettingsHubId.PRIVACY_PERMISSIONS))
        assertTrue(SettingsHubId.entries.contains(SettingsHubId.ADVANCED_ABOUT))
    }
}
