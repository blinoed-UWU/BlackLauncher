package com.blacklauncher.app.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.widget.TextView
import com.blacklauncher.app.autotune.PerfProfile
import java.util.Locale

/**
 * VoidLauncher Developer Telemetry HUD ("60 FPS · 5.2 МБ · BALANCED").
 *
 * Lifecycle & CPU Discipline:
 * - Attaches [Choreographer.FrameCallback] ONLY while
 *   `isEnabledHud && isResumed && visibility == VISIBLE && isAttachedToWindow`.
 * - Immediately removes the callback on Activity pause, view hide, disable, or window detach
 *   so background CPU wakeups are strictly 0%.
 * - Updates display string once every 500ms window to avoid per-frame text relayout/allocations.
 */
class DevFpsHudView(context: Context) : TextView(context) {

    private var isEnabledHud: Boolean = false
    private var isResumed: Boolean = false
    private var callbackAttached: Boolean = false
    private var profileShortName: String = "BALANCED"
    private var lastAccentColor: Int = 0

    private var windowStartNs: Long = 0L
    private var framesInWindow: Int = 0

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            callbackAttached = false
            if (!shouldRunCallback()) {
                resetSampling()
                return
            }

            if (windowStartNs == 0L) {
                windowStartNs = frameTimeNanos
                framesInWindow = 0
            } else {
                framesInWindow++
                val elapsedNs = frameTimeNanos - windowStartNs
                if (elapsedNs >= SAMPLE_WINDOW_NS) {
                    val fps = ((framesInWindow * 1_000_000_000L) / elapsedNs)
                        .toInt()
                        .coerceIn(1, 240)
                    val rt = Runtime.getRuntime()
                    val usedMb = (rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L) / (1024f * 1024f)
                    text = String.format(Locale.US, "%d FPS · %.1f МБ · %s", fps, usedMb, profileShortName)
                    windowStartNs = frameTimeNanos
                    framesInWindow = 0
                }
            }

            if (shouldRunCallback()) {
                callbackAttached = true
                Choreographer.getInstance().postFrameCallback(this)
            }
        }
    }

    init {
        textSize = 10.5f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        setTextColor(UiKit.COLOR_TEXT_PRIMARY)
        gravity = Gravity.CENTER_VERTICAL
        val ph = UiKit.dp(context, 10f)
        val pv = UiKit.dp(context, 4.5f)
        setPadding(ph, pv, ph, pv)
        elevation = UiKit.dp(context, 8f).toFloat()
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        visibility = GONE
        text = "60 FPS · -- МБ · BALANCED"
        applyPillStyle(UiKit.COLOR_ACCENT)
    }

    fun configure(enabled: Boolean, profile: PerfProfile, accentColor: Int) {
        isEnabledHud = enabled
        profileShortName = profile.name
        if (lastAccentColor != accentColor) {
            applyPillStyle(accentColor)
        }
        val desiredVisibility = if (enabled) VISIBLE else GONE
        if (visibility != desiredVisibility) {
            visibility = desiredVisibility
        }
        syncChoreographerState()
    }

    fun setActivityResumed(resumed: Boolean) {
        if (isResumed != resumed) {
            isResumed = resumed
            syncChoreographerState()
        }
    }

    private fun applyPillStyle(accent: Int) {
        lastAccentColor = accent
        background = UiKit.roundedBg(
            fillColor = Color.argb(222, 10, 12, 18),
            radiusPx = UiKit.dp(context, 14f).toFloat(),
            strokeColor = Color.argb(135, Color.red(accent), Color.green(accent), Color.blue(accent)),
            strokeWidthPx = UiKit.dp(context, 1f)
        )
    }

    private fun shouldRunCallback(): Boolean =
        isEnabledHud && isResumed && visibility == VISIBLE && isAttachedToWindow

    private fun syncChoreographerState() {
        if (shouldRunCallback()) {
            if (!callbackAttached) {
                resetSampling()
                callbackAttached = true
                Choreographer.getInstance().postFrameCallback(frameCallback)
            }
        } else {
            detachChoreographer()
        }
    }

    private fun detachChoreographer() {
        if (callbackAttached) {
            Choreographer.getInstance().removeFrameCallback(frameCallback)
            callbackAttached = false
        }
        resetSampling()
    }

    private fun resetSampling() {
        windowStartNs = 0L
        framesInWindow = 0
    }

    override fun setVisibility(visibility: Int) {
        super.setVisibility(visibility)
        if (visibility != VISIBLE) {
            detachChoreographer()
        } else {
            syncChoreographerState()
        }
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility != VISIBLE) {
            detachChoreographer()
        } else {
            syncChoreographerState()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        syncChoreographerState()
    }

    override fun onDetachedFromWindow() {
        detachChoreographer()
        super.onDetachedFromWindow()
    }

    companion object {
        private const val SAMPLE_WINDOW_NS = 500_000_000L // 500 ms telemetry cadence
    }
}
