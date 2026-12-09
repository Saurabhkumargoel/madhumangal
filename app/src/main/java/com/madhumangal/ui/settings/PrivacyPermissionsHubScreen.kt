package com.madhumangal.ui.settings

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.madhumangal.BuildConfig
import com.madhumangal.data.UserPreferences
import com.madhumangal.plugins.stt.vosk.VoiceCorrectionLogger
import com.madhumangal.ui.permissions.PermissionsQuickChecklistContent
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
            Text(
                text = if (isHindi) "लाइव अनुमति स्वास्थ्य" else "Live Permission Health",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))
            PermissionsQuickChecklistContent(isHindi = isHindi)
        }

        val showAdvancedPrivacy = SettingsTierRegistry.isSectionVisible(
            SettingsSectionKey.PRIVACY_TELEMETRY_AND_DATASET,
            userPreferences.settingsMode
        )

        SettingsSwitchRow(
            title = if (isHindi) "ट्रांसक्रिप्शन के बाद ऑडियो स्वतः हटाएं" else "Auto-Delete Audio After Transcription",
            subtitle = if (isHindi) "डिस्क स्पेस बचाने के लिए सफलतापूर्वक ट्रांसक्राइब हुए ऑडियो चंक हटाएं" else "Automatically remove raw audio chunks after transcription succeeds",
            checked = userPreferences.autoDeleteAudio,
            onCheckedChange = { viewModel.updateAutoDelete(it) }
        )

        if (showAdvancedPrivacy) {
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
                                    val uri = FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileprovider", copy)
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
}
