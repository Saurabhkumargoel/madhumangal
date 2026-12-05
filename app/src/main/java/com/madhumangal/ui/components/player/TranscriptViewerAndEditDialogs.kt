package com.madhumangal.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.TranscriptionWithAudio
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.util.AppStorageManager
import java.util.Locale

@Composable
internal fun TranscriptFileViewerDialog(
    transcription: TranscriptionWithAudio,
    fileName: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var viewerTab by remember { mutableStateOf(0) } // 0 = Markdown Notes (.md), 1 = Subtitles (.srt)

    val latestMdFile = remember(fileName) {
        AppStorageManager.getLatestTranscriptionFile(context, fileName)
    }
    val latestSrtFile = remember(fileName) {
        AppStorageManager.getLatestSubtitleFile(context, fileName)
    }

    val activeTranscriptionsDir = remember(context) {
        runCatching { AppStorageManager.getTranscriptionsDirectory(context).absolutePath }
            .getOrElse { "App Storage / transcriptions" }
    }
    val mdContent = remember(latestMdFile, transcription.text, activeTranscriptionsDir) {
        if (latestMdFile != null && latestMdFile.exists()) {
            latestMdFile.readText()
        } else {
            "Transcription file (.md):\n$activeTranscriptionsDir/transcription_${fileName.substringBeforeLast(".")}.md\n\nTranscript Content:\n${transcription.text}"
        }
    }

    val srtContent = remember(latestSrtFile, transcription.text) {
        if (latestSrtFile != null && latestSrtFile.exists()) {
            latestSrtFile.readText()
        } else {
            val generated = AppStorageManager.generateSrtContent(transcription.text, transcription.durationSeconds)
            if (generated.isNotBlank()) {
                generated
            } else {
                "1\n00:00:00,000 --> 00:00:${String.format(Locale.US, "%02d", transcription.durationSeconds)},000\n${transcription.text}\n"
            }
        }
    }

    val currentActiveFile = if (viewerTab == 0) latestMdFile else latestSrtFile
    val currentContent = if (viewerTab == 0) mdContent else srtContent

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Description, contentDescription = null, tint = AccentPurple)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (viewerTab == 0) "Transcription Notes (.md)" else "Subtitle Timestamps (.srt)",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ViewerTabChip(
                        label = "📝 Notes (.md)",
                        selected = viewerTab == 0,
                        onClick = { viewerTab = 0 },
                        modifier = Modifier.weight(1f)
                    )
                    ViewerTabChip(
                        label = "⏱️ Subtitles (.srt)",
                        selected = viewerTab == 1,
                        onClick = { viewerTab = 1 },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (transcription.overlapSeconds > 0) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = AccentPurple.copy(alpha = 0.15f),
                        border = BorderStroke(1.dp, AccentPurple.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                    ) {
                        Text(
                            text = "↺ Overlap Window: First ~${transcription.overlapSeconds}s contains continuous speech carried over from the preceding slice.",
                            style = MaterialTheme.typography.labelSmall,
                            color = AccentPurple,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }

                Text(
                    text = "File Path: ${currentActiveFile?.absolutePath ?: activeTranscriptionsDir}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )

                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = currentContent,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        },
        confirmButton = {
            if (currentActiveFile != null && currentActiveFile.exists()) {
                Button(
                    onClick = {
                        val opened = AppStorageManager.openFileWithIntent(context, currentActiveFile)
                        if (!opened) {
                            Toast.makeText(context, "Copied content to clipboard.", Toast.LENGTH_SHORT).show()
                            clipboardManager.setText(AnnotatedString(currentContent))
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    Icon(
                        imageVector = Icons.Default.OpenInNew,
                        contentDescription = null,
                        tint = DarkBackground,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open File in App", color = DarkBackground, fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(currentContent))
                        Toast.makeText(context, "Copied content to clipboard", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    Text("Copy Text", color = DarkBackground, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = TextMuted)
            }
        }
    )
}

@Composable
private fun ViewerTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) AccentPurple else MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = if (selected) DarkBackground else TextPrimary,
            modifier = Modifier.padding(vertical = 8.dp),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun EditTranscriptionDialog(
    value: String,
    onValueChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = "Edit Transcription", fontWeight = FontWeight.Bold)
        },
        text = {
            Column {
                Text(
                    text = "Correct or add words to this audio slice:",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 6
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onSave,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
            ) {
                Text("Save", color = DarkBackground, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextMuted)
            }
        }
    )
}
