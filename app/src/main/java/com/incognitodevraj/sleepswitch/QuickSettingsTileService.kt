package com.incognitodevraj.sleepswitch

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.os.Build
import android.annotation.TargetApi

@TargetApi(Build.VERSION_CODES.N)
class QuickSettingsTileService : TileService() {
    override fun onStartListening() { super.onStartListening(); render() }
    override fun onClick() {
        super.onClick()
        if (AppState.enabled(this)) TimerScheduler.disable(this)
        else if (!hasPrerequisites()) setup()
        else if (!TimerScheduler.enable(this)) setup()
        render()
    }

    private fun hasPrerequisites(): Boolean {
        val bt = android.os.Build.VERSION.SDK_INT < 31 || checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val alarms = android.os.Build.VERSION.SDK_INT < 31 || getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms()
        val notices = android.os.Build.VERSION.SDK_INT < 33 || checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val overlay = android.os.Build.VERSION.SDK_INT < 23 || android.provider.Settings.canDrawOverlays(this)
        return bt && alarms && notices && overlay
    }

    private fun render() {
        qsTile?.let {
            val on = AppState.enabled(this)
            it.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            it.label = "SleepSwitch"
            if (Build.VERSION.SDK_INT >= 29) {
                it.subtitle = when {
                    on && AppState.waitingForBluetoothOn(this) -> "Waiting for Bluetooth"
                    on -> "Every ${AppState.interval(this)} min"
                    else -> "Tap to start"
                }
            }
            if (Build.VERSION.SDK_INT >= 30) {
                it.stateDescription = when {
                    on && AppState.waitingForBluetoothOn(this) -> "Waiting for Bluetooth to turn on"
                    on -> "Reminder cycle on"
                    else -> "Reminder cycle off"
                }
            }
            it.icon = Icon.createWithResource(this, R.drawable.ic_sleepswitch_tile)
            it.contentDescription = if (on && AppState.waitingForBluetoothOn(this)) {
                "SleepSwitch is waiting for Bluetooth to turn on"
            } else if (on) {
                "SleepSwitch reminder cycle on, every ${AppState.interval(this)} minutes"
            } else {
                "SleepSwitch reminder cycle off"
            }
            it.updateTile()
        }
    }

    private fun setup() {
        val intent = Intent(this, SettingsActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = android.app.PendingIntent.getActivity(
            this, 51, intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(pending)
            else startActivity(intent)
        }
    }

    companion object {
        fun refresh(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) runCatching { requestListeningState(context, ComponentName(context, QuickSettingsTileService::class.java)) }
        }
    }
}
