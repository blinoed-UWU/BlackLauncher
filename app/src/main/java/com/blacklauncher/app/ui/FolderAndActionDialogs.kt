package com.blacklauncher.app.ui

import android.appwidget.AppWidgetProviderInfo
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.blacklauncher.app.R
import com.blacklauncher.app.data.LauncherRepository
import com.blacklauncher.app.model.AppEntry
import com.blacklauncher.app.model.ComponentKey
import com.blacklauncher.app.model.HomeItem

object FolderAndActionDialogs {

    fun showAppActions(
        context: Context,
        repo: LauncherRepository,
        app: AppEntry,
        homeShortcut: HomeItem.AppShortcut? = null,
        onStartDrag: (() -> Unit)? = null,
        onAddToDesktop: (() -> Unit)? = null
    ) {
        val prefs = repo.prefs.value
        val accent = prefs.resolvedAccentColor
        val shortcuts = repo.getAppShortcuts(app)
        val sheet = OledBottomSheetDialog(context, accent)

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, UiKit.dp(context, 12f))
        }
        val titleView = TextView(context).apply {
            text = app.displayLabel
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val badgeCat = TextView(context).apply {
            text = app.category.titleRu
            textSize = 11.5f
            setTextColor(accent)
            val ph = UiKit.dp(context, 10f)
            val pv = UiKit.dp(context, 4f)
            setPadding(ph, pv, ph, pv)
            background = UiKit.roundedBg(UiKit.COLOR_PILL, UiKit.dp(context, 12f).toFloat(), UiKit.COLOR_BORDER, 1)
        }
        headerRow.addView(titleView)
        headerRow.addView(badgeCat)
        container.addView(headerRow)

        fun addActionRow(label: String, textColor: Int = UiKit.COLOR_TEXT_PRIMARY, onClick: () -> Unit) {
            val row = TextView(context).apply {
                text = label
                textSize = 14.5f
                setTextColor(textColor)
                val pv = UiKit.dp(context, 12f)
                val ph = UiKit.dp(context, 12f)
                setPadding(ph, pv, ph, pv)
                background = UiKit.rippleRounded(
                    UiKit.COLOR_PILL,
                    UiKit.dp(context, 12f).toFloat(),
                    UiKit.COLOR_BORDER,
                    1
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = UiKit.dp(context, 7f)
                }
                setOnClickListener {
                    sheet.dismiss()
                    onClick()
                }
            }
            container.addView(row)
        }

        for (sc in shortcuts) {
            val scLabel = sc.shortLabel?.toString() ?: sc.longLabel?.toString() ?: continue
            addActionRow("⚡ $scLabel", accent) {
                repo.startShortcut(sc)
            }
        }

        if (homeShortcut != null && onStartDrag != null) {
            addActionRow(
                if (prefs.desktopLocked) "🔒 Стол закреплён (сними в меню)" else "↕ Переместить / перетащить в папку",
                if (prefs.desktopLocked) UiKit.COLOR_TEXT_MUTED else UiKit.COLOR_TEXT_PRIMARY
            ) {
                if (prefs.desktopLocked) {
                    Toast.makeText(context, "Рабочий стол закреплён от случайных сдвигов", Toast.LENGTH_SHORT).show()
                } else {
                    onStartDrag()
                }
            }
        }

        addActionRow(if (app.isFavorite) "★ Убрать из Избранного" else "☆ Добавить в Избранное") {
            repo.toggleFavorite(app.key)
        }

        if (homeShortcut == null) {
            addActionRow("📌 Добавить на рабочий стол") {
                if (onAddToDesktop != null) onAddToDesktop() else repo.addAppToDesktop(app.key)
            }
            addActionRow("⬇ Закрепить в нижний док") {
                repo.addAppToDock(app.key)
            }
        } else {
            addActionRow("✕ Убрать с этого экрана", UiKit.COLOR_TEXT_SECONDARY) {
                if (prefs.desktopLocked) {
                    Toast.makeText(context, "Рабочий стол закреплён (сними замок в меню)", Toast.LENGTH_SHORT).show()
                } else {
                    repo.removeHomeItem(homeShortcut.id)
                }
            }
        }

        addActionRow("✏️ Переименовать ярлык") {
            showRenameDialog(context, "Переименовать", app.displayLabel) { newName ->
                repo.renameApp(app.key, newName)
            }
        }

        val currentTags = repo.getTagsForApp(app.key)
        val tagSummary = if (currentTags.isEmpty()) "Теги (#)" else "Теги: ${currentTags.joinToString(" ") { "#$it" }}"
        addActionRow("🏷 $tagSummary", accent) {
            showAppTagsDialog(context, repo, app)
        }

        addActionRow("🔒 Скрыть в хранилище (Vault)") {
            repo.setHidden(app.key, true)
        }

        addActionRow("ℹ️ О приложении") {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", app.key.packageName, null)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
        }

        addActionRow("🗑 Удалить приложение", UiKit.COLOR_DANGER) {
            runCatching {
                @Suppress("DEPRECATION")
                context.startActivity(
                    Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.key.packageName, null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }

        sheet.setSheetContent(container)
        sheet.show()
    }

    fun showFolderDialog(
        context: Context,
        repo: LauncherRepository,
        folder: HomeItem.Folder,
        appLookup: Map<ComponentKey, AppEntry>,
        onLaunchApp: (AppEntry, View) -> Unit
    ) {
        val prefs = repo.prefs.value
        val accent = prefs.resolvedAccentColor
        val iconPx = UiKit.dp(context, 46f)
        val sheet = OledBottomSheetDialog(context, accent)

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, UiKit.dp(context, 14f))
        }
        val titleView = TextView(context).apply {
            text = "${folder.title} (${folder.members.size})"
            textSize = 18.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                showRenameDialog(context, "Название папки", folder.title) { newTitle ->
                    val clean = newTitle?.trim()?.takeIf { it.isNotEmpty() } ?: "Папка"
                    repo.updateFolder(folder.copy(title = clean))
                    sheet.dismiss()
                }
            }
        }
        val coverToggleBtn = TextView(context).apply {
            text = if (folder.isCoverFolder) "Обложка: Вкл" else "Обложка"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (folder.isCoverFolder) UiKit.COLOR_OLED_BLACK else UiKit.COLOR_TEXT_SECONDARY)
            val ph = UiKit.dp(context, 10f)
            val pv = UiKit.dp(context, 7f)
            setPadding(ph, pv, ph, pv)
            background = if (folder.isCoverFolder) {
                UiKit.rippleRounded(accent, UiKit.dp(context, 12f).toFloat(), accent, 1)
            } else {
                UiKit.rippleRounded(UiKit.COLOR_PILL, UiKit.dp(context, 12f).toFloat(), UiKit.COLOR_BORDER, 1)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = UiKit.dp(context, 6f) }
            setOnClickListener {
                val nextCover = !folder.isCoverFolder
                repo.setFolderCoverMode(folder.id, nextCover)
                Toast.makeText(
                    context,
                    if (nextCover) "Обложка включена: тап — 1-е приложение, свайп вверх — папка" else "Режим обложки выключен",
                    Toast.LENGTH_SHORT
                ).show()
                sheet.dismiss()
            }
        }
        val addBtn = TextView(context).apply {
            text = "+ Добавить"
            textSize = 13f
            setTextColor(accent)
            val ph = UiKit.dp(context, 12f)
            val pv = UiKit.dp(context, 7f)
            setPadding(ph, pv, ph, pv)
            background = UiKit.rippleRounded(UiKit.COLOR_PILL, UiKit.dp(context, 12f).toFloat(), UiKit.COLOR_BORDER, 1)
            setOnClickListener {
                sheet.dismiss()
                showAddAppsToFolderPicker(context, repo, folder)
            }
        }
        headerRow.addView(titleView)
        headerRow.addView(coverToggleBtn)
        headerRow.addView(addBtn)
        container.addView(headerRow)

        val members = folder.members.mapNotNull { appLookup[it] }
        if (members.isEmpty()) {
            container.addView(TextView(context).apply {
                text = "Папка пуста"
                setTextColor(UiKit.COLOR_TEXT_MUTED)
                setPadding(0, UiKit.dp(context, 14f), 0, UiKit.dp(context, 14f))
            })
        } else {
            val cols = 4
            val rows = (members.size + cols - 1) / cols
            for (r in 0 until rows) {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = UiKit.dp(context, 10f) }
                }
                for (c in 0 until cols) {
                    val idx = r * cols + c
                    if (idx < members.size) {
                        val app = members[idx]
                        val tile = UiKit.buildIconTile(context, 46f, showLabel = true)
                        tile.label.text = app.displayLabel
                        tile.badgeDot.visibility = if (prefs.effectiveShowDots && app.hasNotification) View.VISIBLE else View.GONE
                        val tagKey = app.key.flatten()
                        tile.icon.tag = tagKey
                        repo.iconCache.loadAsync(app, prefs, iconPx) { bmp ->
                            if (tile.icon.tag == tagKey && bmp != null) tile.icon.setImageBitmap(bmp)
                        }
                        tile.root.setOnClickListener {
                            sheet.dismiss()
                            onLaunchApp(app, it)
                        }
                        tile.root.setOnLongClickListener {
                            val remaining = folder.members.filterNot { k -> k == app.key }
                            repo.updateFolder(folder.copy(members = remaining))
                            sheet.dismiss()
                            true
                        }
                        tile.root.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        row.addView(tile.root)
                    } else {
                        row.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
                    }
                }
                container.addView(row)
            }
        }

        container.addView(TextView(context).apply {
            text = "Тап по названию — переименовать · Долгий тап по иконке — убрать из папки"
            textSize = 11.5f
            setTextColor(UiKit.COLOR_TEXT_MUTED)
            setPadding(0, UiKit.dp(context, 8f), 0, 0)
        })

        sheet.setSheetContent(container)
        sheet.show()
    }

    fun showQuickNoteEditor(context: Context, repo: LauncherRepository) {
        val prefs = repo.prefs.value
        val accent = prefs.resolvedAccentColor
        val sheet = OledBottomSheetDialog(context, accent)

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        container.addView(TextView(context).apply {
            text = "Быстрая заметка (Stealth Pin-Note)"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setPadding(0, 0, 0, UiKit.dp(context, 10f))
        })

        val edit = EditText(context).apply {
            val existingNote = prefs.quickScratchpadNote.ifBlank { prefs.quickNoteText }
            setText(existingNote)
            hint = "Код домофона, список покупок, напоминание…"
            setHintTextColor(UiKit.COLOR_TEXT_MUTED)
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            textSize = 15f
            minLines = 3
            maxLines = 6
            gravity = Gravity.TOP or Gravity.START
            val p = UiKit.dp(context, 12f)
            setPadding(p, p, p, p)
            background = UiKit.roundedBg(UiKit.COLOR_PILL, UiKit.dp(context, 14f).toFloat(), UiKit.COLOR_BORDER, 1)
            setSelection(text.length)
        }
        container.addView(edit)

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = UiKit.dp(context, 12f) }
        }

        fun makeBtn(label: String, bg: Int, fg: Int, weight: Float, onClick: () -> Unit): TextView =
            TextView(context).apply {
                text = label
                textSize = 13.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(fg)
                gravity = Gravity.CENTER
                val pv = UiKit.dp(context, 11f)
                setPadding(UiKit.dp(context, 10f), pv, UiKit.dp(context, 10f), pv)
                background = UiKit.rippleRounded(bg, UiKit.dp(context, 12f).toFloat(), UiKit.COLOR_BORDER, 1)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight)
                setOnClickListener { onClick() }
            }

        val clearBtn = makeBtn("Очистить", UiKit.COLOR_PILL, UiKit.COLOR_DANGER, 0.9f) {
            repo.setQuickScratchpadNote("")
            sheet.dismiss()
        }
        val copyBtn = makeBtn("Копировать", UiKit.COLOR_PILL, UiKit.COLOR_TEXT_PRIMARY, 1f) {
            val txt = edit.text.toString().trim()
            if (txt.isNotEmpty()) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("quick_note", txt))
                Toast.makeText(context, "Заметка скопирована", Toast.LENGTH_SHORT).show()
            }
        }
        val saveBtn = makeBtn("Сохранить", accent, UiKit.COLOR_OLED_BLACK, 1.1f) {
            repo.setQuickScratchpadNote(edit.text.toString())
            sheet.dismiss()
        }

        btnRow.addView(clearBtn)
        btnRow.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(UiKit.dp(context, 8f), 1) })
        btnRow.addView(copyBtn)
        btnRow.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(UiKit.dp(context, 8f), 1) })
        btnRow.addView(saveBtn)
        container.addView(btnRow)

        sheet.setSheetContent(container)
        sheet.show()
    }

    /**
     * Kvaesitso-style #Tags editor sheet with preset chips + custom tag input.
     */
    fun showAppTagsDialog(
        context: Context,
        repo: LauncherRepository,
        app: AppEntry
    ) {
        val prefs = repo.prefs.value
        val accent = prefs.resolvedAccentColor
        val sheet = OledBottomSheetDialog(context, accent)
        val presets = listOf("Работа", "Игры", "Финансы", "Соцсети", "Учёба", "Инструменты")

        val selectedTags = LinkedHashSet<String>(repo.getTagsForApp(app.key))

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        container.addView(TextView(context).apply {
            text = "Теги (#) · ${app.displayLabel}"
            textSize = 17.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setPadding(0, 0, 0, UiKit.dp(context, 4f))
        })
        container.addView(TextView(context).apply {
            text = "Ищи приложения по #тегу в поиске или фильтруй чипами в App Drawer"
            textSize = 12f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            setPadding(0, 0, 0, UiKit.dp(context, 12f))
        })

        val chipsBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(context, 12f) }
        }
        container.addView(chipsBox)

        fun rebuildChips() {
            chipsBox.removeAllViews()
            val allOptions = LinkedHashMap<String, String>()
            for (preset in presets) {
                val norm = com.blacklauncher.app.data.LauncherDatabase.normalizeTag(preset) ?: continue
                allOptions[norm] = preset
            }
            for (existing in repo.getAllUniqueTags()) {
                if (!allOptions.containsKey(existing)) allOptions[existing] = existing
            }
            for (sel in selectedTags) {
                if (!allOptions.containsKey(sel)) allOptions[sel] = sel
            }

            val entries = allOptions.entries.toList()
            val cols = 3
            val rows = (entries.size + cols - 1) / cols
            for (r in 0 until rows) {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = UiKit.dp(context, 7f) }
                }
                for (c in 0 until cols) {
                    val idx = r * cols + c
                    if (idx < entries.size) {
                        val (norm, display) = entries[idx]
                        val active = norm in selectedTags
                        val chip = TextView(context).apply {
                            text = "#$display"
                            textSize = 12.5f
                            typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                            gravity = Gravity.CENTER
                            maxLines = 1
                            ellipsize = android.text.TextUtils.TruncateAt.END
                            setTextColor(if (active) UiKit.COLOR_OLED_BLACK else UiKit.COLOR_TEXT_PRIMARY)
                            val pv = UiKit.dp(context, 9f)
                            setPadding(UiKit.dp(context, 8f), pv, UiKit.dp(context, 8f), pv)
                            background = UiKit.rippleRounded(
                                if (active) accent else UiKit.COLOR_PILL,
                                UiKit.dp(context, 12f).toFloat(),
                                if (active) accent else UiKit.COLOR_BORDER,
                                1
                            )
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                                if (c > 0) marginStart = UiKit.dp(context, 6f)
                            }
                            setOnClickListener {
                                if (norm in selectedTags) selectedTags.remove(norm) else selectedTags.add(norm)
                                rebuildChips()
                            }
                        }
                        row.addView(chip)
                    } else {
                        row.addView(View(context).apply {
                            layoutParams = LinearLayout.LayoutParams(0, 1, 1f).apply {
                                if (c > 0) marginStart = UiKit.dp(context, 6f)
                            }
                        })
                    }
                }
                chipsBox.addView(row)
            }
        }
        rebuildChips()

        // Custom tag input row
        val inputRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(context, 12f) }
        }
        val customEdit = EditText(context).apply {
            hint = "Свой тег (например: музыка)"
            setHintTextColor(UiKit.COLOR_TEXT_MUTED)
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            textSize = 14f
            isSingleLine = true
            val ph = UiKit.dp(context, 12f)
            val pv = UiKit.dp(context, 10f)
            setPadding(ph, pv, ph, pv)
            background = UiKit.roundedBg(UiKit.COLOR_PILL, UiKit.dp(context, 12f).toFloat(), UiKit.COLOR_BORDER, 1)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiKit.dp(context, 8f)
            }
        }
        val addCustomBtn = TextView(context).apply {
            text = "+ Добавить"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(accent)
            val ph = UiKit.dp(context, 12f)
            val pv = UiKit.dp(context, 10f)
            setPadding(ph, pv, ph, pv)
            background = UiKit.rippleRounded(UiKit.COLOR_PILL, UiKit.dp(context, 12f).toFloat(), accent, 1)
            setOnClickListener {
                val norm = com.blacklauncher.app.data.LauncherDatabase.normalizeTag(customEdit.text.toString())
                if (norm == null) {
                    Toast.makeText(context, "Введи название тега", Toast.LENGTH_SHORT).show()
                } else {
                    selectedTags.add(norm)
                    customEdit.setText("")
                    rebuildChips()
                }
            }
        }
        inputRow.addView(customEdit)
        inputRow.addView(addCustomBtn)
        container.addView(inputRow)

        val saveBtn = TextView(context).apply {
            text = "Сохранить теги"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(UiKit.COLOR_OLED_BLACK)
            val pv = UiKit.dp(context, 12f)
            setPadding(UiKit.dp(context, 12f), pv, UiKit.dp(context, 12f), pv)
            background = UiKit.rippleRounded(accent, UiKit.dp(context, 14f).toFloat())
            setOnClickListener {
                val pending = com.blacklauncher.app.data.LauncherDatabase.normalizeTag(customEdit.text.toString())
                if (pending != null) selectedTags.add(pending)
                repo.setTagsForApp(app.key, selectedTags)
                sheet.dismiss()
            }
        }
        container.addView(saveBtn)

        sheet.setSheetContent(container)
        sheet.show()
    }

    fun showPickAppForTagging(context: Context, repo: LauncherRepository) {
        val visible = repo.apps.value.filter { !it.isHidden }.sortedBy { it.sortKey }
        if (visible.isEmpty()) return
        val names = visible.map { it.displayLabel }.toTypedArray()
        AlertDialog.Builder(context, R.style.Theme_BlackLauncher_Dialog)
            .setTitle("Выбери приложение для тегов (#)")
            .setItems(names) { _, which ->
                showAppTagsDialog(context, repo, visible[which])
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun showAddAppsToFolderPicker(
        context: Context,
        repo: LauncherRepository,
        folder: HomeItem.Folder
    ) {
        val visible = repo.apps.value.filter { !it.isHidden }.sortedBy { it.sortKey }
        val names = visible.map { it.displayLabel }.toTypedArray()
        val checked = BooleanArray(visible.size) { i -> folder.members.contains(visible[i].key) }

        AlertDialog.Builder(context, R.style.Theme_BlackLauncher_Dialog)
            .setTitle("Приложения в папке «${folder.title}»")
            .setMultiChoiceItems(names, checked) { _, which, isChecked ->
                checked[which] = isChecked
            }
            .setPositiveButton("Сохранить") { _, _ ->
                val selected = visible.indices.filter { checked[it] }.map { visible[it].key }
                repo.updateFolder(folder.copy(members = selected))
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    fun showWidgetPicker(
        context: Context,
        providers: List<AppWidgetProviderInfo>,
        title: String,
        onPicked: (AppWidgetProviderInfo) -> Unit
    ) {
        if (providers.isEmpty()) {
            AlertDialog.Builder(context, R.style.Theme_BlackLauncher_Dialog)
                .setTitle(title)
                .setMessage("На устройстве не найдено доступных системных виджетов.")
                .setPositiveButton("OK", null)
                .show()
            return
        }

        val pm = context.packageManager
        val labels = providers.map { info ->
            val appName = runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(info.provider.packageName, 0)).toString()
            }.getOrDefault(info.provider.packageName)
            val widgetLabel = info.loadLabel(pm).orEmpty()
            if (widgetLabel.equals(appName, ignoreCase = true) || widgetLabel.isBlank()) {
                appName
            } else {
                "$appName — $widgetLabel"
            }
        }.toTypedArray()

        AlertDialog.Builder(context, R.style.Theme_BlackLauncher_Dialog)
            .setTitle(title)
            .setItems(labels) { _, which ->
                onPicked(providers[which])
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    fun showRenameDialog(
        context: Context,
        title: String,
        currentValue: String,
        onSave: (String?) -> Unit
    ) {
        val input = EditText(context).apply {
            setText(currentValue)
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setHintTextColor(UiKit.COLOR_TEXT_MUTED)
            isSingleLine = true
            setSelection(text.length)
        }
        val wrap = LinearLayout(context).apply {
            val p = UiKit.dp(context, 18f)
            setPadding(p, UiKit.dp(context, 8f), p, 0)
            addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        AlertDialog.Builder(context, R.style.Theme_BlackLauncher_Dialog)
            .setTitle(title)
            .setView(wrap)
            .setPositiveButton("Сохранить") { _, _ -> onSave(input.text.toString()) }
            .setNeutralButton("Сбросить") { _, _ -> onSave(null) }
            .setNegativeButton("Отмена", null)
            .show()
    }

    fun showWorkspaceQuickMenu(
        context: Context,
        repo: LauncherRepository,
        isFocusPage: Boolean,
        onAddWidgetToCurrent: () -> Unit,
        onCreateFolder: () -> Unit,
        onAddClassicPage: () -> Unit,
        onRemoveExtraPage: () -> Unit,
        onPickFavorites: () -> Unit,
        onOpenSystemWallpaper: () -> Unit,
        onOpenSettings: () -> Unit
    ) {
        val prefs = repo.prefs.value
        val accent = prefs.resolvedAccentColor
        val sheet = OledBottomSheetDialog(context, accent)

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        container.addView(TextView(context).apply {
            text = "Управление Black Launcher"
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setPadding(0, 0, 0, UiKit.dp(context, 12f))
        })

        fun addItem(title: String, color: Int = UiKit.COLOR_TEXT_PRIMARY, action: () -> Unit) {
            val row = TextView(context).apply {
                text = title
                textSize = 14.5f
                setTextColor(color)
                val p = UiKit.dp(context, 12f)
                setPadding(p, p, p, p)
                background = UiKit.rippleRounded(UiKit.COLOR_PILL, UiKit.dp(context, 12f).toFloat(), UiKit.COLOR_BORDER, 1)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiKit.dp(context, 7f) }
                setOnClickListener {
                    sheet.dismiss()
                    action()
                }
            }
            container.addView(row)
        }

        addItem(if (isFocusPage) "🧩 Добавить виджет в Фокус-слот" else "🧩 Добавить виджет на этот стол", accent, onAddWidgetToCurrent)
        if (!isFocusPage) {
            addItem("📁 Создать новую папку", UiKit.COLOR_TEXT_PRIMARY, onCreateFolder)
        }
        addItem("➕ Добавить новый классический стол", UiKit.COLOR_TEXT_PRIMARY, onAddClassicPage)
        if (prefs.extraDesktopPages > 0) {
            addItem("➖ Убрать лишний пустой стол", UiKit.COLOR_TEXT_SECONDARY, onRemoveExtraPage)
        }
        addItem("★ Настроить Избранные приложения", UiKit.COLOR_TEXT_PRIMARY, onPickFavorites)
        addItem(
            if (prefs.zenModeActive) "☀ Выключить Дзен-режим (вернуть цвета)" else "🧘 Включить Дзен-режим (монохром без точек)",
            accent
        ) {
            repo.updatePrefs { it.copy(zenModeActive = !it.zenModeActive) }
        }
        addItem(
            if (prefs.desktopLocked) "🔓 Разблокировать раскладку столов" else "🔒 Закрепить раскладку столов",
            UiKit.COLOR_TEXT_PRIMARY
        ) {
            repo.updatePrefs { it.copy(desktopLocked = !it.desktopLocked) }
        }
        addItem("🖼 Системные обои Android", UiKit.COLOR_TEXT_SECONDARY, onOpenSystemWallpaper)
        addItem("⚙️ Все настройки Black Launcher", UiKit.COLOR_TEXT_PRIMARY, onOpenSettings)

        sheet.setSheetContent(container)
        sheet.show()
    }

    fun showFavoritesMultiPicker(context: Context, repo: LauncherRepository) {
        val visible = repo.apps.value.filter { !it.isHidden }.sortedBy { it.sortKey }
        val names = visible.map { it.displayLabel }.toTypedArray()
        val checked = BooleanArray(visible.size) { i -> visible[i].isFavorite }

        AlertDialog.Builder(context, R.style.Theme_BlackLauncher_Dialog)
            .setTitle("Избранные приложения (топ-8 на Фокус-экране)")
            .setMultiChoiceItems(names, checked) { _, which, isChecked ->
                checked[which] = isChecked
            }
            .setPositiveButton("Применить") { _, _ ->
                visible.forEachIndexed { idx, app ->
                    if (checked[idx] != app.isFavorite) {
                        repo.toggleFavorite(app.key)
                    }
                }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    fun showNewFolderMultiPicker(context: Context, repo: LauncherRepository, targetPage: Int) {
        val visible = repo.apps.value.filter { !it.isHidden }.sortedBy { it.sortKey }
        val names = visible.map { it.displayLabel }.toTypedArray()
        val checked = BooleanArray(visible.size)

        AlertDialog.Builder(context, R.style.Theme_BlackLauncher_Dialog)
            .setTitle("Выбери приложения для папки")
            .setMultiChoiceItems(names, checked) { _, which, isChecked ->
                checked[which] = isChecked
            }
            .setPositiveButton("Создать") { _, _ ->
                val selected = visible.indices.filter { checked[it] }.map { visible[it].key }
                if (selected.isNotEmpty()) {
                    repo.createFolderWithApps(targetPage, "Папка", selected)
                }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }
}
