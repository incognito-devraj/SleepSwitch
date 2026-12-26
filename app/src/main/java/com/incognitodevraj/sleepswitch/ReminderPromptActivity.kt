package com.incognitodevraj.sleepswitch

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.CountDownTimer
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

class ReminderPromptActivity : Activity() {
    private var timer: CountDownTimer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )

        val generation = intent.getLongExtra(AppState.GENERATION, -1L)
        val remainingMillis = (AppState.prefs(this).getLong(AppState.DEADLINE, 0L) - System.currentTimeMillis())
            .coerceIn(1_000L, AppState.grace(this) * 1_000L)

        val overlay = FrameLayout(this).apply {
            setBackgroundColor(0x990A0912.toInt())
            setOnClickListener { }
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(30), dp(28), dp(30))
            background = rounded(Color.WHITE, dp(32))
            elevation = dp(16).toFloat()
        }
        card.setOnClickListener { }

        card.addView(TextView(this).apply {
            text = "Still using your phone?"
            textSize = 24f
            setTextColor(0xFF17142D.toInt())
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        })
        val countdown = TextView(this).apply {
            textSize = 16f
            setTextColor(0xFF565260.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(20))
        }
        card.addView(countdown)

        val button = TextView(this).apply {
            text = "I’m\nusing it"
            textSize = 23f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = rounded(0xFF456BEB.toInt(), dp(200))
            contentDescription = "I’m using it. Restart the reminder timer."
            setOnClickListener {
                sendBroadcast(android.content.Intent(this@ReminderPromptActivity, ReminderAlarmReceiver::class.java)
                    .setAction(ReminderAlarmReceiver.ACTION_USING_IT)
                    .putExtra(AppState.GENERATION, generation))
                finish()
            }
        }
        card.addView(button, LinearLayout.LayoutParams(dp(176), dp(176)))

        overlay.addView(card, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER).apply {
            leftMargin = dp(28)
            rightMargin = dp(28)
        })
        setContentView(overlay)

        timer = object : CountDownTimer(remainingMillis, 1_000L) {
            override fun onTick(millisUntilFinished: Long) {
                val state = AppState.prefs(this@ReminderPromptActivity)
                if (!state.getBoolean(AppState.ENABLED, false) ||
                    state.getLong(AppState.GENERATION, -1L) != generation ||
                    state.getString(AppState.PHASE, "") != AppState.GRACE
                ) {
                    finish()
                    return
                }
                countdown.text = "Tap the button to continue · ${((millisUntilFinished + 999) / 1_000)}s"
            }

            override fun onFinish() = finish()
        }.start()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // MIUI/HyperOS may create this activity but keep it behind the current
        // app after denying the background launch. Keep the quiet notification
        // fallback until the prompt truly owns the foreground window.
        if (hasFocus) ReminderNotifications.cancel(this)
    }

    override fun onDestroy() {
        timer?.cancel()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        // Keep the active check-in visible until the user responds or the
        // 30-second grace period expires.
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
