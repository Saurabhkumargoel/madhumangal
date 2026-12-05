package com.madhumangal.audio

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import com.madhumangal.MadhumangalApplication
import com.madhumangal.MainActivity
import com.madhumangal.R

/**
 * Notification builder and foreground/remnant notification lifecycle helper
 * for [AudioRecordingService].
 */
object AudioServiceNotificationHelper {

    fun buildRecordingNotification(
        context: Context,
        bufferLengthSeconds: Int,
        sampleRate: Int
    ): Notification {
        val notificationIntent = Intent(context, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            notificationIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = AudioRecordingService.ACTION_NOTIFICATION_STOP
        }
        val stopPendingIntent = PendingIntent.getBroadcast(
            context,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(context, MadhumangalApplication.NOTIFICATION_CHANNEL_ID)
            .setContentTitle("Madhumangal: Recording Live")
            .setContentText("Listening continuously (${bufferLengthSeconds}s chunks, ${sampleRate}Hz)")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(pendingIntent)
            .addAction(android.R.drawable.ic_media_pause, "Stop Recording", stopPendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    fun tryStartForegroundCompat(
        service: Service,
        notificationId: Int,
        notification: Notification
    ): Boolean = runCatching {
        startForegroundCompat(service, notificationId, notification)
        true
    }.getOrDefault(false)

    fun startForegroundCompat(
        service: Service,
        notificationId: Int,
        notification: Notification
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            service.startForeground(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            service.startForeground(notificationId, notification)
        }
    }

    fun stopForegroundAndCancel(service: Service, notificationId: Int) {
        try {
            service.stopForeground(Service.STOP_FOREGROUND_REMOVE)
            cancelRemnantNotification(service, notificationId)
        } catch (_: Exception) {
        }
    }

    fun cancelRemnantNotification(
        context: Context,
        notificationId: Int = AudioRecordingService.NOTIFICATION_ID
    ) {
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(notificationId)
        } catch (_: Exception) {
        }
    }
}
