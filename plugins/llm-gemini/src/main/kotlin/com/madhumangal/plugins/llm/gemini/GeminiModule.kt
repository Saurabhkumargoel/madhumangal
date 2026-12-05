package com.madhumangal.plugins.llm.gemini

import com.madhumangal.core.pluginapi.MadhuPlugin
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Hilt multibinding module registering GeminiLlmPlugin into PluginRegistry. */
@Module
@InstallIn(SingletonComponent::class)
abstract class GeminiModule {

    @Binds
    @IntoSet
    abstract fun bindMadhuPlugin(impl: GeminiLlmPlugin): MadhuPlugin
}
