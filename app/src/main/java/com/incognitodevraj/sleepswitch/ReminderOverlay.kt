package com.incognitodevraj.sleepswitch

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.CountDownTimer
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/** Shows the unlocked reminder above the current app without starting a task. */
object ReminderOverlay {
    private var windowManager: WindowManager? = null
    private var root: FrameLayout? = null
    private var timer: CountDownTimer? = null

    fun show(context: Context, generation: Long): Boolean {
        if (!Settings.canDrawOverlays(context)) return false
        dismiss()

        val app = context.applicationContext
        val wm = app.getSystemService(WindowManager::class.java) ?: return false
        val density = app.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }

        val remaining = (AppState.prefs(app).getLong(AppState.DEADLINE, 0L) - System.currentTimeMillis())
            .coerceIn(1_000L, AppState.grace(app) * 1_000L)
        val shade = FrameLayout(app).apply {
            setBackgroundColor(0x990A0912.toInt())
            isClickable = true
            isFocusable = false
        }
        val card = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(26), dp(28), dp(26), dp(28))
            background = rounded(Color.WHITE, 30)
        }
        card.addView(TextView(app).apply {
            text = "Still using your phone?"
            textSize = 23f
            setTextColor(0xFF17142D.toInt())
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        })
        val countdown = TextView(app).apply {
            textSize = 16f
            setTextColor(0xFF565260.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(20))
        }
        card.addView(countdown)
        card.addView(TextView(app).apply {
            text = "I’m\nusing it"
            textSize = 23f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = rounded(0xFF456BEB.toInt(), 200)
            contentDescription = "I’m using it. Restart the reminder timer."
            setOnClickListener {
                app.sendBroadcast(Intent(app, ReminderAlarmReceiver::class.java)
                    .setAction(ReminderAlarmReceiver.ACTION_USING_IT)
                    .putExtra(AppState.GENERATION, generation))
                dismiss()
            }
        }, LinearLayout.LayoutParams(dp(176), dp(176)))

        shade.addView(card, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER).apply {
            leftMargin = dp(28)
            rightMargin = dp(28)
        })
        val params = WindowManager.LayoutParams(
            -1,
            -1,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }

        return try {
            wm.addView(shade, params)
            windowManager = wm
            root = shade
            timer = object : CountDownTimer(remaining, 1_000L) {
                override fun onTick(millisUntilFinished: Long) {
                    val state = AppState.prefs(app)
                    if (!state.getBoolean(AppState.ENABLED, false) ||
                        state.getLong(AppState.GENERATION, -1L) != generation ||
                        state.getString(AppState.PHASE, "") != AppState.GRACE
                    ) {
                        dismiss()
                        return
                    }
                    countdown.text = "Tap the button to continue · ${((millisUntilFinished + 999) / 1_000)}s"
                }

                override fun onFinish() = dismiss()
            }.start()
            true
        } catch (_: Exception) {
            dismiss()
            false
        }
    }

    fun dismiss() {
        timer?.cancel()
        timer = null
        val oldRoot = root
        val oldManager = windowManager
        root = null
        windowManager = null
        if (oldRoot != null && oldManager != null) runCatching { oldManager.removeView(oldRoot) }
    }
}
