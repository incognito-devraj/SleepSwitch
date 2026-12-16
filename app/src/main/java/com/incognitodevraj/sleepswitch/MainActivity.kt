package com.incognitodevraj.sleepswitch

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.*

class MainActivity : Activity() {
    private lateinit var toggle: Switch
    private lateinit var status: TextView
    private var changing = false
    private var permissionFlow = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (24 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; setPadding(pad, pad, pad, pad) }
        root.addView(TextView(this).apply { text = "SleepSwitch"; textSize = 32f })
        root.addView(TextView(this).apply { text = "A simple reminder. No activity or screen monitoring."; textSize = 16f; setPadding(0, 8, 0, 28) })
        toggle = Switch(this).apply {
            text = "Reminder cycle"
            textSize = 20f
            setOnCheckedChangeListener { _, checked ->
                if (changing) return@setOnCheckedChangeListener
                if (checked) enableFlow() else TimerScheduler.disable(this@MainActivity)
                render()
            }
        }
        root.addView(toggle)
        status = TextView(this).apply { textSize = 15f; setPadding(0, 16, 0, 24) }
        root.addView(status)
        val interval = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf(2, 5, 10, 15, 20, 30, 45, 60).map { "Reminder every $it minutes" })
            val choices = listOf(2, 5, 10, 15, 20, 30, 45, 60)
            setSelection(choices.indexOf(AppState.interval(this@MainActivity)).coerceAtLeast(0))
            onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                private var first = true
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                    if (first) { first = false; return }
                    AppState.prefs(this@MainActivity).edit().putInt(AppState.INTERVAL_MINUTES, choices[position]).apply()
                    if (AppState.enabled(this@MainActivity)) TimerScheduler.enable(this@MainActivity)
                    render()
                }
            }
        }
        root.addView(interval)
        root.addView(TextView(this).apply { text = "Grace period: 30 seconds (fixed). Add SleepSwitch to Quick Settings to control it without opening the app."; textSize = 14f; setPadding(0, 20, 0, 0) })
        root.addView(TextView(this).apply { textSize = 12f; setPadding(0, 18, 0, 0); text = permissionSummary() })
        setContentView(root)
        render()
    }

    override fun onResume() {
        super.onResume()
        val prefs = AppState.prefs(this)
        if (prefs.getBoolean("tile_enable_pending", false)) {
            prefs.edit().putBoolean("tile_enable_pending", false).apply()
            setToggle(true)
            enableFlow()
        } else if (prefs.getBoolean("exact_permission_pending", false)) {
            prefs.edit().putBoolean("exact_permission_pending", false).apply()
            if (Build.VERSION.SDK_INT < 31 || getSystemService(AlarmManager::class.java).canScheduleExactAlarms()) enableFlow()
        }
        render()
    }

    private fun enableFlow() {
        if (permissionFlow) return
        permissionFlow = true
        if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 1); return
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2); return
        }
        val alarm = getSystemService(AlarmManager::class.java)
        if (Build.VERSION.SDK_INT >= 31 && !alarm.canScheduleExactAlarms()) {
            permissionFlow = false
            AppState.prefs(this).edit().putBoolean("exact_permission_pending", true).apply()
            AlertDialog.Builder(this).setTitle("Allow reliable reminders")
                .setMessage("SleepSwitch needs exact-alarm access to show the 15-minute reminder and honor its 30-second response window.")
                .setPositiveButton("Open settings") { _, _ -> startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))) }
                .setNegativeButton("Cancel") { _, _ -> AppState.prefs(this).edit().putBoolean("exact_permission_pending", false).apply(); setToggle(false) }.show()
            return
        }
        permissionFlow = false
        if (TimerScheduler.enable(this)) {
            ReminderNotifications.cancel(this)
            QuickSettingsTileService.refresh(this)
        } else setToggle(false)
        render()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        permissionFlow = false
        if (grantResults.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED) enableFlow()
        else { setToggle(false); status.text = "Permission denied; reminders are off." }
    }

    private fun setToggle(value: Boolean) { changing = true; toggle.isChecked = value; changing = false }
    private fun permissionSummary(): String {
        val nearby = Build.VERSION.SDK_INT < 31 || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val notifications = Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val alarms = Build.VERSION.SDK_INT < 31 || getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        return "Nearby devices: ${if (nearby) "allowed" else "needed"}\nNotifications: ${if (notifications) "allowed" else "needed"}\nExact alarms: ${if (alarms) "allowed" else "needed"}"
    }
    private fun render() {
        if (!::toggle.isInitialized) return
        val on = AppState.enabled(this)
        setToggle(on)
        status.text = if (on) "On · next check ${android.text.format.DateFormat.getTimeFormat(this).format(AppState.prefs(this).getLong(AppState.DEADLINE, 0L))}" else "Off"
        (status.parent as? LinearLayout)?.let { parent ->
            val permissionView = parent.getChildAt(parent.childCount - 1) as? TextView
            permissionView?.text = permissionSummary()
        }
        QuickSettingsTileService.refresh(this)
    }
}
