package com.blacklauncher.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import com.blacklauncher.app.R
import com.blacklauncher.app.autotune.PerfProfile
import com.blacklauncher.app.data.BackupManager
import com.blacklauncher.app.data.LauncherRepository
import com.blacklauncher.app.model.AccentTheme
import com.blacklauncher.app.model.AmbientCanvasStyle
import com.blacklauncher.app.model.ClockStyle
import com.blacklauncher.app.model.DoubleTapAction
import com.blacklauncher.app.model.FocusProfileMode
import com.blacklauncher.app.model.FocusSearchPosition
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
import com.blacklauncher.app.util.AiAssistantTarget
import com.blacklauncher.app.util.FocusScheduleResolver
import com.blacklauncher.app.util.PinSecurity
import com.blacklauncher.app.util.SearchProvider
import java.util.Locale

class SettingsActivity : AppCompatActivity() {

    private lateinit var repo: LauncherRepository
    private lateinit var backupManager: BackupManager
    private lateinit var searchInput: EditText
    private lateinit var searchClearBtn: ImageView
    private lateinit var contentColumn: LinearLayout
    private var emptySearchView: TextView? = null
    private var presetsContainer: View? = null

    private var currentSearchQuery: String = ""

    private data class IndexedRow(
        val views: List<View>,
        val searchBlob: String
    )

    private data class IndexedSection(
        val headerView: View,
        val sectionTitleLower: String,
        var cardView: LinearLayout? = null,
        val rows: MutableList<IndexedRow> = ArrayList()
    )

    private val indexedSections = ArrayList<IndexedSection>()
    private var activeSection: IndexedSection? = null

    private val exportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) {
                val res = backupManager.exportToUri(uri)
                res.onSuccess { count ->
                    Toast.makeText(this, "Резервная копия v6 сохранена ($count элементов)", Toast.LENGTH_SHORT).show()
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
            val pv = UiKit.dp(this@SettingsActivity, 12f)
            setPadding(ph, pv, ph, UiKit.dp(this@SettingsActivity, 8f))
            setBackgroundColor(UiKit.COLOR_OLED_BLACK)
        }
        val backBtn = UiKit.buildTopBarBackButton(this) { finish() }
        val titleView = TextView(this).apply {
            text = getString(R.string.settings_title)
            textSize = 18.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            letterSpacing = -0.02f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val guideQuickChip = TextView(this).apply {
            text = "Гид v6"
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER_VERTICAL
            compoundDrawablePadding = UiKit.dp(this@SettingsActivity, 5f)
            val accentCol = repo.prefs.value.resolvedAccentColor
            setTextColor(accentCol)
            setCompoundDrawablesRelative(UiKit.tintedIcon(this@SettingsActivity, R.drawable.ic_book, 13.5f, accentCol), null, null, null)
            val ph = UiKit.dp(this@SettingsActivity, 11f)
            val pv = UiKit.dp(this@SettingsActivity, 7f)
            setPadding(ph, pv, ph, pv)
            background = UiKit.rippleRounded(UiKit.COLOR_SURFACE_ELEVATED, UiKit.dp(this@SettingsActivity, 12f).toFloat(), UiKit.COLOR_BORDER, 1)
            setOnClickListener { showGestureAndFeaturesGuideSheet() }
        }
        topBar.addView(backBtn)
        topBar.addView(titleView)
        topBar.addView(guideQuickChip)
        root.addView(topBar)

        // Instant Bilingual Settings Search Bar right below TopBar
        val searchWrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val mh = UiKit.dp(this@SettingsActivity, 16f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiKit.dp(this@SettingsActivity, 44f)
            ).apply {
                setMargins(mh, UiKit.dp(this@SettingsActivity, 2f), mh, UiKit.dp(this@SettingsActivity, 6f))
            }
            setPadding(UiKit.dp(this@SettingsActivity, 12f), 0, UiKit.dp(this@SettingsActivity, 8f), 0)
            background = UiKit.roundedBg(
                UiKit.COLOR_SURFACE,
                UiKit.dp(this@SettingsActivity, 14f).toFloat(),
                UiKit.COLOR_BORDER,
                UiKit.dp(this@SettingsActivity, 1f)
            )
        }
        val searchIcon = ImageView(this).apply {
            setImageDrawable(ContextCompat.getDrawable(this@SettingsActivity, R.drawable.ic_search))
            alpha = 0.78f
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(this@SettingsActivity, 17f), UiKit.dp(this@SettingsActivity, 17f)).apply {
                marginEnd = UiKit.dp(this@SettingsActivity, 8f)
            }
        }
        searchInput = EditText(this).apply {
            hint = "Поиск настроек: сетка, док, ИИ, FPS, Bento, QSB…"
            setHintTextColor(UiKit.COLOR_TEXT_MUTED)
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            textSize = 13.5f
            background = null
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        }
        searchClearBtn = ImageView(this).apply {
            setImageDrawable(ContextCompat.getDrawable(this@SettingsActivity, R.drawable.ic_close))
            visibility = View.GONE
            val p = UiKit.dp(this@SettingsActivity, 8f)
            setPadding(p, p, p, p)
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(this@SettingsActivity, 34f), UiKit.dp(this@SettingsActivity, 34f))
            setOnClickListener {
                searchInput.setText("")
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.hideSoftInputFromWindow(searchInput.windowToken, 0)
                searchInput.clearFocus()
            }
        }
        searchWrap.addView(searchIcon)
        searchWrap.addView(searchInput)
        searchWrap.addView(searchClearBtn)
        root.addView(searchWrap)

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                currentSearchQuery = s?.toString().orEmpty()
                searchClearBtn.visibility = if (currentSearchQuery.isNotEmpty()) View.VISIBLE else View.GONE
                applySettingsSearchFilter(currentSearchQuery)
            }
        })

        contentColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = UiKit.dp(this@SettingsActivity, 16f)
            setPadding(p, UiKit.dp(this@SettingsActivity, 4f), p, UiKit.dp(this@SettingsActivity, 32f))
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
        indexedSections.clear()
        activeSection = null

        val prefs = repo.prefs.value
        val telemetry = repo.telemetry.value
        val tuning = repo.tuning.value
        val accent = prefs.resolvedAccentColor

        // Top 1-Tap Quick Presets Strip ("⚡ 2 ГБ Турбо", "🌌 Void Glass", "🎯 Фокус-День", "📐 Сетка 5×6")
        presetsContainer = buildQuickPresetsStrip(accent)
        contentColumn.addView(presetsContainer)

        // Empty Search State Banner (shown only when filter matches 0 rows)
        emptySearchView = TextView(this).apply {
            visibility = View.GONE
            textSize = 13.5f
            gravity = Gravity.CENTER
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            val p = UiKit.dp(this@SettingsActivity, 18f)
            setPadding(p, p, p, p)
            background = UiKit.roundedBg(UiKit.COLOR_SURFACE, UiKit.dp(this@SettingsActivity, 14f).toFloat(), UiKit.COLOR_BORDER, 1)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = UiKit.dp(this@SettingsActivity, 8f) }
        }
        contentColumn.addView(emptySearchView)

        // 0. Guide & Black Neural Studio
        addSectionHeader("Гид v6.0 и ИИ-Студия функций (Neural Studio)", accent, "guide tutorial neural studio ai конструктор жесты фишки")
        val neuralCard = addCard()
        addActionRow(
            neuralCard,
            title = "Гид по жестам и фишкам v6.0",
            subtitle = "Интерактивный обзор 2D Bento-карточек, Cover-папок, Фокус-расписаний, ИИ-хэндоффа и кодов Omnibox",
            accentColor = accent,
            keywords = "guide tutorial gestures bento cover folder omnibox шпаргалка обучение жесты"
        ) {
            showGestureAndFeaturesGuideSheet()
        }
        val activeModules = repo.neuralExtensions.value.count { it.enabled }
        addActionRow(
            neuralCard,
            title = "Создать новые функции через нейросеть",
            subtitle = "Активных ИИ-модулей: $activeModules · Офлайн-генератор + импорт из ChatGPT / Gemini / Claude (0 Internet)",
            accentColor = accent,
            keywords = "neural studio ai widgets commands конструктор ии модули"
        ) {
            startActivity(Intent(this, NeuralStudioActivity::class.java))
            WindowAnimationController.applyActivityOpenTransition(this, prefs.windowAnimStyle)
        }
        addSwitchRow(
            neuralCard,
            title = "Авто-сценарии ИИ (заряд, ночной стелс)",
            checked = prefs.autoRulesEnabled,
            keywords = "automation rules battery night stealth автосценарии"
        ) { v ->
            repo.updatePrefs { it.copy(autoRulesEnabled = v) }
        }

        // 1. Smart Hardware Auto-Tuner, Window Animations & Live FPS/RAM HUD
        addSectionHeader("Производительность, HUD и Анимации", accent, "performance fps ram hud animations speed 2gb turbo")
        val autoCard = addCard()
        val ramGb = String.format(Locale.US, "%.1f ГБ", telemetry.totalRamMb / 1024.0)
        val flags = buildList {
            if (telemetry.isLowRamDevice) add("Low-RAM")
            if (telemetry.isPowerSaveMode) add("Энергосбережение")
        }.joinToString(" · ")

        val profTitleView = TextView(this).apply {
            text = "Активный профиль: ${tuning.profile.titleRu}"
            textSize = 14.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(accent)
        }
        val profSubView = TextView(this).apply {
            val extra = if (flags.isNotEmpty()) " · $flags" else ""
            text = "ОЗУ: $ramGb · Экран: ${telemetry.refreshRateHz} Гц · Ядер: ${telemetry.cpuCores}$extra\n" +
                "Кэш иконок: до ${tuning.iconCacheMb} МБ (в ОЗУ ~${repo.iconCache.currentMemoryUsageKb()} КБ) · Анимация: ${tuning.animDurationMs} мс"
            textSize = 12.5f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            setPadding(0, UiKit.dp(this@SettingsActivity, 4f), 0, UiKit.dp(this@SettingsActivity, 10f))
        }
        autoCard.addView(profTitleView)
        autoCard.addView(profSubView)
        registerSearchableViews("profile ram hz cores cache профиль озу герц кэш", profTitleView, profSubView)

        addChoiceRow(
            autoCard,
            title = "Режим производительности",
            currentLabel = perfModeLabel(prefs.perfMode),
            choices = listOf(
                "Авто (рекомендуется)" to PerfMode.AUTO,
                "Ultra-Light (≤2 ГБ ОЗУ, 110 мс)" to PerfMode.ULTRA_LIGHT,
                "Balanced (16 МБ кэш, 165 мс)" to PerfMode.BALANCED,
                "Max Smooth (90/120 Гц пружины)" to PerfMode.MAX_SMOOTH
            ),
            keywords = "performance mode ultra light balanced smooth 2gb ram турбо"
        ) { chosen ->
            repo.updatePrefs { it.copy(perfMode = chosen) }
            rebuildUi()
        }

        addSwitchRow(
            autoCard,
            title = "Живой Developer HUD (FPS · ОЗУ · Профиль)",
            checked = prefs.showFpsRamHud,
            keywords = "fps ram hud developer telemetry счетчик кадров память разработчик"
        ) { v ->
            repo.updatePrefs { it.copy(showFpsRamHud = v) }
        }

        addChoiceRow(
            autoCard,
            title = "Анимация окон (открытие / возврат)",
            currentLabel = prefs.windowAnimStyle.titleRu,
            choices = WindowAnimStyle.entries.map { it.titleRu to it },
            keywords = "window animation transition spring instant анимация окон"
        ) { style ->
            repo.updatePrefs { it.copy(windowAnimStyle = style) }
            rebuildUi()
        }

        val motionOverridden = tuning.profile == PerfProfile.ULTRA_LIGHT || WindowAnimationController.isReducedMotion(this)
        if (motionOverridden) {
            val banner = TextView(this).apply {
                text = "⚡ Ultra-Light / Reduced Motion активен: пружины, каскады, волновой алфавит, OLED-холст и GPU-блюр автоматически отключены для максимальной скорости."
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
            }
            autoCard.addView(banner)
            registerSearchableViews("ultra light reduced motion экономия", banner)
        }

        addSwitchRow(
            autoCard,
            title = "Тактильные пружины нажатия на иконках",
            checked = prefs.springMicroPress,
            keywords = "spring press micro animation пружины нажатие"
        ) { v ->
            repo.updatePrefs { it.copy(springMicroPress = v) }
        }
        addSwitchRow(
            autoCard,
            title = "Каскадное появление списков (GPU)",
            checked = prefs.staggeredEntrances,
            keywords = "stagger cascade entrance gpu каскад списки"
        ) { v ->
            repo.updatePrefs { it.copy(staggeredEntrances = v) }
        }
        addSwitchRow(
            autoCard,
            title = "Волновой алфавит-индекс в App Drawer",
            checked = prefs.waveAlphabetRail,
            keywords = "niagara wave alphabet rail index алфавит волна"
        ) { v ->
            repo.updatePrefs { it.copy(waveAlphabetRail = v) }
        }

        addButtonRow(
            autoCard,
            title = "Перенастроить устройство и очистить кэш иконок",
            keywords = "clear icon cache autotune очистить кэш"
        ) {
            repo.iconCache.clearAll()
            repo.refreshTelemetryAndTuning()
            Toast.makeText(this, "Автонастройка обновлена: ${repo.tuning.value.profile.titleRu}", Toast.LENGTH_SHORT).show()
            rebuildUi()
        }

        // 2. Focus Schedules & QSB Placement (NEW in v6.0)
        addSectionHeader("Фокус-расписания и Быстрый поиск (QSB)", accent, "focus schedule work evening qsb search bar расписание фокус")
        val focusSchedCard = addCard()
        val effectiveMode = FocusScheduleResolver.resolveEffectiveMode(prefs)
        addChoiceRow(
            focusSchedCard,
            title = "Режим Фокус-профиля Избранного",
            currentLabel = "${prefs.focusProfileMode.titleRu} (сейчас: ${effectiveMode.shortRu})",
            choices = FocusProfileMode.entries.map { it.titleRu to it },
            keywords = "focus profile schedule auto work evening minimal фокус профиль расписание работа вечер"
        ) { mode ->
            repo.updatePrefs { it.copy(focusProfileMode = mode) }
            rebuildUi()
        }

        addSliderRow(
            focusSchedCard,
            title = "Начало рабочего фокуса",
            valueText = { String.format(Locale.US, "%02d:00", it) },
            min = 0,
            max = 23,
            current = prefs.workScheduleStartHour,
            keywords = "work start hour time schedule начало рабочего времени часы"
        ) { h ->
            repo.updatePrefs { it.copy(workScheduleStartHour = h) }
        }

        addSliderRow(
            focusSchedCard,
            title = "Конец рабочего фокуса",
            valueText = { String.format(Locale.US, "%02d:00", it) },
            min = 0,
            max = 23,
            current = prefs.workScheduleEndHour,
            keywords = "work end hour time schedule конец рабочего времени часы"
        ) { h ->
            repo.updatePrefs { it.copy(workScheduleEndHour = h) }
        }

        addSwitchRow(
            focusSchedCard,
            title = "Рабочий профиль только по будням (Пн–Пт)",
            checked = prefs.workWeekdaysOnly,
            keywords = "weekdays monday friday weekend будни выходные расписание"
        ) { v ->
            repo.updatePrefs { it.copy(workWeekdaysOnly = v) }
        }

        addChoiceRow(
            focusSchedCard,
            title = "Позиция строки поиска (QSB) на Фокус-экране",
            currentLabel = if (!prefs.showFocusSearch) FocusSearchPosition.HIDDEN.titleRu else prefs.focusSearchPosition.titleRu,
            choices = FocusSearchPosition.entries.map { it.titleRu to it },
            keywords = "qsb search bar position top bottom hidden поиск сверху снизу скрыть"
        ) { pos ->
            repo.updatePrefs {
                it.copy(
                    focusSearchPosition = pos,
                    showFocusSearch = pos != FocusSearchPosition.HIDDEN
                )
            }
            rebuildUi()
        }

        // 3. Zero-Internet AI & Search Handoff (NEW in v6.0)
        addSectionHeader("Поиск, Омнибокс и Zero-Internet ИИ-Хэндофф", accent, "ai search handoff chatgpt claude gemini duckduckgo google omnibox ии поиск")
        val searchAiCard = addCard()
        addSwitchRow(
            searchAiCard,
            title = "Панель «✦ Спросить ИИ» и веб-поиск в App Drawer",
            checked = prefs.showSearchAiHandoff,
            keywords = "ai handoff ask search bar спросить ии панель поиск"
        ) { v ->
            repo.updatePrefs { it.copy(showSearchAiHandoff = v) }
        }

        addChoiceRow(
            searchAiCard,
            title = "Предпочитаемый ИИ-ассистент (0 Internet)",
            currentLabel = prefs.preferredAiTarget.titleRu,
            choices = AiAssistantTarget.entries.map { it.titleRu to it },
            keywords = "ai assistant chatgpt claude gemini deepseek perplexity нейросеть ассистент"
        ) { target ->
            repo.updatePrefs { it.copy(preferredAiTarget = target) }
            rebuildUi()
        }

        addChoiceRow(
            searchAiCard,
            title = "Поисковая система для веб-хэндоффа",
            currentLabel = prefs.searchProvider.titleRu,
            choices = SearchProvider.entries.map { it.titleRu to it },
            keywords = "search engine provider duckduckgo google brave yandex поисковик браузер"
        ) { provider ->
            repo.updatePrefs { it.copy(searchProvider = provider) }
            rebuildUi()
        }

        addSwitchRow(
            searchAiCard,
            title = "Очищать строку поиска после запуска приложения / ИИ",
            checked = prefs.clearSearchOnLaunch,
            keywords = "clear search on launch reset очищать поиск запуск"
        ) { v ->
            repo.updatePrefs { it.copy(clearSearchOnLaunch = v) }
        }

        addSwitchRow(
            searchAiCard,
            title = "Автооткрытие клавиатуры в App Drawer",
            checked = prefs.autoKeyboardInDrawer,
            keywords = "auto keyboard ime drawer клавиатура меню"
        ) { v ->
            repo.updatePrefs { it.copy(autoKeyboardInDrawer = v) }
        }

        // 4. Hybrid Home, 2D Bento Grid & Floating Dock
        addSectionHeader("Главный экран, Сетка Bento и Плавающий Док", accent, "home grid bento dock slots margin главного экрана сетка док")
        val homeCard = addCard()
        val isDefault = GestureActionHelper.isDefaultLauncher(this)
        addActionRow(
            homeCard,
            title = "Лаунчер по умолчанию",
            subtitle = if (isDefault) "Black Launcher активен главным экраном" else "Нажми, чтобы назначить главным экраном",
            accentColor = if (isDefault) UiKit.COLOR_OK else accent,
            keywords = "default home launcher главный экран по умолчанию"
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
            ),
            keywords = "home mode hybrid focus classic гибрид формат стола"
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
            ),
            keywords = "favorites style list grid избранное список сетка"
        ) { style ->
            repo.updatePrefs { it.copy(focusStyle = style) }
            rebuildUi()
        }

        addChoiceRow(
            homeCard,
            title = "Размер сетки классических столов",
            currentLabel = "${prefs.gridCols} × ${prefs.gridRows}",
            choices = listOf(
                "3 × 5 (крупные карточки и иконки)" to (3 to 5),
                "4 × 5 (классический баланс)" to (4 to 5),
                "4 × 6 (универсальная)" to (4 to 6),
                "5 × 6 (высокая вместимость)" to (5 to 6),
                "5 × 7 (максимум плотности)" to (5 to 7)
            ),
            keywords = "grid size columns rows 3x5 4x5 4x6 5x6 5x7 сетка колонки строки"
        ) { (c, r) ->
            repo.updatePrefs { it.copy(gridCols = c, gridRows = r) }
            rebuildUi()
        }

        addSwitchRow(
            homeCard,
            title = "Monarch 20dp адаптивный замок углов Bento-карточек",
            checked = prefs.monarchAdaptiveCardLock,
            keywords = "monarch g2 20dp adaptive corner lock bento карточки скругление"
        ) { v ->
            repo.updatePrefs { it.copy(monarchAdaptiveCardLock = v) }
        }

        addSwitchRow(
            homeCard,
            title = "Показывать нижний Док",
            checked = prefs.showDock,
            keywords = "show dock bottom док панель"
        ) { v ->
            repo.updatePrefs { it.copy(showDock = v) }
        }

        addChoiceRow(
            homeCard,
            title = "Количество слотов в нижнем Доке",
            currentLabel = "${prefs.dockSlotCount} иконок",
            choices = listOf(
                "4 слота (минимализм)" to 4,
                "5 слотов (стандарт)" to 5,
                "6 слотов (расширенный)" to 6,
                "7 слотов (максимум)" to 7
            ),
            keywords = "dock slots count 4 5 6 7 слоты док"
        ) { slots ->
            repo.updatePrefs { it.copy(dockSlotCount = slots) }
            rebuildUi()
        }

        addSliderRow(
            homeCard,
            title = "Нижний отступ капсулы Дока",
            valueText = { "${it}dp" },
            min = 2,
            max = 28,
            current = prefs.dockMarginBottomDp,
            keywords = "dock bottom margin float offset отступ дока снизу"
        ) { v ->
            repo.updatePrefs { it.copy(dockMarginBottomDp = v) }
        }

        addSliderRow(
            homeCard,
            title = "Масштаб иконок в Доке",
            valueText = { "$it%" },
            min = 80,
            max = 120,
            current = prefs.dockIconScalePercent,
            keywords = "dock icon size scale размер иконок в доке"
        ) { v ->
            repo.updatePrefs { it.copy(dockIconScalePercent = v) }
        }

        addSwitchRow(
            homeCard,
            title = "Акцентная подсветка контура Дока",
            checked = prefs.dockAccentTint,
            keywords = "dock accent tint border rim контур дока акцент"
        ) { v ->
            repo.updatePrefs { it.copy(dockAccentTint = v) }
        }

        addSwitchRow(homeCard, "Подписи иконок на рабочих столах", prefs.showHomeLabels, "home labels подписи столы") { v ->
            repo.updatePrefs { it.copy(showHomeLabels = v) }
        }
        addSwitchRow(homeCard, "Подписи иконок в нижнем Доке", prefs.showDockLabels, "dock labels подписи док") { v ->
            repo.updatePrefs { it.copy(showDockLabels = v) }
        }
        addSwitchRow(homeCard, "Числовые бейджи уведомлений (1, 5, 99+)", prefs.numberedBadges, "badges count dots уведомления числа бейджи") { v ->
            repo.updatePrefs { it.copy(numberedBadges = v) }
        }
        addSwitchRow(homeCard, "Liquid-рябь при тапе на пустой экран", prefs.liquidTouchRipple, "liquid ripple touch рябь волна") { v ->
            repo.updatePrefs { it.copy(liquidTouchRipple = v) }
        }
        addSwitchRow(homeCard, "Дзен-режим (монохром + скрыть бейджи)", prefs.zenModeActive, "zen mode monochrome дзен монохром") { v ->
            repo.updatePrefs { it.copy(zenModeActive = v) }
            rebuildUi()
        }
        addSwitchRow(homeCard, "Закрепить раскладку столов (защита от сдвига)", prefs.desktopLocked, "lock desktop layout замок закрепить") { v ->
            repo.updatePrefs { it.copy(desktopLocked = v) }
        }
        addSwitchRow(homeCard, "Свайп-стек карточек на Фокус-экране (Телеметрия / Виджет / Заметка / Плеер)", prefs.widgetStackEnabled, "widget stack deck стек карточек") { v ->
            repo.updatePrefs { it.copy(widgetStackEnabled = v) }
        }
        addSwitchRow(homeCard, "Уведомления в плитках Избранного (Niagara)", prefs.inlineFocusNotifications, "inline notifications preview превью уведомлений") { v ->
            repo.updatePrefs { it.copy(inlineFocusNotifications = v) }
        }
        addSwitchRow(homeCard, "Stealth-капсула (ОЗУ, фонарик, сеть, дзен)", prefs.showStealthCapsule, "stealth capsule torch ram капсула фонарик") { v ->
            repo.updatePrefs { it.copy(showStealthCapsule = v) }
        }
        addSwitchRow(homeCard, "Быстрая заметка на Фокус-экране", prefs.showQuickNote, "quick note pin заметка") { v ->
            repo.updatePrefs { it.copy(showQuickNote = v) }
        }
        addSwitchRow(homeCard, "Панель плеера «Сейчас играет»", prefs.showMediaBar, "media bar player плеер музыка") { v ->
            repo.updatePrefs { it.copy(showMediaBar = v) }
        }
        addSwitchRow(homeCard, "Часы, дата и заряд в шапке", prefs.showClockHeader, "clock header date battery часы шапка заряд") { v ->
            repo.updatePrefs { it.copy(showClockHeader = v) }
        }
        addSwitchRow(homeCard, "Автоповорот рабочего стола", prefs.allowRotation, "rotation landscape поворот экран") { v ->
            repo.updatePrefs { it.copy(allowRotation = v) }
        }

        // 5. Void Spatial OLED Aesthetics, Canvas, Accent, Wallpaper & Icons
        addSectionHeader("Эстетика Void OLED, Пространственный Холст и Иконки", accent, "oled theme canvas stardust monarch glass blur accent icons эстетика холст стекло иконки")
        val themeCard = addCard()

        addChoiceRow(
            themeCard,
            title = "Пространственный OLED-холст (0% Idle CPU)",
            currentLabel = prefs.ambientCanvasStyle.titleRu,
            choices = AmbientCanvasStyle.entries.map { it.titleRu to it },
            keywords = "ambient oled canvas stardust parallax dot matrix monarch contours холст звездная пыль точки контуры"
        ) { style ->
            repo.updatePrefs { it.copy(ambientCanvasStyle = style) }
            rebuildUi()
        }

        val accentHeaderView = TextView(this).apply {
            val hexInfo = prefs.customAccentHex?.let { "Свой HEX ($it)" } ?: prefs.accentTheme.titleRu
            text = "Акцентный цвет OLED: $hexInfo"
            textSize = 14f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setPadding(UiKit.dp(this@SettingsActivity, 6f), UiKit.dp(this@SettingsActivity, 6f), 0, UiKit.dp(this@SettingsActivity, 8f))
        }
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
        themeCard.addView(accentHeaderView)
        themeCard.addView(swatchRow)
        registerSearchableViews("accent color swatch palette акцент цвет палитра", accentHeaderView, swatchRow)

        addActionRow(
            themeCard,
            title = "Свой HEX-цвет акцента (Atelier)",
            subtitle = prefs.customAccentHex ?: "Нажми, чтобы задать любой #RRGGBB (например #00F0FF)",
            accentColor = accent,
            keywords = "custom hex color rgb свой цвет акцент"
        ) {
            promptCustomHexColor(prefs.customAccentHex ?: "#00F0FF")
        }

        addSwitchRow(
            themeCard,
            title = "Адаптивный акцент из обоев (авто-синхронизация)",
            checked = prefs.adaptiveWallpaperAccent,
            keywords = "adaptive wallpaper accent monet палитра обоев"
        ) { v ->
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

        addButtonRow(themeCard, "Подобрать акцент из текущих обоев", "extract wallpaper color обои цвет") {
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
            choices = SurfaceMaterial.entries.map { it.titleRu to it },
            keywords = "surface material pure void oled smoked liquid frosted glass стекло материал фон"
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
                current = prefs.wallpaperDimPercent,
                keywords = "wallpaper dim darkness затемнение обоев"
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
                current = prefs.glassBlurRadius,
                keywords = "gpu blur radius glass блюр размытие стекло"
            ) { v ->
                repo.updatePrefs { it.copy(glassBlurRadius = v) }
            }
        }

        addChoiceRow(
            themeCard,
            title = "Стиль часов на Фокус-экране",
            currentLabel = prefs.clockStyle.titleRu,
            choices = ClockStyle.entries.map { it.titleRu to it },
            keywords = "clock face style stacked minimal mono pill стиль часов циферблат"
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
            current = prefs.clockScalePercent,
            keywords = "clock scale size размер масштаб часов"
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
            ),
            keywords = "icon pack style monochrome tint иконпак стиль иконок монохром"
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
            ),
            keywords = "icon shape squircle circle square форма иконок круг квадрат"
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
            current = prefs.iconScalePercent,
            keywords = "icon scale size размер иконок"
        ) { v ->
            repo.updatePrefs { it.copy(iconScalePercent = v) }
        }

        addSliderRow(
            themeCard,
            title = "Monarch скругление углов (8% квадрат — 50% круг)",
            valueText = { "$it%" },
            min = 8,
            max = 50,
            current = prefs.iconCornerPercent,
            keywords = "monarch corner radius curvature скругление углов"
        ) { v ->
            repo.iconCache.clearAll()
            repo.updatePrefs { it.copy(iconCornerPercent = v) }
        }

        // 5.5 Atelier Granular Detailing & Haptics
        addSectionHeader("Детализация интерфейса и Тактильность (Atelier)", accent, "atelier font padding dock radius opacity stroke haptics шрифт отступы вибрация")
        val atelierCard = addCard()
        addSliderRow(atelierCard, "Масштаб шрифта подписей", { "$it%" }, 80, 125, prefs.fontScalePercent, "font size scale шрифт размер") { v ->
            repo.updatePrefs { it.copy(fontScalePercent = v) }
        }
        addSwitchRow(atelierCard, "Жирный шрифт подписей иконок", prefs.boldLabels, "bold font labels жирный шрифт") { v ->
            repo.updatePrefs { it.copy(boldLabels = v) }
        }
        addSliderRow(atelierCard, "Внешние отступы сетки стола", { "${it}dp" }, 4, 28, prefs.gridPaddingDp, "grid padding margin отступы сетки") { v ->
            repo.updatePrefs { it.copy(gridPaddingDp = v) }
        }
        addSliderRow(atelierCard, "Скругление капсулы Дока", { "${it}dp" }, 10, 38, prefs.dockRadiusDp, "dock corner radius скругление дока") { v ->
            repo.updatePrefs { it.copy(dockRadiusDp = v) }
        }
        addSliderRow(atelierCard, "Непрозрачность фона Дока", { "$it%" }, 35, 100, prefs.dockOpacityPercent, "dock opacity alpha прозрачность дока") { v ->
            repo.updatePrefs { it.copy(dockOpacityPercent = v) }
        }
        addSliderRow(atelierCard, "Яркость контуров карточек и стекла", { "$it%" }, 0, 100, prefs.cardStrokeAlphaPercent, "card border stroke specular rim контур яркость") { v ->
            repo.updatePrefs { it.copy(cardStrokeAlphaPercent = v) }
        }
        addSwitchRow(atelierCard, "Тактильный виброотклик (Haptics)", prefs.hapticFeedback, "haptic vibration тактильный виброотклик") { v ->
            repo.updatePrefs { it.copy(hapticFeedback = v) }
        }
        addSwitchRow(
            atelierCard,
            title = "Тактильный отклик краёв списка и алфавита",
            checked = prefs.scrollEdgeHaptics,
            keywords = "scroll edge haptics overscroll rail вибрация края прокрутки алфавит"
        ) { v ->
            repo.updatePrefs { it.copy(scrollEdgeHaptics = v) }
        }

        // 6. Gestures & Optional Services
        addSectionHeader("Жесты и Службы", accent, "gestures swipe double tap home accessibility notifications жесты свайп службы")
        val gestureCard = addCard()

        addChoiceRow(
            gestureCard,
            title = "Свайп вниз на рабочем столе",
            currentLabel = swipeDownLabel(prefs.swipeDownAction),
            choices = listOf(
                "Встроенная Панель управления (звук, яркость, тумблеры)" to SwipeDownAction.CONTROL_CENTER,
                "Системная шторка уведомлений" to SwipeDownAction.NOTIFICATIONS,
                "Быстрый поиск с клавиатурой" to SwipeDownAction.SEARCH
            ),
            keywords = "swipe down control center notifications свайп вниз шторка панель"
        ) { act ->
            repo.updatePrefs { it.copy(swipeDownAction = act) }
            rebuildUi()
        }

        addChoiceRow(
            gestureCard,
            title = "Двойной тап по пустому экрану",
            currentLabel = prefs.doubleTapAction.titleRu,
            choices = DoubleTapAction.entries.map { it.titleRu to it },
            keywords = "double tap lock screen blackout двойной тап блокировка"
        ) { act ->
            repo.updatePrefs { it.copy(doubleTapAction = act, doubleTapLock = act == DoubleTapAction.LOCK_SCREEN) }
            rebuildUi()
        }

        addChoiceRow(
            gestureCard,
            title = "Кнопка Home на главном экране",
            currentLabel = prefs.homeKeyAction.titleRu,
            choices = HomeKeyAction.entries.map { it.titleRu to it },
            keywords = "home key button action кнопка домой"
        ) { act ->
            repo.updatePrefs { it.copy(homeKeyAction = act) }
            rebuildUi()
        }

        val notifActive = BlackNotificationListener.isEnabled(this)
        addActionRow(
            gestureCard,
            title = "Точки уведомлений и медиа-плеер",
            subtitle = if (notifActive) "Включено (Notification Listener активен)" else "Выключено — нажми для настройки",
            accentColor = if (notifActive) UiKit.COLOR_OK else UiKit.COLOR_TEXT_SECONDARY,
            keywords = "notification listener dots media доступ к уведомлениям точки плеер"
        ) {
            showServiceDisclosureDialog(
                title = "Доступ к точкам уведомлений и плееру",
                explanation = "Black Launcher использует системный Notification Listener для показа бейджей, живого превью уведомлений в Bento-карточках и на Фокус-экране, а также панели «Сейчас играет».\n\n" +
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
            accentColor = if (accActive) UiKit.COLOR_OK else UiKit.COLOR_TEXT_SECONDARY,
            keywords = "accessibility service lock shade специальные возможности блокировка шторка"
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

        // 7. Hidden Apps Vault & PIN
        addSectionHeader("Скрытые приложения (Hidden Vault)", accent, "hidden vault pin lock secret скрытые приложения пин пароль")
        val vaultCard = addCard()
        val hiddenCount = repo.apps.value.count { it.isHidden }
        addActionRow(
            vaultCard,
            title = "Открыть скрытые приложения ($hiddenCount)",
            subtitle = if (prefs.hasVaultPin) "Защищено PIN-кодом · также доступно по #vault в поиске" else "PIN-код не задан · нажми для управления",
            keywords = "hidden apps vault open скрытые хранилище"
        ) {
            openHiddenVaultWithAuth()
        }
        addActionRow(
            vaultCard,
            title = if (prefs.hasVaultPin) "Сменить PIN-код хранилища" else "Установить PIN-код (4–8 цифр)",
            subtitle = "Хранится локально в виде солёного SHA-256 хеша",
            keywords = "pin password sha256 пин код пароль"
        ) {
            promptSetPin()
        }
        if (prefs.hasVaultPin) {
            addActionRow(
                vaultCard,
                title = "Удалить PIN-код",
                subtitle = "Снять блокировку паролем со скрытых приложений",
                accentColor = UiKit.COLOR_DANGER,
                keywords = "remove delete pin удалить пин"
            ) {
                verifyPinThen {
                    repo.updatePrefs { it.copy(vaultPinSalt = null, vaultPinHash = null) }
                    Toast.makeText(this, "PIN-код удалён", Toast.LENGTH_SHORT).show()
                    rebuildUi()
                }
            }
        }

        // 8. Backup & Restore (SAF JSON v6)
        addSectionHeader("Резервное копирование (JSON v6)", accent, "backup restore export import json бэкап экспорт импорт копия")
        val backupCard = addCard()
        addActionRow(
            backupCard,
            title = "Экспорт настроек и столов в JSON",
            subtitle = "Сохраняет 2D Bento-карточки, Фокус-расписания, #теги, Cover-папки, ИИ-модули, заметки и виджеты",
            keywords = "export backup json save экспорт сохранить"
        ) {
            exportLauncher.launch("black-launcher-v6-backup.json")
        }
        addActionRow(
            backupCard,
            title = "Импорт из JSON-файла",
            subtitle = "Восстанавливает столы, Bento-размеры, #теги, ИИ-модули и настройки (совместимо с v1–v6)",
            keywords = "import restore json load импорт восстановить"
        ) {
            importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        }

        contentColumn.addView(TextView(this).apply {
            text = "Black Launcher v6.1.0 · Obsidian Precision\n0 разрешений на Интернет и Камеру · 100% офлайн"
            textSize = 11.5f
            gravity = Gravity.CENTER
            setTextColor(UiKit.COLOR_TEXT_MUTED)
            setPadding(0, UiKit.dp(this@SettingsActivity, 20f), 0, 0)
        })

        if (currentSearchQuery.isNotEmpty()) {
            applySettingsSearchFilter(currentSearchQuery)
        }
    }

    private fun buildQuickPresetsStrip(accent: Int): View {
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiKit.dp(this@SettingsActivity, 4f)
            }
        }
        wrapper.addView(TextView(this).apply {
            text = "БЫСТРЫЕ ПРЕСЕТЫ В 1 ТАП"
            textSize = 10.5f
            letterSpacing = 0.12f
            setTextColor(accent)
            alpha = 0.88f
            setPadding(UiKit.dp(this@SettingsActivity, 4f), UiKit.dp(this@SettingsActivity, 4f), 0, UiKit.dp(this@SettingsActivity, 6f))
        })

        val scroller = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        fun addPresetChip(iconRes: Int, title: String, subtitle: String, onApply: () -> Unit) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                val ph = UiKit.dp(this@SettingsActivity, 11f)
                val pv = UiKit.dp(this@SettingsActivity, 10f)
                setPadding(ph, pv, UiKit.dp(this@SettingsActivity, 13f), pv)
                background = UiKit.rippleRounded(
                    UiKit.COLOR_SURFACE_ELEVATED,
                    UiKit.dp(this@SettingsActivity, 15f).toFloat(),
                    UiKit.COLOR_BORDER,
                    1
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = UiKit.dp(this@SettingsActivity, 8f)
                }
                setOnClickListener {
                    onApply()
                    rebuildUi()
                }
            }
            val iconWell = ImageView(this).apply {
                val s = UiKit.dp(this@SettingsActivity, 32f)
                val p = UiKit.dp(this@SettingsActivity, 7.5f)
                setPadding(p, p, p, p)
                setImageDrawable(UiKit.tintedIcon(this@SettingsActivity, iconRes, 17f, accent))
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                background = UiKit.accentTintedPill(accent, s / 2f, fillAlpha = 28, strokeAlpha = 70)
                layoutParams = LinearLayout.LayoutParams(s, s).apply {
                    marginEnd = UiKit.dp(this@SettingsActivity, 10f)
                }
            }
            val textCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            textCol.addView(TextView(this).apply {
                text = title
                textSize = 13f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                maxLines = 1
            })
            textCol.addView(TextView(this).apply {
                text = subtitle
                textSize = 10.5f
                setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                maxLines = 1
                setPadding(0, UiKit.dp(this@SettingsActivity, 1.5f), 0, 0)
            })
            card.addView(iconWell)
            card.addView(textCol)
            row.addView(card)
        }

        addPresetChip(R.drawable.ic_bolt, "2 ГБ Турбо", "0 мс · Чистый OLED · Мин. ОЗУ") {
            repo.updatePrefs {
                it.copy(
                    perfMode = PerfMode.ULTRA_LIGHT,
                    surfaceMaterial = SurfaceMaterial.PURE_VOID_OLED,
                    wallpaperMode = WallpaperMode.TRUE_OLED_BLACK,
                    ambientCanvasStyle = AmbientCanvasStyle.NONE,
                    windowAnimStyle = WindowAnimStyle.INSTANT_ZERO,
                    springMicroPress = false,
                    staggeredEntrances = false,
                    waveAlphabetRail = false,
                    liquidTouchRipple = false
                )
            }
            Toast.makeText(this, "Пресет «2 ГБ Турбо» применён", Toast.LENGTH_SHORT).show()
        }

        addPresetChip(R.drawable.ic_layers, "Void Glass", "Матовое стекло · Контуры Monarch") {
            repo.updatePrefs {
                it.copy(
                    perfMode = PerfMode.AUTO,
                    surfaceMaterial = SurfaceMaterial.LIQUID_FROSTED_GLASS,
                    wallpaperMode = WallpaperMode.DIMMED_WALLPAPER,
                    ambientCanvasStyle = AmbientCanvasStyle.MONARCH_CONTOURS,
                    monarchAdaptiveCardLock = true,
                    dockAccentTint = true,
                    springMicroPress = true,
                    waveAlphabetRail = true
                )
            }
            Toast.makeText(this, "Пресет «Void Glass» применён", Toast.LENGTH_SHORT).show()
        }

        addPresetChip(R.drawable.ic_target, "Фокус-День", "Авто 09–18 · QSB снизу · Стек") {
            repo.updatePrefs {
                it.copy(
                    homeMode = HomeMode.HYBRID,
                    focusProfileMode = FocusProfileMode.AUTO_SCHEDULE,
                    workScheduleStartHour = 9,
                    workScheduleEndHour = 18,
                    workWeekdaysOnly = true,
                    focusSearchPosition = FocusSearchPosition.BOTTOM,
                    showFocusSearch = true,
                    widgetStackEnabled = true,
                    inlineFocusNotifications = true
                )
            }
            Toast.makeText(this, "Пресет «Фокус-День» применён", Toast.LENGTH_SHORT).show()
        }

        addPresetChip(R.drawable.ic_grid_view, "Сетка 5×6", "2D Bento · Док 6 слотов") {
            repo.updatePrefs {
                it.copy(
                    gridCols = 5,
                    gridRows = 6,
                    dockSlotCount = 6,
                    monarchAdaptiveCardLock = true,
                    showHomeLabels = true
                )
            }
            Toast.makeText(this, "Пресет «Сетка 5×6» применён", Toast.LENGTH_SHORT).show()
        }

        scroller.addView(row)
        wrapper.addView(scroller)
        return wrapper
    }

    private fun showGestureAndFeaturesGuideSheet() {
        val accent = repo.prefs.value.resolvedAccentColor
        val sheet = OledBottomSheetDialog(this, accent)
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        container.addView(TextView(this).apply {
            text = "Гид по жестам и фишкам v6.0"
            textSize = 18.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setPadding(0, 0, 0, UiKit.dp(this@SettingsActivity, 4f))
        })
        container.addView(TextView(this).apply {
            text = "Void Synthesis Edition · 100% офлайн и без разрешений на Интернет"
            textSize = 12f
            setTextColor(accent)
            setPadding(0, 0, 0, UiKit.dp(this@SettingsActivity, 12f))
        })

        fun addGuideCard(tag: String, title: String, bullets: String) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                val p = UiKit.dp(this@SettingsActivity, 12f)
                setPadding(p, p, p, p)
                background = UiKit.roundedBg(
                    UiKit.COLOR_PILL,
                    UiKit.dp(this@SettingsActivity, 14f).toFloat(),
                    UiKit.COLOR_BORDER,
                    1
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiKit.dp(this@SettingsActivity, 8f) }
            }
            card.addView(TextView(this).apply {
                text = tag
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                letterSpacing = 0.1f
                setTextColor(accent)
            })
            card.addView(TextView(this).apply {
                text = title
                textSize = 14.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                setPadding(0, UiKit.dp(this@SettingsActivity, 2f), 0, UiKit.dp(this@SettingsActivity, 5f))
            })
            card.addView(TextView(this).apply {
                text = bullets
                textSize = 12.5f
                setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                setLineSpacing(UiKit.dp(this@SettingsActivity, 2f).toFloat(), 1f)
            })
            container.addView(card)
        }

        addGuideCard(
            tag = "01 · ЖЕСТЫ И 4 СТОЛПА ОБЗОРА",
            title = "Мгновенная навигация одной рукой",
            bullets = "• Свайп вверх — плавный App Drawer с волновым алфавитом Niagara.\n" +
                "• Свайп вниз — встроенная Панель управления или системная шторка.\n" +
                "• Двойной тап по фону — блокировка экрана / OLED Blackout.\n" +
                "• Долгий тап по фону (или щипок) — Обзор и 4 Столпа: Ателье/Холст, Мультивыбор в папку, Виджеты и ИИ."
        )
        addGuideCard(
            tag = "02 · 2D BENTO И COVER-ПАПКИ",
            title = "Живые карточки с углами Monarch 20dp",
            bullets = "• Удерживай иконку или папку на столе → выбери 1×1, 2×1, 1×2, 2×2 или нажми «⤢ Растянуть вручную» за 4 грани!\n" +
                "• Карточка 2×2 приложения показывает живое уведомление и до 2 быстрых ярлыков.\n" +
                "• Карточка 2×2 папки запускает до 6 приложений прямо в 1 тап без открытия диалога!\n" +
                "• Режим Cover-папки: тап — запуск 1-го приложения, свайп вверх по папке — открыть всю папку."
        )
        addGuideCard(
            tag = "03 · ФОКУС-РАСПИСАНИЯ",
            title = "Умный контекст: Авто · Работа · Вечер · Мин",
            bullets = "• Переключай чипы рядом с «ИЗБРАННОЕ» на Фокус-экране в 1 тап.\n" +
                "• В режиме «Авто» лаунчер сам меняет набор приложений между Работой и Вечером по расписанию (включая ночные смены и будни).\n" +
                "• В меню любой иконки можно закрепить её фокус-корзину (Всегда / Работа / Вечер) и #теги."
        )
        addGuideCard(
            tag = "04 · ZERO-INTERNET ИИ И OMNIBOX",
            title = "Спросить ИИ и швейцарские инструменты",
            bullets = "• Введи запрос в поиске → нажми «✦ Спросить ИИ» (передаёт текст в ChatGPT / Claude / Gemini / DeepSeek или браузер при 0 разрешений на Интернет!).\n" +
                "• #00E5FF — инспектор цвета · 0xff / 0b1010 — конвертер систем счисления · + текст — быстрая заметка · 1500*0.15 — калькулятор · #vault — скрытый сейф."
        )

        container.addView(TextView(this).apply {
            text = "Понятно, к рабочему столу"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(UiKit.COLOR_OLED_BLACK)
            val p = UiKit.dp(this@SettingsActivity, 12f)
            setPadding(p, p, p, p)
            background = UiKit.rippleRounded(accent, UiKit.dp(this@SettingsActivity, 14f).toFloat())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = UiKit.dp(this@SettingsActivity, 4f) }
            setOnClickListener { sheet.dismiss() }
        })

        sheet.setSheetContent(container)
        sheet.show()
    }

    private fun applySettingsSearchFilter(rawQuery: String) {
        val tokens = rawQuery.trim()
            .lowercase(Locale.ROOT)
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }

        presetsContainer?.visibility = if (tokens.isEmpty()) View.VISIBLE else View.GONE

        if (tokens.isEmpty()) {
            emptySearchView?.visibility = View.GONE
            for (sec in indexedSections) {
                sec.headerView.visibility = View.VISIBLE
                sec.cardView?.visibility = View.VISIBLE
                for (row in sec.rows) {
                    for (v in row.views) v.visibility = View.VISIBLE
                }
            }
            return
        }

        var visibleRowsTotal = 0
        for (sec in indexedSections) {
            val sectionMatchesAll = tokens.all { sec.sectionTitleLower.contains(it) }
            var anyRowVisible = false
            for (row in sec.rows) {
                val matched = sectionMatchesAll || tokens.all { tok ->
                    row.searchBlob.contains(tok) || sec.sectionTitleLower.contains(tok)
                }
                val vis = if (matched) View.VISIBLE else View.GONE
                for (v in row.views) v.visibility = vis
                if (matched) {
                    anyRowVisible = true
                    visibleRowsTotal++
                }
            }
            val secVis = if (anyRowVisible) View.VISIBLE else View.GONE
            sec.headerView.visibility = secVis
            sec.cardView?.visibility = secVis
        }

        emptySearchView?.apply {
            if (visibleRowsTotal == 0) {
                text = "По запросу «${rawQuery.trim()}» настройки не найдены.\nПопробуй: сетка, док, Bento, ИИ, FPS, фокус, холст"
                visibility = View.VISIBLE
            } else {
                visibility = View.GONE
            }
        }
    }

    private fun registerSearchableViews(keywords: String, vararg views: View) {
        val sec = activeSection ?: return
        val extractedText = buildString {
            append(keywords)
            for (v in views) {
                if (v is TextView) {
                    append(' ')
                    append(v.text)
                }
            }
        }.lowercase(Locale.ROOT)
        sec.rows.add(IndexedRow(views.toList(), extractedText))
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

    private fun addSectionHeader(title: String, accentColor: Int, keywords: String = "") {
        val header = TextView(this).apply {
            text = title.uppercase()
            textSize = 11.5f
            letterSpacing = 0.12f
            setTextColor(accentColor)
            alpha = 0.85f
            setPadding(UiKit.dp(this@SettingsActivity, 4f), UiKit.dp(this@SettingsActivity, 14f), 0, UiKit.dp(this@SettingsActivity, 6f))
        }
        contentColumn.addView(header)
        val sec = IndexedSection(
            headerView = header,
            sectionTitleLower = "$title $keywords".lowercase(Locale.ROOT)
        )
        indexedSections.add(sec)
        activeSection = sec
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
        activeSection?.cardView = card
        return card
    }

    private fun <T> addChoiceRow(
        parent: LinearLayout,
        title: String,
        currentLabel: String,
        choices: List<Pair<String, T>>,
        keywords: String = "",
        onChosen: (T) -> Unit
    ) {
        val allChoiceLabels = choices.joinToString(" ") { it.first }
        addActionRow(
            parent = parent,
            title = title,
            subtitle = currentLabel,
            keywords = "$keywords $allChoiceLabels"
        ) {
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
        keywords: String = "",
        onClick: () -> Unit
    ) {
        val divider = if (parent.childCount > 0) {
            UiKit.hairlineDivider(this, marginHorizontalDp = 6f).also { parent.addView(it) }
        } else null
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val pv = UiKit.dp(this@SettingsActivity, 11f)
            val ph = UiKit.dp(this@SettingsActivity, 6f)
            setPadding(ph, pv, ph, pv)
            background = UiKit.rippleRounded(Color.TRANSPARENT, UiKit.dp(this@SettingsActivity, 10f).toFloat())
            setOnClickListener { onClick() }
        }
        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiKit.dp(this@SettingsActivity, 8f)
            }
        }
        textCol.addView(TextView(this).apply {
            text = title
            textSize = 14.5f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
        })
        textCol.addView(TextView(this).apply {
            text = subtitle
            textSize = 12.5f
            setTextColor(accentColor)
            setPadding(0, UiKit.dp(this@SettingsActivity, 2f), 0, 0)
        })
        row.addView(textCol)
        row.addView(ImageView(this).apply {
            setImageDrawable(UiKit.tintedIcon(this@SettingsActivity, R.drawable.ic_chevron_right, 16f, UiKit.COLOR_TEXT_MUTED))
            alpha = 0.7f
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(this@SettingsActivity, 16f), UiKit.dp(this@SettingsActivity, 16f))
        })
        parent.addView(row)
        activeSection?.rows?.add(
            IndexedRow(
                views = listOfNotNull(divider, row),
                searchBlob = "$title $subtitle $keywords".lowercase(Locale.ROOT)
            )
        )
    }

    private fun addSwitchRow(
        parent: LinearLayout,
        title: String,
        checked: Boolean,
        keywords: String = "",
        onChanged: (Boolean) -> Unit
    ) {
        val divider = if (parent.childCount > 0) {
            UiKit.hairlineDivider(this, marginHorizontalDp = 6f).also { parent.addView(it) }
        } else null
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val pv = UiKit.dp(this@SettingsActivity, 9f)
            val ph = UiKit.dp(this@SettingsActivity, 6f)
            setPadding(ph, pv, ph, pv)
        }
        val label = TextView(this).apply {
            text = title
            textSize = 14f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiKit.dp(this@SettingsActivity, 10f)
            }
        }
        val sw = SwitchCompat(this).apply {
            isChecked = checked
            UiKit.styleSwitch(this, repo.prefs.value.resolvedAccentColor)
            setOnCheckedChangeListener { _, isChecked -> onChanged(isChecked) }
        }
        row.addView(label)
        row.addView(sw)
        row.setOnClickListener { sw.toggle() }
        parent.addView(row)
        activeSection?.rows?.add(
            IndexedRow(
                views = listOfNotNull(divider, row),
                searchBlob = "$title $keywords".lowercase(Locale.ROOT)
            )
        )
    }

    private fun addButtonRow(
        parent: LinearLayout,
        title: String,
        keywords: String = "",
        onClick: () -> Unit
    ) {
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
        activeSection?.rows?.add(
            IndexedRow(
                views = listOf(btn),
                searchBlob = "$title $keywords".lowercase(Locale.ROOT)
            )
        )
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
        keywords: String = "",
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
            UiKit.styleSeekBar(this, repo.prefs.value.resolvedAccentColor)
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
        activeSection?.rows?.add(
            IndexedRow(
                views = listOf(label, seek),
                searchBlob = "$title $keywords".lowercase(Locale.ROOT)
            )
        )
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
