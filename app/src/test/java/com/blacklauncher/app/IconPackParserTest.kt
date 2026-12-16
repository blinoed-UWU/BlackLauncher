package com.blacklauncher.app

import com.blacklauncher.app.icons.IconPackParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IconPackParserTest {

    @Test
    fun parsesValidComponentInfoItemsAndIgnoresMalformedOrCommentedEntries() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <!-- <item component="ComponentInfo{ignored.pkg/ignored.Cls}" drawable="ignored_icon" /> -->
                <item component="ComponentInfo{org.telegram.messenger/org.telegram.ui.LaunchActivity}" drawable="ic_telegram_dark" />
                <item component='ComponentInfo{com.android.chrome/com.google.android.apps.chrome.Main}' drawable='ic_chrome' />
                <item component="BrokenValue" drawable="bad" />
                <item drawable="missing_component" />
            </resources>
        """.trimIndent()

        val parsed = IconPackParser.parseAppFilterXml(xml)
        assertEquals(2, parsed.size)
        assertEquals(
            "ic_telegram_dark",
            parsed["org.telegram.messenger/org.telegram.ui.LaunchActivity"]
        )
        assertEquals(
            "ic_chrome",
            parsed["com.android.chrome/com.google.android.apps.chrome.Main"]
        )
    }

    @Test
    fun handlesEmptyXmlWithoutError() {
        assertTrue(IconPackParser.parseAppFilterXml("").isEmpty())
    }
}
