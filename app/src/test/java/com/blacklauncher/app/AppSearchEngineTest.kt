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

    @Test
    fun supportsHashTagExactPrefixLayoutAndTranslitSearch() {
        val tgKey = sampleApps[0].key
        val camKey = sampleApps[1].key
        val chromeKey = sampleApps[2].key
        val hiddenKey = sampleApps[3].key

        val tags = mapOf(
            tgKey.componentShortKey() to setOf("работа", "связь"),
            camKey.flatten() to setOf("фото", "инструменты"),
            chromeKey.componentShortKey() to setOf("работа", "игры"),
            hiddenKey.componentShortKey() to setOf("работа")
        )

        // Exact #tag match excludes hidden apps and matches both componentShortKey & flatten keys
        val work = AppSearchEngine.search(sampleApps, "#работа", tags)
        assertEquals(2, work.size)
        assertTrue(work.none { it.isHidden })
        assertEquals("Chrome", work[0].displayLabel) // higher launchCount (20 vs 12)
        assertEquals("Телеграм", work[1].displayLabel)

        // Prefix #игр matches "игры"
        val games = AppSearchEngine.search(sampleApps, "#игр", tags)
        assertEquals(1, games.size)
        assertEquals("Chrome", games.first().displayLabel)

        // Translit #rabota and EN-layout #hf,jnf match #работа
        assertEquals(2, AppSearchEngine.search(sampleApps, "#rabota", tags).size)
        assertEquals(2, AppSearchEngine.search(sampleApps, "#hf,jnf", tags).size)

        // Secondary name filter after #tag
        val workTg = AppSearchEngine.search(sampleApps, "#работа телег", tags)
        assertEquals(1, workTg.size)
        assertEquals("Телеграм", workTg.first().displayLabel)

        // Bare "#" returns all visible tagged apps
        val allTagged = AppSearchEngine.search(sampleApps, "#", tags)
        assertEquals(3, allTagged.size)
    }

    @Test
    fun boostsNormalQueryWhenTagMatchesAndFiltersExactTagChip() {
        val appA = AppEntry(ComponentKey("com.a", "com.a.Main"), "Альфа Банк", launchCount = 10)
        val appB = AppEntry(ComponentKey("com.b", "com.b.Main"), "Тинькофф Банк", launchCount = 10)
        val appC = AppEntry(ComponentKey("com.c", "com.c.Main"), "Телеграм", launchCount = 5)
        val apps = listOf(appA, appB, appC)
        val tags = mapOf(
            appB.key.componentShortKey() to setOf("банк", "финансы"),
            appC.key.componentShortKey() to setOf("финансы", "игр"),
            appA.key.componentShortKey() to setOf("игры")
        )

        // Normal query matching tag finds app even if name doesn't contain query
        val finance = AppSearchEngine.search(apps, "финансы", tags)
        assertEquals(2, finance.size)
        assertEquals("Тинькофф Банк", finance[0].displayLabel)

        // Normal query matching both name & tag boosts tagged app ahead of untagged tie
        val bank = AppSearchEngine.search(apps, "банк", tags)
        assertEquals("Тинькофф Банк", bank.first().displayLabel)

        // Exact chip filter distinguishes "игр" from "игры"
        val exactShort = AppSearchEngine.filterByTag(apps, "игр", tags)
        assertEquals(listOf("Телеграм"), exactShort.map { it.displayLabel })
    }
}
