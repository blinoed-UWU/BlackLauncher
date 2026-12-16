package com.blacklauncher.app.autotune

import android.app.ActivityManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.PowerManager
import android.view.Display
import com.blacklauncher.app.model.PerfMode
import kotlin.math.roundToInt

data class DeviceTelemetry(
    val totalRamMb: Long,
    val isLowRamDevice: Boolean,
    val cpuCores: Int,
    val refreshRateHz: Int,
    val isPowerSaveMode: Boolean
)

enum class PerfProfile(val titleRu: String) {
    ULTRA_LIGHT("Ultra-Light (экономия ОЗУ)"),
    BALANCED("Balanced (сбалансированный)"),
    MAX_SMOOTH("Max Smooth (90/120 Гц пружины)")
}

data class TuningConfig(
    val profile: PerfProfile,
    val iconCacheMb: Int,
    val animDurationMs: Long,
    val useSpringPhysics: Boolean,
    val detachWallpaperInAuto: Boolean,
    val iconScaleCapPx: Int,
    val preloadDrawerIcons: Boolean
)

object PerformanceAutoTuner {

    fun resolve(telemetry: DeviceTelemetry, perfMode: PerfMode): TuningConfig {
        val profile = when (perfMode) {
            PerfMode.ULTRA_LIGHT -> PerfProfile.ULTRA_LIGHT
            PerfMode.BALANCED -> PerfProfile.BALANCED
            PerfMode.MAX_SMOOTH -> PerfProfile.MAX_SMOOTH
            PerfMode.AUTO -> when {
                telemetry.isPowerSaveMode ||
                    telemetry.isLowRamDevice ||
                    telemetry.totalRamMb <= 2600L -> PerfProfile.ULTRA_LIGHT
                telemetry.totalRamMb >= 5500L &&
                    telemetry.refreshRateHz >= 88 &&
                    telemetry.cpuCores >= 6 -> PerfProfile.MAX_SMOOTH
                else -> PerfProfile.BALANCED
            }
        }
        return configFor(profile)
    }

    fun configFor(profile: PerfProfile): TuningConfig = when (profile) {
        PerfProfile.ULTRA_LIGHT -> TuningConfig(
            profile = PerfProfile.ULTRA_LIGHT,
            iconCacheMb = 8,
            animDurationMs = 110L,
            useSpringPhysics = false,
            detachWallpaperInAuto = true,
            iconScaleCapPx = 96,
            preloadDrawerIcons = false
        )
        PerfProfile.BALANCED -> TuningConfig(
            profile = PerfProfile.BALANCED,
            iconCacheMb = 16,
            animDurationMs = 165L,
            useSpringPhysics = false,
            detachWallpaperInAuto = true,
            iconScaleCapPx = 128,
            preloadDrawerIcons = true
        )
        PerfProfile.MAX_SMOOTH -> TuningConfig(
            profile = PerfProfile.MAX_SMOOTH,
            iconCacheMb = 32,
            animDurationMs = 210L,
            useSpringPhysics = true,
            detachWallpaperInAuto = false,
            iconScaleCapPx = 168,
            preloadDrawerIcons = true
        )
    }

    fun collectTelemetry(context: Context): DeviceTelemetry {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(512L)
        val isLowRam = am?.isLowRamDevice ?: false

        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
        val refreshHz = (display?.refreshRate ?: 60f).roundToInt().coerceIn(30, 240)

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val powerSave = pm?.isPowerSaveMode ?: false

        return DeviceTelemetry(
            totalRamMb = totalRamMb,
            isLowRamDevice = isLowRam,
            cpuCores = cores,
            refreshRateHz = refreshHz,
            isPowerSaveMode = powerSave
        )
    }
}
