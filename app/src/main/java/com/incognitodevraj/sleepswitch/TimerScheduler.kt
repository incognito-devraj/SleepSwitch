package com.incognitodevraj.sleepswitch

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock

object TimerScheduler {
    fun schedule(context: Context, delayMs: Long, reason: String): Boolean {
        val prefs = context.getSharedPreferences(AppState.PREFERENCES, Context.MODE_PRIVATE)
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val scheduledAt = System.currentTimeMillis() + delayMs
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                throw SecurityException("Exact alarm access is not granted")
            }
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + delayMs,
                pendingIntent(context)
            )
            prefs.edit().putBoolean(AppState.TIMER_ACTIVE, true).putLong(AppState.SCHEDULED_AT, scheduledAt).apply()
            AppState.append(context, "$reason scheduled for ${AppState.time(scheduledAt)}")
            true
        } catch (error: SecurityException) {
            prefs.edit().putLong(AppState.SCHEDULED_AT, 0L).apply()
            AppState.append(context, "$reason scheduling failed: ${error.message}")
            false
        }
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(pendingIntent(context))
        context.getSharedPreferences(AppState.PREFERENCES, Context.MODE_PRIVATE).edit()
            .putBoolean(AppState.TIMER_ACTIVE, false).putLong(AppState.SCHEDULED_AT, 0L).apply()
        AppState.append(context, "Scheduled shutdown manually cancelled")
    }

    private fun pendingIntent(context: Context) = PendingIntent.getBroadcast(
        context, 2, Intent(context, BluetoothShutdownAlarmReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}
