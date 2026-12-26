package com.blacklauncher.app.ui

import android.app.WallpaperManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.IBinder
import android.view.View
import com.blacklauncher.app.autotune.PerfProfile
import com.blacklauncher.app.autotune.TuningConfig
import com.blacklauncher.app.model.LauncherPrefs
import com.blacklauncher.app.model.SurfaceMaterial

/**
 * VoidLauncher-inspired OLED & Glass Materiality Engine with v5 Specular Top-Rim Sheen:
 * - Honors customAccentHex (resolvedAccentColor), dockRadiusDp, dockOpacityPercent, cardStrokeAlphaPercent
 * - Delicate 1dp top-edge specular sheen gradient on SMOKED_GLASS and LIQUID_FROSTED_GLASS (pure Canvas, 0 shader jank)
 * - Hardware Android 12+ RenderEffect blur automatically bypassed in ULTRA_LIGHT profile
 */
object GlassStyleHelper {

    private fun scaleAlpha(color: Int, percent: Int): Int {
        val f = percent.coerceIn(0, 100) / 100f
        val a = (Color.alpha(color) * f).toInt().coerceIn(0, 255)
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }

    fun surfaceBackground(
        context: Context,
        prefs: LauncherPrefs,
        radiusDp: Float = 16f,
        accentStroke: Boolean = false,
        ripple: Boolean = true,
        accentOverride: Int? = null
    ): Drawable {
        val radiusPx = UiKit.dp(context, radiusDp).toFloat()
        val accent = accentOverride ?: prefs.resolvedAccentColor
        val strokeFactor = prefs.cardStrokeAlphaPercent.coerceIn(0, 100)
        val strokeW = if (strokeFactor == 0 && !accentStroke) 0 else UiKit.dp(context, 1f)

        val baseDrawable: GradientDrawable = when (prefs.surfaceMaterial) {
            SurfaceMaterial.PURE_VOID_OLED -> GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(UiKit.COLOR_SURFACE)
                val baseStroke = if (accentStroke) {
                    Color.argb(122, Color.red(accent), Color.green(accent), Color.blue(accent))
                } else {
                    UiKit.COLOR_BORDER
                }
                if (strokeW > 0) setStroke(strokeW, scaleAlpha(baseStroke, if (accentStroke) maxOf(strokeFactor, 60) else strokeFactor))
            }
            SurfaceMaterial.SMOKED_GLASS -> GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(Color.argb(170, 11, 13, 19))
                val baseStroke = if (accentStroke) {
                    Color.argb(138, Color.red(accent), Color.green(accent), Color.blue(accent))
                } else {
                    Color.argb(38, 255, 255, 255)
                }
                if (strokeW > 0) setStroke(strokeW, scaleAlpha(baseStroke, if (accentStroke) maxOf(strokeFactor, 60) else strokeFactor))
            }
            SurfaceMaterial.LIQUID_FROSTED_GLASS -> GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.argb(188, 26, 30, 44),
                    Color.argb(152, 10, 12, 18)
                )
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                val baseStroke = if (accentStroke) {
                    Color.argb(156, Color.red(accent), Color.green(accent), Color.blue(accent))
                } else {
                    Color.argb(68, 255, 255, 255)
                }
                if (strokeW > 0) setStroke(strokeW, scaleAlpha(baseStroke, if (accentStroke) maxOf(strokeFactor, 60) else strokeFactor))
            }
        }

        val content: Drawable = wrapWithSpecularRimIfGlass(
            context = context,
            base = baseDrawable,
            material = prefs.surfaceMaterial,
            radiusPx = radiusPx,
            strokeFactor = strokeFactor
        )

        if (!ripple) return content
        val mask = UiKit.roundedBg(Color.WHITE, radiusPx)
        return RippleDrawable(ColorStateList.valueOf(Color.argb(52, 255, 255, 255)), content, mask)
    }

    fun bentoCardBackground(
        context: Context,
        prefs: LauncherPrefs,
        accentStroke: Boolean = false,
        ripple: Boolean = true
    ): Drawable {
        // Monarch G2 Adaptive Corner Locking: locks multi-span Bento cards to a refined 20dp radius
        val radiusDp = if (prefs.monarchAdaptiveCardLock) {
            20f
        } else {
            (prefs.iconCornerPercent * 0.62f).coerceIn(10f, 28f)
        }
        return surfaceBackground(
            context = context,
            prefs = prefs,
            radiusDp = radiusDp,
            accentStroke = accentStroke,
            ripple = ripple
        )
    }

    fun dockBackground(context: Context, prefs: LauncherPrefs, highlighted: Boolean = false): Drawable {
        val radiusPx = UiKit.dp(context, prefs.dockRadiusDp.coerceIn(10, 38).toFloat()).toFloat()
        val accent = prefs.resolvedAccentColor
        val opacityF = prefs.dockOpacityPercent.coerceIn(35, 100) / 100f
        val strokeFactor = prefs.cardStrokeAlphaPercent.coerceIn(0, 100)
        val strokeW = when {
            highlighted -> UiKit.dp(context, 1.8f)
            strokeFactor == 0 && !prefs.dockAccentTint -> 0
            else -> UiKit.dp(context, 1f)
        }
        val rawBorder = when {
            highlighted -> accent
            prefs.dockAccentTint -> Color.argb(
                if (prefs.surfaceMaterial == SurfaceMaterial.LIQUID_FROSTED_GLASS) 118 else 88,
                Color.red(accent),
                Color.green(accent),
                Color.blue(accent)
            )
            prefs.surfaceMaterial == SurfaceMaterial.LIQUID_FROSTED_GLASS -> Color.argb(88, 255, 255, 255)
            prefs.surfaceMaterial == SurfaceMaterial.SMOKED_GLASS -> Color.argb(56, 255, 255, 255)
            else -> UiKit.COLOR_BORDER
        }
        val effectiveFactor = if (prefs.dockAccentTint) maxOf(strokeFactor, 60) else strokeFactor
        val borderColor = if (highlighted) rawBorder else scaleAlpha(rawBorder, effectiveFactor)

        val base: Drawable = when (prefs.surfaceMaterial) {
            SurfaceMaterial.PURE_VOID_OLED -> UiKit.roundedBg(
                Color.argb((245 * opacityF).toInt().coerceIn(80, 255), 12, 12, 16),
                radiusPx,
                borderColor,
                strokeW
            )
            SurfaceMaterial.SMOKED_GLASS -> UiKit.roundedBg(
                Color.argb((192 * opacityF).toInt().coerceIn(72, 235), 10, 12, 18),
                radiusPx,
                borderColor,
                strokeW
            )
            SurfaceMaterial.LIQUID_FROSTED_GLASS -> GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.argb((204 * opacityF).toInt().coerceIn(78, 235), 30, 34, 48),
                    Color.argb((170 * opacityF).toInt().coerceIn(66, 215), 12, 14, 22)
                )
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                if (strokeW > 0) setStroke(strokeW, borderColor)
            }
        }

        return wrapWithSpecularRimIfGlass(
            context = context,
            base = base,
            material = prefs.surfaceMaterial,
            radiusPx = radiusPx,
            strokeFactor = if (highlighted) maxOf(strokeFactor, 75) else strokeFactor
        )
    }

    private fun wrapWithSpecularRimIfGlass(
        context: Context,
        base: Drawable,
        material: SurfaceMaterial,
        radiusPx: Float,
        strokeFactor: Int
    ): Drawable {
        val rawPeak = when (material) {
            SurfaceMaterial.PURE_VOID_OLED -> 28
            SurfaceMaterial.SMOKED_GLASS -> 78
            SurfaceMaterial.LIQUID_FROSTED_GLASS -> 132
        }
        val scaledPeak = ((rawPeak * strokeFactor.coerceIn(0, 100)) / 100).coerceIn(0, 255)
        if (scaledPeak < 10) return base
        val rimHeightPx = UiKit.dp(context, 1f).coerceAtLeast(1).toFloat()
        return SpecularTopRimDrawable(base, radiusPx, scaledPeak, rimHeightPx)
    }

    fun drawerBackdropColor(prefs: LauncherPrefs): Int = when (prefs.surfaceMaterial) {
        SurfaceMaterial.PURE_VOID_OLED -> Color.argb(248, 0, 0, 0)
        SurfaceMaterial.SMOKED_GLASS -> Color.argb(214, 7, 8, 13)
        SurfaceMaterial.LIQUID_FROSTED_GLASS -> Color.argb(192, 9, 11, 18)
    }

    fun applyBackdropBlur(
        targetView: View,
        prefs: LauncherPrefs,
        tuning: TuningConfig,
        strengthFraction: Float
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val allowBlur = prefs.surfaceMaterial == SurfaceMaterial.LIQUID_FROSTED_GLASS &&
            tuning.profile != PerfProfile.ULTRA_LIGHT &&
            prefs.glassBlurRadius > 0
        val f = strengthFraction.coerceIn(0f, 1f)
        if (!allowBlur || f <= 0.03f) {
            targetView.setRenderEffect(null)
            return
        }
        val radius = (prefs.glassBlurRadius * f).coerceIn(1f, 42f)
        targetView.setRenderEffect(
            RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
        )
    }

    /**
     * Pure Canvas 1dp top-edge specular sheen gradient layered cleanly over glass drawables.
     * Pre-builds the LinearGradient strictly inside onBoundsChange -> 0 allocations in draw().
     */
    private class SpecularTopRimDrawable(
        private val base: Drawable,
        private val radiusPx: Float,
        private val peakAlpha: Int,
        private val rimThicknessPx: Float
    ) : Drawable() {

        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = rimThicknessPx
            strokeCap = Paint.Cap.ROUND
        }

        private var lineStartX = 0f
        private var lineEndX = 0f
        private var lineY = 0f
        private var hasLine = false

        override fun onBoundsChange(bounds: Rect) {
            super.onBoundsChange(bounds)
            base.bounds = bounds
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            if (w <= 4f || h <= 4f) {
                hasLine = false
                return
            }
            val inset = (radiusPx * 0.62f).coerceAtMost(w * 0.28f)
            lineStartX = bounds.left + inset
            lineEndX = bounds.right - inset
            lineY = bounds.top + rimThicknessPx * 0.9f
            hasLine = lineEndX > lineStartX + 2f
            if (hasLine) {
                val midAlpha = (peakAlpha * 0.68f).toInt().coerceIn(0, 255)
                rimPaint.shader = LinearGradient(
                    lineStartX,
                    lineY,
                    lineEndX,
                    lineY,
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.argb(midAlpha, 255, 255, 255),
                        Color.argb(peakAlpha, 255, 255, 255),
                        Color.argb(midAlpha, 255, 255, 255),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.22f, 0.5f, 0.78f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
        }

        override fun draw(canvas: Canvas) {
            base.draw(canvas)
            if (hasLine) {
                canvas.drawLine(lineStartX, lineY, lineEndX, lineY, rimPaint)
            }
        }

        override fun setAlpha(alpha: Int) {
            base.alpha = alpha
            rimPaint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            base.colorFilter = colorFilter
            rimPaint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}

class WallpaperDepthController(context: Context) {
    private val wm: WallpaperManager? = runCatching {
        WallpaperManager.getInstance(context.applicationContext)
    }.getOrNull()

    private val zoomMethod by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                WallpaperManager::class.java.getMethod(
                    "setWallpaperZoomOut",
                    IBinder::class.java,
                    Float::class.javaPrimitiveType
                )
            }.getOrNull()
        } else {
            null
        }
    }

    fun updatePageParallax(
        windowToken: IBinder?,
        position: Int,
        positionOffset: Float,
        pageCount: Int,
        enabled: Boolean
    ) {
        val manager = wm ?: return
        if (!enabled || windowToken == null) return
        val steps = (pageCount - 1).coerceAtLeast(1)
        val xOffset = ((position + positionOffset) / steps.toFloat()).coerceIn(0f, 1f)
        runCatching {
            manager.setWallpaperOffsetSteps(1f / steps.toFloat(), 1f)
            manager.setWallpaperOffsets(windowToken, xOffset, 0.5f)
        }
    }

    fun setWallpaperZoom(windowToken: IBinder?, zoomFraction: Float, enabled: Boolean) {
        val manager = wm ?: return
        val method = zoomMethod ?: return
        if (!enabled || windowToken == null) return
        runCatching {
            method.invoke(manager, windowToken, zoomFraction.coerceIn(0f, 1f))
        }
    }
}
