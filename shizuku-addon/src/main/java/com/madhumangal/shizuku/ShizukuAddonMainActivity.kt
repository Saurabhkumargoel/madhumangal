package com.madhumangal.shizuku

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

class ShizukuAddonMainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ShizukuHealthMonitor.startPassiveMonitoring()
        ShizukuBridgeService.loadPersistedState(this)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Color(0xFF07090E),
                    surface = Color(0xFF0F141C),
                    primary = Color(0xFF38BDF8)
                )
            ) {
                ShizukuBridgeScreen()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        ShizukuHealthMonitor.refresh()
    }

    override fun onDestroy() {
        ShizukuHealthMonitor.stopPassiveMonitoring()
        super.onDestroy()
    }
}

@Composable
private fun ShizukuBridgeScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snapshot by ShizukuHealthMonitor.snapshot.collectAsState()
    val suspendedApps by ShizukuBridgeService.suspendedPackages.collectAsState()
    val lastSilence by ShizukuBridgeService.lastSilenceReason.collectAsState()

    var dozeEnabled by remember { mutableStateOf(ShizukuBridgeService.isDozeImmunityEnabled(context)) }
    var autoSilenceEnabled by remember { mutableStateOf(ShizukuBridgeService.isAutoSilenceEnabled(context)) }

    val statusColor = when (snapshot.state) {
        ShizukuConnectionState.CONNECTED -> Color(0xFF10B981)
        ShizukuConnectionState.NOT_AUTHORIZED -> Color(0xFFF59E0B)
        ShizukuConnectionState.STANDBY -> Color(0xFF94A3B8)
    }
    val statusLabel = when (snapshot.state) {
        ShizukuConnectionState.CONNECTED -> "Connected"
        ShizukuConnectionState.NOT_AUTHORIZED -> "Not Authorized"
        ShizukuConnectionState.STANDBY -> "Standby"
    }

    Scaffold(containerColor = Color(0xFF07090E)) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Madhumangal Shizuku Bridge",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFF8FAFC)
            )
            Text(
                text = "Standalone ShizuStore companion • Allowlisted ops only (v${BuildConfig.VERSION_NAME})",
                fontSize = 12.sp,
                color = Color(0xFF94A3B8)
            )

            BridgeCard(borderColor = statusColor.copy(alpha = 0.5f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Shizuku Status", fontWeight = FontWeight.Bold, color = Color(0xFFF8FAFC))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = statusColor.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = statusLabel,
                            color = statusColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(snapshot.statusDetail, fontSize = 12.sp, color = Color(0xFF94A3B8))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            val requested = ShizukuHealthMonitor.requestAuthorization()
                            if (!requested) {
                                Toast.makeText(context, "Shizuku binder in Standby", Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = snapshot.state == ShizukuConnectionState.NOT_AUTHORIZED,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8)),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp)
                    ) {
                        Text("Authorize", color = Color(0xFF07090E), fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { ShizukuHealthMonitor.refresh() },
                        border = BorderStroke(1.dp, Color(0xFF222F3E)),
                        modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                    ) {
                        Text("Refresh", color = Color(0xFFF8FAFC))
                    }
                }
            }

            BridgeCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Doze Immunity (Core)", fontWeight = FontWeight.Bold, color = Color(0xFFF8FAFC))
                        Text(
                            "Allowlists io.github.fossrevive.madhumangal in deviceidle + RUN_ANY_IN_BACKGROUND",
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                    Switch(
                        checked = dozeEnabled,
                        enabled = snapshot.state == ShizukuConnectionState.CONNECTED,
                        onCheckedChange = { enable ->
                            scope.launch {
                                val res = ShizukuBridgeService.setDozeImmunity(context, enable)
                                if (res.success) dozeEnabled = enable
                                Toast.makeText(
                                    context,
                                    if (res.success) "Doze immunity ${if (enable) "enabled" else "disabled"}" else res.output,
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    )
                }
            }

            BridgeCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Call & Banking Auto-Silence", fontWeight = FontWeight.Bold, color = Color(0xFFF8FAFC))
                        Text(
                            lastSilence ?: "Signals Core to switch to RECORD during calls or banking",
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                    Switch(
                        checked = autoSilenceEnabled,
                        enabled = snapshot.state == ShizukuConnectionState.CONNECTED,
                        onCheckedChange = { enable ->
                            autoSilenceEnabled = enable
                            ShizukuBridgeService.setAutoSilenceEnabled(context, enable)
                            val action = if (enable) {
                                ShizukuBridgeService.ACTION_START_CALL_BANK_WATCH
                            } else {
                                ShizukuBridgeService.ACTION_STOP_CALL_BANK_WATCH
                            }
                            context.startService(Intent(context, ShizukuBridgeService::class.java).setAction(action))
                        }
                    )
                }
            }

            BridgeCard {
                Text("Deep Work App Freezer", fontWeight = FontWeight.Bold, color = Color(0xFFF8FAFC))
                Text(
                    "Suspends distracting allowlisted apps only; system/launcher/Core are permanently blocked.",
                    fontSize = 11.sp,
                    color = Color(0xFF94A3B8)
                )
                ShizukuBridgePolicy.DEFAULT_DEEP_WORK_ALLOWLIST.forEach { pkg ->
                    val isFrozen = pkg in suspendedApps
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(pkg, fontSize = 12.sp, color = Color(0xFFE2E8F0), modifier = Modifier.weight(1f))
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val res = if (isFrozen) {
                                        ShizukuBridgeService.restorePackage(context, pkg)
                                    } else {
                                        ShizukuBridgeService.freezePackage(context, pkg)
                                    }
                                    Toast.makeText(
                                        context,
                                        if (res.success) "${if (isFrozen) "Restored" else "Frozen"} $pkg" else res.output,
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            enabled = snapshot.state == ShizukuConnectionState.CONNECTED,
                            border = BorderStroke(1.dp, Color(0xFF222F3E)),
                            modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                        ) {
                            Text(if (isFrozen) "Restore" else "Freeze", fontSize = 11.sp, color = Color(0xFF38BDF8))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = {
                        scope.launch {
                            val restored = ShizukuBridgeService.restoreAllSuspendedApps(context)
                            Toast.makeText(context, "Restored $restored package(s)", Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = snapshot.state == ShizukuConnectionState.CONNECTED,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 44.dp)
                ) {
                    Text(
                        text = "Deep Work Restore All (${suspendedApps.size} frozen)",
                        color = Color(0xFF07090E),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun BridgeCard(
    borderColor: Color = Color(0xFF222F3E),
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0F141C),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            content()
        }
    }
}
