package com.madhumangal.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.madhumangal.data.UserPreferences
import com.madhumangal.plugins.stt.vosk.VoiceCorrectionLogger
import com.madhumangal.ui.screens.SettingsOptionCard
import com.madhumangal.ui.screens.SettingsPrivacyTelemetrySection
import com.madhumangal.ui.screens.SettingsSwitchRow
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.viewmodel.MainViewModel
import java.io.File

@Composable
fun PrivacyPermissionsHubScreen(
    viewModel: MainViewModel,
    userPreferences: UserPreferences,
    isIgnoringBattery: Boolean,
    isHindi: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var permTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permTick++
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val hasMic = remember(permTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    val hasNotif = remember(permTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
    }
    val hasOverlay = remember(permTick) { Settings.canDrawOverlays(context) }
    val batteryOk = remember(permTick, isIgnoringBattery) { viewModel.isIgnoringBatteryOptimizations(context) }

    val correctionFile = remember(context) {
        File(File(context.filesDir, VoiceCorrectionLogger.DATASET_SUBDIR), VoiceCorrectionLogger.DATASET_FILENAME)
    }
    var correctionCount by remember(permTick) {
        mutableIntStateOf(if (correctionFile.isFile) correctionFile.readLines(Charsets.UTF_8).count { it.isNotBlank() } else 0)
    }

    SettingsHubSubScreenScaffold(
        title = if (isHindi) "प्राइवेसी, अनुमतियाँ और डेटा" else "Privacy, Permissions & Data",
        subtitle = "Live Permission Health • Telemetry • Correction Dataset",
        onBack = onBack
    ) {
        SettingsOptionCard {
            Text("Live Permission Health", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            PermissionHealthRow("Microphone (RECORD_AUDIO)", hasMic) {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PermissionHealthRow("Notifications", hasNotif) {
                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PermissionHealthRow("Floating Overlay", hasOverlay) {
                context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PermissionHealthRow("Battery Unrestricted", batteryOk) {
                viewModel.requestBatteryOptimizationExemption(context)
            }
        }

        SettingsSwitchRow(
            title = if (isHindi) "ट्रांसक्रिप्शन के बाद ऑडियो स्वतः हटाएं" else "Auto-Delete Audio After Transcription",
            subtitle = if (isHindi) "डिस्क स्पेस बचाने के लिए सफलतापूर्वक ट्रांसक्राइब हुए ऑडियो चंक हटाएं" else "Automatically remove raw audio chunks after transcription succeeds",
            checked = userPreferences.autoDeleteAudio,
            onCheckedChange = { viewModel.updateAutoDelete(it) }
        )

        SettingsPrivacyTelemetrySection(viewModel, isHindi)

        SettingsOptionCard {
            Text("Local Voice Correction Dataset", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
            Text(
                text = "$correctionCount stored correction sample(s) in ${correctionFile.parentFile?.name ?: "voice_corrections"}/${correctionFile.name}.",
                fontSize = 11.sp,
                color = TextMuted
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (!correctionFile.isFile || correctionCount == 0) {
                            Toast.makeText(context, "No voice correction entries stored yet.", Toast.LENGTH_SHORT).show()
                        } else {
                            runCatching {
                                val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                                val copy = File(exportDir, VoiceCorrectionLogger.DATASET_FILENAME)
                                correctionFile.copyTo(copy, overwrite = true)
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", copy)
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/jsonl"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Export Voice Correction Dataset"))
                            }.onFailure {
                                Toast.makeText(context, "Export failed: ${it.message}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Export JSONL", fontSize = 12.sp, color = Color.White)
                }
                OutlinedButton(
                    onClick = {
                        val deleted = !correctionFile.exists() || correctionFile.delete()
                        correctionCount = 0
                        Toast.makeText(context, if (deleted) "Local correction dataset cleared" else "Unable to delete dataset", Toast.LENGTH_SHORT).show()
                    },
                    border = BorderStroke(1.dp, ActiveRed),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Clear Dataset", fontSize = 12.sp, color = ActiveRed)
                }
            }
        }
    }
}

@Composable
private fun PermissionHealthRow(label: String, granted: Boolean, onFix: () -> Unit) {
    val badgeColor = if (granted) Color(0xFF10B981) else ActiveRed
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 12.sp, color = TextPrimary, modifier = Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = badgeColor.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f))
            ) {
                Text(
                    text = if (granted) "Healthy" else "Fix",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            if (!granted) {
                Spacer(modifier = Modifier.width(6.dp))
                OutlinedButton(onClick = onFix) { Text("1-Tap Fix", fontSize = 10.sp, color = PrimaryBlue) }
            }
        }
    }
}
