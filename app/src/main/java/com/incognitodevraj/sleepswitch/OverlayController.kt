package com.incognitodevraj.sleepswitch

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import kotlin.math.roundToInt

@Suppress("StaticFieldLeak") // The overlay is deliberately process-scoped and only retains an application-context view.
object OverlayController {
    private val handler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var view: TextView? = null
    private var appContext: Context? = null
    private var ticker: Runnable? = null
    private var params: WindowManager.LayoutParams? = null
    private var originX = 0
    private var originY = 0
    private var downX = 0f
    private var downY = 0f

    @Synchronized fun show(context: Context) {
        if (!Settings.canDrawOverlays(context) || !AppState.prefs(context).getBoolean(AppState.OVERLAY_ENABLED, false)) return
        if (view != null) { update(context); return }
        val density = context.resources.displayMetrics.density
        val label = OverlayLabel(context.applicationContext).apply {
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding((12 * density).roundToInt(), (8 * density).roundToInt(), (12 * density).roundToInt(), (8 * density).roundToInt())
            background = GradientDrawable().apply { setColor(0xDD17202A.toInt()); cornerRadius = 20 * density }
            elevation = 6 * density
            isClickable = true
            setOnClickListener { context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            setOnTouchListener { touched, event ->
                if (drag(event)) touched.performClick()
                true
            }
        }
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val layout = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = (16 * density).roundToInt(); y = (100 * density).roundToInt() }
        try {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            wm.addView(label, layout)
            windowManager = wm; view = label; params = layout; appContext = context.applicationContext
            update(context)
            ticker = object : Runnable {
                override fun run() {
                    val ctx = appContext ?: return
                    update(ctx)
                    handler.postDelayed(this, 1000L)
                }
            }.also { handler.post(it) }
        } catch (error: Exception) { AppState.append(context, "Overlay could not be displayed: ${error.javaClass.simpleName}") }
    }

    @Synchronized fun update(context: Context) {
        val label = view ?: return
        val seconds = ((AppState.prefs(context).getLong(AppState.SCHEDULED_AT, 0L) - System.currentTimeMillis()).coerceAtLeast(0L) + 999L) / 1000L
        val prefs = AppState.prefs(context)
        val action = when {
            prefs.getBoolean(AppState.BLUETOOTH_SHUTDOWN, true) && prefs.getBoolean(AppState.LOCK_ON_IDLE, false) -> "Bluetooth off + lock in"
            prefs.getBoolean(AppState.BLUETOOTH_SHUTDOWN, true) -> "Bluetooth off in"
            prefs.getBoolean(AppState.LOCK_ON_IDLE, false) -> "Device locks in"
            else -> "Timer ends in"
        }
        label.text = "SleepSwitch\n$action %02d:%02d".format(seconds / 60, seconds % 60)
    }

    @Synchronized fun hide(context: Context) {
        val current = view ?: return
        ticker?.let(handler::removeCallbacks)
        runCatching { windowManager?.removeView(current) }
        view = null; params = null; windowManager = null; appContext = null; ticker = null
    }

    private fun drag(event: MotionEvent): Boolean {
        val layout = params ?: return true
        var clicked = false
        when (event.action) {
            MotionEvent.ACTION_DOWN -> { originX = layout.x; originY = layout.y; downX = event.rawX; downY = event.rawY }
            MotionEvent.ACTION_MOVE -> {
                val metrics = appContext?.resources?.displayMetrics
                val maxX = ((metrics?.widthPixels ?: Int.MAX_VALUE) - (view?.width ?: 0)).coerceAtLeast(0)
                val maxY = ((metrics?.heightPixels ?: Int.MAX_VALUE) - (view?.height ?: 0)).coerceAtLeast(0)
                layout.x = (originX + (event.rawX - downX).roundToInt()).coerceIn(0, maxX)
                layout.y = (originY + (event.rawY - downY).roundToInt()).coerceIn(0, maxY)
                runCatching { windowManager?.updateViewLayout(view, layout) }
            }
            MotionEvent.ACTION_UP -> {
                val slop = appContext?.let { android.view.ViewConfiguration.get(it).scaledTouchSlop } ?: 8
                clicked = kotlin.math.abs(event.rawX - downX) < slop && kotlin.math.abs(event.rawY - downY) < slop
            }
        }
        return clicked
    }

    private class OverlayLabel(context: Context) : TextView(context) {
        override fun performClick(): Boolean {
            super.performClick()
            return true
        }
    }
}
