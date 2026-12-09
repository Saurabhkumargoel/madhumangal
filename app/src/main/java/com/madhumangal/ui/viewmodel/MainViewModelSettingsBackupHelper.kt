package com.madhumangal.ui.viewmodel

import android.content.Context
import com.madhumangal.data.PreferencesRepository
import com.madhumangal.data.SettingsMode
import com.madhumangal.data.UserPreferences
import com.madhumangal.util.AppConstants
import com.madhumangal.util.AppLogger
import com.madhumangal.util.AppStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal object MainViewModelSettingsBackupHelper {

    fun exportSelectedSettingsToJson(
        prefs: UserPreferences,
        includeAudio: Boolean,
        includeStt: Boolean,
        includeAi: Boolean,
        includeAppearance: Boolean,
        includeStorage: Boolean
    ): String {
        val json = JSONObject().apply {
            put("version", 1)
            put("exportedAt", SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))
            put("appVersion", AppConstants.APP_VERSION)
            if (includeAudio) {
                put("audioConfig", JSONObject().apply {
                    put("bufferLengthSeconds", prefs.bufferLengthSeconds)
                    put("overlapSeconds", prefs.overlapSeconds)
                    put("sampleRate", prefs.sampleRate)
                    put("liveTranscribe", prefs.liveTranscribe)
                    put("skipSilence", prefs.skipSilence)
                    put("autoDeleteAudio", prefs.autoDeleteAudio)
                })
            }
            if (includeStt) {
                put("sttConfig", JSONObject().apply {
                    put("selectedLanguage", prefs.selectedLanguage)
                    put("selectedSttModel", prefs.selectedSttModel)
                })
            }
            if (includeAi) {
                put("aiConfig", JSONObject().apply {
                    put("selectedAiModel", prefs.selectedAiModel)
                    put("aiLanguage", prefs.aiLanguage)
                    put("customSystemPrompt", prefs.customSystemPrompt)
                    put("isWebSearchEnabled", prefs.isWebSearchEnabled)
                    put("customAiModels", prefs.customAiModels)
                    put("ttsSpeed", prefs.ttsSpeed)
                })
            }
            if (includeAppearance) {
                put("appearanceConfig", JSONObject().apply {
                    put("appLanguage", prefs.appLanguage)
                    put("activeTheme", prefs.activeTheme)
                    put("customThemeJson", prefs.customThemeJson)
                    put("fontScale", prefs.fontScale)
                    put("fontMode", prefs.fontMode)
                    put("settingsMode", prefs.settingsMode.name)
                    put("recorderLayoutMode", prefs.recorderLayoutMode)
                    put("defaultAbortSelection", prefs.defaultAbortSelection)
                    put("showLogsTab", prefs.showLogsTab)
                    put("showAiTab", prefs.showAiTab)
                    put("homeTab", prefs.homeTab)
                    put("showDashboardTab", prefs.showDashboardTab)
                    put("showRecorderTab", prefs.showRecorderTab)
                    put("showMediaTab", prefs.showMediaTab)
                    put("showAssistantTab", prefs.showAssistantTab)
                    put("autoSpeakOnScreenCapture", prefs.autoSpeakOnScreenCapture)
                    put("screenCaptureDefaultMode", prefs.screenCaptureDefaultMode)
                    put("captureOverlayCenterColorHex", prefs.captureOverlayCenterColorHex)
                    put("captureOverlayBorderColorHex", prefs.captureOverlayBorderColorHex)
                    put("captureOverlayOpacity", UserPreferences.normalizeCaptureOverlayOpacity(prefs.captureOverlayOpacity).toDouble())
                })
            }
            if (includeStorage) {
                put("storageConfig", JSONObject().apply {
                    put("baseFolderPath", prefs.baseFolderPath)
                    put("baseTreeUri", prefs.baseTreeUri)
                    put("audioFolderPath", prefs.audioFolderPath)
                    put("transcriptionFolderPath", prefs.transcriptionFolderPath)
                    put("notesFolderPath", prefs.notesFolderPath)
                    put("logsFolderPath", prefs.logsFolderPath)
                    put("logFileExtension", prefs.logFileExtension)
                    put("pinnedCategories", JSONArray(prefs.pinnedCategories))
                    put("customCategories", JSONArray(prefs.customCategories))
                })
            }
        }
        return json.toString(2)
    }

    fun saveSettingsToFile(context: Context, jsonContent: String): File? = try {
        val dir = AppStorageManager.getNotesDirectory(context)
        val timeStr = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(dir, "madhumangal_settings_backup_$timeStr.json")
        file.writeText(jsonContent)
        AppLogger.i("BACKUP", "Saved settings backup to: ${file.absolutePath}")
        file
    } catch (e: Exception) {
        AppLogger.e("BACKUP", "Failed to save settings file", e)
        null
    }

    suspend fun importSelectedSettingsFromJson(
        context: Context,
        prefsRepo: PreferencesRepository,
        rawJsonStr: String,
        importAudio: Boolean,
        importStt: Boolean,
        importAi: Boolean,
        importAppearance: Boolean,
        importStorage: Boolean,
        onRefreshStorage: () -> Unit,
        onComplete: (Boolean, String) -> Unit
    ) {
        try {
            var cleanStr = rawJsonStr.trim()
            if (cleanStr.startsWith("```json")) {
                cleanStr = cleanStr.removePrefix("```json").substringBeforeLast("```").trim()
            } else if (cleanStr.startsWith("```")) {
                cleanStr = cleanStr.removePrefix("```").substringBeforeLast("```").trim()
            }
            cleanStr = cleanStr.lines().joinToString("\n") { line ->
                if (line.contains("//")) line.substringBefore("//").trim() else line
            }.trim()

            if (cleanStr.isBlank() || cleanStr == "{}" || cleanStr == "[]") {
                withContext(Dispatchers.Main) { onComplete(false, "JSON is empty. No settings imported.") }
                return
            }

            val json = JSONObject(cleanStr)
            if (importAudio) applyImportedAudio(prefsRepo, json.optJSONObject("audioConfig") ?: json)
            if (importStt) applyImportedStt(prefsRepo, json.optJSONObject("sttConfig") ?: json)
            if (importAi) applyImportedAi(prefsRepo, json.optJSONObject("aiConfig") ?: json)
            if (importAppearance) applyImportedAppearance(prefsRepo, json.optJSONObject("appearanceConfig") ?: json)
            if (importStorage) {
                applyImportedStorage(context, prefsRepo, json.optJSONObject("storageConfig") ?: json)
                onRefreshStorage()
            }

            withContext(Dispatchers.Main) { onComplete(true, "✅ Selected settings sections successfully imported!") }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) { onComplete(false, "Could not parse JSON settings: ${e.message}") }
        }
    }

    private suspend fun applyImportedAudio(prefsRepo: PreferencesRepository, obj: JSONObject) {
        if (obj.has("bufferLengthSeconds")) prefsRepo.updateBufferLength(obj.optInt("bufferLengthSeconds", 1800))
        if (obj.has("overlapSeconds")) prefsRepo.updateOverlap(obj.optInt("overlapSeconds", 10))
        if (obj.has("sampleRate")) prefsRepo.updateSampleRate(obj.optInt("sampleRate", 16000))
        if (obj.has("liveTranscribe")) prefsRepo.updateLiveTranscribe(obj.optBoolean("liveTranscribe", true))
        if (obj.has("skipSilence")) prefsRepo.updateSkipSilence(obj.optBoolean("skipSilence", true))
        if (obj.has("autoDeleteAudio")) prefsRepo.updateAutoDeleteAudio(obj.optBoolean("autoDeleteAudio", false))
    }

    private suspend fun applyImportedStt(prefsRepo: PreferencesRepository, obj: JSONObject) {
        if (obj.has("selectedLanguage")) prefsRepo.updateLanguage(obj.optString("selectedLanguage", "hi-IN"))
        if (obj.has("selectedSttModel")) prefsRepo.updateSttModel(obj.optString("selectedSttModel", UserPreferences.STT_MODEL_GOOGLE_SPEECH))
    }

    private suspend fun applyImportedAi(prefsRepo: PreferencesRepository, obj: JSONObject) {
        if (obj.has("selectedAiModel")) prefsRepo.updateAiModel(obj.optString("selectedAiModel", "local_tiny"))
        if (obj.has("aiLanguage")) prefsRepo.updateAiLanguage(obj.optString("aiLanguage", "hi"))
        if (obj.has("customSystemPrompt")) prefsRepo.updateCustomSystemPrompt(obj.optString("customSystemPrompt", ""))
        if (obj.has("isWebSearchEnabled")) prefsRepo.updateWebSearchEnabled(obj.optBoolean("isWebSearchEnabled", true))
        if (obj.has("customAiModels")) prefsRepo.updateCustomAiModels(obj.optString("customAiModels", ""))
        if (obj.has("ttsSpeed")) prefsRepo.updateTtsSpeed(obj.optDouble("ttsSpeed", 1.0).toFloat())
        if (obj.has("huggingFaceToken")) prefsRepo.updateHuggingFaceToken(obj.optString("huggingFaceToken", ""))
    }

    private suspend fun applyImportedAppearance(prefsRepo: PreferencesRepository, obj: JSONObject) {
        if (obj.has("appLanguage")) prefsRepo.updateAppLanguage(obj.optString("appLanguage", "en"))
        if (obj.has("activeTheme")) prefsRepo.updateActiveTheme(obj.optString("activeTheme", "MIDNIGHT_BLUE"))
        if (obj.has("customThemeJson")) prefsRepo.updateCustomThemeJson(obj.optString("customThemeJson", ""))
        if (obj.has("fontScale")) prefsRepo.updateFontScale(obj.optDouble("fontScale", 1.0).toFloat())
        if (obj.has("fontMode")) prefsRepo.updateFontMode(obj.optString("fontMode", "DEFAULT"))
        if (obj.has("recorderLayoutMode")) prefsRepo.updateRecorderLayoutMode(obj.optString("recorderLayoutMode", "BOTH_TABS"))
        if (obj.has("defaultAbortSelection")) prefsRepo.updateDefaultAbortSelection(obj.optString("defaultAbortSelection", "ALL_FILES"))
        if (obj.has("showLogsTab")) prefsRepo.updateShowLogsTab(obj.optBoolean("showLogsTab", false))
        if (obj.has("showAiTab")) prefsRepo.updateShowAiTab(obj.optBoolean("showAiTab", true))
        if (obj.has("showDashboardTab")) prefsRepo.updateShowDashboardTab(obj.optBoolean("showDashboardTab", true))
        if (obj.has("showRecorderTab")) prefsRepo.updateShowRecorderTab(obj.optBoolean("showRecorderTab", true))
        if (obj.has("showMediaTab")) prefsRepo.updateShowMediaTab(obj.optBoolean("showMediaTab", true))
        if (obj.has("showAssistantTab")) prefsRepo.updateShowAssistantTab(obj.optBoolean("showAssistantTab", true))
        if (obj.has("homeTab")) prefsRepo.updateHomeTab(obj.optString("homeTab", "DUMB_ASSISTANT"))
        if (obj.has("autoSpeakOnScreenCapture")) prefsRepo.updateAutoSpeakOnScreenCapture(obj.optBoolean("autoSpeakOnScreenCapture", false))
        if (obj.has("screenCaptureDefaultMode")) prefsRepo.updateScreenCaptureDefaultMode(obj.optString("screenCaptureDefaultMode", UserPreferences.SCREEN_CAPTURE_MODE_AUTO))
        if (obj.has("captureOverlayCenterColorHex")) prefsRepo.updateCaptureOverlayCenterColorHex(obj.optString("captureOverlayCenterColorHex", UserPreferences.DEFAULT_CAPTURE_OVERLAY_COLOR_HEX))
        if (obj.has("captureOverlayBorderColorHex")) prefsRepo.updateCaptureOverlayBorderColorHex(obj.optString("captureOverlayBorderColorHex", UserPreferences.DEFAULT_CAPTURE_BORDER_COLOR_HEX))
        if (obj.has("captureOverlayOpacity")) prefsRepo.updateCaptureOverlayOpacity(obj.optDouble("captureOverlayOpacity", UserPreferences.DEFAULT_CAPTURE_OVERLAY_OPACITY.toDouble()).toFloat())
        if (obj.has("settingsMode")) {
            val mode = runCatching { SettingsMode.valueOf(obj.optString("settingsMode", "SMART").uppercase(Locale.ROOT)) }
                .getOrDefault(SettingsMode.SMART)
            prefsRepo.updateSettingsMode(mode)
        }
    }

    private suspend fun applyImportedStorage(context: Context, prefsRepo: PreferencesRepository, obj: JSONObject) {
        if (obj.has("baseFolderPath")) prefsRepo.updateBaseFolderPath(obj.optString("baseFolderPath", ""))
        if (obj.has("baseTreeUri")) prefsRepo.updateBaseTreeUri(obj.optString("baseTreeUri", ""))
        if (obj.has("audioFolderPath")) prefsRepo.updateAudioFolderPath(obj.optString("audioFolderPath", ""))
        if (obj.has("transcriptionFolderPath")) prefsRepo.updateTranscriptionFolderPath(obj.optString("transcriptionFolderPath", ""))
        if (obj.has("notesFolderPath")) prefsRepo.updateNotesFolderPath(obj.optString("notesFolderPath", ""))
        if (obj.has("logsFolderPath")) prefsRepo.updateLogsFolderPath(obj.optString("logsFolderPath", ""))
        if (obj.has("logFileExtension")) prefsRepo.updateLogFileExtension(obj.optString("logFileExtension", "txt"))
        obj.optJSONArray("pinnedCategories")?.let { arr ->
            prefsRepo.updatePinnedCategories((0 until arr.length()).map { arr.getString(it) }.toSet())
        }
        obj.optJSONArray("customCategories")?.let { arr ->
            prefsRepo.updateCustomCategories((0 until arr.length()).map { arr.getString(it) }.toSet())
        }
        AppLogger.reinitializeForStorageChange(
            context = context,
            customLogsDir = obj.optString("logsFolderPath", "").ifBlank { null },
            extension = obj.optString("logFileExtension", "txt")
        )
    }
}
