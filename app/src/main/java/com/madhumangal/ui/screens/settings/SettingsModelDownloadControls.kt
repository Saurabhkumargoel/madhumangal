package com.madhumangal.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.ui.components.ErrorSeverityClassifier
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.viewmodel.ModelDownloadProgress
import com.madhumangal.ui.viewmodel.ModelDownloadStatus

@Composable
fun ModelDownloadControls(
    @Suppress("UNUSED_PARAMETER") modelId: String,
    sizeText: String,
    downloadProgress: ModelDownloadProgress?,
    onStartDownload: () -> Unit,
    onPauseDownload: () -> Unit,
    onResumeDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onImportManual: () -> Unit,
    accentColor: Color = PrimaryBlue,
    importLabel: String = "Import ZIP"
) {
    val status = downloadProgress?.status ?: ModelDownloadStatus.IDLE
    val progress = downloadProgress?.progress ?: 0f

    when (status) {
        ModelDownloadStatus.DOWNLOADING, ModelDownloadStatus.PAUSED -> {
            val isPaused = status == ModelDownloadStatus.PAUSED
            val barColor = if (isPaused) Color(0xFFF59E0B) else accentColor
            Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isPaused) "⏸️ Paused at ${(progress * 100).toInt()}%" else "⏳ Downloading: ${(progress * 100).toInt()}%",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = barColor
                        )
                        if (downloadProgress != null && downloadProgress.totalBytes > 0) {
                            Text(
                                text = "${downloadProgress.downloadedBytes / (1024 * 1024)} MB / ${downloadProgress.totalBytes / (1024 * 1024)} MB",
                                fontSize = 10.sp,
                                color = TextMuted
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = if (isPaused) onResumeDownload else onPauseDownload, modifier = Modifier.size(32.dp)) {
                            Icon(
                                imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = if (isPaused) "Resume" else "Pause",
                                tint = if (isPaused) Color(0xFF10B981) else Color(0xFFF59E0B),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = onCancelDownload, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel", tint = ActiveRed, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(6.dp), color = barColor)
            }
        }
        ModelDownloadStatus.EXTRACTING -> {
            Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text("📦 Extracting model files... Please wait", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accentColor)
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(4.dp), color = accentColor)
            }
        }
        ModelDownloadStatus.ERROR -> {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ErrorSeverityClassifier.ErrorSurfaceTint,
                border = BorderStroke(1.dp, ErrorSeverityClassifier.ErrorRed),
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "❌ ${downloadProgress?.errorMessage ?: "Download failed"}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ErrorSeverityClassifier.ErrorRed
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    ModelActionButtonsRow("Retry Download", importLabel, ErrorSeverityClassifier.ErrorRed, onStartDownload, onImportManual)
                }
            }
        }
        else -> ModelActionButtonsRow("Download Model ($sizeText)", importLabel, accentColor, onStartDownload, onImportManual, Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun ModelActionButtonsRow(
    primaryLabel: String,
    importLabel: String,
    accentColor: Color,
    onPrimary: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(
            onClick = onPrimary,
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(containerColor = accentColor),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier = Modifier.height(30.dp)
        ) { Text(primaryLabel, fontSize = 11.sp) }
        OutlinedButton(
            onClick = onImport,
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier = Modifier.height(30.dp)
        ) { Text(importLabel, fontSize = 11.sp) }
    }
}
