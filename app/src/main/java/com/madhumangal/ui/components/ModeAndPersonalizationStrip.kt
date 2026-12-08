package com.madhumangal.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary

/**
 * Curated compact top control strip exposing the 3 operating modes (`Interrupt | Reply | Record`),
 * the single master `Personalised` mode toggle, and the `Process Now` batch action in RECORD mode.
 */
@Composable
fun ModeAndPersonalizationStrip(
    operatingMode: String,
    isPersonalizedEnabled: Boolean,
    isHindi: Boolean,
    onSelectMode: (String) -> Unit,
    onTogglePersonalized: (Boolean) -> Unit,
    onProcessBatchNow: () -> Unit,
    pendingJobsCount: Int = 0,
    ungrantedPermissionsCount: Int = 0,
    onOpenPlugins: (() -> Unit)? = null,
    onOpenPendingJobs: (() -> Unit)? = null,
    onOpenPermissions: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val activeAccent = Color(0xFF10B981)
    val panelBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF0F141C), Color(0xFF07090E))
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(panelBrush)
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val modes = listOf(
                "INTERRUPT" to (if (isHindi) "बाधा" else "Interrupt"),
                "REPLY" to (if (isHindi) "उत्तर" else "Reply"),
                "RECORD" to (if (isHindi) "रिकॉर्ड" else "Record")
            )
            modes.forEach { (modeId, label) ->
                val selected = operatingMode.equals(modeId, ignoreCase = true)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) activeAccent.copy(alpha = 0.18f) else Color(0xFF111824),
                    border = BorderStroke(1.dp, if (selected) activeAccent else Color(0xFF222F3E)),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 44.dp)
                        .clickable { onSelectMode(modeId) }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) activeAccent else TextPrimary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .defaultMinSize(minHeight = 44.dp)
                    .clickable { onTogglePersonalized(!isPersonalizedEnabled) }
                    .padding(end = 8.dp)
            ) {
                Checkbox(
                    checked = isPersonalizedEnabled,
                    onCheckedChange = { onTogglePersonalized(it) },
                    colors = CheckboxDefaults.colors(
                        checkedColor = activeAccent,
                        uncheckedColor = CardBorder
                    ),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isHindi) "पर्सनलाइज़्ड मोड" else "Personalised Mode",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isPersonalizedEnabled) activeAccent else TextSecondary
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onOpenPendingJobs != null && pendingJobsCount > 0) {
                    OutlinedButton(
                        onClick = onOpenPendingJobs,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                        modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                    ) {
                        Text(
                            text = "Queue ($pendingJobsCount)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFF59E0B)
                        )
                    }
                }
                if (operatingMode.equals("RECORD", ignoreCase = true)) {
                    OutlinedButton(
                        onClick = onProcessBatchNow,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Color(0xFF222F3E)),
                        modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                    ) {
                        Text(
                            text = if (isHindi) "अभी प्रोसेस करें" else "Process Now",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = activeAccent
                        )
                    }
                }
                if (onOpenPermissions != null) {
                    val hasMissing = ungrantedPermissionsCount > 0
                    val badgeColor = Color(0xFFF59E0B)
                    OutlinedButton(
                        onClick = onOpenPermissions,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            1.dp,
                            if (hasMissing) badgeColor else Color(0xFF222F3E)
                        ),
                        modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = if (isHindi) "अनुमतियाँ" else "Permissions",
                                tint = if (hasMissing) badgeColor else activeAccent,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (isHindi) "अनुमतियाँ" else "Perms",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (hasMissing) badgeColor else TextPrimary
                            )
                            if (hasMissing) {
                                Surface(
                                    shape = CircleShape,
                                    color = badgeColor
                                ) {
                                    Text(
                                        text = "$ungrantedPermissionsCount",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF07090E),
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                if (onOpenPlugins != null) {
                    OutlinedButton(
                        onClick = onOpenPlugins,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Color(0xFF222F3E)),
                        modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                    ) {
                        Text(
                            text = if (isHindi) "प्लगइन" else "Plugins",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                    }
                }
            }
        }
    }
}
