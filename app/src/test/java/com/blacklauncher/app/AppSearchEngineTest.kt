package com.blacklauncher.app

import com.blacklauncher.app.model.AppEntry
import com.blacklauncher.app.model.ComponentKey
import com.blacklauncher.app.search.AppSearchEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSearchEngineTest {

    private val sampleApps = listOf(
        AppEntry(ComponentKey("org.telegram.messenger", "org.telegram.ui.LaunchActivity"), "Телеграм", launchCount = 12),
        AppEntry(ComponentKey("com.android.camera", "com.android.camera.Camera"), "Камера", launchCount = 5),
        AppEntry(ComponentKey("com.chrome.browser", "com.chrome.Main"), "Chrome", launchCount = 20),
        AppEntry(ComponentKey("com.secret.vault", "com.secret.Main"), "Секретный банк", isHidden = true)
    )

    @Test
    fun filtersHiddenAppsOutOfSearchResults() {
        val all = AppSearchEngine.search(sampleApps, "")
        assertEquals(3, all.size)
        assertTrue(all.none { it.isHidden })

        val secret = AppSearchEngine.search(sampleApps, "Секрет")
        assertTrue(secret.isEmpty())
    }

    @Test
    fun supportsKeyboardLayoutTypoAndTransliteration() {
        // Typing "ntktuhfv" (Russian "телеграм" typed on EN layout) finds "Телеграм"
        val layoutMatch = AppSearchEngine.search(sampleApps, "ntktuhfv")
        assertEquals(1, layoutMatch.size)
        assertEquals("Телеграм", layoutMatch.first().displayLabel)

        // Translit "telegram" finds "Телеграм"
        val translitMatch = AppSearchEngine.search(sampleApps, "telegram")
        assertEquals(1, translitMatch.size)
        assertEquals("Телеграм", translitMatch.first().displayLabel)

        // Typing "rfvthf" ("камера" on EN layout) finds "Камера"
        val cameraMatch = AppSearchEngine.search(sampleApps, "rfvthf")
        assertEquals(1, cameraMatch.size)
        assertEquals("Камера", cameraMatch.first().displayLabel)
    }

    @Test
    fun ranksPrefixMatchesAboveSubstringMatches() {
        val apps = listOf(
            AppEntry(ComponentKey("a", "A"), "Super Note", launchCount = 50),
            AppEntry(ComponentKey("b", "B"), "Notes", launchCount = 1)
        )
        val results = AppSearchEngine.search(apps, "not")
        assertEquals("Notes", results.first().displayLabel)
    }
}
