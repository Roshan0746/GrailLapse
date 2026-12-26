package com.roshan.graillapse.engine

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.roshan.graillapse.GrailLapseApp
import com.roshan.graillapse.MainActivity

/**
 * Kill-proof ForegroundService (camera|dataSync) with auto-renewing PARTIAL_WAKE_LOCK
 * so multi-hour sunset/astro timelapses keep running even if the screen dims, locks,
 * or the user swipes the app away from Recents.
 */
class LapseForegroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                isRunning = false
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE -> {
                renewWakeLock()
                isRunning = true
                val shots = intent.getIntExtra(EXTRA_SHOTS, 0)
                val target = intent.getIntExtra(EXTRA_TARGET, 0)
                val shutter = intent.getStringExtra(EXTRA_SHUTTER) ?: "--"
                val iso = intent.getIntExtra(EXTRA_ISO, 0)
                val notification = buildNotification(this, shots, target, shutter, iso)
                startForegroundTyped(notification)
            }
            else -> {
                renewWakeLock()
                isRunning = true
                val notification = buildNotification(this, 0, 0, "--", 0)
                startForegroundTyped(notification)
            }
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep foreground service alive during active capture if swiped from Recents
        renewWakeLock()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        isRunning = false
        releaseWakeLock()
        super.onDestroy()
    }

    private fun startForegroundTyped(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun renewWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val wl = wakeLock ?: pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GrailLapse::CaptureWakeLock").apply {
            setReferenceCounted(false)
            wakeLock = this
        }
        runCatching {
            // Re-acquire with fresh 6-hour rolling window on every shot update
            wl.acquire(6 * 60 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    companion object {
        private const val NOTIFICATION_ID = 4107
        private const val ACTION_START = "com.roshan.graillapse.ACTION_START"
        private const val ACTION_UPDATE = "com.roshan.graillapse.ACTION_UPDATE"
        private const val ACTION_STOP = "com.roshan.graillapse.ACTION_STOP"
        private const val EXTRA_SHOTS = "extra_shots"
        private const val EXTRA_TARGET = "extra_target"
        private const val EXTRA_SHUTTER = "extra_shutter"
        private const val EXTRA_ISO = "extra_iso"

        @Volatile
        private var isRunning: Boolean = false

        private fun buildNotification(
            context: Context,
            shots: Int,
            target: Int,
            shutter: String,
            iso: Int
        ): Notification {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pi = PendingIntent.getActivity(
                context,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val progressText = if (target > 0) "$shots / $target shots" else "$shots shots"
            val content = if (iso > 0) "$progressText  •  $shutter  •  ISO $iso" else "Preparing Holy Grail lock..."

            return NotificationCompat.Builder(context, GrailLapseApp.CHANNEL_CAPTURE)
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle("GrailLapse Recording (BG Safe)")
                .setContentText(content)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .setProgress(if (target > 0) target else 0, if (target > 0) shots else 0, target == 0)
                .setContentIntent(pi)
                .build()
        }

        fun isIgnoringBatteryOptimizations(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            return pm.isIgnoringBatteryOptimizations(context.packageName)
        }

        fun requestIgnoreBatteryOptimizations(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
            if (isIgnoringBatteryOptimizations(context)) return
            runCatching {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        }

        fun start(context: Context) {
            val intent = Intent(context, LapseForegroundService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        /**
         * Updates the ongoing capture notification directly via NotificationManagerCompat.notify()
         * so Android 14–16 never throws IllegalStateException from background startService().
         */
        fun update(context: Context, shots: Int, target: Int, shutter: String, iso: Int) {
            if (!isRunning) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            runCatching {
                val notification = buildNotification(context, shots, target, shutter, iso)
                NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            }
        }

        fun stop(context: Context) {
            isRunning = false
            val intent = Intent(context, LapseForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.stopService(intent) }
        }

        fun readBatteryPercent(context: Context): Int {
            val status = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                ?: return 100
            val level = status.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = status.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level < 0 || scale <= 0) return 100
            return ((level * 100f) / scale).toInt().coerceIn(0, 100)
        }

        fun isCharging(context: Context): Boolean {
            val status = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                ?: return false
            val st = status.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            return st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
        }

        fun readBatteryTempC(context: Context): Float {
            val status = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                ?: return 0f
            val tenths = status.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
            return if (tenths > 0) tenths / 10f else 0f
        }
    }
}
