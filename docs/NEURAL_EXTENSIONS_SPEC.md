# BlackExtensionPack v1 — Спецификация ИИ-модулей Black Launcher

Black Launcher v4.0+ позволяет расширять функциональность с помощью декларативных JSON-модулей, которые можно сгенерировать во встроенной офлайн **ИИ-Студии**, на [веб-сайте проекта](https://blinoed-uwu.github.io/BlackLauncher/#neural-studio) или через любую внешнюю нейросеть (ChatGPT, Gemini, Claude, DeepSeek).

## Гарантии безопасности (Песочница)
- **0 разрешений на `INTERNET`**: лаунчер никогда не отправляет запросы в сеть.
- **0 `eval` / 0 стороннего кода**: исполняются только проверенные декларативные типы.
- **Белый список URI**: в кнопках и командах разрешены только `https://`, `http://`, `tel:`, `sms:` и `mailto:`. Схемы `javascript:`, `file://`, `content://` отклоняются на этапе валидации (`ExtensionValidator`).
- Все числовые параметры жёстко ограничиваются безопасными диапазонами.

## Структура пакета
```json
{
  "schemaVersion": 1,
  "format": "BlackExtensionPack",
  "extensions": [
    {
      "id": "unique_slug",
      "title": "Короткое название (до 48 символов)",
      "subtitle": "Описание (до 90 символов)",
      "kind": "MICRO_WIDGET | OMNIBOX_COMMAND | AUTOMATION_RULE | THEME_BLUEPRINT",
      "enabled": true,
      "pinnedToFocus": true,
      "accentHex": "#38BDF8",
      "config": {}
    }
  ]
}
```

## Поддерживаемые `kind` и `config`

### 1. `MICRO_WIDGET` (Интерактивный виджет для Фокус-экрана и классической сетки)
- `POMODORO_TIMER`: `{"archetype":"POMODORO_TIMER","durationMin":25,"breakMin":5}`
- `HABIT_COUNTER`: `{"archetype":"HABIT_COUNTER","goal":8,"step":1,"unit":"стак."}`
- `COUNTDOWN_DEADLINE`: `{"archetype":"COUNTDOWN_DEADLINE","targetDate":"2027-01-01","eventLabel":"Новый год"}`
- `DAY_PROGRESS`: `{"archetype":"DAY_PROGRESS","startHour":7,"endHour":23,"showWeek":true}`
- `CHECKLIST_CARD`: `{"archetype":"CHECKLIST_CARD","items":["Зарядка","Код","Чтение"]}`
- `QUICK_MACRO_PANEL`:
  ```json
  {
    "archetype": "QUICK_MACRO_PANEL",
    "buttons": [
      {"label": "GitHub", "actionType": "OPEN_URL", "actionTarget": "https://github.com"},
      {"label": "Фонарик", "actionType": "TOGGLE_TORCH", "actionTarget": ""},
      {"label": "Дзен", "actionType": "TOGGLE_ZEN", "actionTarget": ""}
    ]
  }
  ```

### 2. `OMNIBOX_COMMAND` (Кастомная команда поиска в App Drawer)
- Поиск по URL-шаблону (`{q}` подставляет запрос пользователя):
  `{"trigger":"гх","actionType":"OPEN_URL_TEMPLATE","target":"https://github.com/search?q={q}"}`
- Формула-калькулятор:
  `{"trigger":"ндс","actionType":"CUSTOM_FORMULA","multiplier":1.2,"offset":0,"unitLabel":"₽ с НДС"}`
- Действие лаунчера:
  `{"trigger":"студия","actionType":"LAUNCHER_ACTION","target":"OPEN_STUDIO"}`

### 3. `AUTOMATION_RULE` (Умный локальный авто-сценарий)
- По низкому заряду:
  `{"triggerType":"BATTERY_BELOW","batteryThreshold":20,"enableZen":true,"surfaceMaterial":"PURE_VOID_OLED","perfMode":"ULTRA_LIGHT"}`
- По времени суток:
  `{"triggerType":"TIME_WINDOW","startHour":23,"endHour":7,"enableZen":true,"surfaceMaterial":"PURE_VOID_OLED"}`

### 4. `THEME_BLUEPRINT` (Полный дизайн-профиль)
```json
{
  "customAccentHex": "#00F0FF",
  "surfaceMaterial": "LIQUID_FROSTED_GLASS",
  "clockStyle": "TECH_MONO",
  "clockScalePercent": 100,
  "iconCornerPercent": 16,
  "iconScalePercent": 100,
  "glassBlurRadius": 28,
  "dockRadiusDp": 18,
  "fontScalePercent": 100,
  "boldLabels": false
}
```
