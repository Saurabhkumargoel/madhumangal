package com.madhumangal.ui.settings

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assistant
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.ModelCatalog
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.releasenotes.ReleaseNotesRegistry
import com.madhumangal.ui.releasenotes.WhatsNewDialog
import com.madhumangal.ui.screens.CustomThemeCreatorDialog
import com.madhumangal.ui.screens.SettingsExportDialog
import com.madhumangal.ui.screens.SettingsFactoryResetDialog
import com.madhumangal.ui.screens.SettingsImportDialog
import com.madhumangal.ui.screens.VoiceTrainingStudioDialog
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary
import com.madhumangal.ui.viewmodel.MainViewModel
import com.madhumangal.util.AppConstants
import com.madhumangal.util.AppStorageManager
import com.madhumangal.util.AppStrings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsTab(
    viewModel: MainViewModel,
    userPreferences: UserPreferences,
    listState: LazyListState = rememberLazyListState(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isHindi = userPreferences.appLanguage == "hi"
    val botName = userPreferences.customBotName.trim().ifBlank { "Madhumangal" }
    val isIgnoringBattery = viewModel.isIgnoringBatteryOptimizations(context)
    val storageMb by viewModel.audioStorageMb.collectAsState()
    val isExporting by viewModel.isExporting.collectAsState()
    val isSyncingFiles by viewModel.isSyncingFiles.collectAsState()
    val modelDownloadStates by viewModel.modelDownloadStates.collectAsState()

    var activeHub by remember { mutableStateOf<SettingsHubId?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var expandedSttSetupModelId by remember { mutableStateOf<String?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJsonInput by remember { mutableStateOf("") }
    var showCustomThemeDialog by remember { mutableStateOf(false) }
    var showWhatsNewDialog by remember { mutableStateOf(false) }
    var showVoiceTrainingDialog by remember { mutableStateOf(false) }
    var showResetConfirmDialog by remember { mutableStateOf(false) }
    var modelToDelete by remember { mutableStateOf<String?>(null) }
    var targetImportModelId by remember { mutableStateOf<String?>(null) }
    var pendingExportJson by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = activeHub != null) { activeHub = null }

    val targetFolderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        uri?.let {
            val resolved = AppStorageManager.resolveTreeUriToPath(context, it)
            viewModel.updateBaseStorageSelection(resolved, it.toString())
            Toast.makeText(context, "Storage folder updated", Toast.LENGTH_SHORT).show()
        }
    }
    val sourceFolderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        uri?.let {
            val resolved = AppStorageManager.resolveTreeUriToPath(context, it)
            if (!resolved.isNullOrBlank()) viewModel.updateLastExportSourcePath(resolved)
        }
    }
    val zipPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null && targetImportModelId != null) {
            viewModel.importModelZipFromUri(uri, targetImportModelId!!) { _, msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
        }
    }
    val jsonExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null && pendingExportJson != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(pendingExportJson!!.toByteArray(Charsets.UTF_8)) }
                showExportDialog = false; pendingExportJson = null
                Toast.makeText(context, "Settings saved to chosen file", Toast.LENGTH_LONG).show()
            }.onFailure { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_SHORT).show() }
        }
    }
    val jsonImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            runCatching { context.contentResolver.openInputStream(it)?.use { s -> s.bufferedReader().readText() } }
                .getOrNull()?.takeIf { txt -> txt.isNotBlank() }?.let { content ->
                    importJsonInput = content
                    Toast.makeText(context, "Loaded JSON from file", Toast.LENGTH_SHORT).show()
                }
        }
    }

    val activeSttName = ModelCatalog.AVAILABLE_STT_MODELS.find { it.id == userPreferences.selectedSttModel }?.name ?: "Vosk Hindi"
    val visibleHubIds = remember(userPreferences.settingsMode) {
        SettingsTierRegistry.hubsForMode(userPreferences.settingsMode).toSet()
    }
    val hubs = remember(userPreferences, activeSttName, isIgnoringBattery, storageMb, isHindi, visibleHubIds) {
        listOf(
            SettingsHubDescriptor(
                id = SettingsHubId.LANGUAGE_VOICE,
                title = if (isHindi) "1. भाषा, थीम और आवाज़" else "1. Language, Theme & Voice",
                statusSubtitle = if (userPreferences.settingsMode == com.madhumangal.data.SettingsMode.SMART) {
                    "${userPreferences.appLanguage.uppercase()} • Auto-speak ${if (userPreferences.autoSpeakEnabled) "On" else "Off"} • ${userPreferences.ttsSpeed}x TTS"
                } else {
                    "${userPreferences.activeTheme.replace("_", " ")} • ${userPreferences.ttsSpeed}x TTS • Tabs"
                },
                icon = Icons.Default.RecordVoiceOver,
                accentColor = PrimaryBlue,
                keywords = listOf("language", "hinglish", "tts", "voice", "auto-speak", "theme", "font", "home", "foreground")
            ),
            SettingsHubDescriptor(
                id = SettingsHubId.ASSISTANT_SCAN,
                title = if (isHindi) "2. असिस्टेंट और पेयरिंग स्कैन" else if (userPreferences.settingsMode == com.madhumangal.data.SettingsMode.SMART) "2. Assistant & Bubble" else "2. Assistant, Capture & QR Pairing",
                statusSubtitle = if (userPreferences.settingsMode == com.madhumangal.data.SettingsMode.SMART) {
                    "ASSIST shortcut • Floating bubble quick toggles"
                } else {
                    "ASSIST • ${userPreferences.screenCaptureDefaultMode} capture • Zero-Firewall QR"
                },
                icon = Icons.Default.Assistant,
                accentColor = AccentPurple,
                keywords = listOf("assist", "assistant", "bubble", "overlay", "qr", "zxing", "ocr", "scan", "pair", "wake", "capture")
            ),
            SettingsHubDescriptor(
                id = SettingsHubId.AI_SPEECH,
                title = if (isHindi) "3. AI और स्पीच इंजन" else "3. AI & Speech Engines",
                statusSubtitle = "${userPreferences.selectedAiModel.replace("_", " ")} • $activeSttName",
                icon = Icons.Default.Psychology,
                accentColor = Color(0xFF10B981),
                keywords = listOf("ai", "llm", "lan", "byok", "gemini", "stt", "vosk", "hotwords", "voiceprint", "prompt")
            ),
            SettingsHubDescriptor(
                id = SettingsHubId.PLUGINS_AUTOMATION,
                title = if (isHindi) "4. प्लगइन और ऑटोमेशन" else "4. Plugins & Automation",
                statusSubtitle = "Plugins Health • LAN Outbox • Ideas",
                icon = Icons.Default.Extension,
                accentColor = Color(0xFF06B6D4),
                keywords = listOf("plugin", "alarm", "calendar", "geofence", "bridge", "ideas", "outbox", "automation")
            ),
            SettingsHubDescriptor(
                id = SettingsHubId.PRIVACY_PERMISSIONS,
                title = if (isHindi) "5. प्राइवेसी, अनुमतियाँ और डेटा" else if (userPreferences.settingsMode == com.madhumangal.data.SettingsMode.SMART) "3. Permissions & Privacy" else "5. Privacy, Permissions & Data",
                statusSubtitle = "${if (isIgnoringBattery) "Battery OK" else "Battery Fix"} • Mic & Overlay • Auto-Delete",
                icon = Icons.Default.Security,
                accentColor = Color(0xFFF59E0B),
                keywords = listOf("privacy", "permission", "mic", "notification", "overlay", "battery", "telemetry", "dataset")
            ),
            SettingsHubDescriptor(
                id = SettingsHubId.ADVANCED_ABOUT,
                title = if (isHindi) "6. एडवांस्ड, डेव टूल्स और बैकअप" else if (userPreferences.settingsMode == com.madhumangal.data.SettingsMode.DEVELOPER) "6. Advanced, Dev Diagnostics & Backup" else "6. Advanced, Audio & Backup",
                statusSubtitle = "v${AppConstants.APP_VERSION} • Audio/VAD • Tabs • Storage (${String.format(Locale.US, "%.1f", storageMb)} MB)",
                icon = Icons.Default.Tune,
                accentColor = Color(0xFFEC4899),
                keywords = listOf("advanced", "audio", "vad", "noise", "tabs", "reorder", "calendar", "backup", "restore", "support", "feedback", "suggestions", "about", "developer", "dev", "shizuku", "logs")
            )
        ).filter { it.id in visibleHubIds }
    }

    val filteredHubs = remember(hubs, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) hubs
        else hubs.filter { hub ->
            hub.title.lowercase(Locale.ROOT).contains(q) ||
                hub.statusSubtitle.lowercase(Locale.ROOT).contains(q) ||
                hub.keywords.any { it.contains(q) }
        }
    }

    Surface(modifier = modifier.fillMaxSize(), color = DarkBackground) {
        when (activeHub) {
            SettingsHubId.LANGUAGE_VOICE -> LanguageAndVoiceHubScreen(
                viewModel = viewModel,
                userPreferences = userPreferences,
                isHindi = isHindi,
                onOpenCustomThemeDialog = { showCustomThemeDialog = true },
                onBack = { activeHub = null }
            )
            SettingsHubId.ASSISTANT_SCAN -> AssistantAndScanHubScreen(
                viewModel = viewModel,
                userPreferences = userPreferences,
                isHindi = isHindi,
                onBack = { activeHub = null }
            )
            SettingsHubId.AI_SPEECH -> AiAndSpeechHubScreen(
                viewModel = viewModel,
                userPreferences = userPreferences,
                modelDownloadStates = modelDownloadStates,
                expandedSttSetupModelId = expandedSttSetupModelId,
                onExpandedSttSetupChange = { expandedSttSetupModelId = it },
                onOpenVoiceTraining = { showVoiceTrainingDialog = true },
                onRequestDeleteModel = { modelToDelete = it },
                onLaunchZipImport = { targetImportModelId = it; zipPickerLauncher.launch("application/zip") },
                isHindi = isHindi,
                onBack = { activeHub = null }
            )
            SettingsHubId.PLUGINS_AUTOMATION -> PluginsAndAutomationHubScreen(
                viewModel = viewModel,
                userPreferences = userPreferences,
                isHindi = isHindi,
                onBack = { activeHub = null }
            )
            SettingsHubId.PRIVACY_PERMISSIONS -> PrivacyPermissionsHubScreen(
                viewModel = viewModel,
                userPreferences = userPreferences,
                isIgnoringBattery = isIgnoringBattery,
                isHindi = isHindi,
                onBack = { activeHub = null }
            )
            SettingsHubId.ADVANCED_ABOUT -> AdvancedSupportAboutHubScreen(
                viewModel = viewModel,
                userPreferences = userPreferences,
                storageMb = storageMb,
                isExporting = isExporting,
                isSyncingFiles = isSyncingFiles,
                isIgnoringBattery = isIgnoringBattery,
                isHindi = isHindi,
                onPickTargetFolder = { targetFolderPicker.launch(null) },
                onPickSourceFolder = { sourceFolderPicker.launch(null) },
                onOpenExportDialog = { showExportDialog = true },
                onOpenImportDialog = { importJsonInput = viewModel.exportSettingsToJson(); showImportDialog = true },
                onRequestFactoryReset = { showResetConfirmDialog = true },
                onBack = { activeHub = null }
            )
            null -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(key = "header") {
                        SettingsOverviewHeader(
                            botName = botName,
                            userPreferences = userPreferences,
                            isHindi = isHindi,
                            onOpenWhatsNew = { showWhatsNewDialog = true },
                            onTogglePersonalized = { viewModel.updatePersonalizedModeEnabled(it) },
                            onResetAdaptations = {
                                viewModel.resetPersonalizedAdaptations { _, msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                            }
                        )
                    }
                    item(key = "mode_selector") {
                        SettingsModeSelectorCard(viewModel = viewModel, userPreferences = userPreferences, isHindi = isHindi)
                    }
                    item(key = "search_bar") {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(if (isHindi) "सेटिंग्स खोजें..." else "Search settings hubs...", fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    items(filteredHubs, key = { it.id.name }) { hub ->
                        SettingsHubCard(hub = hub, onClick = { activeHub = hub.id })
                    }
                    item(key = "bottom_spacer") { Spacer(modifier = Modifier.height(80.dp)) }
                }
            }
        }
    }

    modelToDelete?.let { mid ->
        AlertDialog(
            onDismissRequest = { modelToDelete = null },
            title = { Text("Delete Model?", fontWeight = FontWeight.Bold, color = TextPrimary) },
            text = { Text("Delete '$mid' from storage? You can re-download it later.", color = TextSecondary) },
            confirmButton = { Button(onClick = { viewModel.deleteModel(mid); modelToDelete = null }, colors = ButtonDefaults.buttonColors(containerColor = ActiveRed)) { Text("Delete", color = Color.White) } },
            dismissButton = { TextButton(onClick = { modelToDelete = null }) { Text(AppStrings.get("cancel", isHindi), color = TextMuted) } },
            containerColor = SurfaceDark
        )
    }
    if (showExportDialog) {
        SettingsExportDialog(viewModel, userPreferences, { json ->
            pendingExportJson = json
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            jsonExportLauncher.launch("madhumangal_settings_backup_$stamp.json")
        }) { showExportDialog = false }
    }
    if (showImportDialog) SettingsImportDialog(viewModel, importJsonInput, { importJsonInput = it }, { jsonImportLauncher.launch("*/*") }) { showImportDialog = false }
    if (showCustomThemeDialog) CustomThemeCreatorDialog(viewModel, isHindi) { showCustomThemeDialog = false }
    if (showResetConfirmDialog) SettingsFactoryResetDialog(viewModel, isHindi) { showResetConfirmDialog = false }
    if (showWhatsNewDialog) WhatsNewDialog(ReleaseNotesRegistry.getAllReleases(), showAllHistoryOption = false) { showWhatsNewDialog = false }
    if (showVoiceTrainingDialog) VoiceTrainingStudioDialog(userPreferences, viewModel, isHindi) { showVoiceTrainingDialog = false }
}
