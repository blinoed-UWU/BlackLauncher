package com.blacklauncher.app.ui

import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs

/**
 * Interactive gesture container supporting:
 * - Finger-tracking swipe-up for App Drawer
 * - Swipe-down for Integrated Control Center / Notifications / Search
 * - Two-finger pinch-in for Visual Workspace Overview & Edit Mode
 * - Double-tap for Lock / OLED Blackout
 * - Long-press on empty area
 * Automatically yields during active icon drag-and-drop.
 */
class WorkspaceTouchContainer(context: Context) : FrameLayout(context) {

    var isGesturesEnabled: () -> Boolean = { true }
    var isDragInProgress: () -> Boolean = { false }
    var onDrawerDragProgress: ((fraction: Float) -> Unit)? = null
    var onDrawerDragFinish: ((shouldOpen: Boolean) -> Unit)? = null
    var onSwipeUp: (() -> Unit)? = null
    var onSwipeDown: (() -> Unit)? = null
    var onPinchOverview: (() -> Unit)? = null
    var onDoubleTapEmpty: (() -> Unit)? = null
    var onLongPressEmpty: (() -> Unit)? = null

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var trackingDrawerDrag = false
    private var swipeDownDispatched = false
    private var pinchDispatched = false
    private var currentDragFraction = 0f
    private var velocityTracker: VelocityTracker? = null

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (!pinchDispatched && detector.scaleFactor < 0.88f && isGesturesEnabled() && !isDragInProgress()) {
                    pinchDispatched = true
                    onPinchOverview?.invoke()
                    return true
                }
                return false
            }
        }
    )

    private val emptyAreaDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true
            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (isGesturesEnabled() && !isDragInProgress()) {
                    onDoubleTapEmpty?.invoke()
                    return true
                }
                return false
            }

            override fun onLongPress(e: MotionEvent) {
                if (isGesturesEnabled() && !isDragInProgress()) {
                    onLongPressEmpty?.invoke()
                }
            }
        }
    )

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (!isGesturesEnabled() || isDragInProgress()) return false

        if (ev.pointerCount >= 2) {
            scaleDetector.onTouchEvent(ev)
            if (pinchDispatched) return true
        }

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                trackingDrawerDrag = false
                swipeDownDispatched = false
                pinchDispatched = false
                currentDragFraction = 0f
                recycleTracker()
                velocityTracker = VelocityTracker.obtain().apply { addMovement(ev) }
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                if (ev.pointerCount >= 2) return pinchDispatched
                velocityTracker?.addMovement(ev)
                if (trackingDrawerDrag || swipeDownDispatched) return true
                val dx = ev.x - downX
                val dy = ev.y - downY
                val absX = abs(dx)
                val absY = abs(dy)
                if (absY > touchSlop * 2f && absY > absX * 1.55f) {
                    if (dy < 0) {
                        trackingDrawerDrag = true
                        updateDrag(ev.y)
                        return true
                    } else {
                        swipeDownDispatched = true
                        onSwipeDown?.invoke()
                        return true
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                recycleTracker()
                trackingDrawerDrag = false
                swipeDownDispatched = false
                pinchDispatched = false
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isGesturesEnabled() || isDragInProgress()) return false

        if (event.pointerCount >= 2) {
            scaleDetector.onTouchEvent(event)
            if (pinchDispatched) {
                if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                    pinchDispatched = false
                }
                return true
            }
        }

        if (trackingDrawerDrag) {
            velocityTracker?.addMovement(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    updateDrag(event.y)
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    velocityTracker?.computeCurrentVelocity(1000)
                    val vy = velocityTracker?.yVelocity ?: 0f
                    val shouldOpen = event.actionMasked == MotionEvent.ACTION_UP &&
                        (currentDragFraction >= 0.24f || vy < -750f)
                    trackingDrawerDrag = false
                    recycleTracker()
                    if (onDrawerDragFinish != null) {
                        onDrawerDragFinish?.invoke(shouldOpen)
                    } else if (shouldOpen) {
                        onSwipeUp?.invoke()
                    }
                    return true
                }
            }
            return true
        }

        if (swipeDownDispatched) {
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                swipeDownDispatched = false
                recycleTracker()
            }
            return true
        }

        emptyAreaDetector.onTouchEvent(event)
        return true
    }

    private fun updateDrag(currY: Float) {
        val travel = (height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels) * 0.42f
        val upwardPx = (downY - currY).coerceAtLeast(0f)
        currentDragFraction = (upwardPx / travel).coerceIn(0f, 1f)
        onDrawerDragProgress?.invoke(currentDragFraction)
    }

    private fun recycleTracker() {
        velocityTracker?.recycle()
        velocityTracker = null
    }
}
