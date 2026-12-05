package com.madhumangal.ui.screens.logs

import com.madhumangal.util.LogEntry
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure Kotlin builders for plain-text, fenced Markdown, and Binder-safe `text/plain`
 * exports used by the Logs Share long-press options menu.
 */
object LogsShareFormatter {

    const val MAX_BINDER_SHARE_CHARS = 200_000

    fun formatPlainTextFromFiles(
        files: List<File>,
        title: String = "Madhumangal Logs",
        exportedAt: String = currentTimestamp()
    ): String {
        val existing = files.filter { it.exists() }
        if (existing.isEmpty()) return ""
        return buildString {
            appendLine(title)
            appendLine("Sessions: ${existing.size} | Exported: $exportedAt")
            appendLine("=".repeat(52))
            for (file in existing) {
                appendLine()
                appendLine("--- ${file.name} (${file.length()} bytes) ---")
                appendLine(runCatching { file.readText() }.getOrElse { "[Read error: ${it.message}]" }.trimEnd())
            }
        }.trimEnd()
    }

    fun formatPlainTextFromEntries(
        entries: List<LogEntry>,
        filter: String = "ALL",
        sessionName: String = "active",
        exportedAt: String = currentTimestamp()
    ): String {
        if (entries.isEmpty()) return ""
        return buildString {
            appendLine("Madhumangal Session Logs ($sessionName)")
            appendLine("Filter: $filter | Entries: ${entries.size} | Exported: $exportedAt")
            appendLine("=".repeat(52))
            for (entry in entries) {
                appendLine("[${entry.timestamp}] [${entry.level}] [${entry.tag}] ${entry.message}")
            }
        }.trimEnd()
    }

    fun formatMarkdownFromFiles(
        files: List<File>,
        title: String = "Madhumangal Session Logs",
        exportedAt: String = currentTimestamp()
    ): String {
        val existing = files.filter { it.exists() }
        if (existing.isEmpty()) return ""
        return buildString {
            appendLine("# $title")
            appendLine()
            appendLine("- **Sessions:** ${existing.size}")
            appendLine("- **Exported At:** $exportedAt")
            for (file in existing) {
                appendLine()
                appendLine("## `${file.name}` (${file.length()} bytes)")
                appendLine()
                appendLine("```log")
                appendLine(runCatching { file.readText() }.getOrElse { "[Read error: ${it.message}]" }.trimEnd())
                appendLine("```")
            }
        }.trimEnd()
    }

    fun formatMarkdownFromEntries(
        entries: List<LogEntry>,
        filter: String = "ALL",
        sessionName: String = "active",
        exportedAt: String = currentTimestamp()
    ): String {
        if (entries.isEmpty()) return ""
        return buildString {
            appendLine("# Madhumangal Session Logs")
            appendLine()
            appendLine("- **Session:** `$sessionName`")
            appendLine("- **Filter:** `$filter`")
            appendLine("- **Entries:** ${entries.size}")
            appendLine("- **Exported At:** $exportedAt")
            appendLine()
            appendLine("```log")
            for (entry in entries) {
                appendLine("[${entry.timestamp}] [${entry.level}] [${entry.tag}] ${entry.message}")
            }
            appendLine("```")
        }.trimEnd()
    }

    /** Caps text safely below Android Binder's 1 MB transaction limit for `Intent.EXTRA_TEXT`. */
    fun buildShareTextPayload(rawText: String, maxChars: Int = MAX_BINDER_SHARE_CHARS): String {
        if (rawText.length <= maxChars) return rawText
        val suffix = "\n\n...[Truncated to stay within Android share size limit]..."
        val sliceLen = (maxChars - suffix.length).coerceAtLeast(0)
        return rawText.take(sliceLen) + suffix
    }

    private fun currentTimestamp(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
}
