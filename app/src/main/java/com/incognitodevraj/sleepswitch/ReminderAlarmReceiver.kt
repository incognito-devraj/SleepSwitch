package com.incognitodevraj.sleepswitch

import android.Manifest
import android.app.AlarmManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val p = AppState.prefs(app)
        if (intent.action == ACTION_USING_IT) {
            if (!p.getBoolean(AppState.ENABLED, false) || p.getString(AppState.PHASE, "") != AppState.GRACE) return
            if (intent.getLongExtra(AppState.GENERATION, -1L) != p.getLong(AppState.GENERATION, 0L)) return
            TimerScheduler.cancelAlarm(app, AppState.GRACE)
            if (TimerScheduler.schedule(app, AppState.interval(app) * 60_000L, AppState.REMINDER)) {
                ReminderNotifications.cancel(app)
                QuickSettingsTileService.refresh(app)
            } else {
                TimerScheduler.disable(app)
                ReminderNotifications.showResult(app, "Reminder cycle stopped because Android revoked exact-alarm access.")
            }
            return
        }
        if (!p.getBoolean(AppState.ENABLED, false)) return
        when (intent.action) {
            "${app.packageName}.${AppState.REMINDER}" -> {
                val gen = p.getLong(AppState.GENERATION, 0L)
                if (!AppState.isWithinActiveHours(app, System.currentTimeMillis())) {
                    if (!TimerScheduler.schedule(app, 1_000L, AppState.REMINDER, gen)) TimerScheduler.disable(app)
                    return
                }
                if (!TimerScheduler.schedule(app, AppState.grace(app) * 1000L, AppState.GRACE, gen)) {
                    TimerScheduler.disable(app)
                    ReminderNotifications.showResult(app, "Reminder stopped: exact alarm access is unavailable.")
                    return
                }
                if (!ReminderNotifications.showPrompt(app, gen)) TimerScheduler.disable(app)
            }
            "${app.packageName}.${AppState.GRACE}" -> sleepAction(app)
        }
    }

    private fun sleepAction(context: Context) {
        val p = AppState.prefs(context)
        if (!p.getBoolean(AppState.ENABLED, false) || p.getString(AppState.PHASE, "") != AppState.GRACE) return
        if (Build.VERSION.SDK_INT >= 31 && context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            finishCycle(context, "Bluetooth was not changed because Nearby devices permission is missing.", openBluetooth = true)
            return
        }
        val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
        if (adapter == null) { finishCycle(context, "No Bluetooth adapter is available."); return }
        if (adapter.state == BluetoothAdapter.STATE_OFF) {
            pauseUntilBluetoothOn(context, "Bluetooth is already off. Reminder checks are paused until it is turned on again.")
            return
        }

        // Android 13+ rejects disable() for ordinary apps that target API 33+.
        // Keep the user's reminder cycle alive and provide the system control panel.
        if (Build.VERSION.SDK_INT >= 33 && context.applicationInfo.targetSdkVersion >= 33) {
            finishCycle(
                context,
                "Android requires you to turn Bluetooth off manually. Tap Open Bluetooth.",
                openBluetooth = true
            )
            return
        }
        try {
            lockScreenIfEnabled(context)
            @Suppress("DEPRECATION")
            val accepted = adapter.disable()
            if (!accepted) {
                finishCycle(context, "Android rejected the Bluetooth shutdown request. Tap Open Bluetooth to turn it off manually.", openBluetooth = true)
                return
            }
            val pending = goAsync()
            val handler = Handler(Looper.getMainLooper())
            var done = false
            lateinit var receiver: BroadcastReceiver
            fun finish() {
                if (done) return
                done = true
                handler.removeCallbacksAndMessages(null)
                runCatching { context.unregisterReceiver(receiver) }
                val off = runCatching { adapter.state == BluetoothAdapter.STATE_OFF }.getOrDefault(false)
                if (off) {
                    pauseUntilBluetoothOn(context, "Bluetooth turned off. Reminder checks are paused until it is turned on again.")
                } else {
                    finishCycle(context, "Bluetooth shutdown was requested, but Android did not confirm it. Tap Open Bluetooth to check.", openBluetooth = true)
                }
                pending.finish()
            }
            receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) {
                    if (i.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) == BluetoothAdapter.STATE_OFF) finish()
                }
            }
            if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(receiver, android.content.IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED), Context.RECEIVER_EXPORTED)
            else @Suppress("DEPRECATION") context.registerReceiver(receiver, android.content.IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
            handler.postDelayed({ finish() }, 8_000L)
        } catch (_: SecurityException) {
            finishCycle(context, "Android denied the Bluetooth shutdown request. Tap Open Bluetooth to turn it off manually.", openBluetooth = true)
        } catch (_: Exception) {
            finishCycle(context, "Bluetooth shutdown failed. Tap Open Bluetooth to check its state.", openBluetooth = true)
        }
    }

    private fun finishCycle(context: Context, message: String, openBluetooth: Boolean = false) {
        val nextScheduled = TimerScheduler.schedule(
            context,
            AppState.interval(context) * 60_000L,
            AppState.REMINDER
        )
        if (!nextScheduled) {
            TimerScheduler.disable(context)
            ReminderNotifications.showResult(
                context,
                "$message Reminder checks stopped because exact alarm access is unavailable.",
                openBluetooth
            )
            return
        }
        ReminderNotifications.showResult(context, message, openBluetooth)
        QuickSettingsTileService.refresh(context)
    }

    private fun pauseUntilBluetoothOn(context: Context, message: String) {
        TimerScheduler.pauseUntilBluetoothOn(context)
        ReminderNotifications.showResult(context, message)
    }

    private fun lockScreenIfEnabled(context: Context) {
        val policy = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as android.app.admin.DevicePolicyManager
        val admin = android.content.ComponentName(context, SleepSwitchDeviceAdminReceiver::class.java)
        if (policy.isAdminActive(admin)) runCatching { policy.lockNow() }
    }

    companion object { const val ACTION_USING_IT = "com.incognitodevraj.sleepswitch.USING_IT" }
}
