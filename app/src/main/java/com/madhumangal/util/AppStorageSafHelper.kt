package com.madhumangal.util

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File

/**
 * Synchronous SharedPreferences mirror for active storage paths & SAF tree URIs,
 * plus lightweight [DocumentsContract] mirroring for SAF `content://` folders.
 */
internal object AppStorageSafHelper {

    private const val PREFS_NAME = "madhumangal_storage_prefs"
    private const val KEY_BASE_PATH = "active_base_path"
    private const val KEY_BASE_TREE_URI = "active_base_tree_uri"
    private const val KEY_AUDIO_PATH = "active_audio_path"
    private const val KEY_TRANSCRIPTIONS_PATH = "active_transcriptions_path"
    private const val KEY_NOTES_PATH = "active_notes_path"
    private const val KEY_LOGS_PATH = "active_logs_path"

    fun saveAllPaths(
        context: Context,
        basePath: String,
        baseTreeUri: String,
        audioPath: String,
        transcriptionsPath: String,
        notesPath: String,
        logsPath: String
    ) {
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_BASE_PATH, basePath.trim())
                .putString(KEY_BASE_TREE_URI, baseTreeUri.trim())
                .putString(KEY_AUDIO_PATH, audioPath.trim())
                .putString(KEY_TRANSCRIPTIONS_PATH, transcriptionsPath.trim())
                .putString(KEY_NOTES_PATH, notesPath.trim())
                .putString(KEY_LOGS_PATH, logsPath.trim())
                .apply()
        }
    }

    fun updatePath(context: Context, key: String, value: String) {
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(key, value.trim())
                .apply()
        }
    }

    fun saveBasePath(context: Context, path: String) = updatePath(context, KEY_BASE_PATH, path)
    fun saveBaseTreeUri(context: Context, treeUri: String) = updatePath(context, KEY_BASE_TREE_URI, treeUri)
    fun saveAudioPath(context: Context, path: String) = updatePath(context, KEY_AUDIO_PATH, path)
    fun saveTranscriptionsPath(context: Context, path: String) = updatePath(context, KEY_TRANSCRIPTIONS_PATH, path)
    fun saveNotesPath(context: Context, path: String) = updatePath(context, KEY_NOTES_PATH, path)
    fun saveLogsPath(context: Context, path: String) = updatePath(context, KEY_LOGS_PATH, path)

    fun readBasePath(context: Context?): String = readString(context, KEY_BASE_PATH)
    fun readBaseTreeUri(context: Context?): String = readString(context, KEY_BASE_TREE_URI)

    fun readSubdirPath(context: Context?, folder: String): String {
        val key = when (folder) {
            AppStorageManager.FOLDER_AUDIO -> KEY_AUDIO_PATH
            AppStorageManager.FOLDER_TRANSCRIPTIONS -> KEY_TRANSCRIPTIONS_PATH
            AppStorageManager.FOLDER_NOTES -> KEY_NOTES_PATH
            AppStorageManager.FOLDER_LOGS -> KEY_LOGS_PATH
            else -> return ""
        }
        return readString(context, key)
    }

    private fun readString(context: Context?, key: String): String {
        if (context == null) return ""
        return runCatching {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(key, "")
                .orEmpty()
                .trim()
        }.getOrDefault("")
    }

    /**
     * Checks whether a directory can actually be written to (probes with a temporary file
     * when `canWrite()` may misreport on Android 11+ FUSE/Scoped Storage).
     */
    fun isDirectoryWritable(dir: File): Boolean {
        return runCatching {
            if (!dir.exists() && !dir.mkdirs()) return@runCatching false
            if (!dir.isDirectory || !dir.canWrite()) return@runCatching false
            val probe = File(dir, ".mm_write_probe")
            probe.outputStream().use { it.write(1) }
            probe.delete()
            true
        }.getOrDefault(false)
    }

    /**
     * Mirrors a local file's contents into `<treeUri>/<subfolderName>/<sourceFile.name>`
     * using [DocumentsContract] so SAF `content://` folders stay synchronized without `EACCES`.
     */
    fun mirrorFileToTreeSubdir(
        context: Context,
        treeUriString: String,
        subfolderName: String,
        sourceFile: File,
        mimeType: String = "text/plain"
    ): Boolean {
        if (!treeUriString.startsWith("content://") || !sourceFile.exists()) return false
        return runCatching {
            val treeUri = Uri.parse(treeUriString)
            val resolver = context.contentResolver
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri) ?: return false
            val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
            val subDirUri = findOrCreateDir(resolver, treeUri, rootDocId, rootDocUri, subfolderName)
                ?: return false
            val subDirDocId = DocumentsContract.getDocumentId(subDirUri)
            val targetDocUri = findOrCreateFile(
                resolver = resolver,
                treeUri = treeUri,
                parentDocId = subDirDocId,
                parentDocUri = subDirUri,
                fileName = sourceFile.name,
                mimeType = mimeType
            ) ?: return false

            resolver.openOutputStream(targetDocUri, "wt")?.use { out ->
                sourceFile.inputStream().use { it.copyTo(out) }
            } ?: return false
            true
        }.getOrDefault(false)
    }

    private fun findOrCreateDir(
        resolver: android.content.ContentResolver,
        treeUri: Uri,
        parentDocId: String,
        parentDocUri: Uri,
        dirName: String
    ): Uri? {
        findChildUri(resolver, treeUri, parentDocId, dirName)?.let { return it }
        return DocumentsContract.createDocument(
            resolver,
            parentDocUri,
            DocumentsContract.Document.MIME_TYPE_DIR,
            dirName
        )
    }

    private fun findOrCreateFile(
        resolver: android.content.ContentResolver,
        treeUri: Uri,
        parentDocId: String,
        parentDocUri: Uri,
        fileName: String,
        mimeType: String
    ): Uri? {
        findChildUri(resolver, treeUri, parentDocId, fileName)?.let { return it }
        return DocumentsContract.createDocument(resolver, parentDocUri, mimeType, fileName)
    }

    private fun findChildUri(
        resolver: android.content.ContentResolver,
        treeUri: Uri,
        parentDocId: String,
        displayName: String
    ): Uri? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME
        )
        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            while (cursor.moveToNext()) {
                if (idIdx >= 0 && nameIdx >= 0 && cursor.getString(nameIdx) == displayName) {
                    return DocumentsContract.buildDocumentUriUsingTree(treeUri, cursor.getString(idIdx))
                }
            }
        }
        return null
    }
}
