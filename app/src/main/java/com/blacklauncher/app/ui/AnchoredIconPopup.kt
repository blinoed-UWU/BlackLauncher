package com.blacklauncher.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.net.Uri
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import com.blacklauncher.app.R
import com.blacklauncher.app.data.LauncherRepository
import com.blacklauncher.app.model.AppEntry
import com.blacklauncher.app.model.AppFocusBucket
import com.blacklauncher.app.model.HomeItem
import com.blacklauncher.app.util.GridCollisionHelper

/**
 * Floating icon-anchored contextual popover (VoidLauncher / Pixel Launcher style).
 * Appears right above/below the held icon with shortcuts, live notification preview,
 * Focus Schedule bucket assignment, 4-way 2D Bento resize presets + manual 4-edge drag trigger,
 * and 1-tap quick action icons. Dismisses automatically when finger starts dragging.
 */
class AnchoredIconPopup(
    private val rootFrame: FrameLayout,
    private val repo: LauncherRepository
) {
    private var scrimOverlay: FrameLayout? = null

    val isShowing: Boolean
        get() = scrimOverlay != null

    fun dismiss() {
        val current = scrimOverlay ?: return
        scrimOverlay = null
        current.animate()
            .alpha(0f)
            .setDuration(100L)
            .withEndAction { rootFrame.removeView(current) }
            .start()
    }

    fun showForApp(
        anchorView: View,
        app: AppEntry,
        homeShortcut: HomeItem.AppShortcut? = null,
        onAddToDesktop: (() -> Unit)? = null,
        onRequestManualResize: (() -> Unit)? = null
    ) {
        dismiss()
        val ctx = rootFrame.context
        val prefs = repo.prefs.value
        val accent = prefs.resolvedAccentColor
        val shortcuts = repo.getAppShortcuts(app)

        val anchorRect = computeRectInRoot(anchorView)
        val scrim = createScrim(ctx)

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            val p = UiKit.dp(ctx, 12f)
            setPadding(p, p, p, p)
            background = UiKit.roundedBg(
                Color.argb(244, 16, 17, 24),
                UiKit.dp(ctx, 18f).toFloat(),
                Color.argb(95, Color.red(accent), Color.green(accent), Color.blue(accent)),
                UiKit.dp(ctx, 1f)
            )
            elevation = UiKit.dp(ctx, 14f).toFloat()
        }

        // Title + Current #Tags badge
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiKit.dp(ctx, 2f), 0, UiKit.dp(ctx, 2f), UiKit.dp(ctx, 8f))
        }
        header.addView(TextView(ctx).apply {
            text = homeShortcut?.customTitle?.takeIf { it.isNotBlank() } ?: app.displayLabel
            textSize = 14.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val existingTags = repo.getTagsForApp(app.key)
        if (existingTags.isNotEmpty()) {
            header.addView(TextView(ctx).apply {
                text = existingTags.take(2).joinToString(" ") { "#$it" }
                textSize = 10.5f
                setTextColor(accent)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(UiKit.dp(ctx, 6f), 0, 0, 0)
            })
        }
        card.addView(header)

        // Quick Action Icon Strip (★, ✎, 🔒, i, ✕)
        val actionStrip = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(ctx, 6f) }
        }

        fun addStripBtn(symbol: String, desc: String, tint: Int = UiKit.COLOR_TEXT_PRIMARY, action: () -> Unit) {
            val btn = TextView(ctx).apply {
                text = symbol
                contentDescription = desc
                textSize = 15f
                gravity = Gravity.CENTER
                setTextColor(tint)
                val s = UiKit.dp(ctx, 40f)
                layoutParams = LinearLayout.LayoutParams(s, s).apply {
                    marginEnd = UiKit.dp(ctx, 6f)
                }
                background = UiKit.rippleRounded(UiKit.COLOR_PILL, UiKit.dp(ctx, 12f).toFloat(), UiKit.COLOR_BORDER, 1)
                setOnClickListener {
                    dismiss()
                    action()
                }
            }
            actionStrip.addView(btn)
        }

        fun addStripIconBtn(iconRes: Int, desc: String, tint: Int = UiKit.COLOR_TEXT_PRIMARY, action: () -> Unit) {
            val btn = ImageView(ctx).apply {
                contentDescription = desc
                val d = ContextCompat.getDrawable(ctx, iconRes)?.mutate()
                if (d != null) {
                    DrawableCompat.setTint(d, tint)
                    setImageDrawable(d)
                }
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                val p = UiKit.dp(ctx, 10f)
                setPadding(p, p, p, p)
                val s = UiKit.dp(ctx, 40f)
                layoutParams = LinearLayout.LayoutParams(s, s).apply {
                    marginEnd = UiKit.dp(ctx, 6f)
                }
                background = UiKit.rippleRounded(UiKit.COLOR_PILL, UiKit.dp(ctx, 12f).toFloat(), UiKit.COLOR_BORDER, 1)
                setOnClickListener {
                    dismiss()
                    action()
                }
            }
            actionStrip.addView(btn)
        }

        addStripIconBtn(R.drawable.ic_star, "Избранное", if (app.isFavorite) accent else UiKit.COLOR_TEXT_SECONDARY) {
            repo.toggleFavorite(app.key)
        }
        addStripIconBtn(R.drawable.ic_edit, "Переименовать") {
            FolderAndActionDialogs.showRenameDialog(ctx, "Переименовать", app.displayLabel) { name ->
                repo.renameApp(app.key, name?.trim()?.ifEmpty { null })
            }
        }
        addStripIconBtn(R.drawable.ic_lock_mono, "Скрыть", UiKit.COLOR_TEXT_PRIMARY) {
            repo.setHidden(app.key, true)
            Toast.makeText(ctx, "${app.displayLabel} скрыт в Vault", Toast.LENGTH_SHORT).show()
        }
        addStripIconBtn(R.drawable.ic_info, "О приложении") {
            runCatching {
                ctx.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", app.key.packageName, null)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
        }
        if (homeShortcut != null) {
            addStripIconBtn(R.drawable.ic_trash, "Убрать с экрана", UiKit.COLOR_DANGER) {
                if (prefs.desktopLocked) {
                    Toast.makeText(ctx, "Рабочий стол закреплён", Toast.LENGTH_SHORT).show()
                } else {
                    repo.removeHomeItem(homeShortcut.id)
                }
            }
        } else {
            addStripIconBtn(R.drawable.ic_trash, "Удалить", UiKit.COLOR_DANGER) {
                UiKit.uninstallOrOpenAppInfo(ctx, app.key.packageName)
            }
        }
        card.addView(actionStrip)

        // 4-Way 2D Bento Card Resize Section (for desktop AppShortcuts)
        if (homeShortcut != null && !homeShortcut.isDock) {
            addBentoResizeSection(
                ctx = ctx,
                parent = card,
                item = homeShortcut,
                accent = accent,
                desktopLocked = prefs.desktopLocked,
                gridCols = prefs.gridCols,
                gridRows = prefs.gridRows,
                onRequestManualResize = onRequestManualResize
            )
        }

        // Focus Schedule Bucket Assignment (Всегда / Работа / Вечер)
        val focusSection = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(ctx, 6f) }
        }
        focusSection.addView(TextView(ctx).apply {
            text = "Фокус:"
            textSize = 11.5f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            setPadding(UiKit.dp(ctx, 2f), 0, UiKit.dp(ctx, 6f), 0)
        })
        val buckets = listOf(
            AppFocusBucket.ANY to "Всегда",
            AppFocusBucket.WORK to "Работа",
            AppFocusBucket.EVENING to "Вечер"
        )
        buckets.forEachIndexed { idx, (bucket, shortTitle) ->
            val active = app.focusBucket == bucket
            val chip = TextView(ctx).apply {
                text = shortTitle
                textSize = 11.5f
                typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                gravity = Gravity.CENTER
                setTextColor(if (active) UiKit.COLOR_OLED_BLACK else UiKit.COLOR_TEXT_PRIMARY)
                val pv = UiKit.dp(ctx, 6f)
                setPadding(UiKit.dp(ctx, 6f), pv, UiKit.dp(ctx, 6f), pv)
                background = UiKit.rippleRounded(
                    if (active) accent else UiKit.COLOR_PILL,
                    UiKit.dp(ctx, 9f).toFloat(),
                    if (active) accent else UiKit.COLOR_BORDER,
                    1
                )
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = UiKit.dp(ctx, 4f)
                }
                setOnClickListener {
                    dismiss()
                    repo.setAppFocusBucket(app.key, bucket)
                    Toast.makeText(ctx, "${app.displayLabel} → Фокус: ${bucket.titleRu}", Toast.LENGTH_SHORT).show()
                }
            }
            focusSection.addView(chip)
        }
        card.addView(focusSection)

        // Kvaesitso-style #Tags quick action row
        val tagsLabel = if (existingTags.isEmpty()) {
            "Теги (#) · Назначить"
        } else {
            "Теги (#) · ${existingTags.joinToString(" ") { "#$it" }}"
        }
        val tagsRow = TextView(ctx).apply {
            text = tagsLabel
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(accent)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            val ph = UiKit.dp(ctx, 10f)
            val pv = UiKit.dp(ctx, 8f)
            setPadding(ph, pv, ph, pv)
            background = UiKit.rippleRounded(UiKit.COLOR_PILL, UiKit.dp(ctx, 10f).toFloat(), UiKit.COLOR_BORDER, 1)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(ctx, 6f) }
            setOnClickListener {
                dismiss()
                FolderAndActionDialogs.showAppTagsDialog(ctx, repo, app)
            }
        }
        card.addView(tagsRow)

        // Live Notification Preview (when active notifications exist for this app)
        if (prefs.effectiveShowDots && app.badgeCount > 0 && !app.notificationPreview.isNullOrBlank()) {
            val notifRow = TextView(ctx).apply {
                text = "• ${app.notificationPreview}"
                textSize = 12.5f
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                val p = UiKit.dp(ctx, 9f)
                setPadding(p, p, p, p)
                background = UiKit.rippleRounded(
                    Color.argb(40, Color.red(accent), Color.green(accent), Color.blue(accent)),
                    UiKit.dp(ctx, 10f).toFloat(),
                    Color.argb(90, Color.red(accent), Color.green(accent), Color.blue(accent)),
                    1
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiKit.dp(ctx, 6f) }
                setOnClickListener {
                    dismiss()
                    repo.launchApp(ctx, app)
                }
            }
            card.addView(notifRow)
        }

        // Native LauncherApps Dynamic / Manifest Shortcuts (crisp monochrome vector bolt)
        for (sc in shortcuts) {
            val scLabel = sc.shortLabel?.toString() ?: sc.longLabel?.toString() ?: continue
            val scRow = TextView(ctx).apply {
                text = scLabel
                textSize = 13f
                gravity = Gravity.CENTER_VERTICAL
                compoundDrawablePadding = UiKit.dp(ctx, 8f)
                setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                val bolt = ContextCompat.getDrawable(ctx, R.drawable.ic_bolt)?.mutate()
                if (bolt != null) {
                    val bs = UiKit.dp(ctx, 14f)
                    bolt.setBounds(0, 0, bs, bs)
                    DrawableCompat.setTint(bolt, accent)
                    setCompoundDrawablesRelative(bolt, null, null, null)
                }
                val ph = UiKit.dp(ctx, 10f)
                val pv = UiKit.dp(ctx, 8f)
                setPadding(ph, pv, ph, pv)
                background = UiKit.rippleRounded(UiKit.COLOR_PILL, UiKit.dp(ctx, 10f).toFloat(), UiKit.COLOR_BORDER, 1)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiKit.dp(ctx, 5f) }
                setOnClickListener {
                    dismiss()
                    repo.startShortcut(sc)
                }
            }
            card.addView(scRow)
        }

        // Convenience desktop/dock add row when opened inside App Drawer or Focus Favorites
        if (homeShortcut == null) {
            val quickRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = UiKit.dp(ctx, 2f) }
            }
            val toHome = TextView(ctx).apply {
                text = "+ На стол"
                textSize = 12.5f
                gravity = Gravity.CENTER
                setTextColor(accent)
                val pv = UiKit.dp(ctx, 8f)
                setPadding(UiKit.dp(ctx, 8f), pv, UiKit.dp(ctx, 8f), pv)
                background = UiKit.rippleRounded(UiKit.COLOR_PILL, UiKit.dp(ctx, 10f).toFloat(), UiKit.COLOR_BORDER, 1)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = UiKit.dp(ctx, 6f)
                }
                setOnClickListener {
                    dismiss()
                    if (onAddToDesktop != null) onAddToDesktop() else repo.addAppToDesktop(app.key)
                }
            }
            val toDock = TextView(ctx).apply {
                text = "+ В Док"
                textSize = 12.5f
                gravity = Gravity.CENTER
                setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                val pv = UiKit.dp(ctx, 8f)
                setPadding(UiKit.dp(ctx, 8f), pv, UiKit.dp(ctx, 8f), pv)
                background = UiKit.rippleRounded(UiKit.COLOR_PILL, UiKit.dp(ctx, 10f).toFloat(), UiKit.COLOR_BORDER, 1)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    dismiss()
                    repo.addAppToDock(app.key)
                }
            }
            quickRow.addView(toHome)
            quickRow.addView(toDock)
            card.addView(quickRow)
        }

        positionAndShowCard(ctx, scrim, card, anchorRect)
    }

    /**
     * Anchored Folder contextual popup with 2D Bento Folder Resizing + Smart Launcher Cover Folder toggle.
     */
    fun showForFolder(
        anchorView: View,
        folder: HomeItem.Folder,
        onRequestManualResize: (() -> Unit)? = null,
        onOpenFolder: () -> Unit
    ) {
        dismiss()
        val ctx = rootFrame.context
        val prefs = repo.prefs.value
        val accent = prefs.resolvedAccentColor
        val anchorRect = computeRectInRoot(anchorView)
        val scrim = createScrim(ctx)

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            val p = UiKit.dp(ctx, 12f)
            setPadding(p, p, p, p)
            background = UiKit.roundedBg(
                Color.argb(244, 16, 17, 24),
                UiKit.dp(ctx, 18f).toFloat(),
                Color.argb(95, Color.red(accent), Color.green(accent), Color.blue(accent)),
                UiKit.dp(ctx, 1f)
            )
            elevation = UiKit.dp(ctx, 14f).toFloat()
        }

        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiKit.dp(ctx, 2f), 0, UiKit.dp(ctx, 2f), UiKit.dp(ctx, 8f))
        }
        header.addView(TextView(ctx).apply {
            text = "${folder.title} (${folder.members.size})"
            textSize = 14.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (folder.spanX > 1 || folder.spanY > 1) {
            header.addView(TextView(ctx).apply {
                text = "BENTO ${folder.spanX}×${folder.spanY}"
                textSize = 9.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(UiKit.COLOR_OLED_BLACK)
                val ph = UiKit.dp(ctx, 6f)
                val pv = UiKit.dp(ctx, 2f)
                setPadding(ph, pv, ph, pv)
                background = UiKit.roundedBg(accent, UiKit.dp(ctx, 6f).toFloat())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = UiKit.dp(ctx, 4f) }
            })
        } else if (folder.isCoverFolder) {
            header.addView(TextView(ctx).apply {
                text = "COVER"
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(UiKit.COLOR_OLED_BLACK)
                val ph = UiKit.dp(ctx, 6f)
                val pv = UiKit.dp(ctx, 2f)
                setPadding(ph, pv, ph, pv)
                background = UiKit.roundedBg(accent, UiKit.dp(ctx, 6f).toFloat())
            })
        }
        card.addView(header)

        if (!folder.isDock) {
            addBentoResizeSection(
                ctx = ctx,
                parent = card,
                item = folder,
                accent = accent,
                desktopLocked = prefs.desktopLocked,
                gridCols = prefs.gridCols,
                gridRows = prefs.gridRows,
                onRequestManualResize = onRequestManualResize
            )
        }

        fun addFolderRow(label: String, textColor: Int = UiKit.COLOR_TEXT_PRIMARY, highlighted: Boolean = false, action: () -> Unit) {
            card.addView(TextView(ctx).apply {
                text = label
                textSize = 13f
                typeface = if (highlighted) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (highlighted) UiKit.COLOR_OLED_BLACK else textColor)
                val ph = UiKit.dp(ctx, 10f)
                val pv = UiKit.dp(ctx, 9f)
                setPadding(ph, pv, ph, pv)
                background = UiKit.rippleRounded(
                    if (highlighted) accent else UiKit.COLOR_PILL,
                    UiKit.dp(ctx, 10f).toFloat(),
                    if (highlighted) accent else UiKit.COLOR_BORDER,
                    1
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiKit.dp(ctx, 5f) }
                setOnClickListener {
                    dismiss()
                    action()
                }
            })
        }

        addFolderRow("Открыть папку") { onOpenFolder() }
        addFolderRow(
            label = if (folder.isCoverFolder) "Режим обложки (Cover): Вкл" else "Режим обложки (Cover): Выкл",
            textColor = accent,
            highlighted = folder.isCoverFolder
        ) {
            val next = !folder.isCoverFolder
            repo.setFolderCoverMode(folder.id, next)
            Toast.makeText(
                ctx,
                if (next) "Обложка: тап — 1-е приложение, свайп вверх — папка" else "Режим обложки выключен",
                Toast.LENGTH_SHORT
            ).show()
        }
        addFolderRow("Переименовать") {
            FolderAndActionDialogs.showRenameDialog(ctx, "Название папки", folder.title) { newName ->
                repo.updateFolder(folder.copy(title = newName?.trim()?.ifEmpty { null } ?: "Папка"))
            }
        }
        addFolderRow("✕ Удалить папку", UiKit.COLOR_DANGER) {
            if (prefs.desktopLocked) {
                Toast.makeText(ctx, "Рабочий стол закреплён", Toast.LENGTH_SHORT).show()
            } else {
                repo.removeHomeItem(folder.id)
            }
        }

        positionAndShowCard(ctx, scrim, card, anchorRect)
    }

    private fun addBentoResizeSection(
        ctx: Context,
        parent: LinearLayout,
        item: HomeItem,
        accent: Int,
        desktopLocked: Boolean,
        gridCols: Int,
        gridRows: Int,
        onRequestManualResize: (() -> Unit)?
    ) {
        val labelRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiKit.dp(ctx, 2f), 0, UiKit.dp(ctx, 2f), UiKit.dp(ctx, 4f))
        }
        labelRow.addView(TextView(ctx).apply {
            text = "Размер (Bento ${item.spanX}×${item.spanY})"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (onRequestManualResize != null) {
            labelRow.addView(TextView(ctx).apply {
                text = "⤢ Растянуть вручную"
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(accent)
                val ph = UiKit.dp(ctx, 7f)
                val pv = UiKit.dp(ctx, 3f)
                setPadding(ph, pv, ph, pv)
                background = UiKit.rippleRounded(
                    Color.argb(32, Color.red(accent), Color.green(accent), Color.blue(accent)),
                    UiKit.dp(ctx, 8f).toFloat(),
                    accent,
                    1
                )
                setOnClickListener {
                    dismiss()
                    if (desktopLocked) {
                        Toast.makeText(ctx, "Рабочий стол закреплён", Toast.LENGTH_SHORT).show()
                    } else {
                        onRequestManualResize()
                    }
                }
            })
        }
        parent.addView(labelRow)

        val presetsRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(ctx, 7f) }
        }

        val presets = listOf(1 to 1, 2 to 1, 1 to 2, 2 to 2)
        presets.forEachIndexed { idx, (sx, sy) ->
            val active = item.spanX == sx && item.spanY == sy
            val chip = TextView(ctx).apply {
                text = "${sx}×${sy}"
                textSize = 12f
                typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                gravity = Gravity.CENTER
                setTextColor(if (active) UiKit.COLOR_OLED_BLACK else UiKit.COLOR_TEXT_PRIMARY)
                val pv = UiKit.dp(ctx, 6.5f)
                setPadding(UiKit.dp(ctx, 4f), pv, UiKit.dp(ctx, 4f), pv)
                background = UiKit.rippleRounded(
                    if (active) accent else UiKit.COLOR_PILL,
                    UiKit.dp(ctx, 9f).toFloat(),
                    if (active) accent else UiKit.COLOR_BORDER,
                    1
                )
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = UiKit.dp(ctx, 4f)
                }
                setOnClickListener {
                    dismiss()
                    if (desktopLocked) {
                        Toast.makeText(ctx, "Рабочий стол закреплён", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    val clamped = GridCollisionHelper.clampBounds(
                        cellX = item.cellX,
                        cellY = item.cellY,
                        spanX = sx,
                        spanY = sy,
                        cols = gridCols,
                        rows = gridRows,
                        maxSpanX = GridCollisionHelper.MAX_BENTO_SPAN_X,
                        maxSpanY = GridCollisionHelper.MAX_BENTO_SPAN_Y
                    )
                    val ok = repo.resizeHomeItemBounds(
                        itemId = item.id,
                        newCellX = clamped.cellX,
                        newCellY = clamped.cellY,
                        newSpanX = clamped.spanX,
                        newSpanY = clamped.spanY
                    )
                    if (!ok) {
                        Toast.makeText(
                            ctx,
                            "Недостаточно места для ${sx}×${sy} — мешают соседние элементы",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
            presetsRow.addView(chip)
        }

        if (onRequestManualResize != null) {
            val dragChip = TextView(ctx).apply {
                text = "Тянуть"
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(accent)
                val pv = UiKit.dp(ctx, 6.5f)
                setPadding(UiKit.dp(ctx, 6f), pv, UiKit.dp(ctx, 6f), pv)
                background = UiKit.rippleRounded(UiKit.COLOR_PILL, UiKit.dp(ctx, 9f).toFloat(), accent, 1)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginStart = UiKit.dp(ctx, 4f)
                }
                setOnClickListener {
                    dismiss()
                    if (desktopLocked) {
                        Toast.makeText(ctx, "Рабочий стол закреплён", Toast.LENGTH_SHORT).show()
                    } else {
                        onRequestManualResize()
                    }
                }
            }
            presetsRow.addView(dragChip)
        }

        parent.addView(presetsRow)
    }

    fun showForPinnedShortcut(anchorView: View, item: HomeItem.PinnedShortcut) {
        dismiss()
        val ctx = rootFrame.context
        val accent = repo.prefs.value.resolvedAccentColor
        val anchorRect = computeRectInRoot(anchorView)
        val scrim = createScrim(ctx)

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            val p = UiKit.dp(ctx, 12f)
            setPadding(p, p, p, p)
            background = UiKit.roundedBg(
                Color.argb(242, 16, 17, 24),
                UiKit.dp(ctx, 18f).toFloat(),
                Color.argb(95, Color.red(accent), Color.green(accent), Color.blue(accent)),
                UiKit.dp(ctx, 1f)
            )
            elevation = UiKit.dp(ctx, 14f).toFloat()
        }
        card.addView(TextView(ctx).apply {
            text = item.label
            textSize = 14.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setPadding(0, 0, 0, UiKit.dp(ctx, 8f))
        })
        card.addView(TextView(ctx).apply {
            text = "✕ Убрать ярлык"
            textSize = 13.5f
            setTextColor(UiKit.COLOR_DANGER)
            val p = UiKit.dp(ctx, 10f)
            setPadding(p, p, p, p)
            background = UiKit.rippleRounded(UiKit.COLOR_PILL, UiKit.dp(ctx, 10f).toFloat(), UiKit.COLOR_BORDER, 1)
            setOnClickListener {
                dismiss()
                if (!repo.prefs.value.desktopLocked) {
                    repo.removeHomeItem(item.id)
                }
            }
        })
        positionAndShowCard(ctx, scrim, card, anchorRect)
    }

    private fun createScrim(ctx: Context): FrameLayout = FrameLayout(ctx).apply {
        layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        setBackgroundColor(Color.argb(72, 0, 0, 0))
        setOnClickListener { dismiss() }
    }

    private fun positionAndShowCard(ctx: Context, scrim: FrameLayout, card: LinearLayout, anchorRect: Rect) {
        val cardW = UiKit.dp(ctx, 276f).coerceAtMost((rootFrame.width - UiKit.dp(ctx, 24f)).coerceAtLeast(UiKit.dp(ctx, 220f)))
        val maxCardH = ((rootFrame.height.takeIf { it > 0 } ?: ctx.resources.displayMetrics.heightPixels) * 0.68f).toInt()

        card.measure(
            View.MeasureSpec.makeMeasureSpec(cardW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )

        val mountedView: View
        val cardH: Int
        if (card.measuredHeight > maxCardH && maxCardH > UiKit.dp(ctx, 180f)) {
            val scroll = ScrollView(ctx).apply {
                isVerticalScrollBarEnabled = false
                background = card.background
                elevation = card.elevation
                card.background = null
                card.elevation = 0f
                addView(card, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
            mountedView = scroll
            cardH = maxCardH
        } else {
            mountedView = card
            cardH = card.measuredHeight
        }

        val margin = UiKit.dp(ctx, 12f)
        val gap = UiKit.dp(ctx, 10f)

        val left = (anchorRect.centerX() - cardW / 2).coerceIn(margin, (rootFrame.width - cardW - margin).coerceAtLeast(margin))
        val placeAbove = anchorRect.top - cardH - gap > UiKit.dp(ctx, 44f)
        val top = if (placeAbove) {
            anchorRect.top - cardH - gap
        } else {
            (anchorRect.bottom + gap).coerceAtMost((rootFrame.height - cardH - margin).coerceAtLeast(margin))
        }

        val lp = FrameLayout.LayoutParams(
            cardW,
            if (mountedView === card) ViewGroup.LayoutParams.WRAP_CONTENT else cardH
        ).apply {
            leftMargin = left
            topMargin = top.coerceAtLeast(margin)
        }
        scrim.addView(mountedView, lp)
        rootFrame.addView(scrim)
        scrimOverlay = scrim

        // Origin-anchored micro-entrance (never scale(0))
        mountedView.pivotX = (anchorRect.centerX() - left).toFloat().coerceIn(0f, cardW.toFloat())
        mountedView.pivotY = if (placeAbove) cardH.toFloat() else 0f
        mountedView.scaleX = 0.92f
        mountedView.scaleY = 0.92f
        mountedView.alpha = 0f
        mountedView.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(140L)
            .setInterpolator(WindowAnimationController.EASE_OUT_STRONG)
            .start()
    }

    private fun computeRectInRoot(view: View): Rect {
        val rootLoc = IntArray(2)
        val viewLoc = IntArray(2)
        rootFrame.getLocationOnScreen(rootLoc)
        view.getLocationOnScreen(viewLoc)
        val l = viewLoc[0] - rootLoc[0]
        val t = viewLoc[1] - rootLoc[1]
        return Rect(l, t, l + view.width, t + view.height)
    }
}
