package com.blacklauncher.app

import com.blacklauncher.app.autotune.DeviceTelemetry
import com.blacklauncher.app.autotune.PerfProfile
import com.blacklauncher.app.autotune.PerformanceAutoTuner
import com.blacklauncher.app.model.PerfMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceAutoTunerTest {

    @Test
    fun autoMode_selectsUltraLight_on2GbRamDevice() {
        val telemetry = DeviceTelemetry(
            totalRamMb = 2048,
            isLowRamDevice = false,
            cpuCores = 4,
            refreshRateHz = 60,
            isPowerSaveMode = false
        )
        val config = PerformanceAutoTuner.resolve(telemetry, PerfMode.AUTO)
        assertEquals(PerfProfile.ULTRA_LIGHT, config.profile)
        assertEquals(8, config.iconCacheMb)
        assertEquals(110L, config.animDurationMs)
        assertFalse(config.useSpringPhysics)
        assertFalse(config.preloadDrawerIcons)
    }

    @Test
    fun autoMode_selectsUltraLight_whenLowRamOrPowerSaveOnHighEndPhone() {
        val flagshipInPowerSave = DeviceTelemetry(
            totalRamMb = 12288,
            isLowRamDevice = false,
            cpuCores = 8,
            refreshRateHz = 120,
            isPowerSaveMode = true
        )
        assertEquals(
            PerfProfile.ULTRA_LIGHT,
            PerformanceAutoTuner.resolve(flagshipInPowerSave, PerfMode.AUTO).profile
        )

        val androidGo = DeviceTelemetry(
            totalRamMb = 3072,
            isLowRamDevice = true,
            cpuCores = 4,
            refreshRateHz = 60,
            isPowerSaveMode = false
        )
        assertEquals(
            PerfProfile.ULTRA_LIGHT,
            PerformanceAutoTuner.resolve(androidGo, PerfMode.AUTO).profile
        )
    }

    @Test
    fun autoMode_selectsBalanced_onMidrange4Gb60Hz() {
        val mid = DeviceTelemetry(
            totalRamMb = 4096,
            isLowRamDevice = false,
            cpuCores = 8,
            refreshRateHz = 60,
            isPowerSaveMode = false
        )
        val config = PerformanceAutoTuner.resolve(mid, PerfMode.AUTO)
        assertEquals(PerfProfile.BALANCED, config.profile)
        assertEquals(16, config.iconCacheMb)
        assertTrue(config.preloadDrawerIcons)
    }

    @Test
    fun autoMode_selectsMaxSmooth_onFlagship8Gb120Hz() {
        val highEnd = DeviceTelemetry(
            totalRamMb = 8192,
            isLowRamDevice = false,
            cpuCores = 8,
            refreshRateHz = 120,
            isPowerSaveMode = false
        )
        val config = PerformanceAutoTuner.resolve(highEnd, PerfMode.AUTO)
        assertEquals(PerfProfile.MAX_SMOOTH, config.profile)
        assertEquals(32, config.iconCacheMb)
        assertTrue(config.useSpringPhysics)
    }

    @Test
    fun manualOverride_respectsExplicitUserChoice() {
        val weakPhone = DeviceTelemetry(2048, true, 4, 60, false)
        assertEquals(
            PerfProfile.MAX_SMOOTH,
            PerformanceAutoTuner.resolve(weakPhone, PerfMode.MAX_SMOOTH).profile
        )
        val strongPhone = DeviceTelemetry(8192, false, 8, 120, false)
        assertEquals(
            PerfProfile.ULTRA_LIGHT,
            PerformanceAutoTuner.resolve(strongPhone, PerfMode.ULTRA_LIGHT).profile
        )
    }
}
