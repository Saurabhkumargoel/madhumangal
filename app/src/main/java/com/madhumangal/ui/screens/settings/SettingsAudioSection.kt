package com.madhumangal.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.viewmodel.MainViewModel

@Composable
fun SettingsAudioSection(
    viewModel: MainViewModel,
    userPreferences: UserPreferences,
    isIgnoringBattery: Boolean,
    isHindi: Boolean
) {
    val context = LocalContext.current

    SettingsSectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Sample Rate (Audio Quality):", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = TextPrimary)
            val rates = listOf(
                Triple(UserPreferences.QUALITY_TINIEST, "8 kHz", "Tiniest"),
                Triple(UserPreferences.QUALITY_SPEECH, "16 kHz", "Speech"),
                Triple(UserPreferences.QUALITY_STANDARD, "22 kHz", "Standard"),
                Triple(UserPreferences.QUALITY_HIGH, "44 kHz", "High")
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rates.forEach { (rate, label, desc) ->
                    val isSelected = userPreferences.sampleRate == rate
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) PrimaryBlue else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.weight(1f).clickable { viewModel.updateSampleRate(rate) }
                    ) {
                        Column(modifier = Modifier.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(label, fontWeight = FontWeight.Bold, color = if (isSelected) DarkBackground else TextPrimary, fontSize = 11.sp)
                            Text(desc, fontSize = 9.sp, color = if (isSelected) DarkBackground.copy(alpha = 0.8f) else TextMuted)
                        }
                    }
                }
            }

            val durationHuman = when {
                userPreferences.bufferLengthSeconds < 60 -> "${userPreferences.bufferLengthSeconds}s"
                userPreferences.bufferLengthSeconds < 3600 -> "${userPreferences.bufferLengthSeconds / 60}m ${if (userPreferences.bufferLengthSeconds % 60 != 0) "${userPreferences.bufferLengthSeconds % 60}s" else ""}".trim()
                else -> "${userPreferences.bufferLengthSeconds / 3600}h ${if ((userPreferences.bufferLengthSeconds % 3600) / 60 != 0) "${(userPreferences.bufferLengthSeconds % 3600) / 60}m" else ""}".trim()
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Audio Split Duration (Buffer Length):", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Text("Splits continuous audio into chunks from seconds up to hours", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
                Text(durationHuman, fontWeight = FontWeight.Bold, color = AccentPurple, fontSize = 14.sp)
            }

            val chunkPresets = listOf(15 to "15s", 30 to "30s", 60 to "1m", 300 to "5m", 900 to "15m", 1800 to "30m", 3600 to "1h", 7200 to "2h")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                chunkPresets.forEach { (seconds, label) ->
                    val isSelected = userPreferences.bufferLengthSeconds == seconds
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) AccentPurple else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.weight(1f).clickable { viewModel.updateBufferLength(seconds) }
                    ) {
                        Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (isSelected) Color.White else TextPrimary, modifier = Modifier.padding(vertical = 6.dp), textAlign = TextAlign.Center)
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Continuous Audio Overlap Window:", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Text("Audio overlap (3s to 60s) carried to next chunk to prevent cut-offs", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
                Text("${userPreferences.overlapSeconds}s", fontWeight = FontWeight.Bold, color = PrimaryBlue, fontSize = 14.sp)
            }

            Slider(
                value = userPreferences.overlapSeconds.toFloat().coerceIn(3f, 60f),
                onValueChange = { viewModel.updateOverlap(it.toInt()) },
                valueRange = 3f..60f,
                steps = 18,
                colors = SliderDefaults.colors(thumbColor = PrimaryBlue, activeTrackColor = PrimaryBlue)
            )

            SettingsChipRow(
                options = listOf(3, 5, 10, 15, 30, 60).map { Triple(it, "${it}s", PrimaryBlue) },
                selected = userPreferences.overlapSeconds,
                onSelect = { viewModel.updateOverlap(it) }
            )

            SettingsSwitchRow(
                title = "Skip Silence (VAD)",
                subtitle = "Only saves audio when speech is detected",
                checked = userPreferences.skipSilence,
                onCheckedChange = { viewModel.updateSkipSilence(it) }
            )

            SettingsSwitchRow(
                title = "Live Real-Time Transcribe",
                subtitle = "Live speech recognition on screen while recording",
                checked = userPreferences.liveTranscribe,
                onCheckedChange = { viewModel.updateLiveTranscribe(it) }
            )

            SettingsSwitchRow(
                title = if (isHindi) "बूट पर स्वतः प्रारंभ (Auto-Start on Boot)" else "Auto-Start on Boot",
                subtitle = if (isHindi) "डिवाइस चालू होने पर बैकग्राउंड ऑडियो सेवा शुरू करें" else "Resume always-listening background capture after device reboot",
                checked = userPreferences.autoStartOnBoot,
                onCheckedChange = { viewModel.updateAutoStartOnBoot(it) },
                accentColor = Color(0xFF10B981),
                icon = Icons.Default.Bolt
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                border = BorderStroke(1.dp, if (!isIgnoringBattery) ActiveRed.copy(alpha = 0.5f) else CardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.BatterySaver, contentDescription = null, tint = if (isIgnoringBattery) Color(0xFF10B981) else ActiveRed, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Background Battery Exemption", fontWeight = FontWeight.SemiBold, color = TextPrimary, fontSize = 13.sp)
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isIgnoringBattery) "Battery optimization ignored (uninterrupted background capture)" else "App may be suspended while recording in background",
                            fontSize = 11.sp,
                            color = if (isIgnoringBattery) Color(0xFF10B981) else ActiveRed
                        )
                    }
                    if (!isIgnoringBattery) {
                        Button(
                            onClick = { viewModel.requestBatteryOptimizationExemption(context) },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ActiveRed),
                            modifier = Modifier.height(28.dp)
                        ) { Text("Exempt", fontSize = 11.sp, color = Color.White) }
                    }
                }
            }
        }
    }
}
