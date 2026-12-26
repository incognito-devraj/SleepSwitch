package com.incognitodevraj.sleepswitch

import android.content.Context
import java.util.Calendar

object AppState {
    const val PREFS = "sleepswitch"
    const val ENABLED = "enabled"
    const val WAITING_FOR_BLUETOOTH_ON = "waiting_for_bluetooth_on"
    const val OPERATING_MODE = "operating_mode"
    const val MODE_BLUETOOTH = "bluetooth_dependent"
    const val MODE_ALWAYS = "always_active"
    const val LOCK_ON_EXPIRY = "lock_on_expiry"
    const val INTERVAL_MINUTES = "interval_minutes"
    const val ALL_DAY = "all_day"
    const val ACTIVE_START_MINUTE = "active_start_minute"
    const val ACTIVE_END_MINUTE = "active_end_minute"
    const val GRACE_SECONDS = "grace_seconds"
    const val PHASE = "phase"
    const val GENERATION = "generation"
    const val DEADLINE = "deadline"
    const val SETUP_COMPLETE = "setup_complete"
    const val SETUP_FLOW_VERSION = "setup_flow_version"
    const val NOTIFICATION_PERMISSION_REQUESTED = "notification_permission_requested"
    const val REMINDER = "reminder"
    const val GRACE = "grace"

    fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun enabled(context: Context) = prefs(context).getBoolean(ENABLED, false)
    fun waitingForBluetoothOn(context: Context) = prefs(context).getBoolean(WAITING_FOR_BLUETOOTH_ON, false)
    fun operatingMode(context: Context) = prefs(context).getString(OPERATING_MODE, MODE_BLUETOOTH) ?: MODE_BLUETOOTH
    fun alwaysActive(context: Context) = operatingMode(context) == MODE_ALWAYS
    fun interval(context: Context) = prefs(context).getInt(INTERVAL_MINUTES, 30).coerceIn(1, 180)
    fun grace(context: Context) = prefs(context).getInt(GRACE_SECONDS, 30).coerceIn(10, 120)
    fun allDay(context: Context) = prefs(context).getBoolean(ALL_DAY, false)
    fun activeStartMinute(context: Context) = prefs(context).getInt(ACTIVE_START_MINUTE, 22 * 60).coerceIn(0, 1439)
    fun activeEndMinute(context: Context) = prefs(context).getInt(ACTIVE_END_MINUTE, 7 * 60).coerceIn(0, 1439)

    fun isWithinActiveHours(context: Context, timeMillis: Long): Boolean {
        if (allDay(context)) return true
        val minute = Calendar.getInstance().apply { timeInMillis = timeMillis }
            .let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }
        val start = activeStartMinute(context)
        val end = activeEndMinute(context)
        if (start == end) return true
        return if (start < end) minute in start until end else minute >= start || minute < end
    }

    fun nextActiveReminderTime(context: Context, requestedTime: Long): Long {
        if (allDay(context) || isWithinActiveHours(context, requestedTime)) return requestedTime
        val start = activeStartMinute(context)
        val end = activeEndMinute(context)
        if (start == end) return requestedTime
        val calendar = Calendar.getInstance().apply { timeInMillis = requestedTime }
        val minute = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
        if (start < end && minute >= end) calendar.add(Calendar.DAY_OF_YEAR, 1)
        calendar.set(Calendar.HOUR_OF_DAY, start / 60)
        calendar.set(Calendar.MINUTE, start % 60)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }
}
