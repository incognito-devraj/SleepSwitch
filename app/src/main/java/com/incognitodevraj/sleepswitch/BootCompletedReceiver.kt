package com.incognitodevraj.sleepswitch

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val prefs = AppState.prefs(context)
        val active = prefs.getBoolean(AppState.TIMER_ACTIVE, false)
        AppState.append(context, "${intent.action} received; saved timer active=$active")
        if (active && prefs.getBoolean(AppState.ENABLED, true)) {
            val delay = if (intent.action == Intent.ACTION_BOOT_COMPLETED) AppState.durationMinutes(context) * 60_000L
            else (prefs.getLong(AppState.SCHEDULED_AT, 0L) - System.currentTimeMillis()).coerceAtLeast(1_000L)
            if (TimerScheduler.schedule(context, delay, if (intent.action == Intent.ACTION_BOOT_COMPLETED) "Reboot recovery" else "Update recovery")) {
                runCatching { MonitoringService.refresh(context) }
                    .onFailure { AppState.append(context, "Monitoring service restore failed: ${it.javaClass.simpleName}") }
                OverlayController.show(context)
            }
        }
    }
}
