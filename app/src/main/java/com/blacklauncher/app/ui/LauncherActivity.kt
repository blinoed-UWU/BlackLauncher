package com.blacklauncher.app.ui

import android.app.Activity
import android.appwidget.AppWidgetProviderInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.blacklauncher.app.R
import com.blacklauncher.app.autotune.TuningConfig
import com.blacklauncher.app.data.LauncherRepository
import com.blacklauncher.app.model.AppEntry
import com.blacklauncher.app.model.ComponentKey
import com.blacklauncher.app.model.DoubleTapAction
import com.blacklauncher.app.model.HomeItem
import com.blacklauncher.app.model.HomeKeyAction
import com.blacklauncher.app.model.HomeMode
import com.blacklauncher.app.model.LauncherPrefs
import com.blacklauncher.app.neural.NeuralExtension
import com.blacklauncher.app.search.QuickAction
import com.blacklauncher.app.services.BlackNotificationListener
import com.blacklauncher.app.services.GestureActionHelper
import com.blacklauncher.app.services.MediaSessionController
import com.blacklauncher.app.services.MediaSnapshot
import com.blacklauncher.app.services.TorchController
import com.blacklauncher.app.widgets.AppWidgetController
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class LauncherActivity : AppCompatActivity() {

    private lateinit var repo: LauncherRepository
    private lateinit var widgetController: AppWidgetController
    private lateinit var mediaController: MediaSessionController
    private lateinit var wallpaperDepth: WallpaperDepthController

    private lateinit var rootFrame: FrameLayout
    private lateinit var ambientCanvasView: AmbientOledCanvasView
    private lateinit var workspaceTouch: WorkspaceTouchContainer
    private lateinit var workspaceColumn: LinearLayout
    private lateinit var defaultBanner: LinearLayout
    private lateinit var editOverviewTopBar: LinearLayout
    private lateinit var pagerFrame: FrameLayout
    private lateinit var pager: ViewPager2
    private lateinit var pageDotsRow: LinearLayout
    private lateinit var dockContainer: FrameLayout
    private lateinit var dockRow: LinearLayout
    private lateinit var editOverviewBottomBar: LinearLayout
    private lateinit var liquidRippleOverlay: LiquidRippleOverlayView
    private lateinit var drawerView: AppDrawerView
    private lateinit var devFpsHudView: DevFpsHudView
    private lateinit var anchoredPopup: AnchoredIconPopup
    private lateinit var dragController: WorkspaceDragController
    private lateinit var pagerAdapter: WorkspacePagerAdapter

    private val boundGrids = LinkedHashMap<Int, CellGridLayout>()
    private val tempDockRect = Rect()
    private var topInsetPx: Int = 0
    private var bottomInsetPx: Int = 0
    private var powerReceiverRegistered = false
    private var hasPausedOnce = false
    private var isEditOverviewMode = false
    private var isMultiSelectMode = false
    private val multiSelectedItemIds = LinkedHashSet<Long>()
    private var dockHighlightedForDrop = false
    private var drawerRevealFraction: Float = 0f
    private var lastSnap: UiSnapshot? = null

    private data class PendingWidgetBind(
        val appWidgetId: Int,
        val providerInfo: AppWidgetProviderInfo,
        val targetPage: Int,
        val isFocusSlot: Boolean,
        val rebindItemId: Long? = null
    )

    private var pendingWidget: PendingWidgetBind? = null

    private val powerSaveReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            repo.refreshTelemetryAndTuning()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        repo = LauncherRepository.get(this)
        widgetController = AppWidgetController(this)
        mediaController = MediaSessionController(this)
        wallpaperDepth = WallpaperDepthController(this)
        TorchController.init(this)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        buildRootHierarchy()
        setContentView(rootFrame)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    anchoredPopup.isShowing -> anchoredPopup.dismiss()
                    dragController.isDragActive -> dragController.cancelDrag()
                    drawerView.isDrawerOpen -> drawerView.close()
                    isMultiSelectMode -> setMultiSelectMode(false)
                    isEditOverviewMode -> setEditOverviewMode(false)
                    pager.currentItem != 0 -> pager.setCurrentItem(0, true)
                }
            }
        })

        observeState()
    }

    override fun onStart() {
        super.onStart()
        widgetController.startListening()
        mediaController.start()
        repo.refreshTelemetryAndTuning()
        if (repo.prefs.value.adaptiveWallpaperAccent) {
            repo.applyAdaptiveWallpaperAccent()
        }
        evaluateAutomationsNow()
        if (!powerReceiverRegistered) {
            runCatching {
                registerReceiver(powerSaveReceiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
                powerReceiverRegistered = true
            }
        }
        updateDefaultLauncherBanner()
    }

    override fun onResume() {
        super.onResume()
        devFpsHudView.setActivityResumed(true)
        if (hasPausedOnce) {
            WindowAnimationController.animateWorkspaceReEntry(
                context = this,
                workspaceView = workspaceColumn,
                style = repo.prefs.value.windowAnimStyle,
                tuning = repo.tuning.value
            )
            // Refresh Focus Schedule label & favorites when returning to Home after time elapsed
            if (pagerAdapter.specAt(pager.currentItem) is PageSpec.Focus) {
                pagerAdapter.notifyItemChanged(pager.currentItem)
            }
        }
    }

    override fun onPause() {
        hasPausedOnce = true
        devFpsHudView.setActivityResumed(false)
        anchoredPopup.dismiss()
        if (dragController.isDragActive) {
            dragController.cancelDrag()
        }
        super.onPause()
    }

    override fun onStop() {
        widgetController.stopListening()
        mediaController.stop()
        if (powerReceiverRegistered) {
            runCatching { unregisterReceiver(powerSaveReceiver) }
            powerReceiverRegistered = false
        }
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        anchoredPopup.dismiss()
        if (dragController.isDragActive) {
            dragController.cancelDrag()
        }
        if (isEditOverviewMode) {
            setEditOverviewMode(false)
        } else if (drawerView.isDrawerOpen) {
            drawerView.close()
        } else if (pager.currentItem != 0) {
            pager.setCurrentItem(0, true)
            WindowAnimationController.animateWorkspaceReEntry(
                context = this,
                workspaceView = workspaceColumn,
                style = repo.prefs.value.windowAnimStyle,
                tuning = repo.tuning.value
            )
        } else {
            when (repo.prefs.value.homeKeyAction) {
                HomeKeyAction.NONE -> WindowAnimationController.animateWorkspaceReEntry(
                    context = this,
                    workspaceView = workspaceColumn,
                    style = repo.prefs.value.windowAnimStyle,
                    tuning = repo.tuning.value
                )
                HomeKeyAction.OPEN_SEARCH -> drawerView.open(focusSearch = true)
                HomeKeyAction.CONTROL_CENTER -> openControlCenter()
                HomeKeyAction.NEURAL_STUDIO -> openNeuralStudio()
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        pagerAdapter.notifyDataSetChanged()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        repo.iconCache.trimMemory(level)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val pending = pendingWidget ?: return
        when (requestCode) {
            AppWidgetController.REQ_BIND_WIDGET -> {
                if (resultCode == Activity.RESULT_OK) {
                    completeWidgetAfterBind(pending)
                } else {
                    widgetController.deleteWidgetId(pending.appWidgetId)
                    pendingWidget = null
                }
            }
            AppWidgetController.REQ_CONFIGURE_WIDGET -> {
                if (resultCode == Activity.RESULT_OK) {
                    commitPendingWidget(pending)
                } else {
                    widgetController.deleteWidgetId(pending.appWidgetId)
                    pendingWidget = null
                }
            }
        }
    }

    private fun buildRootHierarchy() {
        rootFrame = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        // Spatial Ambient OLED Canvas layer mounted behind Workspace & ViewPager2 (0% idle CPU)
        ambientCanvasView = AmbientOledCanvasView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        rootFrame.addView(ambientCanvasView)

        anchoredPopup = AnchoredIconPopup(rootFrame, repo)

        // Instantiate WorkspaceTouchContainer & WorkspaceColumn first
        workspaceTouch = WorkspaceTouchContainer(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            isGesturesEnabled = { !drawerView.isDrawerOpen && !isEditOverviewMode && !anchoredPopup.isShowing }
            isDragInProgress = { dragController.isDragActive }
            onDrawerDragProgress = { fraction ->
                drawerView.setInteractiveDragProgress(fraction)
            }
            onDrawerDragFinish = { shouldOpen ->
                drawerView.finishInteractiveDrag(shouldOpen)
            }
            onSwipeUp = { drawerView.open(focusSearch = false) }
            onSwipeDown = {
                GestureActionHelper.handleSwipeDown(
                    activity = this@LauncherActivity,
                    prefs = repo.prefs.value,
                    onOpenControlCenter = { openControlCenter() },
                    onFallbackOpenSearch = { drawerView.open(focusSearch = true) }
                )
            }
            onPinchOverview = { this@LauncherActivity.setEditOverviewMode(true) }
            onDoubleTapEmpty = { handleDoubleTapAction() }
            onLongPressEmpty = { this@LauncherActivity.setEditOverviewMode(true) }
        }

        workspaceColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // Dismissible Default Launcher prompt banner
        defaultBanner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            val mh = UiKit.dp(this@LauncherActivity, 16f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(mh, UiKit.dp(this@LauncherActivity, 6f), mh, UiKit.dp(this@LauncherActivity, 2f))
            }
            val p = UiKit.dp(this@LauncherActivity, 9f)
            setPadding(UiKit.dp(this@LauncherActivity, 14f), p, UiKit.dp(this@LauncherActivity, 8f), p)
            background = UiKit.rippleRounded(
                UiKit.COLOR_SURFACE,
                UiKit.dp(this@LauncherActivity, 14f).toFloat(),
                UiKit.COLOR_BORDER,
                UiKit.dp(this@LauncherActivity, 1f)
            )
        }
        val bannerText = TextView(this).apply {
            text = getString(R.string.default_launcher_banner)
            textSize = 13f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { GestureActionHelper.requestDefaultLauncher(this@LauncherActivity) }
        }
        val bannerClose = TextView(this).apply {
            text = "✕"
            textSize = 14f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            val p = UiKit.dp(this@LauncherActivity, 8f)
            setPadding(p, p / 2, p, p / 2)
            setOnClickListener {
                repo.updatePrefs { it.copy(defaultBannerDismissed = true) }
                defaultBanner.visibility = View.GONE
            }
        }
        defaultBanner.addView(bannerText)
        defaultBanner.addView(bannerClose)
        workspaceColumn.addView(defaultBanner)

        // Visual Workspace Overview & Edit Mode Top Header (hidden normally)
        editOverviewTopBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            val mh = UiKit.dp(this@LauncherActivity, 14f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(mh, UiKit.dp(this@LauncherActivity, 6f), mh, UiKit.dp(this@LauncherActivity, 4f))
            }
        }
        workspaceColumn.addView(editOverviewTopBar)

        // Workspace ViewPager2 wrapped in frame for Overview scaling
        pagerFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            clipChildren = false
        }
        pagerAdapter = WorkspacePagerAdapter()
        pager = ViewPager2(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            offscreenPageLimit = 1
            adapter = pagerAdapter
            registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    updatePageDots(position, pagerAdapter.itemCount)
                    if (isEditOverviewMode) {
                        rebuildEditOverviewBars()
                    }
                }

                override fun onPageScrolled(position: Int, positionOffset: Float, positionOffsetPixels: Int) {
                    val prefs = repo.prefs.value
                    ambientCanvasView.setScrollOffset(position + positionOffset)
                    wallpaperDepth.updatePageParallax(
                        windowToken = rootFrame.windowToken,
                        position = position,
                        positionOffset = positionOffset,
                        pageCount = pagerAdapter.itemCount,
                        enabled = prefs.usesSystemWallpaper
                    )
                }
            })
        }
        pagerFrame.addView(pager)
        workspaceColumn.addView(pagerFrame)

        // Page indicator dots
        pageDotsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiKit.dp(this@LauncherActivity, 18f)
            )
        }
        workspaceColumn.addView(pageDotsRow)

        // Floating Obsidian / Smoked / Frosted Glass Dock Capsule
        dockContainer = FrameLayout(this).apply {
            val mh = UiKit.dp(this@LauncherActivity, 14f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiKit.dp(this@LauncherActivity, 74f)
            ).apply {
                setMargins(mh, UiKit.dp(this@LauncherActivity, 2f), mh, UiKit.dp(this@LauncherActivity, 8f))
            }
        }
        dockRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            val ph = UiKit.dp(this@LauncherActivity, 8f)
            val pv = UiKit.dp(this@LauncherActivity, 4f)
            setPadding(ph, pv, ph, pv)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        dockContainer.addView(dockRow)
        workspaceColumn.addView(dockContainer)

        // Visual Workspace Overview & Edit Mode Bottom 4-Pill Action Bar (swaps with Dock)
        editOverviewBottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            val mh = UiKit.dp(this@LauncherActivity, 12f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiKit.dp(this@LauncherActivity, 74f)
            ).apply {
                setMargins(mh, UiKit.dp(this@LauncherActivity, 2f), mh, UiKit.dp(this@LauncherActivity, 8f))
            }
        }
        workspaceColumn.addView(editOverviewBottomBar)

        workspaceTouch.addView(workspaceColumn)
        rootFrame.addView(workspaceTouch)

        // Liquid Touch Ripple Overlay (zero idle cost, sits above workspace, below Drawer)
        liquidRippleOverlay = LiquidRippleOverlayView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        rootFrame.addView(liquidRippleOverlay)

        // Create dragController BEFORE AppDrawerView so AppDrawerView receives it, then add Drawer BELOW drag overlays
        // We add drawerView first, then attach dragController so topBar & ghostView stay visually on top of everything!
        drawerView = AppDrawerView(this, repo.iconCache).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        rootFrame.addView(drawerView)

        // Unified Single-Gesture Continuous Finger Drag Controller (overlays added on top of drawerView)
        dragController = WorkspaceDragController(this, rootFrame).apply {
            callbacks = createDragCallbacks()
            springPressEnabled = {
                repo.prefs.value.springMicroPress &&
                    TactileSpringHelper.isMotionAllowed(this@LauncherActivity, repo.tuning.value)
            }
        }

        // Re-create drawerView wired with dragController & anchoredPopup at the exact index under drag overlays
        val drawerIdx = rootFrame.indexOfChild(drawerView)
        rootFrame.removeView(drawerView)
        drawerView = AppDrawerView(this, repo.iconCache, dragController, anchoredPopup).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            onLaunchApp = { entry, view ->
                launchAppWithWindowAnim(entry, view)
                closeAfterLaunch()
            }
            onAddToDesktop = { entry ->
                repo.addAppToDesktop(entry.key, preferredPage = currentClassicPageNumber())
                Toast.makeText(this@LauncherActivity, "${entry.displayLabel} добавлен на стол", Toast.LENGTH_SHORT).show()
            }
            onOpenSettings = { openSettings() }
            onOpenNeuralStudio = { openNeuralStudio() }
            onOpenVaultShortcut = { openSettings(openVaultDirectly = true) }
            onToggleGridMode = { grid ->
                repo.updatePrefs { it.copy(drawerGridMode = grid) }
            }
            onQuickActionTriggered = { action -> handleQuickAction(action) }
            onAppendQuickNote = { note -> repo.appendQuickScratchpadNote(note) }
            onRequestAddTag = { FolderAndActionDialogs.showPickAppForTagging(this@LauncherActivity, repo) }
            onProgressChanged = { fraction ->
                drawerRevealFraction = fraction
                val s = 1f - 0.045f * fraction
                workspaceColumn.scaleX = s
                workspaceColumn.scaleY = s
                workspaceColumn.alpha = 1f - 0.35f * fraction
                GlassStyleHelper.applyBackdropBlur(workspaceTouch, repo.prefs.value, repo.tuning.value, fraction)
                wallpaperDepth.setWallpaperZoom(rootFrame.windowToken, fraction * 0.55f, repo.prefs.value.usesSystemWallpaper)
                syncDevFpsHud()
            }
            onDismissed = {
                drawerRevealFraction = 0f
                syncDevFpsHud()
            }
        }
        rootFrame.addView(drawerView, drawerIdx)

        // Floating Developer FPS / RAM Telemetry HUD at Top-End (0 CPU when hidden or paused)
        devFpsHudView = DevFpsHudView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END
            ).apply {
                topMargin = UiKit.dp(this@LauncherActivity, 8f)
                marginEnd = UiKit.dp(this@LauncherActivity, 14f)
            }
        }
        rootFrame.addView(devFpsHudView)

        ViewCompat.setOnApplyWindowInsetsListener(rootFrame) { _, insets ->
            val sys = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            topInsetPx = sys.top
            bottomInsetPx = sys.bottom
            workspaceColumn.setPadding(0, topInsetPx, 0, bottomInsetPx)
            drawerView.applyInsets(topInsetPx, maxOf(bottomInsetPx, ime.bottom))
            dragController.applyTopInset(topInsetPx)
            (devFpsHudView.layoutParams as? FrameLayout.LayoutParams)?.let { lp ->
                lp.topMargin = topInsetPx + UiKit.dp(this@LauncherActivity, 8f)
                devFpsHudView.layoutParams = lp
            }
            insets
        }
    }

    private fun createDragCallbacks(): WorkspaceDragController.DropCallbacks =
        object : WorkspaceDragController.DropCallbacks {
            override fun isDesktopLocked(): Boolean = repo.prefs.value.desktopLocked

            override fun onDragStarted(payload: DragPayload) {
                if (payload is DragPayload.FromDrawer && drawerView.isDrawerOpen) {
                    drawerView.closeForDrag()
                }
                syncDevFpsHud()
                // Shift workspace gently downward so Row 0 icons stay clear of Top Drop Target Bar
                pagerFrame.animate()
                    .translationY(UiKit.dp(this@LauncherActivity, 32f).toFloat())
                    .setDuration(150L)
                    .setInterpolator(WindowAnimationController.EASE_OUT_STRONG)
                    .start()
                // If user starts dragging an app while on Focus Page, auto-switch to Classic Grid if present
                val currentSpec = pagerAdapter.specAt(pager.currentItem)
                if (currentSpec is PageSpec.Focus) {
                    val firstClassicIdx = pagerAdapter.firstClassicIndex()
                    if (firstClassicIdx >= 0) {
                        pager.setCurrentItem(firstClassicIdx, true)
                    }
                }
            }

            override fun onDragHoverMove(rawX: Float, rawY: Float, payload: DragPayload) {
                val activeGrid = activeVisibleGrid()
                if (isPointInDock(rawX, rawY) && canDropInDock(payload)) {
                    activeGrid?.clearDragHover()
                    setDockDropHighlight(true)
                } else {
                    setDockDropHighlight(false)
                    activeGrid?.updateDragHover(rawX, rawY)
                }
            }

            override fun onEdgeAutoScroll(direction: Int) {
                val next = (pager.currentItem + direction).coerceIn(0, (pagerAdapter.itemCount - 1).coerceAtLeast(0))
                if (next != pager.currentItem) {
                    activeVisibleGrid()?.clearDragHover()
                    pager.setCurrentItem(next, true)
                }
            }

            override fun onDropTopZone(zone: TopDropZone, payload: DragPayload) {
                when (zone) {
                    TopDropZone.REMOVE -> {
                        if (payload is DragPayload.FromWorkspace) {
                            if (repo.prefs.value.desktopLocked) {
                                Toast.makeText(this@LauncherActivity, "Рабочий стол закреплён", Toast.LENGTH_SHORT).show()
                                return
                            }
                            if (payload.item is HomeItem.Widget) {
                                removeWidgetAndReleaseId(payload.item)
                            } else {
                                repo.removeHomeItem(payload.item.id)
                            }
                        }
                    }
                    TopDropZone.INFO -> {
                        val pkg = extractPackageName(payload) ?: return
                        runCatching {
                            startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", pkg, null)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            )
                        }
                    }
                    TopDropZone.UNINSTALL -> {
                        val pkg = extractPackageName(payload) ?: return
                        UiKit.uninstallOrOpenAppInfo(this@LauncherActivity, pkg)
                    }
                    TopDropZone.NONE -> Unit
                }
            }

            override fun onDropWorkspace(rawX: Float, rawY: Float, payload: DragPayload) {
                val grid = activeVisibleGrid()
                grid?.clearDragHover()
                setDockDropHighlight(false)

                // 1. Check Dock drop first
                if (isPointInDock(rawX, rawY) && canDropInDock(payload)) {
                    val slot = mapRawXToDockSlot(rawX)
                    when (payload) {
                        is DragPayload.FromDrawer -> {
                            repo.placeAppInDockSlot(payload.app.key, slot)
                        }
                        is DragPayload.FromWorkspace -> {
                            val shortcut = payload.item as? HomeItem.AppShortcut
                            if (shortcut != null) {
                                repo.placeAppInDockSlot(shortcut.key, slot, removeExistingItemId = shortcut.id)
                            }
                        }
                    }
                    return
                }

                // 2. Check active Classic Grid cell drop
                val cell = grid?.mapRawPointToCell(rawX, rawY)
                if (grid != null && cell != null) {
                    when (payload) {
                        is DragPayload.FromDrawer -> {
                            repo.addAppToDesktopAtCell(payload.app.key, grid.pageIndex, cell.first, cell.second)
                        }
                        is DragPayload.FromWorkspace -> {
                            if (!repo.prefs.value.desktopLocked) {
                                repo.moveHomeItem(payload.item.id, grid.pageIndex, cell.first, cell.second)
                            }
                        }
                    }
                }
            }

            override fun onDragEnded() {
                pagerFrame.animate()
                    .translationY(0f)
                    .setDuration(150L)
                    .setInterpolator(WindowAnimationController.EASE_OUT_STRONG)
                    .start()
                activeVisibleGrid()?.clearDragHover()
                setDockDropHighlight(false)
                drawerView.finishDragCleanup()
                syncDevFpsHud()
            }
        }

    private fun extractPackageName(payload: DragPayload): String? = when (payload) {
        is DragPayload.FromDrawer -> payload.app.key.packageName
        is DragPayload.FromWorkspace -> payload.app?.key?.packageName
            ?: (payload.item as? HomeItem.PinnedShortcut)?.packageName
    }

    private fun canDropInDock(payload: DragPayload): Boolean = when (payload) {
        is DragPayload.FromDrawer -> true
        is DragPayload.FromWorkspace -> payload.item is HomeItem.AppShortcut
    }

    private fun isPointInDock(rawX: Float, rawY: Float): Boolean {
        if (dockContainer.visibility != View.VISIBLE) return false
        if (!dockContainer.getGlobalVisibleRect(tempDockRect)) return false
        return rawX >= tempDockRect.left && rawX <= tempDockRect.right &&
            rawY >= tempDockRect.top - UiKit.dp(this, 10f) && rawY <= tempDockRect.bottom + UiKit.dp(this, 12f)
    }

    private fun mapRawXToDockSlot(rawX: Float): Int {
        dockContainer.getGlobalVisibleRect(tempDockRect)
        val slots = repo.prefs.value.dockSlotCount.coerceIn(4, 7)
        val w = tempDockRect.width().coerceAtLeast(1).toFloat()
        val frac = ((rawX - tempDockRect.left) / w).coerceIn(0f, 0.999f)
        return (frac * slots).toInt().coerceIn(0, slots - 1)
    }

    private fun setDockDropHighlight(highlighted: Boolean) {
        if (dockHighlightedForDrop == highlighted) return
        dockHighlightedForDrop = highlighted
        dockContainer.background = GlassStyleHelper.dockBackground(this, repo.prefs.value, highlighted = highlighted)
    }

    private fun activeVisibleGrid(): CellGridLayout? {
        val spec = pagerAdapter.specAt(pager.currentItem) as? PageSpec.Classic ?: return null
        return boundGrids[spec.pageNumber]
    }

    private fun setEditOverviewMode(enabled: Boolean) {
        if (isEditOverviewMode == enabled) return
        isEditOverviewMode = enabled
        anchoredPopup.dismiss()
        if (!enabled) {
            isMultiSelectMode = false
            multiSelectedItemIds.clear()
        }

        val prefs = repo.prefs.value
        val targetScale = if (enabled) 0.84f else 1f
        val accent = prefs.resolvedAccentColor

        pagerFrame.animate().cancel()
        pagerFrame.animate()
            .scaleX(targetScale)
            .scaleY(targetScale)
            .setDuration(190L)
            .setInterpolator(WindowAnimationController.EASE_OUT_STRONG)
            .start()

        pagerFrame.background = if (enabled) {
            UiKit.roundedBg(
                Color.argb(190, 10, 12, 18),
                UiKit.dp(this, 22f).toFloat(),
                Color.argb(120, Color.red(accent), Color.green(accent), Color.blue(accent)),
                UiKit.dp(this, 1.5f)
            )
        } else {
            null
        }

        boundGrids.values.forEach {
            it.setEditOverviewMode(enabled)
            it.setMultiSelectState(isMultiSelectMode, multiSelectedItemIds)
        }
        wallpaperDepth.setWallpaperZoom(rootFrame.windowToken, if (enabled) 0.42f else 0f, prefs.usesSystemWallpaper)

        if (enabled) {
            rebuildEditOverviewBars()
            editOverviewTopBar.visibility = View.VISIBLE
            editOverviewBottomBar.visibility = View.VISIBLE
            dockContainer.visibility = View.GONE
        } else {
            editOverviewTopBar.visibility = View.GONE
            editOverviewBottomBar.visibility = View.GONE
            dockContainer.visibility = if (prefs.showDock) View.VISIBLE else View.GONE
        }
        syncDevFpsHud()
    }

    private fun syncDevFpsHud() {
        val prefs = repo.prefs.value
        val tuning = repo.tuning.value
        val drawerVisible = drawerView.isDrawerOpen || drawerRevealFraction > 0.04f
        val showHud = prefs.showFpsRamHud &&
            !isEditOverviewMode &&
            !drawerVisible &&
            !dragController.isDragActive
        devFpsHudView.configure(
            enabled = showHud,
            profile = tuning.profile,
            accentColor = prefs.resolvedAccentColor
        )
    }

    private fun setMultiSelectMode(active: Boolean) {
        if (active && repo.prefs.value.desktopLocked) {
            Toast.makeText(this, "Рабочий стол закреплён — сними замок сверху", Toast.LENGTH_SHORT).show()
            return
        }
        if (active && pagerAdapter.specAt(pager.currentItem) is PageSpec.Focus) {
            val classicIdx = pagerAdapter.firstClassicIndex()
            if (classicIdx >= 0) {
                pager.setCurrentItem(classicIdx, true)
            } else {
                Toast.makeText(this, "Мультивыбор доступен на классических рабочих столах", Toast.LENGTH_SHORT).show()
                return
            }
        }
        isMultiSelectMode = active
        if (!active) {
            multiSelectedItemIds.clear()
        } else {
            Toast.makeText(this, "Тапни по приложениям на столе для мультивыбора", Toast.LENGTH_SHORT).show()
        }
        val snapshotSet = multiSelectedItemIds.toSet()
        boundGrids.values.forEach { it.setMultiSelectState(isMultiSelectMode, snapshotSet) }
        if (isEditOverviewMode) {
            rebuildEditOverviewBars()
        }
    }

    private fun toggleMultiSelectedItem(itemId: Long) {
        if (!isMultiSelectMode) return
        if (itemId in multiSelectedItemIds) {
            multiSelectedItemIds.remove(itemId)
        } else {
            multiSelectedItemIds.add(itemId)
        }
        val snapshotSet = multiSelectedItemIds.toSet()
        boundGrids.values.forEach { it.setMultiSelectState(true, snapshotSet) }
        if (isEditOverviewMode) {
            rebuildEditOverviewBars()
        }
    }

    private fun rebuildEditOverviewBars() {
        val prefs = repo.prefs.value
        val accent = prefs.resolvedAccentColor
        val spec = pagerAdapter.specAt(pager.currentItem)
        val isFocus = spec is PageSpec.Focus

        editOverviewTopBar.removeAllViews()
        fun topPill(label: String, highlighted: Boolean = false, onClick: () -> Unit): TextView = TextView(this).apply {
            text = label
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(if (highlighted) UiKit.COLOR_OLED_BLACK else UiKit.COLOR_TEXT_PRIMARY)
            val ph = UiKit.dp(this@LauncherActivity, 10f)
            val pv = UiKit.dp(this@LauncherActivity, 7f)
            setPadding(ph, pv, ph, pv)
            background = if (highlighted) {
                UiKit.rippleRounded(accent, UiKit.dp(this@LauncherActivity, 12f).toFloat())
            } else {
                GlassStyleHelper.surfaceBackground(this@LauncherActivity, prefs, radiusDp = 12f)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = UiKit.dp(this@LauncherActivity, 6f) }
            setOnClickListener { onClick() }
        }

        editOverviewTopBar.addView(topPill("+ Стол") {
            repo.updatePrefs { it.copy(extraDesktopPages = (it.extraDesktopPages + 1).coerceAtMost(6)) }
            pager.post { pager.setCurrentItem((pagerAdapter.itemCount - 1).coerceAtLeast(0), true) }
        })
        if (prefs.extraDesktopPages > 0) {
            editOverviewTopBar.addView(topPill("− Стол") {
                repo.updatePrefs { it.copy(extraDesktopPages = (it.extraDesktopPages - 1).coerceAtLeast(0)) }
                rebuildEditOverviewBars()
            })
        }
        if (isFocus) {
            editOverviewTopBar.addView(topPill("★ Избр.") {
                FolderAndActionDialogs.showFavoritesMultiPicker(this, repo)
            })
        } else {
            editOverviewTopBar.addView(topPill("+ Папка") {
                val pageNum = (spec as? PageSpec.Classic)?.pageNumber ?: 1
                FolderAndActionDialogs.showNewFolderMultiPicker(this, repo, pageNum)
            })
        }
        val lockPill = topPill(if (prefs.desktopLocked) "Замок" else "Свободно", prefs.desktopLocked) {
            repo.updatePrefs { it.copy(desktopLocked = !it.desktopLocked) }
            rebuildEditOverviewBars()
        }.apply {
            val lockIcon = androidx.core.content.ContextCompat.getDrawable(this@LauncherActivity, R.drawable.ic_lock_mono)?.mutate()
            if (lockIcon != null) {
                val ls = UiKit.dp(this@LauncherActivity, 13f)
                lockIcon.setBounds(0, 0, ls, ls)
                androidx.core.graphics.drawable.DrawableCompat.setTint(
                    lockIcon,
                    if (prefs.desktopLocked) UiKit.COLOR_OLED_BLACK else UiKit.COLOR_TEXT_SECONDARY
                )
                compoundDrawablePadding = UiKit.dp(this@LauncherActivity, 5f)
                setCompoundDrawablesRelative(lockIcon, null, null, null)
            }
        }
        editOverviewTopBar.addView(lockPill)
        editOverviewTopBar.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        })
        editOverviewTopBar.addView(topPill("✓ Готово", highlighted = true) {
            setEditOverviewMode(false)
        }.apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = 0
        })

        // Bottom Bar: Contextual Multi-Select Batch Toolbar OR VoidLauncher's 4 Pillars
        editOverviewBottomBar.removeAllViews()
        if (isMultiSelectMode) {
            val count = multiSelectedItemIds.size
            fun batchBtn(
                label: String,
                primary: Boolean = false,
                enabledVisual: Boolean = true,
                addMarginStart: Boolean = false,
                onClick: () -> Unit
            ): TextView = TextView(this).apply {
                text = label
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(
                    when {
                        primary && enabledVisual -> UiKit.COLOR_OLED_BLACK
                        !enabledVisual -> UiKit.COLOR_TEXT_MUTED
                        else -> UiKit.COLOR_TEXT_PRIMARY
                    }
                )
                val ph = UiKit.dp(this@LauncherActivity, 10f)
                val pv = UiKit.dp(this@LauncherActivity, 12f)
                setPadding(ph, pv, ph, pv)
                background = if (primary && enabledVisual) {
                    UiKit.rippleRounded(accent, UiKit.dp(this@LauncherActivity, 15f).toFloat(), accent, 1)
                } else {
                    GlassStyleHelper.surfaceBackground(this@LauncherActivity, prefs, radiusDp = 15f, accentStroke = enabledVisual)
                }
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    UiKit.dp(this@LauncherActivity, 56f),
                    if (label == "Отмена") 0.72f else 1.14f
                ).apply {
                    if (addMarginStart) marginStart = UiKit.dp(this@LauncherActivity, 6f)
                }
                setOnClickListener { onClick() }
            }

            editOverviewBottomBar.addView(
                batchBtn("В одну папку ($count)", primary = true, enabledVisual = count >= 2, addMarginStart = false) {
                    if (count < 2) {
                        Toast.makeText(this, "Выбери минимум 2 элемента для объединения в папку", Toast.LENGTH_SHORT).show()
                    } else {
                        val ids = multiSelectedItemIds.toSet()
                        repo.groupHomeItemsIntoFolder(ids, "Папка")
                        setMultiSelectMode(false)
                        Toast.makeText(this, "Создана папка из $count элементов", Toast.LENGTH_SHORT).show()
                    }
                }
            )
            editOverviewBottomBar.addView(
                batchBtn("На след. стол", primary = false, enabledVisual = count >= 1, addMarginStart = true) {
                    if (count < 1) {
                        Toast.makeText(this, "Сначала отметь элементы тапом", Toast.LENGTH_SHORT).show()
                    } else {
                        val ids = multiSelectedItemIds.toSet()
                        val targetPage = currentClassicPageNumber() + 1
                        repo.moveItemsToPage(ids, targetPage)
                        setMultiSelectMode(false)
                        pager.post {
                            val nextIdx = (pager.currentItem + 1).coerceAtMost((pagerAdapter.itemCount - 1).coerceAtLeast(0))
                            pager.setCurrentItem(nextIdx, true)
                        }
                        Toast.makeText(this, "Перенесено на стол $targetPage ($count шт.)", Toast.LENGTH_SHORT).show()
                    }
                }
            )
            editOverviewBottomBar.addView(
                batchBtn("Отмена", primary = false, enabledVisual = true, addMarginStart = true) {
                    setMultiSelectMode(false)
                }
            )
            return
        }

        fun bottomAction(title: String, subtitle: String, addMarginStart: Boolean, onClick: () -> Unit) {
            val pill = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                val p = UiKit.dp(this@LauncherActivity, 6f)
                setPadding(p, p, p, p)
                background = GlassStyleHelper.surfaceBackground(this@LauncherActivity, prefs, radiusDp = 16f, accentStroke = false)
                layoutParams = LinearLayout.LayoutParams(0, UiKit.dp(this@LauncherActivity, 60f), 1f).apply {
                    if (addMarginStart) marginStart = UiKit.dp(this@LauncherActivity, 6f)
                }
                setOnClickListener { onClick() }
            }
            pill.addView(TextView(this).apply {
                text = title
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            pill.addView(TextView(this).apply {
                text = subtitle
                textSize = 9.5f
                setTextColor(accent)
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            editOverviewBottomBar.addView(pill)
        }

        // VoidLauncher 4 Pillars: 1. Ателье и Фон · 2. Выбрать несколько · 3. Виджеты и ИИ · 4. Настройки
        bottomAction("Ателье и Фон", "Стекло · Холст", false) {
            WorkspaceCustomizeSheets.showGlassAndWallpaperSheet(this, repo) {
                runCatching { startActivity(Intent(Intent.ACTION_SET_WALLPAPER)) }
            }
        }
        bottomAction("Выбрать неск.", "Папка · Перенос", true) {
            setMultiSelectMode(true)
        }
        bottomAction("Виджеты и ИИ", "Виджет · Студия", true) {
            WorkspaceCustomizeSheets.showWidgetsAndAiSheet(
                context = this,
                accentColor = accent,
                onPickSystemWidget = {
                    val targetPage = if (isFocus) 0 else (spec as? PageSpec.Classic)?.pageNumber ?: 1
                    launchWidgetPicker(targetPage, isFocusSlot = isFocus)
                },
                onOpenNeuralStudio = {
                    setEditOverviewMode(false)
                    openNeuralStudio()
                },
                onOpenClockAndStyle = {
                    WorkspaceCustomizeSheets.showClockAndIconsSheet(this, repo)
                }
            )
        }
        bottomAction("Настройки", "Все параметры", true) {
            setEditOverviewMode(false)
            openSettings()
        }
    }

    private fun openControlCenter() {
        val prefs = repo.prefs.value
        val tuning = repo.tuning.value
        GlassStyleHelper.applyBackdropBlur(workspaceTouch, prefs, tuning, 0.85f)
        wallpaperDepth.setWallpaperZoom(rootFrame.windowToken, 0.48f, prefs.usesSystemWallpaper)
        ControlCenterSheet.show(
            activity = this,
            repo = repo,
            mediaController = mediaController,
            onOpenWifiPanel = { openInternetOrWifiPanel() },
            onOpenSettings = { openSettings() },
            onOpenNeuralStudio = { openNeuralStudio() },
            onToggleZen = { handleQuickAction(QuickAction.ToggleZenMode) },
            onDismissed = {
                GlassStyleHelper.applyBackdropBlur(workspaceTouch, repo.prefs.value, repo.tuning.value, 0f)
                wallpaperDepth.setWallpaperZoom(rootFrame.windowToken, 0f, repo.prefs.value.usesSystemWallpaper)
            }
        )
    }

    private fun triggerLiquidRippleIfEnabled(rawX: Float, rawY: Float) {
        val prefs = repo.prefs.value
        if (prefs.liquidTouchRipple && !isEditOverviewMode && !dragController.isDragActive) {
            liquidRippleOverlay.trigger(rawX, rawY, prefs.resolvedAccentColor)
        }
    }

    private fun handleDoubleTapAction() {
        val prefs = repo.prefs.value
        when (prefs.doubleTapAction) {
            DoubleTapAction.LOCK_SCREEN -> GestureActionHelper.handleDoubleTapLock(this, prefs.copy(doubleTapLock = true))
            DoubleTapAction.CONTROL_CENTER -> openControlCenter()
            DoubleTapAction.NEURAL_STUDIO -> openNeuralStudio()
            DoubleTapAction.TOGGLE_ZEN -> handleQuickAction(QuickAction.ToggleZenMode)
            DoubleTapAction.NONE -> Unit
        }
    }

    private fun evaluateAutomationsNow() {
        val batIntent = runCatching {
            registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batIntent?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batIntent?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = batIntent?.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING ||
            status == android.os.BatteryManager.BATTERY_STATUS_FULL
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        repo.evaluateAutomationRules(pct, charging, hour)
    }

    private fun createNeuralActionHost(): NeuralWidgetCardView.ActionHost =
        object : NeuralWidgetCardView.ActionHost {
            override fun onSaveState(extensionId: String, newStateJson: String) {
                repo.updateNeuralExtensionState(extensionId, newStateJson)
            }
            override fun onToggleTorch() {
                TorchController.toggle(this@LauncherActivity)
            }
            override fun onToggleZen() {
                handleQuickAction(QuickAction.ToggleZenMode)
            }
            override fun onBoostRam() {
                val freedKb = repo.iconCache.currentMemoryUsageKb()
                repo.iconCache.trimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
                System.gc()
                Toast.makeText(this@LauncherActivity, "Кэш очищен (~$freedKb КБ)", Toast.LENGTH_SHORT).show()
                repo.refreshTelemetryAndTuning()
            }
            override fun onOpenNeuralStudio() {
                openNeuralStudio()
            }
        }

    private fun observeState() {
        lifecycleScope.launch {
            BlackNotificationListener.summaries.collect { map ->
                repo.updateNotificationSummaries(map)
            }
        }

        lifecycleScope.launch {
            combine(
                repo.prefs,
                repo.tuning,
                repo.apps,
                repo.homeItems,
                TorchController.isTorchOn
            ) { p, t, apps, items, torchOn ->
                UiSnapshot(p, t, apps, items, torchOn, mediaController.state.value, repo.neuralExtensions.value, repo.appTags.value)
            }.combine(mediaController.state) { snap, media ->
                snap.copy(media = media)
            }.combine(repo.neuralExtensions) { snap, neural ->
                snap.copy(neuralExtensions = neural)
            }.combine(repo.appTags) { snap, tags ->
                snap.copy(appTags = tags)
            }.collect { snap ->
                lastSnap = snap
                applyWindowMode(snap.prefs)
                applyOrientationSetting(snap.prefs)
                ambientCanvasView.setStyle(
                    style = snap.prefs.ambientCanvasStyle,
                    accent = snap.prefs.resolvedAccentColor,
                    profile = snap.tuning.profile
                )
                syncDevFpsHud()
                liquidRippleOverlay.motionEnabled = TactileSpringHelper.isMotionAllowed(this@LauncherActivity, snap.tuning)
                pager.setPageTransformer(
                    WindowAnimationController.createWorkspacePageTransformer(
                        this@LauncherActivity,
                        snap.tuning,
                        snap.prefs.windowAnimStyle
                    )
                )
                updateDefaultLauncherBanner()
                renderWorkspace(snap)
                drawerView.updateData(snap.apps, snap.prefs, snap.tuning, snap.neuralExtensions, snap.appTags)
                if (isEditOverviewMode) {
                    rebuildEditOverviewBars()
                }
            }
        }
    }

    private fun launchAppWithWindowAnim(entry: AppEntry, sourceView: View?) {
        val opts = WindowAnimationController.makeAppLaunchBundle(
            context = this,
            sourceView = sourceView,
            workspaceView = if (!drawerView.isDrawerOpen) workspaceColumn else null,
            style = repo.prefs.value.windowAnimStyle,
            tuning = repo.tuning.value
        )
        repo.launchApp(this, entry, sourceView, opts)
    }

    private fun launchPinnedShortcutWithAnim(item: HomeItem.PinnedShortcut, sourceView: View?) {
        val opts = WindowAnimationController.makeAppLaunchBundle(
            context = this,
            sourceView = sourceView,
            workspaceView = workspaceColumn,
            style = repo.prefs.value.windowAnimStyle,
            tuning = repo.tuning.value
        )
        repo.launchPinnedShortcut(this, item, sourceView, opts)
    }

    private fun handleQuickAction(action: QuickAction) {
        when (action) {
            is QuickAction.DialAndSms -> Unit
            QuickAction.ToggleTorch -> TorchController.toggle(this)
            QuickAction.OpenWifiPanel -> openInternetOrWifiPanel()
            QuickAction.OpenBluetooth -> runCatching {
                startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            QuickAction.OpenBattery -> runCatching {
                startActivity(Intent(Intent.ACTION_POWER_USAGE_SUMMARY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            QuickAction.OpenStorage -> runCatching {
                startActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            QuickAction.ToggleZenMode -> {
                repo.updatePrefs { it.copy(zenModeActive = !it.zenModeActive) }
                val active = repo.prefs.value.zenModeActive
                Toast.makeText(
                    this,
                    if (active) "Дзен-режим включён: монохром без бейджей" else "Дзен-режим выключен",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun openInternetOrWifiPanel() {
        val opened = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                startActivity(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
                true
            }.getOrDefault(false)
        } else {
            false
        }
        if (!opened) {
            runCatching { startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
        }
    }

    private fun applyWindowMode(prefs: LauncherPrefs) {
        if (!prefs.usesSystemWallpaper) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            rootFrame.setBackgroundColor(Color.BLACK)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            val alpha = ((prefs.wallpaperDimPercent.coerceIn(0, 90) / 100f) * 255f).toInt()
            rootFrame.setBackgroundColor(Color.argb(alpha, 0, 0, 0))
        }
    }

    private fun applyOrientationSetting(prefs: LauncherPrefs) {
        val desired = if (prefs.allowRotation) {
            ActivityInfo.SCREEN_ORIENTATION_USER
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        if (requestedOrientation != desired) {
            requestedOrientation = desired
        }
    }

    private fun updateDefaultLauncherBanner() {
        val show = !repo.prefs.value.defaultBannerDismissed && !GestureActionHelper.isDefaultLauncher(this)
        defaultBanner.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun renderWorkspace(snap: UiSnapshot) {
        val appMap = snap.apps.associateBy { it.key }
        val nonDock = snap.homeItems.filter { !it.isDock }
        val maxDataPage = nonDock
            .filter { !(it is HomeItem.Widget && it.isFocusSlot) }
            .maxOfOrNull { it.page }
            ?.coerceAtLeast(1) ?: 1

        val pages = mutableListOf<PageSpec>()
        when (snap.prefs.homeMode) {
            HomeMode.FOCUS_ONLY -> pages.add(PageSpec.Focus)
            HomeMode.CLASSIC_ONLY -> {
                val count = maxDataPage + snap.prefs.extraDesktopPages
                for (p in 1..count) pages.add(PageSpec.Classic(p))
            }
            HomeMode.HYBRID -> {
                pages.add(PageSpec.Focus)
                val count = maxDataPage + snap.prefs.extraDesktopPages
                for (p in 1..count) pages.add(PageSpec.Classic(p))
            }
        }

        pagerAdapter.update(pages, snap, appMap)
        updatePageDots(pager.currentItem.coerceIn(0, (pages.size - 1).coerceAtLeast(0)), pages.size)
        renderDock(snap, appMap)
    }

    private fun renderDock(snap: UiSnapshot, appMap: Map<ComponentKey, AppEntry>) {
        if (isEditOverviewMode) {
            dockContainer.visibility = View.GONE
            return
        }
        dockContainer.visibility = if (snap.prefs.showDock) View.VISIBLE else View.GONE
        if (!snap.prefs.showDock) return

        val dockHeightDp = if (snap.prefs.showDockLabels) 82f else 74f
        val desiredBottomMarginPx = UiKit.dp(this, snap.prefs.dockMarginBottomDp.coerceIn(2, 28).toFloat())
        val desiredHeightPx = UiKit.dp(this, dockHeightDp)
        val dockLp = dockContainer.layoutParams as? LinearLayout.LayoutParams
        if (dockLp != null && (dockLp.height != desiredHeightPx || dockLp.bottomMargin != desiredBottomMarginPx)) {
            dockLp.height = desiredHeightPx
            dockLp.bottomMargin = desiredBottomMarginPx
            dockContainer.layoutParams = dockLp
        }
        dockContainer.background = GlassStyleHelper.dockBackground(this, snap.prefs, highlighted = dockHighlightedForDrop)

        dockRow.removeAllViews()
        val maxSlots = snap.prefs.dockSlotCount.coerceIn(4, 7)
        val dockItems = snap.homeItems.filter { it.isDock }.sortedBy { it.cellX }.take(maxSlots)
        val baseDp = when {
            maxSlots >= 7 -> 36f
            maxSlots == 6 -> 40f
            else -> 46f
        }
        val dockScale = (snap.prefs.iconScalePercent / 100f) * (snap.prefs.dockIconScalePercent.coerceIn(80, 120) / 100f)
        val scaledDp = (baseDp * dockScale).coerceIn(28f, 56f)
        val iconPx = UiKit.dp(this, scaledDp)
        val showDots = snap.prefs.effectiveShowDots
        val accent = snap.prefs.resolvedAccentColor
        val fontScale = snap.prefs.fontScalePercent / 100f
        val bold = snap.prefs.boldLabels

        for (item in dockItems) {
            if (item is HomeItem.AppShortcut) {
                val app = appMap[item.key] ?: continue
                val tile = UiKit.buildIconTile(this, scaledDp, showLabel = snap.prefs.showDockLabels, fontScale = fontScale, bold = bold)
                tile.label.text = item.customTitle?.takeIf { it.isNotBlank() } ?: app.displayLabel
                UiKit.bindBadge(
                    tile.badgeDot,
                    if (showDots) app.badgeCount else 0,
                    snap.prefs.numberedBadges,
                    accent
                )
                var loadedBmp: Bitmap? = null
                val tagKey = app.key.flatten()
                tile.icon.tag = tagKey
                repo.iconCache.loadAsync(app, snap.prefs, iconPx) { bmp ->
                    if (tile.icon.tag == tagKey && bmp != null) {
                        loadedBmp = bmp
                        tile.icon.setImageBitmap(bmp)
                    }
                }
                dragController.attachTileGesture(
                    tileView = tile.root,
                    onTap = { v -> launchAppWithWindowAnim(app, v) },
                    onShowAnchoredPopup = { v -> anchoredPopup.showForApp(v, app, homeShortcut = item) },
                    onDismissAnchoredPopup = { anchoredPopup.dismiss() },
                    payloadProvider = { DragPayload.FromWorkspace(item, app, loadedBmp) }
                )
                tile.root.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                dockRow.addView(tile.root)
            }
        }

        if (dockRow.childCount < maxSlots) {
            val allAppsTile = UiKit.buildIconTile(this, (scaledDp - 3f).coerceAtLeast(28f), showLabel = snap.prefs.showDockLabels)
            allAppsTile.label.text = "Меню"
            val gridDrawable = androidx.core.content.ContextCompat.getDrawable(this, R.drawable.ic_grid_view)?.mutate()
            if (gridDrawable != null) {
                androidx.core.graphics.drawable.DrawableCompat.setTint(
                    gridDrawable,
                    if (snap.prefs.dockAccentTint) accent else UiKit.COLOR_TEXT_PRIMARY
                )
                allAppsTile.icon.setImageDrawable(gridDrawable)
            } else {
                allAppsTile.icon.setImageResource(R.drawable.ic_grid_view)
            }
            allAppsTile.icon.setPadding(UiKit.dp(this, 8f), UiKit.dp(this, 8f), UiKit.dp(this, 8f), UiKit.dp(this, 8f))
            allAppsTile.icon.background = GlassStyleHelper.surfaceBackground(
                this,
                snap.prefs,
                radiusDp = 14f,
                accentStroke = snap.prefs.dockAccentTint,
                ripple = false
            )
            allAppsTile.root.setOnClickListener { drawerView.open(focusSearch = false) }
            allAppsTile.root.setOnLongClickListener {
                this@LauncherActivity.setEditOverviewMode(true)
                true
            }
            TactileSpringHelper.attachPressSpring(allAppsTile.root) {
                repo.prefs.value.springMicroPress && TactileSpringHelper.isMotionAllowed(this, repo.tuning.value)
            }
            allAppsTile.root.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            dockRow.addView(allAppsTile.root)
        }
    }

    private fun updatePageDots(selected: Int, count: Int) {
        pageDotsRow.removeAllViews()
        if (count <= 1) {
            pageDotsRow.visibility = View.GONE
            return
        }
        pageDotsRow.visibility = View.VISIBLE
        val size = UiKit.dp(this, 6f)
        val margin = UiKit.dp(this, 4f)
        val accent = repo.prefs.value.resolvedAccentColor
        for (i in 0 until count) {
            val dot = View(this).apply {
                val active = i == selected
                val w = if (active) UiKit.dp(this@LauncherActivity, 18f) else size
                layoutParams = LinearLayout.LayoutParams(w, size).apply {
                    marginStart = margin
                    marginEnd = margin
                }
                background = UiKit.roundedBg(
                    if (active) accent else Color.argb(80, 255, 255, 255),
                    size / 2f
                )
            }
            pageDotsRow.addView(dot)
        }
    }

    private fun currentClassicPageNumber(): Int {
        val spec = pagerAdapter.specAt(pager.currentItem)
        return (spec as? PageSpec.Classic)?.pageNumber ?: 1
    }

    private fun launchWidgetPicker(targetPage: Int, isFocusSlot: Boolean) {
        val providers = widgetController.getInstalledProviders()
        val title = if (isFocusSlot) "Виджет для Фокус-экрана" else "Системные виджеты"
        WorkspaceCustomizeSheets.showGroupedWidgetPicker(
            context = this,
            providers = providers,
            gridCols = repo.prefs.value.gridCols,
            accentColor = repo.prefs.value.resolvedAccentColor,
            title = title
        ) { info ->
            beginWidgetBind(info, targetPage, isFocusSlot, rebindItemId = null)
        }
    }

    private fun rebindRestoredWidget(widget: HomeItem.Widget) {
        val info = widgetController.findProvider(widget.provider)
        if (info == null) {
            WorkspaceCustomizeSheets.showGroupedWidgetPicker(
                context = this,
                providers = widgetController.getInstalledProviders(),
                gridCols = repo.prefs.value.gridCols,
                accentColor = repo.prefs.value.resolvedAccentColor,
                title = "Провайдер не найден — выбери замену"
            ) { replacement ->
                beginWidgetBind(replacement, widget.page, widget.isFocusSlot, rebindItemId = widget.id)
            }
            return
        }
        beginWidgetBind(info, widget.page, widget.isFocusSlot, rebindItemId = widget.id)
    }

    private fun beginWidgetBind(
        info: AppWidgetProviderInfo,
        targetPage: Int,
        isFocusSlot: Boolean,
        rebindItemId: Long?
    ) {
        val widgetId = widgetController.allocateWidgetId()
        val req = PendingWidgetBind(widgetId, info, targetPage, isFocusSlot, rebindItemId)
        pendingWidget = req
        if (widgetController.bindIfAllowed(widgetId, info.provider)) {
            completeWidgetAfterBind(req)
        } else {
            val intent = widgetController.createBindIntent(widgetId, info.provider)
            @Suppress("DEPRECATION")
            startActivityForResult(intent, AppWidgetController.REQ_BIND_WIDGET)
        }
    }

    private fun completeWidgetAfterBind(req: PendingWidgetBind) {
        val startedConfigure = widgetController.startConfigureIfNeeded(
            activity = this,
            appWidgetId = req.appWidgetId,
            providerInfo = req.providerInfo,
            requestCode = AppWidgetController.REQ_CONFIGURE_WIDGET
        )
        if (!startedConfigure) {
            commitPendingWidget(req)
        }
    }

    private fun commitPendingWidget(req: PendingWidgetBind) {
        pendingWidget = null
        if (req.rebindItemId != null) {
            repo.updateWidgetBinding(req.rebindItemId, req.appWidgetId)
            return
        }
        val minW = req.providerInfo.minWidth.coerceAtLeast(1)
        val minH = req.providerInfo.minHeight.coerceAtLeast(1)
        val cellDp = 80f
        val density = resources.displayMetrics.density
        val spanX = ((minW / density) / cellDp).toInt().coerceIn(2, repo.prefs.value.gridCols)
        val spanY = ((minH / density) / cellDp).toInt().coerceIn(1, 3)
        repo.addWidgetItem(
            appWidgetId = req.appWidgetId,
            provider = req.providerInfo.provider.flattenToShortString(),
            page = req.targetPage,
            spanX = spanX,
            spanY = spanY,
            isFocusSlot = req.isFocusSlot
        )
    }

    private fun removeWidgetAndReleaseId(widget: HomeItem.Widget) {
        widgetController.deleteWidgetId(widget.appWidgetId)
        repo.removeHomeItem(widget.id)
    }

    private fun openSettings(openVaultDirectly: Boolean = false) {
        val intent = Intent(this, SettingsActivity::class.java).apply {
            putExtra(SettingsActivity.EXTRA_OPEN_VAULT, openVaultDirectly)
        }
        startActivity(intent)
        WindowAnimationController.applyActivityOpenTransition(this, repo.prefs.value.windowAnimStyle)
    }

    private fun openNeuralStudio() {
        startActivity(Intent(this, NeuralStudioActivity::class.java))
        WindowAnimationController.applyActivityOpenTransition(this, repo.prefs.value.windowAnimStyle)
    }

    private data class UiSnapshot(
        val prefs: LauncherPrefs,
        val tuning: TuningConfig,
        val apps: List<AppEntry>,
        val homeItems: List<HomeItem>,
        val torchOn: Boolean,
        val media: MediaSnapshot?,
        val neuralExtensions: List<NeuralExtension> = emptyList(),
        val appTags: Map<String, Set<String>> = emptyMap()
    )

    private sealed class PageSpec {
        data object Focus : PageSpec()
        data class Classic(val pageNumber: Int) : PageSpec()
    }

    private inner class WorkspacePagerAdapter : RecyclerView.Adapter<WorkspacePagerAdapter.PageVH>() {
        private var pages: List<PageSpec> = listOf(PageSpec.Focus)
        private var snap: UiSnapshot? = null
        private var appMap: Map<ComponentKey, AppEntry> = emptyMap()

        fun update(nextPages: List<PageSpec>, nextSnap: UiSnapshot, nextMap: Map<ComponentKey, AppEntry>) {
            pages = nextPages
            snap = nextSnap
            appMap = nextMap
            notifyDataSetChanged()
        }

        fun specAt(position: Int): PageSpec? = pages.getOrNull(position)

        fun firstClassicIndex(): Int = pages.indexOfFirst { it is PageSpec.Classic }

        override fun getItemCount(): Int = pages.size

        override fun getItemViewType(position: Int): Int = if (pages[position] is PageSpec.Focus) 0 else 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageVH {
            val view: View = if (viewType == 0) {
                FocusPageView(
                    this@LauncherActivity,
                    repo.iconCache,
                    widgetController,
                    dragController,
                    anchoredPopup
                ).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    onLaunchApp = { entry, v -> launchAppWithWindowAnim(entry, v) }
                    onOpenSearch = { drawerView.open(focusSearch = true) }
                    onOpenSettings = { openSettings() }
                    onOpenFavoritesSetup = {
                        FolderAndActionDialogs.showFavoritesMultiPicker(this@LauncherActivity, repo)
                    }
                    onSelectFocusProfileMode = { mode ->
                        repo.updatePrefs { it.copy(focusProfileMode = mode) }
                    }
                    onOpenQuickNote = {
                        FolderAndActionDialogs.showQuickNoteEditor(this@LauncherActivity, repo)
                    }
                    onOpenNeuralStudio = { openNeuralStudio() }
                    onPickWidget = { launchWidgetPicker(0, isFocusSlot = true) }
                    onBoostRam = {
                        val freedKb = repo.iconCache.currentMemoryUsageKb()
                        repo.iconCache.trimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
                        System.gc()
                        Toast.makeText(
                            this@LauncherActivity,
                            "Кэш иконок оптимизирован (~$freedKb КБ очищено)",
                            Toast.LENGTH_SHORT
                        ).show()
                        repo.refreshTelemetryAndTuning()
                    }
                    onToggleTorch = { TorchController.toggle(this@LauncherActivity) }
                    onOpenWifiPanel = { openInternetOrWifiPanel() }
                    onToggleZen = { handleQuickAction(QuickAction.ToggleZenMode) }
                    onMediaOpenPlayer = { mediaController.openPlayer() }
                    onMediaPrev = { mediaController.skipPrevious() }
                    onMediaToggle = { mediaController.togglePlayPause() }
                    onMediaNext = { mediaController.skipNext() }
                    onRebindWidget = { widget -> rebindRestoredWidget(widget) }
                    onEmptyTapAt = { rx, ry -> triggerLiquidRippleIfEnabled(rx, ry) }
                    onDoubleTapEmpty = { handleDoubleTapAction() }
                    onLongPressEmpty = { this@LauncherActivity.setEditOverviewMode(true) }
                    onWidgetLongPress = { widget ->
                        androidx.appcompat.app.AlertDialog.Builder(
                            this@LauncherActivity,
                            R.style.Theme_BlackLauncher_Dialog
                        )
                            .setTitle("Виджет Фокус-экрана")
                            .setItems(arrayOf("Заменить виджет", "Удалить виджет")) { _, which ->
                                if (which == 0) {
                                    removeWidgetAndReleaseId(widget)
                                    launchWidgetPicker(0, isFocusSlot = true)
                                } else {
                                    removeWidgetAndReleaseId(widget)
                                }
                            }
                            .show()
                    }
                }
            } else {
                CellGridLayout(
                    this@LauncherActivity,
                    repo,
                    repo.iconCache,
                    widgetController,
                    dragController,
                    anchoredPopup
                ).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    onLaunchApp = { entry, v -> launchAppWithWindowAnim(entry, v) }
                    onLaunchPinnedShortcut = { sc, v -> launchPinnedShortcutWithAnim(sc, v) }
                    onOpenFolder = { folder ->
                        FolderAndActionDialogs.showFolderDialog(
                            context = this@LauncherActivity,
                            repo = repo,
                            folder = folder,
                            appLookup = appMap,
                            onLaunchApp = { entry, v -> launchAppWithWindowAnim(entry, v) }
                        )
                    }
                    onLongPressFolder = { folder, anchorView ->
                        anchoredPopup.showForFolder(
                            anchorView = anchorView,
                            folder = folder,
                            onRequestManualResize = { startManualResizeForItem(folder.id) }
                        ) {
                            FolderAndActionDialogs.showFolderDialog(
                                context = this@LauncherActivity,
                                repo = repo,
                                folder = folder,
                                appLookup = appMap,
                                onLaunchApp = { e, v -> launchAppWithWindowAnim(e, v) }
                            )
                        }
                    }
                    onRebindWidget = { widget -> rebindRestoredWidget(widget) }
                    neuralActionHost = createNeuralActionHost()
                    onEmptyTapAt = { rx, ry -> triggerLiquidRippleIfEnabled(rx, ry) }
                    onDoubleTapEmpty = { handleDoubleTapAction() }
                    onLongPressEmpty = { this@LauncherActivity.setEditOverviewMode(true) }
                    onToggleMultiSelectItem = { itemId -> toggleMultiSelectedItem(itemId) }
                    onResizeWidgetBounds = { itemId, nx, ny, sx, sy ->
                        val ok = repo.resizeHomeItemBounds(itemId, nx, ny, sx, sy)
                        if (!ok) {
                            Toast.makeText(
                                this@LauncherActivity,
                                "Недостаточно свободных ячеек рядом",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                    onRemoveWidget = { widget -> removeWidgetAndReleaseId(widget) }
                    onRemoveNeuralWidget = { nw -> repo.removeHomeItem(nw.id) }
                }
            }
            return PageVH(view)
        }

        override fun onBindViewHolder(holder: PageVH, position: Int) {
            val s = snap ?: return
            when (val spec = pages[position]) {
                PageSpec.Focus -> {
                    val focusView = holder.itemView as FocusPageView
                    focusView.applyOrientationLayout(resources.configuration.orientation)
                    val focusWidget = s.homeItems
                        .filterIsInstance<HomeItem.Widget>()
                        .firstOrNull { it.isFocusSlot }
                    focusView.bind(
                        prefs = s.prefs,
                        favorites = repo.getFavoriteAppsForFocus(),
                        focusWidget = focusWidget,
                        isTorchOn = s.torchOn,
                        mediaSnapshot = s.media,
                        neuralExtensions = s.neuralExtensions,
                        neuralHost = createNeuralActionHost(),
                        tuning = s.tuning,
                        appTags = s.appTags
                    )
                }
                is PageSpec.Classic -> {
                    val grid = holder.itemView as CellGridLayout
                    boundGrids[spec.pageNumber] = grid
                    val pageItems = s.homeItems.filter {
                        !it.isDock && !(it is HomeItem.Widget && it.isFocusSlot) && it.page == spec.pageNumber
                    }
                    val neuralMap = s.neuralExtensions.associateBy { it.id }
                    grid.setEditOverviewMode(isEditOverviewMode)
                    grid.setMultiSelectState(isMultiSelectMode, multiSelectedItemIds)
                    grid.bindPage(spec.pageNumber, s.prefs, pageItems, appMap, neuralMap)
                }
            }
        }

        inner class PageVH(view: View) : RecyclerView.ViewHolder(view)
    }
}
