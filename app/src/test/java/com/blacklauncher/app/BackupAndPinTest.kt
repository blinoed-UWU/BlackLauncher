package com.blacklauncher.app

import com.blacklauncher.app.data.AppOverrideRecord
import com.blacklauncher.app.data.BackupPayload
import com.blacklauncher.app.data.BackupSerializer
import com.blacklauncher.app.icons.IconMasker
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
import com.blacklauncher.app.util.PinSecurity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupAndPinTest {

    @Test
    fun pinSecurity_hashesAndVerifiesWithSalt() {
        val salt = PinSecurity.generateSalt()
        val hash = PinSecurity.hashPin("2468", salt)
        assertTrue(PinSecurity.verifyPin("2468", salt, hash))
        assertFalse(PinSecurity.verifyPin("0000", salt, hash))
        assertTrue(PinSecurity.isValidPinFormat("2468"))
        assertFalse(PinSecurity.isValidPinFormat("12"))
        assertFalse(PinSecurity.isValidPinFormat("12ab"))
    }

    @Test
    fun backupRoundTrip_preservesV3FieldsPinnedShortcutsAndUnbindsWidgets() {
        val tgKey = ComponentKey("org.telegram.messenger", "org.telegram.ui.LaunchActivity", 0L)
        val camKey = ComponentKey("com.android.camera", "com.android.camera.Camera", 10L)

        val original = BackupPayload(
            schemaVersion = 4,
            prefs = LauncherPrefs(
                homeMode = HomeMode.HYBRID,
                focusStyle = FocusStyle.GRID,
                gridCols = 5,
                gridRows = 6,
                surfaceMaterial = SurfaceMaterial.LIQUID_FROSTED_GLASS,
                wallpaperMode = WallpaperMode.DIMMED_WALLPAPER,
                wallpaperDimPercent = 35,
                glassBlurRadius = 28,
                clockStyle = ClockStyle.VOID_STACKED,
                clockScalePercent = 115,
                iconStyle = IconStyle.MONOCHROME,
                iconShape = IconShape.CIRCLE,
                iconScalePercent = 108,
                iconCornerPercent = 36,
                showHomeLabels = false,
                showDockLabels = true,
                dockSlotCount = 6,
                liquidTouchRipple = false,
                numberedBadges = true,
                perfMode = PerfMode.ULTRA_LIGHT,
                windowAnimStyle = WindowAnimStyle.FLUID_SPRING,
                accentTheme = AccentTheme.ICE_CYAN,
                customAccentHex = "#00F0FF",
                fontScalePercent = 112,
                boldLabels = true,
                gridPaddingDp = 16,
                dockRadiusDp = 18,
                dockOpacityPercent = 82,
                cardStrokeAlphaPercent = 65,
                swipeDownAction = SwipeDownAction.CONTROL_CENTER,
                doubleTapAction = DoubleTapAction.NEURAL_STUDIO,
                homeKeyAction = HomeKeyAction.OPEN_SEARCH,
                desktopLocked = true,
                quickNoteText = "Код домофона 482#",
                vaultPinSalt = "local_secret_salt",
                vaultPinHash = "local_secret_hash"
            ),
            overrides = listOf(
                AppOverrideRecord(tgKey, "ТГ", isHidden = false, isFavorite = true, favoriteRank = 1, launchCount = 42),
                AppOverrideRecord(camKey, null, isHidden = true, isFavorite = false, favoriteRank = 0, launchCount = 3)
            ),
            homeItems = listOf(
                HomeItem.AppShortcut(1, page = 1, cellX = 0, cellY = 0, isDock = false, key = tgKey, customTitle = "ТГ"),
                HomeItem.Folder(2, page = 1, cellX = 1, cellY = 0, isDock = false, title = "Связь", members = listOf(tgKey, camKey)),
                HomeItem.Widget(
                    id = 3,
                    page = 1,
                    cellX = 0,
                    cellY = 2,
                    spanX = 4,
                    spanY = 2,
                    appWidgetId = 77,
                    provider = "com.example.clock/com.example.ClockWidget",
                    isFocusSlot = false
                ),
                HomeItem.PinnedShortcut(
                    id = 4,
                    page = 1,
                    cellX = 2,
                    cellY = 0,
                    isDock = false,
                    packageName = "com.android.chrome",
                    shortcutId = "pwa_github_42",
                    label = "GitHub"
                ),
                HomeItem.NeuralWidget(
                    id = 5,
                    page = 1,
                    cellX = 0,
                    cellY = 4,
                    spanX = 4,
                    spanY = 1,
                    extensionId = "preset_pomodoro_25"
                )
            ),
            neuralExtensions = listOf(
                NeuralExtension(
                    id = "preset_pomodoro_25",
                    title = "Помодоро 25м",
                    subtitle = "Таймер",
                    kind = ExtensionKind.MICRO_WIDGET,
                    enabled = true,
                    pinnedToFocus = true,
                    accentHex = "#34D399",
                    configJson = """{"archetype":"POMODORO_TIMER","durationMin":25}"""
                )
            )
        )

        val json = BackupSerializer.toJson(original)
        assertFalse(json.contains("local_secret_salt"))
        assertFalse(json.contains("local_secret_hash"))

        val localPrefsWithPin = LauncherPrefs(vaultPinSalt = "keep_salt", vaultPinHash = "keep_hash")
        val restored = BackupSerializer.fromJson(json, existingPrefs = localPrefsWithPin)

        assertEquals(4, restored.schemaVersion)
        assertEquals("#00F0FF", restored.prefs.customAccentHex)
        assertEquals(112, restored.prefs.fontScalePercent)
        assertTrue(restored.prefs.boldLabels)
        assertEquals(16, restored.prefs.gridPaddingDp)
        assertEquals(18, restored.prefs.dockRadiusDp)
        assertEquals(82, restored.prefs.dockOpacityPercent)
        assertEquals(65, restored.prefs.cardStrokeAlphaPercent)
        assertEquals(DoubleTapAction.NEURAL_STUDIO, restored.prefs.doubleTapAction)
        assertEquals(HomeKeyAction.OPEN_SEARCH, restored.prefs.homeKeyAction)
        assertEquals(5, restored.prefs.gridCols)
        assertEquals(6, restored.prefs.gridRows)
        assertEquals(SurfaceMaterial.LIQUID_FROSTED_GLASS, restored.prefs.surfaceMaterial)
        assertEquals(28, restored.prefs.glassBlurRadius)
        assertEquals(ClockStyle.VOID_STACKED, restored.prefs.clockStyle)
        assertEquals(115, restored.prefs.clockScalePercent)
        assertEquals(108, restored.prefs.iconScalePercent)
        assertEquals(36, restored.prefs.iconCornerPercent)
        assertFalse(restored.prefs.showHomeLabels)
        assertTrue(restored.prefs.showDockLabels)
        assertEquals(6, restored.prefs.dockSlotCount)
        assertFalse(restored.prefs.liquidTouchRipple)
        assertTrue(restored.prefs.numberedBadges)
        assertEquals(SwipeDownAction.CONTROL_CENTER, restored.prefs.swipeDownAction)
        assertEquals(IconStyle.MONOCHROME, restored.prefs.iconStyle)
        assertEquals(WindowAnimStyle.FLUID_SPRING, restored.prefs.windowAnimStyle)
        assertEquals(AccentTheme.ICE_CYAN, restored.prefs.accentTheme)
        assertTrue(restored.prefs.desktopLocked)
        assertEquals("Код домофона 482#", restored.prefs.quickNoteText)
        assertEquals("keep_salt", restored.prefs.vaultPinSalt)

        val restoredWidget = restored.homeItems[2] as HomeItem.Widget
        assertTrue(restoredWidget.isUnboundPlaceholder)
        assertEquals(HomeItem.Widget.UNBOUND_WIDGET_ID, restoredWidget.appWidgetId)

        val restoredPinned = restored.homeItems[3] as HomeItem.PinnedShortcut
        assertEquals("com.android.chrome", restoredPinned.packageName)
        assertEquals("pwa_github_42", restoredPinned.shortcutId)
        assertEquals("GitHub", restoredPinned.label)

        val restoredNeuralWidget = restored.homeItems[4] as HomeItem.NeuralWidget
        assertEquals("preset_pomodoro_25", restoredNeuralWidget.extensionId)
        assertEquals(1, restored.neuralExtensions.size)
        assertEquals("Помодоро 25м", restored.neuralExtensions[0].title)
    }

    @Test
    fun monarchIconDefaultsAndWallpaperDerivedState_areConsistent() {
        assertEquals(26, IconMasker.defaultCornerFor(IconShape.SQUIRCLE))
        assertEquals(50, IconMasker.defaultCornerFor(IconShape.CIRCLE))
        assertEquals(18, IconMasker.defaultCornerFor(IconShape.ROUNDED_SQUARE))

        assertFalse(LauncherPrefs(surfaceMaterial = SurfaceMaterial.PURE_VOID_OLED, wallpaperMode = WallpaperMode.TRUE_OLED_BLACK).usesSystemWallpaper)
        assertTrue(LauncherPrefs(surfaceMaterial = SurfaceMaterial.SMOKED_GLASS, wallpaperMode = WallpaperMode.TRUE_OLED_BLACK).usesSystemWallpaper)
        assertTrue(LauncherPrefs(surfaceMaterial = SurfaceMaterial.LIQUID_FROSTED_GLASS, wallpaperMode = WallpaperMode.TRUE_OLED_BLACK).usesSystemWallpaper)
    }

    @Test
    fun backupV5RoundTrip_preservesCoverFoldersAppTagsAndV5Prefs() {
        val tgKey = ComponentKey("org.telegram.messenger", "org.telegram.ui.LaunchActivity", 0L)
        val camKey = ComponentKey("com.android.camera", "com.android.camera.Camera", 0L)

        val payload = BackupPayload(
            prefs = LauncherPrefs(
                adaptiveWallpaperAccent = true,
                inlineFocusNotifications = false,
                springMicroPress = false,
                staggeredEntrances = false,
                waveAlphabetRail = false,
                widgetStackEnabled = false,
                quickScratchpadNote = "Купить молоко\nПозвонить в офис"
            ),
            overrides = emptyList(),
            homeItems = listOf(
                HomeItem.Folder(
                    id = 10,
                    page = 1,
                    cellX = 0,
                    cellY = 1,
                    isDock = false,
                    title = "Связь",
                    members = listOf(tgKey, camKey),
                    isCoverFolder = true
                ),
                HomeItem.Folder(
                    id = 11,
                    page = 1,
                    cellX = 1,
                    cellY = 1,
                    isDock = false,
                    title = "Обычная",
                    members = listOf(camKey),
                    isCoverFolder = false
                )
            ),
            appTags = mapOf(
                tgKey.componentShortKey() to setOf("работа", "связь"),
                camKey.flatten() to setOf("#Фото", "инструменты")
            )
        )

        assertEquals(5, payload.schemaVersion)
        val json = BackupSerializer.toJson(payload)
        val restored = BackupSerializer.fromJson(json)

        assertEquals(5, restored.schemaVersion)
        assertTrue(restored.prefs.adaptiveWallpaperAccent)
        assertFalse(restored.prefs.inlineFocusNotifications)
        assertFalse(restored.prefs.springMicroPress)
        assertFalse(restored.prefs.staggeredEntrances)
        assertFalse(restored.prefs.waveAlphabetRail)
        assertFalse(restored.prefs.widgetStackEnabled)
        assertEquals("Купить молоко\nПозвонить в офис", restored.prefs.quickScratchpadNote)

        val coverFolder = restored.homeItems[0] as HomeItem.Folder
        assertTrue(coverFolder.isCoverFolder)
        assertEquals("Связь", coverFolder.title)

        val regularFolder = restored.homeItems[1] as HomeItem.Folder
        assertFalse(regularFolder.isCoverFolder)

        assertEquals(setOf("работа", "связь"), restored.appTags[tgKey.componentShortKey()])
        assertEquals(setOf("инструменты", "фото"), restored.appTags[camKey.componentShortKey()])
    }

    @Test
    fun backupV4BackwardCompatibility_loadsCleanlyWithV5Defaults() {
        val v4Json = """
            {
              "schemaVersion": 4,
              "app": "BlackLauncher",
              "prefs": {
                "homeMode": "HYBRID",
                "gridCols": 5,
                "quickNoteText": "Заметка из v4"
              },
              "overrides": [],
              "homeItems": [
                {
                  "type": "FOLDER",
                  "page": 1,
                  "cellX": 0,
                  "cellY": 0,
                  "isDock": false,
                  "title": "Старая папка",
                  "members": ["org.telegram.messenger/org.telegram.ui.LaunchActivity#0"]
                }
              ],
              "neuralExtensions": []
            }
        """.trimIndent()

        val restored = BackupSerializer.fromJson(v4Json)
        assertEquals(4, restored.schemaVersion)
        assertEquals(5, restored.prefs.gridCols)
        assertFalse(restored.prefs.adaptiveWallpaperAccent)
        assertTrue(restored.prefs.inlineFocusNotifications)
        assertTrue(restored.prefs.springMicroPress)
        assertTrue(restored.prefs.staggeredEntrances)
        assertTrue(restored.prefs.waveAlphabetRail)
        assertTrue(restored.prefs.widgetStackEnabled)
        assertEquals("Заметка из v4", restored.prefs.quickNoteText)
        assertEquals("Заметка из v4", restored.prefs.quickScratchpadNote)
        assertTrue(restored.appTags.isEmpty())

        val folder = restored.homeItems.single() as HomeItem.Folder
        assertFalse(folder.isCoverFolder)
        assertEquals("Старая папка", folder.title)
    }
}
