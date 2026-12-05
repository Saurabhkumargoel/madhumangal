package com.madhumangal.stt

import android.content.Context
import androidx.room.Room
import com.madhumangal.core.database.Migration5To6
import com.madhumangal.core.database.Migration6To7
import com.madhumangal.core.database.SpeakerProfile
import com.madhumangal.core.kernel.PluginRegistry
import com.madhumangal.core.pluginapi.PluginCategory
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.stt.DiarizationPlugin
import com.madhumangal.core.pluginapi.stt.SpeakerSegment
import com.madhumangal.data.AppDatabase
import com.madhumangal.data.AudioSegment
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TranscriptionDiarizationWiringTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .addMigrations(Migration5To6.MIGRATION_5_6, Migration6To7.MIGRATION_6_7)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test(timeout = 15_000)
    fun `TranscriptionManager invokes healthy DiarizationPlugin and attaches speakerId to TranscriptUtterance`() = runTest {
        val wavFile = File(tempFolder.root, "chunk_1.wav").apply {
            writeBytes(ByteArray(128) { 2 })
        }
        val speakerId = db.speakerProfileDao().insert(
            SpeakerProfile(
                label = "SPEAKER_001",
                displayName = "Rahul",
                createdAtMs = 1000L,
                updatedAtMs = 1000L
            )
        )
        val segmentId = db.audioSegmentDao().insertSegment(
            AudioSegment(
                filePath = wavFile.absolutePath,
                startTimeMillis = 10_000L,
                endTimeMillis = 14_000L,
                durationSeconds = 4,
                status = AudioSegment.STATUS_PENDING
            )
        )

        val healthyDiarizer = object : DiarizationPlugin {
            override val pluginId: String = "test_diarizer"
            override val displayName: String = "Test Diarizer"
            override val category: PluginCategory = PluginCategory.DIARIZATION
            override suspend fun healthCheck(): PluginHealth = PluginHealth.Healthy
            override suspend fun diarize(audioFilePath: String, sampleRateHz: Int): Result<List<SpeakerSegment>> {
                return Result.success(
                    listOf(SpeakerSegment(speakerLabel = "SPEAKER_001", startMs = 100L, endMs = 3500L, confidence = 0.92f))
                )
            }
            override suspend fun matchSpeaker(embedding: FloatArray): String? = "Rahul"
        }

        val manager = TranscriptionManager(
            context = context,
            audioSegmentDao = db.audioSegmentDao(),
            transcriptionDao = db.transcriptionDao(),
            noteTaskDao = db.noteTaskDao(),
            pluginRegistryProvider = { PluginRegistry(setOf(healthyDiarizer)) },
            transcriptUtteranceDao = db.transcriptUtteranceDao(),
            speakerProfileDao = db.speakerProfileDao()
        )

        manager.processSegmentForTest(segmentId, liveTranscript = "Hello team, deploy at 5 PM")

        val utterances = db.transcriptUtteranceDao().getBySegmentId(segmentId)
        assertEquals(1, utterances.size)
        assertEquals(speakerId, utterances.first().speakerId)
        assertEquals("Rahul", utterances.first().speakerLabel)
        assertEquals("Hello team, deploy at 5 PM", utterances.first().text)
    }
}
