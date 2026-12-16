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

    fun search(apps: List<AppEntry>, rawQuery: String): List<AppEntry> {
        val q = rawQuery.trim().lowercase(Locale.getDefault())
        val visible = apps.filter { !it.isHidden }
        if (q.isEmpty()) return visible

        val queryVariants = linkedSetOf(
            q,
            swapKeyboardLayout(q, enToRuKeyboard),
            swapKeyboardLayout(q, ruToEnKeyboard),
            transliterateRuToEn(q)
        ).filter { it.isNotEmpty() }

        val scored = ArrayList<Pair<Int, AppEntry>>()
        for (app in visible) {
            val idx = targetsFor(app)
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
            if (bestScore < Int.MAX_VALUE) {
                scored.add(bestScore to app)
            }
        }

        scored.sortWith(
            compareBy<Pair<Int, AppEntry>> { it.first }
                .thenByDescending { it.second.launchCount }
                .thenBy { it.second.sortKey }
        )
        return scored.map { it.second }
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
