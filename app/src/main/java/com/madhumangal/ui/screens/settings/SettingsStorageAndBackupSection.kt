package com.madhumangal.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary
import com.madhumangal.ui.viewmodel.MainViewModel
import com.madhumangal.util.AppStorageManager
import com.madhumangal.util.SettingsExportHelper
import java.util.Locale

@Composable
fun SettingsStorageSection(
    viewModel: MainViewModel,
    userPreferences: UserPreferences,
    storageMb: Float,
    isExporting: Boolean,
    isSyncingFiles: Boolean,
    onPickTargetFolder: () -> Unit,
    onPickSourceFolder: () -> Unit
) {
    val context = LocalContext.current
    val targetBasePath = userPreferences.baseFolderPath
    val targetTreeUri = userPreferences.baseTreeUri
    val hasCustomLocation = targetBasePath.isNotBlank() || targetTreeUri.isNotBlank()
    val sourceBasePath = userPreferences.lastExportSourcePath
    val activeBaseDir = AppStorageManager.getBaseDirectory(context, targetBasePath.ifBlank { null })

    SettingsSectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Manage your active SAF storage directory, browse subfolders, or restore existing media from disk.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                border = BorderStroke(1.dp, if (hasCustomLocation) PrimaryBlue else CardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("🎯 Base Storage Directory", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = PrimaryBlue)
                        SettingsBadge(text = if (hasCustomLocation) "Custom Location" else "Downloads (Default)", color = if (hasCustomLocation) PrimaryBlue else TextSecondary)
                    }
                    Text(
                        text = targetBasePath.ifBlank { targetTreeUri }.ifBlank { activeBaseDir.absolutePath },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onPickTargetFolder, shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.weight(1f).height(32.dp)) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(14.dp), tint = PrimaryBlue)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Change", fontSize = 11.sp, color = PrimaryBlue)
                        }
                        if (hasCustomLocation) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.resetStoragePathsToDefault()
                                    Toast.makeText(context, "Reset base folder to default", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier.weight(1f).height(32.dp)
                            ) {
                                Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(14.dp), tint = TextSecondary)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Reset", fontSize = 11.sp, color = TextSecondary)
                            }
                        }
                        OutlinedButton(onClick = { AppStorageManager.openFolderWithIntent(context, activeBaseDir) }, shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.weight(1f).height(32.dp)) {
                            Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(14.dp), tint = TextPrimary)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Open Base", fontSize = 11.sp, color = TextPrimary)
                        }
                    }
                }
            }

            Surface(shape = RoundedCornerShape(12.dp), color = SurfaceDark, border = BorderStroke(1.dp, CardBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("📂 Concrete Storage Subdirectories", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextPrimary)
                    val baseOpt = targetBasePath.ifBlank { null }
                    val subfolders = listOf(
                        Triple("🎵 Audio Recordings", "audio", AppStorageManager.getAudioDirectory(context, userPreferences.audioFolderPath.ifBlank { null })),
                        Triple("📝 Transcriptions & Subtitles", "transcriptions", AppStorageManager.getTranscriptionsDirectory(context, userPreferences.transcriptionFolderPath.ifBlank { null })),
                        Triple("📋 AI Notes & Tasks", "notes", AppStorageManager.getNotesDirectory(context, userPreferences.notesFolderPath.ifBlank { null })),
                        Triple("🤖 Voice & AI Models (App-Private)", "models", AppStorageManager.getModelsDirectory(context, baseOpt)),
                        Triple("📜 System Session Logs", "logs", AppStorageManager.getLogsDirectory(context, userPreferences.logsFolderPath.ifBlank { null }))
                    )
                    subfolders.forEach { (label, folderName, folderFile) ->
                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f), modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = TextPrimary)
                                    Text("${activeBaseDir.name}/$folderName/", style = MaterialTheme.typography.labelSmall, color = PrimaryBlue)
                                }
                                OutlinedButton(onClick = { AppStorageManager.openFolderWithIntent(context, folderFile) }, shape = RoundedCornerShape(6.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp), modifier = Modifier.height(26.dp)) {
                                    Text("Open", fontSize = 11.sp, color = PrimaryBlue)
                                }
                            }
                        }
                    }
                }
            }

            Surface(shape = RoundedCornerShape(12.dp), color = SurfaceDark, border = BorderStroke(1.dp, CardBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("🔄 Scan & Restore Files from Storage", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = AccentPurple)
                    Text("Discovers audio recordings (.wav/.m4a/.mp3) and transcriptions (.md) on disk and restores them into your UI.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Button(
                        onClick = { viewModel.syncStorageFilesWithDatabase { _, msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() } },
                        enabled = !isSyncingFiles,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentPurple)
                    ) {
                        if (isSyncingFiles) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = DarkBackground)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Scanning & Restoring...", color = DarkBackground, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp), tint = DarkBackground)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Scan & Restore Files Now", color = DarkBackground, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }

            Surface(shape = RoundedCornerShape(12.dp), color = SurfaceDark, border = BorderStroke(1.dp, CardBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("📦 Media Migration & Sync", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = PrimaryBlue)
                    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Source Folder:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = AccentPurple)
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (sourceBasePath.isNotBlank()) {
                                        OutlinedButton(onClick = { viewModel.updateLastExportSourcePath("") }, shape = RoundedCornerShape(6.dp), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp), modifier = Modifier.height(24.dp)) {
                                            Text("Reset", fontSize = 10.sp, color = TextSecondary)
                                        }
                                    }
                                    OutlinedButton(onClick = onPickSourceFolder, shape = RoundedCornerShape(6.dp), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp), modifier = Modifier.height(24.dp)) {
                                        Text("Select", fontSize = 10.sp, color = AccentPurple)
                                    }
                                }
                            }
                            Text(if (sourceBasePath.isNotBlank()) sourceBasePath else "Internal App Directory (Default)", style = MaterialTheme.typography.bodySmall, color = if (sourceBasePath.isNotBlank()) TextPrimary else TextMuted)
                        }
                    }
                    Button(
                        onClick = { viewModel.exportAllMedia { _, msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() } },
                        enabled = !isExporting,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                    ) {
                        Icon(Icons.Default.DriveFileMove, contentDescription = null, modifier = Modifier.size(18.dp), tint = DarkBackground)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isExporting) "Migrating Files..." else "Migrate / Export Media to Destination", color = DarkBackground, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }

            SettingsOptionCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("🎵 Audio Storage Usage", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 13.sp)
                        Text(String.format(Locale.US, "%.2f MB used in storage", storageMb), fontSize = 11.sp, color = TextMuted)
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.clearAudioCache()
                            Toast.makeText(context, "Audio cache cleared", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp)
                    ) { Text("Clear Cache", fontSize = 11.sp, color = ActiveRed) }
                }
            }
        }
    }
}

@Composable
fun SettingsBackupSection(
    userPreferences: UserPreferences,
    isHindi: Boolean,
    onOpenExportDialog: () -> Unit,
    onOpenImportDialog: () -> Unit,
    onRequestFactoryReset: () -> Unit
) {
    val context = LocalContext.current

    SettingsSectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Export and import settings as redacted JSON (API keys and bearer tokens are stripped from backups by default).",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            Button(
                onClick = {
                    val redactedJson = SettingsExportHelper.exportToJson(userPreferences, includeSecrets = false)
                    SettingsExportHelper.shareSettingsJson(context, redactedJson)
                },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                Spacer(modifier = Modifier.width(6.dp))
                Text("1-Tap Export (Redacted Settings JSON)", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onOpenExportDialog, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue), modifier = Modifier.weight(1f)) {
                    Text("📤 Export JSON", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = DarkBackground)
                }
                OutlinedButton(onClick = onOpenImportDialog, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Color(0xFFF59E0B)), modifier = Modifier.weight(1f)) {
                    Text("📥 Import JSON", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFFF59E0B))
                }
            }

            OutlinedButton(
                onClick = onRequestFactoryReset,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ActiveRed),
                border = BorderStroke(1.dp, ActiveRed.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isHindi) "फ़ैक्टरी सेटिंग्स पर रीसेट करें" else "Restore Factory Defaults", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}
