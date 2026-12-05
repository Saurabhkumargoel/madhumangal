package com.madhumangal.util

import android.content.Context
import android.os.Environment
import com.madhumangal.data.AppDatabase
import com.madhumangal.data.AudioSegment
import com.madhumangal.data.Transcription
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

internal object AppStorageSyncHelper {

    suspend fun syncStorageFilesWithDatabase(
        context: Context,
        database: AppDatabase,
        customBasePath: String? = null,
        customSourcePath: String? = null
    ): AppStorageManager.SyncResult = withContext(Dispatchers.IO) {
        val audioDao = database.audioSegmentDao()
        val transDao = database.transcriptionDao()
        val existingSegments = audioDao.getAllSegmentsList()
        val existingPaths = existingSegments.map { it.filePath }.toSet()
        val existingFileNames = existingSegments.map { File(it.filePath).name }.toSet()

        val activeBase = AppStorageManager.getBaseDirectory(context, customBasePath)
        val dirsToSearch = collectAudioSearchDirs(context, activeBase, customSourcePath)
        val transDirs = collectTranscriptSearchDirs(activeBase, customSourcePath)

        var discoveredCount = 0
        var alreadyTracked = 0
        var totalFilesOnDisk = 0

        for (dir in dirsToSearch) {
            if (!dir.exists() || !dir.isDirectory) continue
            for (file in dir.listFiles().orEmpty()) {
                if (!file.isFile) continue
                val ext = file.extension.lowercase(Locale.ROOT)
                if (ext !in setOf("wav", "m4a", "mp3", "aac")) continue

                totalFilesOnDisk++
                if (existingPaths.contains(file.absolutePath) || existingFileNames.contains(file.name)) {
                    alreadyTracked++
                    continue
                }

                val rawDuration = ((file.length() - 44).coerceAtLeast(0) / 32000).toInt().coerceAtLeast(1)
                val nameWithoutExt = file.nameWithoutExtension
                val sessionId = resolveSessionId(nameWithoutExt)
                val foundTranscript = findMatchingTranscript(transDirs, nameWithoutExt, file.name)
                    .ifBlank { "Audio slice captured (${rawDuration}s) — ready for transcription." }
                val now = if (file.lastModified() > 0) file.lastModified() else System.currentTimeMillis()

                val segId = audioDao.insertSegment(
                    AudioSegment(
                        filePath = file.absolutePath,
                        startTimeMillis = now,
                        endTimeMillis = now + rawDuration * 1000L,
                        durationSeconds = rawDuration,
                        overlapSeconds = 10,
                        status = AudioSegment.STATUS_COMPLETED,
                        sessionId = sessionId
                    )
                )
                transDao.insertTranscription(
                    Transcription(segmentId = segId, text = foundTranscript, timestampMillis = now, durationSeconds = rawDuration, confidence = 1.0f)
                )
                discoveredCount++
                AppLogger.i("STORAGE", "Discovered & restored audio chunk: ${file.name} (${rawDuration}s)")
            }
        }

        val summary = when {
            discoveredCount > 0 -> "✅ Restored $discoveredCount audio recordings & transcriptions from disk!"
            alreadyTracked > 0 -> "All $alreadyTracked audio recordings on disk are already in sync."
            else -> "No external audio files found in storage directories."
        }
        AppStorageManager.SyncResult(discoveredCount, alreadyTracked, totalFilesOnDisk, summary)
    }

    private fun collectAudioSearchDirs(context: Context, activeBase: File, customSourcePath: String?): Set<File> = linkedSetOf<File>().apply {
        add(File(activeBase, AppStorageManager.FOLDER_AUDIO))
        add(activeBase)
        if (!customSourcePath.isNullOrBlank()) {
            File(customSourcePath).takeIf { it.exists() }?.let { src ->
                add(File(src, AppStorageManager.FOLDER_AUDIO))
                add(src)
            }
        }
        runCatching {
            val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            File(dl, "App data/poc/yesboss/audio").takeIf { it.exists() }?.let { add(it) }
            File(dl, "App data/poc/yesboss").takeIf { it.exists() }?.let { add(it) }
        }
        runCatching {
            add(File(context.filesDir, "audio_chunks"))
            add(File(context.filesDir, "poc/yesboss/audio"))
            add(context.filesDir)
            context.getExternalFilesDir(null)?.let { ext ->
                add(File(ext, "poc/yesboss/audio"))
                add(File(ext, "audio"))
            }
        }
    }

    private fun collectTranscriptSearchDirs(activeBase: File, customSourcePath: String?): List<File> = mutableListOf<File>().apply {
        add(File(activeBase, AppStorageManager.FOLDER_TRANSCRIPTIONS))
        add(File(activeBase, AppStorageManager.FOLDER_NOTES))
        if (!customSourcePath.isNullOrBlank()) {
            val src = File(customSourcePath)
            add(File(src, AppStorageManager.FOLDER_TRANSCRIPTIONS))
            add(File(src, AppStorageManager.FOLDER_NOTES))
        }
        runCatching {
            val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            add(File(dl, "App data/poc/yesboss/transcriptions"))
            add(File(dl, "App data/poc/yesboss/notes"))
        }
    }

    private fun resolveSessionId(nameWithoutExt: String): String = when {
        nameWithoutExt.startsWith("chunk_") -> {
            val parts = nameWithoutExt.split("_")
            if (parts.size >= 3) "session_${parts[1]}" else "session_restored"
        }
        nameWithoutExt.startsWith("session_") -> nameWithoutExt.substringBeforeLast("_")
        else -> "session_discovered"
    }

    private fun findMatchingTranscript(transDirs: List<File>, nameWithoutExt: String, fileName: String): String {
        for (tDir in transDirs) {
            if (!tDir.exists()) continue
            val candidates = listOf(
                File(tDir, "transcription_$nameWithoutExt.md"),
                File(tDir, "transcription_$fileName.md"),
                File(tDir, "$nameWithoutExt.md"),
                File(tDir, "$nameWithoutExt.txt")
            )
            for (cand in candidates) {
                if (cand.exists() && cand.length() > 0) {
                    val stripped = runCatching { AppStorageManager.stripMetadataFromTranscript(cand.readText()) }.getOrDefault("")
                    if (stripped.isNotBlank()) return stripped
                }
            }
        }
        return ""
    }
}
