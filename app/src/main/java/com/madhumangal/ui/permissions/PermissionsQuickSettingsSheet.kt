package com.madhumangal.ui.permissions

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary

private val GrantedGreen = Color(0xFF10B981)
private val WarningAmber = Color(0xFFF59E0B)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionsQuickSettingsSheet(
    isHindi: Boolean,
    onStateRefreshed: (PermissionQuickState) -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceDark
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = PrimaryBlue,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isHindi) "अनुमतियाँ त्वरित सेटिंग्स" else "Permissions Quick Settings",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                ) {
                    Text(if (isHindi) "बंद करें" else "Close", fontSize = 12.sp, color = TextPrimary)
                }
            }

            PermissionsQuickChecklistContent(
                isHindi = isHindi,
                onStateRefreshed = onStateRefreshed
            )
        }
    }
}

@Composable
fun PermissionsQuickChecklistContent(
    isHindi: Boolean,
    onStateRefreshed: (PermissionQuickState) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var refreshTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val quickState = remember(refreshTick) {
        PermissionQuickStateEvaluator.evaluate(context).also(onStateRefreshed)
    }

    val runtimeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshTick++
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PermissionSummaryBanner(quickState = quickState, isHindi = isHindi)

        PermissionGroupHeader(
            title = if (isHindi) "मुख्य अनुमतियाँ (Core)" else "Core Permissions",
            ungrantedCount = quickState.coreUngrantedCount,
            isHindi = isHindi
        )
        quickState.coreItems.forEach { item ->
            PermissionQuickRow(
                item = item,
                isHindi = isHindi,
                onGrant = {
                    PermissionActionHelper.launchSingleGrant(context, item.id) { perms ->
                        runtimeLauncher.launch(perms)
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        PermissionGroupHeader(
            title = if (isHindi) "वैकल्पिक अनुमतियाँ (Optional)" else "Optional Permissions",
            ungrantedCount = quickState.optionalUngrantedCount,
            isHindi = isHindi
        )
        quickState.optionalItems.forEach { item ->
            PermissionQuickRow(
                item = item,
                isHindi = isHindi,
                onGrant = {
                    PermissionActionHelper.launchSingleGrant(context, item.id) { perms ->
                        runtimeLauncher.launch(perms)
                    }
                }
            )
        }
    }
}

@Composable
private fun PermissionSummaryBanner(quickState: PermissionQuickState, isHindi: Boolean) {
    val ungranted = quickState.ungrantedCount
    val accent = if (ungranted == 0) GrantedGreen else WarningAmber
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (ungranted == 0) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (ungranted == 0) {
                    if (isHindi) "सभी मुख्य और वैकल्पिक अनुमतियाँ सक्रिय हैं" else "All Core & Optional permissions granted"
                } else {
                    if (isHindi) "$ungranted अनुमतियाँ अभी नहीं दी गई हैं — नीचे से 1-टैप में दें"
                    else "$ungranted permission(s) Not Granted — tap Grant/Fix anytime"
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent
            )
        }
    }
}

@Composable
private fun PermissionGroupHeader(title: String, ungrantedCount: Int, isHindi: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        if (ungrantedCount > 0) {
            Text(
                text = if (isHindi) "$ungrantedCount बाकी" else "$ungrantedCount missing",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = WarningAmber
            )
        }
    }
}

@Composable
private fun PermissionQuickRow(
    item: PermissionItemState,
    isHindi: Boolean,
    onGrant: () -> Unit
) {
    val statusColor = if (item.isGranted) GrantedGreen else ActiveRed
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (item.isGranted) Color(0xFF0E1621) else Color(0xFF1A1216),
        border = BorderStroke(1.dp, if (item.isGranted) Color(0xFF1E293B) else ActiveRed.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = item.title(isHindi),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = statusColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = if (item.isGranted) {
                                if (isHindi) "अनुमत" else "Granted"
                            } else {
                                if (isHindi) "बाकी" else "Not Granted"
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = item.description(isHindi),
                    fontSize = 11.sp,
                    color = TextMuted
                )
            }
            if (!item.isGranted) {
                Button(
                    onClick = onGrant,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                    modifier = Modifier.defaultMinSize(minHeight = 38.dp)
                ) {
                    Text(
                        text = if (isHindi) "अनुमति दें" else "Grant",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Granted",
                    tint = GrantedGreen,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
