package com.madhumangal.plugins.diarization.sherpa

import com.madhumangal.core.pluginapi.MadhuPlugin
import com.madhumangal.core.pluginapi.stt.SpeakerIdentityOperations
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Singleton

/** Hilt module registering [SherpaDiarizationPlugin] and [SpeakerIdentityManager] into the kernel. */
@Module
@InstallIn(SingletonComponent::class)
abstract class DiarizationModule {

    @Binds
    @IntoSet
    abstract fun bindSherpaDiarizationPlugin(impl: SherpaDiarizationPlugin): MadhuPlugin

    @Binds
    @Singleton
    abstract fun bindSpeakerIdentityOperations(impl: SpeakerIdentityManager): SpeakerIdentityOperations

    companion object {
        @Provides
        @Singleton
        fun provideSpeakerEmbeddingExtractor(): SpeakerEmbeddingExtractor =
            UnavailableSpeakerEmbeddingExtractor()
    }
}
