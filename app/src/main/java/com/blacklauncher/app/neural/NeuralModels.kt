package com.blacklauncher.app.neural

enum class ExtensionKind(val titleRu: String) {
    MICRO_WIDGET("ИИ-Виджет"),
    OMNIBOX_COMMAND("Команда поиска"),
    AUTOMATION_RULE("Авто-сценарий"),
    THEME_BLUEPRINT("Дизайн-профиль")
}

enum class WidgetArchetype(val titleRu: String) {
    POMODORO_TIMER("Фокус-таймер"),
    HABIT_COUNTER("Счётчик цели"),
    COUNTDOWN_DEADLINE("Обратный отсчёт"),
    DAY_PROGRESS("Прогресс дня"),
    CHECKLIST_CARD("Чеклист"),
    QUICK_MACRO_PANEL("Панель быстрых кнопок")
}

data class MacroButtonSpec(
    val label: String,
    val actionType: String, // OPEN_URL | DIAL | LAUNCH_PKG | TOGGLE_TORCH | TOGGLE_ZEN | BOOST_RAM | OPEN_STUDIO
    val actionTarget: String = ""
)

data class NeuralExtension(
    val id: String,
    val title: String,
    val subtitle: String,
    val kind: ExtensionKind,
    val enabled: Boolean = true,
    val pinnedToFocus: Boolean = false,
    val accentHex: String? = null,
    val configJson: String,
    val stateJson: String = "{}",
    val createdAtMs: Long = System.currentTimeMillis()
)
