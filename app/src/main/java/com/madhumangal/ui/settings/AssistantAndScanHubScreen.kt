package com.madhumangal.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.madhumangal.MadhumangalApplication
import com.madhumangal.assist.FloatingAssistBubbleService
import com.madhumangal.assist.MadhumangalAccessibilityService
import com.madhumangal.assist.ScreenScanAction
import com.madhumangal.assist.ScreenScanCaptureMode
import com.madhumangal.assist.ScreenScanCoordinator
import com.madhumangal.assist.ScreenScanIntent
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.screens.SettingsChipRow
import com.madhumangal.ui.screens.SettingsOptionCard
import com.madhumangal.ui.screens.ZeroFirewallPairingDialog
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.viewmodel.MainViewModel
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssistantAndScanHubScreen(
    viewModel: MainViewModel,
    userPreferences: UserPreferences,
    isHindi: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var canDrawOverlays by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var isAccessibilityEnabled by remember { mutableStateOf(MadhumangalAccessibilityService.isEnabled(context)) }
    var showPairingScannerDialog by remember { mutableStateOf(false) }
    var aliasDraft by remember { mutableStateOf("") }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canDrawOverlays = Settings.canDrawOverlays(context)
                isAccessibilityEnabled = MadhumangalAccessibilityService.isEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    if (showPairingScannerDialog) {
        ZeroFirewallPairingDialog(
            viewModel = viewModel,
            userPreferences = userPreferences,
            onTokenPaired = { viewModel.updateLanAuthToken(it) },
            onDismiss = { showPairingScannerDialog = false }
        )
    }

    val showAdvancedCapture = SettingsTierRegistry.isSectionVisible(
        SettingsSectionKey.SCREEN_CAPTURE_DEFAULTS,
        userPreferences.settingsMode
    )
    val showDevOverlayTuner = SettingsTierRegistry.isSectionVisible(
        SettingsSectionKey.CAPTURE_OVERLAY_TUNER,
        userPreferences.settingsMode
    )

    SettingsHubSubScreenScaffold(
        title = if (isHindi) "असिस्टेंट और पेयरिंग स्कैन" else if (showAdvancedCapture) "Assistant, Capture & QR Pairing" else "Assistant & Bubble",
        subtitle = if (showAdvancedCapture) "ASSIST • Screen Capture Defaults • ZXing QR" else "ASSIST Shortcut • Floating Bubble",
        onBack = onBack
    ) {
        SettingsOptionCard {
            Text("Default Digital Assistant (ASSIST)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
            Text("Set Madhumangal as your system ASSIST app for long-press power or corner swipe.", fontSize = 11.sp, color = TextMuted)
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = {
                    val opened = runCatching {
                        context.startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }.isSuccess
                    if (!opened) {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }.onFailure {
                            Toast.makeText(context, "Open Android Settings > Apps > Default apps > Digital assistant", Toast.LENGTH_LONG).show()
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
            ) {
                Text("Open Default Assistant Settings", fontSize = 12.sp, color = Color.White)
            }
        }

        SettingsOptionCard {
            Text("Floating Collapsible Assist Bubble", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
            Text(
                text = if (canDrawOverlays) "Overlay permission granted — bubble launches Listen, Scan Screen (RAM-only ZXing/OCR), and Ask."
                else "Requires 'Display over other apps' permission to launch the floating assist bubble.",
                fontSize = 11.sp,
                color = if (canDrawOverlays) Color(0xFF10B981) else TextMuted
            )
            Spacer(modifier = Modifier.height(6.dp))
            if (!canDrawOverlays) {
                Button(
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    Text("Grant Overlay Permission", fontSize = 12.sp, color = Color.White)
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { FloatingAssistBubbleService.start(context) },
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Start Bubble", fontSize = 12.sp, color = Color.White)
                    }
                    OutlinedButton(
                        onClick = { FloatingAssistBubbleService.stop(context) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Stop Bubble", fontSize = 12.sp, color = ActiveRed)
                    }
                }
            }
        }

        if (showAdvancedCapture) {
            SettingsOptionCard {
                Text("Screen Capture Mode Defaults", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
                Text("Default capture pipeline used when triggering Quick Screen Scan.", fontSize = 11.sp, color = TextMuted)
                Spacer(modifier = Modifier.height(6.dp))
                SettingsChipRow(
                    options = listOf(
                        Triple(UserPreferences.SCREEN_CAPTURE_MODE_AUTO, "Auto", PrimaryBlue),
                        Triple(UserPreferences.SCREEN_CAPTURE_MODE_ACCESSIBILITY, "Accessibility", PrimaryBlue),
                        Triple(UserPreferences.SCREEN_CAPTURE_MODE_MEDIA_PROJECTION, "Pixel OCR", PrimaryBlue)
                    ),
                    selected = userPreferences.screenCaptureDefaultMode,
                    onSelect = { viewModel.updateScreenCaptureDefaultMode(it) }
                )
            }

            SettingsOptionCard {
                Text("Quick Screen Scan Trial", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
            Text(
                text = if (isAccessibilityEnabled) {
                    "Screen Capture reads Accessibility/Assist text & nodes (no consent prompt). Screen Record runs MediaProjection pixel scan for OCR/QR on canvas & images."
                } else {
                    "Enable Accessibility Text Reader for prompt-free Screen Capture, or use Screen Record for MediaProjection pixel OCR/QR."
                },
                fontSize = 11.sp,
                color = if (isAccessibilityEnabled) Color(0xFF10B981) else TextMuted
            )
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isAccessibilityEnabled) "Accessibility Active" else "Enable Text Reader", fontSize = 11.sp, color = Color.White)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val vm = (context.applicationContext as? MadhumangalApplication)?.voiceAssistantManager
                        if (vm != null) {
                            ScreenScanCoordinator.triggerHandsFreeScan(
                                context = context.applicationContext,
                                scanIntent = ScreenScanIntent(
                                    action = ScreenScanAction.READ_AND_OVERLAY,
                                    shouldSpeakSummary = true,
                                    prioritizeQr = false,
                                    matchedPhrase = "quick_screen_capture",
                                    captureMode = ScreenScanCaptureMode.ACCESSIBILITY_ONLY
                                ),
                                voiceAssistantManager = vm,
                                isHindi = isHindi
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Screen Capture", fontSize = 11.sp, color = PrimaryBlue)
                }
                OutlinedButton(
                    onClick = {
                        val vm = (context.applicationContext as? MadhumangalApplication)?.voiceAssistantManager
                        if (vm != null) {
                            ScreenScanCoordinator.triggerHandsFreeScan(
                                context = context.applicationContext,
                                scanIntent = ScreenScanIntent(
                                    action = ScreenScanAction.SCAN_AND_OVERLAY,
                                    shouldSpeakSummary = false,
                                    prioritizeQr = true,
                                    matchedPhrase = "quick_screen_record",
                                    captureMode = ScreenScanCaptureMode.MEDIA_PROJECTION_PIXEL
                                ),
                                voiceAssistantManager = vm,
                                isHindi = isHindi
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Screen Record", fontSize = 11.sp, color = PrimaryBlue)
                }
            }
        }

        SettingsOptionCard {
            Text("Zero-Firewall PC QR & Code Pairing", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
            Text(
                text = userPreferences.pairedPcName.takeIf { it.isNotBlank() }?.let { "Paired PC: $it (${userPreferences.pairedPcId})" }
                    ?: "Scan your desktop QR code with the built-in FOSS ZXing camera scanner.",
                fontSize = 11.sp,
                color = TextMuted
            )
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = { showPairingScannerDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
            ) {
                Text("Open QR & Code Pairing Scanner", fontSize = 12.sp, color = Color.White)
            }
        }

        SettingsOptionCard {
            Text("Wake Name & Aliases", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
            OutlinedTextField(
                value = userPreferences.customBotName,
                onValueChange = { viewModel.updateCustomBotName(it) },
                label = { Text("Assistant Wake Name", fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = aliasDraft,
                    onValueChange = { aliasDraft = it },
                    label = { Text("Add Wake Alias", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        if (aliasDraft.isNotBlank()) {
                            viewModel.addCustomWakeAlias(aliasDraft)
                            aliasDraft = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) { Text("Add", fontSize = 12.sp, color = Color.White) }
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
        }
        }

        if (showDevOverlayTuner) {
            SettingsOptionCard {
                val colorPresets = listOf("#090D16" to "Obsidian", "#0F172A" to "Slate", "#1E1B4B" to "Indigo", "#064E3B" to "Emerald", "#3B0764" to "Violet")
                val parsedBaseColor = runCatching {
                    Color(android.graphics.Color.parseColor(userPreferences.captureOverlayCenterColorHex))
                }.getOrDefault(Color(0xFF090D16))
                Text("Capture Overlay Center Color & Opacity (Dev)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = ActiveRed)
                Text("Color ${userPreferences.captureOverlayCenterColorHex} • Opacity ${(userPreferences.captureOverlayOpacity * 100).roundToInt()}%", fontSize = 11.sp, color = TextMuted)
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    colorPresets.forEach { (hex, label) ->
                        val selected = userPreferences.captureOverlayCenterColorHex.equals(hex, ignoreCase = true)
                        val swatchColor = Color(android.graphics.Color.parseColor(hex))
                        Surface(
                            shape = CircleShape,
                            border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) PrimaryBlue else TextMuted.copy(alpha = 0.4f)),
                            modifier = Modifier.size(32.dp).clip(CircleShape).clickable { viewModel.updateCaptureOverlayCenterColorHex(hex) }
                        ) {
                            Box(modifier = Modifier.background(swatchColor.copy(alpha = userPreferences.captureOverlayOpacity)))
                        }
                    }
                }
                Slider(
                    value = userPreferences.captureOverlayOpacity,
                    onValueChange = { viewModel.updateCaptureOverlayOpacity(it) },
                    valueRange = 0.05f..0.90f
                )
                Box(
                    modifier = Modifier.fillMaxWidth().height(28.dp).background(parsedBaseColor.copy(alpha = userPreferences.captureOverlayOpacity)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Live Overlay Tint Preview", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}
