package com.madhumangal.stt

import android.content.Context
import androidx.room.Room
import com.madhumangal.core.database.Migration5To6
import com.madhumangal.core.database.Migration6To7
import com.madhumangal.core.kernel.PluginRegistry
import com.madhumangal.data.AppDatabase
import com.madhumangal.data.AudioSegment
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TranscriptionFailureHandlingTest {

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
    fun `missing offline STT and blank live transcript marks segment FAILED without fake files`() = runTest {
        val wavFile = File(tempFolder.root, "chunk_fail_test.wav")
        writeLoudSyntheticWav(wavFile)

        val segId = db.audioSegmentDao().insertSegment(
            AudioSegment(
                filePath = wavFile.absolutePath,
                startTimeMillis = 1000L,
                endTimeMillis = 5000L,
                durationSeconds = 4,
                status = AudioSegment.STATUS_PENDING,
                sessionId = "session_fail"
            )
        )

        val manager = TranscriptionManager(
            context = context,
            audioSegmentDao = db.audioSegmentDao(),
            transcriptionDao = db.transcriptionDao(),
            noteTaskDao = db.noteTaskDao(),
            pluginRegistryProvider = { PluginRegistry(emptySet()) },
            transcriptUtteranceDao = db.transcriptUtteranceDao(),
            speakerProfileDao = db.speakerProfileDao()
        )

        manager.processSegmentForTest(segId, liveTranscript = null)

        val updatedSegment = db.audioSegmentDao().getSegmentById(segId)!!
        assertEquals(AudioSegment.STATUS_FAILED, updatedSegment.status)

        val transcriptions = db.transcriptionDao().getAllTranscriptionsWithAudio().first()
        assertEquals(1, transcriptions.size)
        assertTrue(transcriptions.first().text.startsWith("[ERROR]"))
        assertEquals(AudioSegment.STATUS_FAILED, transcriptions.first().segmentStatus)
    }

    private fun writeLoudSyntheticWav(dest: File) {
        val sampleCount = 8000
        val dataBytes = sampleCount * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataBytes)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1)
            putShort(1)
            putInt(16000)
            putInt(32000)
            putShort(2)
            putShort(16)
            put("data".toByteArray())
            putInt(dataBytes)
        }.array()

        val pcm = ByteBuffer.allocate(dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until sampleCount) {
            val sample = (kotlin.math.sin(i * 0.25) * 8000.0).toInt().toShort()
            pcm.putShort(sample)
        }
        dest.writeBytes(header + pcm.array())
    }
}
