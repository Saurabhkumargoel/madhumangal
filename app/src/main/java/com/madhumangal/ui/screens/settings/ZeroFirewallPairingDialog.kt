package com.madhumangal.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.madhumangal.data.UserPreferences
import com.madhumangal.pairing.InvertedPairingServer
import com.madhumangal.pairing.KnockStatus
import com.madhumangal.pairing.PairingKnockSnapshot
import com.madhumangal.pairing.QrApprovalResult
import com.madhumangal.pairing.QrPairPayload
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ZeroFirewallPairingDialog(
    viewModel: MainViewModel,
    userPreferences: UserPreferences,
    onTokenPaired: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val phoneName = remember { android.os.Build.MODEL?.takeIf { it.isNotBlank() } ?: "Madhumangal-Phone" }
    val server = remember {
        InvertedPairingServer(
            phoneName = phoneName,
            isPcWhitelisted = { pcId -> pcId in userPreferences.whitelistedPcIds },
            persistPairing = { pcId, pcName, token, whitelisted, onDone ->
                scope.launch(Dispatchers.IO) {
                    viewModel.saveZeroFirewallPairing(pcId, pcName, whitelisted, token)
                    withContext(Dispatchers.Main) { onTokenPaired(token) }
                    onDone()
                }
            }
        )
    }

    LaunchedEffect(server) {
        withContext(Dispatchers.IO) {
            server.start()
        }
    }
    DisposableEffect(server) { onDispose { server.stop() } }

    val isRunning by server.isRunning.collectAsState()
    val actualPort by server.actualPort.collectAsState()
    val remainingSec by server.remainingSeconds.collectAsState()
    val hotspotCode by server.hotspotCode.collectAsState()
    val lanShortCode by server.lanShortCode.collectAsState()
    val localIp by server.localIp.collectAsState()
    val knocks by server.knocks.collectAsState()
    val pairedOutcome by server.pairedOutcome.collectAsState()
    val lastError by server.lastError.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var whitelistPc by remember { mutableStateOf(true) }
    var pastedUri by remember { mutableStateOf("") }
    var qrStatusMsg by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    val handleQrUri: (String) -> Unit = { raw ->
        if (pairedOutcome == null) {
            val parsed = QrPairPayload.parse(raw)
            if (parsed.isFailure) {
                qrStatusMsg = false to (parsed.exceptionOrNull()?.message ?: "Invalid QR URI")
            } else {
                val payload = parsed.getOrThrow()
                qrStatusMsg = when (val res = server.approveQrPayload(payload, whitelistPc)) {
                    is QrApprovalResult.Approved -> true to "Approved ${res.pcName}!"
                    is QrApprovalResult.WaitingForLaptopKnock -> true to "Scanned ${res.pcName} — waiting for laptop knock..."
                    is QrApprovalResult.Error -> false to res.message
                }
            }
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = DarkBackground,
            border = BorderStroke(1.dp, CardBorder),
            modifier = Modifier.fillMaxWidth(0.94f).heightIn(max = 650.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Zero-Firewall PC Pairing", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
                        val listeningUrl = if (!localIp.isNullOrBlank()) "http://$localIp:$actualPort" else "http://0.0.0.0:$actualPort"
                        val badge = when {
                            pairedOutcome != null -> "Paired & token saved!"
                            isRunning -> "Listening $listeningUrl • Code $hotspotCode • ${remainingSec}s"
                            lastError != null -> lastError!!
                            else -> "Starting listener on :9933..."
                        }
                        val badgeColor = when {
                            pairedOutcome != null -> Color(0xFF10B981)
                            lastError != null && !isRunning -> ActiveRed
                            else -> PrimaryBlue
                        }
                        Text(badge, fontSize = 11.sp, color = badgeColor)
                    }
                    TextButton(onClick = onDismiss) { Text("Close", color = TextMuted, fontSize = 12.sp) }
                }

                pairedOutcome?.let { outcome ->
                    Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFF10B981).copy(alpha = 0.14f), border = BorderStroke(1.dp, Color(0xFF10B981))) {
                        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Paired & token saved!", fontWeight = FontWeight.Bold, color = Color(0xFF10B981), fontSize = 13.sp)
                            Text("PC: ${outcome.pcName} (${outcome.pcId}) • Whitelisted: ${if (outcome.whitelisted) "Yes" else "No"}", fontSize = 11.sp, color = TextPrimary)
                        }
                    }
                }

                TabRow(selectedTabIndex = selectedTab, containerColor = SurfaceDark, contentColor = PrimaryBlue) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Scan PC QR", fontSize = 12.sp) })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Manual Code", fontSize = 12.sp) })
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Checkbox(checked = whitelistPc, onCheckedChange = { whitelistPc = it })
                    Text("Whitelist this PC (instant future verify)", fontSize = 12.sp, color = TextPrimary)
                }

                if (selectedTab == 0) {
                    ScanPcQrTab(
                        pastedUri = pastedUri,
                        onPastedUriChange = { pastedUri = it },
                        onQrDetected = handleQrUri,
                        qrStatusMsg = qrStatusMsg,
                        knocks = knocks
                    )
                } else {
                    ManualCodeTab(
                        hotspotCode = hotspotCode,
                        lanShortCode = lanShortCode,
                        localIp = localIp,
                        remainingSec = remainingSec,
                        knocks = knocks,
                        onApprove = { knockId -> server.approveCodeKnock(knockId, whitelistPc) },
                        onReject = { knockId -> server.rejectKnock(knockId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ScanPcQrTab(
    pastedUri: String,
    onPastedUriChange: (String) -> Unit,
    onQrDetected: (String) -> Unit,
    qrStatusMsg: Pair<Boolean, String>?,
    knocks: List<PairingKnockSnapshot>
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Run `python tools/pc_pair_client.py` on Windows (zero firewall prompts) and point your camera at its QR:", fontSize = 11.sp, color = TextMuted)
        FossQrScannerView(onQrDetected = onQrDetected)
        OutlinedTextField(
            value = pastedUri,
            onValueChange = onPastedUriChange,
            label = { Text("Paste QR Code Text (Fallback)", fontSize = 11.sp) },
            placeholder = { Text("madhu-pair://v1?id=...&name=...&sec=...&n=...", fontSize = 10.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp)
        )
        Button(
            onClick = { onQrDetected(pastedUri) },
            enabled = pastedUri.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth().height(44.dp)
        ) { Text("Pair from Pasted QR", color = DarkBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
        qrStatusMsg?.let { (ok, msg) ->
            Text(msg, fontSize = 11.sp, color = if (ok) Color(0xFF10B981) else ActiveRed)
        }
        knocks.filter { it.status == KnockStatus.PENDING }.forEach { k ->
            Surface(shape = RoundedCornerShape(8.dp), color = SurfaceDark, border = BorderStroke(1.dp, CardBorder), modifier = Modifier.fillMaxWidth()) {
                Text("Incoming laptop: ${k.pcName} • SAS ${k.sasCode}", fontSize = 11.sp, color = PrimaryBlue, modifier = Modifier.padding(8.dp))
            }
        }
    }
}

@Composable
private fun ManualCodeTab(
    hotspotCode: String,
    lanShortCode: String,
    localIp: String?,
    remainingSec: Int,
    knocks: List<PairingKnockSnapshot>,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(shape = RoundedCornerShape(10.dp), color = SurfaceDark, border = BorderStroke(1.dp, CardBorder), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Hotspot Code (Mobile Hotspot — Auto Gateway)", fontSize = 11.sp, color = TextMuted)
                Text(hotspotCode, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace, color = PrimaryBlue)
                Spacer(modifier = Modifier.height(4.dp))
                Text("Wi-Fi Short Code (${localIp ?: "Connect Wi-Fi"}) • ${remainingSec}s", fontSize = 11.sp, color = TextMuted)
                Text(lanShortCode, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = TextPrimary)
            }
        }
        knocks.filter { it.mode == "code" || it.status == KnockStatus.CODE_VERIFIED }.forEach { k ->
            Surface(shape = RoundedCornerShape(10.dp), color = SurfaceDark, border = BorderStroke(1.dp, CardBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${k.pcName} (${k.pcId}) • SAS ${k.sasCode}", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextPrimary)
                    Text("Status: ${k.status.name} (failed attempts: ${k.failedAttempts})", fontSize = 11.sp, color = TextMuted)
                    if (k.status == KnockStatus.CODE_VERIFIED) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { onApprove(k.knockId) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                modifier = Modifier.weight(1f).height(44.dp)
                            ) { Text("Approve", color = DarkBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                            OutlinedButton(
                                onClick = { onReject(k.knockId) },
                                modifier = Modifier.weight(1f).height(44.dp)
                            ) { Text("Reject", color = ActiveRed, fontSize = 12.sp) }
                        }
                    }
                }
            }
        }
    }
}
