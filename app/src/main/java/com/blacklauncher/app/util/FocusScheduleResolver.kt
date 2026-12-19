package com.blacklauncher.app.util

import com.blacklauncher.app.model.AppCategory
import com.blacklauncher.app.model.AppEntry
import com.blacklauncher.app.model.AppFocusBucket
import com.blacklauncher.app.model.FocusProfileMode
import com.blacklauncher.app.model.LauncherPrefs
import java.time.DayOfWeek
import java.util.Calendar
import java.util.Locale

/**
 * Pure JVM-testable Focus Schedule & Context Profile resolver.
 * Supports normal (`9..18`), all-day (`start == end`), and overnight (`22..7`) windows,
 * weekday filtering (including post-midnight overnight shifts), explicit [AppFocusBucket],
 * user `#tags`, [AppCategory] heuristics, and a guaranteed non-empty favorites fallback.
 */
object FocusScheduleResolver {

    private val WORK_TAG_KEYWORDS = setOf(
        "работа", "учёба", "учеба", "финансы", "банк", "почта", "офис", "код",
        "документы", "дело", "бизнес", "инструменты", "календарь", "задачи",
        "work", "study", "finance", "bank", "mail", "office", "dev", "code",
        "docs", "tools", "productivity"
    )

    private val EVENING_TAG_KEYWORDS = setOf(
        "игры", "игра", "медиа", "отдых", "соцсети", "музыка", "видео", "кино",
        "развлечения", "вечер", "хобби", "спорт", "стримы", "фото",
        "games", "game", "media", "relax", "chill", "social", "music", "video",
        "movies", "entertainment", "evening"
    )

    private val ALWAYS_TAG_KEYWORDS = setOf("всегда", "always", "важное")

    private val WORK_PACKAGE_HINTS = listOf(
        "mail", "gmail", "outlook", "protonmail", "slack", "teams", "zoom", "meet",
        "calendar", "docs", "sheets", "slides", "notion", "obsidian", "github", "gitlab",
        "jira", "trello", "todoist", "ticktick", "bank", "sber", "tinkoff", "alfa", "vtb",
        "gosuslugi", "dialer", "phone", "contacts", "chrome", "firefox", "browser", "files"
    )

    private val STRICT_WORK_ONLY_PACKAGE_HINTS = listOf(
        "slack", "teams", "jira", "confluence", "workmail", "gitlab", "zoom"
    )

    /**
     * Resolves active [FocusProfileMode] using current system [Calendar] by default.
     */
    fun resolveEffectiveMode(
        prefs: LauncherPrefs,
        calendar: Calendar = Calendar.getInstance()
    ): FocusProfileMode = resolveEffectiveMode(
        prefs = prefs,
        dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK),
        hourOfDay = calendar.get(Calendar.HOUR_OF_DAY)
    )

    /**
     * Resolves active [FocusProfileMode] using [java.time.DayOfWeek] (ISO Monday..Sunday).
     */
    fun resolveEffectiveMode(
        prefs: LauncherPrefs,
        dayOfWeek: DayOfWeek,
        hourOfDay: Int
    ): FocusProfileMode {
        val calDay = when (dayOfWeek) {
            DayOfWeek.SUNDAY -> Calendar.SUNDAY
            DayOfWeek.MONDAY -> Calendar.MONDAY
            DayOfWeek.TUESDAY -> Calendar.TUESDAY
            DayOfWeek.WEDNESDAY -> Calendar.WEDNESDAY
            DayOfWeek.THURSDAY -> Calendar.THURSDAY
            DayOfWeek.FRIDAY -> Calendar.FRIDAY
            DayOfWeek.SATURDAY -> Calendar.SATURDAY
        }
        return resolveEffectiveMode(prefs, calDay, hourOfDay)
    }

    /**
     * Resolves active [FocusProfileMode] using [Calendar] day-of-week constants
     * ([Calendar.SUNDAY] = 1 .. [Calendar.SATURDAY] = 7) and 24-hour `hourOfDay` (`0..23`).
     */
    fun resolveEffectiveMode(
        prefs: LauncherPrefs,
        dayOfWeek: Int,
        hourOfDay: Int
    ): FocusProfileMode {
        if (prefs.focusProfileMode != FocusProfileMode.AUTO_SCHEDULE) {
            return prefs.focusProfileMode
        }

        val normalizedCalDay = ((dayOfWeek - 1).mod(7)) + 1
        val hour = hourOfDay.coerceIn(0, 23)
        val start = prefs.workScheduleStartHour.coerceIn(0, 23)
        val end = prefs.workScheduleEndHour.coerceIn(0, 23)

        val isWorkTimeAndDay = when {
            start == end -> {
                // 24h all-day active on allowed days
                !prefs.workWeekdaysOnly || isCalendarWeekday(normalizedCalDay)
            }
            start < end -> {
                val dayAllowed = !prefs.workWeekdaysOnly || isCalendarWeekday(normalizedCalDay)
                dayAllowed && (hour in start until end)
            }
            else -> {
                // Overnight shift (e.g. 22..7):
                // - Before midnight (hour >= start): shift started today -> check today's weekday
                // - After midnight (hour < end): shift started yesterday -> check yesterday's weekday
                if (hour >= start) {
                    !prefs.workWeekdaysOnly || isCalendarWeekday(normalizedCalDay)
                } else if (hour < end) {
                    val prevCalDay = if (normalizedCalDay == Calendar.SUNDAY) Calendar.SATURDAY else normalizedCalDay - 1
                    !prefs.workWeekdaysOnly || isCalendarWeekday(prevCalDay)
                } else {
                    false
                }
            }
        }

        return if (isWorkTimeAndDay) FocusProfileMode.WORK else FocusProfileMode.EVENING
    }

    /**
     * Resolves active [FocusProfileMode] when caller passes an ISO-8601 `1..7` day
     * (`1 = Monday` .. `7 = Sunday`).
     */
    fun resolveEffectiveModeIso(
        prefs: LauncherPrefs,
        isoDayOfWeek: Int,
        hourOfDay: Int
    ): FocusProfileMode {
        val iso = ((isoDayOfWeek - 1).mod(7)) + 1
        return resolveEffectiveMode(prefs, DayOfWeek.of(iso), hourOfDay)
    }

    /**
     * Formats the concise chip/header badge for Focus Page (e.g. `"Авто · Работа"` or `"Вечер"`).
     */
    fun formatActiveChipLabelRu(
        prefs: LauncherPrefs,
        effectiveMode: FocusProfileMode = resolveEffectiveMode(prefs)
    ): String {
        return if (prefs.focusProfileMode == FocusProfileMode.AUTO_SCHEDULE) {
            "${FocusProfileMode.AUTO_SCHEDULE.shortRu} · ${effectiveMode.shortRu}"
        } else {
            prefs.focusProfileMode.shortRu
        }
    }

    /**
     * Filters Focus Favorites according to [effectiveMode], honoring explicit [AppFocusBucket],
     * user `#tags`, and [AppCategory] heuristics. Never returns an empty list if non-hidden
     * favorites exist (falls back gracefully to [favorites]).
     */
    fun filterFavoritesForFocus(
        favorites: List<AppEntry>,
        prefs: LauncherPrefs,
        tagsByKey: Map<String, Set<String>> = emptyMap(),
        effectiveMode: FocusProfileMode = resolveEffectiveMode(prefs),
        maxCount: Int = 8
    ): List<AppEntry> {
        val cap = maxCount.coerceAtLeast(1)
        val visible = favorites.filter { !it.isHidden }
        if (visible.isEmpty()) return emptyList()

        val resolved = if (effectiveMode == FocusProfileMode.AUTO_SCHEDULE) {
            resolveEffectiveMode(prefs)
        } else {
            effectiveMode
        }

        return when (resolved) {
            FocusProfileMode.ALL, FocusProfileMode.AUTO_SCHEDULE -> visible.take(cap)

            FocusProfileMode.MINIMAL -> {
                val topCap = minOf(4, cap)
                if (visible.any { it.launchCount > 0 }) {
                    visible.sortedWith(
                        compareByDescending<AppEntry> { it.launchCount }
                            .thenBy { if (it.favoriteRank > 0) it.favoriteRank else Int.MAX_VALUE }
                            .thenBy { it.sortKey }
                    ).take(topCap)
                } else {
                    visible.take(topCap)
                }
            }

            FocusProfileMode.WORK -> {
                val matched = visible.filter { app -> matchesWorkFocus(app, tagsForApp(app, tagsByKey)) }
                (if (matched.isNotEmpty()) matched else visible).take(cap)
            }

            FocusProfileMode.EVENING -> {
                val matched = visible.filter { app -> matchesEveningFocus(app, tagsForApp(app, tagsByKey)) }
                (if (matched.isNotEmpty()) matched else visible).take(cap)
            }
        }
    }

    private fun isCalendarWeekday(calDay: Int): Boolean =
        calDay in Calendar.MONDAY..Calendar.FRIDAY

    private fun tagsForApp(app: AppEntry, tagsByKey: Map<String, Set<String>>): Set<String> {
        if (tagsByKey.isEmpty()) return emptySet()
        val raw = buildSet {
            tagsByKey[app.key.componentShortKey()]?.let { addAll(it) }
            tagsByKey[app.key.flatten()]?.let { addAll(it) }
        }
        if (raw.isEmpty()) return emptySet()
        return raw.mapNotNullTo(LinkedHashSet()) { tag ->
            tag.trim().trimStart('#').trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() }
        }
    }

    private fun matchesWorkFocus(app: AppEntry, tags: Set<String>): Boolean {
        when (app.focusBucket) {
            AppFocusBucket.WORK -> return true
            AppFocusBucket.EVENING -> return false
            AppFocusBucket.ANY -> Unit
        }
        if (tags.any { it in ALWAYS_TAG_KEYWORDS }) return true
        val hasWorkTag = tags.any { t -> WORK_TAG_KEYWORDS.any { kw -> t == kw || t.contains(kw) } }
        val hasEveningTag = tags.any { t -> EVENING_TAG_KEYWORDS.any { kw -> t == kw || t.contains(kw) } }
        if (hasWorkTag) return true
        if (hasEveningTag) return false

        return when (app.category) {
            AppCategory.TOOLS -> true
            AppCategory.MEDIA_GAMES -> false
            AppCategory.SOCIAL -> {
                val pkg = app.key.packageName.lowercase(Locale.ROOT)
                WORK_PACKAGE_HINTS.any { pkg.contains(it) }
            }
            else -> true
        }
    }

    private fun matchesEveningFocus(app: AppEntry, tags: Set<String>): Boolean {
        when (app.focusBucket) {
            AppFocusBucket.EVENING -> return true
            AppFocusBucket.WORK -> return false
            AppFocusBucket.ANY -> Unit
        }
        if (tags.any { it in ALWAYS_TAG_KEYWORDS }) return true
        val hasEveningTag = tags.any { t -> EVENING_TAG_KEYWORDS.any { kw -> t == kw || t.contains(kw) } }
        val hasWorkTag = tags.any { t -> WORK_TAG_KEYWORDS.any { kw -> t == kw || t.contains(kw) } }
        if (hasEveningTag) return true
        if (hasWorkTag) return false

        return when (app.category) {
            AppCategory.MEDIA_GAMES -> true
            AppCategory.SOCIAL -> {
                val pkg = app.key.packageName.lowercase(Locale.ROOT)
                STRICT_WORK_ONLY_PACKAGE_HINTS.none { pkg.contains(it) }
            }
            AppCategory.TOOLS -> false
            else -> true
        }
    }
}
