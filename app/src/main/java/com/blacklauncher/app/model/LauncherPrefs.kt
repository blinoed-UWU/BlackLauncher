package com.blacklauncher.app.model

import android.content.Context
import android.content.SharedPreferences

enum class HomeMode { HYBRID, FOCUS_ONLY, CLASSIC_ONLY }
enum class FocusStyle { LIST, GRID }
enum class WallpaperMode { TRUE_OLED_BLACK, DIMMED_WALLPAPER }
enum class IconStyle { ORIGINAL, OLED_DARK_TINT, MONOCHROME, ICON_PACK }
enum class IconShape { SQUIRCLE, CIRCLE, ROUNDED_SQUARE }
enum class PerfMode { AUTO, ULTRA_LIGHT, BALANCED, MAX_SMOOTH }
enum class SwipeDownAction { CONTROL_CENTER, NOTIFICATIONS, SEARCH }

enum class DoubleTapAction(val titleRu: String) {
    LOCK_SCREEN("Блокировка / OLED Blackout"),
    CONTROL_CENTER("Панель управления"),
    NEURAL_STUDIO("ИИ-Студия функций"),
    TOGGLE_ZEN("Переключить Дзен-режим"),
    NONE("Отключено")
}

enum class HomeKeyAction(val titleRu: String) {
    NONE("Ничего (остаться на главном)"),
    OPEN_SEARCH("Открыть быстрый поиск"),
    CONTROL_CENTER("Открыть Панель управления"),
    NEURAL_STUDIO("Открыть ИИ-Студию")
}

enum class SurfaceMaterial(val titleRu: String) {
    PURE_VOID_OLED("Pure Void OLED (#000000)"),
    SMOKED_GLASS("Obsidian Smoked Glass (обои + параллакс)"),
    LIQUID_FROSTED_GLASS("Liquid Frosted Glass (стекло + GPU-блюр)")
}

enum class ClockStyle(val titleRu: String) {
    VOID_STACKED("Void Lockscreen (двухэтажные)"),
    MINIMAL_LIGHT("Minimal Light (тонкие)"),
    TECH_MONO("Tech Monospace (индустриальные)"),
    COMPACT_PILL("Compact Pill (одна строка)")
}

enum class WindowAnimStyle(val titleRu: String) {
    STEALTH_SCALE("Stealth Scale-Up (из иконки)"),
    OBSIDIAN_SLIDE("Obsidian Slide & Fade"),
    FLUID_SPRING("Fluid Spring Zoom (пружина)"),
    INSTANT_ZERO("Instant 0 мс (максимум скорости)")
}

enum class AccentTheme(val titleRu: String, val colorInt: Int) {
    SILVER("Титановый серебристый", 0xFFE4E4E7.toInt()),
    ICE_CYAN("Холодный лёд", 0xFF38BDF8.toInt()),
    EMERALD("Изумрудный импульс", 0xFF34D399.toInt()),
    AMBER("Янтарный монолит", 0xFFF59E0B.toInt()),
    CRIMSON("Рубиновый стелс", 0xFFF43F5E.toInt()),
    VIOLET("Фиолетовое затмение", 0xFFA78BFA.toInt())
}

data class LauncherPrefs(
    val homeMode: HomeMode = HomeMode.HYBRID,
    val focusStyle: FocusStyle = FocusStyle.LIST,
    val gridCols: Int = 4,
    val gridRows: Int = 5,
    val surfaceMaterial: SurfaceMaterial = SurfaceMaterial.PURE_VOID_OLED,
    val wallpaperMode: WallpaperMode = WallpaperMode.TRUE_OLED_BLACK,
    val wallpaperDimPercent: Int = 42,
    val glassBlurRadius: Int = 24,
    val clockStyle: ClockStyle = ClockStyle.VOID_STACKED,
    val clockScalePercent: Int = 100,
    val iconStyle: IconStyle = IconStyle.ORIGINAL,
    val iconPackPackage: String? = null,
    val iconShape: IconShape = IconShape.SQUIRCLE,
    val iconScalePercent: Int = 100,
    val iconCornerPercent: Int = 26,
    val showHomeLabels: Boolean = true,
    val showDockLabels: Boolean = false,
    val dockSlotCount: Int = 5,
    val liquidTouchRipple: Boolean = true,
    val numberedBadges: Boolean = true,
    val perfMode: PerfMode = PerfMode.AUTO,
    val windowAnimStyle: WindowAnimStyle = WindowAnimStyle.STEALTH_SCALE,
    val accentTheme: AccentTheme = AccentTheme.SILVER,
    val customAccentHex: String? = null,
    val fontScalePercent: Int = 100,
    val boldLabels: Boolean = false,
    val gridPaddingDp: Int = 12,
    val dockRadiusDp: Int = 26,
    val dockOpacityPercent: Int = 90,
    val cardStrokeAlphaPercent: Int = 100,
    val swipeDownAction: SwipeDownAction = SwipeDownAction.CONTROL_CENTER,
    val doubleTapLock: Boolean = true,
    val doubleTapAction: DoubleTapAction = DoubleTapAction.LOCK_SCREEN,
    val homeKeyAction: HomeKeyAction = HomeKeyAction.NONE,
    val hapticFeedback: Boolean = true,
    val autoRulesEnabled: Boolean = true,
    val desktopLocked: Boolean = false,
    val zenModeActive: Boolean = false,
    val showClockHeader: Boolean = true,
    val showStealthCapsule: Boolean = true,
    val showQuickNote: Boolean = true,
    val quickNoteText: String = "",
    val showMediaBar: Boolean = true,
    val showFocusSearch: Boolean = true,
    val showDock: Boolean = true,
    val drawerGridMode: Boolean = true,
    val autoKeyboardInDrawer: Boolean = false,
    val allowRotation: Boolean = false,
    val extraDesktopPages: Int = 0,
    val defaultBannerDismissed: Boolean = false,
    val vaultPinSalt: String? = null,
    val vaultPinHash: String? = null,
    val adaptiveWallpaperAccent: Boolean = false,
    val inlineFocusNotifications: Boolean = true,
    val springMicroPress: Boolean = true,
    val staggeredEntrances: Boolean = true,
    val waveAlphabetRail: Boolean = true,
    val widgetStackEnabled: Boolean = true,
    val quickScratchpadNote: String = ""
) {
    val hasVaultPin: Boolean
        get() = !vaultPinSalt.isNullOrEmpty() && !vaultPinHash.isNullOrEmpty()

    val effectiveIconStyle: IconStyle
        get() = if (zenModeActive) IconStyle.MONOCHROME else iconStyle

    val effectiveShowDots: Boolean
        get() = !zenModeActive

    val usesSystemWallpaper: Boolean
        get() = surfaceMaterial != SurfaceMaterial.PURE_VOID_OLED ||
            wallpaperMode == WallpaperMode.DIMMED_WALLPAPER

    val resolvedAccentColor: Int
        get() = parseHexColorOrNull(customAccentHex) ?: accentTheme.colorInt

    companion object {
        private val HEX6_REGEX = Regex("^#?([0-9A-Fa-f]{6})$")

        fun normalizeHexOrNull(raw: String?): String? {
            val trimmed = raw?.trim().orEmpty()
            val match = HEX6_REGEX.matchEntire(trimmed) ?: return null
            return "#${match.groupValues[1].uppercase()}"
        }

        fun parseHexColorOrNull(raw: String?): Int? {
            val norm = normalizeHexOrNull(raw) ?: return null
            val rgb = norm.substring(1).toIntOrNull(16) ?: return null
            return (0xFF000000L or rgb.toLong()).toInt()
        }
    }
}

class PrefsStore(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): LauncherPrefs {
        val loadedWallMode = enumOrDefault(sp.getString(KEY_WALLPAPER_MODE, null), WallpaperMode.TRUE_OLED_BLACK)
        val defaultMat = if (loadedWallMode == WallpaperMode.DIMMED_WALLPAPER) {
            SurfaceMaterial.SMOKED_GLASS
        } else {
            SurfaceMaterial.PURE_VOID_OLED
        }
        val legacyDoubleTapLock = sp.getBoolean(KEY_DOUBLE_TAP_LOCK, true)
        val fallbackDoubleTap = if (legacyDoubleTapLock) DoubleTapAction.LOCK_SCREEN else DoubleTapAction.NONE
        val loadedQuickNote = sp.getString(KEY_QUICK_NOTE_TEXT, "") ?: ""
        val loadedScratchpad = if (sp.contains(KEY_QUICK_SCRATCHPAD_NOTE)) {
            sp.getString(KEY_QUICK_SCRATCHPAD_NOTE, "") ?: ""
        } else {
            loadedQuickNote
        }

        return LauncherPrefs(
            homeMode = enumOrDefault(sp.getString(KEY_HOME_MODE, null), HomeMode.HYBRID),
            focusStyle = enumOrDefault(sp.getString(KEY_FOCUS_STYLE, null), FocusStyle.LIST),
            gridCols = sp.getInt(KEY_GRID_COLS, 4).coerceIn(4, 5),
            gridRows = sp.getInt(KEY_GRID_ROWS, 5).coerceIn(5, 6),
            surfaceMaterial = enumOrDefault(sp.getString(KEY_SURFACE_MATERIAL, null), defaultMat),
            wallpaperMode = loadedWallMode,
            wallpaperDimPercent = sp.getInt(KEY_WALLPAPER_DIM, 42).coerceIn(0, 90),
            glassBlurRadius = sp.getInt(KEY_GLASS_BLUR, 24).coerceIn(0, 40),
            clockStyle = enumOrDefault(sp.getString(KEY_CLOCK_STYLE, null), ClockStyle.VOID_STACKED),
            clockScalePercent = sp.getInt(KEY_CLOCK_SCALE, 100).coerceIn(75, 135),
            iconStyle = enumOrDefault(sp.getString(KEY_ICON_STYLE, null), IconStyle.ORIGINAL),
            iconPackPackage = sp.getString(KEY_ICON_PACK, null),
            iconShape = enumOrDefault(sp.getString(KEY_ICON_SHAPE, null), IconShape.SQUIRCLE),
            iconScalePercent = sp.getInt(KEY_ICON_SCALE, 100).coerceIn(75, 130),
            iconCornerPercent = sp.getInt(KEY_ICON_CORNER, 26).coerceIn(8, 50),
            showHomeLabels = sp.getBoolean(KEY_SHOW_HOME_LABELS, true),
            showDockLabels = sp.getBoolean(KEY_SHOW_DOCK_LABELS, false),
            dockSlotCount = sp.getInt(KEY_DOCK_SLOTS, 5).coerceIn(4, 6),
            liquidTouchRipple = sp.getBoolean(KEY_LIQUID_RIPPLE, true),
            numberedBadges = sp.getBoolean(KEY_NUMBERED_BADGES, true),
            perfMode = enumOrDefault(sp.getString(KEY_PERF_MODE, null), PerfMode.AUTO),
            windowAnimStyle = enumOrDefault(sp.getString(KEY_WINDOW_ANIM, null), WindowAnimStyle.STEALTH_SCALE),
            accentTheme = enumOrDefault(sp.getString(KEY_ACCENT_THEME, null), AccentTheme.SILVER),
            customAccentHex = LauncherPrefs.normalizeHexOrNull(sp.getString(KEY_CUSTOM_ACCENT_HEX, null)),
            fontScalePercent = sp.getInt(KEY_FONT_SCALE, 100).coerceIn(80, 125),
            boldLabels = sp.getBoolean(KEY_BOLD_LABELS, false),
            gridPaddingDp = sp.getInt(KEY_GRID_PADDING_DP, 12).coerceIn(4, 28),
            dockRadiusDp = sp.getInt(KEY_DOCK_RADIUS_DP, 26).coerceIn(10, 38),
            dockOpacityPercent = sp.getInt(KEY_DOCK_OPACITY, 90).coerceIn(35, 100),
            cardStrokeAlphaPercent = sp.getInt(KEY_CARD_STROKE_ALPHA, 100).coerceIn(0, 100),
            swipeDownAction = enumOrDefault(sp.getString(KEY_SWIPE_DOWN, null), SwipeDownAction.CONTROL_CENTER),
            doubleTapLock = legacyDoubleTapLock,
            doubleTapAction = enumOrDefault(sp.getString(KEY_DOUBLE_TAP_ACTION, null), fallbackDoubleTap),
            homeKeyAction = enumOrDefault(sp.getString(KEY_HOME_KEY_ACTION, null), HomeKeyAction.NONE),
            hapticFeedback = sp.getBoolean(KEY_HAPTIC_FEEDBACK, true),
            autoRulesEnabled = sp.getBoolean(KEY_AUTO_RULES, true),
            desktopLocked = sp.getBoolean(KEY_DESKTOP_LOCKED, false),
            zenModeActive = sp.getBoolean(KEY_ZEN_MODE, false),
            showClockHeader = sp.getBoolean(KEY_SHOW_CLOCK, true),
            showStealthCapsule = sp.getBoolean(KEY_SHOW_CAPSULE, true),
            showQuickNote = sp.getBoolean(KEY_SHOW_QUICK_NOTE, true),
            quickNoteText = loadedQuickNote,
            showMediaBar = sp.getBoolean(KEY_SHOW_MEDIA_BAR, true),
            showFocusSearch = sp.getBoolean(KEY_SHOW_FOCUS_SEARCH, true),
            showDock = sp.getBoolean(KEY_SHOW_DOCK, true),
            drawerGridMode = sp.getBoolean(KEY_DRAWER_GRID, true),
            autoKeyboardInDrawer = sp.getBoolean(KEY_AUTO_KB, false),
            allowRotation = sp.getBoolean(KEY_ALLOW_ROTATION, false),
            extraDesktopPages = sp.getInt(KEY_EXTRA_PAGES, 0).coerceIn(0, 6),
            defaultBannerDismissed = sp.getBoolean(KEY_BANNER_DISMISSED, false),
            vaultPinSalt = sp.getString(KEY_VAULT_SALT, null),
            vaultPinHash = sp.getString(KEY_VAULT_HASH, null),
            adaptiveWallpaperAccent = sp.getBoolean(KEY_ADAPTIVE_WALLPAPER_ACCENT, false),
            inlineFocusNotifications = sp.getBoolean(KEY_INLINE_FOCUS_NOTIFICATIONS, true),
            springMicroPress = sp.getBoolean(KEY_SPRING_MICRO_PRESS, true),
            staggeredEntrances = sp.getBoolean(KEY_STAGGERED_ENTRANCES, true),
            waveAlphabetRail = sp.getBoolean(KEY_WAVE_ALPHABET_RAIL, true),
            widgetStackEnabled = sp.getBoolean(KEY_WIDGET_STACK_ENABLED, true),
            quickScratchpadNote = loadedScratchpad
        )
    }

    fun save(prefs: LauncherPrefs) {
        val syncedWall = if (prefs.surfaceMaterial == SurfaceMaterial.PURE_VOID_OLED) {
            WallpaperMode.TRUE_OLED_BLACK
        } else {
            WallpaperMode.DIMMED_WALLPAPER
        }
        val syncedDoubleTapLock = prefs.doubleTapAction == DoubleTapAction.LOCK_SCREEN
        sp.edit()
            .putString(KEY_HOME_MODE, prefs.homeMode.name)
            .putString(KEY_FOCUS_STYLE, prefs.focusStyle.name)
            .putInt(KEY_GRID_COLS, prefs.gridCols.coerceIn(4, 5))
            .putInt(KEY_GRID_ROWS, prefs.gridRows.coerceIn(5, 6))
            .putString(KEY_SURFACE_MATERIAL, prefs.surfaceMaterial.name)
            .putString(KEY_WALLPAPER_MODE, syncedWall.name)
            .putInt(KEY_WALLPAPER_DIM, prefs.wallpaperDimPercent.coerceIn(0, 90))
            .putInt(KEY_GLASS_BLUR, prefs.glassBlurRadius.coerceIn(0, 40))
            .putString(KEY_CLOCK_STYLE, prefs.clockStyle.name)
            .putInt(KEY_CLOCK_SCALE, prefs.clockScalePercent.coerceIn(75, 135))
            .putString(KEY_ICON_STYLE, prefs.iconStyle.name)
            .putString(KEY_ICON_PACK, prefs.iconPackPackage)
            .putString(KEY_ICON_SHAPE, prefs.iconShape.name)
            .putInt(KEY_ICON_SCALE, prefs.iconScalePercent.coerceIn(75, 130))
            .putInt(KEY_ICON_CORNER, prefs.iconCornerPercent.coerceIn(8, 50))
            .putBoolean(KEY_SHOW_HOME_LABELS, prefs.showHomeLabels)
            .putBoolean(KEY_SHOW_DOCK_LABELS, prefs.showDockLabels)
            .putInt(KEY_DOCK_SLOTS, prefs.dockSlotCount.coerceIn(4, 6))
            .putBoolean(KEY_LIQUID_RIPPLE, prefs.liquidTouchRipple)
            .putBoolean(KEY_NUMBERED_BADGES, prefs.numberedBadges)
            .putString(KEY_PERF_MODE, prefs.perfMode.name)
            .putString(KEY_WINDOW_ANIM, prefs.windowAnimStyle.name)
            .putString(KEY_ACCENT_THEME, prefs.accentTheme.name)
            .putString(KEY_CUSTOM_ACCENT_HEX, LauncherPrefs.normalizeHexOrNull(prefs.customAccentHex))
            .putInt(KEY_FONT_SCALE, prefs.fontScalePercent.coerceIn(80, 125))
            .putBoolean(KEY_BOLD_LABELS, prefs.boldLabels)
            .putInt(KEY_GRID_PADDING_DP, prefs.gridPaddingDp.coerceIn(4, 28))
            .putInt(KEY_DOCK_RADIUS_DP, prefs.dockRadiusDp.coerceIn(10, 38))
            .putInt(KEY_DOCK_OPACITY, prefs.dockOpacityPercent.coerceIn(35, 100))
            .putInt(KEY_CARD_STROKE_ALPHA, prefs.cardStrokeAlphaPercent.coerceIn(0, 100))
            .putString(KEY_SWIPE_DOWN, prefs.swipeDownAction.name)
            .putBoolean(KEY_DOUBLE_TAP_LOCK, syncedDoubleTapLock)
            .putString(KEY_DOUBLE_TAP_ACTION, prefs.doubleTapAction.name)
            .putString(KEY_HOME_KEY_ACTION, prefs.homeKeyAction.name)
            .putBoolean(KEY_HAPTIC_FEEDBACK, prefs.hapticFeedback)
            .putBoolean(KEY_AUTO_RULES, prefs.autoRulesEnabled)
            .putBoolean(KEY_DESKTOP_LOCKED, prefs.desktopLocked)
            .putBoolean(KEY_ZEN_MODE, prefs.zenModeActive)
            .putBoolean(KEY_SHOW_CLOCK, prefs.showClockHeader)
            .putBoolean(KEY_SHOW_CAPSULE, prefs.showStealthCapsule)
            .putBoolean(KEY_SHOW_QUICK_NOTE, prefs.showQuickNote)
            .putString(KEY_QUICK_NOTE_TEXT, prefs.quickNoteText)
            .putBoolean(KEY_SHOW_MEDIA_BAR, prefs.showMediaBar)
            .putBoolean(KEY_SHOW_FOCUS_SEARCH, prefs.showFocusSearch)
            .putBoolean(KEY_SHOW_DOCK, prefs.showDock)
            .putBoolean(KEY_DRAWER_GRID, prefs.drawerGridMode)
            .putBoolean(KEY_AUTO_KB, prefs.autoKeyboardInDrawer)
            .putBoolean(KEY_ALLOW_ROTATION, prefs.allowRotation)
            .putInt(KEY_EXTRA_PAGES, prefs.extraDesktopPages.coerceIn(0, 6))
            .putBoolean(KEY_BANNER_DISMISSED, prefs.defaultBannerDismissed)
            .putString(KEY_VAULT_SALT, prefs.vaultPinSalt)
            .putString(KEY_VAULT_HASH, prefs.vaultPinHash)
            .putBoolean(KEY_ADAPTIVE_WALLPAPER_ACCENT, prefs.adaptiveWallpaperAccent)
            .putBoolean(KEY_INLINE_FOCUS_NOTIFICATIONS, prefs.inlineFocusNotifications)
            .putBoolean(KEY_SPRING_MICRO_PRESS, prefs.springMicroPress)
            .putBoolean(KEY_STAGGERED_ENTRANCES, prefs.staggeredEntrances)
            .putBoolean(KEY_WAVE_ALPHABET_RAIL, prefs.waveAlphabetRail)
            .putBoolean(KEY_WIDGET_STACK_ENABLED, prefs.widgetStackEnabled)
            .putString(KEY_QUICK_SCRATCHPAD_NOTE, prefs.quickScratchpadNote)
            .apply()
    }

    fun update(transform: (LauncherPrefs) -> LauncherPrefs): LauncherPrefs {
        val next = transform(load())
        save(next)
        return next
    }

    fun isSeeded(): Boolean = sp.getBoolean(KEY_SEEDED, false)

    fun markSeeded() {
        sp.edit().putBoolean(KEY_SEEDED, true).apply()
    }

    fun isNeuralSeeded(): Boolean = sp.getBoolean(KEY_NEURAL_SEEDED, false)

    fun markNeuralSeeded() {
        sp.edit().putBoolean(KEY_NEURAL_SEEDED, true).apply()
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, fallback: T): T {
        if (raw.isNullOrEmpty()) return fallback
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
    }

    companion object {
        private const val PREFS_NAME = "black_launcher_prefs"
        private const val KEY_HOME_MODE = "home_mode"
        private const val KEY_FOCUS_STYLE = "focus_style"
        private const val KEY_GRID_COLS = "grid_cols"
        private const val KEY_GRID_ROWS = "grid_rows"
        private const val KEY_SURFACE_MATERIAL = "surface_material"
        private const val KEY_WALLPAPER_MODE = "wallpaper_mode"
        private const val KEY_WALLPAPER_DIM = "wallpaper_dim"
        private const val KEY_GLASS_BLUR = "glass_blur"
        private const val KEY_CLOCK_STYLE = "clock_style"
        private const val KEY_CLOCK_SCALE = "clock_scale"
        private const val KEY_ICON_STYLE = "icon_style"
        private const val KEY_ICON_PACK = "icon_pack"
        private const val KEY_ICON_SHAPE = "icon_shape"
        private const val KEY_ICON_SCALE = "icon_scale"
        private const val KEY_ICON_CORNER = "icon_corner"
        private const val KEY_SHOW_HOME_LABELS = "show_home_labels"
        private const val KEY_SHOW_DOCK_LABELS = "show_dock_labels"
        private const val KEY_DOCK_SLOTS = "dock_slots"
        private const val KEY_LIQUID_RIPPLE = "liquid_ripple"
        private const val KEY_NUMBERED_BADGES = "numbered_badges"
        private const val KEY_PERF_MODE = "perf_mode"
        private const val KEY_WINDOW_ANIM = "window_anim"
        private const val KEY_ACCENT_THEME = "accent_theme"
        private const val KEY_CUSTOM_ACCENT_HEX = "custom_accent_hex"
        private const val KEY_FONT_SCALE = "font_scale"
        private const val KEY_BOLD_LABELS = "bold_labels"
        private const val KEY_GRID_PADDING_DP = "grid_padding_dp"
        private const val KEY_DOCK_RADIUS_DP = "dock_radius_dp"
        private const val KEY_DOCK_OPACITY = "dock_opacity"
        private const val KEY_CARD_STROKE_ALPHA = "card_stroke_alpha"
        private const val KEY_SWIPE_DOWN = "swipe_down"
        private const val KEY_DOUBLE_TAP_LOCK = "double_tap_lock"
        private const val KEY_DOUBLE_TAP_ACTION = "double_tap_action"
        private const val KEY_HOME_KEY_ACTION = "home_key_action"
        private const val KEY_HAPTIC_FEEDBACK = "haptic_feedback"
        private const val KEY_AUTO_RULES = "auto_rules"
        private const val KEY_DESKTOP_LOCKED = "desktop_locked"
        private const val KEY_ZEN_MODE = "zen_mode"
        private const val KEY_SHOW_CLOCK = "show_clock"
        private const val KEY_SHOW_CAPSULE = "show_capsule"
        private const val KEY_SHOW_QUICK_NOTE = "show_quick_note"
        private const val KEY_QUICK_NOTE_TEXT = "quick_note_text"
        private const val KEY_SHOW_MEDIA_BAR = "show_media_bar"
        private const val KEY_SHOW_FOCUS_SEARCH = "show_focus_search"
        private const val KEY_SHOW_DOCK = "show_dock"
        private const val KEY_DRAWER_GRID = "drawer_grid"
        private const val KEY_AUTO_KB = "auto_kb"
        private const val KEY_ALLOW_ROTATION = "allow_rotation"
        private const val KEY_EXTRA_PAGES = "extra_pages"
        private const val KEY_BANNER_DISMISSED = "banner_dismissed"
        private const val KEY_VAULT_SALT = "vault_salt"
        private const val KEY_VAULT_HASH = "vault_hash"
        private const val KEY_ADAPTIVE_WALLPAPER_ACCENT = "adaptive_wallpaper_accent"
        private const val KEY_INLINE_FOCUS_NOTIFICATIONS = "inline_focus_notifications"
        private const val KEY_SPRING_MICRO_PRESS = "spring_micro_press"
        private const val KEY_STAGGERED_ENTRANCES = "staggered_entrances"
        private const val KEY_WAVE_ALPHABET_RAIL = "wave_alphabet_rail"
        private const val KEY_WIDGET_STACK_ENABLED = "widget_stack_enabled"
        private const val KEY_QUICK_SCRATCHPAD_NOTE = "quick_scratchpad_note"
        private const val KEY_SEEDED = "initial_seeded_v1"
        private const val KEY_NEURAL_SEEDED = "neural_seeded_v4"
    }
}
