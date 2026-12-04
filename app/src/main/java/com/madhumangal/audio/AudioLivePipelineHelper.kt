package com.madhumangal.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.madhumangal.MadhumangalApplication
import com.madhumangal.core.audio.AudioRecordingState
import com.madhumangal.data.AudioSegment
import com.madhumangal.stt.VoskSTTEngine
import com.madhumangal.util.AppLogger
import com.madhumangal.util.AppStorageManager
import java.io.File
import kotlin.math.abs
import kotlin.math.log10

/**
 * Cohesive hardware capture, level-metering, and segment-persistence helpers
 * extracted from [AudioRecordingService] to keep service lifecycle logic focused and <= 400 lines.
 */
internal object AudioLivePipelineHelper {

    @SuppressLint("MissingPermission")
    fun createAudioRecord(preferredRate: Int): Pair<AudioRecord, Int>? {
        val sources = listOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.DEFAULT
        )
        val rates = listOf(16000, preferredRate, 44100, 48000, 8000).distinct()

        for (source in sources) {
            for (rate in rates) {
                val minBuf = AudioRecord.getMinBufferSize(
                    rate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBuf <= 0) continue
                try {
                    val record = AudioRecord(
                        source,
                        rate,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        (minBuf * 2).coerceAtLeast(4096)
                    )
                    if (record.state == AudioRecord.STATE_INITIALIZED) {
                        return Pair(record, rate)
                    }
                    record.release()
                } catch (_: Exception) {
                }
            }
        }
        return null
    }

    fun resolveVoskModelDir(context: Context): File? {
        val candidates = listOf(
            VoskSTTEngine.MODEL_DIR_NAME,
            VoskSTTEngine.MODEL_DIR_EN_IN,
            VoskSTTEngine.MODEL_DIR_HINDI_LARGE
        )
        for (dirName in candidates) {
            if (VoskSTTEngine.ModelStatus.isInstalled(context, dirName)) {
                return VoskSTTEngine.ModelStatus.getModelDir(context, dirName)
            }
        }
        return null
    }

    fun updateLevelMeters(audioBuffer: ByteArray, length: Int) {
        var maxAmp = 0
        var i = 0
        while (i < length - 1) {
            val sample = (audioBuffer[i].toInt() and 0xFF) or (audioBuffer[i + 1].toInt() shl 8)
            val absSample = abs(sample.toShort().toInt())
            if (absSample > maxAmp) maxAmp = absSample
            i += 2
        }
        AudioRecordingState.currentAmplitude.value = (maxAmp / 32768f).coerceIn(0f, 1f)
        val db = if (maxAmp > 0) (20 * log10(maxAmp.toDouble() / 32768.0)).toInt().coerceIn(-60, 0) else -60
        AudioRecordingState.currentDb.value = db
        AudioRecordingState.isSpeechDetected.value = db > -40
    }

    suspend fun persistSegmentAndEnqueue(
        appContext: Context,
        sessionTimestamp: String,
        file: File,
        startTimeMillis: Long,
        endTimeMillis: Long,
        durationSeconds: Int,
        overlapSeconds: Int,
        speechCaptured: String,
        customTranscriptionDir: String?
    ) {
        val app = appContext as MadhumangalApplication
        val segment = AudioSegment(
            filePath = file.absolutePath,
            startTimeMillis = startTimeMillis,
            endTimeMillis = endTimeMillis,
            durationSeconds = durationSeconds,
            overlapSeconds = overlapSeconds,
            status = AudioSegment.STATUS_PENDING,
            sessionId = "session_$sessionTimestamp"
        )
        val segmentId = app.database.audioSegmentDao().insertSegment(segment)
        AudioRecordingState.createdSegmentsCount.value = AudioRecordingState.createdSegmentsCount.value + 1

        AppLogger.i("AUDIO", "Created segment #$segmentId: ${file.name} (${durationSeconds}s)")

        if (speechCaptured.isNotBlank()) {
            AppStorageManager.saveChunkSrt(
                context = appContext,
                audioFileName = file.name,
                text = speechCaptured,
                durationSeconds = durationSeconds,
                customDir = customTranscriptionDir
            )
        }

        app.transcriptionManager.enqueueTranscription(segmentId, speechCaptured.ifBlank { null })
    }

    fun releaseSilently(action: () -> Unit) {
        try {
            action()
        } catch (_: Throwable) {
        }
    }
}

internal class SpeechCycleAccumulator {
    private val currentCycleSpeech = StringBuilder()
    private var lastPartialSpeech = ""
    private val lock = Any()

    fun onPartial(partial: String) {
        synchronized(lock) { lastPartialSpeech = partial }
        AudioRecordingState.liveTranscript.value = partial
    }

    fun onFinal(text: String) {
        synchronized(lock) {
            if (currentCycleSpeech.isNotEmpty()) currentCycleSpeech.append(" ")
            currentCycleSpeech.append(text)
            lastPartialSpeech = ""
        }
        AudioRecordingState.liveTranscript.value = text
    }

    fun consumeCycleSpeech(): String = synchronized(lock) {
        val finalized = currentCycleSpeech.toString().trim()
        currentCycleSpeech.clear()
        if (finalized.isNotBlank()) {
            lastPartialSpeech = ""
            finalized
        } else if (lastPartialSpeech.isNotBlank()) {
            val partial = lastPartialSpeech.trim()
            lastPartialSpeech = ""
            partial
        } else {
            ""
        }
    }
}
