package com.madhumangal.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "speaker_profiles")
data class SpeakerProfile(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val label: String,
    val isSelf: Boolean = false,
    val embeddingBlob: ByteArray? = null,
    val sampleCount: Int = 0,
    val createdAtMs: Long,
    val updatedAtMs: Long
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SpeakerProfile) return false
        return id == other.id &&
            label == other.label &&
            isSelf == other.isSelf &&
            embeddingBlob.contentEquals(other.embeddingBlob) &&
            sampleCount == other.sampleCount &&
            createdAtMs == other.createdAtMs &&
            updatedAtMs == other.updatedAtMs
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + label.hashCode()
        result = 31 * result + isSelf.hashCode()
        result = 31 * result + (embeddingBlob?.contentHashCode() ?: 0)
        result = 31 * result + sampleCount
        result = 31 * result + createdAtMs.hashCode()
        result = 31 * result + updatedAtMs.hashCode()
        return result
    }
}
