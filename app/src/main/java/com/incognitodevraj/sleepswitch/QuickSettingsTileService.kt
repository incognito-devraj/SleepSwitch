package com.incognitodevraj.sleepswitch

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class QuickSettingsTileService : TileService() {
    override fun onStartListening() { super.onStartListening(); render() }
    override fun onClick() {
        super.onClick()
        if (AppState.enabled(this)) TimerScheduler.disable(this)
        else if (!hasPrerequisites()) {
            AppState.prefs(this).edit().putBoolean("tile_enable_pending", true).apply()
            val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivityAndCollapse(intent)
        } else if (!TimerScheduler.enable(this)) {
            ReminderNotifications.showResult(this, "Couldn't start: allow exact alarms in SleepSwitch settings.")
        }
        render()
    }

    private fun hasPrerequisites(): Boolean {
        val p = AppState.prefs(this)
        val bt = android.os.Build.VERSION.SDK_INT < 31 || checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val alarms = android.os.Build.VERSION.SDK_INT < 31 || getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms()
        val notices = android.os.Build.VERSION.SDK_INT < 33 || checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        return bt && alarms && notices
    }

    private fun render() {
        qsTile?.let {
            val on = AppState.enabled(this)
            it.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            it.label = if (on) "SleepSwitch on" else "SleepSwitch"
            it.icon = Icon.createWithResource(this, R.drawable.ic_sleepswitch)
            it.updateTile()
        }
    }

    companion object {
        fun refresh(context: Context) {
            runCatching { requestListeningState(context, ComponentName(context, QuickSettingsTileService::class.java)) }
        }
    }
}
