package com.madhumangal.ui.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.screens.SettingsAiAndLanSection
import com.madhumangal.ui.screens.SettingsOptionCard
import com.madhumangal.ui.screens.SettingsSttModelsSection
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.viewmodel.MainViewModel
import com.madhumangal.ui.viewmodel.ModelDownloadProgress

@Composable
fun AiAndSpeechHubScreen(
    viewModel: MainViewModel,
    userPreferences: UserPreferences,
    modelDownloadStates: Map<String, ModelDownloadProgress>,
    expandedSttSetupModelId: String?,
    onExpandedSttSetupChange: (String?) -> Unit,
    onOpenVoiceTraining: () -> Unit,
    onRequestDeleteModel: (String) -> Unit,
    onLaunchZipImport: (String) -> Unit,
    isHindi: Boolean,
    onBack: () -> Unit
) {
    val speakerProfiles by viewModel.speakerProfiles.collectAsState()

    SettingsHubSubScreenScaffold(
        title = if (isHindi) "AI और स्पीच इंजन" else "AI & Speech Engines",
        subtitle = "Local/LAN/Gemini • STT Models • Voice Studio",
        onBack = onBack
    ) {
        SettingsAiAndLanSection(viewModel, userPreferences, isHindi)

        SettingsOptionCard {
            Text("Voice Studio & Speaker Profiles", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
            Text("Enroll speaker voiceprints for '${userPreferences.customBotName.ifBlank { "Assistant" }}' diarization (${speakerProfiles.size} enrolled).", fontSize = 11.sp, color = TextMuted)
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = onOpenVoiceTraining,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Open Voice Studio (${speakerProfiles.size} speakers)", fontSize = 12.sp, color = Color.White)
            }
        }

        SettingsSttModelsSection(
            viewModel = viewModel,
            userPreferences = userPreferences,
            modelDownloadStates = modelDownloadStates,
            expandedSttSetupModelId = expandedSttSetupModelId,
            onExpandedSttSetupChange = onExpandedSttSetupChange,
            onOpenVoiceTraining = onOpenVoiceTraining,
            onRequestDeleteModel = onRequestDeleteModel,
            onLaunchZipImport = onLaunchZipImport,
            isHindi = isHindi
        )
    }
}
