package com.madhumangal.core.database.askcache

import com.madhumangal.core.database.AskCacheDao
import com.madhumangal.core.database.AskCacheEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

data class AskCacheHit(
    val entity: AskCacheEntity,
    val similarity: Float,
    val isExactShaMatch: Boolean
)

data class AskSimilarityCandidate(
    val entity: AskCacheEntity,
    val similarity: Float,
    val hmacValid: Boolean,
    val vectorPreview: String
)

data class AskSimilarityTestResult(
    val canonicalQuery: String,
    val querySha256: String,
    val queryVectorPreview: String,
    val candidates: List<AskSimilarityCandidate>
)

data class AskCacheStats(
    val totalCount: Int,
    val approvedCount: Int,
    val pendingCount: Int,
    val rejectedCount: Int,
    val totalHits: Int,
    val unhelpfulCount: Int
)

@Singleton
class AskCacheRepository @Inject constructor(
    private val dao: AskCacheDao,
    private val hmacSigner: AskCacheHmacSigner
) {
    fun observeAll(): Flow<List<AskCacheEntity>> = dao.observeAll()

    suspend fun getById(id: Long): AskCacheEntity? = dao.getById(id)

    suspend fun lookupBestMatch(
        rawQuery: String,
        contextScope: String = AskCacheEntity.CONTEXT_SCOPE_GLOBAL,
        threshold: Float = AskEmbeddingScorer.DEFAULT_SIMILARITY_THRESHOLD,
        nowMs: Long = System.currentTimeMillis()
    ): AskCacheHit? {
        val canonical = AskCacheSanitizer.canonicalQuery(rawQuery)
        if (canonical.isBlank()) return null

        val sha = AskCacheSanitizer.querySha256(canonical)
        val exactCandidates = dao.getBySha256(sha)
        for (candidate in exactCandidates) {
            if (isEligibleHit(candidate, contextScope, nowMs) && hmacSigner.verifyEntity(candidate)) {
                val updated = recordHitInternal(candidate, nowMs)
                return AskCacheHit(entity = updated, similarity = 1.0f, isExactShaMatch = true)
            }
        }

        val queryVec = AskEmbeddingScorer.embedCanonicalQuery(canonical)
        val approved = dao.getCandidatesForModel(
            approvalState = AskCacheEntity.APPROVAL_APPROVED,
            modelId = AskEmbeddingScorer.MODEL_ID,
            dim = AskEmbeddingScorer.EMBEDDING_DIM
        )

        var bestEntity: AskCacheEntity? = null
        var bestScore = threshold
        for (candidate in approved) {
            if (!isEligibleHit(candidate, contextScope, nowMs)) continue
            val candidateVec = AskEmbeddingScorer.decodeFloat32(candidate.embeddingBlob, candidate.embeddingDim) ?: continue
            val score = AskEmbeddingScorer.cosineSimilarity(
                a = queryVec,
                b = candidateVec,
                modelA = AskEmbeddingScorer.MODEL_ID,
                modelB = candidate.embeddingModelId
            ) ?: continue
            if (score >= bestScore && hmacSigner.verifyEntity(candidate)) {
                bestScore = score
                bestEntity = candidate
            }
        }

        val winner = bestEntity ?: return null
        val updated = recordHitInternal(winner, nowMs)
        return AskCacheHit(entity = updated, similarity = bestScore, isExactShaMatch = false)
    }

    suspend fun storeMissEntry(
        rawQuery: String,
        rawResponse: String,
        autoApprove: Boolean,
        contextScope: String = AskCacheEntity.CONTEXT_SCOPE_GLOBAL,
        ttlExpiresAtMs: Long? = null,
        nowMs: Long = System.currentTimeMillis()
    ): AskCacheEntity? {
        val canonical = AskCacheSanitizer.canonicalQuery(rawQuery)
        val sanitizedResponse = AskCacheSanitizer.sanitizeResponse(rawResponse)
        if (canonical.isBlank() || sanitizedResponse.isBlank()) return null

        val sha = AskCacheSanitizer.querySha256(canonical)
        val vec = AskEmbeddingScorer.embedCanonicalQuery(canonical)
        val blob = AskEmbeddingScorer.encodeFloat32(vec)
        val approvalState = if (autoApprove) {
            AskCacheEntity.APPROVAL_APPROVED
        } else {
            AskCacheEntity.APPROVAL_PENDING_CONFIRMATION
        }

        val unsigned = AskCacheEntity(
            canonicalQuery = canonical,
            querySha256 = sha,
            embeddingBlob = blob,
            embeddingDim = AskEmbeddingScorer.EMBEDDING_DIM,
            embeddingModelId = AskEmbeddingScorer.MODEL_ID,
            sanitizedResponse = sanitizedResponse,
            trustLevel = AskCacheEntity.TRUST_UNTRUSTED_DATA_ONLY,
            approvalState = approvalState,
            contextScope = contextScope,
            hitCount = 0,
            helpfulUpCount = 0,
            helpfulDownCount = 0,
            rowHmacSha256 = "",
            createdAtMs = nowMs,
            lastUsedAtMs = nowMs,
            ttlExpiresAtMs = ttlExpiresAtMs
        )
        val signed = unsigned.copy(rowHmacSha256 = hmacSigner.signEntity(unsigned))
        val id = dao.insert(signed)
        return signed.copy(id = id)
    }

    suspend fun voteHelpful(entryId: Long, isHelpful: Boolean, nowMs: Long = System.currentTimeMillis()): AskCacheEntity? {
        val existing = dao.getById(entryId) ?: return null
        if (!hmacSigner.verifyEntity(existing)) return null

        val nextUp = if (isHelpful) existing.helpfulUpCount + 1 else existing.helpfulUpCount
        val nextDown = if (isHelpful) existing.helpfulDownCount else existing.helpfulDownCount + 1
        val nextApproval = if (!isHelpful && nextDown > nextUp) {
            AskCacheEntity.APPROVAL_REJECTED
        } else {
            existing.approvalState
        }

        val updatedUnsigned = existing.copy(
            helpfulUpCount = nextUp,
            helpfulDownCount = nextDown,
            approvalState = nextApproval,
            lastUsedAtMs = nowMs
        )
        val signed = updatedUnsigned.copy(rowHmacSha256 = hmacSigner.signEntity(updatedUnsigned))
        dao.update(signed)
        return signed
    }

    suspend fun updateApprovalState(entryId: Long, approvalState: String): AskCacheEntity? {
        val existing = dao.getById(entryId) ?: return null
        val updatedUnsigned = existing.copy(approvalState = approvalState)
        val signed = updatedUnsigned.copy(rowHmacSha256 = hmacSigner.signEntity(updatedUnsigned))
        dao.update(signed)
        return signed
    }

    suspend fun updateSanitizedResponse(entryId: Long, newResponse: String): AskCacheEntity? {
        val existing = dao.getById(entryId) ?: return null
        val cleaned = AskCacheSanitizer.sanitizeResponse(newResponse)
        if (cleaned.isBlank()) return null
        val updatedUnsigned = existing.copy(
            sanitizedResponse = cleaned,
            trustLevel = AskCacheEntity.TRUST_UNTRUSTED_DATA_ONLY
        )
        val signed = updatedUnsigned.copy(rowHmacSha256 = hmacSigner.signEntity(updatedUnsigned))
        dao.update(signed)
        return signed
    }

    suspend fun searchEntries(rawQuery: String, approvalStateFilter: String? = null): List<AskCacheEntity> {
        val escaped = AskCacheSanitizer.escapeSqlLike(rawQuery.trim().lowercase(java.util.Locale.ROOT))
        return dao.searchEntries(escapedQuery = escaped, approvalState = approvalStateFilter)
    }

    suspend fun testLiveSimilarity(rawQuery: String, topK: Int = 5): AskSimilarityTestResult {
        val canonical = AskCacheSanitizer.canonicalQuery(rawQuery)
        val sha = AskCacheSanitizer.querySha256(canonical)
        val queryVec = AskEmbeddingScorer.embedCanonicalQuery(canonical)
        val queryPreview = AskEmbeddingScorer.formatVectorPreview(queryVec)
        if (canonical.isBlank()) {
            return AskSimilarityTestResult(canonical, sha, queryPreview, emptyList())
        }

        val all = dao.getAll()
        val scored = all.mapNotNull { entry ->
            val vec = AskEmbeddingScorer.decodeFloat32(entry.embeddingBlob, entry.embeddingDim) ?: return@mapNotNull null
            val sim = AskEmbeddingScorer.cosineSimilarity(
                a = queryVec,
                b = vec,
                modelA = AskEmbeddingScorer.MODEL_ID,
                modelB = entry.embeddingModelId
            ) ?: return@mapNotNull null
            AskSimilarityCandidate(
                entity = entry,
                similarity = sim,
                hmacValid = hmacSigner.verifyEntity(entry),
                vectorPreview = AskEmbeddingScorer.formatVectorPreview(vec)
            )
        }.sortedByDescending { it.similarity }
            .take(topK.coerceAtLeast(1))

        return AskSimilarityTestResult(canonical, sha, queryPreview, scored)
    }

    suspend fun deleteEntry(entryId: Long): Int = dao.deleteById(entryId)

    suspend fun purgeUnhelpful(): Int = dao.purgeUnhelpful()

    suspend fun purgeAll(): Int = dao.purgeAll()

    suspend fun verifyEntryHmac(entry: AskCacheEntity): Boolean = hmacSigner.verifyEntity(entry)

    private suspend fun recordHitInternal(entry: AskCacheEntity, nowMs: Long): AskCacheEntity {
        val updatedUnsigned = entry.copy(
            hitCount = entry.hitCount + 1,
            lastUsedAtMs = nowMs
        )
        val signed = updatedUnsigned.copy(rowHmacSha256 = hmacSigner.signEntity(updatedUnsigned))
        dao.update(signed)
        return signed
    }

    private fun isEligibleHit(entry: AskCacheEntity, contextScope: String, nowMs: Long): Boolean {
        if (entry.approvalState != AskCacheEntity.APPROVAL_APPROVED) return false
        if (entry.trustLevel != AskCacheEntity.TRUST_UNTRUSTED_DATA_ONLY) return false
        if (entry.contextScope != contextScope) return false
        if (entry.helpfulDownCount > entry.helpfulUpCount) return false
        val ttl = entry.ttlExpiresAtMs
        if (ttl != null && ttl <= nowMs) return false
        return true
    }

    companion object {
        fun computeStats(entries: List<AskCacheEntity>): AskCacheStats = AskCacheStats(
            totalCount = entries.size,
            approvedCount = entries.count { it.approvalState == AskCacheEntity.APPROVAL_APPROVED },
            pendingCount = entries.count { it.approvalState == AskCacheEntity.APPROVAL_PENDING_CONFIRMATION },
            rejectedCount = entries.count { it.approvalState == AskCacheEntity.APPROVAL_REJECTED },
            totalHits = entries.sumOf { it.hitCount },
            unhelpfulCount = entries.count { it.helpfulDownCount > it.helpfulUpCount }
        )
    }
}
