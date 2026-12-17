package com.blacklauncher.app.ui

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import com.blacklauncher.app.R
import com.blacklauncher.app.autotune.PerfProfile
import com.blacklauncher.app.data.BackupManager
import com.blacklauncher.app.data.LauncherRepository
import com.blacklauncher.app.model.AccentTheme
import com.blacklauncher.app.model.ClockStyle
import com.blacklauncher.app.model.DoubleTapAction
import com.blacklauncher.app.model.FocusStyle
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
import com.blacklauncher.app.services.BlackGestureAccessibilityService
import com.blacklauncher.app.services.BlackNotificationListener
import com.blacklauncher.app.services.GestureActionHelper
import com.blacklauncher.app.util.AdaptivePaletteExtractor
import com.blacklauncher.app.util.PinSecurity

class SettingsActivity : AppCompatActivity() {

    private lateinit var repo: LauncherRepository
    private lateinit var backupManager: BackupManager
    private lateinit var contentColumn: LinearLayout

    private val exportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) {
                val res = backupManager.exportToUri(uri)
                res.onSuccess { count ->
                    Toast.makeText(this, "Резервная копия сохранена ($count элементов)", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(this, "Ошибка экспорта: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }

    private val importLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                val res = backupManager.importFromUri(uri)
                res.onSuccess { count ->
                    Toast.makeText(
                        this,
                        "Восстановлено ($count элементов). Виджеты нажми на столах для повторной привязки.",
                        Toast.LENGTH_LONG
                    ).show()
                    rebuildUi()
                }.onFailure { err ->
                    Toast.makeText(this, "Ошибка импорта: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repo = LauncherRepository.get(this)
        backupManager = BackupManager(this, repo)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(UiKit.COLOR_OLED_BLACK)
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val ph = UiKit.dp(this@SettingsActivity, 14f)
            val pv = UiKit.dp(this@SettingsActivity, 14f)
            setPadding(ph, pv, ph, pv)
            setBackgroundColor(UiKit.COLOR_OLED_BLACK)
        }
        val backBtn = TextView(this).apply {
            text = "←"
            textSize = 22f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setPadding(UiKit.dp(this@SettingsActivity, 6f), 0, UiKit.dp(this@SettingsActivity, 14f), 0)
            setOnClickListener { finish() }
        }
        val titleView = TextView(this).apply {
            text = getString(R.string.settings_title)
            textSize = 18.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
        }
        topBar.addView(backBtn)
        topBar.addView(titleView)
        root.addView(topBar)

        contentColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = UiKit.dp(this@SettingsActivity, 16f)
            setPadding(p, UiKit.dp(this@SettingsActivity, 6f), p, UiKit.dp(this@SettingsActivity, 32f))
        }
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            addView(contentColumn)
        }
        root.addView(scroll)
        setContentView(root)

        rebuildUi()

        if (intent.getBooleanExtra(EXTRA_OPEN_VAULT, false)) {
            openHiddenVaultWithAuth()
        }
    }

    override fun finish() {
        super.finish()
        WindowAnimationController.applyActivityCloseTransition(this, repo.prefs.value.windowAnimStyle)
    }

    override fun onResume() {
        super.onResume()
        repo.refreshTelemetryAndTuning()
        rebuildUi()
    }

    private fun rebuildUi() {
        contentColumn.removeAllViews()
        val prefs = repo.prefs.value
        val telemetry = repo.telemetry.value
        val tuning = repo.tuning.value
        val accent = prefs.resolvedAccentColor

        // 0. Black Neural Studio — AI Feature Constructor
        addSectionHeader("ИИ-Студия функций (Neural Studio)", accent)
        val neuralCard = addCard()
        val activeModules = repo.neuralExtensions.value.count { it.enabled }
        addActionRow(
            neuralCard,
            title = "Создать новые функции через нейросеть",
            subtitle = "Активных ИИ-модулей: $activeModules · Офлайн-генератор + импорт из ChatGPT / Gemini / Claude (0 Internet)",
            accentColor = accent
        ) {
            startActivity(Intent(this, NeuralStudioActivity::class.java))
            WindowAnimationController.applyActivityOpenTransition(this, prefs.windowAnimStyle)
        }
        addSwitchRow(neuralCard, "Авто-сценарии ИИ (заряд, ночной стелс)", prefs.autoRulesEnabled) { v ->
            repo.updatePrefs { it.copy(autoRulesEnabled = v) }
        }

        // 1. Smart Hardware Auto-Tuner & Window Animations
        addSectionHeader("Умная Автонастройка и Анимации окон", accent)
        val autoCard = addCard()
        val ramGb = String.format("%.1f ГБ", telemetry.totalRamMb / 1024.0)
        val flags = buildList {
            if (telemetry.isLowRamDevice) add("Low-RAM")
            if (telemetry.isPowerSaveMode) add("Энергосбережение")
        }.joinToString(" · ")

        autoCard.addView(TextView(this).apply {
            text = "Активный профиль: ${tuning.profile.titleRu}"
            textSize = 14.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(accent)
        })
        autoCard.addView(TextView(this).apply {
            val extra = if (flags.isNotEmpty()) " · $flags" else ""
            text = "ОЗУ: $ramGb · Экран: ${telemetry.refreshRateHz} Гц · Ядер: ${telemetry.cpuCores}$extra\n" +
                "Кэш иконок: до ${tuning.iconCacheMb} МБ (в ОЗУ ~${repo.iconCache.currentMemoryUsageKb()} КБ) · Анимация: ${tuning.animDurationMs} мс"
            textSize = 12.5f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            setPadding(0, UiKit.dp(this@SettingsActivity, 4f), 0, UiKit.dp(this@SettingsActivity, 10f))
        })

        addChoiceRow(
            autoCard,
            title = "Режим производительности",
            currentLabel = perfModeLabel(prefs.perfMode),
            choices = listOf(
                "Авто (рекомендуется)" to PerfMode.AUTO,
                "Ultra-Light (≤2 ГБ ОЗУ, 110 мс)" to PerfMode.ULTRA_LIGHT,
                "Balanced (16 МБ кэш, 165 мс)" to PerfMode.BALANCED,
                "Max Smooth (90/120 Гц пружины)" to PerfMode.MAX_SMOOTH
            )
        ) { chosen ->
            repo.updatePrefs { it.copy(perfMode = chosen) }
            rebuildUi()
        }

        addChoiceRow(
            autoCard,
            title = "Анимация окон (открытие / возврат)",
            currentLabel = prefs.windowAnimStyle.titleRu,
            choices = WindowAnimStyle.entries.map { it.titleRu to it }
        ) { style ->
            repo.updatePrefs { it.copy(windowAnimStyle = style) }
            rebuildUi()
        }

        val motionOverridden = tuning.profile == PerfProfile.ULTRA_LIGHT || WindowAnimationController.isReducedMotion(this)
        if (motionOverridden) {
            autoCard.addView(TextView(this).apply {
                text = "⚡ Ultra-Light / Reduced Motion активен: пружины, каскады, волновой алфавит и GPU-блюр автоматически отключены для максимальной скорости."
                textSize = 12f
                setTextColor(accent)
                val p = UiKit.dp(this@SettingsActivity, 9f)
                setPadding(p, p, p, p)
                background = UiKit.roundedBg(
                    Color.argb(30, Color.red(accent), Color.green(accent), Color.blue(accent)),
                    UiKit.dp(this@SettingsActivity, 10f).toFloat(),
                    Color.argb(85, Color.red(accent), Color.green(accent), Color.blue(accent)),
                    1
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = UiKit.dp(this@SettingsActivity, 4f)
                    bottomMargin = UiKit.dp(this@SettingsActivity, 6f)
                }
            })
        }

        addSwitchRow(autoCard, "Тактильные пружины нажатия на иконках", prefs.springMicroPress) { v ->
            repo.updatePrefs { it.copy(springMicroPress = v) }
        }
        addSwitchRow(autoCard, "Каскадное появление списков (GPU)", prefs.staggeredEntrances) { v ->
            repo.updatePrefs { it.copy(staggeredEntrances = v) }
        }
        addSwitchRow(autoCard, "Волновой алфавит-индекс в App Drawer", prefs.waveAlphabetRail) { v ->
            repo.updatePrefs { it.copy(waveAlphabetRail = v) }
        }

        addButtonRow(autoCard, "Перенастроить устройство и очистить кэш иконок") {
            repo.iconCache.clearAll()
            repo.refreshTelemetryAndTuning()
            Toast.makeText(this, "Автонастройка обновлена: ${repo.tuning.value.profile.titleRu}", Toast.LENGTH_SHORT).show()
            rebuildUi()
        }

        // 2. Hybrid Home, Stealth Features & Grid
        addSectionHeader("Главный экран, Stealth-функции и Сетка", accent)
        val homeCard = addCard()
        val isDefault = GestureActionHelper.isDefaultLauncher(this)
        addActionRow(
            homeCard,
            title = "Лаунчер по умолчанию",
            subtitle = if (isDefault) "Black Launcher активен главным экраном" else "Нажми, чтобы назначить главным экраном",
            accentColor = if (isDefault) UiKit.COLOR_OK else accent
        ) {
            GestureActionHelper.requestDefaultLauncher(this)
        }

        addChoiceRow(
            homeCard,
            title = "Формат рабочего стола",
            currentLabel = homeModeLabel(prefs.homeMode),
            choices = listOf(
                "Гибрид (Фокус + классические столы)" to HomeMode.HYBRID,
                "Только Фокус-экран" to HomeMode.FOCUS_ONLY,
                "Только классические столы" to HomeMode.CLASSIC_ONLY
            )
        ) { mode ->
            repo.updatePrefs { it.copy(homeMode = mode) }
            rebuildUi()
        }

        addChoiceRow(
            homeCard,
            title = "Вид Избранного на Фокус-экране",
            currentLabel = if (prefs.focusStyle == FocusStyle.LIST) "Компактный список" else "Сетка иконок (4×2)",
            choices = listOf(
                "Компактный список" to FocusStyle.LIST,
                "Сетка иконок (4×2)" to FocusStyle.GRID
            )
        ) { style ->
            repo.updatePrefs { it.copy(focusStyle = style) }
            rebuildUi()
        }

        addChoiceRow(
            homeCard,
            title = "Размер сетки классических столов",
            currentLabel = "${prefs.gridCols} × ${prefs.gridRows}",
            choices = listOf(
                "4 × 5 (крупные иконки)" to (4 to 5),
                "4 × 6 (универсальная)" to (4 to 6),
                "5 × 6 (максимум вместимости)" to (5 to 6)
            )
        ) { (c, r) ->
            repo.updatePrefs { it.copy(gridCols = c, gridRows = r) }
            rebuildUi()
        }

        addChoiceRow(
            homeCard,
            title = "Количество слотов в нижнем Доке",
            currentLabel = "${prefs.dockSlotCount} иконок",
            choices = listOf(
                "4 слота (свободно)" to 4,
                "5 слотов (стандарт)" to 5,
                "6 слотов (максимум)" to 6
            )
        ) { slots ->
            repo.updatePrefs { it.copy(dockSlotCount = slots) }
            rebuildUi()
        }

        addSwitchRow(homeCard, "Подписи иконок на рабочих столах", prefs.showHomeLabels) { v ->
            repo.updatePrefs { it.copy(showHomeLabels = v) }
        }
        addSwitchRow(homeCard, "Подписи иконок в нижнем Доке", prefs.showDockLabels) { v ->
            repo.updatePrefs { it.copy(showDockLabels = v) }
        }
        addSwitchRow(homeCard, "Числовые бейджи уведомлений (1, 5, 99+)", prefs.numberedBadges) { v ->
            repo.updatePrefs { it.copy(numberedBadges = v) }
        }
        addSwitchRow(homeCard, "Liquid-рябь при тапе на пустой экран", prefs.liquidTouchRipple) { v ->
            repo.updatePrefs { it.copy(liquidTouchRipple = v) }
        }
        addSwitchRow(homeCard, "Дзен-режим (монохром + скрыть бейджи)", prefs.zenModeActive) { v ->
            repo.updatePrefs { it.copy(zenModeActive = v) }
            rebuildUi()
        }
        addSwitchRow(homeCard, "Закрепить раскладку столов (защита от сдвига)", prefs.desktopLocked) { v ->
            repo.updatePrefs { it.copy(desktopLocked = v) }
        }
        addSwitchRow(homeCard, "Свайп-стек карточек на Фокус-экране (Телеметрия / Виджет / Заметка / Плеер)", prefs.widgetStackEnabled) { v ->
            repo.updatePrefs { it.copy(widgetStackEnabled = v) }
        }
        addSwitchRow(homeCard, "Уведомления в плитках Избранного (Niagara)", prefs.inlineFocusNotifications) { v ->
            repo.updatePrefs { it.copy(inlineFocusNotifications = v) }
        }
        addSwitchRow(homeCard, "Stealth-капсула (ОЗУ, фонарик, сеть, дзен)", prefs.showStealthCapsule) { v ->
            repo.updatePrefs { it.copy(showStealthCapsule = v) }
        }
        addSwitchRow(homeCard, "Быстрая заметка на Фокус-экране", prefs.showQuickNote) { v ->
            repo.updatePrefs { it.copy(showQuickNote = v) }
        }
        addSwitchRow(homeCard, "Панель плеера «Сейчас играет»", prefs.showMediaBar) { v ->
            repo.updatePrefs { it.copy(showMediaBar = v) }
        }
        addSwitchRow(homeCard, "Часы, дата и заряд в шапке", prefs.showClockHeader) { v ->
            repo.updatePrefs { it.copy(showClockHeader = v) }
        }
        addSwitchRow(homeCard, "Строка быстрого поиска на Фокус-экране", prefs.showFocusSearch) { v ->
            repo.updatePrefs { it.copy(showFocusSearch = v) }
        }
        addSwitchRow(homeCard, "Показывать нижний Док", prefs.showDock) { v ->
            repo.updatePrefs { it.copy(showDock = v) }
        }
        addSwitchRow(homeCard, "Автооткрытие клавиатуры в App Drawer", prefs.autoKeyboardInDrawer) { v ->
            repo.updatePrefs { it.copy(autoKeyboardInDrawer = v) }
        }
        addSwitchRow(homeCard, "Автоповорот рабочего стола", prefs.allowRotation) { v ->
            repo.updatePrefs { it.copy(allowRotation = v) }
        }

        // 3. Black OLED Aesthetics, Accent Swatch Row, Wallpaper & Icons
        addSectionHeader("Эстетика Black, Акцент, Обои и Иконки", accent)
        val themeCard = addCard()

        themeCard.addView(TextView(this).apply {
            val hexInfo = prefs.customAccentHex?.let { "Свой HEX ($it)" } ?: prefs.accentTheme.titleRu
            text = "Акцентный цвет OLED: $hexInfo"
            textSize = 14f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setPadding(UiKit.dp(this@SettingsActivity, 6f), UiKit.dp(this@SettingsActivity, 6f), 0, UiKit.dp(this@SettingsActivity, 8f))
        })
        val swatchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiKit.dp(this@SettingsActivity, 6f), 0, 0, UiKit.dp(this@SettingsActivity, 10f))
        }
        for (theme in AccentTheme.entries) {
            val selected = prefs.customAccentHex == null && theme == prefs.accentTheme
            val size = UiKit.dp(this, if (selected) 36f else 30f)
            val dot = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    marginEnd = UiKit.dp(this@SettingsActivity, 12f)
                }
                background = UiKit.roundedBg(
                    theme.colorInt,
                    size / 2f,
                    if (selected) Color.WHITE else Color.TRANSPARENT,
                    if (selected) UiKit.dp(this@SettingsActivity, 2.5f) else 0
                )
                setOnClickListener {
                    repo.updatePrefs { it.copy(accentTheme = theme, customAccentHex = null) }
                    rebuildUi()
                }
            }
            swatchRow.addView(dot)
        }
        themeCard.addView(swatchRow)

        addActionRow(
            themeCard,
            title = "Свой HEX-цвет акцента (Atelier)",
            subtitle = prefs.customAccentHex ?: "Нажми, чтобы задать любой #RRGGBB (например #00F0FF)",
            accentColor = accent
        ) {
            promptCustomHexColor(prefs.customAccentHex ?: "#00F0FF")
        }

        addSwitchRow(themeCard, "Адаптивный акцент из обоев (авто-синхронизация)", prefs.adaptiveWallpaperAccent) { v ->
            if (v) {
                val extracted = repo.applyAdaptiveWallpaperAccent(enableFlag = true)
                if (extracted != null) {
                    Toast.makeText(
                        this,
                        "Адаптивный акцент активен: ${AdaptivePaletteExtractor.toHex(extracted)}",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Toast.makeText(
                        this,
                        "Адаптивный акцент включён (обои пока без палитры)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                rebuildUi()
            } else {
                repo.updatePrefs { it.copy(adaptiveWallpaperAccent = false) }
            }
        }

        addButtonRow(themeCard, "Подобрать из обоев") {
            val extracted = repo.applyAdaptiveWallpaperAccent()
            if (extracted != null) {
                Toast.makeText(
                    this,
                    "Акцент подобран из обоев: ${AdaptivePaletteExtractor.toHex(extracted)}",
                    Toast.LENGTH_SHORT
                ).show()
                rebuildUi()
            } else {
                Toast.makeText(
                    this,
                    "Не удалось извлечь палитру (установи цветные системные обои Android 8.1+)",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        addChoiceRow(
            themeCard,
            title = "Материал поверхностей и фон",
            currentLabel = prefs.surfaceMaterial.titleRu,
            choices = SurfaceMaterial.entries.map { it.titleRu to it }
        ) { mat ->
            val wallMode = if (mat == SurfaceMaterial.PURE_VOID_OLED) {
                WallpaperMode.TRUE_OLED_BLACK
            } else {
                WallpaperMode.DIMMED_WALLPAPER
            }
            repo.updatePrefs { it.copy(surfaceMaterial = mat, wallpaperMode = wallMode) }
            rebuildUi()
        }

        if (prefs.usesSystemWallpaper) {
            addSliderRow(
                themeCard,
                title = "Затемнение системных обоев",
                valueText = { "$it%" },
                min = 0,
                max = 90,
                current = prefs.wallpaperDimPercent
            ) { v ->
                repo.updatePrefs { it.copy(wallpaperDimPercent = v) }
            }
        }

        if (prefs.surfaceMaterial == SurfaceMaterial.LIQUID_FROSTED_GLASS) {
            addSliderRow(
                themeCard,
                title = "GPU-блюр Liquid Glass (Android 12+)",
                valueText = { "${it}px" },
                min = 0,
                max = 40,
                current = prefs.glassBlurRadius
            ) { v ->
                repo.updatePrefs { it.copy(glassBlurRadius = v) }
            }
        }

        addChoiceRow(
            themeCard,
            title = "Стиль часов на Фокус-экране",
            currentLabel = prefs.clockStyle.titleRu,
            choices = ClockStyle.entries.map { it.titleRu to it }
        ) { style ->
            repo.updatePrefs { it.copy(clockStyle = style) }
            rebuildUi()
        }

        addSliderRow(
            themeCard,
            title = "Масштаб часов",
            valueText = { "$it%" },
            min = 75,
            max = 135,
            current = prefs.clockScalePercent
        ) { v ->
            repo.updatePrefs { it.copy(clockScalePercent = v) }
        }

        addChoiceRow(
            themeCard,
            title = "Стиль иконок приложений",
            currentLabel = iconStyleLabel(prefs),
            choices = listOf(
                "Оригинальные цветные" to IconStyle.ORIGINAL,
                "OLED Dark Tint (приглушённый контраст)" to IconStyle.OLED_DARK_TINT,
                "Black & Silver Monochrome (единый ч/б)" to IconStyle.MONOCHROME,
                "Сторонний Icon Pack (ADW / Nova)" to IconStyle.ICON_PACK
            )
        ) { style ->
            if (style == IconStyle.ICON_PACK) {
                pickInstalledIconPack()
            } else {
                repo.iconCache.clearAll()
                repo.updatePrefs { it.copy(iconStyle = style) }
                rebuildUi()
            }
        }

        addChoiceRow(
            themeCard,
            title = "Базовая форма иконок",
            currentLabel = iconShapeLabel(prefs.iconShape),
            choices = listOf(
                "Squircle (суперэллипс 26%)" to IconShape.SQUIRCLE,
                "Круг (Pixel 50%)" to IconShape.CIRCLE,
                "Скруглённый квадрат (18%)" to IconShape.ROUNDED_SQUARE
            )
        ) { shape ->
            repo.iconCache.clearAll()
            val presetCorner = com.blacklauncher.app.icons.IconMasker.defaultCornerFor(shape)
            repo.updatePrefs { it.copy(iconShape = shape, iconCornerPercent = presetCorner) }
            rebuildUi()
        }

        addSliderRow(
            themeCard,
            title = "Размер иконок",
            valueText = { "$it%" },
            min = 75,
            max = 130,
            current = prefs.iconScalePercent
        ) { v ->
            repo.updatePrefs { it.copy(iconScalePercent = v) }
        }

        addSliderRow(
            themeCard,
            title = "Monarch скругление углов (8% квадрат — 50% круг)",
            valueText = { "$it%" },
            min = 8,
            max = 50,
            current = prefs.iconCornerPercent
        ) { v ->
            repo.iconCache.clearAll()
            repo.updatePrefs { it.copy(iconCornerPercent = v) }
        }

        // 3.5 Atelier Granular Detailing
        addSectionHeader("Детализация интерфейса (Atelier)", accent)
        val atelierCard = addCard()
        addSliderRow(atelierCard, "Масштаб шрифта подписей", { "$it%" }, 80, 125, prefs.fontScalePercent) { v ->
            repo.updatePrefs { it.copy(fontScalePercent = v) }
        }
        addSwitchRow(atelierCard, "Жирный шрифт подписей иконок", prefs.boldLabels) { v ->
            repo.updatePrefs { it.copy(boldLabels = v) }
        }
        addSliderRow(atelierCard, "Внешние отступы сетки стола", { "${it}dp" }, 4, 28, prefs.gridPaddingDp) { v ->
            repo.updatePrefs { it.copy(gridPaddingDp = v) }
        }
        addSliderRow(atelierCard, "Скругление капсулы Дока", { "${it}dp" }, 10, 38, prefs.dockRadiusDp) { v ->
            repo.updatePrefs { it.copy(dockRadiusDp = v) }
        }
        addSliderRow(atelierCard, "Непрозрачность фона Дока", { "$it%" }, 35, 100, prefs.dockOpacityPercent) { v ->
            repo.updatePrefs { it.copy(dockOpacityPercent = v) }
        }
        addSliderRow(atelierCard, "Яркость контуров карточек и стекла", { "$it%" }, 0, 100, prefs.cardStrokeAlphaPercent) { v ->
            repo.updatePrefs { it.copy(cardStrokeAlphaPercent = v) }
        }
        addSwitchRow(atelierCard, "Тактильный виброотклик (Haptics)", prefs.hapticFeedback) { v ->
            repo.updatePrefs { it.copy(hapticFeedback = v) }
        }

        // 4. Gestures & Optional Services
        addSectionHeader("Жесты и Службы", accent)
        val gestureCard = addCard()

        addChoiceRow(
            gestureCard,
            title = "Свайп вниз на рабочем столе",
            currentLabel = swipeDownLabel(prefs.swipeDownAction),
            choices = listOf(
                "Встроенная Панель управления (звук, яркость, тумблеры)" to SwipeDownAction.CONTROL_CENTER,
                "Системная шторка уведомлений" to SwipeDownAction.NOTIFICATIONS,
                "Быстрый поиск с клавиатурой" to SwipeDownAction.SEARCH
            )
        ) { act ->
            repo.updatePrefs { it.copy(swipeDownAction = act) }
            rebuildUi()
        }

        addChoiceRow(
            gestureCard,
            title = "Двойной тап по пустому экрану",
            currentLabel = prefs.doubleTapAction.titleRu,
            choices = DoubleTapAction.entries.map { it.titleRu to it }
        ) { act ->
            repo.updatePrefs { it.copy(doubleTapAction = act, doubleTapLock = act == DoubleTapAction.LOCK_SCREEN) }
            rebuildUi()
        }

        addChoiceRow(
            gestureCard,
            title = "Кнопка Home на главном экране",
            currentLabel = prefs.homeKeyAction.titleRu,
            choices = HomeKeyAction.entries.map { it.titleRu to it }
        ) { act ->
            repo.updatePrefs { it.copy(homeKeyAction = act) }
            rebuildUi()
        }

        val notifActive = BlackNotificationListener.isEnabled(this)
        addActionRow(
            gestureCard,
            title = "Точки уведомлений и медиа-плеер",
            subtitle = if (notifActive) "Включено (Notification Listener активен)" else "Выключено — нажми для настройки",
            accentColor = if (notifActive) UiKit.COLOR_OK else UiKit.COLOR_TEXT_SECONDARY
        ) {
            showServiceDisclosureDialog(
                title = "Доступ к точкам уведомлений и плееру",
                explanation = "Black Launcher использует системный Notification Listener для показа бейджей, встроенного превью уведомлений на Фокус-экране и панели «Сейчас играет».\n\n" +
                    "• Данные остаются только в оперативной памяти и никогда не сохраняются.\n" +
                    "• Приложение не имеет разрешения на Интернет.",
                systemAction = Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
            )
        }

        val accActive = BlackGestureAccessibilityService.isEnabledInSettings(this)
        addActionRow(
            gestureCard,
            title = "Служба жестов (блокировка и шторка)",
            subtitle = if (accActive) "Включено (нативная блокировка и шторка)" else "Выключено (работает режим OLED Blackout)",
            accentColor = if (accActive) UiKit.COLOR_OK else UiKit.COLOR_TEXT_SECONDARY
        ) {
            showServiceDisclosureDialog(
                title = "Служба специальных возможностей",
                explanation = "Служба нужна только для двух системных действий по твоему жесту:\n" +
                    "1. Блокировка экрана двойным тапом (Android 9+).\n" +
                    "2. Открытие шторки уведомлений свайпом вниз (Android 12–15).\n\n" +
                    "• Флаг чтения экрана (canRetrieveWindowContent) отключён.\n" +
                    "• Без этой службы двойной тап включает встроенный экран OLED Blackout.",
                systemAction = Settings.ACTION_ACCESSIBILITY_SETTINGS
            )
        }

        // 5. Hidden Apps Vault & PIN
        addSectionHeader("Скрытые приложения (Hidden Vault)", accent)
        val vaultCard = addCard()
        val hiddenCount = repo.apps.value.count { it.isHidden }
        addActionRow(
            vaultCard,
            title = "Открыть скрытые приложения ($hiddenCount)",
            subtitle = if (prefs.hasVaultPin) "Защищено PIN-кодом · также доступно по #vault в поиске" else "PIN-код не задан · нажми для управления"
        ) {
            openHiddenVaultWithAuth()
        }
        addActionRow(
            vaultCard,
            title = if (prefs.hasVaultPin) "Сменить PIN-код хранилища" else "Установить PIN-код (4–8 цифр)",
            subtitle = "Хранится локально в виде солёного SHA-256 хеша"
        ) {
            promptSetPin()
        }
        if (prefs.hasVaultPin) {
            addActionRow(
                vaultCard,
                title = "Удалить PIN-код",
                subtitle = "Снять блокировку паролем со скрытых приложений",
                accentColor = UiKit.COLOR_DANGER
            ) {
                verifyPinThen {
                    repo.updatePrefs { it.copy(vaultPinSalt = null, vaultPinHash = null) }
                    Toast.makeText(this, "PIN-код удалён", Toast.LENGTH_SHORT).show()
                    rebuildUi()
                }
            }
        }

        // 6. Backup & Restore (SAF JSON)
        addSectionHeader("Резервное копирование (JSON)", accent)
        val backupCard = addCard()
        addActionRow(
            backupCard,
            title = "Экспорт настроек и столов в JSON",
            subtitle = "Сохраняет раскладку, #теги, Cover-папки, ИИ-модули, ярлыки PWA, заметки и виджеты"
        ) {
            exportLauncher.launch("black-launcher-v5-backup.json")
        }
        addActionRow(
            backupCard,
            title = "Импорт из JSON-файла",
            subtitle = "Восстанавливает столы, #теги, ИИ-модули и настройки (совместимо с v1–v5)"
        ) {
            importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        }

        contentColumn.addView(TextView(this).apply {
            text = "Black Launcher v5.0.0 · Apex Flagship Edition\n0 разрешений на Интернет и Камеру · 100% офлайн и локально"
            textSize = 11.5f
            gravity = Gravity.CENTER
            setTextColor(UiKit.COLOR_TEXT_MUTED)
            setPadding(0, UiKit.dp(this@SettingsActivity, 20f), 0, 0)
        })
    }

    private fun promptCustomHexColor(initialHex: String) {
        val input = EditText(this).apply {
            setText(initialHex)
            hint = "#00F0FF"
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setHintTextColor(UiKit.COLOR_TEXT_MUTED)
            isSingleLine = true
            setSelection(text.length)
        }
        val wrap = LinearLayout(this).apply {
            val p = UiKit.dp(this@SettingsActivity, 18f)
            setPadding(p, UiKit.dp(this@SettingsActivity, 8f), p, 0)
            addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        AlertDialog.Builder(this, R.style.Theme_BlackLauncher_Dialog)
            .setTitle("Свой HEX-цвет акцента")
            .setView(wrap)
            .setPositiveButton("Применить") { _, _ ->
                val norm = LauncherPrefs.normalizeHexOrNull(input.text.toString())
                if (norm == null) {
                    Toast.makeText(this, "Неверный HEX-формат. Пример: #00F0FF", Toast.LENGTH_SHORT).show()
                } else {
                    repo.updatePrefs { it.copy(customAccentHex = norm) }
                    rebuildUi()
                }
            }
            .setNeutralButton("Сбросить") { _, _ ->
                repo.updatePrefs { it.copy(customAccentHex = null) }
                rebuildUi()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun pickInstalledIconPack() {
        val packs = repo.iconCache.discoverIconPacks()
        if (packs.isEmpty()) {
            AlertDialog.Builder(this, R.style.Theme_BlackLauncher_Dialog)
                .setTitle("Иконпаки не найдены")
                .setMessage("На устройстве пока нет установленных классических наборов иконок (ADW / Nova). Установи любой Icon Pack и выбери его здесь.")
                .setPositiveButton("OK", null)
                .show()
            return
        }
        val names = packs.map { it.label }.toTypedArray()
        AlertDialog.Builder(this, R.style.Theme_BlackLauncher_Dialog)
            .setTitle("Выбери установленный Icon Pack")
            .setItems(names) { _, which ->
                val chosen = packs[which]
                repo.iconCache.clearAll()
                repo.updatePrefs { it.copy(iconStyle = IconStyle.ICON_PACK, iconPackPackage = chosen.packageName) }
                rebuildUi()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun showServiceDisclosureDialog(title: String, explanation: String, systemAction: String) {
        val sideloadTip = "\n\nПодсказка для Android 13–15 при установке из APK:\nЕсли тумблер недоступен, нажми «О приложении» ниже → ⋮ (вверху справа) → «Разрешить ограниченные настройки»."
        AlertDialog.Builder(this, R.style.Theme_BlackLauncher_Dialog)
            .setTitle(title)
            .setMessage(explanation + sideloadTip)
            .setPositiveButton("Открыть настройки") { _, _ ->
                runCatching { startActivity(Intent(systemAction)) }
            }
            .setNeutralButton("О приложении") { _, _ ->
                runCatching {
                    startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", packageName, null)
                        }
                    )
                }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun openHiddenVaultWithAuth() {
        if (repo.prefs.value.hasVaultPin) {
            verifyPinThen { showHiddenVaultManagerDialog() }
        } else {
            showHiddenVaultManagerDialog()
        }
    }

    private fun verifyPinThen(onSuccess: () -> Unit) {
        val prefs = repo.prefs.value
        val input = EditText(this).apply {
            hint = "Введи PIN-код"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setHintTextColor(UiKit.COLOR_TEXT_MUTED)
        }
        val wrap = LinearLayout(this).apply {
            val p = UiKit.dp(this@SettingsActivity, 18f)
            setPadding(p, UiKit.dp(this@SettingsActivity, 8f), p, 0)
            addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        AlertDialog.Builder(this, R.style.Theme_BlackLauncher_Dialog)
            .setTitle("Хранилище скрытых приложений")
            .setView(wrap)
            .setPositiveButton("Войти") { _, _ ->
                if (PinSecurity.verifyPin(input.text.toString(), prefs.vaultPinSalt, prefs.vaultPinHash)) {
                    onSuccess()
                } else {
                    Toast.makeText(this, "Неверный PIN-код", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun promptSetPin() {
        val runPrompt: () -> Unit = {
            val input = EditText(this).apply {
                hint = "Новый PIN (4–8 цифр)"
                inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
                setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                setHintTextColor(UiKit.COLOR_TEXT_MUTED)
            }
            val wrap = LinearLayout(this).apply {
                val p = UiKit.dp(this@SettingsActivity, 18f)
                setPadding(p, UiKit.dp(this@SettingsActivity, 8f), p, 0)
                addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
            AlertDialog.Builder(this, R.style.Theme_BlackLauncher_Dialog)
                .setTitle("Установить PIN-код")
                .setView(wrap)
                .setPositiveButton("Сохранить") { _, _ ->
                    val pin = input.text.toString()
                    if (!PinSecurity.isValidPinFormat(pin)) {
                        Toast.makeText(this, "PIN должен состоять из 4–8 цифр", Toast.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }
                    val salt = PinSecurity.generateSalt()
                    val hash = PinSecurity.hashPin(pin, salt)
                    repo.updatePrefs { it.copy(vaultPinSalt = salt, vaultPinHash = hash) }
                    Toast.makeText(this, "PIN-код установлен", Toast.LENGTH_SHORT).show()
                    rebuildUi()
                }
                .setNegativeButton("Отмена", null)
                .show()
        }

        if (repo.prefs.value.hasVaultPin) {
            verifyPinThen(runPrompt)
        } else {
            runPrompt()
        }
    }

    private fun showHiddenVaultManagerDialog() {
        val hidden = repo.apps.value.filter { it.isHidden }.sortedBy { it.sortKey }
        val names = hidden.map { "${it.displayLabel}  (нажми для запуска)" }.toTypedArray()

        val builder = AlertDialog.Builder(this, R.style.Theme_BlackLauncher_Dialog)
            .setTitle("Скрытые приложения (${hidden.size})")
            .setPositiveButton("+ Выбрать скрытые") { _, _ -> showHideAppsMultiPicker() }
            .setNegativeButton("Закрыть", null)

        if (hidden.isEmpty()) {
            builder.setMessage("Список скрытых приложений пуст. Нажми «+ Выбрать скрытые» или удерживай любую иконку в лаунчере.")
        } else {
            builder.setItems(names) { _, which ->
                val app = hidden[which]
                AlertDialog.Builder(this, R.style.Theme_BlackLauncher_Dialog)
                    .setTitle(app.displayLabel)
                    .setItems(arrayOf("Открыть приложение", "Вернуть в общий список")) { _, act ->
                        if (act == 0) {
                            repo.launchApp(this, app)
                        } else {
                            repo.setHidden(app.key, false)
                            rebuildUi()
                        }
                    }
                    .show()
            }
        }
        builder.show()
    }

    private fun showHideAppsMultiPicker() {
        val all = repo.apps.value.sortedBy { it.sortKey }
        val names = all.map { it.displayLabel }.toTypedArray()
        val checked = BooleanArray(all.size) { i -> all[i].isHidden }

        AlertDialog.Builder(this, R.style.Theme_BlackLauncher_Dialog)
            .setTitle("Отметь приложения для скрытия")
            .setMultiChoiceItems(names, checked) { _, which, isChecked ->
                checked[which] = isChecked
            }
            .setPositiveButton("Сохранить") { _, _ ->
                all.forEachIndexed { idx, app ->
                    if (checked[idx] != app.isHidden) {
                        repo.setHidden(app.key, checked[idx])
                    }
                }
                rebuildUi()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun addSectionHeader(title: String, accentColor: Int) {
        contentColumn.addView(TextView(this).apply {
            text = title.uppercase()
            textSize = 11.5f
            letterSpacing = 0.12f
            setTextColor(accentColor)
            alpha = 0.85f
            setPadding(UiKit.dp(this@SettingsActivity, 4f), UiKit.dp(this@SettingsActivity, 14f), 0, UiKit.dp(this@SettingsActivity, 6f))
        })
    }

    private fun addCard(): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = UiKit.dp(this@SettingsActivity, 14f)
            setPadding(p, p, p, p)
            background = UiKit.roundedBg(
                UiKit.COLOR_SURFACE,
                UiKit.dp(this@SettingsActivity, 16f).toFloat(),
                UiKit.COLOR_BORDER,
                UiKit.dp(this@SettingsActivity, 1f)
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiKit.dp(this@SettingsActivity, 4f)
            }
        }
        contentColumn.addView(card)
        return card
    }

    private fun <T> addChoiceRow(
        parent: LinearLayout,
        title: String,
        currentLabel: String,
        choices: List<Pair<String, T>>,
        onChosen: (T) -> Unit
    ) {
        addActionRow(parent, title, currentLabel) {
            AlertDialog.Builder(this, R.style.Theme_BlackLauncher_Dialog)
                .setTitle(title)
                .setItems(choices.map { it.first }.toTypedArray()) { _, which ->
                    onChosen(choices[which].second)
                }
                .show()
        }
    }

    private fun addActionRow(
        parent: LinearLayout,
        title: String,
        subtitle: String,
        accentColor: Int = UiKit.COLOR_TEXT_SECONDARY,
        onClick: () -> Unit
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pv = UiKit.dp(this@SettingsActivity, 10f)
            val ph = UiKit.dp(this@SettingsActivity, 6f)
            setPadding(ph, pv, ph, pv)
            background = UiKit.rippleRounded(Color.TRANSPARENT, UiKit.dp(this@SettingsActivity, 10f).toFloat())
            setOnClickListener { onClick() }
        }
        row.addView(TextView(this).apply {
            text = title
            textSize = 14.5f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
        })
        row.addView(TextView(this).apply {
            text = subtitle
            textSize = 12.5f
            setTextColor(accentColor)
            setPadding(0, UiKit.dp(this@SettingsActivity, 2f), 0, 0)
        })
        parent.addView(row)
    }

    private fun addSwitchRow(
        parent: LinearLayout,
        title: String,
        checked: Boolean,
        onChanged: (Boolean) -> Unit
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val pv = UiKit.dp(this@SettingsActivity, 8f)
            val ph = UiKit.dp(this@SettingsActivity, 6f)
            setPadding(ph, pv, ph, pv)
        }
        val label = TextView(this).apply {
            text = title
            textSize = 14.5f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val sw = SwitchCompat(this).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, isChecked -> onChanged(isChecked) }
        }
        row.addView(label)
        row.addView(sw)
        row.setOnClickListener { sw.toggle() }
        parent.addView(row)
    }

    private fun addButtonRow(parent: LinearLayout, title: String, onClick: () -> Unit) {
        val btn = TextView(this).apply {
            text = title
            textSize = 13.5f
            gravity = Gravity.CENTER
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            val p = UiKit.dp(this@SettingsActivity, 11f)
            setPadding(p, p, p, p)
            background = UiKit.rippleRounded(UiKit.COLOR_PILL, UiKit.dp(this@SettingsActivity, 12f).toFloat(), UiKit.COLOR_BORDER, 1)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiKit.dp(this@SettingsActivity, 8f)
            }
            setOnClickListener { onClick() }
        }
        parent.addView(btn)
    }

    private fun perfModeLabel(mode: PerfMode): String = when (mode) {
        PerfMode.AUTO -> "Авто (умная подстройка)"
        PerfMode.ULTRA_LIGHT -> "Ultra-Light"
        PerfMode.BALANCED -> "Balanced"
        PerfMode.MAX_SMOOTH -> "Max Smooth"
    }

    private fun homeModeLabel(mode: HomeMode): String = when (mode) {
        HomeMode.HYBRID -> "Гибрид (Фокус + классические столы)"
        HomeMode.FOCUS_ONLY -> "Только Фокус-экран"
        HomeMode.CLASSIC_ONLY -> "Только классические столы"
    }

    private fun iconStyleLabel(prefs: LauncherPrefs): String = when (prefs.iconStyle) {
        IconStyle.ORIGINAL -> "Оригинальные цветные"
        IconStyle.OLED_DARK_TINT -> "OLED Dark Tint"
        IconStyle.MONOCHROME -> "Black & Silver Monochrome"
        IconStyle.ICON_PACK -> "Icon Pack (${prefs.iconPackPackage ?: "не выбран"})"
    }

    private fun addSliderRow(
        parent: LinearLayout,
        title: String,
        valueText: (Int) -> String,
        min: Int,
        max: Int,
        current: Int,
        onCommit: (Int) -> Unit
    ) {
        val label = TextView(this).apply {
            text = "$title: ${valueText(current)}"
            textSize = 13f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            setPadding(UiKit.dp(this@SettingsActivity, 6f), UiKit.dp(this@SettingsActivity, 8f), 0, UiKit.dp(this@SettingsActivity, 2f))
        }
        val seek = SeekBar(this).apply {
            this.max = (max - min).coerceAtLeast(1)
            progress = (current - min).coerceIn(0, this.max)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    label.text = "$title: ${valueText(min + p)}"
                }
                override fun onStartTrackingTouch(sb: SeekBar?) = Unit
                override fun onStopTrackingTouch(sb: SeekBar?) {
                    onCommit(min + (sb?.progress ?: 0))
                }
            })
        }
        parent.addView(label)
        parent.addView(seek)
    }

    private fun swipeDownLabel(action: SwipeDownAction): String = when (action) {
        SwipeDownAction.CONTROL_CENTER -> "Встроенная Панель управления"
        SwipeDownAction.NOTIFICATIONS -> "Системная шторка уведомлений"
        SwipeDownAction.SEARCH -> "Быстрый поиск с клавиатурой"
    }

    private fun iconShapeLabel(shape: IconShape): String = when (shape) {
        IconShape.SQUIRCLE -> "Squircle"
        IconShape.CIRCLE -> "Круг (Pixel)"
        IconShape.ROUNDED_SQUARE -> "Скруглённый квадрат"
    }

    companion object {
        const val EXTRA_OPEN_VAULT = "extra_open_vault"
    }
}
