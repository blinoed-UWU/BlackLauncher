package com.blacklauncher.app

import com.blacklauncher.app.search.OmniboxToolKind
import com.blacklauncher.app.search.QuickAction
import com.blacklauncher.app.search.QuickCommandEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class QuickCommandEngineTest {

    @Test
    fun matchesPhoneNumbersWithoutConflictingWithMath() {
        val action = QuickCommandEngine.match("+7 (999) 123-45-67")
        assertTrue(action is QuickAction.DialAndSms)
        assertEquals("+79991234567", (action as QuickAction.DialAndSms).phone)

        // Plain math must not trigger phone dialer
        assertNull(QuickCommandEngine.match("1450 * 0.85"))
    }

    @Test
    fun matchesSystemAndLauncherCommandsInRuAndEn() {
        assertEquals(QuickAction.ToggleTorch, QuickCommandEngine.match("фонарик"))
        assertEquals(QuickAction.ToggleTorch, QuickCommandEngine.match("torch"))
        assertEquals(QuickAction.OpenWifiPanel, QuickCommandEngine.match("вайфай"))
        assertEquals(QuickAction.OpenWifiPanel, QuickCommandEngine.match("wifi"))
        assertEquals(QuickAction.OpenBluetooth, QuickCommandEngine.match("блютуз"))
        assertEquals(QuickAction.ToggleZenMode, QuickCommandEngine.match("дзен"))
        assertNull(QuickCommandEngine.match("браузер"))
    }

    @Test
    fun evaluatesHexColorInspectorWithRgbHslContrastAndSwatch() {
        val cyan = QuickCommandEngine.evaluateTool("#00E5FF")
        assertNotNull(cyan)
        assertEquals(OmniboxToolKind.HEX_COLOR, cyan!!.kind)
        assertEquals(0xFF00E5FF.toInt(), cyan.previewColor)
        assertEquals("#00E5FF", cyan.copyValue)
        assertTrue(cyan.title.contains("RGB(0, 229, 255)"))
        assertTrue(cyan.subtitle.contains("HSL("))
        assertTrue(cyan.subtitle.contains("OLED"))
        assertTrue(cyan.subtitle.contains("AAA"))

        val orange = QuickCommandEngine.evaluateTool("#ff5722")
        assertNotNull(orange)
        assertEquals(0xFFFF5722.toInt(), orange!!.previewColor)
        assertEquals("#FF5722", orange.copyValue)
        assertTrue(orange.title.contains("RGB(255, 87, 34)"))

        // Short 3-char tags like #abc must NOT trigger hex color inspector
        assertNull(QuickCommandEngine.evaluateTool("#abc"))
    }

    @Test
    fun evaluatesBaseConverterForHexBinAndDec() {
        val fromHex = QuickCommandEngine.evaluateTool("0xff")
        assertNotNull(fromHex)
        assertEquals(OmniboxToolKind.BASE_CONVERTER, fromHex!!.kind)
        assertEquals("255", fromHex.copyValue)
        assertTrue(fromHex.subtitle.contains("0xFF"))
        assertTrue(fromHex.subtitle.contains("0b11111111"))

        val toHex = QuickCommandEngine.evaluateTool("hex 255")
        assertNotNull(toHex)
        assertEquals("0xFF", toHex!!.copyValue)
        assertTrue(toHex.subtitle.contains("DEC 255"))

        val toBin = QuickCommandEngine.evaluateTool("bin 42")
        assertNotNull(toBin)
        assertEquals("0b101010", toBin!!.copyValue)
        assertTrue(toBin.subtitle.contains("0x2A"))

        val fromBin = QuickCommandEngine.evaluateTool("0b101010")
        assertNotNull(fromBin)
        assertEquals("42", fromBin!!.copyValue)
        assertTrue(fromBin.subtitle.contains("0x2A"))

        val decCmd = QuickCommandEngine.evaluateTool("dec 0xff")
        assertNotNull(decCmd)
        assertEquals("255", decCmd!!.copyValue)
    }

    @Test
    fun evaluatesDateCalculatorOffsetsAndDaysRemaining() {
        val anchor = LocalDate.of(2026, 12, 17)

        val plus14 = QuickCommandEngine.evaluateTool("дата +14", today = anchor)
        assertNotNull(plus14)
        assertEquals(OmniboxToolKind.DATE_CALC, plus14!!.kind)
        assertEquals("2026-12-31", plus14.copyValue)
        assertTrue(plus14.title.contains("31 дек 2026"))
        assertTrue(plus14.title.contains("Четверг"))

        val plus7 = QuickCommandEngine.evaluateTool("date +7", today = anchor)
        assertNotNull(plus7)
        assertEquals("2026-12-24", plus7!!.copyValue)

        val minus5 = QuickCommandEngine.evaluateTool("дата -5", today = anchor)
        assertNotNull(minus5)
        assertEquals("2026-12-12", minus5!!.copyValue)

        val untilNewYear = QuickCommandEngine.evaluateTool("дней до 2027-01-01", today = anchor)
        assertNotNull(untilNewYear)
        assertEquals("15", untilNewYear!!.copyValue)
        assertEquals("15 дней", untilNewYear.title)
        assertTrue(untilNewYear.subtitle.contains("Пятница"))

        val untilRuFormat = QuickCommandEngine.evaluateTool("дней до 01.01.2027", today = anchor)
        assertNotNull(untilRuFormat)
        assertEquals("15", untilRuFormat!!.copyValue)

        val past = QuickCommandEngine.evaluateTool("дней до 2026-12-10", today = anchor)
        assertNotNull(past)
        assertEquals("-7", past!!.copyValue)
        assertTrue(past.title.contains("7 дней назад"))

        // Invalid calendar date returns null safely
        assertNull(QuickCommandEngine.evaluateTool("дней до 2027-02-30", today = anchor))
    }

    @Test
    fun evaluatesQuickNoteAppendWithoutCollidingWithPhonesOrMath() {
        val plusNote = QuickCommandEngine.evaluateTool("+ купить молоко")
        assertNotNull(plusNote)
        assertEquals(OmniboxToolKind.QUICK_NOTE, plusNote!!.kind)
        assertEquals("купить молоко", plusNote.noteToAppend)

        val ruNote = QuickCommandEngine.evaluateTool("заметка: позвонить маме")
        assertNotNull(ruNote)
        assertEquals(OmniboxToolKind.QUICK_NOTE, ruNote!!.kind)
        assertEquals("позвонить маме", ruNote.noteToAppend)

        val enNote = QuickCommandEngine.evaluateTool("note: ship v5.0")
        assertNotNull(enNote)
        assertEquals("ship v5.0", enNote!!.noteToAppend)

        // Phone numbers and math expressions must NOT be hijacked as quick notes
        assertNull(QuickCommandEngine.evaluateTool("+7 (999) 123-45-67"))
        assertNull(QuickCommandEngine.evaluateTool("+ 5 + 3"))
    }
}
