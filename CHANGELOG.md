# Changelog

## v5.0.0 — Apex Flagship Edition (2026-12-17)
- **Эргономика и UX нового поколения (Niagara / Smart Launcher 6 / Kvaesitso / VoidLauncher):**
  - **Волновой алфавит (`AlphabetIndexRailView`):** плавная косинусная волна букв вдоль пальца с акцентным увеличением и плавающей OLED-лупой предпросмотра (`0` аллокаций в `onDraw()`; автоматически упрощается в `ULTRA_LIGHT`).
  - **Встроенные превью уведомлений на Фокус-экране (`FocusPageView`):** живой сниппет последнего уведомления и бейдж непрочитанных прямо в пилюлях избранных приложений + свайп вправо для открытия быстрого меню.
  - **Перелистываемый стек виджетов (`FocusWidgetStackView`):** горизонтальная колода карточек на Фокус-экране с индикаторами — *Live Glance & Telemetry* (заряд, свободная ОЗУ, профиль Auto-Tune), *Системный / ИИ-виджет*, *Быстрый блокнот* и *Мини-плеер*.
  - **Cover-папки (`HomeItem.Folder.isCoverFolder`):** одиночный тап запускает главное приложение папки, свайп вверх или контекстное меню раскрывают всю папку; переключение режима доступно прямо из `AnchoredIconPopup`.
  - **`#Теги приложений` и Power Omnibox (`AppSearchEngine`, `QuickCommandEngine`):**
    - Пользовательские теги в SQLite v4 с чипами быстрой фильтрации в App Drawer и поиском по `#тегу`.
    - **Hex Color Inspector:** ввод `#RRGGBB` показывает RGB, HSL, контраст на OLED `#000000` и живой цветовой свотч.
    - **Base Converter:** мгновенный перевод `0xff`, `hex 255`, `bin 42`, `0b101010` между DEC/HEX/BIN.
    - **Date Calculator:** расчёт дат (`дата +14`, `date +7`) и обратный отсчёт (`дней до 2027-01-01`).
    - **Quick Note Append:** `+ текст` или `заметка: текст` мгновенно добавляет запись в блокнот Фокус-экрана.
  - **Адаптивный акцент из обоев (`AdaptivePaletteExtractor`):** офлайн-извлечение цвета через `WallpaperManager.getWallpaperColors` (API 27+, без доступа к хранилищу) с алгоритмом `boostForOledContrast` (контраст ≥ 4.5:1 на чёрном OLED).
- **Физика движения и визуальная полировка:**
  - **`TactileSpringHelper`:** упругий пружинный отклик нажатия (`SpringAnimation`) и композитный GPU-каскад появления (`translationY` + `alpha`) с автоматическим обходом в `ULTRA_LIGHT` и системном `Reduced Motion`.
  - **Specular Glass Rim и пул 3 волн касания (`GlassStyleHelper`, `LiquidRippleOverlayView`):** верхний 1dp-блик на `Smoked Glass` / `Liquid Frosted Glass` и предвыделенный пул из 3 одновременных touch-ripple без аллокаций в `onDraw()`.
- **Данные, хранение и совместимость:**
  - Безопасная миграция **SQLite WAL v3 → v4** (`home_items.is_cover` + таблица `app_tags` с индексом).
  - Формат резервных копий **BackupSerializer v5** с полной обратной совместимостью с JSON-бэкапами v1–v4.
- **GitHub-инфраструктура, CI и веб-сайт:**
  - Новый [SECURITY.md](SECURITY.md), структурированные формы Issue (`bug_report.yml`, `feature_request.yml`) и шаблон PR с чеклистом приватности и 2 ГБ ОЗУ.
  - Обновлённый CI **Privacy & APK Size Gate** (проверка `aapt2 dump permissions`, контроль веса APK и сводка в GitHub Step Summary).
  - Флагманский веб-сайт (`docs/`) с **интерактивным Live Phone Atelier** (переключение OLED/Glass, палитр, Фокуса, Cover-папок, Wave-алфавита и Power Omnibox в браузере), таблицей сравнения и обновлённой Web ИИ-Студией.
- **Верификация релиза v5.0.0 (Live Waydroid E2E, 1080×2400):**
  - Подписанный Release APK (`BlackLauncher-v5.0.0-release.apk`): **1021.0 КБ** (`0.997 МБ`, `1 045 513` байт), `SHA-256`: `0f756f09bb1bbb74e7463762bf2f8307f8acf0a828981aa2387fb65f4ed78da5`.
  - Фреймтайм (`dumpsys gfxinfo`, 509 кадров): **50th 5 мс** (GPU 3 мс), **90th 10 мс** (GPU 5 мс), **95th 17 мс** (GPU 7 мс), Janky `1.96%` (`10 / 509`); память (`dumpsys meminfo`): Dalvik Heap Alloc **5.0 МБ** (`Java Heap PSS 12.3 МБ`, `0` сокетов, `0` WebView); `0` фатальных сбоев в `logcat`.
  - **37 / 37** юнит-тестов JUnit4 (9 наборов), `lintVitalRelease`, `aapt2 dump permissions` (0 `INTERNET`, 0 `CAMERA`) и `apksigner verify` (v2) — все проверки пройдены.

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
