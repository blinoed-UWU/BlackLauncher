# Политика безопасности и приватности — Black Launcher

Безопасность и полная автономность пользователя — базовый архитектурный инвариант **Black Launcher**, а не опция в настройках.

## 1. Жёсткая гарантия: 0 разрешений `INTERNET` и `CAMERA`

Black Launcher спроектирован так, чтобы технически не мог отправлять телеметрию, аналитику, список установленных приложений или заметки в сеть:

- **`android.permission.INTERNET` отсутствует** в `AndroidManifest.xml` и во всех зависимостях сборки. ОС Android на уровне ядра блокирует открытие сетевых сокетов процессом `com.blacklauncher.app`.
- **Zero-Internet AI & Web Search Handoff (`SearchHandoffHelper`, v6.0.0+)**: передача запросов во внешние ИИ-ассистенты (ChatGPT, Claude, Gemini, DeepSeek, Perplexity) и поисковые системы (DuckDuckGo, Google, Brave, Yandex) выполняется исключительно по явному нажатию пользователя через системные Android-интенты `Intent.ACTION_SEND` (`text/plain`) или `Intent.ACTION_VIEW` (`https://` в системном браузере). Сам лаунчер не содержит HTTP-клиентов, `WebView` или фоновых сетевых вызовов.
- **`android.permission.CAMERA` отсутствует**: встроенный фонарик в Панели управления и Stealth-капсуле работает напрямую через `CameraManager.setTorchMode(...)` без доступа к камере.
- **Адаптивный акцент из обоев (v5.0.0+)** использует системный API `WallpaperManager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)` (Android 8.1+ / API 27+) и не запрашивает `READ_EXTERNAL_STORAGE` или `MANAGE_EXTERNAL_STORAGE`.
- **Песочница ИИ-модулей (`BlackExtensionPack v1`)**: внешние и локальные модули представляют собой строго декларативный JSON (`ExtensionValidator`), без `eval`, динамической подгрузки кода (`DexClassLoader`) и с жёстким белым списком URI-схем (`https://`, `http://`, `tel:`, `sms:`, `mailto:`).
- **Hidden Vault**: PIN-код хранится в виде солёного SHA-256 хэша, а не в открытом виде.

Эти инварианты проверяются автоматически на каждом коммите и Pull Request в [Android CI](.github/workflows/android-ci.yml).

---

## 2. Независимая проверка Release APK

Вы можете самостоятельно убедиться в подлинности и разрешениях любого скачанного APK до установки на устройство.

### Проверка контрольной суммы SHA-256

Сравните локальную сумму с опубликованной на странице соответствующего релиза в [GitHub Releases](https://github.com/blinoed-UWU/BlackLauncher/releases):

```bash
sha256sum BlackLauncher-v6.0.0-release.apk
```

На macOS:

```bash
shasum -a 256 BlackLauncher-v6.0.0-release.apk
```

### Проверка отсутствия `INTERNET` и `CAMERA` через `aapt2`

Требуется Android SDK Build-Tools (`aapt2`):

```bash
aapt2 dump permissions BlackLauncher-v6.0.0-release.apk
```

В выводе **не должно быть** строк `android.permission.INTERNET` и `android.permission.CAMERA`.

### Проверка цифровой подписи APK через `apksigner`

```bash
apksigner verify --verbose --print-certs BlackLauncher-v6.0.0-release.apk
```

Команда должна завершиться с кодом `0` и подтвердить валидность схемы подписи (APK Signature Scheme v2/v3).

---

## 3. Поддерживаемые версии

| Версия | Статус поддержки безопасности |
|---|---|
| `6.0.x` (Void Synthesis) | Активно поддерживается |
| `5.0.x` (Apex Flagship) | Обновитесь до `6.0.x` (бесшовная миграция SQLite v4 → v5) |
| `< 5.0.0` | Не поддерживается |

---

## 4. Как сообщить об уязвимости

Если вы обнаружили проблему безопасности (например, обход валидатора `ExtensionValidator`, утечку данных из Hidden Vault, потенциальное внедрение URI, проблемы с бэкапом или непредвиденные разрешения в сборке):

1. **Не публикуйте** эксплойт или чувствительные детали в открытом Issue до выхода исправления.
2. Используйте встроенный приватный канал GitHub **Security Advisories**:
   [Сообщить об уязвимости приватно](https://github.com/blinoed-UWU/BlackLauncher/security/advisories/new)
   (если вкладка недоступна, откройте Issue с пометкой `[Security]` без публикации рабочего эксплойта — мейнтейнер свяжется с вами для приватного обмена деталями).
3. Укажите в отчёте:
   - Версию Black Launcher и Android API.
   - Шаги воспроизведения или минимальный JSON/сценарий.
   - Ожидаемое и фактическое поведение.

Мы стараемся подтверждать получение отчётов в течение **72 часов** и выпускать исправление в ближайшем патч-релизе с указанием благодарности автору находки (по желанию).
