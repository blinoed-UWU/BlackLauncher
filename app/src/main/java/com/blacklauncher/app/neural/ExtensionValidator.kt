package com.blacklauncher.app.neural

import com.blacklauncher.app.model.LauncherPrefs
import com.blacklauncher.app.util.JsonCodec
import com.blacklauncher.app.util.JsonValue
import java.util.Locale

/**
 * 100% Sandboxed, zero-eval parser & schema validator for BlackExtensionPack v1 JSON.
 * Safely accepts outputs pasted directly from ChatGPT, Gemini, Claude, DeepSeek, or our Web Studio,
 * stripping markdown fences, sanitizing strings, clamping numeric limits, and enforcing a strict URI allowlist.
 */
object ExtensionValidator {

    private val SAFE_ID_REGEX = Regex("[^a-zA-Z0-9_-]")
    private val ALLOWED_URI_SCHEMES = listOf("https://", "http://", "tel:", "sms:", "mailto:")
    private val ALLOWED_MACRO_ACTIONS = setOf(
        "OPEN_URL", "DIAL", "LAUNCH_PKG", "TOGGLE_TORCH", "TOGGLE_ZEN", "BOOST_RAM", "OPEN_STUDIO"
    )
    private val ALLOWED_COMMAND_ACTIONS = setOf(
        "OPEN_URL_TEMPLATE", "LAUNCH_INTENT", "LAUNCHER_ACTION", "CUSTOM_FORMULA"
    )

    fun extractJsonBlock(rawText: String): String {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return ""

        // Strip ```json ... ``` or ``` ... ``` markdown wrappers from LLM replies
        val fenceRegex = Regex("```(?:json|JSON)?\\s*([\\s\\S]*?)```")
        val fenced = fenceRegex.find(trimmed)?.groupValues?.getOrNull(1)?.trim()
        if (!fenced.isNullOrEmpty()) return fenced

        // Otherwise slice from first '{' or '[' to matching last '}' or ']'
        val firstObj = trimmed.indexOf('{')
        val firstArr = trimmed.indexOf('[')
        val start = when {
            firstObj >= 0 && firstArr >= 0 -> minOf(firstObj, firstArr)
            firstObj >= 0 -> firstObj
            firstArr >= 0 -> firstArr
            else -> return trimmed
        }
        val endChar = if (trimmed[start] == '{') '}' else ']'
        val end = trimmed.lastIndexOf(endChar)
        return if (end > start) trimmed.substring(start, end + 1).trim() else trimmed
    }

    fun isSafeUri(uri: String): Boolean {
        val lower = uri.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty() || lower.length > 512) return false
        return ALLOWED_URI_SCHEMES.any { lower.startsWith(it) }
    }

    fun parsePackOrSingle(rawText: String): Result<List<NeuralExtension>> = runCatching {
        val cleaned = extractJsonBlock(rawText)
        require(cleaned.isNotEmpty()) { "Пустой JSON: вставь ответ нейросети или JSON-код модуля." }
        val parsed = JsonCodec.parse(cleaned)
        val rawObjects: List<JsonValue.Obj> = when (parsed) {
            is JsonValue.Obj -> {
                val list = parsed.arr("extensions")
                if (list != null) {
                    list.items.mapNotNull { it as? JsonValue.Obj }
                } else {
                    listOf(parsed)
                }
            }
            is JsonValue.Arr -> parsed.items.mapNotNull { it as? JsonValue.Obj }
            else -> throw IllegalArgumentException("Ожидался JSON-объект или массив расширений.")
        }

        require(rawObjects.isNotEmpty()) { "В JSON не найдено ни одного модуля расширения." }
        require(rawObjects.size <= 16) { "За один раз можно импортировать не более 16 модулей." }

        rawObjects.mapIndexed { idx, obj -> validateExtensionObj(obj, idx) }
    }

    private fun validateExtensionObj(obj: JsonValue.Obj, idx: Int): NeuralExtension {
        val kindRaw = obj.str("kind")?.trim()?.uppercase(Locale.ROOT)
            ?: throw IllegalArgumentException("Модуль #${idx + 1}: отсутствует поле kind.")
        val kind = runCatching { ExtensionKind.valueOf(kindRaw) }.getOrElse {
            throw IllegalArgumentException(
                "Модуль #${idx + 1}: неизвестный kind '$kindRaw'. Доступны: MICRO_WIDGET, OMNIBOX_COMMAND, AUTOMATION_RULE, THEME_BLUEPRINT."
            )
        }

        val title = obj.str("title")?.trim()?.take(48)?.takeIf { it.isNotEmpty() }
            ?: throw IllegalArgumentException("Модуль #${idx + 1}: поле title не может быть пустым.")
        val subtitle = obj.str("subtitle")?.trim()?.take(90).orEmpty()
        val rawId = obj.str("id")?.trim().orEmpty().replace(SAFE_ID_REGEX, "_")
        val id = rawId.take(44).ifEmpty { "ext_${System.currentTimeMillis()}_${idx}" }
        val enabled = obj.bool("enabled") ?: true
        val pinnedToFocus = obj.bool("pinnedToFocus") ?: (kind == ExtensionKind.MICRO_WIDGET)
        val accentHex = LauncherPrefs.normalizeHexOrNull(obj.str("accentHex"))
        val rawConfig = obj.obj("config")
            ?: throw IllegalArgumentException("Модуль «$title»: отсутствует объект config.")

        val sanitizedConfig = when (kind) {
            ExtensionKind.MICRO_WIDGET -> validateMicroWidgetConfig(title, rawConfig)
            ExtensionKind.OMNIBOX_COMMAND -> validateOmniboxConfig(title, rawConfig)
            ExtensionKind.AUTOMATION_RULE -> validateAutomationConfig(title, rawConfig)
            ExtensionKind.THEME_BLUEPRINT -> validateThemeConfig(rawConfig)
        }

        val rawState = obj.obj("state")
        val stateJson = if (rawState != null) JsonCodec.stringify(rawState, pretty = false) else "{}"

        return NeuralExtension(
            id = id,
            title = title,
            subtitle = subtitle,
            kind = kind,
            enabled = enabled,
            pinnedToFocus = pinnedToFocus,
            accentHex = accentHex,
            configJson = JsonCodec.stringify(sanitizedConfig, pretty = false),
            stateJson = stateJson
        )
    }

    private fun validateMicroWidgetConfig(title: String, cfg: JsonValue.Obj): JsonValue.Obj {
        val archRaw = cfg.str("archetype")?.trim()?.uppercase(Locale.ROOT)
            ?: throw IllegalArgumentException("Виджет «$title»: отсутствует config.archetype.")
        val archetype = runCatching { WidgetArchetype.valueOf(archRaw) }.getOrElse {
            throw IllegalArgumentException("Виджет «$title»: неизвестный archetype '$archRaw'.")
        }
        val map = LinkedHashMap<String, JsonValue>()
        map["archetype"] = JsonValue.Str(archetype.name)

        when (archetype) {
            WidgetArchetype.POMODORO_TIMER -> {
                val durMin = (cfg.int("durationMin") ?: 25).coerceIn(1, 240)
                val breakMin = (cfg.int("breakMin") ?: 5).coerceIn(1, 60)
                map["durationMin"] = JsonValue.Num(durMin.toDouble())
                map["breakMin"] = JsonValue.Num(breakMin.toDouble())
            }
            WidgetArchetype.HABIT_COUNTER -> {
                val goal = (cfg.int("goal") ?: 8).coerceIn(1, 100000)
                val step = (cfg.int("step") ?: 1).coerceIn(1, 10000)
                val unit = cfg.str("unit")?.trim()?.take(18)?.ifEmpty { "раз" } ?: "раз"
                map["goal"] = JsonValue.Num(goal.toDouble())
                map["step"] = JsonValue.Num(step.toDouble())
                map["unit"] = JsonValue.Str(unit)
            }
            WidgetArchetype.COUNTDOWN_DEADLINE -> {
                val targetIso = cfg.str("targetDate")?.trim()?.take(20) ?: "2027-01-01"
                val eventLabel = cfg.str("eventLabel")?.trim()?.take(40)?.ifEmpty { title } ?: title
                map["targetDate"] = JsonValue.Str(targetIso)
                map["eventLabel"] = JsonValue.Str(eventLabel)
            }
            WidgetArchetype.DAY_PROGRESS -> {
                val startHour = (cfg.int("startHour") ?: 7).coerceIn(0, 22)
                val endHour = (cfg.int("endHour") ?: 23).coerceIn(startHour + 1, 24)
                val showWeek = cfg.bool("showWeek") ?: true
                map["startHour"] = JsonValue.Num(startHour.toDouble())
                map["endHour"] = JsonValue.Num(endHour.toDouble())
                map["showWeek"] = JsonValue.Bool(showWeek)
            }
            WidgetArchetype.CHECKLIST_CARD -> {
                val rawItems = cfg.arr("items")?.items
                    ?.mapNotNull { (it as? JsonValue.Str)?.value?.trim()?.take(48) }
                    ?.filter { it.isNotEmpty() }
                    ?.take(6)
                    .orEmpty()
                val items = rawItems.ifEmpty { listOf("Задача 1", "Задача 2", "Задача 3") }
                map["items"] = JsonValue.Arr(items.map { JsonValue.Str(it) })
            }
            WidgetArchetype.QUICK_MACRO_PANEL -> {
                val rawBtns = cfg.arr("buttons")?.items?.mapNotNull { elem ->
                    val b = elem as? JsonValue.Obj ?: return@mapNotNull null
                    val label = b.str("label")?.trim()?.take(22)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                    val act = b.str("actionType")?.trim()?.uppercase(Locale.ROOT) ?: return@mapNotNull null
                    if (act !in ALLOWED_MACRO_ACTIONS) return@mapNotNull null
                    val target = b.str("actionTarget")?.trim()?.take(300).orEmpty()
                    if (act == "OPEN_URL" && !isSafeUri(target)) {
                        throw IllegalArgumentException("Небезопасный URL в кнопке «$label»: разрешены только https/http/tel/sms/mailto.")
                    }
                    if (act == "DIAL") {
                        val safePhone = target.filter { it.isDigit() || it == '+' }
                        require(safePhone.length in 3..18) { "Неверный номер телефона в кнопке «$label»." }
                    }
                    JsonValue.Obj(
                        linkedMapOf(
                            "label" to JsonValue.Str(label),
                            "actionType" to JsonValue.Str(act),
                            "actionTarget" to JsonValue.Str(target)
                        )
                    )
                }?.take(4).orEmpty()
                require(rawBtns.isNotEmpty()) { "Панель кнопок «$title» должна содержать хотя бы 1 валидную кнопку." }
                map["buttons"] = JsonValue.Arr(rawBtns)
            }
        }
        return JsonValue.Obj(map)
    }

    private fun validateOmniboxConfig(title: String, cfg: JsonValue.Obj): JsonValue.Obj {
        val trigger = cfg.str("trigger")?.trim()?.lowercase(Locale.ROOT)?.take(24)
            ?.takeIf { it.isNotEmpty() }
            ?: throw IllegalArgumentException("Команда «$title»: отсутствует config.trigger.")
        val actionType = cfg.str("actionType")?.trim()?.uppercase(Locale.ROOT) ?: "OPEN_URL_TEMPLATE"
        require(actionType in ALLOWED_COMMAND_ACTIONS) {
            "Команда «$title»: неизвестный actionType '$actionType'."
        }
        val map = LinkedHashMap<String, JsonValue>()
        map["trigger"] = JsonValue.Str(trigger)
        map["actionType"] = JsonValue.Str(actionType)
        when (actionType) {
            "OPEN_URL_TEMPLATE", "LAUNCH_INTENT" -> {
                val target = cfg.str("target")?.trim().orEmpty()
                require(isSafeUri(target.replace("{q}", "test"))) {
                    "Команда «$title»: небезопасный URI '$target'. Разрешены только https://, http://, tel:, sms:, mailto:."
                }
                map["target"] = JsonValue.Str(target.take(400))
            }
            "CUSTOM_FORMULA" -> {
                val mult = (cfg.entries["multiplier"] as? JsonValue.Num)?.value ?: 1.0
                val offset = (cfg.entries["offset"] as? JsonValue.Num)?.value ?: 0.0
                val unitLabel = cfg.str("unitLabel")?.trim()?.take(20).orEmpty()
                require(mult.isFinite() && offset.isFinite()) { "Некорректные числа в формуле." }
                map["multiplier"] = JsonValue.Num(mult.coerceIn(-1e6, 1e6))
                map["offset"] = JsonValue.Num(offset.coerceIn(-1e6, 1e6))
                map["unitLabel"] = JsonValue.Str(unitLabel)
            }
            "LAUNCHER_ACTION" -> {
                val cmd = cfg.str("target")?.trim()?.uppercase(Locale.ROOT) ?: "TOGGLE_ZEN"
                map["target"] = JsonValue.Str(cmd)
            }
        }
        return JsonValue.Obj(map)
    }

    private fun validateAutomationConfig(title: String, cfg: JsonValue.Obj): JsonValue.Obj {
        val triggerType = cfg.str("triggerType")?.trim()?.uppercase(Locale.ROOT) ?: "BATTERY_BELOW"
        val map = LinkedHashMap<String, JsonValue>()
        map["triggerType"] = JsonValue.Str(triggerType)
        when (triggerType) {
            "BATTERY_BELOW" -> {
                val thresh = (cfg.int("batteryThreshold") ?: 20).coerceIn(5, 95)
                map["batteryThreshold"] = JsonValue.Num(thresh.toDouble())
            }
            "TIME_WINDOW" -> {
                val startH = (cfg.int("startHour") ?: 23).coerceIn(0, 23)
                val endH = (cfg.int("endHour") ?: 7).coerceIn(0, 23)
                map["startHour"] = JsonValue.Num(startH.toDouble())
                map["endHour"] = JsonValue.Num(endH.toDouble())
            }
            "CHARGING_CONNECTED" -> Unit
            else -> throw IllegalArgumentException("Сценарий «$title»: неизвестный triggerType '$triggerType'.")
        }
        cfg.bool("enableZen")?.let { map["enableZen"] = JsonValue.Bool(it) }
        cfg.str("surfaceMaterial")?.trim()?.uppercase(Locale.ROOT)?.let { map["surfaceMaterial"] = JsonValue.Str(it) }
        cfg.str("perfMode")?.trim()?.uppercase(Locale.ROOT)?.let { map["perfMode"] = JsonValue.Str(it) }
        cfg.str("clockStyle")?.trim()?.uppercase(Locale.ROOT)?.let { map["clockStyle"] = JsonValue.Str(it) }
        LauncherPrefs.normalizeHexOrNull(cfg.str("customAccentHex"))?.let {
            map["customAccentHex"] = JsonValue.Str(it)
        }
        return JsonValue.Obj(map)
    }

    private fun validateThemeConfig(cfg: JsonValue.Obj): JsonValue.Obj {
        val map = LinkedHashMap<String, JsonValue>()
        LauncherPrefs.normalizeHexOrNull(cfg.str("customAccentHex"))?.let {
            map["customAccentHex"] = JsonValue.Str(it)
        }
        cfg.str("surfaceMaterial")?.trim()?.uppercase(Locale.ROOT)?.let { map["surfaceMaterial"] = JsonValue.Str(it) }
        cfg.str("clockStyle")?.trim()?.uppercase(Locale.ROOT)?.let { map["clockStyle"] = JsonValue.Str(it) }
        cfg.int("clockScalePercent")?.let { map["clockScalePercent"] = JsonValue.Num(it.coerceIn(75, 135).toDouble()) }
        cfg.int("iconCornerPercent")?.let { map["iconCornerPercent"] = JsonValue.Num(it.coerceIn(8, 50).toDouble()) }
        cfg.int("iconScalePercent")?.let { map["iconScalePercent"] = JsonValue.Num(it.coerceIn(75, 130).toDouble()) }
        cfg.int("glassBlurRadius")?.let { map["glassBlurRadius"] = JsonValue.Num(it.coerceIn(0, 40).toDouble()) }
        cfg.int("wallpaperDimPercent")?.let { map["wallpaperDimPercent"] = JsonValue.Num(it.coerceIn(0, 90).toDouble()) }
        cfg.int("dockRadiusDp")?.let { map["dockRadiusDp"] = JsonValue.Num(it.coerceIn(10, 38).toDouble()) }
        cfg.int("fontScalePercent")?.let { map["fontScalePercent"] = JsonValue.Num(it.coerceIn(80, 125).toDouble()) }
        cfg.bool("boldLabels")?.let { map["boldLabels"] = JsonValue.Bool(it) }
        cfg.bool("showHomeLabels")?.let { map["showHomeLabels"] = JsonValue.Bool(it) }
        return JsonValue.Obj(map)
    }

    fun toJson(extensions: List<NeuralExtension>, pretty: Boolean = true): String {
        val arr = extensions.map { ext ->
            val cfg = runCatching { JsonCodec.parse(ext.configJson) }.getOrElse { JsonValue.Obj(emptyMap()) }
            val st = runCatching { JsonCodec.parse(ext.stateJson) }.getOrElse { JsonValue.Obj(emptyMap()) }
            JsonValue.Obj(
                linkedMapOf(
                    "id" to JsonValue.Str(ext.id),
                    "title" to JsonValue.Str(ext.title),
                    "subtitle" to JsonValue.Str(ext.subtitle),
                    "kind" to JsonValue.Str(ext.kind.name),
                    "enabled" to JsonValue.Bool(ext.enabled),
                    "pinnedToFocus" to JsonValue.Bool(ext.pinnedToFocus),
                    "accentHex" to (ext.accentHex?.let { JsonValue.Str(it) } ?: JsonValue.Null),
                    "config" to cfg,
                    "state" to st
                )
            )
        }
        val root = JsonValue.Obj(
            linkedMapOf(
                "schemaVersion" to JsonValue.Num(1.0),
                "format" to JsonValue.Str("BlackExtensionPack"),
                "extensions" to JsonValue.Arr(arr)
            )
        )
        return JsonCodec.stringify(root, pretty = pretty)
    }

    fun buildSystemPromptForExternalAi(userRequest: String): String = """
Ты — генератор модулей для Android-лаунчера Black Launcher (формат BlackExtensionPack v1).
Ответь ТОЛЬКО валидным JSON без лишнего текста, строго по схеме ниже.

Схема:
{
  "schemaVersion": 1,
  "format": "BlackExtensionPack",
  "extensions": [
    {
      "id": "unique_slug",
      "title": "Короткое название (до 48 симв)",
      "subtitle": "Описание",
      "kind": "MICRO_WIDGET | OMNIBOX_COMMAND | AUTOMATION_RULE | THEME_BLUEPRINT",
      "enabled": true,
      "pinnedToFocus": true,
      "accentHex": "#38BDF8",
      "config": { ... }
    }
  ]
}

Варианты config по kind:
1) MICRO_WIDGET:
 - {"archetype":"POMODORO_TIMER","durationMin":25,"breakMin":5}
 - {"archetype":"HABIT_COUNTER","goal":8,"step":1,"unit":"стак."}
 - {"archetype":"COUNTDOWN_DEADLINE","targetDate":"2027-01-01","eventLabel":"Новый год"}
 - {"archetype":"DAY_PROGRESS","startHour":7,"endHour":23,"showWeek":true}
 - {"archetype":"CHECKLIST_CARD","items":["Пункт 1","Пункт 2","Пункт 3"]}
 - {"archetype":"QUICK_MACRO_PANEL","buttons":[{"label":"Кнопка","actionType":"OPEN_URL|DIAL|TOGGLE_TORCH|TOGGLE_ZEN|BOOST_RAM","actionTarget":"https://..."}]}
2) OMNIBOX_COMMAND:
 - {"trigger":"гх","actionType":"OPEN_URL_TEMPLATE","target":"https://github.com/search?q={q}"}
 - {"trigger":"ндс","actionType":"CUSTOM_FORMULA","multiplier":1.2,"offset":0,"unitLabel":"₽ с НДС"}
 - {"trigger":"дзен","actionType":"LAUNCHER_ACTION","target":"TOGGLE_ZEN"}
3) AUTOMATION_RULE:
 - {"triggerType":"BATTERY_BELOW","batteryThreshold":20,"enableZen":true,"surfaceMaterial":"PURE_VOID_OLED","perfMode":"ULTRA_LIGHT"}
 - {"triggerType":"TIME_WINDOW","startHour":23,"endHour":7,"enableZen":true,"surfaceMaterial":"PURE_VOID_OLED"}
4) THEME_BLUEPRINT:
 - {"customAccentHex":"#00F0FF","surfaceMaterial":"LIQUID_FROSTED_GLASS","clockStyle":"TECH_MONO","iconCornerPercent":18,"glassBlurRadius":28,"dockRadiusDp":18}

Запрос пользователя:
${userRequest.trim()}
    """.trimIndent()
}
