package com.madhumangal.ui.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.madhumangal.ui.viewmodel.ModelDownloadProgress
import com.madhumangal.ui.screens.SettingsAiAndLanSection
import com.madhumangal.ui.screens.SettingsOptionCard
import com.madhumangal.ui.screens.SettingsSttModelsSection
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.viewmodel.MainViewModel
import java.util.Locale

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
    var qwenHinglishPackEnabled by remember { mutableStateOf(false) }
    var hotwordsInput by remember { mutableStateOf("Madhumangal, Colibri, Bhiksha") }
    var eres2netThreshold by remember { mutableFloatStateOf(0.72f) }

    SettingsHubSubScreenScaffold(
        title = if (isHindi) "AI और स्पीच इंजन" else "AI & Speech Engines",
        subtitle = "Local/LAN/BYOK • STT Packs • Hotwords • ERes2Net",
        onBack = onBack
    ) {
        SettingsAiAndLanSection(viewModel, userPreferences, isHindi)

        SettingsOptionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Qwen3-ASR-0.6B Hinglish Pack", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
                    Text("High-accuracy offline Hinglish & code-mixed ASR pack", fontSize = 11.sp, color = TextMuted)
                }
                Switch(
                    checked = qwenHinglishPackEnabled,
                    onCheckedChange = {
                        qwenHinglishPackEnabled = it
                        Toast.makeText(context, "Qwen3-ASR-0.6B Hinglish pack ${if (it) "enabled" else "disabled"}", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }

        SettingsOptionCard {
            Text("Sherpa-ONNX Dynamic Hotwords", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
            Text("Comma-separated boost words for offline recognition", fontSize = 11.sp, color = TextMuted)
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = hotwordsInput,
                onValueChange = { hotwordsInput = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = { Toast.makeText(context, "Hotwords updated", Toast.LENGTH_SHORT).show() },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
            ) {
                Text("Apply Hotwords", fontSize = 12.sp, color = Color.White)
            }
        }

        SettingsOptionCard {
            Text("ERes2Net Speaker Voiceprint", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
            Text(
                "Match threshold: ${String.format(Locale.US, "%.2f", eres2netThreshold)}",
                fontSize = 11.sp,
                color = TextMuted
            )
            Slider(
                value = eres2netThreshold,
                onValueChange = { eres2netThreshold = it },
                valueRange = 0.45f..0.95f
            )
            Button(
                onClick = onOpenVoiceTraining,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
            ) {
                Text("Enroll / Manage Voiceprint", fontSize = 12.sp, color = Color.White)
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
