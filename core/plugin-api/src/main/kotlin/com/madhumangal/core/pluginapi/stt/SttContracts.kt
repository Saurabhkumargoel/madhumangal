package com.madhumangal.core.pluginapi.stt

import com.madhumangal.core.pluginapi.MadhuPlugin
import kotlinx.coroutines.flow.Flow

/** Execution surface supported by a speech-to-text plugin. */
enum class SttCapability {
    LIVE_ONLY,
    FILE_ONLY,
    BOTH
}

/** Canonical PCM format expected across the Dual-Bus Branch A analysis pipeline. */
data class AudioStreamConfig(
    val sampleRateHz: Int = 16_000,
    val channels: Int = 1,
    val bitsPerSample: Int = 16,
    val languageTag: String = "hi-IN",
    val muteRecognizerBeepsAfterFirstStart: Boolean = false
)

/** Timestamped speech recognition unit aligned to capture frame offsets. */
data class TranscriptChunk(
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val isFinal: Boolean,
    val confidence: Float,
    val languageTag: String
)

/** Contract for offline or live speech-to-text providers. */
interface SttPlugin : MadhuPlugin {
    val capability: SttCapability
    val supportedLanguages: Set<String>
    suspend fun transcribeFile(audioFilePath: String, config: AudioStreamConfig): Result<List<TranscriptChunk>>
    fun streamLive(audioFrames: Flow<ByteArray>, config: AudioStreamConfig): Flow<TranscriptChunk>
}

/** Diarized speaker attribution slice paired with optional embedding vector. */
data class SpeakerSegment(
    val speakerLabel: String,
    val startMs: Long,
    val endMs: Long,
    val confidence: Float,
    val embeddingVector: FloatArray? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SpeakerSegment) return false
        return speakerLabel == other.speakerLabel &&
            startMs == other.startMs &&
            endMs == other.endMs &&
            confidence == other.confidence &&
            (embeddingVector contentEquals other.embeddingVector)
    }

    override fun hashCode(): Int {
        var result = speakerLabel.hashCode()
        result = 31 * result + startMs.hashCode()
        result = 31 * result + endMs.hashCode()
        result = 31 * result + confidence.hashCode()
        result = 31 * result + (embeddingVector?.contentHashCode() ?: 0)
        return result
    }
}

/** Contract for speaker embedding extraction, clustering, and label matching. */
interface DiarizationPlugin : MadhuPlugin {
    suspend fun diarize(audioFilePath: String, sampleRateHz: Int = 16_000): Result<List<SpeakerSegment>>
    suspend fun matchSpeaker(embedding: FloatArray): String?
}

/** Cross-plugin contract for resolving unnamed speaker clusters and applying retroactive rename/merge. */
interface SpeakerIdentityOperations {
    suspend fun findLastUnknownSpeakerId(): Long?
    suspend fun renameSpeaker(speakerId: Long, displayName: String): Result<Unit>
    suspend fun mergeSpeakers(sourceId: Long, targetId: Long): Result<Unit>
}
