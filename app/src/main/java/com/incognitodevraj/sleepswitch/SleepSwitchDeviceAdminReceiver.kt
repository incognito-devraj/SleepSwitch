package com.incognitodevraj.sleepswitch

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

class SleepSwitchDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) { AppState.append(context, "Device Admin enabled") }
    override fun onDisabled(context: Context, intent: Intent) { AppState.append(context, "Device Admin disabled") }
}
