package com.incognitodevraj.sleepswitch

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.admin.DevicePolicyManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.*

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var countdown: TextView
    private lateinit var details: TextView
    private lateinit var duration: Spinner
    private lateinit var enable: Switch
    private val values = intArrayOf(2, 5, 10, 15, 30, 45, 60)
    private var updating = false
    private var ignoreInitialDurationSelection = true
    private var durationReady = false
    private var permissionContinuation: (() -> Unit)? = null
    private val tick = object : Runnable {
        override fun run() { render(); window.decorView.postDelayed(this, 1000L) }
    }
    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { render() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(15, 23, 42)
        window.navigationBarColor = Color.rgb(15, 23, 42)
        val dp = resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(22), px(22), px(22), px(18)); setBackgroundColor(Color.rgb(248, 250, 252)) }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(TextView(this).apply { text = "SleepSwitch"; textSize = 30f; setTextColor(Color.rgb(15, 23, 42)); typeface = android.graphics.Typeface.DEFAULT_BOLD })
        content.addView(TextView(this).apply { text = "A quiet timer for your phone"; textSize = 15f; setTextColor(Color.rgb(100, 116, 139)); setPadding(0, px(4), 0, px(20)) })

        val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(20), px(18), px(20), px(18)); background = android.graphics.drawable.GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = px(22).toFloat() } }
        enable = Switch(this).apply { text = "SleepSwitch"; textSize = 19f; setTextColor(Color.rgb(15, 23, 42)); setOnCheckedChangeListener { _, checked -> if (!updating) { if (checked) beginEnableFlow() else TimerScheduler.cancel(this@MainActivity); render() } } }
        card.addView(enable)
        status = TextView(this).apply { textSize = 14f; setPadding(0, px(8), 0, px(16)); setTextColor(Color.rgb(71, 85, 105)) }; card.addView(status)
        countdown = TextView(this).apply { textSize = 48f; gravity = Gravity.CENTER; setTextColor(Color.rgb(15, 23, 42)); typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL); setPadding(0, px(8), 0, px(10)) }; card.addView(countdown)
        card.addView(TextView(this).apply { text = "INACTIVITY TIMEOUT"; textSize = 11f; gravity = Gravity.CENTER; setTextColor(Color.rgb(100, 116, 139)) })
        duration = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, values.map { "$it minutes" } + "Custom duration…")
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    if (!durationReady || updating || AppState.isEnabled(this@MainActivity)) return
                    if (ignoreInitialDurationSelection) { ignoreInitialDurationSelection = false; return }
                    if (position == values.size) askCustomDuration()
                    else AppState.prefs(this@MainActivity).edit().putLong(AppState.DURATION_MINUTES, values[position].toLong()).apply()
                }
            }
        }
        val savedDuration = AppState.prefs(this).getLong(AppState.DURATION_MINUTES, 30L)
        duration.setSelection(if (savedDuration == -1L) values.size else values.indexOf(savedDuration.toInt()).takeIf { it >= 0 } ?: 4)
        durationReady = true
        card.addView(duration)
        content.addView(card)

        details = TextView(this).apply { textSize = 14f; setTextColor(Color.rgb(51, 65, 85)); setPadding(px(4), px(18), px(4), px(8)) }
        content.addView(details)
        content.addView(actionButton("Settings and permissions") { startActivity(Intent(this, SettingsActivity::class.java)) })
        content.addView(actionButton("Turn Bluetooth off now") { turnBluetoothOff() })
        content.addView(TextView(this).apply {
            text = "SleepSwitch uses Android Accessibility events to estimate inactivity. Some gestures and system interactions may not generate events, and Android or device manufacturers may stop background work."
            textSize = 12f; setTextColor(Color.rgb(100, 116, 139)); setPadding(0, px(16), 0, px(16))
        })
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        if (Build.VERSION.SDK_INT >= 33) requestNotificationPermissionIfNeeded()
        registerReceiver(bluetoothReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
        showDeviceAdminExplanationIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        window.decorView.removeCallbacks(tick)
        tick.run()
        val p = AppState.prefs(this)
        val exactAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms()
        if (p.getBoolean("pending_enable", false) && accessibilityEnabled() && exactAllowed) {
            p.edit().remove("pending_enable").apply()
            enableMonitoring()
        }
    }

    override fun onPause() { window.decorView.removeCallbacks(tick); super.onPause() }
    override fun onDestroy() { runCatching { unregisterReceiver(bluetoothReceiver) }; super.onDestroy() }

    private fun actionButton(title: String, action: () -> Unit) = Button(this).apply { text = title; isAllCaps = false; setOnClickListener { action() } }

    private fun beginEnableFlow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            permissionContinuation = { beginEnableFlow() }
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), REQUEST_BLUETOOTH); return
        }
        val alarm = getSystemService(android.app.AlarmManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarm.canScheduleExactAlarms()) {
            AppState.prefs(this).edit().putBoolean("pending_enable", true).apply()
            AlertDialog.Builder(this).setTitle("Allow scheduled timer")
                .setMessage("SleepSwitch uses an exact alarm to act when the inactivity countdown ends.")
                .setPositiveButton("Open settings") { _, _ -> startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))) }
                .setNegativeButton("Cancel") { _, _ -> AppState.prefs(this).edit().putBoolean("pending_enable", false).apply(); render() }.show()
            return
        }
        if (!accessibilityEnabled()) {
            AppState.prefs(this).edit().putBoolean("pending_enable", true).apply()
            AlertDialog.Builder(this).setTitle("Enable inactivity monitoring")
                .setMessage("Android requires you to enable SleepSwitch in Accessibility settings. It observes event types such as clicks and scrolling to reset the timer. It does not retrieve screen text.")
                .setPositiveButton("Open Accessibility settings") { _, _ -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                .setNegativeButton("Not now") { _, _ -> AppState.prefs(this).edit().putBoolean("pending_enable", false).apply(); updating = true; enable.isChecked = false; updating = false }.show()
            return
        }
        enableMonitoring()
    }

    private fun enableMonitoring() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms()) {
            updating = true; enable.isChecked = false; updating = false; beginEnableFlow(); return
        }
        val minutes = AppState.durationMinutes(this)
        AppState.prefs(this).edit().putBoolean(AppState.ENABLED, true).putLong(AppState.LAST_INTERACTION, System.currentTimeMillis()).apply()
        if (!TimerScheduler.schedule(this, minutes * 60_000L, "Monitoring enabled")) {
            AppState.prefs(this).edit().putBoolean(AppState.ENABLED, false).apply()
            Toast.makeText(this, "Could not schedule the inactivity alarm. Check Alarms & reminders access.", Toast.LENGTH_LONG).show()
            return
        }
        MonitoringService.refresh(this)
        OverlayController.show(this)
        render()
    }

    private fun askCustomDuration() {
        val input = EditText(this).apply { inputType = android.text.InputType.TYPE_CLASS_NUMBER; hint = "Minutes (1–1440)"; setText(AppState.durationMinutes(this@MainActivity).toString()) }
        AlertDialog.Builder(this).setTitle("Custom inactivity period").setView(input)
            .setPositiveButton("Save") { _, _ ->
                val minutes = input.text.toString().toLongOrNull()?.coerceIn(1L, 1440L)
                if (minutes == null) { Toast.makeText(this, "Enter a duration from 1 to 1440 minutes", Toast.LENGTH_SHORT).show(); return@setPositiveButton }
                AppState.prefs(this).edit().putLong(AppState.DURATION_MINUTES, -1L).putLong(AppState.CUSTOM_DURATION_MINUTES, minutes).apply()
                render()
            }.setNegativeButton("Cancel") { _, _ -> render() }.show()
    }

    private fun accessibilityEnabled(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        return enabled.split(':').any { it.equals("$packageName/${InactivityAccessibilityService::class.java.name}", true) }
    }

    private fun render() {
        if (!::status.isInitialized) return
        val p = AppState.prefs(this)
        val active = AppState.isEnabled(this)
        val end = p.getLong(AppState.SCHEDULED_AT, 0L)
        val seconds = ((end - System.currentTimeMillis()).coerceAtLeast(0L) + 999L) / 1000L
        updating = true
        enable.isChecked = active
        val chosen = p.getLong(AppState.DURATION_MINUTES, 30L)
        duration.setSelection(if (chosen == -1L) values.size else values.indexOf(chosen.toInt()).takeIf { it >= 0 } ?: 4)
        duration.isEnabled = !active
        updating = false
        status.text = if (active) "● Monitoring is on · resets when Android reports activity" else "○ Monitoring is off"
        countdown.text = if (active) "%02d:%02d".format(seconds / 60, seconds % 60) else "--:--"
        val bt = if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) "Permission needed" else
            runCatching { AppState.stateName((getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter.state) }.getOrDefault("Unavailable")
        val dpm = getSystemService(DevicePolicyManager::class.java)
        val admin = dpm.isAdminActive(ComponentName(this, SleepSwitchDeviceAdminReceiver::class.java))
        val lock = if (!p.getBoolean(AppState.LOCK_ON_IDLE, false)) "Off" else if (admin) "Ready" else "Enable Device Admin in Settings"
        val overlay = if (Settings.canDrawOverlays(this)) "Allowed" else "Needs permission"
        val action = when {
            p.getBoolean(AppState.BLUETOOTH_SHUTDOWN, true) && p.getBoolean(AppState.LOCK_ON_IDLE, false) -> "Turn Bluetooth off and lock"
            p.getBoolean(AppState.BLUETOOTH_SHUTDOWN, true) -> "Turn Bluetooth off"
            p.getBoolean(AppState.LOCK_ON_IDLE, false) -> "Lock the device"
            else -> "No action selected"
        }
        details.text = "At expiry   $action\nBluetooth   $bt\nAutomatic lock   $lock\nAccessibility   ${if (accessibilityEnabled()) "Ready" else "Needs setup"}\nFloating timer   $overlay"
    }

    private fun turnBluetoothOff() {
        if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            permissionContinuation = { turnBluetoothOff() }
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), REQUEST_BLUETOOTH); return
        }
        val adapter = (getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
        if (adapter == null) { Toast.makeText(this, "This device has no Bluetooth adapter", Toast.LENGTH_SHORT).show(); return }
        if (adapter.state == BluetoothAdapter.STATE_OFF) { Toast.makeText(this, "Bluetooth is already off", Toast.LENGTH_SHORT).show(); return }
        @Suppress("DEPRECATION") val accepted = runCatching { adapter.disable() }.getOrDefault(false)
        AppState.append(this, "Foreground disable() returned: $accepted")
        Toast.makeText(this, if (accepted) "Bluetooth shutdown requested; verifying state…" else "Android rejected the shutdown request", Toast.LENGTH_LONG).show()
        render()
    }

    @SuppressLint("InlinedApi")
    private fun requestNotificationPermissionIfNeeded() {
        if (!AppState.prefs(this).getBoolean(AppState.NOTIFICATIONS_ENABLED, true)) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            AlertDialog.Builder(this).setTitle("Show timer notification")
                .setMessage("SleepSwitch uses an ongoing notification to show the countdown and provide a quick cancel action.")
                .setPositiveButton("Continue") { _, _ -> requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS) }
                .setNegativeButton("Later") { _, _ -> AppState.prefs(this).edit().putBoolean(AppState.NOTIFICATIONS_ENABLED, false).apply() }.show()
        }
    }

    private fun showDeviceAdminExplanationIfNeeded() {
        val prefs = AppState.prefs(this)
        if (prefs.getBoolean("admin_explained", false)) return
        prefs.edit().putBoolean("admin_explained", true).apply()
        AlertDialog.Builder(this).setTitle("Optional automatic device lock")
            .setMessage("You can let SleepSwitch lock the phone after inactivity. Android will show a Device Admin activation screen, and you can revoke access at any time.")
            .setPositiveButton("Configure in Settings") { _, _ -> startActivity(Intent(this, SettingsActivity::class.java)) }
            .setNegativeButton("Maybe later", null).show()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_BLUETOOTH) {
            val continuation = permissionContinuation
            permissionContinuation = null
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) continuation?.invoke()
            else {
                AppState.prefs(this).edit().putBoolean("pending_enable", false).apply()
                updating = true; enable.isChecked = false; updating = false
                Toast.makeText(this, "Nearby devices permission is required for Bluetooth control", Toast.LENGTH_LONG).show()
            }
        } else if (requestCode == REQUEST_NOTIFICATIONS && grantResults.firstOrNull() != PackageManager.PERMISSION_GRANTED) {
            AppState.prefs(this).edit().putBoolean(AppState.NOTIFICATIONS_ENABLED, false).apply()
            stopService(Intent(this, MonitoringService::class.java))
        }
    }

    companion object { private const val REQUEST_BLUETOOTH = 10; private const val REQUEST_NOTIFICATIONS = 11 }
}
