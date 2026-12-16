package com.blacklauncher.app

import com.blacklauncher.app.model.LauncherPrefs
import com.blacklauncher.app.neural.ExtensionKind
import com.blacklauncher.app.neural.ExtensionValidator
import com.blacklauncher.app.neural.LocalNeuralComposer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NeuralStudioTest {

    @Test
    fun localComposer_synthesizesPomodoroHabitChecklistCommandAutomationAndTheme() {
        val pomo = LocalNeuralComposer.synthesizeFromPrompt("Сделай таймер помодоро на 40 минут с изумрудным цветом")
        assertEquals(ExtensionKind.MICRO_WIDGET, pomo.kind)
        assertTrue(pomo.configJson.contains("POMODORO_TIMER"))
        assertTrue(pomo.configJson.contains("40"))
        assertEquals("#34D399", pomo.accentHex)

        val habit = LocalNeuralComposer.synthesizeFromPrompt("Счётчик стаканов воды 10 по 1")
        assertEquals(ExtensionKind.MICRO_WIDGET, habit.kind)
        assertTrue(habit.configJson.contains("HABIT_COUNTER"))
        assertTrue(habit.configJson.contains("\"goal\":10"))

        val checklist = LocalNeuralComposer.synthesizeFromPrompt("Чеклист: Зарядка, Код, Чтение")
        assertEquals(ExtensionKind.MICRO_WIDGET, checklist.kind)
        assertTrue(checklist.configJson.contains("CHECKLIST_CARD"))
        assertTrue(checklist.configJson.contains("Зарядка"))

        val cmd = LocalNeuralComposer.synthesizeFromPrompt("Команда гх для поиска на GitHub")
        assertEquals(ExtensionKind.OMNIBOX_COMMAND, cmd.kind)
        assertTrue(cmd.configJson.contains("github.com"))

        val auto = LocalNeuralComposer.synthesizeFromPrompt("Ночной стелс после 23 до 7")
        assertEquals(ExtensionKind.AUTOMATION_RULE, auto.kind)
        assertTrue(auto.configJson.contains("TIME_WINDOW"))

        val theme = LocalNeuralComposer.synthesizeFromPrompt("Киберпанк тема #00F0FF со стеклом")
        assertEquals(ExtensionKind.THEME_BLUEPRINT, theme.kind)
        assertEquals("#00F0FF", theme.accentHex)
        assertTrue(theme.configJson.contains("LIQUID_FROSTED_GLASS"))
    }

    @Test
    fun validator_stripsMarkdownFencesAndValidatesMultiExtensionPack() {
        val rawFromLlm = """
            Вот готовый JSON для Black Launcher:
            ```json
            {
              "schemaVersion": 1,
              "format": "BlackExtensionPack",
              "extensions": [
                {
                  "id": "pomo_ai",
                  "title": "Deep Work",
                  "subtitle": "50 мин фокус",
                  "kind": "MICRO_WIDGET",
                  "accentHex": "#00F0FF",
                  "config": { "archetype": "POMODORO_TIMER", "durationMin": 50, "breakMin": 10 }
                },
                {
                  "id": "nds_calc",
                  "title": "НДС 20%",
                  "subtitle": "Расчёт НДС",
                  "kind": "OMNIBOX_COMMAND",
                  "config": { "trigger": "ндс", "actionType": "CUSTOM_FORMULA", "multiplier": 1.2, "unitLabel": "₽" }
                }
              ]
            }
            ```
        """.trimIndent()

        val result = ExtensionValidator.parsePackOrSingle(rawFromLlm)
        assertTrue(result.isSuccess)
        val exts = result.getOrThrow()
        assertEquals(2, exts.size)
        assertEquals("pomo_ai", exts[0].id)
        assertEquals("#00F0FF", exts[0].accentHex)
        assertEquals(ExtensionKind.OMNIBOX_COMMAND, exts[1].kind)
    }

    @Test
    fun validator_rejectsUnsafeJavascriptAndFileUris() {
        val badJs = """
            {
              "id": "xss_cmd",
              "title": "Evil",
              "kind": "OMNIBOX_COMMAND",
              "config": { "trigger": "x", "actionType": "OPEN_URL_TEMPLATE", "target": "javascript:alert(1)" }
            }
        """.trimIndent()
        assertTrue(ExtensionValidator.parsePackOrSingle(badJs).isFailure)

        val badFile = """
            {
              "id": "file_macro",
              "title": "File",
              "kind": "MICRO_WIDGET",
              "config": {
                "archetype": "QUICK_MACRO_PANEL",
                "buttons": [{"label": "Read", "actionType": "OPEN_URL", "actionTarget": "file:///etc/passwd"}]
              }
            }
        """.trimIndent()
        assertTrue(ExtensionValidator.parsePackOrSingle(badFile).isFailure)
        assertFalse(ExtensionValidator.isSafeUri("javascript:void(0)"))
        assertTrue(ExtensionValidator.isSafeUri("https://github.com/blinoed-UWU/BlackLauncher"))
    }

    @Test
    fun customHexAccentParsing_worksAndFallsBackSafely() {
        assertEquals("#00F0FF", LauncherPrefs.normalizeHexOrNull("00f0ff"))
        assertEquals("#38BDF8", LauncherPrefs.normalizeHexOrNull(" #38bdf8 "))
        assertNull(LauncherPrefs.normalizeHexOrNull("#GGGGGG"))
        assertNull(LauncherPrefs.normalizeHexOrNull("#12345"))

        val custom = LauncherPrefs(customAccentHex = "#00F0FF")
        assertNotNull(LauncherPrefs.parseHexColorOrNull(custom.customAccentHex))
        assertEquals(0xFF00F0FF.toInt(), custom.resolvedAccentColor)
    }
}
