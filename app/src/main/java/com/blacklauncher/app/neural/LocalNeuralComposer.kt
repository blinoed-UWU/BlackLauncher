package com.blacklauncher.app.neural

import com.blacklauncher.app.model.LauncherPrefs
import com.blacklauncher.app.util.JsonCodec
import com.blacklauncher.app.util.JsonValue
import java.util.Locale

/**
 * On-device, zero-network Russian & English NLU synthesizer for Black Neural Studio.
 * Converts natural user prompts into ready-to-run sandboxed BlackExtension modules in < 5ms offline.
 */
object LocalNeuralComposer {

    private val HEX_FINDER = Regex("#[0-9A-Fa-f]{6}")
    private val DATE_FINDER = Regex("""\b(20\d{2}-\d{2}-\d{2})\b""")
    private val URL_FINDER = Regex("""https?://[^\s,]+""", RegexOption.IGNORE_CASE)
    private val PHONE_FINDER = Regex("""\+?\d[\d\s\-()]{6,16}""")
    private val INT_FINDER = Regex("""\b(\d{1,5})\b""")

    fun synthesizeFromPrompt(rawPrompt: String): NeuralExtension {
        val prompt = rawPrompt.trim().ifEmpty { "Фокус-таймер на 25 минут" }
        val lower = prompt.lowercase(Locale.ROOT)
        val hex = extractColorHex(prompt, lower)
        val slug = "ai_${System.currentTimeMillis() % 1000000}"

        // 1. Theme Blueprint
        if (lower.containsAny("тема", "стиль", "дизайн", "киберпанк", "матрица", "неон", "theme", "blueprint")) {
            val mat = when {
                lower.containsAny("стекло", "блюр", "жидк", "liquid", "glass") -> "LIQUID_FROSTED_GLASS"
                lower.containsAny("обои", "smoked", "дым") -> "SMOKED_GLASS"
                else -> "PURE_VOID_OLED"
            }
            val clock = when {
                lower.containsAny("техно", "моно", "матрица", "кибер", "mono") -> "TECH_MONO"
                lower.containsAny("компакт", "пилл", "строк") -> "COMPACT_PILL"
                lower.containsAny("миним", "тонк") -> "MINIMAL_LIGHT"
                else -> "VOID_STACKED"
            }
            val corner = when {
                lower.containsAny("круг", "circle") -> 50
                lower.containsAny("квадрат", "остр", "кибер", "техно") -> 14
                else -> 26
            }
            val themeHex = hex ?: when {
                lower.containsAny("матрица", "зелен", "изумруд") -> "#34D399"
                lower.containsAny("кибер", "фиолет", "неон") -> "#C084FC"
                lower.containsAny("лед", "лёд", "синий", "голуб", "cyan") -> "#38BDF8"
                lower.containsAny("красн", "рубин") -> "#F43F5E"
                lower.containsAny("золот", "янтар", "оранж") -> "#F59E0B"
                else -> "#38BDF8"
            }
            val cfg = JsonValue.Obj(
                linkedMapOf(
                    "customAccentHex" to JsonValue.Str(themeHex),
                    "surfaceMaterial" to JsonValue.Str(mat),
                    "clockStyle" to JsonValue.Str(clock),
                    "iconCornerPercent" to JsonValue.Num(corner.toDouble()),
                    "glassBlurRadius" to JsonValue.Num(26.0),
                    "dockRadiusDp" to JsonValue.Num(if (corner <= 16) 16.0 else 26.0)
                )
            )
            return NeuralExtension(
                id = slug,
                title = buildTitle("Тема", prompt),
                subtitle = "$mat · $clock · $themeHex",
                kind = ExtensionKind.THEME_BLUEPRINT,
                enabled = true,
                pinnedToFocus = false,
                accentHex = themeHex,
                configJson = JsonCodec.stringify(cfg, pretty = false)
            )
        }

        // 2. Automation Rule
        if (lower.containsAny("авто", "если заряд", "батаре", "ночн", "после 2", "сценари", "правил", "automation")) {
            val isNight = lower.containsAny("ноч", "после", "вечер", "время", "night")
            val numbers = INT_FINDER.findAll(prompt).map { it.groupValues[1].toInt() }.toList()
            val cfgMap = LinkedHashMap<String, JsonValue>()
            val subtitle: String
            if (isNight) {
                val startH = numbers.firstOrNull { it in 0..23 } ?: 23
                val endH = numbers.drop(1).firstOrNull { it in 0..23 } ?: 7
                cfgMap["triggerType"] = JsonValue.Str("TIME_WINDOW")
                cfgMap["startHour"] = JsonValue.Num(startH.toDouble())
                cfgMap["endHour"] = JsonValue.Num(endH.toDouble())
                cfgMap["enableZen"] = JsonValue.Bool(true)
                cfgMap["surfaceMaterial"] = JsonValue.Str("PURE_VOID_OLED")
                subtitle = "С $startH:00 до $endH:00 → Pure OLED + Дзен"
            } else {
                val thresh = numbers.firstOrNull { it in 5..90 } ?: 20
                cfgMap["triggerType"] = JsonValue.Str("BATTERY_BELOW")
                cfgMap["batteryThreshold"] = JsonValue.Num(thresh.toDouble())
                cfgMap["enableZen"] = JsonValue.Bool(true)
                cfgMap["surfaceMaterial"] = JsonValue.Str("PURE_VOID_OLED")
                cfgMap["perfMode"] = JsonValue.Str("ULTRA_LIGHT")
                subtitle = "Заряд < $thresh% → Ultra-Light + Pure OLED"
            }
            return NeuralExtension(
                id = slug,
                title = buildTitle(if (isNight) "Ночной стелс" else "Энерго-стелс", prompt),
                subtitle = subtitle,
                kind = ExtensionKind.AUTOMATION_RULE,
                enabled = true,
                pinnedToFocus = false,
                accentHex = hex ?: "#34D399",
                configJson = JsonCodec.stringify(JsonValue.Obj(cfgMap), pretty = false)
            )
        }

        // 3. Omnibox Custom Command
        if (lower.containsAny("команд", "в поиск", "поиск по", "открывать сайт", "формул", "ндс", "omnibox", "youtube", "ютуб", "github", "гх", "перевод")) {
            val foundUrl = URL_FINDER.find(prompt)?.value
            if (lower.containsAny("ндс", "формул", "процент", "налог", "курс")) {
                val trigger = when {
                    lower.contains("ндс") -> "ндс"
                    lower.contains("курс") -> "курс"
                    else -> "расчет"
                }
                val num = Regex("""\d+(?:[.,]\d+)?""").find(prompt)?.value?.replace(',', '.')?.toDoubleOrNull()
                val mult = when {
                    lower.contains("ндс") -> 1.2
                    num != null && num > 0 -> num
                    else -> 1.2
                }
                val cfg = JsonValue.Obj(
                    linkedMapOf(
                        "trigger" to JsonValue.Str(trigger),
                        "actionType" to JsonValue.Str("CUSTOM_FORMULA"),
                        "multiplier" to JsonValue.Num(mult),
                        "offset" to JsonValue.Num(0.0),
                        "unitLabel" to JsonValue.Str(if (lower.contains("ндс")) "₽ с НДС" else "× $mult")
                    )
                )
                return NeuralExtension(
                    id = slug,
                    title = "Команда «$trigger»",
                    subtitle = "Введи «$trigger 1000» в поиске App Drawer",
                    kind = ExtensionKind.OMNIBOX_COMMAND,
                    enabled = true,
                    pinnedToFocus = false,
                    accentHex = hex ?: "#F59E0B",
                    configJson = JsonCodec.stringify(cfg, pretty = false)
                )
            }
            val (trigger, urlTemplate, desc) = when {
                foundUrl != null -> {
                    val safe = if (foundUrl.contains("{q}")) foundUrl else foundUrl
                    Triple(extractTriggerWord(lower, "сайт"), safe, "Открывает $safe")
                }
                lower.containsAny("ютуб", "youtube") ->
                    Triple("ютуб", "https://www.youtube.com/results?search_query={q}", "Поиск видео в YouTube")
                lower.containsAny("github", "гитхаб", "гх") ->
                    Triple("гх", "https://github.com/search?q={q}", "Поиск репозиториев на GitHub")
                lower.containsAny("перевод", "translate") ->
                    Triple("пер", "https://translate.google.com/?text={q}", "Быстрый перевод текста")
                else ->
                    Triple("ии", "https://www.perplexity.ai/search?q={q}", "Спросить нейросеть Perplexity")
            }
            val cfg = JsonValue.Obj(
                linkedMapOf(
                    "trigger" to JsonValue.Str(trigger),
                    "actionType" to JsonValue.Str("OPEN_URL_TEMPLATE"),
                    "target" to JsonValue.Str(urlTemplate)
                )
            )
            return NeuralExtension(
                id = slug,
                title = "Поиск «$trigger»",
                subtitle = desc,
                kind = ExtensionKind.OMNIBOX_COMMAND,
                enabled = true,
                pinnedToFocus = false,
                accentHex = hex ?: "#38BDF8",
                configJson = JsonCodec.stringify(cfg, pretty = false)
            )
        }

        // 4. Pomodoro / Timer Micro-Widget
        if (lower.containsAny("таймер", "помодоро", "pomodoro", "timer", "минут", "фокус")) {
            val mins = INT_FINDER.findAll(prompt).map { it.groupValues[1].toInt() }.firstOrNull { it in 1..240 } ?: 25
            val cfg = JsonValue.Obj(
                linkedMapOf(
                    "archetype" to JsonValue.Str(WidgetArchetype.POMODORO_TIMER.name),
                    "durationMin" to JsonValue.Num(mins.toDouble()),
                    "breakMin" to JsonValue.Num(5.0)
                )
            )
            return NeuralExtension(
                id = slug,
                title = buildTitle("Фокус-Таймер ${mins}м", prompt),
                subtitle = "Интервал $mins мин · перерыв 5 мин",
                kind = ExtensionKind.MICRO_WIDGET,
                enabled = true,
                pinnedToFocus = true,
                accentHex = hex ?: "#34D399",
                configJson = JsonCodec.stringify(cfg, pretty = false)
            )
        }

        // 5. Habit / Counter Micro-Widget
        if (lower.containsAny("счётчик", "счетчик", "вода", "воды", "стакан", "отжиман", "привыч", "трекер", "counter", "habit", "шаг")) {
            val nums = INT_FINDER.findAll(prompt).map { it.groupValues[1].toInt() }.toList()
            val goal = nums.firstOrNull { it in 1..100000 } ?: if (lower.contains("вод")) 8 else 10
            val step = nums.drop(1).firstOrNull { it in 1..1000 } ?: 1
            val unit = when {
                lower.containsAny("стакан", "вод") -> "стак."
                lower.contains("мл") -> "мл"
                lower.contains("отжиман") -> "повт."
                lower.contains("шаг") -> "шаг."
                lower.contains("стр") -> "стр."
                else -> "раз"
            }
            val cfg = JsonValue.Obj(
                linkedMapOf(
                    "archetype" to JsonValue.Str(WidgetArchetype.HABIT_COUNTER.name),
                    "goal" to JsonValue.Num(goal.toDouble()),
                    "step" to JsonValue.Num(step.toDouble()),
                    "unit" to JsonValue.Str(unit)
                )
            )
            return NeuralExtension(
                id = slug,
                title = buildTitle(if (lower.contains("вод")) "Гидратация" else "Трекер цели", prompt),
                subtitle = "Цель: $goal $unit (+$step за тап)",
                kind = ExtensionKind.MICRO_WIDGET,
                enabled = true,
                pinnedToFocus = true,
                accentHex = hex ?: "#38BDF8",
                configJson = JsonCodec.stringify(cfg, pretty = false)
            )
        }

        // 6. Countdown Deadline Micro-Widget
        if (lower.containsAny("отсчёт", "отсчет", "дедлайн", "новый год", "до ", "countdown", "deadline") || DATE_FINDER.containsMatchIn(prompt)) {
            val dateStr = DATE_FINDER.find(prompt)?.groupValues?.get(1) ?: "2027-01-01"
            val evLabel = when {
                lower.contains("новый год") -> "До Нового года"
                lower.contains("отпуск") -> "До отпуска"
                lower.contains("экзамен") -> "До экзамена"
                else -> buildTitle("Обратный отсчёт", prompt)
            }
            val cfg = JsonValue.Obj(
                linkedMapOf(
                    "archetype" to JsonValue.Str(WidgetArchetype.COUNTDOWN_DEADLINE.name),
                    "targetDate" to JsonValue.Str(dateStr),
                    "eventLabel" to JsonValue.Str(evLabel)
                )
            )
            return NeuralExtension(
                id = slug,
                title = evLabel,
                subtitle = "Целевая дата: $dateStr",
                kind = ExtensionKind.MICRO_WIDGET,
                enabled = true,
                pinnedToFocus = true,
                accentHex = hex ?: "#A78BFA",
                configJson = JsonCodec.stringify(cfg, pretty = false)
            )
        }

        // 7. Checklist Micro-Widget
        if (lower.containsAny("чеклист", "список", "задач", "дел", "todo", "checklist")) {
            val afterColon = prompt.substringAfter(':', "").trim()
            val parsedItems = if (afterColon.isNotEmpty()) {
                afterColon.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }.take(6)
            } else {
                listOf("Главный фокус дня", "Вода и разминка", "Чтение 20 минут")
            }
            val cfg = JsonValue.Obj(
                linkedMapOf(
                    "archetype" to JsonValue.Str(WidgetArchetype.CHECKLIST_CARD.name),
                    "items" to JsonValue.Arr(parsedItems.map { JsonValue.Str(it.take(44)) })
                )
            )
            return NeuralExtension(
                id = slug,
                title = buildTitle("Чеклист дня", prompt.substringBefore(':')),
                subtitle = "${parsedItems.size} пунктов · тап для отметки",
                kind = ExtensionKind.MICRO_WIDGET,
                enabled = true,
                pinnedToFocus = true,
                accentHex = hex ?: "#E4E4E7",
                configJson = JsonCodec.stringify(cfg, pretty = false)
            )
        }

        // 8. Quick Macro Buttons Panel (phone / URL / launcher shortcuts)
        val phone = PHONE_FINDER.find(prompt)?.value?.filter { it.isDigit() || it == '+' }
        val url = URL_FINDER.find(prompt)?.value
        if (phone != null || url != null || lower.containsAny("кнопк", "макрос", "панель", "позвон", "macro")) {
            val buttons = ArrayList<JsonValue.Obj>()
            if (phone != null) {
                buttons.add(macroBtn("Позвонить", "DIAL", phone))
            }
            if (url != null && ExtensionValidator.isSafeUri(url)) {
                buttons.add(macroBtn("Открыть ссылку", "OPEN_URL", url))
            }
            if (buttons.size < 3) {
                buttons.add(macroBtn("Фонарик", "TOGGLE_TORCH", ""))
                buttons.add(macroBtn("Дзен", "TOGGLE_ZEN", ""))
                buttons.add(macroBtn("ОЗУ Кэш", "BOOST_RAM", ""))
            }
            val cfg = JsonValue.Obj(
                linkedMapOf(
                    "archetype" to JsonValue.Str(WidgetArchetype.QUICK_MACRO_PANEL.name),
                    "buttons" to JsonValue.Arr(buttons.take(4))
                )
            )
            return NeuralExtension(
                id = slug,
                title = buildTitle("Макро-панель", prompt),
                subtitle = "Быстрые действия в 1 касание",
                kind = ExtensionKind.MICRO_WIDGET,
                enabled = true,
                pinnedToFocus = true,
                accentHex = hex ?: "#38BDF8",
                configJson = JsonCodec.stringify(cfg, pretty = false)
            )
        }

        // 9. Smart fallback: Day Progress Micro-Widget
        val cfg = JsonValue.Obj(
            linkedMapOf(
                "archetype" to JsonValue.Str(WidgetArchetype.DAY_PROGRESS.name),
                "startHour" to JsonValue.Num(7.0),
                "endHour" to JsonValue.Num(23.0),
                "showWeek" to JsonValue.Bool(true)
            )
        )
        return NeuralExtension(
            id = slug,
            title = buildTitle("Прогресс дня", prompt),
            subtitle = "Живой ритм дня и недели",
            kind = ExtensionKind.MICRO_WIDGET,
            enabled = true,
            pinnedToFocus = true,
            accentHex = hex ?: "#38BDF8",
            configJson = JsonCodec.stringify(cfg, pretty = false)
        )
    }

    fun builtInPresets(): List<NeuralExtension> = listOf(
        NeuralExtension(
            id = "preset_pomodoro_25",
            title = "Фокус-Помодоро 25м",
            subtitle = "Интерактивный таймер концентрации прямо на экране",
            kind = ExtensionKind.MICRO_WIDGET,
            enabled = true,
            pinnedToFocus = false,
            accentHex = "#34D399",
            configJson = """{"archetype":"POMODORO_TIMER","durationMin":25,"breakMin":5}"""
        ),
        NeuralExtension(
            id = "preset_water_8",
            title = "Гидратация · 8 стаканов",
            subtitle = "Счётчик воды с сохранением прогресса",
            kind = ExtensionKind.MICRO_WIDGET,
            enabled = true,
            pinnedToFocus = false,
            accentHex = "#38BDF8",
            configJson = """{"archetype":"HABIT_COUNTER","goal":8,"step":1,"unit":"стак."}"""
        ),
        NeuralExtension(
            id = "preset_day_rhythm",
            title = "Ритм дня и недели",
            subtitle = "Процент прошедшего активного дня (07:00–23:00)",
            kind = ExtensionKind.MICRO_WIDGET,
            enabled = true,
            pinnedToFocus = false,
            accentHex = "#E4E4E7",
            configJson = """{"archetype":"DAY_PROGRESS","startHour":7,"endHour":23,"showWeek":true}"""
        ),
        NeuralExtension(
            id = "preset_cmd_ai",
            title = "ИИ-Поиск «ии»",
            subtitle = "Введи «ии запрос» в App Drawer для быстрого ответа",
            kind = ExtensionKind.OMNIBOX_COMMAND,
            enabled = true,
            pinnedToFocus = false,
            accentHex = "#38BDF8",
            configJson = """{"trigger":"ии","actionType":"OPEN_URL_TEMPLATE","target":"https://www.perplexity.ai/search?q={q}"}"""
        ),
        NeuralExtension(
            id = "preset_auto_battery_stealth",
            title = "Энерго-Стелс (< 20%)",
            subtitle = "При низком заряде включает Ultra-Light и Pure OLED",
            kind = ExtensionKind.AUTOMATION_RULE,
            enabled = false,
            pinnedToFocus = false,
            accentHex = "#F59E0B",
            configJson = """{"triggerType":"BATTERY_BELOW","batteryThreshold":20,"enableZen":true,"surfaceMaterial":"PURE_VOID_OLED","perfMode":"ULTRA_LIGHT"}"""
        ),
        NeuralExtension(
            id = "preset_theme_cyber_ice",
            title = "Профиль «Кибер-Лёд»",
            subtitle = "Liquid Glass · Tech Mono · акцент #00F0FF",
            kind = ExtensionKind.THEME_BLUEPRINT,
            enabled = true,
            pinnedToFocus = false,
            accentHex = "#00F0FF",
            configJson = """{"customAccentHex":"#00F0FF","surfaceMaterial":"LIQUID_FROSTED_GLASS","clockStyle":"TECH_MONO","iconCornerPercent":16,"glassBlurRadius":28,"dockRadiusDp":18}"""
        )
    )

    private fun macroBtn(label: String, actionType: String, target: String) = JsonValue.Obj(
        linkedMapOf(
            "label" to JsonValue.Str(label),
            "actionType" to JsonValue.Str(actionType),
            "actionTarget" to JsonValue.Str(target)
        )
    )

    private fun extractColorHex(prompt: String, lower: String): String? {
        HEX_FINDER.find(prompt)?.value?.let { return LauncherPrefs.normalizeHexOrNull(it) }
        return when {
            lower.containsAny("изумруд", "зелен", "зелён") -> "#34D399"
            lower.containsAny("голуб", "синий", "лёд", "лед", "cyan") -> "#38BDF8"
            lower.containsAny("фиолет", "сирен", "violet") -> "#A78BFA"
            lower.containsAny("красн", "рубин", "розов") -> "#F43F5E"
            lower.containsAny("янтар", "золот", "желт", "оранж") -> "#F59E0B"
            else -> null
        }
    }

    private fun extractTriggerWord(lower: String, fallback: String): String {
        val m = Regex("""(?:команд[ауы]?|триггер)\s+[«"']?([a-zа-яё0-9_-]{1,14})[»"']?""").find(lower)
        return m?.groupValues?.getOrNull(1)?.takeIf { it.length in 1..14 } ?: fallback
    }

    private fun buildTitle(fallback: String, prompt: String): String {
        val clean = prompt.replace(HEX_FINDER, "").trim()
        return if (clean.length in 3..34) {
            clean.replaceFirstChar { it.uppercase() }
        } else {
            fallback
        }
    }

    private fun String.containsAny(vararg words: String): Boolean = words.any { this.contains(it) }
}
