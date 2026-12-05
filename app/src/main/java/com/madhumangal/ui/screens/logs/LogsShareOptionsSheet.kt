package com.madhumangal.ui.screens.logs

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.util.AppLogger
import com.madhumangal.util.LogEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File

internal data class LogsShareMenuTarget(
    val title: String,
    val files: List<File>,
    val entries: List<LogEntry>,
    val filter: String,
    val useEntriesFallback: Boolean
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LogsActiveSessionBar(
    context: Context,
    sessionFile: File?,
    selectedFilter: String,
    filteredLogs: List<LogEntry>,
    isHindi: Boolean,
    onOpenShareMenu: (LogsShareMenuTarget) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isHindi) "📄 सक्रिय: ${sessionFile?.name ?: "session_active.log"}" else "📄 Active: ${sessionFile?.name ?: "session_active.log"}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlue
                )
                Text(
                    text = sessionFile?.absolutePath ?: "App logs directory",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    fontSize = 10.sp
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = {
                        AppLogger.startNewSession(context)
                        Toast.makeText(context, if (isHindi) "नया सत्र लॉग शुरू हुआ" else "Started new session log file", Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlue)
                ) { Text(if (isHindi) "➕ नया लॉग" else "➕ New Log", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.7f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .combinedClickable(
                            onClick = { shareSessionOrFilteredLogFile(context, selectedFilter, filteredLogs, sessionFile, isHindi) },
                            onLongClick = {
                                onOpenShareMenu(
                                    LogsShareMenuTarget(
                                        title = sessionFile?.name ?: "Active Session ($selectedFilter)",
                                        files = listOfNotNull(sessionFile),
                                        entries = filteredLogs,
                                        filter = selectedFilter,
                                        useEntriesFallback = selectedFilter != "ALL" || sessionFile == null
                                    )
                                )
                            }
                        )
                ) {
                    Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Share, contentDescription = "Share Logs", tint = Color(0xFF10B981), modifier = Modifier.size(12.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(if (isHindi) "शेयर" else "Share", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10B981))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LogsShareExtendedFab(
    badgeText: String,
    isHindi: Boolean,
    onTapShareFiles: () -> Unit,
    onLongPressShareMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AccentPurple,
        contentColor = Color.White,
        shadowElevation = 6.dp,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onTapShareFiles, onLongClick = onLongPressShareMenu)
    ) {
        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Share, contentDescription = "Share Session Files", modifier = Modifier.size(18.dp), tint = Color.White)
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(text = badgeText, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(
                    text = if (isHindi) "टैप: फ़ाइलें • होल्ड: और" else "Tap: Files • Hold: More",
                    fontSize = 9.sp,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }
        }
    }
}

internal fun executeCopyAndNotify(
    context: Context,
    clipboardManager: ClipboardManager,
    scope: CoroutineScope,
    snackbarHostState: SnackbarHostState,
    text: String,
    successMessage: String,
    emptyMessage: String
) {
    if (text.isNotBlank()) {
        clipboardManager.setText(AnnotatedString(text))
        scope.launch { snackbarHostState.showSnackbar(successMessage) }
    } else {
        Toast.makeText(context, emptyMessage, Toast.LENGTH_SHORT).show()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LogsShareOptionsSheet(
    target: LogsShareMenuTarget,
    isHindi: Boolean,
    onShareFiles: () -> Unit,
    onCopyPlainText: () -> Unit,
    onCopyMarkdown: () -> Unit,
    onShareAsText: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (isHindi) "लॉग शेयर विकल्प" else "Share Log Options",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Text(
                text = target.title,
                fontSize = 11.sp,
                color = TextMuted
            )
            Spacer(modifier = Modifier.height(2.dp))

            ShareOptionRow(
                icon = Icons.Default.AttachFile,
                tint = AccentPurple,
                title = if (isHindi) "फ़ाइलें शेयर करें" else "Share Files",
                subtitle = if (isHindi) "अन्य ऐप्स को लॉग फ़ाइल भेजें (FileProvider)" else "Send files to other apps via system chooser",
                onClick = { onDismiss(); onShareFiles() }
            )
            ShareOptionRow(
                icon = Icons.Default.ContentCopy,
                tint = PrimaryBlue,
                title = if (isHindi) "सादा टेक्स्ट कॉपी करें" else "Copy Plain Text",
                subtitle = if (isHindi) "क्लिपबोर्ड पर फ़ॉर्मेटेड लॉग कॉपी करें" else "Copy formatted plain text logs to clipboard",
                onClick = { onDismiss(); onCopyPlainText() }
            )
            ShareOptionRow(
                icon = Icons.Default.Code,
                tint = Color(0xFF10B981),
                title = if (isHindi) "Markdown (.md) कॉपी करें" else "Copy Markdown (.md)",
                subtitle = if (isHindi) "फ़ेंस्ड Markdown रिपोर्ट कॉपी करें" else "Copy fenced Markdown report to clipboard",
                onClick = { onDismiss(); onCopyMarkdown() }
            )
            ShareOptionRow(
                icon = Icons.Default.Share,
                tint = Color(0xFFF59E0B),
                title = if (isHindi) "टेक्स्ट के रूप में शेयर करें" else "Share as Text",
                subtitle = if (isHindi) "सीधे चैट या AI ऐप में टेक्स्ट भेजें" else "Send plain text directly to chat or AI apps",
                onClick = { onDismiss(); onShareAsText() }
            )
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun ShareOptionRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF111824),
        border = BorderStroke(1.dp, CardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Text(subtitle, fontSize = 11.sp, color = TextMuted)
            }
        }
    }
}

internal fun resolveTargetPlainText(target: LogsShareMenuTarget): String {
    val existing = target.files.filter { it.exists() }
    return if (!target.useEntriesFallback && existing.isNotEmpty()) {
        LogsShareFormatter.formatPlainTextFromFiles(existing, target.title)
    } else {
        LogsShareFormatter.formatPlainTextFromEntries(
            entries = target.entries,
            filter = target.filter,
            sessionName = existing.firstOrNull()?.name ?: "active"
        )
    }
}

internal fun resolveTargetMarkdown(target: LogsShareMenuTarget): String {
    val existing = target.files.filter { it.exists() }
    return if (!target.useEntriesFallback && existing.isNotEmpty()) {
        LogsShareFormatter.formatMarkdownFromFiles(existing, target.title)
    } else {
        LogsShareFormatter.formatMarkdownFromEntries(
            entries = target.entries,
            filter = target.filter,
            sessionName = existing.firstOrNull()?.name ?: "active"
        )
    }
}

internal fun shareLogsAsPlainText(context: Context, subject: String, rawText: String, isHindi: Boolean) {
    if (rawText.isBlank()) {
        Toast.makeText(
            context,
            if (isHindi) "शेयर करने के लिए कोई लॉग नहीं है" else "No log text to share",
            Toast.LENGTH_SHORT
        ).show()
        return
    }
    val payload = LogsShareFormatter.buildShareTextPayload(rawText)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, payload)
    }
    runCatching {
        context.startActivity(
            Intent.createChooser(intent, if (isHindi) "टेक्स्ट के रूप में शेयर करें" else "Share Logs as Text")
        )
    }.onFailure {
        Toast.makeText(context, "Unable to share text: ${it.message}", Toast.LENGTH_SHORT).show()
    }
}
