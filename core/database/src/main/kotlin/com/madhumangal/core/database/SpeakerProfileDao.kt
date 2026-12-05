package com.madhumangal.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SpeakerProfileDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(profile: SpeakerProfile): Long

    @Update
    suspend fun update(profile: SpeakerProfile)

    @Query("SELECT * FROM speaker_profiles WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SpeakerProfile?

    @Query("SELECT * FROM speaker_profiles WHERE label = :label LIMIT 1")
    suspend fun getByLabel(label: String): SpeakerProfile?

    @Query("SELECT * FROM speaker_profiles WHERE displayName = :displayName AND mergedIntoId IS NULL LIMIT 1")
    suspend fun getByDisplayName(displayName: String): SpeakerProfile?

    @Query("SELECT * FROM speaker_profiles WHERE mergedIntoId IS NULL ORDER BY isSelf DESC, label ASC")
    suspend fun getActiveProfiles(): List<SpeakerProfile>

    @Query("SELECT * FROM speaker_profiles WHERE mergedIntoId IS NULL ORDER BY isSelf DESC, label ASC")
    fun getActiveProfilesFlow(): Flow<List<SpeakerProfile>>

    @Query("SELECT * FROM speaker_profiles WHERE mergedIntoId = :targetId")
    suspend fun getMergedChildren(targetId: Long): List<SpeakerProfile>

    @Query("SELECT * FROM speaker_profiles WHERE isSelf = 1 LIMIT 1")
    suspend fun getSelfProfile(): SpeakerProfile?

    @Query("SELECT * FROM speaker_profiles ORDER BY isSelf DESC, label ASC")
    fun getAllFlow(): Flow<List<SpeakerProfile>>

    @Query("SELECT * FROM speaker_profiles ORDER BY isSelf DESC, label ASC")
    suspend fun getAllList(): List<SpeakerProfile>

    @Query("DELETE FROM speaker_profiles WHERE id = :id")
    suspend fun deleteById(id: Long)
}
