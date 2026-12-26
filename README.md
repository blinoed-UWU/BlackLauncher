<div align="center">
  <img src="docs/assets/icon-stealth-apex.svg" alt="Black Launcher Stealth Apex" width="88" height="88" />
  <h1>Black Launcher v6.1.0 («Obsidian Precision Edition»)</h1>
  <p>
    <strong>Сверхлёгкий флагманский Android-лаунчер весом 1083.4 КБ (1.058 МБ) на чистом Kotlin без доступа к сети (0 разрешений <code>INTERNET</code>): дизайн-система Obsidian Precision, 16 единых векторных иконок, 44dp капсульные слайдеры, 2D Bento-карточки и живые папки <code>2×2</code> с углами Monarch <code>20dp</code>, расписания Фокуса, ИИ-мост через системные Intent и глубокие оптимизации под 2 ГБ ОЗУ.</strong>
  </p>
  <p>
    <a href="https://blinoed-uwu.github.io/BlackLauncher/"><strong>Открыть сайт и Live Ателье v6.1</strong></a> ·
    <a href="https://github.com/blinoed-UWU/BlackLauncher/releases/download/v6.1.0/BlackLauncher-v6.1.0-release.apk"><strong>Скачать Release APK (1083.4 КБ)</strong></a> ·
    <a href="DESIGN.md"><strong>Дизайн-система</strong></a> ·
    <a href="SECURITY.md"><strong>Приватность и проверка APK</strong></a> ·
    <a href="docs/NEURAL_EXTENSIONS_SPEC.md"><strong>Спецификация ИИ-модулей</strong></a> ·
    <a href="CHANGELOG.md"><strong>Changelog</strong></a>
  </p>
  <p>
    <a href="https://github.com/blinoed-UWU/BlackLauncher/actions/workflows/android-ci.yml">
      <img src="https://img.shields.io/github/actions/workflow/status/blinoed-UWU/BlackLauncher/android-ci.yml?branch=main&style=flat-square&label=Android%20CI" alt="Android CI Status" />
    </a>
    <a href="https://github.com/blinoed-UWU/BlackLauncher/releases/tag/v6.1.0">
      <img src="https://img.shields.io/badge/Release-v6.1.0%20Obsidian%20Precision-38BDF8?style=flat-square" alt="Release v6.1.0" />
    </a>
    <img src="https://img.shields.io/badge/APK-1083.4%20KB%20(1.058%20MB)-34D399?style=flat-square" alt="APK 1083.4 KB" />
    <img src="https://img.shields.io/badge/INTERNET%20%2F%20CAMERA-0%20permissions-22C55E?style=flat-square" alt="Zero Internet and Camera permissions" />
    <img src="https://img.shields.io/badge/Android-8.0%E2%80%9315%2B%20(API%2026%E2%80%9335)-11131B?style=flat-square" alt="Android 8.0-15+ Min API 26" />
    <img src="https://img.shields.io/badge/UI-Pure%20Kotlin%20Views-0EA5E9?style=flat-square" alt="Pure Kotlin Views" />
    <img src="https://img.shields.io/badge/License-MIT-E4E4E7?style=flat-square" alt="MIT License" />
  </p>
</div>

---

## Что нового в v6.1.0 («Obsidian Precision Design Edition»)

Полный редизайн всех экранов приложения и веб-сайта в единой системе **[DESIGN.md](DESIGN.md)** — **Obsidian Precision** (`#000000 → #0B0C10 → #12141B → #191C26`, hairline-бордеры `0x1AFFFFFF` / `0x29FFFFFF`, нулевой визуальный шум и строгая табличная типографика `tnum`):

- **16 единых векторных иконок** (`24dp`, `1.75–1.8` stroke, `#FFFFFF` tintable) — замена разнородных эмодзи и ASCII-символов во всём приложении (`ControlCenterSheet`, `AnchoredIconPopup`, `SettingsActivity`, `FocusWidgetStackView`, `NeuralStudioActivity`).
- **Кастомный `CapsuleSliderView` (`44dp`)** в Панели управления — чистый Canvas без аллокаций в `onDraw()` с двойным контрастом иконки/текста и тактильными отсечками по краям.
- **Темизированные `SwitchCompat` и `SeekBar`** (`UiKit.styleSwitch` / `styleSeekBar`) — контрастный белый бегунок `#F5F6FA` на полупрозрачном акцентном треке (`alpha=165`).
- **Фокус-экран и Bento-сетка 2×2**: единая сегментированная капсула расписаний (`Авто · Работа · Вечер · Все · Мин`), верхнее выравнивание блока информации в карточке `2×2` (категория/счётчик запусков/`#теги`), вложенные ячейки `13dp` с подписями `9.5sp` в живой папке `2×2`.
- **Чистые списки настроек и центрированные панели действий**: hairline-разделители автоматически скрываются при фильтрации в `SettingsActivity`, а кнопки промпт-моста в `NeuralStudioActivity` и панель `«✦ Спросить ИИ»` в `AppDrawerView` выровнены строго по центру.
- **Обновлённый сайт (`docs/`)**: единые токены Obsidian Precision, `tabular-nums`, specular inset-блики и сегментированная шкала расписаний.

## Фундамент v6.0.0 («Void Synthesis Edition»)

Шестой релиз объединяет оригинальную clean-room реализацию лучших UX-идей современных лаунчеров (*VoidLauncher `Navoto01` & `Foxpace`, Niagara, Kvaesitso, Smart Launcher 6*) с точечной инженерной оптимизацией под устройства от **2 ГБ ОЗУ**:

- **4-сторонние 2D Bento-карточки, живые папки `2×2` и углы Monarch `20dp`**:
  - Любую иконку приложения или папку на рабочем столе можно растянуть до `2×1`, `1×2` или `2×2` (через пресеты в `AnchoredIconPopup` или 4-стороннюю рамку с живым индикатором размера и тактильным откликом по границам ячеек).
  - **Bento-карточки приложений (`2×1` / `2×2`)** показывают живой сниппет уведомлений, счётчик непрочитанных и до 2 кликабельных системных ярлыков (`LauncherApps` shortcuts).
  - **Живые Bento-папки (`2×1` / `2×2`)** выводят вложенные иконки прямо на рабочий стол: одиночный тап мгновенно запускает нужное под-приложение без открытия промежуточного окна, а кнопка раскрытия открывает полную папку.
  - **Monarch G2 Adaptive Corner Lock (`20dp`)**: крупные карточки сохраняют выверенный радиус скругления `20dp` с верхним бликом `Specular Rim` без визуального «размывания» углов.
- **Расписания Фокуса (`FocusScheduleResolver`) и строка поиска под палец**:
  - Автоматическая и ручная фильтрация избранного на Фокус-экране (`Авто · Работа · Вечер · Все · Мин`) с поддержкой будних дней, дневных (`09:00–18:00`) и ночных (`22:00–07:00`) интервалов, пользовательских `#тегов` и персональных корзин приложений (`AppFocusBucket`).
  - Настраиваемое положение строки поиска на Фокус-экране (`FocusSearchPosition`): снизу под большой палец (`BOTTOM`), сверху под часами (`TOP`) или скрыто (`HIDDEN`).
- **Zero-Internet AI Handoff и веб-поиск из App Drawer (`SearchHandoffHelper`)**:
  - При вводе запроса в App Drawer появляется полоса быстрых переходов **«✦ Спросить ИИ»** (ChatGPT, Claude, Gemini, DeepSeek, Perplexity) и **«Поиск в браузере»** (DuckDuckGo, Google, Brave, Yandex).
  - Передача работает исключительно через системные `Intent.ACTION_SEND` (`text/plain`) и `Intent.ACTION_VIEW` (с резервным копированием промпта в буфер обмена) — у самого лаунчера остаётся **строго 0 разрешений `INTERNET`** и 0 сетевых сокетов. Добавлена автоочистка поиска после запуска (`clearSearchOnLaunch`) и тактильная отсечка на краях списка (`scrollEdgeHaptics`).
- **Процедурный Ambient OLED Canvas, 4 опоры редактирования, поиск по настройкам и Live FPS/RAM HUD**:
  - `AmbientOledCanvasView` рисует деликатные процедурные фоны без единого `Bitmap` (`Чистый OLED #000000`, `Звёздная пыль` с параллаксом при свайпе столов, `Швейцарская сетка точек`, `Контуры Monarch`) и имеет **0% нагрузки на CPU в простое** (перерисовывается только на `onPageScrolled`).
  - Режим редактирования столов перестроен вокруг **4 опор** (*Ателье и Фон*, *Выбрать несколько* с пакетной сборкой отмеченных иконок в одну папку или переносом на соседний стол, *Виджеты и ИИ*, *Настройки*) + расширенная сетка `3×5…5×7` и гибкий Док на `4–7` слотов.
  - Экран настроек получил **живой поиск по всем параметрам (RU/EN)**, полосу **1-тап пресетов** (*«⚡ 2 ГБ Турбо»*, *«🌌 Void Glass»*, *«🎯 Фокус-День»*, *«📐 Сетка 5×6»*), интерактивный **Гид по жестам v6.0** и отключаемый оверлей разработчика **`DevFpsHudView`** (`FPS · RAM · Tier`).

### Инженерные оптимизации v6.0 под слабые устройства (от 2 ГБ ОЗУ)

| Узел ядра | Что исправлено и ускорено в v6.0.0 | Эффект на 2 ГБ ОЗУ |
|---|---|---|
| `IconCache` (`icons_v4`) | На `TRIM_MEMORY_UI_HIDDEN` (срабатывает при каждом выходе в приложение) удерживается **75% горячего LRU-кэша** вместо `evictAll()`; форма иконки включена в ключ кэша; выровнен DPI-лимит в `getCachedImmediate`. | Мгновенный возврат на рабочий стол без перекодирования иконок |
| `LauncherRepository.reloadAllAsync` | Убран повторный вызов `loadAppsBlocking()` при холодном старте на уже инициализированной БД. | **−50% дискового I/O** при холодном запуске |
| `SQLite WAL v5` (`incrementLaunchCount`) | Однострочное `O(1)` обновление счётчика запусков с сохранением `last_launch_ms` без сканирования всей таблицы `app_overrides`. | Отсутствие микрофризов при старте приложений |
| `GridCollisionHelper` | Полная проверка пересечений 2D-прямоугольников `[cx..cx+sx-1, cy..cy+sy-1]` и динамические границы Дока `4..7`. | Надёжное изменение размеров Bento без наложений |
| `AmbientOledCanvasView` & `CellGridLayout` | Предвыделенные `Rect`/`Paint`/`Path` вне `onDraw()` и `mapRawPointToCell`; отсутствие фонового цикла перерисовки. | **0 аллокаций на кадр** (0 пауз GC во время драга и свайпов) |
| `DevFpsHudView` | Подписка на `Choreographer.FrameCallback` активна строго при `VISIBLE && isResumed` и мгновенно снимается в `onPause`. | **0% фонового расхода батареи** |

### Фундамент флагманских возможностей (v1–v5, сохранён и развит в v6)

- **Волновой алфавит (`AlphabetIndexRailView`)** с косинусной волной и OLED-лупой + **живые превью уведомлений** прямо в пилюлях Фокуса.
- **Cover-папки** (короткий тап запускает главное приложение папки, свайп вверх раскрывает папку) и **адаптивный акцент из обоев** (`WallpaperColors`, контраст ≥ 4.5:1 на OLED).
- **`#Теги приложений` и Power Omnibox**: Hex Color Inspector (`#00E5FF`), конвертер систем счисления (`0xff`, `bin 42`), калькулятор дат (`дата +14`), калькулятор с `%` и быстрые заметки (`+ текст`).
- **4-карточный свайп-стек виджетов (`FocusWidgetStackView`)** и встроенная офлайн **ИИ-Студия (`Black Neural Studio`)** с песочницей `BlackExtensionPack v1`.

---

## Честное сравнение с популярными лаунчерами

| Критерий | **Black Launcher v6** | VoidLauncher | Niagara Launcher | Kvaesitso | Smart Launcher 6 | Lawnchair |
|---|---|---|---|---|---|---|
| **Размер APK** | **1083.4 КБ (1.058 МБ)** | < 2–4 МБ | ~12–16 МБ | ~18–25 МБ | ~22–30 МБ | ~10–18 МБ |
| **Нагрузка на ОЗУ / слабые смартфоны** | **Минимальная** (Pure Views, авто-тюнер от 2 ГБ, 75% hot cache) | Минимальная | Лёгкая | Средняя (Compose) | Средняя / выше | Средняя |
| **0 разрешений `INTERNET` (офлайн)** | **Да (проверяется в CI)** | **Да** | Нет | Нет (опц. плагины) | Нет | Нет |
| **2D Bento-карточки + живые папки `2×2`** | **Да (Monarch `20dp`, 1-тап старт)** | **Да (2D Resize)** | Нет (список) | Нет | Icon Groups (Pro) | Нет |
| **Расписания Фокуса + AI Handoff без сети** | **Да (`Авто/Работа/Вечер` + `Intent`)** | В части форков | Нет | Нет | Нет | Нет |
| **Cover-папки (тап → старт, свайп → папка)** | **Да** | Нет | Pop-up папки | Нет | **Да (эталон)** | Кастом |
| **`#Теги приложений` + Power Omnibox** | **Да (`#tag`, HEX, Base, Date, `+ note`)** | Базовый поиск | Базовый поиск | **Да (эталон)** | Базовый поиск | Базовый поиск |
| **Волновой алфавит + превью уведомлений** | **Да** | Алфавит-столбец | **Да (эталон)** | Нет | Нет | Нет |
| **Свайп-стек виджетов + Офлайн ИИ-Студия** | **Да (`FocusWidgetStack` + JSON)** | Нет | Стек (Pro) | Нет | Стек (Pro) | Нет |
| **Поиск по настройкам + Live FPS/RAM HUD** | **Да + 1-тап пресеты** | HUD в Dev | Нет | Поиск | Поиск | Поиск |
| **Лицензия / открытый код** | **MIT (100% Clean-Room Open Source)** | Open Source / форки | Проприетарный | GPL-3.0 | Проприетарный | Apache-2.0 |

---

## Скриншоты (живой прогон в Waydroid, Android 13, 1080×2400)

<p align="center">
  <img src="docs/assets/screenshots/home_focus.png" width="30%" alt="Фокус-экран v6.0.0: чипы расписания, строка поиска и 4-карточный стек виджетов" />
  <img src="docs/assets/screenshots/home_grid.png" width="30%" alt="Bento-сетка v6.0.0: 2D карточки приложений, живая папка 2×2 с углами Monarch 20dp и Док" />
  <img src="docs/assets/screenshots/app_drawer.png" width="30%" alt="App Drawer v6.0.0: Zero-Internet AI Handoff, Hex Inspector #00E5FF, #теги и волновой алфавит" />
</p>
<p align="center">
  <img src="docs/assets/screenshots/control_center.png" width="30%" alt="Встроенная Панель управления поверх аппаратного GPU-блюра" />
  <img src="docs/assets/screenshots/neural_studio.png" width="30%" alt="Встроенная офлайн ИИ-Студия функций (0 Internet)" />
  <img src="docs/assets/screenshots/settings.png" width="30%" alt="Настройки v6.0.0: живой поиск, 1-тап пресеты, Live FPS/RAM HUD и гид по жестам" />
</p>

---

## Архитектура v6.0.0

```mermaid
flowchart TD
    subgraph Core["Core, Schedules & Zero-Network Helpers"]
        Prefs["LauncherPrefs v6 & AdaptivePaletteExtractor"]
        Tuner["PerformanceAutoTuner (ULTRA_LIGHT / BALANCED / HIGH_FLUIDITY)"]
        Sched["FocusScheduleResolver (Weekday & Overnight Windows)"]
        GridMath["GridCollisionHelper (2D Multi-Cell Bounds) & IconCache v4 (75% Hot LRU)"]
        Search["AppSearchEngine (#tags), QuickCommandEngine & SearchHandoffHelper (Intent Only)"]
    end

    subgraph Storage["Persistence Layer (Offline Only)"]
        DB["SQLite WAL v5 (home_items span_x/y + is_cover + focus_profile + app_tags)"]
        Repo["LauncherRepository (Single-Pass Start, O(1) Launch Count, Hidden Vault)"]
        Backup["BackupSerializer v6 (Backward-compatible v1-v5 JSON)"]
    end

    subgraph UI["Native Kotlin Views & Procedural Canvas (0 Compose / 0 Material)"]
        Ambient["AmbientOledCanvasView (0% Idle CPU) & DevFpsHudView (Lifecycle Choreographer)"]
        Focus["FocusPageView (Schedule Chips, Top/Bottom QSB & FocusWidgetStackView)"]
        Grid["CellGridLayout (2D Bento Cards, Live 2x2 Folders, Monarch 20dp, Multi-Select)"]
        Drawer["AppDrawerView (Zero-Internet AI Handoff, Wave Alphabet Rail & Omnibox)"]
        Settings["SettingsActivity (Instant RU/EN Search, 1-Tap Presets & Gesture Guide)"]
    end

    subgraph Neural["Offline AI Studio (Zero-Network Sandbox)"]
        Composer["LocalNeuralComposer (<5ms) & LLM Intent Bridge"]
        Validator["ExtensionValidator (BlackExtensionPack v1, 0 eval, URI Allowlist)"]
    end

    Prefs --> UI
    Tuner --> Ambient
    Sched --> Focus
    GridMath --> Grid
    Search --> Drawer
    DB <--> Repo
    Repo <--> Backup
    Repo <--> UI
    Repo <--> Settings
    Composer --> Validator
    Validator --> Repo
    Validator --> Focus
    Validator --> Grid
```

---

## Замеры, приватность и верификация

| Параметр | Фактический результат (v6.1.0) |
|---|---|
| Архитектура | Чистый Kotlin + Android Views/Canvas + SQLite WAL v5 (без Compose, Material и WebView) |
| Версия (`aapt2 dump badging`) | `com.blacklauncher.app` · `versionCode=7` · `versionName="6.1.0"` · API `26–35` |
| Размер подписанного Release APK | **1083.4 КБ** (`1.058 МБ` · `1 109 391` байт · `R8 minify` + `shrinkResources`) |
| Разрешения `INTERNET` и `CAMERA` | **0** (`aapt2 dump permissions` PASS · `0` сокетов · `0` WebView · AI Handoff только через `ACTION_SEND` / `ACTION_VIEW`) |
| Цифровая подпись (`apksigner verify`) | **PASS** (APK Signature Scheme v2, 1 подписант) |
| Миграция и резервные копии | Живое обновление **SQLite v4 → v5** поверх v5.0.0 без потери данных + **BackupSerializer v6** (совместим с v1–v5) |
| Фреймтайм (`dumpsys gfxinfo`, 245 кадров) | **50th: 5 мс** (GPU 3 мс) · **90th: 12 мс** (GPU 6 мс) · **95th: 14 мс** (GPU 9 мс) · Jank **2.86%** (`7 / 245`, `0` slow bitmap uploads) |
| Память (`dumpsys meminfo`, Waydroid v6.1) | **Java Heap PSS 9.63 МБ** (`9 864 КБ`) · Total PSS `75.31 МБ` (`77 120 КБ`) · Warm launch `52 мс` / `81 мс` (`0` сокетов · `0` WebView) |
| Автотесты и стабильность | **56 / 56 JUnit4** (12 наборов) + `lintVitalRelease` PASS + `0` фатальных сбоев в `logcat` |
| SHA-256 (`BlackLauncher-v6.1.0-release.apk`) | `c8dc421b671f83a7039200198b098aeae116f01c16cdbf681f17b148460bb3cb` |

---

## Сборка и независимая проверка APK

Требуется **JDK 21** (или 17+) и **Android SDK Platform 35**:

```bash
git clone https://github.com/blinoed-UWU/BlackLauncher.git
cd BlackLauncher
./gradlew testDebugUnitTest lintVitalRelease assembleDebug assembleRelease
```

Независимая проверка разрешений, подписи и контрольной суммы (подробнее в [SECURITY.md](SECURITY.md)):

```bash
# 1. Убедиться, что в APK нет INTERNET и CAMERA
aapt2 dump permissions BlackLauncher-v6.1.0-release.apk

# 2. Проверить цифровую подпись APK (v2/v3)
apksigner verify --verbose BlackLauncher-v6.1.0-release.apk

# 3. Сверить контрольную сумму SHA-256
sha256sum BlackLauncher-v6.1.0-release.apk
```

Лицензия: [MIT](LICENSE) · Сообщить об уязвимости: [SECURITY.md](SECURITY.md) · Правила контрибуции: [CONTRIBUTING.md](CONTRIBUTING.md).
