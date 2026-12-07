package com.madhumangal.plugins.stt.vosk

import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Local dataset record for an opt-in manual transcript correction.
 */
data class VoiceCorrectionEntry(
    val timestampMs: Long,
    val audioClipPath: String,
    val originalTranscript: String,
    val correctedTranscript: String,
    val languageTag: String = "hi-en"
)

/**
 * Opt-in transcript correction dataset logger that stores manually corrected audio clip
 * references and corrected text locally in app-private JSONL storage for future PC LoRA/DoRA fine-tuning.
 */
@Singleton
class VoiceCorrectionLogger @Inject constructor() {

    @Volatile
    private var optInEnabled: Boolean = false

    @Volatile
    private var datasetDir: File? = null

    private var clock: () -> Long = { System.currentTimeMillis() }

    internal constructor(datasetDir: File, clock: () -> Long = { System.currentTimeMillis() }) : this() {
        this.datasetDir = datasetDir
        this.clock = clock
    }

    fun configureStorageDir(appPrivateFilesDir: File) {
        datasetDir = File(appPrivateFilesDir, DATASET_SUBDIR)
    }

    fun setOptInEnabled(enabled: Boolean) {
        optInEnabled = enabled
    }

    fun isOptInEnabled(): Boolean = optInEnabled

    /**
     * Appends a manual correction record to the local JSONL dataset if opt-in is enabled.
     * Returns true if persisted, false if skipped or invalid.
     */
    @Synchronized
    fun logCorrection(
        audioClipPath: String,
        originalTranscript: String,
        correctedTranscript: String,
        languageTag: String = "hi-en"
    ): Boolean {
        if (!optInEnabled) return false
        val root = datasetDir ?: return false
        val cleanClip = audioClipPath.trim()
        val cleanCorrected = correctedTranscript.trim()
        if (cleanClip.isEmpty() || cleanCorrected.isEmpty()) return false

        if (!root.exists()) {
            root.mkdirs()
        }

        val entry = VoiceCorrectionEntry(
            timestampMs = clock(),
            audioClipPath = cleanClip,
            originalTranscript = originalTranscript.trim(),
            correctedTranscript = cleanCorrected,
            languageTag = languageTag.trim().ifEmpty { "hi-en" }
        )

        val json = JSONObject().apply {
            put("timestampMs", entry.timestampMs)
            put("audioClipPath", entry.audioClipPath)
            put("originalTranscript", entry.originalTranscript)
            put("correctedTranscript", entry.correctedTranscript)
            put("languageTag", entry.languageTag)
        }

        val datasetFile = File(root, DATASET_FILENAME)
        datasetFile.appendText(json.toString() + "\n", Charsets.UTF_8)
        return true
    }

    @Synchronized
    fun readEntries(): List<VoiceCorrectionEntry> {
        val root = datasetDir ?: return emptyList()
        val datasetFile = File(root, DATASET_FILENAME)
        if (!datasetFile.exists()) return emptyList()

        return datasetFile.readLines(Charsets.UTF_8)
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                runCatching {
                    val obj = JSONObject(line)
                    VoiceCorrectionEntry(
                        timestampMs = obj.getLong("timestampMs"),
                        audioClipPath = obj.getString("audioClipPath"),
                        originalTranscript = obj.optString("originalTranscript", ""),
                        correctedTranscript = obj.getString("correctedTranscript"),
                        languageTag = obj.optString("languageTag", "hi-en")
                    )
                }.getOrNull()
            }
    }

    @Synchronized
    fun clearDataset(): Boolean {
        val root = datasetDir ?: return false
        val datasetFile = File(root, DATASET_FILENAME)
        return !datasetFile.exists() || datasetFile.delete()
    }

    companion object {
        const val DATASET_SUBDIR = "voice_corrections"
        const val DATASET_FILENAME = "corrections.jsonl"
    }
}
