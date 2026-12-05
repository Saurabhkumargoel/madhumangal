package com.madhumangal.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.ModelValidationResult
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary

@Composable
internal fun RecorderValidationDialog(
    err: ModelValidationResult,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onAutoFixAndRecord: (String) -> Unit,
    onDownloadMissing: (String) -> Unit,
    onPickAudioFile: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = ActiveRed) },
        title = {
            Text(
                text = when (err) {
                    is ModelValidationResult.IncompatibleMode -> if (isHindi) "मोड और मॉडल असंगत" else "Mode & Model Mismatch"
                    is ModelValidationResult.MissingDownload -> if (isHindi) "मॉडल डाउनलोड नहीं है" else "Model Not Downloaded"
                    is ModelValidationResult.MissingApiKey -> if (isHindi) "एपीआई कुंजी आवश्यक" else "API Key Required"
                    is ModelValidationResult.ServiceUnavailable -> if (isHindi) "सेवा अनुपलब्ध" else "Service Unavailable"
                    else -> if (isHindi) "अमान्य चयन" else "Invalid Selection"
                },
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
        },
        text = {
            Column {
                Text(
                    text = when (err) {
                        is ModelValidationResult.IncompatibleMode -> err.message
                        is ModelValidationResult.MissingDownload -> err.message
                        is ModelValidationResult.MissingApiKey -> err.message
                        is ModelValidationResult.ServiceUnavailable -> err.message
                        else -> if (isHindi) "चयनित मॉडल रिकॉर्डिंग के लिए अमान्य है।" else "Selected model is not valid for recording."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (isHindi) "💡 संकेत: आप सीधे 'ऑडियो फ़ाइल चुनें' से ऑडियो ट्रांसक्राइब कर सकते हैं।"
                    else "💡 Tip: You can also pick and transcribe pre-recorded audio files directly.",
                    style = MaterialTheme.typography.labelSmall,
                    color = PrimaryBlue
                )
            }
        },
        confirmButton = {
            when (err) {
                is ModelValidationResult.IncompatibleMode -> Button(onClick = { onAutoFixAndRecord(err.suggestedModelId) }, colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)) {
                    Text(if (isHindi) "स्वतः ठीक करें और रिकॉर्ड करें" else "Auto-Fix & Record", color = DarkBackground, fontWeight = FontWeight.Bold)
                }
                is ModelValidationResult.MissingDownload -> Button(onClick = { onDownloadMissing(err.modelId) }, colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)) {
                    Text(if (isHindi) "मॉडल डाउनलोड करें" else "Download Model", color = DarkBackground, fontWeight = FontWeight.Bold)
                }
                else -> Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)) {
                    Text(if (isHindi) "ठीक है" else "OK", color = DarkBackground, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onPickAudioFile) {
                Text(if (isHindi) "ऑडियो फ़ाइल चुनें" else "Pick Audio File", color = TextPrimary)
            }
        },
        containerColor = SurfaceDark
    )
}

@Composable
internal fun RecorderMissingModelDialog(
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onDownloadAndRecord: () -> Unit,
    onRecordAudioOnly: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.CloudDownload, contentDescription = null, tint = AccentPurple) },
        title = { Text(if (isHindi) "⚡ ऑफ़लाइन वाक् मॉडल आवश्यक" else "⚡ Offline Speech Model Required", fontWeight = FontWeight.Bold, color = TextPrimary) },
        text = {
            Text(
                text = if (isHindi) "लाइव बोलने पर शब्द देखने के लिए Vosk Hindi (45 MB) मॉडल आवश्यक है।\n\nक्या आप इसे अभी डाउनलोड करना चाहते हैं?"
                else "To see live text while speaking offline, the lightweight Vosk Hindi model (45 MB) is required.\n\nDownload it now or record raw audio only?",
                color = TextSecondary,
                fontSize = 14.sp
            )
        },
        confirmButton = {
            Button(onClick = onDownloadAndRecord, colors = ButtonDefaults.buttonColors(containerColor = AccentPurple)) {
                Text(if (isHindi) "डाउनलोड और रिकॉर्ड (45 MB)" else "Download & Record (45 MB)", fontWeight = FontWeight.Bold, color = Color.White)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onRecordAudioOnly) {
                Text(if (isHindi) "केवल ऑडियो रिकॉर्ड करें" else "Record Audio Only", color = TextPrimary)
            }
        },
        containerColor = SurfaceDark
    )
}
