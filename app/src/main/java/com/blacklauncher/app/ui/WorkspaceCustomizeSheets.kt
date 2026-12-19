package com.blacklauncher.app.ui

import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import com.blacklauncher.app.data.LauncherRepository
import com.blacklauncher.app.model.AccentTheme
import com.blacklauncher.app.model.AmbientCanvasStyle
import com.blacklauncher.app.model.ClockStyle
import com.blacklauncher.app.model.SurfaceMaterial
import com.blacklauncher.app.model.WallpaperMode

/**
 * Live VoidLauncher-inspired customization sheets opened directly from
 * Visual Workspace Overview & Edit Mode:
 * - Grouped System Widget Picker with spanX × spanY badges
 * - Glass Materiality, Blur, Dim & Wallpaper live sheet
 * - Clock Faces, Monarch Curvature, Icon Scale, Grid & Dock live sheet
 */
object WorkspaceCustomizeSheets {

    fun showGroupedWidgetPicker(
        context: Context,
        providers: List<AppWidgetProviderInfo>,
        gridCols: Int,
        accentColor: Int,
        title: String,
        onPicked: (AppWidgetProviderInfo) -> Unit
    ) {
        val sheet = OledBottomSheetDialog(context, accentColor)
        val container = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        container.addView(TextView(context).apply {
            text = title
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setPadding(0, 0, 0, UiKit.dp(context, 10f))
        })

        if (providers.isEmpty()) {
            container.addView(TextView(context).apply {
                text = "На устройстве пока нет доступных системных виджетов."
                textSize = 13.5f
                setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                setPadding(0, UiKit.dp(context, 12f), 0, UiKit.dp(context, 16f))
            })
            sheet.setSheetContent(container)
            sheet.show()
            return
        }

        val pm = context.packageManager
        val density = context.resources.displayMetrics.density
        val grouped = providers.groupBy { info ->
            runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(info.provider.packageName, 0)).toString()
            }.getOrDefault(info.provider.packageName)
        }.toSortedMap(String.CASE_INSENSITIVE_ORDER)

        for ((appName, widgets) in grouped) {
            container.addView(TextView(context).apply {
                text = appName.uppercase()
                textSize = 11f
                letterSpacing = 0.1f
                setTextColor(accentColor)
                setPadding(UiKit.dp(context, 2f), UiKit.dp(context, 10f), 0, UiKit.dp(context, 5f))
            })
            for (info in widgets) {
                val label = info.loadLabel(pm).orEmpty().ifBlank { appName }
                val sx = ((info.minWidth.coerceAtLeast(1) / density) / 80f).toInt().coerceIn(1, gridCols)
                val sy = ((info.minHeight.coerceAtLeast(1) / density) / 80f).toInt().coerceIn(1, 3)

                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    val p = UiKit.dp(context, 11f)
                    setPadding(p, p, p, p)
                    background = UiKit.rippleRounded(UiKit.COLOR_PILL, UiKit.dp(context, 12f).toFloat(), UiKit.COLOR_BORDER, 1)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = UiKit.dp(context, 6f) }
                    setOnClickListener {
                        sheet.dismiss()
                        onPicked(info)
                    }
                }
                row.addView(TextView(context).apply {
                    text = label
                    textSize = 14f
                    setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                row.addView(TextView(context).apply {
                    text = "${sx}×${sy}"
                    textSize = 11.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(accentColor)
                    val ph = UiKit.dp(context, 8f)
                    val pv = UiKit.dp(context, 3f)
                    setPadding(ph, pv, ph, pv)
                    background = UiKit.roundedBg(UiKit.COLOR_SURFACE, UiKit.dp(context, 8f).toFloat(), UiKit.COLOR_BORDER, 1)
                })
                container.addView(row)
            }
        }

        sheet.setSheetContent(container)
        sheet.show()
    }

    fun showGlassAndWallpaperSheet(
        context: Context,
        repo: LauncherRepository,
        onOpenSystemWallpaper: () -> Unit
    ) {
        val initial = repo.prefs.value
        val sheet = OledBottomSheetDialog(context, initial.resolvedAccentColor)
        val container = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        fun rebuild() {
            container.removeAllViews()
            val prefs = repo.prefs.value
            val accent = prefs.resolvedAccentColor

            container.addView(sectionTitle(context, "Ателье, Стекло и OLED-Холст"))

            // 1. Surface Materiality selector
            container.addView(subLabel(context, "МАТЕРИАЛ ПОВЕРХНОСТЕЙ", accent))
            for (mat in SurfaceMaterial.entries) {
                val active = prefs.surfaceMaterial == mat
                container.addView(TextView(context).apply {
                    text = if (active) "●  ${mat.titleRu}" else "○  ${mat.titleRu}"
                    textSize = 13.5f
                    setTextColor(if (active) UiKit.COLOR_OLED_BLACK else UiKit.COLOR_TEXT_PRIMARY)
                    typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    val p = UiKit.dp(context, 11f)
                    setPadding(p, p, p, p)
                    background = UiKit.rippleRounded(
                        if (active) accent else UiKit.COLOR_PILL,
                        UiKit.dp(context, 12f).toFloat(),
                        if (active) accent else UiKit.COLOR_BORDER,
                        1
                    )
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = UiKit.dp(context, 6f) }
                    setOnClickListener {
                        val syncedWall = if (mat == SurfaceMaterial.PURE_VOID_OLED) {
                            WallpaperMode.TRUE_OLED_BLACK
                        } else {
                            WallpaperMode.DIMMED_WALLPAPER
                        }
                        repo.updatePrefs { it.copy(surfaceMaterial = mat, wallpaperMode = syncedWall) }
                        rebuild()
                    }
                })
            }

            // 1.5 Ambient Spatial OLED Canvas selector (0% idle CPU procedural background)
            container.addView(subLabel(context, "ПРОСТРАНСТВЕННЫЙ OLED-ХОЛСТ (0% IDLE CPU)", accent))
            for (canvasStyle in AmbientCanvasStyle.entries) {
                val active = prefs.ambientCanvasStyle == canvasStyle
                container.addView(TextView(context).apply {
                    text = if (active) "●  ${canvasStyle.titleRu}" else "○  ${canvasStyle.titleRu}"
                    textSize = 13f
                    setTextColor(if (active) UiKit.COLOR_OLED_BLACK else UiKit.COLOR_TEXT_PRIMARY)
                    typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    val p = UiKit.dp(context, 10f)
                    setPadding(p, p, p, p)
                    background = UiKit.rippleRounded(
                        if (active) accent else UiKit.COLOR_PILL,
                        UiKit.dp(context, 11f).toFloat(),
                        if (active) accent else UiKit.COLOR_BORDER,
                        1
                    )
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = UiKit.dp(context, 5f) }
                    setOnClickListener {
                        repo.updatePrefs { it.copy(ambientCanvasStyle = canvasStyle) }
                        rebuild()
                    }
                })
            }

            addSwitch(context, container, "Monarch 20dp адаптивный замок углов Bento-карточек", prefs.monarchAdaptiveCardLock) { v ->
                repo.updatePrefs { it.copy(monarchAdaptiveCardLock = v) }
            }

            // 2. Dimming & Blur sliders (visible when using system wallpaper)
            if (prefs.usesSystemWallpaper) {
                addSliderRow(
                    context, container,
                    label = "Затемнение обоев",
                    valueText = { "$it%" },
                    min = 0, max = 90, current = prefs.wallpaperDimPercent
                ) { v ->
                    repo.updatePrefs { it.copy(wallpaperDimPercent = v) }
                }
            }

            if (prefs.surfaceMaterial == SurfaceMaterial.LIQUID_FROSTED_GLASS) {
                addSliderRow(
                    context, container,
                    label = "Интенсивность GPU-блюра стекла",
                    valueText = { "${it}px" },
                    min = 0, max = 40, current = prefs.glassBlurRadius
                ) { v ->
                    repo.updatePrefs { it.copy(glassBlurRadius = v) }
                }
            }

            // 3. Accent swatches
            container.addView(subLabel(context, "АКЦЕНТНЫЙ ЦВЕТ", accent))
            val swatchRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, UiKit.dp(context, 4f), 0, UiKit.dp(context, 12f))
            }
            for (theme in AccentTheme.entries) {
                val sel = theme == prefs.accentTheme
                val s = UiKit.dp(context, if (sel) 36f else 30f)
                swatchRow.addView(View(context).apply {
                    layoutParams = LinearLayout.LayoutParams(s, s).apply { marginEnd = UiKit.dp(context, 12f) }
                    background = UiKit.roundedBg(
                        theme.colorInt,
                        s / 2f,
                        if (sel) Color.WHITE else Color.TRANSPARENT,
                        if (sel) UiKit.dp(context, 2.5f) else 0
                    )
                    setOnClickListener {
                        repo.updatePrefs { it.copy(accentTheme = theme, customAccentHex = null) }
                        rebuild()
                    }
                })
            }
            container.addView(swatchRow)

            // 4. Adaptive Wallpaper Accent + System Wallpaper buttons
            container.addView(TextView(context).apply {
                text = "Подобрать акцент из обоев"
                textSize = 13.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(accent)
                val p = UiKit.dp(context, 11f)
                setPadding(p, p, p, p)
                background = UiKit.rippleRounded(UiKit.COLOR_PILL, UiKit.dp(context, 14f).toFloat(), accent, 1)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiKit.dp(context, 8f) }
                setOnClickListener {
                    val col = repo.applyAdaptiveWallpaperAccent()
                    if (col != null) {
                        android.widget.Toast.makeText(
                            context,
                            "Акцент подобран: ${com.blacklauncher.app.util.AdaptivePaletteExtractor.toHex(col)}",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                        rebuild()
                    } else {
                        android.widget.Toast.makeText(
                            context,
                            "Палитра обоев недоступна (нужны цветные системные обои Android 8.1+)",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            })

            container.addView(TextView(context).apply {
                text = "Выбрать системные обои Android"
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(UiKit.COLOR_OLED_BLACK)
                val p = UiKit.dp(context, 12f)
                setPadding(p, p, p, p)
                background = UiKit.rippleRounded(accent, UiKit.dp(context, 14f).toFloat())
                setOnClickListener {
                    sheet.dismiss()
                    onOpenSystemWallpaper()
                }
            })
        }

        rebuild()
        sheet.setSheetContent(container)
        sheet.show()
    }

    fun showClockAndIconsSheet(context: Context, repo: LauncherRepository) {
        val initial = repo.prefs.value
        val sheet = OledBottomSheetDialog(context, initial.resolvedAccentColor)
        val container = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        fun rebuild() {
            container.removeAllViews()
            val prefs = repo.prefs.value
            val accent = prefs.resolvedAccentColor

            container.addView(sectionTitle(context, "Часы, Иконки и Сетка"))

            // 1. 4 Lockscreen Clock Faces
            container.addView(subLabel(context, "СТИЛЬ ЧАСОВ НА ФОКУС-ЭКРАНЕ", accent))
            for (style in ClockStyle.entries) {
                val active = prefs.clockStyle == style
                container.addView(TextView(context).apply {
                    text = if (active) "●  ${style.titleRu}" else "○  ${style.titleRu}"
                    textSize = 13.5f
                    setTextColor(if (active) UiKit.COLOR_OLED_BLACK else UiKit.COLOR_TEXT_PRIMARY)
                    typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    val p = UiKit.dp(context, 10f)
                    setPadding(p, p, p, p)
                    background = UiKit.rippleRounded(
                        if (active) accent else UiKit.COLOR_PILL,
                        UiKit.dp(context, 11f).toFloat(),
                        if (active) accent else UiKit.COLOR_BORDER,
                        1
                    )
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = UiKit.dp(context, 5f) }
                    setOnClickListener {
                        repo.updatePrefs { it.copy(clockStyle = style) }
                        rebuild()
                    }
                })
            }

            addSliderRow(
                context, container,
                label = "Масштаб часов",
                valueText = { "$it%" },
                min = 75, max = 135, current = prefs.clockScalePercent
            ) { v ->
                repo.updatePrefs { it.copy(clockScalePercent = v) }
            }

            // 2. Icon scale & Monarch corner curvature
            container.addView(subLabel(context, "ГЕОМЕТРИЯ ИКОНОК (MONARCH)", accent))
            addSliderRow(
                context, container,
                label = "Размер иконок",
                valueText = { "$it%" },
                min = 75, max = 130, current = prefs.iconScalePercent
            ) { v ->
                repo.updatePrefs { it.copy(iconScalePercent = v) }
            }
            addSliderRow(
                context, container,
                label = "Скругление иконок (8% квадрат — 50% круг)",
                valueText = { "$it%" },
                min = 8, max = 50, current = prefs.iconCornerPercent
            ) { v ->
                repo.iconCache.clearAll()
                repo.updatePrefs { it.copy(iconCornerPercent = v) }
            }

            // 3. Grid size (3x5..5x7) & Dock slots (4..7)
            container.addView(subLabel(context, "СЕТКА И ДОК", accent))
            val gridRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiKit.dp(context, 8f) }
            }
            listOf(3 to 5, 4 to 5, 4 to 6, 5 to 6, 5 to 7).forEachIndexed { idx, (c, r) ->
                val active = prefs.gridCols == c && prefs.gridRows == r
                gridRow.addView(makeSegmentBtn(context, "${c}×${r}", active, accent, idx > 0) {
                    repo.updatePrefs { it.copy(gridCols = c, gridRows = r) }
                    rebuild()
                })
            }
            container.addView(gridRow)

            val dockRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiKit.dp(context, 8f) }
            }
            listOf(4, 5, 6, 7).forEachIndexed { idx, slots ->
                val active = prefs.dockSlotCount == slots
                dockRow.addView(makeSegmentBtn(context, "Док $slots", active, accent, idx > 0) {
                    repo.updatePrefs { it.copy(dockSlotCount = slots) }
                    rebuild()
                })
            }
            container.addView(dockRow)

            // 4. Quick switches
            addSwitch(context, container, "Подписи иконок на столах", prefs.showHomeLabels) { v ->
                repo.updatePrefs { it.copy(showHomeLabels = v) }
            }
            addSwitch(context, container, "Подписи иконок в Доке", prefs.showDockLabels) { v ->
                repo.updatePrefs { it.copy(showDockLabels = v) }
            }
            addSwitch(context, container, "Числовые бейджи уведомлений (1, 5, 99+)", prefs.numberedBadges) { v ->
                repo.updatePrefs { it.copy(numberedBadges = v) }
            }
            addSwitch(context, container, "Liquid-рябь по тапу на пустой экран", prefs.liquidTouchRipple) { v ->
                repo.updatePrefs { it.copy(liquidTouchRipple = v) }
            }
        }

        rebuild()
        sheet.setSheetContent(container)
        sheet.show()
    }

    fun showWidgetsAndAiSheet(
        context: Context,
        accentColor: Int,
        onPickSystemWidget: () -> Unit,
        onOpenNeuralStudio: () -> Unit,
        onOpenClockAndStyle: () -> Unit
    ) {
        val sheet = OledBottomSheetDialog(context, accentColor)
        val container = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        container.addView(sectionTitle(context, "Виджеты и ИИ-Студия"))

        fun actionCard(title: String, subtitle: String, highlighted: Boolean, onClick: () -> Unit) {
            val box = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                val p = UiKit.dp(context, 13f)
                setPadding(p, p, p, p)
                background = UiKit.rippleRounded(
                    if (highlighted) Color.argb(38, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)) else UiKit.COLOR_PILL,
                    UiKit.dp(context, 14f).toFloat(),
                    if (highlighted) accentColor else UiKit.COLOR_BORDER,
                    1
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiKit.dp(context, 8f) }
                setOnClickListener {
                    sheet.dismiss()
                    onClick()
                }
            }
            box.addView(TextView(context).apply {
                text = title
                textSize = 14.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            })
            box.addView(TextView(context).apply {
                text = subtitle
                textSize = 12f
                setTextColor(if (highlighted) accentColor else UiKit.COLOR_TEXT_SECONDARY)
                setPadding(0, UiKit.dp(context, 3f), 0, 0)
            })
            container.addView(box)
        }

        actionCard(
            title = "Системные виджеты Android",
            subtitle = "Добавить интерактивный виджет на текущий стол или в Фокус-стек",
            highlighted = true,
            onClick = onPickSystemWidget
        )
        actionCard(
            title = "ИИ-Студия функций (Neural Studio)",
            subtitle = "Офлайн-конструктор микро-виджетов, команд поиска и правил автоматизации",
            highlighted = false,
            onClick = onOpenNeuralStudio
        )
        actionCard(
            title = "Часы, сетка и геометрия Monarch",
            subtitle = "Быстрая подстройка циферблата, масштаба иконок и слотов Дока",
            highlighted = false,
            onClick = onOpenClockAndStyle
        )

        sheet.setSheetContent(container)
        sheet.show()
    }

    private fun sectionTitle(context: Context, title: String): TextView = TextView(context).apply {
        text = title
        textSize = 18f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(UiKit.COLOR_TEXT_PRIMARY)
        setPadding(0, 0, 0, UiKit.dp(context, 8f))
    }

    private fun subLabel(context: Context, text: String, accent: Int): TextView = TextView(context).apply {
        this.text = text
        textSize = 11f
        letterSpacing = 0.11f
        setTextColor(accent)
        setPadding(0, UiKit.dp(context, 8f), 0, UiKit.dp(context, 5f))
    }

    private fun makeSegmentBtn(
        context: Context,
        label: String,
        active: Boolean,
        accent: Int,
        addStartMargin: Boolean,
        onClick: () -> Unit
    ): TextView = TextView(context).apply {
        text = label
        textSize = 13f
        gravity = Gravity.CENTER
        typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        setTextColor(if (active) UiKit.COLOR_OLED_BLACK else UiKit.COLOR_TEXT_PRIMARY)
        val pv = UiKit.dp(context, 9f)
        setPadding(UiKit.dp(context, 8f), pv, UiKit.dp(context, 8f), pv)
        background = UiKit.rippleRounded(
            if (active) accent else UiKit.COLOR_PILL,
            UiKit.dp(context, 11f).toFloat(),
            if (active) accent else UiKit.COLOR_BORDER,
            1
        )
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            if (addStartMargin) marginStart = UiKit.dp(context, 6f)
        }
        setOnClickListener { onClick() }
    }

    private fun addSliderRow(
        context: Context,
        parent: LinearLayout,
        label: String,
        valueText: (Int) -> String,
        min: Int,
        max: Int,
        current: Int,
        onCommit: (Int) -> Unit
    ) {
        val header = TextView(context).apply {
            text = "$label: ${valueText(current)}"
            textSize = 13f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            setPadding(0, UiKit.dp(context, 6f), 0, UiKit.dp(context, 2f))
        }
        val seek = SeekBar(context).apply {
            this.max = (max - min).coerceAtLeast(1)
            progress = (current - min).coerceIn(0, this.max)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    header.text = "$label: ${valueText(min + p)}"
                }
                override fun onStartTrackingTouch(sb: SeekBar?) = Unit
                override fun onStopTrackingTouch(sb: SeekBar?) {
                    onCommit(min + (sb?.progress ?: 0))
                }
            })
        }
        parent.addView(header)
        parent.addView(seek)
    }

    private fun addSwitch(
        context: Context,
        parent: LinearLayout,
        title: String,
        checked: Boolean,
        onChanged: (Boolean) -> Unit
    ) {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, UiKit.dp(context, 6f), 0, UiKit.dp(context, 6f))
        }
        val tv = TextView(context).apply {
            text = title
            textSize = 13.5f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val sw = SwitchCompat(context).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, isChecked -> onChanged(isChecked) }
        }
        row.addView(tv)
        row.addView(sw)
        row.setOnClickListener { sw.toggle() }
        parent.addView(row)
    }
}
