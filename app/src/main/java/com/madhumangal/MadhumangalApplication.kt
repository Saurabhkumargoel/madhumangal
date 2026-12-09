package com.madhumangal

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.madhumangal.audio.VoiceAssistantManager
import com.madhumangal.core.database.askcache.AskCacheRepository
import com.madhumangal.core.kernel.PluginRegistry
import com.madhumangal.core.pluginapi.events.EventBus
import com.madhumangal.core.pluginapi.security.CredentialVault
import com.madhumangal.data.AppDatabase
import com.madhumangal.data.PreferencesRepository
import com.madhumangal.plugins.telemetry.OptInTelemetryPlugin
import com.madhumangal.stt.TranscriptionManager
import com.madhumangal.util.AppLogger
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class MadhumangalApplication : Application() {

    @Inject lateinit var pluginRegistry: PluginRegistry
    @Inject lateinit var eventBus: EventBus
    @Inject lateinit var credentialVault: CredentialVault
    @Inject lateinit var preferencesRepository: PreferencesRepository
    @Inject lateinit var askCacheRepository: AskCacheRepository

    val database: AppDatabase by lazy { AppDatabase.getDatabase(this) }
    val voiceAssistantManager: VoiceAssistantManager by lazy {
        VoiceAssistantManager(this, preferencesRepository)
    }
    val transcriptionManager: TranscriptionManager by lazy {
        TranscriptionManager(
            context = this,
            audioSegmentDao = database.audioSegmentDao(),
            transcriptionDao = database.transcriptionDao(),
            noteTaskDao = database.noteTaskDao(),
            pluginRegistryProvider = { pluginRegistry },
            transcriptUtteranceDao = database.transcriptUtteranceDao(),
            speakerProfileDao = database.speakerProfileDao()
        )
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        AppLogger.init(this)

        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                AppLogger.e("CRASH", "FATAL UNCAUGHT CRASH on thread '${thread.name}': ${throwable.message}", throwable)
                val telemetry = pluginRegistry.findById(OptInTelemetryPlugin.PLUGIN_ID) as? OptInTelemetryPlugin
                if (telemetry != null) {
                    val runtime = Runtime.getRuntime()
                    val freeRamMb = (runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory())) / (1024L * 1024L)
                    val freeDiskMb = filesDir.usableSpace / (1024L * 1024L)
                    telemetry.recordCrashDiagnostic(
                        throwable = throwable,
                        appVersion = BuildConfig.VERSION_NAME,
                        apiLevel = Build.VERSION.SDK_INT,
                        cpuAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty(),
                        freeRamMb = freeRamMb,
                        freeDiskMb = freeDiskMb
                    )
                }
            } catch (_: Exception) {}
            defaultHandler?.uncaughtException(thread, throwable)
        }

        createNotificationChannel()
        com.madhumangal.audio.AudioRecordingService.cancelRemnantNotification(this)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "Continuous Recorder Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Notification for continuous background audio recording service"
                setShowBadge(false)
            }
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val NOTIFICATION_CHANNEL_ID = "madhumangal_service_channel"
        lateinit var instance: MadhumangalApplication
            private set
    }
}
