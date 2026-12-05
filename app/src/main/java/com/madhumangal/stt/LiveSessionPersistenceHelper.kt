package com.madhumangal.stt

import android.content.Context
import com.madhumangal.core.audio.LiveTranscriptBus
import com.madhumangal.core.audio.SttFallbackDecision
import com.madhumangal.core.audio.SttFallbackPolicy
import com.madhumangal.data.AudioSegment
import com.madhumangal.data.AudioSegmentDao
import com.madhumangal.data.Transcription
import com.madhumangal.data.TranscriptionDao
import com.madhumangal.data.UserPreferences
import com.madhumangal.plugins.stt.vosk.VoskModelLocator
import com.madhumangal.util.AppStorageManager

/**
 * Helper managing live-only STT session persistence (when [AudioRecord] is yielded to
 * external Google SpeechRecognizer) and local Vosk model availability checks.
 */
internal object LiveSessionPersistenceHelper {

    suspend fun checkpointLiveSession(
        audioSegmentDao: AudioSegmentDao,
        transcriptionDao: TranscriptionDao,
        sessionId: String,
        sessionTimestamp: String,
        startTimeMillis: Long,
        endTimeMillis: Long,
        text: String,
        existingSegmentId: Long? = null
    ): Long? {
        val clean = text.trim()
        if (clean.isEmpty()) return existingSegmentId
        val durationSec = ((endTimeMillis - startTimeMillis) / 1000L).toInt().coerceAtLeast(1)
        val segId = if (existingSegmentId != null) {
            audioSegmentDao.getSegmentById(existingSegmentId)?.let { existing ->
                audioSegmentDao.updateSegment(existing.copy(endTimeMillis = endTimeMillis, durationSeconds = durationSec))
            }
            existingSegmentId
        } else {
            audioSegmentDao.insertSegment(
                AudioSegment(
                    filePath = "live_session_$sessionTimestamp.txt",
                    startTimeMillis = startTimeMillis,
                    endTimeMillis = endTimeMillis,
                    durationSeconds = durationSec,
                    overlapSeconds = 0,
                    status = AudioSegment.STATUS_TRANSCRIBING,
                    sessionId = sessionId
                )
            )
        }
        transcriptionDao.deleteBySegmentId(segId)
        transcriptionDao.insertTranscription(
            Transcription(
                segmentId = segId,
                text = clean,
                timestampMillis = endTimeMillis,
                durationSeconds = durationSec,
                confidence = 0.90f
            )
        )
        return segId
    }

    suspend fun persistFinalLiveSession(
        context: Context,
        audioSegmentDao: AudioSegmentDao,
        transcriptionDao: TranscriptionDao,
        sessionId: String,
        sessionTimestamp: String,
        startTimeMillis: Long,
        endTimeMillis: Long,
        liveTranscript: String,
        selectedSttModel: String,
        activeGoogleError: String?,
        existingSegmentId: Long?,
        processSegment: suspend (Long, String?) -> Unit
    ) {
        val clean = liveTranscript.trim()
        if (clean.isNotEmpty()) {
            val durationSec = ((endTimeMillis - startTimeMillis) / 1000L).toInt().coerceAtLeast(1)
            val segId = if (existingSegmentId != null) {
                audioSegmentDao.getSegmentById(existingSegmentId)?.let { existing ->
                    audioSegmentDao.updateSegment(existing.copy(endTimeMillis = endTimeMillis, durationSeconds = durationSec))
                }
                transcriptionDao.deleteBySegmentId(existingSegmentId)
                existingSegmentId
            } else {
                audioSegmentDao.insertSegment(
                    AudioSegment(
                        filePath = "live_session_$sessionTimestamp.txt",
                        startTimeMillis = startTimeMillis,
                        endTimeMillis = endTimeMillis,
                        durationSeconds = durationSec,
                        overlapSeconds = 0,
                        status = AudioSegment.STATUS_PENDING,
                        sessionId = sessionId
                    )
                )
            }
            processSegment(segId, clean)
            return
        }

        val fallback = SttFallbackPolicy.resolve(
            selectedSttModel = selectedSttModel,
            hasAudioFile = false,
            isVoskInstalled = isAnyVoskInstalled(context, selectedSttModel),
            activeGoogleError = activeGoogleError
        )
        if (fallback is SttFallbackDecision.GoogleNoMatch &&
            (endTimeMillis - startTimeMillis >= 2000L || !activeGoogleError.isNullOrBlank())
        ) {
            LiveTranscriptBus.onError(fallback.diagnosticMessage)
        }
    }

    fun isAnyVoskInstalled(context: Context, selectedSttModel: String): Boolean {
        val dirForSelected = when (selectedSttModel) {
            UserPreferences.STT_MODEL_VOSK_EN_IN -> VoskSTTEngine.MODEL_DIR_EN_IN
            UserPreferences.STT_MODEL_VOSK_HINDI_LARGE -> VoskSTTEngine.MODEL_DIR_HINDI_LARGE
            UserPreferences.STT_MODEL_VOSK_HINDI -> VoskSTTEngine.MODEL_DIR_NAME
            else -> null
        }
        if (dirForSelected != null) {
            return VoskSTTEngine.ModelStatus.isInstalled(context, dirForSelected)
        }
        val modelsRoot = AppStorageManager.getModelsDirectory(context)
        if (VoskModelLocator.resolvePreferredModelDir(modelsRoot.absolutePath) != null) return true
        return VoskSTTEngine.ModelStatus.isInstalled(context, VoskSTTEngine.MODEL_DIR_NAME) ||
            VoskSTTEngine.ModelStatus.isInstalled(context, VoskSTTEngine.MODEL_DIR_EN_IN) ||
            VoskSTTEngine.ModelStatus.isInstalled(context, VoskSTTEngine.MODEL_DIR_HINDI_LARGE)
    }

    fun resolveInstalledVoskModelId(context: Context): String = when {
        VoskSTTEngine.ModelStatus.isInstalled(context, VoskSTTEngine.MODEL_DIR_NAME) -> UserPreferences.STT_MODEL_VOSK_HINDI
        VoskSTTEngine.ModelStatus.isInstalled(context, VoskSTTEngine.MODEL_DIR_EN_IN) -> UserPreferences.STT_MODEL_VOSK_EN_IN
        VoskSTTEngine.ModelStatus.isInstalled(context, VoskSTTEngine.MODEL_DIR_HINDI_LARGE) -> UserPreferences.STT_MODEL_VOSK_HINDI_LARGE
        else -> UserPreferences.STT_MODEL_VOSK_HINDI
    }
}
