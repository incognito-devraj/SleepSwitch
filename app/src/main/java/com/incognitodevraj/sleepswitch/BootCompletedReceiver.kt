package com.incognitodevraj.sleepswitch

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (!AppState.enabled(context)) return
        val phase = AppState.prefs(context).getString(AppState.PHASE, AppState.REMINDER).orEmpty()
        val remaining = (AppState.prefs(context).getLong(AppState.DEADLINE, 0L) - System.currentTimeMillis()).coerceAtLeast(1_000L)
        val delay = if (intent.action == Intent.ACTION_BOOT_COMPLETED) AppState.interval(context) * 60_000L else remaining
        if (!TimerScheduler.schedule(context, delay, if (phase == AppState.GRACE) AppState.REMINDER else phase)) TimerScheduler.disable(context)
        QuickSettingsTileService.refresh(context)
    }
}
