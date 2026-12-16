package com.incognitodevraj.sleepswitch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper

class MonitoringService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            if (!AppState.isEnabled(this@MonitoringService)) { stopSelf(); return }
            startForeground(NOTIFICATION_ID, notification(this@MonitoringService))
            OverlayController.update(this@MonitoringService)
            handler.postDelayed(this, 30_000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(NOTIFICATION_ID, notification(this))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            TimerScheduler.cancel(this)
            stopSelf()
            return START_NOT_STICKY
        }
        if (!AppState.isEnabled(this)) { stopSelf(); return START_NOT_STICKY }
        handler.removeCallbacks(ticker)
        ticker.run()
        return START_STICKY
    }

    override fun onDestroy() { handler.removeCallbacks(ticker); super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "SleepSwitch monitoring", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Shows the inactivity countdown while SleepSwitch is enabled"
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "sleepswitch_monitoring"
        const val ACTION_CANCEL = "com.incognitodevraj.sleepswitch.CANCEL"
        private const val NOTIFICATION_ID = 4101

        fun refresh(context: Context) {
            if (!AppState.isEnabled(context)) return
            if (!AppState.prefs(context).getBoolean(AppState.NOTIFICATIONS_ENABLED, true)) {
                context.stopService(Intent(context, MonitoringService::class.java))
                OverlayController.update(context)
                return
            }
            val intent = Intent(context, MonitoringService::class.java)
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent) else context.startService(intent)
        }

        private fun notification(context: Context): Notification {
            val prefs = AppState.prefs(context)
            val scheduledAt = prefs.getLong(AppState.SCHEDULED_AT, 0L)
            val seconds = ((scheduledAt - System.currentTimeMillis()).coerceAtLeast(0L) + 999L) / 1000L
            val countdown = "%02d:%02d".format(seconds / 60, seconds % 60)
            val openIntent = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val cancelIntent = PendingIntent.getService(
                context, 1, Intent(context, MonitoringService::class.java).setAction(ACTION_CANCEL),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, CHANNEL_ID) else @Suppress("DEPRECATION") Notification.Builder(context)
            return builder.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("SleepSwitch active")
                .setContentText("Inactivity countdown · $countdown")
                .setContentIntent(openIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .addAction(Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(context, android.R.drawable.ic_menu_close_clear_cancel), "Cancel", cancelIntent).build())
                .build()
        }
    }
}
