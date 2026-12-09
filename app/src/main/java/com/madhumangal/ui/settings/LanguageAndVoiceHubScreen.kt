package com.madhumangal.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.MadhumangalApplication
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.screens.SettingsGeneralSection
import com.madhumangal.ui.screens.SettingsOptionCard
import com.madhumangal.ui.screens.SettingsThemeAndAppearanceSection
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.viewmodel.MainViewModel

@Composable
fun LanguageAndVoiceHubScreen(
    viewModel: MainViewModel,
    userPreferences: UserPreferences,
    isHindi: Boolean,
    onOpenCustomThemeDialog: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val botName = userPreferences.customBotName.trim().ifBlank { "Assistant" }

    SettingsHubSubScreenScaffold(
        title = if (isHindi) "भाषा, थीम और आवाज़" else "Language, Theme & Voice",
        subtitle = "UI & AI Language • Live TTS Test • Themes & Tabs",
        onBack = onBack
    ) {
        SettingsOptionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(if (isHindi) "ऑटो-स्पीक डिफ़ॉल्ट" else "Auto-Speak Responses", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
                    Text(if (isHindi) "सहायक के उत्तर स्वतः बोलकर सुनाएं" else "Automatically speak assistant replies aloud by default", fontSize = 11.sp, color = TextMuted)
                }
                Switch(
                    checked = userPreferences.autoSpeakEnabled,
                    onCheckedChange = { viewModel.updateAutoSpeakEnabled(it) }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isHindi) "TTS आवाज़ परीक्षण" else "Live TTS Voice Preview",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = TextPrimary
            )
            Text(
                text = "Voice: ${userPreferences.selectedTtsVoice.ifBlank { "System Default" }} • Speed: ${userPreferences.ttsSpeed}x",
                fontSize = 11.sp,
                color = TextMuted
            )
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = {
                    val sample = if (userPreferences.aiLanguage == "hi" || userPreferences.appLanguage == "hi") {
                        "नमस्ते! मैं $botName हूँ, आपकी सहायता के लिए तैयार हूँ।"
                    } else {
                        "Hello! I am $botName, ready to assist you."
                    }
                    (context.applicationContext as? MadhumangalApplication)
                        ?.voiceAssistantManager
                        ?.speak(sample, "settings_preview")
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
            ) {
                Text(if (isHindi) "आवाज़ चलाएं" else "Test Current TTS Voice", fontSize = 12.sp, color = Color.White)
            }
        }

        SettingsOptionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Background & Cross-Tab Bot Listening", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
                    Text("On by default: keep assistant mic active across all tabs and background", fontSize = 11.sp, color = TextMuted)
                }
                Switch(
                    checked = userPreferences.allowBackgroundBotListening,
                    onCheckedChange = { viewModel.updateAllowBackgroundBotListening(it) }
                )
            }
        }

        SettingsGeneralSection(viewModel, userPreferences, isHindi)
        if (SettingsTierRegistry.isSectionVisible(SettingsSectionKey.THEME_AND_ORB_CUSTOMIZATION, userPreferences.settingsMode)) {
            SettingsThemeAndAppearanceSection(viewModel, userPreferences, isHindi, onOpenCustomThemeDialog)
        } else {
            SettingsOptionCard {
                Text(if (isHindi) "ऐप थीम" else "App Theme", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
                com.madhumangal.ui.screens.SettingsChipRow(
                    options = listOf(
                        Triple("MIDNIGHT_BLUE", "Midnight", PrimaryBlue),
                        Triple("GRADIENT_BLACK", "OLED", PrimaryBlue),
                        Triple("MATERIAL_YOU", "Dynamic", PrimaryBlue),
                        Triple("LIGHT", "Light", PrimaryBlue)
                    ),
                    selected = userPreferences.activeTheme,
                    onSelect = { viewModel.updateActiveTheme(it) }
                )
            }
        }
    }
}
