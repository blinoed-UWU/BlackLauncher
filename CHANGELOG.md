# Changelog

## v6.1.0 — Obsidian Precision Design Edition (2026-12-26)
- **Единая дизайн-система Obsidian Precision (`DESIGN.md`, `colors.xml`, `UiKit.kt`, `GlassStyleHelper.kt`):**
  - Многослойная палитра обсидиановых поверхностей (`#000000 → #0B0C10 → #12141B → #191C26 → #242836`), единые hairline-рамки (`0x1AFFFFFF` / `0x29FFFFFF`), улучшенные specular-блики (`OLED 28`, `Smoked 78`, `Liquid 132`) и табличная типографика `tnum`.
  - **16 новых монохромных векторных иконок** (`24dp`, `1.75–1.8` stroke, `#FFFFFF` tintable): `ic_arrow_back`, `ic_chevron_right`, `ic_bluetooth`, `ic_volume`, `ic_bell`, `ic_sun`, `ic_rotate`, `ic_ram_clean`, `ic_sparkles`, `ic_edit`, `ic_info`, `ic_trash`, `ic_book`, `ic_layers`, `ic_target`, `ic_shield`.
  - **Кастомный `CapsuleSliderView` (`44dp`):** чистый Canvas без аллокаций в `onDraw()` с двойным контрастом иконки/текста, табличным `%` и тактильными отсечками на границах.
  - **Темизированные `SwitchCompat` и `SeekBar`:** контрастный белый бегунок `#F5F6FA` на полупрозрачном акцентном треке (`alpha=165`) и сдержанный выключенный бегунок `#8E95A8` на `#232736`.
- **Полный редизайн всех экранов Android-приложения:**
  - `ControlCenterSheet`: компактная строка телеметрии `tnum`, векторные кнопки «Студия» / «Настройки», сквирклы `2×4` (`76dp`) с едиными векторными иконками и 3 `CapsuleSliderView`.
  - `FocusPageView` & `FocusWidgetStackView`: табличные часы `tnum`, единая сегментированная капсула расписаний (`Авто · Работа · Вечер · Все · Мин`), векторные пилюли Glance (`ic_bolt`, `ic_ram_clean`, `ic_shield`) и пилюли избранного `54dp`/`60dp`.
  - `CellGridLayout`: реальная категория и `ic_chevron_right` в карточках `2×1`; верхнее выравнивание блока `infoWell` в карточках `2×2` (категория/уведомление, `launchCount×`, `#теги`, футер `Bento W×H`/фокус); вложенные ячейки `13dp` с подписями `9.5sp` в живых папках `2×2`.
  - `AnchoredIconPopup`, `AppDrawerView`, `NeuralStudioActivity`, `SettingsActivity`: векторные иконки меню, центрированная панель «✦ Спросить ИИ» (`accentTintedPill`), выровненные 44dp кнопки промпт-моста и импорта JSON, иконочные пресеты, `IndexedRow.views` со скрытием сиротских разделителей при поиске и обновлённый футер `v6.1.0 · Obsidian Precision`.
- **Обновлённый веб-сайт (`docs/`) и документация:**
  - `docs/styles.css`, `docs/index.html`, `docs/app.js` переведены на токены Obsidian Precision (`tabular-nums`, `::selection`, скроллбар, specular inset-блики, сегментированный переключатель расписаний).
  - Добавлен [DESIGN.md](DESIGN.md) с полной спецификацией цветов, радиусов, отступов, иконографики и типографики.
- **Сборка и проверки v6.1.0:**
  - Подписанный Release APK (`BlackLauncher-v6.1.0-release.apk`): **1083.4 КБ** (`1.058 МБ`, `1 109 391` байт), `SHA-256`: `c8dc421b671f83a7039200198b098aeae116f01c16cdbf681f17b148460bb3cb`.
  - **56 / 56** юнит-тестов JUnit4 (12 наборов), `lintVitalRelease`, `aapt2 dump permissions` (`0` `INTERNET`, `0` `CAMERA`) и `apksigner verify` (v2) — PASS.
  - Live Waydroid E2E (`1080×2400 @ 420 dpi`, `245` кадров): **50th 5 мс** (GPU 3 мс), **90th 12 мс** (GPU 6 мс), **95th 14 мс** (GPU 9 мс), Janky `2.86%` (`7 / 245`, `0` slow bitmap uploads); **Java Heap PSS 9.63 МБ** (`9 864 КБ`), **Total PSS 75.31 МБ** (`77 120 КБ`), Warm launch `52 мс` (ИИ-Студия) / `81 мс` (Настройки), `0` сокетов, `0` WebView, `0` фатальных сбоев в `logcat`.

## v6.0.0 — Void Synthesis Edition (2026-12-19)
- **Синтез UX нового поколения (Clean-Room архитектура по мотивам VoidLauncher, Niagara, Kvaesitso и Smart Launcher 6):**
  - **4-сторонние 2D Bento-карточки и живые папки `2×2` (`HomeItem`, `CellGridLayout`, `AnchoredIconPopup`):**
    - Поддержка многоячеечных размеров (`1×1`, `2×1`, `1×2`, `2×2` и до `4×2`) для иконок приложений и папок на рабочих столах — через быстрые пресеты контекстного меню или интерактивную 4-стороннюю рамку растягивания с живой плашкой размера (`"2 × 2"`) и тактильным откликом по границам ячеек.
    - **Monarch G2 Adaptive Corner Lock (`20dp`):** фиксация выверенного радиуса скругления `20dp` на всех многоячеечных Bento-карточках с поддержкой поверхностей `Pure OLED`, `Smoked Glass`, `Liquid Frosted` и верхнего блика `Specular Rim`.
    - **Адаптивное содержимое Bento-приложений:** `2×1` отображает иконку, заголовок, бейдж и живой сниппет уведомления; `2×2` дополнительно выводит до 2 кликабельных ярлыков приложения (`LauncherApps` shortcuts).
    - **Живые интерактивные Bento-папки (`2×1` / `2×2`):** отображают вложенные приложения прямо внутри карточки стола — одиночный тап мгновенно запускает под-приложение без открытия модального окна, а кнопка раскрытия открывает полный список папки.
  - **Расписания Фокуса и управление строкой поиска (`FocusScheduleResolver`, `FocusPageView`):**
    - Переключатель режимов Фокуса в 1 тап (`Авто` · `Работа` · `Вечер` · `Все` · `Мин`) с автоматическим определением рабочего/вечернего окна (включая ночные диапазоны вида `22:00–07:00` и фильтр будних дней `workWeekdaysOnly`).
    - Умное сопоставление по явному профилю приложения (`AppFocusBucket`), пользовательским `#тегам` и категориям с гарантией непустого списка избранного.
    - Настройка позиции строки поиска Фокуса (`FocusSearchPosition`): снизу под большой палец (`BOTTOM`), сверху под часами (`TOP`) или скрыто (`HIDDEN`).
  - **Zero-Internet AI Handoff и веб-поиск в App Drawer (`SearchHandoffHelper`, `AppDrawerView`):**
    - Быстрая панель действий при поиске: **«✦ Спросить ИИ»** (ChatGPT, Claude, Gemini, DeepSeek, Perplexity) и **«Поиск в браузере»** (DuckDuckGo, Google, Brave, Yandex).
    - Делегирование выполняется исключительно через системные `Intent.ACTION_SEND` (`text/plain`) и `Intent.ACTION_VIEW` (с копированием запроса в буфер обмена при веб-переходе) — **строго `0` разрешений `android.permission.INTERNET`** в манифесте лаунчера.
    - Автоочистка поисковой строки при запуске результата (`clearSearchOnLaunch`) и тактильная отсечка на границах прокрутки (`scrollEdgeHaptics`).
  - **Режим редактирования «4 опоры», мультивыбор, Ambient OLED Canvas и поиск по настройкам:**
    - **Edit Mode 4 Pillars (`LauncherActivity`):** *Ателье и Фон*, *Выбрать несколько* (пакетное объединение выбранных иконок в одну папку `groupHomeItemsIntoFolder` или перенос на соседний стол `moveItemsToPage`), *Виджеты и ИИ*, *Настройки*.
    - **`AmbientOledCanvasView`:** процедурные векторные фоны без единого `Bitmap` (`Чистый OLED`, `Звёздная пыль` с горизонтальным параллаксом, `Швейцарская сетка точек`, `Контуры Monarch`) с **0% нагрузки в простое** (перерисовка только на `onPageScrolled`; автоотключение в `ULTRA_LIGHT`).
    - **Каталог настроек v6 (`SettingsActivity`):** живой поиск по настройкам на русском и английском языках, полоса **1-тап пресетов** (*«⚡ 2 ГБ Турбо»*, *«🌌 Void Glass»*, *«🎯 Фокус-День»*, *«📐 Сетка 5×6»*), расширенная сетка `3×5…5×7`, гибкие настройки Дока (`4–7` слотов, нижний отступ, масштаб иконок, акцентная тонировка) и интерактивный **Гид по жестам и фишкам v6.0**.
    - **`DevFpsHudView`:** компактный отключаемый оверлей `FPS · RAM · Auto-Tune Tier`, снимающий `Choreographer.FrameCallback` мгновенно при скрытии или `onPause`.
- **Исправления ошибок и глубокая оптимизация под 2 ГБ ОЗУ:**
  - **`IconCache` (`icons_v4`):** удержание **75% горячего LRU-кэша в RAM** при системном сигнале `TRIM_MEMORY_UI_HIDDEN` (вместо полного сброса `evictAll()` при каждом запуске приложения); учёт формы иконки (`iconShape`) в ключе кэша; согласование DPI-ограничения в `getCachedImmediate`.
  - **Холодный старт (`LauncherRepository.reloadAllAsync`):** устранён повторный вызов `loadAppsBlocking()` на инициализированной базе (сокращение стартового I/O вдвое).
  - **Телеметрия запусков (`LauncherDatabase.incrementLaunchCount`):** быстрый однострочный `O(1)` SQL-апдейт счётчика запусков без сканирования таблицы `app_overrides` и с сохранением `last_launch_ms` при редактировании записи.
  - **Геометрия сетки и Дока (`GridCollisionHelper`, `addAppToDock`):** точная проверка 2D-коллизий `[cx..cx+sx-1, cy..cy+sy-1]` для всех типов элементов и учёт реального числа слотов Дока `4..7`.
  - **Нулевые покадровые аллокации:** предвыделенный `tempGlobalRect` в `CellGridLayout.mapRawPointToCell` и нулевые аллокации в `onDraw()` всех кастомных `View`.
- **Хранение данных, веб-сайт и документация:**
  - Идемпотентная миграция **SQLite WAL v4 → v5** (`span_x`/`span_y` для приложений и папок + `app_overrides.focus_profile`).
  - **BackupSerializer v6** с полной обратной совместимостью с резервными копиями v1–v5.
  - Обновлённый сайт [blinoed-uwu.github.io/BlackLauncher](https://blinoed-uwu.github.io/BlackLauncher/) с симуляцией 2D Bento-карточек, живой папки `2×2`, расписаний Фокуса, Ambient OLED Canvas и AI Handoff прямо в браузере.
- **Верификация релиза v6.0.0 (Live Waydroid E2E, 1080×2400 @ 420 dpi):**
  - Подписанный Release APK (`BlackLauncher-v6.0.0-release.apk`): **1069.5 КБ** (`1.044 МБ`, `1 095 165` байт), `SHA-256`: `156b9e8f04b264630114dbbd05e984bdd03be31eec83817b6ad983190c4b5784`.
  - Живое обновление поверх v5.0.0 (`pm install -r` → миграция SQLite `v4 → v5`) прошло с `0` сбоев и полным сохранением тегов и папок.
  - Фреймтайм (`dumpsys gfxinfo`, 2 246 кадров): **50th 6 мс** (GPU 3 мс), **90th 12 мс** (GPU 6 мс), **95th 15 мс** (GPU 8 мс), Janky **`0.98%`** (`22 / 2246`, `99.02%` плавных кадров, `0` slow bitmap uploads); память (`dumpsys meminfo`): Dalvik Heap Alloc **6.03 МБ** (`6 172 КБ`, Java Heap PSS `19.30 МБ`, `0` сокетов, `0` WebView); `0` фатальных сбоев в `logcat`.
  - **56 / 56** юнит-тестов JUnit4 (12 наборов), `lintVitalRelease`, `aapt2 dump permissions` (`0` `INTERNET`, `0` `CAMERA`) и `apksigner verify` (v2) — все проверки пройдены.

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
