package com.blacklauncher.app.data

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.MediaStore
import android.provider.Settings
import android.view.View
import com.blacklauncher.app.autotune.DeviceTelemetry
import com.blacklauncher.app.autotune.PerformanceAutoTuner
import com.blacklauncher.app.autotune.TuningConfig
import com.blacklauncher.app.icons.IconCache
import com.blacklauncher.app.model.AppEntry
import com.blacklauncher.app.model.AppFocusBucket
import com.blacklauncher.app.model.ClockStyle
import com.blacklauncher.app.model.ComponentKey
import com.blacklauncher.app.model.HomeItem
import com.blacklauncher.app.model.LauncherPrefs
import com.blacklauncher.app.model.PerfMode
import com.blacklauncher.app.model.PrefsStore
import com.blacklauncher.app.model.SurfaceMaterial
import com.blacklauncher.app.model.WallpaperMode
import com.blacklauncher.app.neural.ExtensionKind
import com.blacklauncher.app.neural.LocalNeuralComposer
import com.blacklauncher.app.neural.NeuralExtension
import com.blacklauncher.app.util.AdaptivePaletteExtractor
import com.blacklauncher.app.util.FocusScheduleResolver
import com.blacklauncher.app.util.GridCollisionHelper
import com.blacklauncher.app.util.JsonCodec
import com.blacklauncher.app.util.JsonValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Calendar

class LauncherRepository private constructor(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val db = LauncherDatabase(appContext)
    val prefsStore = PrefsStore(appContext)
    val iconCache = IconCache(appContext)

    private val launcherApps = appContext.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val userManager = appContext.getSystemService(Context.USER_SERVICE) as UserManager

    private val _prefs = MutableStateFlow(prefsStore.load())
    val prefs: StateFlow<LauncherPrefs> = _prefs.asStateFlow()

    private val _telemetry = MutableStateFlow(PerformanceAutoTuner.collectTelemetry(appContext))
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _tuning = MutableStateFlow(PerformanceAutoTuner.resolve(_telemetry.value, _prefs.value.perfMode))
    val tuning: StateFlow<TuningConfig> = _tuning.asStateFlow()

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps.asStateFlow()

    private val _homeItems = MutableStateFlow<List<HomeItem>>(emptyList())
    val homeItems: StateFlow<List<HomeItem>> = _homeItems.asStateFlow()

    private val _neuralExtensions = MutableStateFlow<List<NeuralExtension>>(emptyList())
    val neuralExtensions: StateFlow<List<NeuralExtension>> = _neuralExtensions.asStateFlow()

    private val _appTags = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    val appTags: StateFlow<Map<String, Set<String>>> = _appTags.asStateFlow()

    private val homeItemsMutationLock = Any()
    private val tagsLock = Any()
    private val tagsDbLock = Any()

    private val triggeredRulesState = HashMap<String, Boolean>()

    @Volatile
    private var notificationSummaries: Map<String, com.blacklauncher.app.services.NotificationSummary> = emptyMap()

    private val appsCallback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = reloadAppsAsync()
        override fun onPackageAdded(packageName: String, user: UserHandle) = reloadAppsAsync()
        override fun onPackageChanged(packageName: String, user: UserHandle) = reloadAppsAsync()
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = reloadAppsAsync()
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = reloadAppsAsync()
    }

    init {
        iconCache.applyTuning(_tuning.value)
        runCatching { launcherApps.registerCallback(appsCallback) }
        reloadAllAsync()
    }

    fun refreshTelemetryAndTuning() {
        val t = PerformanceAutoTuner.collectTelemetry(appContext)
        val cfg = PerformanceAutoTuner.resolve(t, _prefs.value.perfMode)
        _telemetry.value = t
        _tuning.value = cfg
        iconCache.applyTuning(cfg)
    }

    fun updatePrefs(transform: (LauncherPrefs) -> LauncherPrefs) {
        val next = prefsStore.update(transform)
        _prefs.value = next
        refreshTelemetryAndTuning()
    }

    fun updateNotificationSummaries(summaries: Map<String, com.blacklauncher.app.services.NotificationSummary>) {
        if (summaries == notificationSummaries) return
        notificationSummaries = summaries
        _apps.value = _apps.value.map { entry ->
            val sum = summaries[entry.key.packageName]
            entry.copy(
                hasNotification = (sum?.count ?: 0) > 0,
                notificationCount = sum?.count ?: 0,
                notificationPreview = sum?.previewLine
            )
        }
    }

    fun updateNotificationPackages(packages: Set<String>) {
        val mapped = packages.associateWith {
            com.blacklauncher.app.services.NotificationSummary(1, null, null)
        }
        updateNotificationSummaries(mapped)
    }

    fun reloadAllAsync() {
        scope.launch {
            val wasAlreadySeeded = prefsStore.isSeeded()
            val loadedApps = loadAppsBlocking()
            var didSeedWorkspace = false
            if (!wasAlreadySeeded && loadedApps.isNotEmpty()) {
                seedInitialWorkspace(loadedApps)
                prefsStore.markSeeded()
                didSeedWorkspace = true
            }
            if (!prefsStore.isNeuralSeeded()) {
                LocalNeuralComposer.builtInPresets().forEach { db.upsertNeuralExtension(it) }
                prefsStore.markNeuralSeeded()
            }
            // Only re-query PackageManager & overrides if initial workspace seeding wrote favorite ranks
            val finalApps = if (didSeedWorkspace) loadAppsBlocking() else loadedApps
            val items = db.loadAllHomeItems()
            val extensions = db.loadAllNeuralExtensions()
            val tags = synchronized(tagsDbLock) { db.loadAllTags() }
            _apps.value = finalApps
            _homeItems.value = items
            _neuralExtensions.value = extensions
            synchronized(tagsLock) { _appTags.value = tags }
            if (_tuning.value.preloadDrawerIcons) {
                iconCache.preloadInBackground(finalApps.filter { !it.isHidden }, _prefs.value, 112)
            }
        }
    }

    fun reloadAppsAsync() {
        scope.launch {
            _apps.value = loadAppsBlocking()
        }
    }

    fun reloadHomeItemsAsync() {
        scope.launch {
            _homeItems.value = db.loadAllHomeItems()
        }
    }

    fun findApp(key: ComponentKey): AppEntry? = _apps.value.firstOrNull { it.key == key }

    /**
     * Returns all non-hidden favorite apps ordered by `favoriteRank`, allowing Focus Page
     * to filter up to 8 items through [FocusScheduleResolver.filterFavoritesForFocus].
     */
    fun getFavoriteAppsForFocus(): List<AppEntry> =
        _apps.value
            .filter { it.isFavorite && !it.isHidden }
            .sortedWith(compareBy<AppEntry> { it.favoriteRank }.thenBy { it.sortKey })
            .take(24)

    /**
     * Convenience helper returning up to [maxCount] Focus Favorites filtered by the
     * active [LauncherPrefs.focusProfileMode] and [FocusScheduleResolver].
     */
    fun getFilteredFocusFavorites(
        calendar: Calendar = Calendar.getInstance(),
        maxCount: Int = 8
    ): List<AppEntry> {
        val curPrefs = _prefs.value
        val effective = FocusScheduleResolver.resolveEffectiveMode(curPrefs, calendar)
        return FocusScheduleResolver.filterFavoritesForFocus(
            favorites = getFavoriteAppsForFocus(),
            prefs = curPrefs,
            tagsByKey = _appTags.value,
            effectiveMode = effective,
            maxCount = maxCount
        )
    }

    fun launchApp(
        context: Context,
        entry: AppEntry,
        sourceView: View? = null,
        customLaunchOpts: android.os.Bundle? = null
    ): Boolean {
        val userHandle = userManager.getUserForSerialNumber(entry.key.userSerial) ?: Process.myUserHandle()
        val bounds = sourceView?.let { v ->
            val loc = IntArray(2)
            v.getLocationOnScreen(loc)
            Rect(loc[0], loc[1], loc[0] + v.width, loc[1] + v.height)
        }
        val opts = customLaunchOpts ?: sourceView?.let { v ->
            ActivityOptions.makeScaleUpAnimation(v, 0, 0, v.width, v.height).toBundle()
        }
        val ok = runCatching {
            launcherApps.startMainActivity(entry.key.toComponentName(), userHandle, bounds, opts)
            true
        }.getOrElse {
            runCatching {
                val intent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                    component = entry.key.toComponentName()
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
                context.startActivity(intent, opts)
                true
            }.getOrDefault(false)
        }
        if (ok) {
            recordLaunch(entry.key)
        }
        return ok
    }

    fun getAppShortcuts(entry: AppEntry): List<ShortcutInfo> {
        if (!launcherApps.hasShortcutHostPermission()) return emptyList()
        val userHandle = userManager.getUserForSerialNumber(entry.key.userSerial) ?: Process.myUserHandle()
        val query = LauncherApps.ShortcutQuery().apply {
            setPackage(entry.key.packageName)
            setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
            )
        }
        return runCatching { launcherApps.getShortcuts(query, userHandle).orEmpty().take(4) }
            .getOrDefault(emptyList())
    }

    fun startShortcut(shortcut: ShortcutInfo, sourceView: View? = null) {
        val bounds = sourceView?.let { v ->
            val loc = IntArray(2)
            v.getLocationOnScreen(loc)
            Rect(loc[0], loc[1], loc[0] + v.width, loc[1] + v.height)
        }
        runCatching {
            launcherApps.startShortcut(shortcut, bounds, null)
        }
    }

    fun recordLaunch(key: ComponentKey) {
        val nowMs = System.currentTimeMillis()
        _apps.value = _apps.value.map {
            if (it.key == key) it.copy(launchCount = it.launchCount + 1) else it
        }
        scope.launch {
            db.incrementLaunchCount(key, nowMs)
        }
    }

    fun setAppFocusBucket(key: ComponentKey, bucket: AppFocusBucket) {
        _apps.value = _apps.value.map {
            if (it.key == key) it.copy(focusBucket = bucket) else it
        }
        scope.launch {
            val overrides = db.loadAllOverrides()
            val cur = overrides[key] ?: AppOverrideRecord(key, null, false, false, 0, 0)
            db.upsertOverride(cur.copy(focusProfile = bucket))
            _apps.value = loadAppsBlocking()
        }
    }

    fun toggleFavorite(key: ComponentKey) {
        scope.launch {
            val overrides = db.loadAllOverrides()
            val cur = overrides[key] ?: AppOverrideRecord(key, null, false, false, 0, 0)
            val nextFav = !cur.isFavorite
            val nextRank = if (nextFav) (overrides.values.maxOfOrNull { it.favoriteRank } ?: 0) + 1 else 0
            db.upsertOverride(cur.copy(isFavorite = nextFav, favoriteRank = nextRank))
            _apps.value = loadAppsBlocking()
        }
    }

    fun setHidden(key: ComponentKey, hidden: Boolean) {
        scope.launch {
            val overrides = db.loadAllOverrides()
            val cur = overrides[key] ?: AppOverrideRecord(key, null, false, false, 0, 0)
            db.upsertOverride(cur.copy(isHidden = hidden))
            if (hidden) {
                // Remove hidden app shortcuts from desktop/dock so it truly disappears
                val items = db.loadAllHomeItems()
                for (item in items) {
                    if (item is HomeItem.AppShortcut && item.key == key) {
                        db.deleteHomeItem(item.id)
                    } else if (item is HomeItem.Folder && item.members.contains(key)) {
                        val updated = item.members.filterNot { it == key }
                        if (updated.isEmpty()) db.deleteHomeItem(item.id)
                        else db.updateHomeItem(item.copy(members = updated))
                    }
                }
            }
            _apps.value = loadAppsBlocking()
            _homeItems.value = db.loadAllHomeItems()
        }
    }

    fun renameApp(key: ComponentKey, newLabel: String?) {
        scope.launch {
            val overrides = db.loadAllOverrides()
            val cur = overrides[key] ?: AppOverrideRecord(key, null, false, false, 0, 0)
            val cleaned = newLabel?.trim()?.takeIf { it.isNotEmpty() }
            db.upsertOverride(cur.copy(customLabel = cleaned))
            _apps.value = loadAppsBlocking()
        }
    }

    fun addAppToDesktop(key: ComponentKey, preferredPage: Int = 1) {
        scope.launch {
            synchronized(homeItemsMutationLock) {
                val prefs = _prefs.value
                val cols = prefs.gridCols.coerceIn(LauncherPrefs.GRID_COLS_RANGE)
                val rows = prefs.gridRows.coerceIn(LauncherPrefs.GRID_ROWS_RANGE)
                val items = db.loadAllHomeItems()
                val freeCell = findFirstFreeCell(items, preferredPage.coerceAtLeast(1), cols, rows)
                db.insertHomeItem(
                    HomeItem.AppShortcut(
                        id = 0L,
                        page = freeCell.first,
                        cellX = freeCell.second,
                        cellY = freeCell.third,
                        isDock = false,
                        key = key
                    )
                )
                _homeItems.value = db.loadAllHomeItems()
            }
        }
    }

    fun addAppToDesktopAtCell(key: ComponentKey, targetPage: Int, targetX: Int, targetY: Int) {
        scope.launch {
            synchronized(homeItemsMutationLock) {
                val prefs = _prefs.value
                val cols = prefs.gridCols.coerceIn(LauncherPrefs.GRID_COLS_RANGE)
                val rows = prefs.gridRows.coerceIn(LauncherPrefs.GRID_ROWS_RANGE)
                val page = targetPage.coerceAtLeast(1)
                val cx = targetX.coerceIn(0, cols - 1)
                val cy = targetY.coerceIn(0, rows - 1)
                val items = db.loadAllHomeItems()
                val occupant = GridCollisionHelper.findCollidingItems(items, page, cx, cy, 1, 1).firstOrNull()
                when (occupant) {
                    null -> {
                        db.insertHomeItem(
                            HomeItem.AppShortcut(
                                id = 0L,
                                page = page,
                                cellX = cx,
                                cellY = cy,
                                isDock = false,
                                key = key
                            )
                        )
                    }
                    is HomeItem.AppShortcut -> {
                        if (occupant.key != key) {
                            val folder = HomeItem.Folder(
                                id = 0L,
                                page = page,
                                cellX = occupant.cellX,
                                cellY = occupant.cellY,
                                isDock = false,
                                title = "Папка",
                                members = listOf(occupant.key, key),
                                spanX = occupant.spanX,
                                spanY = occupant.spanY
                            )
                            db.deleteHomeItem(occupant.id)
                            db.insertHomeItem(folder)
                        }
                    }
                    is HomeItem.Folder -> {
                        val updated = (occupant.members + key).distinct()
                        db.updateHomeItem(occupant.copy(members = updated))
                    }
                    else -> {
                        val free = findFirstFreeCell(items, page, cols, rows)
                        db.insertHomeItem(
                            HomeItem.AppShortcut(0L, free.first, free.second, free.third, false, key)
                        )
                    }
                }
                _homeItems.value = db.loadAllHomeItems()
            }
        }
    }

    fun placeAppInDockSlot(key: ComponentKey, slotIndex: Int, removeExistingItemId: Long? = null) {
        scope.launch {
            synchronized(homeItemsMutationLock) {
                val maxSlots = _prefs.value.dockSlotCount.coerceIn(LauncherPrefs.DOCK_SLOTS_RANGE)
                val slot = slotIndex.coerceIn(0, maxSlots - 1)
                if (removeExistingItemId != null) {
                    db.deleteHomeItem(removeExistingItemId)
                }
                val refreshed = db.loadAllHomeItems()
                // Remove duplicate dock shortcut for same app or existing item at same slot
                refreshed.filter { it.isDock }.forEach { dockItem ->
                    val sameApp = dockItem is HomeItem.AppShortcut && dockItem.key == key
                    val sameSlot = dockItem.cellX == slot
                    if (sameApp || sameSlot) {
                        db.deleteHomeItem(dockItem.id)
                    }
                }
                db.insertHomeItem(
                    HomeItem.AppShortcut(0L, 0, slot, 0, true, key)
                )
                _homeItems.value = db.loadAllHomeItems()
            }
        }
    }

    fun addPinnedShortcutToDesktop(packageName: String, shortcutId: String, label: String, preferredPage: Int = 1) {
        scope.launch {
            synchronized(homeItemsMutationLock) {
                val prefs = _prefs.value
                val cols = prefs.gridCols.coerceIn(LauncherPrefs.GRID_COLS_RANGE)
                val rows = prefs.gridRows.coerceIn(LauncherPrefs.GRID_ROWS_RANGE)
                val items = db.loadAllHomeItems()
                val free = findFirstFreeCell(items, preferredPage.coerceAtLeast(1), cols, rows)
                db.insertHomeItem(
                    HomeItem.PinnedShortcut(
                        id = 0L,
                        page = free.first,
                        cellX = free.second,
                        cellY = free.third,
                        isDock = false,
                        packageName = packageName,
                        shortcutId = shortcutId,
                        label = label.ifBlank { "Ярлык" }
                    )
                )
                _homeItems.value = db.loadAllHomeItems()
            }
        }
    }

    fun launchPinnedShortcut(
        context: Context,
        item: HomeItem.PinnedShortcut,
        sourceView: View? = null,
        customLaunchOpts: android.os.Bundle? = null
    ): Boolean {
        val bounds = sourceView?.let { v ->
            val loc = IntArray(2)
            v.getLocationOnScreen(loc)
            Rect(loc[0], loc[1], loc[0] + v.width, loc[1] + v.height)
        }
        return runCatching {
            launcherApps.startShortcut(
                item.packageName,
                item.shortcutId,
                bounds,
                customLaunchOpts,
                Process.myUserHandle()
            )
            true
        }.getOrElse {
            runCatching {
                val launch = context.packageManager.getLaunchIntentForPackage(item.packageName)
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launch, customLaunchOpts)
                    true
                } else false
            }.getOrDefault(false)
        }
    }

    fun loadPinnedShortcutBitmapAsync(
        item: HomeItem.PinnedShortcut,
        prefs: LauncherPrefs,
        sizePx: Int,
        onReady: (android.graphics.Bitmap?) -> Unit
    ) {
        scope.launch {
            val user = Process.myUserHandle()
            var drawable: android.graphics.drawable.Drawable? = null
            if (launcherApps.hasShortcutHostPermission()) {
                val query = LauncherApps.ShortcutQuery().apply {
                    setPackage(item.packageName)
                    setShortcutIds(listOf(item.shortcutId))
                    setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
                }
                val sc = runCatching { launcherApps.getShortcuts(query, user)?.firstOrNull() }.getOrNull()
                if (sc != null) {
                    drawable = runCatching { launcherApps.getShortcutIconDrawable(sc, 0) }.getOrNull()
                }
            }
            if (drawable == null) {
                drawable = runCatching { appContext.packageManager.getApplicationIcon(item.packageName) }.getOrNull()
            }
            val bmp = drawable?.let {
                runCatching {
                    com.blacklauncher.app.icons.IconMasker.renderMaskedBitmap(
                        context = appContext,
                        rawDrawable = it,
                        userHandle = user,
                        sizePx = sizePx,
                        shape = prefs.iconShape,
                        style = prefs.effectiveIconStyle,
                        cornerPercent = prefs.iconCornerPercent
                    )
                }.getOrNull()
            }
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                onReady(bmp)
            }
        }
    }

    /**
     * Resizes and/or repositions any desktop Widget, NeuralWidget, Bento AppShortcut (`1..4 x 1..2`),
     * or Live Bento Folder (`1..4 x 1..2`). Rejects overlapping bounds cleanly (`returns false`).
     */
    fun resizeHomeItemBounds(
        itemId: Long,
        newCellX: Int,
        newCellY: Int,
        newSpanX: Int,
        newSpanY: Int
    ): Boolean {
        val updatedItem: HomeItem
        synchronized(homeItemsMutationLock) {
            val prefs = _prefs.value
            val cols = prefs.gridCols.coerceIn(LauncherPrefs.GRID_COLS_RANGE)
            val rows = prefs.gridRows.coerceIn(LauncherPrefs.GRID_ROWS_RANGE)
            val currentItems = _homeItems.value.ifEmpty { db.loadAllHomeItems() }
            val item = currentItems.firstOrNull { it.id == itemId } ?: return false
            if (item.isDock) return false
            if (item is HomeItem.Widget && item.isFocusSlot) return false
            if (item is HomeItem.PinnedShortcut) return false

            val (maxSx, maxSy) = GridCollisionHelper.maxSpansForItem(item, cols, rows)
            val clamped = GridCollisionHelper.clampBounds(
                cellX = newCellX,
                cellY = newCellY,
                spanX = newSpanX,
                spanY = newSpanY,
                cols = cols,
                rows = rows,
                maxSpanX = maxSx,
                maxSpanY = maxSy
            )

            if (GridCollisionHelper.hasCollision(
                    items = currentItems,
                    page = item.page,
                    cellX = clamped.cellX,
                    cellY = clamped.cellY,
                    spanX = clamped.spanX,
                    spanY = clamped.spanY,
                    excludeItemId = item.id
                )
            ) {
                return false
            }

            updatedItem = when (item) {
                is HomeItem.AppShortcut -> item.copy(
                    cellX = clamped.cellX,
                    cellY = clamped.cellY,
                    spanX = clamped.spanX,
                    spanY = clamped.spanY
                )
                is HomeItem.Folder -> item.copy(
                    cellX = clamped.cellX,
                    cellY = clamped.cellY,
                    spanX = clamped.spanX,
                    spanY = clamped.spanY
                )
                is HomeItem.Widget -> item.copy(
                    cellX = clamped.cellX,
                    cellY = clamped.cellY,
                    spanX = clamped.spanX,
                    spanY = clamped.spanY
                )
                is HomeItem.NeuralWidget -> item.copy(
                    cellX = clamped.cellX,
                    cellY = clamped.cellY,
                    spanX = clamped.spanX,
                    spanY = clamped.spanY
                )
                is HomeItem.PinnedShortcut -> return false
            }

            _homeItems.value = currentItems.map { if (it.id == item.id) updatedItem else it }
        }

        scope.launch {
            synchronized(homeItemsMutationLock) {
                db.updateHomeItem(updatedItem)
                _homeItems.value = db.loadAllHomeItems()
            }
        }
        return true
    }

    fun resizeWidgetBounds(itemId: Long, newCellX: Int, newCellY: Int, newSpanX: Int, newSpanY: Int) {
        resizeHomeItemBounds(itemId, newCellX, newCellY, newSpanX, newSpanY)
    }

    fun addAppToDock(key: ComponentKey) {
        scope.launch {
            synchronized(homeItemsMutationLock) {
                val maxSlots = _prefs.value.dockSlotCount.coerceIn(LauncherPrefs.DOCK_SLOTS_RANGE)
                val items = db.loadAllHomeItems()
                val dockItems = items.filter { it.isDock }.sortedBy { it.cellX }
                val existing = dockItems.firstOrNull { it is HomeItem.AppShortcut && it.key == key }
                if (existing != null) return@launch
                val usedSlots = dockItems.map { it.cellX }.toSet()
                val freeSlot = (0 until maxSlots).firstOrNull { it !in usedSlots } ?: run {
                    // Replace rightmost active dock slot if full
                    val fallbackSlot = maxSlots - 1
                    val toRemove = dockItems.filter { it.cellX == fallbackSlot || it.cellX >= maxSlots }
                    if (toRemove.isNotEmpty()) {
                        toRemove.forEach { db.deleteHomeItem(it.id) }
                    } else {
                        dockItems.lastOrNull()?.let { db.deleteHomeItem(it.id) }
                    }
                    fallbackSlot
                }
                db.insertHomeItem(
                    HomeItem.AppShortcut(
                        id = 0L,
                        page = 0,
                        cellX = freeSlot,
                        cellY = 0,
                        isDock = true,
                        key = key
                    )
                )
                _homeItems.value = db.loadAllHomeItems()
            }
        }
    }

    fun moveHomeItem(itemId: Long, targetPage: Int, targetX: Int, targetY: Int) {
        scope.launch {
            synchronized(homeItemsMutationLock) {
                val prefs = _prefs.value
                val cols = prefs.gridCols.coerceIn(LauncherPrefs.GRID_COLS_RANGE)
                val rows = prefs.gridRows.coerceIn(LauncherPrefs.GRID_ROWS_RANGE)
                val page = targetPage.coerceAtLeast(1)
                val items = db.loadAllHomeItems()
                val item = items.firstOrNull { it.id == itemId } ?: return@launch

                val effectiveSpanX = if (item.isDock) 1 else item.spanX.coerceIn(1, cols)
                val effectiveSpanY = if (item.isDock) 1 else item.spanY.coerceIn(1, rows)
                val clamped = GridCollisionHelper.clampMovePosition(
                    targetX = targetX,
                    targetY = targetY,
                    spanX = effectiveSpanX,
                    spanY = effectiveSpanY,
                    cols = cols,
                    rows = rows
                )

                val colliding = GridCollisionHelper.findCollidingItems(
                    items = items,
                    page = page,
                    cellX = clamped.cellX,
                    cellY = clamped.cellY,
                    spanX = clamped.spanX,
                    spanY = clamped.spanY,
                    excludeItemId = itemId
                )

                if (colliding.isNotEmpty()) {
                    // Allow 1x1 AppShortcut drop-to-folder merging when landing on a single AppShortcut or Folder
                    if (item is HomeItem.AppShortcut && effectiveSpanX == 1 && effectiveSpanY == 1 && colliding.size == 1) {
                        when (val occupant = colliding.single()) {
                            is HomeItem.AppShortcut -> {
                                if (occupant.key != item.key) {
                                    val folder = HomeItem.Folder(
                                        id = 0L,
                                        page = page,
                                        cellX = occupant.cellX,
                                        cellY = occupant.cellY,
                                        isDock = false,
                                        title = "Папка",
                                        members = listOf(occupant.key, item.key),
                                        spanX = occupant.spanX,
                                        spanY = occupant.spanY
                                    )
                                    db.deleteHomeItem(item.id)
                                    db.deleteHomeItem(occupant.id)
                                    db.insertHomeItem(folder)
                                    _homeItems.value = db.loadAllHomeItems()
                                }
                                return@launch
                            }
                            is HomeItem.Folder -> {
                                val updatedMembers = (occupant.members + item.key).distinct()
                                db.deleteHomeItem(item.id)
                                db.updateHomeItem(occupant.copy(members = updatedMembers))
                                _homeItems.value = db.loadAllHomeItems()
                                return@launch
                            }
                            else -> return@launch
                        }
                    }
                    return@launch
                }

                val updated = when (item) {
                    is HomeItem.AppShortcut -> item.copy(
                        page = page,
                        cellX = clamped.cellX,
                        cellY = clamped.cellY,
                        spanX = clamped.spanX,
                        spanY = clamped.spanY,
                        isDock = false
                    )
                    is HomeItem.PinnedShortcut -> item.copy(
                        page = page,
                        cellX = clamped.cellX,
                        cellY = clamped.cellY,
                        isDock = false
                    )
                    is HomeItem.Folder -> item.copy(
                        page = page,
                        cellX = clamped.cellX,
                        cellY = clamped.cellY,
                        spanX = clamped.spanX,
                        spanY = clamped.spanY,
                        isDock = false
                    )
                    is HomeItem.Widget -> item.copy(
                        page = page,
                        cellX = clamped.cellX,
                        cellY = clamped.cellY,
                        spanX = clamped.spanX,
                        spanY = clamped.spanY
                    )
                    is HomeItem.NeuralWidget -> item.copy(
                        page = page,
                        cellX = clamped.cellX,
                        cellY = clamped.cellY,
                        spanX = clamped.spanX,
                        spanY = clamped.spanY
                    )
                }
                db.updateHomeItem(updated)
                _homeItems.value = db.loadAllHomeItems()
            }
        }
    }

    /**
     * Batch Edit-Mode Multi-Select: moves all selected desktop items to [targetPage]
     * (automatically expanding `extraDesktopPages` if needed) without overlapping existing items.
     */
    fun moveItemsToPage(itemIds: Set<Long>, targetPage: Int) {
        if (itemIds.isEmpty()) return
        val destPage = targetPage.coerceAtLeast(1)
        scope.launch {
            var maxPlacedPage = destPage
            synchronized(homeItemsMutationLock) {
                val prefs = _prefs.value
                val cols = prefs.gridCols.coerceIn(LauncherPrefs.GRID_COLS_RANGE)
                val rows = prefs.gridRows.coerceIn(LauncherPrefs.GRID_ROWS_RANGE)
                val working = db.loadAllHomeItems().toMutableList()
                val selected = working
                    .filter { it.id in itemIds && !it.isDock && !(it is HomeItem.Widget && it.isFocusSlot) }
                    .sortedWith(compareBy<HomeItem> { it.page }.thenBy { it.cellY }.thenBy { it.cellX })
                if (selected.isEmpty()) return@launch

                for (item in selected) {
                    val sx = item.spanX.coerceIn(1, cols)
                    val sy = item.spanY.coerceIn(1, rows)
                    val preferred = GridCollisionHelper.clampMovePosition(
                        targetX = item.cellX,
                        targetY = item.cellY,
                        spanX = sx,
                        spanY = sy,
                        cols = cols,
                        rows = rows
                    )
                    val (placedPage, placedX, placedY) = if (!GridCollisionHelper.hasCollision(
                            items = working,
                            page = destPage,
                            cellX = preferred.cellX,
                            cellY = preferred.cellY,
                            spanX = sx,
                            spanY = sy,
                            excludeItemId = item.id
                        )
                    ) {
                        Triple(destPage, preferred.cellX, preferred.cellY)
                    } else {
                        GridCollisionHelper.findFirstFreeBlock(
                            items = working,
                            startPage = destPage,
                            cols = cols,
                            rows = rows,
                            spanX = sx,
                            spanY = sy,
                            excludeItemIds = setOf(item.id)
                        )
                    }
                    if (placedPage > maxPlacedPage) maxPlacedPage = placedPage

                    val updated = when (item) {
                        is HomeItem.AppShortcut -> item.copy(page = placedPage, cellX = placedX, cellY = placedY, spanX = sx, spanY = sy, isDock = false)
                        is HomeItem.PinnedShortcut -> item.copy(page = placedPage, cellX = placedX, cellY = placedY, isDock = false)
                        is HomeItem.Folder -> item.copy(page = placedPage, cellX = placedX, cellY = placedY, spanX = sx, spanY = sy, isDock = false)
                        is HomeItem.Widget -> item.copy(page = placedPage, cellX = placedX, cellY = placedY, spanX = sx, spanY = sy)
                        is HomeItem.NeuralWidget -> item.copy(page = placedPage, cellX = placedX, cellY = placedY, spanX = sx, spanY = sy)
                    }
                    db.updateHomeItem(updated)
                    val idx = working.indexOfFirst { it.id == item.id }
                    if (idx >= 0) working[idx] = updated
                }
                _homeItems.value = db.loadAllHomeItems()
            }

            val neededExtraPages = (maxPlacedPage - 1).coerceIn(0, 6)
            if (neededExtraPages > _prefs.value.extraDesktopPages) {
                updatePrefs { cur ->
                    cur.copy(extraDesktopPages = maxOf(cur.extraDesktopPages, neededExtraPages))
                }
            }
        }
    }

    /**
     * Batch Edit-Mode Multi-Select: groups 2 or more selected desktop AppShortcuts/Folders
     * into a single Folder placed at the first selected item's anchor cell.
     */
    fun groupHomeItemsIntoFolder(itemIds: Set<Long>, title: String = "Папка") {
        if (itemIds.size < 2) return
        scope.launch {
            synchronized(homeItemsMutationLock) {
                val prefs = _prefs.value
                val cols = prefs.gridCols.coerceIn(LauncherPrefs.GRID_COLS_RANGE)
                val rows = prefs.gridRows.coerceIn(LauncherPrefs.GRID_ROWS_RANGE)
                val items = db.loadAllHomeItems()
                val matched = items
                    .filter {
                        it.id in itemIds && !it.isDock &&
                            (it is HomeItem.AppShortcut || it is HomeItem.Folder)
                    }
                    .sortedWith(compareBy<HomeItem> { it.page }.thenBy { it.cellY }.thenBy { it.cellX })
                if (matched.size < 2) return@launch

                val mergedMembers = matched.flatMap { item ->
                    when (item) {
                        is HomeItem.AppShortcut -> listOf(item.key)
                        is HomeItem.Folder -> item.members
                        else -> emptyList()
                    }
                }.distinct()
                if (mergedMembers.isEmpty()) return@launch

                val anchor = matched.first()
                val anchorPage = anchor.page.coerceAtLeast(1)
                val anchorX = anchor.cellX.coerceIn(0, cols - 1)
                val anchorY = anchor.cellY.coerceIn(0, rows - 1)

                matched.forEach { db.deleteHomeItem(it.id) }
                db.insertHomeItem(
                    HomeItem.Folder(
                        id = 0L,
                        page = anchorPage,
                        cellX = anchorX,
                        cellY = anchorY,
                        isDock = false,
                        title = title.ifBlank { "Папка" },
                        members = mergedMembers
                    )
                )
                _homeItems.value = db.loadAllHomeItems()
            }
        }
    }

    fun createFolderWithApps(page: Int, title: String, members: List<ComponentKey>) {
        if (members.isEmpty()) return
        scope.launch {
            synchronized(homeItemsMutationLock) {
                val prefs = _prefs.value
                val cols = prefs.gridCols.coerceIn(LauncherPrefs.GRID_COLS_RANGE)
                val rows = prefs.gridRows.coerceIn(LauncherPrefs.GRID_ROWS_RANGE)
                val items = db.loadAllHomeItems()
                val freeCell = findFirstFreeCell(items, page.coerceAtLeast(1), cols, rows)
                db.insertHomeItem(
                    HomeItem.Folder(
                        id = 0L,
                        page = freeCell.first,
                        cellX = freeCell.second,
                        cellY = freeCell.third,
                        isDock = false,
                        title = title.ifBlank { "Папка" },
                        members = members.distinct()
                    )
                )
                _homeItems.value = db.loadAllHomeItems()
            }
        }
    }

    fun updateFolder(folder: HomeItem.Folder) {
        scope.launch {
            synchronized(homeItemsMutationLock) {
                if (folder.members.isEmpty()) {
                    db.deleteHomeItem(folder.id)
                } else {
                    db.updateHomeItem(folder)
                }
                _homeItems.value = db.loadAllHomeItems()
            }
        }
    }

    fun setFolderCoverMode(folderId: Long, isCover: Boolean) {
        scope.launch {
            synchronized(homeItemsMutationLock) {
                db.setFolderCoverMode(folderId, isCover)
                _homeItems.value = db.loadAllHomeItems()
            }
        }
    }

    /**
     * Returns all app tags keyed by [ComponentKey.componentShortKey] (`"packageName/className"`).
     */
    fun getTagsMap(): Map<String, Set<String>> = _appTags.value

    fun getAllUniqueTags(): List<String> =
        _appTags.value.values.asSequence().flatten().toSortedSet().toList()

    fun getTagsForApp(key: ComponentKey): Set<String> {
        val current = _appTags.value
        return current[key.componentShortKey()] ?: current[key.flatten()] ?: emptySet()
    }

    fun addTag(key: ComponentKey, tag: String) {
        val norm = LauncherDatabase.normalizeTag(tag) ?: return
        val mapKey = key.componentShortKey()
        synchronized(tagsLock) {
            val next = LinkedHashMap(_appTags.value)
            val updatedSet = LinkedHashSet(next[mapKey].orEmpty()).apply { add(norm) }
                .sorted()
                .toCollection(LinkedHashSet())
            next[mapKey] = updatedSet
            _appTags.value = next
        }
        persistTagsForAppAsync(key)
    }

    fun removeTag(key: ComponentKey, tag: String) {
        val norm = LauncherDatabase.normalizeTag(tag) ?: return
        val mapKey = key.componentShortKey()
        synchronized(tagsLock) {
            val existing = _appTags.value[mapKey] ?: return
            if (norm !in existing) return
            val next = LinkedHashMap(_appTags.value)
            val updatedSet = LinkedHashSet(existing).apply { remove(norm) }
            if (updatedSet.isEmpty()) next.remove(mapKey) else next[mapKey] = updatedSet
            _appTags.value = next
        }
        persistTagsForAppAsync(key)
    }

    fun setTagsForApp(key: ComponentKey, tags: Collection<String>) {
        val normalized = tags.mapNotNull { LauncherDatabase.normalizeTag(it) }
            .distinct()
            .sorted()
            .toCollection(LinkedHashSet())
        val mapKey = key.componentShortKey()
        synchronized(tagsLock) {
            val next = LinkedHashMap(_appTags.value)
            if (normalized.isEmpty()) next.remove(mapKey) else next[mapKey] = normalized
            _appTags.value = next
        }
        persistTagsForAppAsync(key)
    }

    private fun persistTagsForAppAsync(key: ComponentKey) {
        val mapKey = key.componentShortKey()
        scope.launch {
            synchronized(tagsDbLock) {
                val latest = synchronized(tagsLock) { _appTags.value[mapKey].orEmpty().toList() }
                db.setTagsForApp(key.packageName, key.className, latest)
            }
        }
    }

    fun appendQuickScratchpadNote(entry: String) {
        val clean = entry.trim()
        if (clean.isEmpty()) return
        updatePrefs { cur ->
            val existing = cur.quickScratchpadNote.trimEnd()
            val merged = if (existing.isEmpty()) clean else "$existing\n$clean"
            cur.copy(quickScratchpadNote = merged, quickNoteText = merged)
        }
    }

    fun setQuickScratchpadNote(text: String) {
        val clean = text.trim()
        updatePrefs { cur ->
            cur.copy(quickScratchpadNote = clean, quickNoteText = clean)
        }
    }

    /**
     * Extracts an OLED-contrast-boosted accent color from the current wallpaper and stores it
     * into [LauncherPrefs.customAccentHex]. Returns the extracted ARGB color or null if unavailable.
     */
    fun applyAdaptiveWallpaperAccent(enableFlag: Boolean? = null): Int? {
        val extracted = AdaptivePaletteExtractor.extractOledAccent(appContext)
        if (extracted != null) {
            val hex = AdaptivePaletteExtractor.toHex(extracted)
            updatePrefs { cur ->
                cur.copy(
                    adaptiveWallpaperAccent = enableFlag ?: cur.adaptiveWallpaperAccent,
                    customAccentHex = hex
                )
            }
        } else if (enableFlag != null) {
            updatePrefs { it.copy(adaptiveWallpaperAccent = enableFlag) }
        }
        return extracted
    }

    fun removeHomeItem(itemId: Long) {
        scope.launch {
            synchronized(homeItemsMutationLock) {
                db.deleteHomeItem(itemId)
                _homeItems.value = db.loadAllHomeItems()
            }
        }
    }

    fun addWidgetItem(
        appWidgetId: Int,
        provider: String,
        page: Int,
        spanX: Int,
        spanY: Int,
        isFocusSlot: Boolean
    ) {
        scope.launch {
            synchronized(homeItemsMutationLock) {
                val prefs = _prefs.value
                val cols = prefs.gridCols.coerceIn(LauncherPrefs.GRID_COLS_RANGE)
                val rows = prefs.gridRows.coerceIn(LauncherPrefs.GRID_ROWS_RANGE)
                val items = db.loadAllHomeItems()
                if (isFocusSlot) {
                    // Only 1 top widget slot on Focus Page
                    items.filterIsInstance<HomeItem.Widget>().filter { it.isFocusSlot }.forEach {
                        db.deleteHomeItem(it.id)
                    }
                    db.insertHomeItem(
                        HomeItem.Widget(
                            id = 0L,
                            page = 0,
                            cellX = 0,
                            cellY = 0,
                            spanX = cols,
                            spanY = 1,
                            appWidgetId = appWidgetId,
                            provider = provider,
                            isFocusSlot = true
                        )
                    )
                } else {
                    val clampedSpanX = spanX.coerceIn(1, cols)
                    val clampedSpanY = spanY.coerceIn(1, rows)
                    val cell = findFreeBlock(items, page.coerceAtLeast(1), cols, rows, clampedSpanX, clampedSpanY)
                    db.insertHomeItem(
                        HomeItem.Widget(
                            id = 0L,
                            page = cell.first,
                            cellX = cell.second,
                            cellY = cell.third,
                            spanX = clampedSpanX,
                            spanY = clampedSpanY,
                            appWidgetId = appWidgetId,
                            provider = provider,
                            isFocusSlot = false
                        )
                    )
                }
                _homeItems.value = db.loadAllHomeItems()
            }
        }
    }

    fun updateWidgetBinding(itemId: Long, newAppWidgetId: Int) {
        scope.launch {
            synchronized(homeItemsMutationLock) {
                val item = db.loadAllHomeItems().firstOrNull { it.id == itemId } as? HomeItem.Widget ?: return@launch
                db.updateHomeItem(item.copy(appWidgetId = newAppWidgetId))
                _homeItems.value = db.loadAllHomeItems()
            }
        }
    }

    fun resizeWidget(itemId: Long, newSpanX: Int, newSpanY: Int) {
        val current = _homeItems.value.firstOrNull { it.id == itemId }
            ?: db.loadAllHomeItems().firstOrNull { it.id == itemId }
            ?: return
        resizeHomeItemBounds(itemId, current.cellX, current.cellY, newSpanX, newSpanY)
    }

    fun upsertNeuralExtension(
        ext: NeuralExtension,
        placeOnDesktopPage: Int? = null
    ) {
        scope.launch {
            synchronized(homeItemsMutationLock) {
                db.upsertNeuralExtension(ext)
                if (placeOnDesktopPage != null && ext.kind == ExtensionKind.MICRO_WIDGET) {
                    val prefs = _prefs.value
                    val cols = prefs.gridCols.coerceIn(LauncherPrefs.GRID_COLS_RANGE)
                    val rows = prefs.gridRows.coerceIn(LauncherPrefs.GRID_ROWS_RANGE)
                    val items = db.loadAllHomeItems()
                    val alreadyOnGrid = items.any { it is HomeItem.NeuralWidget && it.extensionId == ext.id }
                    if (!alreadyOnGrid) {
                        val spanX = cols.coerceAtLeast(2)
                        val spanY = 1
                        val cell = findFreeBlock(items, placeOnDesktopPage.coerceAtLeast(1), cols, rows, spanX, spanY)
                        db.insertHomeItem(
                            HomeItem.NeuralWidget(
                                id = 0L,
                                page = cell.first,
                                cellX = cell.second,
                                cellY = cell.third,
                                spanX = spanX,
                                spanY = spanY,
                                extensionId = ext.id
                            )
                        )
                    }
                }
                _neuralExtensions.value = db.loadAllNeuralExtensions()
                _homeItems.value = db.loadAllHomeItems()
            }
        }
    }

    fun addNeuralWidgetToDesktop(extensionId: String, preferredPage: Int = 1) {
        scope.launch {
            synchronized(homeItemsMutationLock) {
                val prefs = _prefs.value
                val cols = prefs.gridCols.coerceIn(LauncherPrefs.GRID_COLS_RANGE)
                val rows = prefs.gridRows.coerceIn(LauncherPrefs.GRID_ROWS_RANGE)
                val items = db.loadAllHomeItems()
                val spanX = cols.coerceAtLeast(2)
                val cell = findFreeBlock(items, preferredPage.coerceAtLeast(1), cols, rows, spanX, 1)
                db.insertHomeItem(
                    HomeItem.NeuralWidget(
                        id = 0L,
                        page = cell.first,
                        cellX = cell.second,
                        cellY = cell.third,
                        spanX = spanX,
                        spanY = 1,
                        extensionId = extensionId
                    )
                )
                _homeItems.value = db.loadAllHomeItems()
            }
        }
    }

    fun toggleNeuralExtension(id: String, enabled: Boolean) {
        scope.launch {
            val current = db.loadAllNeuralExtensions().firstOrNull { it.id == id } ?: return@launch
            db.upsertNeuralExtension(current.copy(enabled = enabled))
            _neuralExtensions.value = db.loadAllNeuralExtensions()
        }
    }

    fun setNeuralPinnedToFocus(id: String, pinned: Boolean) {
        scope.launch {
            val current = db.loadAllNeuralExtensions().firstOrNull { it.id == id } ?: return@launch
            db.upsertNeuralExtension(current.copy(pinnedToFocus = pinned, enabled = if (pinned) true else current.enabled))
            _neuralExtensions.value = db.loadAllNeuralExtensions()
        }
    }

    fun updateNeuralExtensionState(id: String, newStateJson: String) {
        scope.launch {
            val current = db.loadAllNeuralExtensions().firstOrNull { it.id == id } ?: return@launch
            db.upsertNeuralExtension(current.copy(stateJson = newStateJson))
            _neuralExtensions.value = db.loadAllNeuralExtensions()
        }
    }

    fun deleteNeuralExtension(id: String) {
        scope.launch {
            synchronized(homeItemsMutationLock) {
                db.deleteNeuralExtension(id)
                _neuralExtensions.value = db.loadAllNeuralExtensions()
                _homeItems.value = db.loadAllHomeItems()
            }
        }
    }

    fun applyThemeBlueprint(ext: NeuralExtension) {
        val obj = runCatching { JsonCodec.parse(ext.configJson) as? JsonValue.Obj }.getOrNull() ?: return
        val newMat = obj.str("surfaceMaterial")?.let { runCatching { SurfaceMaterial.valueOf(it) }.getOrNull() }
        val newClock = obj.str("clockStyle")?.let { runCatching { ClockStyle.valueOf(it) }.getOrNull() }
        val hex = LauncherPrefs.normalizeHexOrNull(obj.str("customAccentHex") ?: ext.accentHex)
        val cornerChanged = obj.int("iconCornerPercent") != null
        if (cornerChanged) iconCache.clearAll()
        updatePrefs { cur ->
            val resolvedMat = newMat ?: cur.surfaceMaterial
            cur.copy(
                customAccentHex = hex ?: cur.customAccentHex,
                surfaceMaterial = resolvedMat,
                wallpaperMode = if (resolvedMat == SurfaceMaterial.PURE_VOID_OLED) WallpaperMode.TRUE_OLED_BLACK else WallpaperMode.DIMMED_WALLPAPER,
                clockStyle = newClock ?: cur.clockStyle,
                clockScalePercent = obj.int("clockScalePercent")?.coerceIn(75, 135) ?: cur.clockScalePercent,
                iconCornerPercent = obj.int("iconCornerPercent")?.coerceIn(8, 50) ?: cur.iconCornerPercent,
                iconScalePercent = obj.int("iconScalePercent")?.coerceIn(75, 130) ?: cur.iconScalePercent,
                glassBlurRadius = obj.int("glassBlurRadius")?.coerceIn(0, 40) ?: cur.glassBlurRadius,
                wallpaperDimPercent = obj.int("wallpaperDimPercent")?.coerceIn(0, 90) ?: cur.wallpaperDimPercent,
                dockRadiusDp = obj.int("dockRadiusDp")?.coerceIn(10, 38) ?: cur.dockRadiusDp,
                fontScalePercent = obj.int("fontScalePercent")?.coerceIn(80, 125) ?: cur.fontScalePercent,
                boldLabels = obj.bool("boldLabels") ?: cur.boldLabels,
                showHomeLabels = obj.bool("showHomeLabels") ?: cur.showHomeLabels
            )
        }
    }

    fun evaluateAutomationRules(batteryPct: Int, isCharging: Boolean, currentHour: Int) {
        if (!_prefs.value.autoRulesEnabled) return
        val rules = _neuralExtensions.value.filter { it.enabled && it.kind == ExtensionKind.AUTOMATION_RULE }
        for (rule in rules) {
            val obj = runCatching { JsonCodec.parse(rule.configJson) as? JsonValue.Obj }.getOrNull() ?: continue
            val active = when (obj.str("triggerType")) {
                "BATTERY_BELOW" -> batteryPct in 1..(obj.int("batteryThreshold") ?: 20) && !isCharging
                "CHARGING_CONNECTED" -> isCharging
                "TIME_WINDOW" -> {
                    val startH = obj.int("startHour") ?: 23
                    val endH = obj.int("endHour") ?: 7
                    if (startH <= endH) currentHour in startH until endH
                    else currentHour >= startH || currentHour < endH
                }
                else -> false
            }
            val wasActive = triggeredRulesState[rule.id] ?: false
            triggeredRulesState[rule.id] = active
            if (active && !wasActive) {
                val mat = obj.str("surfaceMaterial")?.let { runCatching { SurfaceMaterial.valueOf(it) }.getOrNull() }
                val perf = obj.str("perfMode")?.let { runCatching { PerfMode.valueOf(it) }.getOrNull() }
                val clock = obj.str("clockStyle")?.let { runCatching { ClockStyle.valueOf(it) }.getOrNull() }
                val hex = LauncherPrefs.normalizeHexOrNull(obj.str("customAccentHex"))
                val zen = obj.bool("enableZen")
                updatePrefs { cur ->
                    val resolvedMat = mat ?: cur.surfaceMaterial
                    cur.copy(
                        zenModeActive = zen ?: cur.zenModeActive,
                        surfaceMaterial = resolvedMat,
                        wallpaperMode = if (resolvedMat == SurfaceMaterial.PURE_VOID_OLED) WallpaperMode.TRUE_OLED_BLACK else WallpaperMode.DIMMED_WALLPAPER,
                        perfMode = perf ?: cur.perfMode,
                        clockStyle = clock ?: cur.clockStyle,
                        customAccentHex = hex ?: cur.customAccentHex
                    )
                }
            }
        }
    }

    fun buildBackupPayload(): BackupPayload = BackupPayload(
        schemaVersion = 6,
        prefs = _prefs.value,
        overrides = db.loadAllOverrides().values.toList(),
        homeItems = db.loadAllHomeItems(),
        neuralExtensions = db.loadAllNeuralExtensions(),
        appTags = synchronized(tagsDbLock) { db.loadAllTags() }
    )

    fun restoreFromBackupPayload(payload: BackupPayload) {
        prefsStore.save(payload.prefs)
        _prefs.value = prefsStore.load()
        synchronized(homeItemsMutationLock) {
            synchronized(tagsDbLock) {
                db.replaceAllFromBackup(
                    overrides = payload.overrides,
                    items = payload.homeItems,
                    neuralExtensions = payload.neuralExtensions,
                    appTags = payload.appTags,
                    replaceAppTags = payload.schemaVersion >= 5 || payload.appTags.isNotEmpty()
                )
                val refreshedTags = db.loadAllTags()
                synchronized(tagsLock) { _appTags.value = refreshedTags }
            }
        }
        prefsStore.markSeeded()
        if (payload.neuralExtensions.isNotEmpty()) prefsStore.markNeuralSeeded()
        iconCache.clearAll()
        refreshTelemetryAndTuning()
        reloadAllAsync()
    }

    private fun loadAppsBlocking(): List<AppEntry> {
        val overrides = db.loadAllOverrides()
        val profiles = runCatching { userManager.userProfiles }.getOrDefault(listOf(Process.myUserHandle()))
        val entries = ArrayList<AppEntry>(96)
        val selfPkg = appContext.packageName

        for (profile in profiles) {
            val serial = userManager.getSerialNumberForUser(profile)
            val activities: List<LauncherActivityInfo> = runCatching {
                launcherApps.getActivityList(null, profile)
            }.getOrDefault(emptyList())

            for (info in activities) {
                val pkg = info.componentName.packageName
                if (pkg == selfPkg) continue
                val key = ComponentKey(pkg, info.componentName.className, serial)
                val override = overrides[key]
                val label = info.label?.toString()?.takeIf { it.isNotBlank() } ?: pkg
                val verCode = runCatching {
                    val pi = appContext.packageManager.getPackageInfo(pkg, 0)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pi.longVersionCode
                    else @Suppress("DEPRECATION") pi.versionCode.toLong()
                }.getOrDefault(0L)

                val category = com.blacklauncher.app.model.AppCategoryClassifier.classify(
                    pkg,
                    info.applicationInfo.category
                )
                val notif = notificationSummaries[pkg]
                entries.add(
                    AppEntry(
                        key = key,
                        label = label,
                        customLabel = override?.customLabel,
                        isHidden = override?.isHidden ?: false,
                        isFavorite = override?.isFavorite ?: false,
                        favoriteRank = override?.favoriteRank ?: 0,
                        launchCount = override?.launchCount ?: 0,
                        hasNotification = (notif?.count ?: 0) > 0,
                        notificationCount = notif?.count ?: 0,
                        notificationPreview = notif?.previewLine,
                        versionCode = verCode,
                        category = category,
                        focusBucket = override?.focusProfile ?: AppFocusBucket.ANY
                    )
                )
            }
        }
        entries.sortBy { it.sortKey }
        return entries
    }

    private fun seedInitialWorkspace(installed: List<AppEntry>) {
        val pm = appContext.packageManager
        fun resolvePkg(intent: Intent): String? = runCatching {
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        }.getOrNull()

        val preferredPackages = linkedSetOf<String>()
        listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            Intent(Settings.ACTION_SETTINGS),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR)
        ).forEach { intent ->
            resolvePkg(intent)?.let { pkg ->
                if (pkg != "android" && pkg != appContext.packageName) preferredPackages.add(pkg)
            }
        }

        val picked = ArrayList<AppEntry>()
        for (pkg in preferredPackages) {
            installed.firstOrNull { it.key.packageName == pkg && it.key.userSerial == 0L }?.let {
                if (picked.none { p -> p.key == it.key }) picked.add(it)
            }
        }
        for (app in installed) {
            if (picked.size >= 8) break
            if (picked.none { it.key == app.key }) picked.add(app)
        }

        // Seed up to 6 Focus Favorites
        picked.take(6).forEachIndexed { idx, app ->
            db.upsertOverride(
                AppOverrideRecord(
                    key = app.key,
                    customLabel = null,
                    isHidden = false,
                    isFavorite = true,
                    favoriteRank = idx + 1,
                    launchCount = 0
                )
            )
        }

        // Seed 4–5 Bottom Dock shortcuts
        picked.take(5).forEachIndexed { idx, app ->
            db.insertHomeItem(
                HomeItem.AppShortcut(
                    id = 0L,
                    page = 0,
                    cellX = idx,
                    cellY = 0,
                    isDock = true,
                    key = app.key
                )
            )
        }

        // Seed Page 1 (Classic Grid) with 4 clean starter apps so hybrid swiping feels alive immediately
        val page1Starter = installed.filter { app -> picked.take(4).none { it.key == app.key } }.take(4)
            .ifEmpty { picked.take(4) }
        page1Starter.forEachIndexed { idx, app ->
            db.insertHomeItem(
                HomeItem.AppShortcut(
                    id = 0L,
                    page = 1,
                    cellX = idx % 4,
                    cellY = idx / 4,
                    isDock = false,
                    key = app.key
                )
            )
        }
    }

    private fun findFirstFreeCell(
        items: List<HomeItem>,
        startPage: Int,
        cols: Int,
        rows: Int
    ): Triple<Int, Int, Int> = findFreeBlock(items, startPage, cols, rows, 1, 1)

    private fun findFreeBlock(
        items: List<HomeItem>,
        startPage: Int,
        cols: Int,
        rows: Int,
        spanX: Int,
        spanY: Int
    ): Triple<Int, Int, Int> = GridCollisionHelper.findFirstFreeBlock(
        items = items,
        startPage = startPage,
        cols = cols,
        rows = rows,
        spanX = spanX,
        spanY = spanY
    )

    companion object {
        @Volatile
        private var instance: LauncherRepository? = null

        fun get(context: Context): LauncherRepository =
            instance ?: synchronized(this) {
                instance ?: LauncherRepository(context.applicationContext).also { instance = it }
            }
    }
}
