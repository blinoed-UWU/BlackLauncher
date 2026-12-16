package com.blacklauncher.app.ui

import android.app.WallpaperManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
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
 * VoidLauncher-inspired OLED & Glass Materiality Engine with v4 Atelier granular controls:
 * - Honors customAccentHex (resolvedAccentColor), dockRadiusDp, dockOpacityPercent, cardStrokeAlphaPercent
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

        val content: GradientDrawable = when (prefs.surfaceMaterial) {
            SurfaceMaterial.PURE_VOID_OLED -> GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(UiKit.COLOR_SURFACE)
                val baseStroke = if (accentStroke) {
                    Color.argb(125, Color.red(accent), Color.green(accent), Color.blue(accent))
                } else {
                    UiKit.COLOR_BORDER
                }
                if (strokeW > 0) setStroke(strokeW, scaleAlpha(baseStroke, if (accentStroke) maxOf(strokeFactor, 55) else strokeFactor))
            }
            SurfaceMaterial.SMOKED_GLASS -> GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(Color.argb(166, 12, 14, 21))
                val baseStroke = if (accentStroke) {
                    Color.argb(138, Color.red(accent), Color.green(accent), Color.blue(accent))
                } else {
                    Color.argb(56, 255, 255, 255)
                }
                if (strokeW > 0) setStroke(strokeW, scaleAlpha(baseStroke, if (accentStroke) maxOf(strokeFactor, 55) else strokeFactor))
            }
            SurfaceMaterial.LIQUID_FROSTED_GLASS -> GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.argb(182, 28, 32, 46),
                    Color.argb(148, 11, 13, 20)
                )
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                val baseStroke = if (accentStroke) {
                    Color.argb(156, Color.red(accent), Color.green(accent), Color.blue(accent))
                } else {
                    Color.argb(82, 255, 255, 255)
                }
                if (strokeW > 0) setStroke(strokeW, scaleAlpha(baseStroke, if (accentStroke) maxOf(strokeFactor, 55) else strokeFactor))
            }
        }

        if (!ripple) return content
        val mask = UiKit.roundedBg(Color.WHITE, radiusPx)
        return RippleDrawable(ColorStateList.valueOf(Color.argb(52, 255, 255, 255)), content, mask)
    }

    fun dockBackground(context: Context, prefs: LauncherPrefs, highlighted: Boolean = false): Drawable {
        val radiusPx = UiKit.dp(context, prefs.dockRadiusDp.coerceIn(10, 38).toFloat()).toFloat()
        val accent = prefs.resolvedAccentColor
        val opacityF = prefs.dockOpacityPercent.coerceIn(35, 100) / 100f
        val strokeFactor = prefs.cardStrokeAlphaPercent.coerceIn(0, 100)
        val strokeW = when {
            highlighted -> UiKit.dp(context, 1.8f)
            strokeFactor == 0 -> 0
            else -> UiKit.dp(context, 1f)
        }
        val rawBorder = when {
            highlighted -> accent
            prefs.surfaceMaterial == SurfaceMaterial.LIQUID_FROSTED_GLASS -> Color.argb(88, 255, 255, 255)
            prefs.surfaceMaterial == SurfaceMaterial.SMOKED_GLASS -> Color.argb(56, 255, 255, 255)
            else -> UiKit.COLOR_BORDER
        }
        val borderColor = if (highlighted) rawBorder else scaleAlpha(rawBorder, strokeFactor)

        return when (prefs.surfaceMaterial) {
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
