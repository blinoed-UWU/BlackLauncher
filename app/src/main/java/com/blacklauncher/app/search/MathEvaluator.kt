package com.blacklauncher.app.search

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

object MathEvaluator {

    private val PERCENT_ADD_SUB = Regex("""^([+-]?\d+(?:\.\d+)?)([+-])(\d+(?:\.\d+)?)%$""")
    private val PERCENT_MUL = Regex("""^(\d+(?:\.\d+)?)%\*(\d+(?:\.\d+)?)$""")
    private val MUL_PERCENT = Regex("""^(\d+(?:\.\d+)?)\*(\d+(?:\.\d+)?)%$""")

    fun evaluate(rawQuery: String): String? {
        val normalized = rawQuery
            .trim()
            .replace('×', '*')
            .replace('÷', '/')
            .replace(',', '.')
            .replace(" ", "")

        if (normalized.length < 3 || normalized.length > 64) return null

        // Everyday percentage shortcuts: "3500 - 15%", "1000 + 20%", "20% * 3500"
        PERCENT_ADD_SUB.matchEntire(normalized)?.let { m ->
            val base = m.groupValues[1].toDoubleOrNull() ?: return null
            val op = m.groupValues[2]
            val pct = m.groupValues[3].toDoubleOrNull() ?: return null
            val delta = base * (pct / 100.0)
            return formatResult(if (op == "+") base + delta else base - delta)
        }
        PERCENT_MUL.matchEntire(normalized)?.let { m ->
            val pct = m.groupValues[1].toDoubleOrNull() ?: return null
            val base = m.groupValues[2].toDoubleOrNull() ?: return null
            return formatResult(base * (pct / 100.0))
        }
        MUL_PERCENT.matchEntire(normalized)?.let { m ->
            val base = m.groupValues[1].toDoubleOrNull() ?: return null
            val pct = m.groupValues[2].toDoubleOrNull() ?: return null
            return formatResult(base * (pct / 100.0))
        }

        var hasOperator = false
        var hasDigit = false
        for (i in normalized.indices) {
            val ch = normalized[i]
            when {
                ch.isDigit() -> hasDigit = true
                ch == '+' || ch == '-' || ch == '*' || ch == '/' || ch == '%' -> {
                    if (i > 0) hasOperator = true
                }
                ch == '(' || ch == ')' || ch == '.' -> Unit
                else -> return null
            }
        }
        if (!hasDigit || !hasOperator) return null

        val parser = ExprParser(normalized)
        val value = runCatching {
            val result = parser.parseExpression()
            if (!parser.isEnd()) return null
            result
        }.getOrNull() ?: return null

        if (value.isNaN() || value.isInfinite()) return null
        return formatResult(value)
    }

    private fun formatResult(value: Double): String {
        val clean = if (abs(value) < 1e-12) 0.0 else value
        val bd = BigDecimal.valueOf(clean)
            .setScale(6, RoundingMode.HALF_UP)
            .stripTrailingZeros()
        return bd.toPlainString()
    }

    private class ExprParser(private val s: String) {
        private var pos = 0

        fun isEnd(): Boolean = pos >= s.length

        fun parseExpression(): Double {
            var left = parseTerm()
            while (pos < s.length) {
                when (s[pos]) {
                    '+' -> {
                        pos++
                        left += parseTerm()
                    }
                    '-' -> {
                        pos++
                        left -= parseTerm()
                    }
                    else -> break
                }
            }
            return left
        }

        private fun parseTerm(): Double {
            var left = parseUnary()
            while (pos < s.length) {
                when (s[pos]) {
                    '*' -> {
                        pos++
                        left *= parseUnary()
                    }
                    '/' -> {
                        pos++
                        val divisor = parseUnary()
                        if (divisor == 0.0) throw ArithmeticException("Division by zero")
                        left /= divisor
                    }
                    '%' -> {
                        pos++
                        val divisor = parseUnary()
                        if (divisor == 0.0) throw ArithmeticException("Modulo by zero")
                        left %= divisor
                    }
                    else -> break
                }
            }
            return left
        }

        private fun parseUnary(): Double {
            if (pos >= s.length) throw IllegalArgumentException("Unexpected end")
            return when (s[pos]) {
                '+' -> {
                    pos++
                    parseUnary()
                }
                '-' -> {
                    pos++
                    -parseUnary()
                }
                else -> parsePrimary()
            }
        }

        private fun parsePrimary(): Double {
            if (pos >= s.length) throw IllegalArgumentException("Unexpected end")
            if (s[pos] == '(') {
                pos++
                val v = parseExpression()
                if (pos >= s.length || s[pos] != ')') {
                    throw IllegalArgumentException("Missing ')'")
                }
                pos++
                return v
            }
            val start = pos
            var seenDot = false
            while (pos < s.length) {
                val ch = s[pos]
                if (ch.isDigit()) {
                    pos++
                } else if (ch == '.' && !seenDot) {
                    seenDot = true
                    pos++
                } else {
                    break
                }
            }
            if (pos == start) throw IllegalArgumentException("Expected number")
            return s.substring(start, pos).toDouble()
        }
    }
}
