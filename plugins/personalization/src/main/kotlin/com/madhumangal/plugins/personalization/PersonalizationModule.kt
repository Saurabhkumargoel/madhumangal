package com.madhumangal.plugins.personalization

import com.madhumangal.core.pluginapi.MadhuPlugin
import com.madhumangal.core.pluginapi.automation.PersonalizerPlugin
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Singleton

/** Hilt module registering Personalised Mode observer & bounded tuner into the plugin kernel. */
@Module
@InstallIn(SingletonComponent::class)
abstract class PersonalizationModule {

    @Binds
    @IntoSet
    abstract fun bindPersonalizerMadhuPlugin(impl: PersonalizedBehaviorPlugin): MadhuPlugin

    @Binds
    @Singleton
    abstract fun bindPersonalizerPlugin(impl: PersonalizedBehaviorPlugin): PersonalizerPlugin
}
