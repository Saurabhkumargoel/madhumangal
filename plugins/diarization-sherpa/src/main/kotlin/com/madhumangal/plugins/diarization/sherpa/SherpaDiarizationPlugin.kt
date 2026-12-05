package com.madhumangal.plugins.diarization.sherpa

import com.madhumangal.core.pluginapi.PluginCategory
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.stt.DiarizationPlugin
import com.madhumangal.core.pluginapi.stt.SpeakerSegment
import com.madhumangal.core.pluginapi.voice.VoiceRuntimeConfigProvider
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Extracted speaker-embedding slice emitted by a real ONNX speaker-embedding runtime. */
data class ExtractedSpeakerChunk(
    val startMs: Long,
    val endMs: Long,
    val embedding: FloatArray,
    val confidence: Float = 1.0f
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExtractedSpeakerChunk) return false
        return startMs == other.startMs &&
            endMs == other.endMs &&
            confidence == other.confidence &&
            embedding.contentEquals(other.embedding)
    }

    override fun hashCode(): Int {
        var result = startMs.hashCode()
        result = 31 * result + endMs.hashCode()
        result = 31 * result + embedding.contentHashCode()
        result = 31 * result + confidence.hashCode()
        return result
    }
}

/**
 * Runtime abstraction for extracting speaker embeddings from audio files via ONNX weights.
 * Decouples [SherpaDiarizationPlugin] from native JNI/AAR bindings so tests and future runtimes
 * plug in cleanly without fabricating embeddings.
 */
interface SpeakerEmbeddingExtractor {
    val isRuntimeAvailable: Boolean
    suspend fun extractEmbeddings(
        audioFilePath: String,
        sampleRateHz: Int,
        modelFile: File
    ): Result<List<ExtractedSpeakerChunk>>
}

/** Honest default extractor when no native ONNX speaker-embedding runtime is bundled. */
class UnavailableSpeakerEmbeddingExtractor : SpeakerEmbeddingExtractor {
    override val isRuntimeAvailable: Boolean = false

    override suspend fun extractEmbeddings(
        audioFilePath: String,
        sampleRateHz: Int,
        modelFile: File
    ): Result<List<ExtractedSpeakerChunk>> {
        return Result.failure(
            IllegalStateException(
                "Speaker-embedding ONNX runtime unavailable (model=${modelFile.name})"
            )
        )
    }
}

/**
 * Offline Sherpa-ONNX [DiarizationPlugin] backed by [SpeakerEmbeddingClusteringEngine].
 * Reports honest `Unavailable` / `Degraded` readiness when `<modelsDir>/diarization/` lacks
 * ONNX weights or when native embedding runtime is absent, emitting zero fabricated embeddings.
 */
@Singleton
class SherpaDiarizationPlugin @Inject constructor(
    private val configProvider: VoiceRuntimeConfigProvider,
    private val clusteringEngine: SpeakerEmbeddingClusteringEngine,
    private val extractor: SpeakerEmbeddingExtractor
) : DiarizationPlugin {

    override val pluginId: String = PLUGIN_ID
    override val displayName: String = "Sherpa-ONNX Speaker Diarization"
    override val category: PluginCategory = PluginCategory.DIARIZATION

    override suspend fun healthCheck(): PluginHealth {
        val diarizationDir = resolveDiarizationDir()
            ?: return PluginHealth.Unavailable(
                reason = "NotInstalled: models directory is not configured",
                actionRequired = "Configure storage directory and install speaker-embedding .onnx model"
            )

        val modelFile = findInstalledOnnxModel(diarizationDir)
            ?: return PluginHealth.Unavailable(
                reason = "NotInstalled: speaker-embedding ONNX model missing in ${diarizationDir.absolutePath}",
                actionRequired = "Install speaker-embedding .onnx model in diarization/"
            )

        if (!extractor.isRuntimeAvailable) {
            return PluginHealth.Degraded(
                reason = "ONNX model found (${modelFile.name}) but native SpeakerEmbeddingExtractor runtime is unavailable"
            )
        }

        return PluginHealth.Healthy
    }

    override suspend fun diarize(
        audioFilePath: String,
        sampleRateHz: Int
    ): Result<List<SpeakerSegment>> {
        val audioFile = File(audioFilePath)
        if (!audioFile.exists() || !audioFile.isFile || audioFile.length() <= MIN_WAV_HEADER_BYTES) {
            return Result.failure(IllegalArgumentException("Audio file missing or empty: $audioFilePath"))
        }

        val diarizationDir = resolveDiarizationDir()
            ?: return Result.failure(IllegalStateException("NotInstalled: models directory not configured"))
        val modelFile = findInstalledOnnxModel(diarizationDir)
            ?: return Result.failure(
                IllegalStateException("NotInstalled: speaker-embedding ONNX model missing in ${diarizationDir.absolutePath}")
            )

        if (!extractor.isRuntimeAvailable) {
            return Result.failure(IllegalStateException("Speaker-embedding ONNX runtime unavailable"))
        }

        val extractedResult = extractor.extractEmbeddings(audioFilePath, sampleRateHz, modelFile)
        val chunks = extractedResult.getOrElse { return Result.failure(it) }
        if (chunks.isEmpty()) {
            return Result.success(emptyList())
        }

        val segments = chunks.mapNotNull { chunk ->
            val normalized = SpeakerEmbeddingClusteringEngine.normalizeL2(chunk.embedding)
            if (normalized.isEmpty() || SpeakerEmbeddingClusteringEngine.l2Norm(normalized) <= 1e-6f) {
                return@mapNotNull null
            }
            val match = clusteringEngine.assignOrCreateSpeaker(normalized)
            SpeakerSegment(
                speakerLabel = match.speakerLabel,
                startMs = chunk.startMs,
                endMs = chunk.endMs,
                confidence = chunk.confidence,
                embeddingVector = normalized
            )
        }
        return Result.success(segments)
    }

    override suspend fun matchSpeaker(embedding: FloatArray): String? {
        return clusteringEngine.matchEmbedding(embedding)
    }

    private suspend fun resolveDiarizationDir(): File? {
        val modelsPath = configProvider.currentModelsDirectoryPath().trim()
        if (modelsPath.isEmpty()) return null
        return File(modelsPath, DIARIZATION_SUBDIR)
    }

    private fun findInstalledOnnxModel(diarizationDir: File): File? {
        if (!diarizationDir.exists() || !diarizationDir.isDirectory) return null
        val directMatch = diarizationDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(ONNX_EXTENSION, ignoreCase = true) && it.length() > 0L }
            ?.sortedBy { it.name }
            ?.firstOrNull()
        if (directMatch != null) return directMatch

        return diarizationDir.listFiles()
            ?.filter { it.isDirectory }
            ?.sortedBy { it.name }
            ?.firstNotNullOfOrNull { subDir ->
                subDir.listFiles()
                    ?.filter { it.isFile && it.name.endsWith(ONNX_EXTENSION, ignoreCase = true) && it.length() > 0L }
                    ?.sortedBy { it.name }
                    ?.firstOrNull()
            }
    }

    companion object {
        const val PLUGIN_ID = "sherpa_diarization"
        const val DIARIZATION_SUBDIR = "diarization"
        private const val ONNX_EXTENSION = ".onnx"
        private const val MIN_WAV_HEADER_BYTES = 44L
    }
}
