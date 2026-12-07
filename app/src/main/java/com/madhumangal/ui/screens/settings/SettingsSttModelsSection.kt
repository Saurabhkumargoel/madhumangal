package com.madhumangal.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.ModelCatalog
import com.madhumangal.data.SettingsMode
import com.madhumangal.data.SttModelOption
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.components.ErrorSeverityClassifier
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary
import com.madhumangal.ui.viewmodel.MainViewModel
import com.madhumangal.ui.viewmodel.ModelDownloadProgress
import com.madhumangal.ui.viewmodel.ModelDownloadStatus

@Composable
fun SettingsSttModelsSection(
    viewModel: MainViewModel,
    userPreferences: UserPreferences,
    modelDownloadStates: Map<String, ModelDownloadProgress>,
    expandedSttSetupModelId: String?,
    onExpandedSttSetupChange: (String?) -> Unit,
    onOpenVoiceTraining: () -> Unit,
    onRequestDeleteModel: (String) -> Unit,
    onLaunchZipImport: (String) -> Unit,
    isHindi: Boolean
) {
    val context = LocalContext.current
    val botName = userPreferences.customBotName.trim().ifBlank { "Assistant" }

    SettingsSectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsOptionCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Psychology, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isHindi) "कस्टम बॉट नाम व वॉयस ट्रेनिंग" else "Custom Bot Name & Voice Training", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
                    }
                    SettingsBadge(text = "${userPreferences.customWakeAliases.size} aliases", color = AccentPurple)
                }
                Text(
                    text = if (isHindi) "वेक वर्ड (डिफ़ॉल्ट: $botName) बदलें और वॉयस स्टूडियो से अपनी आवाज़ पर प्रशिक्षित करें।"
                    else "Customize your wake word (current: $botName) and capture acoustic aliases.",
                    fontSize = 11.sp,
                    color = TextMuted
                )
                OutlinedTextField(
                    value = userPreferences.customBotName,
                    onValueChange = { viewModel.updateCustomBotName(it) },
                    label = { Text(if (isHindi) "बॉट का नाम (वेक वर्ड)" else "Custom Bot Name (Wake Word)", fontSize = 11.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp)
                )
                Button(
                    onClick = onOpenVoiceTraining,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPurple),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isHindi) "🎙️ वॉयस मॉडल ट्रेनिंग स्टूडियो खोलें" else "🎙️ Open Voice Training Studio", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White)
                }
            }

            SettingsOptionCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Language, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isHindi) "पहचान भाषा (Live Speech Language)" else "Live Speech Language", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = TextPrimary)
                    }
                    SettingsBadge(text = if (userPreferences.selectedLanguage == "en-IN") "English (IN)" else "Hinglish", color = PrimaryBlue)
                }
                SettingsChipRow(
                    options = listOf(
                        Triple("hi-IN", if (isHindi) "🇮🇳 हाइब्रिड (Hinglish)" else "🇮🇳 Hinglish Hybrid", PrimaryBlue),
                        Triple("en-IN", "🇮🇳 Indian English", PrimaryBlue)
                    ),
                    selected = if (userPreferences.selectedLanguage == "en-IN") "en-IN" else "hi-IN",
                    onSelect = { viewModel.updateLanguage(it) }
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = PrimaryBlue.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isHindi) "Google ऑफ़लाइन भाषा डाउनलोड" else "Google Speech Offline Languages", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = PrimaryBlue)
                    }
                    Text(
                        text = if (isHindi) "Google वॉयस टाइपिंग सेटिंग्स में हिन्दी व English ऑफ़लाइन पैक डाउनलोड करें।"
                        else "Download Hindi & English offline voice packs in Google settings for fast hybrid recognition.",
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                    Button(
                        onClick = { openGoogleVoiceLanguageSettings(context) },
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().height(36.dp)
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isHindi) "📥 Google ऑफ़लाइन भाषा सेटिंग्स खोलें" else "📥 Open Google Offline Language Settings", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }

            val visibleSttModels = remember(userPreferences.settingsMode, userPreferences.devAdvancedVisibleSettings, userPreferences.selectedSttModel) {
                when (userPreferences.settingsMode) {
                    SettingsMode.SMART -> ModelCatalog.AVAILABLE_STT_MODELS.filter {
                        it.id in listOf(UserPreferences.STT_MODEL_GOOGLE_SPEECH, UserPreferences.STT_MODEL_VOSK_HINDI) || it.id == userPreferences.selectedSttModel
                    }
                    SettingsMode.ADVANCED -> ModelCatalog.AVAILABLE_STT_MODELS.filter {
                        it.id == userPreferences.selectedSttModel || userPreferences.devAdvancedVisibleSettings.contains("stt_${it.id}")
                    }
                    SettingsMode.DEVELOPER -> ModelCatalog.AVAILABLE_STT_MODELS
                }
            }

            visibleSttModels.forEach { model ->
                SttModelCard(
                    model = model,
                    viewModel = viewModel,
                    userPreferences = userPreferences,
                    downloadProgress = modelDownloadStates[model.id],
                    isSetupExpandedOverride = expandedSttSetupModelId == model.id,
                    onToggleSetupExpand = {
                        onExpandedSttSetupChange(if (expandedSttSetupModelId == model.id) null else model.id)
                    },
                    onRequestDelete = { onRequestDeleteModel(model.id) },
                    onLaunchZipImport = { onLaunchZipImport(model.id) },
                    isHindi = isHindi
                )
            }
        }
    }
}

@Composable
private fun SttModelCard(
    model: SttModelOption,
    viewModel: MainViewModel,
    userPreferences: UserPreferences,
    downloadProgress: ModelDownloadProgress?,
    isSetupExpandedOverride: Boolean,
    onToggleSetupExpand: () -> Unit,
    onRequestDelete: () -> Unit,
    onLaunchZipImport: () -> Unit,
    isHindi: Boolean
) {
    val context = LocalContext.current
    val isSelected = userPreferences.selectedSttModel == model.id
    val isDownloaded = UserPreferences.isSttModelRequirementFulfilled(context, model.id, userPreferences.cloudApiKey, userPreferences.downloadedModels)
    val isDownloadingOrPaused = downloadProgress?.status in listOf(ModelDownloadStatus.DOWNLOADING, ModelDownloadStatus.PAUSED, ModelDownloadStatus.EXTRACTING)
    val isSetupExpanded = isSetupExpandedOverride || isDownloadingOrPaused

    val onClick = {
        if (isDownloaded) {
            viewModel.updateSttModel(model.id)
            Toast.makeText(context, "Selected: ${model.name}", Toast.LENGTH_SHORT).show()
        } else {
            onToggleSetupExpand()
            Toast.makeText(context, "⚠️ ${model.name} is not ready yet. Configure or download below.", Toast.LENGTH_SHORT).show()
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) MaterialTheme.colorScheme.surfaceVariant else SurfaceDark,
        border = BorderStroke(1.dp, if (isSelected) PrimaryBlue else CardBorder),
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                if (com.madhumangal.util.AppConstants.IS_DEV_FLAVOR && userPreferences.isDeveloperMode) {
                    DevModeVisibilityCheckbox(
                        settingKey = "stt_${model.id}",
                        isCurrentlyActive = isSelected,
                        isAdvancedVisible = userPreferences.devAdvancedVisibleSettings.contains("stt_${model.id}"),
                        onToggle = { viewModel.toggleDevAdvancedVisibleSetting("stt_${model.id}", it) }
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(model.name, fontWeight = FontWeight.Bold, color = if (isSelected) PrimaryBlue else TextPrimary, fontSize = 13.sp)
                        Spacer(modifier = Modifier.width(6.dp))
                        SettingsBadge(text = model.tag, color = PrimaryBlue)
                        if (!isDownloaded && downloadProgress?.status == ModelDownloadStatus.ERROR) {
                            Spacer(modifier = Modifier.width(6.dp))
                            SettingsBadge(text = "Failed", color = ErrorSeverityClassifier.ErrorRed)
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(model.description, fontSize = 11.sp, color = TextMuted)
                }
                RadioButton(selected = isSelected && isDownloaded, onClick = onClick, colors = RadioButtonDefaults.colors(selectedColor = PrimaryBlue))
            }

            if (model.id == UserPreferences.STT_MODEL_GOOGLE_SPEECH && isSelected) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { openGoogleVoiceLanguageSettings(context) },
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, PrimaryBlue),
                    modifier = Modifier.fillMaxWidth().height(32.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(if (isHindi) "📥 ऑफ़लाइन भाषा पैक डाउनलोड करें" else "📥 Download Offline Language Packs", fontSize = 11.sp, color = PrimaryBlue, fontWeight = FontWeight.SemiBold)
                }
            }

            val isOfflineZip = model.id in listOf(UserPreferences.STT_MODEL_VOSK_HINDI, UserPreferences.STT_MODEL_VOSK_HINDI_LARGE, UserPreferences.STT_MODEL_VOSK_EN_IN)
            if (isOfflineZip) {
                if (isDownloaded) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        SettingsBadge(text = "✅ Downloaded & Ready (${model.sizeText})", color = Color(0xFF10B981))
                        OutlinedButton(onClick = onRequestDelete, shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp), modifier = Modifier.height(28.dp)) {
                            Text("Delete", fontSize = 10.sp, color = ActiveRed)
                        }
                    }
                } else if (isSetupExpanded || isSelected) {
                    Spacer(modifier = Modifier.height(8.dp))
                    ModelDownloadControls(
                        modelId = model.id,
                        sizeText = model.sizeText,
                        downloadProgress = downloadProgress,
                        onStartDownload = {
                            viewModel.startOrResumeModelDownload(model.id) { success ->
                                if (success) viewModel.updateSttModel(model.id)
                                Toast.makeText(context, if (success) "✅ ${model.name} installed!" else "❌ Download failed.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onPauseDownload = { viewModel.pauseModelDownload(model.id) },
                        onResumeDownload = {
                            viewModel.startOrResumeModelDownload(model.id) { success ->
                                if (success) viewModel.updateSttModel(model.id)
                            }
                        },
                        onCancelDownload = { viewModel.cancelModelDownload(model.id) },
                        onImportManual = onLaunchZipImport,
                        accentColor = PrimaryBlue
                    )
                }
            }
        }
    }
}
