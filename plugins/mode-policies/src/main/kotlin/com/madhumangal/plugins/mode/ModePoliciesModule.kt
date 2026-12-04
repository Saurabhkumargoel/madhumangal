package com.madhumangal.plugins.mode

import com.madhumangal.core.pluginapi.MadhuPlugin
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Singleton

/** Hilt multibinding registrations for the 3 operating modes and background batch coordinator. */
@Module
@InstallIn(SingletonComponent::class)
abstract class ModePoliciesModule {

    @Binds
    @IntoSet
    abstract fun bindInterruptModePolicy(impl: InterruptModePolicy): MadhuPlugin

    @Binds
    @IntoSet
    abstract fun bindReplyModePolicy(impl: ReplyModePolicy): MadhuPlugin

    @Binds
    @IntoSet
    abstract fun bindRecordModePolicy(impl: RecordModePolicy): MadhuPlugin

    @Binds
    @Singleton
    abstract fun bindModeBackgroundDispatcher(impl: ModeBackgroundCoordinator): ModeBackgroundDispatcher
}
