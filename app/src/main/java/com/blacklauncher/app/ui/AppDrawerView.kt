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
import android.view.HapticFeedbackConstants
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
import com.blacklauncher.app.search.OmniboxToolKind
import com.blacklauncher.app.search.QuickAction
import com.blacklauncher.app.search.QuickCommandEngine
import com.blacklauncher.app.search.UnitConverter
import com.blacklauncher.app.util.JsonCodec
import com.blacklauncher.app.util.JsonValue
import com.blacklauncher.app.util.SearchHandoffHelper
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
    var onAppendQuickNote: ((String) -> Unit)? = null
    var onRequestAddTag: (() -> Unit)? = null
    var onProgressChanged: ((Float) -> Unit)? = null
    var onDismissed: (() -> Unit)? = null

    private var allApps: List<AppEntry> = emptyList()
    private var displayedApps: List<AppEntry> = emptyList()
    private var customOmniboxCommands: List<NeuralExtension> = emptyList()
    private var appTags: Map<String, Set<String>> = emptyMap()
    private var prefs: LauncherPrefs = LauncherPrefs()
    private var tuning: TuningConfig = PerformanceAutoTuner.configFor(PerfProfile.BALANCED)
    private var currentCategory: AppCategory = AppCategory.ALL
    private var selectedTag: String? = null
    private var currentQuery: String = ""
    private var pendingOmniboxNote: String? = null
    private var isOpenState: Boolean = false

    private val searchRow: LinearLayout
    private val searchEdit: EditText
    private val clearBtn: ImageView
    private val viewModeBtn: ImageView
    private val omniboxCard: LinearLayout
    private val omniboxColorSwatch: View
    private val omniboxPrimary: TextView
    private val omniboxSecondary: TextView
    private val omniboxActionTag: TextView
    private val aiHandoffRow: LinearLayout
    private val askAiBtn: TextView
    private val webHandoffBtn: TextView
    private val sysHandoffBtn: TextView
    private val quickCmdRow: LinearLayout
    private val chipScroller: HorizontalScrollView
    private val categoryChips = LinkedHashMap<AppCategory, TextView>()
    private val tagScroller: HorizontalScrollView
    private val tagChipRow: LinearLayout
    private val recyclerView: RecyclerView
    private val alphabetRail: AlphabetIndexRailView
    private val letterBubble: TextView
    private val adapter: DrawerAdapter

    private var wasAtTopEdge: Boolean = true
    private var wasAtBottomEdge: Boolean = false
    private var scrollActivelyMoving: Boolean = false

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
            hint = "Поиск, #тег, #00E5FF, + заметка, 0xff…"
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

        // Instant Power Omnibox Card (Hex Color Swatch / Base Converter / Date Calc / Quick Note / Math / Units)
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
        omniboxColorSwatch = View(context).apply {
            visibility = View.GONE
            val s = UiKit.dp(context, 34f)
            layoutParams = LinearLayout.LayoutParams(s, s).apply {
                marginEnd = UiKit.dp(context, 11f)
            }
        }
        val omniTextCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiKit.dp(context, 8f)
            }
        }
        omniboxPrimary = TextView(context).apply {
            textSize = 16.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        omniboxSecondary = TextView(context).apply {
            textSize = 11.5f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, UiKit.dp(context, 2f), 0, 0)
        }
        omniTextCol.addView(omniboxPrimary)
        omniTextCol.addView(omniboxSecondary)
        omniboxActionTag = TextView(context).apply {
            text = "Скопировать"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            val ph = UiKit.dp(context, 10f)
            val pv = UiKit.dp(context, 6f)
            setPadding(ph, pv, ph, pv)
        }
        omniboxCard.addView(omniboxColorSwatch)
        omniboxCard.addView(omniTextCol)
        omniboxCard.addView(omniboxActionTag)
        omniboxCard.setOnClickListener {
            val note = pendingOmniboxNote
            if (note != null) {
                onAppendQuickNote?.invoke(note)
                searchEdit.setText("")
                hideKeyboard()
                Toast.makeText(context, "Сохранено в быструю заметку", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val raw = omniboxCard.tag as? String ?: return@setOnClickListener
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("omnibox", raw))
            Toast.makeText(context, "Скопировано: $raw", Toast.LENGTH_SHORT).show()
        }
        mainCol.addView(omniboxCard)

        // Zero-Internet External AI & Web Search Handoff Strip (0 INTERNET permission)
        aiHandoffRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiKit.dp(context, 8f)
                marginEnd = UiKit.dp(context, 6f)
            }
        }
        askAiBtn = TextView(context).apply {
            text = "Спросить ИИ"
            textSize = 12.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            compoundDrawablePadding = UiKit.dp(context, 5f)
            val ph = UiKit.dp(context, 12f)
            val pv = UiKit.dp(context, 9f)
            setPadding(ph, pv, ph, pv)
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1.05f).apply {
                marginEnd = UiKit.dp(context, 6f)
            }
            setOnClickListener {
                val q = currentQuery.trim()
                if (q.isNotEmpty()) {
                    val ok = SearchHandoffHelper.launchAiHandoff(context, q, prefs.preferredAiTarget)
                    handlePostLaunchSearchCleanup(ok)
                }
            }
        }
        webHandoffBtn = TextView(context).apply {
            text = "Поиск (DuckDuckGo)"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            val ph = UiKit.dp(context, 9f)
            val pv = UiKit.dp(context, 8.5f)
            setPadding(ph, pv, ph, pv)
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1.15f).apply {
                marginEnd = UiKit.dp(context, 6f)
            }
            setOnClickListener {
                val q = currentQuery.trim()
                if (q.isNotEmpty()) {
                    val ok = SearchHandoffHelper.launchWebSearch(context, q, prefs.searchProvider)
                    handlePostLaunchSearchCleanup(ok)
                }
            }
        }
        sysHandoffBtn = TextView(context).apply {
            text = "Настройки"
            textSize = 12f
            gravity = Gravity.CENTER
            maxLines = 1
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            val ph = UiKit.dp(context, 10f)
            val pv = UiKit.dp(context, 8.5f)
            setPadding(ph, pv, ph, pv)
            layoutParams = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            setOnClickListener {
                val ok = runCatching {
                    context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    true
                }.getOrDefault(false)
                handlePostLaunchSearchCleanup(ok)
            }
        }
        aiHandoffRow.addView(askAiBtn)
        aiHandoffRow.addView(webHandoffBtn)
        aiHandoffRow.addView(sysHandoffBtn)
        mainCol.addView(aiHandoffRow)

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

        // Kvaesitso-style #Tag Filter Chips Bar
        tagScroller = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiKit.dp(context, 6f)
            }
        }
        tagChipRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        tagScroller.addView(tagChipRow)
        mainCol.addView(tagScroller)

        // List + Niagara Wave Alphabet Rail Overlay Area (zero horizontal clipping for wave & 52dp lens)
        val bodyFrame = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            clipChildren = false
            clipToPadding = false
        }

        adapter = DrawerAdapter()
        recyclerView = RecyclerView(context).apply {
            layoutParams = FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            clipToPadding = false
            setHasFixedSize(true)
            setItemViewCacheSize(24)
            itemAnimator = null
            this.adapter = this@AppDrawerView.adapter
            layoutManager = GridLayoutManager(context, 4)
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrollStateChanged(rv: RecyclerView, newState: Int) {
                    scrollActivelyMoving = newState == RecyclerView.SCROLL_STATE_DRAGGING ||
                        newState == RecyclerView.SCROLL_STATE_SETTLING
                    if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                        wasAtTopEdge = !rv.canScrollVertically(-1)
                        wasAtBottomEdge = !rv.canScrollVertically(1)
                    }
                }

                override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                    val atTop = !rv.canScrollVertically(-1)
                    val atBottom = !rv.canScrollVertically(1)
                    if (scrollActivelyMoving && prefs.scrollEdgeHaptics && prefs.hapticFeedback) {
                        if (dy < 0 && atTop && !wasAtTopEdge) {
                            rv.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        } else if (dy > 0 && atBottom && !wasAtBottomEdge) {
                            rv.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                    }
                    wasAtTopEdge = atTop
                    wasAtBottomEdge = atBottom
                }
            })
        }

        alphabetRail = AlphabetIndexRailView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                UiKit.dp(context, 112f),
                LayoutParams.MATCH_PARENT,
                Gravity.END
            ).apply {
                topMargin = UiKit.dp(context, 6f)
                bottomMargin = UiKit.dp(context, 6f)
            }
            onSectionSelected = { letter, _ ->
                if (!waveEnabled || WindowAnimationController.isReducedMotion(context)) {
                    showLetterBubble(letter)
                }
                scrollToSection(letter)
            }
            onTouchReleased = { letterBubble.visibility = View.GONE }
        }

        bodyFrame.addView(recyclerView)
        bodyFrame.addView(alphabetRail)
        mainCol.addView(bodyFrame)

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
                    handlePostLaunchSearchCleanup(true)
                    onLaunchApp?.invoke(first, this)
                } else if (currentQuery.isNotBlank()) {
                    val ok = SearchHandoffHelper.launchWebSearch(context, currentQuery, prefs.searchProvider)
                    handlePostLaunchSearchCleanup(ok)
                }
                true
            } else {
                false
            }
        }

        refreshChipStyles()
        rebuildTagChips()
    }

    fun applyInsets(topPx: Int, bottomPx: Int) {
        setPadding(0, topPx, 0, bottomPx)
    }

    fun updateData(
        apps: List<AppEntry>,
        nextPrefs: LauncherPrefs,
        nextTuning: TuningConfig,
        neuralExtensions: List<NeuralExtension> = emptyList(),
        tags: Map<String, Set<String>> = emptyMap()
    ) {
        val layoutModeChanged = prefs.drawerGridMode != nextPrefs.drawerGridMode || prefs.gridCols != nextPrefs.gridCols
        allApps = apps
        prefs = nextPrefs
        tuning = nextTuning
        appTags = tags
        customOmniboxCommands = neuralExtensions.filter { it.enabled && it.kind == ExtensionKind.OMNIBOX_COMMAND }

        // If active tag was removed from all apps, fall back cleanly to #все
        val activeTag = selectedTag
        if (activeTag != null && tags.values.none { activeTag in it }) {
            selectedTag = null
        }

        setBackgroundColor(GlassStyleHelper.drawerBackdropColor(prefs))
        searchRow.background = GlassStyleHelper.surfaceBackground(context, prefs, radiusDp = 24f, ripple = false)
        alphabetRail.accentColor = prefs.resolvedAccentColor
        alphabetRail.waveEnabled = prefs.waveAlphabetRail && TactileSpringHelper.isMotionAllowed(context, tuning)
        alphabetRail.hapticsEnabled = prefs.scrollEdgeHaptics && prefs.hapticFeedback

        viewModeBtn.setImageDrawable(
            ContextCompat.getDrawable(
                context,
                if (prefs.drawerGridMode) R.drawable.ic_list_view else R.drawable.ic_grid_view
            )
        )

        if (layoutModeChanged) {
            recyclerView.layoutManager = if (prefs.drawerGridMode) {
                GridLayoutManager(context, prefs.gridCols.coerceIn(3, 5))
            } else {
                LinearLayoutManager(context)
            }
        }
        refreshChipStyles()
        rebuildTagChips()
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

        // Subtle GPU staggered entrance for first 12 visible drawer items (bypassed in ULTRA_LIGHT & Reduced Motion)
        if (!fromInteractiveDrag && prefs.staggeredEntrances && TactileSpringHelper.isMotionAllowed(context, tuning)) {
            recyclerView.post {
                val visible = ArrayList<View>(12)
                val count = minOf(recyclerView.childCount, 12)
                for (i in 0 until count) {
                    visible.add(recyclerView.getChildAt(i))
                }
                TactileSpringHelper.playStaggeredEntrance(visible, enabled = true)
            }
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

    fun closeAfterLaunch() {
        close(clearSearchQuery = prefs.clearSearchOnLaunch)
    }

    fun close(clearSearchQuery: Boolean = true) {
        if (!isOpenState) return
        isOpenState = false
        hideKeyboard()
        if (clearSearchQuery && currentQuery.isNotEmpty()) {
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
        selectedTag = null
        refreshChipStyles()
        rebuildTagChips()
        applyFilterAndRefresh()
    }

    private fun selectTag(tag: String?) {
        selectedTag = tag
        if (tag != null) {
            currentCategory = AppCategory.ALL
        }
        refreshChipStyles()
        rebuildTagChips()
        applyFilterAndRefresh()
    }

    private fun refreshChipStyles() {
        val accent = prefs.resolvedAccentColor
        for ((cat, view) in categoryChips) {
            val active = selectedTag == null && cat == currentCategory
            view.setTextColor(if (active) UiKit.COLOR_OLED_BLACK else UiKit.COLOR_TEXT_SECONDARY)
            view.background = if (active) {
                UiKit.roundedBg(accent, UiKit.dp(context, 16f).toFloat(), accent, UiKit.dp(context, 1f))
            } else {
                GlassStyleHelper.surfaceBackground(context, prefs, radiusDp = 16f, ripple = false)
            }
        }
    }

    private fun rebuildTagChips() {
        tagChipRow.removeAllViews()
        val accent = prefs.resolvedAccentColor
        val uniqueTags = appTags.values.flatten().distinct().sorted()

        fun addTagPill(label: String, active: Boolean, accentHint: Boolean = false, onClick: () -> Unit) {
            val pill = TextView(context).apply {
                text = label
                textSize = 11.5f
                typeface = if (active || accentHint) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(
                    when {
                        active -> UiKit.COLOR_OLED_BLACK
                        accentHint -> accent
                        else -> UiKit.COLOR_TEXT_SECONDARY
                    }
                )
                val ph = UiKit.dp(context, 11f)
                val pv = UiKit.dp(context, 5f)
                setPadding(ph, pv, ph, pv)
                background = if (active) {
                    UiKit.roundedBg(accent, UiKit.dp(context, 14f).toFloat(), accent, UiKit.dp(context, 1f))
                } else {
                    GlassStyleHelper.surfaceBackground(context, prefs, radiusDp = 14f, accentStroke = accentHint, ripple = true)
                }
                layoutParams = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = UiKit.dp(context, 6f)
                }
                setOnClickListener { onClick() }
            }
            tagChipRow.addView(pill)
        }

        addTagPill("#все", active = selectedTag == null) { selectTag(null) }
        for (tag in uniqueTags) {
            addTagPill("#$tag", active = selectedTag == tag) { selectTag(tag) }
        }
        addTagPill(if (uniqueTags.isEmpty()) "+ #тег" else "+", active = false, accentHint = true) {
            onRequestAddTag?.invoke()
        }
    }

    private fun applyFilterAndRefresh() {
        val trimmed = currentQuery.trim()
        val accent = prefs.resolvedAccentColor
        pendingOmniboxNote = null

        // 1. Power Omnibox: v5 Tools (Hex Color / Base Converter / Date Calc / Quick Note) + Math % + Unit Converter + AI Formula
        val toolResult = QuickCommandEngine.evaluateTool(trimmed)
        val mathResult = if (toolResult == null) MathEvaluator.evaluate(trimmed) else null
        val unitResult = if (toolResult == null && mathResult == null) UnitConverter.evaluate(trimmed) else null
        val matchedNeuralCmd = if (toolResult == null && mathResult == null && unitResult == null) {
            matchCustomOmnibox(trimmed)
        } else {
            null
        }

        fun styleActionTag(label: String, accentFill: Boolean) {
            omniboxActionTag.text = label
            if (accentFill) {
                omniboxActionTag.setTextColor(UiKit.COLOR_OLED_BLACK)
                omniboxActionTag.background = UiKit.roundedBg(accent, UiKit.dp(context, 10f).toFloat())
            } else {
                omniboxActionTag.setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                omniboxActionTag.background = UiKit.roundedBg(UiKit.COLOR_PILL, UiKit.dp(context, 10f).toFloat(), UiKit.COLOR_BORDER, 1)
            }
        }

        if (toolResult != null) {
            omniboxCard.visibility = View.VISIBLE
            omniboxCard.tag = toolResult.copyValue
            omniboxPrimary.text = toolResult.title
            omniboxSecondary.text = toolResult.subtitle
            val previewCol = toolResult.previewColor
            if (previewCol != null) {
                omniboxColorSwatch.visibility = View.VISIBLE
                omniboxColorSwatch.background = UiKit.roundedBg(
                    previewCol,
                    UiKit.dp(context, 10f).toFloat(),
                    Color.argb(140, 255, 255, 255),
                    UiKit.dp(context, 1.5f)
                )
                omniboxCard.background = GlassStyleHelper.surfaceBackground(
                    context = context,
                    prefs = prefs,
                    radiusDp = 14f,
                    accentStroke = true,
                    ripple = true,
                    accentOverride = previewCol
                )
            } else {
                omniboxColorSwatch.visibility = View.GONE
                omniboxCard.background = GlassStyleHelper.surfaceBackground(
                    context = context,
                    prefs = prefs,
                    radiusDp = 14f,
                    accentStroke = true,
                    ripple = true
                )
            }
            if (toolResult.kind == OmniboxToolKind.QUICK_NOTE && !toolResult.noteToAppend.isNullOrBlank()) {
                pendingOmniboxNote = toolResult.noteToAppend
                styleActionTag("+ Сохранить", accentFill = true)
            } else {
                styleActionTag("Скопировать", accentFill = false)
            }
        } else if (mathResult != null) {
            omniboxColorSwatch.visibility = View.GONE
            omniboxCard.visibility = View.VISIBLE
            omniboxCard.tag = mathResult
            omniboxPrimary.text = "= $mathResult"
            omniboxSecondary.text = "Калькулятор Black Launcher"
            styleActionTag("Скопировать", accentFill = false)
            omniboxCard.background = GlassStyleHelper.surfaceBackground(context, prefs, radiusDp = 14f, accentStroke = true, ripple = true)
        } else if (unitResult != null) {
            omniboxColorSwatch.visibility = View.GONE
            omniboxCard.visibility = View.VISIBLE
            omniboxCard.tag = unitResult.rawValue
            omniboxPrimary.text = "= ${unitResult.formattedOutput}"
            omniboxSecondary.text = "Конвертер: ${unitResult.formattedInput}"
            styleActionTag("Скопировать", accentFill = false)
            omniboxCard.background = GlassStyleHelper.surfaceBackground(context, prefs, radiusDp = 14f, accentStroke = true, ripple = true)
        } else if (matchedNeuralCmd != null && matchedNeuralCmd.formulaOutput != null) {
            omniboxColorSwatch.visibility = View.GONE
            omniboxCard.visibility = View.VISIBLE
            omniboxCard.tag = matchedNeuralCmd.formulaOutput
            omniboxPrimary.text = "= ${matchedNeuralCmd.formulaOutput}"
            omniboxSecondary.text = "ИИ-команда: ${matchedNeuralCmd.ext.title}"
            styleActionTag("Скопировать", accentFill = false)
            omniboxCard.background = GlassStyleHelper.surfaceBackground(context, prefs, radiusDp = 14f, accentStroke = true, ripple = true)
        } else {
            omniboxColorSwatch.visibility = View.GONE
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

        val activeTag = selectedTag
        val filtered = if (trimmed.isNotEmpty()) {
            AppSearchEngine.search(allApps, trimmed, appTags)
        } else if (activeTag != null) {
            AppSearchEngine.filterByTag(allApps.filter { !it.isHidden }, activeTag, appTags)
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

        val showRail = trimmed.isEmpty() && activeTag == null && currentCategory == AppCategory.ALL && filtered.size >= 8
        chipScroller.visibility = if (trimmed.isEmpty()) View.VISIBLE else View.GONE
        tagScroller.visibility = if (trimmed.isEmpty()) View.VISIBLE else View.GONE
        alphabetRail.visibility = if (showRail) View.VISIBLE else View.GONE
        recyclerView.setPadding(0, 0, if (showRail) UiKit.dp(context, 28f) else 0, 0)
        if (showRail) {
            alphabetRail.setSections(filtered.map { it.sectionLetter }.distinct())
        }

        val showHandoff = trimmed.isNotEmpty() && prefs.showSearchAiHandoff
        aiHandoffRow.visibility = if (showHandoff) View.VISIBLE else View.GONE
        if (showHandoff) {
            askAiBtn.text = "✦ Спросить ИИ"
            askAiBtn.setTextColor(accent)
            askAiBtn.setCompoundDrawablesRelative(null, null, null, null)
            askAiBtn.background = UiKit.accentTintedPill(accent, UiKit.dp(context, 12f).toFloat(), fillAlpha = 36, strokeAlpha = 105)
            webHandoffBtn.text = "Поиск (${prefs.searchProvider.titleRu})"
            webHandoffBtn.background = GlassStyleHelper.surfaceBackground(context, prefs, radiusDp = 12f, accentStroke = false, ripple = true)
            sysHandoffBtn.background = GlassStyleHelper.surfaceBackground(context, prefs, radiusDp = 12f, accentStroke = false, ripple = true)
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

    private fun handlePostLaunchSearchCleanup(succeeded: Boolean) {
        if (!succeeded) return
        hideKeyboard()
        if (prefs.clearSearchOnLaunch && currentQuery.isNotEmpty()) {
            searchEdit.setText("")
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
                        handlePostLaunchSearchCleanup(true)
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
                    handlePostLaunchSearchCleanup(true)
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
