package com.madhumangal.plugins.diarization.sherpa

import com.madhumangal.core.database.SpeakerProfile
import com.madhumangal.core.database.SpeakerProfileDao
import com.madhumangal.core.database.TranscriptUtteranceDao
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt

/** Result of clustering an embedding against persisted [SpeakerProfile] centroids. */
data class SpeakerClusterMatch(
    val speakerId: Long,
    val speakerLabel: String,
    val similarity: Float,
    val isNewSpeaker: Boolean
)

/**
 * Pure-Kotlin cosine-similarity clustering engine over L2-normalized float32 embeddings.
 * Reuses matching speaker centroids when cosine similarity >= [DEFAULT_SIMILARITY_THRESHOLD]
 * using running-mean centroid updates, or auto-mints sequential `SPEAKER_001`..`SPEAKER_NNN` IDs.
 */
@Singleton
class SpeakerEmbeddingClusteringEngine @Inject constructor(
    private val speakerProfileDao: SpeakerProfileDao,
    private val transcriptUtteranceDao: TranscriptUtteranceDao
) {
    private val clusterMutex = Mutex()
    private var clock: () -> Long = { System.currentTimeMillis() }

    internal constructor(
        speakerProfileDao: SpeakerProfileDao,
        transcriptUtteranceDao: TranscriptUtteranceDao,
        clock: () -> Long
    ) : this(speakerProfileDao, transcriptUtteranceDao) {
        this.clock = clock
    }

    suspend fun assignOrCreateSpeaker(
        embedding: FloatArray,
        threshold: Float = DEFAULT_SIMILARITY_THRESHOLD,
        nowMs: Long = clock()
    ): SpeakerClusterMatch {
        val normalized = normalizeL2(embedding)
        require(normalized.isNotEmpty() && l2Norm(normalized) > NORM_EPSILON) {
            "Speaker embedding must be non-empty with non-zero norm"
        }

        return clusterMutex.withLock {
            val activeProfiles = speakerProfileDao.getActiveProfiles()
            val bestMatch = findBestMatchingProfile(normalized, activeProfiles)

            if (bestMatch != null && bestMatch.second >= threshold) {
                val matched = bestMatch.first
                val existingCentroid = decodeEmbedding(matched.embeddingBlob)
                val nextCount = matched.sampleCount.coerceAtLeast(1) + 1
                val updatedCentroid = if (existingCentroid != null && existingCentroid.size == normalized.size) {
                    runningMeanCentroid(
                        existing = existingCentroid,
                        existingCount = matched.sampleCount.coerceAtLeast(1),
                        addition = normalized
                    )
                } else {
                    normalized
                }
                speakerProfileDao.update(
                    matched.copy(
                        embeddingBlob = encodeEmbedding(updatedCentroid),
                        sampleCount = nextCount,
                        updatedAtMs = nowMs
                    )
                )
                SpeakerClusterMatch(
                    speakerId = matched.id,
                    speakerLabel = effectiveLabelOf(matched),
                    similarity = bestMatch.second,
                    isNewSpeaker = false
                )
            } else {
                val allProfiles = speakerProfileDao.getAllList()
                val mintedLabel = mintNextSpeakerLabel(allProfiles)
                val insertedId = speakerProfileDao.insert(
                    SpeakerProfile(
                        label = mintedLabel,
                        displayName = null,
                        isSelf = false,
                        mergedIntoId = null,
                        embeddingBlob = encodeEmbedding(normalized),
                        sampleCount = 1,
                        createdAtMs = nowMs,
                        updatedAtMs = nowMs
                    )
                )
                SpeakerClusterMatch(
                    speakerId = insertedId,
                    speakerLabel = mintedLabel,
                    similarity = 1.0f,
                    isNewSpeaker = true
                )
            }
        }
    }

    suspend fun matchEmbedding(
        embedding: FloatArray,
        threshold: Float = DEFAULT_SIMILARITY_THRESHOLD
    ): String? {
        val normalized = normalizeL2(embedding)
        if (normalized.isEmpty() || l2Norm(normalized) <= NORM_EPSILON) return null

        return clusterMutex.withLock {
            val activeProfiles = speakerProfileDao.getActiveProfiles()
            val best = findBestMatchingProfile(normalized, activeProfiles) ?: return@withLock null
            if (best.second >= threshold) effectiveLabelOf(best.first) else null
        }
    }

    suspend fun attachSpeakerToUtterance(
        utteranceId: Long,
        speakerId: Long,
        speakerLabel: String
    ) {
        transcriptUtteranceDao.updateSpeaker(
            utteranceId = utteranceId,
            speakerId = speakerId,
            speakerLabel = speakerLabel
        )
    }

    private fun findBestMatchingProfile(
        normalizedInput: FloatArray,
        profiles: List<SpeakerProfile>
    ): Pair<SpeakerProfile, Float>? {
        var bestProfile: SpeakerProfile? = null
        var bestSimilarity = -1f
        for (profile in profiles) {
            if (profile.mergedIntoId != null) continue
            val centroid = decodeEmbedding(profile.embeddingBlob) ?: continue
            if (centroid.size != normalizedInput.size) continue
            val sim = cosineSimilarity(normalizedInput, centroid)
            if (sim > bestSimilarity) {
                bestSimilarity = sim
                bestProfile = profile
            }
        }
        return bestProfile?.let { it to bestSimilarity }
    }

    companion object {
        const val DEFAULT_SIMILARITY_THRESHOLD = 0.72f
        private const val NORM_EPSILON = 1e-6f
        private val SPEAKER_NUMBER_REGEX = Regex("^SPEAKER_(\\d+)$", RegexOption.IGNORE_CASE)

        fun effectiveLabelOf(profile: SpeakerProfile): String =
            profile.displayName?.trim()?.takeIf { it.isNotEmpty() } ?: profile.label

        fun l2Norm(vector: FloatArray): Float {
            if (vector.isEmpty()) return 0f
            var sumSq = 0.0
            for (v in vector) {
                sumSq += v.toDouble() * v.toDouble()
            }
            return sqrt(sumSq).toFloat()
        }

        fun normalizeL2(vector: FloatArray): FloatArray {
            if (vector.isEmpty()) return FloatArray(0)
            val norm = l2Norm(vector)
            if (norm <= NORM_EPSILON) return FloatArray(vector.size)
            return FloatArray(vector.size) { idx -> vector[idx] / norm }
        }

        fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
            if (a.isEmpty() || a.size != b.size) return 0f
            var dot = 0.0
            var normA = 0.0
            var normB = 0.0
            for (i in a.indices) {
                val va = a[i].toDouble()
                val vb = b[i].toDouble()
                dot += va * vb
                normA += va * va
                normB += vb * vb
            }
            val denom = sqrt(normA) * sqrt(normB)
            if (denom <= NORM_EPSILON) return 0f
            return (dot / denom).toFloat().coerceIn(-1f, 1f)
        }

        fun runningMeanCentroid(
            existing: FloatArray,
            existingCount: Int,
            addition: FloatArray
        ): FloatArray {
            if (existing.size != addition.size || existing.isEmpty()) {
                return normalizeL2(addition)
            }
            val safeCount = existingCount.coerceAtLeast(1).toFloat()
            val denom = safeCount + 1f
            val updated = FloatArray(existing.size) { idx ->
                (existing[idx] * safeCount + addition[idx]) / denom
            }
            return normalizeL2(updated)
        }

        fun weightedCentroidMerge(
            targetCentroid: FloatArray?,
            targetCount: Int,
            sourceCentroid: FloatArray?,
            sourceCount: Int
        ): FloatArray? {
            if (targetCentroid == null && sourceCentroid == null) return null
            if (targetCentroid == null) return sourceCentroid?.let(::normalizeL2)
            if (sourceCentroid == null || sourceCentroid.size != targetCentroid.size) {
                return normalizeL2(targetCentroid)
            }
            val wTarget = targetCount.coerceAtLeast(1).toFloat()
            val wSource = sourceCount.coerceAtLeast(1).toFloat()
            val total = wTarget + wSource
            val combined = FloatArray(targetCentroid.size) { idx ->
                (targetCentroid[idx] * wTarget + sourceCentroid[idx] * wSource) / total
            }
            return normalizeL2(combined)
        }

        fun encodeEmbedding(vector: FloatArray): ByteArray {
            val buffer = ByteBuffer.allocate(vector.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            for (v in vector) buffer.putFloat(v)
            return buffer.array()
        }

        fun decodeEmbedding(blob: ByteArray?): FloatArray? {
            if (blob == null || blob.isEmpty() || blob.size % 4 != 0) return null
            val buffer = ByteBuffer.wrap(blob).order(ByteOrder.LITTLE_ENDIAN)
            return FloatArray(blob.size / 4) { buffer.float }
        }

        fun mintNextSpeakerLabel(existingProfiles: List<SpeakerProfile>): String {
            val maxExistingIndex = existingProfiles.mapNotNull { profile ->
                SPEAKER_NUMBER_REGEX.matchEntire(profile.label.trim())
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.toIntOrNull()
            }.maxOrNull() ?: 0
            val nextNumber = maxOf(maxExistingIndex, existingProfiles.size) + 1
            return String.format(Locale.US, "SPEAKER_%03d", nextNumber)
        }
    }
}
