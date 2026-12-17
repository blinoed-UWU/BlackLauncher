package com.blacklauncher.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.blacklauncher.app.data.LauncherRepository
import com.blacklauncher.app.icons.IconCache
import com.blacklauncher.app.model.AppEntry
import com.blacklauncher.app.model.ComponentKey
import com.blacklauncher.app.model.HomeItem
import com.blacklauncher.app.model.LauncherPrefs
import com.blacklauncher.app.neural.NeuralExtension
import com.blacklauncher.app.widgets.AppWidgetController
import kotlin.math.roundToInt

/**
 * Custom O(N) ViewGroup implementing Classic Desktop grid pages (4x5 / 4x6 / 5x6)
 * with continuous finger drag-and-drop highlights, folder-merge ring preview,
 * PinnedShortcuts (Chrome PWAs), visual Overview grid outlines, and 4-edge draggable widget resizing.
 */
class CellGridLayout(
    context: Context,
    private val repo: LauncherRepository,
    private val iconCache: IconCache,
    private val widgetController: AppWidgetController,
    private val dragController: WorkspaceDragController,
    private val anchoredPopup: AnchoredIconPopup
) : ViewGroup(context) {

    var pageIndex: Int = 1
    private var cols: Int = 4
    private var rows: Int = 5
    private var desktopLocked: Boolean = false
    private var editOverviewMode: Boolean = false
    private var accentColor: Int = UiKit.COLOR_ACCENT
    private var boundItems: List<HomeItem> = emptyList()

    var onLaunchApp: ((AppEntry, View) -> Unit)? = null
    var onLaunchPinnedShortcut: ((HomeItem.PinnedShortcut, View) -> Unit)? = null
    var onOpenFolder: ((HomeItem.Folder) -> Unit)? = null
    var onLongPressFolder: ((HomeItem.Folder, View) -> Unit)? = null
    var onRebindWidget: ((HomeItem.Widget) -> Unit)? = null
    var onResizeWidgetBounds: ((Long, Int, Int, Int, Int) -> Unit)? = null
    var onRemoveWidget: ((HomeItem.Widget) -> Unit)? = null
    var onRemoveNeuralWidget: ((HomeItem.NeuralWidget) -> Unit)? = null
    var neuralActionHost: NeuralWidgetCardView.ActionHost? = null
    var onDoubleTapEmpty: (() -> Unit)? = null
    var onLongPressEmpty: (() -> Unit)? = null
    var onEmptyTapAt: ((Float, Float) -> Unit)? = null

    private var hoverCell: Pair<Int, Int>? = null
    private var hoverWillMergeFolder: Boolean = false
    private val tempRectF = RectF()

    private val gridOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = UiKit.dp(context, 1f).toFloat()
        color = Color.argb(42, 255, 255, 255)
    }

    private val dropFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val dropStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = UiKit.dp(context, 2f).toFloat()
    }

    private val emptyGestureDetector = android.view.GestureDetector(
        context,
        object : android.view.GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                onEmptyTapAt?.invoke(e.rawX, e.rawY)
                return true
            }
            override fun onDoubleTap(e: MotionEvent): Boolean {
                onDoubleTapEmpty?.invoke()
                return true
            }
            override fun onLongPress(e: MotionEvent) {
                onLongPressEmpty?.invoke()
            }
        }
    )

    init {
        val padH = UiKit.dp(context, 12f)
        val padV = UiKit.dp(context, 10f)
        setPadding(padH, padV, padH, padV)
        clipChildren = false
        clipToPadding = false
        setWillNotDraw(false)

        setOnTouchListener { _, event ->
            emptyGestureDetector.onTouchEvent(event)
            true
        }
    }

    fun setEditOverviewMode(enabled: Boolean) {
        if (editOverviewMode != enabled) {
            editOverviewMode = enabled
            invalidate()
        }
    }

    fun updateDragHover(rawX: Float, rawY: Float): Pair<Int, Int>? {
        val cell = mapRawPointToCell(rawX, rawY)
        hoverCell = cell
        hoverWillMergeFolder = if (cell != null) {
            boundItems.any {
                !it.isDock && (it is HomeItem.AppShortcut || it is HomeItem.Folder) &&
                    it.cellX == cell.first && it.cellY == cell.second
            }
        } else {
            false
        }
        invalidate()
        return cell
    }

    fun clearDragHover() {
        if (hoverCell != null) {
            hoverCell = null
            hoverWillMergeFolder = false
            invalidate()
        }
    }

    fun mapRawPointToCell(rawX: Float, rawY: Float): Pair<Int, Int>? {
        val rect = Rect()
        if (!getGlobalVisibleRect(rect)) return null
        if (rawX < rect.left || rawX > rect.right || rawY < rect.top || rawY > rect.bottom) return null
        val localX = rawX - rect.left - paddingLeft
        val localY = rawY - rect.top - paddingTop
        val usableW = (width - paddingLeft - paddingRight).coerceAtLeast(1)
        val usableH = (height - paddingTop - paddingBottom).coerceAtLeast(1)
        val cx = ((localX / usableW) * cols).toInt().coerceIn(0, cols - 1)
        val cy = ((localY / usableH) * rows).toInt().coerceIn(0, rows - 1)
        return cx to cy
    }

    fun bindPage(
        page: Int,
        prefs: LauncherPrefs,
        items: List<HomeItem>,
        appLookup: Map<ComponentKey, AppEntry>,
        neuralLookup: Map<String, NeuralExtension> = emptyMap()
    ) {
        pageIndex = page
        cols = prefs.gridCols.coerceIn(4, 5)
        rows = prefs.gridRows.coerceIn(5, 6)
        desktopLocked = prefs.desktopLocked
        accentColor = prefs.resolvedAccentColor
        boundItems = items
        val padH = UiKit.dp(context, prefs.gridPaddingDp.coerceIn(4, 28).toFloat())
        val padV = UiKit.dp(context, (prefs.gridPaddingDp - 2).coerceIn(4, 24).toFloat())
        setPadding(padH, padV, padH, padV)
        val showDots = prefs.effectiveShowDots
        val fontScale = prefs.fontScalePercent / 100f
        val bold = prefs.boldLabels

        removeAllViews()

        val baseDp = if (cols >= 5) 44f else 50f
        val scaledDp = (baseDp * (prefs.iconScalePercent / 100f)).coerceIn(34f, 64f)
        val iconPx = UiKit.dp(context, scaledDp)

        for (item in items) {
            val child: View = when (item) {
                is HomeItem.AppShortcut -> {
                    val entry = appLookup[item.key] ?: continue
                    val tile = UiKit.buildIconTile(context, scaledDp, showLabel = prefs.showHomeLabels, fontScale = fontScale, bold = bold)
                    tile.label.text = item.customTitle?.takeIf { it.isNotBlank() } ?: entry.displayLabel
                    UiKit.bindBadge(
                        tile.badgeDot,
                        if (showDots) entry.badgeCount else 0,
                        prefs.numberedBadges,
                        accentColor
                    )
                    var loadedBitmap: Bitmap? = null
                    val tagKey = entry.key.flatten()
                    tile.icon.tag = tagKey
                    iconCache.loadAsync(entry, prefs, iconPx) { bmp ->
                        if (tile.icon.tag == tagKey && bmp != null) {
                            loadedBitmap = bmp
                            tile.icon.setImageBitmap(bmp)
                        }
                    }
                    dragController.attachTileGesture(
                        tileView = tile.root,
                        onTap = { v -> onLaunchApp?.invoke(entry, v) },
                        onShowAnchoredPopup = { v -> anchoredPopup.showForApp(v, entry, homeShortcut = item) },
                        onDismissAnchoredPopup = { anchoredPopup.dismiss() },
                        payloadProvider = { DragPayload.FromWorkspace(item, entry, loadedBitmap) }
                    )
                    tile.root
                }
                is HomeItem.PinnedShortcut -> {
                    val tile = UiKit.buildIconTile(context, scaledDp, showLabel = prefs.showHomeLabels, fontScale = fontScale, bold = bold)
                    tile.label.text = item.label
                    var loadedBitmap: Bitmap? = null
                    tile.icon.tag = item.shortcutId
                    repo.loadPinnedShortcutBitmapAsync(item, prefs, iconPx) { bmp ->
                        if (tile.icon.tag == item.shortcutId && bmp != null) {
                            loadedBitmap = bmp
                            tile.icon.setImageBitmap(bmp)
                        }
                    }
                    dragController.attachTileGesture(
                        tileView = tile.root,
                        onTap = { v -> onLaunchPinnedShortcut?.invoke(item, v) },
                        onShowAnchoredPopup = { v -> anchoredPopup.showForPinnedShortcut(v, item) },
                        onDismissAnchoredPopup = { anchoredPopup.dismiss() },
                        payloadProvider = { DragPayload.FromWorkspace(item, null, loadedBitmap) }
                    )
                    tile.root
                }
                is HomeItem.Folder -> {
                    val tile = UiKit.buildIconTile(context, scaledDp, showLabel = prefs.showHomeLabels, fontScale = fontScale, bold = bold)
                    tile.label.text = item.title
                    val totalNotif = if (showDots) item.members.sumOf { appLookup[it]?.badgeCount ?: 0 } else 0
                    UiKit.bindBadge(tile.badgeDot, totalNotif, prefs.numberedBadges, accentColor)

                    val primaryEntry = item.members.firstOrNull()?.let { appLookup[it] }
                    var folderBmp: Bitmap? = null

                    if (item.isCoverFolder && primaryEntry != null) {
                        // Smart Launcher Cover Folder: 1st app icon + miniature layered-corner badge
                        val renderCover = { primaryBmp: Bitmap? ->
                            val b = UiKit.composeCoverFolderIcon(
                                sizePx = iconPx,
                                shape = prefs.iconShape,
                                primaryBitmap = primaryBmp,
                                accentColor = accentColor,
                                cornerPercent = prefs.iconCornerPercent
                            )
                            folderBmp = b
                            tile.icon.setImageBitmap(b)
                        }
                        val cached = iconCache.getCachedImmediate(primaryEntry, prefs, iconPx)
                        renderCover(cached)
                        if (cached == null) {
                            val tagKey = "cover:${item.id}:${primaryEntry.key.flatten()}"
                            tile.icon.tag = tagKey
                            iconCache.loadAsync(primaryEntry, prefs, iconPx) { bmp ->
                                if (tile.icon.tag == tagKey) renderCover(bmp)
                            }
                        }
                        dragController.attachTileGesture(
                            tileView = tile.root,
                            onTap = { v -> onLaunchApp?.invoke(primaryEntry, v) },
                            onShowAnchoredPopup = { v -> onLongPressFolder?.invoke(item, v) },
                            onDismissAnchoredPopup = { anchoredPopup.dismiss() },
                            payloadProvider = { DragPayload.FromWorkspace(item, null, folderBmp) },
                            onSwipeUp = { onOpenFolder?.invoke(item) }
                        )
                    } else {
                        val previewEntries = item.members.take(4).mapNotNull { appLookup[it] }
                        val bitmaps = arrayOfNulls<Bitmap>(previewEntries.size)
                        val renderFolder = {
                            val b = UiKit.composeFolderPreview(iconPx, prefs.iconShape, bitmaps.toList(), prefs.iconCornerPercent)
                            folderBmp = b
                            tile.icon.setImageBitmap(b)
                        }
                        renderFolder()
                        previewEntries.forEachIndexed { idx, memberEntry ->
                            iconCache.loadAsync(memberEntry, prefs, iconPx / 2) { bmp ->
                                bitmaps[idx] = bmp
                                renderFolder()
                            }
                        }
                        dragController.attachTileGesture(
                            tileView = tile.root,
                            onTap = { onOpenFolder?.invoke(item) },
                            onShowAnchoredPopup = { v -> onLongPressFolder?.invoke(item, v) },
                            onDismissAnchoredPopup = { anchoredPopup.dismiss() },
                            payloadProvider = { DragPayload.FromWorkspace(item, null, folderBmp) }
                        )
                    }
                    tile.root
                }
                is HomeItem.Widget -> buildWidgetCellView(item)
                is HomeItem.NeuralWidget -> buildNeuralWidgetCellView(item, prefs, neuralLookup[item.extensionId])
            }

            child.layoutParams = CellLayoutParams(
                cellX = item.cellX.coerceIn(0, cols - 1),
                cellY = item.cellY.coerceIn(0, rows - 1),
                spanX = item.spanX.coerceIn(1, cols),
                spanY = item.spanY.coerceIn(1, rows)
            )
            addView(child)
        }
        requestLayout()
    }

    private fun buildWidgetCellView(widget: HomeItem.Widget): View {
        val frame = FrameLayout(context).apply {
            val p = UiKit.dp(context, 4f)
            setPadding(p, p, p, p)
            clipChildren = false
        }

        if (widget.isUnboundPlaceholder) {
            val placeholder = TextView(context).apply {
                text = "Нажми, чтобы восстановить виджет\n${widget.provider.substringAfterLast('/')}"
                textSize = 12f
                setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                gravity = Gravity.CENTER
                val p = UiKit.dp(context, 10f)
                setPadding(p, p, p, p)
                background = UiKit.rippleRounded(
                    UiKit.COLOR_SURFACE,
                    UiKit.dp(context, 16f).toFloat(),
                    UiKit.COLOR_BORDER,
                    UiKit.dp(context, 1f)
                )
                setOnClickListener { onRebindWidget?.invoke(widget) }
                setOnLongClickListener {
                    showDraggableWidgetResizeFrame(frame, widget)
                    true
                }
            }
            frame.addView(placeholder, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            return frame
        }

        val approxCellW = ((resources.displayMetrics.widthPixels / resources.displayMetrics.density) - 24f) / cols
        val approxCellH = 92f
        val hostView = widgetController.createHostView(
            activityContext = context,
            appWidgetId = widget.appWidgetId,
            widthDp = (approxCellW * widget.spanX).toInt(),
            heightDp = (approxCellH * widget.spanY).toInt(),
            onLongPress = { showDraggableWidgetResizeFrame(frame, widget) }
        )

        if (hostView != null) {
            frame.addView(hostView, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        } else {
            val broken = TextView(context).apply {
                text = "Виджет удалён из системы\n(нажми, чтобы убрать)"
                textSize = 11.5f
                setTextColor(UiKit.COLOR_TEXT_MUTED)
                gravity = Gravity.CENTER
                background = UiKit.roundedBg(UiKit.COLOR_SURFACE, UiKit.dp(context, 14f).toFloat(), UiKit.COLOR_BORDER, 1)
                setOnClickListener { onRemoveWidget?.invoke(widget) }
            }
            frame.addView(broken, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
        return frame
    }

    private fun buildNeuralWidgetCellView(
        item: HomeItem.NeuralWidget,
        prefs: LauncherPrefs,
        ext: NeuralExtension?
    ): View {
        val frame = FrameLayout(context).apply {
            val p = UiKit.dp(context, 4f)
            setPadding(p, p, p, p)
            clipChildren = false
        }
        val host = neuralActionHost
        if (ext == null || host == null) {
            val missing = TextView(context).apply {
                text = "ИИ-модуль удалён (нажми, чтобы убрать)"
                textSize = 11.5f
                setTextColor(UiKit.COLOR_TEXT_MUTED)
                gravity = Gravity.CENTER
                background = UiKit.roundedBg(UiKit.COLOR_SURFACE, UiKit.dp(context, 14f).toFloat(), UiKit.COLOR_BORDER, 1)
                setOnClickListener { onRemoveNeuralWidget?.invoke(item) }
            }
            frame.addView(missing, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            return frame
        }

        val card = NeuralWidgetCardView(context).apply {
            setOnLongClickListener {
                showDraggableItemResizeFrame(frame, item.id, item.cellX, item.cellY, item.spanX, item.spanY) {
                    onRemoveNeuralWidget?.invoke(item)
                }
                true
            }
        }
        card.bind(ext, prefs, host)
        frame.addView(card, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        return frame
    }

    /**
     * Real 4-edge draggable resize frame around any system Widget or AI NeuralWidget
     * (Left, Right, Top, Bottom handles) plus compact Remove / Done chips.
     */
    private fun showDraggableWidgetResizeFrame(container: FrameLayout, widget: HomeItem.Widget) {
        showDraggableItemResizeFrame(container, widget.id, widget.cellX, widget.cellY, widget.spanX, widget.spanY) {
            onRemoveWidget?.invoke(widget)
        }
    }

    private fun showDraggableItemResizeFrame(
        container: FrameLayout,
        itemId: Long,
        curCellX: Int,
        curCellY: Int,
        curSpanX: Int,
        curSpanY: Int,
        onRemove: () -> Unit
    ) {
        if (desktopLocked) {
            Toast.makeText(context, "Рабочий стол закреплён (сними замок в режиме обзора)", Toast.LENGTH_SHORT).show()
            return
        }
        val existing = container.findViewWithTag<View>("widget_resize_overlay")
        if (existing != null) {
            container.removeView(existing)
            return
        }

        val overlay = FrameLayout(context).apply {
            tag = "widget_resize_overlay"
            background = UiKit.roundedBg(
                Color.argb(90, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                UiKit.dp(context, 16f).toFloat(),
                accentColor,
                UiKit.dp(context, 2f)
            )
            isClickable = true
        }

        val cellW = ((width - paddingLeft - paddingRight).coerceAtLeast(1) / cols.toFloat()).coerceAtLeast(1f)
        val cellH = ((height - paddingTop - paddingBottom).coerceAtLeast(1) / rows.toFloat()).coerceAtLeast(1f)

        fun createEdgeHandle(edge: String, gravity: Int): View {
            val size = UiKit.dp(context, 24f)
            val handle = View(context).apply {
                layoutParams = FrameLayout.LayoutParams(size, size, gravity)
                background = UiKit.roundedBg(accentColor, size / 2f, UiKit.COLOR_OLED_BLACK, UiKit.dp(context, 2f))
            }
            var startX = 0f
            var startY = 0f
            handle.setOnTouchListener { v, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                        startX = ev.rawX
                        startY = ev.rawY
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        val dCols = ((ev.rawX - startX) / cellW).roundToInt()
                        val dRows = ((ev.rawY - startY) / cellH).roundToInt()
                        var nx = curCellX
                        var ny = curCellY
                        var nsx = curSpanX
                        var nsy = curSpanY
                        when (edge) {
                            "R" -> nsx = (curSpanX + dCols).coerceIn(1, cols - curCellX)
                            "L" -> {
                                val shifted = (curCellX + dCols).coerceIn(0, curCellX + curSpanX - 1)
                                nsx = curSpanX + (curCellX - shifted)
                                nx = shifted
                            }
                            "B" -> nsy = (curSpanY + dRows).coerceIn(1, rows - curCellY)
                            "T" -> {
                                val shifted = (curCellY + dRows).coerceIn(0, curCellY + curSpanY - 1)
                                nsy = curSpanY + (curCellY - shifted)
                                ny = shifted
                            }
                        }
                        if (nx != curCellX || ny != curCellY || nsx != curSpanX || nsy != curSpanY) {
                            onResizeWidgetBounds?.invoke(itemId, nx, ny, nsx, nsy)
                        }
                        true
                    }
                    else -> true
                }
            }
            return handle
        }

        overlay.addView(createEdgeHandle("L", Gravity.START or Gravity.CENTER_VERTICAL))
        overlay.addView(createEdgeHandle("R", Gravity.END or Gravity.CENTER_VERTICAL))
        overlay.addView(createEdgeHandle("T", Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        overlay.addView(createEdgeHandle("B", Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))

        val centerBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        }
        fun chip(label: String, fg: Int, act: () -> Unit) = TextView(context).apply {
            text = label
            textSize = 12f
            setTextColor(fg)
            val ph = UiKit.dp(context, 10f)
            val pv = UiKit.dp(context, 6f)
            setPadding(ph, pv, ph, pv)
            background = UiKit.rippleRounded(Color.argb(230, 14, 15, 22), UiKit.dp(context, 10f).toFloat(), UiKit.COLOR_BORDER, 1)
            setOnClickListener { act() }
        }
        centerBar.addView(chip("✕ Удалить", UiKit.COLOR_DANGER) { onRemove() })
        centerBar.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(UiKit.dp(context, 8f), 1) })
        centerBar.addView(chip("✓ Готово", UiKit.COLOR_TEXT_PRIMARY) { container.removeView(overlay) })
        overlay.addView(centerBar)

        container.addView(overlay, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    override fun dispatchDraw(canvas: Canvas) {
        val usableW = (width - paddingLeft - paddingRight).coerceAtLeast(1)
        val usableH = (height - paddingTop - paddingBottom).coerceAtLeast(1)
        val cellW = usableW.toFloat() / cols
        val cellH = usableH.toFloat() / rows

        // Subtle visual cell outlines in Workspace Edit Overview Mode (zero per-frame RectF allocations)
        if (editOverviewMode) {
            val inset = UiKit.dp(context, 4f).toFloat()
            val rad = UiKit.dp(context, 12f).toFloat()
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val left = paddingLeft + c * cellW + inset
                    val top = paddingTop + r * cellH + inset
                    tempRectF.set(left, top, left + cellW - inset * 2, top + cellH - inset * 2)
                    canvas.drawRoundRect(tempRectF, rad, rad, gridOutlinePaint)
                }
            }
        }

        // Live drop preview highlight (rounded rect for empty cell, glowing circle ring for Folder Merge!)
        hoverCell?.let { (cx, cy) ->
            val left = paddingLeft + cx * cellW + UiKit.dp(context, 5f)
            val top = paddingTop + cy * cellH + UiKit.dp(context, 5f)
            val right = paddingLeft + (cx + 1) * cellW - UiKit.dp(context, 5f)
            val bottom = paddingTop + (cy + 1) * cellH - UiKit.dp(context, 5f)
            dropFillPaint.color = Color.argb(46, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
            dropStrokePaint.color = accentColor
            if (hoverWillMergeFolder) {
                val radius = minOf(right - left, bottom - top) * 0.42f
                val midX = (left + right) / 2f
                val midY = (top + bottom) / 2f
                canvas.drawCircle(midX, midY, radius, dropFillPaint)
                canvas.drawCircle(midX, midY, radius, dropStrokePaint)
            } else {
                val rad = UiKit.dp(context, 16f).toFloat()
                tempRectF.set(left, top, right, bottom)
                canvas.drawRoundRect(tempRectF, rad, rad, dropFillPaint)
                canvas.drawRoundRect(tempRectF, rad, rad, dropStrokePaint)
            }
        }

        super.dispatchDraw(canvas)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val usableW = (w - paddingLeft - paddingRight).coerceAtLeast(1)
        val usableH = (h - paddingTop - paddingBottom).coerceAtLeast(1)
        val cellW = usableW / cols
        val cellH = usableH / rows

        for (i in 0 until childCount) {
            val child = getChildAt(i)
            val lp = child.layoutParams as? CellLayoutParams ?: continue
            val cw = (cellW * lp.spanX).coerceAtMost(usableW)
            val ch = (cellH * lp.spanY).coerceAtMost(usableH)
            child.measure(
                MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(ch, MeasureSpec.EXACTLY)
            )
        }
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val usableW = (r - l - paddingLeft - paddingRight).coerceAtLeast(1)
        val usableH = (b - t - paddingTop - paddingBottom).coerceAtLeast(1)
        val cellW = usableW / cols
        val cellH = usableH / rows

        for (i in 0 until childCount) {
            val child = getChildAt(i)
            val lp = child.layoutParams as? CellLayoutParams ?: continue
            val left = paddingLeft + lp.cellX * cellW
            val top = paddingTop + lp.cellY * cellH
            child.layout(left, top, left + child.measuredWidth, top + child.measuredHeight)
        }
    }

    class CellLayoutParams(
        val cellX: Int,
        val cellY: Int,
        val spanX: Int = 1,
        val spanY: Int = 1
    ) : LayoutParams(MATCH_PARENT, MATCH_PARENT)
}
