package com.blacklauncher.app.ui

import android.app.Activity
import android.app.ActivityOptions
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.animation.PathInterpolator
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import androidx.viewpager2.widget.ViewPager2
import com.blacklauncher.app.R
import com.blacklauncher.app.autotune.PerfProfile
import com.blacklauncher.app.autotune.TuningConfig
import com.blacklauncher.app.model.WindowAnimStyle
import kotlin.math.abs

/**
 * Centralized GPU-composite window & surface animation controller.
 * Animates only translation/scale/alpha, never scale(0f), and honors Reduced Motion & ULTRA_LIGHT.
 */
object WindowAnimationController {

    val EASE_OUT_STRONG = PathInterpolator(0.23f, 1f, 0.32f, 1f)
    val EASE_IN_OUT_STRONG = PathInterpolator(0.77f, 0f, 0.175f, 1f)
    val EASE_DRAWER = PathInterpolator(0.32f, 0.72f, 0f, 1f)

    fun isReducedMotion(context: Context): Boolean {
        val scale = runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
        return scale <= 0f
    }

    fun makeAppLaunchBundle(
        context: Context,
        sourceView: View?,
        workspaceView: View?,
        style: WindowAnimStyle,
        tuning: TuningConfig
    ): Bundle? {
        if (style == WindowAnimStyle.INSTANT_ZERO || isReducedMotion(context)) {
            return ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle()
        }

        val isUltraLight = tuning.profile == PerfProfile.ULTRA_LIGHT

        // Tactile icon press settle + subtle workspace depth zoom-out (composite-only)
        if (!isUltraLight) {
            sourceView?.let { v ->
                TactileSpringHelper.cancelSprings(v)
                v.animate().cancel()
                v.scaleX = 0.93f
                v.scaleY = 0.93f
                v.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(115L)
                    .setInterpolator(EASE_OUT_STRONG)
                    .start()
            }
        }

        workspaceView?.let { ws ->
            ws.animate().cancel()
            ws.animate()
                .scaleX(if (isUltraLight) 0.985f else 0.962f)
                .scaleY(if (isUltraLight) 0.985f else 0.962f)
                .alpha(if (isUltraLight) 0.9f else 0.84f)
                .setDuration(tuning.animDurationMs.coerceIn(100L, 175L))
                .setInterpolator(EASE_OUT_STRONG)
                .start()
        }

        return when (style) {
            WindowAnimStyle.STEALTH_SCALE, WindowAnimStyle.FLUID_SPRING -> {
                if (sourceView != null && sourceView.width > 0 && sourceView.height > 0) {
                    ActivityOptions.makeScaleUpAnimation(
                        sourceView,
                        0,
                        0,
                        sourceView.width,
                        sourceView.height
                    ).toBundle()
                } else {
                    ActivityOptions.makeCustomAnimation(
                        context,
                        R.anim.win_app_open_enter,
                        R.anim.win_app_open_exit
                    ).toBundle()
                }
            }
            WindowAnimStyle.OBSIDIAN_SLIDE -> {
                ActivityOptions.makeCustomAnimation(
                    context,
                    R.anim.win_slide_up_enter,
                    R.anim.win_app_open_exit
                ).toBundle()
            }
            WindowAnimStyle.INSTANT_ZERO -> {
                ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle()
            }
        }
    }

    fun animateWorkspaceReEntry(
        context: Context,
        workspaceView: View,
        style: WindowAnimStyle,
        tuning: TuningConfig
    ) {
        workspaceView.animate().cancel()
        if (style == WindowAnimStyle.INSTANT_ZERO || isReducedMotion(context)) {
            workspaceView.scaleX = 1f
            workspaceView.scaleY = 1f
            workspaceView.alpha = 1f
            return
        }

        // Only animate back when workspace was zoomed out or returning from external window
        if (workspaceView.scaleX > 0.995f && workspaceView.alpha > 0.99f) {
            workspaceView.scaleX = 0.97f
            workspaceView.scaleY = 0.97f
            workspaceView.alpha = 0.88f
        }

        if (style == WindowAnimStyle.FLUID_SPRING && tuning.profile != PerfProfile.ULTRA_LIGHT) {
            workspaceView.animate()
                .alpha(1f)
                .setDuration(155L)
                .setInterpolator(EASE_OUT_STRONG)
                .start()
            SpringAnimation(workspaceView, DynamicAnimation.SCALE_X, 1f).apply {
                spring.stiffness = SpringForce.STIFFNESS_MEDIUM
                spring.dampingRatio = SpringForce.DAMPING_RATIO_NO_BOUNCY
                start()
            }
            SpringAnimation(workspaceView, DynamicAnimation.SCALE_Y, 1f).apply {
                spring.stiffness = SpringForce.STIFFNESS_MEDIUM
                spring.dampingRatio = SpringForce.DAMPING_RATIO_NO_BOUNCY
                start()
            }
        } else {
            workspaceView.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(tuning.animDurationMs.coerceIn(105L, 185L))
                .setInterpolator(EASE_OUT_STRONG)
                .start()
        }
    }

    fun applyActivityOpenTransition(activity: Activity, style: WindowAnimStyle) {
        if (style == WindowAnimStyle.INSTANT_ZERO || isReducedMotion(activity)) {
            applyTransitionCompat(activity, true, 0, 0)
            return
        }
        applyTransitionCompat(
            activity,
            isOpen = true,
            enterAnim = R.anim.win_slide_up_enter,
            exitAnim = R.anim.win_app_open_exit
        )
    }

    fun applyActivityCloseTransition(activity: Activity, style: WindowAnimStyle) {
        if (style == WindowAnimStyle.INSTANT_ZERO || isReducedMotion(activity)) {
            applyTransitionCompat(activity, false, 0, 0)
            return
        }
        applyTransitionCompat(
            activity,
            isOpen = false,
            enterAnim = R.anim.win_resume_settle,
            exitAnim = R.anim.win_slide_down_exit
        )
    }

    private fun applyTransitionCompat(activity: Activity, isOpen: Boolean, enterAnim: Int, exitAnim: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val type = if (isOpen) Activity.OVERRIDE_TRANSITION_OPEN else Activity.OVERRIDE_TRANSITION_CLOSE
            activity.overrideActivityTransition(type, enterAnim, exitAnim)
        } else {
            @Suppress("DEPRECATION")
            activity.overridePendingTransition(enterAnim, exitAnim)
        }
    }

    fun createWorkspacePageTransformer(
        context: Context,
        tuning: TuningConfig,
        style: WindowAnimStyle
    ): ViewPager2.PageTransformer {
        if (style == WindowAnimStyle.INSTANT_ZERO ||
            tuning.profile == PerfProfile.ULTRA_LIGHT ||
            isReducedMotion(context)
        ) {
            return ViewPager2.PageTransformer { page, _ ->
                page.scaleX = 1f
                page.scaleY = 1f
                page.alpha = 1f
            }
        }
        return ViewPager2.PageTransformer { page, position ->
            val absPos = abs(position).coerceIn(0f, 1f)
            val scale = 1f - 0.042f * absPos
            page.scaleX = scale
            page.scaleY = scale
            page.alpha = 1f - 0.20f * absPos
        }
    }
}
