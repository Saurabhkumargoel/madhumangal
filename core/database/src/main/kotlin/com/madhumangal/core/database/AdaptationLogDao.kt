package com.madhumangal.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AdaptationLogDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: AdaptationLog): Long

    @Query("SELECT * FROM adaptation_logs ORDER BY appliedAtMs DESC")
    fun getAllFlow(): Flow<List<AdaptationLog>>

    @Query("SELECT * FROM adaptation_logs WHERE parameterKey = :parameterKey AND reverted = 0 ORDER BY appliedAtMs DESC")
    suspend fun getActiveByParameter(parameterKey: String): List<AdaptationLog>

    @Query("SELECT * FROM adaptation_logs WHERE reverted = 0 ORDER BY appliedAtMs DESC")
    suspend fun getActiveLogs(): List<AdaptationLog>

    @Query("UPDATE adaptation_logs SET reverted = 1 WHERE id = :id")
    suspend fun markReverted(id: Long)

    @Query("UPDATE adaptation_logs SET reverted = 1 WHERE reverted = 0")
    suspend fun markAllReverted()
}
