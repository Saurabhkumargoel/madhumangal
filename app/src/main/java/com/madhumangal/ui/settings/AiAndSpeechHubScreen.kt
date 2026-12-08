package com.madhumangal.ui.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.screens.SettingsAiAndLanSection
import com.madhumangal.ui.screens.SettingsOptionCard
import com.madhumangal.ui.screens.SettingsSttModelsSection
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.viewmodel.MainViewModel
import com.madhumangal.ui.viewmodel.ModelDownloadProgress

@OptIn(ExperimentalLayoutApi::class)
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
    val context = LocalContext.current
    val speakerProfiles by viewModel.speakerProfiles.collectAsState()
    val pendingLanJobCount by viewModel.pendingLanJobCount.collectAsState()
    val isFlushingLanJobs by viewModel.isFlushingLanJobs.collectAsState()
    var aliasDraft by remember { mutableStateOf("") }

    SettingsHubSubScreenScaffold(
        title = if (isHindi) "AI और स्पीच इंजन" else "AI & Speech Engines",
        subtitle = "Local/LAN/Gemini • STT Models • Wake Aliases & Voice",
        onBack = onBack
    ) {
        SettingsAiAndLanSection(viewModel, userPreferences, isHindi)

        SettingsOptionCard {
            Text("Wake Aliases & Voice Biasing", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
            Text("Persisted wake aliases recognized alongside '${userPreferences.customBotName.ifBlank { "Assistant" }}'.", fontSize = 11.sp, color = TextMuted)
            Spacer(modifier = Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = aliasDraft,
                    onValueChange = { aliasDraft = it },
                    label = { Text("Add Alias (Hindi / English)", fontSize = 11.sp) },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                Button(
                    onClick = {
                        if (aliasDraft.isNotBlank()) {
                            viewModel.addCustomWakeAlias(aliasDraft)
                            aliasDraft = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    Text("Add", fontSize = 12.sp, color = Color.White)
                }
            }
            if (userPreferences.customWakeAliases.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    userPreferences.customWakeAliases.forEach { alias ->
                        FilterChip(
                            selected = true,
                            onClick = { viewModel.removeCustomWakeAlias(alias) },
                            label = { Text("$alias ✕", fontSize = 11.sp) }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onOpenVoiceTraining,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Voice Studio (${speakerProfiles.size} speakers)", fontSize = 11.sp, color = Color.White)
                }
                OutlinedButton(
                    onClick = { viewModel.flushPendingLanJobs { _, msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() } },
                    enabled = !isFlushingLanJobs,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("LAN Queue ($pendingLanJobCount)", fontSize = 11.sp, color = PrimaryBlue)
                }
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
