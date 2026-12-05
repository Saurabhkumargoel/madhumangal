package com.madhumangal.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TranscriptUtteranceDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(utterance: TranscriptUtterance): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(utterances: List<TranscriptUtterance>): List<Long>

    @Query("SELECT * FROM transcript_utterances WHERE segmentId = :segmentId ORDER BY startOffsetMs ASC")
    suspend fun getBySegmentId(segmentId: Long): List<TranscriptUtterance>

    @Query("SELECT * FROM transcript_utterances ORDER BY absoluteTimestampMs DESC LIMIT :limit")
    fun getRecentFlow(limit: Int = 200): Flow<List<TranscriptUtterance>>

    @Query("SELECT * FROM transcript_utterances WHERE text LIKE '%' || :query || '%' ORDER BY absoluteTimestampMs DESC")
    fun searchByText(query: String): Flow<List<TranscriptUtterance>>

    @Query("SELECT * FROM transcript_utterances WHERE absoluteTimestampMs >= :sinceMs ORDER BY absoluteTimestampMs ASC")
    suspend fun getSince(sinceMs: Long): List<TranscriptUtterance>

    @Query("UPDATE transcript_utterances SET speakerId = :speakerId, speakerLabel = :speakerLabel WHERE id = :utteranceId")
    suspend fun updateSpeaker(utteranceId: Long, speakerId: Long?, speakerLabel: String)

    @Query("UPDATE transcript_utterances SET speakerLabel = :speakerLabel WHERE speakerId = :speakerId")
    suspend fun updateLabelForSpeaker(speakerId: Long, speakerLabel: String)

    @Query("UPDATE transcript_utterances SET speakerId = :targetSpeakerId, speakerLabel = :targetSpeakerLabel WHERE speakerId = :sourceSpeakerId")
    suspend fun reassignSpeaker(sourceSpeakerId: Long, targetSpeakerId: Long, targetSpeakerLabel: String)

    @Query("SELECT * FROM transcript_utterances WHERE speakerId = :speakerId ORDER BY absoluteTimestampMs ASC")
    suspend fun getBySpeakerId(speakerId: Long): List<TranscriptUtterance>

    @Query("SELECT * FROM transcript_utterances WHERE speakerId IS NOT NULL AND speakerLabel LIKE 'SPEAKER_%' ORDER BY absoluteTimestampMs DESC, id DESC LIMIT 1")
    suspend fun getLatestUnknownSpeakerUtterance(): TranscriptUtterance?

    @Query("DELETE FROM transcript_utterances WHERE segmentId = :segmentId")
    suspend fun deleteBySegmentId(segmentId: Long)
}
