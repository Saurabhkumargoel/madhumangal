package com.madhumangal.ui

import com.madhumangal.ui.screens.logs.formatPaginationSummary
import com.madhumangal.ui.screens.logs.resolveLogShareTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LogsTabUXTest {

    @Test
    fun `resolveLogShareTarget defaults to latest nearby session series across pages`() {
        val latestA = File("session_20261204_150400.log")
        val latestB = File("session_20261204_150000.log")
        val olderSession = File("session_20261204_120000.log")
        val sortedDesc = listOf(latestA, latestB, olderSession)

        val target = resolveLogShareTarget(
            sortedSessionFiles = sortedDesc,
            selectedFiles = emptySet(),
            gapMinutes = 5,
            isHindi = false
        )

        assertFalse(target.isExplicitSelection)
        assertEquals(listOf(latestA, latestB), target.files)
    }

    @Test
    fun `resolveLogShareTarget honors explicit file selection over Current Live series`() {
        val latestA = File("session_20261204_150400.log")
        val olderSelected = File("session_20261204_120000.log")
        val sortedDesc = listOf(latestA, olderSelected)

        val target = resolveLogShareTarget(
            sortedSessionFiles = sortedDesc,
            selectedFiles = setOf(olderSelected),
            gapMinutes = 5,
            isHindi = false
        )

        assertTrue(target.isExplicitSelection)
        assertEquals(listOf(olderSelected), target.files)
    }

    @Test
    fun `formatPaginationSummary displays X of Y files across single, full, and partial pages`() {
        assertEquals(
            "Page 1 of 1 • 10 of 10 files",
            formatPaginationSummary(1, 1, currentPageFileCount = 10, totalFiles = 10, isHindi = false)
        )
        assertEquals(
            "Page 1 of 5 • 10 of 48 files",
            formatPaginationSummary(1, 5, currentPageFileCount = 10, totalFiles = 48, isHindi = false)
        )
        assertEquals(
            "Page 5 of 5 • 8 of 48 files",
            formatPaginationSummary(5, 5, currentPageFileCount = 8, totalFiles = 48, isHindi = false)
        )
        assertEquals(
            "पेज 5 / 5 • 8 / 48 फ़ाइलें",
            formatPaginationSummary(5, 5, currentPageFileCount = 8, totalFiles = 48, isHindi = true)
        )
    }
}
