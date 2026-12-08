package com.madhumangal.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.madhumangal.BuildConfig
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary
import com.madhumangal.ui.viewmodel.MainViewModel
import com.madhumangal.util.AppConstants
import java.io.File
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsPrivacyTelemetrySection(viewModel: MainViewModel, isHindi: Boolean) {
    val context = LocalContext.current
    val consent by viewModel.telemetryConsentState.collectAsState()
    val eventCount by viewModel.telemetryEventCount.collectAsState()
    var isExpanded by remember { mutableStateOf(false) }
    var inspectedJson by remember { mutableStateOf<String?>(null) }
    var showShareChoices by remember { mutableStateOf(false) }
    val emerald = Color(0xFF10B981)

    CollapsibleSettingsSection(
        title = if (isHindi) "गोपनीयता एवं वैकल्पिक टेलीमेट्री" else "Privacy & Opt-In Telemetry",
        summaryBadge = if (consent.anyEnabled) "$eventCount Events" else "All Off",
        badgeColor = if (consent.anyEnabled) emerald else TextMuted,
        icon = Icons.Default.PrivacyTip,
        isExpanded = isExpanded,
        onToggle = { isExpanded = !isExpanded }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = if (isHindi) {
                    "शून्य-ट्रैकर स्थानीय डायग्नोस्टिक्स (DPDP 2023)। शामिल: केवल आपकी अनुमति से सैनिटाइज़्ड डेटा। बहिष्कृत: ऑडियो, ट्रांसक्रिप्ट, पाथ, ईमेल, टोकन।"
                } else {
                    "Zero-tracker local diagnostics (DPDP Act 2023). Included: scrubbed stats when enabled. Excluded: audio, transcripts, paths, emails, tokens, device IDs."
                },
                fontSize = 11.sp,
                color = TextMuted
            )

            SettingsSwitchRow(
                title = if (isHindi) "क्रैश डायग्नोस्टिक्स" else "Crash Diagnostics",
                subtitle = if (isHindi) "शामिल: स्क्रब्ड स्टैक ट्रेस, वर्ज़न, API, ABI, RAM/डिस्क। बहिष्कृत: ऑडियो/पाथ।" else "Included: scrubbed stack trace, version, API, ABI, free RAM/disk. Excluded: audio, paths, transcripts.",
                checked = consent.crashDiagnosticsEnabled,
                onCheckedChange = { viewModel.updateTelemetryCrashEnabled(it) },
                accentColor = PrimaryBlue,
                icon = Icons.Default.BugReport
            )

            SettingsSwitchRow(
                title = if (isHindi) "STT स्वास्थ्य आँकड़े" else "STT Health",
                subtitle = if (isHindi) "शामिल: OEM मॉडल, RMS बकेट, त्रुटि कोड, Vosk समय। बहिष्कृत: बोला गया पाठ।" else "Included: OEM model, RMS bucket, SpeechRecognizer code, Vosk ms, download pass/fail. Excluded: spoken text.",
                checked = consent.sttHealthEnabled,
                onCheckedChange = { viewModel.updateTelemetrySttHealthEnabled(it) },
                accentColor = emerald,
                icon = Icons.Default.GraphicEq
            )

            SettingsSwitchRow(
                title = if (isHindi) "साप्ताहिक मोटे UX काउंट" else "Coarse UX Counts",
                subtitle = if (isHindi) "शामिल: साप्ताहिक मोड स्विच, प्लगइन ID, ऑनबोर्डिंग चरण, शेयर जेस्चर। बहिष्कृत: PII।" else "Included: weekly mode switches, enabled plugin IDs, onboarding step, share tap/long-press. Excluded: PII.",
                checked = consent.coarseUxCountsEnabled,
                onCheckedChange = { viewModel.updateTelemetryCoarseUxEnabled(it) },
                accentColor = Color(0xFFF59E0B),
                icon = Icons.Default.Insights
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { inspectedJson = viewModel.exportTelemetryJson() },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.5f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp)
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isHindi) "JSON देखें" else "Inspect Exact JSON", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PrimaryBlue)
                }

                OutlinedButton(
                    onClick = { showShareChoices = true },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, emerald.copy(alpha = 0.5f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = emerald, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isHindi) "रिपोर्ट साझा करें" else "Export / Share Report", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = emerald)
                }
            }

            OutlinedButton(
                onClick = {
                    viewModel.eraseLocalTelemetry()
                    Toast.makeText(context, if (isHindi) "स्थानीय टेलीमेट्री डेटा मिटा दिया गया" else "Local telemetry buffer erased", Toast.LENGTH_SHORT).show()
                },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ActiveRed),
                border = BorderStroke(1.dp, ActiveRed.copy(alpha = 0.55f)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 44.dp)
            ) {
                Icon(Icons.Default.DeleteForever, contentDescription = null, tint = ActiveRed, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isHindi) "स्थानीय टेलीमेट्री मिटाएँ ($eventCount)" else "Erase Local Telemetry ($eventCount)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = ActiveRed
                )
            }
        }
    }

    inspectedJson?.let { TelemetryInspectJsonDialog(json = it, isHindi = isHindi, onDismiss = { inspectedJson = null }) }

    if (showShareChoices) {
        TelemetryExportChoiceDialog(
            isHindi = isHindi,
            onShareFile = { shareTelemetryJsonFile(context, viewModel.exportTelemetryJson()); showShareChoices = false },
            onOpenGitHubIssue = { openPreFilledGitHubIssue(context, viewModel.exportTelemetryJson()); showShareChoices = false },
            onDismiss = { showShareChoices = false }
        )
    }
}

@Composable
private fun TelemetryInspectJsonDialog(json: String, isHindi: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isHindi) "सटीक स्थानीय टेलीमेट्री JSON" else "Exact Local Telemetry JSON", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary) },
        text = {
            Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFF0F172A), border = BorderStroke(1.dp, CardBorder), modifier = Modifier.fillMaxWidth().height(260.dp)) {
                Text(json, fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = Color(0xFF38BDF8), modifier = Modifier.padding(10.dp).verticalScroll(rememberScrollState()))
            }
        },
        confirmButton = {
            Button(
                onClick = { clipboard.setText(AnnotatedString(json)); Toast.makeText(context, "Telemetry JSON copied", Toast.LENGTH_SHORT).show() },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
            ) { Text("Copy JSON", fontWeight = FontWeight.Bold, color = DarkBackground, fontSize = 12.sp) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = TextMuted) } },
        containerColor = SurfaceDark
    )
}

@Composable
private fun TelemetryExportChoiceDialog(isHindi: Boolean, onShareFile: () -> Unit, onOpenGitHubIssue: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isHindi) "डायग्नोस्टिक रिपोर्ट साझा करें" else "Export / Share Telemetry Report", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (isHindi) "चुनें कि आप स्क्रब्ड JSON रिपोर्ट कैसे साझा करना चाहते हैं।" else "Choose how to export your scrubbed, PII-free diagnostic report.", fontSize = 12.sp, color = TextSecondary)
                Button(onClick = onShareFile, colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue), modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 44.dp)) {
                    Text("Share JSON File", fontWeight = FontWeight.Bold, color = DarkBackground, fontSize = 12.sp)
                }
                OutlinedButton(onClick = onOpenGitHubIssue, border = BorderStroke(1.dp, CardBorder), modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 44.dp)) {
                    Text("Pre-fill GitHub Issue", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = TextMuted) } },
        containerColor = SurfaceDark
    )
}

private fun shareTelemetryJsonFile(context: Context, json: String) {
    runCatching {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val exportFile = File(exportDir, "madhumangal_telemetry_$stamp.json")
        exportFile.writeText(json, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileprovider", exportFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_SUBJECT, "Madhumangal Opt-In Telemetry ($stamp)")
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Scrubbed Telemetry JSON"))
    }.onFailure {
        Toast.makeText(context, "Unable to share telemetry report", Toast.LENGTH_SHORT).show()
    }
}

private fun openPreFilledGitHubIssue(context: Context, json: String) {
    val snippet = json.take(1200)
    val title = URLEncoder.encode("Diagnostic Report (v${AppConstants.APP_VERSION})", StandardCharsets.UTF_8.name())
    val body = URLEncoder.encode(
        "### Scrubbed Opt-In Telemetry\n```json\n$snippet\n```\n\n### What happened?\n",
        StandardCharsets.UTF_8.name()
    )
    val url = "${SupportConfig.GITHUB_ISSUES_URL}/new?title=$title&body=$body"
    val opened = runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }.isSuccess
    if (!opened) {
        Toast.makeText(context, "No browser available to open GitHub Issues", Toast.LENGTH_SHORT).show()
    }
}
