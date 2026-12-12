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
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.madhumangal.MadhumangalApplication
import com.madhumangal.core.audio.AudioRecordingState
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.screens.AdvancedSystemTabControls
import com.madhumangal.ui.screens.AppTabReorderingCard
import com.madhumangal.ui.screens.CalendarTargetCard
import com.madhumangal.ui.screens.SettingsAudioSection
import com.madhumangal.ui.screens.SettingsBackupSection
import com.madhumangal.ui.screens.SettingsChipRow
import com.madhumangal.ui.screens.SettingsOptionCard
import com.madhumangal.ui.screens.SettingsStorageSection
import com.madhumangal.ui.screens.SettingsSupportSection
import com.madhumangal.ui.screens.SettingsSwitchRow
import com.madhumangal.ui.screens.ZeroFirewallPairingDialog
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.viewmodel.MainViewModel
import com.madhumangal.util.AppConstants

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
    val botName = userPreferences.customBotName.trim().ifBlank { "Assistant" }
    val pendingLanJobCount by viewModel.pendingLanJobCount.collectAsState()
    val pluginHealthEntries by viewModel.pluginHealthEntries.collectAsState()
    var showDevTools by remember(userPreferences.hasDeveloperAccess) { mutableStateOf(userPreferences.hasDeveloperAccess) }
    var showPairingDialog by remember { mutableStateOf(false) }

    if (showPairingDialog) {
        ZeroFirewallPairingDialog(
            viewModel = viewModel,
            userPreferences = userPreferences,
            onTokenPaired = { viewModel.updateLanAuthToken(it) },
            onDismiss = { showPairingDialog = false }
        )
    }

    SettingsHubSubScreenScaffold(
        title = if (isHindi) "एडवांस्ड, डेव टूल्स और बैकअप" else "Advanced, Dev Tools & Backup",
        subtitle = "Audio/VAD • Tabs & Logs • Storage & Backup • v${AppConstants.APP_VERSION}",
        onBack = onBack
    ) {
        SettingsOptionCard {
            Text("Voice Interruption Gate & Log Pagination", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
            Text("Bot interruption noise gate: ${userPreferences.botInterruptionNoiseGateDb} dB", fontSize = 11.sp, color = TextMuted)
            Slider(
                value = userPreferences.botInterruptionNoiseGateDb.toFloat(),
                onValueChange = { viewModel.updateBotInterruptionNoiseGateDb(it.toInt()) },
                valueRange = -35f..-15f,
                steps = 19
            )
            Text("Log Session Grouping Gap (minutes)", fontSize = 11.sp, color = TextMuted)
            SettingsChipRow(
                options = listOf(1, 5, 15, 30).map { Triple(it, "${it}m", PrimaryBlue) },
                selected = userPreferences.logGroupingGapMinutes,
                onSelect = { viewModel.updateLogGroupingGapMinutes(it) }
            )
            Text("Log Files Per Page", fontSize = 11.sp, color = TextMuted)
            SettingsChipRow(
                options = listOf(10, 25, 50).map { Triple(it, "$it", PrimaryBlue) },
                selected = userPreferences.logFilesPerPage,
                onSelect = { viewModel.updateLogFilesPerPage(it) }
            )
        }

        if (userPreferences.isAdvancedOrDev) {
            AdvancedSystemTabControls(viewModel, userPreferences, isHindi, botName)
            AppTabReorderingCard(userPreferences = userPreferences, viewModel = viewModel, isHindi = isHindi)
            CalendarTargetCard(viewModel, userPreferences, isHindi)
        }

        SettingsAudioSection(viewModel, userPreferences, isIgnoringBattery, isHindi)
        SettingsStorageSection(viewModel, userPreferences, storageMb, isExporting, isSyncingFiles, onPickTargetFolder, onPickSourceFolder)
        SettingsBackupSection(userPreferences, isHindi, onOpenExportDialog, onOpenImportDialog, onRequestFactoryReset)
        SettingsSupportSection(isHindi)

        val showDevDiagnostics = SettingsTierRegistry.isSectionVisible(
            SettingsSectionKey.LIVE_DEBUG_INFO,
            userPreferences.settingsMode
        )

        if (showDevDiagnostics) {
            SettingsOptionCard {
                Text("Build Metadata & Diagnostics (Dev)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
                Text("Version ${AppConstants.APP_VERSION} (Build ${AppConstants.VERSION_CODE} • ${AppConstants.DISTRIBUTION_FLAVOR})", fontSize = 11.sp, color = TextMuted)
                Text("Built: ${AppConstants.BUILD_CREATED_AT}", fontSize = 11.sp, color = TextMuted)
                Text("License: GNU AGPLv3 (100% FOSS F-Droid Compliant)", fontSize = 11.sp, color = TextMuted)
            }
        }

        if (showDevDiagnostics && userPreferences.hasDeveloperAccess) {
            val voiceManager = remember(context) { (context.applicationContext as? MadhumangalApplication)?.voiceAssistantManager }
            val shizukuState = remember(context, showDevTools) {
                com.madhumangal.assist.ShizukuAvailabilityResolver.resolve(context)
            }
            SettingsOptionCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Developer Tools & Diagnostics", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = ActiveRed)
                        Text("Live audio gate, Shizuku companion, zero-firewall pairing, onboarding & tier reset", fontSize = 11.sp, color = TextMuted)
                    }
                    Switch(checked = showDevTools, onCheckedChange = { showDevTools = it })
                }
                if (showDevTools) {
                    Spacer(modifier = Modifier.height(8.dp))
                    val shizukuLabel = when (shizukuState) {
                        com.madhumangal.assist.ShizukuAvailabilityState.INSTALLED_ALIVE_GRANTED -> "Granted"
                        com.madhumangal.assist.ShizukuAvailabilityState.INSTALLED_ALIVE_UNGRANTED -> "Permission Needed"
                        com.madhumangal.assist.ShizukuAvailabilityState.INSTALLED_STOPPED -> "Stopped"
                        com.madhumangal.assist.ShizukuAvailabilityState.NOT_INSTALLED -> "Not Installed"
                    }
                    Text(
                        text = "Service: ${if (AudioRecordingState.isRunning.value) "RUNNING" else "IDLE"} • " +
                            "BotGate: ${voiceManager?.isBotListeningAllowed ?: false} (${voiceManager?.audioArbitrator?.state?.value ?: "N/A"}) • " +
                            "Shizuku: $shizukuLabel",
                        fontSize = 10.sp,
                        color = TextMuted
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        DevActionButton("Check / Authorize Shizuku ($shizukuLabel)") {
                            com.madhumangal.assist.ShizukuAvailabilityResolver.handleOnDemand(context) {
                                Toast.makeText(context, "Shizuku is active and granted", Toast.LENGTH_SHORT).show()
                            }
                        }
                        SettingsSwitchRow(
                            title = if (isHindi) "पहली शुरुआत के बाद Google STT बीप म्यूट करें" else "Mute Google STT Beeps After First Start",
                            subtitle = if (isHindi) "पहली स्टार्ट के बाद SpeechRecognizer सिग्नल चुप रखें (सुरक्षित वॉल्यूम रीस्टोर)" else "Silence SpeechRecognizer start/stop chimes after initial start with guaranteed volume restore",
                            checked = userPreferences.muteRecognizerBeepsAfterFirstStart,
                            onCheckedChange = { viewModel.updateMuteRecognizerBeepsAfterFirstStart(it) },
                            accentColor = ActiveRed
                        )
                        DevActionButton("Pair with PC (Zero-Firewall QR / Code)") { showPairingDialog = true }
                        DevActionButton("Refresh Plugin Health (${pluginHealthEntries.size} plugins)") {
                            viewModel.refreshPluginHealth()
                            Toast.makeText(context, "Plugin health refreshed", Toast.LENGTH_SHORT).show()
                        }
                        DevActionButton("Flush LAN Outbox ($pendingLanJobCount queued)") {
                            viewModel.flushPendingLanJobs { _, msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                        }
                        DevActionButton("Clear Audio Cache (${String.format("%.1f", storageMb)} MB)") {
                            viewModel.clearAudioCache()
                            Toast.makeText(context, "Audio cache cleared", Toast.LENGTH_SHORT).show()
                        }
                        DevActionButton("Re-run First-Launch Onboarding Wizard") {
                            viewModel.updateHasCompletedOnboarding(false)
                        }
                        DevActionButton("Restore Default Advanced Visibility Set") {
                            viewModel.updateDevAdvancedVisibleSettings(UserPreferences.DEFAULT_ADVANCED_VISIBLE_SETTINGS)
                            Toast.makeText(context, "Advanced tier defaults restored", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DevActionButton(label: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, fontSize = 12.sp, color = Color.White)
    }
}
