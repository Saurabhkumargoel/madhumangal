package com.madhumangal.core.database.di

import android.content.Context
import com.madhumangal.core.database.AdaptationLogDao
import com.madhumangal.core.database.AskCacheDao
import com.madhumangal.core.database.BehaviorSignalDao
import com.madhumangal.core.database.MemoryFactDao
import com.madhumangal.core.database.PendingLlmJobDao
import com.madhumangal.core.database.ScheduledTriggerDao
import com.madhumangal.core.database.SpeakerProfileDao
import com.madhumangal.core.database.TranscriptUtteranceDao
import com.madhumangal.data.AiChatDao
import com.madhumangal.data.AppDatabase
import com.madhumangal.data.AudioSegmentDao
import com.madhumangal.data.NoteTaskDao
import com.madhumangal.data.TranscriptionDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return AppDatabase.getDatabase(context)
    }

    @Provides
    fun provideAudioSegmentDao(db: AppDatabase): AudioSegmentDao = db.audioSegmentDao()

    @Provides
    fun provideTranscriptionDao(db: AppDatabase): TranscriptionDao = db.transcriptionDao()

    @Provides
    fun provideNoteTaskDao(db: AppDatabase): NoteTaskDao = db.noteTaskDao()

    @Provides
    fun provideAiChatDao(db: AppDatabase): AiChatDao = db.aiChatDao()

    @Provides
    fun provideSpeakerProfileDao(db: AppDatabase): SpeakerProfileDao = db.speakerProfileDao()

    @Provides
    fun provideTranscriptUtteranceDao(db: AppDatabase): TranscriptUtteranceDao = db.transcriptUtteranceDao()

    @Provides
    fun provideMemoryFactDao(db: AppDatabase): MemoryFactDao = db.memoryFactDao()

    @Provides
    fun provideScheduledTriggerDao(db: AppDatabase): ScheduledTriggerDao = db.scheduledTriggerDao()

    @Provides
    fun providePendingLlmJobDao(db: AppDatabase): PendingLlmJobDao = db.pendingLlmJobDao()

    @Provides
    fun provideBehaviorSignalDao(db: AppDatabase): BehaviorSignalDao = db.behaviorSignalDao()

    @Provides
    fun provideAdaptationLogDao(db: AppDatabase): AdaptationLogDao = db.adaptationLogDao()

    @Provides
    fun provideAskCacheDao(db: AppDatabase): AskCacheDao = db.askCacheDao()
}
