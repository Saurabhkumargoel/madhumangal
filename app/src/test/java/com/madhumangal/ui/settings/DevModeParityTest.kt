package com.madhumangal.ui.settings

import com.madhumangal.data.ModelCatalog
import com.madhumangal.data.SettingsMode
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.theme.ALL_APP_THEMES
import com.madhumangal.util.AppConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DevModeParityTest {

    @Test
    fun `isAdvancedOrDev is true for ADVANCED, DEVELOPER, and hasDeveloperAccess`() {
        val advPrefs = UserPreferences(settingsMode = SettingsMode.ADVANCED)
        assertTrue(advPrefs.isAdvancedOrDev)
        assertFalse(advPrefs.isDeveloperMode)

        val devPrefs = UserPreferences(settingsMode = SettingsMode.DEVELOPER)
        assertTrue(devPrefs.isDeveloperMode)
        assertTrue(devPrefs.hasDeveloperAccess)
        assertTrue(devPrefs.isAdvancedOrDev)

        val smartPrefs = UserPreferences(settingsMode = SettingsMode.SMART)
        assertEquals(AppConstants.IS_DEV_FLAVOR, smartPrefs.hasDeveloperAccess)
        assertEquals(smartPrefs.hasDeveloperAccess, smartPrefs.isAdvancedOrDev)
    }

    @Test
    fun `advanced mode exposes all power-user models, themes, and calendars even if devAdvancedVisibleSettings is empty`() {
        val advEmptyPrefs = UserPreferences(
            settingsMode = SettingsMode.ADVANCED,
            devAdvancedVisibleSettings = emptySet()
        )
        assertTrue(ModelCatalog.AVAILABLE_AI_MODELS.all { advEmptyPrefs.isAiModelVisible(it.id) })
        assertTrue(ModelCatalog.AVAILABLE_STT_MODELS.all { advEmptyPrefs.isSttModelVisible(it.id) })
        assertTrue(ALL_APP_THEMES.all { advEmptyPrefs.isThemeVisible(it.id) })
        assertTrue(advEmptyPrefs.isCalendarAppVisible(UserPreferences.CALENDAR_APP_GOOGLE))
        assertTrue(advEmptyPrefs.isCalendarAppVisible(UserPreferences.CALENDAR_APP_SAMSUNG))
        assertTrue(advEmptyPrefs.isCalendarAppVisible(UserPreferences.CALENDAR_APP_DEFAULT))
        assertTrue(advEmptyPrefs.isPowerUserFeatureVisible("sec_audio_recording"))
        assertTrue(advEmptyPrefs.isPowerUserFeatureVisible("sec_backup_export"))
        assertTrue(advEmptyPrefs.isPowerUserFeatureVisible("sec_tabs"))
    }

    @Test
    fun `developer mode exposes 100 percent of all settings, models, and themes regardless of overrides`() {
        val devPrefs = UserPreferences(
            settingsMode = SettingsMode.DEVELOPER,
            devAdvancedVisibleSettings = emptySet(),
            devSettingTierOverrides = mapOf("ai_${UserPreferences.AI_MODEL_CLOUD_GEMINI}" to "DEVELOPER")
        )
        assertTrue(devPrefs.isSettingVisible("any_dev_only_key", defaultTier = "DEVELOPER"))
        assertTrue(ModelCatalog.AVAILABLE_AI_MODELS.all { devPrefs.isAiModelVisible(it.id) })
        assertTrue(ModelCatalog.AVAILABLE_STT_MODELS.all { devPrefs.isSttModelVisible(it.id) })
        assertTrue(ALL_APP_THEMES.all { devPrefs.isThemeVisible(it.id) })
    }

    @Test
    fun `smart mode enables always-active listening, Google STT, English app, Hindi bot, and beep mute off by default`() {
        val defaultPrefs = UserPreferences()
        assertEquals(SettingsMode.SMART, defaultPrefs.settingsMode)
        assertFalse(defaultPrefs.isDeveloperMode)
        assertTrue(defaultPrefs.allowBackgroundBotListening)
        assertFalse(defaultPrefs.muteRecognizerBeepsAfterFirstStart)
        assertEquals(UserPreferences.STT_MODEL_GOOGLE_SPEECH, defaultPrefs.selectedSttModel)
        assertEquals("en", defaultPrefs.appLanguage)
        assertEquals("hi", defaultPrefs.aiLanguage)
    }

    @Test
    fun `developer hub wires silent Google STT beep toggle cleanly`() {
        val settingsDir = listOf(
            File("src/main/java/com/madhumangal/ui/settings"),
            File("app/src/main/java/com/madhumangal/ui/settings")
        ).firstOrNull { it.isDirectory }
            ?: return

        val advHubText = File(settingsDir, "AdvancedSupportAboutHubScreen.kt").readText()
        assertTrue(
            "Developer hub must wire muteRecognizerBeepsAfterFirstStart toggle",
            advHubText.contains("muteRecognizerBeepsAfterFirstStart") &&
                advHubText.contains("updateMuteRecognizerBeepsAfterFirstStart")
        )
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

    @Test
    fun `settings hubs have zero orphaned screens, zero placeholder toasts, and initialize showDevTools from hasDeveloperAccess`() {
        val settingsDir = listOf(
            File("src/main/java/com/madhumangal/ui/settings"),
            File("app/src/main/java/com/madhumangal/ui/settings")
        ).firstOrNull { it.isDirectory }
            ?: return

        val settingsTabText = File(settingsDir, "SettingsTab.kt").readText()
        val hubModelsText = File(settingsDir, "SettingsHubModels.kt").readText()
        assertTrue(settingsTabText.contains("SettingsModeSelectorCard"))
        assertTrue(hubModelsText.contains("SettingsMode.DEVELOPER"))

        val advHubText = File(settingsDir, "AdvancedSupportAboutHubScreen.kt").readText()
        assertTrue(
            "showDevTools must initialize from userPreferences.hasDeveloperAccess",
            advHubText.contains("remember(userPreferences.hasDeveloperAccess)") &&
                advHubText.contains("mutableStateOf(userPreferences.hasDeveloperAccess)")
        )

        val bannedPlaceholders = listOf(
            "Previewing TTS voice",
            "Mock Wake-Word",
            "Unstable Pre-Alpha Flags",
            "Raw Logcat & Packet Inspector",
            "Raw DB & Shizuku Probes",
            "Community intent pack manager opened",
            "Webhook endpoints saved",
            "Correction dataset exported to Downloads",
            "Hotwords updated"
        )
        val hubFiles = settingsDir.listFiles { _, name -> name.endsWith("HubScreen.kt") }.orEmpty()
        assertEquals(6, hubFiles.size)
        for (hub in hubFiles) {
            val stem = hub.nameWithoutExtension
            assertTrue("$stem must be wired in SettingsTab.kt", settingsTabText.contains(stem))
            val text = hub.readText()
            for (placeholder in bannedPlaceholders) {
                assertFalse("Found fake placeholder '$placeholder' in ${hub.name}", text.contains(placeholder))
            }
        }
    }
}
