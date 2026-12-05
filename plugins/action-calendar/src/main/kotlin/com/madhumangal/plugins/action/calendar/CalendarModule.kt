package com.madhumangal.plugins.action.calendar

import com.madhumangal.core.pluginapi.MadhuPlugin
import com.madhumangal.core.pluginapi.automation.CalendarConflictProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Hilt multibinding module registering CalendarActionPlugin as both MadhuPlugin and CalendarConflictProvider. */
@Module
@InstallIn(SingletonComponent::class)
abstract class CalendarModule {

    @Binds
    @IntoSet
    abstract fun bindMadhuPlugin(impl: CalendarActionPlugin): MadhuPlugin

    @Binds
    abstract fun bindCalendarConflictProvider(impl: CalendarActionPlugin): CalendarConflictProvider
}
