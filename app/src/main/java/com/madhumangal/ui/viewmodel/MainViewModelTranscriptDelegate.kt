package com.madhumangal.ui.viewmodel

import android.widget.Toast
import com.madhumangal.MadhumangalApplication
import com.madhumangal.ai.GeminiApiService
import com.madhumangal.ai.TinyAiProcessor
import com.madhumangal.audio.AudioRecordingState
import com.madhumangal.data.NoteTask
import com.madhumangal.data.NoteTaskDao
import com.madhumangal.data.PreferencesRepository
import com.madhumangal.data.TranscriptionDao
import com.madhumangal.data.UserPreferences
import com.madhumangal.stt.HindiHinglishSTTEngine
import com.madhumangal.stt.VoskSTTEngine
import com.madhumangal.util.AppLogger
import com.madhumangal.util.AppStorageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal class MainViewModelTranscriptDelegate(
    private val app: MadhumangalApplication,
    private val scope: CoroutineScope,
    private val prefsRepo: PreferencesRepository,
    private val transcriptionDao: TranscriptionDao,
    private val noteTaskDao: NoteTaskDao
) {
    private val _transcribingIds = MutableStateFlow<Set<Long>>(emptySet())
    val transcribingIds: StateFlow<Set<Long>> = _transcribingIds.asStateFlow()

    private val _processingAiIds = MutableStateFlow<Set<Long>>(emptySet())
    val processingAiIds: StateFlow<Set<Long>> = _processingAiIds.asStateFlow()

    fun updateTranscriptionText(transcriptionId: Long, newText: String) {
        scope.launch(Dispatchers.IO) {
            transcriptionDao.updateTranscriptionText(transcriptionId, newText)
            val tasks = TinyAiProcessor().processTranscription(newText, transcriptionId)
            for (task in tasks) noteTaskDao.insertTask(task)
            val item = transcriptionDao.getTranscriptionWithAudioById(transcriptionId) ?: return@launch
            val audioFile = File(item.filePath)
            val prefs = prefsRepo.userPreferencesFlow.first()
            AppStorageManager.saveTranscriptionToFile(
                context = app,
                audioFileName = audioFile.name,
                text = newText,
                durationSeconds = item.durationSeconds,
                overlapSeconds = item.overlapSeconds,
                engineName = prefs.selectedSttModel,
                tasks = tasks,
                customTranscriptionDir = prefs.transcriptionFolderPath
            )
            AppStorageManager.saveNotesToFile(
                context = app,
                audioFileName = audioFile.name,
                transcriptionText = newText,
                tasks = tasks,
                customNotesDir = prefs.notesFolderPath
            )
            AppStorageManager.saveChunkSrt(
                context = app,
                audioFileName = audioFile.name,
                text = newText,
                durationSeconds = item.durationSeconds,
                customDir = prefs.transcriptionFolderPath
            )
        }
    }

    fun retranscribeSegment(
        transcriptionId: Long,
        modelIdOverride: String?,
        onResult: (Boolean, String) -> Unit
    ) {
        if (_transcribingIds.value.contains(transcriptionId)) return
        _transcribingIds.value = _transcribingIds.value + transcriptionId
        AppLogger.i("STT", "=== Manual Transcribe requested for segment #$transcriptionId (Model: ${modelIdOverride ?: "default"}) ===")

        scope.launch(Dispatchers.IO) {
            try {
                val item = transcriptionDao.getTranscriptionWithAudioById(transcriptionId)
                if (item == null) {
                    withContext(Dispatchers.Main) { onResult(false, "Segment not found") }
                    return@launch
                }
                val audioFile = File(item.filePath)
                if (!audioFile.exists() || audioFile.length() <= 44) {
                    withContext(Dispatchers.Main) { onResult(false, "Audio file not found on device") }
                    return@launch
                }

                val prefs = prefsRepo.userPreferencesFlow.first()
                val targetModel = modelIdOverride ?: prefs.selectedSttModel
                delay(650)

                var transcribedText: String? = null
                if (targetModel == UserPreferences.STT_MODEL_CLOUD_GEMINI && prefs.cloudApiKey.isNotBlank()) {
                    AppLogger.i("STT", "Sending ${audioFile.name} to Gemini Audio API...")
                    val geminiResult = GeminiApiService.transcribeAudioWithGemini(
                        audioFile = audioFile,
                        apiKey = prefs.cloudApiKey,
                        model = GeminiApiService.normalizeModelName(prefs.cloudModelName)
                    )
                    if (geminiResult.isSuccess) transcribedText = geminiResult.getOrNull()
                    else AppLogger.w("STT", "Gemini API error: ${geminiResult.exceptionOrNull()?.message}")
                }

                if (transcribedText.isNullOrBlank()) {
                    if (targetModel == UserPreferences.STT_MODEL_VOSK_HINDI ||
                        targetModel == UserPreferences.STT_MODEL_VOSK_EN_IN
                    ) {
                        val dirName = if (targetModel == UserPreferences.STT_MODEL_VOSK_EN_IN) {
                            VoskSTTEngine.MODEL_DIR_EN_IN
                        } else {
                            VoskSTTEngine.MODEL_DIR_NAME
                        }
                        val voskInstalled = VoskSTTEngine.ModelStatus.isInstalled(app, dirName)
                        if (voskInstalled && !prefs.downloadedModels.contains(targetModel)) {
                            prefsRepo.setModelDownloaded(targetModel, true)
                        }
                        if (!voskInstalled) {
                            val name = if (targetModel == UserPreferences.STT_MODEL_VOSK_EN_IN) "Vosk Indian English" else "Vosk Hindi"
                            withContext(Dispatchers.Main) {
                                onResult(false, "$name model not installed. Go to Settings → Transcription Models and tap 'Download Model'.")
                            }
                            return@launch
                        }
                    }
                    val engineResult = HindiHinglishSTTEngine(app, prefsRepo).transcribeAudioFile(audioFile, targetModel)
                    if (engineResult.isSuccess) {
                        transcribedText = engineResult.getOrNull()
                    } else {
                        withContext(Dispatchers.Main) {
                            onResult(false, engineResult.exceptionOrNull()?.message ?: "Transcription failed")
                        }
                        return@launch
                    }
                }

                if (!transcribedText.isNullOrBlank()) {
                    transcriptionDao.updateTranscriptionText(transcriptionId, transcribedText)
                    AudioRecordingState.liveTranscript.value = transcribedText
                    AppStorageManager.saveTranscriptionToFile(
                        context = app,
                        audioFileName = audioFile.name,
                        text = transcribedText,
                        durationSeconds = item.durationSeconds,
                        overlapSeconds = item.overlapSeconds,
                        engineName = targetModel,
                        tasks = emptyList(),
                        customTranscriptionDir = prefs.transcriptionFolderPath
                    )
                    AppStorageManager.saveChunkSrt(
                        context = app,
                        audioFileName = audioFile.name,
                        text = transcribedText,
                        durationSeconds = item.durationSeconds,
                        customDir = prefs.transcriptionFolderPath
                    )
                    withContext(Dispatchers.Main) {
                        Toast.makeText(app, "✅ Transcription complete for segment #${item.id}", Toast.LENGTH_SHORT).show()
                        onResult(true, transcribedText)
                    }
                } else {
                    val failMsg = "No audible speech detected in audio file"
                    withContext(Dispatchers.Main) {
                        Toast.makeText(app, "⚠️ $failMsg", Toast.LENGTH_SHORT).show()
                        onResult(false, failMsg)
                    }
                }
            } catch (e: Exception) {
                AppLogger.e("STT", "Exception during retranscribe", e)
                withContext(Dispatchers.Main) {
                    Toast.makeText(app, "⚠️ Error: ${e.message}", Toast.LENGTH_SHORT).show()
                    onResult(false, e.message ?: "Error")
                }
            } finally {
                _transcribingIds.value = _transcribingIds.value - transcriptionId
            }
        }
    }

    fun reprocessAiTasks(
        transcriptionId: Long,
        aiModelOverride: String?,
        onResult: (Boolean, String) -> Unit
    ) {
        if (_processingAiIds.value.contains(transcriptionId)) return
        _processingAiIds.value = _processingAiIds.value + transcriptionId

        scope.launch(Dispatchers.IO) {
            try {
                val item = transcriptionDao.getTranscriptionWithAudioById(transcriptionId)
                if (item == null) {
                    withContext(Dispatchers.Main) { onResult(false, "Segment not found") }
                    return@launch
                }
                val text = item.text
                if (text.isBlank() || text.startsWith("[Ambient") || text.startsWith("[Silence") || text.startsWith("[Audio:")) {
                    withContext(Dispatchers.Main) { onResult(false, "No valid transcript yet. Please transcribe audio first.") }
                    return@launch
                }

                val prefs = prefsRepo.userPreferencesFlow.first()
                val targetAiModel = aiModelOverride ?: prefs.selectedAiModel
                delay(400)

                val extractedTasks = if (targetAiModel == UserPreferences.AI_MODEL_CLOUD_GEMINI && prefs.cloudApiKey.isNotBlank()) {
                    val geminiResult = GeminiApiService.extractTasksWithGemini(
                        transcript = text,
                        apiKey = prefs.cloudApiKey,
                        model = GeminiApiService.normalizeModelName(prefs.cloudModelName)
                    )
                    val list = geminiResult.getOrNull()
                    if (geminiResult.isSuccess && !list.isNullOrEmpty()) {
                        list.map {
                            NoteTask(
                                transcriptionId = transcriptionId,
                                title = it.title,
                                description = it.description,
                                categoryGroup = it.group,
                                priority = it.priority,
                                isLowHangingFruit = it.isLowHangingFruit,
                                isCompleted = false
                            )
                        }
                    } else {
                        TinyAiProcessor().processTranscription(text, transcriptionId)
                    }
                } else {
                    TinyAiProcessor().processTranscription(text, transcriptionId)
                }

                extractedTasks.forEach { noteTaskDao.insertTask(it) }
                AppStorageManager.saveNotesToFile(
                    context = app,
                    audioFileName = File(item.filePath).name,
                    transcriptionText = text,
                    tasks = extractedTasks,
                    customNotesDir = prefs.notesFolderPath
                )
                withContext(Dispatchers.Main) { onResult(true, "Extracted ${extractedTasks.size} tasks using $targetAiModel") }
            } catch (e: Exception) {
                AppLogger.e("AI", "Error in reprocessAiTasks", e)
                withContext(Dispatchers.Main) { onResult(false, e.message ?: "Task extraction failed") }
            } finally {
                _processingAiIds.value = _processingAiIds.value - transcriptionId
            }
        }
    }
}
