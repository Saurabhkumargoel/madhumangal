package com.madhumangal.plugins.diarization.sherpa

import com.madhumangal.core.database.SpeakerProfile
import com.madhumangal.core.database.SpeakerProfileDao
import com.madhumangal.core.database.TranscriptUtteranceDao
import com.madhumangal.core.pluginapi.stt.SpeakerIdentityOperations
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages speaker naming and cluster merging with retroactive updates to historical
 * [com.madhumangal.core.database.TranscriptUtterance] rows.
 */
@Singleton
class SpeakerIdentityManager @Inject constructor(
    private val speakerProfileDao: SpeakerProfileDao,
    private val transcriptUtteranceDao: TranscriptUtteranceDao
) : SpeakerIdentityOperations {

    private val identityMutex = Mutex()
    private var clock: () -> Long = { System.currentTimeMillis() }

    internal constructor(
        speakerProfileDao: SpeakerProfileDao,
        transcriptUtteranceDao: TranscriptUtteranceDao,
        clock: () -> Long
    ) : this(speakerProfileDao, transcriptUtteranceDao) {
        this.clock = clock
    }

    override suspend fun renameSpeaker(speakerId: Long, displayName: String): Result<Unit> {
        val cleanName = displayName.trim()
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("Speaker display name must not be blank"))
        }

        return identityMutex.withLock {
            val initial = speakerProfileDao.getById(speakerId)
                ?: return@withLock Result.failure(NoSuchElementException("SpeakerProfile $speakerId not found"))
            val canonical = resolveCanonicalProfile(initial)
            val nowMs = clock()

            speakerProfileDao.update(
                canonical.copy(
                    label = cleanName,
                    displayName = cleanName,
                    updatedAtMs = nowMs
                )
            )
            transcriptUtteranceDao.updateLabelForSpeaker(
                speakerId = canonical.id,
                speakerLabel = cleanName
            )
            Result.success(Unit)
        }
    }

    override suspend fun mergeSpeakers(sourceId: Long, targetId: Long): Result<Unit> {
        if (sourceId == targetId) {
            return Result.failure(IllegalArgumentException("Cannot merge a speaker profile into itself"))
        }

        return identityMutex.withLock {
            val source = speakerProfileDao.getById(sourceId)
                ?: return@withLock Result.failure(NoSuchElementException("Source speaker $sourceId not found"))
            val rawTarget = speakerProfileDao.getById(targetId)
                ?: return@withLock Result.failure(NoSuchElementException("Target speaker $targetId not found"))
            val target = resolveCanonicalProfile(rawTarget)
            if (source.id == target.id) {
                return@withLock Result.failure(IllegalArgumentException("Source already resolves to target speaker ${target.id}"))
            }

            val nowMs = clock()
            val mergedCentroid = SpeakerEmbeddingClusteringEngine.weightedCentroidMerge(
                targetCentroid = SpeakerEmbeddingClusteringEngine.decodeEmbedding(target.embeddingBlob),
                targetCount = target.sampleCount,
                sourceCentroid = SpeakerEmbeddingClusteringEngine.decodeEmbedding(source.embeddingBlob),
                sourceCount = source.sampleCount
            )
            val targetEffectiveName = SpeakerEmbeddingClusteringEngine.effectiveLabelOf(target)
            val updatedTarget = target.copy(
                embeddingBlob = mergedCentroid?.let(SpeakerEmbeddingClusteringEngine::encodeEmbedding),
                sampleCount = target.sampleCount + source.sampleCount,
                updatedAtMs = nowMs
            )

            speakerProfileDao.update(updatedTarget)
            speakerProfileDao.update(
                source.copy(
                    mergedIntoId = target.id,
                    updatedAtMs = nowMs
                )
            )

            val transitiveChildren = speakerProfileDao.getMergedChildren(source.id)
            for (child in transitiveChildren) {
                speakerProfileDao.update(
                    child.copy(
                        mergedIntoId = target.id,
                        updatedAtMs = nowMs
                    )
                )
            }

            transcriptUtteranceDao.reassignSpeaker(
                sourceSpeakerId = source.id,
                targetSpeakerId = target.id,
                targetSpeakerLabel = targetEffectiveName
            )
            Result.success(Unit)
        }
    }

    override suspend fun findLastUnknownSpeakerId(): Long? = identityMutex.withLock {
        val latestUnknownUtterance = transcriptUtteranceDao.getLatestUnknownSpeakerUtterance()
        if (latestUnknownUtterance?.speakerId != null) {
            val profile = speakerProfileDao.getById(latestUnknownUtterance.speakerId!!)
            if (profile != null) {
                val canonical = resolveCanonicalProfile(profile)
                if (isUnnamedCluster(canonical)) {
                    return@withLock canonical.id
                }
            }
        }

        val activeProfiles = speakerProfileDao.getActiveProfiles()
        activeProfiles
            .filter(::isUnnamedCluster)
            .maxByOrNull { it.updatedAtMs }
            ?.id
    }

    private suspend fun resolveCanonicalProfile(start: SpeakerProfile): SpeakerProfile {
        var current = start
        val visited = mutableSetOf(current.id)
        while (current.mergedIntoId != null) {
            val nextId = current.mergedIntoId ?: break
            if (!visited.add(nextId)) break
            val next = speakerProfileDao.getById(nextId) ?: break
            current = next
        }
        return current
    }

    private fun isUnnamedCluster(profile: SpeakerProfile): Boolean {
        if (profile.mergedIntoId != null) return false
        val hasDisplayName = !profile.displayName.isNullOrBlank()
        return !hasDisplayName && profile.label.startsWith(UNKNOWN_PREFIX, ignoreCase = true)
    }

    companion object {
        private const val UNKNOWN_PREFIX = "SPEAKER_"
    }
}
