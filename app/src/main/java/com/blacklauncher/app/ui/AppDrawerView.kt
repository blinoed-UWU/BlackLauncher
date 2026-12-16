package com.blacklauncher.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.blacklauncher.app.R
import com.blacklauncher.app.autotune.PerfProfile
import com.blacklauncher.app.autotune.PerformanceAutoTuner
import com.blacklauncher.app.autotune.TuningConfig
import com.blacklauncher.app.icons.IconCache
import com.blacklauncher.app.model.AppCategory
import com.blacklauncher.app.model.AppEntry
import com.blacklauncher.app.model.LauncherPrefs
import com.blacklauncher.app.model.WindowAnimStyle
import com.blacklauncher.app.neural.ExtensionKind
import com.blacklauncher.app.neural.ExtensionValidator
import com.blacklauncher.app.neural.NeuralExtension
import com.blacklauncher.app.search.AppSearchEngine
import com.blacklauncher.app.search.MathEvaluator
import com.blacklauncher.app.search.QuickAction
import com.blacklauncher.app.search.QuickCommandEngine
import com.blacklauncher.app.search.UnitConverter
import com.blacklauncher.app.util.JsonCodec
import com.blacklauncher.app.util.JsonValue
import java.util.Locale

class AppDrawerView(
    context: Context,
    private val iconCache: IconCache,
    private val dragController: WorkspaceDragController? = null,
    private val anchoredPopup: AnchoredIconPopup? = null
) : FrameLayout(context) {

    var onLaunchApp: ((AppEntry, View) -> Unit)? = null
    var onLongPressApp: ((AppEntry, View) -> Unit)? = null
    var onAddToDesktop: ((AppEntry) -> Unit)? = null
    var onOpenSettings: (() -> Unit)? = null
    var onOpenNeuralStudio: (() -> Unit)? = null
    var onOpenVaultShortcut: (() -> Unit)? = null
    var onToggleGridMode: ((Boolean) -> Unit)? = null
    var onQuickActionTriggered: ((QuickAction) -> Unit)? = null
    var onProgressChanged: ((Float) -> Unit)? = null
    var onDismissed: (() -> Unit)? = null

    private var allApps: List<AppEntry> = emptyList()
    private var displayedApps: List<AppEntry> = emptyList()
    private var customOmniboxCommands: List<NeuralExtension> = emptyList()
    private var prefs: LauncherPrefs = LauncherPrefs()
    private var tuning: TuningConfig = PerformanceAutoTuner.configFor(PerfProfile.BALANCED)
    private var currentCategory: AppCategory = AppCategory.ALL
    private var currentQuery: String = ""
    private var isOpenState: Boolean = false

    private val searchRow: LinearLayout
    private val searchEdit: EditText
    private val clearBtn: ImageView
    private val viewModeBtn: ImageView
    private val omniboxCard: LinearLayout
    private val omniboxPrimary: TextView
    private val omniboxSecondary: TextView
    private val quickCmdRow: LinearLayout
    private val chipScroller: HorizontalScrollView
    private val categoryChips = LinkedHashMap<AppCategory, TextView>()
    private val recyclerView: RecyclerView
    private val alphabetRail: AlphabetIndexRailView
    private val letterBubble: TextView
    private val searchFooter: LinearLayout
    private val webSearchBtn: TextView
    private val sysSettingsBtn: TextView
    private val adapter: DrawerAdapter

    val isDrawerOpen: Boolean
        get() = isOpenState

    init {
        setBackgroundColor(Color.argb(248, 0, 0, 0))
        visibility = View.GONE
        isClickable = true
        isFocusable = true

        val mainCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            setPadding(UiKit.dp(context, 14f), UiKit.dp(context, 10f), UiKit.dp(context, 8f), UiKit.dp(context, 10f))
        }

        // Top Search Bar Row
        searchRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, UiKit.dp(context, 48f)).apply {
                marginEnd = UiKit.dp(context, 6f)
            }
            setPadding(UiKit.dp(context, 12f), 0, UiKit.dp(context, 8f), 0)
            background = UiKit.roundedBg(
                UiKit.COLOR_PILL,
                UiKit.dp(context, 24f).toFloat(),
                UiKit.COLOR_BORDER,
                UiKit.dp(context, 1f)
            )
        }

        val searchIcon = ImageView(context).apply {
            setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_search))
            alpha = 0.8f
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(context, 18f), UiKit.dp(context, 18f)).apply {
                marginEnd = UiKit.dp(context, 8f)
            }
        }

        searchEdit = EditText(context).apply {
            hint = "Приложения, 3500-15%, 100 km to mi…"
            setHintTextColor(UiKit.COLOR_TEXT_MUTED)
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            textSize = 14f
            background = null
            isSingleLine = true
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
        }

        clearBtn = ImageView(context).apply {
            setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_close))
            visibility = View.GONE
            val p = UiKit.dp(context, 8f)
            setPadding(p, p, p, p)
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(context, 36f), UiKit.dp(context, 36f))
            setOnClickListener { searchEdit.setText("") }
        }

        viewModeBtn = ImageView(context).apply {
            setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_list_view))
            val p = UiKit.dp(context, 8f)
            setPadding(p, p, p, p)
            background = UiKit.rippleRounded(Color.TRANSPARENT, UiKit.dp(context, 18f).toFloat())
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(context, 36f), UiKit.dp(context, 36f))
            setOnClickListener { onToggleGridMode?.invoke(!prefs.drawerGridMode) }
        }

        val settingsBtn = ImageView(context).apply {
            setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_settings))
            val p = UiKit.dp(context, 8f)
            setPadding(p, p, p, p)
            background = UiKit.rippleRounded(Color.TRANSPARENT, UiKit.dp(context, 18f).toFloat())
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(context, 36f), UiKit.dp(context, 36f))
            setOnClickListener { onOpenSettings?.invoke() }
        }

        searchRow.addView(searchIcon)
        searchRow.addView(searchEdit)
        searchRow.addView(clearBtn)
        searchRow.addView(viewModeBtn)
        searchRow.addView(settingsBtn)
        mainCol.addView(searchRow)

        // Instant Omnibox Result Card (Math % OR Unit Converter)
        omniboxCard = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiKit.dp(context, 10f)
                marginEnd = UiKit.dp(context, 6f)
            }
            val p = UiKit.dp(context, 12f)
            setPadding(p, p, p, p)
        }
        val omniTextCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        omniboxPrimary = TextView(context).apply {
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
        }
        omniboxSecondary = TextView(context).apply {
            textSize = 12f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
        }
        omniTextCol.addView(omniboxPrimary)
        omniTextCol.addView(omniboxSecondary)
        val copyTag = TextView(context).apply {
            text = "Скопировать"
            textSize = 12f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
        }
        omniboxCard.addView(omniTextCol)
        omniboxCard.addView(copyTag)
        omniboxCard.setOnClickListener {
            val raw = omniboxCard.tag as? String ?: return@setOnClickListener
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("omnibox", raw))
            Toast.makeText(context, "Скопировано: $raw", Toast.LENGTH_SHORT).show()
        }
        mainCol.addView(omniboxCard)

        // Instant Quick Command / Direct Phone Call & SMS Bar
        quickCmdRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiKit.dp(context, 8f)
                marginEnd = UiKit.dp(context, 6f)
            }
        }
        mainCol.addView(quickCmdRow)

        // Smart Categories Horizontal Chips
        chipScroller = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiKit.dp(context, 10f)
                bottomMargin = UiKit.dp(context, 6f)
            }
        }
        val chipRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        for (cat in AppCategory.entries) {
            val chip = createChip(cat.titleRu) { selectCategory(cat) }
            categoryChips[cat] = chip
            chipRow.addView(chip)
        }
        chipScroller.addView(chipRow)
        mainCol.addView(chipScroller)

        // List + Alphabet Rail Area
        val bodyRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }

        adapter = DrawerAdapter()
        recyclerView = RecyclerView(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
            setHasFixedSize(true)
            setItemViewCacheSize(24)
            itemAnimator = null
            this.adapter = this@AppDrawerView.adapter
            layoutManager = GridLayoutManager(context, 4)
        }

        alphabetRail = AlphabetIndexRailView(context).apply {
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(context, 26f), LayoutParams.MATCH_PARENT).apply {
                topMargin = UiKit.dp(context, 6f)
                bottomMargin = UiKit.dp(context, 6f)
            }
            onSectionSelected = { letter, _ ->
                showLetterBubble(letter)
                scrollToSection(letter)
            }
            onTouchReleased = { letterBubble.visibility = View.GONE }
        }

        bodyRow.addView(recyclerView)
        bodyRow.addView(alphabetRail)
        mainCol.addView(bodyRow)

        // Footer Quick Actions during Search (External Browser & System Settings)
        searchFooter = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiKit.dp(context, 8f)
                marginEnd = UiKit.dp(context, 6f)
            }
        }
        webSearchBtn = TextView(context).apply {
            textSize = 13f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            gravity = Gravity.CENTER
            val p = UiKit.dp(context, 10f)
            setPadding(p, p, p, p)
            background = UiKit.rippleRounded(UiKit.COLOR_PILL, UiKit.dp(context, 12f).toFloat(), UiKit.COLOR_BORDER, 1)
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiKit.dp(context, 8f)
            }
            setOnClickListener { launchExternalWebSearch(currentQuery) }
        }
        sysSettingsBtn = TextView(context).apply {
            text = "Настройки Android"
            textSize = 13f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            gravity = Gravity.CENTER
            val p = UiKit.dp(context, 10f)
            setPadding(p, p, p, p)
            background = UiKit.rippleRounded(UiKit.COLOR_SURFACE, UiKit.dp(context, 12f).toFloat(), UiKit.COLOR_BORDER, 1)
            layoutParams = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            setOnClickListener {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
        searchFooter.addView(webSearchBtn)
        searchFooter.addView(sysSettingsBtn)
        mainCol.addView(searchFooter)

        addView(mainCol)

        letterBubble = TextView(context).apply {
            textSize = 30f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            gravity = Gravity.CENTER
            visibility = View.GONE
            val s = UiKit.dp(context, 68f)
            layoutParams = LayoutParams(s, s, Gravity.CENTER)
            background = UiKit.roundedBg(
                Color.argb(235, 22, 22, 29),
                UiKit.dp(context, 20f).toFloat(),
                UiKit.COLOR_ACCENT,
                UiKit.dp(context, 1f)
            )
        }
        addView(letterBubble)

        searchEdit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString().orEmpty()
                if (q.trim().equals("#vault", ignoreCase = true)) {
                    searchEdit.setText("")
                    hideKeyboard()
                    onOpenVaultShortcut?.invoke()
                    return
                }
                if (q.trim().equals("#ai", ignoreCase = true)) {
                    searchEdit.setText("")
                    hideKeyboard()
                    onOpenNeuralStudio?.invoke()
                    return
                }
                currentQuery = q
                clearBtn.visibility = if (q.isNotEmpty()) View.VISIBLE else View.GONE
                applyFilterAndRefresh()
            }
        })

        searchEdit.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                val first = displayedApps.firstOrNull()
                if (first != null) {
                    hideKeyboard()
                    onLaunchApp?.invoke(first, this)
                } else if (currentQuery.isNotBlank()) {
                    launchExternalWebSearch(currentQuery)
                }
                true
            } else {
                false
            }
        }

        refreshChipStyles()
    }

    fun applyInsets(topPx: Int, bottomPx: Int) {
        setPadding(0, topPx, 0, bottomPx)
    }

    fun updateData(
        apps: List<AppEntry>,
        nextPrefs: LauncherPrefs,
        nextTuning: TuningConfig,
        neuralExtensions: List<NeuralExtension> = emptyList()
    ) {
        val layoutModeChanged = prefs.drawerGridMode != nextPrefs.drawerGridMode || prefs.gridCols != nextPrefs.gridCols
        allApps = apps
        prefs = nextPrefs
        tuning = nextTuning
        customOmniboxCommands = neuralExtensions.filter { it.enabled && it.kind == ExtensionKind.OMNIBOX_COMMAND }

        setBackgroundColor(GlassStyleHelper.drawerBackdropColor(prefs))
        searchRow.background = GlassStyleHelper.surfaceBackground(context, prefs, radiusDp = 24f, ripple = false)

        viewModeBtn.setImageDrawable(
            ContextCompat.getDrawable(
                context,
                if (prefs.drawerGridMode) R.drawable.ic_list_view else R.drawable.ic_grid_view
            )
        )

        if (layoutModeChanged) {
            recyclerView.layoutManager = if (prefs.drawerGridMode) {
                GridLayoutManager(context, prefs.gridCols.coerceIn(4, 5))
            } else {
                LinearLayoutManager(context)
            }
        }
        refreshChipStyles()
        applyFilterAndRefresh()
    }

    /** Interactive finger-tracking progress from Home upward swipe (0f = hidden, 1f = full open). */
    fun setInteractiveDragProgress(fraction: Float) {
        val f = fraction.coerceIn(0f, 1f)
        if (visibility != View.VISIBLE && f > 0.01f) {
            visibility = View.VISIBLE
        }
        val travelY = (height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels) * 0.24f
        translationY = travelY * (1f - f)
        alpha = f
        onProgressChanged?.invoke(f)
    }

    fun finishInteractiveDrag(shouldOpen: Boolean) {
        if (shouldOpen) {
            open(focusSearch = false, fromInteractiveDrag = true)
        } else {
            val endY = (height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels) * 0.24f
            animate().cancel()
            animate()
                .translationY(endY)
                .alpha(0f)
                .setDuration(130L)
                .setInterpolator(WindowAnimationController.EASE_DRAWER)
                .withEndAction {
                    visibility = View.GONE
                    translationY = 0f
                    alpha = 1f
                    onProgressChanged?.invoke(0f)
                }
                .start()
        }
    }

    fun open(focusSearch: Boolean, fromInteractiveDrag: Boolean = false) {
        if (isOpenState && !fromInteractiveDrag) {
            if (focusSearch) showKeyboard()
            return
        }
        isOpenState = true
        visibility = View.VISIBLE
        animate().cancel()

        val instant = prefs.windowAnimStyle == WindowAnimStyle.INSTANT_ZERO ||
            WindowAnimationController.isReducedMotion(context)

        if (instant) {
            translationY = 0f
            alpha = 1f
            onProgressChanged?.invoke(1f)
        } else {
            if (!fromInteractiveDrag) {
                val startY = (height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels) * 0.16f
                translationY = startY
                alpha = 0f
            }
            setLayerType(LAYER_TYPE_HARDWARE, null)
            onProgressChanged?.invoke(1f)
            if (tuning.useSpringPhysics || prefs.windowAnimStyle == WindowAnimStyle.FLUID_SPRING) {
                animate().alpha(1f).setDuration(140L).setInterpolator(WindowAnimationController.EASE_OUT_STRONG).start()
                SpringAnimation(this, DynamicAnimation.TRANSLATION_Y, 0f).apply {
                    spring.stiffness = SpringForce.STIFFNESS_MEDIUM
                    spring.dampingRatio = SpringForce.DAMPING_RATIO_NO_BOUNCY
                    addEndListener { _, _, _, _ -> setLayerType(LAYER_TYPE_NONE, null) }
                    start()
                }
            } else {
                animate()
                    .translationY(0f)
                    .alpha(1f)
                    .setDuration(tuning.animDurationMs)
                    .setInterpolator(WindowAnimationController.EASE_DRAWER)
                    .withEndAction { setLayerType(LAYER_TYPE_NONE, null) }
                    .start()
            }
        }

        if (focusSearch || prefs.autoKeyboardInDrawer) {
            postDelayed({ showKeyboard() }, 90L)
        }
    }

    /** Instant non-interruptive dismiss when dragging an app out of the Drawer onto the Home Grid. */
    fun closeForDrag() {
        if (!isOpenState) return
        isOpenState = false
        hideKeyboard()
        letterBubble.visibility = View.GONE
        animate().cancel()
        setLayerType(LAYER_TYPE_NONE, null)
        // Fade out softly while keeping the touch stream alive on the source tile
        alpha = 0f
        translationY = 0f
        onProgressChanged?.invoke(0f)
    }

    fun finishDragCleanup() {
        if (!isOpenState && visibility == View.VISIBLE) {
            visibility = View.GONE
            alpha = 1f
            if (currentQuery.isNotEmpty()) {
                searchEdit.setText("")
            }
            onDismissed?.invoke()
        }
    }

    fun close() {
        if (!isOpenState) return
        isOpenState = false
        hideKeyboard()
        if (currentQuery.isNotEmpty()) {
            searchEdit.setText("")
        }
        letterBubble.visibility = View.GONE
        animate().cancel()

        val instant = prefs.windowAnimStyle == WindowAnimStyle.INSTANT_ZERO ||
            WindowAnimationController.isReducedMotion(context)
        if (instant) {
            visibility = View.GONE
            translationY = 0f
            alpha = 1f
            onProgressChanged?.invoke(0f)
            onDismissed?.invoke()
            return
        }

        val endY = (height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels) * 0.14f
        setLayerType(LAYER_TYPE_HARDWARE, null)
        onProgressChanged?.invoke(0f)
        animate()
            .translationY(endY)
            .alpha(0f)
            .setDuration(tuning.animDurationMs.coerceAtMost(155L))
            .setInterpolator(WindowAnimationController.EASE_DRAWER)
            .withEndAction {
                setLayerType(LAYER_TYPE_NONE, null)
                visibility = View.GONE
                translationY = 0f
                alpha = 1f
                onDismissed?.invoke()
            }
            .start()
    }

    private fun selectCategory(cat: AppCategory) {
        currentCategory = cat
        refreshChipStyles()
        applyFilterAndRefresh()
    }

    private fun refreshChipStyles() {
        val accent = prefs.resolvedAccentColor
        for ((cat, view) in categoryChips) {
            val active = cat == currentCategory
            view.setTextColor(if (active) UiKit.COLOR_OLED_BLACK else UiKit.COLOR_TEXT_SECONDARY)
            view.background = if (active) {
                UiKit.roundedBg(accent, UiKit.dp(context, 16f).toFloat(), accent, UiKit.dp(context, 1f))
            } else {
                GlassStyleHelper.surfaceBackground(context, prefs, radiusDp = 16f, ripple = false)
            }
        }
    }

    private fun applyFilterAndRefresh() {
        val trimmed = currentQuery.trim()
        val accent = prefs.resolvedAccentColor

        // 1. Omnibox: Math (%) OR Unit Converter OR AI Custom Formula
        val mathResult = MathEvaluator.evaluate(trimmed)
        val unitResult = if (mathResult == null) UnitConverter.evaluate(trimmed) else null
        val matchedNeuralCmd = matchCustomOmnibox(trimmed)

        if (mathResult != null) {
            omniboxCard.visibility = View.VISIBLE
            omniboxCard.tag = mathResult
            omniboxPrimary.text = "= $mathResult"
            omniboxSecondary.text = "Калькулятор Black Launcher"
            omniboxCard.background = GlassStyleHelper.surfaceBackground(context, prefs, radiusDp = 14f, accentStroke = true, ripple = true)
        } else if (unitResult != null) {
            omniboxCard.visibility = View.VISIBLE
            omniboxCard.tag = unitResult.rawValue
            omniboxPrimary.text = "= ${unitResult.formattedOutput}"
            omniboxSecondary.text = "Конвертер: ${unitResult.formattedInput}"
            omniboxCard.background = GlassStyleHelper.surfaceBackground(context, prefs, radiusDp = 14f, accentStroke = true, ripple = true)
        } else if (matchedNeuralCmd != null && matchedNeuralCmd.formulaOutput != null) {
            omniboxCard.visibility = View.VISIBLE
            omniboxCard.tag = matchedNeuralCmd.formulaOutput
            omniboxPrimary.text = "= ${matchedNeuralCmd.formulaOutput}"
            omniboxSecondary.text = "ИИ-команда: ${matchedNeuralCmd.ext.title}"
            omniboxCard.background = GlassStyleHelper.surfaceBackground(context, prefs, radiusDp = 14f, accentStroke = true, ripple = true)
        } else {
            omniboxCard.visibility = View.GONE
        }

        // 2. Quick System Action OR AI Custom Command OR Direct Phone Call/SMS
        val quickAction = QuickCommandEngine.match(trimmed)
        quickCmdRow.removeAllViews()
        val lowerTrim = trimmed.lowercase(Locale.ROOT)
        if (lowerTrim == "нейронка" || lowerTrim == "ии-студия" || lowerTrim == "студия") {
            quickCmdRow.visibility = View.VISIBLE
            addQuickCmdButton("Открыть ИИ-Студию функций", accent, true) {
                onOpenNeuralStudio?.invoke()
            }
        } else if (matchedNeuralCmd != null && matchedNeuralCmd.formulaOutput == null) {
            quickCmdRow.visibility = View.VISIBLE
            val argText = matchedNeuralCmd.arg.ifBlank { matchedNeuralCmd.ext.title }
            addQuickCmdButton("${matchedNeuralCmd.ext.title}: $argText", accent, true) {
                executeCustomOmnibox(matchedNeuralCmd)
            }
        } else if (quickAction != null) {
            quickCmdRow.visibility = View.VISIBLE
            when (quickAction) {
                is QuickAction.DialAndSms -> {
                    addQuickCmdButton("Позвонить ${quickAction.phone}", accent, isPrimary = true) {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(quickAction.phone)}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                    addQuickCmdButton("SMS", accent, isPrimary = false) {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("sms:${Uri.encode(quickAction.phone)}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                }
                QuickAction.ToggleTorch -> addQuickCmdButton("Переключить фонарик", accent, true) {
                    onQuickActionTriggered?.invoke(quickAction)
                }
                QuickAction.OpenWifiPanel -> addQuickCmdButton("Открыть панель Wi-Fi / Сети", accent, true) {
                    onQuickActionTriggered?.invoke(quickAction)
                }
                QuickAction.OpenBluetooth -> addQuickCmdButton("Настройки Bluetooth", accent, true) {
                    onQuickActionTriggered?.invoke(quickAction)
                }
                QuickAction.OpenBattery -> addQuickCmdButton("Настройки батареи", accent, true) {
                    onQuickActionTriggered?.invoke(quickAction)
                }
                QuickAction.OpenStorage -> addQuickCmdButton("Хранилище устройства", accent, true) {
                    onQuickActionTriggered?.invoke(quickAction)
                }
                QuickAction.ToggleZenMode -> addQuickCmdButton("Переключить Дзен-режим", accent, true) {
                    onQuickActionTriggered?.invoke(quickAction)
                }
            }
        } else {
            quickCmdRow.visibility = View.GONE
        }

        val filtered = if (trimmed.isNotEmpty()) {
            AppSearchEngine.search(allApps, trimmed)
        } else {
            val visible = allApps.filter { !it.isHidden }
            when (currentCategory) {
                AppCategory.ALL -> visible.sortedBy { it.sortKey }
                AppCategory.FREQUENT -> visible
                    .filter { it.launchCount > 0 }
                    .sortedByDescending { it.launchCount }
                    .ifEmpty { visible.take(12) }
                AppCategory.FAVORITES -> visible
                    .filter { it.isFavorite }
                    .sortedWith(compareBy<AppEntry> { it.favoriteRank }.thenBy { it.sortKey })
                AppCategory.SOCIAL,
                AppCategory.MEDIA_GAMES,
                AppCategory.TOOLS -> visible
                    .filter { it.category == currentCategory }
                    .sortedBy { it.sortKey }
            }
        }

        displayedApps = filtered
        adapter.submit(filtered, prefs)

        val showRail = trimmed.isEmpty() && currentCategory == AppCategory.ALL && filtered.size >= 8
        chipScroller.visibility = if (trimmed.isEmpty()) View.VISIBLE else View.GONE
        alphabetRail.visibility = if (showRail) View.VISIBLE else View.GONE
        if (showRail) {
            alphabetRail.setSections(filtered.map { it.sectionLetter }.distinct())
        }

        searchFooter.visibility = if (trimmed.isNotEmpty()) View.VISIBLE else View.GONE
        if (trimmed.isNotEmpty()) {
            webSearchBtn.text = "Найти «$trimmed» в браузере"
        }
    }

    private fun addQuickCmdButton(label: String, accent: Int, isPrimary: Boolean, onClick: () -> Unit) {
        val btn = TextView(context).apply {
            text = label
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(if (isPrimary) UiKit.COLOR_OLED_BLACK else UiKit.COLOR_TEXT_PRIMARY)
            val p = UiKit.dp(context, 10f)
            setPadding(p, p, p, p)
            background = UiKit.rippleRounded(
                if (isPrimary) accent else UiKit.COLOR_PILL,
                UiKit.dp(context, 12f).toFloat(),
                if (isPrimary) accent else UiKit.COLOR_BORDER,
                1
            )
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                if (quickCmdRow.childCount > 0) marginStart = UiKit.dp(context, 8f)
            }
            setOnClickListener {
                hideKeyboard()
                onClick()
            }
        }
        quickCmdRow.addView(btn)
    }

    private fun scrollToSection(letter: String) {
        val index = displayedApps.indexOfFirst { it.sectionLetter == letter }
        if (index >= 0) {
            val lm = recyclerView.layoutManager
            if (lm is LinearLayoutManager) {
                lm.scrollToPositionWithOffset(index, 0)
            } else {
                recyclerView.scrollToPosition(index)
            }
        }
    }

    private data class MatchedNeuralCmd(
        val ext: NeuralExtension,
        val actionType: String,
        val target: String,
        val arg: String,
        val formulaOutput: String?
    )

    private fun matchCustomOmnibox(trimmed: String): MatchedNeuralCmd? {
        if (trimmed.isEmpty() || customOmniboxCommands.isEmpty()) return null
        val lower = trimmed.lowercase(Locale.ROOT)
        for (ext in customOmniboxCommands) {
            val cfg = runCatching { JsonCodec.parse(ext.configJson) as? JsonValue.Obj }.getOrNull() ?: continue
            val trig = cfg.str("trigger")?.lowercase(Locale.ROOT) ?: continue
            if (lower == trig || lower.startsWith("$trig ")) {
                val arg = trimmed.drop(trig.length).trim()
                val act = cfg.str("actionType") ?: "OPEN_URL_TEMPLATE"
                if (act == "CUSTOM_FORMULA") {
                    val num = arg.replace(',', '.').toDoubleOrNull() ?: continue
                    val mult = (cfg.entries["multiplier"] as? JsonValue.Num)?.value ?: 1.0
                    val offset = (cfg.entries["offset"] as? JsonValue.Num)?.value ?: 0.0
                    val unit = cfg.str("unitLabel").orEmpty()
                    val res = num * mult + offset
                    val formatted = if (res % 1.0 == 0.0) res.toLong().toString() else String.format(Locale.US, "%.2f", res)
                    return MatchedNeuralCmd(ext, act, "", arg, if (unit.isNotBlank()) "$formatted $unit" else formatted)
                }
                return MatchedNeuralCmd(ext, act, cfg.str("target").orEmpty(), arg, null)
            }
        }
        return null
    }

    private fun executeCustomOmnibox(cmd: MatchedNeuralCmd) {
        when (cmd.actionType) {
            "OPEN_URL_TEMPLATE", "LAUNCH_INTENT" -> {
                val url = cmd.target.replace("{q}", Uri.encode(cmd.arg))
                if (ExtensionValidator.isSafeUri(url)) {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            }
            "LAUNCHER_ACTION" -> {
                when (cmd.target) {
                    "TOGGLE_ZEN" -> onQuickActionTriggered?.invoke(QuickAction.ToggleZenMode)
                    "TOGGLE_TORCH" -> onQuickActionTriggered?.invoke(QuickAction.ToggleTorch)
                    "OPEN_STUDIO" -> onOpenNeuralStudio?.invoke()
                }
            }
        }
    }

    private fun showLetterBubble(letter: String) {
        letterBubble.text = letter
        letterBubble.background = UiKit.roundedBg(
            Color.argb(235, 22, 22, 29),
            UiKit.dp(context, 20f).toFloat(),
            prefs.resolvedAccentColor,
            UiKit.dp(context, 1f)
        )
        letterBubble.visibility = View.VISIBLE
    }

    private fun showKeyboard() {
        searchEdit.requestFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showSoftInput(searchEdit, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun hideKeyboard() {
        searchEdit.clearFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(searchEdit.windowToken, 0)
    }

    private fun launchExternalWebSearch(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        hideKeyboard()
        val url = "https://www.google.com/search?q=${Uri.encode(q)}"
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun createChip(title: String, onClick: () -> Unit): TextView = TextView(context).apply {
        text = title
        textSize = 12.5f
        val ph = UiKit.dp(context, 13f)
        val pv = UiKit.dp(context, 6f)
        setPadding(ph, pv, ph, pv)
        layoutParams = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginEnd = UiKit.dp(context, 7f)
        }
        setOnClickListener { onClick() }
    }

    private inner class DrawerAdapter : RecyclerView.Adapter<DrawerAdapter.VH>() {
        private var items: List<AppEntry> = emptyList()
        private var boundPrefs: LauncherPrefs = LauncherPrefs()

        init {
            setHasStableIds(true)
        }

        fun submit(newItems: List<AppEntry>, currentPrefs: LauncherPrefs) {
            items = newItems
            boundPrefs = currentPrefs
            notifyDataSetChanged()
        }

        override fun getItemId(position: Int): Long = items[position].stableId

        override fun getItemViewType(position: Int): Int = if (boundPrefs.drawerGridMode) 1 else 2

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            return if (viewType == 1) {
                val tile = UiKit.buildIconTile(parent.context, 48f, showLabel = true)
                tile.root.layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    UiKit.dp(parent.context, 88f)
                )
                VH(tile.root, tile.icon, tile.label, tile.badgeDot)
            } else {
                val row = LinearLayout(parent.context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        UiKit.dp(parent.context, 54f)
                    )
                    val p = UiKit.dp(parent.context, 8f)
                    setPadding(p, p, p, p)
                    background = UiKit.rippleRounded(Color.TRANSPARENT, UiKit.dp(parent.context, 12f).toFloat())
                }
                val iconFrame = FrameLayout(parent.context).apply {
                    val s = UiKit.dp(parent.context, 38f)
                    layoutParams = LinearLayout.LayoutParams(s, s).apply {
                        marginEnd = UiKit.dp(parent.context, 14f)
                    }
                    clipChildren = false
                }
                val img = ImageView(parent.context).apply {
                    layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }
                val badge = TextView(parent.context).apply {
                    gravity = Gravity.CENTER
                    visibility = View.GONE
                }
                iconFrame.addView(img)
                iconFrame.addView(badge)

                val label = TextView(parent.context).apply {
                    textSize = 15f
                    setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
                }
                row.addView(iconFrame)
                row.addView(label)
                VH(row, img, label, badge)
            }
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val app = items[position]
            holder.label.text = app.displayLabel
            UiKit.bindBadge(
                holder.badge,
                if (boundPrefs.effectiveShowDots) app.badgeCount else 0,
                boundPrefs.numberedBadges,
                boundPrefs.resolvedAccentColor
            )

            val iconPx = UiKit.dp(holder.itemView.context, if (boundPrefs.drawerGridMode) 48f else 38f)
            val tagKey = app.key.flatten()
            holder.icon.tag = tagKey
            var loadedBmp: Bitmap? = iconCache.getCachedImmediate(app, boundPrefs, iconPx)
            if (loadedBmp != null) {
                holder.icon.setImageBitmap(loadedBmp)
            } else {
                holder.icon.setImageDrawable(null)
                iconCache.loadAsync(app, boundPrefs, iconPx) { bmp ->
                    if (holder.icon.tag == tagKey && bmp != null) {
                        loadedBmp = bmp
                        holder.icon.setImageBitmap(bmp)
                    }
                }
            }

            if (dragController != null && anchoredPopup != null) {
                dragController.attachTileGesture(
                    tileView = holder.itemView,
                    onTap = { v ->
                        hideKeyboard()
                        onLaunchApp?.invoke(app, v)
                    },
                    onShowAnchoredPopup = { v ->
                        hideKeyboard()
                        anchoredPopup.showForApp(
                            anchorView = v,
                            app = app,
                            onAddToDesktop = { onAddToDesktop?.invoke(app) }
                        )
                    },
                    onDismissAnchoredPopup = { anchoredPopup.dismiss() },
                    payloadProvider = { DragPayload.FromDrawer(app, loadedBmp) }
                )
            } else {
                holder.itemView.setOnClickListener {
                    hideKeyboard()
                    onLaunchApp?.invoke(app, it)
                }
                holder.itemView.setOnLongClickListener {
                    onLongPressApp?.invoke(app, it)
                    true
                }
            }
        }

        inner class VH(
            root: View,
            val icon: ImageView,
            val label: TextView,
            val badge: TextView
        ) : RecyclerView.ViewHolder(root)
    }
}
