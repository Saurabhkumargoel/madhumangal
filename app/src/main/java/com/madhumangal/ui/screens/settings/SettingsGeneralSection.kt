package com.madhumangal.ui.screens

import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.madhumangal.data.SettingsMode
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary
import com.madhumangal.ui.viewmodel.MainViewModel
import com.madhumangal.util.TtsVoiceHelper
import com.madhumangal.util.AppStrings
import java.util.Locale

@Composable
fun SettingsGeneralSection(
    viewModel: MainViewModel,
    userPreferences: UserPreferences,
    isHindi: Boolean
) {
    val context = LocalContext.current
    val isAdvanced = userPreferences.isAdvancedOrDev
    val botName = userPreferences.customBotName.trim().ifBlank { "Assistant" }

    SettingsSectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsOptionCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Language, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(AppStrings.get("app_language", isHindi), fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 12.sp)
                    }
                    Row(modifier = Modifier.width(156.dp)) {
                        SettingsChipRow(
                            options = listOf(Triple("en", "English", PrimaryBlue), Triple("hi", "हिन्दी", PrimaryBlue)),
                            selected = if (userPreferences.appLanguage == "hi") "hi" else "en",
                            onSelect = { code ->
                                viewModel.updateAppLanguage(code)
                                Toast.makeText(context, if (code == "hi") "ऐप की भाषा हिन्दी सेट की गई" else "App language set to English", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                }
            }

            SettingsOptionCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isHindi) "एआई भाषा" else "AI Language", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 12.sp)
                    }
                    Row(modifier = Modifier.width(185.dp)) {
                        SettingsChipRow(
                            options = listOf(
                                Triple("auto", if (isHindi) "ऑटो" else "Auto", AccentPurple),
                                Triple("hi", "हिन्दी", AccentPurple),
                                Triple("en", "English", AccentPurple)
                            ),
                            selected = userPreferences.aiLanguage,
                            onSelect = { viewModel.updateAiLanguage(it) },
                            selectedTextColor = Color.White
                        )
                    }
                }
            }

            SettingsOptionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (userPreferences.settingsMode == SettingsMode.SMART) Icons.Default.Bolt else Icons.Default.Tune, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(AppStrings.get("mode_selection", isHindi), fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 12.sp)
                }
                SettingsChipRow(
                    options = listOf(
                        Triple(SettingsMode.SMART, "⚡ Smart", PrimaryBlue),
                        Triple(SettingsMode.ADVANCED, "⚙️ Advanced", AccentPurple),
                        Triple(SettingsMode.DEVELOPER, "🛠️ Dev", Color(0xFF10B981))
                    ),
                    selected = userPreferences.settingsMode,
                    onSelect = { mode ->
                        viewModel.updateSettingsMode(mode)
                        Toast.makeText(context, "Mode switched to: ${mode.label}", Toast.LENGTH_SHORT).show()
                    }
                )
            }

            SettingsSwitchRow(
                title = if (isHindi) "रिकॉर्डिंग उलटी क्रमबद्ध करें" else "Inverse Recordings Sort",
                subtitle = if (isHindi) "पुरानी रिकॉर्डिंग ऊपर व चैट जैसा उलटा स्क्रॉल" else "Oldest at top, reverse chat-style history scroll",
                checked = userPreferences.inverseRecordingsSort,
                onCheckedChange = { viewModel.updateInverseRecordingsSort(it) }
            )

            val isCalendarVisible = userPreferences.hasDeveloperAccess ||
                (userPreferences.settingsMode == SettingsMode.ADVANCED && userPreferences.devAdvancedVisibleSettings.contains("sec_calendar_config"))
            if (isCalendarVisible) {
                CalendarTargetCard(viewModel, userPreferences, isHindi)
            }

            HomeScreenSelectorCard(viewModel, userPreferences, isHindi, botName)
            AppTabReorderingCard(userPreferences = userPreferences, viewModel = viewModel, isHindi = isHindi)

            SettingsOptionCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Speed, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isHindi) "बोलने की गति (TTS Speed)" else "Voice Speech Speed", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 12.sp)
                    }
                    Text("${String.format(Locale.US, "%.2f", userPreferences.ttsSpeed)}x", fontWeight = FontWeight.Bold, color = PrimaryBlue, fontSize = 12.sp)
                }
                Slider(
                    value = userPreferences.ttsSpeed,
                    onValueChange = { viewModel.updateTtsSpeed(it) },
                    valueRange = 0.5f..2.0f,
                    steps = 14,
                    colors = SliderDefaults.colors(thumbColor = PrimaryBlue, activeTrackColor = PrimaryBlue)
                )
            }

            SettingsOptionCard {
                val context = androidx.compose.ui.platform.LocalContext.current
                var installedVoices by remember { mutableStateOf<List<Voice>>(emptyList()) }
                var voiceMenuExpanded by remember { mutableStateOf(false) }

                DisposableEffect(Unit) {
                    var tts: TextToSpeech? = null
                    tts = TextToSpeech(context) { status ->
                        if (status == TextToSpeech.SUCCESS) {
                            installedVoices = TtsVoiceHelper.listInstalledVoices(tts)
                        }
                    }
                    onDispose {
                        tts?.stop()
                        tts?.shutdown()
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { voiceMenuExpanded = true },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isHindi) "TTS आवाज़ चुनें" else "TTS Voice",
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            fontSize = 12.sp
                        )
                        val selectedLabel = userPreferences.selectedTtsVoice.ifBlank {
                            if (isHindi) "सिस्टम डिफ़ॉल्ट" else "System Default"
                        }
                        Text(
                            text = selectedLabel,
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = PrimaryBlue)
                }

                DropdownMenu(
                    expanded = voiceMenuExpanded,
                    onDismissRequest = { voiceMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(if (isHindi) "सिस्टम डिफ़ॉल्ट" else "System Default") },
                        onClick = {
                            viewModel.updateSelectedTtsVoice("")
                            voiceMenuExpanded = false
                        }
                    )
                    installedVoices.forEach { voice ->
                        DropdownMenuItem(
                            text = { Text("${voice.locale.displayName} (${voice.name})") },
                            onClick = {
                                viewModel.updateSelectedTtsVoice(voice.name)
                                voiceMenuExpanded = false
                            }
                        )
                    }
                }
            }

            SettingsOptionCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isHindi) "वॉयस रुकावट संवेदनशीलता" else "Bot Voice Interruption Gate", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 12.sp)
                    }
                    Text("${userPreferences.botInterruptionNoiseGateDb} dB", fontWeight = FontWeight.Bold, color = AccentPurple, fontSize = 12.sp)
                }
                Text(
                    text = if (isHindi) "बोलते समय $botName को रोकने हेतु न्यूनतम आवाज़। शोर से बचने के लिए -18 dB से -16 dB रखें।"
                    else "Minimum volume to interrupt $botName while speaking. Set -18 to -16 dB to avoid room noise.",
                    fontSize = 10.sp,
                    color = TextMuted
                )
                Slider(
                    value = userPreferences.botInterruptionNoiseGateDb.toFloat(),
                    onValueChange = { viewModel.updateBotInterruptionNoiseGateDb(it.toInt()) },
                    valueRange = -35f..-15f,
                    steps = 19,
                    colors = SliderDefaults.colors(thumbColor = AccentPurple, activeTrackColor = AccentPurple)
                )
            }

            SettingsSwitchRow(
                title = if (isHindi) "🌐 लाइव इंटरनेट सर्च (Web Search)" else "🌐 Live Web Search",
                subtitle = if (isHindi) "ताज़ा जवाबों के लिए इंटरनेट खोज सक्षम करें।" else "Allows $botName and Ask AI to query live web info.",
                checked = userPreferences.isWebSearchEnabled,
                onCheckedChange = { viewModel.updateWebSearchEnabled(it) },
                accentColor = Color(0xFF06B6D4),
                icon = Icons.Default.TravelExplore
            )

            if (isAdvanced) {
                AdvancedSystemTabControls(viewModel, userPreferences, isHindi, botName)
            }
        }
    }
}

@Composable
private fun HomeScreenSelectorCard(viewModel: MainViewModel, userPreferences: UserPreferences, isHindi: Boolean, botName: String) {
    val homeOptions = if (userPreferences.settingsMode == SettingsMode.SMART) {
        listOf(
            Triple("DUMB_ASSISTANT", "🤖 $botName", PrimaryBlue),
            Triple("RECORDER", if (isHindi) "🎙️ रिकॉर्डर" else "🎙️ Recorder", PrimaryBlue),
            Triple("AI", if (isHindi) "✨ एआई" else "✨ Ask AI", PrimaryBlue)
        )
    } else {
        listOf(
            Triple("DUMB_ASSISTANT", "🤖 $botName", PrimaryBlue),
            Triple("DASHBOARD", if (isHindi) "📋 कार्य" else "📋 Tasks", PrimaryBlue),
            Triple("RECORDER", if (isHindi) "🎙️ रिकॉर्डर" else "🎙️ Rec", PrimaryBlue),
            Triple("AI", if (isHindi) "✨ एआई" else "✨ AI", PrimaryBlue),
            Triple("MEDIA", if (isHindi) "📁 मीडिया" else "📁 Media", PrimaryBlue)
        )
    }
    SettingsOptionCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Home, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isHindi) "होम स्क्रीन" else "Home Screen", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 12.sp)
            }
            Text(
                text = if (userPreferences.settingsMode == SettingsMode.SMART) "2-Tab Navigation" else "Start Screen",
                fontSize = 10.sp,
                color = TextMuted
            )
        }
        SettingsChipRow(
            options = homeOptions,
            selected = userPreferences.homeTab,
            onSelect = { key ->
                viewModel.updateHomeTab(key)
                when (key) {
                    "DUMB_ASSISTANT" -> viewModel.updateShowAssistantTab(true)
                    "DASHBOARD" -> viewModel.updateShowDashboardTab(true)
                    "RECORDER" -> viewModel.updateShowRecorderTab(true)
                    "AI" -> viewModel.updateShowAiTab(true)
                    "MEDIA" -> viewModel.updateShowMediaTab(true)
                }
            }
        )
    }
}
