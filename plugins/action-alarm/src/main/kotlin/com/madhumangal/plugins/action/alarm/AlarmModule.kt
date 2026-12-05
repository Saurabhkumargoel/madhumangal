package com.madhumangal.plugins.action.alarm

import com.madhumangal.core.pluginapi.MadhuPlugin
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Hilt multibinding module registering AlarmActionPlugin into PluginRegistry. */
@Module
@InstallIn(SingletonComponent::class)
abstract class AlarmModule {

    @Binds
    @IntoSet
    abstract fun bindMadhuPlugin(impl: AlarmActionPlugin): MadhuPlugin
}
