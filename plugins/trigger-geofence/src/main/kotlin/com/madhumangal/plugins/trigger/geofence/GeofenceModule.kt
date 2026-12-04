package com.madhumangal.plugins.trigger.geofence

import com.madhumangal.core.pluginapi.MadhuPlugin
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Hilt multibinding module registering GeofenceTriggerPlugin into PluginRegistry. */
@Module
@InstallIn(SingletonComponent::class)
abstract class GeofenceModule {

    @Binds
    @IntoSet
    abstract fun bindMadhuPlugin(impl: GeofenceTriggerPlugin): MadhuPlugin
}
