package com.example.podsdroid

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/**
 * Keeps PodsDroid's AAP control channel alive while the phone is locked or in the
 * background (e.g. while listening to Spotify/Apple Music), so Conversation Awareness,
 * automatic ear-detection play/pause, and live battery updates continue uninterrupted.
 */
class PodsMonitorService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val title = intent?.getStringExtra(EXTRA_TITLE) ?: "PodsDroid active"
        val text = intent?.getStringExtra(EXTRA_TEXT) ?: "Monitoring AirPods in background"
        val notification = buildNotification(title, text)

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isRunning = true
        } catch (_: Throwable) {
            isRunning = false
            // Gracefully stop if OS refuses foreground start (e.g. missing BT runtime permission).
            stopSelf()
            return START_NOT_STICKY
        }

        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        super.onDestroy()
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "AirPods Live Monitoring",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Keeps Conversation Awareness, auto play/pause, and battery active when locked."
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(title: String, text: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openPi)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "podsdroid_monitor"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_STOP = "com.podsdroid.app.STOP_MONITOR"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_TEXT = "text"
        @Volatile private var isRunning = false

        private fun buildNotificationStatic(context: Context, title: String, text: String): Notification {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPi = PendingIntent.getActivity(
                context,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            return Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(openPi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build()
        }

        fun startOrUpdate(context: Context, title: String, text: String) {
            // If already running in foreground, update the notification directly instead of
            // calling startForegroundService() repeatedly from background/locked state.
            if (isRunning) {
                val nm = context.getSystemService(NotificationManager::class.java)
                if (nm != null) {
                    runCatching {
                        nm.notify(NOTIFICATION_ID, buildNotificationStatic(context, title, text))
                    }
                    return
                }
            }
            val intent = Intent(context, PodsMonitorService::class.java).apply {
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_TEXT, text)
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            isRunning = false
            runCatching {
                context.stopService(Intent(context, PodsMonitorService::class.java))
            }
        }
    }
}
