package com.incognitodevraj.sleepswitch

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

class InactivityAccessibilityService : AccessibilityService() {
    private var lastResetAt = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !AppState.isEnabled(this)) return
        val sourcePackage = event.packageName?.toString()
        if (sourcePackage == packageName || sourcePackage == "com.android.systemui") return
        val meaningful = when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED,
            AccessibilityEvent.TYPE_VIEW_SCROLLED,
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_FOCUSED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> true
            else -> false
        }
        if (!meaningful) return
        val now = System.currentTimeMillis()
        if (now - lastResetAt < 1500L) return
        lastResetAt = now
        TimerScheduler.resetForInteraction(this, "accessibility event")
    }

    override fun onInterrupt() {
        AppState.append(this, "Accessibility monitoring interrupted; idle detection stopped for safety")
        if (AppState.isEnabled(this)) TimerScheduler.cancel(this)
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (AppState.isEnabled(this)) {
            AppState.append(this, "Accessibility service disconnected; idle detection stopped for safety")
            TimerScheduler.cancel(this)
        }
        return super.onUnbind(intent)
    }
    override fun onServiceConnected() {
        super.onServiceConnected()
        AppState.append(this, "Accessibility monitoring connected")
        if (AppState.isEnabled(this)) {
            TimerScheduler.resetForInteraction(this, "accessibility reconnected")
            OverlayController.show(this)
        }
    }
}
