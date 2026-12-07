package com.madhumangal.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.ai.GeminiApiService
import com.madhumangal.data.ModelCatalog
import com.madhumangal.data.SettingsMode
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.viewmodel.MainViewModel

@Composable
fun SettingsAiAndLanSection(
    viewModel: MainViewModel,
    userPreferences: UserPreferences,
    isHindi: Boolean
) {
    val context = LocalContext.current
    var showApiKey by remember { mutableStateOf(false) }
    var showLanToken by remember { mutableStateOf(false) }
    var lanUrlDraft by remember(userPreferences.lanEndpointUrl) { mutableStateOf(userPreferences.lanEndpointUrl) }
    var lanModelDraft by remember(userPreferences.lanModelName) { mutableStateOf(userPreferences.lanModelName) }
    var lanTokenDraft by remember { mutableStateOf("") }
    var isTestingLan by remember { mutableStateOf(false) }
    var lanHealthStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var showPairingDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.loadLanAuthToken { lanTokenDraft = it }
    }

    if (showPairingDialog) {
        ZeroFirewallPairingDialog(
            viewModel = viewModel,
            userPreferences = userPreferences,
            onTokenPaired = { newToken -> lanTokenDraft = newToken },
            onDismiss = { showPairingDialog = false }
        )
    }

    SettingsSectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            LanPcRoutingCard(
                lanUrlDraft = lanUrlDraft,
                onLanUrlChange = { lanUrlDraft = it },
                lanModelDraft = lanModelDraft,
                onLanModelChange = { lanModelDraft = it },
                lanTokenDraft = lanTokenDraft,
                onLanTokenChange = { lanTokenDraft = it },
                showLanToken = showLanToken,
                onToggleShowLanToken = { showLanToken = !showLanToken },
                isTestingLan = isTestingLan,
                lanHealthStatus = lanHealthStatus,
                routeOrder = userPreferences.llmRouteOrder,
                pairedPcSummary = userPreferences.pairedPcName.takeIf { it.isNotBlank() }?.let { "$it (${userPreferences.pairedPcId})" },
                onOpenPairing = { showPairingDialog = true },
                onSaveAndTest = {
                    isTestingLan = true
                    viewModel.updateLanModelName(lanModelDraft)
                    viewModel.testLanHealth(lanUrlDraft, lanTokenDraft) { ok, msg ->
                        isTestingLan = false
                        lanHealthStatus = ok to msg
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                }
            )

            SettingsOptionCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Key, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isHindi) "Gemini क्लाउड कुंजी (Tink Vault)" else "Gemini Key (Tink Vault)", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 12.sp)
                    }
                    SettingsBadge(
                        text = if (userPreferences.cloudApiKey.isNotBlank()) "Stored in Keystore" else "Not Set",
                        color = if (userPreferences.cloudApiKey.isNotBlank()) Color(0xFF10B981) else Color(0xFFF59E0B)
                    )
                }
                Text("Fast: ${GeminiApiService.DEFAULT_FAST_MODEL} • Deep Synthesis: ${GeminiApiService.DEFAULT_SYNTHESIS_MODEL}", fontSize = 10.sp, color = TextMuted)
                OutlinedTextField(
                    value = userPreferences.cloudApiKey,
                    onValueChange = { viewModel.updateCloudApiKey(it) },
                    label = { Text("Gemini Cloud API Key (Optional)", fontSize = 11.sp) },
                    placeholder = { Text("AIza... (encrypted in Android Keystore)", fontSize = 11.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(if (showApiKey) Icons.Default.Visibility else Icons.Default.VisibilityOff, contentDescription = "Toggle key", tint = TextMuted)
                        }
                    },
                    shape = RoundedCornerShape(8.dp)
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = userPreferences.googleAccountEmail,
                        onValueChange = { viewModel.updateGoogleAccount(it, it.isNotBlank()) },
                        label = { Text("Google Account (Optional)", fontSize = 10.sp) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp)
                    )
                    Button(
                        onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/app/apikey"))) },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                    ) { Text("Get Key", color = DarkBackground, fontWeight = FontWeight.Bold, fontSize = 11.sp) }
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                border = BorderStroke(1.dp, CardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Local On-Device LLM Plugin (Future)", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextPrimary)
                        Text("Status: Unavailable — waits for local weights runtime; router falls back to LAN PC or Gemini.", fontSize = 10.sp, color = TextMuted)
                    }
                    SettingsBadge(text = "Unavailable", color = ActiveRed)
                }
            }

            val visibleAiModels = remember(userPreferences.settingsMode, userPreferences.devAdvancedVisibleSettings, userPreferences.selectedAiModel) {
                when (userPreferences.settingsMode) {
                    SettingsMode.SMART -> ModelCatalog.AVAILABLE_AI_MODELS.filter {
                        it.id == UserPreferences.AI_MODEL_LOCAL_TINY || it.id == userPreferences.selectedAiModel
                    }
                    SettingsMode.ADVANCED -> ModelCatalog.AVAILABLE_AI_MODELS.filter {
                        it.id == userPreferences.selectedAiModel || userPreferences.devAdvancedVisibleSettings.contains("ai_${it.id}")
                    }
                    SettingsMode.DEVELOPER -> ModelCatalog.AVAILABLE_AI_MODELS
                }
            }

            visibleAiModels.forEach { model ->
                val isSelected = userPreferences.selectedAiModel == model.id
                val isReady = UserPreferences.isAiModelRequirementFulfilled(context, model.id, userPreferences.cloudApiKey, userPreferences.downloadedModels)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.surfaceVariant else SurfaceDark,
                    border = BorderStroke(1.dp, if (isSelected) AccentPurple else CardBorder),
                    modifier = Modifier.fillMaxWidth().clickable {
                        if (isReady) {
                            viewModel.updateAiModel(model.id)
                        } else {
                            Toast.makeText(context, "Enter Gemini API key above to activate ${model.name}", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        if (com.madhumangal.util.AppConstants.IS_DEV_FLAVOR && userPreferences.isDeveloperMode) {
                            DevModeVisibilityCheckbox(
                                settingKey = "ai_${model.id}",
                                isCurrentlyActive = isSelected,
                                isAdvancedVisible = userPreferences.devAdvancedVisibleSettings.contains("ai_${model.id}"),
                                onToggle = { viewModel.toggleDevAdvancedVisibleSetting("ai_${model.id}", it) }
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(model.name, fontWeight = FontWeight.Bold, color = if (isSelected) AccentPurple else TextPrimary, fontSize = 13.sp)
                                Spacer(modifier = Modifier.width(6.dp))
                                SettingsBadge(text = model.tag, color = AccentPurple)
                            }
                            Text(model.description, fontSize = 11.sp, color = TextMuted)
                        }
                        RadioButton(selected = isSelected && isReady, onClick = { if (isReady) viewModel.updateAiModel(model.id) }, colors = RadioButtonDefaults.colors(selectedColor = AccentPurple))
                    }
                }
            }

            SystemPromptCard(viewModel, userPreferences)
        }
    }
}

@Composable
private fun LanPcRoutingCard(
    lanUrlDraft: String, onLanUrlChange: (String) -> Unit,
    lanModelDraft: String, onLanModelChange: (String) -> Unit,
    lanTokenDraft: String, onLanTokenChange: (String) -> Unit,
    showLanToken: Boolean, onToggleShowLanToken: () -> Unit,
    isTestingLan: Boolean, lanHealthStatus: Pair<Boolean, String>?,
    routeOrder: String, pairedPcSummary: String?,
    onOpenPairing: () -> Unit, onSaveAndTest: () -> Unit
) {
    SettingsOptionCard(borderColor = PrimaryBlue.copy(alpha = 0.45f)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Computer, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("LAN PC OpenAI Server (Priority #1)", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 12.sp)
            }
            lanHealthStatus?.let { (ok, _) ->
                SettingsBadge(text = if (ok) "Healthy" else "Degraded", color = if (ok) Color(0xFF10B981) else Color(0xFFF59E0B))
            }
        }
        Text("Route Priority: $routeOrder (spools to outbox when LAN PC is offline)", fontSize = 10.sp, color = TextMuted)
        OutlinedTextField(
            value = lanUrlDraft, onValueChange = onLanUrlChange, singleLine = true, shape = RoundedCornerShape(8.dp),
            label = { Text("LAN Endpoint URL", fontSize = 11.sp) }, placeholder = { Text("http://192.168.1.50:11434", fontSize = 11.sp) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = lanModelDraft, onValueChange = onLanModelChange, singleLine = true, shape = RoundedCornerShape(8.dp),
            label = { Text("LAN Model ID", fontSize = 11.sp) }, placeholder = { Text("qwen2.5:7b", fontSize = 11.sp) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = lanTokenDraft, onValueChange = onLanTokenChange, singleLine = true, shape = RoundedCornerShape(8.dp),
            label = { Text("LAN Bearer Token (Tink Vault)", fontSize = 11.sp) }, placeholder = { Text("Optional bearer token", fontSize = 11.sp) },
            visualTransformation = if (showLanToken) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = onToggleShowLanToken) {
                    Icon(if (showLanToken) Icons.Default.Visibility else Icons.Default.VisibilityOff, contentDescription = "Toggle token", tint = TextMuted)
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = onSaveAndTest, enabled = !isTestingLan, shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue), modifier = Modifier.fillMaxWidth().height(36.dp)
        ) {
            if (isTestingLan) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = DarkBackground)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Testing /health...", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DarkBackground)
            } else {
                Icon(Icons.Default.CloudDone, contentDescription = null, tint = DarkBackground, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save & Test LAN /health", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DarkBackground)
            }
        }
        lanHealthStatus?.let { (ok, msg) -> Text(msg, fontSize = 10.sp, color = if (ok) Color(0xFF10B981) else Color(0xFFF59E0B)) }
        OutlinedButton(onClick = onOpenPairing, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().height(38.dp)) {
            Text(
                if (pairedPcSummary != null) "Pair with PC (Zero-Firewall) • $pairedPcSummary" else "Pair with PC (Zero-Firewall)",
                fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PrimaryBlue
            )
        }
    }
}

@Composable
private fun SystemPromptCard(viewModel: MainViewModel, userPreferences: UserPreferences) {
    val context = LocalContext.current
    var promptDraft by remember(userPreferences.customSystemPrompt) {
        mutableStateOf(userPreferences.customSystemPrompt.ifBlank { UserPreferences.DEFAULT_SYSTEM_PROMPT })
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF1E293B),
        border = BorderStroke(1.dp, Color(0xFF334155)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("🤖 Custom System Prompt & RAG", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = AccentPurple)
                SettingsBadge(text = if (userPreferences.customSystemPrompt.isBlank()) "Default" else "Customized", color = AccentPurple)
            }
            OutlinedTextField(
                value = promptDraft,
                onValueChange = { promptDraft = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                maxLines = 6,
                shape = RoundedCornerShape(8.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color(0xFF0F172A),
                    unfocusedContainerColor = Color(0xFF0F172A),
                    focusedBorderColor = AccentPurple,
                    unfocusedBorderColor = Color(0xFF334155),
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        viewModel.updateCustomSystemPrompt(promptDraft)
                        Toast.makeText(context, "System prompt saved!", Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPurple),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).height(34.dp)
                ) { Text("💾 Save Prompt", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White) }
                OutlinedButton(
                    onClick = {
                        promptDraft = UserPreferences.DEFAULT_SYSTEM_PROMPT
                        viewModel.updateCustomSystemPrompt(UserPreferences.DEFAULT_SYSTEM_PROMPT)
                        Toast.makeText(context, "Reset to default prompt", Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(34.dp)
                ) { Text("↺ Reset", fontSize = 11.sp, color = TextPrimary) }
            }
        }
    }
}
