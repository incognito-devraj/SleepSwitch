package com.incognitodevraj.sleepswitch

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.*

/** Lightweight native preferences for the SleepSwitch Quick Settings tile. */
class SettingsActivity : Activity() {
    private val intervals = intArrayOf(1, 2, 5, 10, 15, 30, 40, 60)
    private lateinit var cycleSwitch: Switch
    private lateinit var lockSwitch: Switch
    private lateinit var intervalValue: TextView
    private lateinit var activeHoursValue: TextView
    private lateinit var activeTimeRow: LinearLayout
    private lateinit var startTimeButton: TextView
    private lateinit var endTimeButton: TextView
    private lateinit var status: TextView
    private lateinit var next: TextView
    private lateinit var startButton: Button
    private lateinit var setupCard: LinearLayout
    private var rendering = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(PAGE)
        }
        if (Build.VERSION.SDK_INT >= 35) {
            page.setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                view.setPadding(0, bars.top, 0, bars.bottom)
                insets
            }
        }
        page.addView(makeHeader(), LinearLayout.LayoutParams(-1, dp(82)))

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(8), dp(22), dp(18))
        }

        content.addView(makeCycleCard())
        content.addView(makePreferenceRows(), topMargin(dp(20)))
        content.addView(makeLockCard(), topMargin(dp(12)))
        content.addView(makeSetupCard(), topMargin(dp(12)))
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            addView(content)
        }
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        startButton = Button(this).apply {
            isAllCaps = false
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            minHeight = dp(58)
            background = rounded(PRIMARY, dp(22))
            setOnClickListener { setCycleEnabled(!AppState.enabled(this@SettingsActivity)) }
        }
        page.addView(startButton, LinearLayout.LayoutParams(-1, dp(70)).apply {
            setMargins(dp(22), dp(8), dp(22), dp(12))
        })

        setContentView(page)
        render()
        window.decorView.post { ReminderNotifications.prepareFirstRun(this) }
    }

    override fun onResume() {
        super.onResume()
        if (::status.isInitialized) render()
    }

    private fun makeHeader(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(22), dp(10), dp(18), dp(4))
        addView(ImageView(this@SettingsActivity).apply {
            setImageResource(R.mipmap.ic_launcher)
            contentDescription = "SleepSwitch"
        }, LinearLayout.LayoutParams(dp(52), dp(52)))
        val titleStack = LinearLayout(this@SettingsActivity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, 0, 0)
        }
        titleStack.addView(text("SleepSwitch", 24f, INK, true))
        titleStack.addView(text("A simple check-in timer. You stay in control.", 13f, MUTED))
        addView(titleStack, LinearLayout.LayoutParams(0, -2, 1f))
        val menu = TextView(this@SettingsActivity).apply {
            text = "⋮"
            textSize = 27f
            gravity = Gravity.CENTER
            setTextColor(INK)
            contentDescription = "Access and privacy menu"
            setOnClickListener {
                PopupMenu(this@SettingsActivity, this).apply {
                    menu.add("Access & privacy").setOnMenuItemClickListener {
                        showAccessPrivacyDialog()
                        true
                    }
                }.show()
            }
        }
        addView(menu, LinearLayout.LayoutParams(dp(40), dp(48)))
    }

    private fun makeCycleCard(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(18), dp(18), dp(16))
        background = rounded(LAVENDER, dp(24))
        val row = LinearLayout(this@SettingsActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val labels = LinearLayout(this@SettingsActivity).apply { orientation = LinearLayout.VERTICAL }
        labels.addView(text("Reminder cycle", 19f, INK, true))
        labels.addView(text("Check in at a set interval", 14f, MUTED).apply { setPadding(0, dp(3), 0, 0) })
        row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        cycleSwitch = makeSwitch()
        row.addView(cycleSwitch)
        addView(row)
        status = text("", 14f, INK, true).apply { setPadding(0, dp(14), 0, 0) }
        addView(status)
        next = text("", 13f, MUTED).apply { setPadding(0, dp(3), 0, 0) }
        addView(next)
        cycleSwitch.setOnCheckedChangeListener { _, checked ->
            if (!rendering) setCycleEnabled(checked)
        }
    }

    private fun makeSetupCard(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(16), dp(18), dp(14))
        background = rounded(Color.WHITE, dp(20))
        addView(text("Permissions & access", 17f, INK, true))
        addView(text("Turn on each access here. Android opens its own confirmation or settings page.", 13f, MUTED).apply {
            setPadding(0, dp(4), 0, dp(8))
        })
        setupCard = this
    }

    private fun setupRow(title: String, detail: String, ready: Boolean, action: () -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(7), 0, dp(7))
            val labels = LinearLayout(this@SettingsActivity).apply { orientation = LinearLayout.VERTICAL }
            labels.addView(text(title, 14f, INK, true))
            labels.addView(text(if (ready) "Ready" else detail, 12f, if (ready) PRIMARY else MUTED).apply { setPadding(0, dp(2), 0, 0) })
            addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
            addView(makeSwitch().apply {
                isChecked = ready
                setOnClickListener { action(); post { render() } }
                contentDescription = "$title access"
            })
        }

    private fun openAppDetails() = startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    private fun openExactAlarm() = startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
    private fun openNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 4102)
        } else startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
    }
    private fun openBluetoothPermission() {
        if (Build.VERSION.SDK_INT >= 31) requestPermissions(arrayOf(android.Manifest.permission.BLUETOOTH_CONNECT), 4101)
    }
    private fun openOverlaySettings() = startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
    private fun openFullScreenSettings() {
        if (Build.VERSION.SDK_INT >= 34) startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName")))
    }

    private fun makePreferenceRows(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(4), 0, dp(4), 0)
        addView(makeIntervalRow())
        addView(divider())
        addView(makeActiveHoursRow())
        addView(divider())
        addView(makeSimpleRow("◷", "Grace period", "Fixed at 30 seconds"))
        addView(divider())
    }

    private fun makeLockCard(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(14), dp(16), dp(14))
        background = rounded(Color.WHITE, dp(18))
        addView(text("Screen lock", 16f, INK, true))
        addView(text("Optional. Locks the phone after an unanswered reminder.", 12f, MUTED).apply { setPadding(0, dp(3), 0, dp(8)) })
        val lockRow = LinearLayout(this@SettingsActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(11), dp(2), dp(11))
        }
        lockRow.addView(icon("▢"))
        val labels = LinearLayout(this@SettingsActivity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, dp(8), 0)
        }
        labels.addView(text("Screen lock (optional)", 16f, INK, true))
        labels.addView(text("Lock the screen if a reminder expires", 12f, MUTED).apply { setPadding(0, dp(3), 0, 0) })
        lockRow.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        lockSwitch = makeSwitch()
        lockRow.addView(lockSwitch)
        addView(lockRow)
        lockSwitch.setOnCheckedChangeListener { _, checked ->
            if (rendering || checked == isLockAdminActive()) return@setOnCheckedChangeListener
            if (checked) requestLockAdmin() else confirmRemoveLockAdmin()
        }
    }

    private fun makeIntervalRow(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(4), dp(9), 0, dp(9))
        addView(icon("◷"))
        val labels = LinearLayout(this@SettingsActivity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, 0, 0)
        }
        labels.addView(text("Reminder interval", 16f, INK, true))
        labels.addView(text("How often SleepSwitch checks in", 12f, MUTED).apply { setPadding(0, dp(3), 0, 0) })
        addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        val selectedInterval = LinearLayout(this@SettingsActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            setPadding(dp(10), 0, dp(8), 0)
            background = selectableBackground()
            intervalValue = text("", 14f, INK, true)
            addView(intervalValue)
            addView(text("⌄", 22f, PRIMARY).apply { setPadding(dp(8), 0, 0, 0) })
            setOnClickListener { showIntervalPicker() }
        }
        addView(selectedInterval, LinearLayout.LayoutParams(-2, dp(48)))
    }

    private fun makeSimpleRow(symbol: String, title: String, subtitle: String) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(4), dp(15), dp(4), dp(15))
        addView(icon(symbol))
        val labels = LinearLayout(this@SettingsActivity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, 0, 0)
        }
        labels.addView(text(title, 16f, INK, true))
        labels.addView(text(subtitle, 12f, MUTED).apply { setPadding(0, dp(3), 0, 0) })
        addView(labels)
    }

    private fun makeActiveHoursRow(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val mainRow = LinearLayout(this@SettingsActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(10), dp(4), dp(8))
            isClickable = true
            isFocusable = true
            background = selectableBackground()
            addView(icon("◷"))
            val labels = LinearLayout(this@SettingsActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), 0, dp(8), 0)
            }
            labels.addView(text("Active hours", 16f, INK, true))
            activeHoursValue = text("", 12f, MUTED).apply { setPadding(0, dp(3), 0, 0) }
            labels.addView(activeHoursValue)
            addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
            addView(text("⌄", 22f, PRIMARY))
            setOnClickListener { showActiveHoursPicker() }
        }
        addView(mainRow)
        activeTimeRow = LinearLayout(this@SettingsActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(50), 0, dp(4), dp(10))
        }
        activeTimeRow.addView(text("From", 12f, MUTED))
        startTimeButton = timeButton()
        startTimeButton.setOnClickListener { showTimePicker(isStart = true) }
        activeTimeRow.addView(startTimeButton, LinearLayout.LayoutParams(0, dp(42), 1f).apply {
            setMargins(dp(8), 0, dp(8), 0)
        })
        activeTimeRow.addView(text("to", 12f, MUTED))
        endTimeButton = timeButton()
        endTimeButton.setOnClickListener { showTimePicker(isStart = false) }
        activeTimeRow.addView(endTimeButton, LinearLayout.LayoutParams(0, dp(42), 1f).apply {
            setMargins(dp(8), 0, 0, 0)
        })
        addView(activeTimeRow)
    }

    private fun timeButton() = TextView(this).apply {
        gravity = Gravity.CENTER
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(PRIMARY)
        background = rounded(LAVENDER, dp(14))
    }

    private fun showActiveHoursPicker() {
        val options = arrayOf("All day", "Scheduled hours")
        val checked = if (AppState.allDay(this)) 0 else 1
        AlertDialog.Builder(this)
            .setTitle("When should reminders run?")
            .setSingleChoiceItems(options, checked) { dialog, which ->
                AppState.prefs(this).edit().putBoolean(AppState.ALL_DAY, which == 0).apply()
                dialog.dismiss()
                if (AppState.enabled(this)) TimerScheduler.reschedule(this)
                render()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showTimePicker(isStart: Boolean) {
        val minuteOfDay = if (isStart) AppState.activeStartMinute(this) else AppState.activeEndMinute(this)
        TimePickerDialog(this, { _, hour, minute ->
            val key = if (isStart) AppState.ACTIVE_START_MINUTE else AppState.ACTIVE_END_MINUTE
            AppState.prefs(this).edit().putInt(key, hour * 60 + minute).apply()
            if (AppState.enabled(this) && !AppState.waitingForBluetoothOn(this)) {
                TimerScheduler.reschedule(this)
            }
            render()
        }, minuteOfDay / 60, minuteOfDay % 60, android.text.format.DateFormat.is24HourFormat(this)).show()
    }

    private fun setCycleEnabled(enabled: Boolean) {
        if (!enabled) {
            TimerScheduler.disable(this)
            render()
            return
        }
        if (!allRequiredAccessReady()) {
            syncCycleSwitch(false)
            render()
            Toast.makeText(this, "Complete the setup items above, then start reminders.", Toast.LENGTH_LONG).show()
            return
        }
        when {
            !TimerScheduler.enable(this) -> {
                ReminderNotifications.showResult(this, "Could not start. Allow exact alarms and notifications in Android Settings.")
                syncCycleSwitch(false)
            }
            else -> ReminderNotifications.showResult(this, "Reminder cycle started. Next reminder in ${AppState.interval(this)} minutes.")
        }
        render()
    }

    private fun syncCycleSwitch(value: Boolean) {
        rendering = true
        cycleSwitch.isChecked = value
        rendering = false
    }

    private fun requestLockAdmin() {
        val component = ComponentName(this, SleepSwitchDeviceAdminReceiver::class.java)
        startActivity(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component)
            .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "SleepSwitch can use this optional permission only to lock the screen after a reminder expires. It cannot erase or manage your phone."))
    }

    private fun confirmRemoveLockAdmin() {
        AlertDialog.Builder(this)
            .setTitle("Turn off screen lock?")
            .setMessage("SleepSwitch will no longer lock the screen when a reminder expires.")
            .setNegativeButton("Keep enabled") { _, _ -> render() }
            .setPositiveButton("Turn off") { _, _ ->
                getSystemService(DevicePolicyManager::class.java)
                    .removeActiveAdmin(ComponentName(this, SleepSwitchDeviceAdminReceiver::class.java))
                render()
            }
            .show()
    }

    private fun render() {
        val active = AppState.enabled(this)
        val waiting = active && AppState.waitingForBluetoothOn(this)
        rendering = true
        cycleSwitch.isChecked = active
        lockSwitch.isChecked = isLockAdminActive()
        rendering = false
        status.text = when {
            waiting -> "Bluetooth is off · reminders paused"
            active -> "Reminder cycle is on"
            else -> "Reminder cycle is off"
        }
        val deadline = AppState.prefs(this).getLong(AppState.DEADLINE, 0L)
        next.text = if (waiting) "Checks resume when Bluetooth is turned on." else if (active && deadline > 0L) {
            "Next check-in · ${android.text.format.DateFormat.getTimeFormat(this).format(deadline)}"
        } else "Choose an interval, then start the cycle"
        startButton.text = if (active) "Stop reminders" else "Start reminders"
        setupCard.removeAllViews()
        setupCard.addView(text("Permissions & access", 17f, INK, true))
        setupCard.addView(text("Use each switch to open Android’s permission prompt or the exact settings page.", 13f, MUTED).apply { setPadding(0, dp(4), 0, dp(8)) })
        setupCard.addView(setupRow("Nearby devices", "Allow Bluetooth access", Build.VERSION.SDK_INT < 31 || checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED) { openBluetoothPermission() })
        setupCard.addView(setupRow("Notifications", "Allow reminder notifications", Build.VERSION.SDK_INT < 33 || checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) { openNotifications() })
        setupCard.addView(setupRow("Alarms & reminders", "Allow exact alarms", Build.VERSION.SDK_INT < 31 || getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms()) { openExactAlarm() })
        setupCard.addView(setupRow("Display over other apps", "Optional: show prompt over your current app", Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this)) { openOverlaySettings() })
        setupCard.addView(setupRow("Full-screen reminder", "Optional: show prompt over lock screen", Build.VERSION.SDK_INT < 34 || getSystemService(android.app.NotificationManager::class.java).canUseFullScreenIntent()) { openFullScreenSettings() })
        setupCard.addView(setupRow("Run after restart", "Android grants this automatically", true) {})
        intervalValue.text = "${AppState.interval(this)} min"
        val allDay = AppState.allDay(this)
        activeHoursValue.text = if (allDay) "Reminders can run at any time" else "Scheduled · ${formatTime(AppState.activeStartMinute(this))}–${formatTime(AppState.activeEndMinute(this))}"
        activeTimeRow.visibility = if (allDay) View.GONE else View.VISIBLE
        startTimeButton.text = formatTime(AppState.activeStartMinute(this))
        endTimeButton.text = formatTime(AppState.activeEndMinute(this))
        QuickSettingsTileService.refresh(this)
    }

    private fun allRequiredAccessReady(): Boolean =
        (Build.VERSION.SDK_INT < 31 || (checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED && getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms())) &&
            (Build.VERSION.SDK_INT < 33 || checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED)

    private fun isLockAdminActive(): Boolean = getSystemService(DevicePolicyManager::class.java)
        .isAdminActive(ComponentName(this, SleepSwitchDeviceAdminReceiver::class.java))

    private fun makeSwitch() = Switch(this).apply {
        thumbTintList = ColorStateList.valueOf(Color.WHITE)
        trackTintList = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(PRIMARY, 0xFFB7B3BF.toInt())
        )
    }

    private fun formatTime(minuteOfDay: Int): String {
        val calendar = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, minuteOfDay / 60)
            set(java.util.Calendar.MINUTE, minuteOfDay % 60)
        }
        return android.text.format.DateFormat.getTimeFormat(this).format(calendar.time)
    }

    private fun icon(glyph: String) = TextView(this).apply {
        text = glyph
        textSize = 22f
        gravity = Gravity.CENTER
        setTextColor(INK)
        layoutParams = LinearLayout.LayoutParams(dp(32), dp(40))
        contentDescription = null
    }

    private fun divider() = View(this).apply {
        setBackgroundColor(0xFFE7E4EC.toInt())
        layoutParams = LinearLayout.LayoutParams(-1, dp(1))
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
    }

    private fun selectableBackground(): android.graphics.drawable.Drawable? =
        if (Build.VERSION.SDK_INT >= 21) {
            android.util.TypedValue().let { value ->
                theme.resolveAttribute(android.R.attr.selectableItemBackground, value, true)
                getDrawable(value.resourceId)
            }
        } else null

    private fun showIntervalPicker() {
        val choices = intervals.map { "$it ${if (it == 1) "minute" else "minutes"}" }.toTypedArray()
        val checked = intervals.indexOf(AppState.interval(this)).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("Reminder interval")
            .setSingleChoiceItems(choices, checked) { dialog, which ->
                val minutes = intervals[which]
                AppState.prefs(this).edit().putInt(AppState.INTERVAL_MINUTES, minutes).apply()
                if (AppState.enabled(this)) TimerScheduler.reschedule(this)
                dialog.dismiss()
                render()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAccessPrivacyDialog() {
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), dp(12))
        }
        addDisclosureSection(body, "1. What SleepSwitch does", listOf(
            "Schedules local check-in reminders and shows notifications or the optional on-screen prompt.",
            "Checks Bluetooth and requests Bluetooth shutdown only where Android allows it.",
            "If you enable device admin, uses its single force-lock policy after an unanswered reminder. It cannot power off, erase, unlock, or manage the phone."
        ))
        addDisclosureSection(body, "2. Permissions and access", listOf(
            "Nearby devices (BLUETOOTH_CONNECT; legacy Bluetooth permissions on older Android): check Bluetooth and request shutdown.",
            "Alarms & reminders (SCHEDULE_EXACT_ALARM): schedule check-ins at the selected interval.",
            "Notifications (POST_NOTIFICATIONS) and full-screen alerts: show reminders and response controls.",
            "Display over other apps (SYSTEM_ALERT_WINDOW): show the reminder prompt above the current app when you are using another app.",
            "Full-screen reminders (USE_FULL_SCREEN_INTENT): allow the prompt to open over the lock screen when Android permits it.",
            "Run after restart (RECEIVE_BOOT_COMPLETED): restore an active timer after reboot or app update.",
            "Device admin (optional): force-lock only, after the reminder response window expires."
        ))
        addDisclosureSection(body, "3. Privacy", listOf(
            "No Internet permission; timer preferences stay on this device and app data backup is disabled.",
            "No access to contacts, photos, location, microphone, storage, or accessibility services.",
            "Does not read screen contents or track taps. Android controls permission grants and device actions."
        ))
        val scroll = ScrollView(this).apply { addView(body) }
        AlertDialog.Builder(this, android.R.style.Theme_Material_Light_Dialog_Alert)
            .setTitle("Access & privacy")
            .setView(scroll)
            .setPositiveButton("Done", null)
            .show()
    }

    private fun addDisclosureSection(parent: LinearLayout, title: String, items: List<String>) {
        parent.addView(text(title, 15f, INK, true).apply {
            setPadding(0, dp(10), 0, dp(6))
        })
        items.forEach { item ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.TOP
                setPadding(dp(6), dp(4), 0, dp(4))
            }
            row.addView(text("•", 14f, PRIMARY, true).apply { setPadding(0, 0, dp(10), 0) })
            row.addView(text(item, 13f, MUTED), LinearLayout.LayoutParams(0, -2, 1f))
            parent.addView(row)
        }
    }

    private fun topMargin(top: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = top }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val PAGE = 0xFFFBF9FE.toInt()
        private const val INK = 0xFF17131F.toInt()
        private const val MUTED = 0xFF625E69.toInt()
        private const val LAVENDER = 0xFFF0EAF8.toInt()
        private const val PRIMARY = 0xFF6337B4.toInt()
    }
}
