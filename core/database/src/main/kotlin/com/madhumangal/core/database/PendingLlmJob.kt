package com.madhumangal.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "pending_llm_jobs",
    indices = [
        Index(value = ["status"]),
        Index(value = ["createdAtMs"])
    ]
)
data class PendingLlmJob(
    @PrimaryKey
    val id: String,
    val jobType: String,
    val payloadJson: String,
    val preferredRoute: String = "LAN_PC",
    val status: String = STATUS_PENDING,
    val retryCount: Int = 0,
    val lastError: String? = null,
    val createdAtMs: Long,
    val updatedAtMs: Long
) {
    companion object {
        const val STATUS_PENDING = "PENDING"
        const val STATUS_IN_PROGRESS = "IN_PROGRESS"
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_FAILED = "FAILED"
    }
}
