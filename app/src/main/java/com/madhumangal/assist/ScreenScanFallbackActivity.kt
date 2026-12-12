package com.madhumangal.assist

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.MadhumangalApplication

/**
 * Fallback in-app display for dual QR + Text scan results when SYSTEM_ALERT_WINDOW overlay
 * permission has not yet been granted by the user.
 */
class ScreenScanFallbackActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val result = ScreenCaptureConsentStore.latestScanResult ?: DualScreenScanResult()
        val isHindi = intent.getBooleanExtra(EXTRA_IS_HINDI, false)
        val vm = (applicationContext as? MadhumangalApplication)?.voiceAssistantManager

        setContent {
            var currentResult by remember { mutableStateOf(result) }
            ScreenScanFallbackScreen(
                result = currentResult,
                isHindi = isHindi,
                canDrawOverlays = Settings.canDrawOverlays(this),
                accessibilityEnabled = MadhuAccessibilityService.isEnabled(this),
                onSwitchMode = { mode ->
                    ScreenCaptureConsentStore.buildResultForMode(mode)?.let { currentResult = it }
                },
                onCopy = { copyText(it) },
                onOpenLink = { openLink(it) },
                onSpeak = { vm?.speak(it) },
                onMoreTextActions = { selected ->
                    ScreenTextSystemActions.launchSystemTextActions(this, selected)
                },
                onGrantOverlay = {
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )
                },
                onOpenAccessibilitySettings = {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
                onClose = {
                    vm?.stopSpeech()
                    finish()
                }
            )
        }
    }

    private fun copyText(text: String) {
        val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText("Madhumangal Screen Scan", text))
        Toast.makeText(this, "Copied to clipboard", Toast.LENGTH_SHORT).show()
    }

    private fun openLink(url: String) {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url.trim())))
        }.onFailure {
            Toast.makeText(this, "Unable to open link", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        private const val EXTRA_IS_HINDI = "is_hindi"

        fun launch(context: Context, isHindi: Boolean = false) {
            val intent = Intent(context, ScreenScanFallbackActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_IS_HINDI, isHindi)
            }
            context.startActivity(intent)
        }
    }
}

@Composable
private fun ScreenScanFallbackScreen(
    result: DualScreenScanResult,
    isHindi: Boolean,
    canDrawOverlays: Boolean,
    accessibilityEnabled: Boolean,
    onSwitchMode: (ScreenReadingMode) -> Unit,
    onCopy: (String) -> Unit,
    onOpenLink: (String) -> Unit,
    onSpeak: (String) -> Unit,
    onMoreTextActions: (String) -> Unit,
    onGrantOverlay: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onClose: () -> Unit
) {
    Surface(color = Color(0xFF0B1120), modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = if (isHindi) "स्क्रीन स्कैन परिणाम" else "Screen Scan Results",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Button(onClick = onClose, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))) {
                    Text(if (isHindi) "बंद करें" else "Close", color = Color.White)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ScreenReadingMode.entries.forEach { mode ->
                    FilterChip(
                        selected = result.readingMode == mode,
                        onClick = { onSwitchMode(mode) },
                        label = { Text(mode.shortLabel(isHindi), fontSize = 11.sp) }
                    )
                }
            }
            if (!canDrawOverlays) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onGrantOverlay, modifier = Modifier.fillMaxWidth()) {
                    Text("Enable Overlay Permission for Live On-Screen Boxes", color = Color(0xFF93C5FD))
                }
            }
            if (!accessibilityEnabled) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onOpenAccessibilitySettings, modifier = Modifier.fillMaxWidth()) {
                    Text("Enable Madhu Accessibility for Protected Screens", color = Color(0xFFFBBF24))
                }
            }
            Spacer(Modifier.height(12.dp))
            SelectionContainer(modifier = Modifier.weight(1f)) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                    items(result.qrCodes) { qr ->
                        Surface(
                            color = Color(0xFF064E3B),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFF34D399)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("${qr.formatName}: ${qr.payload}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                                    Button(onClick = { onCopy(qr.payload) }) { Text("Copy") }
                                    if (qr.isUrl) {
                                        Button(onClick = { onOpenLink(qr.payload) }) { Text("Open Link") }
                                    }
                                    OutlinedButton(onClick = { onSpeak(qr.payload) }) { Text("Read", color = Color.White) }
                                }
                            }
                        }
                    }
                    items(result.textBlocks) { block ->
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFF60A5FA)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(block.text, color = Color.White, fontSize = 13.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                                    Button(onClick = { onCopy(block.text) }) { Text("Copy") }
                                    OutlinedButton(onClick = { onSpeak(block.text) }) { Text("Read Aloud", color = Color.White) }
                                    IconButton(onClick = { onMoreTextActions(block.text) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.MoreVert,
                                            contentDescription = if (isHindi) "अधिक टेक्स्ट विकल्प" else "More text actions",
                                            tint = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
