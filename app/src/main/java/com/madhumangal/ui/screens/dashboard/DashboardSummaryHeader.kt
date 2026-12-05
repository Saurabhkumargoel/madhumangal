package com.madhumangal.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary
import com.madhumangal.util.AppStrings

@Composable
fun DashboardTopBar(
    isScrolled: Boolean,
    isHindi: Boolean,
    isRecording: Boolean,
    timerStr: String,
    onExportDashboard: (String) -> Unit,
    onToggleRecording: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = AppStrings.get("dashboard_title", isHindi),
            style = if (isScrolled) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            var isExportMenuOpen by remember { mutableStateOf(false) }
            Box {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.clickable { isExportMenuOpen = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.FileDownload,
                            contentDescription = "Export",
                            tint = TextPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            AppStrings.get("export", isHindi),
                            color = TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                DropdownMenu(
                    expanded = isExportMenuOpen,
                    onDismissRequest = { isExportMenuOpen = false },
                    modifier = Modifier.background(SurfaceDark)
                ) {
                    DropdownMenuItem(
                        text = { Text("Export as Markdown (.md)", color = TextPrimary, fontSize = 13.sp) },
                        onClick = {
                            isExportMenuOpen = false
                            onExportDashboard("md")
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Export as Webpage (.html)", color = TextPrimary, fontSize = 13.sp) },
                        onClick = {
                            isExportMenuOpen = false
                            onExportDashboard("html")
                        }
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isRecording) ActiveRed.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, if (isRecording) ActiveRed else CardBorder),
                modifier = Modifier.clickable { onToggleRecording() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Record Toggle",
                        tint = if (isRecording) ActiveRed else TextMuted,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (isRecording) "🔴 $timerStr" else (if (isHindi) "रिकॉर्ड" else "REC"),
                        color = if (isRecording) ActiveRed else TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Switch(
                        checked = isRecording,
                        onCheckedChange = { onToggleRecording() },
                        modifier = Modifier.scale(0.65f),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = ActiveRed,
                            uncheckedThumbColor = TextMuted,
                            uncheckedTrackColor = DarkBackground
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun DashboardSummarySection(
    isScrolled: Boolean,
    isHindi: Boolean,
    stats: DashboardSummaryStats
) {
    AnimatedVisibility(
        visible = !isScrolled,
        enter = expandVertically(animationSpec = tween(250)) + fadeIn(animationSpec = tween(250)),
        exit = shrinkVertically(animationSpec = tween(250)) + fadeOut(animationSpec = tween(250))
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            border = BorderStroke(1.dp, CardBorder)
        ) {
            Row(
                modifier = Modifier
                    .padding(14.dp)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(62.dp)) {
                    CircularProgressIndicator(
                        progress = { stats.progressFraction },
                        modifier = Modifier.fillMaxSize(),
                        strokeWidth = 6.dp,
                        color = PrimaryBlue,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Text(
                        text = "${(stats.progressFraction * 100).toInt()}%",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isHindi) "${stats.completedCount}/${stats.totalCount} पूर्ण" else "${stats.completedCount}/${stats.totalCount} Done",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (stats.completedCount > 0) Color(0xFF10B981) else TextPrimary
                        )
                        Text(
                            text = if (isHindi) "🚨 ${stats.urgentCount} जरूरी" else "🚨 ${stats.urgentCount} Urgent",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = if (stats.urgentCount > 0) ActiveRed else TextMuted
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isHindi) "⚡ ${stats.easyWinsCount} त्वरित कार्य" else "⚡ ${stats.easyWinsCount} Quick Wins",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (stats.easyWinsCount > 0) Color(0xFFF59E0B) else TextMuted
                        )
                        Text(
                            text = if (isHindi) "⏳ ${stats.pendingCount} लंबित" else "⏳ ${stats.pendingCount} Pending",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }
            }
        }
    }

    AnimatedVisibility(
        visible = isScrolled,
        enter = expandVertically(animationSpec = tween(200)) + fadeIn(animationSpec = tween(200)),
        exit = shrinkVertically(animationSpec = tween(200)) + fadeOut(animationSpec = tween(200))
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .padding(bottom = 6.dp),
            shape = RoundedCornerShape(10.dp),
            color = SurfaceDark,
            border = BorderStroke(1.dp, CardBorder)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(22.dp)) {
                    CircularProgressIndicator(
                        progress = { stats.progressFraction },
                        modifier = Modifier.fillMaxSize(),
                        strokeWidth = 3.dp,
                        color = PrimaryBlue,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
                val urgentText = if (stats.urgentCount > 0) {
                    if (isHindi) " • 🚨 ${stats.urgentCount} जरूरी" else " • 🚨 ${stats.urgentCount} urgent"
                } else ""
                Text(
                    text = if (isHindi) "${(stats.progressFraction * 100).toInt()}% • ${stats.completedCount}/${stats.totalCount} पूर्ण$urgentText • ${stats.pendingCount} लंबित"
                    else "${(stats.progressFraction * 100).toInt()}% • ${stats.completedCount}/${stats.totalCount} done$urgentText • ${stats.pendingCount} pending",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun ReorderModeBanner(
    visible: Boolean,
    isHindi: Boolean,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(visible = visible) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = AccentPurple.copy(alpha = 0.2f),
            border = BorderStroke(1.dp, AccentPurple),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp)
                .clickable(onClick = onDismiss)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isHindi) "↕️ पुन: व्यवस्थित मोड • समाप्त करने के लिए टैप करें" else "↕️ Reorder Mode • Tap here or back when done",
                    color = AccentPurple,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isHindi) "पूर्ण ✓" else "Done ✓",
                    color = AccentPurple,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
fun DashboardMainTabsRow(
    mainTabs: List<String>,
    selectedMainTab: Int,
    onSelectTab: (Int) -> Unit
) {
    ScrollableTabRow(
        selectedTabIndex = selectedMainTab,
        containerColor = DarkBackground,
        contentColor = PrimaryBlue,
        edgePadding = 0.dp,
        indicator = { tabPositions ->
            TabRowDefaults.SecondaryIndicator(
                modifier = Modifier.tabIndicatorOffset(tabPositions[selectedMainTab]),
                color = PrimaryBlue,
                height = 2.dp
            )
        },
        divider = {}
    ) {
        mainTabs.forEachIndexed { index, title ->
            Tab(
                selected = selectedMainTab == index,
                onClick = { onSelectTab(index) },
                text = {
                    Text(
                        text = title,
                        fontWeight = if (selectedMainTab == index) FontWeight.Bold else FontWeight.Normal,
                        color = if (selectedMainTab == index) PrimaryBlue else TextMuted,
                        fontSize = 13.sp
                    )
                }
            )
        }
    }
}
