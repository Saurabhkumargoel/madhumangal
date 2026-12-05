package com.madhumangal.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.components.ErrorSeverityClassifier
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.viewmodel.ModelDownloadProgress
import com.madhumangal.ui.viewmodel.ModelDownloadStatus
import java.util.Locale

@Composable
internal fun RecorderVoskStatusBanner(
    isVoskInstalled: Boolean,
    isServiceRunning: Boolean,
    voskDownload: ModelDownloadProgress?,
    isHindi: Boolean,
    onDownloadClick: () -> Unit
) {
    val isDownloading = voskDownload?.status == ModelDownloadStatus.DOWNLOADING ||
        voskDownload?.status == ModelDownloadStatus.EXTRACTING
    val isDownloadError = voskDownload?.status == ModelDownloadStatus.ERROR

    if (isDownloadError && !isVoskInstalled) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = ErrorSeverityClassifier.ErrorSurfaceTint,
            border = BorderStroke(1.dp, ErrorSeverityClassifier.ErrorRed),
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = ErrorSeverityClassifier.ErrorRed, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isHindi) "मॉडल डाउनलोड विफल" else "Speech Model Download Failed",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = ErrorSeverityClassifier.ErrorRed
                        )
                    }
                    Button(
                        onClick = onDownloadClick,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ErrorSeverityClassifier.ErrorRed),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(if (isHindi) "पुनः प्रयास" else "Retry", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = voskDownload?.errorMessage ?: "Failed to download offline speech model",
                    fontSize = 11.sp,
                    color = ErrorSeverityClassifier.ErrorRed,
                    lineHeight = 15.sp
                )
            }
        }
    } else if (!isVoskInstalled) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = AccentPurple.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, AccentPurple.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isDownloading) {
                                if (isHindi) "ऑफ़लाइन मॉडल डाउनलोड हो रहा है..." else "Downloading Speech Model..."
                            } else {
                                if (isHindi) "⚡ ऑफ़लाइन वाक् मॉडल आवश्यक (45 MB)" else "⚡ Offline Speech Model Required (45 MB)"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = TextPrimary
                        )
                    }
                    if (!isDownloading) {
                        Button(onClick = onDownloadClick, shape = RoundedCornerShape(8.dp), colors = ButtonDefaults.buttonColors(containerColor = AccentPurple), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                            Text(if (isHindi) "डाउनलोड (45 MB)" else "Download (45 MB)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
                if (isDownloading && voskDownload != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    val progress = voskDownload.progress.coerceIn(0f, 1f)
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(6.dp), color = AccentPurple, trackColor = SurfaceDark)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (voskDownload.status == ModelDownloadStatus.EXTRACTING) "अनपैक हो रहा है..." else "${(progress * 100).toInt()}%", fontSize = 11.sp, color = AccentPurple, fontWeight = FontWeight.Bold)
                        Text("${String.format(Locale.US, "%.1f", voskDownload.downloadedBytes / (1024f * 1024f))} MB / ${String.format(Locale.US, "%.1f", voskDownload.totalBytes / (1024f * 1024f))} MB", fontSize = 11.sp, color = TextMuted)
                    }
                } else {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isHindi) "बिना इंटरनेट के लाइव और फ़ाइल प्रतिलेखन के लिए Vosk Hindi (45 MB) डाउनलोड करें।"
                        else "Download Vosk Hindi (45 MB) to enable real-time speech-to-text offline.",
                        fontSize = 11.sp,
                        color = TextMuted,
                        lineHeight = 15.sp
                    )
                }
            }
        }
    } else if (!isServiceRunning) {
        Surface(shape = RoundedCornerShape(20.dp), color = Color(0xFF10B981).copy(alpha = 0.12f), border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.4f)), modifier = Modifier.padding(vertical = 4.dp)) {
            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(13.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isHindi) "⚡ ऑफ़लाइन वाक् प्रतिलेखन सक्रिय (Vosk Hindi)" else "⚡ 100% Offline Live STT Active (Vosk Hindi)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF10B981))
            }
        }
    }
}

@Composable
internal fun RecorderLiveTranscriptCard(
    isServiceRunning: Boolean,
    liveTranscript: String,
    liveSttError: String?,
    activeModelName: String,
    bufferLengthSeconds: Int,
    isHindi: Boolean
) {
    val hasError = !liveSttError.isNullOrBlank() || ErrorSeverityClassifier.isError(liveTranscript)
    val borderColor = when {
        hasError -> ErrorSeverityClassifier.ErrorRed
        isServiceRunning -> PrimaryBlue
        else -> CardBorder
    }
    val containerColor = if (hasError) ErrorSeverityClassifier.ErrorSurfaceTint else SurfaceDark
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = CardDefaults.outlinedCardBorder().copy(brush = SolidColor(borderColor))
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (hasError) Icons.Default.ErrorOutline else Icons.Default.RecordVoiceOver,
                        contentDescription = null,
                        tint = when {
                            hasError -> ErrorSeverityClassifier.ErrorRed
                            isServiceRunning -> PrimaryBlue
                            else -> TextMuted
                        }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (hasError) {
                            if (isHindi) "वाक् पहचान त्रुटि" else "Live Speech Error"
                        } else if (isHindi) "लाइव वाक् प्रतिलेखन" else "Live Speech Transcribe",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (hasError) ErrorSeverityClassifier.ErrorRed else TextPrimary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = when {
                        hasError -> ErrorSeverityClassifier.ErrorRed.copy(alpha = 0.2f)
                        isServiceRunning -> PrimaryBlue.copy(alpha = 0.2f)
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                ) {
                    Text(
                        text = when {
                            hasError -> "ERROR • $activeModelName"
                            isServiceRunning -> "LIVE • $activeModelName"
                            else -> activeModelName.uppercase()
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            hasError -> ErrorSeverityClassifier.ErrorRed
                            isServiceRunning -> PrimaryBlue
                            else -> TextMuted
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            val displayMessage = when {
                !liveSttError.isNullOrBlank() -> liveSttError
                liveTranscript.isNotBlank() && isServiceRunning -> liveTranscript
                isServiceRunning -> if (isHindi) "$activeModelName के साथ सुन रहा है... बोलने पर तुरंत लिखा जाएगा।" else "Listening with $activeModelName in Hindi, Hinglish, or English... Speak now."
                else -> if (isHindi) "$activeModelName के साथ प्रतिलेखन के लिए रिकॉर्डिंग शुरू करें।" else "Start recording to transcribe and extract action items with $activeModelName."
            }
            Text(
                text = displayMessage,
                style = MaterialTheme.typography.bodyLarge,
                color = when {
                    hasError -> ErrorSeverityClassifier.ErrorRed
                    liveTranscript.isNotBlank() && isServiceRunning -> TextPrimary
                    else -> TextMuted
                },
                lineHeight = 22.sp
            )
            if (isServiceRunning) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (isHindi) "मॉडल: $activeModelName • प्रत्येक ${bufferLengthSeconds}s पर टुकड़े सहेजे गए" else "Model: $activeModelName • Slices saved every ${bufferLengthSeconds}s",
                    style = MaterialTheme.typography.labelSmall,
                    color = AccentPurple
                )
            }
        }
    }
}

@Composable
internal fun RecorderSessionStatsCard(
    userPreferences: UserPreferences,
    createdSegmentsCount: Int,
    isHindi: Boolean
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = CardDefaults.outlinedCardBorder().copy(brush = SolidColor(CardBorder))
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${userPreferences.bufferLengthSeconds}s", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = PrimaryBlue)
                Text(if (isHindi) "टुकड़ा चक्र" else "Chunk Cycle", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
            Box(modifier = Modifier.width(1.dp).height(30.dp).background(CardBorder))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${userPreferences.sampleRate / 1000} kHz", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = AccentPurple)
                Text(if (isHindi) "गुणवत्ता" else "Quality", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
            Box(modifier = Modifier.width(1.dp).height(30.dp).background(CardBorder))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$createdSegmentsCount", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = TextPrimary)
                Text(if (isHindi) "ऑडियो टुकड़े" else "Audio Slices", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
        }
    }
}
