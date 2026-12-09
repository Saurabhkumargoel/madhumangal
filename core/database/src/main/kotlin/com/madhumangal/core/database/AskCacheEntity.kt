package com.madhumangal.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "ask_cache",
    indices = [
        Index(value = ["querySha256"]),
        Index(value = ["approvalState", "lastUsedAtMs"])
    ]
)
data class AskCacheEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val canonicalQuery: String,
    val querySha256: String,
    val embeddingBlob: ByteArray,
    val embeddingDim: Int,
    val embeddingModelId: String,
    val sanitizedResponse: String,
    val trustLevel: String = TRUST_UNTRUSTED_DATA_ONLY,
    val approvalState: String = APPROVAL_PENDING_CONFIRMATION,
    val contextScope: String = CONTEXT_SCOPE_GLOBAL,
    val hitCount: Int = 0,
    val helpfulUpCount: Int = 0,
    val helpfulDownCount: Int = 0,
    val rowHmacSha256: String = "",
    val createdAtMs: Long,
    val lastUsedAtMs: Long,
    val ttlExpiresAtMs: Long? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AskCacheEntity) return false
        return id == other.id &&
            canonicalQuery == other.canonicalQuery &&
            querySha256 == other.querySha256 &&
            embeddingBlob.contentEquals(other.embeddingBlob) &&
            embeddingDim == other.embeddingDim &&
            embeddingModelId == other.embeddingModelId &&
            sanitizedResponse == other.sanitizedResponse &&
            trustLevel == other.trustLevel &&
            approvalState == other.approvalState &&
            contextScope == other.contextScope &&
            hitCount == other.hitCount &&
            helpfulUpCount == other.helpfulUpCount &&
            helpfulDownCount == other.helpfulDownCount &&
            rowHmacSha256 == other.rowHmacSha256 &&
            createdAtMs == other.createdAtMs &&
            lastUsedAtMs == other.lastUsedAtMs &&
            ttlExpiresAtMs == other.ttlExpiresAtMs
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + canonicalQuery.hashCode()
        result = 31 * result + querySha256.hashCode()
        result = 31 * result + embeddingBlob.contentHashCode()
        result = 31 * result + embeddingDim
        result = 31 * result + embeddingModelId.hashCode()
        result = 31 * result + sanitizedResponse.hashCode()
        result = 31 * result + trustLevel.hashCode()
        result = 31 * result + approvalState.hashCode()
        result = 31 * result + contextScope.hashCode()
        result = 31 * result + hitCount
        result = 31 * result + helpfulUpCount
        result = 31 * result + helpfulDownCount
        result = 31 * result + rowHmacSha256.hashCode()
        result = 31 * result + createdAtMs.hashCode()
        result = 31 * result + lastUsedAtMs.hashCode()
        result = 31 * result + (ttlExpiresAtMs?.hashCode() ?: 0)
        return result
    }

    companion object {
        const val TRUST_UNTRUSTED_DATA_ONLY = "UNTRUSTED_DATA_ONLY"
        const val APPROVAL_APPROVED = "APPROVED"
        const val APPROVAL_PENDING_CONFIRMATION = "PENDING_CONFIRMATION"
        const val APPROVAL_REJECTED = "REJECTED"
        const val CONTEXT_SCOPE_GLOBAL = "global"
    }
}
