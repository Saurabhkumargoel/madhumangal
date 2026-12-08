package com.madhumangal.util

import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.madhumangal.BuildConfig
import java.io.File
import java.util.Locale

internal object AppStorageIntentHelper {

    fun openFolderWithIntent(context: Context, folder: File): Boolean {
        return try {
            if (!folder.exists()) folder.mkdirs()
            copyPathToClipboard(context, folder.absolutePath)

            val contentUri = runCatching {
                FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileprovider", folder)
            }.getOrNull()
            val relativePath = if (folder.absolutePath.contains("/storage/emulated/0/")) {
                folder.absolutePath.substringAfter("/storage/emulated/0/")
            } else {
                folder.name
            }
            val docUri = Uri.parse("content://com.android.externalstorage.documents/document/primary%3A${relativePath.replace("/", "%2F")}")
            val folderIntent = Intent(Intent.ACTION_VIEW).apply {
                if (contentUri != null) setDataAndType(contentUri, "resource/folder")
                else setDataAndType(docUri, "vnd.android.document/directory")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(folderIntent, "Open folder with...").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStartActivity(context, chooser)) {
                Toast.makeText(context, "📁 Opening folder: ${folder.name}", Toast.LENGTH_SHORT).show()
                return true
            }
            if (tryStartActivity(context, Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))) {
                return true
            }
            Toast.makeText(context, "📁 Path copied to clipboard: ${folder.absolutePath}", Toast.LENGTH_LONG).show()
            true
        } catch (e: Exception) {
            AppLogger.e("STORAGE", "Failed to open folder: ${folder.absolutePath}", e)
            Toast.makeText(context, "Path copied: ${folder.name}", Toast.LENGTH_SHORT).show()
            false
        }
    }

    private fun tryStartActivity(context: Context, intent: Intent): Boolean =
        runCatching { context.startActivity(intent); true }.getOrDefault(false)

    fun copyPathToClipboard(context: Context, path: String) {
        runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("Folder Path", path))
            AppLogger.i("STORAGE", "Copied path to clipboard: $path")
        }.onFailure { AppLogger.e("STORAGE", "Failed to copy to clipboard", it) }
    }

    fun openFileWithIntent(context: Context, file: File): Boolean {
        return try {
            if (!file.exists()) return false
            if (file.isDirectory) return openFolderWithIntent(context, file)
            val uri = FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileprovider", file)
            val mimeType = when (file.extension.lowercase(Locale.ROOT)) {
                "md", "txt", "log", "srt", "vtt" -> "text/plain"
                "html" -> "text/html"
                "wav", "mp3" -> "audio/*"
                else -> "*/*"
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            AppLogger.e("STORAGE", "Failed to open file via Intent: ${file.name}", e)
            false
        }
    }

    fun cleanupWasteModels(context: Context): Int {
        val sp = context.getSharedPreferences("app_internal_cleanup", Context.MODE_PRIVATE)
        if (sp.getBoolean("waste_models_cleaned_v2", false)) return 0
        var deletedCount = 0
        runCatching {
            val modelsDir = AppStorageManager.getModelsDirectory(context)
            val wasteStubs = listOf("whisper_tiny.bin", "whisper_base.bin", "indic_conformer.bin", "local_llama.bin")
            for (stubName in wasteStubs) {
                val stubFile = File(modelsDir, stubName)
                if (stubFile.exists() && stubFile.length() < 10_000L && stubFile.delete()) {
                    deletedCount++
                    AppLogger.i("STORAGE", "Deleted waste stub model: $stubName")
                }
            }
            sp.edit().putBoolean("waste_models_cleaned_v2", true).apply()
        }.onFailure { AppLogger.e("STORAGE", "Error cleaning up waste models", it) }
        return deletedCount
    }

    fun deleteAudioSegmentArtifacts(
        context: Context,
        audioFilePath: String,
        customTransDir: String = "",
        customNotesDir: String = ""
    ) {
        runCatching {
            val audioFile = File(audioFilePath)
            val nameWithoutExt = audioFile.nameWithoutExtension
            if (audioFile.exists()) {
                audioFile.delete()
                AppLogger.i("STORAGE", "Deleted audio chunk: ${audioFile.name}")
            }
            AppStorageManager.getTranscriptionsDirectory(context, customTransDir).listFiles()?.forEach { f ->
                if (f.name.contains(nameWithoutExt)) f.delete()
            }
            AppStorageManager.getNotesDirectory(context, customNotesDir).listFiles()?.forEach { f ->
                if (f.name.contains(nameWithoutExt)) f.delete()
            }
        }.onFailure { AppLogger.e("STORAGE", "Error deleting artifacts for $audioFilePath", it) }
    }
}
