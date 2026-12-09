package com.madhumangal.core.database

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.madhumangal.data.AiChatMessageEntity
import com.madhumangal.data.AppDatabase
import com.madhumangal.data.AudioSegment
import com.madhumangal.data.NoteTask
import com.madhumangal.data.Transcription
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

@RunWith(RobolectricTestRunner::class)
class Migration5To6Test {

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
    fun migratesV5DataIntactAndValidatesAllSevenNewV6TablesWithRoom() = runTest {
        createAndPopulateV5Database()

        // Open the exact migrated v5 file via Room with Migration5To6 + Migration6To7.
        // Room validates schema alignment for every table, index, and foreign key automatically.
        val db = Room.databaseBuilder(context, AppDatabase::class.java, DB_NAME)
            .addMigrations(
                Migration5To6.MIGRATION_5_6,
                Migration6To7.MIGRATION_6_7,
                Migration7To8.MIGRATION_7_8
            )
            .allowMainThreadQueries()
            .build()
        roomDb = db

        // 1. Assert ALL v5 rows survived non-destructively
        val segments = db.audioSegmentDao().getAllSegmentsList()
        assertEquals(1, segments.size)
        assertEquals("/sdcard/audio/seg_v5.wav", segments.first().filePath)
        assertEquals(AudioSegment.STATUS_COMPLETED, segments.first().status)

        val transcription = db.transcriptionDao().getTranscriptionById(10L)
        assertNotNull(transcription)
        assertEquals("Kal subah 9 baje doctor ko call karna hai", transcription?.text)

        val tasks = db.noteTaskDao().getAllTasksList()
        assertEquals(1, tasks.size)
        assertEquals("Call doctor at 9 AM", tasks.first().title)
        assertEquals(10L, tasks.first().transcriptionId)

        val chatMessages = db.aiChatDao().getAllMessages()
        assertEquals(1, chatMessages.size)
        assertEquals("chat-v5-1", chatMessages.first().id)
        assertEquals("Reminder saved for 9 AM.", chatMessages.first().text)

        // 2. Verify all 7 new v6 tables exist and accept inserts/queries cleanly
        val speakerId = db.speakerProfileDao().insert(
            SpeakerProfile(
                label = "Self",
                isSelf = true,
                embeddingBlob = byteArrayOf(1, 2, 3, 4),
                sampleCount = 3,
                createdAtMs = 1000L,
                updatedAtMs = 2000L
            )
        )
        assertEquals("Self", db.speakerProfileDao().getSelfProfile()?.label)

        val utteranceId = db.transcriptUtteranceDao().insert(
            TranscriptUtterance(
                segmentId = segments.first().id,
                speakerId = speakerId,
                speakerLabel = "Self",
                text = "Milk and bread buy today",
                languageTag = "hi-IN",
                startOffsetMs = 0L,
                endOffsetMs = 1800L,
                absoluteTimestampMs = 5000L,
                confidence = 0.94f
            )
        )
        assertEquals(1, db.transcriptUtteranceDao().getBySegmentId(segments.first().id).size)

        db.memoryFactDao().insert(
            MemoryFact(
                utteranceId = utteranceId,
                factKey = "grocery_item",
                factValue = "Milk and bread",
                category = "shopping",
                confidence = 0.91f,
                sourceSummary = "Voice note",
                createdAtMs = 5100L,
                updatedAtMs = 5100L
            )
        )
        assertEquals("Milk and bread", db.memoryFactDao().getByKey("grocery_item").first().factValue)

        db.scheduledTriggerDao().upsert(
            ScheduledTrigger(
                id = "trig-1",
                triggerType = "SCHEDULE",
                title = "Morning briefing",
                conditionJson = "{\"hour\":9}",
                actionPayloadJson = "{\"action\":\"summary\"}",
                nextFireAtMs = 10_000L,
                enabled = true,
                createdAtMs = 6000L
            )
        )
        assertEquals(1, db.scheduledTriggerDao().getDueTriggers(12_000L).size)

        db.pendingLlmJobDao().upsert(
            PendingLlmJob(
                id = "job-1",
                jobType = "FACT_EXTRACTION",
                payloadJson = "{\"utteranceId\":$utteranceId}",
                preferredRoute = "LAN_PC",
                status = PendingLlmJob.STATUS_PENDING,
                retryCount = 0,
                createdAtMs = 7000L,
                updatedAtMs = 7000L
            )
        )
        assertEquals(1, db.pendingLlmJobDao().getByStatus(PendingLlmJob.STATUS_PENDING).size)

        db.behaviorSignalDao().insert(
            BehaviorSignal(
                signalType = "reply_accepted",
                value = 1.0,
                metadataJson = "{\"mode\":\"REPLY\"}",
                timestampMs = 8000L
            )
        )
        assertEquals(1, db.behaviorSignalDao().getAllSince(7500L).size)

        val logId = db.adaptationLogDao().insert(
            AdaptationLog(
                parameterKey = "interruption_cooldown_ms",
                oldValue = "45000",
                newValue = "60000",
                rationale = "Reduced false interruptions",
                reverted = false,
                appliedAtMs = 9000L
            )
        )
        assertTrue(logId > 0L)
        assertEquals(1, db.adaptationLogDao().getActiveLogs().size)

        // Verify v5 tables also still accept writes post-migration
        val newSegId = db.audioSegmentDao().insertSegment(
            AudioSegment(
                filePath = "/sdcard/audio/seg_v6.wav",
                startTimeMillis = 9100L,
                endTimeMillis = 9600L,
                durationSeconds = 5,
                status = AudioSegment.STATUS_PENDING
            )
        )
        assertTrue(newSegId > 1L)
        db.aiChatDao().insertMessage(
            AiChatMessageEntity(id = "chat-v6-1", isUser = true, text = "Check tasks", timestamp = 9700L)
        )
        assertEquals(2, db.aiChatDao().getAllMessages().size)
    }

    private fun createAndPopulateV5Database() {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(DB_NAME)
                .callback(object : SupportSQLiteOpenHelper.Callback(5) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `audio_segments` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `filePath` TEXT NOT NULL,
                                `startTimeMillis` INTEGER NOT NULL,
                                `endTimeMillis` INTEGER NOT NULL,
                                `durationSeconds` INTEGER NOT NULL,
                                `overlapSeconds` INTEGER NOT NULL,
                                `status` TEXT NOT NULL,
                                `sessionId` TEXT NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `transcriptions` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `segmentId` INTEGER NOT NULL,
                                `text` TEXT NOT NULL,
                                `timestampMillis` INTEGER NOT NULL,
                                `durationSeconds` INTEGER NOT NULL,
                                `confidence` REAL NOT NULL,
                                FOREIGN KEY(`segmentId`) REFERENCES `audio_segments`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transcriptions_segmentId` ON `transcriptions` (`segmentId`)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `note_tasks` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `transcriptionId` INTEGER,
                                `parentId` INTEGER,
                                `title` TEXT NOT NULL,
                                `description` TEXT NOT NULL,
                                `categoryGroup` TEXT NOT NULL,
                                `priority` INTEGER NOT NULL,
                                `isLowHangingFruit` INTEGER NOT NULL,
                                `isCompleted` INTEGER NOT NULL,
                                `autoCompleteOnSubtasksDone` INTEGER NOT NULL,
                                `dueDateMillis` INTEGER,
                                `dueTimeText` TEXT NOT NULL,
                                `orderIndex` INTEGER NOT NULL,
                                `timestampMillis` INTEGER NOT NULL,
                                FOREIGN KEY(`transcriptionId`) REFERENCES `transcriptions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_tasks_transcriptionId` ON `note_tasks` (`transcriptionId`)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `ai_chat_messages` (
                                `id` TEXT NOT NULL,
                                `isUser` INTEGER NOT NULL,
                                `text` TEXT NOT NULL,
                                `timestamp` INTEGER NOT NULL,
                                `suggestedGroup` TEXT,
                                `suggestedItemsJson` TEXT NOT NULL,
                                PRIMARY KEY(`id`)
                            )
                            """.trimIndent()
                        )

                        db.execSQL(
                            """
                            INSERT INTO `audio_segments` (`id`, `filePath`, `startTimeMillis`, `endTimeMillis`, `durationSeconds`, `overlapSeconds`, `status`, `sessionId`)
                            VALUES (1, '/sdcard/audio/seg_v5.wav', 1000, 6000, 5, 1, 'COMPLETED', 'sess-v5')
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO `transcriptions` (`id`, `segmentId`, `text`, `timestampMillis`, `durationSeconds`, `confidence`)
                            VALUES (10, 1, 'Kal subah 9 baje doctor ko call karna hai', 6000, 5, 0.95)
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO `note_tasks` (`id`, `transcriptionId`, `parentId`, `title`, `description`, `categoryGroup`, `priority`, `isLowHangingFruit`, `isCompleted`, `autoCompleteOnSubtasksDone`, `dueDateMillis`, `dueTimeText`, `orderIndex`, `timestampMillis`)
                            VALUES (20, 10, NULL, 'Call doctor at 9 AM', 'Morning checkup', 'Personal', 3, 1, 0, 1, 9000, '9:00 AM', 0, 6100)
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO `ai_chat_messages` (`id`, `isUser`, `text`, `timestamp`, `suggestedGroup`, `suggestedItemsJson`)
                            VALUES ('chat-v5-1', 0, 'Reminder saved for 9 AM.', 6200, 'Personal', '[]')
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()
    }

    companion object {
        private const val DB_NAME = "migration_5_to_6_test.db"
    }
}
