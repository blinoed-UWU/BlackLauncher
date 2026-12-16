package com.blacklauncher.app.search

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

object QuickCommandEngine {

    private val PHONE_REGEX = Regex("""^\+?[\d][\d\s\-()]{5,18}$""")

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
}
