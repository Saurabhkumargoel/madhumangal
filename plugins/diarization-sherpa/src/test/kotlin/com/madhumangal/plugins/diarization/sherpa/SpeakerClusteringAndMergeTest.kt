package com.madhumangal.plugins.diarization.sherpa

import android.content.Context
import androidx.room.Room
import com.madhumangal.core.database.Migration5To6
import com.madhumangal.core.database.Migration6To7
import com.madhumangal.core.database.TranscriptUtterance
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.voice.VoiceRuntimeConfigProvider
import com.madhumangal.data.AppDatabase
import com.madhumangal.data.AudioSegment
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SpeakerClusteringAndMergeTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var clusteringEngine: SpeakerEmbeddingClusteringEngine
    private lateinit var identityManager: SpeakerIdentityManager

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .addMigrations(Migration5To6.MIGRATION_5_6, Migration6To7.MIGRATION_6_7)
            .allowMainThreadQueries()
            .build()
        clusteringEngine = SpeakerEmbeddingClusteringEngine(
            speakerProfileDao = db.speakerProfileDao(),
            transcriptUtteranceDao = db.transcriptUtteranceDao()
        )
        identityManager = SpeakerIdentityManager(
            speakerProfileDao = db.speakerProfileDao(),
            transcriptUtteranceDao = db.transcriptUtteranceDao()
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test(timeout = 15_000)
    fun `first embedding mints SPEAKER_001 and cosine at or above 0_72f reuses cluster with running mean`() = runTest {
        val v1 = floatArrayOf(1f, 0f, 0f, 0f)
        val first = clusteringEngine.assignOrCreateSpeaker(v1, nowMs = 1000L)
        assertTrue(first.isNewSpeaker)
        assertEquals("SPEAKER_001", first.speakerLabel)

        // cos(theta) = 0.80 / sqrt(0.80^2 + 0.60^2) = 0.80 >= 0.72
        val v2 = floatArrayOf(0.8f, 0.6f, 0f, 0f)
        val second = clusteringEngine.assignOrCreateSpeaker(v2, nowMs = 2000L)
        assertFalse(second.isNewSpeaker)
        assertEquals(first.speakerId, second.speakerId)
        assertEquals("SPEAKER_001", second.speakerLabel)
        assertTrue(second.similarity >= 0.72f)

        val stored = db.speakerProfileDao().getById(first.speakerId)
        assertNotNull(stored)
        assertEquals(2, stored?.sampleCount)
        val updatedCentroid = SpeakerEmbeddingClusteringEngine.decodeEmbedding(stored?.embeddingBlob)!!
        assertTrue(updatedCentroid[0] > 0.9f && updatedCentroid[1] > 0.2f)
    }

    @Test(timeout = 15_000)
    fun `cosine below 0_72f mints SPEAKER_002`() = runTest {
        val v1 = floatArrayOf(1f, 0f, 0f, 0f)
        val first = clusteringEngine.assignOrCreateSpeaker(v1, nowMs = 1000L)
        assertEquals("SPEAKER_001", first.speakerLabel)

        // cos(theta) = 0.50 < 0.72
        val vOther = floatArrayOf(0.5f, 0.8660254f, 0f, 0f)
        val second = clusteringEngine.assignOrCreateSpeaker(vOther, nowMs = 2000L)
        assertTrue(second.isNewSpeaker)
        assertEquals("SPEAKER_002", second.speakerLabel)
        assertEquals(2, db.speakerProfileDao().getActiveProfiles().size)
    }

    @Test(timeout = 15_000)
    fun `renameSpeaker updates displayName and retroactively updates historical utterances`() = runTest {
        val segmentId = db.audioSegmentDao().insertSegment(
            AudioSegment(
                filePath = "/tmp/seg1.wav",
                startTimeMillis = 1000L,
                endTimeMillis = 5000L,
                durationSeconds = 4,
                status = AudioSegment.STATUS_COMPLETED
            )
        )
        val cluster = clusteringEngine.assignOrCreateSpeaker(floatArrayOf(1f, 0f, 0f, 0f), nowMs = 1000L)
        db.transcriptUtteranceDao().insert(
            TranscriptUtterance(
                segmentId = segmentId,
                speakerId = cluster.speakerId,
                speakerLabel = cluster.speakerLabel,
                text = "Meeting starts at 5 PM",
                startOffsetMs = 0L,
                endOffsetMs = 1500L,
                absoluteTimestampMs = 1500L
            )
        )

        val renameRes = identityManager.renameSpeaker(cluster.speakerId, "Rahul")
        assertTrue(renameRes.isSuccess)

        val updatedProfile = db.speakerProfileDao().getById(cluster.speakerId)
        assertEquals("Rahul", updatedProfile?.displayName)
        assertEquals("Rahul", updatedProfile?.label)

        val utterances = db.transcriptUtteranceDao().getBySegmentId(segmentId)
        assertEquals(1, utterances.size)
        assertEquals(cluster.speakerId, utterances.first().speakerId)
        assertEquals("Rahul", utterances.first().speakerLabel)
    }

    @Test(timeout = 15_000)
    fun `mergeSpeakers sets mergedIntoId and retroactively reassigns historical utterances`() = runTest {
        val segId = db.audioSegmentDao().insertSegment(
            AudioSegment(
                filePath = "/tmp/seg_merge.wav",
                startTimeMillis = 1000L,
                endTimeMillis = 8000L,
                durationSeconds = 7,
                status = AudioSegment.STATUS_COMPLETED
            )
        )
        val target = clusteringEngine.assignOrCreateSpeaker(floatArrayOf(1f, 0f, 0f, 0f), nowMs = 1000L)
        identityManager.renameSpeaker(target.speakerId, "Rahul")

        val source = clusteringEngine.assignOrCreateSpeaker(floatArrayOf(0f, 1f, 0f, 0f), nowMs = 2000L)
        assertEquals("SPEAKER_002", source.speakerLabel)

        db.transcriptUtteranceDao().insert(
            TranscriptUtterance(
                segmentId = segId,
                speakerId = source.speakerId,
                speakerLabel = source.speakerLabel,
                text = "Follow-up note from second cluster",
                startOffsetMs = 1000L,
                endOffsetMs = 3000L,
                absoluteTimestampMs = 3000L
            )
        )

        val mergeRes = identityManager.mergeSpeakers(source.speakerId, target.speakerId)
        assertTrue(mergeRes.isSuccess)

        val sourceAfter = db.speakerProfileDao().getById(source.speakerId)
        val targetAfter = db.speakerProfileDao().getById(target.speakerId)
        assertEquals(target.speakerId, sourceAfter?.mergedIntoId)
        assertEquals(2, targetAfter?.sampleCount)

        val utterances = db.transcriptUtteranceDao().getBySegmentId(segId)
        assertEquals(1, utterances.size)
        assertEquals(target.speakerId, utterances.first().speakerId)
        assertEquals("Rahul", utterances.first().speakerLabel)
        assertEquals(1, db.speakerProfileDao().getActiveProfiles().size)
    }

    @Test(timeout = 15_000)
    fun `healthCheck reports not-installed when diarization dir empty and delegates when model and extractor present`() = runTest {
        val modelsRoot = tempFolder.newFolder("models")
        val diarizationDir = File(modelsRoot, SherpaDiarizationPlugin.DIARIZATION_SUBDIR).apply { mkdirs() }

        val configProvider = object : VoiceRuntimeConfigProvider {
            override suspend fun currentBotName(): String = "Nova"
            override suspend fun currentWakeAliases(): Set<String> = emptySet()
            override suspend fun currentNoiseGateDb(): Int = -25
            override suspend fun currentModelsDirectoryPath(): String = modelsRoot.absolutePath
            override suspend fun selectedSttPluginId(): String = "vosk_stt"
            override suspend fun selectedLanguageTag(): String = "hi-IN"
        }

        val defaultPlugin = SherpaDiarizationPlugin(
            configProvider = configProvider,
            clusteringEngine = clusteringEngine,
            extractor = UnavailableSpeakerEmbeddingExtractor()
        )
        val emptyHealth = defaultPlugin.healthCheck()
        assertTrue(emptyHealth is PluginHealth.Unavailable)
        assertTrue((emptyHealth as PluginHealth.Unavailable).reason.contains("NotInstalled"))

        // Write a dummy non-empty .onnx file to simulate installed weights
        val onnxFile = File(diarizationDir, "wespeaker_en_voxceleb_resnet34.onnx")
        onnxFile.writeBytes(byteArrayOf(0x08, 0x01, 0x12, 0x04))

        val degradedHealth = defaultPlugin.healthCheck()
        assertTrue(degradedHealth is PluginHealth.Degraded)

        val wavFile = File(tempFolder.root, "sample.wav").apply {
            writeBytes(ByteArray(128) { 1 })
        }
        val injectableExtractor = object : SpeakerEmbeddingExtractor {
            override val isRuntimeAvailable: Boolean = true
            override suspend fun extractEmbeddings(
                audioFilePath: String,
                sampleRateHz: Int,
                modelFile: File
            ): Result<List<ExtractedSpeakerChunk>> {
                return Result.success(
                    listOf(
                        ExtractedSpeakerChunk(0L, 1200L, floatArrayOf(1f, 0f, 0f, 0f), 0.93f),
                        ExtractedSpeakerChunk(1200L, 2400L, floatArrayOf(0f, 1f, 0f, 0f), 0.91f)
                    )
                )
            }
        }
        val healthyPlugin = SherpaDiarizationPlugin(
            configProvider = configProvider,
            clusteringEngine = clusteringEngine,
            extractor = injectableExtractor
        )
        assertEquals(PluginHealth.Healthy, healthyPlugin.healthCheck())

        val diarized = healthyPlugin.diarize(wavFile.absolutePath, 16_000).getOrThrow()
        assertEquals(2, diarized.size)
        assertEquals("SPEAKER_001", diarized[0].speakerLabel)
        assertEquals("SPEAKER_002", diarized[1].speakerLabel)
        assertEquals("SPEAKER_001", healthyPlugin.matchSpeaker(floatArrayOf(0.95f, 0.1f, 0f, 0f)))
    }
}
