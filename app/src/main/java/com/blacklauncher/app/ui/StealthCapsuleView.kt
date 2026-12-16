package com.blacklauncher.app.ui

import android.app.ActivityManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import com.blacklauncher.app.R

/**
 * Original Black Launcher feature: Stealth HUD & Quick Toolbox Capsule.
 * Uses crisp monochrome vector icons tinted to the active OLED AccentTheme
 * so every chip stays cohesive and compact without clipping on narrow screens.
 */
class StealthCapsuleView(context: Context) : HorizontalScrollView(context) {

    var onBoostRam: (() -> Unit)? = null
    var onToggleTorch: (() -> Unit)? = null
    var onOpenWifiPanel: (() -> Unit)? = null
    var onToggleZen: (() -> Unit)? = null

    private val ramChip: TextView
    private val torchChip: TextView
    private val wifiChip: TextView
    private val zenChip: TextView

    init {
        isHorizontalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        ramChip = makeChip("ОЗУ", R.drawable.ic_bolt) { onBoostRam?.invoke() }
        torchChip = makeChip("Фонарик", R.drawable.ic_flashlight) { onToggleTorch?.invoke() }
        wifiChip = makeChip("Сеть", R.drawable.ic_wifi) { onOpenWifiPanel?.invoke() }
        zenChip = makeChip("Дзен", R.drawable.ic_zen) { onToggleZen?.invoke() }

        row.addView(ramChip)
        row.addView(torchChip)
        row.addView(wifiChip)
        row.addView(zenChip)
        addView(row)
    }

    fun refresh(
        accentColor: Int,
        isTorchOn: Boolean,
        isZenActive: Boolean,
        prefs: com.blacklauncher.app.model.LauncherPrefs? = null
    ) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(mi)
        val availGb = mi.availMem / (1024.0 * 1024.0 * 1024.0)
        ramChip.text = String.format("%.1f ГБ", availGb)

        styleChip(ramChip, R.drawable.ic_bolt, active = false, accentColor = accentColor, prefs = prefs)
        torchChip.text = if (isTorchOn) "Вкл" else "Фонарик"
        styleChip(torchChip, R.drawable.ic_flashlight, active = isTorchOn, accentColor = accentColor, prefs = prefs)
        styleChip(wifiChip, R.drawable.ic_wifi, active = false, accentColor = accentColor, prefs = prefs)
        zenChip.text = "Дзен"
        styleChip(zenChip, R.drawable.ic_zen, active = isZenActive, accentColor = accentColor, prefs = prefs)
    }

    private fun makeChip(label: String, iconRes: Int, onClick: () -> Unit): TextView = TextView(context).apply {
        text = label
        textSize = 12f
        gravity = Gravity.CENTER_VERTICAL
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        compoundDrawablePadding = UiKit.dp(context, 5f)
        val ph = UiKit.dp(context, 10f)
        val pv = UiKit.dp(context, 7f)
        setPadding(ph, pv, ph, pv)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            marginEnd = UiKit.dp(context, 7f)
        }
        setTintedStartIcon(this, iconRes, UiKit.COLOR_TEXT_SECONDARY)
        setOnClickListener { onClick() }
    }

    private fun styleChip(
        chip: TextView,
        iconRes: Int,
        active: Boolean,
        accentColor: Int,
        prefs: com.blacklauncher.app.model.LauncherPrefs?
    ) {
        if (active) {
            chip.setTextColor(UiKit.COLOR_OLED_BLACK)
            setTintedStartIcon(chip, iconRes, UiKit.COLOR_OLED_BLACK)
            chip.background = UiKit.rippleRounded(
                accentColor,
                UiKit.dp(context, 16f).toFloat(),
                accentColor,
                UiKit.dp(context, 1f)
            )
        } else {
            chip.setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            setTintedStartIcon(chip, iconRes, accentColor)
            chip.background = if (prefs != null) {
                GlassStyleHelper.surfaceBackground(context, prefs, radiusDp = 16f, accentStroke = false, ripple = true)
            } else {
                UiKit.rippleRounded(
                    UiKit.COLOR_SURFACE,
                    UiKit.dp(context, 16f).toFloat(),
                    Color.argb(180, 38, 38, 50),
                    UiKit.dp(context, 1f)
                )
            }
        }
    }

    private fun setTintedStartIcon(tv: TextView, resId: Int, tint: Int) {
        val d = ContextCompat.getDrawable(context, resId)?.mutate() ?: return
        DrawableCompat.setTint(d, tint)
        val s = UiKit.dp(context, 13.5f)
        d.setBounds(0, 0, s, s)
        tv.setCompoundDrawablesRelative(d, null, null, null)
    }
}
