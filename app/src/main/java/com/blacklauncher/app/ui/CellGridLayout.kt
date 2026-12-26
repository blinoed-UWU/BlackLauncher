package com.blacklauncher.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextUtils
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
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import com.blacklauncher.app.R
import com.blacklauncher.app.data.LauncherRepository
import com.blacklauncher.app.icons.IconCache
import com.blacklauncher.app.model.AppEntry
import com.blacklauncher.app.model.AppFocusBucket
import com.blacklauncher.app.model.ComponentKey
import com.blacklauncher.app.model.HomeItem
import com.blacklauncher.app.model.LauncherPrefs
import com.blacklauncher.app.neural.NeuralExtension
import com.blacklauncher.app.services.BlackNotificationListener
import com.blacklauncher.app.util.GridCollisionHelper
import com.blacklauncher.app.widgets.AppWidgetController
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Custom O(N) ViewGroup implementing Classic Desktop grid pages (3x5 .. 5x7)
 * with 4-Way 2D Resizable Bento App & Live Folder Cards, Monarch G2 20dp Adaptive Corner Locking,
 * Edit Mode Multi-Select glowing rings, continuous finger drag-and-drop highlights,
 * folder-merge ring preview, PinnedShortcuts (Chrome PWAs), and live 4-edge draggable resizing.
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
    private var multiSelectMode: Boolean = false
    private var selectedItemIds: Set<Long> = emptySet()
    private var accentColor: Int = UiKit.COLOR_ACCENT
    private var boundItems: List<HomeItem> = emptyList()
    private val itemContainers = HashMap<Long, FrameLayout>()

    var onLaunchApp: ((AppEntry, View) -> Unit)? = null
    var onLaunchPinnedShortcut: ((HomeItem.PinnedShortcut, View) -> Unit)? = null
    var onOpenFolder: ((HomeItem.Folder) -> Unit)? = null
    var onLongPressFolder: ((HomeItem.Folder, View) -> Unit)? = null
    var onRebindWidget: ((HomeItem.Widget) -> Unit)? = null
    var onResizeWidgetBounds: ((Long, Int, Int, Int, Int) -> Unit)? = null
    var onRemoveWidget: ((HomeItem.Widget) -> Unit)? = null
    var onRemoveNeuralWidget: ((HomeItem.NeuralWidget) -> Unit)? = null
    var onToggleMultiSelectItem: ((Long) -> Unit)? = null
    var neuralActionHost: NeuralWidgetCardView.ActionHost? = null
    var onDoubleTapEmpty: (() -> Unit)? = null
    var onLongPressEmpty: (() -> Unit)? = null
    var onEmptyTapAt: ((Float, Float) -> Unit)? = null

    private var hoverCell: Pair<Int, Int>? = null
    private var hoverWillMergeFolder: Boolean = false
    private val tempRectF = RectF()
    private val tempGlobalRect = Rect()
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    // Pre-allocated live 4-edge resize preview state (0 allocations in ACTION_MOVE / dispatchDraw)
    private var hasResizePreview: Boolean = false
    private var resizePreviewBlocked: Boolean = false
    private val resizePreviewBounds = IntArray(4)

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

    private val resizePreviewFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val resizePreviewStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = UiKit.dp(context, 2f).toFloat()
    }

    // Pre-allocated Multi-Select Monarch glow ring & checkmark paints (0 allocations in dispatchDraw)
    private val multiSelectGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = UiKit.dp(context, 5f).toFloat()
    }
    private val multiSelectRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = UiKit.dp(context, 2f).toFloat()
    }
    private val multiSelectBadgeFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val multiSelectBadgeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = UiKit.dp(context, 1.5f).toFloat()
        color = UiKit.COLOR_OLED_BLACK
    }
    private val multiSelectCheckPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = UiKit.dp(context, 2f).toFloat()
        color = UiKit.COLOR_OLED_BLACK
    }

    private var multiDownRawX = 0f
    private var multiDownRawY = 0f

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
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (multiSelectMode) {
            return true
        }
        return super.onInterceptTouchEvent(ev)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (multiSelectMode) {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    multiDownRawX = event.rawX
                    multiDownRawY = event.rawY
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    val dist = hypot(
                        (event.rawX - multiDownRawX).toDouble(),
                        (event.rawY - multiDownRawY).toDouble()
                    ).toFloat()
                    if (dist <= touchSlop * 1.4f) {
                        val cell = mapRawPointToCell(event.rawX, event.rawY)
                        if (cell != null) {
                            val target = findSelectableItemAtCell(cell.first, cell.second)
                            if (target != null) {
                                if (repo.prefs.value.hapticFeedback) {
                                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                                onToggleMultiSelectItem?.invoke(target.id)
                            }
                        }
                    }
                    return true
                }
            }
            return true
        }
        emptyGestureDetector.onTouchEvent(event)
        return true
    }

    private fun findSelectableItemAtCell(cx: Int, cy: Int): HomeItem? {
        for (i in boundItems.indices) {
            val it = boundItems[i]
            if (it.isDock) continue
            if (it is HomeItem.AppShortcut || it is HomeItem.Folder) {
                val sx = it.spanX.coerceAtLeast(1)
                val sy = it.spanY.coerceAtLeast(1)
                if (cx in it.cellX until (it.cellX + sx) && cy in it.cellY until (it.cellY + sy)) {
                    return it
                }
            }
        }
        return null
    }

    fun setEditOverviewMode(enabled: Boolean) {
        if (editOverviewMode != enabled) {
            editOverviewMode = enabled
            if (!enabled) {
                multiSelectMode = false
                selectedItemIds = emptySet()
            }
            invalidate()
        }
    }

    fun setMultiSelectState(active: Boolean, selectedIds: Set<Long>) {
        val changed = multiSelectMode != active || selectedItemIds != selectedIds
        multiSelectMode = active
        selectedItemIds = if (active) selectedIds else emptySet()
        if (changed) {
            invalidate()
        }
    }

    fun startManualResizeForItem(itemId: Long) {
        val container = itemContainers[itemId] ?: return
        val item = boundItems.firstOrNull { it.id == itemId } ?: return
        val (maxSx, maxSy) = GridCollisionHelper.maxSpansForItem(item, cols, rows)
        val isWidgetLike = item is HomeItem.Widget || item is HomeItem.NeuralWidget
        showDraggableItemResizeFrame(
            container = container,
            itemId = item.id,
            curCellX = item.cellX,
            curCellY = item.cellY,
            curSpanX = item.spanX.coerceAtLeast(1),
            curSpanY = item.spanY.coerceAtLeast(1),
            maxSpanX = maxSx,
            maxSpanY = maxSy,
            showDeleteChip = isWidgetLike,
            onRemove = {
                when (item) {
                    is HomeItem.Widget -> onRemoveWidget?.invoke(item)
                    is HomeItem.NeuralWidget -> onRemoveNeuralWidget?.invoke(item)
                    else -> repo.removeHomeItem(item.id)
                }
            }
        )
    }

    fun updateDragHover(rawX: Float, rawY: Float): Pair<Int, Int>? {
        val cell = mapRawPointToCell(rawX, rawY)
        hoverCell = cell
        hoverWillMergeFolder = if (cell != null) {
            boundItems.any {
                !it.isDock && (it is HomeItem.AppShortcut || it is HomeItem.Folder) &&
                    cell.first in it.cellX until (it.cellX + it.spanX.coerceAtLeast(1)) &&
                    cell.second in it.cellY until (it.cellY + it.spanY.coerceAtLeast(1))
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
        if (!getGlobalVisibleRect(tempGlobalRect)) return null
        if (rawX < tempGlobalRect.left || rawX > tempGlobalRect.right ||
            rawY < tempGlobalRect.top || rawY > tempGlobalRect.bottom
        ) return null
        val localX = rawX - tempGlobalRect.left - paddingLeft
        val localY = rawY - tempGlobalRect.top - paddingTop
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
        cols = prefs.gridCols.coerceIn(3, 5)
        rows = prefs.gridRows.coerceIn(5, 7)
        desktopLocked = prefs.desktopLocked
        accentColor = prefs.resolvedAccentColor
        boundItems = items
        itemContainers.clear()
        clearResizePreview()

        val padH = UiKit.dp(context, prefs.gridPaddingDp.coerceIn(4, 28).toFloat())
        val basePadVDp = (prefs.gridPaddingDp - 2).coerceIn(4, 24).toFloat()
        val hudClearanceDp = if (prefs.showFpsRamHud) 34f else 0f
        val padTop = UiKit.dp(context, basePadVDp + hudClearanceDp)
        val padBottom = UiKit.dp(context, basePadVDp)
        setPadding(padH, padTop, padH, padBottom)
        val showDots = prefs.effectiveShowDots
        val fontScale = prefs.fontScalePercent / 100f
        val bold = prefs.boldLabels

        removeAllViews()

        val baseDp = when {
            cols >= 5 || rows >= 7 -> 42f
            cols == 3 -> 54f
            else -> 50f
        }
        val scaledDp = (baseDp * (prefs.iconScalePercent / 100f)).coerceIn(32f, 64f)
        val iconPx = UiKit.dp(context, scaledDp)

        for (item in items) {
            val clampedSx = item.spanX.coerceIn(1, cols)
            val clampedSy = item.spanY.coerceIn(1, rows)
            val clampedCx = item.cellX.coerceIn(0, (cols - clampedSx).coerceAtLeast(0))
            val clampedCy = item.cellY.coerceIn(0, (rows - clampedSy).coerceAtLeast(0))
            val isMultiSpan = clampedSx > 1 || clampedSy > 1

            val child: View = when (item) {
                is HomeItem.AppShortcut -> {
                    val entry = appLookup[item.key] ?: continue
                    val hostFrame = FrameLayout(context).apply { clipChildren = false }
                    itemContainers[item.id] = hostFrame
                    val content = if (isMultiSpan) {
                        buildBentoAppCard(item, entry, prefs, clampedSx, clampedSy, showDots, fontScale, bold, hostFrame)
                    } else {
                        buildSingleCellAppTile(item, entry, prefs, scaledDp, iconPx, showDots, fontScale, bold, hostFrame)
                    }
                    hostFrame.addView(content, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
                    hostFrame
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
                    val hostFrame = FrameLayout(context).apply { clipChildren = false }
                    itemContainers[item.id] = hostFrame
                    val content = if (isMultiSpan) {
                        buildBentoFolderCard(item, prefs, appLookup, clampedSx, clampedSy, showDots, fontScale, hostFrame)
                    } else {
                        buildSingleCellFolderTile(item, prefs, appLookup, scaledDp, iconPx, showDots, fontScale, bold, hostFrame)
                    }
                    hostFrame.addView(content, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
                    hostFrame
                }
                is HomeItem.Widget -> buildWidgetCellView(item).also {
                    if (it is FrameLayout) itemContainers[item.id] = it
                }
                is HomeItem.NeuralWidget -> buildNeuralWidgetCellView(item, prefs, neuralLookup[item.extensionId]).also {
                    if (it is FrameLayout) itemContainers[item.id] = it
                }
            }

            child.layoutParams = CellLayoutParams(
                cellX = clampedCx,
                cellY = clampedCy,
                spanX = clampedSx,
                spanY = clampedSy
            )
            addView(child)
        }
        requestLayout()
    }

    private fun buildSingleCellAppTile(
        item: HomeItem.AppShortcut,
        entry: AppEntry,
        prefs: LauncherPrefs,
        scaledDp: Float,
        iconPx: Int,
        showDots: Boolean,
        fontScale: Float,
        bold: Boolean,
        hostFrame: FrameLayout
    ): View {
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
            onShowAnchoredPopup = {
                anchoredPopup.showForApp(
                    anchorView = hostFrame,
                    app = entry,
                    homeShortcut = item,
                    onRequestManualResize = { startManualResizeForItem(item.id) }
                )
            },
            onDismissAnchoredPopup = { anchoredPopup.dismiss() },
            payloadProvider = { DragPayload.FromWorkspace(item, entry, loadedBitmap) }
        )
        return tile.root
    }

    /**
     * Responsive 4-Way 2D Bento App Card (2x1 wide pill, 1x2 vertical stack, 2x2+ flagship shortcut card)
     * with Monarch G2 20dp adaptive corner locking + active Glass/OLED specular top rim.
     */
    private fun buildBentoAppCard(
        item: HomeItem.AppShortcut,
        entry: AppEntry,
        prefs: LauncherPrefs,
        spanX: Int,
        spanY: Int,
        showDots: Boolean,
        fontScale: Float,
        bold: Boolean,
        hostFrame: FrameLayout
    ): View {
        val outer = FrameLayout(context).apply {
            val inset = UiKit.dp(context, 4f)
            setPadding(inset, inset, inset, inset)
            clipChildren = false
        }

        val liveSum = BlackNotificationListener.summaries.value[entry.key.packageName]
        val liveCount = if (showDots) maxOf(entry.badgeCount, liveSum?.count ?: 0) else 0
        val liveSnippet = if (showDots) {
            entry.notificationPreview?.takeIf { it.isNotBlank() } ?: liveSum?.previewLine
        } else {
            null
        }
        val appTags = repo.getTagsForApp(entry.key)
        val hasAlert = liveCount > 0 || !liveSnippet.isNullOrBlank()
        val displayTitle = item.customTitle?.takeIf { it.isNotBlank() } ?: entry.displayLabel
        var loadedBitmap: Bitmap? = null

        fun showPopup() {
            anchoredPopup.showForApp(
                anchorView = hostFrame,
                app = entry,
                homeShortcut = item,
                onRequestManualResize = { startManualResizeForItem(item.id) }
            )
        }

        fun loadAppIconInto(img: ImageView, sizeDp: Float) {
            val px = UiKit.dp(context, sizeDp)
            val tagKey = "bento:${item.id}:${entry.key.flatten()}"
            img.tag = tagKey
            val cached = iconCache.getCachedImmediate(entry, prefs, px)
            if (cached != null) {
                loadedBitmap = cached
                img.setImageBitmap(cached)
            } else {
                iconCache.loadAsync(entry, prefs, px) { bmp ->
                    if (img.tag == tagKey && bmp != null) {
                        loadedBitmap = bmp
                        img.setImageBitmap(bmp)
                    }
                }
            }
        }

        val categoryRu = com.blacklauncher.app.model.AppCategory.entries
            .firstOrNull { it == entry.category }?.titleRu ?: "Приложение"
        val subtitleFallback = when {
            !liveSnippet.isNullOrBlank() -> liveSnippet
            appTags.isNotEmpty() -> appTags.take(2).joinToString(" ") { "#$it" }
            entry.focusBucket != AppFocusBucket.ANY -> "Фокус: ${entry.focusBucket.titleRu}"
            else -> categoryRu
        }
        val subtitleIsAccent = liveSnippet.isNullOrBlank() && (appTags.isNotEmpty() || entry.focusBucket != AppFocusBucket.ANY)

        val cardView: View = when {
            // 1. 2x1 (or 3x1, 4x1) Horizontal Wide Bento App Card
            spanX >= 2 && spanY == 1 -> {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    val ph = UiKit.dp(context, 10f)
                    val pv = UiKit.dp(context, 7f)
                    setPadding(ph, pv, ph, pv)
                    background = GlassStyleHelper.bentoCardBackground(context, prefs, accentStroke = hasAlert, ripple = true)
                }

                val iconSizeDp = if (rows >= 7) 34f else 40f
                val iconBox = FrameLayout(context).apply {
                    val s = UiKit.dp(context, iconSizeDp)
                    layoutParams = LinearLayout.LayoutParams(s, s).apply {
                        marginEnd = UiKit.dp(context, 9f)
                    }
                    clipChildren = false
                }
                val img = ImageView(context).apply {
                    layoutParams = FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }
                loadAppIconInto(img, iconSizeDp)
                val badge = TextView(context).apply { gravity = Gravity.CENTER }
                UiKit.bindBadge(badge, liveCount, prefs.numberedBadges, accentColor)
                iconBox.addView(img)
                iconBox.addView(badge)

                val textCol = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
                }
                textCol.addView(TextView(context).apply {
                    text = displayTitle
                    textSize = (13f * fontScale).coerceIn(11f, 15f)
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                textCol.addView(TextView(context).apply {
                    text = subtitleFallback
                    textSize = 11f
                    setTextColor(
                        when {
                            !liveSnippet.isNullOrBlank() -> UiKit.COLOR_TEXT_PRIMARY
                            subtitleIsAccent -> accentColor
                            else -> UiKit.COLOR_TEXT_SECONDARY
                        }
                    )
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(0, UiKit.dp(context, 1.5f), 0, 0)
                })

                row.addView(iconBox)
                row.addView(textCol)
                row.addView(android.widget.ImageView(context).apply {
                    setImageDrawable(UiKit.tintedIcon(context, com.blacklauncher.app.R.drawable.ic_chevron_right, 15f, UiKit.COLOR_TEXT_MUTED))
                    alpha = 0.65f
                    layoutParams = LinearLayout.LayoutParams(UiKit.dp(context, 16f), UiKit.dp(context, 16f)).apply {
                        marginStart = UiKit.dp(context, 4f)
                    }
                })
                row
            }

            // 2. 1x2 Vertical Stacked Bento App Card
            spanX == 1 && spanY >= 2 -> {
                val col = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    val p = UiKit.dp(context, 8f)
                    setPadding(p, p, p, p)
                    background = GlassStyleHelper.bentoCardBackground(context, prefs, accentStroke = hasAlert, ripple = true)
                }
                val iconSizeDp = if (cols >= 5) 38f else 44f
                val iconBox = FrameLayout(context).apply {
                    val s = UiKit.dp(context, iconSizeDp)
                    layoutParams = LinearLayout.LayoutParams(s, s)
                    clipChildren = false
                }
                val img = ImageView(context).apply {
                    layoutParams = FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }
                loadAppIconInto(img, iconSizeDp)
                val badge = TextView(context).apply { gravity = Gravity.CENTER }
                UiKit.bindBadge(badge, liveCount, prefs.numberedBadges, accentColor)
                iconBox.addView(img)
                iconBox.addView(badge)
                col.addView(iconBox)

                col.addView(TextView(context).apply {
                    text = displayTitle
                    textSize = (12f * fontScale).coerceIn(10.5f, 14f)
                    typeface = if (bold || hasAlert) Typeface.DEFAULT_BOLD else Typeface.DEFAULT_BOLD
                    setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                    gravity = Gravity.CENTER
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                        topMargin = UiKit.dp(context, 7f)
                        bottomMargin = UiKit.dp(context, 6f)
                    }
                })

                val pillLabel = when {
                    liveCount > 0 -> "$liveCount увед."
                    appTags.isNotEmpty() -> "#${appTags.first()}"
                    else -> "Запуск"
                }
                col.addView(TextView(context).apply {
                    text = pillLabel
                    textSize = 10f
                    typeface = Typeface.DEFAULT_BOLD
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(if (liveCount > 0) UiKit.COLOR_OLED_BLACK else accentColor)
                    val ph = UiKit.dp(context, 7f)
                    val pv = UiKit.dp(context, 3f)
                    setPadding(ph, pv, ph, pv)
                    background = UiKit.roundedBg(
                        if (liveCount > 0) accentColor else Color.argb(32, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                        UiKit.dp(context, 9f).toFloat(),
                        accentColor,
                        if (liveCount > 0) 0 else 1
                    )
                })
                col
            }

            // 3. 2x2+ Flagship Bento App Card (Header + Live Preview + up to 2 clickable Android App Shortcut chips)
            else -> {
                val col = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    val p = UiKit.dp(context, if (rows >= 7) 9f else 11f)
                    setPadding(p, p, p, p)
                    background = GlassStyleHelper.bentoCardBackground(context, prefs, accentStroke = hasAlert, ripple = true)
                }

                // Top Header (Icon + Title + Badge)
                val headerRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val iconSizeDp = if (rows >= 7) 32f else 36f
                val img = ImageView(context).apply {
                    val s = UiKit.dp(context, iconSizeDp)
                    layoutParams = LinearLayout.LayoutParams(s, s).apply {
                        marginEnd = UiKit.dp(context, 8f)
                    }
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }
                loadAppIconInto(img, iconSizeDp)
                headerRow.addView(img)

                headerRow.addView(TextView(context).apply {
                    text = displayTitle
                    textSize = (13.5f * fontScale).coerceIn(11.5f, 15.5f)
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
                })

                if (liveCount > 0) {
                    val badge = TextView(context).apply { gravity = Gravity.CENTER }
                    UiKit.bindBadge(badge, liveCount, true, accentColor)
                    badge.layoutParams = LinearLayout.LayoutParams(
                        LayoutParams.WRAP_CONTENT,
                        badge.minHeight.coerceAtLeast(UiKit.dp(context, 16f))
                    ).apply { marginStart = UiKit.dp(context, 4f) }
                    headerRow.addView(badge)
                }
                col.addView(headerRow)

                // Middle Live Notification / Structured Info Well (eliminates dead empty space)
                val infoWell = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.TOP or Gravity.START
                    val wp = UiKit.dp(context, 10f)
                    setPadding(wp, UiKit.dp(context, 9f), wp, UiKit.dp(context, 9f))
                    background = UiKit.roundedBg(
                        Color.argb(16, 255, 255, 255),
                        UiKit.dp(context, 12f).toFloat(),
                        UiKit.COLOR_BORDER,
                        1
                    )
                    layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply {
                        topMargin = UiKit.dp(context, 8f)
                        bottomMargin = UiKit.dp(context, 8f)
                    }
                }
                val metaHeader = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                metaHeader.addView(TextView(context).apply {
                    text = if (!liveSnippet.isNullOrBlank()) "УВЕДОМЛЕНИЕ" else entry.category.titleRu.uppercase()
                    textSize = 9.5f
                    letterSpacing = 0.09f
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setTextColor(if (!liveSnippet.isNullOrBlank()) accentColor else UiKit.COLOR_TEXT_MUTED)
                    layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
                })
                if (entry.launchCount > 0) {
                    metaHeader.addView(TextView(context).apply {
                        text = "${entry.launchCount}×"
                        textSize = 9.5f
                        fontFeatureSettings = "tnum"
                        setTextColor(UiKit.COLOR_TEXT_MUTED)
                    })
                }
                infoWell.addView(metaHeader)
                infoWell.addView(TextView(context).apply {
                    text = when {
                        !liveSnippet.isNullOrBlank() -> liveSnippet
                        appTags.isNotEmpty() -> appTags.take(2).joinToString(" · ") { "#$it" }
                        entry.focusBucket != AppFocusBucket.ANY -> "Профиль: ${entry.focusBucket.titleRu}"
                        else -> "Быстрый доступ"
                    }
                    textSize = 12f
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    setTextColor(if (subtitleIsAccent) accentColor else UiKit.COLOR_TEXT_PRIMARY)
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(0, UiKit.dp(context, 5f), 0, 0)
                })
                if (appTags.isNotEmpty() && !liveSnippet.isNullOrBlank()) {
                    infoWell.addView(TextView(context).apply {
                        text = appTags.take(2).joinToString(" · ") { "#$it" }
                        textSize = 10f
                        setTextColor(accentColor)
                        setPadding(0, UiKit.dp(context, 4f), 0, 0)
                    })
                } else {
                    infoWell.addView(View(context).apply {
                        layoutParams = LinearLayout.LayoutParams(1, 0, 1f)
                    })
                    infoWell.addView(TextView(context).apply {
                        text = if (entry.focusBucket != AppFocusBucket.ANY) {
                            "Фокус: ${entry.focusBucket.titleRu}"
                        } else {
                            "Bento ${spanX}×${spanY}"
                        }
                        textSize = 10f
                        fontFeatureSettings = "tnum"
                        setTextColor(UiKit.COLOR_TEXT_MUTED)
                    })
                }
                col.addView(infoWell)

                // Bottom Clickable Android App Shortcut Chips (up to 2)
                val shortcuts = repo.getAppShortcuts(entry).take(2)
                val chipsRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
                }

                if (shortcuts.isNotEmpty()) {
                    shortcuts.forEachIndexed { idx, sc ->
                        val scLabel = (sc.shortLabel ?: sc.longLabel)?.toString()?.takeIf { it.isNotBlank() } ?: "Действие"
                        val chip = buildBentoShortcutChip(scLabel, onLongPress = { showPopup() }) {
                            repo.startShortcut(sc)
                        }
                        chip.layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                            if (idx > 0) marginStart = UiKit.dp(context, 5f)
                        }
                        chipsRow.addView(chip)
                    }
                } else {
                    val launchChip = buildBentoShortcutChip("Открыть", onLongPress = { showPopup() }) { v ->
                        onLaunchApp?.invoke(entry, v)
                    }
                    launchChip.layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
                    chipsRow.addView(launchChip)
                }
                col.addView(chipsRow)
                col
            }
        }

        dragController.attachTileGesture(
            tileView = cardView,
            onTap = { v -> onLaunchApp?.invoke(entry, v) },
            onShowAnchoredPopup = { showPopup() },
            onDismissAnchoredPopup = { anchoredPopup.dismiss() },
            payloadProvider = { DragPayload.FromWorkspace(item, entry, loadedBitmap) }
        )

        outer.addView(cardView, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        return outer
    }

    private fun buildBentoShortcutChip(
        label: String,
        onLongPress: () -> Unit,
        onTap: (View) -> Unit
    ): TextView = TextView(context).apply {
        text = label
        textSize = 11f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(UiKit.COLOR_TEXT_PRIMARY)
        gravity = Gravity.CENTER_VERTICAL
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        compoundDrawablePadding = UiKit.dp(context, 4f)
        val bolt = ContextCompat.getDrawable(context, R.drawable.ic_bolt)?.mutate()
        if (bolt != null) {
            val bs = UiKit.dp(context, 12f)
            bolt.setBounds(0, 0, bs, bs)
            DrawableCompat.setTint(bolt, accentColor)
            setCompoundDrawablesRelative(bolt, null, null, null)
        }
        val ph = UiKit.dp(context, 7f)
        val pv = UiKit.dp(context, 5f)
        setPadding(ph, pv, ph, pv)
        background = UiKit.rippleRounded(
            Color.argb(190, 20, 22, 31),
            UiKit.dp(context, 10f).toFloat(),
            Color.argb(85, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
            1
        )
        setOnClickListener { v -> onTap(v) }
        setOnLongClickListener {
            onLongPress()
            true
        }
    }

    private fun buildSingleCellFolderTile(
        item: HomeItem.Folder,
        prefs: LauncherPrefs,
        appLookup: Map<ComponentKey, AppEntry>,
        scaledDp: Float,
        iconPx: Int,
        showDots: Boolean,
        fontScale: Float,
        bold: Boolean,
        hostFrame: FrameLayout
    ): View {
        val tile = UiKit.buildIconTile(context, scaledDp, showLabel = prefs.showHomeLabels, fontScale = fontScale, bold = bold)
        tile.label.text = item.title
        val totalNotif = if (showDots) item.members.sumOf { appLookup[it]?.badgeCount ?: 0 } else 0
        UiKit.bindBadge(tile.badgeDot, totalNotif, prefs.numberedBadges, accentColor)

        val primaryEntry = item.members.firstOrNull()?.let { appLookup[it] }
        var folderBmp: Bitmap? = null

        if (item.isCoverFolder && primaryEntry != null) {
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
                onShowAnchoredPopup = { onLongPressFolder?.invoke(item, hostFrame) },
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
                onShowAnchoredPopup = { onLongPressFolder?.invoke(item, hostFrame) },
                onDismissAnchoredPopup = { anchoredPopup.dismiss() },
                payloadProvider = { DragPayload.FromWorkspace(item, null, folderBmp) }
            )
        }
        return tile.root
    }

    /**
     * Expanded 2D Live Bento Folder Card (2x1, 1x2, 2x2+):
     * Renders up to 4 or 6 directly clickable sub-app icons (1-tap direct launch without dialog!)
     * plus compact folder title & expand pill to open the full folder sheet.
     */
    private fun buildBentoFolderCard(
        item: HomeItem.Folder,
        prefs: LauncherPrefs,
        appLookup: Map<ComponentKey, AppEntry>,
        spanX: Int,
        spanY: Int,
        showDots: Boolean,
        fontScale: Float,
        hostFrame: FrameLayout
    ): View {
        val outer = FrameLayout(context).apply {
            val inset = UiKit.dp(context, 4f)
            setPadding(inset, inset, inset, inset)
            clipChildren = false
        }

        val members = item.members.mapNotNull { appLookup[it] }
        val totalNotif = if (showDots) members.sumOf { it.badgeCount } else 0

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val p = UiKit.dp(context, if (rows >= 7 || spanX == 1) 7f else 9f)
            setPadding(p, p, p, p)
            background = GlassStyleHelper.bentoCardBackground(context, prefs, accentStroke = totalNotif > 0, ripple = true)
        }

        // Folder Header Row (tapping opens full folder sheet)
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiKit.dp(context, 2f), 0, UiKit.dp(context, 2f), UiKit.dp(context, 4f))
            setOnClickListener { onOpenFolder?.invoke(item) }
            setOnLongClickListener {
                onLongPressFolder?.invoke(item, hostFrame)
                true
            }
        }
        headerRow.addView(TextView(context).apply {
            text = item.title
            textSize = (11.5f * fontScale).coerceIn(10f, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        })
        if (totalNotif > 0) {
            val badge = TextView(context).apply { gravity = Gravity.CENTER }
            UiKit.bindBadge(badge, totalNotif, true, accentColor)
            badge.layoutParams = LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,
                badge.minHeight.coerceAtLeast(UiKit.dp(context, 15f))
            ).apply { marginEnd = UiKit.dp(context, 4f) }
            headerRow.addView(badge)
        }
        headerRow.addView(TextView(context).apply {
            text = "${members.size} ↗"
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(accentColor)
            val ph = UiKit.dp(context, 6f)
            val pv = UiKit.dp(context, 2f)
            setPadding(ph, pv, ph, pv)
            background = UiKit.roundedBg(
                Color.argb(30, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                UiKit.dp(context, 7f).toFloat(),
                Color.argb(95, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                1
            )
        })
        card.addView(headerRow)

        val gridCols: Int
        val gridRows: Int
        val subIconDp: Float
        when {
            spanX >= 2 && spanY == 1 -> {
                gridCols = if (spanX >= 3) minOf(6, maxOf(4, members.size)) else 4
                gridRows = 1
                subIconDp = if (rows >= 7) 29f else 33f
            }
            spanX == 1 && spanY >= 2 -> {
                gridCols = 2
                gridRows = 2
                subIconDp = if (cols >= 5) 28f else 32f
            }
            else -> {
                gridCols = if (spanX >= 3 || members.size > 4) 3 else 2
                gridRows = 2
                subIconDp = when {
                    gridCols >= 3 && rows >= 7 -> 30f
                    gridCols >= 3 -> 35f
                    rows >= 7 -> 34f
                    else -> 40f
                }
            }
        }
        val maxVisibleSlots = gridCols * gridRows
        val subIconPx = UiKit.dp(context, subIconDp)

        val subGrid = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }

        val showSubLabels = spanX >= 2 && spanY >= 2 && gridCols == 2 && rows <= 6
        for (r in 0 until gridRows) {
            val rowView = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            }
            for (c in 0 until gridCols) {
                val idx = r * gridCols + c
                val subSlot = FrameLayout(context).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                        val m = UiKit.dp(context, if (showSubLabels) 3f else 2f)
                        setMargins(m, m, m, m)
                    }
                    clipChildren = false
                }
                if (idx < members.size && idx < maxVisibleSlots) {
                    val memberApp = members[idx]
                    val well = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        val wp = UiKit.dp(context, 4f)
                        setPadding(wp, wp, wp, wp)
                        layoutParams = FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
                        background = if (showSubLabels) {
                            UiKit.rippleRounded(Color.argb(14, 255, 255, 255), UiKit.dp(context, 13f).toFloat(), UiKit.COLOR_BORDER, 1)
                        } else {
                            UiKit.rippleRounded(Color.TRANSPARENT, UiKit.dp(context, 10f).toFloat())
                        }
                    }
                    val effectiveIconDp = if (showSubLabels) (subIconDp - 5f).coerceAtLeast(30f) else subIconDp
                    val effectiveIconPx = UiKit.dp(context, effectiveIconDp)
                    val iconHolder = FrameLayout(context).apply {
                        layoutParams = LinearLayout.LayoutParams(effectiveIconPx, effectiveIconPx)
                        clipChildren = false
                    }
                    val img = ImageView(context).apply {
                        layoutParams = FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }
                    val tagKey = "bento_folder:${item.id}:${memberApp.key.flatten()}"
                    img.tag = tagKey
                    val immediate = iconCache.getCachedImmediate(memberApp, prefs, effectiveIconPx)
                    if (immediate != null) {
                        img.setImageBitmap(immediate)
                    } else {
                        iconCache.loadAsync(memberApp, prefs, effectiveIconPx) { bmp ->
                            if (img.tag == tagKey && bmp != null) {
                                img.setImageBitmap(bmp)
                            }
                        }
                    }
                    iconHolder.addView(img)
                    if (showDots && memberApp.badgeCount > 0) {
                        val dot = TextView(context).apply { gravity = Gravity.CENTER }
                        UiKit.bindBadge(dot, memberApp.badgeCount, false, accentColor)
                        iconHolder.addView(dot)
                    }
                    well.addView(iconHolder)
                    if (showSubLabels) {
                        well.addView(TextView(context).apply {
                            text = memberApp.displayLabel
                            textSize = 9.5f
                            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                            gravity = Gravity.CENTER_HORIZONTAL
                            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                                topMargin = UiKit.dp(context, 3f)
                            }
                        })
                    }
                    well.setOnClickListener { v ->
                        onLaunchApp?.invoke(memberApp, v)
                    }
                    well.setOnLongClickListener {
                        onLongPressFolder?.invoke(item, hostFrame)
                        true
                    }
                    TactileSpringHelper.attachPressSpring(well) {
                        prefs.springMicroPress && TactileSpringHelper.isMotionAllowed(context, repo.tuning.value)
                    }
                    subSlot.addView(well)
                } else {
                    subSlot.setOnClickListener { onOpenFolder?.invoke(item) }
                    subSlot.setOnLongClickListener {
                        onLongPressFolder?.invoke(item, hostFrame)
                        true
                    }
                }
                rowView.addView(subSlot)
            }
            subGrid.addView(rowView)
        }
        card.addView(subGrid)

        // Compose folder preview bitmap lazily for drag ghost
        val previewEntries = members.take(4)
        val previewBitmaps = arrayOfNulls<Bitmap>(previewEntries.size)
        var folderDragBmp: Bitmap? = null
        val ghostPx = UiKit.dp(context, 48f)
        previewEntries.forEachIndexed { idx, m ->
            previewBitmaps[idx] = iconCache.getCachedImmediate(m, prefs, ghostPx / 2)
        }
        folderDragBmp = UiKit.composeFolderPreview(ghostPx, prefs.iconShape, previewBitmaps.toList(), prefs.iconCornerPercent)

        dragController.attachTileGesture(
            tileView = card,
            onTap = { onOpenFolder?.invoke(item) },
            onShowAnchoredPopup = { onLongPressFolder?.invoke(item, hostFrame) },
            onDismissAnchoredPopup = { anchoredPopup.dismiss() },
            payloadProvider = { DragPayload.FromWorkspace(item, null, folderDragBmp) }
        )

        outer.addView(card, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        return outer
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
     * Real 4-edge draggable resize frame around any desktop App, Folder, System Widget, or AI NeuralWidget
     * with live ACTION_MOVE dimension pill & cell-boundary haptic tick.
     */
    private fun showDraggableWidgetResizeFrame(container: FrameLayout, widget: HomeItem.Widget) {
        showDraggableItemResizeFrame(container, widget.id, widget.cellX, widget.cellY, widget.spanX, widget.spanY) {
            onRemoveWidget?.invoke(widget)
        }
    }

    fun showDraggableItemResizeFrame(
        container: FrameLayout,
        itemId: Long,
        curCellX: Int,
        curCellY: Int,
        curSpanX: Int,
        curSpanY: Int,
        maxSpanX: Int = cols,
        maxSpanY: Int = rows,
        showDeleteChip: Boolean = true,
        onRemove: () -> Unit = {}
    ) {
        if (desktopLocked) {
            Toast.makeText(context, "Рабочий стол закреплён (сними замок в режиме обзора)", Toast.LENGTH_SHORT).show()
            return
        }
        val existing = container.findViewWithTag<View>("widget_resize_overlay")
        if (existing != null) {
            container.removeView(existing)
            clearResizePreview()
            return
        }

        val overlay = FrameLayout(context).apply {
            tag = "widget_resize_overlay"
            background = UiKit.roundedBg(
                Color.argb(90, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                UiKit.dp(context, 18f).toFloat(),
                accentColor,
                UiKit.dp(context, 2f)
            )
            isClickable = true
        }

        val dimPill = TextView(context).apply {
            text = "$curSpanX × $curSpanY"
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_OLED_BLACK)
            val ph = UiKit.dp(context, 9f)
            val pv = UiKit.dp(context, 3.5f)
            setPadding(ph, pv, ph, pv)
            background = UiKit.roundedBg(accentColor, UiKit.dp(context, 11f).toFloat(), UiKit.COLOR_OLED_BLACK, UiKit.dp(context, 1.2f))
        }

        val cellW = ((width - paddingLeft - paddingRight).coerceAtLeast(1) / cols.toFloat()).coerceAtLeast(1f)
        val cellH = ((height - paddingTop - paddingBottom).coerceAtLeast(1) / rows.toFloat()).coerceAtLeast(1f)
        val capSpanX = maxSpanX.coerceIn(1, cols)
        val capSpanY = maxSpanY.coerceIn(1, rows)

        fun computeCandidateBounds(edge: String, dxPx: Float, dyPx: Float, out: IntArray) {
            val dCols = (dxPx / cellW).roundToInt()
            val dRows = (dyPx / cellH).roundToInt()
            var nx = curCellX
            var ny = curCellY
            var nsx = curSpanX
            var nsy = curSpanY
            when (edge) {
                "R" -> nsx = (curSpanX + dCols).coerceIn(1, minOf(capSpanX, cols - curCellX))
                "L" -> {
                    val minLeft = (curCellX + curSpanX - capSpanX).coerceAtLeast(0)
                    val shifted = (curCellX + dCols).coerceIn(minLeft, curCellX + curSpanX - 1)
                    nsx = curSpanX + (curCellX - shifted)
                    nx = shifted
                }
                "B" -> nsy = (curSpanY + dRows).coerceIn(1, minOf(capSpanY, rows - curCellY))
                "T" -> {
                    val minTop = (curCellY + curSpanY - capSpanY).coerceAtLeast(0)
                    val shifted = (curCellY + dRows).coerceIn(minTop, curCellY + curSpanY - 1)
                    nsy = curSpanY + (curCellY - shifted)
                    ny = shifted
                }
            }
            out[0] = nx
            out[1] = ny
            out[2] = nsx
            out[3] = nsy
        }

        fun checkOverlapWithOthers(nx: Int, ny: Int, nsx: Int, nsy: Int): Boolean {
            val r2 = nx + nsx
            val b2 = ny + nsy
            for (i in boundItems.indices) {
                val other = boundItems[i]
                if (other.isDock || other.id == itemId) continue
                val ox2 = other.cellX + other.spanX.coerceAtLeast(1)
                val oy2 = other.cellY + other.spanY.coerceAtLeast(1)
                if (nx < ox2 && r2 > other.cellX && ny < oy2 && b2 > other.cellY) {
                    return true
                }
            }
            return false
        }

        fun createEdgeHandle(edge: String, gravity: Int): View {
            val size = UiKit.dp(context, 22f)
            val handle = View(context).apply {
                layoutParams = FrameLayout.LayoutParams(size, size, gravity)
                background = UiKit.roundedBg(accentColor, size / 2f, UiKit.COLOR_OLED_BLACK, UiKit.dp(context, 2f))
            }
            var startX = 0f
            var startY = 0f
            var lastNx = curCellX
            var lastNy = curCellY
            var lastNsx = curSpanX
            var lastNsy = curSpanY
            val scratch = IntArray(4)

            handle.setOnTouchListener { v, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                        startX = ev.rawX
                        startY = ev.rawY
                        lastNx = curCellX
                        lastNy = curCellY
                        lastNsx = curSpanX
                        lastNsy = curSpanY
                        updateResizePreview(curCellX, curCellY, curSpanX, curSpanY, blocked = false)
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        computeCandidateBounds(edge, ev.rawX - startX, ev.rawY - startY, scratch)
                        val nx = scratch[0]
                        val ny = scratch[1]
                        val nsx = scratch[2]
                        val nsy = scratch[3]
                        if (nx != lastNx || ny != lastNy || nsx != lastNsx || nsy != lastNsy) {
                            lastNx = nx
                            lastNy = ny
                            lastNsx = nsx
                            lastNsy = nsy
                            if (repo.prefs.value.hapticFeedback) {
                                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            val blocked = checkOverlapWithOthers(nx, ny, nsx, nsy)
                            dimPill.text = if (blocked) "$nsx × $nsy ✕" else "$nsx × $nsy"
                            val pillFill = if (blocked) UiKit.COLOR_DANGER else accentColor
                            dimPill.setTextColor(if (blocked) Color.WHITE else UiKit.COLOR_OLED_BLACK)
                            dimPill.background = UiKit.roundedBg(
                                pillFill,
                                UiKit.dp(context, 11f).toFloat(),
                                UiKit.COLOR_OLED_BLACK,
                                UiKit.dp(context, 1.2f)
                            )
                            updateResizePreview(nx, ny, nsx, nsy, blocked)
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        computeCandidateBounds(edge, ev.rawX - startX, ev.rawY - startY, scratch)
                        val nx = scratch[0]
                        val ny = scratch[1]
                        val nsx = scratch[2]
                        val nsy = scratch[3]
                        clearResizePreview()
                        dimPill.text = "$curSpanX × $curSpanY"
                        dimPill.setTextColor(UiKit.COLOR_OLED_BLACK)
                        dimPill.background = UiKit.roundedBg(
                            accentColor,
                            UiKit.dp(context, 11f).toFloat(),
                            UiKit.COLOR_OLED_BLACK,
                            UiKit.dp(context, 1.2f)
                        )
                        if (nx != curCellX || ny != curCellY || nsx != curSpanX || nsy != curSpanY) {
                            onResizeWidgetBounds?.invoke(itemId, nx, ny, nsx, nsy)
                        }
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        clearResizePreview()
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

        val centerStack = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        }
        centerStack.addView(
            dimPill,
            LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiKit.dp(context, 4f)
            }
        )

        val centerBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        fun chip(label: String, fg: Int, act: () -> Unit) = TextView(context).apply {
            text = label
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(fg)
            val ph = UiKit.dp(context, 8f)
            val pv = UiKit.dp(context, 4f)
            setPadding(ph, pv, ph, pv)
            background = UiKit.rippleRounded(Color.argb(232, 14, 15, 22), UiKit.dp(context, 9f).toFloat(), UiKit.COLOR_BORDER, 1)
            setOnClickListener { act() }
        }
        if (showDeleteChip) {
            centerBar.addView(chip("✕", UiKit.COLOR_DANGER) {
                clearResizePreview()
                onRemove()
            })
            centerBar.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(UiKit.dp(context, 5f), 1) })
        }
        centerBar.addView(chip("✓", UiKit.COLOR_TEXT_PRIMARY) {
            clearResizePreview()
            container.removeView(overlay)
        })
        centerStack.addView(centerBar)
        overlay.addView(centerStack)

        container.addView(overlay, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun updateResizePreview(nx: Int, ny: Int, nsx: Int, nsy: Int, blocked: Boolean) {
        hasResizePreview = true
        resizePreviewBlocked = blocked
        resizePreviewBounds[0] = nx
        resizePreviewBounds[1] = ny
        resizePreviewBounds[2] = nsx
        resizePreviewBounds[3] = nsy
        invalidate()
    }

    private fun clearResizePreview() {
        if (hasResizePreview) {
            hasResizePreview = false
            resizePreviewBlocked = false
            invalidate()
        }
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

        // Edit Mode Multi-Select glowing Monarch selection rings + checkmark badges (zero allocations)
        if (multiSelectMode && selectedItemIds.isNotEmpty()) {
            val accR = Color.red(accentColor)
            val accG = Color.green(accentColor)
            val accB = Color.blue(accentColor)
            multiSelectGlowPaint.color = Color.argb(72, accR, accG, accB)
            multiSelectRingPaint.color = accentColor
            multiSelectBadgeFillPaint.color = accentColor
            val inset = UiKit.dp(context, 3f).toFloat()
            val radMulti = UiKit.dp(context, 20f).toFloat()
            val radSingle = UiKit.dp(context, 16f).toFloat()
            val badgeR = UiKit.dp(context, 10f).toFloat()

            for (i in boundItems.indices) {
                val item = boundItems[i]
                if (item.isDock || item.id !in selectedItemIds) continue
                val sx = item.spanX.coerceIn(1, cols)
                val sy = item.spanY.coerceIn(1, rows)
                val cx = item.cellX.coerceIn(0, (cols - sx).coerceAtLeast(0))
                val cy = item.cellY.coerceIn(0, (rows - sy).coerceAtLeast(0))
                val left = paddingLeft + cx * cellW + inset
                val top = paddingTop + cy * cellH + inset
                val right = paddingLeft + (cx + sx) * cellW - inset
                val bottom = paddingTop + (cy + sy) * cellH - inset
                val rad = if (sx > 1 || sy > 1) radMulti else radSingle
                tempRectF.set(left, top, right, bottom)
                canvas.drawRoundRect(tempRectF, rad, rad, multiSelectGlowPaint)
                canvas.drawRoundRect(tempRectF, rad, rad, multiSelectRingPaint)

                val bx = right - badgeR - UiKit.dp(context, 4f)
                val by = top + badgeR + UiKit.dp(context, 4f)
                canvas.drawCircle(bx, by, badgeR, multiSelectBadgeFillPaint)
                canvas.drawCircle(bx, by, badgeR, multiSelectBadgeStrokePaint)
                // Crisp 2-segment vector checkmark inside badge
                val cLeftX = bx - badgeR * 0.36f
                val cLeftY = by + badgeR * 0.02f
                val cMidX = bx - badgeR * 0.08f
                val cMidY = by + badgeR * 0.32f
                val cRightX = bx + badgeR * 0.40f
                val cRightY = by - badgeR * 0.28f
                canvas.drawLine(cLeftX, cLeftY, cMidX, cMidY, multiSelectCheckPaint)
                canvas.drawLine(cMidX, cMidY, cRightX, cRightY, multiSelectCheckPaint)
            }
        }

        // Live 4-edge resize bounding-box preview drawn cleanly above children (zero allocations)
        if (hasResizePreview) {
            val inset = UiKit.dp(context, 4f).toFloat()
            val left = paddingLeft + resizePreviewBounds[0] * cellW + inset
            val top = paddingTop + resizePreviewBounds[1] * cellH + inset
            val right = paddingLeft + (resizePreviewBounds[0] + resizePreviewBounds[2]) * cellW - inset
            val bottom = paddingTop + (resizePreviewBounds[1] + resizePreviewBounds[3]) * cellH - inset
            val strokeCol = if (resizePreviewBlocked) UiKit.COLOR_DANGER else accentColor
            resizePreviewFillPaint.color = Color.argb(
                42,
                Color.red(strokeCol),
                Color.green(strokeCol),
                Color.blue(strokeCol)
            )
            resizePreviewStrokePaint.color = strokeCol
            val rad = UiKit.dp(context, 20f).toFloat()
            tempRectF.set(left, top, right, bottom)
            canvas.drawRoundRect(tempRectF, rad, rad, resizePreviewFillPaint)
            canvas.drawRoundRect(tempRectF, rad, rad, resizePreviewStrokePaint)
        }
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
