package com.madhumangal.core.database.askcache

import com.madhumangal.core.database.AskCacheEntity
import com.madhumangal.core.pluginapi.security.CredentialVault
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AskCacheHmacAndScorerTest {

    private class InMemoryVault : CredentialVault {
        private val map = mutableMapOf<String, String>()
        override suspend fun putSecret(alias: String, plaintext: String): Result<Unit> {
            map[alias] = plaintext
            return Result.success(Unit)
        }
        override suspend fun getSecret(alias: String): Result<String?> = Result.success(map[alias])
        override suspend fun deleteSecret(alias: String): Result<Unit> {
            map.remove(alias)
            return Result.success(Unit)
        }
        override suspend fun hasSecret(alias: String): Boolean = map.containsKey(alias)
    }

    @Test
    fun hmacDetectsTamperedResponseOrTrustLevel() = runTest {
        val signer = AskCacheHmacSigner(InMemoryVault())
        val vec = AskEmbeddingScorer.embedCanonicalQuery("buy milk today")
        val unsigned = AskCacheEntity(
            canonicalQuery = "buy milk today",
            querySha256 = AskCacheSanitizer.querySha256("buy milk today"),
            embeddingBlob = AskEmbeddingScorer.encodeFloat32(vec),
            embeddingDim = AskEmbeddingScorer.EMBEDDING_DIM,
            embeddingModelId = AskEmbeddingScorer.MODEL_ID,
            sanitizedResponse = "You need milk.",
            trustLevel = AskCacheEntity.TRUST_UNTRUSTED_DATA_ONLY,
            approvalState = AskCacheEntity.APPROVAL_APPROVED,
            contextScope = AskCacheEntity.CONTEXT_SCOPE_GLOBAL,
            createdAtMs = 100L,
            lastUsedAtMs = 100L
        )
        val signed = unsigned.copy(rowHmacSha256 = signer.signEntity(unsigned))
        assertTrue(signer.verifyEntity(signed))

        assertFalse(signer.verifyEntity(signed.copy(sanitizedResponse = "Hacked response")))
        assertFalse(signer.verifyEntity(signed.copy(trustLevel = "PRIVILEGED")))
        assertFalse(signer.verifyEntity(signed.copy(rowHmacSha256 = "0000")))
    }

    @Test
    fun scorerEnforcesModelAndDimensionGuardsAndRanksSimilarQueriesHigher() {
        val q1 = AskEmbeddingScorer.embedCanonicalQuery("what groceries do i need to buy")
        val q2 = AskEmbeddingScorer.embedCanonicalQuery("what groceries should i buy")
        val q3 = AskEmbeddingScorer.embedCanonicalQuery("schedule dentist appointment friday")

        val simClose = AskEmbeddingScorer.cosineSimilarity(q1, q2)
        val simFar = AskEmbeddingScorer.cosineSimilarity(q1, q3)
        assertNotNull(simClose)
        assertNotNull(simFar)
        assertTrue(simClose!! > simFar!!)

        assertNull(AskEmbeddingScorer.cosineSimilarity(q1, q2, modelA = "m1", modelB = "m2"))
        assertNull(AskEmbeddingScorer.cosineSimilarity(q1, FloatArray(16)))
        assertNull(AskEmbeddingScorer.decodeFloat32(ByteArray(12), expectedDim = 128))

        val roundTrip = AskEmbeddingScorer.decodeFloat32(AskEmbeddingScorer.encodeFloat32(q1), AskEmbeddingScorer.EMBEDDING_DIM)
        assertNotNull(roundTrip)
        assertEquals(1.0f, AskEmbeddingScorer.cosineSimilarity(q1, roundTrip!!)!!, 1e-4f)
    }
}
