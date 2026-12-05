package com.madhumangal.plugins.voiceinterrupter

import com.madhumangal.core.pluginapi.MadhuPlugin
import com.madhumangal.core.pluginapi.stt.SpeakerIdentityOperations
import dagger.Binds
import dagger.BindsOptionalOf
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class VoiceInterrupterModule {

    @Binds
    @IntoSet
    abstract fun bindVoiceInterrupterPlugin(impl: DynamicVoiceInterrupterPlugin): MadhuPlugin

    @BindsOptionalOf
    abstract fun bindSpeakerIdentityOperations(): SpeakerIdentityOperations
}
