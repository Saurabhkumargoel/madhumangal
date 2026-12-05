package com.madhumangal.ui.screens.logs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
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
import com.madhumangal.util.AppLogger
import com.madhumangal.util.LogEntry
import java.io.File
import java.util.Locale

@Composable
internal fun FilterSelectorRow(
    title: String,
    options: List<Pair<Int, String>>,
    selectedValue: Int,
    activeColor: Color,
    activeTextColor: Color,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = title, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEach { (value, label) ->
                val isSelected = selectedValue == value
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isSelected) activeColor else Color.Transparent,
                    border = BorderStroke(1.dp, if (isSelected) activeColor else CardBorder),
                    modifier = Modifier.clickable { onSelect(value) }
                ) {
                    Text(
                        text = label,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) activeTextColor else TextPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun SeriesCard(
    series: LogSessionSeries,
    isCollapsed: Boolean,
    selectedFiles: Set<File>,
    onToggleCollapse: () -> Unit,
    onSelectionChange: (Set<File>) -> Unit
) {
    val allInSeriesSelected = series.files.isNotEmpty() && series.files.all { it in selectedFiles }
    val someInSeriesSelected = series.files.any { it in selectedFiles }
    val seriesKb = String.format(Locale.US, "%.1f KB", series.totalSizeBytes / 1024f)

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, if (allInSeriesSelected) PrimaryBlue.copy(alpha = 0.7f) else CardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onToggleCollapse() },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = allInSeriesSelected,
                    onCheckedChange = { chk ->
                        onSelectionChange(if (chk) selectedFiles + series.files else selectedFiles - series.files.toSet())
                    },
                    colors = CheckboxDefaults.colors(
                        checkedColor = PrimaryBlue,
                        uncheckedColor = if (someInSeriesSelected) AccentPurple else CardBorder
                    ),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(series.title, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (allInSeriesSelected) PrimaryBlue else TextPrimary, maxLines = 1)
                    Text("${series.files.size} ${if (series.files.size == 1) "file" else "files"} • $seriesKb", fontSize = 9.sp, color = TextMuted)
                }
                Icon(
                    imageVector = if (isCollapsed) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                    contentDescription = "Expand Series",
                    tint = TextMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
            if (!isCollapsed) {
                Spacer(modifier = Modifier.height(4.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(start = 22.dp)) {
                    series.files.forEach { file ->
                        val checked = file in selectedFiles
                        val kb = String.format(Locale.US, "%.1f KB", file.length() / 1024f)
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                onSelectionChange(if (checked) selectedFiles - file else selectedFiles + file)
                            }.padding(vertical = 1.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { chk -> onSelectionChange(if (chk) selectedFiles + file else selectedFiles - file) },
                                colors = CheckboxDefaults.colors(checkedColor = PrimaryBlue),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(file.name, fontSize = 10.sp, color = if (checked) PrimaryBlue else TextSecondary, modifier = Modifier.weight(1f), maxLines = 1)
                            Text(kb, fontSize = 9.sp, color = TextMuted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SessionDividerRow(
    entry: LogEntry,
    selectedFilter: String = "ALL",
    filteredLogs: List<LogEntry> = emptyList(),
    isHindi: Boolean = false
) {
    val context = LocalContext.current
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = RoundedCornerShape(8.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.5f)),
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("⚡", fontSize = 12.sp)
            Spacer(modifier = Modifier.width(6.dp))
            Text(entry.message.trim(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = PrimaryBlue, modifier = Modifier.weight(1f))
            Button(
                onClick = {
                    val sessionName = when {
                        entry.message.contains("=== New Session Started: ") -> entry.message.substringAfter("=== New Session Started: ").substringBefore(" ===").trim()
                        entry.message.contains("Active session file: ") -> File(entry.message.substringAfter("Active session file: ").trim()).name
                        entry.message.contains("rolled over to new session: ") -> entry.message.substringAfter("rolled over to new session: ").trim()
                        else -> "session.log"
                    }
                    val targetFile = AppLogger.getSessionFiles(context).find { it.name == sessionName }
                    shareSessionOrFilteredLogFile(context, selectedFilter, filteredLogs, targetFile, isHindi)
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                shape = RoundedCornerShape(6.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
            ) {
                Icon(Icons.Default.Share, contentDescription = "Share Session", tint = DarkBackground, modifier = Modifier.size(11.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (isHindi) "शेयर" else "Share", color = DarkBackground, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(entry.timestamp, fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = TextMuted)
        }
    }
}

@Composable
internal fun LogItemRow(entry: LogEntry) {
    val levelColor = when (entry.level) {
        "ERROR" -> ActiveRed
        "WARN" -> Color(0xFFF59E0B)
        "DEBUG" -> AccentPurple
        else -> PrimaryBlue
    }
    val tagBgColor = when (entry.tag) {
        "STT" -> PrimaryBlue.copy(alpha = 0.2f)
        "AUDIO", "SERVICE" -> Color(0xFF10B981).copy(alpha = 0.2f)
        "AI" -> AccentPurple.copy(alpha = 0.2f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
        Text(entry.timestamp, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = TextMuted, modifier = Modifier.width(72.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Surface(shape = RoundedCornerShape(4.dp), color = levelColor.copy(alpha = 0.2f)) {
            Text(entry.level.take(1), style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = levelColor, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
        }
        Spacer(modifier = Modifier.width(6.dp))
        Surface(shape = RoundedCornerShape(4.dp), color = tagBgColor) {
            Text(entry.tag, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(entry.message, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = if (entry.level == "ERROR") ActiveRed else TextPrimary, lineHeight = 15.sp, modifier = Modifier.weight(1f))
    }
}
