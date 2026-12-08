package com.madhumangal.ui.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    var aiHinglishEnabled by remember { mutableStateOf(userPreferences.appLanguage == "hi") }
    var selectedTtsVoice by remember { mutableStateOf("hi-IN-default") }

    SettingsHubSubScreenScaffold(
        title = if (isHindi) "भाषा और आवाज़" else "Language & Voice",
        subtitle = "UI vs AI Hinglish • TTS Voice • Wake-Word",
        onBack = onBack
    ) {
        SettingsOptionCard {
            Text(
                text = "UI vs AI Hinglish Split",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = TextPrimary
            )
            Text(
                text = "Keep UI in English or Hindi while allowing AI replies in natural Hinglish.",
                fontSize = 11.sp,
                color = TextMuted
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("AI Hinglish Replies", fontSize = 12.sp, color = TextPrimary)
                Switch(
                    checked = aiHinglishEnabled,
                    onCheckedChange = { enabled ->
                        aiHinglishEnabled = enabled
                        viewModel.updateAppLanguage(if (enabled) "hi" else "en")
                    }
                )
            }
        }

        SettingsOptionCard {
            Text(
                text = "Persistent TTS Voice Picker",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = TextPrimary
            )
            val voices = listOf("hi-IN-default" to "Hindi Natural", "en-IN-default" to "Indian English", "hinglish-warm" to "Hinglish Warm")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                voices.forEach { (id, label) ->
                    FilterChip(
                        selected = selectedTtsVoice == id,
                        onClick = { selectedTtsVoice = id },
                        label = { Text(label, fontSize = 11.sp) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = {
                    Toast.makeText(context, "Previewing TTS voice: $selectedTtsVoice", Toast.LENGTH_SHORT).show()
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
            ) {
                Text("Preview Voice", fontSize = 12.sp, color = Color.White)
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
