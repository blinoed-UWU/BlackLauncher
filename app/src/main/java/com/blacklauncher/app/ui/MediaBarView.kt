package com.blacklauncher.app.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.blacklauncher.app.services.MediaSnapshot

class MediaBarView(context: Context) : LinearLayout(context) {

    var onOpenPlayer: (() -> Unit)? = null
    var onPrev: (() -> Unit)? = null
    var onTogglePlay: (() -> Unit)? = null
    var onNext: (() -> Unit)? = null

    private val titleView: TextView
    private val artistView: TextView
    private val prevBtn: TextView
    private val playBtn: TextView
    private val nextBtn: TextView

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        visibility = View.GONE
        val ph = UiKit.dp(context, 12f)
        val pv = UiKit.dp(context, 10f)
        setPadding(ph, pv, ph, pv)
        background = UiKit.roundedBg(
            UiKit.COLOR_SURFACE,
            UiKit.dp(context, 16f).toFloat(),
            UiKit.COLOR_BORDER,
            UiKit.dp(context, 1f)
        )

        val textCol = LinearLayout(context).apply {
            orientation = VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiKit.dp(context, 8f)
            }
            setOnClickListener { onOpenPlayer?.invoke() }
        }
        titleView = TextView(context).apply {
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        artistView = TextView(context).apply {
            textSize = 11.5f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        textCol.addView(titleView)
        textCol.addView(artistView)

        prevBtn = makeCtrl("⏮") { onPrev?.invoke() }
        playBtn = makeCtrl("▶") { onTogglePlay?.invoke() }
        nextBtn = makeCtrl("⏭") { onNext?.invoke() }

        addView(textCol)
        addView(prevBtn)
        addView(playBtn)
        addView(nextBtn)
    }

    fun bind(snapshot: MediaSnapshot?, visiblePref: Boolean, accentColor: Int) {
        if (!visiblePref || snapshot == null) {
            visibility = View.GONE
            return
        }
        visibility = View.VISIBLE
        titleView.text = "♫ ${snapshot.title}"
        artistView.text = snapshot.artist.ifBlank { "Сейчас играет" }
        playBtn.text = if (snapshot.isPlaying) "⏸" else "▶"
        playBtn.setTextColor(accentColor)
        background = UiKit.roundedBg(
            UiKit.COLOR_SURFACE,
            UiKit.dp(context, 16f).toFloat(),
            Color.argb(95, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
            UiKit.dp(context, 1f)
        )
    }

    private fun makeCtrl(symbol: String, onClick: () -> Unit): TextView = TextView(context).apply {
        text = symbol
        textSize = 15f
        gravity = Gravity.CENTER
        setTextColor(UiKit.COLOR_TEXT_PRIMARY)
        val s = UiKit.dp(context, 34f)
        layoutParams = LayoutParams(s, s).apply { marginStart = UiKit.dp(context, 4f) }
        background = UiKit.rippleRounded(UiKit.COLOR_PILL, (s / 2f))
        setOnClickListener { onClick() }
    }
}
