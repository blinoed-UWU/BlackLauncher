package com.blacklauncher.app.search

import com.blacklauncher.app.util.AdaptivePaletteExtractor
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

sealed class QuickAction {
    data class DialAndSms(val phone: String) : QuickAction()
    data object ToggleTorch : QuickAction()
    data object OpenWifiPanel : QuickAction()
    data object OpenBluetooth : QuickAction()
    data object OpenBattery : QuickAction()
    data object OpenStorage : QuickAction()
    data object ToggleZenMode : QuickAction()
}

enum class OmniboxToolKind {
    HEX_COLOR,
    BASE_CONVERTER,
    DATE_CALC,
    QUICK_NOTE
}

data class OmniboxToolResult(
    val kind: OmniboxToolKind,
    val title: String,
    val subtitle: String,
    val copyValue: String,
    val previewColor: Int? = null,
    val noteToAppend: String? = null
)

object QuickCommandEngine {

    private val PHONE_REGEX = Regex("""^\+?[\d][\d\s\-()]{5,18}$""")
    private val HEX_COLOR_REGEX = Regex("""^#([0-9A-Fa-f]{6})$""")
    private val HEX_LITERAL_REGEX = Regex("""^0[xX]([0-9A-Fa-f_]{1,15})$""")
    private val BIN_LITERAL_REGEX = Regex("""^0[bB]([01_]{1,62})$""")
    private val HEX_CMD_REGEX = Regex("""^hex\s+(\d{1,18})$""", RegexOption.IGNORE_CASE)
    private val BIN_CMD_REGEX = Regex("""^bin\s+(\d{1,18})$""", RegexOption.IGNORE_CASE)
    private val DEC_CMD_REGEX = Regex(
        """^dec\s+(0[xX][0-9A-Fa-f_]{1,15}|0[bB][01_]{1,62}|[0-9A-Fa-f]{1,15})$""",
        RegexOption.IGNORE_CASE
    )
    private val DATE_OFFSET_REGEX = Regex(
        """^(?:дата|date|сегодня|today)\s*([+-])\s*(\d{1,5})$""",
        RegexOption.IGNORE_CASE
    )
    private val DAYS_UNTIL_ISO_REGEX = Regex(
        """^(?:дней\s+до|до|days\s+until|days\s+to)\s+(\d{4})-(\d{1,2})-(\d{1,2})$""",
        RegexOption.IGNORE_CASE
    )
    private val DAYS_UNTIL_RU_REGEX = Regex(
        """^(?:дней\s+до|до|days\s+until|days\s+to)\s+(\d{1,2})\.(\d{1,2})\.(\d{4})$""",
        RegexOption.IGNORE_CASE
    )
    private val NOTE_PREFIX_REGEX = Regex(
        """^(?:заметка|note)\s*(?::\s*|\s+)(.+)$""",
        RegexOption.IGNORE_CASE
    )

    private val MONTHS_RU = arrayOf(
        "янв", "фев", "мар", "апр", "мая", "июн",
        "июл", "авг", "сен", "окт", "ноя", "дек"
    )
    private val WEEKDAYS_RU = arrayOf(
        "Понедельник", "Вторник", "Среда", "Четверг",
        "Пятница", "Суббота", "Воскресенье"
    )

    fun match(rawQuery: String): QuickAction? {
        val q = rawQuery.trim()
        if (q.isEmpty()) return null

        // Direct phone number detection (skip if it's a math expression)
        if (PHONE_REGEX.matches(q) && MathEvaluator.evaluate(q) == null) {
            val digits = q.filter { it.isDigit() || it == '+' }
            val digitCount = digits.count { it.isDigit() }
            if (digitCount in 6..15) {
                return QuickAction.DialAndSms(digits)
            }
        }

        val lower = q.lowercase(Locale.ROOT)
        return when {
            lower == "фонарик" || lower == "фонарь" || lower == "torch" || lower == "flash" || lower == "свет" ->
                QuickAction.ToggleTorch
            lower == "wifi" || lower == "wi-fi" || lower == "вайфай" || lower == "интернет" || lower == "сеть" ->
                QuickAction.OpenWifiPanel
            lower == "bluetooth" || lower == "блютуз" || lower == "бт" ->
                QuickAction.OpenBluetooth
            lower == "батарея" || lower == "аккумулятор" || lower == "battery" ->
                QuickAction.OpenBattery
            lower == "память" || lower == "хранилище" || lower == "storage" ->
                QuickAction.OpenStorage
            lower == "дзен" || lower == "zen" || lower == "фокус" ->
                QuickAction.ToggleZenMode
            else -> null
        }
    }

    /**
     * Evaluates pure-offline Power Omnibox tools:
     * - Quick Note append (`+ купить молоко`, `заметка: позвонить`)
     * - Hex Color Inspector (`#00E5FF`, `#FF5722`) with RGB, HSL, OLED contrast, and `previewColor`
     * - Base Converter (`0xff`, `hex 255`, `bin 42`, `0b101010`, `dec 0xff`)
     * - Date Calculator (`дата +14`, `date +7`, `дней до 2027-01-01`)
     */
    fun evaluateTool(rawQuery: String, today: LocalDate = LocalDate.now()): OmniboxToolResult? {
        val q = rawQuery.trim()
        if (q.isEmpty()) return null

        matchQuickNote(q)?.let { return it }
        matchHexColor(q)?.let { return it }
        matchBaseConverter(q)?.let { return it }
        matchDateCalc(q, today)?.let { return it }
        return null
    }

    private fun matchQuickNote(q: String): OmniboxToolResult? {
        if (q.startsWith("+ ") && MathEvaluator.evaluate(q) == null) {
            val body = q.substring(2).trim()
            if (body.isNotEmpty()) {
                return OmniboxToolResult(
                    kind = OmniboxToolKind.QUICK_NOTE,
                    title = body,
                    subtitle = "Добавить в быструю заметку на Фокус-экран",
                    copyValue = body,
                    previewColor = null,
                    noteToAppend = body
                )
            }
        }

        NOTE_PREFIX_REGEX.matchEntire(q)?.let { m ->
            val body = m.groupValues[1].trim()
            if (body.isNotEmpty()) {
                return OmniboxToolResult(
                    kind = OmniboxToolKind.QUICK_NOTE,
                    title = body,
                    subtitle = "Добавить в быструю заметку на Фокус-экран",
                    copyValue = body,
                    previewColor = null,
                    noteToAppend = body
                )
            }
        }
        return null
    }

    private fun matchHexColor(q: String): OmniboxToolResult? {
        val m = HEX_COLOR_REGEX.matchEntire(q) ?: return null
        val hexUpper = m.groupValues[1].uppercase(Locale.ROOT)
        val rgb = hexUpper.toIntOrNull(16) ?: return null
        val r = (rgb ushr 16) and 0xFF
        val g = (rgb ushr 8) and 0xFF
        val b = rgb and 0xFF
        val argb = (0xFF000000L or rgb.toLong()).toInt()
        val hsl = AdaptivePaletteExtractor.rgbToHsl(r, g, b)
        val contrast = AdaptivePaletteExtractor.contrastRatioAgainstBlack(argb)
        val contrastStr = String.format(Locale.US, "%.1f:1", contrast)
        val grade = when {
            contrast >= 7.0 -> "AAA"
            contrast >= 4.5 -> "AA"
            else -> "низкий"
        }
        return OmniboxToolResult(
            kind = OmniboxToolKind.HEX_COLOR,
            title = "#$hexUpper • RGB($r, $g, $b)",
            subtitle = "HSL(${hsl[0]}°, ${hsl[1]}%, ${hsl[2]}%) • OLED $contrastStr ($grade)",
            copyValue = "#$hexUpper",
            previewColor = argb
        )
    }

    private fun matchBaseConverter(q: String): OmniboxToolResult? {
        HEX_LITERAL_REGEX.matchEntire(q)?.let { m ->
            val digits = m.groupValues[1].replace("_", "")
            val value = digits.toLongOrNull(16) ?: return null
            return formatFromBase(value, primary = value.toString(10), showDecInSubtitle = false)
        }

        BIN_LITERAL_REGEX.matchEntire(q)?.let { m ->
            val digits = m.groupValues[1].replace("_", "")
            val value = digits.toLongOrNull(2) ?: return null
            return formatFromBase(value, primary = value.toString(10), showDecInSubtitle = false)
        }

        HEX_CMD_REGEX.matchEntire(q)?.let { m ->
            val value = m.groupValues[1].toLongOrNull(10) ?: return null
            val hexStr = "0x${value.toString(16).uppercase(Locale.ROOT)}"
            return OmniboxToolResult(
                kind = OmniboxToolKind.BASE_CONVERTER,
                title = hexStr,
                subtitle = "DEC $value • BIN 0b${value.toString(2)}",
                copyValue = hexStr
            )
        }

        BIN_CMD_REGEX.matchEntire(q)?.let { m ->
            val value = m.groupValues[1].toLongOrNull(10) ?: return null
            val binStr = "0b${value.toString(2)}"
            return OmniboxToolResult(
                kind = OmniboxToolKind.BASE_CONVERTER,
                title = binStr,
                subtitle = "DEC $value • HEX 0x${value.toString(16).uppercase(Locale.ROOT)}",
                copyValue = binStr
            )
        }

        DEC_CMD_REGEX.matchEntire(q)?.let { m ->
            val raw = m.groupValues[1].replace("_", "")
            val value = when {
                raw.startsWith("0x", ignoreCase = true) -> raw.substring(2).toLongOrNull(16)
                raw.startsWith("0b", ignoreCase = true) -> raw.substring(2).toLongOrNull(2)
                else -> raw.toLongOrNull(16)
            } ?: return null
            return formatFromBase(value, primary = value.toString(10), showDecInSubtitle = false)
        }

        return null
    }

    private fun formatFromBase(value: Long, primary: String, showDecInSubtitle: Boolean): OmniboxToolResult {
        val hex = "0x${value.toString(16).uppercase(Locale.ROOT)}"
        val bin = "0b${value.toString(2)}"
        val sub = if (showDecInSubtitle) "DEC $value • HEX $hex • BIN $bin" else "HEX $hex • BIN $bin"
        return OmniboxToolResult(
            kind = OmniboxToolKind.BASE_CONVERTER,
            title = primary,
            subtitle = sub,
            copyValue = primary
        )
    }

    private fun matchDateCalc(q: String, today: LocalDate): OmniboxToolResult? {
        DATE_OFFSET_REGEX.matchEntire(q)?.let { m ->
            val mag = m.groupValues[2].toLongOrNull() ?: return null
            if (mag > 36_500L) return null
            val delta = if (m.groupValues[1] == "-") -mag else mag
            val target = today.plusDays(delta)
            val iso = formatIso(target)
            val signStr = if (delta >= 0) "+$delta" else "$delta"
            return OmniboxToolResult(
                kind = OmniboxToolKind.DATE_CALC,
                title = "${formatDateRu(target)} (${weekdayRu(target)})",
                subtitle = "$signStr дн. от ${formatIso(today)} • $iso",
                copyValue = iso
            )
        }

        val targetDate = parseTargetDate(q) ?: return null
        val days = ChronoUnit.DAYS.between(today, targetDate)
        val prettyTarget = "${formatDateRu(targetDate)} (${weekdayRu(targetDate)})"
        val (title, subtitle) = when {
            days > 0L -> "$days ${pluralDaysRu(days)}" to "До $prettyTarget"
            days == 0L -> "Сегодня (0 дней)" to prettyTarget
            else -> {
                val absDays = -days
                "$absDays ${pluralDaysRu(absDays)} назад" to prettyTarget
            }
        }
        return OmniboxToolResult(
            kind = OmniboxToolKind.DATE_CALC,
            title = title,
            subtitle = subtitle,
            copyValue = days.toString()
        )
    }

    private fun parseTargetDate(q: String): LocalDate? {
        DAYS_UNTIL_ISO_REGEX.matchEntire(q)?.let { m ->
            val y = m.groupValues[1].toIntOrNull() ?: return null
            val mo = m.groupValues[2].toIntOrNull() ?: return null
            val d = m.groupValues[3].toIntOrNull() ?: return null
            return runCatching { LocalDate.of(y, mo, d) }.getOrNull()
        }
        DAYS_UNTIL_RU_REGEX.matchEntire(q)?.let { m ->
            val d = m.groupValues[1].toIntOrNull() ?: return null
            val mo = m.groupValues[2].toIntOrNull() ?: return null
            val y = m.groupValues[3].toIntOrNull() ?: return null
            return runCatching { LocalDate.of(y, mo, d) }.getOrNull()
        }
        return null
    }

    private fun formatIso(date: LocalDate): String =
        String.format(Locale.US, "%04d-%02d-%02d", date.year, date.monthValue, date.dayOfMonth)

    private fun formatDateRu(date: LocalDate): String =
        "${date.dayOfMonth} ${MONTHS_RU[date.monthValue - 1]} ${date.year}"

    private fun weekdayRu(date: LocalDate): String =
        WEEKDAYS_RU[date.dayOfWeek.value - 1]

    private fun pluralDaysRu(n: Long): String {
        val mod100 = (n % 100L).toInt()
        val mod10 = (n % 10L).toInt()
        return when {
            mod100 in 11..14 -> "дней"
            mod10 == 1 -> "день"
            mod10 in 2..4 -> "дня"
            else -> "дней"
        }
    }
}
