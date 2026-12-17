package com.blacklauncher.app.ui

import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.blacklauncher.app.autotune.PerfProfile
import com.blacklauncher.app.autotune.TuningConfig
import java.lang.ref.WeakReference
import java.util.WeakHashMap

/**
 * Tactile spring micro-interaction and GPU-composite staggered entrance helper.
 * - Strictly composite-only properties (scaleX, scaleY, translationY, alpha).
 * - Automatically bypassed in PerfProfile.ULTRA_LIGHT and system Reduced Motion.
 * - Uses WeakReference tracking to cancel in-flight springs cleanly with zero leaks.
 */
object TactileSpringHelper {

    private const val PRESS_SCALE = 0.94f
    private const val PRESS_DOWN_DURATION_MS = 75L
    private const val STAGGER_STEP_MS = 16L
    private const val STAGGER_MAX_ITEMS = 12
    private const val STAGGER_DURATION_MS = 185L
    private const val STAGGER_OFFSET_DP = 14f

    private val pressDownInterpolator = DecelerateInterpolator(1.6f)

    private class SpringPair(
        var scaleX: WeakReference<SpringAnimation>? = null,
        var scaleY: WeakReference<SpringAnimation>? = null
    )

    private val activeSprings = WeakHashMap<View, SpringPair>()

    /**
     * Returns true when tactile motion is permitted on the current device/profile.
     * Bypasses all non-essential springs/cascades in ULTRA_LIGHT or Reduced Motion.
     */
    fun isMotionAllowed(context: Context, tier: PerfProfile): Boolean =
        tier != PerfProfile.ULTRA_LIGHT && !WindowAnimationController.isReducedMotion(context)

    fun isMotionAllowed(context: Context, tuning: TuningConfig): Boolean =
        isMotionAllowed(context, tuning.profile)

    /**
     * Attaches a non-consuming press spring listener to any clickable/long-clickable view.
     * Returns false from OnTouchListener so OnClickListener and OnLongClickListener stay intact.
     */
    fun attachPressSpring(view: View, enabledProvider: () -> Boolean) {
        view.setOnTouchListener { v, event ->
            val enabled = enabledProvider()
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> pressDown(v, enabled)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> releaseSpring(v, enabled)
            }
            false
        }
    }

    /**
     * Starts the immediate 75ms decelerate press-in scale (0.94f).
     * Safe to invoke from custom gesture detectors (e.g. WorkspaceDragController).
     */
    fun pressDown(view: View, enabled: Boolean) {
        cancelSprings(view)
        if (!enabled || WindowAnimationController.isReducedMotion(view.context)) {
            return
        }
        view.animate().cancel()
        view.animate()
            .scaleX(PRESS_SCALE)
            .scaleY(PRESS_SCALE)
            .setDuration(PRESS_DOWN_DURATION_MS)
            .setInterpolator(pressDownInterpolator)
            .start()
    }

    /**
     * Springs the view back to resting 1.0f scale using STIFFNESS_MEDIUM & DAMPING_RATIO_MEDIUM_BOUNCY.
     */
    fun releaseSpring(view: View, enabled: Boolean) {
        cancelSprings(view)
        view.animate().cancel()
        if (!enabled || WindowAnimationController.isReducedMotion(view.context)) {
            view.scaleX = 1f
            view.scaleY = 1f
            return
        }
        if (view.scaleX in 0.996f..1.004f && view.scaleY in 0.996f..1.004f) {
            view.scaleX = 1f
            view.scaleY = 1f
            return
        }

        val sx = SpringAnimation(view, DynamicAnimation.SCALE_X, 1f).apply {
            spring.stiffness = SpringForce.STIFFNESS_MEDIUM
            spring.dampingRatio = SpringForce.DAMPING_RATIO_MEDIUM_BOUNCY
        }
        val sy = SpringAnimation(view, DynamicAnimation.SCALE_Y, 1f).apply {
            spring.stiffness = SpringForce.STIFFNESS_MEDIUM
            spring.dampingRatio = SpringForce.DAMPING_RATIO_MEDIUM_BOUNCY
        }

        val pair = activeSprings.getOrPut(view) { SpringPair() }
        pair.scaleX = WeakReference(sx)
        pair.scaleY = WeakReference(sy)
        sx.start()
        sy.start()
    }

    /**
     * Cancels any running spring animations on the target view without snapping scale.
     */
    fun cancelSprings(view: View) {
        val pair = activeSprings[view] ?: return
        pair.scaleX?.get()?.cancel()
        pair.scaleY?.get()?.cancel()
        pair.scaleX = null
        pair.scaleY = null
    }

    /**
     * GPU-composite staggered entrance: translationY (14dp -> 0) + alpha (0 -> 1),
     * staggered by 16ms and capped at the first 12 views so long lists never lag.
     */
    fun playStaggeredEntrance(views: List<View>, enabled: Boolean) {
        if (views.isEmpty()) return
        val firstCtx = views.first().context
        if (!enabled || WindowAnimationController.isReducedMotion(firstCtx)) {
            for (i in views.indices) {
                val v = views[i]
                v.animate().cancel()
                v.translationY = 0f
                v.alpha = 1f
            }
            return
        }

        val offsetPx = UiKit.dp(firstCtx, STAGGER_OFFSET_DP).toFloat()
        for (i in views.indices) {
            val v = views[i]
            v.animate().cancel()
            if (i >= STAGGER_MAX_ITEMS) {
                v.translationY = 0f
                v.alpha = 1f
                continue
            }
            v.translationY = offsetPx
            v.alpha = 0f
            v.animate()
                .translationY(0f)
                .alpha(1f)
                .setStartDelay(i * STAGGER_STEP_MS)
                .setDuration(STAGGER_DURATION_MS)
                .setInterpolator(WindowAnimationController.EASE_OUT_STRONG)
                .start()
        }
    }
}
