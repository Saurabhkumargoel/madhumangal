package com.madhumangal.di

import android.content.Context
import com.madhumangal.ai.GeminiApiService
import com.madhumangal.core.pluginapi.automation.PersonalizationPreferencesStore
import com.madhumangal.core.pluginapi.automation.PersonalizationSettingsSnapshot
import com.madhumangal.core.pluginapi.llm.LlmRoute
import com.madhumangal.core.pluginapi.llm.LlmRuntimeConfigProvider
import com.madhumangal.core.pluginapi.mode.ModeRuntimeConfigProvider
import com.madhumangal.core.pluginapi.mode.OperatingMode
import com.madhumangal.core.pluginapi.mode.RegisteredReminderTrigger
import com.madhumangal.core.pluginapi.security.CredentialVault
import com.madhumangal.core.pluginapi.voice.VoiceRuntimeConfigProvider
import com.madhumangal.data.PreferencesRepository
import com.madhumangal.data.UserPreferences
import com.madhumangal.plugins.action.botbridge.BotBridgeActionPlugin
import com.madhumangal.plugins.action.botbridge.BotBridgeConfigProvider
import com.madhumangal.util.AppStorageManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import javax.inject.Singleton

/** Hilt bindings supplying runtime voice, LLM, mode, and personalization config providers. */
@Module
@InstallIn(SingletonComponent::class)
object RuntimeConfigModule {

    @Provides
    @Singleton
    fun providePreferencesRepository(
        @ApplicationContext context: Context,
        credentialVault: CredentialVault
    ): PreferencesRepository = PreferencesRepository(context.applicationContext, credentialVault)

    @Provides
    @Singleton
    fun provideVoiceRuntimeConfigProvider(
        @ApplicationContext context: Context,
        preferencesRepository: PreferencesRepository
    ): VoiceRuntimeConfigProvider = object : VoiceRuntimeConfigProvider {

        private suspend fun currentPrefs(): UserPreferences =
            preferencesRepository.userPreferencesFlow.first()

        override suspend fun currentBotName(): String =
            currentPrefs().customBotName.trim().ifBlank { "Assistant" }

        override suspend fun currentWakeAliases(): Set<String> =
            currentPrefs().customWakeAliases

        override suspend fun currentNoiseGateDb(): Int =
            currentPrefs().botInterruptionNoiseGateDb

        override suspend fun currentModelsDirectoryPath(): String {
            val basePath = currentPrefs().baseFolderPath.ifBlank { null }
            return AppStorageManager.getModelsDirectory(context, basePath).absolutePath
        }

        override suspend fun selectedSttPluginId(): String =
            currentPrefs().selectedSttModel

        override suspend fun selectedLanguageTag(): String =
            currentPrefs().selectedLanguage
    }

    @Provides
    @Singleton
    fun provideLlmRuntimeConfigProvider(
        preferencesRepository: PreferencesRepository
    ): LlmRuntimeConfigProvider = object : LlmRuntimeConfigProvider {

        private suspend fun currentPrefs(): UserPreferences =
            preferencesRepository.userPreferencesFlow.first()

        override suspend fun geminiFastModel(): String =
            GeminiApiService.normalizeModelName(currentPrefs().cloudModelName)

        override suspend fun geminiSynthesisModel(): String =
            GeminiApiService.DEFAULT_SYNTHESIS_MODEL

        override suspend fun lanEndpointUrl(): String =
            currentPrefs().lanEndpointUrl.trim()

        override suspend fun lanModelName(): String =
            currentPrefs().lanModelName.trim().ifBlank { "qwen2.5:7b" }

        override suspend fun routeOrder(): List<LlmRoute> {
            val parsed = currentPrefs().llmRouteOrder
                .split(',')
                .mapNotNull { token ->
                    runCatching { LlmRoute.valueOf(token.trim().uppercase()) }.getOrNull()
                }
                .distinct()
            return if (parsed.isEmpty()) {
                listOf(LlmRoute.LAN_PC, LlmRoute.LOCAL_LLM, LlmRoute.GEMINI_CLOUD)
            } else {
                parsed
            }
        }
    }

    @Provides
    @Singleton
    fun provideModeRuntimeConfigProvider(
        preferencesRepository: PreferencesRepository
    ): ModeRuntimeConfigProvider = object : ModeRuntimeConfigProvider {

        private suspend fun currentPrefs(): UserPreferences =
            preferencesRepository.userPreferencesFlow.first()

        override suspend fun currentOperatingMode(): OperatingMode =
            runCatching { OperatingMode.valueOf(currentPrefs().operatingMode.uppercase()) }
                .getOrDefault(OperatingMode.REPLY)

        override suspend fun isPersonalizedModeEnabled(): Boolean =
            currentPrefs().isPersonalizedModeEnabled

        override suspend fun registeredReminderTriggers(): List<RegisteredReminderTrigger> {
            val raw = currentPrefs().registeredReminderTriggersJson
            val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
            val list = mutableListOf<RegisteredReminderTrigger>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val kw = obj.optString("keywordOrCategory", "").trim()
                if (kw.isNotEmpty()) {
                    list += RegisteredReminderTrigger(
                        id = obj.optString("id", "trig_$i"),
                        keywordOrCategory = kw,
                        isInterruptAllowed = obj.optBoolean("isInterruptAllowed", false)
                    )
                }
            }
            return list
        }

        override suspend fun interruptionConfidenceThreshold(): Float =
            currentPrefs().conflictConfidenceFloor.coerceIn(0.75f, 0.95f)
    }

    @Provides
    @Singleton
    fun providePersonalizationPreferencesStore(
        preferencesRepository: PreferencesRepository
    ): PersonalizationPreferencesStore = object : PersonalizationPreferencesStore {
        override suspend fun readSnapshot(): PersonalizationSettingsSnapshot =
            preferencesRepository.readPersonalizationSnapshot()

        override suspend fun applyAdaptedSnapshot(snapshot: PersonalizationSettingsSnapshot) =
            preferencesRepository.applyAdaptedSnapshot(snapshot)

        override suspend fun resetToBaseline(): PersonalizationSettingsSnapshot =
            preferencesRepository.resetPersonalizationBaseline()
    }

    @Provides
    @Singleton
    fun provideBotBridgeConfigProvider(
        preferencesRepository: PreferencesRepository
    ): BotBridgeConfigProvider = object : BotBridgeConfigProvider {
        private suspend fun currentPrefs(): UserPreferences =
            preferencesRepository.userPreferencesFlow.first()

        override suspend fun isPluginEnabled(): Boolean =
            BotBridgeActionPlugin.PLUGIN_ID !in currentPrefs().disabledPluginIds

        override suspend fun bridgeBaseUrl(): String {
            val raw = currentPrefs().lanEndpointUrl.trim()
            if (raw.isBlank()) return ""
            val uri = runCatching { java.net.URI(raw) }.getOrNull() ?: return raw
            return if (uri.port == 11434) {
                raw.replace(":11434", ":${BotBridgeActionPlugin.DEFAULT_BRIDGE_PORT}")
            } else {
                raw
            }
        }

        override suspend fun ideaTargetFolder(): String =
            currentPrefs().ideaTargetFolder

        override suspend fun ideaCreationGate(): String =
            currentPrefs().ideaCreationGate
    }
}
