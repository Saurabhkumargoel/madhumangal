package com.madhumangal.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary
import com.madhumangal.ui.viewmodel.MainViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceTrainingStudioDialog(
    userPreferences: UserPreferences,
    viewModel: MainViewModel,
    isHindi: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val liveTranscript by viewModel.liveTranscript.collectAsState()
    val isRecording by viewModel.isServiceRunning.collectAsState()
    var manualAliasInput by remember { mutableStateOf("") }
    var detectedNames by remember(userPreferences.customWakeAliases) {
        mutableStateOf(userPreferences.customWakeAliases.toList())
    }
    val botName = userPreferences.customBotName.trim().ifBlank { "Assistant" }

    LaunchedEffect(liveTranscript) {
        val trimmed = liveTranscript.trim()
        if (trimmed.isNotBlank() && !trimmed.startsWith("(") && !trimmed.startsWith("[")) {
            val words = trimmed.split(Regex("[\\s,]+")).filter { it.length >= 2 }
            (words + trimmed).distinct().forEach { candidate ->
                if (!detectedNames.contains(candidate)) {
                    detectedNames = detectedNames + candidate
                    viewModel.addCustomWakeAlias(candidate)
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Psychology, contentDescription = null, tint = AccentPurple)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isHindi) "🎙️ वॉयस मॉडल ट्रेनिंग स्टूडियो" else "🎙️ Voice Acoustic Training Studio",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isHindi)
                        "अपने प्राकृतिक लहजे में '$botName' बोलें। STT जो भी सुनेगा, वह नीचे ध्वनिक नामों की सूची में जुड़ता जाएगा।"
                    else
                        "Speak '$botName' naturally in your voice. Whatever STT hears expands your acoustic alias list below:",
                    fontSize = 12.sp,
                    color = TextSecondary
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isRecording) ActiveRed.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(1.dp, if (isRecording) ActiveRed else CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Button(
                            onClick = {
                                if (isRecording) viewModel.stopRecordingService(context)
                                else viewModel.startRecordingService(context)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = if (isRecording) ActiveRed else PrimaryBlue),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                                contentDescription = null,
                                tint = if (isRecording) TextPrimary else DarkBackground,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isRecording) {
                                    if (isHindi) "सुन रहा है... (रोकने के लिए टैप करें)" else "Listening... (Tap to Pause)"
                                } else {
                                    if (isHindi) "🎙️ आवाज़ सुनना शुरू करें" else "🎙️ Start Voice Training"
                                },
                                fontWeight = FontWeight.Bold,
                                color = if (isRecording) TextPrimary else DarkBackground,
                                fontSize = 12.sp
                            )
                        }
                        if (isRecording) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (liveTranscript.isNotBlank()) "STT Heard: \"$liveTranscript\"" else "Say '$botName' now...",
                                fontSize = 11.sp,
                                color = if (liveTranscript.isNotBlank()) PrimaryBlue else TextMuted,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                Text(
                    text = if (isHindi) "पहचाने गए ध्वनिक नाम (${detectedNames.size}):" else "Acoustic Names Detected by STT (${detectedNames.size}):",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )

                if (detectedNames.isEmpty()) {
                    Text(
                        text = if (isHindi) "अभी तक कोई ध्वनिक नाम रिकॉर्ड नहीं हुआ।" else "No acoustic variations captured yet. Tap Start Voice Training and say '$botName'.",
                        fontSize = 11.sp,
                        color = TextMuted
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        detectedNames.forEach { name ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = AccentPurple.copy(alpha = 0.15f),
                                border = BorderStroke(1.dp, AccentPurple.copy(alpha = 0.4f))
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(name, fontSize = 11.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "Remove",
                                        tint = ActiveRed,
                                        modifier = Modifier.size(12.dp).clickable {
                                            detectedNames = detectedNames - name
                                            viewModel.removeCustomWakeAlias(name)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = manualAliasInput,
                        onValueChange = { manualAliasInput = it },
                        placeholder = { Text(if (isHindi) "मैन्युअल ध्वनिक नाम..." else "Manual phonetic alias...", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp)
                    )
                    Button(
                        onClick = {
                            val candidate = manualAliasInput.trim()
                            if (candidate.isNotBlank() && !detectedNames.contains(candidate)) {
                                detectedNames = detectedNames + candidate
                                viewModel.addCustomWakeAlias(candidate)
                                manualAliasInput = ""
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                    ) { Text(if (isHindi) "जोड़ें" else "Add", color = DarkBackground, fontWeight = FontWeight.Bold, fontSize = 11.sp) }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                shape = RoundedCornerShape(8.dp)
            ) { Text(if (isHindi) "सहेजें और बंद करें" else "Save & Done", color = DarkBackground, fontWeight = FontWeight.Bold) }
        },
        containerColor = SurfaceDark
    )
}
