package com.madhumangal.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.TranscriptionWithAudio
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun formatSessionTitle(sessionId: String, fallbackTimeMillis: Long): String {
    return when {
        sessionId.startsWith("session_") -> {
            val raw = sessionId.removePrefix("session_")
            runCatching {
                val date = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).parse(raw)
                if (date != null) "Attempt: " + SimpleDateFormat("MMM dd, HH:mm:ss", Locale.getDefault()).format(date) else "Attempt: $raw"
            }.getOrDefault("Attempt: $raw")
        }
        sessionId.startsWith("imported_") -> "Imported Audio File"
        sessionId.isNotBlank() -> "Attempt: $sessionId"
        else -> "Recording Attempt: " + SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()).format(Date(fallbackTimeMillis))
    }
}

@Composable
internal fun TranscriptsEmptyState(
    searchQuery: String,
    isHindi: Boolean,
    onSyncMedia: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Text(
                text = if (searchQuery.isBlank()) (if (isHindi) "कोई रिकॉर्डिंग या प्रतिलेखन नहीं" else "No recordings or transcripts visible")
                else (if (isHindi) "कोई मेल खाता प्रतिलेखन नहीं मिला" else "No matching transcriptions found"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (searchQuery.isBlank()) (if (isHindi) "डिवाइस से फ़ाइलें रीस्टोर करने के लिए नीचे टैप करें।" else "If audio or transcript files are already stored on your device, tap below to restore them.")
                else (if (isHindi) "किसी अन्य कीवर्ड से खोजें।" else "Try searching for a different keyword."),
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
                textAlign = TextAlign.Center
            )
            if (searchQuery.isBlank()) {
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(onClick = onSyncMedia, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, PrimaryBlue)) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isHindi) "🔄 स्टोरेज से फ़ाइलें रीस्टोर करें" else "🔄 Scan & Restore Files from Storage", color = PrimaryBlue, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun TranscriptSessionStickyHeader(
    sessionId: String,
    sessionChunks: List<TranscriptionWithAudio>,
    isExpanded: Boolean,
    isHindi: Boolean,
    onToggleExpand: () -> Unit,
    onRunFlow: () -> Unit,
    onMergeSession: () -> Unit
) {
    val totalDuration = sessionChunks.sumOf { it.durationSeconds }
    val hasOverlap = sessionChunks.any { it.overlapSeconds > 0 }
    val sessionTitle = formatSessionTitle(sessionId, sessionChunks.firstOrNull()?.timestampMillis ?: System.currentTimeMillis())

    Surface(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), shape = RoundedCornerShape(14.dp), color = SurfaceDark, border = BorderStroke(1.dp, CardBorder), shadowElevation = 6.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { onToggleExpand() }.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("🎙️", fontSize = 18.sp)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(sessionTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isHindi) "${sessionChunks.size} टुकड़े • ${totalDuration}s" else "${sessionChunks.size} chunks • ${totalDuration}s total", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    if (hasOverlap) {
                        Surface(shape = RoundedCornerShape(4.dp), color = AccentPurple.copy(alpha = 0.15f)) {
                            Text(if (isHindi) "↺ ओवरलैप्ड" else "↺ Overlapped", style = MaterialTheme.typography.labelSmall, color = AccentPurple, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                        }
                    }
                }
            }
            OutlinedButton(onClick = onRunFlow, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, AccentPurple.copy(alpha = 0.8f)), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp), modifier = Modifier.padding(end = 4.dp)) {
                Text(if (isHindi) "⚡ फ्लो" else "⚡ Run Flow", color = AccentPurple, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
            if (sessionChunks.size > 1) {
                OutlinedButton(onClick = onMergeSession, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.5f)), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp), modifier = Modifier.padding(end = 4.dp)) {
                    Icon(Icons.Default.Link, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isHindi) "जोड़ें" else "Merge", color = PrimaryBlue, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            }
            Icon(if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = if (isExpanded) "Collapse" else "Expand", tint = TextSecondary, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
internal fun TranscriptsBottomRecorderBar(
    isRecording: Boolean,
    elapsedSeconds: Long,
    isHindi: Boolean,
    onToggleRecording: () -> Unit,
    onAbortRecording: () -> Unit
) {
    Surface(shape = RoundedCornerShape(16.dp), color = SurfaceDark, border = BorderStroke(1.dp, if (isRecording) ActiveRed else CardBorder), shadowElevation = 8.dp, modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(shape = CircleShape, color = if (isRecording) ActiveRed.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.size(38.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Mic, contentDescription = null, tint = if (isRecording) ActiveRed else TextMuted, modifier = Modifier.size(20.dp))
                    }
                }
                Column {
                    val timerStr = String.format(Locale.US, "%02d:%02d", elapsedSeconds / 60, elapsedSeconds % 60)
                    Text(if (isRecording) "🔴 REC: $timerStr" else (if (isHindi) "मीडिया रिकॉर्डर (तैयार)" else "Media Recorder (Ready)"), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = if (isRecording) ActiveRed else TextPrimary)
                    Text(if (isRecording) (if (isHindi) "ऑडियो कैप्चर जारी है..." else "Continuous audio recording active...") else (if (isHindi) "रिकॉर्ड शुरू करने के लिए टैप करें" else "Tap record to start capturing"), fontSize = 10.sp, color = TextMuted)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (isRecording) {
                    OutlinedButton(onClick = onAbortRecording, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.outlinedButtonColors(contentColor = ActiveRed), border = BorderStroke(1.dp, ActiveRed), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp), modifier = Modifier.height(36.dp)) {
                        Text(if (isHindi) "🚫 निरस्त" else "🚫 Abort", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Button(onClick = onToggleRecording, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = if (isRecording) ActiveRed else PrimaryBlue), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp), modifier = Modifier.height(36.dp)) {
                    Icon(if (isRecording) Icons.Default.Stop else Icons.Default.Mic, contentDescription = null, tint = if (isRecording) TextPrimary else DarkBackground, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isRecording) (if (isHindi) "रोकें" else "Stop") else (if (isHindi) "रिकॉर्ड" else "Record"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (isRecording) TextPrimary else DarkBackground)
                }
            }
        }
    }
}
