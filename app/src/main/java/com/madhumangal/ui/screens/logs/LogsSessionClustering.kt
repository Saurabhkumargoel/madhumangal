package com.madhumangal.ui.screens.logs

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LogSessionSeries(
    val id: String,
    val files: List<File>,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val title: String,
    val totalSizeBytes: Long
)

data class LogShareTarget(
    val files: List<File>,
    val isExplicitSelection: Boolean,
    val seriesTitle: String? = null
)

fun parseLogFileTimestamp(file: File): Long {
    val name = file.name
    val matchFull = Regex("20\\d{6}_\\d{6}").find(name)
    if (matchFull != null) {
        try {
            val sdf = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
            val d = sdf.parse(matchFull.value)
            if (d != null) return d.time
        } catch (_: Exception) {
        }
    }
    val matchShort = Regex("20\\d{10}").find(name)
    if (matchShort != null) {
        try {
            val sdf = SimpleDateFormat("yyyyMMddHHmm", Locale.US)
            val d = sdf.parse(matchShort.value)
            if (d != null) return d.time
        } catch (_: Exception) {
        }
    }
    return file.lastModified()
}

fun groupLogFilesByTimeGap(
    files: List<File>,
    gapMinutes: Int,
    isHindi: Boolean
): List<LogSessionSeries> {
    if (files.isEmpty()) return emptyList()

    val sorted = files.sortedBy { parseLogFileTimestamp(it) }
    val locale = if (isHindi) Locale.forLanguageTag("hi-IN") else Locale.US

    if (gapMinutes <= 0) {
        val timeFmt = SimpleDateFormat("MMM d, hh:mm:ss a", locale)
        return sorted.reversed().map { file ->
            val t = parseLogFileTimestamp(file)
            LogSessionSeries(
                id = file.name,
                files = listOf(file),
                startTimeMillis = t,
                endTimeMillis = t,
                title = timeFmt.format(Date(t)),
                totalSizeBytes = file.length()
            )
        }
    }

    val gapMillis = gapMinutes * 60 * 1000L
    val clusters = mutableListOf<MutableList<Pair<File, Long>>>()
    var currentCluster = mutableListOf<Pair<File, Long>>()

    for (file in sorted) {
        val t = parseLogFileTimestamp(file)
        if (currentCluster.isEmpty()) {
            currentCluster.add(file to t)
        } else {
            val lastTime = currentCluster.last().second
            if (t - lastTime <= gapMillis) {
                currentCluster.add(file to t)
            } else {
                clusters.add(currentCluster)
                currentCluster = mutableListOf(file to t)
            }
        }
    }
    if (currentCluster.isNotEmpty()) {
        clusters.add(currentCluster)
    }

    val timeFmt = SimpleDateFormat("hh:mm a", locale)
    val dateFmt = SimpleDateFormat("MMM d", locale)

    return clusters.reversed().mapIndexed { index, cluster ->
        val clusterFiles = cluster.map { it.first }.reversed()
        val startT = cluster.first().second
        val endT = cluster.last().second
        val totalBytes = clusterFiles.sumOf { it.length() }
        val id = "series_${startT}_${cluster.size}_$index"

        val title = if (cluster.size == 1) {
            "${dateFmt.format(Date(startT))}, ${timeFmt.format(Date(startT))}"
        } else {
            val dateStr = dateFmt.format(Date(startT))
            val startStr = timeFmt.format(Date(startT))
            val endStr = timeFmt.format(Date(endT))
            val spanMinutes = ((endT - startT) / (60 * 1000L)).coerceAtLeast(1)
            "$dateStr, $startStr - $endStr ($spanMinutes min)"
        }

        LogSessionSeries(
            id = id,
            files = clusterFiles,
            startTimeMillis = startT,
            endTimeMillis = endT,
            title = title,
            totalSizeBytes = totalBytes
        )
    }
}

/**
 * Resolves which log files the bottom-left Share FAB sends:
 * - If user explicitly selected files via checkboxes, shares ONLY those selected files.
 * - Otherwise ("Current / Live"), shares ALL files belonging to the latest nearby time-gap
 *   clustered session series.
 */
fun resolveLogShareTarget(
    sortedSessionFiles: List<File>,
    selectedFiles: Set<File>,
    gapMinutes: Int,
    isHindi: Boolean
): LogShareTarget {
    if (selectedFiles.isNotEmpty()) {
        return LogShareTarget(
            files = selectedFiles.sortedByDescending { parseLogFileTimestamp(it) },
            isExplicitSelection = true,
            seriesTitle = null
        )
    }
    if (sortedSessionFiles.isEmpty()) {
        return LogShareTarget(files = emptyList(), isExplicitSelection = false, seriesTitle = null)
    }
    val latestSeries = groupLogFilesByTimeGap(sortedSessionFiles, gapMinutes, isHindi).firstOrNull()
    val files = latestSeries?.files ?: listOf(sortedSessionFiles.first())
    return LogShareTarget(
        files = files,
        isExplicitSelection = false,
        seriesTitle = latestSeries?.title
    )
}

/** Formats pagination summary displaying `X of Y files` on the current page right after `Page X of Y`. */
fun formatPaginationSummary(
    currentPageOneBased: Int,
    totalPages: Int,
    currentPageFileCount: Int,
    totalFiles: Int,
    isHindi: Boolean
): String {
    val safePage = currentPageOneBased.coerceAtLeast(1)
    val safeTotalPages = totalPages.coerceAtLeast(1)
    val safeCurrentCount = currentPageFileCount.coerceIn(0, totalFiles.coerceAtLeast(0))
    return if (isHindi) {
        "पेज $safePage / $safeTotalPages • $safeCurrentCount / $totalFiles फ़ाइलें"
    } else {
        "Page $safePage of $safeTotalPages • $safeCurrentCount of $totalFiles files"
    }
}
