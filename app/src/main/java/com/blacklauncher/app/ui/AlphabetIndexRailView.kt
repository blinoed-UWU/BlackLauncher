package com.blacklauncher.app.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/**
 * Niagara-inspired Single-View Canvas Alphabet Fast-Scroll Rail (А..Я · A..Z · #).
 * - Smooth ergonomic raised-cosine wave deflection (up to 20dp left, 1.0x -> 1.48x scale)
 *   glowing toward the launcher's accent color, plus a crisp floating 52dp OLED preview lens.
 * - Zero object allocations inside onDraw() for sustained 60/120fps on low-RAM devices.
 * - When waveEnabled = false (ULTRA_LIGHT or user toggle or Reduced Motion), drops cleanly
 *   into an ultra-fast zero-overhead flat rail.
 */
class AlphabetIndexRailView(context: Context) : View(context) {

    var onSectionSelected: ((section: String, fingerY: Float) -> Unit)? = null
    var onTouchReleased: (() -> Unit)? = null
    var hapticsEnabled: Boolean = true

    var waveEnabled: Boolean = true
        set(value) {
            if (field != value) {
                field = value
                if (!value) {
                    waveAnimator?.cancel()
                    waveFactor = 0f
                }
                invalidate()
            }
        }

    var accentColor: Int = UiKit.COLOR_ACCENT
        set(value) {
            field = value
            accR = Color.red(value)
            accG = Color.green(value)
            accB = Color.blue(value)
            lensStrokePaint.color = value
            lensGlowPaint.color = Color.argb(44, accR, accG, accB)
            invalidate()
        }

    private var sections: List<String> = DEFAULT_SECTIONS
    private var activeIndex: Int = -1
    private var lastActiveIndex: Int = -1
    private var fingerY: Float = -1f
    private var isTracking: Boolean = false
    private var waveFactor: Float = 0f
    private var waveAnimator: ValueAnimator? = null

    private val baseR = Color.red(UiKit.COLOR_TEXT_SECONDARY)
    private val baseG = Color.green(UiKit.COLOR_TEXT_SECONDARY)
    private val baseB = Color.blue(UiKit.COLOR_TEXT_SECONDARY)
    private var accR = Color.red(UiKit.COLOR_ACCENT)
    private var accG = Color.green(UiKit.COLOR_ACCENT)
    private var accB = Color.blue(UiKit.COLOR_ACCENT)

    private val minTextPx = UiKit.dp(context, 8.5f).toFloat()
    private val maxTextPx = UiKit.dp(context, 11.5f).toFloat()
    private val rightStripWidthPx = UiKit.dp(context, 26f).toFloat()
    private val touchStripWidthPx = UiKit.dp(context, 38f).toFloat()
    private val maxWaveOffsetPx = UiKit.dp(context, 20f).toFloat()
    private val waveRadiusPx = UiKit.dp(context, 82f).toFloat()
    private val lensRadiusPx = UiKit.dp(context, 26f).toFloat() // 52dp diameter
    private val lensGapPx = UiKit.dp(context, 12f).toFloat()
    private val lensEdgePadPx = UiKit.dp(context, 6f).toFloat()

    private val normalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = UiKit.COLOR_TEXT_SECONDARY
        textAlign = Paint.Align.CENTER
        textSize = UiKit.dp(context, 10.5f).toFloat()
        typeface = Typeface.DEFAULT
    }

    private val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = UiKit.COLOR_TEXT_PRIMARY
        textAlign = Paint.Align.CENTER
        textSize = UiKit.dp(context, 12f).toFloat()
        typeface = Typeface.DEFAULT_BOLD
    }

    private val waveLetterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT
    }

    private val lensGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(44, accR, accG, accB)
    }

    private val lensFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(242, 12, 13, 19)
    }

    private val lensStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = UiKit.dp(context, 1.5f).toFloat()
        color = UiKit.COLOR_ACCENT
    }

    private val lensTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = UiKit.COLOR_TEXT_PRIMARY
        textAlign = Paint.Align.CENTER
        textSize = UiKit.dp(context, 22f).toFloat()
        typeface = Typeface.DEFAULT_BOLD
    }

    fun setSections(availableSections: List<String>) {
        sections = if (availableSections.isEmpty()) DEFAULT_SECTIONS else availableSections
        activeIndex = -1
        lastActiveIndex = -1
        invalidate()
    }

    private fun isWaveModeActive(): Boolean =
        waveEnabled && !WindowAnimationController.isReducedMotion(context)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val count = sections.size
        if (count == 0) return

        val usableH = (height - paddingTop - paddingBottom).coerceAtLeast(1)
        val step = usableH.toFloat() / count
        val isWideOverlay = width > rightStripWidthPx * 1.5f
        val restCx = if (isWideOverlay) {
            width - paddingRight - rightStripWidthPx * 0.5f
        } else {
            width * 0.5f
        }
        val baseTextSize = (step * 0.78f).coerceIn(minTextPx, maxTextPx)

        // Ultra-fast zero-allocation flat path when wave is disabled or idle
        if (!waveEnabled || waveFactor <= 0.001f || fingerY < 0f) {
            normalPaint.textSize = baseTextSize
            activePaint.textSize = baseTextSize * 1.16f
            activePaint.color = if (activeIndex >= 0) accentColor else UiKit.COLOR_TEXT_PRIMARY
            val normalOffset = (normalPaint.descent() + normalPaint.ascent()) * 0.5f
            val activeOffset = (activePaint.descent() + activePaint.ascent()) * 0.5f
            for (idx in 0 until count) {
                val isAct = idx == activeIndex
                val paint = if (isAct) activePaint else normalPaint
                val baselineOffset = if (isAct) activeOffset else normalOffset
                val cy = paddingTop + step * idx + step * 0.5f - baselineOffset
                canvas.drawText(sections[idx], restCx, cy, paint)
            }
            return
        }

        // Ergonomic Niagara raised-cosine wave deflection (0 allocations)
        val wf = waveFactor
        val piF = PI.toFloat()
        for (idx in 0 until count) {
            val baseY = paddingTop + step * idx + step * 0.5f
            val dist = abs(baseY - fingerY)
            if (dist < waveRadiusPx) {
                val norm = dist / waveRadiusPx
                val wave = 0.5f * (1f + cos(norm * piF))
                val deflected = wave * wf
                val x = restCx - maxWaveOffsetPx * deflected
                val scale = 1f + 0.48f * deflected
                val isAct = idx == activeIndex

                waveLetterPaint.textSize = baseTextSize * scale
                waveLetterPaint.typeface = if (isAct || wave > 0.65f) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                val r = (baseR + (accR - baseR) * deflected).toInt().coerceIn(0, 255)
                val g = (baseG + (accG - baseG) * deflected).toInt().coerceIn(0, 255)
                val b = (baseB + (accB - baseB) * deflected).toInt().coerceIn(0, 255)
                val alpha = if (isAct) 255 else (195 + (60 * deflected).toInt()).coerceIn(0, 255)
                waveLetterPaint.color = Color.argb(alpha, r, g, b)

                val cy = baseY - (waveLetterPaint.descent() + waveLetterPaint.ascent()) * 0.5f
                canvas.drawText(sections[idx], x, cy, waveLetterPaint)
            } else {
                normalPaint.textSize = baseTextSize
                val cy = baseY - (normalPaint.descent() + normalPaint.ascent()) * 0.5f
                canvas.drawText(sections[idx], restCx, cy, normalPaint)
            }
        }

        // Crisp floating 52dp OLED pill preview lens beside the thumb
        val lensIdx = if (activeIndex in 0 until count) activeIndex else lastActiveIndex
        if (isWideOverlay && lensIdx in 0 until count) {
            val lensScale = 0.90f + 0.10f * wf // Never scale(0)
            val drawnRadius = lensRadiusPx * lensScale
            val minCx = lensRadiusPx + lensEdgePadPx
            val maxCx = (restCx - maxWaveOffsetPx - lensGapPx - lensRadiusPx).coerceAtLeast(minCx)
            val lensCx = maxCx
            val minCy = paddingTop + lensRadiusPx + lensEdgePadPx
            val maxCy = (height - paddingBottom - lensRadiusPx - lensEdgePadPx).coerceAtLeast(minCy)
            val lensCy = fingerY.coerceIn(minCy, maxCy)

            val alpha255 = (255f * wf).toInt().coerceIn(0, 255)
            lensGlowPaint.alpha = (46f * wf).toInt().coerceIn(0, 255)
            lensFillPaint.alpha = (242f * wf).toInt().coerceIn(0, 255)
            lensStrokePaint.alpha = alpha255
            lensTextPaint.alpha = alpha255

            canvas.drawCircle(lensCx, lensCy, drawnRadius + lensEdgePadPx * 0.65f, lensGlowPaint)
            canvas.drawCircle(lensCx, lensCy, drawnRadius, lensFillPaint)
            canvas.drawCircle(lensCx, lensCy, drawnRadius, lensStrokePaint)

            val textCy = lensCy - (lensTextPaint.descent() + lensTextPaint.ascent()) * 0.5f
            canvas.drawText(sections[lensIdx], lensCx, textCy, lensTextPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (sections.isEmpty()) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // Only intercept touches on the right index strip; let RecyclerView handle the left overlay area
                if (width > touchStripWidthPx * 1.35f && event.x < width - touchStripWidthPx) {
                    return false
                }
                isTracking = true
                parent?.requestDisallowInterceptTouchEvent(true)
                updateTouchIndex(event.y)
                if (isWaveModeActive()) {
                    animateWaveTo(1f, durationMs = 115L)
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isTracking) return false
                parent?.requestDisallowInterceptTouchEvent(true)
                updateTouchIndex(event.y)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!isTracking) return false
                isTracking = false
                activeIndex = -1
                if (isWaveModeActive()) {
                    animateWaveTo(0f, durationMs = 155L)
                } else {
                    waveFactor = 0f
                    fingerY = -1f
                    invalidate()
                }
                onTouchReleased?.invoke()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun updateTouchIndex(y: Float) {
        val usableH = (height - paddingTop - paddingBottom).coerceAtLeast(1)
        val relY = (y - paddingTop).coerceIn(0f, usableH.toFloat() - 1f)
        val idx = ((relY / usableH) * sections.size).toInt().coerceIn(0, sections.lastIndex)
        fingerY = y.coerceIn(paddingTop.toFloat(), (height - paddingBottom).toFloat())
        if (idx != activeIndex) {
            activeIndex = idx
            lastActiveIndex = idx
            if (hapticsEnabled) {
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
        invalidate()
        onSectionSelected?.invoke(sections[idx], y)
    }

    private fun animateWaveTo(target: Float, durationMs: Long) {
        waveAnimator?.cancel()
        waveAnimator = ValueAnimator.ofFloat(waveFactor, target).apply {
            duration = durationMs
            interpolator = WindowAnimationController.EASE_OUT_STRONG
            addUpdateListener { va ->
                waveFactor = va.animatedValue as Float
                if (target == 0f && waveFactor <= 0.005f) {
                    waveFactor = 0f
                    fingerY = -1f
                    lastActiveIndex = -1
                }
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        waveAnimator?.cancel()
        waveAnimator = null
        waveFactor = 0f
        isTracking = false
        super.onDetachedFromWindow()
    }

    companion object {
        private val DEFAULT_SECTIONS = listOf(
            "А", "Б", "В", "Г", "Д", "Е", "К", "М", "Н", "О", "П", "Р", "С", "Т", "Я",
            "A", "C", "G", "M", "S", "T", "W", "#"
        )
    }
}
