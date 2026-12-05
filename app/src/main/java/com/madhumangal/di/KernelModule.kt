package com.madhumangal.di

import com.madhumangal.core.kernel.DefaultEventBus
import com.madhumangal.core.kernel.PluginRegistry
import com.madhumangal.core.pluginapi.MadhuPlugin
import com.madhumangal.core.pluginapi.events.EventBus
import com.madhumangal.core.pluginapi.stt.SpeakerIdentityOperations
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import javax.inject.Singleton

/** Hilt EntryPoint exposing cross-plugin speaker identity operations to UI ViewModels. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface AppPluginEntryPoint {
    fun speakerIdentityOperations(): SpeakerIdentityOperations
}

/** Hilt module connecting pure-JVM kernel abstractions to plugin multibindings. */
@Module
@InstallIn(SingletonComponent::class)
abstract class KernelModule {

    @Multibinds
    abstract fun bindMadhuPlugins(): Set<@JvmSuppressWildcards MadhuPlugin>

    @Binds
    @Singleton
    abstract fun bindEventBus(impl: DefaultEventBus): EventBus

    companion object {
        @Provides
        @Singleton
        fun provideDefaultEventBus(): DefaultEventBus = DefaultEventBus()

        @Provides
        @Singleton
        fun providePluginRegistry(
            plugins: Set<@JvmSuppressWildcards MadhuPlugin>
        ): PluginRegistry = PluginRegistry(plugins)
    }
}
