package com.blacklauncher.app.search

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.abs

data class ConversionResult(
    val formattedInput: String,
    val formattedOutput: String,
    val rawValue: String
)

object UnitConverter {

    private enum class Dimension { LENGTH, MASS, DATA, TEMP }

    private data class UnitDef(
        val dim: Dimension,
        val factorToBase: Double,
        val displayRu: String
    )

    private val units: Map<String, UnitDef> = mapOf(
        // Length (base: meters)
        "m" to UnitDef(Dimension.LENGTH, 1.0, "м"),
        "м" to UnitDef(Dimension.LENGTH, 1.0, "м"),
        "km" to UnitDef(Dimension.LENGTH, 1000.0, "км"),
        "км" to UnitDef(Dimension.LENGTH, 1000.0, "км"),
        "cm" to UnitDef(Dimension.LENGTH, 0.01, "см"),
        "см" to UnitDef(Dimension.LENGTH, 0.01, "см"),
        "mm" to UnitDef(Dimension.LENGTH, 0.001, "мм"),
        "мм" to UnitDef(Dimension.LENGTH, 0.001, "мм"),
        "mi" to UnitDef(Dimension.LENGTH, 1609.344, "миль"),
        "mile" to UnitDef(Dimension.LENGTH, 1609.344, "миль"),
        "miles" to UnitDef(Dimension.LENGTH, 1609.344, "миль"),
        "миль" to UnitDef(Dimension.LENGTH, 1609.344, "миль"),
        "мили" to UnitDef(Dimension.LENGTH, 1609.344, "миль"),
        "ft" to UnitDef(Dimension.LENGTH, 0.3048, "фут"),
        "фут" to UnitDef(Dimension.LENGTH, 0.3048, "фут"),
        "in" to UnitDef(Dimension.LENGTH, 0.0254, "дюйм"),
        "дюйм" to UnitDef(Dimension.LENGTH, 0.0254, "дюйм"),

        // Mass (base: grams)
        "g" to UnitDef(Dimension.MASS, 1.0, "г"),
        "г" to UnitDef(Dimension.MASS, 1.0, "г"),
        "kg" to UnitDef(Dimension.MASS, 1000.0, "кг"),
        "кг" to UnitDef(Dimension.MASS, 1000.0, "кг"),
        "lb" to UnitDef(Dimension.MASS, 453.59237, "фунт"),
        "lbs" to UnitDef(Dimension.MASS, 453.59237, "фунт"),
        "фунт" to UnitDef(Dimension.MASS, 453.59237, "фунт"),
        "фунты" to UnitDef(Dimension.MASS, 453.59237, "фунт"),
        "фунтов" to UnitDef(Dimension.MASS, 453.59237, "фунт"),
        "oz" to UnitDef(Dimension.MASS, 28.349523125, "унц"),

        // Digital storage (base: bytes, binary 1024)
        "kb" to UnitDef(Dimension.DATA, 1024.0, "КБ"),
        "кб" to UnitDef(Dimension.DATA, 1024.0, "КБ"),
        "mb" to UnitDef(Dimension.DATA, 1024.0 * 1024.0, "МБ"),
        "мб" to UnitDef(Dimension.DATA, 1024.0 * 1024.0, "МБ"),
        "gb" to UnitDef(Dimension.DATA, 1024.0 * 1024.0 * 1024.0, "ГБ"),
        "гб" to UnitDef(Dimension.DATA, 1024.0 * 1024.0 * 1024.0, "ГБ"),
        "tb" to UnitDef(Dimension.DATA, 1024.0 * 1024.0 * 1024.0 * 1024.0, "ТБ"),
        "тб" to UnitDef(Dimension.DATA, 1024.0 * 1024.0 * 1024.0 * 1024.0, "ТБ"),

        // Temperature
        "c" to UnitDef(Dimension.TEMP, 1.0, "°C"),
        "°c" to UnitDef(Dimension.TEMP, 1.0, "°C"),
        "с" to UnitDef(Dimension.TEMP, 1.0, "°C"),
        "f" to UnitDef(Dimension.TEMP, 2.0, "°F"),
        "°f" to UnitDef(Dimension.TEMP, 2.0, "°F"),
        "k" to UnitDef(Dimension.TEMP, 3.0, "K")
    )

    private val QUERY_REGEX = Regex(
        """^\s*([+-]?\d+(?:[.,]\d+)?)\s*([a-zA-Zа-яА-Я°]+)\s+(?:to|in|в|=|->)\s*([a-zA-Zа-яА-Я°]+)\s*$""",
        RegexOption.IGNORE_CASE
    )

    fun evaluate(rawQuery: String): ConversionResult? {
        val m = QUERY_REGEX.matchEntire(rawQuery) ?: return null
        val value = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        val fromKey = m.groupValues[2].lowercase(Locale.ROOT)
        val toKey = m.groupValues[3].lowercase(Locale.ROOT)

        val from = units[fromKey] ?: return null
        val to = units[toKey] ?: return null
        if (from.dim != to.dim || from.displayRu == to.displayRu) return null

        val converted = if (from.dim == Dimension.TEMP) {
            convertTemperature(value, from.displayRu, to.displayRu) ?: return null
        } else {
            (value * from.factorToBase) / to.factorToBase
        }

        if (converted.isNaN() || converted.isInfinite()) return null
        val rawStr = formatNum(converted)
        val inStr = "${formatNum(value)} ${from.displayRu}"
        val outStr = "$rawStr ${to.displayRu}"
        return ConversionResult(inStr, outStr, rawStr)
    }

    private fun convertTemperature(value: Double, from: String, to: String): Double? {
        val celsius = when (from) {
            "°C" -> value
            "°F" -> (value - 32.0) * 5.0 / 9.0
            "K" -> value - 273.15
            else -> return null
        }
        return when (to) {
            "°C" -> celsius
            "°F" -> celsius * 9.0 / 5.0 + 32.0
            "K" -> celsius + 273.15
            else -> null
        }
    }

    private fun formatNum(v: Double): String {
        val clean = if (abs(v) < 1e-12) 0.0 else v
        return BigDecimal.valueOf(clean)
            .setScale(4, RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
    }
}
