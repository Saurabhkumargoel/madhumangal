package com.madhumangal.di

import com.madhumangal.cache.AskCachePlugin
import com.madhumangal.core.pluginapi.MadhuPlugin
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class AskCacheModule {

    @Binds
    @IntoSet
    abstract fun bindAskCachePlugin(impl: AskCachePlugin): MadhuPlugin
}
