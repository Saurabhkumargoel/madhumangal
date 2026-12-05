package com.madhumangal.util

import android.content.Context
import android.os.Environment
import com.madhumangal.data.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal object AppStorageExportHelper {

    suspend fun exportAllMediaToCurrentLocation(
        context: Context,
        database: AppDatabase,
        sourceBasePath: String? = null,
        targetBasePath: String? = null,
        customAudioDir: String? = null,
        customTranscriptionsDir: String? = null,
        customNotesDir: String? = null,
        customLogsDir: String? = null,
        customModelsDir: String? = null
    ): AppStorageManager.ExportResult = withContext(Dispatchers.IO) {
        var audioMoved = 0
        var transcriptsMoved = 0
        var notesMoved = 0
        var logsMoved = 0
        var modelsMoved = 0

        val targetBase = if (!targetBasePath.isNullOrBlank()) File(targetBasePath).apply { mkdirs() } else AppStorageManager.getBaseDirectory(context)
        val targetAudioDir = resolveDir(customAudioDir, targetBase, AppStorageManager.FOLDER_AUDIO)
        val targetTransDir = resolveDir(customTranscriptionsDir, targetBase, AppStorageManager.FOLDER_TRANSCRIPTIONS)
        val targetNotesDir = resolveDir(customNotesDir, targetBase, AppStorageManager.FOLDER_NOTES)
        val targetLogsDir = resolveDir(customLogsDir, targetBase, AppStorageManager.FOLDER_LOGS)
        val targetModelsDir = resolveDir(customModelsDir, targetBase, AppStorageManager.FOLDER_MODELS)
        val sourceBaseDir = sourceBasePath?.takeIf { it.isNotBlank() }?.let { File(it) }

        try {
            for (segment in database.audioSegmentDao().getAllSegmentsList()) {
                val oldFile = File(segment.filePath)
                if (oldFile.exists() && !isSameParent(oldFile, targetAudioDir)) {
                    val newFile = File(targetAudioDir, oldFile.name)
                    oldFile.copyTo(newFile, overwrite = true)
                    if (newFile.exists() && newFile.length() == oldFile.length()) {
                        if (oldFile.absolutePath != newFile.absolutePath) oldFile.delete()
                        database.audioSegmentDao().updateSegment(segment.copy(filePath = newFile.absolutePath))
                        audioMoved++
                    }
                }
            }

            audioMoved += migrateMatchingFiles(
                buildScanDirs(context, sourceBaseDir, "audio", listOf("audio_chunks", "poc/yesboss/audio"), includeCache = true),
                targetAudioDir,
                deleteAfterCopy = true
            ) { it.isFile && it.extension.equals("wav", ignoreCase = true) }

            transcriptsMoved += migrateMatchingFiles(
                buildScanDirs(context, sourceBaseDir, "transcriptions", listOf("transcriptions", "poc/yesboss/transcriptions"), includeBase = true),
                targetTransDir,
                deleteAfterCopy = true
            ) { it.isFile && it.name.startsWith("transcription_") && it.extension.lowercase(Locale.ROOT) in listOf("md", "srt") }

            notesMoved += migrateMatchingFiles(
                buildScanDirs(context, sourceBaseDir, "notes", listOf("notes", "poc/yesboss/notes"), includeBase = true),
                targetNotesDir,
                deleteAfterCopy = true
            ) { it.isFile && it.name.startsWith("notes_") && it.extension.lowercase(Locale.ROOT) in listOf("md", "html") }

            logsMoved += migrateMatchingFiles(
                buildScanDirs(context, sourceBaseDir, "logs", listOf("logs", "poc/yesboss/logs")),
                targetLogsDir,
                deleteAfterCopy = false
            ) { it.isFile && (it.extension.equals("log", ignoreCase = true) || it.name == "app_logs.txt") }

            modelsMoved += migrateModels(
                buildScanDirs(context, sourceBaseDir, "models", listOf("models", "poc/yesboss/models"), includeCache = true) +
                    File(context.cacheDir, "models"),
                targetModelsDir
            )

            database.transcriptionDao().cleanupPendingErrorTexts()

            val baseTargetPath = targetAudioDir.parentFile?.absolutePath ?: targetAudioDir.absolutePath
            val totalMoved = audioMoved + transcriptsMoved + notesMoved + logsMoved + modelsMoved
            val summaryMsg = if (totalMoved > 0) {
                "Successfully exported $audioMoved audio, $transcriptsMoved transcripts, $notesMoved notes, $logsMoved logs, and $modelsMoved models to: $baseTargetPath"
            } else {
                "All media and transcript files are already in sync at: $baseTargetPath"
            }
            AppStorageManager.ExportResult(audioMoved, transcriptsMoved, notesMoved, logsMoved, modelsMoved, baseTargetPath, true, summaryMsg)
        } catch (e: Exception) {
            AppLogger.e("STORAGE", "Error during media export", e)
            AppStorageManager.ExportResult(audioMoved, transcriptsMoved, notesMoved, logsMoved, modelsMoved, targetAudioDir.absolutePath, false, "Export error: ${e.message}")
        }
    }

    suspend fun exportModelsDirectory(context: Context, customDestDir: String? = null): AppStorageManager.ExportResult = withContext(Dispatchers.IO) {
        val sourceDir = AppStorageManager.getModelsDirectory(context)
        val targetDir = if (!customDestDir.isNullOrBlank()) File(customDestDir).apply { mkdirs() }
        else File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "App data/poc/yesboss/models").apply { mkdirs() }

        var modelsCopied = 0
        try {
            sourceDir.listFiles()?.forEach { fileOrDir ->
                val dest = File(targetDir, fileOrDir.name)
                if (fileOrDir.isDirectory) fileOrDir.copyRecursively(dest, overwrite = true) else fileOrDir.copyTo(dest, overwrite = true)
                modelsCopied++
            }
            AppStorageManager.ExportResult(0, 0, 0, 0, modelsCopied, targetDir.absolutePath, true, "Exported $modelsCopied models to: ${targetDir.absolutePath}")
        } catch (e: Exception) {
            AppStorageManager.ExportResult(0, 0, 0, 0, modelsCopied, targetDir.absolutePath, false, "Export failed: ${e.message}")
        }
    }

    suspend fun exportModelsToZip(context: Context): File? = withContext(Dispatchers.IO) {
        try {
            val sourceDir = AppStorageManager.getModelsDirectory(context)
            val timeStr = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val zipFile = File(AppStorageManager.getBaseDirectory(context), "madhumangal_models_backup_$timeStr.zip")
            ZipOutputStream(zipFile.outputStream()).use { zos -> zipSubfolder(sourceDir, sourceDir, zos) }
            zipFile
        } catch (e: Exception) {
            AppLogger.e("STORAGE", "Failed to create models zip export", e)
            null
        }
    }

    private fun resolveDir(custom: String?, base: File, fallbackChild: String): File =
        if (!custom.isNullOrBlank()) File(custom).apply { mkdirs() } else File(base, fallbackChild).apply { if (!exists()) mkdirs() }

    private fun isSameParent(file: File, targetDir: File): Boolean =
        runCatching { file.parentFile?.canonicalPath == targetDir.canonicalPath }.getOrDefault(file.parentFile?.absolutePath == targetDir.absolutePath)

    private fun buildScanDirs(
        context: Context,
        sourceBaseDir: File?,
        sourceSubfolder: String,
        internalSubfolders: List<String>,
        includeCache: Boolean = false,
        includeBase: Boolean = false
    ): List<File> = buildList {
        add(context.filesDir)
        internalSubfolders.forEach { add(File(context.filesDir, it)) }
        if (includeCache) add(context.cacheDir)
        if (includeBase) add(AppStorageManager.getBaseDirectory(context))
        if (sourceBaseDir != null && sourceBaseDir.exists()) {
            add(File(sourceBaseDir, sourceSubfolder))
            add(sourceBaseDir)
        }
    }

    private fun migrateMatchingFiles(scanDirs: List<File>, targetDir: File, deleteAfterCopy: Boolean, predicate: (File) -> Boolean): Int {
        var moved = 0
        for (scanDir in scanDirs) {
            if (!scanDir.exists() || !scanDir.isDirectory) continue
            for (file in scanDir.listFiles().orEmpty()) {
                if (predicate(file) && !isSameParent(file, targetDir)) {
                    val newFile = File(targetDir, file.name)
                    file.copyTo(newFile, overwrite = true)
                    if (newFile.exists() && file.absolutePath != newFile.absolutePath && deleteAfterCopy && newFile.length() == file.length()) {
                        file.delete()
                    }
                    moved++
                }
            }
        }
        return moved
    }

    private fun migrateModels(scanDirs: List<File>, targetModelsDir: File): Int {
        var moved = 0
        for (scanDir in scanDirs) {
            if (!scanDir.exists() || !scanDir.isDirectory) continue
            for (fileOrDir in scanDir.listFiles().orEmpty()) {
                val alreadyInTarget = runCatching { fileOrDir.canonicalPath.startsWith(targetModelsDir.canonicalPath) }
                    .getOrDefault(fileOrDir.absolutePath.startsWith(targetModelsDir.absolutePath))
                val isModel = fileOrDir.name.contains("vosk") || fileOrDir.name.endsWith(".zip") || fileOrDir.name.endsWith(".gguf") || fileOrDir.name.endsWith(".bin")
                if (!alreadyInTarget && isModel) {
                    val dest = File(targetModelsDir, fileOrDir.name)
                    if (!dest.exists() || (fileOrDir.isFile && dest.length() != fileOrDir.length())) {
                        if (fileOrDir.isDirectory) fileOrDir.copyRecursively(dest, overwrite = true) else fileOrDir.copyTo(dest, overwrite = true)
                        moved++
                    }
                }
            }
        }
        return moved
    }

    private fun zipSubfolder(rootDir: File, currentFile: File, zos: ZipOutputStream) {
        if (currentFile.isDirectory) {
            currentFile.listFiles()?.forEach { zipSubfolder(rootDir, it, zos) }
        } else {
            val entry = ZipEntry(currentFile.relativeTo(rootDir).path.replace('\\', '/'))
            zos.putNextEntry(entry)
            currentFile.inputStream().use { it.copyTo(zos) }
            zos.closeEntry()
        }
    }
}
