package com.incognitodevraj.sleepswitch

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.graphics.Color
import android.view.Gravity
import android.widget.*

class MainActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var status: TextView
    private lateinit var countdown: TextView
    private lateinit var log: TextView
    private lateinit var duration: Spinner
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { if (intent.action == BluetoothAdapter.ACTION_STATE_CHANGED) refresh() }
    }
    private val updater = object : Runnable { override fun run() { refresh(); handler.postDelayed(this, 1000L) } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (24 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad); setBackgroundColor(Color.WHITE) }
        root.addView(TextView(this).apply { text = "SleepSwitch"; textSize = 30f; setTextColor(Color.rgb(20, 25, 35)) })
        root.addView(TextView(this).apply { text = "Quietly switches Bluetooth off after inactivity"; textSize = 15f; setPadding(0, 8, 0, 24) })
        status = TextView(this).apply { textSize = 18f; setPadding(0, 8, 0, 8) }; root.addView(status)
        countdown = TextView(this).apply { textSize = 40f; gravity = Gravity.CENTER; setPadding(0, 18, 0, 18) }; root.addView(countdown)
        duration = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, arrayOf("2 minutes", "5 minutes", "10 minutes", "15 minutes", "30 minutes", "45 minutes", "60 minutes")) }; root.addView(duration)
        val schedule = Button(this).apply { text = "START SLEEPSWITCH"; setOnClickListener { schedule() } }; root.addView(schedule)
        root.addView(Button(this).apply { text = "CANCEL"; setOnClickListener { TimerScheduler.cancel(this@MainActivity); refresh() } })
        root.addView(Button(this).apply { text = "TURN BLUETOOTH OFF NOW"; setOnClickListener { turnBluetoothOff() } })
        log = TextView(this).apply { textSize = 12f; setPadding(0, 18, 0, 0) }; root.addView(ScrollView(this).apply { addView(log) }, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        registerReceiver(receiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
    }

    override fun onResume() { super.onResume(); handler.post(updater) }
    override fun onPause() { handler.removeCallbacks(updater); super.onPause() }

    private fun schedule() {
        val minutes = duration.selectedItemPosition.let { intArrayOf(2, 5, 10, 15, 30, 45, 60)[it] }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 10); return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms()) {
            startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))); return
        }
        getSharedPreferences(AppState.PREFERENCES, MODE_PRIVATE).edit().putLong(AppState.DURATION_MINUTES, minutes.toLong()).apply()
        TimerScheduler.schedule(this, minutes * 60_000L, "Manual start")
        refresh()
    }

    private fun turnBluetoothOff() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) { requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 11); return }
        val adapter = (getSystemService(BLUETOOTH_SERVICE) as BluetoothManager).adapter
        AppState.append(this, "Foreground disable() returned: ${adapter.disable()}"); refresh()
    }

    private fun refresh() {
        val prefs = getSharedPreferences(AppState.PREFERENCES, MODE_PRIVATE)
        val active = prefs.getBoolean(AppState.TIMER_ACTIVE, false)
        status.text = if (active) "● Monitoring active" else "○ Monitoring paused"
        val left = ((prefs.getLong(AppState.SCHEDULED_AT, 0L) - System.currentTimeMillis()).coerceAtLeast(0L) + 999L) / 1000L
        countdown.text = if (active && left > 0) "%02d:%02d".format(left / 60, left % 60) else "--:--"
        val bt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) "permission required" else runCatching { AppState.stateName((getSystemService(BLUETOOTH_SERVICE) as BluetoothManager).adapter.state) }.getOrDefault("unavailable")
        log.text = "Bluetooth: $bt\n\n${prefs.getString(AppState.EVENT_LOG, "No events yet").orEmpty()}"
    }

    override fun onDestroy() { unregisterReceiver(receiver); super.onDestroy() }
}
