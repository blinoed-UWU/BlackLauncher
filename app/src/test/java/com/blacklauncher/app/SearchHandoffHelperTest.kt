package com.blacklauncher.app

import com.blacklauncher.app.util.AiAssistantTarget
import com.blacklauncher.app.util.SearchHandoffHelper
import com.blacklauncher.app.util.SearchProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchHandoffHelperTest {

    @Test
    fun buildWebSearchUrl_encodesCyrillicSpacesAndSpecialSymbolsAcrossAllProviders() {
        val ddg = SearchHandoffHelper.buildWebSearchUrl(SearchProvider.DUCKDUCKGO, "погода москва +5°C")
        assertTrue(ddg.startsWith("https://duckduckgo.com/?q="))
        assertTrue(ddg.contains("%D0%BF%D0%BE%D0%B3%D0%BE%D0%B4%D0%B0"))
        assertTrue(ddg.contains("%2B5"))

        val google = SearchHandoffHelper.buildWebSearchUrl(SearchProvider.GOOGLE, "kotlin coroutines & flows")
        assertEquals("https://www.google.com/search?q=kotlin+coroutines+%26+flows", google)

        val brave = SearchHandoffHelper.buildWebSearchUrl(SearchProvider.BRAVE, "oled launcher")
        assertEquals("https://search.brave.com/search?q=oled+launcher", brave)

        val yandex = SearchHandoffHelper.buildWebSearchUrl(SearchProvider.YANDEX, "чёрный лаунчер")
        assertTrue(yandex.startsWith("https://ya.ru/search/?text="))
        assertTrue(yandex.contains("%D0%BB%D0%B0%D1%83%D0%BD%D1%87%D0%B5%D1%80"))
    }

    @Test
    fun buildWebSearchUrl_blankQueryReturnsCleanProviderRoot() {
        assertEquals("https://duckduckgo.com/", SearchHandoffHelper.buildWebSearchUrl(SearchProvider.DUCKDUCKGO, "   "))
        assertEquals("https://www.google.com/search", SearchHandoffHelper.buildWebSearchUrl(SearchProvider.GOOGLE, ""))
        assertEquals("https://search.brave.com/search", SearchHandoffHelper.buildWebSearchUrl(SearchProvider.BRAVE, ""))
        assertEquals("https://ya.ru/search/", SearchHandoffHelper.buildWebSearchUrl(SearchProvider.YANDEX, ""))
    }

    @Test
    fun buildAiWebUrl_formatsPromptQueryForSupportedWebTargetsAndPreservesHttpsUrls() {
        val chatgptUrl = SearchHandoffHelper.buildAiWebUrl(AiAssistantTarget.CHATGPT, "объясни SQLite WAL")
        assertTrue(chatgptUrl.startsWith("https://chatgpt.com/?q="))
        assertTrue(chatgptUrl.contains("SQLite+WAL"))

        val perplexityUrl = SearchHandoffHelper.buildAiWebUrl(AiAssistantTarget.PERPLEXITY, "android minSdk 26")
        assertEquals("https://www.perplexity.ai/search?q=android+minSdk+26", perplexityUrl)

        assertEquals("https://claude.ai/new", SearchHandoffHelper.buildAiWebUrl(AiAssistantTarget.CLAUDE, "привет"))
        assertEquals("https://gemini.google.com/app", SearchHandoffHelper.buildAiWebUrl(AiAssistantTarget.GEMINI, "привет"))
        assertEquals("https://chat.deepseek.com/", SearchHandoffHelper.buildAiWebUrl(AiAssistantTarget.DEEPSEEK, "привет"))
    }

    @Test
    fun aiAssistantTargets_defineValidHttpsUrlsAndAndroidPackages() {
        for (target in AiAssistantTarget.entries) {
            assertTrue("Expected HTTPS webUrl for $target", target.webUrl.startsWith("https://"))
            assertTrue("Expected non-empty packageNames for $target", target.packageNames.isNotEmpty())
            assertTrue("Expected Russian title for $target", target.titleRu.isNotBlank())
        }
        assertEquals(5, AiAssistantTarget.AUTO_INSTALLED.packageNames.size)
    }
}
