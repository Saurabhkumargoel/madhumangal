package com.madhumangal.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Forward5
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay5
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary

@Composable
internal fun AudioCardHeader(
    formattedTime: String,
    durationSeconds: Int,
    overlapSeconds: Int,
    fileName: String,
    onCopy: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = formattedTime,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = PrimaryBlue
        )
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = AccentPurple.copy(alpha = 0.2f)
        ) {
            Text(
                text = "${durationSeconds}s (${overlapSeconds}s overlap)",
                style = MaterialTheme.typography.labelSmall,
                color = AccentPurple,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        IconButton(onClick = onCopy, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = "Copy Text",
                tint = TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }

        IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = "Delete",
                tint = TextMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }

    Spacer(modifier = Modifier.height(8.dp))

    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        ) {
            Text(
                text = "📁 $fileName",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
internal fun AudioTranscriptBox(
    text: String,
    isHindi: Boolean,
    onEditClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(1.dp, CardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 180.dp)
    ) {
        Column(
            modifier = Modifier
                .padding(12.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (isHindi) "प्रतिलेख" else "TRANSCRIPT",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlue
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onEditClick, modifier = Modifier.size(24.dp)) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit Text",
                        tint = PrimaryBlue,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = TextPrimary,
                lineHeight = 22.sp
            )
        }
    }
}

@Composable
internal fun AudioFailedErrorBox(
    errorText: String,
    isHindi: Boolean,
    onRetryClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ErrorSeverityClassifier.ErrorSurfaceTint,
        border = BorderStroke(1.dp, ErrorSeverityClassifier.ErrorRed),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onRetryClick() }
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = ErrorSeverityClassifier.ErrorRed,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isHindi) "प्रतिलेखन विफल" else "TRANSCRIPTION FAILED",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = ErrorSeverityClassifier.ErrorRed
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = errorText.ifBlank { "Offline STT model unavailable — tap Run Flow to retry" },
                style = MaterialTheme.typography.bodyMedium,
                color = ErrorSeverityClassifier.ErrorRed,
                lineHeight = 19.sp
            )
        }
    }
}

@Composable
internal fun AudioPlaybackControls(
    transcriptionId: Long,
    filePath: String,
    isPlaying: Boolean,
    currentPositionMs: Int,
    totalDurationMs: Int,
    onSeekTo: (Int) -> Unit,
    onTogglePlay: () -> Unit,
    onSeekBy: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            width = 1.dp,
            color = if (isPlaying) PrimaryBlue.copy(alpha = 0.8f) else CardBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            val progressRatio = (currentPositionMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
            val samplePeaks = remember(transcriptionId, filePath) {
                generateWaveformPeaks(transcriptionId, filePath)
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .pointerInput(totalDurationMs) {
                        detectTapGestures { offset ->
                            val tapRatio = (offset.x / size.width).coerceIn(0f, 1f)
                            onSeekTo((tapRatio * totalDurationMs).toInt())
                        }
                    }
            ) {
                val barCount = samplePeaks.size
                val barWidth = (size.width / (barCount * 1.5f)).coerceAtLeast(3f)
                val spacing = barWidth * 0.5f
                val totalBarsWidth = barCount * (barWidth + spacing)
                val startX = (size.width - totalBarsWidth) / 2f

                for (i in 0 until barCount) {
                    val x = startX + i * (barWidth + spacing)
                    val barHeight = (size.height * samplePeaks[i]).coerceAtLeast(4f)
                    val y = (size.height - barHeight) / 2f
                    val isPlayed = (x / size.width) <= progressRatio
                    drawRoundRect(
                        color = if (isPlayed) PrimaryBlue else TextMuted.copy(alpha = 0.35f),
                        topLeft = Offset(x, y),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(2f, 2f)
                    )
                }
                val headX = size.width * progressRatio
                drawLine(
                    color = PrimaryBlue,
                    start = Offset(headX, 0f),
                    end = Offset(headX, size.height),
                    strokeWidth = 2.dp.toPx()
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatDurationMmSs(currentPositionMs / 1000),
                    fontSize = 10.sp,
                    color = if (isPlaying) PrimaryBlue else TextMuted,
                    fontWeight = FontWeight.Bold
                )
                Slider(
                    value = currentPositionMs.toFloat().coerceIn(0f, totalDurationMs.toFloat()),
                    onValueChange = { onSeekTo(it.toInt()) },
                    valueRange = 0f..totalDurationMs.toFloat(),
                    modifier = Modifier
                        .weight(1f)
                        .height(18.dp)
                        .padding(horizontal = 6.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = PrimaryBlue,
                        activeTrackColor = PrimaryBlue,
                        inactiveTrackColor = CardBorder
                    )
                )
                Text(
                    text = formatDurationMmSs(totalDurationMs / 1000),
                    fontSize = 10.sp,
                    color = TextMuted,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { onSeekBy(-5000) }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Default.Replay5,
                        contentDescription = "-5s",
                        tint = TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Surface(
                    shape = CircleShape,
                    color = PrimaryBlue,
                    modifier = Modifier
                        .size(38.dp)
                        .clickable { onTogglePlay() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = DarkBackground,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                IconButton(onClick = { onSeekBy(5000) }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Default.Forward5,
                        contentDescription = "+5s",
                        tint = TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
