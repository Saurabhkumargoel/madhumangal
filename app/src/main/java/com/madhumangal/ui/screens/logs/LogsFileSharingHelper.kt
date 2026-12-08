package com.madhumangal.ui.screens.logs

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.madhumangal.BuildConfig
import com.madhumangal.util.AppLogger
import com.madhumangal.util.LogEntry
import java.io.File

internal fun shareLogFiles(context: Context, files: List<File>, isHindi: Boolean) {
    val existing = files.filter { it.exists() }
    if (existing.isEmpty()) {
        Toast.makeText(
            context,
            if (isHindi) "शेयर करने के लिए कोई फ़ाइल नहीं मिली" else "No log files to share",
            Toast.LENGTH_SHORT
        ).show()
        return
    }
    try {
        val authority = "${BuildConfig.APPLICATION_ID}.fileprovider"
        if (existing.size == 1) {
            val file = existing.first()
            val uri = FileProvider.getUriForFile(context, authority, file)
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, file.name)
                type = "text/plain"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(
                    sendIntent,
                    if (isHindi) "लॉग फ़ाइल शेयर करें" else "Share Log File (${file.name})"
                )
            )
        } else {
            val uris = ArrayList(existing.map { FileProvider.getUriForFile(context, authority, it) })
            val sendIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                putExtra(Intent.EXTRA_SUBJECT, "Madhumangal Log Files (${existing.size})")
                type = "text/plain"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(
                    sendIntent,
                    if (isHindi) "${existing.size} लॉग फ़ाइलें शेयर करें" else "Share ${existing.size} Log Files"
                )
            )
        }
    } catch (e: Exception) {
        Toast.makeText(context, "Error sharing log files: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}

internal fun shareSessionOrFilteredLogFile(
    context: Context,
    selectedFilter: String,
    filteredLogs: List<LogEntry>,
    targetFile: File?,
    isHindi: Boolean
) {
    if (selectedFilter == "ALL" && targetFile != null && targetFile.exists()) {
        shareLogFiles(context, listOf(targetFile), isHindi)
        return
    }
    val text = if (selectedFilter != "ALL") {
        AppLogger.getFilteredLogsText(selectedFilter, filteredLogs)
    } else {
        AppLogger.getAllLogsText()
    }
    val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
    val outFile = File(exportDir, "log_export_${selectedFilter.lowercase()}_${System.currentTimeMillis()}.txt")
    outFile.writeText(text)
    shareLogFiles(context, listOf(outFile), isHindi)
}
