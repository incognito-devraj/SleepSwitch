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
            if (state == BluetoothAdapter.STATE_OFF) {
                prefs.edit().putBoolean(AppState.TIMER_ACTIVE, false).apply()
            }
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
            if (adapter.state == BluetoothAdapter.STATE_OFF) {
                finish(BluetoothAdapter.STATE_OFF)
                return
            }
            val returned = adapter.disable()
            AppState.append(appContext, "Background disable() returned: $returned")
            handler.postDelayed({ finish(runCatching { adapter.state }.getOrDefault(BluetoothAdapter.ERROR)) }, 8_000L)
        } catch (error: SecurityException) {
            AppState.append(appContext, "Bluetooth shutdown failed: ${error.javaClass.simpleName}")
            finish(BluetoothAdapter.ERROR)
        }
    }
}
