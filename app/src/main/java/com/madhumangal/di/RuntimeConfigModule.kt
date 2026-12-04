package com.madhumangal.di

import android.content.Context
import com.madhumangal.MadhumangalApplication
import com.madhumangal.ai.GeminiApiService
import com.madhumangal.core.pluginapi.llm.LlmRoute
import com.madhumangal.core.pluginapi.llm.LlmRuntimeConfigProvider
import com.madhumangal.core.pluginapi.security.CredentialVault
import com.madhumangal.core.pluginapi.voice.VoiceRuntimeConfigProvider
import com.madhumangal.data.PreferencesRepository
import com.madhumangal.data.UserPreferences
import com.madhumangal.util.AppStorageManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import javax.inject.Singleton

/** Hilt bindings supplying VoiceRuntimeConfigProvider and LlmRuntimeConfigProvider from PreferencesRepository. */
@Module
@InstallIn(SingletonComponent::class)
object RuntimeConfigModule {

    @Provides
    @Singleton
    fun providePreferencesRepository(
        @ApplicationContext context: Context,
        credentialVault: CredentialVault
    ): PreferencesRepository {
        val app = context.applicationContext as? MadhumangalApplication
        return app?.preferencesRepository ?: PreferencesRepository(context, credentialVault)
    }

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
}
