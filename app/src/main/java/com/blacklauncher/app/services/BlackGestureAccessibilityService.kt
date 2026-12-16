package com.blacklauncher.app.services

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import java.lang.ref.WeakReference

class BlackGestureAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = WeakReference(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Strictly no screen content inspection; service exists only for user-triggered global gestures.
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (activeInstance?.get() === this) {
            activeInstance = null
        }
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var activeInstance: WeakReference<BlackGestureAccessibilityService>? = null

        fun isRunning(): Boolean = activeInstance?.get() != null

        fun isEnabledInSettings(context: Context): Boolean {
            val expected = ComponentName(context, BlackGestureAccessibilityService::class.java).flattenToString()
            val enabled = runCatching {
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                )
            }.getOrNull().orEmpty()
            return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
        }

        fun expandNotifications(): Boolean {
            val svc = activeInstance?.get() ?: return false
            return runCatching { svc.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) }.getOrDefault(false)
        }

        fun lockScreen(): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
            val svc = activeInstance?.get() ?: return false
            return runCatching { svc.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) }.getOrDefault(false)
        }
    }
}
