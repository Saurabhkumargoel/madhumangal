package com.madhumangal.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.viewmodel.MainViewModel
import java.util.Locale

@Composable
internal fun CalendarTargetCard(viewModel: MainViewModel, userPreferences: UserPreferences, isHindi: Boolean) {
    val context = LocalContext.current
    SettingsOptionCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (userPreferences.hasDeveloperAccess) {
                    DevModeTierSelector(
                        settingKey = "sec_calendar_config",
                        currentTier = userPreferences.getEffectiveTier("sec_calendar_config", "ADVANCED"),
                        isCurrentlyActive = true,
                        onTierSelected = { tier ->
                            viewModel.updateDevSettingTierOverride("sec_calendar_config", tier)
                            viewModel.toggleDevAdvancedVisibleSetting("sec_calendar_config", tier != "DEVELOPER")
                        }
                    )
                }
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isHindi) "📅 कैलेंडर ऐप (रिमाइंडर)" else "📅 Calendar App (Reminders)", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 12.sp)
            }
            Text(
                text = when (userPreferences.selectedCalendarApp) {
                    UserPreferences.CALENDAR_APP_GOOGLE -> "Google"
                    UserPreferences.CALENDAR_APP_SAMSUNG -> "Samsung"
                    else -> "Default"
                },
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF10B981)
            )
        }
        val calendarOptions = listOf(
            UserPreferences.CALENDAR_APP_GOOGLE to "Google Calendar",
            UserPreferences.CALENDAR_APP_SAMSUNG to "Samsung Calendar",
            UserPreferences.CALENDAR_APP_DEFAULT to "System Default"
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            calendarOptions.forEach { (calKey, label) ->
                val isSel = userPreferences.selectedCalendarApp == calKey
                if (userPreferences.isCalendarAppVisible(calKey)) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSel) Color(0xFF10B981).copy(alpha = 0.2f) else Color.Transparent,
                        border = BorderStroke(1.dp, if (isSel) Color(0xFF10B981) else CardBorder),
                        modifier = Modifier.weight(1f).clickable {
                            viewModel.updateSelectedCalendarApp(calKey)
                            Toast.makeText(context, "Calendar set to: $label", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            if (userPreferences.hasDeveloperAccess) {
                                DevModeTierSelector(
                                    settingKey = "cal_$calKey",
                                    currentTier = userPreferences.getEffectiveTier("cal_$calKey", "ADVANCED"),
                                    isCurrentlyActive = isSel,
                                    onTierSelected = { tier ->
                                        viewModel.updateDevSettingTierOverride("cal_$calKey", tier)
                                        viewModel.toggleDevAdvancedVisibleSetting("cal_$calKey", tier != "DEVELOPER")
                                    }
                                )
                            }
                            Text(label, fontSize = 10.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal, color = if (isSel) Color(0xFF10B981) else TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AdvancedSystemTabControls(viewModel: MainViewModel, userPreferences: UserPreferences, isHindi: Boolean, botName: String) {
    SettingsOptionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Tune, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Column {
                Text(if (isHindi) "ऐप अनुभाग और टैब दृश्यता" else "App Sections & Tab Visibility", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 12.sp)
                Text(if (isHindi) "होम और सेटिंग्स टैब अक्षम नहीं किए जा सकते" else "Home and Settings tabs cannot be disabled", fontSize = 10.sp, color = TextMuted)
            }
        }
        val tabRows = listOf(
            Triple("DUMB_ASSISTANT", "🤖 $botName Assistant", userPreferences.showAssistantTab to viewModel::updateShowAssistantTab),
            Triple("DASHBOARD", "📋 Tasks Dashboard", userPreferences.showDashboardTab to viewModel::updateShowDashboardTab),
            Triple("RECORDER", "🎙️ Audio Recorder", userPreferences.showRecorderTab to viewModel::updateShowRecorderTab),
            Triple("AI", "✨ Ask AI", userPreferences.showAiTab to viewModel::updateShowAiTab),
            Triple("MEDIA", "📁 Media Transcripts", userPreferences.showMediaTab to viewModel::updateShowMediaTab)
        )
        tabRows.forEach { (key, label, pair) ->
            val isHome = userPreferences.homeTab == key
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (isHome) "$label (Home - Locked)" else label,
                    fontSize = 11.sp,
                    color = if (isHome) PrimaryBlue else TextPrimary,
                    fontWeight = if (isHome) FontWeight.Bold else FontWeight.Normal
                )
                Checkbox(
                    checked = isHome || pair.first,
                    enabled = !isHome,
                    onCheckedChange = pair.second,
                    colors = CheckboxDefaults.colors(checkedColor = PrimaryBlue)
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("📜 System Logs", fontSize = 11.sp, color = TextPrimary)
            Checkbox(checked = userPreferences.showLogsTab, onCheckedChange = { viewModel.updateShowLogsTab(it) }, colors = CheckboxDefaults.colors(checkedColor = PrimaryBlue))
        }
    }

    SettingsOptionCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Description, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isHindi) "लॉग एक्सटेंशन" else "Log Extension", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 12.sp)
            }
            Row(modifier = Modifier.width(156.dp)) {
                SettingsChipRow(
                    options = listOf(Triple("log", ".log", PrimaryBlue), Triple("txt", ".txt", PrimaryBlue), Triple("md", ".md", PrimaryBlue)),
                    selected = userPreferences.logFileExtension.lowercase(Locale.ROOT),
                    onSelect = { viewModel.updateLogFileExtension(it) }
                )
            }
        }
    }

    SettingsOptionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.GraphicEq, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isHindi) "रिकॉर्डर लेआउट" else "Recorder Layout", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 12.sp)
        }
        SettingsChipRow(
            options = listOf(
                Triple("BOTH_TABS", if (isHindi) "दोनों" else "Dual (Both)", PrimaryBlue),
                Triple("BOTTOM_MEDIA_ONLY", if (isHindi) "मीडिया नीचे" else "Media Bottom", PrimaryBlue),
                Triple("DEDICATED_TAB_ONLY", if (isHindi) "केवल टैब" else "Tab Only", PrimaryBlue)
            ),
            selected = userPreferences.recorderLayoutMode,
            onSelect = { viewModel.updateRecorderLayoutMode(it) }
        )
    }

    SettingsOptionCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = ActiveRed, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isHindi) "एबॉर्शन डिफ़ॉल्ट" else "Default Abort", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 12.sp)
            }
            Row(modifier = Modifier.width(170.dp)) {
                SettingsChipRow(
                    options = listOf(
                        Triple("ALL_FILES", if (isHindi) "सभी फ़ाइलें" else "All Chunks", ActiveRed),
                        Triple("LAST_FILE_ONLY", if (isHindi) "केवल अंतिम" else "Last Only", ActiveRed)
                    ),
                    selected = userPreferences.defaultAbortSelection,
                    onSelect = { viewModel.updateDefaultAbortSelection(it) },
                    selectedTextColor = Color.White
                )
            }
        }
    }
}
