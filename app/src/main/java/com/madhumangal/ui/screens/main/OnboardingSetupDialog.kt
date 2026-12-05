package com.madhumangal.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.madhumangal.data.SettingsMode
import com.madhumangal.data.UserPreferences

@Composable
fun OnboardingSetupDialog(
    isHindi: Boolean,
    onComplete: (lang: String, mode: SettingsMode, selectedSttModel: String) -> Unit
) {
    var selectedLang by remember { mutableStateOf(if (isHindi) "hi" else "en") }
    var selectedMode by remember { mutableStateOf(SettingsMode.SMART) }
    var selectedSttModel by remember { mutableStateOf(UserPreferences.STT_MODEL_GOOGLE_SPEECH) }

    Dialog(onDismissRequest = { /* Modal: complete setup to proceed */ }) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0F141C),
            border = BorderStroke(1.dp, Color(0xFF222F3E)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
        ) {
            Column(
                modifier = Modifier
                    .background(Brush.verticalGradient(listOf(Color(0xFF141B26), Color(0xFF090D13))))
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OnboardingHeader(isHindiLang = selectedLang == "hi")

                LanguageSelectorSection(
                    selectedLang = selectedLang,
                    onSelectLang = { selectedLang = it }
                )

                AssistantModeSection(
                    selectedLang = selectedLang,
                    selectedMode = selectedMode,
                    onSelectMode = { selectedMode = it }
                )

                SttModelSelectorSection(
                    selectedLang = selectedLang,
                    selectedSttModel = selectedSttModel,
                    onSelectSttModel = { selectedSttModel = it }
                )

                Button(
                    onClick = { onComplete(selectedLang, selectedMode, selectedSttModel) },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Text(
                        text = if (selectedLang == "hi") "🚀 सेटअप पूरा करें (Get Started)" else "🚀 Get Started",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A)
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingHeader(isHindiLang: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFF38BDF8).copy(alpha = 0.15f),
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = Color(0xFF38BDF8),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(
                text = if (isHindiLang) "मधुमंगल सेटअप" else "Madhumangal Setup",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFF1F5F9)
            )
            Text(
                text = if (isHindiLang) "अपनी पसंद के अनुसार ऐप कॉन्फ़िगर करें" else "Customize your experience in 10 seconds",
                fontSize = 11.sp,
                color = Color(0xFF94A3B8)
            )
        }
    }
}

@Composable
private fun LanguageSelectorSection(
    selectedLang: String,
    onSelectLang: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = if (selectedLang == "hi") "1. भाषा चुनें / Choose Language" else "1. App Language",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFFCBD5E1)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("hi" to "हिन्दी", "en" to "English", "hinglish" to "Hinglish").forEach { (code, label) ->
                val isSel = selectedLang == code
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSel) Color(0xFF38BDF8).copy(alpha = 0.2f) else Color(0xFF1E293B).copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, if (isSel) Color(0xFF38BDF8) else Color(0xFF334155)),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelectLang(code) }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp)) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSel) Color(0xFF38BDF8) else Color(0xFF94A3B8)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AssistantModeSection(
    selectedLang: String,
    selectedMode: SettingsMode,
    onSelectMode: (SettingsMode) -> Unit
) {
    val isHindiLang = selectedLang == "hi"
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = if (isHindiLang) "2. मोड चुनें / Choose Mode" else "2. Assistant Mode",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFFCBD5E1)
        )
        listOf(
            Triple(SettingsMode.SMART, "Smart", if (isHindiLang) "सरल, साफ और तेज़ इंटरफ़ेस" else "Clean, minimalist, distraction-free"),
            Triple(SettingsMode.ADVANCED, "Advanced", if (isHindiLang) "ज़रूरी अतिरिक्त नियंत्रण और सेटिंग्स" else "Curated essential extra controls"),
            Triple(SettingsMode.DEVELOPER, "Developer", if (isHindiLang) "पूर्ण नियंत्रण और सेटिंग्स विज़िबिलिटी" else "Complete knobs, models & visibility controls")
        ).forEach { (mode, title, desc) ->
            OnboardingRadioOptionCard(
                title = title,
                subtitle = desc,
                selected = selectedMode == mode,
                accentColor = Color(0xFF10B981),
                onClick = { onSelectMode(mode) }
            )
        }
    }
}

@Composable
private fun SttModelSelectorSection(
    selectedLang: String,
    selectedSttModel: String,
    onSelectSttModel: (String) -> Unit
) {
    val isHindiLang = selectedLang == "hi"
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = if (isHindiLang) "3. वॉइस मॉडल चुनें / Select Speech Model" else "3. Speech Recognition Model",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFFCBD5E1)
        )
        listOf(
            Triple(
                UserPreferences.STT_MODEL_GOOGLE_SPEECH,
                "Google Speech Recognizer",
                if (isHindiLang) "हाइब्रिड (क्लाउड + ऑन-डिवाइस) • निर्भरता: Google ऐप / Voice Typing" else "Hybrid (Cloud + Offline) • Dependency: Google App installed"
            ),
            Triple(
                UserPreferences.STT_MODEL_VOSK_HINDI,
                "Vosk Hindi Offline (~45 MB)",
                if (isHindiLang) "100% ऑफ़लाइन हिन्दी/हिंग्लिश • निर्भरता: 45MB डाउनलोड (सेटअप पर अपने आप शुरू होगा)" else "100% Offline Hindi • Dependency: 45MB auto-download on setup"
            ),
            Triple(
                UserPreferences.STT_MODEL_VOSK_EN_IN,
                "Vosk English Offline (~40 MB)",
                if (isHindiLang) "100% ऑफ़लाइन अंग्रेज़ी • निर्भरता: 40MB डाउनलोड" else "100% Offline English • Dependency: 40MB auto-download"
            ),
            Triple(
                UserPreferences.STT_MODEL_CLOUD_GEMINI,
                "Gemini Cloud AI",
                if (isHindiLang) "उच्च सटीकता सर्वर एआई • निर्भरता: इंटरनेट + जेमिनी एपीआई की" else "Server-side multimodal • Dependency: Internet & API Key"
            )
        ).forEach { (modelKey, title, dep) ->
            OnboardingRadioOptionCard(
                title = title,
                subtitle = dep,
                selected = selectedSttModel == modelKey,
                accentColor = Color(0xFF38BDF8),
                onClick = { onSelectSttModel(modelKey) }
            )
        }
    }
}

@Composable
private fun OnboardingRadioOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) accentColor.copy(alpha = 0.15f) else Color(0xFF1E293B).copy(alpha = 0.4f),
        border = BorderStroke(1.dp, if (selected) accentColor else Color(0xFF334155)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) accentColor else Color(0xFFE2E8F0)
                )
                Text(
                    text = subtitle,
                    fontSize = 10.sp,
                    color = Color(0xFF94A3B8)
                )
            }
            RadioButton(
                selected = selected,
                onClick = onClick,
                colors = RadioButtonDefaults.colors(
                    selectedColor = accentColor,
                    unselectedColor = Color(0xFF64748B)
                )
            )
        }
    }
}
