package com.madhumangal.ui.settings

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.madhumangal.ui.screens.SettingsOptionCard
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary

@Composable
fun AssistantAndScanHubScreen(
    isHindi: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var floatingBubbleEnabled by remember { mutableStateOf(false) }
    var ramOnlyQrOcrEnabled by remember { mutableStateOf(true) }

    SettingsHubSubScreenScaffold(
        title = if (isHindi) "असिस्टेंट और स्क्रीन स्कैन" else "Assistant & Screen Scan",
        subtitle = "ASSIST Shortcut • Floating Bubble • RAM-Only QR/OCR",
        onBack = onBack
    ) {
        SettingsOptionCard {
            Text(
                text = "Default Digital Assistant (ASSIST)",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = TextPrimary
            )
            Text(
                text = "Set Madhumangal as your system ASSIST app for long-press power or corner swipe.",
                fontSize = 11.sp,
                color = TextMuted
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }.onFailure {
                        Toast.makeText(context, "Open Android Settings > Apps > Default apps > Digital assistant", Toast.LENGTH_LONG).show()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
            ) {
                Text("Open Default Assistant Settings", fontSize = 12.sp, color = Color.White)
            }
        }

        SettingsOptionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Floating Collapsible Bubble", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
                    Text("Quick-capture overlay bubble with edge-snap collapse", fontSize = 11.sp, color = TextMuted)
                }
                Switch(
                    checked = floatingBubbleEnabled,
                    onCheckedChange = { floatingBubbleEnabled = it }
                )
            }
        }

        SettingsOptionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("RAM-Only ZXing QR & Offline OCR", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
                    Text("Process screen QR codes and text strictly in memory without disk writes", fontSize = 11.sp, color = TextMuted)
                }
                Switch(
                    checked = ramOnlyQrOcrEnabled,
                    onCheckedChange = { ramOnlyQrOcrEnabled = it }
                )
            }
        }
    }
}
