package com.incognitodevraj.sleepswitch

import android.app.Activity
import android.app.AlertDialog
import android.app.StatusBarManager
import android.app.TimePickerDialog
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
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
    private lateinit var lockCard: View
    private lateinit var modeValue: TextView
    private lateinit var modeDescription: TextView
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
    private var pendingLockEnable = false
    private var pendingAlwaysMode = false
    private var pendingStartAfterExactAlarm = false
    private var onboardingActive = false
    private var onboardingAwaitingSettings = false
    private var onboardingStep = 0
    private var startAfterOnboarding = false
    private var awaitingNotificationSettings = false
    private var startAfterBluetoothGrant = false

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

        content.addView(makeOperatingModeCard())
        content.addView(makeCycleCard(), topMargin(dp(12)))
        content.addView(makePreferenceRows(), topMargin(dp(20)))
        lockCard = makeLockCard()
        content.addView(lockCard, topMargin(dp(12)))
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
        window.decorView.post {
            ReminderNotifications.prepareFirstRun(this)
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestNotificationAccessImmediately()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (awaitingNotificationSettings) {
            awaitingNotificationSettings = false
            if (!hasNotificationAccess()) showNotificationAccessRequired()
        }
        if (onboardingAwaitingSettings) {
            onboardingAwaitingSettings = false
            advanceOnboarding()
        }
        if (isLockAdminActive()) {
            if (pendingLockEnable) AppState.prefs(this).edit().putBoolean(AppState.LOCK_ON_EXPIRY, true).apply()
            if (pendingAlwaysMode) {
                AppState.prefs(this).edit().putString(AppState.OPERATING_MODE, AppState.MODE_ALWAYS).apply()
                if (AppState.enabled(this)) TimerScheduler.enable(this)
            }
        }
        pendingLockEnable = false
        pendingAlwaysMode = false
        if (pendingStartAfterExactAlarm) {
            pendingStartAfterExactAlarm = false
            if (canScheduleExactAlarms() && otherRequiredAccessReady()) {
                setCycleEnabled(true)
                return
            }
            Toast.makeText(this, "Allow Alarms & reminders, then tap Start reminders again.", Toast.LENGTH_LONG).show()
        }
        if (AppState.enabled(this) && !AppState.waitingForBluetoothOn(this)) {
            val deadline = AppState.prefs(this).getLong(AppState.DEADLINE, 0L)
            if (deadline <= System.currentTimeMillis() && canScheduleExactAlarms()) {
                TimerScheduler.reschedule(this)
            }
        }
        if (::status.isInitialized) render()
    }

    private fun makeOperatingModeCard(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(14), dp(16), dp(14))
        background = rounded(Color.WHITE, dp(18))
        addView(text("Operating mode", 17f, INK, true))
        addView(text("Choose when the timer runs and what happens when it expires.", 12f, MUTED).apply { setPadding(0, dp(3), 0, dp(8)) })
        modeDescription = text("", 12f, MUTED).apply { setPadding(0, dp(7), 0, 0) }
        val row = LinearLayout(this@SettingsActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            background = selectableBackground()
            setPadding(dp(2), dp(8), dp(2), dp(8))
            addView(text("Mode", 15f, INK, true), LinearLayout.LayoutParams(0, -2, 1f))
            modeValue = text("", 14f, PRIMARY, true)
            addView(modeValue)
            setOnClickListener { chooseOperatingMode() }
        }
        addView(row)
        addView(modeDescription)
    }

    private fun chooseOperatingMode() {
        val choices = arrayOf("Bluetooth-dependent (default)", "Always active")
        AlertDialog.Builder(this)
            .setTitle("Operating mode")
            .setSingleChoiceItems(choices, if (AppState.alwaysActive(this)) 1 else 0) { dialog, which ->
                dialog.dismiss()
                if (which == 1 && !isLockAdminActive()) {
                    pendingAlwaysMode = true
                    requestLockAdmin()
                    return@setSingleChoiceItems
                }
                AppState.prefs(this).edit().putString(
                    AppState.OPERATING_MODE,
                    if (which == 1) AppState.MODE_ALWAYS else AppState.MODE_BLUETOOTH
                ).apply()
                if (AppState.enabled(this)) TimerScheduler.enable(this)
                render()
            }
            .setNegativeButton("Cancel", null)
            .show()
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
        setPadding(dp(18), dp(14), dp(18), dp(12))
        background = rounded(Color.WHITE, dp(20))
        setupCard = this
    }

    private fun setupRow(title: String, detail: String, ready: Boolean, action: () -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(9), 0, dp(9))
            val labels = LinearLayout(this@SettingsActivity).apply { orientation = LinearLayout.VERTICAL }
            labels.addView(text(title, 14f, INK, true))
            labels.addView(text(if (ready) "Ready" else detail, 12f, if (ready) PRIMARY else MUTED).apply { setPadding(0, dp(2), 0, 0) })
            addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
            addView(TextView(this@SettingsActivity).apply {
                text = if (ready) "Allowed" else "Open"
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (ready) PRIMARY else Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(7), dp(12), dp(7))
                background = rounded(if (ready) LAVENDER else PRIMARY, dp(20))
                isEnabled = !ready
                contentDescription = "$title access: ${if (ready) "allowed" else "open settings"}"
                setOnClickListener { action(); post { render() } }
            })
        }

    private fun openAppDetails() = startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    private fun openExactAlarm() = startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
    private fun hasNotificationAccess() = Build.VERSION.SDK_INT < 33 ||
        checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED

    private fun requestNotificationAccessImmediately() {
        val permission = android.Manifest.permission.POST_NOTIFICATIONS
        val askedBefore = AppState.prefs(this).getBoolean(AppState.NOTIFICATION_PERMISSION_REQUESTED, false)
        if (!askedBefore || shouldShowRequestPermissionRationale(permission)) {
            AppState.prefs(this).edit().putBoolean(AppState.NOTIFICATION_PERMISSION_REQUESTED, true).apply()
            requestPermissions(arrayOf(permission), 4202)
        } else showNotificationAccessRequired()
    }

    private fun showNotificationAccessRequired() {
        if (hasNotificationAccess() || isFinishing) return
        AlertDialog.Builder(this)
            .setTitle("Allow notifications to continue")
            .setMessage("SleepSwitch needs notification access for locked-screen reminders and a fallback if Android blocks the dialogue. Android has stopped showing the permission prompt, so enable Notifications in SleepSwitch app settings.")
            .setPositiveButton("Open notification settings") { _, _ ->
                awaitingNotificationSettings = true
                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            }
            .setCancelable(false)
            .show()
    }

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
        setPadding(dp(16), dp(14), dp(16), dp(8))
        background = rounded(Color.WHITE, dp(20))
        addView(text("Schedule", 17f, INK, true).apply { setPadding(0, 0, 0, dp(5)) })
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
        labels.addView(text("Lock after reminder", 16f, INK, true))
        labels.addView(text("Requires Device Administrator access", 12f, MUTED).apply { setPadding(0, dp(3), 0, 0) })
        lockRow.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        lockSwitch = makeSwitch()
        lockSwitch.isChecked = AppState.prefs(this@SettingsActivity).getBoolean(AppState.LOCK_ON_EXPIRY, false) && isLockAdminActive()
        lockRow.addView(lockSwitch)
        addView(lockRow)
        lockSwitch.setOnCheckedChangeListener { _, checked ->
            if (rendering) return@setOnCheckedChangeListener
            if (checked) {
                if (isLockAdminActive()) AppState.prefs(this@SettingsActivity).edit().putBoolean(AppState.LOCK_ON_EXPIRY, true).apply()
                else { pendingLockEnable = true; requestLockAdmin() }
            } else {
                AppState.prefs(this@SettingsActivity).edit().putBoolean(AppState.LOCK_ON_EXPIRY, false).apply()
                if (isLockAdminActive()) confirmRemoveLockAdmin()
            }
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

    private fun beginOnboarding(startAfter: Boolean = false) {
        if (isSetupComplete()) {
            if (startAfter) setCycleEnabled(true)
            return
        }
        startAfterOnboarding = startAfterOnboarding || startAfter
        if (onboardingActive) return
        onboardingActive = true
        AlertDialog.Builder(this)
            .setTitle("Set up SleepSwitch")
            .setMessage(
                "We’ll check only the access this timer needs, one step at a time, then help add its Quick Settings tile.\n\n" +
                    "SleepSwitch uses one-shot alarms, not a permanent service. Shorter intervals can use more battery; your interval stays unchanged. " +
                    "Phone-lock permission is only requested if you choose a mode that needs it."
            )
            .setPositiveButton("Start setup") { _, _ ->
                onboardingStep = 0
                advanceOnboarding()
            }
            .setCancelable(false)
            .show()
    }

    private fun advanceOnboarding() {
        if (!onboardingActive || isFinishing) return
        while (true) {
            when (onboardingStep) {
                0 -> {
                    if (!hasNotificationAccess()) return showNotificationAccessRequired()
                    onboardingStep++
                }
                1 -> {
                    val ready = Build.VERSION.SDK_INT < 31 || checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    if (ready) onboardingStep++ else return showOnboardingPermission(
                        "Nearby devices",
                        "SleepSwitch checks Bluetooth and, in Bluetooth-dependent mode, requests that it turn Bluetooth off after an unanswered reminder.",
                        android.Manifest.permission.BLUETOOTH_CONNECT,
                        4201
                    )
                }
                2 -> {
                    if (canScheduleExactAlarms()) {
                        onboardingStep++
                        continue
                    }
                    AlertDialog.Builder(this)
                        .setTitle("Allow exact alarms")
                        .setMessage("SleepSwitch needs Alarms & reminders so each check-in can run at the interval you chose, including when the screen is off.")
                        .setPositiveButton("Open settings") { _, _ ->
                            onboardingAwaitingSettings = true
                            runCatching { openExactAlarm() }.onFailure { onboardingAwaitingSettings = false }
                        }
                        .setCancelable(false)
                        .show()
                    return
                }
                3 -> {
                    if (Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this)) {
                        onboardingStep++
                        continue
                    }
                    AlertDialog.Builder(this)
                        .setTitle("Optional: show the check-in pop-up")
                        .setMessage("This access can help show the check-in over another app. Android may still restrict background pop-ups, so SleepSwitch keeps a notification fallback. You can enable this later in Access.")
                        .setPositiveButton("Enable pop-up") { _, _ ->
                            onboardingAwaitingSettings = true
                            runCatching { openOverlaySettings() }.onFailure { onboardingAwaitingSettings = false }
                        }
                        .setNegativeButton("Use notifications") { _, _ -> onboardingStep++; advanceOnboarding() }
                        .setCancelable(false)
                        .show()
                    return
                }
                4 -> {
                    if (!isXiaomiDevice()) {
                        onboardingStep++
                        continue
                    }
                    return showXiaomiSettingStep(
                        "Battery: No restrictions",
                        "Open SleepSwitch App info, tap Battery, then choose No restrictions. This keeps HyperOS from putting the timer to sleep.",
                        ::openAppDetails
                    )
                }
                5 -> {
                    if (!isXiaomiDevice()) {
                        onboardingStep++
                        continue
                    }
                    return showXiaomiSettingStep(
                        "Background autostart",
                        "Open Xiaomi Background autostart and turn on SleepSwitch. This is a separate Xiaomi setting.",
                        ::openXiaomiAutostart
                    )
                }
                6 -> {
                    if (!isXiaomiDevice()) {
                        onboardingStep++
                        continue
                    }
                    return showXiaomiSettingStep(
                        "Open windows in background",
                        "Open SleepSwitch App info, choose Other permissions, then allow Open new windows while running in the background.",
                        ::openAppDetails
                    )
                }
                7 -> return showTileOnboarding()
                else -> return completeOnboarding()
            }
        }
    }

    private fun showXiaomiSettingStep(title: String, explanation: String, openSetting: () -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(explanation)
            .setPositiveButton("Open setting") { _, _ ->
                onboardingAwaitingSettings = true
                runCatching { openSetting() }.onFailure { onboardingAwaitingSettings = false }
            }
            .setNegativeButton("Skip this step") { _, _ -> onboardingStep++; advanceOnboarding() }
            .setCancelable(false)
            .show()
    }

    private fun showOnboardingPermission(title: String, explanation: String, permission: String, requestCode: Int) {
        AlertDialog.Builder(this)
            .setTitle("Allow $title")
            .setMessage(explanation)
            .setPositiveButton("Allow") { _, _ -> requestPermissions(arrayOf(permission), requestCode) }
            .setCancelable(false)
            .show()
    }

    private fun showBluetoothAccessRequired() {
        AlertDialog.Builder(this)
            .setTitle("Allow Nearby devices")
            .setMessage("SleepSwitch can’t check Bluetooth or start the selected timer mode until Nearby devices access is allowed.")
            .setPositiveButton("Ask again") { _, _ -> requestPermissions(arrayOf(android.Manifest.permission.BLUETOOTH_CONNECT), 4201) }
            .setNegativeButton("Open app settings") { _, _ ->
                onboardingAwaitingSettings = true
                openAppDetails()
            }
            .setCancelable(false)
            .show()
    }

    private fun showTileOnboarding() {
        if (Build.VERSION.SDK_INT >= 33) {
            AlertDialog.Builder(this)
                .setTitle("Add the Quick Settings tile")
                .setMessage("Add SleepSwitch to the Control Center so you can start or stop reminders without opening the app.")
                .setPositiveButton("Add tile") { _, _ -> requestTileAdd() }
                .setNegativeButton("Continue to tile placement") { _, _ -> showManualTileGuide() }
                .setCancelable(false)
                .show()
        } else showManualTileGuide()
    }

    private fun requestTileAdd() {
        runCatching {
            getSystemService(StatusBarManager::class.java).requestAddTileService(
                ComponentName(this, QuickSettingsTileService::class.java),
                "SleepSwitch",
                Icon.createWithResource(this, R.drawable.ic_sleepswitch_tile),
                mainExecutor
            ) { result ->
                when (result) {
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED,
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> showManualTileGuide()
                    else -> showManualTileGuide()
                }
            }
        }.onFailure { showManualTileGuide() }
    }

    private fun showManualTileGuide() {
        AlertDialog.Builder(this)
            .setTitle("Place SleepSwitch on the first tile page")
            .setMessage("1. Swipe down twice to open Control Center.\n2. Tap Edit or the pencil.\n3. Find SleepSwitch in available tiles.\n4. Press and drag it into the active tiles, near the front.\n5. Tap Done, then return here.")
            .setPositiveButton("I placed the tile") { _, _ -> completeOnboarding() }
            .setCancelable(false)
            .show()
    }

    private fun completeOnboarding() {
        onboardingActive = false
        AppState.prefs(this).edit()
            .putBoolean(AppState.SETUP_COMPLETE, true)
            .putInt(AppState.SETUP_FLOW_VERSION, 2)
            .apply()
        render()
        if (startAfterOnboarding) {
            startAfterOnboarding = false
            setCycleEnabled(true)
        }
    }

    private fun isXiaomiDevice() =
        Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true) ||
            Build.BRAND.equals("Redmi", ignoreCase = true) ||
            Build.BRAND.equals("POCO", ignoreCase = true)

    private fun isSetupComplete() = AppState.prefs(this).getInt(AppState.SETUP_FLOW_VERSION, 0) >= 2

    private fun openXiaomiAutostart() {
        val intent = Intent("miui.intent.action.OP_AUTO_START").setPackage("com.miui.securitycenter")
        runCatching { startActivity(intent) }.onFailure { openAppDetails() }
    }

    @Deprecated("Permission results are forwarded to the setup flow")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 4202) {
            if (!hasNotificationAccess()) showNotificationAccessRequired()
            render()
            return
        }
        if (requestCode == 4201) {
            val granted = grantResults.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (granted) {
                if (onboardingActive) {
                    onboardingStep++
                    advanceOnboarding()
                } else if (startAfterBluetoothGrant) {
                    startAfterBluetoothGrant = false
                    setCycleEnabled(true)
                }
            } else showBluetoothAccessRequired()
            render()
        }
    }

    private fun setCycleEnabled(enabled: Boolean) {
        if (enabled && isSetupComplete() && Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            syncCycleSwitch(false)
            startAfterBluetoothGrant = true
            requestPermissions(arrayOf(android.Manifest.permission.BLUETOOTH_CONNECT), 4201)
            return
        }
        if (enabled && !isSetupComplete()) {
            syncCycleSwitch(false)
            beginOnboarding(startAfter = true)
            return
        }
        if (!enabled) {
            TimerScheduler.disable(this)
            render()
            return
        }
        if (!canScheduleExactAlarms()) {
            pendingStartAfterExactAlarm = true
            syncCycleSwitch(false)
            runCatching { openExactAlarm() }.onFailure {
                pendingStartAfterExactAlarm = false
                openAppDetails()
                Toast.makeText(this, "Enable Alarms & reminders for SleepSwitch, then start again.", Toast.LENGTH_LONG).show()
            }
            return
        }
        if (!otherRequiredAccessReady()) {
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
            else -> {
                val message = if (AppState.waitingForBluetoothOn(this)) {
                    "Reminder cycle is on. Checks start when Bluetooth is turned on."
                } else {
                    val deadline = AppState.prefs(this).getLong(AppState.DEADLINE, 0L)
                    val time = if (deadline > 0L) android.text.format.DateFormat.getTimeFormat(this).format(deadline) else "later"
                    "Reminder cycle started. Next check-in at $time."
                }
                ReminderNotifications.showResult(this, message)
            }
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
                if (pendingAlwaysMode || AppState.alwaysActive(this)) "Always active mode requires this permission to lock the screen when a reminder expires. It cannot erase or manage your phone." else "SleepSwitch uses this optional permission only to lock the screen after a reminder expires. It cannot erase or manage your phone."))
    }

    private fun confirmRemoveLockAdmin() {
        if (AppState.alwaysActive(this)) {
            AlertDialog.Builder(this)
                .setTitle("Always active needs screen lock")
                .setMessage("Switch to Bluetooth-dependent mode before deactivating Device Administrator.")
                .setNegativeButton("Keep enabled", null)
                .setPositiveButton("Switch mode and deactivate") { _, _ ->
                    AppState.prefs(this).edit().putString(AppState.OPERATING_MODE, AppState.MODE_BLUETOOTH).putBoolean(AppState.LOCK_ON_EXPIRY, false).apply()
                    getSystemService(DevicePolicyManager::class.java).removeActiveAdmin(ComponentName(this, SleepSwitchDeviceAdminReceiver::class.java))
                    if (AppState.enabled(this)) TimerScheduler.enable(this)
                    render()
                }
                .show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Turn off screen lock?")
            .setMessage("SleepSwitch will no longer lock the screen when a reminder expires.")
            .setNegativeButton("Keep enabled") { _, _ ->
                AppState.prefs(this).edit().putBoolean(AppState.LOCK_ON_EXPIRY, true).apply()
                render()
            }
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
        lockSwitch.isChecked = AppState.prefs(this).getBoolean(AppState.LOCK_ON_EXPIRY, false) && isLockAdminActive()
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
        modeValue.text = if (AppState.alwaysActive(this)) "Always active" else "Bluetooth-dependent"
        modeDescription.text = if (AppState.alwaysActive(this)) {
            "Runs with Bluetooth off or on. At expiry it locks the phone and requests Bluetooth off."
        } else {
            "Runs only while Bluetooth is on. At expiry it turns Bluetooth off; screen lock is optional."
        }
        lockCard.visibility = if (AppState.alwaysActive(this)) View.GONE else View.VISIBLE
        setupCard.removeAllViews()
        setupCard.addView(text("Access", 17f, INK, true))
        setupCard.addView(text("Only the access needed for your Android version and selected features.", 13f, MUTED).apply { setPadding(0, dp(4), 0, dp(6)) })
        setupCard.addView(setupRow("Nearby devices", "Allow Bluetooth access", Build.VERSION.SDK_INT < 31 || checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED) { openBluetoothPermission() })
        setupCard.addView(setupRow("Notifications", "Allow reminder notifications", Build.VERSION.SDK_INT < 33 || checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) { openNotifications() })
        setupCard.addView(setupRow("Alarms & reminders", "Allow exact alarms", Build.VERSION.SDK_INT < 31 || getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms()) { openExactAlarm() })
        setupCard.addView(setupRow("Display over other apps · optional", "Use notifications if you prefer", Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this)) { openOverlaySettings() })
        if (isXiaomiDevice()) {
            setupCard.addView(divider())
            setupCard.addView(text("Redmi / POCO background access", 14f, INK, true).apply { setPadding(0, dp(9), 0, dp(2)) })
            setupCard.addView(text("Review Xiaomi battery, autostart, and background-window settings one at a time.", 12f, MUTED).apply { setPadding(0, 0, 0, dp(4)) })
            setupCard.addView(setupRow("Review device settings", "Xiaomi-specific guidance", false) {
                onboardingActive = true
                onboardingStep = 4
                advanceOnboarding()
            })
        }
        if (AppState.alwaysActive(this)) {
            val adminActive = isLockAdminActive()
            setupCard.addView(setupRow("Device Administrator", "Required to lock the phone at expiry", adminActive) {
                if (adminActive) confirmRemoveLockAdmin() else { pendingAlwaysMode = true; requestLockAdmin() }
            })
        }
        intervalValue.text = "${AppState.interval(this)} min"
        val allDay = AppState.allDay(this)
        activeHoursValue.text = if (allDay) "Reminders can run at any time" else "Scheduled · ${formatTime(AppState.activeStartMinute(this))}–${formatTime(AppState.activeEndMinute(this))}"
        activeTimeRow.visibility = if (allDay) View.GONE else View.VISIBLE
        startTimeButton.text = formatTime(AppState.activeStartMinute(this))
        endTimeButton.text = formatTime(AppState.activeEndMinute(this))
        QuickSettingsTileService.refresh(this)
    }

    private fun canScheduleExactAlarms(): Boolean = Build.VERSION.SDK_INT < 31 || getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms()

    private fun otherRequiredAccessReady(): Boolean =
        (Build.VERSION.SDK_INT < 31 || checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED) &&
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
            "Nearby devices (BLUETOOTH_CONNECT; legacy Bluetooth permissions on older Android): check Bluetooth and request shutdown where Android permits it.",
            "Alarms & reminders (SCHEDULE_EXACT_ALARM): schedule check-ins at the selected interval.",
            "Notifications (POST_NOTIFICATIONS): show reminders and response controls when a dialog cannot be shown.",
            "Display over other apps (SYSTEM_ALERT_WINDOW): show the reminder prompt above the current app when you are using another app.",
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
