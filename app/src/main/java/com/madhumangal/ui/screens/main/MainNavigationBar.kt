package com.madhumangal.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.SettingsMode
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.util.AppStrings

enum class MainTab {
    HOME,
    DUMB_ASSISTANT,
    DASHBOARD,
    RECORDER,
    AI,
    MEDIA,
    LOGS,
    SETTINGS
}

private val TAB_NAME_MAP = mapOf(
    "DUMB_ASSISTANT" to MainTab.DUMB_ASSISTANT,
    "DASHBOARD" to MainTab.DASHBOARD,
    "RECORDER" to MainTab.RECORDER,
    "AI" to MainTab.AI,
    "MEDIA" to MainTab.MEDIA,
    "LOGS" to MainTab.LOGS,
    "SETTINGS" to MainTab.SETTINGS
)

internal fun resolveHomeContentTab(homeTab: String): MainTab = when (homeTab) {
    "RECORDER" -> MainTab.RECORDER
    "AI" -> MainTab.AI
    "DASHBOARD" -> MainTab.DASHBOARD
    "MEDIA" -> MainTab.MEDIA
    else -> MainTab.DUMB_ASSISTANT
}

internal fun resolveDefaultHomeTab(prefs: UserPreferences): MainTab {
    if (prefs.settingsMode == SettingsMode.SMART) return MainTab.HOME
    return resolveHomeContentTab(prefs.homeTab)
}

internal fun resolveVisibleTabs(prefs: UserPreferences): List<MainTab> {
    if (prefs.settingsMode == SettingsMode.SMART) {
        return listOf(MainTab.HOME, MainTab.SETTINGS)
    }

    val enabledTabs = buildSet {
        if (prefs.showAssistantTab || prefs.homeTab == "DUMB_ASSISTANT") add(MainTab.DUMB_ASSISTANT)
        if (prefs.showDashboardTab || prefs.homeTab == "DASHBOARD") add(MainTab.DASHBOARD)
        if (prefs.showRecorderTab || prefs.homeTab == "RECORDER") add(MainTab.RECORDER)
        if (prefs.showAiTab || prefs.homeTab == "AI") add(MainTab.AI)
        if (prefs.showMediaTab || prefs.homeTab == "MEDIA") add(MainTab.MEDIA)
        if (prefs.showLogsTab) add(MainTab.LOGS)
        add(MainTab.SETTINGS)
    }

    val orderTokens = prefs.tabOrder.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    val ordered = mutableListOf<MainTab>()
    for (token in orderTokens) {
        val tab = TAB_NAME_MAP[token]
        if (tab != null && tab in enabledTabs && tab !in ordered) {
            ordered.add(tab)
        }
    }
    for (tab in enabledTabs) {
        if (tab !in ordered) ordered.add(tab)
    }
    return ordered
}

@Composable
internal fun MainNavigationBar(
    visibleTabs: List<MainTab>,
    selectedTab: MainTab,
    userPreferences: UserPreferences,
    isHindi: Boolean,
    onTabClick: (MainTab) -> Unit
) {
    NavigationBar(containerColor = SurfaceDark) {
        val itemColors = NavigationBarItemDefaults.colors(
            selectedIconColor = PrimaryBlue,
            selectedTextColor = PrimaryBlue,
            indicatorColor = DarkBackground,
            unselectedIconColor = TextMuted,
            unselectedTextColor = TextMuted
        )

        visibleTabs.forEach { tab ->
            if (tab == MainTab.AI) {
                NavigationBarItem(
                    selected = selectedTab == MainTab.AI,
                    onClick = { onTabClick(MainTab.AI) },
                    icon = {
                        Surface(
                            shape = CircleShape,
                            color = if (selectedTab == MainTab.AI) AccentPurple else AccentPurple.copy(alpha = 0.2f),
                            modifier = Modifier.size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = "Ask AI",
                                    tint = if (selectedTab == MainTab.AI) Color.White else AccentPurple,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    },
                    label = {
                        Text(
                            text = AppStrings.get("tab_ai", isHindi),
                            fontWeight = if (selectedTab == MainTab.AI) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedTab == MainTab.AI) AccentPurple else TextMuted,
                            fontSize = 10.sp
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(indicatorColor = Color.Transparent)
                )
            } else {
                val (icon, label, contentDesc) = resolveTabSpec(tab, userPreferences, isHindi)
                NavigationBarItem(
                    selected = selectedTab == tab,
                    onClick = { onTabClick(tab) },
                    icon = { Icon(icon, contentDescription = contentDesc) },
                    label = { Text(label, fontSize = 10.sp) },
                    colors = itemColors
                )
            }
        }
    }
}

private fun resolveTabSpec(
    tab: MainTab,
    prefs: UserPreferences,
    isHindi: Boolean
): Triple<ImageVector, String, String> = when (tab) {
    MainTab.HOME -> {
        val homeIcon = when (prefs.homeTab) {
            "RECORDER" -> Icons.Default.Mic
            "AI" -> Icons.Default.AutoAwesome
            "DASHBOARD" -> Icons.Default.CheckCircle
            "MEDIA" -> Icons.Default.PermMedia
            else -> Icons.Default.SmartToy
        }
        Triple(homeIcon, AppStrings.get("tab_home", isHindi), "Home")
    }
    MainTab.DUMB_ASSISTANT -> Triple(
        Icons.Default.SmartToy,
        AppStrings.get("tab_assistant", isHindi),
        prefs.customBotName.ifBlank { "Assistant" }
    )
    MainTab.DASHBOARD -> Triple(Icons.Default.CheckCircle, AppStrings.get("tab_dashboard", isHindi), "Dashboard")
    MainTab.RECORDER -> Triple(Icons.Default.Mic, AppStrings.get("tab_recorder", isHindi), "Recorder")
    MainTab.MEDIA -> Triple(Icons.Default.PermMedia, AppStrings.get("tab_media", isHindi), "Media")
    MainTab.LOGS -> Triple(Icons.Default.Terminal, AppStrings.get("tab_logs", isHindi), "Logs")
    MainTab.SETTINGS -> Triple(Icons.Default.Settings, AppStrings.get("tab_settings", isHindi), "Settings")
    MainTab.AI -> Triple(Icons.Default.AutoAwesome, AppStrings.get("tab_ai", isHindi), "Ask AI")
}
