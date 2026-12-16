<div align="center">
  <img src="docs/assets/icon-stealth-apex.svg" alt="Black Launcher Stealth Apex" width="88" height="88" />
  <h1>Black Launcher v4.0.0 («Neural &amp; Atelier Edition»)</h1>
  <p>
    <strong>Сверхлёгкий Android-лаунчер весом 991 КБ: True Black OLED, Liquid Frosted Glass с GPU-блюром, тактильный drag-and-drop, глубокая детализация Atelier и песочница ИИ-функций без доступа к интернету.</strong>
  </p>
  <p>
    <a href="https://blinoed-uwu.github.io/BlackLauncher/"><strong>Открыть сайт и Web ИИ-Студию</strong></a> ·
    <a href="https://github.com/blinoed-UWU/BlackLauncher/releases/latest/download/BlackLauncher-v4.0.0-release.apk"><strong>Скачать Release APK (991 КБ)</strong></a> ·
    <a href="docs/NEURAL_EXTENSIONS_SPEC.md"><strong>Спецификация ИИ-модулей</strong></a> ·
    <a href="CHANGELOG.md"><strong>Changelog</strong></a>
  </p>
  <p>
    <img src="https://img.shields.io/badge/version-v4.0.0-38BDF8?style=flat-square" alt="Version v4.0.0" />
    <img src="https://img.shields.io/badge/APK-991%20KB-34D399?style=flat-square" alt="APK 991 KB" />
    <img src="https://img.shields.io/badge/Android-8.0%E2%80%9315%2B%20(API%2026%E2%80%9335)-11131B?style=flat-square" alt="Android 8.0-15+" />
    <img src="https://img.shields.io/badge/INTERNET%20%2F%20CAMERA-0%20permissions-22C55E?style=flat-square" alt="Zero Internet and Camera permissions" />
    <img src="https://img.shields.io/badge/License-MIT-E4E4E7?style=flat-square" alt="MIT License" />
  </p>
</div>

---

## Скриншоты (живой прогон в Waydroid, Android 13, 1080×2400)

<p align="center">
  <img src="docs/assets/screenshots/03-home-ai-widget.png" width="30%" alt="Фокус-экран с живым ИИ-виджетом Помодоро и стеклом Liquid Glass" />
  <img src="docs/assets/screenshots/02-neural-studio.png" width="30%" alt="Встроенная ИИ-Студия функций" />
  <img src="docs/assets/screenshots/05-liquid-drawer.png" width="30%" alt="App Drawer с аппаратным GPU-блюром" />
</p>
<p align="center">
  <img src="docs/assets/screenshots/01-home-void.png" width="30%" alt="Pure Void OLED домашний экран" />
  <img src="docs/assets/screenshots/04-control-center.png" width="30%" alt="Встроенная Панель управления" />
  <img src="docs/assets/screenshots/06-atelier-overview.png" width="30%" alt="Визуальный режим обзора и редактирования" />
</p>

---

## Главные возможности

### 1. ИИ-Студия функций (`Black Neural Studio`) — расширяй лаунчер через нейросеть
- **Встроенный офлайн ИИ-композитор (`LocalNeuralComposer`)**: вводи запрос обычным текстом (*«Таймер Помодоро 30 мин»*, *«Счётчик воды 8 стаканов»*, *«Чеклист: Код, Спорт, Чтение»*, *«Команда гх для GitHub»*, *«Ночной стелс после 23:00»*, *«Киберпанк тема #00F0FF»*) и получай готовый рабочий модуль за `<5 мс` без интернета.
- **Промпт-мост для ChatGPT / Gemini / Claude / DeepSeek**: в 1 тап формирует точную схему `BlackExtensionPack v1`, отправляет в любое установленное ИИ-приложение или браузер (через Android Intent — **0 разрешений `INTERNET` в лаунчере**), а затем безопасно импортирует JSON из буфера обмена.
- **6 нативных интерактивных ИИ-виджетов** (`POMODORO_TIMER`, `HABIT_COUNTER`, `COUNTDOWN_DEADLINE`, `DAY_PROGRESS`, `CHECKLIST_CARD`, `QUICK_MACRO_PANEL`) для Фокус-экрана и классических столов (с перетаскиванием и 4-сторонним ресайзом).
- **Кастомные ИИ-команды поиска**, **умные авто-сценарии** (заряд / время суток) и **дизайн-профили в 1 тап**.
- **Онлайн-конструктор на сайте:** [blinoed-uwu.github.io/BlackLauncher/#neural-studio](https://blinoed-uwu.github.io/BlackLauncher/#neural-studio).

### 2. Тактильное управление и полноценная экосистема
- **Непрерывный Drag-and-Drop**: удержание иконки (360 мс) открывает привязанное меню (`AnchoredIconPopup`) со шорткатами `LauncherApps` и превью уведомления; движение пальца >14 dp плавно переносит иконку на сетку, в Док, на соседние столы или поверх другой иконки для **мгновенного создания и пополнения папок**.
- **Визуальный режим обзора и редактирования**: вход щипком двумя пальцами или долгим тапом по пустому месту (управление столами, замок раскладки, сгруппированный выбор виджетов `spanX×spanY`, живые шторки стекла и геометрии).
- **Встроенная Панель управления**: свайп вниз открывает плитки `2×4`, живые ползунки громкости/яркости, мини-плеер и телеметрию ОЗУ/батареи.
- **Приём закреплённых PWA и системных ярлыков** (`PinRequestActivity`), 4-стороннее изменение размера системных виджетов, Hidden Vault с солёным SHA-256 PIN и JSON-бэкап v4.

### 3. Эстетика Void Glass и глубокая детализация Atelier
- **3 материала:** *Pure Void OLED (`#000000`)*, *Obsidian Smoked Glass* (системные обои + параллакс + зум глубины) и *Liquid Frosted Glass* (аппаратный Android 12+ `RenderEffect` блюр, автоматически отключаемый в `Ultra-Light`).
- **4 стиля часов:** *Void Lockscreen*, *Minimal Light*, *Tech Monospace*, *Compact Pill* с масштабом 75–135%.
- **Детализация Atelier:** произвольный HEX-акцент `#RRGGBB`, Monarch-скругление иконок `8–50%`, размер иконок `75–130%`, масштаб и жирность шрифта подписей, внешние отступы сетки `4–28 dp`, радиус и непрозрачность Дока (`4–6` слотов), яркость контуров стекла `0–100%`, настройка двойного тапа и кнопки Home, Liquid Touch Ripple и числовые бейджи уведомлений.

---

## Оптимизация, приватность и реальные замеры

| Параметр | Фактический результат (v4.0.0) |
|---|---|
| Архитектура | Чистый Kotlin + Android Views/Canvas + SQLite WAL (без Compose и Material) |
| Размер подписанного Release APK | **991 КБ** (`R8 minify` + `shrinkResources`, подпись v2) |
| Разрешения `INTERNET` и `CAMERA` | **0** (проверяется в CI через `aapt2 dump permissions`) |
| Фреймтайм (`dumpsys gfxinfo`, 487 кадров) | **50th: 5 мс** (GPU 2 мс) · **90th: 10 мс** (GPU 5 мс) · **95th: 16 мс** |
| Память (`dumpsys meminfo`) | **Java Heap 6.7 МБ** · Автонастройка от 2 ГБ ОЗУ |
| Автотесты (JUnit4) | **24 / 24 пройдено** (8 наборов тестов) |
| SHA-256 (`BlackLauncher-v4.0.0-release.apk`) | `eb696a424ab1916ea5b0b7a5ad5122caf06aad186b0a56edaad6d890c0b5c69f` |

---

## Сборка из исходников

Требуется JDK 17/21 и Android SDK 35:

```bash
git clone https://github.com/blinoed-UWU/BlackLauncher.git
cd BlackLauncher
./gradlew testDebugUnitTest assembleDebug assembleRelease
```

Лицензия: [MIT](LICENSE).
