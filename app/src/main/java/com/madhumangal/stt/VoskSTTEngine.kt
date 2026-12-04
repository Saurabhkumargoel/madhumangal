package com.madhumangal.stt

import android.content.Context
import com.madhumangal.core.audio.PcmResampler
import com.madhumangal.util.AppLogger
import com.madhumangal.util.AppStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.FileInputStream

/**
 * VoskSTTEngine
 *
 * Genuine 100% offline audio-file transcription using the Vosk library (Alpha Cephei).
 * Supports Hindi (hi) and Hinglish without any Google/Cloud API key.
 */
class VoskSTTEngine(
    private val context: Context,
    val modelDirName: String = MODEL_DIR_NAME
) : SpeechToTextEngine {

    companion object {
        const val MODEL_DIR_NAME = "vosk_hindi"
        const val MODEL_DIR_HINDI_LARGE = "vosk_hindi_large"
        const val MODEL_DIR_EN_IN = "vosk_en_in"

        private const val TAG = "VOSK_STT"
        private const val VOSK_SAMPLE_RATE_HZ = 16000
        private const val MIN_AUDIO_BYTES = 44 + 1024
        private const val BUFFER_SIZE = 4096

        /**
         * Recursively searches for the actual Vosk model directory containing model files (am, conf, graph).
         * Handles both flat extraction and nested zip extraction.
         */
        fun findValidModelDir(baseDir: File?): File? {
            if (baseDir == null || !baseDir.exists() || !baseDir.isDirectory) return null
            if (isValidModelFolder(baseDir)) return baseDir
            val subdirs = baseDir.listFiles() ?: return null
            for (sub in subdirs) {
                if (sub.isDirectory) {
                    if (isValidModelFolder(sub)) return sub
                    val nested = sub.listFiles() ?: continue
                    for (nest in nested) {
                        if (nest.isDirectory && isValidModelFolder(nest)) return nest
                    }
                }
            }
            return null
        }

        fun isValidModelFolder(dir: File?): Boolean {
            if (dir == null || !dir.exists() || !dir.isDirectory) return false
            val am = File(dir, "am")
            val conf = File(dir, "conf")
            val graph = File(dir, "graph")

            val hasAm = (am.exists() && am.isDirectory && (am.listFiles()?.isNotEmpty() == true)) ||
                File(dir, "final.mdl").exists() || File(dir, "model").exists()
            val hasConf = (conf.exists() && conf.isDirectory &&
                (File(conf, "model.conf").exists() || File(conf, "mfcc.conf").exists())) ||
                File(dir, "model.conf").exists() || File(dir, "mfcc.conf").exists()
            val hasGraph = (graph.exists() && graph.isDirectory && (graph.listFiles()?.isNotEmpty() == true)) ||
                File(dir, "HCLG.fst").exists() || File(dir, "HCLr.fst").exists() || File(dir, "Gr.fst").exists()

            return hasAm && hasConf && hasGraph
        }
    }

    override suspend fun transcribeAudioFile(audioFile: File): Result<String> =
        withContext(Dispatchers.IO) {
            if (!audioFile.exists() || audioFile.length() < MIN_AUDIO_BYTES) {
                AppLogger.w(TAG, "Audio file missing or too small: ${audioFile.absolutePath}")
                return@withContext Result.failure(IllegalArgumentException("Audio file empty or missing"))
            }

            val modelDir = getModelDir(context)
            if (modelDir == null || !modelDir.exists() || modelDir.listFiles().isNullOrEmpty()) {
                val displayName = when (modelDirName) {
                    MODEL_DIR_EN_IN -> "Vosk Indian English"
                    MODEL_DIR_HINDI_LARGE -> "Vosk Hindi Full / Large (1.5GB)"
                    else -> "Vosk Hindi Small"
                }
                AppLogger.w(
                    TAG,
                    "$displayName model not found at expected path (${modelDir?.absolutePath ?: modelDirName})."
                )
                return@withContext Result.failure(
                    IllegalStateException(
                        "$displayName model is not installed. Please download it first in Settings -> Speech-To-Text (STT) Models."
                    )
                )
            }

            AppLogger.i(TAG, "Loading Vosk model from: ${modelDir.absolutePath}")
            var model: Model? = null
            var recognizer: Recognizer? = null

            try {
                model = Model(modelDir.absolutePath)
                val (inputSampleRate, channels) = parseWavHeader(audioFile)
                AppLogger.i(TAG, "WAV: ${inputSampleRate} Hz, $channels ch, ${audioFile.length()} bytes")

                recognizer = Recognizer(model, VOSK_SAMPLE_RATE_HZ.toFloat()).apply {
                    setMaxAlternatives(0)
                    setWords(false)
                }

                val resampler = if (inputSampleRate != VOSK_SAMPLE_RATE_HZ) {
                    PcmResampler(inputSampleRate, VOSK_SAMPLE_RATE_HZ)
                } else {
                    null
                }
                val transcript = streamAudioToVosk(audioFile, recognizer, resampler)

                if (transcript.isBlank()) {
                    AppLogger.i(TAG, "Vosk returned no speech for ${audioFile.name}")
                    Result.success("[No speech detected in ${audioFile.name}]")
                } else {
                    AppLogger.i(TAG, "Vosk transcript for ${audioFile.name}: \"$transcript\"")
                    Result.success(transcript)
                }
            } catch (e: Exception) {
                AppLogger.e(TAG, "Vosk transcription error for ${audioFile.name}", e)
                Result.failure(RuntimeException("Vosk transcription failed: ${e.message}", e))
            } finally {
                try { recognizer?.close() } catch (_: Exception) {}
                try { model?.close() } catch (_: Exception) {}
                recognizer = null
                model = null
                AppLogger.d(TAG, "Vosk recognizer & model unloaded.")
            }
        }

    private fun streamAudioToVosk(
        audioFile: File,
        recognizer: Recognizer,
        resampler: PcmResampler?
    ): String {
        val resultParts = mutableListOf<String>()
        val buffer = ByteArray(BUFFER_SIZE)

        FileInputStream(audioFile).use { fis ->
            skipBytesFully(fis, 44L)

            var bytesRead: Int
            while (fis.read(buffer).also { bytesRead = it } != -1) {
                if (bytesRead <= 0) continue
                val chunk = if (resampler != null) {
                    resampler.resample(buffer, bytesRead)
                } else if (bytesRead == buffer.size) {
                    buffer
                } else {
                    buffer.copyOf(bytesRead)
                }
                if (chunk.isNotEmpty() && recognizer.acceptWaveForm(chunk, chunk.size)) {
                    val partial = parseVoskResult(recognizer.result)
                    if (partial.isNotBlank()) resultParts.add(partial)
                }
            }
        }

        val finalResult = parseVoskResult(recognizer.finalResult)
        if (finalResult.isNotBlank()) resultParts.add(finalResult)

        return resultParts.joinToString(" ").trim()
    }

    private fun skipBytesFully(fis: FileInputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        while (remaining > 0L) {
            val skipped = fis.skip(remaining)
            if (skipped <= 0L) {
                if (fis.read() == -1) break
                remaining--
            } else {
                remaining -= skipped
            }
        }
    }

    private fun parseVoskResult(json: String?): String {
        if (json.isNullOrBlank()) return ""
        return try {
            JSONObject(json).optString("text", "").trim()
        } catch (_: Exception) {
            ""
        }
    }

    private fun getModelDir(context: Context): File? {
        val modelsDir = AppStorageManager.getModelsDirectory(context)
        val baseDir = File(modelsDir, modelDirName)
        return findValidModelDir(baseDir)
    }

    private fun parseWavHeader(file: File): Pair<Int, Int> {
        return try {
            FileInputStream(file).use { fis ->
                val header = ByteArray(44)
                val read = fis.read(header)
                if (read < 28) return Pair(8000, 1)
                val channels = (header[22].toInt() and 0xFF) or ((header[23].toInt() and 0xFF) shl 8)
                val sampleRate = (header[24].toInt() and 0xFF) or
                    ((header[25].toInt() and 0xFF) shl 8) or
                    ((header[26].toInt() and 0xFF) shl 16) or
                    ((header[27].toInt() and 0xFF) shl 24)
                Pair(
                    if (sampleRate > 0) sampleRate else 8000,
                    if (channels > 0) channels else 1
                )
            }
        } catch (_: Exception) {
            Pair(8000, 1)
        }
    }

    object ModelStatus {
        fun isInstalled(context: Context, modelDirName: String = MODEL_DIR_NAME): Boolean {
            val modelsDir = AppStorageManager.getModelsDirectory(context)
            val baseDir = File(modelsDir, modelDirName)
            return findValidModelDir(baseDir) != null
        }

        fun getModelDir(context: Context, modelDirName: String = MODEL_DIR_NAME): File? {
            val modelsDir = AppStorageManager.getModelsDirectory(context)
            val baseDir = File(modelsDir, modelDirName)
            return findValidModelDir(baseDir) ?: baseDir
        }
    }
}
