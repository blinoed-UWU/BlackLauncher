package com.blacklauncher.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import com.blacklauncher.app.autotune.PerfProfile
import com.blacklauncher.app.model.AmbientCanvasStyle
import kotlin.math.abs
import kotlin.math.min

/**
 * Void Spatial OLED Studio — Pure-Canvas, zero-bitmap procedural ambient layer behind Workspace.
 *
 * Modes:
 * - NONE: Pure #000000 OLED void (zero draw calls).
 * - STARDUST_PARALLAX: Deterministic seeded OLED stars shifting horizontally with pageScrollOffset.
 * - DOT_MATRIX: Crisp Swiss precision dot grid with subtle accent intersections.
 * - MONARCH_CONTOURS: Concentric Monarch superellipse squircle hairline contours.
 *
 * Performance & Battery Guarantees:
 * - ZERO idle frame loop: never posts Choreographer/Handler/Animator loops; invalidates ONLY
 *   when [setScrollOffset] or [setStyle] changes visible state (0% idle CPU/battery).
 * - ZERO object allocations inside [onDraw]: all Paint, Path, RectF, and coordinate buffers are
 *   pre-allocated upfront or in [onSizeChanged].
 * - Automatically disabled in [PerfProfile.ULTRA_LIGHT] or [Mode.NONE]; parallax shift freezes
 *   when system Reduced Motion is active.
 */
class AmbientOledCanvasView(context: Context) : View(context) {

    enum class Mode {
        NONE,
        STARDUST_PARALLAX,
        DOT_MATRIX,
        MONARCH_CONTOURS
    }

    private var requestedMode: Mode = Mode.NONE
    private var perfProfile: PerfProfile = PerfProfile.BALANCED
    private var accentColor: Int = UiKit.COLOR_ACCENT
    private var accR: Int = Color.red(UiKit.COLOR_ACCENT)
    private var accG: Int = Color.green(UiKit.COLOR_ACCENT)
    private var accB: Int = Color.blue(UiKit.COLOR_ACCENT)
    private var pageScrollOffset: Float = 0f

    // Pre-allocated deterministic Stardust buffers (0 allocations after init)
    private val starCount = 44
    private val starNormX = FloatArray(starCount)
    private val starNormY = FloatArray(starCount)
    private val starDepth = FloatArray(starCount)
    private val starRadiusPx = FloatArray(starCount)
    private val starBaseAlpha = IntArray(starCount)
    private val starIsAccent = BooleanArray(starCount)

    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    // Pre-allocated Dot Matrix buffers rebuilt only on size change
    private val dotStepPx = UiKit.dp(context, 28f).coerceAtLeast(16).toFloat()
    private var regularDotPoints = FloatArray(0)
    private var regularDotPointCount = 0
    private var accentDotPoints = FloatArray(0)
    private var accentDotPointCount = 0

    private val dotRegularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        strokeCap = Paint.Cap.ROUND
        strokeWidth = UiKit.dp(context, 1.5f).coerceAtLeast(2).toFloat()
        color = Color.argb(30, 228, 228, 234)
    }

    private val dotAccentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        strokeCap = Paint.Cap.ROUND
        strokeWidth = UiKit.dp(context, 2.1f).coerceAtLeast(2).toFloat()
    }

    // Pre-allocated Monarch Contours (4 concentric superellipse squircles)
    private val ringCount = 4
    private val ringPaths = Array(ringCount) { Path() }
    private val ringDepths = floatArrayOf(1.0f, 0.72f, 0.46f, 0.24f)
    private val ringAlphas = intArrayOf(46, 32, 21, 13)
    private val ringTempRect = RectF()

    private val contourPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = UiKit.dp(context, 1.05f).coerceAtLeast(1).toFloat()
    }

    private val maxStarParallaxPx = UiKit.dp(context, 54f).toFloat()
    private val maxDotParallaxPx = UiKit.dp(context, 14f).toFloat()
    private val maxContourParallaxPx = UiKit.dp(context, 26f).toFloat()

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        seedDeterministicStars()
        refreshAccentPaints()
    }

    private fun seedDeterministicStars() {
        val dp1 = UiKit.dp(context, 1f).coerceAtLeast(1).toFloat()
        var state = 0x564F494453544152L // Deterministic "VOIDSTAR" seed
        fun nextFloat(): Float {
            state = state * 6364136223846793005L + 1442695040888963407L
            val bits = ((state ushr 40) and 0xFFFFFFL).toInt()
            return bits / 16777216f
        }

        for (i in 0 until starCount) {
            starNormX[i] = nextFloat()
            starNormY[i] = 0.04f + nextFloat() * 0.90f
            val depth = 0.28f + nextFloat() * 0.72f
            starDepth[i] = depth
            starRadiusPx[i] = dp1 * (0.65f + depth * 0.95f)
            val isAcc = (i % 5 == 0)
            starIsAccent[i] = isAcc
            starBaseAlpha[i] = if (isAcc) {
                (44 + (depth * 52f).toInt()).coerceIn(36, 98)
            } else {
                (22 + (depth * 46f).toInt()).coerceIn(18, 72)
            }
        }
    }

    private fun effectiveMode(): Mode {
        if (perfProfile == PerfProfile.ULTRA_LIGHT) return Mode.NONE
        return requestedMode
    }

    fun setStyle(mode: Mode, accent: Int, profile: PerfProfile) {
        val prevEffective = effectiveMode()
        val accentChanged = accentColor != accent
        requestedMode = mode
        perfProfile = profile
        if (accentChanged) {
            accentColor = accent
            accR = Color.red(accent)
            accG = Color.green(accent)
            accB = Color.blue(accent)
            refreshAccentPaints()
        }
        val nextEffective = effectiveMode()
        if (prevEffective != nextEffective || (accentChanged && nextEffective != Mode.NONE)) {
            if (width > 0 && height > 0 && nextEffective != Mode.NONE) {
                rebuildGeometry(width, height)
            }
            invalidate()
        }
    }

    fun setStyle(style: AmbientCanvasStyle, accent: Int, profile: PerfProfile) {
        val mapped = when (style) {
            AmbientCanvasStyle.NONE -> Mode.NONE
            AmbientCanvasStyle.STARDUST_PARALLAX -> Mode.STARDUST_PARALLAX
            AmbientCanvasStyle.DOT_MATRIX -> Mode.DOT_MATRIX
            AmbientCanvasStyle.MONARCH_CONTOURS -> Mode.MONARCH_CONTOURS
        }
        setStyle(mapped, accent, profile)
    }

    fun setStyleByName(modeName: String, accent: Int, profile: PerfProfile) {
        val parsed = when (modeName) {
            "STARDUST_PARALLAX" -> Mode.STARDUST_PARALLAX
            "DOT_MATRIX" -> Mode.DOT_MATRIX
            "MONARCH_CONTOURS" -> Mode.MONARCH_CONTOURS
            else -> Mode.NONE
        }
        setStyle(parsed, accent, profile)
    }

    /**
     * Updates normalized workspace horizontal scroll progress (e.g. position + positionOffset).
     * Never invalidates when disabled, ULTRA_LIGHT, or Reduced Motion.
     */
    fun setScrollOffset(offset: Float) {
        if (effectiveMode() == Mode.NONE) {
            pageScrollOffset = offset
            return
        }
        if (WindowAnimationController.isReducedMotion(context)) {
            if (pageScrollOffset != 0f) {
                pageScrollOffset = 0f
                invalidate()
            }
            return
        }
        if (abs(offset - pageScrollOffset) >= 0.002f) {
            pageScrollOffset = offset
            invalidate()
        }
    }

    private fun refreshAccentPaints() {
        dotAccentPaint.color = Color.argb(64, accR, accG, accB)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && effectiveMode() != Mode.NONE) {
            rebuildGeometry(w, h)
        }
    }

    private fun rebuildGeometry(w: Int, h: Int) {
        rebuildDotMatrixBuffers(w, h)
        rebuildMonarchContours(w.toFloat(), h.toFloat())
    }

    private fun rebuildDotMatrixBuffers(w: Int, h: Int) {
        val step = dotStepPx
        val cols = (w / step).toInt() + 4
        val rows = (h / step).toInt() + 2
        val maxPoints = (cols * rows).coerceAtLeast(1)
        if (regularDotPoints.size < maxPoints * 2) {
            regularDotPoints = FloatArray(maxPoints * 2)
        }
        if (accentDotPoints.size < (maxPoints / 4 + 8) * 2) {
            accentDotPoints = FloatArray((maxPoints / 4 + 8) * 2)
        }
        var regIdx = 0
        var accIdx = 0
        val startX = -step
        val startY = step * 0.75f
        for (r in 0 until rows) {
            val y = startY + r * step
            if (y > h) break
            for (c in 0 until cols) {
                val x = startX + c * step
                if (x > w + step) break
                if ((r + 1) % 4 == 0 && (c + 1) % 4 == 0 && accIdx + 1 < accentDotPoints.size) {
                    accentDotPoints[accIdx++] = x
                    accentDotPoints[accIdx++] = y
                } else if (regIdx + 1 < regularDotPoints.size) {
                    regularDotPoints[regIdx++] = x
                    regularDotPoints[regIdx++] = y
                }
            }
        }
        regularDotPointCount = regIdx
        accentDotPointCount = accIdx
    }

    private fun rebuildMonarchContours(w: Float, h: Float) {
        val cx = w * 0.5f
        val cy = h * 0.44f
        val baseSize = min(w, h) * 0.36f
        val stepSize = min(w, h) * 0.21f
        for (i in 0 until ringCount) {
            val size = baseSize + i * stepSize
            val half = size * 0.5f
            val c = size * 0.072f // Monarch superellipse G2 curvature tension
            val left = cx - half
            val top = cy - half
            val right = cx + half
            val bottom = cy + half
            ringTempRect.set(left, top, right, bottom)
            val p = ringPaths[i]
            p.reset()
            p.moveTo(cx, top)
            p.cubicTo(right - c, top, right, top + c, right, cy)
            p.cubicTo(right, bottom - c, right - c, bottom, cx, bottom)
            p.cubicTo(left + c, bottom, left, bottom - c, left, cy)
            p.cubicTo(left, top + c, left + c, top, cx, top)
            p.close()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val mode = effectiveMode()
        if (mode == Mode.NONE) return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 2f || h <= 2f) return

        val motionOffset = if (WindowAnimationController.isReducedMotion(context)) 0f else pageScrollOffset

        when (mode) {
            Mode.NONE -> Unit

            Mode.STARDUST_PARALLAX -> {
                val shiftBase = motionOffset * maxStarParallaxPx
                for (i in 0 until starCount) {
                    val rawX = starNormX[i] * w - shiftBase * starDepth[i]
                    val wrappedX = ((rawX % w) + w) % w
                    val y = starNormY[i] * h
                    val alpha = starBaseAlpha[i]
                    if (starIsAccent[i]) {
                        starPaint.color = Color.argb(alpha, accR, accG, accB)
                    } else {
                        starPaint.color = Color.argb(alpha, 236, 238, 246)
                    }
                    canvas.drawCircle(wrappedX, y, starRadiusPx[i], starPaint)
                }
            }

            Mode.DOT_MATRIX -> {
                if (regularDotPointCount == 0 && accentDotPointCount == 0) {
                    rebuildDotMatrixBuffers(width, height)
                }
                val dx = -((motionOffset * maxDotParallaxPx) % dotStepPx)
                val save = canvas.save()
                canvas.translate(dx, 0f)
                if (regularDotPointCount > 0) {
                    canvas.drawPoints(regularDotPoints, 0, regularDotPointCount, dotRegularPaint)
                }
                if (accentDotPointCount > 0) {
                    canvas.drawPoints(accentDotPoints, 0, accentDotPointCount, dotAccentPaint)
                }
                canvas.restoreToCount(save)
            }

            Mode.MONARCH_CONTOURS -> {
                if (ringPaths[0].isEmpty) {
                    rebuildMonarchContours(w, h)
                }
                val baseShift = -motionOffset * maxContourParallaxPx
                for (i in 0 until ringCount) {
                    contourPaint.color = Color.argb(ringAlphas[i], accR, accG, accB)
                    val dx = baseShift * ringDepths[i]
                    val save = canvas.save()
                    canvas.translate(dx, 0f)
                    canvas.drawPath(ringPaths[i], contourPaint)
                    canvas.restoreToCount(save)
                }
            }
        }
    }
}
