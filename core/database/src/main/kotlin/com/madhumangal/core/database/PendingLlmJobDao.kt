package com.madhumangal.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PendingLlmJobDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(job: PendingLlmJob)

    @Query("SELECT * FROM pending_llm_jobs WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PendingLlmJob?

    @Query("SELECT * FROM pending_llm_jobs WHERE status = :status ORDER BY createdAtMs ASC")
    suspend fun getByStatus(status: String = PendingLlmJob.STATUS_PENDING): List<PendingLlmJob>

    @Query("SELECT COUNT(*) FROM pending_llm_jobs WHERE status IN ('PENDING', 'IN_PROGRESS')")
    fun getPendingCountFlow(): Flow<Int>

    @Query("UPDATE pending_llm_jobs SET status = :status, lastError = :lastError, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, lastError: String?, updatedAtMs: Long)

    @Query("UPDATE pending_llm_jobs SET retryCount = retryCount + 1, status = :status, lastError = :lastError, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun incrementRetry(id: String, status: String, lastError: String?, updatedAtMs: Long)

    @Query("DELETE FROM pending_llm_jobs WHERE status = 'COMPLETED' AND updatedAtMs < :beforeMs")
    suspend fun deleteCompletedBefore(beforeMs: Long)

    @Query("DELETE FROM pending_llm_jobs WHERE id = :id")
    suspend fun deleteById(id: String)
}
