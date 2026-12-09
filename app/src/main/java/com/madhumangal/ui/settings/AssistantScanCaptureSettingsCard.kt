package com.madhumangal.ui.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.MadhumangalApplication
import com.madhumangal.R
import com.madhumangal.assist.ScreenScanAction
import com.madhumangal.assist.ScreenScanCaptureMode
import com.madhumangal.assist.ScreenScanCoordinator
import com.madhumangal.assist.ScreenScanIntent
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.screens.SettingsChipRow
import com.madhumangal.ui.screens.SettingsOptionCard
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.viewmodel.MainViewModel
import kotlin.math.roundToInt

@Composable
fun AssistantScanCaptureSettingsCards(
    viewModel: MainViewModel,
    userPreferences: UserPreferences,
    isHindi: Boolean,
    isAccessibilityEnabled: Boolean,
    showAdvancedCapture: Boolean,
    showDevOverlayTuner: Boolean
) {
    val context = LocalContext.current

    SettingsOptionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            androidx.compose.foundation.layout.Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isHindi) "कैप्चर पर स्वतः बोलें" else "Auto-Speak on Screen Capture",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = TextPrimary
                )
                Text(
                    text = if (isHindi) "डिफ़ॉल्ट बंद: स्क्रीन कैप्चर अपने आप नहीं बोलेगा।" else "Default OFF: screen capture stays silent unless you tap Read.",
                    fontSize = 11.sp,
                    color = TextMuted
                )
            }
            Switch(
                checked = userPreferences.autoSpeakOnScreenCapture,
                onCheckedChange = { viewModel.updateAutoSpeakOnScreenCapture(it) }
            )
        }
    }

    if (showAdvancedCapture) {
        SettingsOptionCard {
            Text("Screen Capture Mode Defaults", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
            Text("Default capture pipeline used when triggering Quick Screen Scan.", fontSize = 11.sp, color = TextMuted)
            Spacer(modifier = Modifier.height(6.dp))
            SettingsChipRow(
                options = listOf(
                    Triple(UserPreferences.SCREEN_CAPTURE_MODE_ACCESSIBILITY, "System Tree", PrimaryBlue),
                    Triple(UserPreferences.SCREEN_CAPTURE_MODE_MEDIA_PROJECTION, "Pixel OCR", PrimaryBlue),
                    Triple(UserPreferences.SCREEN_CAPTURE_MODE_AUTO, "Hybrid", PrimaryBlue)
                ),
                selected = userPreferences.screenCaptureDefaultMode,
                onSelect = { viewModel.updateScreenCaptureDefaultMode(it) }
            )
        }

        SettingsOptionCard {
            Text("Quick Screen Scan Trial", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
            Text(
                text = if (isAccessibilityEnabled) {
                    "System Tree reads Accessibility nodes without prompt. Pixel OCR / Hybrid scans pixels for QR + OCR."
                } else {
                    "Enable Accessibility Text Reader for prompt-free System Tree, or use Pixel OCR / Hybrid."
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
                                    shouldSpeakSummary = userPreferences.autoSpeakOnScreenCapture,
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
                    Icon(
                        painter = painterResource(R.drawable.ic_screenshot_capture),
                        contentDescription = "Screen Capture",
                        tint = PrimaryBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tree", fontSize = 11.sp, color = PrimaryBlue)
                }
                OutlinedButton(
                    onClick = {
                        val vm = (context.applicationContext as? MadhumangalApplication)?.voiceAssistantManager
                        if (vm != null) {
                            ScreenScanCoordinator.triggerHandsFreeScan(
                                context = context.applicationContext,
                                scanIntent = ScreenScanIntent(
                                    action = ScreenScanAction.SCAN_AND_OVERLAY,
                                    shouldSpeakSummary = userPreferences.autoSpeakOnScreenCapture,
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
                    Icon(
                        painter = painterResource(R.drawable.ic_screen_record),
                        contentDescription = "Screen Record",
                        tint = Color.Unspecified,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("OCR/QR", fontSize = 11.sp, color = PrimaryBlue)
                }
            }
        }
    }

    if (showDevOverlayTuner) {
        DevCaptureOverlayTunerCard(viewModel = viewModel, userPreferences = userPreferences)
    }
}

@Composable
private fun DevCaptureOverlayTunerCard(
    viewModel: MainViewModel,
    userPreferences: UserPreferences
) {
    SettingsOptionCard {
        val colorPresets = listOf("#090D16" to "Obsidian", "#0F172A" to "Slate", "#1E1B4B" to "Indigo", "#064E3B" to "Emerald", "#3B0764" to "Violet")
        val borderPresets = listOf("#22C55E" to "Green", "#10B981" to "Emerald", "#38BDF8" to "Sky", "#F59E0B" to "Amber")
        val parsedCenter = runCatching {
            Color(android.graphics.Color.parseColor(userPreferences.captureOverlayCenterColorHex))
        }.getOrDefault(Color(0xFF090D16))
        val parsedBorder = runCatching {
            Color(android.graphics.Color.parseColor(userPreferences.captureOverlayBorderColorHex))
        }.getOrDefault(Color(0xFF22C55E))
        val clampedOpacity = UserPreferences.normalizeCaptureOverlayOpacity(userPreferences.captureOverlayOpacity)

        Text("Capture Overlay Center Color, Border & Opacity (Dev)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = ActiveRed)
        Text(
            "Center ${userPreferences.captureOverlayCenterColorHex} • Border ${userPreferences.captureOverlayBorderColorHex} • Opacity ${(clampedOpacity * 100).roundToInt()}%",
            fontSize = 11.sp,
            color = TextMuted
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            colorPresets.forEach { (hex, _) ->
                val selected = userPreferences.captureOverlayCenterColorHex.equals(hex, ignoreCase = true)
                val swatchColor = Color(android.graphics.Color.parseColor(hex))
                Surface(
                    shape = CircleShape,
                    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) PrimaryBlue else TextMuted.copy(alpha = 0.4f)),
                    modifier = Modifier.size(30.dp).clip(CircleShape).clickable { viewModel.updateCaptureOverlayCenterColorHex(hex) }
                ) {
                    Box(modifier = Modifier.background(swatchColor.copy(alpha = clampedOpacity.coerceAtLeast(0.25f))))
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Border:", fontSize = 11.sp, color = TextMuted)
            borderPresets.forEach { (hex, _) ->
                val selected = userPreferences.captureOverlayBorderColorHex.equals(hex, ignoreCase = true)
                val swatchColor = Color(android.graphics.Color.parseColor(hex))
                Surface(
                    shape = CircleShape,
                    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Color.White else TextMuted.copy(alpha = 0.4f)),
                    modifier = Modifier.size(24.dp).clip(CircleShape).clickable { viewModel.updateCaptureOverlayBorderColorHex(hex) }
                ) {
                    Box(modifier = Modifier.background(swatchColor))
                }
            }
        }
        Slider(
            value = clampedOpacity,
            onValueChange = { viewModel.updateCaptureOverlayOpacity(it) },
            valueRange = UserPreferences.MIN_CAPTURE_OVERLAY_OPACITY..UserPreferences.MAX_CAPTURE_OVERLAY_OPACITY
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .background(parsedCenter.copy(alpha = clampedOpacity), RoundedCornerShape(8.dp))
                .border(2.dp, parsedBorder, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text("Live Overlay Border + Tint Preview", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Medium)
        }
    }
}
