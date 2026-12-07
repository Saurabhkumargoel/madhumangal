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
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.components.ErrorSeverityClassifier
import com.madhumangal.ui.viewmodel.ModelDownloadProgress
import com.madhumangal.ui.viewmodel.ModelDownloadStatus

internal val WizardBorder = Color(0xFF222F3E)
internal val WizardAccent = Color(0xFF38BDF8)
internal val WizardEmerald = Color(0xFF10B981)
internal val WizardTextPrimary = Color(0xFFF1F5F9)
internal val WizardTextSecondary = Color(0xFF94A3B8)

@Composable
internal fun WizardStepHeader(step: FirstLaunchStep, isHindi: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    text = if (isHindi) "मधुमंगल सेटअप (${step.index + 1}/4)" else "Madhumangal Setup (${step.index + 1}/4)",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = WizardTextPrimary
                )
                val subtitle = when (step) {
                    FirstLaunchStep.LANGUAGE_AND_NAME -> if (isHindi) "भाषा और असिस्टेंट नाम चुनें" else "Language & Wake Name"
                    FirstLaunchStep.OFFLINE_MODEL -> if (isHindi) "ऑफ़लाइन वॉइस मॉडल (वैकल्पिक)" else "Open-Source Offline Voice Model"
                    FirstLaunchStep.READY_AND_MODE -> if (isHindi) "स्मार्ट मोड और अनुमतियाँ" else "Ready & Mode Pick"
                    FirstLaunchStep.COMMUNITY_BHIKSHA -> if (isHindi) "सामुदायिक डेटा भिक्षा (वैकल्पिक)" else "Community Bhiksha (Optional)"
                }
                Text(subtitle, fontSize = 11.sp, color = WizardTextSecondary)
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FirstLaunchStep.entries.forEach { entry ->
                val active = entry.index <= step.index
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .background(if (active) WizardAccent else WizardBorder, RoundedCornerShape(2.dp))
                )
            }
        }
    }
}

@Composable
internal fun WizardStepLanguageAndName(
    state: FirstLaunchWizardState,
    onSelectLanguage: (String) -> Unit,
    onUpdateName: (String) -> Unit,
    onNext: () -> Unit
) {
    val isHindi = state.appLanguage == "hi"
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = if (isHindi) "भाषा चुनें (Language)" else "Pick Language",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = WizardTextPrimary
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("hi" to "हिन्दी", "en" to "English", "hinglish" to "Hinglish").forEach { (code, label) ->
                val selected = state.appLanguage == code
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) WizardAccent.copy(alpha = 0.2f) else Color(0xFF111824),
                    border = BorderStroke(1.dp, if (selected) WizardAccent else WizardBorder),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp).clickable { onSelectLanguage(code) }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) WizardAccent else WizardTextSecondary
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = state.assistantName,
            onValueChange = onUpdateName,
            label = { Text(if (isHindi) "असिस्टेंट का नाम (वेक वर्ड)" else "Assistant Wake Name", fontSize = 11.sp) },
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

        Button(
            onClick = onNext,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = WizardAccent),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 44.dp)
        ) {
            Text(
                text = if (isHindi) "आगे बढ़ें →" else "Next →",
                fontWeight = FontWeight.Bold,
                color = Color(0xFF07090E)
            )
        }
    }
}

@Composable
internal fun WizardStepOfflineModel(
    state: FirstLaunchWizardState,
    targetModelId: String,
    isInstalled: Boolean,
    downloadProgress: ModelDownloadProgress?,
    onStartDownload: () -> Unit,
    onSkip: () -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit
) {
    val isHindi = state.appLanguage == "hi"
    val modelLabel = if (targetModelId == UserPreferences.STT_MODEL_VOSK_EN_IN) {
        "Vosk English (en-in)"
    } else {
        "Vosk Hindi / Hinglish (hi)"
    }
    val status = downloadProgress?.status ?: ModelDownloadStatus.IDLE

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFF111824),
            border = BorderStroke(1.dp, WizardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CloudDownload, contentDescription = null, tint = WizardAccent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(modelLabel, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = WizardTextPrimary)
                }
                Text(
                    text = if (isHindi) {
                        "कोर APK को हल्का (~13 MB) रखने के लिए ओपन-सोर्स Vosk वेट्स पहली बार ऐप के प्राइवेट स्टोरेज में डाउनलोड होते हैं।"
                    } else {
                        "The core APK stays lightweight (~13 MB) by downloading open-source Vosk weights on first launch into app-private storage."
                    },
                    fontSize = 11.sp,
                    color = WizardTextSecondary
                )
            }
        }

        when {
            isInstalled -> {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = WizardEmerald.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, WizardEmerald),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = WizardEmerald, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Offline Voice Model Ready", color = WizardEmerald, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
            status == ModelDownloadStatus.DOWNLOADING || status == ModelDownloadStatus.EXTRACTING -> {
                val pct = ((downloadProgress?.progress ?: 0f) * 100).toInt()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (status == ModelDownloadStatus.EXTRACTING) "Extracting offline model..." else "Downloading... $pct%",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WizardAccent
                    )
                    LinearProgressIndicator(
                        progress = { downloadProgress?.progress ?: 0f },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = WizardAccent
                    )
                }
            }
            status == ModelDownloadStatus.ERROR -> {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ErrorSeverityClassifier.ErrorSurfaceTint,
                    border = BorderStroke(1.dp, ErrorSeverityClassifier.ErrorRed),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = downloadProgress?.errorMessage ?: "Offline or download failed. Check network and retry.",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ErrorSeverityClassifier.ErrorRed
                        )
                        Button(
                            onClick = onStartDownload,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ErrorSeverityClassifier.ErrorRed),
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 44.dp)
                        ) {
                            Text("Retry Download", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }
            else -> {
                Button(
                    onClick = onStartDownload,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = WizardAccent),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 44.dp)
                ) {
                    Text("Download Offline Model (~40 MB)", fontWeight = FontWeight.Bold, color = Color(0xFF07090E), fontSize = 12.sp)
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onBack, modifier = Modifier.defaultMinSize(minHeight = 44.dp)) {
                Text("← Back", color = WizardTextSecondary, fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = onSkip,
                border = BorderStroke(1.dp, WizardBorder),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp)
            ) {
                Text("Skip (Use System STT)", color = WizardTextPrimary, fontSize = 11.sp, maxLines = 1)
            }
            if (isInstalled || status == ModelDownloadStatus.DOWNLOADING || status == ModelDownloadStatus.EXTRACTING) {
                Button(
                    onClick = onNext,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = WizardEmerald),
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                ) {
                    Text("Next →", color = Color(0xFF07090E), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
internal fun WizardStepReadyAndMode(
    state: FirstLaunchWizardState,
    isMicGranted: Boolean,
    isOfflineModelReady: Boolean,
    onSelectMode: (String) -> Unit,
    onRequestMic: () -> Unit,
    onBack: () -> Unit,
    onFinish: () -> Unit
) {
    val cleanName = state.assistantName.trim().ifBlank { FirstLaunchWizardReducer.DEFAULT_ASSISTANT_NAME }
    val modeItems = listOf(
        Triple("REPLY", "Reply (Default)", "Silent background listening; replies on wake name \"$cleanName\"."),
        Triple("RECORD", "Record", "Passive audio & transcript capture with batched task extraction."),
        Triple("INTERRUPT", "Interrupt", "Proactive spoken alerts on schedule conflicts or urgent triggers.")
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Smart Mode keeps a clean 2-tab UI (Home + Settings). Advanced & Dev modes are 1 tap away in Settings.",
            fontSize = 11.sp,
            color = WizardTextSecondary
        )
        modeItems.forEach { (modeId, title, desc) ->
            val selected = state.operatingMode == modeId
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (selected) WizardEmerald.copy(alpha = 0.16f) else Color(0xFF111824),
                border = BorderStroke(1.dp, if (selected) WizardEmerald else WizardBorder),
                modifier = Modifier.fillMaxWidth().clickable { onSelectMode(modeId) }
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (selected) WizardEmerald else WizardTextPrimary)
                    Text(desc, fontSize = 10.sp, color = WizardTextSecondary)
                }
            }
        }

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
                    text = "Grant Microphone Permission (Optional)",
                    fontSize = 11.sp,
                    color = WizardAccent,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Text(
            text = if (isOfflineModelReady && !state.skippedOfflineDownload) "STT: Offline Vosk ready" else "STT: System Speech Recognizer",
            fontSize = 10.sp,
            color = WizardTextSecondary
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onBack, modifier = Modifier.defaultMinSize(minHeight = 44.dp)) {
                Text("← Back", color = WizardTextSecondary, fontSize = 12.sp)
            }
            Button(
                onClick = onFinish,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = WizardAccent),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp)
            ) {
                Text("Next →", fontWeight = FontWeight.Bold, color = Color(0xFF07090E), fontSize = 12.sp)
            }
        }
    }
}
