package com.blacklauncher.app.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import com.blacklauncher.app.R
import com.blacklauncher.app.autotune.PerfProfile
import com.blacklauncher.app.autotune.PerformanceAutoTuner
import com.blacklauncher.app.autotune.TuningConfig
import com.blacklauncher.app.icons.IconCache
import com.blacklauncher.app.model.AppEntry
import com.blacklauncher.app.model.ClockStyle
import com.blacklauncher.app.model.FocusProfileMode
import com.blacklauncher.app.model.FocusSearchPosition
import com.blacklauncher.app.model.FocusStyle
import com.blacklauncher.app.model.HomeItem
import com.blacklauncher.app.model.LauncherPrefs
import com.blacklauncher.app.neural.ExtensionKind
import com.blacklauncher.app.neural.NeuralExtension
import com.blacklauncher.app.services.BlackNotificationListener
import com.blacklauncher.app.services.MediaSnapshot
import com.blacklauncher.app.util.FocusScheduleResolver
import com.blacklauncher.app.widgets.AppWidgetController
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FocusPageView(
    context: Context,
    private val iconCache: IconCache,
    private val widgetController: AppWidgetController,
    private val dragController: WorkspaceDragController,
    private val anchoredPopup: AnchoredIconPopup
) : LinearLayout(context) {

    var onLaunchApp: ((AppEntry, View) -> Unit)? = null
    var onOpenSearch: (() -> Unit)? = null
    var onOpenSettings: (() -> Unit)? = null
    var onOpenFavoritesSetup: (() -> Unit)? = null
    var onSelectFocusProfileMode: ((FocusProfileMode) -> Unit)? = null
    var onOpenQuickNote: (() -> Unit)? = null
    var onOpenNeuralStudio: (() -> Unit)? = null
    var onPickWidget: (() -> Unit)? = null
    var onBoostRam: (() -> Unit)? = null
    var onToggleTorch: (() -> Unit)? = null
    var onOpenWifiPanel: (() -> Unit)? = null
    var onToggleZen: (() -> Unit)? = null
    var onMediaOpenPlayer: (() -> Unit)? = null
    var onMediaPrev: (() -> Unit)? = null
    var onMediaToggle: (() -> Unit)? = null
    var onMediaNext: (() -> Unit)? = null
    var onRebindWidget: ((HomeItem.Widget) -> Unit)? = null
    var onWidgetLongPress: ((HomeItem.Widget) -> Unit)? = null
    var onDoubleTapEmpty: (() -> Unit)? = null
    var onLongPressEmpty: (() -> Unit)? = null
    var onEmptyTapAt: ((Float, Float) -> Unit)? = null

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

    private val contentRow: LinearLayout
    private val leftColumn: LinearLayout
    private val rightColumn: LinearLayout

    private val headerBox: FrameLayout
    private val stealthCapsule: StealthCapsuleView
    private val widgetStackView: FocusWidgetStackView
    private val mediaBar: MediaBarView
    private val neuralContainer: LinearLayout
    private val widgetContainer: FrameLayout
    private val favoritesHeaderRow: LinearLayout
    private val favoritesHeader: TextView
    private val focusProfileChipRow: LinearLayout
    private val focusProfileChips = LinkedHashMap<FocusProfileMode, TextView>()
    private val favoritesContainer: LinearLayout
    private val quickNotePill: LinearLayout
    private val quickNoteText: TextView
    private val searchPill: LinearLayout

    private var lastRawFavorites: List<AppEntry> = emptyList()
    private var lastAppTags: Map<String, Set<String>> = emptyMap()
    private var lastResolvedFocusMode: FocusProfileMode? = null

    private var activeDateViews: List<TextView> = emptyList()
    private var activeDayView: TextView? = null
    private var activeBatteryView: TextView? = null
    private var lastClockStyle: ClockStyle? = null
    private var lastClockScale: Int = -1
    private var lastClockAccent: Int = 0
    private var lastLandscape: Boolean = false
    private var lastClockMaterial: com.blacklauncher.app.model.SurfaceMaterial? = null

    private var batteryPercent: Int = -1
    private var isCharging: Boolean = false
    private var receiverRegistered = false
    private var hasPlayedEntrance = false
    private var lastAccentColor: Int = UiKit.COLOR_ACCENT
    private var lastPrefs: LauncherPrefs = LauncherPrefs()
    private var lastTuning: TuningConfig = PerformanceAutoTuner.configFor(PerfProfile.BALANCED)

    private val batteryAndTimeReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                        status == BatteryManager.BATTERY_STATUS_FULL
                    if (level >= 0 && scale > 0) {
                        batteryPercent = (level * 100) / scale
                        updateDateAndBattery()
                    }
                }
                Intent.ACTION_TIME_TICK, Intent.ACTION_DATE_CHANGED -> {
                    updateDateAndBattery()
                    refreshScheduledFocusIfBoundaryCrossed()
                }
            }
        }
    }

    init {
        orientation = VERTICAL
        val padH = UiKit.dp(context, 18f)
        setPadding(padH, UiKit.dp(context, 10f), padH, UiKit.dp(context, 6f))

        contentRow = LinearLayout(context).apply {
            orientation = VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }
        leftColumn = LinearLayout(context).apply {
            orientation = VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        rightColumn = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }

        // Dynamic Lockscreen-grade Clock Header (4 styles)
        headerBox = FrameLayout(context).apply {
            setPadding(UiKit.dp(context, 2f), UiKit.dp(context, 2f), UiKit.dp(context, 2f), UiKit.dp(context, 10f))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        leftColumn.addView(headerBox)

        // Stealth HUD & Quick Toolbox Capsule
        stealthCapsule = StealthCapsuleView(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiKit.dp(context, 10f)
            }
            onBoostRam = { this@FocusPageView.onBoostRam?.invoke() }
            onToggleTorch = { this@FocusPageView.onToggleTorch?.invoke() }
            onOpenWifiPanel = { this@FocusPageView.onOpenWifiPanel?.invoke() }
            onToggleZen = { this@FocusPageView.onToggleZen?.invoke() }
        }
        leftColumn.addView(stealthCapsule)

        // Niagara / Smart Launcher Swipeable Focus Widget Stack (v5 flagship deck)
        widgetStackView = FocusWidgetStackView(context).apply {
            visibility = View.GONE
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiKit.dp(context, 10f)
            }
            onEditNote = { this@FocusPageView.onOpenQuickNote?.invoke() }
            onOpenNeuralStudio = { this@FocusPageView.onOpenNeuralStudio?.invoke() }
            onPickWidget = { this@FocusPageView.onPickWidget?.invoke() }
            onBoostRam = { this@FocusPageView.onBoostRam?.invoke() }
            onRebindWidget = { w -> this@FocusPageView.onRebindWidget?.invoke(w) }
            onWidgetLongPress = { w -> this@FocusPageView.onWidgetLongPress?.invoke(w) }
            onMediaOpenPlayer = { this@FocusPageView.onMediaOpenPlayer?.invoke() }
            onMediaPrev = { this@FocusPageView.onMediaPrev?.invoke() }
            onMediaToggle = { this@FocusPageView.onMediaToggle?.invoke() }
            onMediaNext = { this@FocusPageView.onMediaNext?.invoke() }
        }
        leftColumn.addView(widgetStackView)

        // Passive OLED Media Now-Playing Bar (hidden when idle or when Widget Stack active)
        mediaBar = MediaBarView(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiKit.dp(context, 10f)
            }
            onOpenPlayer = { this@FocusPageView.onMediaOpenPlayer?.invoke() }
            onPrev = { this@FocusPageView.onMediaPrev?.invoke() }
            onTogglePlay = { this@FocusPageView.onMediaToggle?.invoke() }
            onNext = { this@FocusPageView.onMediaNext?.invoke() }
        }
        leftColumn.addView(mediaBar)

        // Focus-pinned AI Neural Micro-Widgets container
        neuralContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            visibility = View.GONE
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiKit.dp(context, 8f)
            }
        }
        leftColumn.addView(neuralContainer)

        // Optional Top Focus Widget Slot (capped at 132dp height)
        widgetContainer = FrameLayout(context).apply {
            visibility = View.GONE
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiKit.dp(context, 10f)
            }
        }
        leftColumn.addView(widgetContainer)

        // Focus Favorites Header + 1-Tap Focus Schedule Profile Switcher (Авто · Работа · Вечер · Все · Мин)
        favoritesHeaderRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiKit.dp(context, 8f)
            }
        }
        favoritesHeader = TextView(context).apply {
            text = "ИЗБРАННОЕ"
            textSize = 10.5f
            letterSpacing = 0.12f
            setTextColor(UiKit.COLOR_TEXT_MUTED)
            setPadding(UiKit.dp(context, 4f), 0, UiKit.dp(context, 8f), 0)
        }
        val profileScroll = object : HorizontalScrollView(context) {
            override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
                if (canScrollHorizontally(-1) || canScrollHorizontally(1)) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                return super.onInterceptTouchEvent(ev)
            }
        }.apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        focusProfileChipRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val pad = UiKit.dp(context, 3f)
            setPadding(pad, pad, pad, pad)
            background = UiKit.roundedBg(
                UiKit.COLOR_SURFACE_ELEVATED,
                UiKit.dp(context, 14f).toFloat(),
                UiKit.COLOR_BORDER,
                UiKit.dp(context, 1f)
            )
        }
        val chipOrder = listOf(
            FocusProfileMode.AUTO_SCHEDULE,
            FocusProfileMode.WORK,
            FocusProfileMode.EVENING,
            FocusProfileMode.ALL,
            FocusProfileMode.MINIMAL
        )
        chipOrder.forEachIndexed { idx, mode ->
            val chip = TextView(context).apply {
                text = mode.shortRu
                textSize = 10.5f
                gravity = Gravity.CENTER
                maxLines = 1
                val ph = UiKit.dp(context, 9f)
                val pv = UiKit.dp(context, 5f)
                setPadding(ph, pv, ph, pv)
                layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    if (idx > 0) marginStart = UiKit.dp(context, 2f)
                }
                setOnClickListener {
                    if (lastPrefs.hapticFeedback) {
                        performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    }
                    onSelectFocusProfileMode?.invoke(mode)
                }
            }
            focusProfileChips[mode] = chip
            focusProfileChipRow.addView(chip)
        }
        profileScroll.addView(focusProfileChipRow)
        favoritesHeaderRow.addView(favoritesHeader)
        favoritesHeaderRow.addView(profileScroll)
        rightColumn.addView(favoritesHeaderRow)

        favoritesContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        rightColumn.addView(favoritesContainer)

        contentRow.addView(leftColumn)
        contentRow.addView(rightColumn)
        addView(contentRow)

        // Stealth Pin-Note ("Быстрая заметка") with monochrome vector pin icon
        quickNotePill = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiKit.dp(context, 6f)
                bottomMargin = UiKit.dp(context, 6f)
            }
            val ph = UiKit.dp(context, 13f)
            val pv = UiKit.dp(context, 10f)
            setPadding(ph, pv, ph, pv)
            setOnClickListener { onOpenQuickNote?.invoke() }
            TactileSpringHelper.attachPressSpring(this) { isSpringActive() }
        }
        quickNoteText = TextView(context).apply {
            text = "Быстрая заметка — нажми, чтобы записать…"
            textSize = 12.5f
            gravity = Gravity.CENTER_VERTICAL
            compoundDrawablePadding = UiKit.dp(context, 8f)
            setTextColor(UiKit.COLOR_TEXT_MUTED)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        quickNotePill.addView(quickNoteText)
        addView(quickNotePill)

        setOnTouchListener { _, event ->
            emptyGestureDetector.onTouchEvent(event)
            true
        }

        // Bottom Focus Search Pill + quick 1-tap Settings icon
        searchPill = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val h = UiKit.dp(context, 46f)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, h).apply {
                topMargin = UiKit.dp(context, 2f)
                bottomMargin = UiKit.dp(context, 4f)
            }
            setPadding(UiKit.dp(context, 14f), 0, UiKit.dp(context, 8f), 0)
            setOnClickListener { onOpenSearch?.invoke() }
            TactileSpringHelper.attachPressSpring(this) { isSpringActive() }
        }
        val searchIcon = ImageView(context).apply {
            setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_search))
            alpha = 0.85f
            layoutParams = LayoutParams(UiKit.dp(context, 18f), UiKit.dp(context, 18f)).apply {
                marginEnd = UiKit.dp(context, 10f)
            }
        }
        val searchHint = TextView(context).apply {
            text = context.getString(R.string.search_hint)
            textSize = 13f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        val settingsQuickBtn = ImageView(context).apply {
            setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_settings))
            val p = UiKit.dp(context, 8f)
            setPadding(p, p, p, p)
            alpha = 0.85f
            background = UiKit.rippleRounded(Color.TRANSPARENT, UiKit.dp(context, 18f).toFloat())
            layoutParams = LayoutParams(UiKit.dp(context, 36f), UiKit.dp(context, 36f))
            setOnClickListener { onOpenSettings?.invoke() }
        }
        searchPill.addView(searchIcon)
        searchPill.addView(searchHint)
        searchPill.addView(settingsQuickBtn)
        addView(searchPill)

        applyOrientationLayout(resources.configuration.orientation)
    }

    fun applyOrientationLayout(orientationMode: Int) {
        val landscape = orientationMode == Configuration.ORIENTATION_LANDSCAPE
        val changed = landscape != lastLandscape
        lastLandscape = landscape
        contentRow.orientation = if (landscape) HORIZONTAL else VERTICAL
        if (landscape) {
            leftColumn.layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 0.95f).apply {
                marginEnd = UiKit.dp(context, 16f)
            }
            rightColumn.layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1.05f)
        } else {
            leftColumn.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            rightColumn.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }
        if (changed && lastClockStyle != null) {
            rebuildClockFace(lastPrefs, force = true)
        }
    }

    fun bind(
        prefs: LauncherPrefs,
        favorites: List<AppEntry>,
        focusWidget: HomeItem.Widget?,
        isTorchOn: Boolean,
        mediaSnapshot: MediaSnapshot?,
        neuralExtensions: List<NeuralExtension> = emptyList(),
        neuralHost: NeuralWidgetCardView.ActionHost? = null,
        tuning: TuningConfig = PerformanceAutoTuner.configFor(PerfProfile.BALANCED),
        appTags: Map<String, Set<String>> = emptyMap()
    ) {
        lastPrefs = prefs
        lastTuning = tuning
        lastRawFavorites = favorites
        lastAppTags = appTags
        val accent = prefs.resolvedAccentColor
        lastAccentColor = accent

        val padH = UiKit.dp(context, 18f)
        val padTop = UiKit.dp(context, if (prefs.showFpsRamHud) 38f else 10f)
        val padBottom = UiKit.dp(context, 6f)
        if (paddingTop != padTop) {
            setPadding(padH, padTop, padH, padBottom)
        }

        headerBox.visibility = if (prefs.showClockHeader) View.VISIBLE else View.GONE
        if (prefs.showClockHeader) {
            rebuildClockFace(prefs, force = false)
        }

        stealthCapsule.visibility = if (prefs.showStealthCapsule) View.VISIBLE else View.GONE
        if (prefs.showStealthCapsule) {
            stealthCapsule.refresh(accent, isTorchOn, prefs.zenModeActive, prefs)
        }

        val effectiveNote = prefs.quickScratchpadNote.ifBlank { prefs.quickNoteText }
        if (prefs.widgetStackEnabled) {
            widgetStackView.visibility = View.VISIBLE
            widgetStackView.bind(
                prefs = prefs,
                tuning = tuning,
                noteText = effectiveNote,
                focusWidget = focusWidget,
                widgetController = widgetController,
                neuralExtensions = neuralExtensions,
                neuralHost = neuralHost,
                mediaSnapshot = mediaSnapshot,
                batteryPercent = batteryPercent,
                isCharging = isCharging
            )
            mediaBar.visibility = View.GONE
            neuralContainer.visibility = View.GONE
            widgetContainer.visibility = View.GONE
            quickNotePill.visibility = View.GONE
        } else {
            widgetStackView.visibility = View.GONE
            mediaBar.bind(mediaSnapshot, prefs.showMediaBar, accent)

            quickNotePill.visibility = if (prefs.showQuickNote) View.VISIBLE else View.GONE
            if (prefs.showQuickNote) {
                val pinDrawable = ContextCompat.getDrawable(context, R.drawable.ic_pin)?.mutate()
                if (pinDrawable != null) {
                    val ps = UiKit.dp(context, 14f)
                    pinDrawable.setBounds(0, 0, ps, ps)
                    DrawableCompat.setTint(
                        pinDrawable,
                        if (effectiveNote.isNotBlank()) accent else UiKit.COLOR_TEXT_MUTED
                    )
                    quickNoteText.setCompoundDrawablesRelative(pinDrawable, null, null, null)
                }
                val hasNote = effectiveNote.isNotBlank()
                quickNoteText.text = if (hasNote) effectiveNote else "Быстрая заметка — нажми, чтобы записать…"
                quickNoteText.setTextColor(if (hasNote) UiKit.COLOR_TEXT_PRIMARY else UiKit.COLOR_TEXT_MUTED)
                quickNotePill.background = GlassStyleHelper.surfaceBackground(
                    context, prefs, radiusDp = 14f, accentStroke = hasNote, ripple = true
                )
            }

            bindNeuralWidgets(prefs, neuralExtensions, neuralHost)
            bindFocusWidget(focusWidget)
        }

        applyFocusSearchPosition(prefs)
        bindFocusProfileChipsAndFavorites(prefs, favorites, appTags)
    }

    private fun applyFocusSearchPosition(prefs: LauncherPrefs) {
        val showQsb = prefs.showFocusSearch && prefs.focusSearchPosition != FocusSearchPosition.HIDDEN
        if (!showQsb) {
            searchPill.visibility = View.GONE
            return
        }
        searchPill.visibility = View.VISIBLE
        searchPill.background = GlassStyleHelper.surfaceBackground(
            context, prefs, radiusDp = 23f, accentStroke = false, ripple = true
        )

        val curParent = searchPill.parent as? android.view.ViewGroup
        if (prefs.focusSearchPosition == FocusSearchPosition.TOP) {
            if (curParent !== leftColumn) {
                curParent?.removeView(searchPill)
                val targetIndex = (leftColumn.indexOfChild(headerBox) + 1).coerceIn(0, leftColumn.childCount)
                searchPill.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, UiKit.dp(context, 46f)).apply {
                    topMargin = 0
                    bottomMargin = UiKit.dp(context, 10f)
                }
                leftColumn.addView(searchPill, targetIndex)
            }
        } else {
            if (curParent !== this) {
                curParent?.removeView(searchPill)
                searchPill.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, UiKit.dp(context, 46f)).apply {
                    topMargin = UiKit.dp(context, 2f)
                    bottomMargin = UiKit.dp(context, 4f)
                }
                addView(searchPill)
            }
        }
    }

    private fun refreshScheduledFocusIfBoundaryCrossed() {
        if (lastPrefs.focusProfileMode != FocusProfileMode.AUTO_SCHEDULE) return
        val effective = FocusScheduleResolver.resolveEffectiveMode(lastPrefs)
        if (effective != lastResolvedFocusMode) {
            bindFocusProfileChipsAndFavorites(lastPrefs, lastRawFavorites, lastAppTags)
        }
    }

    private fun bindFocusProfileChipsAndFavorites(
        prefs: LauncherPrefs,
        rawFavorites: List<AppEntry>,
        appTags: Map<String, Set<String>>
    ) {
        val accent = prefs.resolvedAccentColor
        val effectiveMode = FocusScheduleResolver.resolveEffectiveMode(prefs)
        lastResolvedFocusMode = effectiveMode

        for ((mode, chip) in focusProfileChips) {
            val active = prefs.focusProfileMode == mode
            chip.text = if (mode == FocusProfileMode.AUTO_SCHEDULE && active) {
                FocusScheduleResolver.formatActiveChipLabelRu(prefs, effectiveMode)
            } else {
                mode.shortRu
            }
            chip.typeface = if (active) Typeface.create("sans-serif-medium", Typeface.BOLD) else Typeface.DEFAULT
            chip.setTextColor(if (active) UiKit.COLOR_OLED_BLACK else UiKit.COLOR_TEXT_SECONDARY)
            chip.background = if (active) {
                UiKit.roundedBg(accent, UiKit.dp(context, 10f).toFloat())
            } else {
                null
            }
        }

        val filtered = FocusScheduleResolver.filterFavoritesForFocus(
            favorites = rawFavorites,
            prefs = prefs,
            tagsByKey = appTags,
            effectiveMode = effectiveMode,
            maxCount = 8
        )
        bindFavorites(prefs, filtered)
    }

    private fun isSpringActive(): Boolean =
        lastPrefs.springMicroPress && TactileSpringHelper.isMotionAllowed(context, lastTuning)

    private fun bindNeuralWidgets(
        prefs: LauncherPrefs,
        extensions: List<NeuralExtension>,
        host: NeuralWidgetCardView.ActionHost?
    ) {
        neuralContainer.removeAllViews()
        val pinned = extensions.filter { it.enabled && it.kind == ExtensionKind.MICRO_WIDGET && it.pinnedToFocus }.take(3)
        if (pinned.isEmpty() || host == null) {
            neuralContainer.visibility = View.GONE
            return
        }
        neuralContainer.visibility = View.VISIBLE
        pinned.forEachIndexed { idx, ext ->
            val card = NeuralWidgetCardView(context).apply {
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    if (idx > 0) topMargin = UiKit.dp(context, 7f)
                }
            }
            card.bind(ext, prefs, host)
            neuralContainer.addView(card)
        }
    }

    private fun rebuildClockFace(prefs: LauncherPrefs, force: Boolean) {
        val accent = prefs.resolvedAccentColor
        if (!force &&
            lastClockStyle == prefs.clockStyle &&
            lastClockScale == prefs.clockScalePercent &&
            lastClockAccent == accent &&
            lastClockMaterial == prefs.surfaceMaterial
        ) {
            updateDateAndBattery()
            return
        }
        lastClockStyle = prefs.clockStyle
        lastClockScale = prefs.clockScalePercent
        lastClockAccent = accent
        lastClockMaterial = prefs.surfaceMaterial

        headerBox.removeAllViews()
        activeDateViews = emptyList()
        activeDayView = null
        activeBatteryView = null

        val scale = (prefs.clockScalePercent.coerceIn(75, 135) / 100f) * if (lastLandscape) 0.74f else 1f
        val openAlarms = {
            runCatching {
                context.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            Unit
        }
        val openCalendar = {
            runCatching {
                val calIntent = Intent(Intent.ACTION_VIEW).apply {
                    data = CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build()
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(calIntent)
            }
            Unit
        }

        when (prefs.clockStyle) {
            ClockStyle.VOID_STACKED -> {
                // VoidLauncher signature two-story lockscreen clock + vertical telemetry column
                val row = LinearLayout(context).apply {
                    orientation = HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
                }
                val stackedCol = LinearLayout(context).apply {
                    orientation = VERTICAL
                    setOnClickListener { openAlarms() }
                }
                val hourView = TextClock(context).apply {
                    format24Hour = "HH"
                    format12Hour = "HH"
                    textSize = 54f * scale
                    fontFeatureSettings = "tnum"
                    setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    letterSpacing = -0.045f
                    includeFontPadding = false
                    setShadowLayer(8f, 0f, 2f, Color.argb(140, 0, 0, 0))
                }
                val minView = TextClock(context).apply {
                    format24Hour = "mm"
                    format12Hour = "mm"
                    textSize = 54f * scale
                    fontFeatureSettings = "tnum"
                    setTextColor(accent)
                    alpha = 0.94f
                    typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                    letterSpacing = -0.045f
                    includeFontPadding = false
                    translationY = -UiKit.dp(context, 11f * scale).toFloat()
                    setShadowLayer(8f, 0f, 2f, Color.argb(140, 0, 0, 0))
                }
                stackedCol.addView(hourView)
                stackedCol.addView(minView)

                val dividerBar = View(context).apply {
                    layoutParams = LayoutParams(UiKit.dp(context, 2f), UiKit.dp(context, 62f * scale)).apply {
                        marginStart = UiKit.dp(context, 16f)
                        marginEnd = UiKit.dp(context, 14f)
                    }
                    background = UiKit.roundedBg(
                        Color.argb(115, Color.red(accent), Color.green(accent), Color.blue(accent)),
                        UiKit.dp(context, 2f).toFloat()
                    )
                }

                val metaCol = LinearLayout(context).apply {
                    orientation = VERTICAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener { openCalendar() }
                }
                val dayTv = TextView(context).apply {
                    textSize = 11.5f
                    letterSpacing = 0.14f
                    setTextColor(accent)
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                }
                val dateTv = TextView(context).apply {
                    textSize = 18f * scale.coerceAtMost(1.15f)
                    setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                    typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                    setPadding(0, UiKit.dp(context, 2f), 0, UiKit.dp(context, 4f))
                }
                val batTv = TextView(context).apply {
                    textSize = 11.5f
                    setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                    val ph = UiKit.dp(context, 9f)
                    val pv = UiKit.dp(context, 3f)
                    setPadding(ph, pv, ph, pv)
                    background = GlassStyleHelper.surfaceBackground(context, prefs, radiusDp = 10f, accentStroke = false, ripple = false)
                    layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
                }
                metaCol.addView(dayTv)
                metaCol.addView(dateTv)
                metaCol.addView(batTv)

                activeDayView = dayTv
                activeDateViews = listOf(dateTv)
                activeBatteryView = batTv

                row.addView(stackedCol)
                row.addView(dividerBar)
                row.addView(metaCol)
                headerBox.addView(row)
            }

            ClockStyle.MINIMAL_LIGHT -> {
                val col = LinearLayout(context).apply { orientation = VERTICAL }
                val clockRow = LinearLayout(context).apply {
                    orientation = HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val tc = TextClock(context).apply {
                    format24Hour = "HH:mm"
                    format12Hour = "HH:mm"
                    textSize = 48f * scale
                    setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                    typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                    letterSpacing = -0.03f
                    setShadowLayer(6f, 0f, 2f, Color.argb(120, 0, 0, 0))
                    setOnClickListener { openAlarms() }
                }
                val dot = View(context).apply {
                    val s = UiKit.dp(context, 7f)
                    layoutParams = LayoutParams(s, s).apply {
                        marginStart = UiKit.dp(context, 8f)
                        topMargin = UiKit.dp(context, 12f)
                    }
                    background = UiKit.roundedBg(accent, s / 2f)
                }
                clockRow.addView(tc)
                clockRow.addView(dot)

                val dateTv = TextView(context).apply {
                    textSize = 13.5f
                    setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                    setPadding(UiKit.dp(context, 2f), UiKit.dp(context, 2f), 0, 0)
                    setOnClickListener { openCalendar() }
                }
                activeDateViews = listOf(dateTv)
                col.addView(clockRow)
                col.addView(dateTv)
                headerBox.addView(col)
            }

            ClockStyle.TECH_MONO -> {
                val col = LinearLayout(context).apply { orientation = VERTICAL }
                val tc = TextClock(context).apply {
                    format24Hour = "HH:mm"
                    format12Hour = "HH:mm"
                    textSize = 44f * scale
                    setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                    typeface = Typeface.MONOSPACE
                    letterSpacing = 0.04f
                    setShadowLayer(6f, 0f, 2f, Color.argb(130, 0, 0, 0))
                    setOnClickListener { openAlarms() }
                }
                val sub = TextView(context).apply {
                    textSize = 11.5f
                    typeface = Typeface.MONOSPACE
                    setTextColor(accent)
                    alpha = 0.9f
                    setPadding(UiKit.dp(context, 2f), UiKit.dp(context, 3f), 0, 0)
                    setOnClickListener { openCalendar() }
                }
                activeDateViews = listOf(sub)
                col.addView(tc)
                col.addView(sub)
                headerBox.addView(col)
            }

            ClockStyle.COMPACT_PILL -> {
                val pill = LinearLayout(context).apply {
                    orientation = HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    val ph = UiKit.dp(context, 14f)
                    val pv = UiKit.dp(context, 10f)
                    setPadding(ph, pv, ph, pv)
                    background = GlassStyleHelper.surfaceBackground(context, prefs, radiusDp = 18f, accentStroke = true, ripple = true)
                    layoutParams = FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
                }
                val tc = TextClock(context).apply {
                    format24Hour = "HH:mm"
                    format12Hour = "HH:mm"
                    textSize = 26f * scale.coerceAtMost(1.15f)
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                    setOnClickListener { openAlarms() }
                }
                val dot = View(context).apply {
                    val s = UiKit.dp(context, 6f)
                    layoutParams = LayoutParams(s, s).apply {
                        marginStart = UiKit.dp(context, 8f)
                        marginEnd = UiKit.dp(context, 10f)
                    }
                    background = UiKit.roundedBg(accent, s / 2f)
                }
                val dateTv = TextView(context).apply {
                    textSize = 13f
                    setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                    gravity = Gravity.END
                    layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener { openCalendar() }
                }
                activeDateViews = listOf(dateTv)
                pill.addView(tc)
                pill.addView(dot)
                pill.addView(dateTv)
                headerBox.addView(pill)
            }
        }
        updateDateAndBattery()
    }

    private fun bindFocusWidget(widget: HomeItem.Widget?) {
        widgetContainer.removeAllViews()
        if (widget == null) {
            widgetContainer.visibility = View.GONE
            return
        }
        widgetContainer.visibility = View.VISIBLE
        val maxH = UiKit.dp(context, 128f)

        if (widget.isUnboundPlaceholder) {
            val card = TextView(context).apply {
                text = "Нажми, чтобы восстановить виджет\n${widget.provider.substringAfterLast('/')}"
                textSize = 12.5f
                setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                gravity = Gravity.CENTER
                val p = UiKit.dp(context, 12f)
                setPadding(p, p, p, p)
                background = GlassStyleHelper.surfaceBackground(context, lastPrefs, radiusDp = 16f, ripple = true)
                setOnClickListener { onRebindWidget?.invoke(widget) }
                setOnLongClickListener {
                    onWidgetLongPress?.invoke(widget)
                    true
                }
            }
            widgetContainer.addView(card, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, UiKit.dp(context, 68f)))
            return
        }

        val widthDp = ((resources.displayMetrics.widthPixels / resources.displayMetrics.density) - 36f).toInt()
        val hostView = widgetController.createHostView(
            activityContext = context,
            appWidgetId = widget.appWidgetId,
            widthDp = widthDp,
            heightDp = 120,
            onLongPress = { onWidgetLongPress?.invoke(widget) }
        )
        if (hostView != null) {
            widgetContainer.addView(hostView, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, maxH))
        } else {
            val fallback = TextView(context).apply {
                text = "Виджет недоступен (удерживай для удаления)"
                textSize = 12f
                setTextColor(UiKit.COLOR_TEXT_MUTED)
                gravity = Gravity.CENTER
                setPadding(UiKit.dp(context, 12f), UiKit.dp(context, 12f), UiKit.dp(context, 12f), UiKit.dp(context, 12f))
                background = GlassStyleHelper.surfaceBackground(context, lastPrefs, radiusDp = 14f, ripple = false)
                setOnLongClickListener {
                    onWidgetLongPress?.invoke(widget)
                    true
                }
            }
            widgetContainer.addView(fallback, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, UiKit.dp(context, 56f)))
        }
    }

    private fun bindFavorites(prefs: LauncherPrefs, favorites: List<AppEntry>) {
        favoritesContainer.removeAllViews()
        if (favorites.isEmpty()) {
            val emptyBtn = TextView(context).apply {
                text = "+ Выбрать избранные приложения"
                textSize = 13.5f
                setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                gravity = Gravity.CENTER
                val p = UiKit.dp(context, 14f)
                setPadding(p, p, p, p)
                background = GlassStyleHelper.surfaceBackground(context, prefs, radiusDp = 14f, ripple = true)
                setOnClickListener { onOpenFavoritesSetup?.invoke() }
            }
            favoritesContainer.addView(emptyBtn)
            return
        }

        val items = favorites.take(8)
        val showDots = prefs.effectiveShowDots
        val liveSummaries = BlackNotificationListener.summaries.value
        val animatedItems = ArrayList<View>(items.size)

        if (prefs.focusStyle == FocusStyle.LIST) {
            val rowCount = (items.size + 1) / 2
            val iconDp = (28f * (prefs.iconScalePercent / 100f)).coerceIn(24f, 34f)
            val iconPx = UiKit.dp(context, iconDp)
            for (r in 0 until rowCount) {
                val leftApp = items.getOrNull(r * 2)
                val rightApp = items.getOrNull(r * 2 + 1)
                val rowHasInlinePreview = prefs.inlineFocusNotifications && showDots && (
                    resolveInlinePreview(leftApp, liveSummaries) != null ||
                        resolveInlinePreview(rightApp, liveSummaries) != null
                    )
                val pillHeightPx = UiKit.dp(context, if (rowHasInlinePreview) 60f else 54f)

                val row = LinearLayout(context).apply {
                    orientation = HORIZONTAL
                    layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = UiKit.dp(context, 9f)
                    }
                }
                for (c in 0..1) {
                    val idx = r * 2 + c
                    if (idx < items.size) {
                        val app = items[idx]
                        val inlinePreview = if (prefs.inlineFocusNotifications && showDots) {
                            resolveInlinePreview(app, liveSummaries)
                        } else {
                            null
                        }
                        val pill = buildFocusListPill(app, prefs, iconPx, showDots, inlinePreview)
                        pill.layoutParams = LayoutParams(0, pillHeightPx, 1f).apply {
                            if (c == 0) marginEnd = UiKit.dp(context, 9f)
                        }
                        animatedItems.add(pill)
                        row.addView(pill)
                    } else {
                        row.addView(View(context).apply { layoutParams = LayoutParams(0, pillHeightPx, 1f) })
                    }
                }
                favoritesContainer.addView(row)
            }
        } else {
            val cols = 4
            val rows = (items.size + cols - 1) / cols
            val scaledDp = (48f * (prefs.iconScalePercent / 100f)).coerceIn(36f, 60f)
            val iconPx = UiKit.dp(context, scaledDp)
            for (r in 0 until rows) {
                val row = LinearLayout(context).apply {
                    orientation = HORIZONTAL
                    layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = UiKit.dp(context, 10f)
                    }
                }
                for (c in 0 until cols) {
                    val idx = r * cols + c
                    if (idx < items.size) {
                        val app = items[idx]
                        val tile = UiKit.buildIconTile(
                            context,
                            scaledDp,
                            showLabel = prefs.showHomeLabels,
                            fontScale = prefs.fontScalePercent / 100f,
                            bold = prefs.boldLabels
                        )
                        tile.label.text = app.displayLabel
                        UiKit.bindBadge(
                            tile.badgeDot,
                            if (showDots) app.badgeCount else 0,
                            prefs.numberedBadges,
                            lastAccentColor
                        )
                        var loadedBmp: Bitmap? = null
                        val tagKey = app.key.flatten()
                        tile.icon.tag = tagKey
                        iconCache.loadAsync(app, prefs, iconPx) { bmp ->
                            if (tile.icon.tag == tagKey && bmp != null) {
                                loadedBmp = bmp
                                tile.icon.setImageBitmap(bmp)
                            }
                        }
                        dragController.attachTileGesture(
                            tileView = tile.root,
                            onTap = { v -> onLaunchApp?.invoke(app, v) },
                            onShowAnchoredPopup = { v -> anchoredPopup.showForApp(v, app) },
                            onDismissAnchoredPopup = { anchoredPopup.dismiss() },
                            payloadProvider = { DragPayload.FromDrawer(app, loadedBmp) },
                            onSwipeRight = { v -> anchoredPopup.showForApp(v, app) }
                        )
                        tile.root.layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
                        animatedItems.add(tile.root)
                        row.addView(tile.root)
                    } else {
                        row.addView(View(context).apply { layoutParams = LayoutParams(0, 1, 1f) })
                    }
                }
                favoritesContainer.addView(row)
            }
        }

        if (!hasPlayedEntrance && animatedItems.isNotEmpty()) {
            hasPlayedEntrance = true
            val runStagger = prefs.staggeredEntrances && TactileSpringHelper.isMotionAllowed(context, lastTuning)
            if (runStagger) {
                TactileSpringHelper.playStaggeredEntrance(animatedItems, enabled = true)
            }
        }
    }

    private fun resolveInlinePreview(
        app: AppEntry?,
        liveSummaries: Map<String, com.blacklauncher.app.services.NotificationSummary>
    ): String? {
        if (app == null) return null
        return app.notificationPreview?.takeIf { it.isNotBlank() }
            ?: liveSummaries[app.key.packageName]?.previewLine
    }

    private fun buildFocusListPill(
        app: AppEntry,
        prefs: LauncherPrefs,
        iconPx: Int,
        showDots: Boolean,
        inlinePreview: String?
    ): View {
        val hasAlert = showDots && (app.badgeCount > 0 || !inlinePreview.isNullOrBlank())
        val pill = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiKit.dp(context, 11f), UiKit.dp(context, 5f), UiKit.dp(context, 11f), UiKit.dp(context, 5f))
            background = GlassStyleHelper.surfaceBackground(
                context = context,
                prefs = prefs,
                radiusDp = 16f,
                accentStroke = hasAlert,
                ripple = true
            )
        }

        val icon = ImageView(context).apply {
            layoutParams = LayoutParams(iconPx, iconPx).apply {
                marginEnd = UiKit.dp(context, 10f)
            }
            scaleType = ImageView.ScaleType.FIT_CENTER
            tag = app.key.flatten()
        }
        var loadedBmp: Bitmap? = null
        iconCache.loadAsync(app, prefs, iconPx) { bmp ->
            if (icon.tag == app.key.flatten() && bmp != null) {
                loadedBmp = bmp
                icon.setImageBitmap(bmp)
            }
        }

        val textCol = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }

        val titleRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(context).apply {
            text = app.displayLabel
            textSize = 13.5f
            typeface = if (hasAlert || prefs.boldLabels) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        titleRow.addView(title)

        if (hasAlert && !inlinePreview.isNullOrBlank()) {
            val dotSize = UiKit.dp(context, 5.5f)
            titleRow.addView(View(context).apply {
                layoutParams = LayoutParams(dotSize, dotSize).apply {
                    marginStart = UiKit.dp(context, 5f)
                }
                background = UiKit.roundedBg(lastAccentColor, dotSize / 2f)
            })
        }
        textCol.addView(titleRow)

        if (!inlinePreview.isNullOrBlank()) {
            textCol.addView(TextView(context).apply {
                text = inlinePreview
                textSize = 11f
                setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, UiKit.dp(context, 1.5f), 0, 0)
            })
        }

        pill.addView(icon)
        pill.addView(textCol)

        val liveCount = maxOf(app.badgeCount, BlackNotificationListener.summaries.value[app.key.packageName]?.count ?: 0)
        if (showDots && liveCount > 0) {
            val badge = TextView(context).apply {
                gravity = Gravity.CENTER
            }
            UiKit.bindBadge(badge, liveCount, prefs.numberedBadges, lastAccentColor)
            val lp = LayoutParams(LayoutParams.WRAP_CONTENT, badge.minHeight).apply {
                marginStart = UiKit.dp(context, 6f)
            }
            badge.layoutParams = lp
            pill.addView(badge)
        }

        dragController.attachTileGesture(
            tileView = pill,
            onTap = { v -> onLaunchApp?.invoke(app, v) },
            onShowAnchoredPopup = { v -> anchoredPopup.showForApp(v, app) },
            onDismissAnchoredPopup = { anchoredPopup.dismiss() },
            payloadProvider = { DragPayload.FromDrawer(app, loadedBmp) },
            onSwipeRight = { v -> anchoredPopup.showForApp(v, app) }
        )
        return pill
    }

    private fun updateDateAndBattery() {
        val now = Date()
        val ru = Locale("ru")
        val style = lastClockStyle ?: lastPrefs.clockStyle

        if (style == ClockStyle.VOID_STACKED) {
            val dayFmt = SimpleDateFormat("EEEE", ru).format(now).uppercase(ru)
            val dateFmt = SimpleDateFormat("d MMMM", ru).format(now)
            activeDayView?.text = dayFmt
            activeDateViews.forEach { it.text = dateFmt }
            activeBatteryView?.text = if (batteryPercent in 0..100) {
                "Заряд  $batteryPercent%"
            } else {
                "OLED Stealth"
            }
        } else if (style == ClockStyle.TECH_MONO) {
            val fmt = SimpleDateFormat("EEE · d MMM", ru).format(now).uppercase(ru)
            val bat = if (batteryPercent in 0..100) " // BAT $batteryPercent%" else ""
            activeDateViews.forEach { it.text = "[ $fmt$bat ]" }
        } else {
            val fmt = SimpleDateFormat("EEE, d MMM", ru).format(now).replaceFirstChar { it.uppercase() }
            val text = if (batteryPercent in 0..100) "$fmt  ·  $batteryPercent%" else fmt
            activeDateViews.forEach { it.text = text }
        }
        if (widgetStackView.visibility == View.VISIBLE) {
            widgetStackView.refreshTelemetry(batteryPercent, isCharging)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction(Intent.ACTION_TIME_TICK)
                addAction(Intent.ACTION_DATE_CHANGED)
            }
            runCatching {
                context.registerReceiver(batteryAndTimeReceiver, filter)
                receiverRegistered = true
            }
        }
        updateDateAndBattery()
    }

    override fun onDetachedFromWindow() {
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(batteryAndTimeReceiver) }
            receiverRegistered = false
        }
        super.onDetachedFromWindow()
    }
}
