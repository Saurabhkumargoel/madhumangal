package com.madhumangal.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.core.kernel.PluginHealthEntry
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary

@Composable
internal fun PluginDetailHelpDialog(
    entry: PluginHealthEntry,
    isEnabled: Boolean,
    isRefreshing: Boolean,
    onTogglePlugin: (Boolean) -> Unit,
    onRefreshHealth: () -> Unit,
    onOpenSpeakers: () -> Unit,
    onOpenPendingJobs: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAskCache: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val badge = mapPluginHealthBadge(entry.health)
    val toneColor = when (badge.tone) {
        HealthTone.HEALTHY -> Color(0xFF10B981)
        HealthTone.DEGRADED -> Color(0xFFF59E0B)
        HealthTone.UNAVAILABLE -> Color(0xFFEF4444)
    }
    val help = buildPluginIssueHelp(
        pluginId = entry.plugin.pluginId,
        displayName = entry.plugin.displayName,
        category = entry.plugin.category,
        health = entry.health,
        isEnabled = isEnabled
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(entry.plugin.displayName, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(entry.plugin.category.name, color = TextMuted, fontSize = 11.sp)
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = toneColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, toneColor.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = help.statusTitle,
                            color = toneColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF111822),
                    border = BorderStroke(1.dp, toneColor.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Live Status & Reason", color = toneColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(help.issueReason, color = TextPrimary, fontSize = 12.sp)
                        Text("Plugin ID: ${entry.plugin.pluginId}", color = TextMuted, fontSize = 10.sp)
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("How to Resolve / Configure", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    help.steps.forEachIndexed { idx, step ->
                        Text("${idx + 1}. $step", color = TextSecondary, fontSize = 11.sp)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Plugin Enabled", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Switch(
                        checked = isEnabled,
                        onCheckedChange = onTogglePlugin,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF10B981))
                    )
                }

                help.actions
                    .filter { it.kind != PluginActionKind.TOGGLE_ENABLED }
                    .forEach { action ->
                        val onClick: () -> Unit = {
                            when (action.kind) {
                                PluginActionKind.RECHECK_HEALTH -> onRefreshHealth()
                                PluginActionKind.OPEN_PERMISSIONS -> {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                data = Uri.fromParts("package", context.packageName, null)
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                        )
                                    }.onFailure {
                                        Toast.makeText(context, "Open Android App Settings > Permissions", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                PluginActionKind.OPEN_SPEAKERS -> {
                                    onDismiss()
                                    onOpenSpeakers()
                                }
                                PluginActionKind.OPEN_LAN_QUEUE -> {
                                    onDismiss()
                                    onOpenPendingJobs()
                                }
                                PluginActionKind.OPEN_ASK_CACHE -> {
                                    onDismiss()
                                    onOpenAskCache()
                                }
                                PluginActionKind.OPEN_SETTINGS -> {
                                    onDismiss()
                                    onOpenSettings()
                                }
                                PluginActionKind.SYNC_BOT_COMMANDS -> {
                                    onRefreshHealth()
                                    Toast.makeText(context, "Refreshing bot bridge status...", Toast.LENGTH_SHORT).show()
                                }
                                PluginActionKind.TOGGLE_ENABLED -> onTogglePlugin(!isEnabled)
                            }
                        }
                        if (action.isPrimary) {
                            Button(
                                onClick = onClick,
                                enabled = action.kind != PluginActionKind.RECHECK_HEALTH || !isRefreshing,
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(action.label, color = Color.White, fontSize = 12.sp)
                            }
                        } else {
                            OutlinedButton(
                                onClick = onClick,
                                enabled = action.kind != PluginActionKind.RECHECK_HEALTH || !isRefreshing,
                                border = BorderStroke(1.dp, Color(0xFF222F3E)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(action.label, color = TextPrimary, fontSize = 12.sp)
                            }
                        }
                    }
                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = PrimaryBlue)
            }
        }
    )
}
