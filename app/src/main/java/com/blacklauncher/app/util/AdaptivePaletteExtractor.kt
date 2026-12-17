package com.blacklauncher.app.util

import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import com.blacklauncher.app.model.AccentTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure offline on-device wallpaper accent extractor & OLED contrast booster.
 *
 * Uses [WallpaperManager.getWallpaperColors] on API 27+ (no storage permissions required)
 * and pure-Kotlin sRGB/HSV luminance math so contrast boosting is 100% JVM unit-testable.
 */
object AdaptivePaletteExtractor {

    const val MIN_OLED_CONTRAST_RATIO = 4.5
    private const val FALLBACK_SILVER = 0xFFE4E4E7.toInt()

    /**
     * Extracts an OLED-high-contrast accent color from the current system wallpaper.
     * Returns null on API 26, when wallpaper colors are unavailable, or if restricted by OEM policy.
     */
    fun extractOledAccent(context: Context): Int? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return null
        val colors = runCatching {
            val wm = WallpaperManager.getInstance(context.applicationContext)
            wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
        }.getOrNull() ?: return null

        val candidates = ArrayList<Int>(3)
        colors.primaryColor?.toArgb()?.let { candidates.add(it) }
        colors.secondaryColor?.toArgb()?.let { candidates.add(it) }
        colors.tertiaryColor?.toArgb()?.let { candidates.add(it) }

        val chosen = selectBestCandidate(candidates) ?: return null
        return boostForOledContrast(chosen)
    }

    /**
     * Extracts an OLED-safe wallpaper accent or returns [fallback] boosted for OLED contrast.
     */
    fun extractOledAccentOrDefault(
        context: Context,
        fallback: Int = AccentTheme.SILVER.colorInt
    ): Int = extractOledAccent(context) ?: boostForOledContrast(fallback)

    /**
     * Selects the most expressive non-muddy accent candidate from wallpaper palette colors
     * (prefers chromatic hues over near-black or near-gray backgrounds).
     */
    fun selectBestCandidate(candidates: List<Int>): Int? {
        if (candidates.isEmpty()) return null
        var best = candidates.first()
        var bestScore = Float.NEGATIVE_INFINITY
        for ((index, argb) in candidates.withIndex()) {
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            val hsv = rgbToHsv(r, g, b)
            val sat = hsv[1]
            val value = hsv[2]
            // Prefer chromatic colors that are not pitch black; slight priority to primary
            val chromaWeight = sat * (0.4f + 0.6f * value)
            val priorityBonus = if (index == 0) 0.05f else 0f
            val score = chromaWeight + priorityBonus
            if (score > bestScore) {
                bestScore = score
                best = argb
            }
        }
        return best
    }

    /**
     * Adjusts HSV saturation/value so the resulting opaque ARGB color achieves at least
     * [minContrast]:1 WCAG relative luminance contrast against pure OLED `#000000` black.
     *
     * Pure Kotlin math (zero Android framework dependency).
     */
    fun boostForOledContrast(
        colorInt: Int,
        minContrast: Double = MIN_OLED_CONTRAST_RATIO
    ): Int {
        val opaque = (colorInt and 0x00FFFFFF) or 0xFF000000.toInt()
        val target = minContrast.coerceIn(1.0, 20.0)
        if (contrastRatioAgainstBlack(opaque) >= target) {
            return opaque
        }

        val r = (opaque ushr 16) and 0xFF
        val g = (opaque ushr 8) and 0xFF
        val b = opaque and 0xFF
        val hsv = rgbToHsv(r, g, b)
        val hue = hsv[0]
        val origSat = hsv[1]
        val origVal = hsv[2]
        val safeTarget = (target + 0.15).coerceAtMost(20.5)

        // Near-achromatic / black / dark gray -> lift to sleek titanium silver neutral
        if (origSat < 0.08f) {
            var lo = max(origVal, 0.78f)
            var hi = 1.0f
            if (contrastRatioAgainstBlack(hsvToArgb(0f, 0f, lo)) >= safeTarget) {
                return hsvToArgb(0f, 0f, lo)
            }
            repeat(14) {
                val mid = (lo + hi) * 0.5f
                if (contrastRatioAgainstBlack(hsvToArgb(0f, 0f, mid)) >= safeTarget) {
                    hi = mid
                } else {
                    lo = mid
                }
            }
            val result = hsvToArgb(0f, 0f, hi)
            return if (contrastRatioAgainstBlack(result) >= target) result else FALLBACK_SILVER
        }

        // Chromatic hue: gently enliven muted colors so accents stay crisp on pure black
        val boostedSat = origSat.coerceIn(0.32f, 0.88f)

        // Step 1: raise Value (V) up to 1.0 while keeping boosted saturation
        val atMaxVal = hsvToArgb(hue, boostedSat, 1.0f)
        if (contrastRatioAgainstBlack(atMaxVal) >= safeTarget) {
            var lo = max(origVal, 0.45f)
            var hi = 1.0f
            if (contrastRatioAgainstBlack(hsvToArgb(hue, boostedSat, lo)) >= safeTarget) {
                return hsvToArgb(hue, boostedSat, lo)
            }
            repeat(14) {
                val mid = (lo + hi) * 0.5f
                if (contrastRatioAgainstBlack(hsvToArgb(hue, boostedSat, mid)) >= safeTarget) {
                    hi = mid
                } else {
                    lo = mid
                }
            }
            val result = hsvToArgb(hue, boostedSat, hi)
            if (contrastRatioAgainstBlack(result) >= target) return result
        }

        // Step 2: for deep blue/violet hues where V=1.0 still has low luminance,
        // keep V=1.0 and relax saturation to the highest chromatic value meeting contrast.
        var loSat = 0f
        var hiSat = boostedSat
        repeat(14) {
            val mid = (loSat + hiSat) * 0.5f
            if (contrastRatioAgainstBlack(hsvToArgb(hue, mid, 1.0f)) >= safeTarget) {
                loSat = mid
            } else {
                hiSat = mid
            }
        }
        val finalColor = hsvToArgb(hue, loSat, 1.0f)
        return if (contrastRatioAgainstBlack(finalColor) >= target) finalColor else FALLBACK_SILVER
    }

    /**
     * WCAG 2.x relative luminance in `[0.0, 1.0]`.
     */
    fun relativeLuminance(colorInt: Int): Double {
        val r = linearizeChannel(((colorInt ushr 16) and 0xFF) / 255.0)
        val g = linearizeChannel(((colorInt ushr 8) and 0xFF) / 255.0)
        val b = linearizeChannel((colorInt and 0xFF) / 255.0)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /**
     * WCAG 2.x contrast ratio against pure OLED `#000000` black (`[1.0, 21.0]`).
     */
    fun contrastRatioAgainstBlack(colorInt: Int): Double =
        (relativeLuminance(colorInt) + 0.05) / 0.05

    /**
     * Formats an ARGB integer as `#RRGGBB` uppercase hex.
     */
    fun toHex(colorInt: Int): String =
        "#%06X".format(Locale.ROOT, colorInt and 0x00FFFFFF)

    /**
     * Converts sRGB `(0..255)` to integer HSL `[hueDeg (0..359), satPct (0..100), lightPct (0..100)]`.
     */
    fun rgbToHsl(r: Int, g: Int, b: Int): IntArray {
        val rf = r.coerceIn(0, 255) / 255f
        val gf = g.coerceIn(0, 255) / 255f
        val bf = b.coerceIn(0, 255) / 255f
        val maxC = max(rf, max(gf, bf))
        val minC = min(rf, min(gf, bf))
        val delta = maxC - minC
        val l = (maxC + minC) * 0.5f

        val s = if (delta == 0f) {
            0f
        } else {
            delta / (1f - abs(2f * l - 1f))
        }

        val h = when {
            delta == 0f -> 0f
            maxC == rf -> 60f * (((gf - bf) / delta) % 6f)
            maxC == gf -> 60f * (((bf - rf) / delta) + 2f)
            else -> 60f * (((rf - gf) / delta) + 4f)
        }
        val hNorm = (((h % 360f) + 360f) % 360f).roundToInt() % 360
        return intArrayOf(
            hNorm,
            (s * 100f).roundToInt().coerceIn(0, 100),
            (l * 100f).roundToInt().coerceIn(0, 100)
        )
    }

    internal fun rgbToHsv(r: Int, g: Int, b: Int): FloatArray {
        val rf = r.coerceIn(0, 255) / 255f
        val gf = g.coerceIn(0, 255) / 255f
        val bf = b.coerceIn(0, 255) / 255f
        val maxC = max(rf, max(gf, bf))
        val minC = min(rf, min(gf, bf))
        val delta = maxC - minC

        val rawH = when {
            delta == 0f -> 0f
            maxC == rf -> 60f * (((gf - bf) / delta) % 6f)
            maxC == gf -> 60f * (((bf - rf) / delta) + 2f)
            else -> 60f * (((rf - gf) / delta) + 4f)
        }
        val h = ((rawH % 360f) + 360f) % 360f
        val s = if (maxC == 0f) 0f else delta / maxC
        return floatArrayOf(h, s, maxC)
    }

    internal fun hsvToArgb(h: Float, s: Float, v: Float): Int {
        val hNorm = ((h % 360f) + 360f) % 360f
        val sClamped = s.coerceIn(0f, 1f)
        val vClamped = v.coerceIn(0f, 1f)
        val c = vClamped * sClamped
        val x = c * (1f - abs((hNorm / 60f) % 2f - 1f))
        val m = vClamped - c
        val (r1, g1, b1) = when {
            hNorm < 60f -> Triple(c, x, 0f)
            hNorm < 120f -> Triple(x, c, 0f)
            hNorm < 180f -> Triple(0f, c, x)
            hNorm < 240f -> Triple(0f, x, c)
            hNorm < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF000000L or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()).toInt()
    }

    private fun linearizeChannel(channel: Double): Double =
        if (channel <= 0.04045) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)
}
