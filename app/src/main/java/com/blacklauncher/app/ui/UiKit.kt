package com.blacklauncher.app.ui

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import com.blacklauncher.app.R
import com.blacklauncher.app.icons.IconMasker
import com.blacklauncher.app.model.IconShape

object UiKit {
    const val COLOR_OLED_BLACK = 0xFF000000.toInt()
    const val COLOR_SURFACE = 0xFF0B0C10.toInt()
    const val COLOR_SURFACE_ELEVATED = 0xFF12141B.toInt()
    const val COLOR_PILL = 0xFF191C26.toInt()
    const val COLOR_BORDER = 0x1AFFFFFF.toInt()
    const val COLOR_BORDER_STRONG = 0x29FFFFFF.toInt()
    const val COLOR_DIVIDER = 0x12FFFFFF.toInt()
    const val COLOR_TEXT_PRIMARY = 0xFFF5F6FA.toInt()
    const val COLOR_TEXT_SECONDARY = 0xFFA1A7B8.toInt()
    const val COLOR_TEXT_MUTED = 0xFF6B7285.toInt()
    const val COLOR_ACCENT = 0xFFE4E4E7.toInt()
    const val COLOR_DANGER = 0xFFF87171.toInt()
    const val COLOR_OK = 0xFF34D399.toInt()

    fun dp(context: Context, dp: Float): Int =
        (dp * context.resources.displayMetrics.density + 0.5f).toInt()

    fun tintedIcon(context: Context, resId: Int, sizeDp: Float, tint: Int): Drawable? {
        val d = ContextCompat.getDrawable(context, resId)?.mutate() ?: return null
        DrawableCompat.setTint(d, tint)
        val px = dp(context, sizeDp)
        d.setBounds(0, 0, px, px)
        return d
    }

    fun accentTintedPill(
        accentColor: Int,
        radiusPx: Float,
        fillAlpha: Int = 34,
        strokeAlpha: Int = 92,
        strokeWidthPx: Int = 1
    ): GradientDrawable = roundedBg(
        fillColor = Color.argb(fillAlpha, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
        radiusPx = radiusPx,
        strokeColor = Color.argb(strokeAlpha, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
        strokeWidthPx = strokeWidthPx
    )

    fun hairlineDivider(context: Context, marginHorizontalDp: Float = 0f, marginVerticalDp: Float = 0f): View =
        View(context).apply {
            setBackgroundColor(COLOR_DIVIDER)
            val h = dp(context, 0.75f).coerceAtLeast(1)
            val mh = dp(context, marginHorizontalDp)
            val mv = dp(context, marginVerticalDp)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, h).apply {
                setMargins(mh, mv, mh, mv)
            }
        }

    fun buildTopBarBackButton(context: Context, onClick: () -> Unit): ImageView =
        ImageView(context).apply {
            contentDescription = "Назад"
            setImageDrawable(tintedIcon(context, R.drawable.ic_arrow_back, 19f, COLOR_TEXT_PRIMARY))
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            val s = dp(context, 38f)
            val p = dp(context, 9f)
            setPadding(p, p, p, p)
            background = rippleRounded(COLOR_SURFACE_ELEVATED, s / 2f, COLOR_BORDER, dp(context, 1f))
            layoutParams = LinearLayout.LayoutParams(s, s).apply {
                marginEnd = dp(context, 12f)
            }
            setOnClickListener { onClick() }
        }

    fun styleSwitch(sw: SwitchCompat, accentColor: Int) {
        val states = arrayOf(
            intArrayOf(android.R.attr.state_checked),
            intArrayOf(-android.R.attr.state_checked)
        )
        val thumbColors = intArrayOf(
            COLOR_TEXT_PRIMARY,
            0xFF8E95A8.toInt()
        )
        val trackColors = intArrayOf(
            Color.argb(165, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
            0xFF232736.toInt()
        )
        sw.thumbTintList = ColorStateList(states, thumbColors)
        sw.trackTintList = ColorStateList(states, trackColors)
    }

    fun styleSeekBar(seekBar: SeekBar, accentColor: Int) {
        val ctx = seekBar.context
        val trackH = dp(ctx, 5f)
        val rad = trackH / 2f

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = rad
            setColor(0xFF232736.toInt())
        }
        val fill = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = rad
            setColor(accentColor)
        }
        val layer = LayerDrawable(arrayOf(bg, ClipDrawable(fill, Gravity.START, ClipDrawable.HORIZONTAL))).apply {
            setId(0, android.R.id.background)
            setId(1, android.R.id.progress)
            setLayerHeight(0, trackH)
            setLayerGravity(0, Gravity.CENTER_VERTICAL)
            setLayerHeight(1, trackH)
            setLayerGravity(1, Gravity.CENTER_VERTICAL)
        }
        seekBar.progressDrawable = layer

        val thumbSize = dp(ctx, 18f)
        val thumb = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setSize(thumbSize, thumbSize)
            setColor(COLOR_TEXT_PRIMARY)
            setStroke(dp(ctx, 2.5f), COLOR_OLED_BLACK)
        }
        seekBar.thumb = thumb
        seekBar.splitTrack = false
        val ph = dp(ctx, 8f)
        seekBar.setPadding(ph, seekBar.paddingTop, ph, seekBar.paddingBottom)
    }

    fun uninstallOrOpenAppInfo(context: Context, packageName: String) {
        val isNonRemovableSystem = runCatching {
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            val isSys = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val isUpdatedSys = (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            isSys && !isUpdatedSys
        }.getOrDefault(false)

        if (isNonRemovableSystem) {
            Toast.makeText(context, "Системное приложение — открываю свойства пакета", Toast.LENGTH_SHORT).show()
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", packageName, null)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
            return
        }

        val launched = runCatching {
            @Suppress("DEPRECATION")
            context.startActivity(
                Intent(Intent.ACTION_DELETE, Uri.fromParts("package", packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            true
        }.getOrDefault(false)

        if (!launched) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", packageName, null)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
        }
    }

    fun roundedBg(
        fillColor: Int,
        radiusPx: Float,
        strokeColor: Int = Color.TRANSPARENT,
        strokeWidthPx: Int = 0
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusPx
        setColor(fillColor)
        if (strokeWidthPx > 0 && strokeColor != Color.TRANSPARENT) {
            setStroke(strokeWidthPx, strokeColor)
        }
    }

    fun rippleRounded(
        fillColor: Int,
        radiusPx: Float,
        strokeColor: Int = Color.TRANSPARENT,
        strokeWidthPx: Int = 0
    ): Drawable {
        val content = roundedBg(fillColor, radiusPx, strokeColor, strokeWidthPx)
        val mask = roundedBg(Color.WHITE, radiusPx)
        return RippleDrawable(ColorStateList.valueOf(Color.argb(46, 255, 255, 255)), content, mask)
    }

    fun circleDot(context: Context, color: Int, sizeDp: Float = 7f): View = View(context).apply {
        val px = dp(context, sizeDp)
        layoutParams = FrameLayout.LayoutParams(px, px, Gravity.TOP or Gravity.END)
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
            setStroke(dp(context, 1.5f), COLOR_OLED_BLACK)
        }
    }

    fun composeFolderPreview(
        sizePx: Int,
        shape: IconShape,
        memberBitmaps: List<Bitmap?>,
        cornerPercent: Int = IconMasker.defaultCornerFor(shape)
    ): Bitmap {
        val target = sizePx.coerceIn(64, 168)
        val out = Bitmap.createBitmap(target, target, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val path = IconMasker.buildMonarchPath(target.toFloat(), cornerPercent)
        val save = canvas.save()
        canvas.clipPath(path)

        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(215, 22, 24, 34) }
        canvas.drawRect(0f, 0f, target.toFloat(), target.toFloat(), bg)

        val pad = (target * 0.14f).toInt()
        val gap = (target * 0.08f).toInt()
        val cell = (target - pad * 2 - gap) / 2
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        for (i in 0 until minOf(4, memberBitmaps.size)) {
            val bmp = memberBitmaps[i] ?: continue
            val col = i % 2
            val row = i / 2
            val left = pad + col * (cell + gap)
            val top = pad + row * (cell + gap)
            canvas.drawBitmap(bmp, null, Rect(left, top, left + cell, top + cell), paint)
        }

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (target * 0.022f).coerceAtLeast(1.5f)
            color = Color.argb(72, 255, 255, 255)
        }
        canvas.drawPath(path, border)
        canvas.restoreToCount(save)
        return out
    }

    /**
     * Smart Launcher-style Cover Folder preview: renders the 1st member app's crisp icon
     * with a subtle miniature layered-corner folder badge in the bottom-right corner.
     */
    fun composeCoverFolderIcon(
        sizePx: Int,
        shape: IconShape,
        primaryBitmap: Bitmap?,
        accentColor: Int,
        cornerPercent: Int = IconMasker.defaultCornerFor(shape)
    ): Bitmap {
        val target = sizePx.coerceIn(64, 168)
        val out = Bitmap.createBitmap(target, target, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val iconInset = (target * 0.04f)
        val iconSize = target - iconInset * 2f

        // 1. Primary app icon clipped cleanly to active Monarch shape
        val path = IconMasker.buildMonarchPath(iconSize, cornerPercent)
        val save = canvas.save()
        canvas.translate(iconInset, iconInset)
        canvas.clipPath(path)
        if (primaryBitmap != null) {
            val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(primaryBitmap, null, Rect(0, 0, iconSize.toInt(), iconSize.toInt()), imgPaint)
        } else {
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(225, 24, 26, 36) }
            canvas.drawRect(0f, 0f, iconSize, iconSize, bg)
        }
        canvas.restoreToCount(save)

        // 2. Miniature layered-corner badge in bottom-right corner indicating Cover Folder
        val badgeSize = target * 0.30f
        val bx = target - badgeSize - target * 0.02f
        val by = target - badgeSize - target * 0.02f
        val rad = badgeSize * 0.30f

        // Back shadow layer slightly offset up-left for stacked-folder depth
        val backPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 10, 11, 16)
        }
        val backOffset = badgeSize * 0.14f
        canvas.drawRoundRect(
            bx - backOffset,
            by - backOffset,
            bx + badgeSize - backOffset,
            by + badgeSize - backOffset,
            rad,
            rad,
            backPaint
        )

        val frontFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(245, 16, 18, 26)
        }
        val frontStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (target * 0.022f).coerceAtLeast(1.5f)
            color = accentColor
        }
        canvas.drawRoundRect(bx, by, bx + badgeSize, by + badgeSize, rad, rad, frontFill)
        canvas.drawRoundRect(bx, by, bx + badgeSize, by + badgeSize, rad, rad, frontStroke)

        // 2x2 miniature dots inside badge
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(235, 244, 244, 246)
        }
        val dotR = (badgeSize * 0.10f).coerceAtLeast(1.2f)
        val c1 = bx + badgeSize * 0.35f
        val c2 = bx + badgeSize * 0.65f
        val r1 = by + badgeSize * 0.35f
        val r2 = by + badgeSize * 0.65f
        canvas.drawCircle(c1, r1, dotR, dotPaint)
        canvas.drawCircle(c2, r1, dotR, dotPaint)
        canvas.drawCircle(c1, r2, dotR, dotPaint)
        canvas.drawCircle(c2, r2, dotR, dotPaint)

        return out
    }

    fun bindBadge(badge: TextView, count: Int, numbered: Boolean, accentColor: Int) {
        if (count <= 0) {
            badge.visibility = View.GONE
            return
        }
        badge.visibility = View.VISIBLE
        val ctx = badge.context
        if (numbered) {
            badge.text = if (count > 99) "99+" else count.toString()
            badge.textSize = 9.5f
            badge.typeface = Typeface.DEFAULT_BOLD
            badge.setTextColor(COLOR_OLED_BLACK)
            val ph = dp(ctx, 4.5f)
            badge.setPadding(ph, 0, ph, 0)
            val minH = dp(ctx, 16f)
            badge.minWidth = minH
            badge.minHeight = minH
            badge.layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                minH,
                Gravity.TOP or Gravity.END
            )
            badge.background = roundedBg(accentColor, minH / 2f, COLOR_OLED_BLACK, dp(ctx, 1.2f))
        } else {
            badge.text = ""
            badge.setPadding(0, 0, 0, 0)
            val s = dp(ctx, 9f)
            badge.minWidth = s
            badge.minHeight = s
            badge.layoutParams = FrameLayout.LayoutParams(s, s, Gravity.TOP or Gravity.END)
            badge.background = roundedBg(accentColor, s / 2f, COLOR_OLED_BLACK, dp(ctx, 1.5f))
        }
    }

    fun buildIconTile(
        context: Context,
        iconSizeDp: Float,
        showLabel: Boolean = true,
        fontScale: Float = 1f,
        bold: Boolean = false
    ): TileRefs {
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val p = dp(context, 4f)
            setPadding(p, p, p, p)
            background = rippleRounded(Color.TRANSPARENT, dp(context, 14f).toFloat())
        }

        val iconFrame = FrameLayout(context).apply {
            val s = dp(context, iconSizeDp)
            layoutParams = LinearLayout.LayoutParams(s, s)
            clipChildren = false
        }

        val imageView = ImageView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            scaleType = ImageView.ScaleType.FIT_CENTER
        }

        val badge = TextView(context).apply {
            gravity = Gravity.CENTER
            visibility = View.GONE
        }

        iconFrame.addView(imageView)
        iconFrame.addView(badge)
        container.addView(iconFrame)

        val label = TextView(context).apply {
            textSize = (11.5f * fontScale.coerceIn(0.8f, 1.3f))
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            setTextColor(COLOR_TEXT_PRIMARY)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_HORIZONTAL
            setShadowLayer(3f, 0f, 1f, Color.BLACK)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(context, 4f)
            }
            visibility = if (showLabel) View.VISIBLE else View.GONE
        }
        container.addView(label)

        return TileRefs(container, imageView, label, badge)
    }

    data class TileRefs(
        val root: LinearLayout,
        val icon: ImageView,
        val label: TextView,
        val badgeDot: TextView
    )
}
