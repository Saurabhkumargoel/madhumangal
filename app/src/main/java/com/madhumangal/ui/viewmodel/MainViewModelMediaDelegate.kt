package com.madhumangal.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.OpenableColumns
import android.provider.Settings
import com.madhumangal.MadhumangalApplication
import com.madhumangal.audio.AudioRecordingService
import com.madhumangal.audio.AudioRecordingState
import com.madhumangal.data.AudioSegment
import com.madhumangal.data.NoteTaskDao
import com.madhumangal.data.PreferencesRepository
import com.madhumangal.data.TranscriptionDao
import com.madhumangal.util.AppLogger
import com.madhumangal.util.AppStorageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal class MainViewModelMediaDelegate(
    private val app: MadhumangalApplication,
    private val scope: CoroutineScope,
    private val prefsRepo: PreferencesRepository,
    private val transcriptionDao: TranscriptionDao,
    private val noteTaskDao: NoteTaskDao
) {
    private val _audioStorageMb = MutableStateFlow(0f)
    val audioStorageMb: StateFlow<Float> = _audioStorageMb.asStateFlow()

    private val _isExporting = MutableStateFlow(false)
    val isExporting: StateFlow<Boolean> = _isExporting.asStateFlow()

    private val _exportMessage = MutableStateFlow<String?>(null)
    val exportMessage: StateFlow<String?> = _exportMessage.asStateFlow()

    private val _isSyncingFiles = MutableStateFlow(false)
    val isSyncingFiles: StateFlow<Boolean> = _isSyncingFiles.asStateFlow()

    suspend fun runStartupCleanup() {
        transcriptionDao.cleanupPendingErrorTexts()
        noteTaskDao.cleanupDummyTasks()
        val contaminated = transcriptionDao.getContaminatedTranscriptions()
        for (c in contaminated) {
            val clean = AppStorageManager.stripMetadataFromTranscript(c.text)
            if (clean != c.text) transcriptionDao.updateTranscriptionText(c.id, clean)
        }
        AppStorageManager.cleanupWasteModels(app)
    }

    fun syncStorageFilesWithDatabase(onComplete: ((Boolean, String) -> Unit)? = null) {
        if (_isSyncingFiles.value) return
        _isSyncingFiles.value = true
        scope.launch(Dispatchers.IO) {
            try {
                val prefs = prefsRepo.userPreferencesFlow.first()
                val result = AppStorageManager.syncStorageFilesWithDatabase(
                    context = app,
                    database = app.database,
                    customBasePath = prefs.baseFolderPath.ifBlank { null },
                    customSourcePath = prefs.lastExportSourcePath.ifBlank { null }
                )
                refreshStorageUsage()
                withContext(Dispatchers.Main) { onComplete?.invoke(true, result.message) }
            } catch (e: Exception) {
                AppLogger.e("STORAGE", "Sync error", e)
                withContext(Dispatchers.Main) { onComplete?.invoke(false, "Sync failed: ${e.message}") }
            } finally {
                _isSyncingFiles.value = false
            }
        }
    }

    fun exportAllMedia(onComplete: (Boolean, String) -> Unit) {
        if (_isExporting.value) return
        _isExporting.value = true
        scope.launch(Dispatchers.IO) {
            try {
                val prefs = prefsRepo.userPreferencesFlow.first()
                val result = AppStorageManager.exportAllMediaToCurrentLocation(
                    context = app,
                    database = app.database,
                    sourceBasePath = prefs.lastExportSourcePath.ifBlank { null },
                    targetBasePath = prefs.baseFolderPath.ifBlank { null },
                    customAudioDir = prefs.audioFolderPath,
                    customTranscriptionsDir = prefs.transcriptionFolderPath,
                    customNotesDir = prefs.notesFolderPath,
                    customLogsDir = prefs.logsFolderPath
                )
                if (result.isSuccess && prefs.baseFolderPath.isNotBlank()) {
                    prefsRepo.updateLastExportSourcePath(prefs.baseFolderPath)
                }
                _exportMessage.value = result.message
                refreshStorageUsage()
                withContext(Dispatchers.Main) { onComplete(result.isSuccess, result.message) }
            } catch (e: Exception) {
                val errMsg = "Export failed: ${e.message}"
                _exportMessage.value = errMsg
                withContext(Dispatchers.Main) { onComplete(false, errMsg) }
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun refreshStorageUsage() {
        scope.launch(Dispatchers.IO) {
            val prefs = runCatching { prefsRepo.userPreferencesFlow.first() }.getOrNull()
            val audioDir = AppStorageManager.getAudioDirectory(app, prefs?.audioFolderPath?.ifBlank { null })
            val legacyAudioDir = File(app.filesDir, "audio_chunks")
            var totalBytes = 0L
            if (audioDir.exists()) totalBytes += audioDir.listFiles()?.sumOf { it.length() } ?: 0L
            if (legacyAudioDir.exists()) totalBytes += legacyAudioDir.listFiles()?.sumOf { it.length() } ?: 0L
            _audioStorageMb.value = totalBytes / (1024f * 1024f)
        }
    }

    fun clearAudioCache() {
        scope.launch(Dispatchers.IO) {
            val audioDir = File(app.filesDir, "audio_chunks")
            if (audioDir.exists()) audioDir.listFiles()?.forEach { it.delete() }
            refreshStorageUsage()
        }
    }

    fun deleteTranscription(id: Long) {
        scope.launch {
            transcriptionDao.deleteTranscription(id)
            refreshStorageUsage()
        }
    }

    fun startRecordingService(context: Context) {
        val intent = Intent(context, AudioRecordingService::class.java).apply {
            action = AudioRecordingService.ACTION_START
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }

    fun stopRecordingService(context: Context) = AudioRecordingService.stop(context)

    suspend fun getCurrentSessionSegments(): List<AudioSegment> {
        val sid = AudioRecordingState.currentSessionId.value
        return if (sid.isNotBlank()) app.database.audioSegmentDao().getSegmentsBySessionId(sid) else emptyList()
    }

    fun abortRecordingSession(context: Context, segmentIdsToDelete: Set<Long>, onComplete: (Int) -> Unit) {
        scope.launch(Dispatchers.IO) {
            stopRecordingService(context)
            val prefs = prefsRepo.userPreferencesFlow.first()
            var deletedCount = 0
            for (segId in segmentIdsToDelete) {
                val seg = app.database.audioSegmentDao().getSegmentById(segId) ?: continue
                AppStorageManager.deleteAudioSegmentArtifacts(
                    context = app,
                    audioFilePath = seg.filePath,
                    customTransDir = prefs.transcriptionFolderPath,
                    customNotesDir = prefs.notesFolderPath
                )
                transcriptionDao.deleteBySegmentId(segId)
                app.database.audioSegmentDao().deleteSegment(segId)
                deletedCount++
            }
            refreshStorageUsage()
            withContext(Dispatchers.Main) { onComplete(deletedCount) }
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun requestBatteryOptimizationExemption(context: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            context.startActivity(intent)
        }
    }

    fun importAudioFile(uri: Uri, onResult: (Boolean, String) -> Unit) {
        scope.launch(Dispatchers.IO) {
            try {
                val prefs = prefsRepo.userPreferencesFlow.first()
                val audioDir = AppStorageManager.getAudioDirectory(app, prefs.audioFolderPath)
                var fileName = "imported_${System.currentTimeMillis()}.wav"
                runCatching {
                    app.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx != -1 && cursor.moveToFirst()) {
                            val raw = cursor.getString(idx)
                            if (!raw.isNullOrBlank()) {
                                fileName = "import_${System.currentTimeMillis()}_${raw.replace("[^a-zA-Z0-9._-]".toRegex(), "_")}"
                            }
                        }
                    }
                }
                val destFile = File(audioDir, fileName)
                app.contentResolver.openInputStream(uri)?.use { input ->
                    destFile.outputStream().use { input.copyTo(it) }
                }
                if (!destFile.exists() || destFile.length() == 0L) {
                    withContext(Dispatchers.Main) { onResult(false, "Could not read audio file from device") }
                    return@launch
                }

                val sampleRate = prefs.sampleRate.coerceAtLeast(8000)
                val durationSec = ((destFile.length() - 44).coerceAtLeast(0) / (sampleRate * 2.0)).toInt().coerceIn(1, 7200)
                val segment = AudioSegment(
                    filePath = destFile.absolutePath,
                    startTimeMillis = System.currentTimeMillis(),
                    endTimeMillis = System.currentTimeMillis() + (durationSec * 1000L),
                    durationSeconds = durationSec,
                    overlapSeconds = 0,
                    status = AudioSegment.STATUS_PENDING,
                    sessionId = "imported_${System.currentTimeMillis()}"
                )
                val segmentId = app.database.audioSegmentDao().insertSegment(segment)
                refreshStorageUsage()
                AppLogger.i("AUDIO", "Imported audio file: ${destFile.name} as segment #$segmentId ($durationSec sec)")
                app.transcriptionManager.enqueueTranscription(segmentId, null)
                withContext(Dispatchers.Main) { onResult(true, "✅ Imported \"${destFile.name}\" as segment #$segmentId") }
            } catch (e: Exception) {
                AppLogger.e("AUDIO", "Failed to import audio file", e)
                withContext(Dispatchers.Main) { onResult(false, "Import failed: ${e.message}") }
            }
        }
    }

    fun mergeSessionTranscriptions(sessionId: String, onComplete: (Boolean, String, File?) -> Unit) {
        scope.launch(Dispatchers.IO) {
            try {
                val chunks = transcriptionDao.getTranscriptionsBySessionId(sessionId)
                if (chunks.isEmpty()) {
                    withContext(Dispatchers.Main) { onComplete(false, "No audio chunks found for this attempt", null) }
                    return@launch
                }
                val prefs = prefsRepo.userPreferencesFlow.first()
                val notesDir = AppStorageManager.getNotesDirectory(app, prefs.notesFolderPath)
                val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val cleanTag = sessionId.removePrefix("session_").removePrefix("attempt_")
                val mergedFile = File(notesDir, "merged_session_${cleanTag}_$timeStamp.md")
                val mergedContent = buildString {
                    appendLine("# 🎙️ Merged Recording Attempt: $sessionId")
                    appendLine("*Recorded: ${Date(chunks.first().timestampMillis)} • Total Chunks: ${chunks.size} • Total Audio: ${chunks.sumOf { it.durationSeconds }}s*")
                    appendLine()
                    appendLine("## 📝 Complete Unified Transcript")
                    appendLine()
                    chunks.forEachIndexed { index, chunk ->
                        val cleanText = chunk.text.trim()
                        if (cleanText.isNotBlank() && !cleanText.startsWith("[") && !cleanText.startsWith("Audio slice")) {
                            appendLine("**[Chunk #${index + 1} • ${chunk.durationSeconds}s${if (chunk.overlapSeconds > 0) " (Overlap: ${chunk.overlapSeconds}s)" else ""}]:**")
                            appendLine(cleanText)
                            appendLine()
                        }
                    }
                }
                mergedFile.writeText(mergedContent)
                withContext(Dispatchers.Main) { onComplete(true, "✅ Merged ${chunks.size} chunks into ${mergedFile.name}", mergedFile) }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { onComplete(false, "Merge failed: ${e.message}", null) }
            }
        }
    }
}
