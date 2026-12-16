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
            if (!p.getBoolean(AppState.ENABLED, false)) return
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
            complete(context, "Bluetooth was not changed: Nearby devices permission is missing.")
            return
        }
        val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
        if (adapter == null) { complete(context, "Bluetooth was not changed: no Bluetooth adapter is available."); return }
        if (adapter.state == BluetoothAdapter.STATE_OFF) { complete(context, "Bluetooth is already off."); return }
        try {
            @Suppress("DEPRECATION")
            val accepted = adapter.disable()
            if (!accepted) { complete(context, "Android rejected the Bluetooth shutdown request; Bluetooth may still be on."); return }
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
                complete(context, if (off) "Bluetooth is off." else "Bluetooth shutdown was requested, but Android did not confirm it turned off.")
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
            complete(context, "Android denied the Bluetooth shutdown request; Bluetooth may still be on.")
        } catch (_: Exception) {
            complete(context, "Bluetooth shutdown failed; Bluetooth may still be on.")
        }
    }

    private fun complete(context: Context, message: String) {
        TimerScheduler.disable(context)
        ReminderNotifications.showResult(context, message)
    }

    companion object { const val ACTION_USING_IT = "com.incognitodevraj.sleepswitch.USING_IT" }
}
