package com.blacklauncher.app.icons

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Process
import android.os.UserHandle
import com.blacklauncher.app.model.IconShape
import com.blacklauncher.app.model.IconStyle

object IconMasker {

    fun renderMaskedBitmap(
        context: Context,
        rawDrawable: Drawable,
        userHandle: UserHandle,
        sizePx: Int,
        shape: IconShape,
        style: IconStyle,
        cornerPercent: Int = defaultCornerFor(shape)
    ): Bitmap {
        val target = sizePx.coerceIn(48, 192)
        val badged = if (userHandle != Process.myUserHandle()) {
            runCatching { context.packageManager.getUserBadgedIcon(rawDrawable, userHandle) }
                .getOrDefault(rawDrawable)
        } else {
            rawDrawable
        }

        val out = Bitmap.createBitmap(target, target, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val path = buildMonarchPath(target.toFloat(), cornerPercent)

        val saveCount = canvas.save()
        canvas.clipPath(path)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = when (style) {
                IconStyle.MONOCHROME -> Color.rgb(18, 18, 22)
                IconStyle.OLED_DARK_TINT -> Color.rgb(14, 14, 18)
                else -> Color.rgb(12, 12, 16)
            }
        }
        canvas.drawRect(0f, 0f, target.toFloat(), target.toFloat(), bgPaint)

        val layerBitmap = Bitmap.createBitmap(target, target, Bitmap.Config.ARGB_8888)
        val layerCanvas = Canvas(layerBitmap)
        val inset = if (badged is AdaptiveIconDrawable) -(target * 0.16f).toInt() else (target * 0.06f).toInt()
        badged.setBounds(inset, inset, target - inset, target - inset)
        badged.draw(layerCanvas)

        val filterPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        when (style) {
            IconStyle.MONOCHROME -> {
                val sat = ColorMatrix().apply { setSaturation(0f) }
                val contrast = ColorMatrix(
                    floatArrayOf(
                        1.18f, 0f, 0f, 0f, -14f,
                        0f, 1.18f, 0f, 0f, -14f,
                        0f, 0f, 1.18f, 0f, -14f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                sat.postConcat(contrast)
                filterPaint.colorFilter = ColorMatrixColorFilter(sat)
            }
            IconStyle.OLED_DARK_TINT -> {
                val sat = ColorMatrix().apply { setSaturation(0.75f) }
                val dim = ColorMatrix(
                    floatArrayOf(
                        0.84f, 0f, 0f, 0f, 0f,
                        0f, 0.84f, 0f, 0f, 0f,
                        0f, 0f, 0.86f, 0f, 2f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                sat.postConcat(dim)
                filterPaint.colorFilter = ColorMatrixColorFilter(sat)
            }
            IconStyle.ORIGINAL, IconStyle.ICON_PACK -> Unit
        }

        canvas.drawBitmap(layerBitmap, 0f, 0f, filterPaint)
        layerBitmap.recycle()

        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = (target * 0.018f).coerceAtLeast(1f)
            color = Color.argb(42, 255, 255, 255)
        }
        canvas.drawPath(path, rimPaint)
        canvas.restoreToCount(saveCount)
        return out
    }

    fun defaultCornerFor(shape: IconShape): Int = when (shape) {
        IconShape.SQUIRCLE -> 26
        IconShape.CIRCLE -> 50
        IconShape.ROUNDED_SQUARE -> 18
    }

    fun buildShapePath(size: Float, shape: IconShape): Path =
        buildMonarchPath(size, defaultCornerFor(shape))

    /**
     * Continuous Monarch icon geometry:
     * - 50 -> exact Circle
     * - 24..34 -> VoidLauncher / OneUI superellipse Squircle with smooth continuous curvature
     * - 8..23 & 35..49 -> precision rounded rectangle smoothly interpolating curvature
     */
    fun buildMonarchPath(size: Float, cornerPercent: Int): Path {
        val clamped = cornerPercent.coerceIn(8, 50)
        val path = Path()
        when {
            clamped >= 49 -> {
                val r = size / 2f
                path.addCircle(r, r, r, Path.Direction.CW)
            }
            clamped in 24..34 -> {
                val half = size / 2f
                // Interpolate superellipse tension smoothly across Monarch squircle band
                val t = (clamped - 24f) / 10f
                val c = size * (0.045f + t * 0.045f)
                path.moveTo(half, 0f)
                path.cubicTo(size - c, 0f, size, c, size, half)
                path.cubicTo(size, size - c, size - c, size, half, size)
                path.cubicTo(c, size, 0f, size - c, 0f, half)
                path.cubicTo(0f, c, c, 0f, half, 0f)
                path.close()
            }
            else -> {
                val r = size * (clamped / 100f)
                path.addRoundRect(RectF(0f, 0f, size, size), r, r, Path.Direction.CW)
            }
        }
        return path
    }
}
