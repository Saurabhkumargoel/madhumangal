package com.madhumangal.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary

@Composable
fun SettingsSupportSection(isHindi: Boolean) {
    val context = LocalContext.current
    var isExpanded by remember { mutableStateOf(false) }
    var showSuggestionsBox by remember { mutableStateOf(false) }
    val channels = remember { SupportConfig.visibleChannels() }
    val emeraldAccent = Color(0xFF10B981)

    if (showSuggestionsBox) {
        SuggestionsBoxDialog(isHindi = isHindi, onDismiss = { showSuggestionsBox = false })
    }

    CollapsibleSettingsSection(
        title = if (isHindi) "सहायता एवं ओपन सोर्स" else "Support & Open Source",
        summaryBadge = "AGPL-3.0",
        badgeColor = emeraldAccent,
        icon = Icons.Default.FavoriteBorder,
        isExpanded = isExpanded,
        onToggle = { isExpanded = !isExpanded }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = if (isHindi) {
                    "100% ओपन-सोर्स, ऑफ़लाइन-प्रथम, शून्य विज्ञापन। स्वैच्छिक सहयोग विकास को स्वतंत्र रखता है।"
                } else {
                    "100% open-source, offline-first, zero ads. Voluntary support keeps development independent."
                },
                fontSize = 11.sp,
                color = TextMuted
            )
            OutlinedButton(
                onClick = { showSuggestionsBox = true },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.6f)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 44.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Start
                ) {
                    Icon(
                        imageVector = Icons.Default.Feedback,
                        contentDescription = null,
                        tint = PrimaryBlue,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isHindi) "सुझाव और फ़ीडबैक" else "Suggestions & Feedback",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                }
            }
            channels.forEach { channel ->
                SupportChannelButton(
                    channel = channel,
                    isHindi = isHindi,
                    accentColor = emeraldAccent,
                    onClick = { handleSupportChannelClick(context, channel, isHindi) }
                )
            }
        }
    }
}

@Composable
private fun SupportChannelButton(
    channel: SupportChannel,
    isHindi: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val tint = when (channel.kind) {
        SupportChannelKind.GITHUB_SPONSORS,
        SupportChannelKind.LIBERAPAY,
        SupportChannelKind.UPI -> accentColor
        SupportChannelKind.GITHUB_ISSUES,
        SupportChannelKind.GITHUB_STAR -> PrimaryBlue
    }
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, CardBorder),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 44.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            Icon(
                imageVector = iconForChannel(channel.kind),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isHindi) channel.labelHi else channel.label,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary
            )
        }
    }
}

private fun iconForChannel(kind: SupportChannelKind): ImageVector = when (kind) {
    SupportChannelKind.GITHUB_SPONSORS -> Icons.Default.Favorite
    SupportChannelKind.LIBERAPAY -> Icons.Default.VolunteerActivism
    SupportChannelKind.UPI -> Icons.Default.QrCode2
    SupportChannelKind.GITHUB_ISSUES -> Icons.Default.BugReport
    SupportChannelKind.GITHUB_STAR -> Icons.Default.StarOutline
}

private fun handleSupportChannelClick(
    context: Context,
    channel: SupportChannel,
    isHindi: Boolean
) {
    if (channel.kind == SupportChannelKind.UPI) {
        val upiUri = SupportConfig.buildUpiPaymentUri(channel.urlOrVpa) ?: return
        val launched = runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(upiUri)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        }.isSuccess
        if (!launched) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("UPI ID", channel.urlOrVpa))
            val msg = if (isHindi) {
                "कोई UPI ऐप नहीं मिला — UPI ID कॉपी किया गया: ${channel.urlOrVpa}"
            } else {
                "No UPI app found — copied UPI ID: ${channel.urlOrVpa}"
            }
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
        return
    }

    val opened = runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(channel.urlOrVpa)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }.isSuccess
    if (!opened) {
        val msg = if (isHindi) "लिंक खोलने के लिए ब्राउज़र नहीं मिला।" else "No browser available to open link."
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }
}
