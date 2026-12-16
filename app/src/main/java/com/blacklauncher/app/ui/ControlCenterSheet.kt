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
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import com.blacklauncher.app.data.LauncherRepository
import com.blacklauncher.app.services.GestureActionHelper
import com.blacklauncher.app.services.MediaSessionController
import com.blacklauncher.app.services.TorchController

/**
 * Integrated VoidLauncher-style Glass Control Center.
 * Triggered by swipe-down on the desktop: provides live Media/Ring volume sliders,
 * Screen Brightness control, 2x4 Quick Toggle tiles, active Media Bar, and live RAM/Battery telemetry.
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

        // 1. Header + RAM / Battery Telemetry
        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, UiKit.dp(activity, 10f))
        }
        val titleCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleTv = TextView(activity).apply {
            text = "Панель управления"
            textSize = 18.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
        }
        val telemetryTv = TextView(activity).apply {
            textSize = 12f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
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
            val batText = if (bat in 0..100) "  ·  Заряд $bat%" else ""
            telemetryTv.text = String.format("ОЗУ %.1f / %.1f ГБ свободно%s", availGb, totalGb, batText)
        }
        refreshTelemetry()
        titleCol.addView(titleTv)
        titleCol.addView(telemetryTv)

        val aiChip = TextView(activity).apply {
            text = "ИИ-Студия"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.COLOR_OLED_BLACK)
            val ph = UiKit.dp(activity, 10f)
            val pv = UiKit.dp(activity, 6f)
            setPadding(ph, pv, ph, pv)
            background = UiKit.rippleRounded(accent, UiKit.dp(activity, 12f).toFloat())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = UiKit.dp(activity, 6f) }
            setOnClickListener {
                sheet.dismiss()
                onOpenNeuralStudio()
            }
        }
        val settingsChip = TextView(activity).apply {
            text = "Настройки"
            textSize = 12f
            setTextColor(accent)
            val ph = UiKit.dp(activity, 10f)
            val pv = UiKit.dp(activity, 6f)
            setPadding(ph, pv, ph, pv)
            background = GlassStyleHelper.surfaceBackground(activity, prefs, radiusDp = 12f, accentStroke = true)
            setOnClickListener {
                sheet.dismiss()
                onOpenSettings()
            }
        }
        header.addView(titleCol)
        header.addView(aiChip)
        header.addView(settingsChip)
        root.addView(header)

        // 2. 2×4 Glass Quick Toggle Grid
        val gridHolder = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(activity, 10f) }
        }

        fun ringerLabel(): Pair<String, Boolean> {
            val mode = audio?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
            return when (mode) {
                AudioManager.RINGER_MODE_SILENT -> "Без звука" to false
                AudioManager.RINGER_MODE_VIBRATE -> "Вибрация" to true
                else -> "Звук Вкл" to true
            }
        }

        fun rebuildTiles() {
            gridHolder.removeAllViews()
            val curPrefs = repo.prefs.value
            val torchActive = TorchController.isTorchOn.value
            val (soundTitle, soundActive) = ringerLabel()

            data class TileSpec(val title: String, val subtitle: String, val active: Boolean, val onClick: () -> Unit)

            val tiles = listOf(
                TileSpec("Сеть", "Wi-Fi", true) {
                    sheet.dismiss()
                    onOpenWifiPanel()
                },
                TileSpec("Bluetooth", "Устройства", false) {
                    sheet.dismiss()
                    runCatching {
                        activity.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                },
                TileSpec("Фонарик", if (torchActive) "Включён" else "Выкл", torchActive) {
                    TorchController.toggle(activity)
                    rebuildTiles()
                },
                TileSpec("Дзен", if (curPrefs.zenModeActive) "Активен" else "Выкл", curPrefs.zenModeActive) {
                    onToggleZen()
                    rebuildTiles()
                },
                TileSpec("Звук", soundTitle, soundActive) {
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
                TileSpec("Поворот", if (curPrefs.allowRotation) "Авто" else "Портрет", curPrefs.allowRotation) {
                    repo.updatePrefs { it.copy(allowRotation = !it.allowRotation) }
                    rebuildTiles()
                },
                TileSpec("ОЗУ Кэш", "Очистить", false) {
                    val freedKb = repo.iconCache.currentMemoryUsageKb()
                    repo.iconCache.trimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
                    System.gc()
                    refreshTelemetry()
                    Toast.makeText(activity, "Кэш оптимизирован (~$freedKb КБ)", Toast.LENGTH_SHORT).show()
                },
                TileSpec("Замок", "Погасить", false) {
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
                    ).apply { bottomMargin = UiKit.dp(activity, 8f) }
                }
                for (c in 0..3) {
                    val spec = tiles[r * 4 + c]
                    val tileView = LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER_VERTICAL
                        val p = UiKit.dp(activity, 9f)
                        setPadding(p, p, p, p)
                        background = if (spec.active) {
                            UiKit.rippleRounded(accent, UiKit.dp(activity, 14f).toFloat(), accent, 1)
                        } else {
                            GlassStyleHelper.surfaceBackground(activity, curPrefs, radiusDp = 14f, ripple = true)
                        }
                        layoutParams = LinearLayout.LayoutParams(0, UiKit.dp(activity, 58f), 1f).apply {
                            if (c > 0) marginStart = UiKit.dp(activity, 7f)
                        }
                        setOnClickListener { spec.onClick() }
                    }
                    tileView.addView(TextView(activity).apply {
                        text = spec.title
                        textSize = 12.5f
                        typeface = Typeface.DEFAULT_BOLD
                        maxLines = 1
                        setTextColor(if (spec.active) UiKit.COLOR_OLED_BLACK else UiKit.COLOR_TEXT_PRIMARY)
                    })
                    tileView.addView(TextView(activity).apply {
                        text = spec.subtitle
                        textSize = 10.5f
                        maxLines = 1
                        setTextColor(if (spec.active) Color.argb(190, 0, 0, 0) else UiKit.COLOR_TEXT_SECONDARY)
                    })
                    row.addView(tileView)
                }
                gridHolder.addView(row)
            }
        }
        rebuildTiles()
        root.addView(gridHolder)

        // 3. Live Sliders Card (Media Volume, Ring Volume, Brightness)
        val slidersCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val p = UiKit.dp(activity, 12f)
            setPadding(p, p, p, p)
            background = GlassStyleHelper.surfaceBackground(activity, prefs, radiusDp = 16f, ripple = false)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(activity, 10f) }
        }

        if (audio != null) {
            addVolumeSlider(activity, slidersCard, audio, AudioManager.STREAM_MUSIC, "Медиа громкость")
            addVolumeSlider(activity, slidersCard, audio, AudioManager.STREAM_RING, "Громкость звонка")
        }
        addBrightnessSlider(activity, slidersCard)
        root.addView(slidersCard)

        // 4. Active Media Bar (only shown if media session active)
        val mediaSnap = mediaController.state.value
        if (mediaSnap != null) {
            val mediaBar = MediaBarView(activity).apply {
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

    private fun addVolumeSlider(
        context: Context,
        parent: LinearLayout,
        audio: AudioManager,
        stream: Int,
        title: String
    ) {
        val maxVol = audio.getStreamMaxVolume(stream).coerceAtLeast(1)
        val curVol = audio.getStreamVolume(stream).coerceIn(0, maxVol)
        val label = TextView(context).apply {
            text = "$title: ${(curVol * 100) / maxVol}%"
            textSize = 12.5f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
        }
        val seek = SeekBar(context).apply {
            max = maxVol
            progress = curVol
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    label.text = "$title: ${(p * 100) / maxVol}%"
                    if (fromUser) {
                        runCatching { audio.setStreamVolume(stream, p, 0) }
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) = Unit
                override fun onStopTrackingTouch(sb: SeekBar?) = Unit
            })
        }
        parent.addView(label)
        parent.addView(seek)
    }

    private fun addBrightnessSlider(activity: Activity, parent: LinearLayout) {
        val canWrite = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.System.canWrite(activity)
        val cur = runCatching {
            Settings.System.getInt(activity.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 140)
        }.getOrDefault(140).coerceIn(10, 255)

        val label = TextView(activity).apply {
            val suffix = if (canWrite) "" else "  (нажми, чтобы открыть Экран)"
            text = "Яркость экрана: ${(cur * 100) / 255}%$suffix"
            textSize = 12.5f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            setPadding(0, UiKit.dp(activity, 4f), 0, 0)
            if (!canWrite) {
                setOnClickListener {
                    runCatching {
                        activity.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            }
        }
        val seek = SeekBar(activity).apply {
            max = 255
            progress = cur
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = p.coerceIn(10, 255)
                    label.text = "Яркость экрана: ${(v * 100) / 255}%"
                    if (fromUser && canWrite) {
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
                override fun onStartTrackingTouch(sb: SeekBar?) {
                    if (!canWrite) {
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
                override fun onStopTrackingTouch(sb: SeekBar?) = Unit
            })
        }
        parent.addView(label)
        parent.addView(seek)
    }
}
