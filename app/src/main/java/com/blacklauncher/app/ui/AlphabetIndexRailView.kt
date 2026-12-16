package com.blacklauncher.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View

/**
 * Single-View Canvas alphabet fast-scroll rail (★ · А..Я · A..Z · #).
 * Zero child Views => zero layout passes and constant O(1) memory on low-RAM phones.
 */
class AlphabetIndexRailView(context: Context) : View(context) {

    var onSectionSelected: ((section: String, fingerY: Float) -> Unit)? = null
    var onTouchReleased: (() -> Unit)? = null

    private var sections: List<String> = DEFAULT_SECTIONS
    private var activeIndex: Int = -1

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

    fun setSections(availableSections: List<String>) {
        sections = if (availableSections.isEmpty()) DEFAULT_SECTIONS else availableSections
        activeIndex = -1
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (sections.isEmpty()) return
        val usableH = (height - paddingTop - paddingBottom).coerceAtLeast(1)
        val step = usableH.toFloat() / sections.size
        val cx = width / 2f
        val maxText = (step * 0.78f).coerceIn(
            UiKit.dp(context, 8.5f).toFloat(),
            UiKit.dp(context, 11.5f).toFloat()
        )
        normalPaint.textSize = maxText
        activePaint.textSize = maxText * 1.15f

        sections.forEachIndexed { idx, letter ->
            val paint = if (idx == activeIndex) activePaint else normalPaint
            val cy = paddingTop + step * idx + step / 2f - (paint.descent() + paint.ascent()) / 2f
            canvas.drawText(letter, cx, cy, paint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (sections.isEmpty()) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val usableH = (height - paddingTop - paddingBottom).coerceAtLeast(1)
                val relY = (event.y - paddingTop).coerceIn(0f, usableH.toFloat() - 1f)
                val idx = ((relY / usableH) * sections.size).toInt().coerceIn(0, sections.lastIndex)
                if (idx != activeIndex) {
                    activeIndex = idx
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    invalidate()
                }
                onSectionSelected?.invoke(sections[idx], event.y)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                activeIndex = -1
                invalidate()
                onTouchReleased?.invoke()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    companion object {
        private val DEFAULT_SECTIONS = listOf(
            "А", "Б", "В", "Г", "Д", "Е", "К", "М", "Н", "О", "П", "Р", "С", "Т", "Я",
            "A", "C", "G", "M", "S", "T", "W", "#"
        )
    }
}
