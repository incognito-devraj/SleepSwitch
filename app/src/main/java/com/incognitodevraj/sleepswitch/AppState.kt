package com.incognitodevraj.sleepswitch

import android.bluetooth.BluetoothAdapter
import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppState {
    const val PREFERENCES = "sleepswitch"
    const val TIMER_ACTIVE = "timer_active"
    const val SCHEDULED_AT = "scheduled_at"
    const val DURATION_MINUTES = "duration_minutes"
    const val EVENT_LOG = "event_log"
    const val ENABLED = "enabled"
    const val BLUETOOTH_SHUTDOWN = "bluetooth_shutdown"
    const val LOCK_ON_IDLE = "lock_on_idle"
    const val OVERLAY_ENABLED = "overlay_enabled"
    const val NOTIFICATIONS_ENABLED = "notifications_enabled"
    const val CUSTOM_DURATION_MINUTES = "custom_duration_minutes"
    const val LAST_INTERACTION = "last_interaction"

    fun prefs(context: Context) = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    fun durationMinutes(context: Context): Long {
        val p = prefs(context)
        return if (p.getLong(DURATION_MINUTES, 30L) == -1L)
            p.getLong(CUSTOM_DURATION_MINUTES, 30L).coerceIn(1L, 1440L)
        else p.getLong(DURATION_MINUTES, 30L).coerceIn(2L, 60L)
    }

    fun isEnabled(context: Context) = prefs(context).getBoolean(ENABLED, false)

    fun stateName(state: Int) = when (state) {
        BluetoothAdapter.STATE_OFF -> "OFF"
        BluetoothAdapter.STATE_TURNING_OFF -> "TURNING OFF"
        BluetoothAdapter.STATE_ON -> "ON"
        BluetoothAdapter.STATE_TURNING_ON -> "TURNING ON"
        else -> "UNKNOWN"
    }

    @Synchronized
    fun append(context: Context, message: String) {
        val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val previous = prefs.getString(EVENT_LOG, "").orEmpty()
        val lines = (previous.lines().filter(String::isNotBlank) + "${time(System.currentTimeMillis())}  $message")
            .takeLast(20)
        prefs.edit().putString(EVENT_LOG, lines.joinToString("\n")).apply()
    }

    fun time(timestamp: Long) = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestamp))
}
