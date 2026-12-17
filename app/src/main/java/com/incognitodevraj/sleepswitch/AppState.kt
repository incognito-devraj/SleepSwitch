package com.incognitodevraj.sleepswitch

import android.content.Context

object AppState {
    const val PREFS = "sleepswitch"
    const val ENABLED = "enabled"
    const val WAITING_FOR_BLUETOOTH_ON = "waiting_for_bluetooth_on"
    const val INTERVAL_MINUTES = "interval_minutes"
    const val GRACE_SECONDS = "grace_seconds"
    const val PHASE = "phase"
    const val GENERATION = "generation"
    const val DEADLINE = "deadline"
    const val REMINDER = "reminder"
    const val GRACE = "grace"

    fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun enabled(context: Context) = prefs(context).getBoolean(ENABLED, false)
    fun waitingForBluetoothOn(context: Context) = prefs(context).getBoolean(WAITING_FOR_BLUETOOTH_ON, false)
    fun interval(context: Context) = prefs(context).getInt(INTERVAL_MINUTES, 15).coerceIn(1, 180)
    fun grace(context: Context) = prefs(context).getInt(GRACE_SECONDS, 30).coerceIn(10, 120)
}
