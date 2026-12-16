package com.blacklauncher.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.blacklauncher.app.model.LauncherPrefs
import com.blacklauncher.app.neural.ExtensionValidator
import com.blacklauncher.app.neural.NeuralExtension
import com.blacklauncher.app.neural.WidgetArchetype
import com.blacklauncher.app.util.JsonCodec
import com.blacklauncher.app.util.JsonValue
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Pure native Android View rendering interactive sandboxed AI Micro-Widgets at 60/120fps.
 * Zero WebView overhead; Pomodoro ticker runs ONLY while actively counting down & attached.
 */
class NeuralWidgetCardView(context: Context) : LinearLayout(context) {

    interface ActionHost {
        fun onSaveState(extensionId: String, newStateJson: String)
        fun onToggleTorch()
        fun onToggleZen()
        fun onBoostRam()
        fun onOpenNeuralStudio()
    }

    private val handler = Handler(Looper.getMainLooper())
    private var activeTicker: Runnable? = null

    init {
        orientation = VERTICAL
        val ph = UiKit.dp(context, 13f)
        val pv = UiKit.dp(context, 10f)
        setPadding(ph, pv, ph, pv)
    }

    fun bind(ext: NeuralExtension, prefs: LauncherPrefs, host: ActionHost) {
        stopTicker()
        removeAllViews()

        val accent = LauncherPrefs.parseHexColorOrNull(ext.accentHex) ?: prefs.resolvedAccentColor
        background = GlassStyleHelper.surfaceBackground(
            context = context,
            prefs = prefs,
            radiusDp = 16f,
            accentStroke = true,
            ripple = false,
            accentOverride = accent
        )

        val cfg = runCatching { JsonCodec.parse(ext.configJson) as? JsonValue.Obj }.getOrNull()
            ?: JsonValue.Obj(emptyMap())
        val state = runCatching { JsonCodec.parse(ext.stateJson) as? JsonValue.Obj }.getOrNull()
            ?: JsonValue.Obj(emptyMap())
        val archetype = cfg.str("archetype")?.let {
            runCatching { WidgetArchetype.valueOf(it) }.getOrNull()
        } ?: WidgetArchetype.DAY_PROGRESS

        when (archetype) {
            WidgetArchetype.POMODORO_TIMER -> renderPomodoro(ext, cfg, state, prefs, accent, host)
            WidgetArchetype.HABIT_COUNTER -> renderHabitCounter(ext, cfg, state, prefs, accent, host)
            WidgetArchetype.COUNTDOWN_DEADLINE -> renderCountdown(ext, cfg, accent)
            WidgetArchetype.DAY_PROGRESS -> renderDayProgress(ext, cfg, accent)
            WidgetArchetype.CHECKLIST_CARD -> renderChecklist(ext, cfg, state, prefs, accent, host)
            WidgetArchetype.QUICK_MACRO_PANEL -> renderMacroPanel(ext, cfg, prefs, accent, host)
        }
    }

    private fun renderPomodoro(
        ext: NeuralExtension,
        cfg: JsonValue.Obj,
        state: JsonValue.Obj,
        prefs: LauncherPrefs,
        accent: Int,
        host: ActionHost
    ) {
        val totalSec = ((cfg.int("durationMin") ?: 25).coerceIn(1, 240)) * 60
        var remaining = (state.int("remainingSec") ?: totalSec).coerceIn(0, totalSec)
        var running = state.bool("running") ?: false

        val topRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleCol = LinearLayout(context).apply {
            orientation = VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(context).apply {
            text = ext.title
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        val statusTv = TextView(context).apply {
            text = if (running) "Фокус активен" else "Готов · ${totalSec / 60} мин"
            textSize = 11.5f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
        }
        titleCol.addView(statusTv)

        val timeTv = TextView(context).apply {
            text = formatSec(remaining)
            textSize = 22f
            typeface = Typeface.MONOSPACE
            setTextColor(accent)
            setPadding(UiKit.dp(context, 8f), 0, UiKit.dp(context, 8f), 0)
        }

        val startBtn = makePillBtn(if (running) "Пауза" else "Старт", accent, UiKit.COLOR_OLED_BLACK)
        val resetBtn = makePillBtn("↺", UiKit.COLOR_PILL, UiKit.COLOR_TEXT_PRIMARY).apply {
            (layoutParams as LayoutParams).marginStart = UiKit.dp(context, 6f)
        }

        topRow.addView(titleCol)
        topRow.addView(timeTv)
        topRow.addView(startBtn)
        topRow.addView(resetBtn)
        addView(topRow)

        val progressFill = addProgressBar(accent, 1f - (remaining.toFloat() / totalSec.coerceAtLeast(1)))

        fun persist(runState: Boolean, rem: Int) {
            val s = JsonValue.Obj(
                linkedMapOf(
                    "remainingSec" to JsonValue.Num(rem.toDouble()),
                    "running" to JsonValue.Bool(runState)
                )
            )
            host.onSaveState(ext.id, JsonCodec.stringify(s, pretty = false))
        }

        fun updateVisuals() {
            timeTv.text = formatSec(remaining)
            startBtn.text = if (running) "Пауза" else "Старт"
            statusTv.text = when {
                remaining == 0 -> "Сессия завершена"
                running -> "Идёт фокус-сессия"
                remaining < totalSec -> "На паузе"
                else -> "Готов · ${totalSec / 60} мин"
            }
            updateProgressFill(progressFill, 1f - (remaining.toFloat() / totalSec.coerceAtLeast(1)))
        }

        fun scheduleTick() {
            stopTicker()
            if (!running) return
            val runnable = object : Runnable {
                override fun run() {
                    if (!running) return
                    if (remaining > 0) {
                        remaining--
                        updateVisuals()
                        if (remaining == 0) {
                            running = false
                            if (prefs.hapticFeedback) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            Toast.makeText(context, "${ext.title}: время вышло", Toast.LENGTH_SHORT).show()
                            updateVisuals()
                            persist(false, 0)
                        } else {
                            handler.postDelayed(this, 1000L)
                        }
                    }
                }
            }
            activeTicker = runnable
            handler.postDelayed(runnable, 1000L)
        }

        startBtn.setOnClickListener {
            if (prefs.hapticFeedback) it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            if (remaining == 0) remaining = totalSec
            running = !running
            updateVisuals()
            if (running) scheduleTick() else stopTicker()
            persist(running, remaining)
        }

        resetBtn.setOnClickListener {
            if (prefs.hapticFeedback) it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            running = false
            remaining = totalSec
            stopTicker()
            updateVisuals()
            persist(false, remaining)
        }

        if (running && remaining > 0) {
            scheduleTick()
        }
    }

    private fun renderHabitCounter(
        ext: NeuralExtension,
        cfg: JsonValue.Obj,
        state: JsonValue.Obj,
        prefs: LauncherPrefs,
        accent: Int,
        host: ActionHost
    ) {
        val goal = (cfg.int("goal") ?: 8).coerceIn(1, 100000)
        val step = (cfg.int("step") ?: 1).coerceIn(1, 10000)
        val unit = cfg.str("unit").orEmpty().ifBlank { "раз" }
        var count = (state.int("count") ?: 0).coerceAtLeast(0)

        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val infoCol = LinearLayout(context).apply {
            orientation = VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        infoCol.addView(TextView(context).apply {
            text = ext.title
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        val statTv = TextView(context).apply {
            text = "$count / $goal $unit"
            textSize = 12f
            setTextColor(accent)
        }
        infoCol.addView(statTv)

        val minusBtn = makePillBtn("−", UiKit.COLOR_PILL, UiKit.COLOR_TEXT_PRIMARY)
        val plusBtn = makePillBtn("+$step", accent, UiKit.COLOR_OLED_BLACK).apply {
            (layoutParams as LayoutParams).marginStart = UiKit.dp(context, 6f)
        }
        val resetBtn = makePillBtn("↺", UiKit.COLOR_PILL, UiKit.COLOR_TEXT_SECONDARY).apply {
            (layoutParams as LayoutParams).marginStart = UiKit.dp(context, 6f)
        }

        row.addView(infoCol)
        row.addView(minusBtn)
        row.addView(plusBtn)
        row.addView(resetBtn)
        addView(row)

        val fill = addProgressBar(accent, (count.toFloat() / goal).coerceIn(0f, 1f))

        fun applyCount(next: Int) {
            count = next.coerceAtLeast(0)
            statTv.text = if (count >= goal) "$count / $goal $unit · Цель выполнена" else "$count / $goal $unit"
            updateProgressFill(fill, (count.toFloat() / goal).coerceIn(0f, 1f))
            val s = JsonValue.Obj(linkedMapOf("count" to JsonValue.Num(count.toDouble())))
            host.onSaveState(ext.id, JsonCodec.stringify(s, pretty = false))
        }

        minusBtn.setOnClickListener {
            if (prefs.hapticFeedback) it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            applyCount(count - step)
        }
        plusBtn.setOnClickListener {
            if (prefs.hapticFeedback) it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            applyCount(count + step)
        }
        resetBtn.setOnClickListener {
            if (prefs.hapticFeedback) it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            applyCount(0)
        }
    }

    private fun renderCountdown(ext: NeuralExtension, cfg: JsonValue.Obj, accent: Int) {
        val dateStr = cfg.str("targetDate") ?: "2027-01-01"
        val label = cfg.str("eventLabel")?.ifBlank { ext.title } ?: ext.title
        val targetMs = runCatching {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateStr)?.time
        }.getOrNull() ?: (System.currentTimeMillis() + 86_400_000L * 30)
        val diffMs = (targetMs - System.currentTimeMillis()).coerceAtLeast(0L)
        val days = diffMs / 86_400_000L
        val hours = (diffMs % 86_400_000L) / 3_600_000L

        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val col = LinearLayout(context).apply {
            orientation = VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(TextView(context).apply {
            text = label
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        col.addView(TextView(context).apply {
            text = "Дата: $dateStr"
            textSize = 11.5f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
        })
        val badge = TextView(context).apply {
            text = if (diffMs == 0L) "Сегодня" else "$days дн · $hours ч"
            textSize = 15f
            typeface = Typeface.MONOSPACE
            setTextColor(accent)
        }
        row.addView(col)
        row.addView(badge)
        addView(row)
    }

    private fun renderDayProgress(ext: NeuralExtension, cfg: JsonValue.Obj, accent: Int) {
        val startH = (cfg.int("startHour") ?: 7).coerceIn(0, 22)
        val endH = (cfg.int("endHour") ?: 23).coerceIn(startH + 1, 24)
        val cal = Calendar.getInstance()
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val dayFrac = ((nowMin - startH * 60).toFloat() / ((endH - startH) * 60).coerceAtLeast(1)).coerceIn(0f, 1f)
        val dayPct = (dayFrac * 100).toInt()
        val dow = ((cal.get(Calendar.DAY_OF_WEEK) + 5) % 7) + 1 // Mon=1..Sun=7
        val weekPct = (((dow - 1 + dayFrac) / 7f) * 100).toInt().coerceIn(0, 100)

        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(TextView(context).apply {
            text = ext.title
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(TextView(context).apply {
            text = "День $dayPct% · Неделя $weekPct%"
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextColor(accent)
        })
        addView(row)
        addProgressBar(accent, dayFrac)
    }

    private fun renderChecklist(
        ext: NeuralExtension,
        cfg: JsonValue.Obj,
        state: JsonValue.Obj,
        prefs: LauncherPrefs,
        accent: Int,
        host: ActionHost
    ) {
        val items = cfg.arr("items")?.items?.mapNotNull { (it as? JsonValue.Str)?.value }.orEmpty()
        val checkedSet = state.arr("checked")?.items?.mapNotNull { (it as? JsonValue.Num)?.value?.toInt() }
            ?.toMutableSet() ?: mutableSetOf()

        val header = TextView(context).apply {
            text = "${ext.title} (${checkedSet.size}/${items.size})"
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setPadding(0, 0, 0, UiKit.dp(context, 6f))
        }
        addView(header)

        items.forEachIndexed { idx, label ->
            val tv = TextView(context).apply {
                val done = idx in checkedSet
                text = if (done) "✓  $label" else "○  $label"
                textSize = 12.5f
                setTextColor(if (done) accent else UiKit.COLOR_TEXT_PRIMARY)
                alpha = if (done) 0.7f else 1f
                setPadding(UiKit.dp(context, 4f), UiKit.dp(context, 4f), UiKit.dp(context, 4f), UiKit.dp(context, 4f))
            }
            tv.setOnClickListener {
                if (prefs.hapticFeedback) it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                if (idx in checkedSet) checkedSet.remove(idx) else checkedSet.add(idx)
                val done = idx in checkedSet
                tv.text = if (done) "✓  $label" else "○  $label"
                tv.setTextColor(if (done) accent else UiKit.COLOR_TEXT_PRIMARY)
                tv.alpha = if (done) 0.7f else 1f
                header.text = "${ext.title} (${checkedSet.size}/${items.size})"
                val s = JsonValue.Obj(
                    linkedMapOf("checked" to JsonValue.Arr(checkedSet.sorted().map { n -> JsonValue.Num(n.toDouble()) }))
                )
                host.onSaveState(ext.id, JsonCodec.stringify(s, pretty = false))
            }
            addView(tv)
        }
    }

    private fun renderMacroPanel(
        ext: NeuralExtension,
        cfg: JsonValue.Obj,
        prefs: LauncherPrefs,
        accent: Int,
        host: ActionHost
    ) {
        addView(TextView(context).apply {
            text = ext.title
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setPadding(0, 0, 0, UiKit.dp(context, 7f))
        })
        val row = LinearLayout(context).apply { orientation = HORIZONTAL }
        val rawBtns = cfg.arr("buttons")?.items?.mapNotNull { it as? JsonValue.Obj }.orEmpty().take(4)
        rawBtns.forEachIndexed { idx, b ->
            val label = b.str("label") ?: "Действие"
            val act = b.str("actionType").orEmpty()
            val target = b.str("actionTarget").orEmpty()
            val chip = TextView(context).apply {
                text = label
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(if (idx == 0) UiKit.COLOR_OLED_BLACK else UiKit.COLOR_TEXT_PRIMARY)
                val pv = UiKit.dp(context, 8f)
                setPadding(UiKit.dp(context, 8f), pv, UiKit.dp(context, 8f), pv)
                background = if (idx == 0) {
                    UiKit.rippleRounded(accent, UiKit.dp(context, 10f).toFloat())
                } else {
                    UiKit.rippleRounded(UiKit.COLOR_PILL, UiKit.dp(context, 10f).toFloat(), UiKit.COLOR_BORDER, 1)
                }
                layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = UiKit.dp(context, 6f)
                }
                setOnClickListener {
                    if (prefs.hapticFeedback) it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    executeMacroAction(act, target, host)
                }
            }
            row.addView(chip)
        }
        addView(row)
    }

    private fun executeMacroAction(actionType: String, target: String, host: ActionHost) {
        when (actionType) {
            "TOGGLE_TORCH" -> host.onToggleTorch()
            "TOGGLE_ZEN" -> host.onToggleZen()
            "BOOST_RAM" -> host.onBoostRam()
            "OPEN_STUDIO" -> host.onOpenNeuralStudio()
            "DIAL" -> {
                val safe = target.filter { it.isDigit() || it == '+' }
                if (safe.isNotEmpty()) {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(safe)}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
            }
            "OPEN_URL" -> {
                if (ExtensionValidator.isSafeUri(target)) {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(target)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
            }
            "LAUNCH_PKG" -> {
                if (target.isNotBlank()) {
                    runCatching {
                        val intent = context.packageManager.getLaunchIntentForPackage(target)
                        if (intent != null) {
                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(intent)
                        }
                    }
                }
            }
        }
    }

    private fun makePillBtn(label: String, bg: Int, fg: Int): TextView = TextView(context).apply {
        text = label
        textSize = 12f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(fg)
        val ph = UiKit.dp(context, 10f)
        val pv = UiKit.dp(context, 6f)
        setPadding(ph, pv, ph, pv)
        background = UiKit.rippleRounded(bg, UiKit.dp(context, 10f).toFloat())
        layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
    }

    private fun addProgressBar(accent: Int, fraction: Float): View {
        val h = UiKit.dp(context, 5f)
        val track = FrameLayout(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, h).apply {
                topMargin = UiKit.dp(context, 8f)
            }
            background = UiKit.roundedBg(Color.argb(46, 255, 255, 255), h / 2f)
        }
        val fill = View(context).apply {
            background = UiKit.roundedBg(accent, h / 2f)
            layoutParams = FrameLayout.LayoutParams(0, h)
        }
        track.addView(fill)
        addView(track)
        track.post { updateProgressFill(fill, fraction) }
        return fill
    }

    private fun updateProgressFill(fill: View, fraction: Float) {
        val parentW = (fill.parent as? View)?.width ?: return
        if (parentW <= 0) return
        val lp = fill.layoutParams
        lp.width = (parentW * fraction.coerceIn(0f, 1f)).toInt()
        fill.layoutParams = lp
    }

    private fun formatSec(totalSec: Int): String {
        val m = totalSec / 60
        val s = totalSec % 60
        return String.format("%02d:%02d", m, s)
    }

    private fun stopTicker() {
        activeTicker?.let { handler.removeCallbacks(it) }
        activeTicker = null
    }

    override fun onDetachedFromWindow() {
        stopTicker()
        super.onDetachedFromWindow()
    }
}
