package com.madhumangal.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.core.kernel.PluginHealthEntry
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary

private val SheetBrush = Brush.verticalGradient(listOf(Color(0xFF0F141C), Color(0xFF07090E)))
private val SlateBorder = Color(0xFF222F3E)
private val CardFill = Color(0xFF111822)
private val HealthyGreen = Color(0xFF10B981)
private val DegradedAmber = Color(0xFFF59E0B)
private val UnavailableRed = Color(0xFFEF4444)

internal enum class HealthTone { HEALTHY, DEGRADED, UNAVAILABLE }

internal data class PluginHealthBadge(
    val label: String,
    val detail: String?,
    val tone: HealthTone
)

internal fun mapPluginHealthBadge(health: PluginHealth): PluginHealthBadge = when (health) {
    PluginHealth.Healthy -> PluginHealthBadge("Healthy", null, HealthTone.HEALTHY)
    is PluginHealth.Degraded -> PluginHealthBadge("Degraded", health.reason, HealthTone.DEGRADED)
    is PluginHealth.Unavailable -> {
        val detail = listOfNotNull(health.reason.takeIf { it.isNotBlank() }, health.actionRequired?.takeIf { it.isNotBlank() })
            .joinToString(" • ")
            .ifBlank { null }
        PluginHealthBadge("Unavailable", detail, HealthTone.UNAVAILABLE)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PluginManagerSheet(
    entries: List<PluginHealthEntry>,
    disabledPluginIds: Set<String>,
    pendingLanJobCount: Int,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onTogglePlugin: (pluginId: String, enabled: Boolean) -> Unit,
    onOpenSpeakers: () -> Unit,
    onOpenPendingJobs: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenAskCache: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var expansionState by remember { mutableStateOf(PluginSheetExpansionState.PEEK) }
    var lastToggleMs by remember { mutableLongStateOf(0L) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        containerColor = Color(0xFF0F141C),
        contentColor = TextPrimary
    ) {
        PluginManagerSheetContent(
            entries = entries,
            disabledPluginIds = disabledPluginIds,
            pendingLanJobCount = pendingLanJobCount,
            isRefreshing = isRefreshing,
            expansionState = expansionState,
            onChangeExpansion = { target ->
                val now = System.currentTimeMillis()
                if (target != expansionState && (now - lastToggleMs) >= 160L) {
                    lastToggleMs = now
                    expansionState = target
                }
            },
            onRefresh = onRefresh,
            onTogglePlugin = onTogglePlugin,
            onOpenSpeakers = onOpenSpeakers,
            onOpenPendingJobs = onOpenPendingJobs,
            onOpenSettings = onOpenSettings,
            onOpenAskCache = onOpenAskCache,
            onDismiss = onDismiss
        )
    }
}

@Composable
internal fun PluginManagerSheetContent(
    entries: List<PluginHealthEntry>,
    disabledPluginIds: Set<String>,
    pendingLanJobCount: Int,
    isRefreshing: Boolean,
    expansionState: PluginSheetExpansionState = PluginSheetExpansionState.PEEK,
    onChangeExpansion: (PluginSheetExpansionState) -> Unit = {},
    onRefresh: () -> Unit,
    onTogglePlugin: (pluginId: String, enabled: Boolean) -> Unit,
    onOpenSpeakers: () -> Unit,
    onOpenPendingJobs: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenAskCache: () -> Unit = {},
    onDismiss: () -> Unit
) {
    var selectedPluginId by remember { mutableStateOf<String?>(null) }
    var cumulativeDragY by remember { mutableFloatStateOf(0f) }
    val currentExpansion by rememberUpdatedState(expansionState)
    val currentOnChangeExpansion by rememberUpdatedState(onChangeExpansion)
    val heightFraction by animateFloatAsState(
        targetValue = expansionState.sheetHeightFraction(),
        animationSpec = tween(durationMillis = 200),
        label = "plugin_sheet_height"
    )
    val selectedEntry = selectedPluginId?.let { id -> entries.firstOrNull { it.plugin.pluginId == id } }

    selectedEntry?.let { entry ->
        PluginDetailHelpDialog(
            entry = entry,
            isEnabled = entry.plugin.pluginId !in disabledPluginIds,
            isRefreshing = isRefreshing,
            onTogglePlugin = { enabled -> onTogglePlugin(entry.plugin.pluginId, enabled) },
            onRefreshHealth = onRefresh,
            onOpenSpeakers = onOpenSpeakers,
            onOpenPendingJobs = onOpenPendingJobs,
            onOpenSettings = onOpenSettings,
            onOpenAskCache = onOpenAskCache,
            onDismiss = { selectedPluginId = null }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(heightFraction)
            .background(SheetBrush)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { cumulativeDragY = 0f },
                        onVerticalDrag = { _, dragAmount -> cumulativeDragY += dragAmount },
                        onDragEnd = {
                            val next = PluginSheetExpansionState.resolveDragTransition(currentExpansion, cumulativeDragY)
                            if (next != currentExpansion) currentOnChangeExpansion(next)
                            cumulativeDragY = 0f
                        },
                        onDragCancel = { cumulativeDragY = 0f }
                    )
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = SlateBorder,
                modifier = Modifier
                    .width(42.dp)
                    .height(4.dp)
                    .clickable { onChangeExpansion(expansionState.toggle()) }
            ) {}
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Plugin Manager", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    val issueCount = entries.count { it.health !is PluginHealth.Healthy }
                    val subtitle = if (issueCount > 0) {
                        "${entries.size} registered • $issueCount need attention • Tap for help"
                    } else {
                        "${entries.size} registered • Swipe up to expand"
                    }
                    Text(subtitle, color = if (issueCount > 0) DegradedAmber else TextSecondary, fontSize = 12.sp)
                }
                IconButton(
                    onClick = { onChangeExpansion(expansionState.toggle()) },
                    modifier = Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                ) {
                    Icon(
                        imageVector = if (expansionState == PluginSheetExpansionState.EXPANDED) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                        contentDescription = if (expansionState == PluginSheetExpansionState.EXPANDED) "Collapse plugin manager" else "Expand plugin manager",
                        tint = TextSecondary
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    enabled = !isRefreshing,
                    modifier = Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh health", tint = PrimaryBlue)
                }
                OutlinedButton(
                    onClick = onDismiss,
                    border = BorderStroke(1.dp, SlateBorder),
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                ) {
                    Text("Done", color = TextPrimary, fontSize = 12.sp)
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onOpenSpeakers,
                border = BorderStroke(1.dp, SlateBorder),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 44.dp)
            ) {
                Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = HealthyGreen)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Speakers", color = TextPrimary, fontSize = 12.sp, maxLines = 1)
            }
            OutlinedButton(
                onClick = onOpenPendingJobs,
                border = BorderStroke(1.dp, if (pendingLanJobCount > 0) DegradedAmber else SlateBorder),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 44.dp)
            ) {
                Icon(Icons.Default.CloudQueue, contentDescription = null, tint = PrimaryBlue)
                Spacer(modifier = Modifier.width(6.dp))
                val label = if (pendingLanJobCount > 0) "LAN Queue ($pendingLanJobCount)" else "LAN Queue"
                Text(label, color = TextPrimary, fontSize = 12.sp, maxLines = 1)
            }
        }

        if (entries.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                Text("No plugins registered.", color = TextMuted, fontSize = 13.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(entries, key = { it.plugin.pluginId }) { entry ->
                    PluginHealthCard(
                        entry = entry,
                        isEnabled = entry.plugin.pluginId !in disabledPluginIds,
                        onInspect = { selectedPluginId = entry.plugin.pluginId },
                        onToggle = { enabled -> onTogglePlugin(entry.plugin.pluginId, enabled) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PluginHealthCard(
    entry: PluginHealthEntry,
    isEnabled: Boolean,
    onInspect: () -> Unit,
    onToggle: (Boolean) -> Unit
) {
    val badge = mapPluginHealthBadge(entry.health)
    val badgeColor = when (badge.tone) {
        HealthTone.HEALTHY -> HealthyGreen
        HealthTone.DEGRADED -> DegradedAmber
        HealthTone.UNAVAILABLE -> UnavailableRed
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CardFill,
        border = BorderStroke(1.dp, if (badge.tone != HealthTone.HEALTHY) badgeColor.copy(alpha = 0.45f) else SlateBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onInspect)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(entry.plugin.displayName, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Icon(
                        imageVector = Icons.Default.HelpOutline,
                        contentDescription = "Inspect plugin",
                        tint = if (badge.tone == HealthTone.HEALTHY) TextMuted else badgeColor,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(entry.plugin.category.name, color = TextMuted, fontSize = 11.sp)
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = badgeColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = badge.label,
                            color = badgeColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (badge.detail != null) {
                    Text(
                        text = "${badge.detail} • Tap for fix steps",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Switch(
                checked = isEnabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = HealthyGreen),
                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 44.dp)
            )
        }
    }
}
