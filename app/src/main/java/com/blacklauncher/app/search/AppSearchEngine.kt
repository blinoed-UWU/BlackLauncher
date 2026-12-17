package com.blacklauncher.app.search

import com.blacklauncher.app.model.AppEntry
import java.util.Locale

object AppSearchEngine {

    private const val EN_LAYOUT = "qwertyuiop[]asdfghjkl;'zxcvbnm,."
    private const val RU_LAYOUT = "йцукенгшщзхъфывапролджэячсмитьбю"

    private val enToRuKeyboard: Map<Char, Char> = buildMap {
        for (i in EN_LAYOUT.indices) {
            put(EN_LAYOUT[i], RU_LAYOUT[i])
        }
    }

    private val ruToEnKeyboard: Map<Char, Char> = buildMap {
        for (i in RU_LAYOUT.indices) {
            put(RU_LAYOUT[i], EN_LAYOUT[i])
        }
    }

    private val cyrToLat: Map<Char, String> = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d",
        'е' to "e", 'ё' to "e", 'ж' to "zh", 'з' to "z", 'и' to "i",
        'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n",
        'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t",
        'у' to "u", 'ф' to "f", 'х' to "h", 'ц' to "ts", 'ч' to "ch",
        'ш' to "sh", 'щ' to "sch", 'ъ' to "", 'ы' to "y", 'ь' to "",
        'э' to "e", 'ю' to "yu", 'я' to "ya"
    )

    private data class IndexedTargets(
        val displayLower: String,
        val rawLower: String,
        val translitLower: String
    )

    private val tokenCache = object : LinkedHashMap<String, IndexedTargets>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, IndexedTargets>?): Boolean {
            return size > 512
        }
    }

    @Synchronized
    private fun targetsFor(app: AppEntry): IndexedTargets {
        val cacheKey = "${app.key.flatten()}|${app.displayLabel}"
        tokenCache[cacheKey]?.let { return it }
        val loc = Locale.getDefault()
        val displayLower = app.displayLabel.lowercase(loc)
        val rawLower = app.label.lowercase(loc)
        val created = IndexedTargets(
            displayLower = displayLower,
            rawLower = rawLower,
            translitLower = transliterateRuToEn(displayLower)
        )
        tokenCache[cacheKey] = created
        return created
    }

    /**
     * Searches visible apps by name (including keyboard-layout typo correction and RU->EN translit)
     * and optional user tags (`tagsByKey` keyed by `ComponentKey.componentShortKey()` or `ComponentKey.flatten()`).
     *
     * Queries starting with `#` filter strictly by tag (supporting prefix/substring/layout/translit matching,
     * plus optional secondary name filter after a space, e.g. `#работа телег`).
     * Normal queries also match and boost apps whose tags match the query.
     */
    fun search(
        apps: List<AppEntry>,
        rawQuery: String,
        tagsByKey: Map<String, Set<String>> = emptyMap()
    ): List<AppEntry> {
        val q = rawQuery.trim().lowercase(Locale.getDefault())
        val visible = apps.filter { !it.isHidden }
        if (q.isEmpty()) return visible

        if (q.startsWith("#")) {
            return searchByHashTag(visible, q.substring(1).trim(), tagsByKey)
        }

        val queryVariants = buildQueryVariants(q)
        val scored = ArrayList<Pair<Int, AppEntry>>()

        for (app in visible) {
            val idx = targetsFor(app)
            val bestNameScore = scoreName(idx, queryVariants)
            val bestTagScore = if (tagsByKey.isNotEmpty()) {
                scoreTags(tagsFor(app, tagsByKey), queryVariants)
            } else {
                Int.MAX_VALUE
            }

            val combinedScore = combineNameAndTagScore(bestNameScore, bestTagScore)
            if (combinedScore < Int.MAX_VALUE) {
                scored.add(combinedScore to app)
            }
        }

        scored.sortWith(
            compareBy<Pair<Int, AppEntry>> { it.first }
                .thenByDescending { it.second.launchCount }
                .thenBy { it.second.sortKey }
        )
        return scored.map { it.second }
    }

    /**
     * Filters visible apps matching the exact normalized [rawTag] (ideal for `#tag` chip selection).
     */
    fun filterByTag(
        apps: List<AppEntry>,
        rawTag: String,
        tagsByKey: Map<String, Set<String>>
    ): List<AppEntry> {
        val target = rawTag.trim().trimStart('#').trim().lowercase(Locale.ROOT)
        val visible = apps.filter { !it.isHidden }
        if (target.isEmpty()) return visible
        return visible
            .filter { app -> tagsFor(app, tagsByKey).any { it == target } }
            .sortedWith(compareByDescending<AppEntry> { it.launchCount }.thenBy { it.sortKey })
    }

    private fun searchByHashTag(
        visible: List<AppEntry>,
        afterHash: String,
        tagsByKey: Map<String, Set<String>>
    ): List<AppEntry> {
        if (tagsByKey.isEmpty()) return emptyList()

        if (afterHash.isEmpty()) {
            return visible
                .filter { tagsFor(it, tagsByKey).isNotEmpty() }
                .sortedWith(compareByDescending<AppEntry> { it.launchCount }.thenBy { it.sortKey })
        }

        val spaceIdx = afterHash.indexOfFirst { it.isWhitespace() }
        val tagToken = if (spaceIdx >= 0) afterHash.substring(0, spaceIdx) else afterHash
        val nameFilter = if (spaceIdx >= 0) afterHash.substring(spaceIdx + 1).trim() else ""

        val tagVariants = buildQueryVariants(tagToken)
        val nameVariants = if (nameFilter.isNotEmpty()) buildQueryVariants(nameFilter) else emptyList()

        val scored = ArrayList<Pair<Int, AppEntry>>()
        for (app in visible) {
            val appTags = tagsFor(app, tagsByKey)
            if (appTags.isEmpty()) continue
            val tagScore = scoreTags(appTags, tagVariants)
            if (tagScore == Int.MAX_VALUE) continue

            if (nameVariants.isNotEmpty()) {
                val nameScore = scoreName(targetsFor(app), nameVariants)
                if (nameScore == Int.MAX_VALUE) continue
                scored.add((tagScore * 10 + nameScore) to app)
            } else {
                scored.add(tagScore to app)
            }
        }

        scored.sortWith(
            compareBy<Pair<Int, AppEntry>> { it.first }
                .thenByDescending { it.second.launchCount }
                .thenBy { it.second.sortKey }
        )
        return scored.map { it.second }
    }

    private fun buildQueryVariants(q: String): List<String> = linkedSetOf(
        q,
        swapKeyboardLayout(q, enToRuKeyboard),
        swapKeyboardLayout(q, ruToEnKeyboard),
        transliterateRuToEn(q)
    ).filter { it.isNotEmpty() }

    private fun tagsFor(app: AppEntry, tagsByKey: Map<String, Set<String>>): List<String> {
        val raw = tagsByKey[app.key.flatten()] ?: tagsByKey[app.key.componentShortKey()] ?: return emptyList()
        if (raw.isEmpty()) return emptyList()
        return raw.mapNotNull { t ->
            t.trim().trimStart('#').trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() }
        }
    }

    private fun scoreName(idx: IndexedTargets, queryVariants: List<String>): Int {
        var bestScore = Int.MAX_VALUE
        for (qv in queryVariants) {
            val s1 = scoreMatch(idx.displayLower, qv)
            if (s1 < bestScore) bestScore = s1
            if (bestScore > 0) {
                val s2 = scoreMatch(idx.rawLower, qv)
                if (s2 < bestScore) bestScore = s2
            }
            if (bestScore > 0) {
                val s3 = scoreMatch(idx.translitLower, qv)
                if (s3 < bestScore) bestScore = s3
            }
        }
        return bestScore
    }

    private fun scoreTags(tags: List<String>, queryVariants: List<String>): Int {
        var best = Int.MAX_VALUE
        for (tag in tags) {
            val tagTranslit = transliterateRuToEn(tag)
            for (qv in queryVariants) {
                val s1 = scoreMatch(tag, qv)
                if (s1 < best) best = s1
                if (best > 0) {
                    val s2 = scoreMatch(tagTranslit, qv)
                    if (s2 < best) best = s2
                }
            }
        }
        return best
    }

    private fun combineNameAndTagScore(nameScore: Int, tagScore: Int): Int {
        val hasTagBoost = tagScore < Int.MAX_VALUE
        return when (nameScore) {
            0 -> if (hasTagBoost) 0 else 1
            1 -> if (hasTagBoost) 2 else 3
            2 -> if (tagScore == 0) 4 else if (hasTagBoost) 5 else 6
            3 -> when {
                tagScore == 0 -> 4
                tagScore == 1 -> 7
                hasTagBoost -> 8
                else -> 9
            }
            else -> when (tagScore) {
                0 -> 4
                1 -> 7
                2, 3 -> 10
                else -> Int.MAX_VALUE
            }
        }
    }

    private fun scoreMatch(target: String, query: String): Int {
        if (target == query) return 0
        if (target.startsWith(query)) return 1
        val idx = target.indexOf(query)
        if (idx < 0) return Int.MAX_VALUE
        val prev = target[idx - 1]
        return if (prev == ' ' || prev == '-' || prev == '_' || prev == '.') 2 else 3
    }

    fun swapKeyboardLayout(text: String, table: Map<Char, Char>): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            sb.append(table[ch] ?: ch)
        }
        return sb.toString()
    }

    fun transliterateRuToEn(text: String): String {
        val sb = StringBuilder(text.length + 4)
        for (ch in text) {
            sb.append(cyrToLat[ch] ?: ch)
        }
        return sb.toString()
    }
}
