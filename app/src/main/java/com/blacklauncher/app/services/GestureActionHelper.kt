package com.blacklauncher.app.services

import android.annotation.SuppressLint
import android.app.Activity
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import com.blacklauncher.app.model.LauncherPrefs
import com.blacklauncher.app.model.SwipeDownAction
import com.blacklauncher.app.ui.OledBlackoutActivity

object GestureActionHelper {

    const val REQ_ROLE_HOME = 4201

    fun handleSwipeDown(
        activity: Activity,
        prefs: LauncherPrefs,
        onOpenControlCenter: () -> Unit,
        onFallbackOpenSearch: () -> Unit
    ) {
        when (prefs.swipeDownAction) {
            SwipeDownAction.CONTROL_CENTER -> {
                onOpenControlCenter()
                return
            }
            SwipeDownAction.SEARCH -> {
                onFallbackOpenSearch()
                return
            }
            SwipeDownAction.NOTIFICATIONS -> {
                // 1. Official Android public API when optional Gesture Accessibility Service is active
                if (BlackGestureAccessibilityService.expandNotifications()) {
                    return
                }
                // 2. Fallback via EXPAND_STATUS_BAR reflection (works on Android 8-11 and many OEM builds)
                if (tryExpandStatusBarViaReflection(activity)) {
                    return
                }
                // 3. Clean graceful fallback on locked-down Android 12-15 devices without Accessibility
                onOpenControlCenter()
            }
        }
    }

    fun handleDoubleTapLock(activity: Activity, prefs: LauncherPrefs) {
        if (!prefs.doubleTapLock) return
        if (BlackGestureAccessibilityService.lockScreen()) {
            return
        }
        // Instant zero-permission OLED Blackout fallback (also covers API 26-27)
        val intent = Intent(activity, OledBlackoutActivity::class.java)
        activity.startActivity(intent)
        @Suppress("DEPRECATION")
        activity.overridePendingTransition(0, 0)
    }

    @SuppressLint("WrongConstant", "PrivateApi")
    private fun tryExpandStatusBarViaReflection(context: Context): Boolean = runCatching {
        val sbService = context.getSystemService("statusbar") ?: return false
        val sbManager = Class.forName("android.app.StatusBarManager")
        val expand = sbManager.getMethod("expandNotificationsPanel")
        expand.invoke(sbService)
        true
    }.getOrDefault(false)

    fun isDefaultLauncher(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                return rm.isRoleHeld(RoleManager.ROLE_HOME)
            }
        }
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = context.packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == context.packageName
    }

    fun requestDefaultLauncher(activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = activity.getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                runCatching {
                    @Suppress("DEPRECATION")
                    activity.startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), REQ_ROLE_HOME)
                    return
                }
            }
        }
        runCatching {
            activity.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        }
    }
}
