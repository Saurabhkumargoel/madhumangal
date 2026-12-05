package com.madhumangal.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.screens.logs.ClearLogsConfirmDialog
import com.madhumangal.ui.screens.logs.DeleteLogFilesConfirmDialog
import com.madhumangal.ui.screens.logs.LogItemRow
import com.madhumangal.ui.screens.logs.LogExtensionRow
import com.madhumangal.ui.screens.logs.LogSessionManagePanel
import com.madhumangal.ui.screens.logs.LogTagFilterRow
import com.madhumangal.ui.screens.logs.LogsActiveSessionBar
import com.madhumangal.ui.screens.logs.LogsShareExtendedFab
import com.madhumangal.ui.screens.logs.LogsShareMenuTarget
import com.madhumangal.ui.screens.logs.LogsShareOptionsSheet
import com.madhumangal.ui.screens.logs.SessionDividerRow
import com.madhumangal.ui.screens.logs.executeCopyAndNotify
import com.madhumangal.ui.screens.logs.groupLogFilesByTimeGap
import com.madhumangal.ui.screens.logs.parseLogFileTimestamp
import com.madhumangal.ui.screens.logs.resolveLogShareTarget
import com.madhumangal.ui.screens.logs.resolveTargetMarkdown
import com.madhumangal.ui.screens.logs.resolveTargetPlainText
import com.madhumangal.ui.screens.logs.shareLogFiles
import com.madhumangal.ui.screens.logs.shareLogsAsPlainText
import com.madhumangal.ui.screens.logs.shareSessionOrFilteredLogFile
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary
import com.madhumangal.ui.viewmodel.MainViewModel
import com.madhumangal.util.AppLogger
import com.madhumangal.util.LogEntry
import java.io.File

private data class LogSection(val header: LogEntry?, val logs: List<LogEntry>)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LogsTab(
    viewModel: MainViewModel? = null,
    userPreferences: UserPreferences? = null,
    listState: LazyListState = rememberLazyListState(),
    isHindi: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val snackbarScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val logs by AppLogger.logsFlow.collectAsState()
    var selectedFilter by remember { mutableStateOf("ALL") }
    var isManageFilesExpanded by remember { mutableStateOf(false) }
    var selectedFiles by remember { mutableStateOf<Set<File>>(emptySet()) }
    var showClearLogsConfirm by remember { mutableStateOf(false) }
    var showDeleteFilesConfirm by remember { mutableStateOf(false) }
    var refreshFilesTrigger by remember { mutableStateOf(0) }
    var currentLogPage by remember { mutableStateOf(0) }
    var collapsedSeriesIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var activeShareMenuTarget by remember { mutableStateOf<LogsShareMenuTarget?>(null) }

    BackHandler(enabled = selectedFiles.isNotEmpty() || showClearLogsConfirm || showDeleteFilesConfirm) {
        when {
            showClearLogsConfirm -> showClearLogsConfirm = false
            showDeleteFilesConfirm -> showDeleteFilesConfirm = false
            selectedFiles.isNotEmpty() -> selectedFiles = emptySet()
        }
    }

    val logGapMinutes = userPreferences?.logGroupingGapMinutes ?: 5
    val filesPerPageSetting = userPreferences?.logFilesPerPage ?: 10
    val sessionFiles = remember(
        logs.size,
        isManageFilesExpanded,
        refreshFilesTrigger,
        userPreferences?.baseFolderPath,
        userPreferences?.logsFolderPath,
        userPreferences?.baseTreeUri
    ) { AppLogger.getSessionFiles(context) }
    val sortedSessionFiles = remember(sessionFiles) { sessionFiles.sortedByDescending { parseLogFileTimestamp(it) } }
    val totalFiles = sortedSessionFiles.size
    val pageSize = if (filesPerPageSetting <= 0) totalFiles.coerceAtLeast(1) else filesPerPageSetting
    val totalPages = if (totalFiles == 0) 1 else ((totalFiles + pageSize - 1) / pageSize)
    val safePage = currentLogPage.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
    val pagedFiles = if (totalFiles == 0) emptyList() else sortedSessionFiles.subList(safePage * pageSize, ((safePage + 1) * pageSize).coerceAtMost(totalFiles))
    val groupedSeries = remember(pagedFiles, logGapMinutes, isHindi) { groupLogFilesByTimeGap(pagedFiles, logGapMinutes, isHindi) }

    if (showClearLogsConfirm) {
        ClearLogsConfirmDialog(
            isHindi = isHindi,
            onDismiss = { showClearLogsConfirm = false },
            onConfirm = {
                AppLogger.clearLogs(context)
                showClearLogsConfirm = false
                Toast.makeText(context, if (isHindi) "लॉग साफ़ किए गए" else "Logs cleared", Toast.LENGTH_SHORT).show()
            }
        )
    }
    if (showDeleteFilesConfirm) {
        DeleteLogFilesConfirmDialog(
            selectedCount = selectedFiles.size,
            isHindi = isHindi,
            onDismiss = { showDeleteFilesConfirm = false },
            onConfirm = {
                val deleted = selectedFiles.count { it.delete() }
                selectedFiles = emptySet()
                refreshFilesTrigger++
                showDeleteFilesConfirm = false
                Toast.makeText(context, if (isHindi) "$deleted लॉग फ़ाइल हटाई गईं" else "Deleted $deleted log file(s)", Toast.LENGTH_SHORT).show()
            }
        )
    }

    val filteredLogs = remember(logs, selectedFilter) {
        when (selectedFilter) {
            "ALL" -> logs
            "ERROR" -> logs.filter { it.level == "ERROR" || it.level == "WARN" }
            "STT" -> logs.filter { it.tag == "STT" || it.tag == "STT_ENGINE" }
            "AUDIO" -> logs.filter { it.tag == "AUDIO" || it.tag == "SERVICE" }
            "AI" -> logs.filter { it.tag == "AI" }
            else -> logs
        }
    }

    LaunchedEffect(filteredLogs.size) {
        if (filteredLogs.isNotEmpty()) listState.animateScrollToItem(filteredLogs.size - 1)
    }

    val shareTarget = remember(sortedSessionFiles, selectedFiles, logGapMinutes, isHindi) {
        resolveLogShareTarget(sortedSessionFiles, selectedFiles, logGapMinutes, isHindi)
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().background(DarkBackground).padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(if (isHindi) "सिस्टम और एआई लॉग्स" else "System & AI Logs", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text(if (isHindi) "रीयल-टाइम बैकग्राउंड ऑडियो, वाक् व एआई घटनाएं" else "Real-time background audio, STT, and AI events", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                Surface(shape = RoundedCornerShape(12.dp), color = PrimaryBlue.copy(alpha = 0.15f), border = BorderStroke(1.dp, PrimaryBlue)) {
                    Text(if (isHindi) "${logs.size} प्रविष्टियां" else "${logs.size} entries", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = PrimaryBlue, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            val sessionFile = remember(
                logs.size,
                userPreferences?.baseFolderPath,
                userPreferences?.logsFolderPath,
                userPreferences?.baseTreeUri
            ) { AppLogger.getCurrentSessionFile() }
            LogsActiveSessionBar(
                context = context,
                sessionFile = sessionFile,
                selectedFilter = selectedFilter,
                filteredLogs = filteredLogs,
                isHindi = isHindi,
                onOpenShareMenu = { activeShareMenuTarget = it }
            )

            Spacer(modifier = Modifier.height(8.dp))
            LogExtensionRow(viewModel, userPreferences, isHindi)
            Spacer(modifier = Modifier.height(8.dp))

            LogSessionManagePanel(
                viewModel = viewModel,
                isHindi = isHindi,
                isExpanded = isManageFilesExpanded,
                onToggleExpanded = { isManageFilesExpanded = !isManageFilesExpanded },
                sessionFiles = sessionFiles,
                groupedSeries = groupedSeries,
                selectedFiles = selectedFiles,
                onSelectionChange = { selectedFiles = it },
                collapsedSeriesIds = collapsedSeriesIds,
                onToggleSeriesCollapse = { id -> collapsedSeriesIds = if (id in collapsedSeriesIds) collapsedSeriesIds - id else collapsedSeriesIds + id },
                logGapMinutes = logGapMinutes,
                filesPerPageSetting = filesPerPageSetting,
                safePage = safePage,
                totalPages = totalPages,
                currentPageFileCount = pagedFiles.size,
                totalFiles = totalFiles,
                onPageChange = { currentLogPage = it },
                onRequestDeleteSelected = { showDeleteFilesConfirm = true }
            )

            Spacer(modifier = Modifier.height(10.dp))
            LogTagFilterRow(selectedFilter, isHindi) { selectedFilter = it }
            Spacer(modifier = Modifier.height(10.dp))

            SelectionContainer {
                Card(
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                    border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(CardBorder))
                ) {
                    if (filteredLogs.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = if (logs.isEmpty()) (if (isHindi) "अभी तक कोई लॉग रिकॉर्ड नहीं हुआ।" else "No logs captured yet.\nStart recording to see activity.") else (if (isHindi) "'$selectedFilter' फ़िल्टर से कोई लॉग नहीं मिला।" else "No logs match '$selectedFilter' filter."),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        val logSections = remember(filteredLogs) { buildLogSections(filteredLogs) }
                        LazyColumn(state = listState, contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            logSections.forEachIndexed { index, section ->
                                if (section.header != null) {
                                    stickyHeader(key = "log_header_${index}_${section.header.timestamp}") {
                                        SessionDividerRow(
                                            entry = section.header,
                                            selectedFilter = selectedFilter,
                                            filteredLogs = filteredLogs,
                                            isHindi = isHindi,
                                            onLongPressShare = { targetFile ->
                                                activeShareMenuTarget = LogsShareMenuTarget(
                                                    title = targetFile?.name ?: "Session ($selectedFilter)",
                                                    files = listOfNotNull(targetFile),
                                                    entries = filteredLogs,
                                                    filter = selectedFilter,
                                                    useEntriesFallback = selectedFilter != "ALL" || targetFile == null
                                                )
                                            }
                                        )
                                    }
                                }
                                items(items = section.logs, key = { "${it.timestamp}_${it.tag}_${it.message.hashCode()}_${it.level}" }) { entry ->
                                    LogItemRow(entry)
                                }
                            }
                        }
                    }
                }
            }
        }

        val shareCount = shareTarget.files.size
        val badgeText = if (shareTarget.isExplicitSelection) {
            if (isHindi) "चयनित ($shareCount)" else "Selected ($shareCount)"
        } else {
            if (isHindi) "लाइव ($shareCount)" else "Live ($shareCount)"
        }
        LogsShareExtendedFab(
            badgeText = badgeText,
            isHindi = isHindi,
            onTapShareFiles = { shareLogFiles(context, shareTarget.files, isHindi) },
            onLongPressShareMenu = {
                activeShareMenuTarget = LogsShareMenuTarget(
                    title = badgeText,
                    files = shareTarget.files,
                    entries = filteredLogs,
                    filter = selectedFilter,
                    useEntriesFallback = shareTarget.files.isEmpty()
                )
            },
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 16.dp)
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)
        )
    }

    activeShareMenuTarget?.let { target ->
        LogsShareOptionsSheet(
            target = target,
            isHindi = isHindi,
            onShareFiles = {
                if (target.useEntriesFallback) {
                    shareSessionOrFilteredLogFile(context, target.filter, target.entries, target.files.firstOrNull(), isHindi)
                } else {
                    shareLogFiles(context, target.files, isHindi)
                }
            },
            onCopyPlainText = {
                executeCopyAndNotify(
                    context = context,
                    clipboardManager = clipboardManager,
                    scope = snackbarScope,
                    snackbarHostState = snackbarHostState,
                    text = resolveTargetPlainText(target),
                    successMessage = if (isHindi) "लॉग टेक्स्ट कॉपी हो गया" else "Plain text logs copied to clipboard",
                    emptyMessage = if (isHindi) "कॉपी करने के लिए कोई लॉग नहीं" else "No log text to copy"
                )
            },
            onCopyMarkdown = {
                executeCopyAndNotify(
                    context = context,
                    clipboardManager = clipboardManager,
                    scope = snackbarScope,
                    snackbarHostState = snackbarHostState,
                    text = resolveTargetMarkdown(target),
                    successMessage = if (isHindi) "Markdown लॉग कॉपी हो गया" else "Markdown (.md) logs copied to clipboard",
                    emptyMessage = if (isHindi) "कॉपी करने के लिए कोई लॉग नहीं" else "No log text to copy"
                )
            },
            onShareAsText = {
                shareLogsAsPlainText(context, target.title, resolveTargetPlainText(target), isHindi)
            },
            onDismiss = { activeShareMenuTarget = null }
        )
    }
}

private fun buildLogSections(filteredLogs: List<LogEntry>): List<LogSection> {
    val sections = mutableListOf<LogSection>()
    var currentHeader: LogEntry? = null
    var currentList = mutableListOf<LogEntry>()
    for (entry in filteredLogs) {
        val isHeader = entry.message.contains("=== New Session Started:") || entry.message.contains("Active session file:") || entry.message.contains("rolled over to new session:")
        if (isHeader) {
            if (currentHeader != null || currentList.isNotEmpty()) {
                sections.add(LogSection(currentHeader, currentList))
                currentList = mutableListOf()
            }
            currentHeader = entry
        } else {
            currentList.add(entry)
        }
    }
    if (currentHeader != null || currentList.isNotEmpty()) sections.add(LogSection(currentHeader, currentList))
    return sections
}
