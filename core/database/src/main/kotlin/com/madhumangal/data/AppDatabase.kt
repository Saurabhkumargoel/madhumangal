package com.madhumangal.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.madhumangal.core.database.AdaptationLog
import com.madhumangal.core.database.AdaptationLogDao
import com.madhumangal.core.database.AskCacheDao
import com.madhumangal.core.database.AskCacheEntity
import com.madhumangal.core.database.BehaviorSignal
import com.madhumangal.core.database.BehaviorSignalDao
import com.madhumangal.core.database.MemoryFact
import com.madhumangal.core.database.MemoryFactDao
import com.madhumangal.core.database.Migration5To6
import com.madhumangal.core.database.Migration6To7
import com.madhumangal.core.database.Migration7To8
import com.madhumangal.core.database.PendingLlmJob
import com.madhumangal.core.database.PendingLlmJobDao
import com.madhumangal.core.database.ScheduledTrigger
import com.madhumangal.core.database.ScheduledTriggerDao
import com.madhumangal.core.database.SpeakerProfile
import com.madhumangal.core.database.SpeakerProfileDao
import com.madhumangal.core.database.TranscriptUtterance
import com.madhumangal.core.database.TranscriptUtteranceDao

@Database(
    entities = [
        AudioSegment::class,
        Transcription::class,
        NoteTask::class,
        AiChatMessageEntity::class,
        SpeakerProfile::class,
        TranscriptUtterance::class,
        MemoryFact::class,
        ScheduledTrigger::class,
        PendingLlmJob::class,
        BehaviorSignal::class,
        AdaptationLog::class,
        AskCacheEntity::class
    ],
    version = 8,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun audioSegmentDao(): AudioSegmentDao
    abstract fun transcriptionDao(): TranscriptionDao
    abstract fun noteTaskDao(): NoteTaskDao
    abstract fun aiChatDao(): AiChatDao
    abstract fun speakerProfileDao(): SpeakerProfileDao
    abstract fun transcriptUtteranceDao(): TranscriptUtteranceDao
    abstract fun memoryFactDao(): MemoryFactDao
    abstract fun scheduledTriggerDao(): ScheduledTriggerDao
    abstract fun pendingLlmJobDao(): PendingLlmJobDao
    abstract fun behaviorSignalDao(): BehaviorSignalDao
    abstract fun adaptationLogDao(): AdaptationLogDao
    abstract fun askCacheDao(): AskCacheDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "madhumangal_database"
                )
                    .addMigrations(
                        Migration5To6.MIGRATION_5_6,
                        Migration6To7.MIGRATION_6_7,
                        Migration7To8.MIGRATION_7_8
                    )
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
