package com.madhumangal.ui.settings

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.components.AskCacheViewerSheet
import com.madhumangal.ui.screens.SettingsIdeasSection
import com.madhumangal.ui.screens.SettingsOptionCard
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.viewmodel.MainViewModel

@Composable
fun PluginsAndAutomationHubScreen(
    viewModel: MainViewModel,
    userPreferences: UserPreferences,
    isHindi: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val pluginHealthEntries by viewModel.pluginHealthEntries.collectAsState()
    val isCheckingPlugins by viewModel.isCheckingPlugins.collectAsState()
    val pendingLanJobCount by viewModel.pendingLanJobCount.collectAsState()
    val isFlushingLanJobs by viewModel.isFlushingLanJobs.collectAsState()
    var showAskCacheViewer by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshPluginHealth()
        viewModel.refreshPendingLanJobs()
    }

    SettingsHubSubScreenScaffold(
        title = if (isHindi) "प्लगइन और ऑटोमेशन" else "Plugins & Automation",
        subtitle = "${pluginHealthEntries.size} Registered Plugins • Calendar • LAN Outbox",
        onBack = onBack
    ) {
        SettingsOptionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Registered Plugins & Live Health", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
                    Text("${pluginHealthEntries.size} plugin(s) registered in kernel", fontSize = 11.sp, color = TextMuted)
                }
                OutlinedButton(
                    onClick = { viewModel.refreshPluginHealth() },
                    enabled = !isCheckingPlugins
                ) {
                    Text(if (isCheckingPlugins) "Checking..." else "Refresh", fontSize = 11.sp, color = PrimaryBlue)
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            if (pluginHealthEntries.isEmpty()) {
                Text("Loading plugin registry...", fontSize = 11.sp, color = TextMuted)
            } else {
                pluginHealthEntries.forEach { entry ->
                    val enabled = entry.plugin.pluginId !in userPreferences.disabledPluginIds
                    val (statusText, statusColor) = when (val health = entry.health) {
                        PluginHealth.Healthy -> "Healthy" to Color(0xFF10B981)
                        is PluginHealth.Degraded -> "Degraded: ${health.reason}" to Color(0xFFF59E0B)
                        is PluginHealth.Unavailable -> "Unavailable: ${health.reason}" to ActiveRed
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(entry.plugin.displayName, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = statusColor.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f))
                                ) {
                                    Text(
                                        text = entry.plugin.category.name,
                                        fontSize = 9.sp,
                                        color = statusColor,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Text(statusText, fontSize = 10.sp, color = statusColor)
                        }
                        Switch(
                            checked = enabled,
                            onCheckedChange = { viewModel.togglePluginEnabled(entry.plugin.pluginId, it) }
                        )
                    }
                }
            }
        }

        SettingsOptionCard {
            Text("LAN Spooler & Batch Outbox", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
            Text(
                text = if (pendingLanJobCount > 0) "$pendingLanJobCount queued offline job(s) waiting for LAN PC or batch flush."
                else "No pending LAN spool jobs.",
                fontSize = 11.sp,
                color = TextMuted
            )
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = { viewModel.flushPendingLanJobs { _, msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() } },
                enabled = !isFlushingLanJobs,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
            ) {
                Text(if (isFlushingLanJobs) "Flushing..." else "Flush LAN Outbox Now ($pendingLanJobCount)", fontSize = 12.sp, color = Color.White)
            }
        }

        SettingsOptionCard {
            Text("Ask Cache & Embeddings", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Auto-Add Cache Misses", fontSize = 12.sp, color = TextPrimary, modifier = Modifier.weight(1f))
                Switch(checked = userPreferences.askCacheAutoAdd, onCheckedChange = viewModel::updateAskCacheAutoAdd)
            }
            OutlinedButton(onClick = { showAskCacheViewer = true }) {
                Text("Open Cache & Embeddings Viewer", fontSize = 12.sp, color = PrimaryBlue)
            }
        }

        SettingsIdeasSection(viewModel, userPreferences, isHindi)
    }

    if (showAskCacheViewer) {
        AskCacheViewerSheet(viewModel = viewModel, onDismiss = { showAskCacheViewer = false })
    }
}
