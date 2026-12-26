package com.incognitodevraj.sleepswitch

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            BluetoothAdapter.ACTION_STATE_CHANGED -> handleBluetoothChange(context, intent)
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> restoreCycle(context, intent)
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED" -> handleExactAlarmAccess(context)
        }
    }

    private fun handleExactAlarmAccess(context: Context) {
        if (Build.VERSION.SDK_INT < 31 || !AppState.enabled(context) || AppState.waitingForBluetoothOn(context)) return
        if (context.getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms()) {
            if (TimerScheduler.reschedule(context)) {
                ReminderNotifications.showResult(context, "Exact alarm access restored. Reminder checks have resumed.")
            }
        }
    }

    private fun handleBluetoothChange(context: Context, intent: Intent) {
        when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
            BluetoothAdapter.STATE_OFF -> {
                if (AppState.enabled(context) && !AppState.alwaysActive(context) && !AppState.waitingForBluetoothOn(context)) {
                    TimerScheduler.pauseUntilBluetoothOn(context)
                    ReminderNotifications.showResult(
                        context,
                        "Bluetooth is off. Reminder checks are paused until Bluetooth is turned on again."
                    )
                }
            }
            BluetoothAdapter.STATE_ON -> {
                if (AppState.enabled(context) && AppState.alwaysActive(context)) {
                    val hasPermission = Build.VERSION.SDK_INT < 31 || context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    val adapter = context.getSystemService(android.bluetooth.BluetoothManager::class.java).adapter
                    val disabled = if (hasPermission && adapter != null && context.applicationInfo.targetSdkVersion < 33) {
                        runCatching { @Suppress("DEPRECATION")
                            adapter.disable()
                        }.getOrDefault(false)
                    } else false
                    if (!disabled) {
                        ReminderNotifications.showResult(context, "Bluetooth was turned on in Always active mode. Android did not allow SleepSwitch to turn it off automatically. Tap to open Bluetooth.", openBluetooth = true)
                    }
                } else if (AppState.enabled(context) && AppState.waitingForBluetoothOn(context)) {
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
        if (!AppState.enabled(context)) return
        if (AppState.waitingForBluetoothOn(context)) {
            if (!AppState.alwaysActive(context) && bluetoothEnabled(context) && TimerScheduler.enable(context)) {
                ReminderNotifications.showResult(context, "Bluetooth is on again. Reminder checks have resumed.")
            }
            return
        }
        if (!AppState.alwaysActive(context) && !bluetoothEnabled(context)) {
            TimerScheduler.pauseUntilBluetoothOn(context)
            QuickSettingsTileService.refresh(context)
            return
        }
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

    private fun bluetoothEnabled(context: Context): Boolean = runCatching {
        context.getSystemService(android.bluetooth.BluetoothManager::class.java).adapter?.isEnabled == true
    }.getOrDefault(false)
}
