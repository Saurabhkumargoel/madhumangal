package com.madhumangal.plugins.llm.lan

import com.madhumangal.core.pluginapi.MadhuPlugin
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Hilt multibinding module registering LanSpoolerLlmPlugin into PluginRegistry. */
@Module
@InstallIn(SingletonComponent::class)
abstract class LanSpoolerModule {

    @Binds
    @IntoSet
    abstract fun bindMadhuPlugin(impl: LanSpoolerLlmPlugin): MadhuPlugin
}
