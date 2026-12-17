package com.incognitodevraj.sleepswitch

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*

/** Preferences shown when the user opens the tile's expanded settings. */
class SettingsActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var next: TextView
    private lateinit var toggle: Button
    private lateinit var lockScreen: Button
    private lateinit var popupPermission: Button
    private val intervals = intArrayOf(1, 2, 5, 10, 15, 30, 40, 60)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = dp(24)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, dp(28), pad, dp(24))
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.rgb(15, 13, 30))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_sleepswitch_tile)
            imageTintList = android.content.res.ColorStateList.valueOf(Color.rgb(202, 174, 255))
            contentDescription = "SleepSwitch moon logo"
        }, LinearLayout.LayoutParams(dp(42), dp(42)))
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, 0, 0) }
        titles.addView(label("SleepSwitch", 25f, Color.WHITE, bold = true))
        titles.addView(label("Quick Settings", 14f, 0xFFB9B4CC.toInt()))
        header.addView(titles)
        root.addView(header)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(18))
            background = rounded(0xFF252238.toInt(), dp(22))
        }
        status = label("", 19f, Color.WHITE, bold = true)
        card.addView(status)
        next = label("", 14f, 0xFFD0CCDA.toInt()).apply { setPadding(0, dp(5), 0, 0) }
        card.addView(next)
        root.addView(card, spacedTop(dp(24)))

        val intervalCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(17), dp(20), dp(18))
            background = rounded(0xFF252238.toInt(), dp(22))
        }
        intervalCard.addView(label("Reminder interval", 17f, Color.WHITE, bold = true))
        intervalCard.addView(label("How often SleepSwitch checks in", 13f, 0xFFB9B4CC.toInt()).apply {
            setPadding(0, dp(4), 0, dp(8))
        })

        val choices = intervals.map { "Every $it ${if (it == 1) "minute" else "minutes"}" }
        val spinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@SettingsActivity, android.R.layout.simple_spinner_item, choices).also {
                it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            }
            backgroundTintList = android.content.res.ColorStateList.valueOf(0xFFB89AFF.toInt())
            val current = AppState.interval(this@SettingsActivity)
            setSelection(intervals.indexOf(current).takeIf { it >= 0 } ?: intervals.indexOf(15))
        }
        intervalCard.addView(spinner, LinearLayout.LayoutParams(-1, dp(48)))
        spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                val minutes = intervals[position]
                if (minutes != AppState.interval(this@SettingsActivity)) {
                    AppState.prefs(this@SettingsActivity).edit().putInt(AppState.INTERVAL_MINUTES, minutes).apply()
                    if (AppState.enabled(this@SettingsActivity)) TimerScheduler.reschedule(this@SettingsActivity)
                    render()
                }
            }
        }
        root.addView(intervalCard, spacedTop(dp(14)))

        root.addView(label("Grace period", 15f, Color.WHITE, bold = true).apply {
            setPadding(dp(4), dp(20), 0, dp(4))
        })
        root.addView(label("30 seconds to respond to each reminder", 13f, 0xFFB9B4CC.toInt()).apply {
            setPadding(dp(4), 0, 0, 0)
        })
        root.addView(label("On-screen reminder popup", 15f, Color.WHITE, bold = true).apply {
            setPadding(dp(4), dp(18), 0, dp(4))
        })
        root.addView(label(
            "Allow SleepSwitch to show the large response button over your current app.",
            13f,
            0xFFB9B4CC.toInt()
        ).apply { setPadding(dp(4), 0, dp(4), 0) })
        popupPermission = Button(this).apply {
            isAllCaps = false
            setOnClickListener {
                if (android.os.Build.VERSION.SDK_INT >= 23 && !android.provider.Settings.canDrawOverlays(this@SettingsActivity)) {
                    startActivity(Intent(
                        android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:$packageName")
                    ))
                } else {
                    Toast.makeText(this@SettingsActivity, "On-screen prompts are enabled.", Toast.LENGTH_SHORT).show()
                }
            }
        }
        root.addView(popupPermission, spacedTop(dp(8)))
        if (android.os.Build.VERSION.SDK_INT >= 33 && applicationInfo.targetSdkVersion >= 33) {
            root.addView(label(
                "Android requires Bluetooth to be turned off manually. If you do not respond, the notification opens Bluetooth controls.",
                13f,
                0xFFFFD38A.toInt()
            ).apply { setPadding(dp(4), dp(14), dp(4), 0) })
        }

        root.addView(label("Lock screen before Bluetooth turns off", 15f, Color.WHITE, bold = true).apply {
            setPadding(dp(4), dp(20), 0, dp(4))
        })
        root.addView(label(
            "Optional. Enable SleepSwitch as a device admin to let it lock the screen before shutdown.",
            13f,
            0xFFB9B4CC.toInt()
        ).apply { setPadding(dp(4), 0, dp(4), 0) })
        lockScreen = Button(this).apply {
            isAllCaps = false
            setOnClickListener {
                if (isLockAdminActive()) {
                    Toast.makeText(this@SettingsActivity, "Screen lock is enabled.", Toast.LENGTH_SHORT).show()
                } else {
                    val component = ComponentName(this@SettingsActivity, SleepSwitchDeviceAdminReceiver::class.java)
                    startActivity(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                        .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component)
                        .putExtra(
                            DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                            "SleepSwitch can lock the screen immediately before it attempts to turn Bluetooth off."
                        ))
                }
            }
        }
        root.addView(lockScreen, spacedTop(dp(8)))

        toggle = Button(this).apply {
            isAllCaps = false
            textSize = 16f
            setTextColor(Color.WHITE)
            background = rounded(0xFF7546F5.toInt(), dp(28))
            setOnClickListener {
                if (AppState.enabled(this@SettingsActivity)) {
                    TimerScheduler.disable(this@SettingsActivity)
                } else if (TimerScheduler.enable(this@SettingsActivity)) {
                    ReminderNotifications.showResult(
                        this@SettingsActivity,
                        "Reminder cycle started. Next reminder in ${AppState.interval(this@SettingsActivity)} minutes."
                    )
                } else {
                    ReminderNotifications.showResult(
                        this@SettingsActivity,
                        "Could not start. Allow exact alarms and notifications in system settings."
                    )
                }
                render()
            }
        }
        root.addView(toggle, spacedTop(dp(22)).apply { height = dp(52) })

        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        })
        render()
    }

    override fun onResume() {
        super.onResume()
        if (::status.isInitialized) render()
    }

    private fun render() {
        val active = AppState.enabled(this)
        val waiting = active && AppState.waitingForBluetoothOn(this)
        status.text = when {
            waiting -> "Waiting for Bluetooth"
            active -> "Reminder cycle is on"
            else -> "Reminder cycle is off"
        }
        val deadline = AppState.prefs(this).getLong(AppState.DEADLINE, 0L)
        next.text = if (waiting) {
            "Reminder checks resume when Bluetooth is turned on."
        } else if (active && deadline > 0L) {
            "Next reminder · ${android.text.format.DateFormat.getTimeFormat(this).format(deadline)}"
        } else {
            "Choose an interval, then start the cycle"
        }
        toggle.text = if (active) "Stop reminders" else "Start reminders"
        if (::lockScreen.isInitialized) {
            lockScreen.text = if (isLockAdminActive()) "Screen lock enabled" else "Enable screen lock"
        }
        if (::popupPermission.isInitialized) {
            popupPermission.text = if (android.os.Build.VERSION.SDK_INT < 23 || android.provider.Settings.canDrawOverlays(this)) {
                "On-screen prompt enabled"
            } else {
                "Enable on-screen prompt"
            }
        }
        QuickSettingsTileService.refresh(this)
    }

    private fun isLockAdminActive(): Boolean {
        val policy = getSystemService(DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return policy.isAdminActive(ComponentName(this, SleepSwitchDeviceAdminReceiver::class.java))
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
    }

    private fun spacedTop(top: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = top }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
