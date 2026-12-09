package com.madhumangal.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.ui.permissions.AppPermissionId
import com.madhumangal.ui.permissions.PermissionItemState

internal val WizardBorder = Color(0xFF222F3E)
internal val WizardAccent = Color(0xFF38BDF8)
internal val WizardEmerald = Color(0xFF10B981)
internal val WizardAmber = Color(0xFFF59E0B)
internal val WizardTextPrimary = Color(0xFFF1F5F9)
internal val WizardTextSecondary = Color(0xFF94A3B8)

@Composable
internal fun WizardSetupHeader(
    isHindi: Boolean,
    step: FirstLaunchStep
) {
    val stepLabel = when (step) {
        FirstLaunchStep.PERMISSIONS ->
            if (isHindi) "चरण 1 / 2: अनुमतियाँ (Permissions)" else "Step 1 of 2: Permissions"
        FirstLaunchStep.SETTINGS ->
            if (isHindi) "चरण 2 / 2: सेटिंग्स (Settings)" else "Step 2 of 2: Settings"
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = WizardAccent.copy(alpha = 0.15f),
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = WizardAccent, modifier = Modifier.size(22.dp))
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = if (isHindi) "मधुमंगल सेटअप" else "Madhumangal Setup",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = WizardTextPrimary
                )
                Text(
                    text = stepLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = WizardAccent
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FirstLaunchStep.entries.forEach { entry ->
                val active = entry.index <= step.index
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (active) WizardAccent else WizardBorder)
                )
            }
        }
    }
}

@Composable
internal fun WizardCompulsoryMissingHint(
    missing: List<PermissionItemState>,
    isHindi: Boolean,
    onGrantNow: (AppPermissionId) -> Unit
) {
    if (missing.isEmpty()) return
    val names = missing.joinToString(", ") { it.title(isHindi) }
    val primaryMissing = missing.first()
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = WizardAmber.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, WizardAmber.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = WizardAmber,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isHindi) "आगे बढ़ने के लिए अनिवार्य अनुमति आवश्यक है:"
                    else "Compulsory permission required to continue or skip:",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = WizardAmber
                )
                Text(
                    text = names,
                    fontSize = 11.sp,
                    color = WizardTextPrimary
                )
            }
            OutlinedButton(
                onClick = { onGrantNow(primaryMissing.id) },
                border = BorderStroke(1.dp, WizardAmber),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = WizardAmber),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.defaultMinSize(minHeight = 34.dp)
            ) {
                Text(
                    text = if (isHindi) "दें" else "Grant",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
internal fun WizardLanguageAndSpeechSection(
    state: FirstLaunchWizardState,
    onSelectAppLanguage: (String) -> Unit,
    onSelectBotLanguage: (String) -> Unit,
    onUpdateName: (String) -> Unit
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
