# Changelog

## v4.0.0 — Neural & Atelier Edition (2026-12-16)
- **Black Neural Studio (`com.blacklauncher.app.neural.*`):**
  - Встроенный офлайн ИИ-композитор (`LocalNeuralComposer`) для создания функций по текстовому описанию на русском и английском языках (<5 мс, без сети).
  - 6 интерактивных нативных ИИ-виджетов (`POMODORO_TIMER`, `HABIT_COUNTER`, `COUNTDOWN_DEADLINE`, `DAY_PROGRESS`, `CHECKLIST_CARD`, `QUICK_MACRO_PANEL`) для Фокус-экрана и классических столов (с перетаскиванием и 4-сторонним изменением размера).
  - Кастомные ИИ-команды для поиска App Drawer (`OPEN_URL_TEMPLATE`, `CUSTOM_FORMULA`, `LAUNCHER_ACTION`).
  - Авто-сценарии по заряду и времени суток (`BATTERY_BELOW`, `TIME_WINDOW`, `CHARGING_CONNECTED`).
  - Авторские дизайн-профили (`THEME_BLUEPRINT`) с применением в 1 тап.
  - 1-тап промпт-мост для ChatGPT / Gemini / Claude / DeepSeek + песочница `ExtensionValidator` (авто-извлечение из Markdown, 0 `eval`, белый список URI).
- **Детализация Atelier:**
  - Свой HEX-акцент `#RRGGBB` для всего интерфейса.
  - Масштаб и жирность шрифта подписей, внешние отступы сетки (`4–28 dp`), скругление (`10–38 dp`) и прозрачность (`35–100%`) Дока, яркость контуров стекла (`0–100%`).
  - Настраиваемый двойной тап (`DoubleTapAction`), кнопка Home на главном экране (`HomeKeyAction`) и глобальный переключатель виброотклика.
- **Оптимизации и экосистема:**
  - Кэшированный поисковый индекс в `AppSearchEngine` (0 лишних строковых аллокаций на клавишу).
  - Нулевые аллокации `RectF` в `CellGridLayout.dispatchDraw`.
  - Миграция SQLite v3 (`neural_extensions` + `NEURAL_WIDGET`) и JSON-бэкап v4.
  - Полный GitHub-проект, CI-сборка и живой веб-сайт с браузерным конструктором ИИ-модулей.

## v3.0.0 — Void Edition
- Непрерывный Drag-and-Drop с верхней панелью действий, автоперелистыванием у краёв и автоматическим созданием/пополнением папок.
- Привязанный поповер иконки (`AnchoredIconPopup`) с живыми `LauncherApps` шорткатами и превью уведомлений.
- 3 материала поверхностей (`Pure Void OLED`, `Obsidian Smoked Glass`, `Liquid Frosted Glass` с Android 12+ `RenderEffect` блюром).
- 4 стиля часов (*Void Lockscreen*, *Minimal Light*, *Tech Monospace*, *Compact Pill*) + Liquid Touch Ripple.
- Визуальный режим обзора и редактирования (щипок двумя пальцами или долгий тап) + 4-стороннее изменение размера системных виджетов.
- Встроенная Панель управления по свайпу вниз, Monarch-скругление иконок `8–50%`, числовые бейджи и системное закрепление PWA/ярлыков (`PinRequestActivity`).

## v2.0.0 — Stealth Apex Pro
- 4 стиля анимаций окон (`WindowAnimationController`), кастомные OLED Bottom-Sheet шторки и интерактивный App Drawer.
- Stealth-капсула быстрых инструментов (ОЗУ, аппаратный фонарик без `CAMERA`, сеть, Дзен-режим), Быстрая заметка и панель плеера «Сейчас играет».
- 6 OLED-акцентов, Omnibox-калькулятор с `%`, офлайн-конвертер величин и умные категории App Drawer.

## v1.0.0 — Core Foundation
- Гибридный рабочий стол (Фокус + классические столы), адаптивная векторная иконка *Stealth Apex*, умная автонастройка под устройства от 2 ГБ ОЗУ, Hidden Vault с солёным SHA-256 PIN, SQLite WAL и локальный JSON-бэкап.
