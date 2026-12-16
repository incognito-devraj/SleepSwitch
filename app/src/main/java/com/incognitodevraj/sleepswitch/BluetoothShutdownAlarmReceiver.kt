package com.incognitodevraj.sleepswitch

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper

class BluetoothShutdownAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(AppState.PREFERENCES, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(AppState.ENABLED, false) || !prefs.getBoolean(AppState.TIMER_ACTIVE, false)) {
            AppState.append(appContext, "Stale shutdown alarm ignored; monitoring is disabled")
            return
        }
        prefs.edit().putLong(AppState.SCHEDULED_AT, 0L).apply()
        AppState.append(appContext, "Shutdown alarm received")
        val pendingResult = goAsync()
        val handler = Handler(Looper.getMainLooper())
        var finished = false
        lateinit var stateReceiver: BroadcastReceiver

        fun finish(state: Int) {
            if (finished) return
            finished = true
            runCatching { appContext.unregisterReceiver(stateReceiver) }
            AppState.append(appContext, "Final Bluetooth state: ${AppState.stateName(state)}")
            if (state != BluetoothAdapter.STATE_OFF) AppState.append(appContext, "Bluetooth shutdown unverified; device locking may still proceed")
            val admin = android.app.admin.DevicePolicyManager::class.java
            val dpm = appContext.getSystemService(admin)
            val adminComponent = android.content.ComponentName(appContext, SleepSwitchDeviceAdminReceiver::class.java)
            if (prefs.getBoolean(AppState.LOCK_ON_IDLE, false) && dpm.isAdminActive(adminComponent)) {
                runCatching { dpm.lockNow(); AppState.append(appContext, "Device locked after inactivity") }
                    .onFailure { AppState.append(appContext, "Device lock failed: ${it.javaClass.simpleName}") }
            } else if (prefs.getBoolean(AppState.LOCK_ON_IDLE, false)) {
                AppState.append(appContext, "Device lock skipped; Device Admin is not active")
            }
            prefs.edit().putBoolean(AppState.TIMER_ACTIVE, false).putBoolean(AppState.ENABLED, false)
                .putLong(AppState.SCHEDULED_AT, 0L).apply()
            appContext.stopService(Intent(appContext, MonitoringService::class.java))
            OverlayController.hide(appContext)
            pendingResult.finish()
        }

        stateReceiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context, stateIntent: Intent) {
                val state = stateIntent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                if (state == BluetoothAdapter.STATE_OFF) finish(state)
            }
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(stateReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED), Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                appContext.registerReceiver(stateReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
            }
            val permitted = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                appContext.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
            if (!permitted) {
                AppState.append(appContext, "Bluetooth permission missing; shutdown not attempted")
                finish(BluetoothAdapter.ERROR)
                return
            }
            val adapter = (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
            if (adapter == null) {
                AppState.append(appContext, "Bluetooth adapter unavailable")
                finish(BluetoothAdapter.ERROR)
                return
            }
            if (adapter.state == BluetoothAdapter.STATE_OFF) {
                finish(BluetoothAdapter.STATE_OFF)
                return
            }
            if (!prefs.getBoolean(AppState.BLUETOOTH_SHUTDOWN, true)) {
                AppState.append(appContext, "Bluetooth shutdown disabled in settings")
                finish(adapter.state)
                return
            }
            @Suppress("DEPRECATION")
            val returned = adapter.disable()
            AppState.append(appContext, "Background disable() returned: $returned")
            handler.postDelayed({ finish(runCatching { adapter.state }.getOrDefault(BluetoothAdapter.ERROR)) }, 8_000L)
        } catch (error: Exception) {
            AppState.append(appContext, "Bluetooth shutdown failed: ${error.javaClass.simpleName}")
            finish(BluetoothAdapter.ERROR)
        }
    }
}
