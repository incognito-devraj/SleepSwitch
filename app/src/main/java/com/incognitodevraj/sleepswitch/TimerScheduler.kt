package com.incognitodevraj.sleepswitch

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

object TimerScheduler {
    fun reschedule(context: Context): Boolean {
        if (!AppState.enabled(context)) return true
        if (AppState.waitingForBluetoothOn(context)) return true
        cancelAlarm(context, AppState.REMINDER)
        cancelAlarm(context, AppState.GRACE)
        val p = AppState.prefs(context)
        val generation = p.getLong(AppState.GENERATION, 0L) + 1L
        if (!p.edit().putLong(AppState.GENERATION, generation).commit()) return false
        val scheduled = schedule(context, AppState.interval(context) * 60_000L, AppState.REMINDER, generation)
        if (!scheduled) {
            disable(context)
            ReminderNotifications.showResult(context, "Reminder cycle stopped because Android no longer allows exact alarms. Allow Alarms & reminders, then start again.")
        }
        return scheduled
    }
    fun enable(context: Context): Boolean {
        val p = AppState.prefs(context)
        cancelAlarm(context, AppState.REMINDER)
        cancelAlarm(context, AppState.GRACE)
        val generation = p.getLong(AppState.GENERATION, 0L) + 1L
        if (!p.edit().putBoolean(AppState.ENABLED, true).putBoolean(AppState.WAITING_FOR_BLUETOOTH_ON, false).putLong(AppState.GENERATION, generation)
            .putString(AppState.PHASE, AppState.REMINDER).commit()) return false
        if (!AppState.alwaysActive(context) && !bluetoothEnabled(context)) {
            p.edit().putBoolean(AppState.WAITING_FOR_BLUETOOTH_ON, true).putString(AppState.PHASE, "").putLong(AppState.DEADLINE, 0L).commit()
            QuickSettingsTileService.refresh(context)
            return true
        }
        val scheduled = schedule(context, AppState.interval(context) * 60_000L, AppState.REMINDER, generation)
        if (!scheduled) disable(context)
        return scheduled
    }

    fun disable(context: Context) {
        val p = AppState.prefs(context)
        cancelAlarm(context, AppState.REMINDER)
        cancelAlarm(context, AppState.GRACE)
        p.edit().putBoolean(AppState.ENABLED, false).putBoolean(AppState.WAITING_FOR_BLUETOOTH_ON, false).putString(AppState.PHASE, "")
            .putLong(AppState.DEADLINE, 0L).putLong(AppState.GENERATION, p.getLong(AppState.GENERATION, 0L) + 1).commit()
        ReminderNotifications.cancel(context)
        QuickSettingsTileService.refresh(context)
    }

    fun pauseUntilBluetoothOn(context: Context) {
        val p = AppState.prefs(context)
        cancelAlarm(context, AppState.REMINDER)
        cancelAlarm(context, AppState.GRACE)
        p.edit().putBoolean(AppState.ENABLED, true).putBoolean(AppState.WAITING_FOR_BLUETOOTH_ON, true)
            .putString(AppState.PHASE, "").putLong(AppState.DEADLINE, 0L)
            .putLong(AppState.GENERATION, p.getLong(AppState.GENERATION, 0L) + 1L).commit()
        ReminderNotifications.cancel(context)
        QuickSettingsTileService.refresh(context)
    }

    fun schedule(context: Context, delayMs: Long, phase: String, generation: Long = AppState.prefs(context).getLong(AppState.GENERATION, 0L)): Boolean {
        val manager = context.getSystemService(AlarmManager::class.java)
        return try {
            if (Build.VERSION.SDK_INT >= 31 && !manager.canScheduleExactAlarms()) return false
            val requestedAt = System.currentTimeMillis() + delayMs
            val at = if (phase == AppState.REMINDER) {
                AppState.nextActiveReminderTime(context, requestedAt)
            } else requestedAt
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pendingIntent(context, phase, generation))
            if (!AppState.prefs(context).edit().putString(AppState.PHASE, phase).putLong(AppState.DEADLINE, at).commit()) {
                cancelAlarm(context, phase)
                return false
            }
            true
        } catch (_: SecurityException) { false }
    }

    fun cancelAlarm(context: Context, phase: String) {
        context.getSystemService(AlarmManager::class.java).cancel(pendingIntent(context, phase, 0L))
    }

    private fun pendingIntent(context: Context, phase: String, generation: Long) = PendingIntent.getBroadcast(
        context, if (phase == AppState.GRACE) 42 else 41,
        Intent(context, ReminderAlarmReceiver::class.java).setAction("${context.packageName}.$phase")
            .putExtra(AppState.GENERATION, generation),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun bluetoothEnabled(context: Context): Boolean = runCatching {
        val adapter = context.getSystemService(android.bluetooth.BluetoothManager::class.java).adapter
        adapter?.isEnabled == true
    }.getOrDefault(false)
}
