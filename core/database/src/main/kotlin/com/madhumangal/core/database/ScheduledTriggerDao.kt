package com.madhumangal.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ScheduledTriggerDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(trigger: ScheduledTrigger)

    @Query("SELECT * FROM scheduled_triggers WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ScheduledTrigger?

    @Query("SELECT * FROM scheduled_triggers WHERE enabled = 1 ORDER BY nextFireAtMs ASC")
    fun getEnabledFlow(): Flow<List<ScheduledTrigger>>

    @Query("SELECT * FROM scheduled_triggers WHERE enabled = 1 AND nextFireAtMs IS NOT NULL AND nextFireAtMs <= :nowMs ORDER BY nextFireAtMs ASC")
    suspend fun getDueTriggers(nowMs: Long): List<ScheduledTrigger>

    @Query("UPDATE scheduled_triggers SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("UPDATE scheduled_triggers SET lastFiredAtMs = :firedAtMs, nextFireAtMs = :nextFireAtMs WHERE id = :id")
    suspend fun updateLastFired(id: String, firedAtMs: Long, nextFireAtMs: Long?)

    @Query("DELETE FROM scheduled_triggers WHERE id = :id")
    suspend fun deleteById(id: String)
}
