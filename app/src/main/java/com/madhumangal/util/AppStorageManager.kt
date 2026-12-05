package com.madhumangal.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import com.madhumangal.data.AppDatabase
import com.madhumangal.data.NoteTask
import java.io.File

object AppStorageManager {

    const val DEFAULT_RELATIVE_PATH = "Download/App data/poc/yesboss"
    internal const val FOLDER_AUDIO = "audio"
    internal const val FOLDER_TRANSCRIPTIONS = "transcriptions"
    internal const val FOLDER_NOTES = "notes"
    internal const val FOLDER_LOGS = "logs"
    internal const val FOLDER_MODELS = "models"

    data class SyncResult(
        val discoveredCount: Int,
        val alreadyTrackedCount: Int,
        val totalAudioOnDisk: Int,
        val message: String
    )

    data class ExportResult(
        val totalAudioMoved: Int,
        val totalTranscriptsMoved: Int,
        val totalNotesMoved: Int,
        val totalLogsMoved: Int,
        val totalModelsMoved: Int = 0,
        val targetBasePath: String,
        val isSuccess: Boolean,
        val message: String
    )

    fun getBaseDirectory(context: Context? = null, customBasePath: String? = null): File {
        if (!customBasePath.isNullOrBlank()) {
            val custom = File(customBasePath)
            if (custom.isAbsolute) {
                if (!custom.exists()) custom.mkdirs()
                if (custom.canWrite() || custom.exists()) return custom
            }
        }
        return try {
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val baseDir = File(downloadsDir, "App data/poc/yesboss").apply { if (!exists()) mkdirs() }
            when {
                baseDir.exists() && (baseDir.canWrite() || baseDir.isDirectory) -> baseDir
                context != null -> getAppSpecificBaseDir(context)
                else -> baseDir
            }
        } catch (_: Exception) {
            if (context != null) getAppSpecificBaseDir(context) else File("Download/App data/poc/yesboss").apply { mkdirs() }
        }
    }

    private fun getAppSpecificBaseDir(context: Context): File {
        val ext = context.getExternalFilesDir(null)
        val dir = if (ext != null) File(ext, "poc/yesboss") else File(context.filesDir, "poc/yesboss")
        return dir.apply { if (!exists()) mkdirs() }
    }

    fun resolveTreeUriToPath(context: Context, uri: Uri): String? {
        try {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            if (DocumentsContract.isTreeUri(uri)) {
                val docId = DocumentsContract.getTreeDocumentId(uri)
                val split = docId?.split(":").orEmpty()
                if (split.isNotEmpty()) {
                    val type = split[0]
                    val relativePath = if (split.size > 1) split[1] else ""
                    if (type.equals("primary", ignoreCase = true)) {
                        val resolved = if (relativePath.isNotBlank()) File(Environment.getExternalStorageDirectory(), relativePath) else Environment.getExternalStorageDirectory()
                        return resolved.apply { if (!exists()) mkdirs() }.absolutePath
                    }
                    for (f in context.getExternalFilesDirs(null)) {
                        val abs = f?.absolutePath ?: continue
                        val idx = abs.indexOf("/Android/data")
                        if (idx > 0) {
                            val root = abs.substring(0, idx)
                            val candidate = if (relativePath.isNotBlank()) File(root, relativePath) else File(root)
                            return candidate.apply { if (!exists()) mkdirs() }.absolutePath
                        }
                    }
                }
            }
            if (uri.scheme == "file") return uri.path
        } catch (e: Exception) {
            AppLogger.e("STORAGE", "Failed to resolve tree URI to path: $uri", e)
        }
        return null
    }

    private fun resolveSubdir(context: Context?, customPath: String?, folder: String): File {
        if (!customPath.isNullOrBlank()) {
            val f = File(customPath).apply { if (!exists()) mkdirs() }
            if (f.exists()) return f
        }
        return File(getBaseDirectory(context), folder).apply { if (!exists()) mkdirs() }
    }

    fun getAudioDirectory(context: Context? = null, customPath: String? = null): File =
        resolveSubdir(context, customPath, FOLDER_AUDIO)

    fun getTranscriptionsDirectory(context: Context? = null, customPath: String? = null): File =
        resolveSubdir(context, customPath, FOLDER_TRANSCRIPTIONS)

    fun getNotesDirectory(context: Context? = null, customPath: String? = null): File =
        resolveSubdir(context, customPath, FOLDER_NOTES)

    fun getLogsDirectory(context: Context? = null, customPath: String? = null): File =
        resolveSubdir(context, customPath, FOLDER_LOGS)

    fun getModelsDirectory(context: Context? = null, customBasePath: String? = null): File {
        val modelsDir = File(getBaseDirectory(context, customBasePath), FOLDER_MODELS).apply { if (!exists()) mkdirs() }
        runCatching {
            val legacyDir = context?.let { File(it.filesDir, FOLDER_MODELS) }
            if (legacyDir != null && legacyDir.exists() && legacyDir.isDirectory) {
                legacyDir.listFiles()?.forEach { legacyFile ->
                    val dest = File(modelsDir, legacyFile.name)
                    if (!dest.exists() || dest.length() < legacyFile.length()) legacyFile.copyTo(dest, overwrite = true)
                }
            }
        }.onFailure { AppLogger.e("STORAGE", "Failed to migrate legacy models from filesDir", it) }
        return modelsDir
    }

    fun stripMetadataFromTranscript(rawContent: String): String =
        AppStorageFilesHelper.stripMetadataFromTranscript(rawContent)

    fun saveTranscriptionToFile(
        context: Context? = null,
        audioFileName: String,
        text: String,
        durationSeconds: Int,
        overlapSeconds: Int,
        engineName: String,
        tasks: List<NoteTask> = emptyList(),
        customTranscriptionDir: String? = null
    ): File = AppStorageFilesHelper.saveTranscriptionToFile(context, audioFileName, text, durationSeconds, overlapSeconds, engineName, tasks, customTranscriptionDir)

    fun generateSrtContent(text: String, durationSeconds: Int): String =
        AppStorageFilesHelper.generateSrtContent(text, durationSeconds)

    fun formatSrtTimestamp(ms: Long): String =
        AppStorageFilesHelper.formatSrtTimestamp(ms)

    fun appendLiveSessionSrt(
        context: Context,
        sessionTimestamp: String,
        entryIndex: Int,
        startMs: Long,
        endMs: Long,
        text: String,
        customDir: String? = null
    ): File = AppStorageFilesHelper.appendLiveSessionSrt(context, sessionTimestamp, entryIndex, startMs, endMs, text, customDir)

    fun saveChunkSrt(
        context: Context? = null,
        audioFileName: String,
        text: String,
        durationSeconds: Int,
        customDir: String? = null
    ): File? = AppStorageFilesHelper.saveChunkSrt(context, audioFileName, text, durationSeconds, customDir)

    fun saveNotesToFile(
        context: Context? = null,
        audioFileName: String,
        transcriptionText: String,
        tasks: List<NoteTask>,
        customNotesDir: String? = null
    ): Pair<File, File?> = AppStorageFilesHelper.saveNotesToFile(context, audioFileName, transcriptionText, tasks, customNotesDir)

    fun getLatestTranscriptionFile(context: Context, audioFileName: String, customPath: String? = null): File? =
        AppStorageFilesHelper.getLatestTranscriptionFile(context, audioFileName, customPath)

    fun getLatestSubtitleFile(context: Context, audioFileName: String, customPath: String? = null): File? =
        AppStorageFilesHelper.getLatestSubtitleFile(context, audioFileName, customPath)

    fun openFolderWithIntent(context: Context, folder: File): Boolean =
        AppStorageIntentHelper.openFolderWithIntent(context, folder)

    fun copyPathToClipboard(context: Context, path: String) =
        AppStorageIntentHelper.copyPathToClipboard(context, path)

    fun openFileWithIntent(context: Context, file: File): Boolean =
        AppStorageIntentHelper.openFileWithIntent(context, file)

    suspend fun syncStorageFilesWithDatabase(
        context: Context,
        database: AppDatabase,
        customBasePath: String? = null,
        customSourcePath: String? = null
    ): SyncResult = AppStorageSyncHelper.syncStorageFilesWithDatabase(context, database, customBasePath, customSourcePath)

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
    ): ExportResult = AppStorageExportHelper.exportAllMediaToCurrentLocation(
        context, database, sourceBasePath, targetBasePath, customAudioDir, customTranscriptionsDir, customNotesDir, customLogsDir, customModelsDir
    )

    suspend fun exportModelsDirectory(context: Context, customDestDir: String? = null): ExportResult =
        AppStorageExportHelper.exportModelsDirectory(context, customDestDir)

    suspend fun exportModelsToZip(context: Context): File? =
        AppStorageExportHelper.exportModelsToZip(context)

    fun cleanupWasteModels(context: Context): Int =
        AppStorageIntentHelper.cleanupWasteModels(context)

    fun deleteAudioSegmentArtifacts(
        context: Context,
        audioFilePath: String,
        customTransDir: String = "",
        customNotesDir: String = ""
    ) = AppStorageIntentHelper.deleteAudioSegmentArtifacts(context, audioFilePath, customTransDir, customNotesDir)
}
