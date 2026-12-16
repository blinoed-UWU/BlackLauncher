package com.blacklauncher.app

import com.blacklauncher.app.search.MathEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MathEvaluatorTest {

    @Test
    fun evaluatesStandardArithmeticAndPrecedence() {
        assertEquals("1232.5", MathEvaluator.evaluate("1450 * 0.85"))
        assertEquals("145", MathEvaluator.evaluate("(250 + 40) / 2"))
        assertEquals("25", MathEvaluator.evaluate("-15 + 40"))
        assertEquals("14", MathEvaluator.evaluate("2 + 3 * 4"))
        assertEquals("7.5", MathEvaluator.evaluate("15 ÷ 2"))
        assertEquals("3.5", MathEvaluator.evaluate("1,75 × 2"))
    }

    @Test
    fun evaluatesPercentageDiscountsAndMarkups() {
        assertEquals("2975", MathEvaluator.evaluate("3500 - 15%"))
        assertEquals("1200", MathEvaluator.evaluate("1000 + 20%"))
        assertEquals("700", MathEvaluator.evaluate("20% * 3500"))
        assertEquals("525", MathEvaluator.evaluate("3500 * 15%"))
    }

    @Test
    fun rejectsInvalidOrNonMathInputsSafely() {
        assertNull(MathEvaluator.evaluate("10 / 0"))
        assertNull(MathEvaluator.evaluate("10 % 0"))
        assertNull(MathEvaluator.evaluate("Telegram"))
        assertNull(MathEvaluator.evaluate("42"))
        assertNull(MathEvaluator.evaluate("-42"))
        assertNull(MathEvaluator.evaluate("2x4"))
        assertNull(MathEvaluator.evaluate("(2 + 3"))
    }
}
