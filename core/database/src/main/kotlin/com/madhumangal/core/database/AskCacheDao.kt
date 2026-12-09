package com.madhumangal.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AskCacheDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: AskCacheEntity): Long

    @Update
    suspend fun update(entry: AskCacheEntity)

    @Query("SELECT * FROM ask_cache WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AskCacheEntity?

    @Query("SELECT * FROM ask_cache WHERE querySha256 = :sha256 ORDER BY lastUsedAtMs DESC")
    suspend fun getBySha256(sha256: String): List<AskCacheEntity>

    @Query("SELECT * FROM ask_cache WHERE approvalState = :approvalState AND embeddingModelId = :modelId AND embeddingDim = :dim ORDER BY lastUsedAtMs DESC")
    suspend fun getCandidatesForModel(
        approvalState: String,
        modelId: String,
        dim: Int
    ): List<AskCacheEntity>

    @Query("SELECT * FROM ask_cache ORDER BY lastUsedAtMs DESC")
    fun observeAll(): Flow<List<AskCacheEntity>>

    @Query("SELECT * FROM ask_cache ORDER BY lastUsedAtMs DESC")
    suspend fun getAll(): List<AskCacheEntity>

    @Query(
        """
        SELECT * FROM ask_cache
        WHERE (:approvalState IS NULL OR approvalState = :approvalState)
          AND (:escapedQuery = '' OR canonicalQuery LIKE '%' || :escapedQuery || '%' ESCAPE '\' OR sanitizedResponse LIKE '%' || :escapedQuery || '%' ESCAPE '\')
        ORDER BY lastUsedAtMs DESC
        """
    )
    suspend fun searchEntries(escapedQuery: String, approvalState: String?): List<AskCacheEntity>

    @Query("DELETE FROM ask_cache WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM ask_cache WHERE approvalState = :rejectedState OR helpfulDownCount > helpfulUpCount")
    suspend fun purgeUnhelpful(rejectedState: String = AskCacheEntity.APPROVAL_REJECTED): Int

    @Query("DELETE FROM ask_cache")
    suspend fun purgeAll(): Int
}
