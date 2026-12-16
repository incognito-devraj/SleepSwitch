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
