package com.madhumangal.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.madhumangal.plugins.action.botbridge.BotBridgeActionPlugin
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.viewmodel.MainViewModel

@Composable
fun SettingsIdeasSection(
    viewModel: MainViewModel,
    userPreferences: UserPreferences,
    isHindi: Boolean
) {
    val context = LocalContext.current
    val bridgeStatus by viewModel.botBridgeStatus.collectAsState()
    val learnedCount by viewModel.learnedBotCommandCount.collectAsState()
    var isExpanded by remember { mutableStateOf(false) }

    val isBotPluginEnabled = BotBridgeActionPlugin.PLUGIN_ID !in userPreferences.disabledPluginIds
    val emerald = Color(0xFF10B981)
    val amber = Color(0xFFF59E0B)
    val isConnected = bridgeStatus == "Connected"

    LaunchedEffect(isExpanded) {
        if (isExpanded) viewModel.refreshBotBridgeStatus()
    }

    CollapsibleSettingsSection(
        title = if (isHindi) "नए आइडिया और बॉट ब्रिज" else "New Idea & Bot Bridge",
        summaryBadge = when {
            !isBotPluginEnabled -> "Bridge Off"
            isConnected -> "Bridge Ready"
            else -> "Standby"
        },
        badgeColor = if (isConnected && isBotPluginEnabled) emerald else amber,
        icon = Icons.Default.Lightbulb,
        isExpanded = isExpanded,
        onToggle = { isExpanded = !isExpanded }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsOptionCard(borderColor = if (isConnected) emerald.copy(alpha = 0.45f) else PrimaryBlue.copy(alpha = 0.35f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = if (isHindi) "बॉट-कमांड ब्रिज प्लगइन" else "Bot-Command Bridge Plugin",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Status: $bridgeStatus • $learnedCount learned command(s)",
                            fontSize = 10.sp,
                            color = if (isConnected) emerald else TextMuted
                        )
                    }
                    Switch(
                        checked = isBotPluginEnabled,
                        onCheckedChange = { viewModel.togglePluginEnabled(BotBridgeActionPlugin.PLUGIN_ID, it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = DarkBackground, checkedTrackColor = emerald)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.refreshBotBridgeStatus() },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Check Bridge", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PrimaryBlue)
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.syncBotCommands { _, msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = isBotPluginEnabled,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp)
                    ) {
                        Icon(Icons.Default.Sync, contentDescription = null, tint = emerald, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Learn Commands", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = emerald)
                    }
                }
            }

            IdeaSettingGroup(
                label = if (isHindi) "आइडिया कैप्चर मोड" else "Idea Capture Mode",
                options = listOf(
                    Triple(UserPreferences.IDEA_CAPTURE_OFF, "Off", amber),
                    Triple(UserPreferences.IDEA_CAPTURE_EXPLICIT, "Explicit Voice", emerald),
                    Triple(UserPreferences.IDEA_CAPTURE_PASSIVE, "Passive + Voice", PrimaryBlue)
                ),
                selected = userPreferences.ideaCaptureMode,
                onSelect = { viewModel.updateIdeaCaptureMode(it) }
            )

            IdeaSettingGroup(
                label = if (isHindi) "स्टार्टिंग इंजन" else "Starting Engine",
                options = listOf(
                    Triple(UserPreferences.IDEA_ENGINE_ANTIGRAVITY, "Antigravity LAN", PrimaryBlue),
                    Triple(UserPreferences.IDEA_ENGINE_LOCAL_LLM, "Local PC LLM", emerald),
                    Triple(UserPreferences.IDEA_ENGINE_DRAFT_ONLY, "Draft Only", amber)
                ),
                selected = userPreferences.ideaStartingEngine,
                onSelect = { viewModel.updateIdeaStartingEngine(it) }
            )

            IdeaSettingGroup(
                label = if (isHindi) "लक्ष्य फ़ोल्डर" else "Target Folder",
                options = listOf(
                    Triple(UserPreferences.IDEA_FOLDER_IDEAS, "madhu/ideas/", PrimaryBlue),
                    Triple(UserPreferences.IDEA_FOLDER_PROMOTED, "madhu/", emerald)
                ),
                selected = userPreferences.ideaTargetFolder,
                onSelect = { viewModel.updateIdeaTargetFolder(it) }
            )

            IdeaSettingGroup(
                label = if (isHindi) "क्रिएशन गेट" else "Creation Gate",
                options = listOf(
                    Triple(UserPreferences.IDEA_GATE_CONFIRM, "Confirm First", emerald),
                    Triple(UserPreferences.IDEA_GATE_SCAFFOLD, "Scaffold Only", PrimaryBlue),
                    Triple(UserPreferences.IDEA_GATE_AUTOPILOT, "Full Autopilot", amber)
                ),
                selected = userPreferences.ideaCreationGate,
                onSelect = { viewModel.updateIdeaCreationGate(it) }
            )

            IdeaSettingGroup(
                label = if (isHindi) "Git गोपनीयता" else "Git Privacy",
                options = listOf(
                    Triple(UserPreferences.IDEA_GIT_LOCAL_ONLY, "Local Git Only", emerald),
                    Triple(UserPreferences.IDEA_GIT_PRIVATE_GITHUB, "Private GitHub", PrimaryBlue)
                ),
                selected = userPreferences.ideaGitPrivacy,
                onSelect = { viewModel.updateIdeaGitPrivacy(it) }
            )
        }
    }
}

@Composable
private fun IdeaSettingGroup(
    label: String,
    options: List<Triple<String, String, Color>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    SettingsOptionCard {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        SettingsChipRow(options = options, selected = selected, onSelect = onSelect)
    }
}
