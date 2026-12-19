package com.blacklauncher.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.blacklauncher.app.model.AppEntry
import com.blacklauncher.app.model.HomeItem
import kotlin.math.abs
import kotlin.math.hypot

sealed class DragPayload {
    data class FromDrawer(val app: AppEntry, val bitmap: Bitmap?) : DragPayload()
    data class FromWorkspace(val item: HomeItem, val app: AppEntry?, val bitmap: Bitmap?) : DragPayload()
}

enum class TopDropZone { NONE, REMOVE, INFO, UNINSTALL }

/**
 * Unified, single-gesture continuous Finger Hold-and-Drag Controller (Launcher3 / VoidLauncher style):
 * 1. Hold icon 360ms -> Haptic + icon lifts + AnchoredIconPopup appears right above the icon.
 * 2. Lift finger -> AnchoredIconPopup stays open for tapping shortcuts / quick actions.
 * 3. Slide finger > 14dp while holding -> Popup vanishes, Drawer closes if open, Top Drop Target Bar
 *    slides down, floating ghost icon tracks finger across Grid / Dock / Page Edges at 60/120fps!
 */
class WorkspaceDragController(
    private val context: Context,
    private val rootFrame: FrameLayout
) {
    interface DropCallbacks {
        fun isDesktopLocked(): Boolean
        fun onDragStarted(payload: DragPayload)
        fun onDragHoverMove(rawX: Float, rawY: Float, payload: DragPayload)
        fun onEdgeAutoScroll(direction: Int) // -1 left, +1 right
        fun onDropTopZone(zone: TopDropZone, payload: DragPayload)
        fun onDropWorkspace(rawX: Float, rawY: Float, payload: DragPayload)
        fun onDragEnded()
    }

    var callbacks: DropCallbacks? = null
    var springPressEnabled: () -> Boolean = { true }

    private val handler = Handler(Looper.getMainLooper())
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val dragStartSlop = UiKit.dp(context, 14f).toFloat()
    private val swipeActionSlop = UiKit.dp(context, 28f).toFloat()
    private val edgeZonePx = UiKit.dp(context, 42f).toFloat()

    private val topBar: LinearLayout
    private val zoneRemove: TextView
    private val zoneInfo: TextView
    private val zoneUninstall: TextView
    private val ghostView: ImageView

    private var activePayload: DragPayload? = null
    private var activeSourceView: View? = null
    private var isDragging = false
    private var hoveredTopZone: TopDropZone = TopDropZone.NONE
    private var pendingEdgeDir: Int = 0
    private var topBarInsetPx: Int = 0
    private val tempRootLoc = IntArray(2)
    private val tempZoneRect = Rect()

    private val edgeScrollRunnable = Runnable {
        if (isDragging && pendingEdgeDir != 0) {
            callbacks?.onEdgeAutoScroll(pendingEdgeDir)
            pendingEdgeDir = 0
        }
    }

    val isDragActive: Boolean
        get() = isDragging

    init {
        topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            val ph = UiKit.dp(context, 12f)
            val pv = UiKit.dp(context, 10f)
            setPadding(ph, pv, ph, pv)
            background = UiKit.roundedBg(
                Color.argb(235, 14, 15, 22),
                UiKit.dp(context, 18f).toFloat(),
                UiKit.COLOR_BORDER,
                UiKit.dp(context, 1f)
            )
            elevation = UiKit.dp(context, 16f).toFloat()
        }

        zoneRemove = makeDropLabel("✕ Убрать")
        zoneInfo = makeDropLabel("О приложении")
        zoneUninstall = makeDropLabel("Удалить")

        topBar.addView(zoneRemove)
        topBar.addView(zoneInfo)
        topBar.addView(zoneUninstall)

        val barLp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            UiKit.dp(context, 44f),
            Gravity.TOP
        ).apply {
            val m = UiKit.dp(context, 14f)
            setMargins(m, UiKit.dp(context, 4f), m, 0)
        }
        rootFrame.addView(topBar, barLp)

        val ghostSize = UiKit.dp(context, 62f)
        ghostView = ImageView(context).apply {
            visibility = View.GONE
            scaleType = ImageView.ScaleType.FIT_CENTER
            elevation = UiKit.dp(context, 20f).toFloat()
            layoutParams = FrameLayout.LayoutParams(ghostSize, ghostSize)
        }
        rootFrame.addView(ghostView)
    }

    fun applyTopInset(topPx: Int) {
        topBarInsetPx = topPx
        val lp = topBar.layoutParams as? FrameLayout.LayoutParams ?: return
        lp.topMargin = topPx + UiKit.dp(context, 4f)
        topBar.layoutParams = lp
    }

    /**
     * Attaches the unified Tap + Tactile Press Spring + Hold-for-AnchoredPopup + Slide-to-Drag
     * (+ optional directional Swipe-Up for Cover Folders / Swipe-Right for Focus quick actions) flow.
     */
    fun attachTileGesture(
        tileView: View,
        onTap: (View) -> Unit,
        onShowAnchoredPopup: (View) -> Unit,
        onDismissAnchoredPopup: () -> Unit,
        payloadProvider: () -> DragPayload?,
        onSwipeUp: ((View) -> Unit)? = null,
        onSwipeRight: ((View) -> Unit)? = null
    ) {
        var downRawX = 0f
        var downRawY = 0f
        var holdTriggered = false
        var dragged = false
        var movedBeforeHold = false
        var swipeConsumed = false
        var yieldedToParent = false
        val hasDirectionalSwipe = onSwipeUp != null || onSwipeRight != null
        val earlyDisambigSlop = touchSlop * 0.65f

        val holdRunnable = Runnable {
            holdTriggered = true
            TactileSpringHelper.cancelSprings(tileView)
            tileView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            tileView.parent?.requestDisallowInterceptTouchEvent(true)
            tileView.animate().cancel()
            tileView.animate()
                .scaleX(1.08f)
                .scaleY(1.08f)
                .setDuration(110L)
                .setInterpolator(WindowAnimationController.EASE_OUT_STRONG)
                .start()
            onShowAnchoredPopup(tileView)
        }

        tileView.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    holdTriggered = false
                    dragged = false
                    movedBeforeHold = false
                    swipeConsumed = false
                    yieldedToParent = false
                    handler.removeCallbacks(holdRunnable)
                    handler.postDelayed(holdRunnable, 360L)
                    if (hasDirectionalSwipe) {
                        // Lock parent intercept on DOWN so fast frame-1 flicks on Cover Folders
                        // (swipe-up) or Focus Favorite pills (swipe-right) are never stolen prematurely.
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    TactileSpringHelper.pressDown(v, springPressEnabled())
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downRawX
                    val dy = ev.rawY - downRawY
                    val absX = abs(dx)
                    val absY = abs(dy)
                    val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                    if (!holdTriggered) {
                        if (yieldedToParent) return@setOnTouchListener false
                        if (swipeConsumed) {
                            v.parent?.requestDisallowInterceptTouchEvent(true)
                            return@setOnTouchListener true
                        }
                        if (onSwipeUp != null && dy < -swipeActionSlop && absY > absX * 1.25f) {
                            handler.removeCallbacks(holdRunnable)
                            movedBeforeHold = true
                            swipeConsumed = true
                            v.parent?.requestDisallowInterceptTouchEvent(true)
                            TactileSpringHelper.releaseSpring(v, springPressEnabled())
                            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onSwipeUp(v)
                            return@setOnTouchListener true
                        }
                        if (onSwipeRight != null && dx > swipeActionSlop && absX > absY * 1.25f) {
                            handler.removeCallbacks(holdRunnable)
                            movedBeforeHold = true
                            swipeConsumed = true
                            v.parent?.requestDisallowInterceptTouchEvent(true)
                            TactileSpringHelper.releaseSpring(v, springPressEnabled())
                            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onSwipeRight(v)
                            return@setOnTouchListener true
                        }
                        if (hasDirectionalSwipe && dist > earlyDisambigSlop) {
                            val trackingUp = onSwipeUp != null && dy < 0f && absY > absX * 1.15f
                            val trackingRight = onSwipeRight != null && dx > 0f && absX > absY * 1.15f
                            if (trackingUp || trackingRight) {
                                handler.removeCallbacks(holdRunnable)
                                movedBeforeHold = true
                                v.parent?.requestDisallowInterceptTouchEvent(true)
                                return@setOnTouchListener true
                            }
                            // Non-matching direction -> yield immediately to outer ViewPager2 / WorkspaceTouchContainer
                            movedBeforeHold = true
                            yieldedToParent = true
                            handler.removeCallbacks(holdRunnable)
                            v.parent?.requestDisallowInterceptTouchEvent(false)
                            TactileSpringHelper.releaseSpring(v, springPressEnabled())
                            return@setOnTouchListener false
                        }
                        if (!hasDirectionalSwipe && dist > touchSlop) {
                            movedBeforeHold = true
                            yieldedToParent = true
                            handler.removeCallbacks(holdRunnable)
                            TactileSpringHelper.releaseSpring(v, springPressEnabled())
                            return@setOnTouchListener false
                        }
                        return@setOnTouchListener true
                    }
                    if (!dragged) {
                        if (dist > dragStartSlop) {
                            val payload = payloadProvider()
                            if (payload != null) {
                                if (payload is DragPayload.FromWorkspace && callbacks?.isDesktopLocked() == true) {
                                    android.widget.Toast.makeText(
                                        context,
                                        "Рабочий стол закреплён (сними замок в режиме обзора)",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                    dragged = true
                                    return@setOnTouchListener true
                                }
                                dragged = true
                                onDismissAnchoredPopup()
                                beginDrag(payload, v, ev.rawX, ev.rawY)
                            }
                        }
                        return@setOnTouchListener true
                    }
                    updateDragPosition(ev.rawX, ev.rawY)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(holdRunnable)
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                    TactileSpringHelper.releaseSpring(v, springPressEnabled())
                    if (dragged) {
                        finishDrag(ev.rawX, ev.rawY)
                    } else if (!holdTriggered && !movedBeforeHold && !swipeConsumed) {
                        onTap(v)
                    }
                    // If holdTriggered && !dragged -> AnchoredIconPopup remains open!
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(holdRunnable)
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                    TactileSpringHelper.releaseSpring(v, springPressEnabled())
                    if (dragged) {
                        cancelDrag()
                    }
                    false
                }
                else -> false
            }
        }
    }

    private fun beginDrag(payload: DragPayload, sourceView: View, rawX: Float, rawY: Float) {
        activePayload = payload
        activeSourceView = sourceView
        isDragging = true
        hoveredTopZone = TopDropZone.NONE

        val bmp = when (payload) {
            is DragPayload.FromDrawer -> payload.bitmap
            is DragPayload.FromWorkspace -> payload.bitmap
        }
        ghostView.setImageBitmap(bmp)
        ghostView.visibility = View.VISIBLE
        ghostView.scaleX = 1.12f
        ghostView.scaleY = 1.12f
        ghostView.alpha = 0.94f
        positionGhost(rawX, rawY)

        // Show appropriate Top Drop Bar actions
        val showRemove = payload is DragPayload.FromWorkspace
        val showUninstall = when (payload) {
            is DragPayload.FromDrawer -> true
            is DragPayload.FromWorkspace -> payload.app != null
        }
        zoneRemove.visibility = if (showRemove) View.VISIBLE else View.GONE
        zoneInfo.visibility = if (showUninstall) View.VISIBLE else View.GONE
        zoneUninstall.visibility = if (showUninstall) View.VISIBLE else View.GONE

        topBar.visibility = View.VISIBLE
        topBar.translationY = -UiKit.dp(context, 72f).toFloat()
        topBar.alpha = 0f
        topBar.animate()
            .translationY(0f)
            .alpha(1f)
            .setDuration(160L)
            .setInterpolator(WindowAnimationController.EASE_OUT_STRONG)
            .start()

        sourceView.alpha = 0.25f
        callbacks?.onDragStarted(payload)
        updateDragPosition(rawX, rawY)
    }

    private fun updateDragPosition(rawX: Float, rawY: Float) {
        val payload = activePayload ?: return
        positionGhost(rawX, rawY)

        // 1. Check Top Drop Target Bar using deterministic resting coordinates (never collides with Row 0)
        rootFrame.getLocationOnScreen(tempRootLoc)
        val barTop = tempRootLoc[1] + topBarInsetPx + UiKit.dp(context, 4f)
        val barBottom = barTop + UiKit.dp(context, 44f)
        val nextZone = if (rawY >= tempRootLoc[1] && rawY <= barBottom) {
            detectTopZone(rawX)
        } else {
            TopDropZone.NONE
        }
        if (nextZone != hoveredTopZone) {
            hoveredTopZone = nextZone
            refreshTopZoneHighlights()
            if (nextZone != TopDropZone.NONE) {
                topBar.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }

        // 2. Edge page auto-flip
        val rootW = rootFrame.width.toFloat().coerceAtLeast(1f)
        val edgeDir = when {
            hoveredTopZone != TopDropZone.NONE -> 0
            rawX < edgeZonePx -> -1
            rawX > rootW - edgeZonePx -> 1
            else -> 0
        }
        if (edgeDir != pendingEdgeDir) {
            handler.removeCallbacks(edgeScrollRunnable)
            pendingEdgeDir = edgeDir
            if (edgeDir != 0) {
                handler.postDelayed(edgeScrollRunnable, 460L)
            }
        }

        if (hoveredTopZone == TopDropZone.NONE) {
            callbacks?.onDragHoverMove(rawX, rawY, payload)
        }
    }

    private fun finishDrag(rawX: Float, rawY: Float) {
        val payload = activePayload
        val zone = hoveredTopZone
        cleanupVisuals()
        if (payload != null) {
            if (zone != TopDropZone.NONE) {
                callbacks?.onDropTopZone(zone, payload)
            } else {
                callbacks?.onDropWorkspace(rawX, rawY, payload)
            }
        }
        callbacks?.onDragEnded()
    }

    fun cancelDrag() {
        cleanupVisuals()
        callbacks?.onDragEnded()
    }

    private fun cleanupVisuals() {
        handler.removeCallbacks(edgeScrollRunnable)
        pendingEdgeDir = 0
        isDragging = false
        hoveredTopZone = TopDropZone.NONE
        activeSourceView?.alpha = 1f
        activeSourceView = null
        activePayload = null
        ghostView.visibility = View.GONE
        topBar.animate()
            .translationY(-UiKit.dp(context, 72f).toFloat())
            .alpha(0f)
            .setDuration(130L)
            .withEndAction { topBar.visibility = View.GONE }
            .start()
        refreshTopZoneHighlights()
    }

    private fun positionGhost(rawX: Float, rawY: Float) {
        rootFrame.getLocationOnScreen(tempRootLoc)
        ghostView.translationX = (rawX - tempRootLoc[0]) - ghostView.width / 2f
        ghostView.translationY = (rawY - tempRootLoc[1]) - ghostView.height * 0.72f
    }

    private fun detectTopZone(rawX: Float): TopDropZone {
        fun hits(view: View): Boolean {
            if (view.visibility != View.VISIBLE) return false
            view.getGlobalVisibleRect(tempZoneRect)
            return rawX >= tempZoneRect.left && rawX <= tempZoneRect.right
        }
        return when {
            hits(zoneRemove) -> TopDropZone.REMOVE
            hits(zoneInfo) -> TopDropZone.INFO
            hits(zoneUninstall) -> TopDropZone.UNINSTALL
            else -> TopDropZone.NONE
        }
    }

    private fun refreshTopZoneHighlights() {
        fun style(v: TextView, active: Boolean, danger: Boolean) {
            v.setTextColor(
                when {
                    active && danger -> Color.WHITE
                    active -> UiKit.COLOR_OLED_BLACK
                    danger -> UiKit.COLOR_DANGER
                    else -> UiKit.COLOR_TEXT_SECONDARY
                }
            )
            v.background = UiKit.roundedBg(
                when {
                    active && danger -> UiKit.COLOR_DANGER
                    active -> UiKit.COLOR_ACCENT
                    else -> Color.TRANSPARENT
                },
                UiKit.dp(context, 12f).toFloat()
            )
        }
        style(zoneRemove, hoveredTopZone == TopDropZone.REMOVE, danger = true)
        style(zoneInfo, hoveredTopZone == TopDropZone.INFO, danger = false)
        style(zoneUninstall, hoveredTopZone == TopDropZone.UNINSTALL, danger = true)
    }

    private fun makeDropLabel(text: String): TextView = TextView(context).apply {
        this.text = text
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(UiKit.COLOR_TEXT_SECONDARY)
        val pv = UiKit.dp(context, 7f)
        setPadding(UiKit.dp(context, 8f), pv, UiKit.dp(context, 8f), pv)
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
    }
}
