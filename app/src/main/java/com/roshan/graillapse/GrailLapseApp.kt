package com.roshan.graillapse

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class GrailLapseApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return

            val captureChannel = NotificationChannel(
                CHANNEL_CAPTURE,
                getString(R.string.notification_channel_capture),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows live shot progress during Holy Grail timelapse capture."
                setShowBadge(false)
            }

            val exportChannel = NotificationChannel(
                CHANNEL_EXPORT,
                getString(R.string.notification_channel_export),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows 60fps MP4 encoding progress."
                setShowBadge(false)
            }

            manager.createNotificationChannel(captureChannel)
            manager.createNotificationChannel(exportChannel)
        }
    }

    companion object {
        const val CHANNEL_CAPTURE = "graillapse_capture"
        const val CHANNEL_EXPORT = "graillapse_export"
    }
}
