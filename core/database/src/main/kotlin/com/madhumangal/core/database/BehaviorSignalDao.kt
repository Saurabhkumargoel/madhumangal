package com.madhumangal.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BehaviorSignalDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(signal: BehaviorSignal): Long

    @Query("SELECT * FROM behavior_signals WHERE signalType = :signalType AND timestampMs >= :sinceMs ORDER BY timestampMs ASC")
    suspend fun getByTypeSince(signalType: String, sinceMs: Long): List<BehaviorSignal>

    @Query("SELECT * FROM behavior_signals WHERE timestampMs >= :sinceMs ORDER BY timestampMs ASC")
    suspend fun getAllSince(sinceMs: Long): List<BehaviorSignal>

    @Query("SELECT * FROM behavior_signals ORDER BY timestampMs DESC LIMIT :limit")
    fun getRecentFlow(limit: Int = 200): Flow<List<BehaviorSignal>>

    @Query("DELETE FROM behavior_signals WHERE timestampMs < :beforeMs")
    suspend fun deleteOlderThan(beforeMs: Long)
}
