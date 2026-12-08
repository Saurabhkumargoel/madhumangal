package com.madhumangal.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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

internal val WizardBorder = Color(0xFF222F3E)
internal val WizardAccent = Color(0xFF38BDF8)
internal val WizardEmerald = Color(0xFF10B981)
internal val WizardTextPrimary = Color(0xFFF1F5F9)
internal val WizardTextSecondary = Color(0xFF94A3B8)

@Composable
internal fun WizardSetupHeader(isHindi: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = WizardAccent.copy(alpha = 0.15f),
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = WizardAccent, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(
                text = if (isHindi) "मधुमंगल सेटअप" else "Madhumangal Setup",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = WizardTextPrimary
            )
            Text(
                text = if (isHindi) "भाषा, बॉट की आवाज़ और स्पीच इंजन" else "App Language, Bot Voice & Speech Engine",
                fontSize = 11.sp,
                color = WizardTextSecondary
            )
        }
    }
}

@Composable
internal fun WizardCleanSetupContent(
    state: FirstLaunchWizardState,
    isMicGranted: Boolean,
    onSelectAppLanguage: (String) -> Unit,
    onSelectBotLanguage: (String) -> Unit,
    onUpdateName: (String) -> Unit,
    onRequestMic: () -> Unit,
    onFinish: () -> Unit
) {
    val isHindi = state.appLanguage == "hi"
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LanguageSelectorBox(
            title = if (isHindi) "ऐप भाषा (App Language)" else "App Language",
            icon = Icons.Default.Language,
            options = listOf("en" to "English", "hi" to "हिन्दी"),
            selected = state.appLanguage,
            onSelect = onSelectAppLanguage
        )

        LanguageSelectorBox(
            title = if (isHindi) "बॉट भाषा (Bot Language)" else "Bot Language",
            icon = Icons.Default.RecordVoiceOver,
            options = listOf("hi" to "हिन्दी (Hindi)", "en" to "English", "auto" to "Auto"),
            selected = state.botLanguage,
            onSelect = onSelectBotLanguage
        )

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFF111824),
            border = BorderStroke(1.dp, WizardEmerald.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isHindi) "स्पीच इंजन (STT)" else "Speech Engine (STT)",
                        fontSize = 11.sp,
                        color = WizardTextSecondary
                    )
                    Text(
                        text = "Google Speech Recognizer",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = WizardTextPrimary
                    )
                    Text(
                        text = if (isHindi) "बिल्ट-इन Android सिस्टम STT • तुरंत तैयार" else "Standard Android SpeechRecognizer · Ready",
                        fontSize = 10.sp,
                        color = WizardEmerald
                    )
                }
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = WizardEmerald, modifier = Modifier.size(18.dp))
            }
        }

        OutlinedTextField(
            value = state.assistantName,
            onValueChange = onUpdateName,
            label = { Text(if (isHindi) "असिस्टेंट नाम (वेक वर्ड)" else "Assistant Wake Name", fontSize = 11.sp) },
            placeholder = { Text(FirstLaunchWizardReducer.DEFAULT_ASSISTANT_NAME) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = WizardTextPrimary,
                unfocusedTextColor = WizardTextPrimary,
                focusedBorderColor = WizardAccent,
                unfocusedBorderColor = WizardBorder
            ),
            modifier = Modifier.fillMaxWidth()
        )

        if (!isMicGranted) {
            OutlinedButton(
                onClick = onRequestMic,
                border = BorderStroke(1.dp, WizardAccent),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 44.dp)
            ) {
                Icon(Icons.Default.Mic, contentDescription = null, tint = WizardAccent, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isHindi) "माइक्रोफ़ोन अनुमति दें (वैकल्पिक)" else "Grant Microphone Permission (Optional)",
                    fontSize = 11.sp,
                    color = WizardAccent,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Button(
            onClick = onFinish,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = WizardAccent),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 46.dp)
        ) {
            Text(
                text = if (isHindi) "सेटअप पूरा करें" else "Start Madhumangal",
                fontWeight = FontWeight.Bold,
                color = Color(0xFF07090E),
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun LanguageSelectorBox(
    title: String,
    icon: ImageVector,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF111824),
        border = BorderStroke(1.dp, WizardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = WizardAccent, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = WizardTextPrimary)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                options.forEach { (code, label) ->
                    val isSelected = selected == code
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) WizardAccent.copy(alpha = 0.2f) else Color(0xFF0B1018),
                        border = BorderStroke(1.dp, if (isSelected) WizardAccent else WizardBorder),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp).clickable { onSelect(code) }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) WizardAccent else WizardTextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
