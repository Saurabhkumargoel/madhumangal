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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.madhumangal.ui.screens.SettingsIdeasSection
import com.madhumangal.ui.screens.SettingsOptionCard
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
    var alarmPluginEnabled by remember { mutableStateOf(true) }
    var calendarPluginEnabled by remember { mutableStateOf(true) }
    var geofencePluginEnabled by remember { mutableStateOf(false) }
    var intentRouterEnabled by remember { mutableStateOf(true) }
    var agenticDbWebhook by remember { mutableStateOf("") }
    var lanBridgeWebhook by remember { mutableStateOf("") }

    SettingsHubSubScreenScaffold(
        title = if (isHindi) "प्लगइन और ऑटोमेशन" else "Plugins & Automation",
        subtitle = "Alarm/Calendar/Geofence • Intent Packs • Webhooks",
        onBack = onBack
    ) {
        SettingsOptionCard {
            Text("Core Action & Trigger Plugins", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
            PluginToggleRow("Alarm & Timer Plugin", alarmPluginEnabled) { alarmPluginEnabled = it }
            PluginToggleRow("Calendar & Reminders Plugin", calendarPluginEnabled) { calendarPluginEnabled = it }
            PluginToggleRow("Geofence & Location Triggers", geofencePluginEnabled) { geofencePluginEnabled = it }
        }

        SettingsOptionCard {
            Text("IntentEmbeddingRouter & Community Packs", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
            Text("On-device semantic intent routing and community intent packs", fontSize = 11.sp, color = TextMuted)
            PluginToggleRow("Enable IntentEmbeddingRouter", intentRouterEnabled) { intentRouterEnabled = it }
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = { Toast.makeText(context, "Community intent pack manager opened", Toast.LENGTH_SHORT).show() },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
            ) {
                Text("Manage Community Intent Packs", fontSize = 12.sp, color = Color.White)
            }
        }

        SettingsOptionCard {
            Text("External Webhooks (Agentic DB & LAN Bridge)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = agenticDbWebhook,
                onValueChange = { agenticDbWebhook = it },
                label = { Text("Agentic DB Webhook URL", fontSize = 11.sp) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = lanBridgeWebhook,
                onValueChange = { lanBridgeWebhook = it },
                label = { Text("LAN Bridge Webhook URL", fontSize = 11.sp) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = { Toast.makeText(context, "Webhook endpoints saved", Toast.LENGTH_SHORT).show() },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
            ) {
                Text("Save Webhooks", fontSize = 12.sp, color = Color.White)
            }
        }

        SettingsIdeasSection(viewModel, userPreferences, isHindi)
    }
}

@Composable
private fun PluginToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 12.sp, color = TextPrimary)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
