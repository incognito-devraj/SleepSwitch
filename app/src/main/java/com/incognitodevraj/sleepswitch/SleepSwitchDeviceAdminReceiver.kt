package com.incognitodevraj.sleepswitch

import android.app.admin.DeviceAdminReceiver

class SleepSwitchDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onDisabled(context: android.content.Context, intent: android.content.Intent) {
        super.onDisabled(context, intent)
        val p = AppState.prefs(context)
        val wasAlways = AppState.alwaysActive(context)
        p.edit().putBoolean(AppState.LOCK_ON_EXPIRY, false)
            .putString(AppState.OPERATING_MODE, AppState.MODE_BLUETOOTH).apply()
        if (AppState.enabled(context)) TimerScheduler.enable(context)
        ReminderNotifications.showResult(context, if (wasAlways)
            "Device Administrator was deactivated. SleepSwitch switched to Bluetooth-dependent mode."
        else "Device Administrator was deactivated. Screen lock after reminders is off.")
        QuickSettingsTileService.refresh(context)
    }
}
