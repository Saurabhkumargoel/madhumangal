package com.madhumangal.ui.screens

import android.media.MediaPlayer
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.TranscriptionWithAudio
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
private fun rememberAudioToggle(filePath: String, isHindi: Boolean): Pair<Boolean, () -> Unit> {
    val context = LocalContext.current
    var isPlaying by remember { mutableStateOf(false) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    val audioExists = remember(filePath) { File(filePath).exists() }

    DisposableEffect(filePath) {
        onDispose {
            mediaPlayer?.release()
            mediaPlayer = null
        }
    }

    val toggle: () -> Unit = {
        if (!audioExists) {
            Toast.makeText(context, if (isHindi) "ऑडियो फ़ाइल नहीं मिली" else "Audio file not found", Toast.LENGTH_SHORT).show()
        } else if (isPlaying) {
            mediaPlayer?.pause()
            isPlaying = false
        } else {
            runCatching {
                if (mediaPlayer == null) {
                    mediaPlayer = MediaPlayer().apply {
                        setDataSource(filePath)
                        prepare()
                        setOnCompletionListener { isPlaying = false }
                    }
                }
                mediaPlayer?.start()
                isPlaying = true
            }
        }
    }
    return isPlaying to toggle
}

@Composable
fun CompactAudioPlayerRow(
    transcription: TranscriptionWithAudio,
    onDelete: (Long) -> Unit,
    onRetranscribe: (Long) -> Unit,
    @Suppress("UNUSED_PARAMETER") onRunFlow: (Long) -> Unit,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    val (isPlaying, togglePlay) = rememberAudioToggle(transcription.filePath, isHindi)
    val formattedTime = remember(transcription.timestampMillis) {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(transcription.timestampMillis))
    }

    Surface(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), color = SurfaceDark, border = BorderStroke(1.dp, CardBorder)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = togglePlay,
                modifier = Modifier.size(34.dp).clip(CircleShape).background(PrimaryBlue.copy(alpha = 0.15f))
            ) {
                Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = if (isPlaying) "Pause" else "Play", tint = PrimaryBlue, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(formattedTime, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("${transcription.durationSeconds}s", fontSize = 11.sp, color = TextMuted)
                }
                Text(
                    text = transcription.text.ifBlank { if (isHindi) "[ट्रांसक्रिप्शन बाकी]" else "[Pending transcription]" },
                    fontSize = 12.sp,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            IconButton(onClick = { onRetranscribe(transcription.id) }, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Default.Refresh, contentDescription = "Retranscribe", tint = PrimaryBlue, modifier = Modifier.size(16.dp))
            }
            IconButton(onClick = { onDelete(transcription.id) }, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = ActiveRed.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
fun GridAudioPlayerCard(
    transcription: TranscriptionWithAudio,
    isTranscribing: Boolean,
    isProcessingAi: Boolean,
    @Suppress("UNUSED_PARAMETER") onDelete: (Long) -> Unit,
    @Suppress("UNUSED_PARAMETER") onRetranscribe: (Long) -> Unit,
    onRunFlow: (Long) -> Unit,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    val (isPlaying, togglePlay) = rememberAudioToggle(transcription.filePath, isHindi)
    val formattedTime = remember(transcription.timestampMillis) {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(transcription.timestampMillis))
    }

    Surface(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = SurfaceDark, border = BorderStroke(1.dp, CardBorder)) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(formattedTime, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Surface(shape = RoundedCornerShape(6.dp), color = PrimaryBlue.copy(alpha = 0.15f)) {
                    Text("${transcription.durationSeconds}s", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = PrimaryBlue, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = transcription.text.ifBlank { if (isHindi) "[ट्रांसक्रिप्शन बाकी]" else "[Audio slice recorded]" },
                fontSize = 12.sp,
                color = if (transcription.text.isNotBlank()) TextSecondary else TextMuted,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 16.sp,
                modifier = Modifier.heightIn(min = 36.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = togglePlay, modifier = Modifier.size(30.dp).clip(CircleShape).background(PrimaryBlue.copy(alpha = 0.15f))) {
                    Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(16.dp))
                }
                OutlinedButton(onClick = { onRunFlow(transcription.id) }, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, AccentPurple.copy(alpha = 0.6f)), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp), modifier = Modifier.height(28.dp)) {
                    if (isTranscribing || isProcessingAi) {
                        CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 2.dp, color = AccentPurple)
                    } else {
                        Text(if (isHindi) "⚡ चलाएं" else "⚡ Flow", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = AccentPurple)
                    }
                }
            }
        }
    }
}
