package com.madhumangal.plugins.action.botbridge

import com.madhumangal.core.pluginapi.MadhuPlugin
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Hilt multibinding module registering BotBridgeActionPlugin into PluginRegistry. */
@Module
@InstallIn(SingletonComponent::class)
abstract class BotBridgeModule {

    @Binds
    @IntoSet
    abstract fun bindMadhuPlugin(impl: BotBridgeActionPlugin): MadhuPlugin
}
