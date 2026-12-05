package com.madhumangal.data

import android.content.Context
import android.speech.SpeechRecognizer
import com.madhumangal.ai.GeminiApiService
import com.madhumangal.stt.VoskSTTEngine

enum class SettingsMode(val label: String) {
    SMART("Smart Mode"),
    ADVANCED("Advanced Mode"),
    DEVELOPER("Developer Mode")
}

enum class SttCapability(val label: String) {
    LIVE_ONLY("Live Mic Only"),
    FILE_ONLY("Recorded Audio Files"),
    BOTH("Live & Files")
}

sealed class ModelValidationResult {
    object Valid : ModelValidationResult()
    data class IncompatibleMode(val message: String, val suggestedModelId: String) : ModelValidationResult()
    data class MissingDownload(val message: String, val modelId: String) : ModelValidationResult()
    data class MissingApiKey(val message: String) : ModelValidationResult()
    data class ServiceUnavailable(val message: String) : ModelValidationResult()
}

data class SttModelOption(
    val id: String,
    val name: String,
    val tag: String,
    val description: String,
    val capability: SttCapability = SttCapability.FILE_ONLY,
    val isRecommended: Boolean = false,
    val sizeText: String = "Built-in",
    val downloadUrl: String? = null
)

data class AiModelOption(
    val id: String,
    val name: String,
    val tag: String,
    val description: String,
    val sizeText: String = "Built-in",
    val downloadUrl: String? = null,
    val isApi: Boolean = false,
    val isRecommended: Boolean = false
)

/**
 * Runtime-backed catalog of STT and AI models.
 * Unbacked phantom models (Whisper, Sherpa-ONNX, local GGUF runtimes, OpenAI) are excluded
 * until their real native/client plugins pass healthCheck().
 */
object ModelCatalog {

    const val STT_MODEL_GOOGLE_SPEECH = "google_speech"
    const val STT_MODEL_VOSK_HINDI = "vosk_hindi"
    const val STT_MODEL_VOSK_HINDI_LARGE = "vosk_hindi_large"
    const val STT_MODEL_SHERPA_ONNX_HINDI = "sherpa_onnx_hindi"
    const val STT_MODEL_VOSK_EN_IN = "vosk_en_in"
    const val STT_MODEL_WHISPER_BASE = "whisper_base"
    const val STT_MODEL_WHISPER_LARGE = "cloud_whisper_large"
    const val STT_MODEL_CLOUD_GEMINI = "cloud_gemini"
    const val STT_MODEL_WHISPER_TINY = "whisper_tiny"
    const val STT_MODEL_INDIC_CONFORMER = "indic_conformer"

    const val AI_MODEL_LOCAL_TINY = "local_tiny"
    const val AI_MODEL_LOCAL_GEMMA_3_1B = "local_gemma3_1b"
    const val AI_MODEL_LOCAL_GEMMA_3_4B = "local_gemma3_4b"
    const val AI_MODEL_LOCAL_GEMMA_3_12B = "local_gemma3_12b"
    const val AI_MODEL_LOCAL_GEMMA = "local_gemma"
    const val AI_MODEL_LOCAL_LLAMA = "local_llama"
    const val AI_MODEL_CLOUD_GEMINI = "cloud_gemini"
    const val AI_MODEL_CLOUD_OPENAI = "cloud_openai"

    val AVAILABLE_STT_MODELS: List<SttModelOption> = listOf(
        SttModelOption(
            id = STT_MODEL_GOOGLE_SPEECH,
            name = "Google Speech Recognizer",
            tag = "LIVE STREAMING ONLY",
            description = "Native Android live speech recognition. Real-time mic stream decoding in Hindi, Hinglish, & English.",
            capability = SttCapability.LIVE_ONLY,
            isRecommended = true,
            sizeText = "Built-in"
        ),
        SttModelOption(
            id = STT_MODEL_VOSK_HINDI,
            name = "Vosk Hindi Small (Offline)",
            tag = "TRULY OFFLINE • 45 MB",
            description = "Alpha Cephei Vosk small Hindi model. 100% on-device neural STT for live speech & saved WAV recordings.",
            capability = SttCapability.BOTH,
            isRecommended = true,
            sizeText = "45 MB",
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-small-hi-0.22.zip"
        ),
        SttModelOption(
            id = STT_MODEL_VOSK_HINDI_LARGE,
            name = "Vosk Hindi Full / Large (Offline)",
            tag = "HIGH ACCURACY • 1.5 GB",
            description = "Full-scale Alpha Cephei Hindi acoustic model (vosk-model-hi-0.22) for rapid or formal Hindi.",
            capability = SttCapability.BOTH,
            isRecommended = true,
            sizeText = "1.5 GB",
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-hi-0.22.zip"
        ),
        SttModelOption(
            id = STT_MODEL_VOSK_EN_IN,
            name = "Vosk Indian English (Offline)",
            tag = "INDIAN ACCENT • 31 MB",
            description = "Alpha Cephei Vosk Indian English acoustic model (en-in) optimized for Indian English accents offline.",
            capability = SttCapability.BOTH,
            isRecommended = false,
            sizeText = "31 MB",
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-small-en-in-0.4.zip"
        ),
        SttModelOption(
            id = STT_MODEL_CLOUD_GEMINI,
            name = "Google Gemini (${GeminiApiService.DEFAULT_FAST_MODEL})",
            tag = "CLOUD API • HIGHEST ACCURACY",
            description = "Google Gemini multimodal audio API for Hindi, Hinglish, and English transcription. Requires a Gemini API key.",
            capability = SttCapability.BOTH,
            isRecommended = false,
            sizeText = "Cloud API",
            downloadUrl = "https://aistudio.google.com/app/apikey"
        )
    )

    val AVAILABLE_AI_MODELS: List<AiModelOption> = listOf(
        AiModelOption(
            id = AI_MODEL_LOCAL_TINY,
            name = "On-Device Tiny AI",
            tag = "OFFLINE 0MB • INSTANT",
            description = "Lightweight on-device semantic parser. Categorizes tasks and flags Quick Wins without network or weights.",
            sizeText = "0 MB",
            downloadUrl = null,
            isApi = false,
            isRecommended = true
        ),
        AiModelOption(
            id = AI_MODEL_CLOUD_GEMINI,
            name = "Google Gemini (${GeminiApiService.DEFAULT_FAST_MODEL})",
            tag = "CLOUD API • HIGH ACCURACY",
            description = "Google Gemini cloud extraction, chat, and deep synthesis (${GeminiApiService.DEFAULT_SYNTHESIS_MODEL}). Requires a Gemini API key.",
            sizeText = "Cloud API",
            downloadUrl = "https://aistudio.google.com/app/apikey",
            isApi = true,
            isRecommended = false
        )
    )

    fun validateModelSelection(
        prefs: UserPreferences,
        isRecognitionAvailable: Boolean,
        isModelDownloaded: (String) -> Boolean
    ): ModelValidationResult {
        val modelOption = AVAILABLE_STT_MODELS.find { it.id == prefs.selectedSttModel }
            ?: return ModelValidationResult.IncompatibleMode(
                "Selected STT model is unavailable. Switching to Google Speech Recognizer.",
                STT_MODEL_GOOGLE_SPEECH
            )

        if (prefs.liveTranscribe) {
            if (modelOption.capability == SttCapability.FILE_ONLY) {
                return ModelValidationResult.IncompatibleMode(
                    message = "\"${modelOption.name}\" only works on recorded files, not live streaming.",
                    suggestedModelId = STT_MODEL_GOOGLE_SPEECH
                )
            }
            if (modelOption.id in listOf(STT_MODEL_VOSK_HINDI, STT_MODEL_VOSK_EN_IN, STT_MODEL_VOSK_HINDI_LARGE) &&
                !isModelDownloaded(modelOption.id)
            ) {
                return ModelValidationResult.MissingDownload(
                    message = "\"${modelOption.name}\" is not downloaded yet. Please download it in Settings.",
                    modelId = modelOption.id
                )
            }
            if (modelOption.id == STT_MODEL_GOOGLE_SPEECH && !isRecognitionAvailable) {
                return ModelValidationResult.ServiceUnavailable("Google Speech Recognition service is not available on this device.")
            }
            if (modelOption.id == STT_MODEL_CLOUD_GEMINI && prefs.cloudApiKey.isBlank()) {
                return ModelValidationResult.MissingApiKey("Google Gemini requires a Gemini API key in Settings.")
            }
        } else {
            if (modelOption.capability == SttCapability.LIVE_ONLY) {
                return ModelValidationResult.IncompatibleMode(
                    message = "\"${modelOption.name}\" requires live microphone input and cannot transcribe recorded files.",
                    suggestedModelId = STT_MODEL_VOSK_HINDI
                )
            }
            if (modelOption.id in listOf(STT_MODEL_VOSK_HINDI, STT_MODEL_VOSK_EN_IN, STT_MODEL_VOSK_HINDI_LARGE) &&
                !isModelDownloaded(modelOption.id)
            ) {
                return ModelValidationResult.MissingDownload(
                    message = "\"${modelOption.name}\" is not downloaded yet. Please tap 'Download Model' in Settings.",
                    modelId = modelOption.id
                )
            }
            if (modelOption.id == STT_MODEL_CLOUD_GEMINI && prefs.cloudApiKey.isBlank()) {
                return ModelValidationResult.MissingApiKey("Google Gemini requires a Gemini API key in Settings.")
            }
        }
        return ModelValidationResult.Valid
    }

    fun getModelCapability(modelId: String): SttCapability {
        return AVAILABLE_STT_MODELS.find { it.id == modelId }?.capability ?: SttCapability.FILE_ONLY
    }

    fun isSttModelRequirementFulfilled(
        context: Context,
        modelId: String,
        cloudApiKey: String,
        downloadedModels: Set<String>
    ): Boolean {
        return when (modelId) {
            STT_MODEL_GOOGLE_SPEECH -> SpeechRecognizer.isRecognitionAvailable(context)
            STT_MODEL_VOSK_HINDI -> VoskSTTEngine.ModelStatus.isInstalled(context, VoskSTTEngine.MODEL_DIR_NAME)
            STT_MODEL_VOSK_HINDI_LARGE -> downloadedModels.contains(modelId) ||
                VoskSTTEngine.ModelStatus.isInstalled(context, VoskSTTEngine.MODEL_DIR_HINDI_LARGE)
            STT_MODEL_VOSK_EN_IN -> VoskSTTEngine.ModelStatus.isInstalled(context, VoskSTTEngine.MODEL_DIR_EN_IN)
            STT_MODEL_CLOUD_GEMINI -> cloudApiKey.isNotBlank()
            else -> false
        }
    }

    fun isAiModelRequirementFulfilled(
        @Suppress("UNUSED_PARAMETER") context: Context,
        modelId: String,
        cloudApiKey: String,
        @Suppress("UNUSED_PARAMETER") downloadedModels: Set<String>
    ): Boolean {
        return when (modelId) {
            AI_MODEL_LOCAL_TINY -> true
            AI_MODEL_CLOUD_GEMINI -> cloudApiKey.isNotBlank()
            else -> false
        }
    }
}
