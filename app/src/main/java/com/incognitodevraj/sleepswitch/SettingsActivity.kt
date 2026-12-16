package com.incognitodevraj.sleepswitch

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.*

class SettingsActivity : Activity() {
    private lateinit var root: LinearLayout
    private val switches = mutableMapOf<String, Switch>()
    private val durs = intArrayOf(2, 5, 10, 15, 30, 45, 60)
    private var durationSpinner: Spinner? = null
    private var ignoreInitialDurationSelection = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(15, 23, 42)
        val density = resources.displayMetrics.density
        fun px(v: Int) = (v * density).toInt()
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(22), px(22), px(22), px(24)); setBackgroundColor(Color.rgb(248, 250, 252)) }
        root.addView(TextView(this).apply { text = "Settings"; textSize = 28f; setTextColor(Color.rgb(15, 23, 42)); typeface = android.graphics.Typeface.DEFAULT_BOLD })
        root.addView(TextView(this).apply { text = "Control how SleepSwitch monitors inactivity."; textSize = 14f; setTextColor(Color.DKGRAY); setPadding(0, px(4), 0, px(16)) })

        addSection("Behavior")
        addSwitch(AppState.BLUETOOTH_SHUTDOWN, "Turn Bluetooth off", "Request Bluetooth shutdown when the inactivity timer expires.", true)
        addSwitch(AppState.LOCK_ON_IDLE, "Lock device automatically", "Requires optional Device Admin activation.", false)
        addSwitch(AppState.OVERLAY_ENABLED, "Floating countdown", "Show a small draggable countdown on top of other apps.", false)
        addSwitch(AppState.NOTIFICATIONS_ENABLED, "Countdown notification", "Android requires a foreground notification while monitoring is active.", true)

        addSection("Inactivity period")
        val choice = Spinner(this).apply {
            adapter = ArrayAdapter(this@SettingsActivity, android.R.layout.simple_spinner_dropdown_item, durs.map { "$it minutes" } + "Custom…")
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    if (ignoreInitialDurationSelection) { ignoreInitialDurationSelection = false; return }
                    if (position == durs.size) customDuration()
                    else {
                        AppState.prefs(this@SettingsActivity).edit().putLong(AppState.DURATION_MINUTES, durs[position].toLong()).apply()
                        if (AppState.isEnabled(this@SettingsActivity)) TimerScheduler.resetForInteraction(this@SettingsActivity, "duration changed")
                    }
                }
            }
        }
        durationSpinner = choice
        root.addView(choice)
        val selected = AppState.prefs(this).getLong(AppState.DURATION_MINUTES, 30L)
        choice.setSelection(if (selected == -1L) durs.size else durs.indexOf(selected.toInt()).takeIf { it >= 0 } ?: 4)

        addSection("Permissions & recovery")
        val enabledAccessibility = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            .split(':').any { it.equals("$packageName/${InactivityAccessibilityService::class.java.name}", true) }
        addAction("Accessibility service", if (enabledAccessibility) "Enabled" else "Not enabled · Open Android Accessibility settings") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        addAction("Notifications", if (Build.VERSION.SDK_INT < 33 || checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) "Allowed by Android" else "Permission not granted") {
            if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 50)
        }
        addAction("Device Admin", adminStatus()) { requestDeviceAdmin() }
        addAction("Floating window permission", overlayStatus()) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        addAction("Exact alarms", exactAlarmStatus()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
        }
        addAction("Battery optimization", batteryStatus()) {
            runCatching { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }
        addAction("Reboot recovery", "Enabled status and duration are saved. After reboot, SleepSwitch schedules a fresh inactivity countdown; manufacturer background limits can still interfere.") { }
        addSection("About")
        addAction("SleepSwitch · 0.2.0", "Target SDK 32 preserves the Bluetooth experiment behavior. This build has not been verified on a physical device.") { }
        addAction("Accessibility limits", "Android accessibility events do not represent every touch, hardware-key action, lock-screen interaction or system gesture. This app observes event types only, does not retrieve window text, and ignores its own app events.") { }

        val scroll = ScrollView(this).apply { addView(root) }
        setContentView(scroll)
        syncSwitches()
    }

    override fun onResume() {
        super.onResume()
        syncSwitches()
        if (AppState.isEnabled(this) && AppState.prefs(this).getBoolean(AppState.OVERLAY_ENABLED, false)) OverlayController.show(this)
    }

    private fun addSection(title: String) {
        root.addView(TextView(this).apply { text = title; textSize = 13f; typeface = android.graphics.Typeface.DEFAULT_BOLD; setTextColor(Color.rgb(15, 23, 42)); setPadding(0, 18, 0, 8) })
    }

    private fun addSwitch(key: String, title: String, subtitle: String, default: Boolean) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL; setPadding(0, 8, 0, 8) }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(this).apply { text = title; textSize = 16f; setTextColor(Color.rgb(30, 41, 59)) })
        texts.addView(TextView(this).apply { text = subtitle; textSize = 12f; setTextColor(Color.rgb(100, 116, 139)) })
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        val toggle = Switch(this).apply {
            isChecked = AppState.prefs(this@SettingsActivity).getBoolean(key, default)
        }
        switches[key] = toggle
        row.addView(toggle)
        root.addView(row)
    }

    private fun addAction(title: String, subtitle: String, click: () -> Unit) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 10, 0, 10); isClickable = true; isFocusable = true; setOnClickListener { click() } }
        row.addView(TextView(this).apply { text = title; textSize = 15f; setTextColor(Color.rgb(30, 41, 59)) })
        row.addView(TextView(this).apply { text = subtitle; textSize = 12f; setTextColor(Color.rgb(100, 116, 139)); setPadding(0, 2, 0, 0) })
        root.addView(row)
    }

    private fun syncSwitches() {
        val lockRequested = AppState.prefs(this).getBoolean(AppState.LOCK_ON_IDLE, false)
        if (lockRequested && !getSystemService(DevicePolicyManager::class.java).isAdminActive(ComponentName(this, SleepSwitchDeviceAdminReceiver::class.java))) {
            AppState.prefs(this).edit().putBoolean(AppState.LOCK_ON_IDLE, false).apply()
        }
        for ((key, toggle) in switches) {
            toggle.setOnCheckedChangeListener(null)
            val default = key == AppState.BLUETOOTH_SHUTDOWN || key == AppState.NOTIFICATIONS_ENABLED
            toggle.isChecked = AppState.prefs(this).getBoolean(key, default)
            toggle.setOnCheckedChangeListener { _, checked ->
                AppState.prefs(this).edit().putBoolean(key, checked).apply()
                when (key) {
                    AppState.OVERLAY_ENABLED -> if (checked) {
                        if (!Settings.canDrawOverlays(this)) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                        else if (AppState.isEnabled(this)) OverlayController.show(this)
                    } else OverlayController.hide(this)
                    AppState.LOCK_ON_IDLE -> if (checked) requestDeviceAdmin()
                    AppState.NOTIFICATIONS_ENABLED -> if (checked) {
                        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 50)
                        else if (AppState.isEnabled(this)) MonitoringService.refresh(this)
                    } else stopService(Intent(this, MonitoringService::class.java))
                }
            }
        }
    }

    private fun customDuration() {
        val edit = EditText(this).apply { inputType = android.text.InputType.TYPE_CLASS_NUMBER; hint = "Minutes, 1–1440"; setText(AppState.durationMinutes(this@SettingsActivity).toString()) }
        android.app.AlertDialog.Builder(this).setTitle("Custom duration").setView(edit)
            .setPositiveButton("Save") { _, _ ->
                val minutes = edit.text.toString().toLongOrNull()?.coerceIn(1L, 1440L)
                if (minutes == null) Toast.makeText(this, "Enter a value from 1 to 1440", Toast.LENGTH_SHORT).show()
                else {
                    AppState.prefs(this).edit().putLong(AppState.DURATION_MINUTES, -1L).putLong(AppState.CUSTOM_DURATION_MINUTES, minutes).apply()
                    if (AppState.isEnabled(this)) TimerScheduler.resetForInteraction(this, "custom duration changed")
                }
            }.setNegativeButton("Cancel") { _, _ -> restoreDurationSelection() }.show()
    }

    private fun restoreDurationSelection() {
        val value = AppState.prefs(this).getLong(AppState.DURATION_MINUTES, 30L)
        durationSpinner?.setSelection(if (value == -1L) durs.size else durs.indexOf(value.toInt()).takeIf { it >= 0 } ?: 4)
    }

    private fun requestDeviceAdmin() {
        val component = ComponentName(this, SleepSwitchDeviceAdminReceiver::class.java)
        val dpm = getSystemService(DevicePolicyManager::class.java)
        if (dpm.isAdminActive(component)) return
        android.app.AlertDialog.Builder(this).setTitle("Allow SleepSwitch to lock this device?")
            .setMessage("This permission is used only to lock your screen after the inactivity period when automatic locking is enabled. You can remove it in Android security settings.")
            .setPositiveButton("Continue") { _, _ -> startActivity(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component).putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "SleepSwitch can lock the device after its inactivity timer ends.")) }
            .setNegativeButton("Cancel") { _, _ -> switches[AppState.LOCK_ON_IDLE]?.isChecked = false; AppState.prefs(this).edit().putBoolean(AppState.LOCK_ON_IDLE, false).apply() }.show()
    }

    private fun adminStatus() = if (getSystemService(DevicePolicyManager::class.java).isAdminActive(ComponentName(this, SleepSwitchDeviceAdminReceiver::class.java))) "Active" else "Not active"
    private fun overlayStatus() = if (Settings.canDrawOverlays(this)) "Allowed" else "Not allowed"
    private fun exactAlarmStatus() = if (Build.VERSION.SDK_INT < 31 || getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms()) "Allowed" else "Not allowed"
    private fun batteryStatus() = if (getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)) "Unrestricted" else "System-managed"

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 50) {
            val granted = grantResults.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED
            AppState.prefs(this).edit().putBoolean(AppState.NOTIFICATIONS_ENABLED, granted).apply()
            if (granted && AppState.isEnabled(this)) MonitoringService.refresh(this)
            else stopService(Intent(this, MonitoringService::class.java))
            syncSwitches()
        }
    }
}
