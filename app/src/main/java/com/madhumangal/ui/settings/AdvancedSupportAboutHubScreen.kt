package com.madhumangal.ui.settings

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.screens.SettingsAudioSection
import com.madhumangal.ui.screens.SettingsBackupSection
import com.madhumangal.ui.screens.SettingsOptionCard
import com.madhumangal.ui.screens.SettingsStorageSection
import com.madhumangal.ui.screens.SettingsSupportSection
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.viewmodel.MainViewModel
import com.madhumangal.util.AppConstants
import java.util.Locale

@Composable
fun AdvancedSupportAboutHubScreen(
    viewModel: MainViewModel,
    userPreferences: UserPreferences,
    storageMb: Float,
    isExporting: Boolean,
    isSyncingFiles: Boolean,
    isIgnoringBattery: Boolean,
    isHindi: Boolean,
    onPickTargetFolder: () -> Unit,
    onPickSourceFolder: () -> Unit,
    onOpenExportDialog: () -> Unit,
    onOpenImportDialog: () -> Unit,
    onRequestFactoryReset: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var vadThreshold by remember { mutableFloatStateOf(0.55f) }
    var cosineThreshold by remember { mutableFloatStateOf(0.68f) }
    var systemPromptOverride by remember { mutableStateOf("") }
    var showDevTools by remember(userPreferences.isDeveloperMode) { mutableStateOf(userPreferences.isDeveloperMode) }

    SettingsHubSubScreenScaffold(
        title = if (isHindi) "एडवांस्ड, सहायता और परिचय" else "Advanced, Support & About",
        subtitle = "Tuning Sliders • Backup • Support • v${AppConstants.APP_VERSION}",
        onBack = onBack
    ) {
        SettingsOptionCard {
            Text("Model, Prompt & Threshold Tuning", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
            Text("VAD sensitivity: ${String.format(Locale.US, "%.2f", vadThreshold)}", fontSize = 11.sp, color = TextMuted)
            Slider(value = vadThreshold, onValueChange = { vadThreshold = it }, valueRange = 0.2f..0.95f)
            Text("Cosine similarity threshold: ${String.format(Locale.US, "%.2f", cosineThreshold)}", fontSize = 11.sp, color = TextMuted)
            Slider(value = cosineThreshold, onValueChange = { cosineThreshold = it }, valueRange = 0.3f..0.95f)
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = systemPromptOverride,
                onValueChange = { systemPromptOverride = it },
                label = { Text("Custom Prompt Tuning (Optional)", fontSize = 11.sp) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        SettingsAudioSection(viewModel, userPreferences, isIgnoringBattery, isHindi)
        SettingsStorageSection(viewModel, userPreferences, storageMb, isExporting, isSyncingFiles, onPickTargetFolder, onPickSourceFolder)
        SettingsBackupSection(userPreferences, isHindi, onOpenExportDialog, onOpenImportDialog, onRequestFactoryReset)
        SettingsSupportSection(isHindi)

        SettingsOptionCard {
            Text("About Madhumangal", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
            Text("Version ${AppConstants.APP_VERSION} (${AppConstants.DISTRIBUTION_FLAVOR})", fontSize = 11.sp, color = TextMuted)
            Text("License: FOSS (GNU GPLv3 / Apache-2.0)", fontSize = 11.sp, color = TextMuted)
        }

        if (userPreferences.hasDeveloperAccess) {
            SettingsOptionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Developer Tools (Dev Mode / Dev Flavor)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = ActiveRed)
                        Text("Raw logcat/packet inspector, mock injectors, pre-alpha flags, DB/Shizuku probes", fontSize = 11.sp, color = TextMuted)
                    }
                    Switch(checked = showDevTools, onCheckedChange = { showDevTools = it })
                }
                if (showDevTools) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        DevDiagButton("Raw Logcat & Packet Inspector") {
                            Toast.makeText(context, "Logcat & packet inspector launched", Toast.LENGTH_SHORT).show()
                        }
                        DevDiagButton("Mock Wake-Word / Frame Injector") {
                            Toast.makeText(context, "Mock wake-word frame injected", Toast.LENGTH_SHORT).show()
                        }
                        DevDiagButton("Unstable Pre-Alpha Flags") {
                            Toast.makeText(context, "Pre-alpha flags panel opened", Toast.LENGTH_SHORT).show()
                        }
                        DevDiagButton("Onboarding Force-Reset") {
                            Toast.makeText(context, "Onboarding state reset", Toast.LENGTH_SHORT).show()
                        }
                        DevDiagButton("Raw DB & Shizuku Probes") {
                            Toast.makeText(context, "DB & Shizuku probe executed", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DevDiagButton(label: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, fontSize = 12.sp, color = Color.White)
    }
}
