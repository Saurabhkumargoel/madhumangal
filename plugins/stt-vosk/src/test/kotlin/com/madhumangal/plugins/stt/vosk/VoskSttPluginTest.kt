package com.madhumangal.plugins.stt.vosk

import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.stt.AudioStreamConfig
import com.madhumangal.core.pluginapi.stt.SttCapability
import com.madhumangal.core.pluginapi.voice.VoiceRuntimeConfigProvider
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
class VoskSttPluginTest {

    private lateinit var tempRoot: File
    private lateinit var actor: VoskNativeActor

    @Before
    fun setUp() {
        tempRoot = File.createTempFile("vosk_plugin_test", "_dir").apply {
            delete()
            mkdirs()
        }
        actor = VoskNativeActor()
    }

    @After
    fun tearDown() {
        actor.close()
        tempRoot.deleteRecursively()
    }

    @Test
    fun `isValidModelFolder enforces strict am conf graph conjunction`() {
        val modelDir = File(tempRoot, "model").apply { mkdirs() }
        assertFalse(VoskModelLocator.isValidModelFolder(modelDir))

        File(modelDir, "am").apply { mkdirs() }.let { File(it, "final.mdl").writeText("am") }
        assertFalse(VoskModelLocator.isValidModelFolder(modelDir))

        File(modelDir, "conf").apply { mkdirs() }.let { File(it, "model.conf").writeText("conf") }
        assertFalse(VoskModelLocator.isValidModelFolder(modelDir))

        File(modelDir, "graph").apply { mkdirs() }.let { File(it, "HCLG.fst").writeText("graph") }
        assertTrue(VoskModelLocator.isValidModelFolder(modelDir))
    }

    @Test
    fun `findValidModelDir discovers nested model up to depth 2`() {
        val depth2 = File(tempRoot, "vosk_hindi/vosk-model-small-hi-0.22")
        createFakeKaldiModel(depth2)

        val found = VoskModelLocator.findValidModelDir(tempRoot, maxDepth = 2)
        assertNotNull(found)
        assertEquals(depth2.canonicalPath, found?.canonicalPath)

        val tooDeepRoot = File(tempRoot, "deep/a/b/c")
        createFakeKaldiModel(tooDeepRoot)
        assertNull(VoskModelLocator.findValidModelDir(File(tempRoot, "deep"), maxDepth = 2))
    }

    @Test
    fun `healthCheck reports Healthy when Kaldi model exists and Unavailable otherwise`() = runTest {
        val emptyModelsDir = File(tempRoot, "empty_models").apply { mkdirs() }
        val pluginUnavailable = VoskSttPlugin(
            configProvider = fakeConfigProvider(emptyModelsDir.absolutePath),
            nativeActor = actor
        )
        val unavailable = pluginUnavailable.healthCheck()
        assertTrue(unavailable is PluginHealth.Unavailable)

        val installedRoot = File(tempRoot, "models").apply { mkdirs() }
        createFakeKaldiModel(File(installedRoot, "vosk_hindi/nested"))
        val pluginHealthy = VoskSttPlugin(
            configProvider = fakeConfigProvider(installedRoot.absolutePath),
            nativeActor = actor
        )
        assertEquals(PluginHealth.Healthy, pluginHealthy.healthCheck())
        assertEquals("vosk_stt", pluginHealthy.pluginId)
        assertEquals(SttCapability.BOTH, pluginHealthy.capability)
    }

    @Test
    fun `transcribeFile returns empty list for silent WAV without hallucination`() = runTest {
        val modelsRoot = File(tempRoot, "models").apply { mkdirs() }
        createFakeKaldiModel(File(modelsRoot, "vosk_hindi"))
        val silentWav = File(tempRoot, "silence_44k.wav")
        writeSilentWav(silentWav, sampleRateHz = 44_100, durationMs = 250)

        val plugin = VoskSttPlugin(fakeConfigProvider(modelsRoot.absolutePath), actor)
        val result = plugin.transcribeFile(
            silentWav.absolutePath,
            AudioStreamConfig(sampleRateHz = 16_000, languageTag = "hi-IN")
        )
        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().isEmpty())
    }

    @Test
    fun `transcribeFile and streamLive never hallucinate speech on 440Hz sine wave without native model`() = runTest {
        val modelsRoot = File(tempRoot, "models").apply { mkdirs() }
        createFakeKaldiModel(File(modelsRoot, "vosk_hindi"))
        val sineWav = File(tempRoot, "sine_440hz.wav")
        val sinePcm = generateSinePcm16(sampleRateHz = 16_000, durationMs = 500, freqHz = 440.0)
        writeWavHeaderAndPcm(sineWav, sampleRateHz = 16_000, pcmData = sinePcm)

        val plugin = VoskSttPlugin(fakeConfigProvider(modelsRoot.absolutePath), actor)
        val fileResult = plugin.transcribeFile(
            sineWav.absolutePath,
            AudioStreamConfig(sampleRateHz = 16_000, languageTag = "hi-IN")
        )
        assertTrue(
            "Non-silent 440Hz tone must never return canned speech when native Vosk is absent",
            fileResult.isFailure || fileResult.getOrThrow().isEmpty()
        )
        if (fileResult.isFailure) {
            assertTrue(fileResult.exceptionOrNull() is IllegalStateException)
        }

        val liveChunks = plugin.streamLive(
            flowOf(sinePcm),
            AudioStreamConfig(sampleRateHz = 16_000, languageTag = "hi-IN")
        ).toList()
        assertTrue("streamLive must emit zero hallucinated chunks for 440Hz tone", liveChunks.isEmpty())
    }

    @Test
    fun `transcribeFile fails cleanly when audio file does not exist`() = runTest {
        val modelsRoot = File(tempRoot, "models").apply { mkdirs() }
        createFakeKaldiModel(File(modelsRoot, "vosk_hindi"))
        val plugin = VoskSttPlugin(fakeConfigProvider(modelsRoot.absolutePath), actor)

        val result = plugin.transcribeFile(
            File(tempRoot, "does_not_exist.wav").absolutePath,
            AudioStreamConfig()
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun `parseJsonField parses JSONObject text and partial fields`() {
        assertEquals("नमस्ते दुनिया", actor.parseJsonField("""{"text": "नमस्ते दुनिया"}""", "text"))
        assertEquals("हेलो", actor.parseJsonField("""{"partial": "हेलो"}""", "partial"))
        assertEquals("", actor.parseJsonField("not-valid-json", "text"))
    }

    private fun createFakeKaldiModel(dir: File) {
        dir.mkdirs()
        File(dir, "am").apply { mkdirs() }.let { File(it, "final.mdl").writeText("ok") }
        File(dir, "conf").apply { mkdirs() }.let { File(it, "mfcc.conf").writeText("ok") }
        File(dir, "graph").apply { mkdirs() }.let { File(it, "Gr.fst").writeText("ok") }
    }

    private fun writeSilentWav(target: File, sampleRateHz: Int, durationMs: Int) {
        val samples = (sampleRateHz * durationMs) / 1000
        writeWavHeaderAndPcm(target, sampleRateHz, ByteArray(samples * 2))
    }

    private fun generateSinePcm16(sampleRateHz: Int, durationMs: Int, freqHz: Double): ByteArray {
        val sampleCount = (sampleRateHz * durationMs) / 1000
        val buffer = ByteBuffer.allocate(sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until sampleCount) {
            val angle = 2.0 * PI * freqHz * i / sampleRateHz
            val sample = (sin(angle) * 16_000.0).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            buffer.putShort(sample.toShort())
        }
        return buffer.array()
    }

    private fun writeWavHeaderAndPcm(target: File, sampleRateHz: Int, pcmData: ByteArray) {
        val dataSize = pcmData.size
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataSize)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1)
            putShort(1)
            putInt(sampleRateHz)
            putInt(sampleRateHz * 2)
            putShort(2)
            putShort(16)
            put("data".toByteArray())
            putInt(dataSize)
        }.array()

        FileOutputStream(target).use { fos ->
            fos.write(header)
            fos.write(pcmData)
        }
    }

    private fun fakeConfigProvider(modelsDir: String) = object : VoiceRuntimeConfigProvider {
        override suspend fun currentBotName(): String = "Nova"
        override suspend fun currentWakeAliases(): Set<String> = emptySet()
        override suspend fun currentNoiseGateDb(): Int = -20
        override suspend fun currentModelsDirectoryPath(): String = modelsDir
        override suspend fun selectedSttPluginId(): String = "vosk_hindi"
        override suspend fun selectedLanguageTag(): String = "hi-IN"
    }
}
