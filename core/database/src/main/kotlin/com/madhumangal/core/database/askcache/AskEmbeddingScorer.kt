package com.madhumangal.core.database.askcache

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * Deterministic, 100% FOSS offline semantic embedding generator & cosine scorer
 * with strict model-ID and dimension guards.
 */
object AskEmbeddingScorer {

    const val MODEL_ID = "madhu-ngram-hash-v1"
    const val EMBEDDING_DIM = 128
    const val DEFAULT_SIMILARITY_THRESHOLD = 0.82f

    private val WORD_SPLIT_REGEX = Regex("[\\p{Punct}\\s]+")

    fun embedCanonicalQuery(canonicalQuery: String, dim: Int = EMBEDDING_DIM): FloatArray {
        require(dim > 0) { "Embedding dimension must be positive" }
        val vec = FloatArray(dim)
        if (canonicalQuery.isBlank()) return vec

        val tokens = canonicalQuery
            .split(WORD_SPLIT_REGEX)
            .filter { it.isNotBlank() }

        for (token in tokens) {
            addSignedHashFeature(vec, "w:$token", weight = 2.0f)
            if (token.length >= 3) {
                for (i in 0..token.length - 3) {
                    addSignedHashFeature(vec, "c3:${token.substring(i, i + 3)}", weight = 1.0f)
                }
            }
            if (token.length >= 4) {
                for (i in 0..token.length - 4) {
                    addSignedHashFeature(vec, "c4:${token.substring(i, i + 4)}", weight = 0.8f)
                }
            }
        }
        for (i in 0 until tokens.size - 1) {
            addSignedHashFeature(vec, "b:${tokens[i]}_${tokens[i + 1]}", weight = 1.5f)
        }

        return l2Normalize(vec)
    }

    fun l2Normalize(vec: FloatArray): FloatArray {
        var sumSq = 0.0
        for (v in vec) {
            if (!v.isFinite()) return FloatArray(vec.size)
            sumSq += v.toDouble() * v.toDouble()
        }
        if (sumSq <= 1e-12) return FloatArray(vec.size)
        val norm = sqrt(sumSq).toFloat()
        return FloatArray(vec.size) { i -> vec[i] / norm }
    }

    fun encodeFloat32(vec: FloatArray): ByteArray {
        val buf = ByteBuffer.allocate(vec.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (v in vec) {
            buf.putFloat(if (v.isFinite()) v else 0f)
        }
        return buf.array()
    }

    fun decodeFloat32(blob: ByteArray, expectedDim: Int): FloatArray? {
        if (expectedDim <= 0 || blob.size != expectedDim * 4) return null
        val buf = ByteBuffer.wrap(blob).order(ByteOrder.LITTLE_ENDIAN)
        val out = FloatArray(expectedDim)
        for (i in 0 until expectedDim) {
            val v = buf.float
            if (!v.isFinite()) return null
            out[i] = v
        }
        return out
    }

    /**
     * Computes cosine similarity only when model IDs match, dimensions match and are non-empty,
     * and all components are finite. Returns null on any mismatch.
     */
    fun cosineSimilarity(
        a: FloatArray,
        b: FloatArray,
        modelA: String = MODEL_ID,
        modelB: String = MODEL_ID
    ): Float? {
        if (modelA != modelB) return null
        if (a.isEmpty() || a.size != b.size) return null
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            val av = a[i]
            val bv = b[i]
            if (!av.isFinite() || !bv.isFinite()) return null
            dot += av.toDouble() * bv.toDouble()
            normA += av.toDouble() * av.toDouble()
            normB += bv.toDouble() * bv.toDouble()
        }
        if (normA <= 1e-12 || normB <= 1e-12) return 0f
        return (dot / (sqrt(normA) * sqrt(normB))).toFloat().coerceIn(-1f, 1f)
    }

    fun formatVectorPreview(vec: FloatArray, limit: Int = 6): String {
        if (vec.isEmpty()) return "[]"
        val slice = vec.take(limit).joinToString(", ") { "%.3f".format(java.util.Locale.ROOT, it) }
        val suffix = if (vec.size > limit) ", ..." else ""
        return "[$slice$suffix]"
    }

    private fun addSignedHashFeature(vec: FloatArray, feature: String, weight: Float) {
        val h1 = fnv1a32(feature)
        val h2 = fnv1a32("sign:$feature")
        val idx = (h1 and 0x7FFFFFFF) % vec.size
        val sign = if ((h2 and 1) == 0) 1f else -1f
        vec[idx] += sign * weight
    }

    private fun fnv1a32(input: String): Int {
        var hash = -0x7ee3623b // 0x811c9dc5
        for (i in input.indices) {
            hash = hash xor input[i].code
            hash *= 0x01000193
        }
        return hash
    }
}
