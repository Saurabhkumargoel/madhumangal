package com.madhumangal.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.speech.SpeechRecognizer
import com.madhumangal.MadhumangalApplication
import com.madhumangal.data.ModelValidationResult
import com.madhumangal.data.PreferencesRepository
import com.madhumangal.data.UserPreferences
import com.madhumangal.stt.VoskSTTEngine
import com.madhumangal.util.AppLogger
import com.madhumangal.util.AppStorageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

enum class ModelDownloadStatus {
    IDLE,
    DOWNLOADING,
    PAUSED,
    EXTRACTING,
    COMPLETED,
    ERROR
}

data class ModelDownloadProgress(
    val modelId: String,
    val status: ModelDownloadStatus = ModelDownloadStatus.IDLE,
    val progress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val errorMessage: String? = null
)

internal class MainViewModelModelDelegate(
    private val app: MadhumangalApplication,
    private val scope: CoroutineScope,
    private val prefsRepo: PreferencesRepository,
    private val userPreferences: StateFlow<UserPreferences>
) {
    private val _modelDownloadStates = MutableStateFlow<Map<String, ModelDownloadProgress>>(emptyMap())
    val modelDownloadStates: StateFlow<Map<String, ModelDownloadProgress>> = _modelDownloadStates.asStateFlow()

    private val activeDownloadJobs = ConcurrentHashMap<String, Job>()
    private val pauseFlags = ConcurrentHashMap<String, AtomicBoolean>()
    private val activeConnections = ConcurrentHashMap<String, HttpURLConnection>()

    fun startOrResumeModelDownload(
        modelId: String,
        onProgress: (Float) -> Unit = {},
        onComplete: (Boolean) -> Unit = {}
    ) {
        if (_modelDownloadStates.value[modelId]?.status == ModelDownloadStatus.DOWNLOADING) return

        activeDownloadJobs[modelId]?.cancel()
        activeDownloadJobs.remove(modelId)
        activeConnections.remove(modelId)?.let { runCatching { it.disconnect() } }
        setAutoDownloadCancelled(modelId, cancelled = false)

        val pauseFlag = AtomicBoolean(false)
        pauseFlags[modelId] = pauseFlag

        val job = scope.launch(Dispatchers.IO) {
            try {
                AppLogger.i("MODEL", "Starting/resuming download for model: $modelId")
                val modelsDir = AppStorageManager.getModelsDirectory(app)
                val modelUrl = resolveModelUrl(modelId)
                if (modelUrl.isBlank() || !modelUrl.startsWith("http")) {
                    prefsRepo.setModelDownloaded(modelId, true)
                    _modelDownloadStates.update {
                        it + (modelId to ModelDownloadProgress(modelId, ModelDownloadStatus.COMPLETED, 1f))
                    }
                    withContext(Dispatchers.Main) { onProgress(1f); onComplete(true) }
                    return@launch
                }

                val isVosk = isVoskModel(modelId)
                val partFile = ModelDownloadTransport.partFileFor(modelsDir, modelId, isVosk)
                val targetFile = resolveTargetFile(modelsDir, modelId, isVosk)
                val hfToken = userPreferences.value.huggingFaceToken.trim()

                var existingBytes = if (partFile.exists()) partFile.length() else 0L
                var (conn, responseCode) = ModelDownloadTransport.openFollowingRedirects(
                    modelUrl, hfToken, existingBytes, modelId, activeConnections
                )
                if (responseCode == 416 && existingBytes > 0) {
                    AppLogger.w("MODEL", "HTTP 416 for $modelId; resetting partial file.")
                    conn.disconnect()
                    partFile.delete()
                    existingBytes = 0L
                    val retry = ModelDownloadTransport.openFollowingRedirects(
                        modelUrl, hfToken, 0L, modelId, activeConnections
                    )
                    conn = retry.first
                    responseCode = retry.second
                }
                if (responseCode !in 200..299) {
                    val err = conn.errorStream?.bufferedReader()?.use { it.readText().take(500) } ?: "HTTP $responseCode"
                    conn.disconnect()
                    throw IOException("Download failed with HTTP $responseCode: $err")
                }

                val result = ModelDownloadTransport.streamToPartFile(
                    conn = conn,
                    partFile = partFile,
                    existingBytes = existingBytes,
                    responseCode = responseCode,
                    pauseFlag = pauseFlag,
                    coroutineContext = coroutineContext,
                    onPaused = { dl, total ->
                        val p = if (total > 0) (dl.toFloat() / total).coerceIn(0f, 0.99f) else 0f
                        _modelDownloadStates.update {
                            it + (modelId to ModelDownloadProgress(modelId, ModelDownloadStatus.PAUSED, p, dl, total))
                        }
                    },
                    onProgress = { dl, total ->
                        val p = if (total > 0) (dl.toFloat() / total).coerceIn(0f, 0.95f) else 0f
                        _modelDownloadStates.update {
                            it + (modelId to ModelDownloadProgress(modelId, ModelDownloadStatus.DOWNLOADING, p, dl, total))
                        }
                        withContext(Dispatchers.Main) { onProgress(p) }
                    }
                )
                if (!result.completed) return@launch

                finalizeDownloadedModel(modelId, isVosk, partFile, targetFile, result.totalBytes)
                withContext(Dispatchers.Main) { onProgress(1f); onComplete(true) }
            } catch (t: Throwable) {
                if (pauseFlag.get() || !coroutineContext.isActive) return@launch
                AppLogger.e("MODEL", "Failed downloading model $modelId", t)
                _modelDownloadStates.update {
                    it + (modelId to ModelDownloadProgress(
                        modelId, ModelDownloadStatus.ERROR, errorMessage = t.localizedMessage ?: "Download failed"
                    ))
                }
                withContext(Dispatchers.Main) { onComplete(false) }
            } finally {
                activeConnections.remove(modelId)?.let { runCatching { it.disconnect() } }
                activeDownloadJobs.remove(modelId)
            }
        }
        activeDownloadJobs[modelId] = job
    }

    private suspend fun finalizeDownloadedModel(
        modelId: String,
        isVosk: Boolean,
        partFile: File,
        targetFinalFile: File,
        totalBytes: Long
    ) {
        if (isVosk) {
            _modelDownloadStates.update {
                it + (modelId to ModelDownloadProgress(modelId, ModelDownloadStatus.EXTRACTING, 0.96f, totalBytes, totalBytes))
            }
            val modelsDir = AppStorageManager.getModelsDirectory(app)
            val stagingDir = ModelDownloadTransport.stagingDirFor(modelsDir, modelId)
            ModelDownloadTransport.installZipModelAtomic(
                zipFile = partFile,
                stagingDir = stagingDir,
                targetDir = targetFinalFile,
                requireKaldiValidation = true
            )
            partFile.delete()
        } else {
            if (targetFinalFile.exists()) targetFinalFile.delete()
            if (!partFile.renameTo(targetFinalFile)) {
                partFile.copyTo(targetFinalFile, overwrite = true)
                partFile.delete()
            }
        }
        prefsRepo.setModelDownloaded(modelId, true)
        _modelDownloadStates.update {
            it + (modelId to ModelDownloadProgress(modelId, ModelDownloadStatus.COMPLETED, 1.0f, totalBytes, totalBytes))
        }
        AppLogger.i("MODEL", "Model $modelId ready at ${targetFinalFile.absolutePath}")
    }

    fun pauseModelDownload(modelId: String) {
        pauseFlags[modelId]?.set(true)
        activeConnections.remove(modelId)?.let { runCatching { it.disconnect() } }
        activeDownloadJobs.remove(modelId)?.cancel()
        _modelDownloadStates.update { current ->
            val prev = current[modelId]
            if (prev != null) current + (modelId to prev.copy(status = ModelDownloadStatus.PAUSED)) else current
        }
    }

    fun cancelModelDownload(modelId: String) {
        pauseFlags[modelId]?.set(true)
        activeConnections.remove(modelId)?.let { runCatching { it.disconnect() } }
        activeDownloadJobs.remove(modelId)?.cancel()
        pauseFlags.remove(modelId)
        setAutoDownloadCancelled(modelId, cancelled = true)
        val modelsDir = AppStorageManager.getModelsDirectory(app)
        ModelDownloadTransport.cleanupStaleDownloadArtifacts(modelsDir, modelId)
        _modelDownloadStates.update { it - modelId }
    }

    fun isAutoDownloadCancelled(modelId: String): Boolean {
        return runCatching {
            app.getSharedPreferences(MODEL_PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean("$KEY_CANCELLED_PREFIX$modelId", false)
        }.getOrDefault(false)
    }

    private fun setAutoDownloadCancelled(modelId: String, cancelled: Boolean) {
        runCatching {
            app.getSharedPreferences(MODEL_PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean("$KEY_CANCELLED_PREFIX$modelId", cancelled)
                .apply()
        }
    }

    fun importModelZipFromUri(uri: Uri, modelId: String, onComplete: (Boolean, String) -> Unit) {
        scope.launch(Dispatchers.IO) {
            val modelsDir = AppStorageManager.getModelsDirectory(app)
            val tempZip = File(modelsDir, "${modelId}.import.zip.part")
            try {
                val targetDir = resolveTargetFile(modelsDir, modelId, true)
                val stagingDir = ModelDownloadTransport.stagingDirFor(modelsDir, modelId)
                app.contentResolver.openInputStream(uri)?.use { inputStream ->
                    tempZip.outputStream().use { out -> inputStream.copyTo(out) }
                } ?: run {
                    withContext(Dispatchers.Main) { onComplete(false, "Could not open selected file") }
                    return@launch
                }
                val entriesCount = ModelDownloadTransport.installZipModelAtomic(
                    zipFile = tempZip,
                    stagingDir = stagingDir,
                    targetDir = targetDir,
                    requireKaldiValidation = isVoskModel(modelId)
                )
                prefsRepo.setModelDownloaded(modelId, true)
                withContext(Dispatchers.Main) { onComplete(true, "Model imported successfully ($entriesCount files)") }
            } catch (e: Exception) {
                AppLogger.e("MODEL", "Failed to import model ZIP from URI", e)
                withContext(Dispatchers.Main) { onComplete(false, "Import failed: ${e.message}") }
            } finally {
                runCatching { tempZip.delete() }
            }
        }
    }

    fun importModelFileFromUri(uri: Uri, targetModelId: String, onComplete: (Boolean, String) -> Unit) {
        scope.launch(Dispatchers.IO) {
            try {
                val modelsDir = AppStorageManager.getModelsDirectory(app).apply { mkdirs() }
                var fileName = "imported_model.bin"
                app.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx != -1 && cursor.moveToFirst()) fileName = cursor.getString(idx) ?: fileName
                }
                val destFile = File(modelsDir, "${targetModelId}.bin")
                app.contentResolver.openInputStream(uri)?.use { input ->
                    destFile.outputStream().use { input.copyTo(it) }
                } ?: throw IOException("Cannot open input stream from selected URI")

                if (destFile.exists() && destFile.length() > 0) {
                    prefsRepo.setModelDownloaded(targetModelId, true)
                    withContext(Dispatchers.Main) {
                        onComplete(true, "Model file '$fileName' imported (${destFile.length() / (1024 * 1024)} MB)!")
                    }
                } else {
                    withContext(Dispatchers.Main) { onComplete(false, "Imported file was empty") }
                }
            } catch (e: Exception) {
                AppLogger.e("MODEL", "Failed to import model file from URI", e)
                withContext(Dispatchers.Main) { onComplete(false, "Import failed: ${e.message}") }
            }
        }
    }

    fun exportModelsDirectory(onResult: (Boolean, String) -> Unit) {
        scope.launch {
            val result = AppStorageManager.exportModelsDirectory(app)
            onResult(result.isSuccess, result.message)
        }
    }

    fun exportModelsZip(onResult: (Boolean, String) -> Unit) {
        scope.launch {
            val zipFile = AppStorageManager.exportModelsToZip(app)
            if (zipFile != null && zipFile.exists()) {
                onResult(true, "Exported models ZIP (${zipFile.length() / 1024} KB) to: ${zipFile.name}")
            } else {
                onResult(false, "Failed to create models ZIP archive")
            }
        }
    }

    fun deleteModel(modelId: String) {
        scope.launch(Dispatchers.IO) {
            try {
                cancelModelDownload(modelId)
                val modelsDir = AppStorageManager.getModelsDirectory(app)
                when (modelId) {
                    UserPreferences.STT_MODEL_VOSK_HINDI -> File(modelsDir, VoskSTTEngine.MODEL_DIR_NAME).deleteRecursively()
                    UserPreferences.STT_MODEL_VOSK_EN_IN -> File(modelsDir, VoskSTTEngine.MODEL_DIR_EN_IN).deleteRecursively()
                    UserPreferences.STT_MODEL_VOSK_HINDI_LARGE -> File(modelsDir, VoskSTTEngine.MODEL_DIR_HINDI_LARGE).deleteRecursively()
                    else -> {
                        File(modelsDir, "${modelId}.bin").takeIf { it.exists() }?.delete()
                        File(modelsDir, "${modelId}.gguf").takeIf { it.exists() }?.delete()
                    }
                }
                _modelDownloadStates.update { it - modelId }
                prefsRepo.setModelDownloaded(modelId, false)
            } catch (t: Throwable) {
                AppLogger.e("MODEL", "Failed deleting model $modelId", t)
            }
        }
    }

    fun deployLocalAiModel(modelId: String, onProgress: (Float) -> Unit, onComplete: (Boolean, String) -> Unit) {
        scope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                onProgress(1f)
                onComplete(false, "Local runtime plugin for $modelId is not installed yet.")
            }
        }
    }

    fun validateCurrentModel(context: Context): ModelValidationResult {
        val prefs = userPreferences.value
        val isSpeechAvailable = SpeechRecognizer.isRecognitionAvailable(context)
        return UserPreferences.validateModelSelection(
            prefs = prefs,
            isRecognitionAvailable = isSpeechAvailable,
            isModelDownloaded = { id ->
                prefs.downloadedModels.contains(id) || when (id) {
                    UserPreferences.STT_MODEL_VOSK_HINDI -> VoskSTTEngine.ModelStatus.isInstalled(context, VoskSTTEngine.MODEL_DIR_NAME)
                    UserPreferences.STT_MODEL_VOSK_EN_IN -> VoskSTTEngine.ModelStatus.isInstalled(context, VoskSTTEngine.MODEL_DIR_EN_IN)
                    UserPreferences.STT_MODEL_VOSK_HINDI_LARGE -> VoskSTTEngine.ModelStatus.isInstalled(context, VoskSTTEngine.MODEL_DIR_HINDI_LARGE)
                    else -> false
                }
            }
        )
    }

    private fun isVoskModel(modelId: String): Boolean = modelId in setOf(
        UserPreferences.STT_MODEL_VOSK_EN_IN,
        UserPreferences.STT_MODEL_VOSK_HINDI_LARGE,
        UserPreferences.STT_MODEL_VOSK_HINDI
    )

    private fun resolveModelUrl(modelId: String): String =
        UserPreferences.AVAILABLE_AI_MODELS.find { it.id == modelId }?.downloadUrl
            ?: UserPreferences.AVAILABLE_STT_MODELS.find { it.id == modelId }?.downloadUrl
            ?: ""

    private fun resolveTargetFile(modelsDir: File, modelId: String, isVosk: Boolean): File {
        if (!isVosk) return File(modelsDir, "${modelId}.bin")
        val dirName = when (modelId) {
            UserPreferences.STT_MODEL_VOSK_EN_IN -> VoskSTTEngine.MODEL_DIR_EN_IN
            UserPreferences.STT_MODEL_VOSK_HINDI_LARGE -> VoskSTTEngine.MODEL_DIR_HINDI_LARGE
            else -> VoskSTTEngine.MODEL_DIR_NAME
        }
        return File(modelsDir, dirName)
    }

    companion object {
        private const val MODEL_PREFS_NAME = "madhumangal_model_prefs"
        private const val KEY_CANCELLED_PREFIX = "auto_download_cancelled_"
    }
}
