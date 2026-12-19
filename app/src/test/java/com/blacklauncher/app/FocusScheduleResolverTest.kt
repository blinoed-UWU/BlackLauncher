package com.blacklauncher.app

import com.blacklauncher.app.model.AppCategory
import com.blacklauncher.app.model.AppEntry
import com.blacklauncher.app.model.AppFocusBucket
import com.blacklauncher.app.model.ComponentKey
import com.blacklauncher.app.model.FocusProfileMode
import com.blacklauncher.app.model.LauncherPrefs
import com.blacklauncher.app.util.FocusScheduleResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.util.Calendar

class FocusScheduleResolverTest {

    private val slackApp = AppEntry(
        key = ComponentKey("com.Slack", "com.Slack.ui.HomeActivity"),
        label = "Slack",
        isFavorite = true,
        favoriteRank = 1,
        launchCount = 40,
        category = AppCategory.SOCIAL
    )
    private val docsApp = AppEntry(
        key = ComponentKey("com.google.android.apps.docs", "com.google.android.apps.docs.Main"),
        label = "Документы",
        isFavorite = true,
        favoriteRank = 2,
        launchCount = 25,
        category = AppCategory.TOOLS
    )
    private val spotifyApp = AppEntry(
        key = ComponentKey("com.spotify.music", "com.spotify.music.MainActivity"),
        label = "Spotify",
        isFavorite = true,
        favoriteRank = 3,
        launchCount = 55,
        category = AppCategory.MEDIA_GAMES
    )
    private val gameApp = AppEntry(
        key = ComponentKey("com.mojang.minecraftpe", "com.mojang.minecraftpe.MainActivity"),
        label = "Minecraft",
        isFavorite = true,
        favoriteRank = 4,
        launchCount = 15,
        category = AppCategory.MEDIA_GAMES
    )
    private val bankApp = AppEntry(
        key = ComponentKey("com.example.custom", "com.example.custom.Main"),
        label = "Финансы",
        isFavorite = true,
        favoriteRank = 5,
        launchCount = 30,
        category = AppCategory.SOCIAL
    )

    @Test
    fun resolveEffectiveMode_normalWorkdayWindowAndWeekendHandling() {
        val autoPrefs = LauncherPrefs(
            focusProfileMode = FocusProfileMode.AUTO_SCHEDULE,
            workScheduleStartHour = 9,
            workScheduleEndHour = 18,
            workWeekdaysOnly = true
        )

        // Monday 09:00 -> WORK, Monday 17:00 -> WORK, Monday 18:00 -> EVENING, Monday 08:00 -> EVENING
        assertEquals(FocusProfileMode.WORK, FocusScheduleResolver.resolveEffectiveMode(autoPrefs, Calendar.MONDAY, 9))
        assertEquals(FocusProfileMode.WORK, FocusScheduleResolver.resolveEffectiveMode(autoPrefs, Calendar.FRIDAY, 17))
        assertEquals(FocusProfileMode.EVENING, FocusScheduleResolver.resolveEffectiveMode(autoPrefs, Calendar.MONDAY, 18))
        assertEquals(FocusProfileMode.EVENING, FocusScheduleResolver.resolveEffectiveMode(autoPrefs, Calendar.MONDAY, 8))

        // Weekend with workWeekdaysOnly=true -> EVENING even at 11:00
        assertEquals(FocusProfileMode.EVENING, FocusScheduleResolver.resolveEffectiveMode(autoPrefs, Calendar.SATURDAY, 11))
        assertEquals(FocusProfileMode.EVENING, FocusScheduleResolver.resolveEffectiveMode(autoPrefs, Calendar.SUNDAY, 11))

        // Weekend with workWeekdaysOnly=false -> WORK at 11:00
        val sevenDayPrefs = autoPrefs.copy(workWeekdaysOnly = false)
        assertEquals(FocusProfileMode.WORK, FocusScheduleResolver.resolveEffectiveMode(sevenDayPrefs, Calendar.SATURDAY, 11))
    }

    @Test
    fun resolveEffectiveMode_overnightShiftHandlesFridayToSaturdayMorningAndPostWeekend() {
        val nightShiftPrefs = LauncherPrefs(
            focusProfileMode = FocusProfileMode.AUTO_SCHEDULE,
            workScheduleStartHour = 22,
            workScheduleEndHour = 7,
            workWeekdaysOnly = true
        )

        // Wednesday 23:00 -> WORK, Thursday 03:00 -> WORK, Thursday 12:00 -> EVENING
        assertEquals(FocusProfileMode.WORK, FocusScheduleResolver.resolveEffectiveMode(nightShiftPrefs, Calendar.WEDNESDAY, 23))
        assertEquals(FocusProfileMode.WORK, FocusScheduleResolver.resolveEffectiveMode(nightShiftPrefs, Calendar.THURSDAY, 3))
        assertEquals(FocusProfileMode.EVENING, FocusScheduleResolver.resolveEffectiveMode(nightShiftPrefs, Calendar.THURSDAY, 12))

        // Friday night 23:00 -> Saturday 02:00 is still Friday's overnight shift -> WORK!
        assertEquals(FocusProfileMode.WORK, FocusScheduleResolver.resolveEffectiveMode(nightShiftPrefs, Calendar.FRIDAY, 23))
        assertEquals(FocusProfileMode.WORK, FocusScheduleResolver.resolveEffectiveMode(nightShiftPrefs, Calendar.SATURDAY, 2))

        // Saturday night 23:00 -> Sunday 02:00 -> Monday 02:00 (Sunday's night) -> EVENING
        assertEquals(FocusProfileMode.EVENING, FocusScheduleResolver.resolveEffectiveMode(nightShiftPrefs, Calendar.SATURDAY, 23))
        assertEquals(FocusProfileMode.EVENING, FocusScheduleResolver.resolveEffectiveMode(nightShiftPrefs, Calendar.MONDAY, 2))
    }

    @Test
    fun resolveEffectiveMode_manualModesAllDayAndIsoDayOfWeekOverload() {
        val manualWork = LauncherPrefs(focusProfileMode = FocusProfileMode.WORK)
        assertEquals(FocusProfileMode.WORK, FocusScheduleResolver.resolveEffectiveMode(manualWork, Calendar.SUNDAY, 23))

        // start == end -> 24h active on weekdays
        val allDayWork = LauncherPrefs(
            focusProfileMode = FocusProfileMode.AUTO_SCHEDULE,
            workScheduleStartHour = 9,
            workScheduleEndHour = 9,
            workWeekdaysOnly = true
        )
        assertEquals(FocusProfileMode.WORK, FocusScheduleResolver.resolveEffectiveMode(allDayWork, DayOfWeek.TUESDAY, 2))
        assertEquals(FocusProfileMode.EVENING, FocusScheduleResolver.resolveEffectiveMode(allDayWork, DayOfWeek.SUNDAY, 14))
        assertEquals(FocusProfileMode.WORK, FocusScheduleResolver.resolveEffectiveModeIso(allDayWork, 1, 14)) // ISO 1 = Monday
        assertEquals(FocusProfileMode.EVENING, FocusScheduleResolver.resolveEffectiveModeIso(allDayWork, 7, 14)) // ISO 7 = Sunday
    }

    @Test
    fun filterFavoritesForFocus_honorsExplicitBucketsAndUserHashTags() {
        // Override Spotify explicitly into WORK bucket and Docs into EVENING bucket
        val workSpotify = spotifyApp.copy(focusBucket = AppFocusBucket.WORK)
        val eveningDocs = docsApp.copy(focusBucket = AppFocusBucket.EVENING)
        val favorites = listOf(slackApp, eveningDocs, workSpotify, gameApp, bankApp)

        val tags = mapOf(
            bankApp.key.componentShortKey() to setOf("финансы", "работа"),
            gameApp.key.componentShortKey() to setOf("игры", "отдых")
        )
        val prefs = LauncherPrefs()

        val workFiltered = FocusScheduleResolver.filterFavoritesForFocus(
            favorites = favorites,
            prefs = prefs,
            tagsByKey = tags,
            effectiveMode = FocusProfileMode.WORK
        )
        assertEquals(
            listOf("Slack", "Spotify", "Финансы"),
            workFiltered.map { it.displayLabel }
        )

        val eveningFiltered = FocusScheduleResolver.filterFavoritesForFocus(
            favorites = favorites,
            prefs = prefs,
            tagsByKey = tags,
            effectiveMode = FocusProfileMode.EVENING
        )
        assertEquals(
            listOf("Документы", "Minecraft"),
            eveningFiltered.map { it.displayLabel }
        )
    }

    @Test
    fun filterFavoritesForFocus_neverReturnsEmptyListWhenFavoritesExist() {
        val onlyGames = listOf(spotifyApp, gameApp)
        val prefs = LauncherPrefs()

        // Even in WORK mode when user only has media/game favorites, gracefully falls back to all favorites
        val fallback = FocusScheduleResolver.filterFavoritesForFocus(
            favorites = onlyGames,
            prefs = prefs,
            tagsByKey = emptyMap(),
            effectiveMode = FocusProfileMode.WORK
        )
        assertEquals(2, fallback.size)
        assertEquals(listOf("Spotify", "Minecraft"), fallback.map { it.displayLabel })
    }

    @Test
    fun filterFavoritesForFocus_minimalModeTop4AndChipBadgeFormatting() {
        val favs = listOf(slackApp, docsApp, spotifyApp, gameApp, bankApp)
        val autoPrefs = LauncherPrefs(focusProfileMode = FocusProfileMode.AUTO_SCHEDULE)

        val minimal = FocusScheduleResolver.filterFavoritesForFocus(
            favorites = favs,
            prefs = autoPrefs,
            effectiveMode = FocusProfileMode.MINIMAL
        )
        assertEquals(4, minimal.size)
        // Ranked by launchCount descending: Spotify(55), Slack(40), Финансы(30), Документы(25)
        assertEquals(listOf("Spotify", "Slack", "Финансы", "Документы"), minimal.map { it.displayLabel })

        assertEquals("Авто · Работа", FocusScheduleResolver.formatActiveChipLabelRu(autoPrefs, FocusProfileMode.WORK))
        assertEquals("Авто · Вечер", FocusScheduleResolver.formatActiveChipLabelRu(autoPrefs, FocusProfileMode.EVENING))
        assertEquals(
            "Мин",
            FocusScheduleResolver.formatActiveChipLabelRu(
                LauncherPrefs(focusProfileMode = FocusProfileMode.MINIMAL),
                FocusProfileMode.MINIMAL
            )
        )
        assertTrue(FocusScheduleResolver.filterFavoritesForFocus(emptyList(), autoPrefs).isEmpty())
    }
}
