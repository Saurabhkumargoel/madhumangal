package com.madhumangal.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import com.madhumangal.data.AppDatabase
import com.madhumangal.data.NoteTask
import com.madhumangal.plugins.stt.vosk.VoskModelLocator
import java.io.File

object AppStorageManager {

    const val DEFAULT_RELATIVE_PATH = "Download/App data/Madhumangal"
    private const val LEGACY_RELATIVE_PATH = "App data/poc/yesboss"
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
        val candidatePath = customBasePath?.trim()?.takeIf { it.isNotEmpty() }
            ?: AppStorageSafHelper.readBasePath(context).takeIf { it.isNotEmpty() && !it.startsWith("content://") }

        if (!candidatePath.isNullOrBlank()) {
            val custom = File(candidatePath)
            if (custom.isAbsolute && AppStorageSafHelper.isDirectoryWritable(custom)) {
                return custom
            }
        }

        return try {
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val baseDir = File(downloadsDir, "App data/Madhumangal")
            when {
                AppStorageSafHelper.isDirectoryWritable(baseDir) -> baseDir
                context != null -> getAppSpecificBaseDir(context)
                else -> baseDir.apply { if (!exists()) mkdirs() }
            }
        } catch (_: Exception) {
            if (context != null) getAppSpecificBaseDir(context)
            else File(DEFAULT_RELATIVE_PATH).apply { mkdirs() }
        }
    }

    private fun getAppSpecificBaseDir(context: Context): File {
        val ext = context.getExternalFilesDir(null)
        val dir = if (ext != null) File(ext, "Madhumangal") else File(context.filesDir, "Madhumangal")
        return dir.apply { if (!exists()) mkdirs() }
    }

    fun getWorkingLogsDirectory(context: Context): File {
        val extLogs = context.getExternalFilesDir(FOLDER_LOGS)
        val dir = extLogs ?: File(context.filesDir, FOLDER_LOGS)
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
                        val resolved = if (relativePath.isNotBlank()) {
                            File(Environment.getExternalStorageDirectory(), relativePath)
                        } else {
                            Environment.getExternalStorageDirectory()
                        }
                        if (AppStorageSafHelper.isDirectoryWritable(resolved)) {
                            return resolved.absolutePath
                        }
                    }
                    for (f in context.getExternalFilesDirs(null)) {
                        val abs = f?.absolutePath ?: continue
                        val idx = abs.indexOf("/Android/data")
                        if (idx > 0) {
                            val root = abs.substring(0, idx)
                            val candidate = if (relativePath.isNotBlank()) File(root, relativePath) else File(root)
                            if (AppStorageSafHelper.isDirectoryWritable(candidate)) {
                                return candidate.absolutePath
                            }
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
        val explicitOrPersisted = customPath?.trim()?.takeIf { it.isNotEmpty() }
            ?: AppStorageSafHelper.readSubdirPath(context, folder).takeIf { it.isNotEmpty() }

        if (!explicitOrPersisted.isNullOrBlank() && !explicitOrPersisted.startsWith("content://")) {
            val f = File(explicitOrPersisted)
            if (context == null) {
                f.mkdirs()
                if (f.exists()) return f
            } else if (AppStorageSafHelper.isDirectoryWritable(f)) {
                return f
            }
        }

        val candidate = File(getBaseDirectory(context), folder)
        if (context == null) {
            return candidate.apply { if (!exists()) mkdirs() }
        }
        if (AppStorageSafHelper.isDirectoryWritable(candidate)) {
            return candidate
        }
        val appPrivate = context.getExternalFilesDir(folder) ?: File(context.filesDir, folder)
        return appPrivate.apply { if (!exists()) mkdirs() }
    }

    fun getAudioDirectory(context: Context? = null, customPath: String? = null): File =
        resolveSubdir(context, customPath, FOLDER_AUDIO)

    fun getTranscriptionsDirectory(context: Context? = null, customPath: String? = null): File =
        resolveSubdir(context, customPath, FOLDER_TRANSCRIPTIONS)

    fun getNotesDirectory(context: Context? = null, customPath: String? = null): File =
        resolveSubdir(context, customPath, FOLDER_NOTES)

    fun getLogsDirectory(context: Context? = null, customPath: String? = null): File {
        if (context == null) return resolveSubdir(null, customPath, FOLDER_LOGS)
        val explicitOrPersisted = customPath?.trim()?.takeIf { it.isNotEmpty() }
            ?: AppStorageSafHelper.readSubdirPath(context, FOLDER_LOGS).takeIf { it.isNotEmpty() }
        if (!explicitOrPersisted.isNullOrBlank() && !explicitOrPersisted.startsWith("content://")) {
            val customDir = File(explicitOrPersisted)
            if (AppStorageSafHelper.isDirectoryWritable(customDir)) return customDir
        }

        val activeTreeUri = AppStorageSafHelper.readBaseTreeUri(context)
        val activeBasePath = AppStorageSafHelper.readBasePath(context)
        if (activeTreeUri.startsWith("content://") && activeBasePath.isBlank()) {
            return getWorkingLogsDirectory(context)
        }

        val baseLogsDir = File(getBaseDirectory(context), FOLDER_LOGS)
        if (AppStorageSafHelper.isDirectoryWritable(baseLogsDir)) return baseLogsDir
        return getWorkingLogsDirectory(context)
    }

    fun getModelsDirectory(context: Context? = null, customBasePath: String? = null): File {
        if (context == null) {
            return File(getBaseDirectory(null, customBasePath), FOLDER_MODELS).apply { if (!exists()) mkdirs() }
        }
        // Native AI/STT/Diarization engines require POSIX filesystem ownership across reinstalls;
        // always use app-private storage to prevent Android 11+ Scoped Storage EACCES failures.
        val appPrivateModelsDir = (context.getExternalFilesDir(FOLDER_MODELS)
            ?: File(context.filesDir, FOLDER_MODELS)).apply { if (!exists()) mkdirs() }

        migrateLegacyModelsSafely(context, appPrivateModelsDir)
        return appPrivateModelsDir
    }

    private fun migrateLegacyModelsSafely(context: Context, targetModelsDir: File) {
        val internalLegacyDir = File(context.filesDir, FOLDER_MODELS)
        if (internalLegacyDir.absolutePath != targetModelsDir.absolutePath) {
            copyModelsDirSafely(internalLegacyDir, targetModelsDir, requireKaldiCheck = false)
        }

        runCatching {
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            listOf(
                File(downloadsDir, "$LEGACY_RELATIVE_PATH/$FOLDER_MODELS"),
                File(downloadsDir, "App data/Madhumangal/$FOLDER_MODELS")
            ).forEach { legacyPublicDir ->
                copyModelsDirSafely(legacyPublicDir, targetModelsDir, requireKaldiCheck = true)
            }
        }
    }

    private fun copyModelsDirSafely(sourceModelsDir: File, targetModelsDir: File, requireKaldiCheck: Boolean) {
        runCatching {
            if (!sourceModelsDir.exists() || !sourceModelsDir.isDirectory || !sourceModelsDir.canRead()) return
            sourceModelsDir.listFiles()?.forEach { legacyEntry ->
                runCatching {
                    val dest = File(targetModelsDir, legacyEntry.name)
                    if (legacyEntry.isDirectory) {
                        if (VoskModelLocator.findValidModelDir(dest) != null) return@runCatching
                        if (!requireKaldiCheck || VoskModelLocator.findValidModelDir(legacyEntry) != null) {
                            legacyEntry.copyRecursively(dest, overwrite = true)
                        }
                    } else if (legacyEntry.isFile && legacyEntry.length() > 0L) {
                        if (!dest.exists() || dest.length() < legacyEntry.length()) {
                            legacyEntry.copyTo(dest, overwrite = true)
                        }
                    }
                }
            }
        }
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
