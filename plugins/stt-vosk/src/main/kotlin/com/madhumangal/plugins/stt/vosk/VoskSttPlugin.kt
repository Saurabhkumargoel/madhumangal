package com.madhumangal.plugins.stt.vosk

import com.madhumangal.core.audio.PcmResampler
import com.madhumangal.core.pluginapi.PluginCategory
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.stt.AudioStreamConfig
import com.madhumangal.core.pluginapi.stt.SttCapability
import com.madhumangal.core.pluginapi.stt.SttPlugin
import com.madhumangal.core.pluginapi.stt.TranscriptChunk
import com.madhumangal.core.pluginapi.voice.VoiceRuntimeConfigProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline Kaldi/Vosk [SttPlugin] supporting both WAV file decoding and live 16 kHz PCM streaming.
 */
@Singleton
class VoskSttPlugin @Inject constructor(
    private val configProvider: VoiceRuntimeConfigProvider,
    private val nativeActor: VoskNativeActor
) : SttPlugin {

    override val pluginId: String = PLUGIN_ID
    override val displayName: String = "Vosk Offline STT"
    override val category: PluginCategory = PluginCategory.STT
    override val capability: SttCapability = SttCapability.BOTH
    override val supportedLanguages: Set<String> = setOf("hi-IN", "en-IN", "hi-Latn")

    override suspend fun healthCheck(): PluginHealth {
        val modelDir = resolveActiveModelDir()
        return if (modelDir != null) {
            PluginHealth.Healthy
        } else {
            PluginHealth.Unavailable(
                reason = "No valid Vosk Kaldi model installed",
                actionRequired = "Download a Vosk model in Settings"
            )
        }
    }

    override suspend fun transcribeFile(
        audioFilePath: String,
        config: AudioStreamConfig
    ): Result<List<TranscriptChunk>> {
        val audioFile = File(audioFilePath)
        if (!audioFile.exists() || !audioFile.isFile) {
            return Result.failure(IllegalArgumentException("Audio file not found: $audioFilePath"))
        }

        val modelDir = resolveActiveModelDir()
            ?: return Result.failure(IllegalStateException("No valid Vosk Kaldi model installed"))

        return nativeActor.transcribeWav(
            modelDir = modelDir,
            audioFile = audioFile,
            targetRateHz = VoskNativeActor.DEFAULT_SAMPLE_RATE_HZ,
            languageTag = config.languageTag
        )
    }

    override fun streamLive(
        audioFrames: Flow<ByteArray>,
        config: AudioStreamConfig
    ): Flow<TranscriptChunk> = flow {
        val modelDir = resolveActiveModelDir() ?: return@flow
        val inputRate = config.sampleRateHz.coerceAtLeast(8_000)
        val resampler = if (inputRate != VoskNativeActor.DEFAULT_SAMPLE_RATE_HZ) {
            PcmResampler(inputRate, VoskNativeActor.DEFAULT_SAMPLE_RATE_HZ)
        } else {
            null
        }

        audioFrames.collect { rawFrame ->
            if (rawFrame.isEmpty()) return@collect
            val pcm16k = resampler?.resample(rawFrame, rawFrame.size) ?: rawFrame
            if (pcm16k.isEmpty()) return@collect

            val output = nativeActor.feedStreamFrame(
                modelDir = modelDir,
                pcm16kBytes = pcm16k,
                sampleRateHz = VoskNativeActor.DEFAULT_SAMPLE_RATE_HZ
            ) ?: return@collect

            if (output.text.isNotBlank()) {
                emit(
                    TranscriptChunk(
                        text = output.text,
                        startMs = output.startMs,
                        endMs = output.endMs,
                        isFinal = output.isFinal,
                        confidence = if (output.isFinal) 0.90f else 0.60f,
                        languageTag = config.languageTag
                    )
                )
            }
        }

        val flushed = nativeActor.flushStream()
        if (flushed != null && flushed.text.isNotBlank()) {
            emit(
                TranscriptChunk(
                    text = flushed.text,
                    startMs = flushed.startMs,
                    endMs = flushed.endMs,
                    isFinal = true,
                    confidence = 0.90f,
                    languageTag = config.languageTag
                )
            )
        }
    }

    private suspend fun resolveActiveModelDir(): File? {
        val modelsPath = configProvider.currentModelsDirectoryPath()
        val selectedId = configProvider.selectedSttPluginId()
        return VoskModelLocator.resolveModelDirForSelection(modelsPath, selectedId)
    }

    companion object {
        const val PLUGIN_ID = "vosk_stt"
    }
}
