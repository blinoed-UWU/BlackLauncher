package com.blacklauncher.app.ui

import android.app.ActivityManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import com.blacklauncher.app.R
import com.blacklauncher.app.autotune.PerfProfile
import com.blacklauncher.app.autotune.PerformanceAutoTuner
import com.blacklauncher.app.autotune.TuningConfig
import com.blacklauncher.app.model.HomeItem
import com.blacklauncher.app.model.LauncherPrefs
import com.blacklauncher.app.neural.ExtensionKind
import com.blacklauncher.app.neural.NeuralExtension
import com.blacklauncher.app.services.MediaSnapshot
import com.blacklauncher.app.widgets.AppWidgetController
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Niagara / Smart Launcher-inspired Swipeable Focus Widget Stack.
 * Lightweight snapping HorizontalScrollView (zero ViewPager2 bloat) with 4 fixed-height OLED cards
 * and composite-animated OLED dot indicators:
 *   Card 1 — Live Glance & Telemetry (battery %, charging, real free RAM, PerfProfile badge, next-hour)
 *   Card 2 — Pinned Focus AppWidget / Neural Studio AI Micro-Widgets
 *   Card 3 — Quick Scratchpad Note (tappable inline editor, reflects Omnibox "+ note" entries)
 *   Card 4 — Now Playing Media (active session controls or compact idle prompt)
 */
class FocusWidgetStackView(context: Context) : LinearLayout(context) {

    var onEditNote: (() -> Unit)? = null
    var onOpenNeuralStudio: (() -> Unit)? = null
    var onPickWidget: (() -> Unit)? = null
    var onBoostRam: (() -> Unit)? = null
    var onRebindWidget: ((HomeItem.Widget) -> Unit)? = null
    var onWidgetLongPress: ((HomeItem.Widget) -> Unit)? = null
    var onMediaOpenPlayer: (() -> Unit)? = null
    var onMediaPrev: (() -> Unit)? = null
    var onMediaToggle: (() -> Unit)? = null
    var onMediaNext: (() -> Unit)? = null

    private val deckScroller: SnapDeckScroller
    private val cardsRow: LinearLayout
    private val dotsRow: LinearLayout

    // Card 1 — Live Glance & Telemetry
    private val glanceCard: LinearLayout
    private val glanceDateTitle: TextView
    private val glanceTierBadge: TextView
    private val glanceNextHour: TextView
    private val glanceBatteryPill: TextView
    private val glanceRamPill: TextView
    private val glanceStatusPill: TextView

    // Card 2 — Pinned Widget / AI Micro-Widgets
    private val widgetCard: FrameLayout

    // Card 3 — Quick Scratchpad Note
    private val noteCard: LinearLayout
    private val noteHeaderLabel: TextView
    private val noteEditHint: TextView
    private val noteBody: TextView

    // Card 4 — Now Playing Media
    private val mediaCard: LinearLayout
    private val mediaTitle: TextView
    private val mediaArtist: TextView
    private val mediaControlsRow: LinearLayout
    private val mediaPrevBtn: TextView
    private val mediaPlayBtn: TextView
    private val mediaNextBtn: TextView

    private val dotViews = ArrayList<View>(4)
    private var currentCardIndex: Int = 0
    private var lastPrefs: LauncherPrefs = LauncherPrefs()
    private var lastTuning: TuningConfig = PerformanceAutoTuner.configFor(PerfProfile.BALANCED)

    private val cardHeightPx = UiKit.dp(context, 108f)

    init {
        orientation = VERTICAL
        clipChildren = false
        clipToPadding = false

        cardsRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,
                cardHeightPx
            )
        }

        // --- Card 1: Live Glance & Telemetry ---
        glanceCard = makeCardRoot().apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val glanceTopRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        glanceDateTitle = TextView(context).apply {
            textSize = 13.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiKit.dp(context, 8f)
            }
        }
        glanceTierBadge = TextView(context).apply {
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.06f
            val ph = UiKit.dp(context, 7f)
            val pv = UiKit.dp(context, 2.5f)
            setPadding(ph, pv, ph, pv)
        }
        glanceTopRow.addView(glanceDateTitle)
        glanceTopRow.addView(glanceTierBadge)

        glanceNextHour = TextView(context).apply {
            textSize = 11.5f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, UiKit.dp(context, 2f), 0, UiKit.dp(context, 8f))
        }

        val telemetryRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        glanceBatteryPill = makeTelemetryPill(addEndMargin = true)
        glanceRamPill = makeTelemetryPill(addEndMargin = true).apply {
            setOnClickListener { onBoostRam?.invoke() }
            TactileSpringHelper.attachPressSpring(this) { isSpringEnabled() }
        }
        glanceStatusPill = makeTelemetryPill(addEndMargin = false)
        telemetryRow.addView(glanceBatteryPill)
        telemetryRow.addView(glanceRamPill)
        telemetryRow.addView(glanceStatusPill)

        glanceCard.addView(glanceTopRow)
        glanceCard.addView(glanceNextHour)
        glanceCard.addView(telemetryRow)

        // --- Card 2: Pinned Widget / AI Micro-Widgets ---
        widgetCard = FrameLayout(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, cardHeightPx)
            clipToOutline = true
        }

        // --- Card 3: Quick Scratchpad Note ---
        noteCard = makeCardRoot().apply {
            orientation = VERTICAL
            setOnClickListener { onEditNote?.invoke() }
            TactileSpringHelper.attachPressSpring(this) { isSpringEnabled() }
        }
        val noteHeaderRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiKit.dp(context, 5f)
            }
        }
        noteHeaderLabel = TextView(context).apply {
            text = "БЫСТРАЯ ЗАМЕТКА"
            textSize = 10.5f
            letterSpacing = 0.11f
            typeface = Typeface.DEFAULT_BOLD
            compoundDrawablePadding = UiKit.dp(context, 6f)
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        noteEditHint = TextView(context).apply {
            text = "Изменить"
            textSize = 11f
            setTextColor(UiKit.COLOR_TEXT_MUTED)
        }
        noteHeaderRow.addView(noteHeaderLabel)
        noteHeaderRow.addView(noteEditHint)

        noteBody = TextView(context).apply {
            textSize = 13f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            setLineSpacing(UiKit.dp(context, 2f).toFloat(), 1f)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }
        noteCard.addView(noteHeaderRow)
        noteCard.addView(noteBody)

        // --- Card 4: Now Playing Media ---
        mediaCard = makeCardRoot().apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val mediaTextCol = LinearLayout(context).apply {
            orientation = VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiKit.dp(context, 8f)
            }
            setOnClickListener { onMediaOpenPlayer?.invoke() }
        }
        val mediaTag = TextView(context).apply {
            text = "СЕЙЧАС ИГРАЕТ"
            textSize = 10f
            letterSpacing = 0.11f
            setTextColor(UiKit.COLOR_TEXT_MUTED)
            setPadding(0, 0, 0, UiKit.dp(context, 3f))
        }
        mediaTitle = TextView(context).apply {
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        mediaArtist = TextView(context).apply {
            textSize = 12f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, UiKit.dp(context, 2f), 0, 0)
        }
        mediaTextCol.addView(mediaTag)
        mediaTextCol.addView(mediaTitle)
        mediaTextCol.addView(mediaArtist)

        mediaControlsRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        mediaPrevBtn = makeMediaCtrl("⏮") { onMediaPrev?.invoke() }
        mediaPlayBtn = makeMediaCtrl("▶") { onMediaToggle?.invoke() }
        mediaNextBtn = makeMediaCtrl("⏭") { onMediaNext?.invoke() }
        mediaControlsRow.addView(mediaPrevBtn)
        mediaControlsRow.addView(mediaPlayBtn)
        mediaControlsRow.addView(mediaNextBtn)

        mediaCard.addView(mediaTextCol)
        mediaCard.addView(mediaControlsRow)

        cardsRow.addView(glanceCard)
        cardsRow.addView(widgetCard)
        cardsRow.addView(noteCard)
        cardsRow.addView(mediaCard)

        deckScroller = SnapDeckScroller(
            context = context,
            row = cardsRow,
            canCardScrollVertically = { page, dir ->
                page == 1 && (widgetCard.getChildAt(0) as? ScrollView)?.canScrollVertically(dir) == true
            },
            isSmoothSnapAllowed = { TactileSpringHelper.isMotionAllowed(context, lastTuning) },
            onPageChanged = { newIdx ->
                if (newIdx != currentCardIndex) {
                    currentCardIndex = newIdx
                    updateDotIndicators(animated = true)
                }
            }
        ).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, cardHeightPx)
            addView(cardsRow)
        }
        addView(deckScroller)

        // Sleek OLED Dot Indicators Row (composite-only scaleX + alpha)
        dotsRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, UiKit.dp(context, 18f)).apply {
                topMargin = UiKit.dp(context, 4f)
            }
        }
        val dotH = UiKit.dp(context, 5f)
        val dotW = UiKit.dp(context, 8f)
        val dotMargin = UiKit.dp(context, 5f)
        for (i in 0 until CARD_COUNT) {
            val dot = View(context).apply {
                layoutParams = LayoutParams(dotW, dotH).apply {
                    marginStart = dotMargin
                    marginEnd = dotMargin
                }
                setOnClickListener {
                    deckScroller.snapToPage(i, smooth = TactileSpringHelper.isMotionAllowed(context, lastTuning))
                    if (lastPrefs.hapticFeedback) {
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                }
            }
            dotViews.add(dot)
            dotsRow.addView(dot)
        }
        addView(dotsRow)
        updateDotIndicators(animated = false)
    }

    fun bind(
        prefs: LauncherPrefs,
        tuning: TuningConfig,
        noteText: String,
        focusWidget: HomeItem.Widget?,
        widgetController: AppWidgetController,
        neuralExtensions: List<NeuralExtension>,
        neuralHost: NeuralWidgetCardView.ActionHost?,
        mediaSnapshot: MediaSnapshot?,
        batteryPercent: Int,
        isCharging: Boolean
    ) {
        lastPrefs = prefs
        lastTuning = tuning
        val accent = prefs.resolvedAccentColor

        bindGlanceCard(prefs, tuning, accent, batteryPercent, isCharging)
        bindWidgetCard(prefs, accent, focusWidget, widgetController, neuralExtensions, neuralHost)
        bindNoteCard(prefs, accent, noteText)
        bindMediaCard(prefs, accent, mediaSnapshot)
        updateDotIndicators(animated = false)
    }

    fun scrollToCard(index: Int, smooth: Boolean = true) {
        deckScroller.snapToPage(index.coerceIn(0, CARD_COUNT - 1), smooth = smooth)
    }

    fun refreshTelemetry(batteryPercent: Int, isCharging: Boolean) {
        bindGlanceCard(lastPrefs, lastTuning, lastPrefs.resolvedAccentColor, batteryPercent, isCharging)
    }

    private fun isSpringEnabled(): Boolean =
        lastPrefs.springMicroPress && TactileSpringHelper.isMotionAllowed(context, lastTuning)

    private fun bindGlanceCard(
        prefs: LauncherPrefs,
        tuning: TuningConfig,
        accent: Int,
        batteryPercent: Int,
        isCharging: Boolean
    ) {
        glanceCard.background = GlassStyleHelper.surfaceBackground(
            context = context,
            prefs = prefs,
            radiusDp = 16f,
            accentStroke = false,
            ripple = false
        )

        val now = Date()
        val ru = Locale("ru")
        val dateStr = SimpleDateFormat("EEEE, d MMMM", ru).format(now)
            .replaceFirstChar { it.uppercase(ru) }
        glanceDateTitle.text = dateStr

        val cal = Calendar.getInstance()
        val curHour = cal.get(Calendar.HOUR_OF_DAY)
        val nextHour = (curHour + 1) % 24
        val timeOfDay = when (curHour) {
            in 5..11 -> "Утренний фокус"
            in 12..17 -> "Дневной ритм"
            in 18..22 -> "Вечерний режим"
            else -> "Ночной OLED-стелс"
        }
        glanceNextHour.text = String.format(Locale.US, "%s · %02d:00 → %02d:00", timeOfDay, curHour, nextHour)

        val tierLabel = when (tuning.profile) {
            PerfProfile.ULTRA_LIGHT -> "ULTRA-LIGHT"
            PerfProfile.BALANCED -> "BALANCED"
            PerfProfile.MAX_SMOOTH -> "MAX SMOOTH"
        }
        glanceTierBadge.text = tierLabel
        glanceTierBadge.setTextColor(accent)
        glanceTierBadge.background = UiKit.roundedBg(
            Color.argb(34, Color.red(accent), Color.green(accent), Color.blue(accent)),
            UiKit.dp(context, 8f).toFloat(),
            Color.argb(95, Color.red(accent), Color.green(accent), Color.blue(accent)),
            UiKit.dp(context, 1f)
        )

        val batLabel = when {
            batteryPercent in 0..100 && isCharging -> "$batteryPercent% · Заряд"
            batteryPercent in 0..100 -> "$batteryPercent% Батарея"
            else -> "Питание OK"
        }
        glanceBatteryPill.text = batLabel
        glanceBatteryPill.fontFeatureSettings = "tnum"
        glanceBatteryPill.setTextColor(if (isCharging) UiKit.COLOR_OK else UiKit.COLOR_TEXT_PRIMARY)
        glanceBatteryPill.compoundDrawablePadding = UiKit.dp(context, 4f)
        glanceBatteryPill.setCompoundDrawablesRelative(
            UiKit.tintedIcon(context, R.drawable.ic_bolt, 12f, if (isCharging) UiKit.COLOR_OK else accent),
            null, null, null
        )

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(mi)
        val freeGb = mi.availMem / (1024.0 * 1024.0 * 1024.0)
        glanceRamPill.text = String.format(Locale.US, "%.1f ГБ своб.", freeGb)
        glanceRamPill.fontFeatureSettings = "tnum"
        glanceRamPill.setTextColor(UiKit.COLOR_TEXT_PRIMARY)
        glanceRamPill.compoundDrawablePadding = UiKit.dp(context, 4f)
        glanceRamPill.setCompoundDrawablesRelative(
            UiKit.tintedIcon(context, R.drawable.ic_ram_clean, 12f, accent),
            null, null, null
        )

        glanceStatusPill.text = if (prefs.zenModeActive) "Дзен" else "Офлайн"
        glanceStatusPill.setTextColor(if (prefs.zenModeActive) accent else UiKit.COLOR_TEXT_SECONDARY)
        glanceStatusPill.compoundDrawablePadding = UiKit.dp(context, 4f)
        glanceStatusPill.setCompoundDrawablesRelative(
            UiKit.tintedIcon(context, if (prefs.zenModeActive) R.drawable.ic_zen else R.drawable.ic_shield, 12f, if (prefs.zenModeActive) accent else UiKit.COLOR_OK),
            null, null, null
        )

        val pillBg = UiKit.roundedBg(UiKit.COLOR_PILL, UiKit.dp(context, 10f).toFloat(), UiKit.COLOR_BORDER, 1)
        glanceBatteryPill.background = pillBg
        glanceRamPill.background = UiKit.rippleRounded(UiKit.COLOR_PILL, UiKit.dp(context, 10f).toFloat(), UiKit.COLOR_BORDER, 1)
        glanceStatusPill.background = UiKit.roundedBg(UiKit.COLOR_PILL, UiKit.dp(context, 10f).toFloat(), UiKit.COLOR_BORDER, 1)
    }

    private fun bindWidgetCard(
        prefs: LauncherPrefs,
        accent: Int,
        focusWidget: HomeItem.Widget?,
        widgetController: AppWidgetController,
        neuralExtensions: List<NeuralExtension>,
        neuralHost: NeuralWidgetCardView.ActionHost?
    ) {
        widgetCard.removeAllViews()

        if (focusWidget != null) {
            if (focusWidget.isUnboundPlaceholder) {
                val restoreTv = TextView(context).apply {
                    text = "Нажми, чтобы восстановить виджет\n${focusWidget.provider.substringAfterLast('/')}"
                    textSize = 12.5f
                    setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                    gravity = Gravity.CENTER
                    val p = UiKit.dp(context, 12f)
                    setPadding(p, p, p, p)
                    background = GlassStyleHelper.surfaceBackground(context, prefs, radiusDp = 16f, ripple = true)
                    setOnClickListener { onRebindWidget?.invoke(focusWidget) }
                    setOnLongClickListener {
                        onWidgetLongPress?.invoke(focusWidget)
                        true
                    }
                }
                widgetCard.addView(restoreTv, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
                return
            }

            val widthDp = ((resources.displayMetrics.widthPixels / resources.displayMetrics.density) - 36f).toInt()
            val hostView = widgetController.createHostView(
                activityContext = context,
                appWidgetId = focusWidget.appWidgetId,
                widthDp = widthDp,
                heightDp = 104,
                onLongPress = { onWidgetLongPress?.invoke(focusWidget) }
            )
            if (hostView != null) {
                widgetCard.addView(hostView, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
                return
            }
        }

        // Fallback to top pinned AI Micro-Widget(s) cleanly inside bounded ScrollView
        val pinnedNeural = neuralExtensions
            .filter { it.enabled && it.kind == ExtensionKind.MICRO_WIDGET && it.pinnedToFocus }
            .ifEmpty { neuralExtensions.filter { it.enabled && it.kind == ExtensionKind.MICRO_WIDGET } }
            .take(2)
        if (pinnedNeural.isNotEmpty() && neuralHost != null) {
            val scroll = ScrollView(context).apply {
                isVerticalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
                layoutParams = FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            }
            val stack = LinearLayout(context).apply {
                orientation = VERTICAL
                layoutParams = FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            }
            pinnedNeural.forEachIndexed { idx, ext ->
                val card = NeuralWidgetCardView(context).apply {
                    layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                        if (idx > 0) topMargin = UiKit.dp(context, 6f)
                    }
                }
                card.bind(ext, prefs, neuralHost)
                stack.addView(card)
            }
            scroll.addView(stack)
            widgetCard.addView(scroll)
            return
        }

        // Clean empty state with instant "+ Виджет" and "ИИ-Студия" buttons
        val emptyBox = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            val ph = UiKit.dp(context, 13f)
            val pv = UiKit.dp(context, 10f)
            setPadding(ph, pv, ph, pv)
            background = GlassStyleHelper.surfaceBackground(context, prefs, radiusDp = 16f, ripple = false)
            layoutParams = FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        emptyBox.addView(TextView(context).apply {
            text = "Виджеты и ИИ-микромодули"
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
        })
        emptyBox.addView(TextView(context).apply {
            text = "Закрепи системный виджет или мини-модуль из ИИ-Студии"
            textSize = 11.5f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, UiKit.dp(context, 2f), 0, UiKit.dp(context, 8f))
        })
        val btnRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        val addWidgetBtn = TextView(context).apply {
            text = "+ Виджет"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(UiKit.COLOR_OLED_BLACK)
            val pv = UiKit.dp(context, 7f)
            setPadding(UiKit.dp(context, 10f), pv, UiKit.dp(context, 10f), pv)
            background = UiKit.rippleRounded(accent, UiKit.dp(context, 10f).toFloat())
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiKit.dp(context, 8f)
            }
            setOnClickListener { onPickWidget?.invoke() }
            TactileSpringHelper.attachPressSpring(this) { isSpringEnabled() }
        }
        val openStudioBtn = TextView(context).apply {
            text = "ИИ-Студия"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(accent)
            val pv = UiKit.dp(context, 7f)
            setPadding(UiKit.dp(context, 10f), pv, UiKit.dp(context, 10f), pv)
            background = UiKit.rippleRounded(UiKit.COLOR_PILL, UiKit.dp(context, 10f).toFloat(), UiKit.COLOR_BORDER, 1)
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { onOpenNeuralStudio?.invoke() }
            TactileSpringHelper.attachPressSpring(this) { isSpringEnabled() }
        }
        btnRow.addView(addWidgetBtn)
        btnRow.addView(openStudioBtn)
        emptyBox.addView(btnRow)
        widgetCard.addView(emptyBox)
    }

    private fun bindNoteCard(prefs: LauncherPrefs, accent: Int, noteText: String) {
        val hasNote = noteText.isNotBlank()
        noteCard.background = GlassStyleHelper.surfaceBackground(
            context = context,
            prefs = prefs,
            radiusDp = 16f,
            accentStroke = hasNote,
            ripple = true
        )
        noteHeaderLabel.setTextColor(if (hasNote) accent else UiKit.COLOR_TEXT_MUTED)
        val pin = ContextCompat.getDrawable(context, R.drawable.ic_pin)?.mutate()
        if (pin != null) {
            val ps = UiKit.dp(context, 13f)
            pin.setBounds(0, 0, ps, ps)
            DrawableCompat.setTint(pin, if (hasNote) accent else UiKit.COLOR_TEXT_MUTED)
            noteHeaderLabel.setCompoundDrawablesRelative(pin, null, null, null)
        }
        noteEditHint.text = if (hasNote) "Редактировать" else "+ Записать"
        noteEditHint.setTextColor(if (hasNote) UiKit.COLOR_TEXT_SECONDARY else accent)
        noteBody.text = if (hasNote) {
            noteText
        } else {
            "Нажми, чтобы записать напоминание, или набери «+ текст» в поиске…"
        }
        noteBody.setTextColor(if (hasNote) UiKit.COLOR_TEXT_PRIMARY else UiKit.COLOR_TEXT_MUTED)
    }

    private fun bindMediaCard(prefs: LauncherPrefs, accent: Int, media: MediaSnapshot?) {
        val active = media != null
        mediaCard.background = GlassStyleHelper.surfaceBackground(
            context = context,
            prefs = prefs,
            radiusDp = 16f,
            accentStroke = active,
            ripple = false
        )
        if (media != null) {
            mediaTitle.text = "♫ ${media.title}"
            mediaArtist.text = media.artist.ifBlank { "Активный медиаплеер" }
            mediaPlayBtn.text = if (media.isPlaying) "⏸" else "▶"
            mediaPlayBtn.setTextColor(accent)
            mediaControlsRow.visibility = View.VISIBLE
        } else {
            mediaTitle.text = "Сейчас ничего не играет"
            mediaArtist.text = "Запусти музыку или подкаст — управление появится здесь автоматически"
            mediaControlsRow.visibility = View.GONE
        }
    }

    private fun updateDotIndicators(animated: Boolean) {
        val accent = lastPrefs.resolvedAccentColor
        val allowMotion = animated && TactileSpringHelper.isMotionAllowed(context, lastTuning)
        val dotRadius = UiKit.dp(context, 2.5f).toFloat()
        for (i in dotViews.indices) {
            val dot = dotViews[i]
            val active = i == currentCardIndex
            dot.background = UiKit.roundedBg(
                if (active) accent else Color.argb(95, 255, 255, 255),
                dotRadius
            )
            val targetScaleX = if (active) 2.0f else 0.72f
            val targetAlpha = if (active) 1f else 0.48f
            if (allowMotion) {
                dot.animate().cancel()
                dot.animate()
                    .scaleX(targetScaleX)
                    .alpha(targetAlpha)
                    .setDuration(155L)
                    .setInterpolator(WindowAnimationController.EASE_OUT_STRONG)
                    .start()
            } else {
                dot.animate().cancel()
                dot.scaleX = targetScaleX
                dot.alpha = targetAlpha
            }
        }
    }

    private fun makeCardRoot(): LinearLayout = LinearLayout(context).apply {
        val ph = UiKit.dp(context, 13f)
        val pv = UiKit.dp(context, 10f)
        setPadding(ph, pv, ph, pv)
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, cardHeightPx)
    }

    private fun makeTelemetryPill(addEndMargin: Boolean): TextView = TextView(context).apply {
        textSize = 11.5f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        gravity = Gravity.CENTER
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        val ph = UiKit.dp(context, 8f)
        val pv = UiKit.dp(context, 5f)
        setPadding(ph, pv, ph, pv)
        layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            if (addEndMargin) marginEnd = UiKit.dp(context, 6f)
        }
    }

    private fun makeMediaCtrl(symbol: String, onClick: () -> Unit): TextView = TextView(context).apply {
        text = symbol
        textSize = 15f
        gravity = Gravity.CENTER
        setTextColor(UiKit.COLOR_TEXT_PRIMARY)
        val s = UiKit.dp(context, 34f)
        layoutParams = LayoutParams(s, s).apply { marginStart = UiKit.dp(context, 4f) }
        background = UiKit.rippleRounded(UiKit.COLOR_PILL, s / 2f)
        setOnClickListener { onClick() }
        TactileSpringHelper.attachPressSpring(this) { isSpringEnabled() }
    }

    /**
     * Lightweight snapping HorizontalScrollView that coexists cleanly inside the outer
     * workspace ViewPager2 and vertical WorkspaceTouchContainer.
     * Axis disambiguation happens inside dispatchTouchEvent() so both clickable and non-clickable
     * cards behave identically with zero premature steals from outer ViewPager2.
     */
    private class SnapDeckScroller(
        context: Context,
        private val row: LinearLayout,
        private val canCardScrollVertically: (page: Int, direction: Int) -> Boolean,
        private val isSmoothSnapAllowed: () -> Boolean,
        private val onPageChanged: (Int) -> Unit
    ) : HorizontalScrollView(context) {

        private enum class DragAxis { UNDECIDED, HORIZONTAL_SELF, VERTICAL_CHILD, YIELD_TO_PARENT }

        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        private val disambigSlop = touchSlop * 0.7f
        private var currentPage = 0
        private var downX = 0f
        private var downY = 0f
        private var dragAxis = DragAxis.UNDECIDED
        private var velocityTracker: VelocityTracker? = null

        init {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isFillViewport = false
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val pageW = (MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight).coerceAtLeast(1)
            for (i in 0 until row.childCount) {
                val child = row.getChildAt(i)
                val lp = child.layoutParams
                if (lp != null && lp.width != pageW) {
                    lp.width = pageW
                    child.layoutParams = lp
                }
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            if (w > 0) {
                post { scrollTo(currentPage * w, 0) }
            }
        }

        override fun fling(velocityX: Int) {
            // Disabled so our deterministic VelocityTracker snapToPage owns final settle cleanly.
        }

        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.x
                    downY = ev.y
                    dragAxis = DragAxis.UNDECIDED
                    // Hold outer ViewPager2 until movement direction is known
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (dragAxis == DragAxis.UNDECIDED) {
                        val dx = ev.x - downX
                        val dy = ev.y - downY
                        val absX = abs(dx)
                        val absY = abs(dy)
                        if (absY > disambigSlop && absY > absX * 1.15f) {
                            val dir = if (dy < 0f) 1 else -1
                            if (canCardScrollVertically(currentPage, dir)) {
                                dragAxis = DragAxis.VERTICAL_CHILD
                                parent?.requestDisallowInterceptTouchEvent(true)
                            } else {
                                dragAxis = DragAxis.YIELD_TO_PARENT
                                parent?.requestDisallowInterceptTouchEvent(false)
                            }
                        } else if (absX > disambigSlop && absX >= absY) {
                            val lastIdx = (row.childCount - 1).coerceAtLeast(0)
                            val canScroll = (dx < 0f && currentPage < lastIdx) || (dx > 0f && currentPage > 0)
                            if (canScroll) {
                                dragAxis = DragAxis.HORIZONTAL_SELF
                                parent?.requestDisallowInterceptTouchEvent(true)
                            } else {
                                // At first/last card edge -> yield smoothly to outer ViewPager2 (Focus <-> Grid)
                                dragAxis = DragAxis.YIELD_TO_PARENT
                                parent?.requestDisallowInterceptTouchEvent(false)
                            }
                        }
                    } else if (dragAxis == DragAxis.HORIZONTAL_SELF || dragAxis == DragAxis.VERTICAL_CHILD) {
                        parent?.requestDisallowInterceptTouchEvent(true)
                    } else {
                        parent?.requestDisallowInterceptTouchEvent(false)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    parent?.requestDisallowInterceptTouchEvent(false)
                }
            }
            return super.dispatchTouchEvent(ev)
        }

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            return when (dragAxis) {
                DragAxis.YIELD_TO_PARENT, DragAxis.VERTICAL_CHILD -> false
                DragAxis.HORIZONTAL_SELF -> {
                    super.onInterceptTouchEvent(ev)
                    true
                }
                DragAxis.UNDECIDED -> super.onInterceptTouchEvent(ev)
            }
        }

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            if (dragAxis == DragAxis.YIELD_TO_PARENT) {
                recycleTracker()
                return false
            }

            if (velocityTracker == null) {
                velocityTracker = VelocityTracker.obtain()
            }
            velocityTracker?.addMovement(ev)

            when (ev.actionMasked) {
                MotionEvent.ACTION_CANCEL -> {
                    recycleTracker()
                    snapToPage(currentPage, smooth = isSmoothSnapAllowed())
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    val pageW = width.coerceAtLeast(1)
                    val lastIdx = (row.childCount - 1).coerceAtLeast(0)
                    velocityTracker?.computeCurrentVelocity(1000)
                    val vx = velocityTracker?.xVelocity ?: 0f
                    recycleTracker()
                    val target = when {
                        vx < -360f -> (currentPage + 1).coerceAtMost(lastIdx)
                        vx > 360f -> (currentPage - 1).coerceAtLeast(0)
                        else -> ((scrollX + pageW / 2) / pageW).coerceIn(0, lastIdx)
                    }
                    snapToPage(target, smooth = isSmoothSnapAllowed())
                    return true
                }
            }
            return super.onTouchEvent(ev)
        }

        fun snapToPage(page: Int, smooth: Boolean) {
            val lastIdx = (row.childCount - 1).coerceAtLeast(0)
            val clamped = page.coerceIn(0, lastIdx)
            currentPage = clamped
            val targetX = clamped * width.coerceAtLeast(1)
            if (smooth) {
                smoothScrollTo(targetX, 0)
            } else {
                scrollTo(targetX, 0)
            }
            onPageChanged(clamped)
        }

        private fun recycleTracker() {
            velocityTracker?.recycle()
            velocityTracker = null
        }

        override fun onDetachedFromWindow() {
            recycleTracker()
            super.onDetachedFromWindow()
        }
    }

    companion object {
        private const val CARD_COUNT = 4
    }
}
