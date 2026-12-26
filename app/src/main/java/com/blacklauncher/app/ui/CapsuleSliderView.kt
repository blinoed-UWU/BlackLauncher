package com.blacklauncher.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import kotlin.math.roundToInt

/**
 * Pure-Canvas Obsidian Precision thick capsule slider (44dp height, 14dp radius)
 * inspired by tactile hardware controls. Zero allocations in onDraw():
 * renders rounded track, smooth accent fill, dual-contrast clipped vector icon,
 * label, and tabular percentage readout.
 */
class CapsuleSliderView(
    context: Context,
    private val labelText: String,
    iconRes: Int,
    private val accentColor: Int,
    initialFraction: Float = 0.5f,
    private val hintText: String? = null
) : View(context) {

    var onFractionChanged: ((Float, Boolean) -> Unit)? = null
    var onBlockedTap: (() -> Unit)? = null
    var interactive: Boolean = true

    private var fraction: Float = initialFraction.coerceIn(0f, 1f)
    private var lastHapticStep: Int = (fraction * 10f).roundToInt()
    private val radiusPx: Float = UiKit.dp(context, 14f).toFloat()
    private val padHPx: Float = UiKit.dp(context, 14f).toFloat()
    private val iconSizePx: Int = UiKit.dp(context, 18f)
    private val iconGapPx: Float = UiKit.dp(context, 10f).toFloat()

    private val trackRect = RectF()
    private val fillClipPath = Path()
    private val trackClipPath = Path()
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = UiKit.COLOR_PILL
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = UiKit.COLOR_BORDER
        style = Paint.Style.STROKE
        strokeWidth = UiKit.dp(context, 1f).toFloat()
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColor
        style = Paint.Style.FILL
    }
    private val labelPaintLight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = UiKit.COLOR_TEXT_PRIMARY
        textSize = UiKit.dp(context, 13f).toFloat()
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val labelPaintDark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = UiKit.COLOR_OLED_BLACK
        textSize = UiKit.dp(context, 13f).toFloat()
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }
    private val valuePaintLight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = UiKit.COLOR_TEXT_SECONDARY
        textSize = UiKit.dp(context, 12.5f).toFloat()
        textAlign = Paint.Align.RIGHT
        fontFeatureSettings = "tnum"
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val valuePaintDark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(210, 0, 0, 0)
        textSize = UiKit.dp(context, 12.5f).toFloat()
        textAlign = Paint.Align.RIGHT
        fontFeatureSettings = "tnum"
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }

    private val iconLight: Drawable? = ContextCompat.getDrawable(context, iconRes)?.mutate()?.also {
        DrawableCompat.setTint(it, accentColor)
    }
    private val iconDark: Drawable? = ContextCompat.getDrawable(context, iconRes)?.mutate()?.also {
        DrawableCompat.setTint(it, UiKit.COLOR_OLED_BLACK)
    }

    private var cachedPercentText: String = "${(fraction * 100f).roundToInt()}%"
    private var textBaselineY: Float = 0f

    init {
        minimumHeight = UiKit.dp(context, 44f)
        contentDescription = labelText
    }

    fun setFraction(newFraction: Float) {
        val clamped = newFraction.coerceIn(0f, 1f)
        if (clamped != fraction) {
            fraction = clamped
            cachedPercentText = formatValue(fraction)
            invalidate()
        }
    }

    private fun formatValue(f: Float): String {
        val pct = "${(f * 100f).roundToInt()}%"
        return if (!hintText.isNullOrBlank()) "$pct · $hintText" else pct
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val halfStroke = borderPaint.strokeWidth * 0.5f
        trackRect.set(halfStroke, halfStroke, w - halfStroke, h - halfStroke)
        trackClipPath.reset()
        trackClipPath.addRoundRect(trackRect, radiusPx, radiusPx, Path.Direction.CW)

        val fm = labelPaintLight.fontMetrics
        textBaselineY = h * 0.5f - (fm.ascent + fm.descent) * 0.5f

        val iconTop = ((h - iconSizePx) * 0.5f).toInt()
        val iconLeft = padHPx.toInt()
        iconLight?.setBounds(iconLeft, iconTop, iconLeft + iconSizePx, iconTop + iconSizePx)
        iconDark?.setBounds(iconLeft, iconTop, iconLeft + iconSizePx, iconTop + iconSizePx)
        cachedPercentText = formatValue(fraction)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val fillRight = (w * fraction).coerceIn(0f, w)
        val labelX = padHPx + iconSizePx + iconGapPx
        val valueX = w - padHPx

        // Base track pass (clipped to capsule)
        val baseSave = canvas.save()
        canvas.clipPath(trackClipPath)
        canvas.drawRect(0f, 0f, w, h, trackPaint)
        iconLight?.draw(canvas)
        canvas.drawText(labelText, labelX, textBaselineY, labelPaintLight)
        canvas.drawText(cachedPercentText, valueX, textBaselineY, valuePaintLight)

        // Active accent fill pass (dual-contrast clipped cleanly to fill width!)
        if (fillRight > 1f) {
            fillClipPath.reset()
            fillClipPath.addRect(0f, 0f, fillRight, h, Path.Direction.CW)
            canvas.clipPath(fillClipPath)
            canvas.drawRect(0f, 0f, fillRight, h, fillPaint)
            iconDark?.draw(canvas)
            canvas.drawText(labelText, labelX, textBaselineY, labelPaintDark)
            canvas.drawText(cachedPercentText, valueX, textBaselineY, valuePaintDark)
        }
        canvas.restoreToCount(baseSave)

        // Whisper outer hairline border
        canvas.drawRoundRect(trackRect, radiusPx, radiusPx, borderPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                if (!interactive) {
                    onBlockedTap?.invoke()
                    return true
                }
                updateFromTouchX(event.x, fromUser = true)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (interactive) {
                    updateFromTouchX(event.x, fromUser = true)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun updateFromTouchX(touchX: Float, fromUser: Boolean) {
        val w = width.coerceAtLeast(1).toFloat()
        val next = (touchX / w).coerceIn(0f, 1f)
        if (next != fraction) {
            fraction = next
            cachedPercentText = formatValue(fraction)
            val step = (fraction * 10f).roundToInt()
            if (step != lastHapticStep && (step == 0 || step == 10)) {
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            lastHapticStep = step
            invalidate()
            onFractionChanged?.invoke(fraction, fromUser)
        }
    }
}
