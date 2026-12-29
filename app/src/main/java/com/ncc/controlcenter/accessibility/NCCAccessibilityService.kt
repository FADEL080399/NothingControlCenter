package com.ncc.controlcenter.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import com.ncc.controlcenter.gestures.NCCGestureService

/**
 * Minimal foreground-window signal for NCC setup and local safety checks.
 * Does not retrieve window content, inspect node trees, perform gestures, or automate input.
 */
class NCCAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        getSharedPreferences(NCCGestureService.PREFS, MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, true).apply()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val packageName = event.packageName?.toString() ?: return
        getSharedPreferences(NCCGestureService.PREFS, MODE_PRIVATE).edit()
            .putString(KEY_LAST_FOREGROUND_PACKAGE, packageName)
            .putLong(KEY_LAST_FOREGROUND_TIME, System.currentTimeMillis())
            .apply()
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        getSharedPreferences(NCCGestureService.PREFS, MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, false).apply()
        return super.onUnbind(intent)
    }

    companion object {
        const val KEY_ENABLED = "accessibility_enabled"
        const val KEY_LAST_FOREGROUND_PACKAGE = "last_foreground_package"
        const val KEY_LAST_FOREGROUND_TIME = "last_foreground_time"
    }
}
