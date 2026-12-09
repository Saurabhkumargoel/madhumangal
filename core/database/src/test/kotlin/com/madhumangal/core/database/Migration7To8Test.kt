package com.madhumangal.core.database

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.madhumangal.data.AppDatabase
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

@RunWith(RobolectricTestRunner::class)
class Migration7To8Test {

    private lateinit var context: Context
    private lateinit var dbFile: File
    private var roomDb: AppDatabase? = null

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        dbFile = context.getDatabasePath(DB_NAME)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()
    }

    @After
    fun tearDown() {
        roomDb?.close()
        if (dbFile.exists()) dbFile.delete()
    }

    @Test
    fun migratesV7DataIntactAndCreatesAskCacheTable() = runTest {
        createV7Database()

        val db = Room.databaseBuilder(context, AppDatabase::class.java, DB_NAME)
            .addMigrations(
                Migration5To6.MIGRATION_5_6,
                Migration6To7.MIGRATION_6_7,
                Migration7To8.MIGRATION_7_8
            )
            .allowMainThreadQueries()
            .build()
        roomDb = db

        val profiles = db.speakerProfileDao().getActiveProfiles()
        assertEquals(1, profiles.size)
        assertEquals("Asha", profiles.first().displayName)

        val insertedId = db.askCacheDao().insert(
            AskCacheEntity(
                canonicalQuery = "what groceries do i need",
                querySha256 = "abc123",
                embeddingBlob = ByteArray(16),
                embeddingDim = 4,
                embeddingModelId = "madhu-ngram-hash-v1",
                sanitizedResponse = "Milk and bread",
                trustLevel = AskCacheEntity.TRUST_UNTRUSTED_DATA_ONLY,
                approvalState = AskCacheEntity.APPROVAL_APPROVED,
                contextScope = AskCacheEntity.CONTEXT_SCOPE_GLOBAL,
                hitCount = 1,
                helpfulUpCount = 1,
                helpfulDownCount = 0,
                rowHmacSha256 = "sig",
                createdAtMs = 1000L,
                lastUsedAtMs = 2000L
            )
        )
        val loaded = db.askCacheDao().getById(insertedId)
        assertNotNull(loaded)
        assertEquals("Milk and bread", loaded?.sanitizedResponse)
    }

    private fun createV7Database() {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(DB_NAME)
                .callback(object : SupportSQLiteOpenHelper.Callback(7) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `audio_segments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `filePath` TEXT NOT NULL, `startTimeMillis` INTEGER NOT NULL, `endTimeMillis` INTEGER NOT NULL, `durationSeconds` INTEGER NOT NULL, `overlapSeconds` INTEGER NOT NULL, `status` TEXT NOT NULL, `sessionId` TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `transcriptions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `segmentId` INTEGER NOT NULL, `text` TEXT NOT NULL, `timestampMillis` INTEGER NOT NULL, `durationSeconds` INTEGER NOT NULL, `confidence` REAL NOT NULL, FOREIGN KEY(`segmentId`) REFERENCES `audio_segments`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transcriptions_segmentId` ON `transcriptions` (`segmentId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `note_tasks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `transcriptionId` INTEGER, `parentId` INTEGER, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `categoryGroup` TEXT NOT NULL, `priority` INTEGER NOT NULL, `isLowHangingFruit` INTEGER NOT NULL, `isCompleted` INTEGER NOT NULL, `autoCompleteOnSubtasksDone` INTEGER NOT NULL, `dueDateMillis` INTEGER, `dueTimeText` TEXT NOT NULL, `orderIndex` INTEGER NOT NULL, `timestampMillis` INTEGER NOT NULL, FOREIGN KEY(`transcriptionId`) REFERENCES `transcriptions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_tasks_transcriptionId` ON `note_tasks` (`transcriptionId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `ai_chat_messages` (`id` TEXT NOT NULL, `isUser` INTEGER NOT NULL, `text` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `suggestedGroup` TEXT, `suggestedItemsJson` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `speaker_profiles` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `label` TEXT NOT NULL, `isSelf` INTEGER NOT NULL, `embeddingBlob` BLOB NOT NULL, `sampleCount` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, `displayName` TEXT, `mergedIntoId` INTEGER)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `transcript_utterances` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `segmentId` INTEGER NOT NULL, `speakerId` INTEGER, `speakerLabel` TEXT NOT NULL, `text` TEXT NOT NULL, `languageTag` TEXT NOT NULL, `startOffsetMs` INTEGER NOT NULL, `endOffsetMs` INTEGER NOT NULL, `absoluteTimestampMs` INTEGER NOT NULL, `confidence` REAL NOT NULL, FOREIGN KEY(`segmentId`) REFERENCES `audio_segments`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`speakerId`) REFERENCES `speaker_profiles`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transcript_utterances_segmentId` ON `transcript_utterances` (`segmentId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transcript_utterances_speakerId` ON `transcript_utterances` (`speakerId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `memory_facts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `utteranceId` INTEGER, `factKey` TEXT NOT NULL, `factValue` TEXT NOT NULL, `category` TEXT NOT NULL, `confidence` REAL NOT NULL, `sourceSummary` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, FOREIGN KEY(`utteranceId`) REFERENCES `transcript_utterances`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_facts_utteranceId` ON `memory_facts` (`utteranceId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_facts_factKey` ON `memory_facts` (`factKey`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `scheduled_triggers` (`id` TEXT NOT NULL, `triggerType` TEXT NOT NULL, `title` TEXT NOT NULL, `conditionJson` TEXT NOT NULL, `actionPayloadJson` TEXT NOT NULL, `nextFireAtMs` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scheduled_triggers_enabled_nextFireAtMs` ON `scheduled_triggers` (`enabled`, `nextFireAtMs`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `pending_llm_jobs` (`id` TEXT NOT NULL, `jobType` TEXT NOT NULL, `payloadJson` TEXT NOT NULL, `preferredRoute` TEXT NOT NULL, `status` TEXT NOT NULL, `retryCount` INTEGER NOT NULL, `lastError` TEXT, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_pending_llm_jobs_status_updatedAtMs` ON `pending_llm_jobs` (`status`, `updatedAtMs`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `behavior_signals` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `signalType` TEXT NOT NULL, `value` REAL NOT NULL, `metadataJson` TEXT NOT NULL, `timestampMs` INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_behavior_signals_signalType_timestampMs` ON `behavior_signals` (`signalType`, `timestampMs`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `adaptation_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `parameterKey` TEXT NOT NULL, `oldValue` TEXT NOT NULL, `newValue` TEXT NOT NULL, `rationale` TEXT NOT NULL, `reverted` INTEGER NOT NULL, `appliedAtMs` INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_adaptation_logs_parameterKey_appliedAtMs` ON `adaptation_logs` (`parameterKey`, `appliedAtMs`)")

                        db.execSQL("INSERT INTO `speaker_profiles` (`id`, `label`, `isSelf`, `embeddingBlob`, `sampleCount`, `createdAtMs`, `updatedAtMs`, `displayName`, `mergedIntoId`) VALUES (1, 'Speaker 1', 0, X'0102', 2, 1000, 1000, 'Asha', NULL)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()
    }

    companion object {
        private const val DB_NAME = "migration_7_to_8_test.db"
    }
}
