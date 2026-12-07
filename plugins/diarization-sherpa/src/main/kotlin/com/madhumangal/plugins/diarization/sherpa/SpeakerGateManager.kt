package com.madhumangal.plugins.diarization.sherpa

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Decision produced by [SpeakerGateManager] before committing an STT utterance.
 */
data class SpeakerGateDecision(
    val allowCommit: Boolean,
    val similarity: Float,
    val reason: String
)

/**
 * Target-speaker voiceprint gating hook reusing Sherpa ERes2Net speaker embeddings
 * to filter background non-user speech before STT commit.
 */
@Singleton
class SpeakerGateManager @Inject constructor() {

    @Volatile
    private var enabled: Boolean = false

    @Volatile
    private var similarityThreshold: Float = DEFAULT_SIMILARITY_THRESHOLD

    @Volatile
    private var targetEmbedding: FloatArray? = null

    fun setEnabled(isEnabled: Boolean) {
        enabled = isEnabled
    }

    fun isEnabled(): Boolean = enabled

    fun setThreshold(threshold: Float) {
        require(threshold in 0.0f..1.0f) { "Threshold must be in [0.0, 1.0]" }
        similarityThreshold = threshold
    }

    fun getThreshold(): Float = similarityThreshold

    fun setTargetVoiceprint(embedding: FloatArray?) {
        targetEmbedding = embedding?.copyOf()
    }

    fun hasTargetVoiceprint(): Boolean = targetEmbedding != null

    /**
     * Evaluates whether a candidate utterance embedding matches the enrolled target speaker.
     * When gating is disabled or no target voiceprint is enrolled, commits are allowed.
     */
    fun evaluate(candidateEmbedding: FloatArray?): SpeakerGateDecision {
        if (!enabled) {
            return SpeakerGateDecision(
                allowCommit = true,
                similarity = 1.0f,
                reason = "speaker_gate_disabled"
            )
        }
        val enrolled = targetEmbedding
            ?: return SpeakerGateDecision(
                allowCommit = true,
                similarity = 1.0f,
                reason = "no_target_voiceprint_enrolled"
            )

        if (candidateEmbedding == null || candidateEmbedding.isEmpty() || candidateEmbedding.size != enrolled.size) {
            return SpeakerGateDecision(
                allowCommit = false,
                similarity = 0.0f,
                reason = "invalid_candidate_embedding"
            )
        }

        val similarity = SpeakerEmbeddingClusteringEngine.cosineSimilarity(enrolled, candidateEmbedding)
        val allowed = similarity >= similarityThreshold
        return SpeakerGateDecision(
            allowCommit = allowed,
            similarity = similarity,
            reason = if (allowed) "target_speaker_matched" else "background_speaker_filtered"
        )
    }

    companion object {
        const val DEFAULT_SIMILARITY_THRESHOLD = 0.62f
    }
}
