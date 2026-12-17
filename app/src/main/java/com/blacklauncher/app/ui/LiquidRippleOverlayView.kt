package com.blacklauncher.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.View

/**
 * Lightweight, zero-idle-cost Liquid Touch Ripple overlay with a pre-allocated fixed pool
 * of 3 concurrent touch ripples, dual-ring glass shimmer + accent tint, and 0 allocations in onDraw().
 */
class LiquidRippleOverlayView(context: Context) : View(context) {

    var motionEnabled: Boolean = true

    private class RippleSlot {
        var active: Boolean = false
        var originX: Float = 0f
        var originY: Float = 0f
        var startTimeMs: Long = 0L
        var durationMs: Long = 310L
        var r: Int = 228
        var g: Int = 228
        var b: Int = 231
        var progress: Float = 0f
    }

    private val pool = Array(3) { RippleSlot() }
    private val screenLoc = IntArray(2)
    private val tempRectF = RectF()
    private var nextRecycleIndex = 0
    private var frameLoopActive = false

    private val maxRadiusPx = UiKit.dp(context, 114f).toFloat()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val outerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = UiKit.dp(context, 1.8f).toFloat()
    }
    private val innerShimmerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = UiKit.dp(context, 1.15f).toFloat()
    }
    private val glintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = UiKit.dp(context, 1.4f).toFloat()
        strokeCap = Paint.Cap.ROUND
    }

    private val frameRunnable = Runnable { tickFrame() }

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun trigger(rawX: Float, rawY: Float, accentColor: Int) {
        if (!motionEnabled || WindowAnimationController.isReducedMotion(context)) return
        getLocationOnScreen(screenLoc)
        val localX = rawX - screenLoc[0]
        val localY = rawY - screenLoc[1]

        // Claim first inactive slot, or recycle round-robin across the 3-slot pool
        var target: RippleSlot? = null
        for (i in 0 until pool.size) {
            if (!pool[i].active) {
                target = pool[i]
                break
            }
        }
        if (target == null) {
            target = pool[nextRecycleIndex]
            nextRecycleIndex = (nextRecycleIndex + 1) % pool.size
        }

        target.active = true
        target.originX = localX
        target.originY = localY
        target.startTimeMs = SystemClock.uptimeMillis()
        target.durationMs = 310L
        target.r = Color.red(accentColor)
        target.g = Color.green(accentColor)
        target.b = Color.blue(accentColor)
        target.progress = 0f

        if (!frameLoopActive) {
            frameLoopActive = true
            postOnAnimation(frameRunnable)
        }
        invalidate()
    }

    private fun tickFrame() {
        val now = SystemClock.uptimeMillis()
        var anyActive = false
        for (i in 0 until pool.size) {
            val slot = pool[i]
            if (!slot.active) continue
            val elapsed = now - slot.startTimeMs
            if (elapsed >= slot.durationMs) {
                slot.active = false
                slot.progress = 1f
            } else {
                val t = (elapsed.toFloat() / slot.durationMs.toFloat()).coerceIn(0f, 1f)
                val inv = 1f - t
                // Strong cubic ease-out for crisp water-surface expansion
                slot.progress = 1f - inv * inv * inv
                anyActive = true
            }
        }
        invalidate()
        if (anyActive) {
            postOnAnimation(frameRunnable)
        } else {
            frameLoopActive = false
        }
    }

    override fun onDraw(canvas: Canvas) {
        for (i in 0 until pool.size) {
            val slot = pool[i]
            if (!slot.active) continue

            val p = slot.progress
            val fade = (1f - p).coerceIn(0f, 1f)
            val fadeSq = fade * fade
            val outerRadius = maxRadiusPx * (0.14f + 0.86f * p)
            val innerRadius = outerRadius * (0.58f + 0.14f * p)
            val cx = slot.originX
            val cy = slot.originY

            // Soft accent fill wash
            fillPaint.color = Color.argb((28f * fadeSq).toInt(), slot.r, slot.g, slot.b)
            canvas.drawCircle(cx, cy, outerRadius, fillPaint)

            // Outer accent ripple ring
            outerRingPaint.color = Color.argb((136f * fade).toInt(), slot.r, slot.g, slot.b)
            canvas.drawCircle(cx, cy, outerRadius, outerRingPaint)

            // Secondary inner glass shimmer ring
            innerShimmerPaint.color = Color.argb((78f * fadeSq).toInt(), 255, 255, 255)
            canvas.drawCircle(cx, cy, innerRadius, innerShimmerPaint)

            // Top specular glass glint arc along inner ring (reuses pre-allocated tempRectF)
            glintPaint.color = Color.argb((125f * fadeSq).toInt(), 255, 255, 255)
            tempRectF.set(cx - innerRadius, cy - innerRadius, cx + innerRadius, cy + innerRadius)
            canvas.drawArc(tempRectF, -135f, 82f, false, glintPaint)
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(frameRunnable)
        frameLoopActive = false
        for (i in 0 until pool.size) {
            pool[i].active = false
        }
        super.onDetachedFromWindow()
    }
}
