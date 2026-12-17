<div align="center">
  <img src="docs/assets/icon-stealth-apex.svg" alt="Black Launcher Stealth Apex" width="88" height="88" />
  <h1>Black Launcher v5.0.0 («Apex Flagship Edition»)</h1>
  <p>
    <strong>Сверхлёгкий флагманский Android-лаунчер весом 1021 КБ (0.997 МБ) на чистом Kotlin: True Black OLED, волновой алфавит, Cover-папки, <code>#теги</code> и Power Omnibox, свайп-стек виджетов, тактильные пружины и офлайн ИИ-Студия с 0 разрешений <code>INTERNET</code>.</strong>
  </p>
  <p>
    <a href="https://blinoed-uwu.github.io/BlackLauncher/"><strong>Открыть сайт и Live Ателье</strong></a> ·
    <a href="https://github.com/blinoed-UWU/BlackLauncher/releases/download/v5.0.0/BlackLauncher-v5.0.0-release.apk"><strong>Скачать Release APK (1021 КБ)</strong></a> ·
    <a href="SECURITY.md"><strong>Приватность и проверка APK</strong></a> ·
    <a href="docs/NEURAL_EXTENSIONS_SPEC.md"><strong>Спецификация ИИ-модулей</strong></a> ·
    <a href="CHANGELOG.md"><strong>Changelog</strong></a>
  </p>
  <p>
    <a href="https://github.com/blinoed-UWU/BlackLauncher/actions/workflows/android-ci.yml">
      <img src="https://img.shields.io/github/actions/workflow/status/blinoed-UWU/BlackLauncher/android-ci.yml?branch=main&style=flat-square&label=Android%20CI" alt="Android CI Status" />
    </a>
    <a href="https://github.com/blinoed-UWU/BlackLauncher/releases/tag/v5.0.0">
      <img src="https://img.shields.io/badge/Release-v5.0.0%20Apex%20Flagship-38BDF8?style=flat-square" alt="Release v5.0.0" />
    </a>
    <img src="https://img.shields.io/badge/APK-1021%20KB%20(0.997%20MB)-34D399?style=flat-square" alt="APK 1021 KB" />
    <img src="https://img.shields.io/badge/INTERNET%20%2F%20CAMERA-0%20permissions-22C55E?style=flat-square" alt="Zero Internet and Camera permissions" />
    <img src="https://img.shields.io/badge/Android-8.0%E2%80%9315%2B%20(API%2026%E2%80%9335)-11131B?style=flat-square" alt="Android 8.0-15+ Min API 26" />
    <img src="https://img.shields.io/badge/UI-Pure%20Kotlin%20Views-0EA5E9?style=flat-square" alt="Pure Kotlin Views" />
    <img src="https://img.shields.io/badge/License-MIT-E4E4E7?style=flat-square" alt="MIT License" />
  </p>
</div>

---

## Что нового в v5.0.0 («Apex Flagship Edition»)

Пятое поколение объединяет лучшие эргономические находки современных Android-лаунчеров в одном нативном бинарнике без Compose, без сетевых разрешений и с автонастройкой под устройства от **2 ГБ ОЗУ**:

- **Волновой алфавит и встроенные превью уведомлений** *(вдохновлено Niagara)*:
  - Правая линейка `AlphabetIndexRailView` при касании плавно изгибается по косинусной волне, увеличивает активную букву с акцентным свечением и выводит плавающую OLED-лупу рядом с пальцем (0 аллокаций в `onDraw()`).
  - Избранные пилюли на Фокус-экране показывают живой сниппет последнего уведомления прямо под названием приложения, счётчик непрочитанных и открывают быстрые действия по свайпу вправо.
- **Cover-папки и адаптивный акцент из обоев** *(вдохновлено Smart Launcher 6)*:
  - Любую папку на сетке можно перевести в режим **Cover Folder**: короткий тап мгновенно запускает главное приложение папки, а свайп вверх (или долгое удержание) раскрывает содержимое.
  - `AdaptivePaletteExtractor` извлекает палитру системных обоев через `WallpaperManager.getWallpaperColors` (Android 8.1+ / API 27+, без доступа к памяти) и автоматически усиливает яркость до контраста **≥ 4.5:1** на чистом OLED `#000000`.
- **`#Теги приложений` и Power Omnibox** *(вдохновлено Kvaesitso)*:
  - Назначайте пользовательские теги (`#работа`, `#игры`, `#финансы`, `#инструменты`) через контекстное меню любой иконки и фильтруйте App Drawer в один тап или префиксным запросом `#...`.
  - Встроенные офлайн-инструменты поиска в Omnibox:
    - **Hex Color Inspector:** `#00E5FF` → RGB, HSL, OLED-контраст и живой цветовой свотч.
    - **Конвертер систем счисления:** `0xff`, `hex 255`, `bin 42`, `0b101010` → DEC / HEX / BIN.
    - **Калькулятор дат:** `дата +14`, `date +7`, `дней до 2027-01-01`.
    - **Мгновенная заметка:** `+ купить молоко` или `заметка: позвонить` добавляет запись прямо в блокнот Фокус-экрана.
- **Перелистываемый стек виджетов (`FocusWidgetStackView`)**:
  - Компактная горизонтальная колода карточек на Фокус-экране с OLED-индикаторами: *Live Glance & Telemetry* (батарея, свободная ОЗУ, профиль Auto-Tune), *Системный / ИИ-виджет*, *Быстрый блокнот* и *Мини-плеер*.
- **Тактильные пружины и Specular Glass Rim** *(вдохновлено VoidLauncher)*:
  - `TactileSpringHelper` даёт упругий физический отклик нажатия (`SpringAnimation`) и плавный GPU-каскад появления списков, автоматически отключаясь в `PerformanceTier.ULTRA_LIGHT` и при системном `Reduced Motion`.
  - Поверхности `Obsidian Smoked Glass` и `Liquid Frosted Glass` получили деликатный верхний 1dp-блик (`Specular Rim`) на чистом `Canvas`/`Drawable`, а `LiquidRippleOverlayView` — пул из 3 одновременных волн касания с 0 аллокациями на кадр.
- **Офлайн ИИ-Студия (`Black Neural Studio`) и Web-конструктор**:
  - Создание виджетов (`POMODORO_TIMER`, `HABIT_COUNTER`, `COUNTDOWN_DEADLINE`, `DAY_PROGRESS`, `CHECKLIST_CARD`, `QUICK_MACRO_PANEL`), команд поиска, авто-сценариев и дизайн-профилей по текстовому запросу без интернета + экспорт/импорт `BlackExtensionPack v1` на сайте [blinoed-uwu.github.io/BlackLauncher](https://blinoed-uwu.github.io/BlackLauncher/#neural-studio).

---

## Честное сравнение с популярными лаунчерами

| Критерий | **Black Launcher v5** | Niagara Launcher | Kvaesitso | Smart Launcher 6 | Lawnchair | VoidLauncher |
|---|---|---|---|---|---|---|
| **Размер APK** | **1021 КБ (0.997 МБ)** | ~12–16 МБ | ~18–25 МБ | ~22–30 МБ | ~10–18 МБ | < 2 МБ |
| **Нагрузка на ОЗУ / слабые смартфоны** | **Минимальная** (Pure Kotlin Views, автонастройка от 2 ГБ) | Лёгкая | Средняя (Compose) | Средняя / выше | Средняя | Минимальная |
| **0 разрешений `INTERNET` (офлайн)** | **Да (проверяется в CI)** | Нет | Нет (опц. плагины) | Нет | Нет | Да |
| **Cover-папки (тап → старт, свайп → папка)** | **Да** | Нет | Нет | **Да** | Нет | Нет |
| **`#Теги приложений` + Power Omnibox** | **Да (`#tag`, HEX, Base, Date, `+ note`)** | Базовый поиск | **Да (расширенный)** | Базовый поиск | Базовый поиск | Минимальный |
| **Волновой алфавит + превью уведомлений** | **Да** | **Да (эталон)** | Нет | Нет | Нет | Нет |
| **Свайп-стек виджетов на главном экране** | **Да (`FocusWidgetStack`)** | Да (Pro) | Нет | **Да (Pro)** | Нет | Нет |
| **Офлайн ИИ-Студия модулей (`JSON` песочница)** | **Да (встроена + Web)** | Нет | Нет | Нет | Нет | Нет |
| **Лицензия / открытый код** | **MIT (100% Open Source)** | Проприетарный / Freemium | GPL-3.0 | Проприетарный / Pro | Apache-2.0 | Open Source |

> Таблица отражает ключевые архитектурные отличия. Если вам нужна глубокая интеграция с облачными календарями и плагинами погоды — отличным выбором остаётся Kvaesitso; если приоритет — минимальный вес, нулевой сетевой след, плавность на слабом железе и максимум возможностей в одном автономном APK — создан Black Launcher v5.

---

## Скриншоты (базовый прогон Waydroid v4.0, Android 13, 1080×2400)

<p align="center">
  <img src="docs/assets/screenshots/03-home-ai-widget.png" width="30%" alt="Фокус-экран Black Launcher" />
  <img src="docs/assets/screenshots/02-neural-studio.png" width="30%" alt="Встроенная ИИ-Студия функций" />
  <img src="docs/assets/screenshots/05-liquid-drawer.png" width="30%" alt="App Drawer с аппаратным GPU-блюром" />
</p>
<p align="center">
  <img src="docs/assets/screenshots/01-home-void.png" width="30%" alt="Pure Void OLED домашний экран" />
  <img src="docs/assets/screenshots/04-control-center.png" width="30%" alt="Встроенная Панель управления" />
  <img src="docs/assets/screenshots/06-atelier-overview.png" width="30%" alt="Визуальный режим обзора и редактирования" />
</p>

*(Показаны проверенные снимки базовой серии Waydroid v4.0; live-прогон v5.0.0 в Waydroid будет добавлен после перезагрузки ядра сборочного хоста. Живое превью всех экранов v5.0.0 доступно в [Live Ателье на сайте](https://blinoed-uwu.github.io/BlackLauncher/#atelier-live).)*

---

## Архитектура

```mermaid
flowchart TD
    subgraph Core["Core & Autotune Layer"]
        Prefs["LauncherPrefs v5 & AdaptivePaletteExtractor"]
        Tuner["PerformanceAutoTuner (ULTRA_LIGHT / BALANCED / HIGH_FLUIDITY)"]
        Search["AppSearchEngine (#tags + RU/EN) & QuickCommandEngine (HEX / Base / Date / Note)"]
    end

    subgraph Storage["Persistence Layer (Offline Only)"]
        DB["SQLite WAL v4 (home_items + is_cover + app_tags + neural_extensions)"]
        Repo["LauncherRepository & Hidden Vault (Salted SHA-256)"]
        Backup["BackupSerializer v5 (Backward-compatible v1-v4 JSON)"]
    end

    subgraph UI["Native Kotlin Views & Motion (0 Compose / 0 Material)"]
        Focus["FocusPageView (Inline Alerts + FocusWidgetStackView)"]
        Grid["CellGridLayout (Cover Folders + Continuous Drag & Drop)"]
        Drawer["AppDrawerView (Wave Alphabet Rail + #Tag Chips + Omnibox)"]
        Motion["TactileSpringHelper, GlassStyleHelper (Specular Rim) & LiquidRipple Pool"]
    end

    subgraph Neural["Offline AI Studio (Zero-Network Sandbox)"]
        Composer["LocalNeuralComposer (<5ms) & LLM Intent Bridge"]
        Validator["ExtensionValidator (BlackExtensionPack v1, 0 eval, URI Allowlist)"]
    end

    Prefs --> UI
    Tuner --> Motion
    Search --> Drawer
    DB <--> Repo
    Repo <--> Backup
    Repo <--> UI
    Composer --> Validator
    Validator --> Repo
    Validator --> Focus
    Validator --> Grid
```

---

## Замеры, приватность и верификация

| Параметр | Фактический результат (v5.0.0) |
|---|---|
| Архитектура | Чистый Kotlin + Android Views/Canvas + SQLite WAL v4 (без Compose и Material) |
| Версия (`aapt2 dump badging`) | `com.blacklauncher.app` · `versionCode=5` · `versionName="5.0.0"` · API `26–35` |
| Размер подписанного Release APK | **1021.0 КБ** (`0.997 МБ` · `1 045 501` байт · `R8 minify` + `shrinkResources`) |
| Разрешения `INTERNET` и `CAMERA` | **0** (`aapt2 dump permissions` PASS · автоматический gate в CI) |
| Цифровая подпись (`apksigner verify`) | **PASS** (APK Signature Scheme v2, 1 подписант) |
| Автотесты и Lint | **37 / 37 JUnit4** (9 наборов, 0 ошибок) + `lintVitalRelease` PASS |
| SHA-256 (`BlackLauncher-v5.0.0-release.apk`) | `986f1a08afb06c56f8592515bf331145a62f576fefe0882eabc816b45c018e77` |
| Фреймтайм (база v4.0 Waydroid) | **50th: 5 мс** (GPU 2 мс) · **90th: 10 мс** (GPU 5 мс) · **95th: 16 мс** *(база v4.0; live Waydroid v5 отложен до перезагрузки ядра хоста)* |
| Память (база v4.0 Waydroid) | **Java Heap 6.7 МБ** · Автонастройка от 2 ГБ ОЗУ *(база v4.0)* |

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
aapt2 dump permissions BlackLauncher-v5.0.0-release.apk

# 2. Проверить цифровую подпись APK (v2/v3)
apksigner verify --verbose BlackLauncher-v5.0.0-release.apk

# 3. Сверить контрольную сумму SHA-256
sha256sum BlackLauncher-v5.0.0-release.apk
```

Лицензия: [MIT](LICENSE) · Сообщить об уязвимости: [SECURITY.md](SECURITY.md) · Правила контрибуции: [CONTRIBUTING.md](CONTRIBUTING.md).
