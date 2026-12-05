package com.madhumangal.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary
import com.madhumangal.ui.viewmodel.MainViewModel
import com.madhumangal.util.AppConstants
import com.madhumangal.util.AppStrings
import com.madhumangal.util.SettingsExportHelper

@Composable
fun SettingsExportDialog(
    viewModel: MainViewModel,
    userPreferences: UserPreferences,
    onLaunchSafSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var expAudio by remember { mutableStateOf(true) }
    var expStt by remember { mutableStateOf(true) }
    var expAi by remember { mutableStateOf(true) }
    var expAppearance by remember { mutableStateOf(true) }
    var expStorage by remember { mutableStateOf(true) }
    val botName = userPreferences.customBotName.trim().ifBlank { "Madhumangal" }

    val prettyText = remember(expAudio, expStt, expAi, expAppearance, expStorage, userPreferences) {
        buildString {
            appendLine("📦 $botName Configuration Manifest (Secrets Redacted)")
            appendLine("    App Version: ${AppConstants.APP_VERSION}")
            if (expAudio) appendLine("├── 🎙️ Audio: ${userPreferences.sampleRate / 1000} kHz • ${userPreferences.bufferLengthSeconds}s • Overlap ${userPreferences.overlapSeconds}s")
            if (expStt) appendLine("├── 🗣️ STT: ${userPreferences.selectedSttModel} (${userPreferences.selectedLanguage})")
            if (expAi) appendLine("├── 🤖 AI & LAN: ${userPreferences.selectedAiModel} • Route: ${userPreferences.llmRouteOrder}")
            if (expAppearance) appendLine("├── 🎨 Theme: ${userPreferences.activeTheme} • Scale ${userPreferences.fontScale}x")
            if (expStorage) appendLine("└── 📁 Base: ${userPreferences.baseFolderPath.ifBlank { "Downloads (Default)" }}")
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("📤 Export Settings (Redacted)", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Secrets (Gemini key, HF token, LAN bearer token) are automatically redacted.", fontSize = 11.sp, color = TextMuted)
                SectionSelectionBox(
                    items = listOf(
                        Triple("🎙️ Audio Recording Settings", expAudio) { expAudio = it },
                        Triple("🗣️ Speech Recognition (STT)", expStt) { expStt = it },
                        Triple("🤖 AI Intelligence & Prompts", expAi) { expAi = it },
                        Triple("🎨 Appearance & Typography", expAppearance) { expAppearance = it },
                        Triple("📁 Storage Paths & Categories", expStorage) { expStorage = it }
                    )
                )
                Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFF0F172A), border = BorderStroke(1.dp, Color(0xFF334155)), modifier = Modifier.fillMaxWidth().height(160.dp)) {
                    Text(prettyText, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = Color(0xFF38BDF8), modifier = Modifier.padding(10.dp).verticalScroll(rememberScrollState()))
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = { onLaunchSafSave(viewModel.exportSelectedSettingsToJson(expAudio, expStt, expAi, expAppearance, expStorage)) },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) { Text("💾 SAF Save", fontWeight = FontWeight.Bold, color = DarkBackground, fontSize = 11.sp) }
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(viewModel.exportSelectedSettingsToJson(expAudio, expStt, expAi, expAppearance, expStorage)))
                        Toast.makeText(context, "Redacted JSON copied!", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                ) { Text("📋 Copy", fontSize = 11.sp, color = TextPrimary) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = TextMuted) } },
        containerColor = SurfaceDark
    )
}

@Composable
fun SettingsImportDialog(
    viewModel: MainViewModel,
    importJsonInput: String,
    onImportJsonChange: (String) -> Unit,
    onPickJsonFile: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var impAudio by remember { mutableStateOf(true) }
    var impStt by remember { mutableStateOf(true) }
    var impAi by remember { mutableStateOf(true) }
    var impAppearance by remember { mutableStateOf(true) }
    var impStorage by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("📥 Import Settings (JSON)", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionSelectionBox(
                    items = listOf(
                        Triple("🎙️ Audio Settings", impAudio) { impAudio = it },
                        Triple("🗣️ Speech Recognition (STT)", impStt) { impStt = it },
                        Triple("🤖 AI Intelligence & Prompts", impAi) { impAi = it },
                        Triple("🎨 Appearance & Typography", impAppearance) { impAppearance = it },
                        Triple("📁 Storage Paths & Categories", impStorage) { impStorage = it }
                    )
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Paste or load settings JSON:", fontSize = 11.sp, color = TextMuted)
                    OutlinedButton(onClick = onPickJsonFile, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp), modifier = Modifier.height(28.dp)) {
                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(12.dp), tint = PrimaryBlue)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Load File", fontSize = 10.sp, color = PrimaryBlue)
                    }
                }
                OutlinedTextField(
                    value = importJsonInput,
                    onValueChange = onImportJsonChange,
                    modifier = Modifier.fillMaxWidth().height(160.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFF1E293B),
                        unfocusedContainerColor = Color(0xFF1E293B),
                        focusedBorderColor = Color(0xFFF59E0B),
                        unfocusedBorderColor = Color(0xFF334155),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val imported = SettingsExportHelper.importFromJson(importJsonInput)
                    if (imported != null && impAudio && impStt && impAi && impAppearance && impStorage) {
                        viewModel.applyImportedPreferences(imported)
                        Toast.makeText(context, "✅ Settings imported successfully!", Toast.LENGTH_LONG).show()
                        onDismiss()
                    } else {
                        viewModel.importSelectedSettingsFromJson(importJsonInput, impAudio, impStt, impAi, impAppearance, impStorage) { ok, msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            if (ok) onDismiss()
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B))
            ) { Text("Apply Settings", fontWeight = FontWeight.Bold, color = DarkBackground) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = TextMuted) } },
        containerColor = SurfaceDark
    )
}

@Composable
fun SettingsFactoryResetDialog(viewModel: MainViewModel, isHindi: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isHindi) "⚠️ सभी सेटिंग्स रीसेट करें?" else "⚠️ Reset All Settings?", fontWeight = FontWeight.Bold, color = TextPrimary) },
        text = {
            Text(
                text = if (isHindi) "सभी सेटिंग्स फ़ैक्टरी डिफ़ॉल्ट पर लौट जाएँगी।" else "Restore all settings to factory defaults? Custom paths, thresholds, and vault credentials will be cleared.",
                color = TextSecondary,
                fontSize = 12.sp
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    viewModel.resetAllPreferences {
                        Toast.makeText(context, if (isHindi) "सेटिंग्स रीसेट की गईं" else "All settings reset to defaults", Toast.LENGTH_SHORT).show()
                    }
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ActiveRed)
            ) { Text(if (isHindi) "रीसेट करें" else "Reset", color = Color.White) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(AppStrings.get("cancel", isHindi), color = TextMuted) } },
        containerColor = SurfaceDark
    )
}

@Composable
private fun SectionSelectionBox(items: List<Triple<String, Boolean, (Boolean) -> Unit>>) {
    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), border = BorderStroke(1.dp, CardBorder), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(8.dp)) {
            items.forEach { (label, checked, onChecked) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = checked, onCheckedChange = onChecked, colors = CheckboxDefaults.colors(checkedColor = PrimaryBlue), modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(label, fontSize = 11.sp, color = TextPrimary)
                }
            }
        }
    }
}
