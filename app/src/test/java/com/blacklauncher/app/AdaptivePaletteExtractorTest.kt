package com.blacklauncher.app

import com.blacklauncher.app.data.LauncherDatabase
import com.blacklauncher.app.util.AdaptivePaletteExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptivePaletteExtractorTest {

    @Test
    fun boostForOledContrast_guaranteesWcagAAOnDarkMutedAndSaturatedInputs() {
        val inputs = listOf(
            0xFF000000.toInt(), // pitch black
            0xFF0A0A0A.toInt(), // near black
            0xFF282828.toInt(), // dark neutral gray
            0xFF0000FF.toInt(), // pure blue (low relative luminance even at V=1)
            0xFF000055.toInt(), // deep navy
            0xFF2E0854.toInt(), // deep indigo
            0xFF4B0012.toInt(), // dark crimson
            0xFF0B3D18.toInt(), // dark forest green
            0xFF4A5548.toInt(), // muted olive
            0xFF5C4033.toInt(), // muted brown
            0xFF00E5FF.toInt(), // already bright cyan
            0xFF34D399.toInt(), // already bright emerald
            0xFFF59E0B.toInt(), // already bright amber
            0xFFE4E4E7.toInt()  // titanium silver
        )

        for (color in inputs) {
            val boosted = AdaptivePaletteExtractor.boostForOledContrast(color)
            // Alpha must always be opaque
            assertEquals(0xFF, (boosted ushr 24) and 0xFF)
            val ratio = AdaptivePaletteExtractor.contrastRatioAgainstBlack(boosted)
            assertTrue(
                "Expected >= 4.5:1 for input ${AdaptivePaletteExtractor.toHex(color)}, got $ratio (${AdaptivePaletteExtractor.toHex(boosted)})",
                ratio >= AdaptivePaletteExtractor.MIN_OLED_CONTRAST_RATIO
            )
        }
    }

    @Test
    fun boostForOledContrast_preservesAlreadyAccessibleBrightAccents() {
        val brightCyan = 0xFF00E5FF.toInt()
        assertEquals(brightCyan, AdaptivePaletteExtractor.boostForOledContrast(brightCyan))
        assertEquals("#00E5FF", AdaptivePaletteExtractor.toHex(brightCyan))
    }

    @Test
    fun boostForOledContrast_passesFullHueSweepAcrossDarkMutedAndVividTones() {
        val profiles = listOf(
            0.90f to 0.25f, // dark saturated
            0.25f to 0.40f, // muted midtone
            1.00f to 1.00f  // full saturation (hits pure blue/violet luminance valley)
        )
        for ((s, v) in profiles) {
            var h = 0
            while (h < 360) {
                val sample = AdaptivePaletteExtractor.hsvToArgb(h.toFloat(), s, v)
                val boosted = AdaptivePaletteExtractor.boostForOledContrast(sample)
                val ratio = AdaptivePaletteExtractor.contrastRatioAgainstBlack(boosted)
                assertTrue(
                    "Hue=$h S=$s V=$v failed contrast: $ratio -> ${AdaptivePaletteExtractor.toHex(boosted)}",
                    ratio >= AdaptivePaletteExtractor.MIN_OLED_CONTRAST_RATIO
                )
                h += 15
            }
        }
    }

    @Test
    fun selectBestCandidate_prefersChromaticAccentOverBlackBackground() {
        val darkBg = 0xFF08080A.toInt()
        val emerald = 0xFF10B981.toInt()
        val gray = 0xFF6B7280.toInt()
        val chosen = AdaptivePaletteExtractor.selectBestCandidate(listOf(darkBg, emerald, gray))
        assertEquals(emerald, chosen)
    }

    @Test
    fun normalizeTag_trimsStripsHashLowercasesAndCapsAt20Chars() {
        assertEquals("работа", LauncherDatabase.normalizeTag("  #Работа  "))
        assertEquals("игры", LauncherDatabase.normalizeTag("###ИГРЫ"))
        assertNull(LauncherDatabase.normalizeTag("   "))
        assertNull(LauncherDatabase.normalizeTag("###"))
        val longTag = LauncherDatabase.normalizeTag("#abcdefghijklmnopqrstuvwxyz")
        assertEquals(20, longTag!!.length)
        assertEquals("abcdefghijklmnopqrst", longTag)
    }
}
