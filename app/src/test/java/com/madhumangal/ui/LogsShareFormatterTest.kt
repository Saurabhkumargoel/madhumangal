package com.madhumangal.ui

import com.madhumangal.ui.screens.logs.LogsShareFormatter
import com.madhumangal.util.LogEntry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LogsShareFormatterTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test(timeout = 15_000)
    fun `formatPlainTextFromFiles and formatMarkdownFromFiles format session files cleanly`() {
        val file1 = File(tempFolder.root, "session_20261205_130000.txt").apply {
            writeText("[13:00:00.001] [INFO] [STT] Ready\n[13:00:01.002] [ERROR] [MODEL] EACCES")
        }

        val plain = LogsShareFormatter.formatPlainTextFromFiles(
            files = listOf(file1),
            title = "Live (1)",
            exportedAt = "2026-12-05 13:05:00"
        )
        assertTrue(plain.contains("Live (1)"))
        assertTrue(plain.contains("--- session_20261205_130000.txt"))
        assertTrue(plain.contains("[ERROR] [MODEL] EACCES"))

        val md = LogsShareFormatter.formatMarkdownFromFiles(
            files = listOf(file1),
            title = "Live (1)",
            exportedAt = "2026-12-05 13:05:00"
        )
        assertTrue(md.contains("# Live (1)"))
        assertTrue(md.contains("## `session_20261205_130000.txt`"))
        assertTrue(md.contains("```log"))
        assertTrue(md.contains("```"))
    }

    @Test(timeout = 15_000)
    fun `formatPlainTextFromEntries and formatMarkdownFromEntries render filtered entries`() {
        val entries = listOf(
            LogEntry("13:01:00.000", "ERROR", "STT", "ERROR_AUDIO mic contention")
        )
        val plain = LogsShareFormatter.formatPlainTextFromEntries(entries, filter = "ERROR", sessionName = "s1.log")
        val md = LogsShareFormatter.formatMarkdownFromEntries(entries, filter = "ERROR", sessionName = "s1.log")

        assertTrue(plain.contains("Filter: ERROR"))
        assertTrue(plain.contains("[13:01:00.000] [ERROR] [STT] ERROR_AUDIO mic contention"))
        assertTrue(md.contains("- **Filter:** `ERROR`"))
        assertTrue(md.contains("```log"))
    }

    @Test(timeout = 15_000)
    fun `buildShareTextPayload caps oversized payloads below Binder limit`() {
        val huge = "A".repeat(250_000)
        val capped = LogsShareFormatter.buildShareTextPayload(huge, maxChars = 1000)
        assertTrue(capped.length <= 1000)
        assertTrue(capped.contains("Truncated"))
    }
}
