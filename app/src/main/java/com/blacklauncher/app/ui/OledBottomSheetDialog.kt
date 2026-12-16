package com.blacklauncher.app.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import com.blacklauncher.app.R

/**
 * Custom zero-Material-dependency OLED Bottom-Sheet Window with top drag handle,
 * rounded obsidian surface, tight WRAP_CONTENT sizing (capped cleanly at 78% height for tall lists),
 * click-scrim dismissal, and swipe-down gesture close.
 */
class OledBottomSheetDialog(
    context: Context,
    private val accentColor: Int = UiKit.COLOR_ACCENT
) : Dialog(context, R.style.Theme_BlackLauncher_BottomSheet) {

    private val sheetContainer: LinearLayout
    private val maxSheetHeightPx: Int
    private var dragStartY = 0f

    init {
        maxSheetHeightPx = (context.resources.displayMetrics.heightPixels * 0.78f).toInt()

        val rootScrim = FrameLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { dismiss() }
        }

        val radii = floatArrayOf(
            UiKit.dp(context, 24f).toFloat(), UiKit.dp(context, 24f).toFloat(),
            UiKit.dp(context, 24f).toFloat(), UiKit.dp(context, 24f).toFloat(),
            0f, 0f, 0f, 0f
        )
        val sheetBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadii = radii
            setColor(UiKit.COLOR_SURFACE)
            setStroke(UiKit.dp(context, 1f), UiKit.COLOR_BORDER)
        }

        sheetContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = sheetBg
            isClickable = true
            val ph = UiKit.dp(context, 18f)
            setPadding(ph, UiKit.dp(context, 10f), ph, UiKit.dp(context, 22f))
        }

        // Top drag handle pill
        val handle = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(context, 40f), UiKit.dp(context, 4f)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = UiKit.dp(context, 12f)
            }
            background = UiKit.roundedBg(
                Color.argb(120, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                UiKit.dp(context, 2f).toFloat()
            )
        }
        sheetContainer.addView(handle)

        // Swipe-down on handle/header to dismiss smoothly
        sheetContainer.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragStartY = ev.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = (ev.rawY - dragStartY).coerceAtLeast(0f)
                    v.translationY = dy
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (v.translationY > UiKit.dp(context, 90f)) {
                        dismiss()
                    } else {
                        v.animate()
                            .translationY(0f)
                            .setDuration(150L)
                            .setInterpolator(WindowAnimationController.EASE_OUT_STRONG)
                            .start()
                    }
                    true
                }
                else -> false
            }
        }

        val sheetLp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        )
        rootScrim.addView(sheetContainer, sheetLp)
        setContentView(rootScrim)
        window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    fun setSheetContent(content: View) {
        val scroll = MaxHeightScrollView(context, maxSheetHeightPx).apply {
            isVerticalScrollBarEnabled = false
            addView(
                content,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }
        sheetContainer.addView(
            scroll,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
    }

    private class MaxHeightScrollView(
        context: Context,
        private val maxHeightPx: Int
    ) : ScrollView(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val avail = MeasureSpec.getSize(heightMeasureSpec)
            val capped = if (avail > 0) minOf(avail, maxHeightPx) else maxHeightPx
            val cappedSpec = MeasureSpec.makeMeasureSpec(capped, MeasureSpec.AT_MOST)
            super.onMeasure(widthMeasureSpec, cappedSpec)
        }
    }
}
