package com.blacklauncher.app.data

import com.blacklauncher.app.model.AccentTheme
import com.blacklauncher.app.model.ClockStyle
import com.blacklauncher.app.model.ComponentKey
import com.blacklauncher.app.model.DoubleTapAction
import com.blacklauncher.app.model.FocusStyle
import com.blacklauncher.app.model.HomeItem
import com.blacklauncher.app.model.HomeKeyAction
import com.blacklauncher.app.model.HomeMode
import com.blacklauncher.app.model.IconShape
import com.blacklauncher.app.model.IconStyle
import com.blacklauncher.app.model.LauncherPrefs
import com.blacklauncher.app.model.PerfMode
import com.blacklauncher.app.model.SurfaceMaterial
import com.blacklauncher.app.model.SwipeDownAction
import com.blacklauncher.app.model.WallpaperMode
import com.blacklauncher.app.model.WindowAnimStyle
import com.blacklauncher.app.neural.ExtensionKind
import com.blacklauncher.app.neural.NeuralExtension
import com.blacklauncher.app.util.JsonCodec
import com.blacklauncher.app.util.JsonValue

data class AppOverrideRecord(
    val key: ComponentKey,
    val customLabel: String?,
    val isHidden: Boolean,
    val isFavorite: Boolean,
    val favoriteRank: Int,
    val launchCount: Int
)

data class BackupPayload(
    val schemaVersion: Int = 5,
    val prefs: LauncherPrefs,
    val overrides: List<AppOverrideRecord>,
    val homeItems: List<HomeItem>,
    val neuralExtensions: List<NeuralExtension> = emptyList(),
    val appTags: Map<String, Set<String>> = emptyMap()
)

object BackupSerializer {

    fun toJson(payload: BackupPayload): String {
        val prefsObj = JsonValue.Obj(
            linkedMapOf(
                "homeMode" to JsonValue.Str(payload.prefs.homeMode.name),
                "focusStyle" to JsonValue.Str(payload.prefs.focusStyle.name),
                "gridCols" to JsonValue.Num(payload.prefs.gridCols.toDouble()),
                "gridRows" to JsonValue.Num(payload.prefs.gridRows.toDouble()),
                "surfaceMaterial" to JsonValue.Str(payload.prefs.surfaceMaterial.name),
                "wallpaperMode" to JsonValue.Str(payload.prefs.wallpaperMode.name),
                "wallpaperDimPercent" to JsonValue.Num(payload.prefs.wallpaperDimPercent.toDouble()),
                "glassBlurRadius" to JsonValue.Num(payload.prefs.glassBlurRadius.toDouble()),
                "clockStyle" to JsonValue.Str(payload.prefs.clockStyle.name),
                "clockScalePercent" to JsonValue.Num(payload.prefs.clockScalePercent.toDouble()),
                "iconStyle" to JsonValue.Str(payload.prefs.iconStyle.name),
                "iconPackPackage" to (payload.prefs.iconPackPackage?.let { JsonValue.Str(it) } ?: JsonValue.Null),
                "iconShape" to JsonValue.Str(payload.prefs.iconShape.name),
                "iconScalePercent" to JsonValue.Num(payload.prefs.iconScalePercent.toDouble()),
                "iconCornerPercent" to JsonValue.Num(payload.prefs.iconCornerPercent.toDouble()),
                "showHomeLabels" to JsonValue.Bool(payload.prefs.showHomeLabels),
                "showDockLabels" to JsonValue.Bool(payload.prefs.showDockLabels),
                "dockSlotCount" to JsonValue.Num(payload.prefs.dockSlotCount.toDouble()),
                "liquidTouchRipple" to JsonValue.Bool(payload.prefs.liquidTouchRipple),
                "numberedBadges" to JsonValue.Bool(payload.prefs.numberedBadges),
                "perfMode" to JsonValue.Str(payload.prefs.perfMode.name),
                "windowAnimStyle" to JsonValue.Str(payload.prefs.windowAnimStyle.name),
                "accentTheme" to JsonValue.Str(payload.prefs.accentTheme.name),
                "customAccentHex" to (payload.prefs.customAccentHex?.let { JsonValue.Str(it) } ?: JsonValue.Null),
                "fontScalePercent" to JsonValue.Num(payload.prefs.fontScalePercent.toDouble()),
                "boldLabels" to JsonValue.Bool(payload.prefs.boldLabels),
                "gridPaddingDp" to JsonValue.Num(payload.prefs.gridPaddingDp.toDouble()),
                "dockRadiusDp" to JsonValue.Num(payload.prefs.dockRadiusDp.toDouble()),
                "dockOpacityPercent" to JsonValue.Num(payload.prefs.dockOpacityPercent.toDouble()),
                "cardStrokeAlphaPercent" to JsonValue.Num(payload.prefs.cardStrokeAlphaPercent.toDouble()),
                "swipeDownAction" to JsonValue.Str(payload.prefs.swipeDownAction.name),
                "doubleTapLock" to JsonValue.Bool(payload.prefs.doubleTapLock),
                "doubleTapAction" to JsonValue.Str(payload.prefs.doubleTapAction.name),
                "homeKeyAction" to JsonValue.Str(payload.prefs.homeKeyAction.name),
                "hapticFeedback" to JsonValue.Bool(payload.prefs.hapticFeedback),
                "autoRulesEnabled" to JsonValue.Bool(payload.prefs.autoRulesEnabled),
                "desktopLocked" to JsonValue.Bool(payload.prefs.desktopLocked),
                "zenModeActive" to JsonValue.Bool(payload.prefs.zenModeActive),
                "showClockHeader" to JsonValue.Bool(payload.prefs.showClockHeader),
                "showStealthCapsule" to JsonValue.Bool(payload.prefs.showStealthCapsule),
                "showQuickNote" to JsonValue.Bool(payload.prefs.showQuickNote),
                "quickNoteText" to JsonValue.Str(payload.prefs.quickNoteText),
                "showMediaBar" to JsonValue.Bool(payload.prefs.showMediaBar),
                "showFocusSearch" to JsonValue.Bool(payload.prefs.showFocusSearch),
                "showDock" to JsonValue.Bool(payload.prefs.showDock),
                "drawerGridMode" to JsonValue.Bool(payload.prefs.drawerGridMode),
                "autoKeyboardInDrawer" to JsonValue.Bool(payload.prefs.autoKeyboardInDrawer),
                "allowRotation" to JsonValue.Bool(payload.prefs.allowRotation),
                "extraDesktopPages" to JsonValue.Num(payload.prefs.extraDesktopPages.toDouble()),
                "adaptiveWallpaperAccent" to JsonValue.Bool(payload.prefs.adaptiveWallpaperAccent),
                "inlineFocusNotifications" to JsonValue.Bool(payload.prefs.inlineFocusNotifications),
                "springMicroPress" to JsonValue.Bool(payload.prefs.springMicroPress),
                "staggeredEntrances" to JsonValue.Bool(payload.prefs.staggeredEntrances),
                "waveAlphabetRail" to JsonValue.Bool(payload.prefs.waveAlphabetRail),
                "widgetStackEnabled" to JsonValue.Bool(payload.prefs.widgetStackEnabled),
                "quickScratchpadNote" to JsonValue.Str(payload.prefs.quickScratchpadNote)
            )
        )

        val overridesArr = JsonValue.Arr(
            payload.overrides.map { o ->
                JsonValue.Obj(
                    linkedMapOf(
                        "key" to JsonValue.Str(o.key.flatten()),
                        "customLabel" to (o.customLabel?.let { JsonValue.Str(it) } ?: JsonValue.Null),
                        "isHidden" to JsonValue.Bool(o.isHidden),
                        "isFavorite" to JsonValue.Bool(o.isFavorite),
                        "favoriteRank" to JsonValue.Num(o.favoriteRank.toDouble()),
                        "launchCount" to JsonValue.Num(o.launchCount.toDouble())
                    )
                )
            }
        )

        val itemsArr = JsonValue.Arr(
            payload.homeItems.map { item ->
                when (item) {
                    is HomeItem.AppShortcut -> JsonValue.Obj(
                        linkedMapOf(
                            "type" to JsonValue.Str("APP"),
                            "page" to JsonValue.Num(item.page.toDouble()),
                            "cellX" to JsonValue.Num(item.cellX.toDouble()),
                            "cellY" to JsonValue.Num(item.cellY.toDouble()),
                            "isDock" to JsonValue.Bool(item.isDock),
                            "key" to JsonValue.Str(item.key.flatten()),
                            "customTitle" to (item.customTitle?.let { JsonValue.Str(it) } ?: JsonValue.Null)
                        )
                    )
                    is HomeItem.PinnedShortcut -> JsonValue.Obj(
                        linkedMapOf(
                            "type" to JsonValue.Str("SHORTCUT"),
                            "page" to JsonValue.Num(item.page.toDouble()),
                            "cellX" to JsonValue.Num(item.cellX.toDouble()),
                            "cellY" to JsonValue.Num(item.cellY.toDouble()),
                            "isDock" to JsonValue.Bool(item.isDock),
                            "packageName" to JsonValue.Str(item.packageName),
                            "shortcutId" to JsonValue.Str(item.shortcutId),
                            "label" to JsonValue.Str(item.label)
                        )
                    )
                    is HomeItem.Folder -> JsonValue.Obj(
                        linkedMapOf(
                            "type" to JsonValue.Str("FOLDER"),
                            "page" to JsonValue.Num(item.page.toDouble()),
                            "cellX" to JsonValue.Num(item.cellX.toDouble()),
                            "cellY" to JsonValue.Num(item.cellY.toDouble()),
                            "isDock" to JsonValue.Bool(item.isDock),
                            "title" to JsonValue.Str(item.title),
                            "members" to JsonValue.Arr(item.members.map { JsonValue.Str(it.flatten()) }),
                            "isCoverFolder" to JsonValue.Bool(item.isCoverFolder)
                        )
                    )
                    is HomeItem.Widget -> JsonValue.Obj(
                        linkedMapOf(
                            "type" to JsonValue.Str("WIDGET"),
                            "page" to JsonValue.Num(item.page.toDouble()),
                            "cellX" to JsonValue.Num(item.cellX.toDouble()),
                            "cellY" to JsonValue.Num(item.cellY.toDouble()),
                            "spanX" to JsonValue.Num(item.spanX.toDouble()),
                            "spanY" to JsonValue.Num(item.spanY.toDouble()),
                            "provider" to JsonValue.Str(item.provider),
                            "isFocusSlot" to JsonValue.Bool(item.isFocusSlot)
                        )
                    )
                    is HomeItem.NeuralWidget -> JsonValue.Obj(
                        linkedMapOf(
                            "type" to JsonValue.Str("NEURAL_WIDGET"),
                            "page" to JsonValue.Num(item.page.toDouble()),
                            "cellX" to JsonValue.Num(item.cellX.toDouble()),
                            "cellY" to JsonValue.Num(item.cellY.toDouble()),
                            "spanX" to JsonValue.Num(item.spanX.toDouble()),
                            "spanY" to JsonValue.Num(item.spanY.toDouble()),
                            "extensionId" to JsonValue.Str(item.extensionId)
                        )
                    )
                }
            }
        )

        val neuralArr = JsonValue.Arr(
            payload.neuralExtensions.map { ext ->
                JsonValue.Obj(
                    linkedMapOf(
                        "id" to JsonValue.Str(ext.id),
                        "title" to JsonValue.Str(ext.title),
                        "subtitle" to JsonValue.Str(ext.subtitle),
                        "kind" to JsonValue.Str(ext.kind.name),
                        "enabled" to JsonValue.Bool(ext.enabled),
                        "pinnedToFocus" to JsonValue.Bool(ext.pinnedToFocus),
                        "accentHex" to (ext.accentHex?.let { JsonValue.Str(it) } ?: JsonValue.Null),
                        "configJson" to JsonValue.Str(ext.configJson),
                        "stateJson" to JsonValue.Str(ext.stateJson)
                    )
                )
            }
        )

        val appTagsObj = JsonValue.Obj(
            LinkedHashMap<String, JsonValue>().apply {
                for ((rawKey, tags) in payload.appTags.toSortedMap()) {
                    val normalizedKey = ComponentKey.parse(rawKey)?.componentShortKey() ?: rawKey.trim()
                    if (normalizedKey.isEmpty()) continue
                    val sortedTags = tags.mapNotNull { LauncherDatabase.normalizeTag(it) }.distinct().sorted()
                    if (sortedTags.isNotEmpty()) {
                        put(normalizedKey, JsonValue.Arr(sortedTags.map { JsonValue.Str(it) }))
                    }
                }
            }
        )

        val root = JsonValue.Obj(
            linkedMapOf(
                "schemaVersion" to JsonValue.Num(payload.schemaVersion.toDouble()),
                "app" to JsonValue.Str("BlackLauncher"),
                "prefs" to prefsObj,
                "overrides" to overridesArr,
                "homeItems" to itemsArr,
                "neuralExtensions" to neuralArr,
                "appTags" to appTagsObj
            )
        )
        return JsonCodec.stringify(root, pretty = true)
    }

    fun fromJson(json: String, existingPrefs: LauncherPrefs = LauncherPrefs()): BackupPayload {
        val root = JsonCodec.parse(json) as? JsonValue.Obj
            ?: throw IllegalArgumentException("Backup root must be a JSON object")
        val version = root.int("schemaVersion") ?: 1

        val pObj = root.obj("prefs")
        val prefs = if (pObj != null) {
            val wallMode = enumOr(pObj.str("wallpaperMode"), existingPrefs.wallpaperMode)
            val fallbackMat = if (wallMode == WallpaperMode.DIMMED_WALLPAPER) {
                SurfaceMaterial.SMOKED_GLASS
            } else {
                existingPrefs.surfaceMaterial
            }
            LauncherPrefs(
                homeMode = enumOr(pObj.str("homeMode"), existingPrefs.homeMode),
                focusStyle = enumOr(pObj.str("focusStyle"), existingPrefs.focusStyle),
                gridCols = (pObj.int("gridCols") ?: existingPrefs.gridCols).coerceIn(4, 5),
                gridRows = (pObj.int("gridRows") ?: existingPrefs.gridRows).coerceIn(5, 6),
                surfaceMaterial = enumOr(pObj.str("surfaceMaterial"), fallbackMat),
                wallpaperMode = wallMode,
                wallpaperDimPercent = (pObj.int("wallpaperDimPercent") ?: existingPrefs.wallpaperDimPercent).coerceIn(0, 90),
                glassBlurRadius = (pObj.int("glassBlurRadius") ?: existingPrefs.glassBlurRadius).coerceIn(0, 40),
                clockStyle = enumOr(pObj.str("clockStyle"), existingPrefs.clockStyle),
                clockScalePercent = (pObj.int("clockScalePercent") ?: existingPrefs.clockScalePercent).coerceIn(75, 135),
                iconStyle = enumOr(pObj.str("iconStyle"), existingPrefs.iconStyle),
                iconPackPackage = pObj.str("iconPackPackage"),
                iconShape = enumOr(pObj.str("iconShape"), existingPrefs.iconShape),
                iconScalePercent = (pObj.int("iconScalePercent") ?: existingPrefs.iconScalePercent).coerceIn(75, 130),
                iconCornerPercent = (pObj.int("iconCornerPercent") ?: existingPrefs.iconCornerPercent).coerceIn(8, 50),
                showHomeLabels = pObj.bool("showHomeLabels") ?: existingPrefs.showHomeLabels,
                showDockLabels = pObj.bool("showDockLabels") ?: existingPrefs.showDockLabels,
                dockSlotCount = (pObj.int("dockSlotCount") ?: existingPrefs.dockSlotCount).coerceIn(4, 6),
                liquidTouchRipple = pObj.bool("liquidTouchRipple") ?: existingPrefs.liquidTouchRipple,
                numberedBadges = pObj.bool("numberedBadges") ?: existingPrefs.numberedBadges,
                perfMode = enumOr(pObj.str("perfMode"), existingPrefs.perfMode),
                windowAnimStyle = enumOr(pObj.str("windowAnimStyle"), existingPrefs.windowAnimStyle),
                accentTheme = enumOr(pObj.str("accentTheme"), existingPrefs.accentTheme),
                customAccentHex = LauncherPrefs.normalizeHexOrNull(pObj.str("customAccentHex")),
                fontScalePercent = (pObj.int("fontScalePercent") ?: existingPrefs.fontScalePercent).coerceIn(80, 125),
                boldLabels = pObj.bool("boldLabels") ?: existingPrefs.boldLabels,
                gridPaddingDp = (pObj.int("gridPaddingDp") ?: existingPrefs.gridPaddingDp).coerceIn(4, 28),
                dockRadiusDp = (pObj.int("dockRadiusDp") ?: existingPrefs.dockRadiusDp).coerceIn(10, 38),
                dockOpacityPercent = (pObj.int("dockOpacityPercent") ?: existingPrefs.dockOpacityPercent).coerceIn(35, 100),
                cardStrokeAlphaPercent = (pObj.int("cardStrokeAlphaPercent") ?: existingPrefs.cardStrokeAlphaPercent).coerceIn(0, 100),
                swipeDownAction = enumOr(pObj.str("swipeDownAction"), existingPrefs.swipeDownAction),
                doubleTapLock = pObj.bool("doubleTapLock") ?: existingPrefs.doubleTapLock,
                doubleTapAction = enumOr(pObj.str("doubleTapAction"), existingPrefs.doubleTapAction),
                homeKeyAction = enumOr(pObj.str("homeKeyAction"), existingPrefs.homeKeyAction),
                hapticFeedback = pObj.bool("hapticFeedback") ?: existingPrefs.hapticFeedback,
                autoRulesEnabled = pObj.bool("autoRulesEnabled") ?: existingPrefs.autoRulesEnabled,
                desktopLocked = pObj.bool("desktopLocked") ?: existingPrefs.desktopLocked,
                zenModeActive = pObj.bool("zenModeActive") ?: existingPrefs.zenModeActive,
                showClockHeader = pObj.bool("showClockHeader") ?: existingPrefs.showClockHeader,
                showStealthCapsule = pObj.bool("showStealthCapsule") ?: existingPrefs.showStealthCapsule,
                showQuickNote = pObj.bool("showQuickNote") ?: existingPrefs.showQuickNote,
                quickNoteText = pObj.str("quickNoteText") ?: existingPrefs.quickNoteText,
                showMediaBar = pObj.bool("showMediaBar") ?: existingPrefs.showMediaBar,
                showFocusSearch = pObj.bool("showFocusSearch") ?: existingPrefs.showFocusSearch,
                showDock = pObj.bool("showDock") ?: existingPrefs.showDock,
                drawerGridMode = pObj.bool("drawerGridMode") ?: existingPrefs.drawerGridMode,
                autoKeyboardInDrawer = pObj.bool("autoKeyboardInDrawer") ?: existingPrefs.autoKeyboardInDrawer,
                allowRotation = pObj.bool("allowRotation") ?: existingPrefs.allowRotation,
                extraDesktopPages = (pObj.int("extraDesktopPages") ?: existingPrefs.extraDesktopPages).coerceIn(0, 6),
                defaultBannerDismissed = existingPrefs.defaultBannerDismissed,
                vaultPinSalt = existingPrefs.vaultPinSalt,
                vaultPinHash = existingPrefs.vaultPinHash,
                adaptiveWallpaperAccent = pObj.bool("adaptiveWallpaperAccent") ?: existingPrefs.adaptiveWallpaperAccent,
                inlineFocusNotifications = pObj.bool("inlineFocusNotifications") ?: existingPrefs.inlineFocusNotifications,
                springMicroPress = pObj.bool("springMicroPress") ?: existingPrefs.springMicroPress,
                staggeredEntrances = pObj.bool("staggeredEntrances") ?: existingPrefs.staggeredEntrances,
                waveAlphabetRail = pObj.bool("waveAlphabetRail") ?: existingPrefs.waveAlphabetRail,
                widgetStackEnabled = pObj.bool("widgetStackEnabled") ?: existingPrefs.widgetStackEnabled,
                quickScratchpadNote = pObj.str("quickScratchpadNote")
                    ?: pObj.str("quickNoteText")
                    ?: existingPrefs.quickScratchpadNote
            )
        } else {
            existingPrefs
        }

        val overrides = root.arr("overrides")?.items?.mapNotNull { elem ->
            val obj = elem as? JsonValue.Obj ?: return@mapNotNull null
            val key = obj.str("key")?.let { ComponentKey.parse(it) } ?: return@mapNotNull null
            AppOverrideRecord(
                key = key,
                customLabel = obj.str("customLabel"),
                isHidden = obj.bool("isHidden") ?: false,
                isFavorite = obj.bool("isFavorite") ?: false,
                favoriteRank = obj.int("favoriteRank") ?: 0,
                launchCount = obj.int("launchCount") ?: 0
            )
        }.orEmpty()

        var nextTempId = 1L
        val items = root.arr("homeItems")?.items?.mapNotNull { elem ->
            val obj = elem as? JsonValue.Obj ?: return@mapNotNull null
            when (obj.str("type")) {
                "APP" -> {
                    val key = obj.str("key")?.let { ComponentKey.parse(it) } ?: return@mapNotNull null
                    HomeItem.AppShortcut(
                        id = nextTempId++,
                        page = obj.int("page") ?: 1,
                        cellX = obj.int("cellX") ?: 0,
                        cellY = obj.int("cellY") ?: 0,
                        isDock = obj.bool("isDock") ?: false,
                        key = key,
                        customTitle = obj.str("customTitle")
                    )
                }
                "SHORTCUT" -> {
                    val pkg = obj.str("packageName") ?: return@mapNotNull null
                    val sid = obj.str("shortcutId") ?: return@mapNotNull null
                    HomeItem.PinnedShortcut(
                        id = nextTempId++,
                        page = obj.int("page") ?: 1,
                        cellX = obj.int("cellX") ?: 0,
                        cellY = obj.int("cellY") ?: 0,
                        isDock = obj.bool("isDock") ?: false,
                        packageName = pkg,
                        shortcutId = sid,
                        label = obj.str("label")?.takeIf { it.isNotBlank() } ?: "Ярлык"
                    )
                }
                "FOLDER" -> {
                    val members = obj.arr("members")?.items?.mapNotNull {
                        (it as? JsonValue.Str)?.value?.let { raw -> ComponentKey.parse(raw) }
                    }.orEmpty()
                    HomeItem.Folder(
                        id = nextTempId++,
                        page = obj.int("page") ?: 1,
                        cellX = obj.int("cellX") ?: 0,
                        cellY = obj.int("cellY") ?: 0,
                        isDock = obj.bool("isDock") ?: false,
                        title = obj.str("title")?.takeIf { it.isNotBlank() } ?: "Папка",
                        members = members,
                        isCoverFolder = obj.bool("isCoverFolder") ?: false
                    )
                }
                "WIDGET" -> {
                    val provider = obj.str("provider") ?: return@mapNotNull null
                    HomeItem.Widget(
                        id = nextTempId++,
                        page = obj.int("page") ?: 1,
                        cellX = obj.int("cellX") ?: 0,
                        cellY = obj.int("cellY") ?: 0,
                        spanX = (obj.int("spanX") ?: 2).coerceIn(1, 5),
                        spanY = (obj.int("spanY") ?: 2).coerceIn(1, 6),
                        appWidgetId = HomeItem.Widget.UNBOUND_WIDGET_ID,
                        provider = provider,
                        isFocusSlot = obj.bool("isFocusSlot") ?: false
                    )
                }
                "NEURAL_WIDGET" -> {
                    val extId = obj.str("extensionId") ?: return@mapNotNull null
                    HomeItem.NeuralWidget(
                        id = nextTempId++,
                        page = obj.int("page") ?: 1,
                        cellX = obj.int("cellX") ?: 0,
                        cellY = obj.int("cellY") ?: 0,
                        spanX = (obj.int("spanX") ?: 4).coerceIn(1, 5),
                        spanY = (obj.int("spanY") ?: 1).coerceIn(1, 6),
                        extensionId = extId
                    )
                }
                else -> null
            }
        }.orEmpty()

        val neuralExts = root.arr("neuralExtensions")?.items?.mapNotNull { elem ->
            val obj = elem as? JsonValue.Obj ?: return@mapNotNull null
            val id = obj.str("id") ?: return@mapNotNull null
            val title = obj.str("title") ?: return@mapNotNull null
            val kind = obj.str("kind")?.let { runCatching { ExtensionKind.valueOf(it) }.getOrNull() } ?: return@mapNotNull null
            val cfg = obj.str("configJson") ?: return@mapNotNull null
            NeuralExtension(
                id = id,
                title = title,
                subtitle = obj.str("subtitle").orEmpty(),
                kind = kind,
                enabled = obj.bool("enabled") ?: true,
                pinnedToFocus = obj.bool("pinnedToFocus") ?: false,
                accentHex = LauncherPrefs.normalizeHexOrNull(obj.str("accentHex")),
                configJson = cfg,
                stateJson = obj.str("stateJson") ?: "{}"
            )
        }.orEmpty()

        val appTags = LinkedHashMap<String, Set<String>>()
        root.obj("appTags")?.entries?.forEach { (rawKey, value) ->
            val parsed = ComponentKey.parse(rawKey) ?: return@forEach
            val arr = value as? JsonValue.Arr ?: return@forEach
            val tagSet = arr.items.mapNotNull { elem ->
                (elem as? JsonValue.Str)?.value?.let { LauncherDatabase.normalizeTag(it) }
            }.toSortedSet()
            if (tagSet.isNotEmpty()) {
                appTags[parsed.componentShortKey()] = tagSet
            }
        }

        return BackupPayload(
            schemaVersion = version,
            prefs = prefs,
            overrides = overrides,
            homeItems = items,
            neuralExtensions = neuralExts,
            appTags = appTags
        )
    }

    private inline fun <reified T : Enum<T>> enumOr(raw: String?, fallback: T): T {
        if (raw.isNullOrEmpty()) return fallback
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
    }
}
