package com.madhumangal.plugins.stt.vosk

import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Availability state of the optional downloadable Qwen3-ASR-0.6B Hinglish DEVL second-pass pack.
 */
enum class AsrPackStatus {
    NOT_DOWNLOADED,
    READY,
    DISABLED_BY_USER
}

/**
 * Result of attempting a second-pass refinement via the optional high-accuracy ASR pack.
 */
data class SecondPassAsrResult(
    val text: String,
    val usedSecondPass: Boolean,
    val status: AsrPackStatus
)

/**
 * Contract for optional high-accuracy second-pass ASR engines (e.g., Qwen3-ASR-0.6B Hinglish DEVL).
 */
interface HighAccuracyAsrPack {
    val packId: String
    fun isPackDownloaded(): Boolean
    fun refineTranscript(audioClipPath: String, firstPassTranscript: String): Result<String>
}

/**
 * Manages the optional downloadable Qwen3-ASR-0.6B Hinglish DEVL second-pass pack
 * and settings toggle, providing clean offline fallback when not downloaded.
 */
@Singleton
class HighAccuracyAsrPackManager @Inject constructor() : HighAccuracyAsrPack {

    override val packId: String = PACK_ID

    @Volatile
    private var secondPassEnabled: Boolean = false

    @Volatile
    private var packsRootDir: File? = null

    fun configurePacksDir(appPrivateFilesDir: File) {
        packsRootDir = File(appPrivateFilesDir, PACKS_SUBDIR)
    }

    fun setSecondPassEnabled(enabled: Boolean) {
        secondPassEnabled = enabled
    }

    fun isSecondPassEnabled(): Boolean = secondPassEnabled

    override fun isPackDownloaded(): Boolean {
        val root = packsRootDir ?: return false
        val packDir = File(root, packId)
        val modelFile = File(packDir, MODEL_MARKER_FILE)
        return packDir.isDirectory && modelFile.isFile && modelFile.length() > 0L
    }

    fun getStatus(): AsrPackStatus {
        if (!secondPassEnabled) return AsrPackStatus.DISABLED_BY_USER
        return if (isPackDownloaded()) AsrPackStatus.READY else AsrPackStatus.NOT_DOWNLOADED
    }

    override fun refineTranscript(audioClipPath: String, firstPassTranscript: String): Result<String> {
        if (!secondPassEnabled) {
            return Result.failure(IllegalStateException("Second-pass ASR pack is disabled in settings"))
        }
        if (!isPackDownloaded()) {
            return Result.failure(IllegalStateException("Qwen3-ASR-0.6B Hinglish pack is not downloaded"))
        }
        return Result.failure(UnsupportedOperationException("Qwen3-ASR-0.6B native runtime not attached"))
    }

    /**
     * Runs second-pass refinement when enabled and downloaded, otherwise cleanly falls back
     * to [firstPassTranscript] without throwing.
     */
    fun refineOrFallback(audioClipPath: String, firstPassTranscript: String): SecondPassAsrResult {
        val status = getStatus()
        if (status != AsrPackStatus.READY) {
            return SecondPassAsrResult(
                text = firstPassTranscript,
                usedSecondPass = false,
                status = status
            )
        }
        val refined = refineTranscript(audioClipPath, firstPassTranscript)
        return if (refined.isSuccess) {
            SecondPassAsrResult(
                text = refined.getOrDefault(firstPassTranscript),
                usedSecondPass = true,
                status = status
            )
        } else {
            SecondPassAsrResult(
                text = firstPassTranscript,
                usedSecondPass = false,
                status = status
            )
        }
    }

    companion object {
        const val PACK_ID = "qwen3-asr-0.6b-hinglish-devl"
        const val PACKS_SUBDIR = "asr_packs"
        const val MODEL_MARKER_FILE = "model.onnx"
    }
}
