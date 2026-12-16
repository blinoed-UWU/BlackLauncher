package com.blacklauncher.app.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import android.view.animation.DecelerateInterpolator

/**
 * Lightweight, zero-idle-cost Liquid Touch Ripple overlay inspired by VoidLauncher.
 * Only animates for 280ms upon an empty desktop tap when enabled; draws nothing when idle.
 */
class LiquidRippleOverlayView(context: Context) : View(context) {

    private var active = false
    private var originX = 0f
    private var originY = 0f
    private var progress = 0f
    private var rippleColor = UiKit.COLOR_ACCENT
    private val maxRadiusPx = UiKit.dp(context, 108f).toFloat()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = UiKit.dp(context, 1.6f).toFloat()
    }
    private var animator: ValueAnimator? = null

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun trigger(rawX: Float, rawY: Float, accentColor: Int) {
        if (WindowAnimationController.isReducedMotion(context)) return
        val loc = IntArray(2)
        getLocationOnScreen(loc)
        originX = rawX - loc[0]
        originY = rawY - loc[1]
        rippleColor = accentColor
        active = true

        animator?.cancel()
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 280L
            interpolator = DecelerateInterpolator(1.8f)
            addUpdateListener { va ->
                progress = va.animatedValue as Float
                if (progress >= 0.99f) {
                    active = false
                }
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (!active) return
        val fade = (1f - progress).coerceIn(0f, 1f)
        val radius = maxRadiusPx * (0.14f + 0.86f * progress)
        val r = Color.red(rippleColor)
        val g = Color.green(rippleColor)
        val b = Color.blue(rippleColor)

        fillPaint.color = Color.argb((34 * fade * fade).toInt(), r, g, b)
        canvas.drawCircle(originX, originY, radius, fillPaint)

        ringPaint.color = Color.argb((120 * fade).toInt(), r, g, b)
        canvas.drawCircle(originX, originY, radius, ringPaint)

        val innerRadius = radius * 0.62f
        ringPaint.color = Color.argb((60 * fade).toInt(), 255, 255, 255)
        canvas.drawCircle(originX, originY, innerRadius, ringPaint)
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        active = false
        super.onDetachedFromWindow()
    }
}
