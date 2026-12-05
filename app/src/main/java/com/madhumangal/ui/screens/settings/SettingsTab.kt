package com.madhumangal.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.madhumangal.data.ModelCatalog
import com.madhumangal.data.SettingsMode
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.releasenotes.ReleaseNotesRegistry
import com.madhumangal.ui.releasenotes.WhatsNewDialog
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
import com.madhumangal.util.AppConstants
import com.madhumangal.util.AppStorageManager
import com.madhumangal.util.AppStrings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SettingsTab(
    viewModel: MainViewModel,
    userPreferences: UserPreferences,
    listState: LazyListState = rememberLazyListState(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isHindi = userPreferences.appLanguage == "hi"
    val isAdvanced = userPreferences.isAdvancedOrDev
    val botName = userPreferences.customBotName.trim().ifBlank { "Madhumangal" }
    val isIgnoringBattery = viewModel.isIgnoringBatteryOptimizations(context)
    val storageMb by viewModel.audioStorageMb.collectAsState()
    val isExporting by viewModel.isExporting.collectAsState()
    val isSyncingFiles by viewModel.isSyncingFiles.collectAsState()
    val modelDownloadStates by viewModel.modelDownloadStates.collectAsState()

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

    val targetFolderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        uri?.let {
            val resolved = AppStorageManager.resolveTreeUriToPath(context, it)
            viewModel.updateBaseStorageSelection(resolved, it.toString())
            val label = resolved ?: it.lastPathSegment ?: "SAF folder"
            Toast.makeText(context, "Storage folder updated: $label", Toast.LENGTH_SHORT).show()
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
                showExportDialog = false
                pendingExportJson = null
                Toast.makeText(context, "💾 Settings saved to chosen file!", Toast.LENGTH_LONG).show()
            }.onFailure { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_SHORT).show() }
        }
    }
    val jsonImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            runCatching {
                context.contentResolver.openInputStream(it)?.use { s -> s.bufferedReader().readText() }
            }.getOrNull()?.takeIf { txt -> txt.isNotBlank() }?.let { content ->
                importJsonInput = content
                Toast.makeText(context, "Loaded JSON from file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize().background(DarkBackground),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "screen_title_header") {
            SettingsHeaderAndPersonalizationCard(
                botName = botName,
                userPreferences = userPreferences,
                isHindi = isHindi,
                onOpenWhatsNew = { showWhatsNewDialog = true },
                onTogglePersonalized = { viewModel.updatePersonalizedModeEnabled(it) },
                onResetAdaptations = {
                    viewModel.resetPersonalizedAdaptations { _, msg ->
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }

        stickyHeader(key = "header_section_0") {
            SettingsStickyHeader(
                title = if (isAdvanced) "0. General & System Settings" else (if (isHindi) "0. सामान्य एवं आवाज़ सेटिंग्स" else "0. General & Voice Settings"),
                summaryBadge = userPreferences.settingsMode.label,
                badgeColor = PrimaryBlue,
                icon = Icons.Default.Tune,
                isExpanded = viewModel.isSettingsGeneralExpanded,
                onToggle = { viewModel.isSettingsGeneralExpanded = !viewModel.isSettingsGeneralExpanded }
            )
        }
        if (viewModel.isSettingsGeneralExpanded) {
            item(key = "content_section_0") { SettingsGeneralSection(viewModel, userPreferences, isHindi) }
        }

        if (isAdvanced) {
            stickyHeader(key = "header_storage") {
                SettingsStickyHeader(
                    title = AppStrings.get("section_storage", isHindi),
                    summaryBadge = if (userPreferences.baseFolderPath.isNotBlank() || userPreferences.baseTreeUri.isNotBlank()) "Custom Path" else "Downloads",
                    badgeColor = PrimaryBlue,
                    icon = Icons.Default.Folder,
                    isExpanded = viewModel.isSettingsStorageExpanded,
                    onToggle = { viewModel.isSettingsStorageExpanded = !viewModel.isSettingsStorageExpanded }
                )
            }
            if (viewModel.isSettingsStorageExpanded) {
                item(key = "content_storage") {
                    SettingsStorageSection(viewModel, userPreferences, storageMb, isExporting, isSyncingFiles, { targetFolderPicker.launch(null) }, { sourceFolderPicker.launch(null) })
                }
            }
        }

        stickyHeader(key = "header_themes") {
            SettingsStickyHeader(
                title = if (isAdvanced) "2. Themes & Typography" else (if (isHindi) "1. थीम और रूप-रंग" else "1. Themes & Appearance"),
                summaryBadge = userPreferences.activeTheme.replace("_", " "),
                badgeColor = AccentPurple,
                icon = Icons.Default.Palette,
                isExpanded = viewModel.isSettingsThemesExpanded,
                onToggle = { viewModel.isSettingsThemesExpanded = !viewModel.isSettingsThemesExpanded }
            )
        }
        if (viewModel.isSettingsThemesExpanded) {
            item(key = "content_themes") { SettingsThemeAndAppearanceSection(viewModel, userPreferences, isHindi) { showCustomThemeDialog = true } }
        }

        if (isAdvanced) {
            stickyHeader(key = "header_audio") {
                SettingsStickyHeader(
                    title = AppStrings.get("section_audio", isHindi),
                    summaryBadge = "${userPreferences.sampleRate / 1000} kHz • ${userPreferences.bufferLengthSeconds}s",
                    badgeColor = Color(0xFFF59E0B),
                    icon = Icons.Default.GraphicEq,
                    isExpanded = viewModel.isSettingsAudioExpanded,
                    onToggle = { viewModel.isSettingsAudioExpanded = !viewModel.isSettingsAudioExpanded }
                )
            }
            if (viewModel.isSettingsAudioExpanded) {
                item(key = "content_audio") { SettingsAudioSection(viewModel, userPreferences, isIgnoringBattery, isHindi) }
            }

            stickyHeader(key = "header_stt") {
                val activeStt = ModelCatalog.AVAILABLE_STT_MODELS.find { it.id == userPreferences.selectedSttModel }
                SettingsStickyHeader(
                    title = AppStrings.get("section_stt", isHindi),
                    summaryBadge = activeStt?.name ?: "Vosk Hindi",
                    badgeColor = Color(0xFF10B981),
                    icon = Icons.Default.SmartToy,
                    isExpanded = viewModel.isSettingsSttExpanded,
                    onToggle = { viewModel.isSettingsSttExpanded = !viewModel.isSettingsSttExpanded }
                )
            }
            if (viewModel.isSettingsSttExpanded) {
                item(key = "content_stt") {
                    SettingsSttModelsSection(
                        viewModel = viewModel,
                        userPreferences = userPreferences,
                        modelDownloadStates = modelDownloadStates,
                        expandedSttSetupModelId = expandedSttSetupModelId,
                        onExpandedSttSetupChange = { expandedSttSetupModelId = it },
                        onOpenVoiceTraining = { showVoiceTrainingDialog = true },
                        onRequestDeleteModel = { modelToDelete = it },
                        onLaunchZipImport = { targetImportModelId = it; zipPickerLauncher.launch("application/zip") },
                        isHindi = isHindi
                    )
                }
            }

            stickyHeader(key = "header_ai") {
                SettingsStickyHeader(
                    title = AppStrings.get("section_ai", isHindi),
                    summaryBadge = userPreferences.selectedAiModel.replace("_", " "),
                    badgeColor = Color(0xFF06B6D4),
                    icon = Icons.Default.Psychology,
                    isExpanded = viewModel.isSettingsAiExpanded,
                    onToggle = { viewModel.isSettingsAiExpanded = !viewModel.isSettingsAiExpanded }
                )
            }
            if (viewModel.isSettingsAiExpanded) {
                item(key = "content_ai") { SettingsAiAndLanSection(viewModel, userPreferences, isHindi) }
            }

            stickyHeader(key = "header_backup") {
                SettingsStickyHeader(
                    title = AppStrings.get("section_backup", isHindi),
                    summaryBadge = "JSON Export / Import",
                    badgeColor = Color(0xFFF59E0B),
                    icon = Icons.Default.SettingsBackupRestore,
                    isExpanded = viewModel.isSettingsBackupExpanded,
                    onToggle = { viewModel.isSettingsBackupExpanded = !viewModel.isSettingsBackupExpanded }
                )
            }
            if (viewModel.isSettingsBackupExpanded) {
                item(key = "content_backup") {
                    SettingsBackupSection(
                        userPreferences = userPreferences,
                        isHindi = isHindi,
                        onOpenExportDialog = { showExportDialog = true },
                        onOpenImportDialog = { importJsonInput = viewModel.exportSettingsToJson(); showImportDialog = true },
                        onRequestFactoryReset = { showResetConfirmDialog = true }
                    )
                }
            }
        }

        item(key = "content_ideas") { SettingsIdeasSection(viewModel, userPreferences, isHindi) }
        item(key = "content_privacy_telemetry") { SettingsPrivacyTelemetrySection(viewModel, isHindi) }
        item(key = "content_support") { SettingsSupportSection(isHindi) }
        item(key = "bottom_spacer") { Spacer(modifier = Modifier.height(80.dp)) }
    }

    modelToDelete?.let { mid ->
        AlertDialog(
            onDismissRequest = { modelToDelete = null },
            title = { Text("🗑️ Delete Model?", fontWeight = FontWeight.Bold, color = TextPrimary) },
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
    if (showImportDialog) {
        SettingsImportDialog(viewModel, importJsonInput, { importJsonInput = it }, { jsonImportLauncher.launch("*/*") }) { showImportDialog = false }
    }
    if (showCustomThemeDialog) CustomThemeCreatorDialog(viewModel, isHindi) { showCustomThemeDialog = false }
    if (showResetConfirmDialog) SettingsFactoryResetDialog(viewModel, isHindi) { showResetConfirmDialog = false }
    if (showWhatsNewDialog) WhatsNewDialog(ReleaseNotesRegistry.getAllReleases(), showAllHistoryOption = false) { showWhatsNewDialog = false }
    if (showVoiceTrainingDialog) VoiceTrainingStudioDialog(userPreferences, viewModel, isHindi) { showVoiceTrainingDialog = false }
}

@Composable
private fun SettingsHeaderAndPersonalizationCard(
    botName: String,
    userPreferences: UserPreferences,
    isHindi: Boolean,
    onOpenWhatsNew: () -> Unit,
    onTogglePersonalized: (Boolean) -> Unit,
    onResetAdaptations: () -> Unit
) {
    val activeAccent = Color(0xFF10B981)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text(AppStrings.get("settings_title", isHindi), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                Text("$botName • ${userPreferences.operatingMode} Mode • v${AppConstants.APP_VERSION} (${AppConstants.DISTRIBUTION_FLAVOR})", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            Surface(shape = RoundedCornerShape(8.dp), color = PrimaryBlue.copy(alpha = 0.15f), border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.4f)), modifier = Modifier.clickable { onOpenWhatsNew() }) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Text("v${AppConstants.APP_VERSION}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PrimaryBlue)
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.Default.NewReleases, contentDescription = "Release Notes", tint = PrimaryBlue, modifier = Modifier.size(12.dp))
                }
            }
        }
        Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFF111824), border = BorderStroke(1.dp, Color(0xFF222F3E)), modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp).clickable { onTogglePersonalized(!userPreferences.isPersonalizedModeEnabled) }
                ) {
                    Checkbox(
                        checked = userPreferences.isPersonalizedModeEnabled,
                        onCheckedChange = onTogglePersonalized,
                        colors = CheckboxDefaults.colors(checkedColor = activeAccent, uncheckedColor = CardBorder)
                    )
                    Column {
                        Text(if (isHindi) "पर्सनलाइज़्ड मोड (Personalised)" else "Personalised Mode", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (userPreferences.isPersonalizedModeEnabled) activeAccent else TextPrimary)
                        Text(if (isHindi) "दैनिक सुरक्षित अनुकूलन (1-टैप रीसेट)" else "Bounded daily tuning with 1-tap baseline rollback", fontSize = 10.sp, color = TextMuted)
                    }
                }
                OutlinedButton(onClick = onResetAdaptations, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, ActiveRed.copy(alpha = 0.5f)), modifier = Modifier.defaultMinSize(minHeight = 44.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Default.RestartAlt, contentDescription = null, tint = ActiveRed, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset Log", fontSize = 11.sp, color = ActiveRed, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
