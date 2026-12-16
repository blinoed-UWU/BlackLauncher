package com.blacklauncher.app

import com.blacklauncher.app.search.QuickAction
import com.blacklauncher.app.search.QuickCommandEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
