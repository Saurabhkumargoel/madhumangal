package com.madhumangal.ui.screens

import com.madhumangal.data.SettingsMode
import com.madhumangal.data.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Test

class MainScreenNavigationAndBackTest {

    @Test
    fun `resolveVisibleTabs returns 2 tabs in SMART mode`() {
        val prefs = UserPreferences(
            settingsMode = SettingsMode.SMART,
            showLogsTab = true,
            showDashboardTab = true
        )
        assertEquals(listOf(MainTab.HOME, MainTab.SETTINGS), resolveVisibleTabs(prefs))
        assertEquals(MainTab.HOME, resolveDefaultHomeTab(prefs))
    }

    @Test
    fun `resolveVisibleTabs honors custom tab order and forces homeTab inclusion in ADVANCED mode`() {
        val prefs = UserPreferences(
            settingsMode = SettingsMode.ADVANCED,
            homeTab = "RECORDER",
            showAssistantTab = false,
            showDashboardTab = true,
            showRecorderTab = false,
            showAiTab = true,
            showMediaTab = false,
            showLogsTab = true,
            tabOrder = "SETTINGS,LOGS,RECORDER,DASHBOARD,AI"
        )
        assertEquals(
            listOf(MainTab.SETTINGS, MainTab.LOGS, MainTab.RECORDER, MainTab.DASHBOARD, MainTab.AI),
            resolveVisibleTabs(prefs)
        )
        assertEquals(MainTab.RECORDER, resolveDefaultHomeTab(prefs))
    }

    @Test
    fun `resolveHomeContentTab maps all supported tabs and falls back to DUMB_ASSISTANT`() {
        assertEquals(MainTab.RECORDER, resolveHomeContentTab("RECORDER"))
        assertEquals(MainTab.AI, resolveHomeContentTab("AI"))
        assertEquals(MainTab.DASHBOARD, resolveHomeContentTab("DASHBOARD"))
        assertEquals(MainTab.MEDIA, resolveHomeContentTab("MEDIA"))
        assertEquals(MainTab.DUMB_ASSISTANT, resolveHomeContentTab("UNKNOWN"))
    }

    @Test
    fun `resolveMainBackAction follows strict priority order`() {
        assertEquals(
            MainBackAction.CLEAR_SELECTION,
            resolveMainBackAction(
                hasActiveSelection = true,
                showPendingLanJobsSheet = true,
                showSpeakerNamingSheet = true,
                showPluginManagerSheet = true,
                showAiAskSheet = true,
                showWhatsNewDialog = true,
                showAbortDialog = true,
                searchQuery = "query",
                selectedTab = MainTab.SETTINGS,
                defaultHomeTab = MainTab.HOME
            )
        )
        assertEquals(
            MainBackAction.DISMISS_PENDING_LAN_SHEET,
            resolveMainBackAction(
                hasActiveSelection = false,
                showPendingLanJobsSheet = true,
                showSpeakerNamingSheet = true,
                showPluginManagerSheet = true,
                showAiAskSheet = true,
                showWhatsNewDialog = true,
                showAbortDialog = true,
                searchQuery = "query",
                selectedTab = MainTab.SETTINGS,
                defaultHomeTab = MainTab.HOME
            )
        )
        assertEquals(
            MainBackAction.DISMISS_PLUGIN_SHEET,
            resolveMainBackAction(
                hasActiveSelection = false,
                showPendingLanJobsSheet = false,
                showSpeakerNamingSheet = false,
                showPluginManagerSheet = true,
                showAiAskSheet = true,
                showWhatsNewDialog = false,
                showAbortDialog = false,
                searchQuery = "query",
                selectedTab = MainTab.SETTINGS,
                defaultHomeTab = MainTab.HOME
            )
        )
        assertEquals(
            MainBackAction.CLEAR_SEARCH,
            resolveMainBackAction(
                hasActiveSelection = false,
                showPendingLanJobsSheet = false,
                showSpeakerNamingSheet = false,
                showPluginManagerSheet = false,
                showAiAskSheet = false,
                showWhatsNewDialog = false,
                showAbortDialog = false,
                searchQuery = "groceries",
                selectedTab = MainTab.SETTINGS,
                defaultHomeTab = MainTab.HOME
            )
        )
        assertEquals(
            MainBackAction.RETURN_HOME,
            resolveMainBackAction(
                hasActiveSelection = false,
                showPendingLanJobsSheet = false,
                showSpeakerNamingSheet = false,
                showPluginManagerSheet = false,
                showAiAskSheet = false,
                showWhatsNewDialog = false,
                showAbortDialog = false,
                searchQuery = "",
                selectedTab = MainTab.SETTINGS,
                defaultHomeTab = MainTab.HOME
            )
        )
        assertEquals(
            MainBackAction.CONFIRM_OR_EXIT,
            resolveMainBackAction(
                hasActiveSelection = false,
                showPendingLanJobsSheet = false,
                showSpeakerNamingSheet = false,
                showPluginManagerSheet = false,
                showAiAskSheet = false,
                showWhatsNewDialog = false,
                showAbortDialog = false,
                searchQuery = "",
                selectedTab = MainTab.HOME,
                defaultHomeTab = MainTab.HOME
            )
        )
    }
}
