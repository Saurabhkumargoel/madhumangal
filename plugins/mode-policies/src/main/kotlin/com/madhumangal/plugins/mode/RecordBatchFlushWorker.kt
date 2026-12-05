package com.madhumangal.plugins.mode

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.madhumangal.core.pluginapi.events.EventBus
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/** Hilt EntryPoint exposing ModeEngine, EventBus, and batch dispatcher to Android hosts/Workers. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface ModeEngineEntryPoint {
    fun modeEngine(): ModeEngine
    fun backgroundDispatcher(): ModeBackgroundDispatcher
    fun eventBus(): EventBus
}

/** WorkManager batch worker processing deferred RECORD-mode segments when on Wi-Fi & charging. */
class RecordBatchFlushWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            ModeEngineEntryPoint::class.java
        )
        return runCatching {
            entryPoint.backgroundDispatcher().processRecordBatchNow()
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }
}
