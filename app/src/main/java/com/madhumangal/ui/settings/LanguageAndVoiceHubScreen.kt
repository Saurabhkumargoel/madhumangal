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
                    Text("Off by default: keep Bot mic active when switching tabs or backgrounding app", fontSize = 11.sp, color = TextMuted)
                }
                Switch(
                    checked = userPreferences.allowBackgroundBotListening,
                    onCheckedChange = { viewModel.updateAllowBackgroundBotListening(it) }
                )
            }
        }

        SettingsGeneralSection(viewModel, userPreferences, isHindi)
        SettingsThemeAndAppearanceSection(viewModel, userPreferences, isHindi, onOpenCustomThemeDialog)
    }
}
