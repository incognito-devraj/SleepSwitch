package com.incognitodevraj.sleepswitch

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val prefs = context.getSharedPreferences(AppState.PREFERENCES, Context.MODE_PRIVATE)
        val active = prefs.getBoolean(AppState.TIMER_ACTIVE, false)
        AppState.append(context, "BOOT_COMPLETED received; saved timer active=$active")
        if (active) {
            val minutes = prefs.getLong(AppState.DURATION_MINUTES, 2L)
            TimerScheduler.schedule(context, minutes * 60_000L, "Reboot recovery")
        }
    }
}
