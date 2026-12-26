package com.blacklauncher.app.ui

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.blacklauncher.app.R
import com.blacklauncher.app.data.LauncherRepository
import com.blacklauncher.app.services.GestureActionHelper
import com.blacklauncher.app.services.MediaSessionController
import com.blacklauncher.app.services.TorchController
import java.util.Locale

/**
 * Obsidian Precision Glass Control Center.
 * Features crisp vector-icon 2×4 quick toggle squircles, single-line tabular telemetry header,
 * pure-Canvas CapsuleSliderView controls for Media/Ring/Brightness, and active Media Bar.
 */
object ControlCenterSheet {

    fun show(
        activity: Activity,
        repo: LauncherRepository,
        mediaController: MediaSessionController,
        onOpenWifiPanel: () -> Unit,
        onOpenSettings: () -> Unit,
        onOpenNeuralStudio: () -> Unit = {},
        onToggleZen: () -> Unit,
        onDismissed: () -> Unit = {}
    ) {
        val prefs = repo.prefs.value
        val accent = prefs.resolvedAccentColor
        val sheet = OledBottomSheetDialog(activity, accent)
        sheet.setOnDismissListener { onDismissed() }

        val audio = activity.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val am = activity.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val bm = activity.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }

        // 1. Header + Compact Single-Line Tabular Telemetry
        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, UiKit.dp(activity, 14f))
        }
        val titleCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiKit.dp(activity, 8f)
            }
        }
        val titleTv = TextView(activity).apply {
            text = "Управление"
            textSize = 19f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            letterSpacing = -0.02f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            maxLines = 1
        }
        val telemetryTv = TextView(activity).apply {
            textSize = 12f
            fontFeatureSettings = "tnum"
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            setPadding(0, UiKit.dp(activity, 2f), 0, 0)
        }
        fun refreshTelemetry() {
            val mi = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(mi)
            val availGb = mi.availMem / (1024.0 * 1024.0 * 1024.0)
            val totalGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0)
            val stickyBat = runCatching {
                activity.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            }.getOrNull()
            val stickyLevel = stickyBat?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val stickyScale = stickyBat?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val bat = if (stickyLevel >= 0 && stickyScale > 0) {
                (stickyLevel * 100) / stickyScale
            } else {
                runCatching { bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1 }.getOrDefault(-1)
            }
            val batText = if (bat in 0..100) "  ·  $bat%" else ""
            telemetryTv.text = String.format(Locale.US, "%.1f / %.1f ГБ ОЗУ%s", availGb, totalGb, batText)
        }
        refreshTelemetry()
        titleCol.addView(titleTv)
        titleCol.addView(telemetryTv)

        val aiChip = buildHeaderPill(activity, "Студия", R.drawable.ic_sparkles, filled = true, accent = accent) {
            sheet.dismiss()
            onOpenNeuralStudio()
        }
        (aiChip.layoutParams as LinearLayout.LayoutParams).marginEnd = UiKit.dp(activity, 7f)

        val settingsChip = buildHeaderPill(activity, "Настройки", R.drawable.ic_settings, filled = false, accent = accent) {
            sheet.dismiss()
            onOpenSettings()
        }

        header.addView(titleCol)
        header.addView(aiChip)
        header.addView(settingsChip)
        root.addView(header)

        // 2. 2×4 Obsidian Quick Toggle Squircle Grid with crisp monochrome vector icons
        val gridHolder = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(activity, 12f) }
        }

        fun ringerLabel(): Pair<String, Boolean> {
            val mode = audio?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
            return when (mode) {
                AudioManager.RINGER_MODE_SILENT -> "Без звука" to false
                AudioManager.RINGER_MODE_VIBRATE -> "Вибрация" to true
                else -> "Включён" to true
            }
        }

        fun rebuildTiles() {
            gridHolder.removeAllViews()
            val curPrefs = repo.prefs.value
            val torchActive = TorchController.isTorchOn.value
            val (soundTitle, soundActive) = ringerLabel()

            data class TileSpec(
                val iconRes: Int,
                val title: String,
                val subtitle: String,
                val active: Boolean,
                val onClick: () -> Unit
            )

            val tiles = listOf(
                TileSpec(R.drawable.ic_wifi, "Сеть", "Wi-Fi", true) {
                    sheet.dismiss()
                    onOpenWifiPanel()
                },
                TileSpec(R.drawable.ic_bluetooth, "Bluetooth", "Устройства", false) {
                    sheet.dismiss()
                    runCatching {
                        activity.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                },
                TileSpec(R.drawable.ic_flashlight, "Фонарик", if (torchActive) "Включён" else "Выкл", torchActive) {
                    TorchController.toggle(activity)
                    rebuildTiles()
                },
                TileSpec(R.drawable.ic_zen, "Дзен", if (curPrefs.zenModeActive) "Активен" else "Выкл", curPrefs.zenModeActive) {
                    onToggleZen()
                    rebuildTiles()
                },
                TileSpec(R.drawable.ic_volume, "Звук", soundTitle, soundActive) {
                    if (audio != null) {
                        val next = when (audio.ringerMode) {
                            AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
                            AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
                            else -> AudioManager.RINGER_MODE_NORMAL
                        }
                        val ok = runCatching {
                            audio.ringerMode = next
                            true
                        }.getOrDefault(false)
                        if (!ok) {
                            Toast.makeText(activity, "Открой громкость кнопкой или настройками звука", Toast.LENGTH_SHORT).show()
                        }
                        rebuildTiles()
                    }
                },
                TileSpec(R.drawable.ic_rotate, "Поворот", if (curPrefs.allowRotation) "Авто" else "Портрет", curPrefs.allowRotation) {
                    repo.updatePrefs { it.copy(allowRotation = !it.allowRotation) }
                    rebuildTiles()
                },
                TileSpec(R.drawable.ic_ram_clean, "Кэш ОЗУ", "Очистить", false) {
                    val freedKb = repo.iconCache.currentMemoryUsageKb()
                    repo.iconCache.trimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
                    System.gc()
                    refreshTelemetry()
                    Toast.makeText(activity, "Кэш оптимизирован (~$freedKb КБ)", Toast.LENGTH_SHORT).show()
                },
                TileSpec(R.drawable.ic_lock_mono, "Экран", "Погасить", false) {
                    sheet.dismiss()
                    GestureActionHelper.handleDoubleTapLock(activity, curPrefs.copy(doubleTapLock = true))
                }
            )

            for (r in 0..1) {
                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        if (r == 0) bottomMargin = UiKit.dp(activity, 8f)
                    }
                }
                for (c in 0..3) {
                    val spec = tiles[r * 4 + c]
                    val tileView = LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER_VERTICAL
                        val p = UiKit.dp(activity, 10f)
                        setPadding(p, p, p, p)
                        background = if (spec.active) {
                            UiKit.rippleRounded(accent, UiKit.dp(activity, 18f).toFloat())
                        } else {
                            GlassStyleHelper.surfaceBackground(activity, curPrefs, radiusDp = 18f, ripple = true)
                        }
                        layoutParams = LinearLayout.LayoutParams(0, UiKit.dp(activity, 76f), 1f).apply {
                            if (c > 0) marginStart = UiKit.dp(activity, 8f)
                        }
                        setOnClickListener { spec.onClick() }
                    }

                    val topRow = FrameLayout(activity).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = UiKit.dp(activity, 8f) }
                    }
                    topRow.addView(ImageView(activity).apply {
                        setImageDrawable(
                            UiKit.tintedIcon(
                                activity,
                                spec.iconRes,
                                18f,
                                if (spec.active) UiKit.COLOR_OLED_BLACK else UiKit.COLOR_TEXT_PRIMARY
                            )
                        )
                        layoutParams = FrameLayout.LayoutParams(
                            UiKit.dp(activity, 18f),
                            UiKit.dp(activity, 18f),
                            Gravity.START or Gravity.CENTER_VERTICAL
                        )
                    })
                    if (spec.active) {
                        val dotPx = UiKit.dp(activity, 6f)
                        topRow.addView(View(activity).apply {
                            layoutParams = FrameLayout.LayoutParams(dotPx, dotPx, Gravity.END or Gravity.CENTER_VERTICAL)
                            background = UiKit.roundedBg(Color.argb(150, 0, 0, 0), dotPx / 2f)
                        })
                    }
                    tileView.addView(topRow)

                    tileView.addView(TextView(activity).apply {
                        text = spec.title
                        textSize = 12.5f
                        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setTextColor(if (spec.active) UiKit.COLOR_OLED_BLACK else UiKit.COLOR_TEXT_PRIMARY)
                    })
                    tileView.addView(TextView(activity).apply {
                        text = spec.subtitle
                        textSize = 10.5f
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setTextColor(if (spec.active) Color.argb(185, 0, 0, 0) else UiKit.COLOR_TEXT_SECONDARY)
                    })
                    row.addView(tileView)
                }
                gridHolder.addView(row)
            }
        }
        rebuildTiles()
        root.addView(gridHolder)

        // 3. Thick Hardware-Style Capsule Sliders (Media, Ring, Brightness)
        val slidersGap = UiKit.dp(activity, 8f)
        if (audio != null) {
            addVolumeCapsule(activity, root, audio, AudioManager.STREAM_MUSIC, "Медиа", R.drawable.ic_volume, accent, slidersGap)
            addVolumeCapsule(activity, root, audio, AudioManager.STREAM_RING, "Звонок", R.drawable.ic_bell, accent, slidersGap)
        }
        addBrightnessCapsule(activity, root, accent)

        // 4. Active Media Bar (only shown if media session active)
        val mediaSnap = mediaController.state.value
        if (mediaSnap != null) {
            val mediaBar = MediaBarView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = UiKit.dp(activity, 12f) }
                onOpenPlayer = {
                    sheet.dismiss()
                    mediaController.openPlayer()
                }
                onPrev = { mediaController.skipPrevious() }
                onTogglePlay = { mediaController.togglePlayPause() }
                onNext = { mediaController.skipNext() }
            }
            mediaBar.bind(mediaSnap, visiblePref = true, accentColor = accent)
            root.addView(mediaBar)
        }

        sheet.setSheetContent(root)
        sheet.show()
    }

    private fun buildHeaderPill(
        context: Context,
        label: String,
        iconRes: Int,
        filled: Boolean,
        accent: Int,
        onClick: () -> Unit
    ): TextView = TextView(context).apply {
        text = label
        textSize = 12f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        gravity = Gravity.CENTER_VERTICAL
        compoundDrawablePadding = UiKit.dp(context, 5f)
        val fg = if (filled) UiKit.COLOR_OLED_BLACK else UiKit.COLOR_TEXT_PRIMARY
        setTextColor(fg)
        setCompoundDrawablesRelative(UiKit.tintedIcon(context, iconRes, 13.5f, if (filled) fg else accent), null, null, null)
        val ph = UiKit.dp(context, 11f)
        val pv = UiKit.dp(context, 7f)
        setPadding(ph, pv, ph, pv)
        background = if (filled) {
            UiKit.rippleRounded(accent, UiKit.dp(context, 12f).toFloat())
        } else {
            UiKit.rippleRounded(UiKit.COLOR_PILL, UiKit.dp(context, 12f).toFloat(), UiKit.COLOR_BORDER, UiKit.dp(context, 1f))
        }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        setOnClickListener { onClick() }
    }

    private fun addVolumeCapsule(
        context: Context,
        parent: LinearLayout,
        audio: AudioManager,
        stream: Int,
        title: String,
        iconRes: Int,
        accent: Int,
        bottomMarginPx: Int
    ) {
        val maxVol = audio.getStreamMaxVolume(stream).coerceAtLeast(1)
        val curVol = audio.getStreamVolume(stream).coerceIn(0, maxVol)
        val slider = CapsuleSliderView(
            context = context,
            labelText = title,
            iconRes = iconRes,
            accentColor = accent,
            initialFraction = curVol.toFloat() / maxVol.toFloat()
        ).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiKit.dp(context, 44f)
            ).apply { bottomMargin = bottomMarginPx }
            onFractionChanged = { frac, fromUser ->
                if (fromUser) {
                    val target = (frac * maxVol).toInt().coerceIn(0, maxVol)
                    runCatching { audio.setStreamVolume(stream, target, 0) }
                }
            }
        }
        parent.addView(slider)
    }

    private fun addBrightnessCapsule(activity: Activity, parent: LinearLayout, accent: Int) {
        val canWrite = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.System.canWrite(activity)
        val cur = runCatching {
            Settings.System.getInt(activity.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 140)
        }.getOrDefault(140).coerceIn(10, 255)

        val slider = CapsuleSliderView(
            context = activity,
            labelText = "Яркость",
            iconRes = R.drawable.ic_sun,
            accentColor = accent,
            initialFraction = cur / 255f,
            hintText = if (canWrite) null else "Открыть"
        ).apply {
            interactive = canWrite
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiKit.dp(activity, 44f)
            )
            onFractionChanged = { frac, fromUser ->
                if (fromUser && canWrite) {
                    val v = (frac * 255f).toInt().coerceIn(10, 255)
                    runCatching {
                        Settings.System.putInt(
                            activity.contentResolver,
                            Settings.System.SCREEN_BRIGHTNESS_MODE,
                            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                        )
                        Settings.System.putInt(activity.contentResolver, Settings.System.SCREEN_BRIGHTNESS, v)
                    }
                }
            }
            onBlockedTap = {
                runCatching {
                    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${activity.packageName}"))
                    } else {
                        Intent(Settings.ACTION_DISPLAY_SETTINGS)
                    }
                    activity.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
        parent.addView(slider)
    }
}
