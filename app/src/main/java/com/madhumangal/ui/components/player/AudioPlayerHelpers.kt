package com.madhumangal.ui.components

import android.content.Context
import com.madhumangal.data.UserPreferences
import com.madhumangal.stt.VoskSTTEngine
import com.madhumangal.util.AppStorageManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Random

internal fun sttShortNameFor(modelId: String): String = when (modelId) {
    UserPreferences.STT_MODEL_VOSK_HINDI -> "Vosk (Hi)"
    UserPreferences.STT_MODEL_VOSK_HINDI_LARGE -> "Vosk (L)"
    UserPreferences.STT_MODEL_SHERPA_ONNX_HINDI -> "Sherpa (Zip)"
    UserPreferences.STT_MODEL_VOSK_EN_IN -> "Vosk (En)"
    UserPreferences.STT_MODEL_CLOUD_GEMINI -> "Gemini"
    UserPreferences.STT_MODEL_WHISPER_BASE -> "Whisper (B)"
    UserPreferences.STT_MODEL_WHISPER_LARGE -> "Whisper (L)"
    UserPreferences.STT_MODEL_WHISPER_TINY -> "Whisper (T)"
    UserPreferences.STT_MODEL_INDIC_CONFORMER -> "Indic"
    UserPreferences.STT_MODEL_GOOGLE_SPEECH -> "Google"
    else -> "Vosk"
}

internal fun aiShortNameFor(modelId: String): String = when (modelId) {
    UserPreferences.AI_MODEL_LOCAL_TINY -> "Tiny AI"
    UserPreferences.AI_MODEL_LOCAL_GEMMA_3_1B -> "Gemma 3 1B"
    UserPreferences.AI_MODEL_LOCAL_GEMMA_3_4B -> "Gemma 3 4B"
    UserPreferences.AI_MODEL_LOCAL_GEMMA_3_12B -> "Gemma 3 12B"
    UserPreferences.AI_MODEL_CLOUD_GEMINI -> "Gemini"
    UserPreferences.AI_MODEL_LOCAL_GEMMA -> "Gemma 2B"
    UserPreferences.AI_MODEL_LOCAL_LLAMA -> "Llama 1B"
    UserPreferences.AI_MODEL_CLOUD_OPENAI -> "GPT-4o"
    else -> "AI"
}

internal fun isSttModelInstalled(context: Context, modelId: String): Boolean = when (modelId) {
    UserPreferences.STT_MODEL_GOOGLE_SPEECH -> true
    UserPreferences.STT_MODEL_VOSK_HINDI -> VoskSTTEngine.ModelStatus.isInstalled(context, VoskSTTEngine.MODEL_DIR_NAME)
    UserPreferences.STT_MODEL_VOSK_HINDI_LARGE -> VoskSTTEngine.ModelStatus.isInstalled(context, VoskSTTEngine.MODEL_DIR_HINDI_LARGE)
    UserPreferences.STT_MODEL_VOSK_EN_IN -> VoskSTTEngine.ModelStatus.isInstalled(context, VoskSTTEngine.MODEL_DIR_EN_IN)
    UserPreferences.STT_MODEL_SHERPA_ONNX_HINDI -> File(AppStorageManager.getModelsDirectory(context), "sherpa-onnx-hindi").exists()
    else -> true
}

internal fun isPlaceholderTranscript(text: String): Boolean =
    (!text.startsWith("[ERROR]") && text.startsWith("[") && text.contains("chunk_")) ||
        text.startsWith("Voice speech recorded in") ||
        text.startsWith("Captured Hindi/Hinglish speech from") ||
        text.startsWith("Audio chunk recorded") ||
        text.startsWith("Audio slice ready") ||
        text.startsWith("[Pending:")

internal fun formatAudioTimestamp(timestampMillis: Long): String =
    SimpleDateFormat("MMM dd, HH:mm:ss", Locale.getDefault()).format(Date(timestampMillis))

internal fun formatDurationMmSs(seconds: Int): String {
    val safeSec = seconds.coerceAtLeast(0)
    return String.format(Locale.US, "%02d:%02d", safeSec / 60, safeSec % 60)
}

internal fun generateWaveformPeaks(id: Long, filePath: String, count: Int = 36): FloatArray {
    val seed = id * 31 + filePath.hashCode()
    val rnd = Random(seed)
    return FloatArray(count) { 0.20f + rnd.nextFloat() * 0.80f }
}
