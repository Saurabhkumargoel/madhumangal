package com.madhumangal.util

import android.content.Context
import com.madhumangal.data.NoteTask
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal object AppStorageFilesHelper {

    fun stripMetadataFromTranscript(rawContent: String): String {
        if (rawContent.isBlank()) return ""
        var text = rawContent.trim()

        val markerRegex = Regex("""(?i)##\s*(?:📝\s*)?(?:Verbatim\s+Transcript|Transcription|Transcript)""")
        val match = markerRegex.find(text)
        if (match != null) {
            val afterMarker = text.substring(match.range.last + 1).trim()
            val cutoffRegex = Regex("""(?m)^(?:---|\s*##\s+)""")
            val cutoffMatch = cutoffRegex.find(afterMarker)
            text = if (cutoffMatch != null) afterMarker.substring(0, cutoffMatch.range.first).trim() else afterMarker
        }

        val cleanLines = text.lines().map { it.trim() }.filter { line ->
            line.isNotBlank() &&
                !line.startsWith("#") &&
                !line.startsWith("- **") &&
                !line.startsWith("---") &&
                !line.startsWith("- [ ]") &&
                !line.startsWith("- [x]") &&
                !line.startsWith(">")
        }
        val result = cleanLines.joinToString(" ").trim()
        return result.ifBlank { rawContent.trim() }
    }

    fun saveTranscriptionToFile(
        context: Context? = null,
        audioFileName: String,
        text: String,
        durationSeconds: Int,
        overlapSeconds: Int,
        engineName: String,
        tasks: List<NoteTask> = emptyList(),
        customTranscriptionDir: String? = null
    ): File {
        val dir = AppStorageManager.getTranscriptionsDirectory(context, customTranscriptionDir)
        val baseName = audioFileName.substringBeforeLast(".")
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val versionedFile = File(dir, "transcription_${baseName}_v$timestamp.md")
        val latestFile = File(dir, "transcription_$baseName.md")
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val cleanSpokenText = stripMetadataFromTranscript(text)

        val content = buildString {
            appendLine("# 🎙️ Audio Transcription: $baseName")
            appendLine()
            appendLine("- **Audio Source:** `$audioFileName`")
            appendLine("- **Timestamp:** $dateStr (Version: $timestamp)")
            appendLine("- **Duration:** ${durationSeconds}s (Overlap: ${overlapSeconds}s)")
            appendLine("- **STT Engine:** $engineName")
            appendLine("- **Versioned File:** `${versionedFile.name}`")
            appendLine()
            appendLine("---")
            appendLine()
            appendLine("## 📝 Verbatim Transcript")
            appendLine()
            appendLine(cleanSpokenText.ifBlank { "*(No speech detected in this audio segment)*" })
            appendLine()
            if (tasks.isNotEmpty()) {
                appendLine("---")
                appendLine()
                appendLine("## 📋 Extracted Tasks & Action Items (${tasks.size})")
                appendLine()
                for (task in tasks) {
                    val priorityBadge = when (task.priority) {
                        NoteTask.PRIORITY_HIGH -> "🔴 HIGH"
                        NoteTask.PRIORITY_MEDIUM -> "🟡 MED"
                        else -> "🟢 LOW"
                    }
                    val fruitBadge = if (task.isLowHangingFruit) " • ⚡ QUICK WIN" else ""
                    val check = if (task.isCompleted) "[x]" else "[ ]"
                    appendLine("- $check **${task.title}** `[$priorityBadge • ${task.categoryGroup}$fruitBadge]`")
                    if (task.description.isNotBlank()) appendLine("  > ${task.description}")
                }
                appendLine()
            }
        }

        val srtContent = generateSrtContent(text, durationSeconds)
        try {
            versionedFile.writeText(content)
            latestFile.writeText(content)
            if (srtContent.isNotBlank()) {
                File(dir, "${baseName}_v$timestamp.srt").writeText(srtContent)
                File(dir, "$baseName.srt").writeText(srtContent)
            }
            AppLogger.i("STORAGE", "Saved transcription: ${versionedFile.name} (Latest updated: ${latestFile.name})")
            context?.let { ctx ->
                val treeUri = AppStorageSafHelper.readBaseTreeUri(ctx)
                if (treeUri.startsWith("content://")) {
                    AppStorageSafHelper.mirrorFileToTreeSubdir(ctx, treeUri, AppStorageManager.FOLDER_TRANSCRIPTIONS, versionedFile, "text/markdown")
                    AppStorageSafHelper.mirrorFileToTreeSubdir(ctx, treeUri, AppStorageManager.FOLDER_TRANSCRIPTIONS, latestFile, "text/markdown")
                }
            }
        } catch (e: Exception) {
            AppLogger.e("STORAGE", "Failed to write transcription file", e)
        }
        return latestFile
    }

    fun generateSrtContent(text: String, durationSeconds: Int): String {
        val clean = text.trim()
        if (clean.isBlank() || clean.startsWith("[") || clean.startsWith("Voice speech recorded") || clean.startsWith("Audio slice")) {
            return ""
        }
        val parts = clean.split(Regex("(?<=[.!?।])\\s+|\n+")).filter { it.isNotBlank() }
        if (parts.isEmpty()) return ""

        val totalMs = durationSeconds.coerceAtLeast(1) * 1000L
        val sliceMs = totalMs / parts.size
        return buildString {
            for (i in parts.indices) {
                val startMs = i * sliceMs
                val endMs = ((i + 1) * sliceMs).coerceAtMost(totalMs)
                appendLine("${i + 1}")
                appendLine("${formatSrtTimestamp(startMs)} --> ${formatSrtTimestamp(endMs)}")
                appendLine(parts[i].trim())
                appendLine()
            }
        }.trimEnd() + "\n"
    }

    fun formatSrtTimestamp(ms: Long): String {
        val hours = ms / 3600000
        val minutes = (ms % 3600000) / 60000
        val seconds = (ms % 60000) / 1000
        val millis = ms % 1000
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
    }

    fun appendLiveSessionSrt(
        context: Context,
        sessionTimestamp: String,
        entryIndex: Int,
        startMs: Long,
        endMs: Long,
        text: String,
        customDir: String? = null
    ): File {
        val dir = AppStorageManager.getTranscriptionsDirectory(context, customDir)
        val srtFile = File(dir, "subtitles_session_$sessionTimestamp.srt")
        val entry = buildString {
            appendLine("$entryIndex")
            appendLine("${formatSrtTimestamp(startMs)} --> ${formatSrtTimestamp(endMs)}")
            appendLine(text.trim())
            appendLine()
        }
        runCatching {
            srtFile.appendText(entry)
            AppLogger.d("STORAGE", "Appended live subtitle #$entryIndex to ${srtFile.name}")
        }.onFailure { AppLogger.e("STORAGE", "Failed appending live subtitle", it) }
        return srtFile
    }

    fun saveChunkSrt(
        context: Context? = null,
        audioFileName: String,
        text: String,
        durationSeconds: Int,
        customDir: String? = null
    ): File? {
        val baseName = audioFileName.substringBeforeLast(".")
        val srtContent = generateSrtContent(text, durationSeconds)
        if (srtContent.isBlank()) return null

        val dir = AppStorageManager.getTranscriptionsDirectory(context, customDir)
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val versionedSrt = File(dir, "${baseName}_v$timestamp.srt")
        val latestSrt = File(dir, "$baseName.srt")
        return try {
            versionedSrt.writeText(srtContent)
            latestSrt.writeText(srtContent)
            AppLogger.i("STORAGE", "Saved chunk subtitle files: ${versionedSrt.name} & ${latestSrt.name}")
            latestSrt
        } catch (e: Exception) {
            AppLogger.e("STORAGE", "Failed to save chunk subtitle file", e)
            null
        }
    }

    fun saveNotesToFile(
        context: Context? = null,
        audioFileName: String,
        transcriptionText: String,
        tasks: List<NoteTask>,
        customNotesDir: String? = null
    ): Pair<File, File?> {
        val dir = AppStorageManager.getNotesDirectory(context, customNotesDir)
        val baseName = audioFileName.substringBeforeLast(".")
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())

        val versionedMd = File(dir, "notes_${baseName}_v$timestamp.md")
        val latestMd = File(dir, "notes_$baseName.md")
        val versionedHtml = File(dir, "notes_${baseName}_v$timestamp.html")
        val latestHtml = File(dir, "notes_$baseName.html")

        val mdContent = buildString {
            appendLine("# 🧠 AI Notes & Tasks: $baseName (v$timestamp)")
            appendLine("- **Generated:** $dateStr")
            appendLine("- **Source File:** `$audioFileName`")
            appendLine()
            appendLine("## Summary & Context")
            appendLine(transcriptionText)
            appendLine()
            appendLine("## Action Items")
            for (task in tasks) appendLine("- [ ] **${task.title}** (${task.categoryGroup}, Priority: ${task.priority})")
        }

        val htmlContent = buildString {
            appendLine("<!DOCTYPE html><html><head><meta charset='utf-8'><title>Notes - $baseName (v$timestamp)</title>")
            appendLine("<style>body{font-family:sans-serif;background:#0d1117;color:#c9d1d9;padding:24px;max-width:800px;margin:auto;}")
            appendLine("h1{color:#58a6ff;}h2{color:#79c0ff;border-bottom:1px solid #30363d;padding-bottom:6px;}")
            appendLine(".task{background:#161b22;padding:12px;margin:8px 0;border-radius:8px;border:1px solid #30363d;}")
            appendLine(".badge{display:inline-block;padding:2px 8px;border-radius:4px;font-size:12px;font-weight:bold;margin-right:8px;background:#1f6feb;color:#fff;}")
            appendLine("</style></head><body>")
            appendLine("<h1>🧠 AI Notes & Tasks</h1><p><strong>Source:</strong> $audioFileName | <strong>Date:</strong> $dateStr | <strong>Version:</strong> $timestamp</p>")
            appendLine("<h2>Transcription</h2><p>$transcriptionText</p>")
            appendLine("<h2>Action Items (${tasks.size})</h2>")
            for (t in tasks) appendLine("<div class='task'><span class='badge'>${t.categoryGroup}</span><strong>${t.title}</strong><p>${t.description}</p></div>")
            appendLine("</body></html>")
        }

        runCatching {
            versionedMd.writeText(mdContent)
            latestMd.writeText(mdContent)
            versionedHtml.writeText(htmlContent)
            latestHtml.writeText(htmlContent)
            AppLogger.i("STORAGE", "Saved AI notes: ${versionedMd.name} & ${versionedHtml.name}")
            context?.let { ctx ->
                val treeUri = AppStorageSafHelper.readBaseTreeUri(ctx)
                if (treeUri.startsWith("content://")) {
                    AppStorageSafHelper.mirrorFileToTreeSubdir(ctx, treeUri, AppStorageManager.FOLDER_NOTES, latestMd, "text/markdown")
                    AppStorageSafHelper.mirrorFileToTreeSubdir(ctx, treeUri, AppStorageManager.FOLDER_NOTES, latestHtml, "text/html")
                }
            }
        }.onFailure { AppLogger.e("STORAGE", "Failed to write notes files", it) }

        return latestMd to latestHtml
    }

    fun getLatestTranscriptionFile(context: Context, audioFileName: String, customPath: String? = null): File? {
        val dir = AppStorageManager.getTranscriptionsDirectory(context, customPath)
        val baseName = audioFileName.substringBeforeLast(".")
        val latest = File(dir, "transcription_$baseName.md")
        if (latest.exists()) return latest
        return dir.listFiles { f -> f.name.startsWith("transcription_$baseName") }?.maxByOrNull { it.lastModified() }
    }

    fun getLatestSubtitleFile(context: Context, audioFileName: String, customPath: String? = null): File? {
        val dir = AppStorageManager.getTranscriptionsDirectory(context, customPath)
        val baseName = audioFileName.substringBeforeLast(".")
        File(dir, "$baseName.srt").takeIf { it.exists() }?.let { return it }
        File(dir, "transcription_$baseName.srt").takeIf { it.exists() }?.let { return it }
        return dir.listFiles { f -> f.name.startsWith(baseName) && f.name.endsWith(".srt") }?.maxByOrNull { it.lastModified() }
    }
}
