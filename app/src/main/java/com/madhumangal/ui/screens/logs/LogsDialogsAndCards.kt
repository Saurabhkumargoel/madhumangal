package com.madhumangal.ui.screens.logs

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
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
import com.madhumangal.ui.viewmodel.MainViewModel
import com.madhumangal.util.AppLogger
import java.io.File

@Composable
internal fun ClearLogsConfirmDialog(
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isHindi) "🗑️ लॉग साफ़ करें?" else "🗑️ Clear All Logs?", fontWeight = FontWeight.Bold, color = TextPrimary) },
        text = { Text(if (isHindi) "क्या आप वाकई वर्तमान सत्र और मेमोरी से सभी लॉग हटाना चाहते हैं?" else "Are you sure you want to clear all in-memory and active session logs?", color = TextSecondary) },
        confirmButton = {
            Button(onClick = onConfirm, colors = ButtonDefaults.buttonColors(containerColor = ActiveRed)) {
                Text(if (isHindi) "साफ़ करें" else "Clear", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isHindi) "रद्द करें" else "Cancel", color = TextMuted) }
        },
        containerColor = SurfaceDark
    )
}

@Composable
internal fun DeleteLogFilesConfirmDialog(
    selectedCount: Int,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isHindi) "🗑️ चयनित फ़ाइलें हटाएं?" else "🗑️ Delete Selected Log Files?", fontWeight = FontWeight.Bold, color = TextPrimary) },
        text = { Text(if (isHindi) "क्या आप वाकई $selectedCount चयनित लॉग फ़ाइल(ओं) को स्थायी रूप से हटाना चाहते हैं?" else "Are you sure you want to permanently delete $selectedCount selected log file(s)?", color = TextSecondary) },
        confirmButton = {
            Button(onClick = onConfirm, colors = ButtonDefaults.buttonColors(containerColor = ActiveRed)) {
                Text(if (isHindi) "हटाएं" else "Delete", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isHindi) "रद्द करें" else "Cancel", color = TextMuted) }
        },
        containerColor = SurfaceDark
    )
}

@Composable
internal fun LogSessionManagePanel(
    viewModel: MainViewModel?,
    isHindi: Boolean,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    sessionFiles: List<File>,
    groupedSeries: List<LogSessionSeries>,
    selectedFiles: Set<File>,
    onSelectionChange: (Set<File>) -> Unit,
    collapsedSeriesIds: Set<String>,
    onToggleSeriesCollapse: (String) -> Unit,
    logGapMinutes: Int,
    filesPerPageSetting: Int,
    safePage: Int,
    totalPages: Int,
    currentPageFileCount: Int,
    totalFiles: Int,
    onPageChange: (Int) -> Unit,
    onRequestDeleteSelected: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, CardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpanded() },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Folder, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isHindi) "पुराने सत्र लॉग (${sessionFiles.size} फ़ाइलें)" else "Past Session Logs (${sessionFiles.size} files)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    if (selectedFiles.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(shape = RoundedCornerShape(4.dp), color = AccentPurple.copy(alpha = 0.2f)) {
                            Text("${selectedFiles.size} sel", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = AccentPurple, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                        }
                    }
                }
                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = "Toggle",
                    tint = TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }

            if (isExpanded) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            onSelectionChange(if (selectedFiles.size == sessionFiles.size) emptySet() else sessionFiles.toSet())
                        },
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text(
                            text = if (selectedFiles.size == sessionFiles.size) (if (isHindi) "चयन हटाएं" else "Deselect All") else (if (isHindi) "सभी चुनें" else "Select All"),
                            fontSize = 11.sp,
                            color = PrimaryBlue
                        )
                    }

                    if (selectedFiles.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedButton(
                                onClick = { shareLogFiles(context, selectedFiles.toList(), isHindi) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(11.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(if (isHindi) "फ़ाइलें (${selectedFiles.size})" else "Files (${selectedFiles.size})", fontSize = 10.sp, color = AccentPurple, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(AppLogger.exportSelectedSessionLogs(selectedFiles.toList())))
                                    Toast.makeText(context, "Copied ${selectedFiles.size} log(s)", Toast.LENGTH_SHORT).show()
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(11.dp))
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(".md", fontSize = 10.sp, color = Color(0xFF10B981), fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onRequestDeleteSelected,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = ActiveRed, modifier = Modifier.size(12.dp))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                FilterSelectorRow(
                    title = if (isHindi) "श्रृंखला गैप:" else "Series Gap:",
                    options = listOf(0 to (if (isHindi) "फ्लैट" else "Flat"), 2 to "2m", 5 to "5m", 15 to "15m", 30 to "30m", 60 to "1h"),
                    selectedValue = logGapMinutes,
                    activeColor = AccentPurple,
                    activeTextColor = Color.White,
                    onSelect = { viewModel?.updateLogGroupingGapMinutes(it) }
                )
                FilterSelectorRow(
                    title = if (isHindi) "प्रति पेज फ़ाइलें:" else "Files / Page:",
                    options = listOf(5 to "5", 10 to "10", 20 to "20", 50 to "50", 0 to (if (isHindi) "सभी" else "All")),
                    selectedValue = filesPerPageSetting,
                    activeColor = PrimaryBlue,
                    activeTextColor = DarkBackground,
                    onSelect = {
                        viewModel?.updateLogFilesPerPage(it)
                        onPageChange(0)
                    }
                )

                Spacer(modifier = Modifier.height(4.dp))
                if (sessionFiles.isEmpty()) {
                    Text(if (isHindi) "कोई पुरानी सत्र फ़ाइलें नहीं मिलीं" else "No past session log files found", fontSize = 11.sp, color = TextMuted, modifier = Modifier.padding(vertical = 4.dp))
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState())
                    ) {
                        groupedSeries.forEach { series ->
                            SeriesCard(
                                series = series,
                                isCollapsed = series.id in collapsedSeriesIds,
                                selectedFiles = selectedFiles,
                                onToggleCollapse = { onToggleSeriesCollapse(series.id) },
                                onSelectionChange = onSelectionChange
                            )
                        }
                    }
                }

                if (totalPages > 1 || totalFiles > 0) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { if (safePage > 0) onPageChange(safePage - 1) },
                            enabled = safePage > 0,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text(if (isHindi) "◀ पिछला" else "◀ Prev", fontSize = 10.sp)
                        }
                        Text(
                            text = formatPaginationSummary(safePage + 1, totalPages, currentPageFileCount, totalFiles, isHindi),
                            fontSize = 10.sp,
                            color = TextSecondary,
                            fontWeight = FontWeight.Medium
                        )
                        OutlinedButton(
                            onClick = { if (safePage < totalPages - 1) onPageChange(safePage + 1) },
                            enabled = safePage < totalPages - 1,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text(if (isHindi) "अगला ▶" else "Next ▶", fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }
}
