package com.incognitodevraj.sleepswitch

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            BluetoothAdapter.ACTION_STATE_CHANGED -> handleBluetoothChange(context, intent)
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> restoreCycle(context, intent)
        }
    }

    private fun handleBluetoothChange(context: Context, intent: Intent) {
        when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
            BluetoothAdapter.STATE_OFF -> {
                if (AppState.enabled(context) && !AppState.waitingForBluetoothOn(context)) {
                    TimerScheduler.pauseUntilBluetoothOn(context)
                    ReminderNotifications.showResult(
                        context,
                        "Bluetooth is off. Reminder checks are paused until Bluetooth is turned on again."
                    )
                }
            }
            BluetoothAdapter.STATE_ON -> {
                if (AppState.enabled(context) && AppState.waitingForBluetoothOn(context)) {
                    if (TimerScheduler.enable(context)) {
                        ReminderNotifications.showResult(context, "Bluetooth is on again. Reminder checks have resumed.")
                    } else {
                        ReminderNotifications.showResult(context, "Reminder checks could not resume. Allow exact alarms in system settings.")
                    }
                }
            }
        }
    }

    private fun restoreCycle(context: Context, intent: Intent) {
        val appUpdated = intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        if (appUpdated) ReminderNotifications.cancel(context)
        if (!AppState.enabled(context) || AppState.waitingForBluetoothOn(context)) return
        val prefs = AppState.prefs(context)
        val phase = prefs.getString(AppState.PHASE, AppState.REMINDER).orEmpty()
        val remaining = (prefs.getLong(AppState.DEADLINE, 0L) - System.currentTimeMillis()).coerceAtLeast(1_000L)
        val delay = if (appUpdated) remaining else AppState.interval(context) * 60_000L
        val restorePhase = if (!appUpdated && phase == AppState.GRACE) AppState.REMINDER else phase
        if (appUpdated && phase == AppState.GRACE) {
            ReminderNotifications.showPrompt(context, prefs.getLong(AppState.GENERATION, 0L))
        }
        if (!TimerScheduler.schedule(context, delay, restorePhase)) {
            TimerScheduler.disable(context)
        }
        QuickSettingsTileService.refresh(context)
    }
}
