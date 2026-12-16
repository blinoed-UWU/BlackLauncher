# Contributing to Black Launcher

Спасибо за интерес к развитию **Black Launcher**!

## Базовые принципы проекта
1. **Нулевой сетевой след:** запрещено добавлять `android.permission.INTERNET`, аналитику, SDK или `android.permission.CAMERA` в `AndroidManifest.xml`.
2. **Лёгкость и плавность на 2 ГБ ОЗУ:** пишем на чистом Kotlin + нативных Android `View` / `ViewGroup` / `Canvas` + SQLite WAL (без Jetpack Compose и `com.google.android.material`).
3. **Безопасность ИИ-модулей:** любые расширения `BlackExtensionPack v1` исполняются строго декларативно в песочнице (`ExtensionValidator`), без `eval`, динамической загрузки DEX и небезопасных URI-схем.

## Локальная сборка и тесты
Требуется **JDK 17 или 21** и **Android SDK Platform 35**:
```bash
./gradlew testDebugUnitTest assembleDebug assembleRelease
```

## Проверка перед Pull Request
- Все юнит-тесты (`./gradlew testDebugUnitTest`) проходят без ошибок.
- `./gradlew lintVitalRelease` и `assembleRelease` завершаются успешно.
- `aapt2 dump permissions` подтверждает отсутствие `INTERNET` и `CAMERA`.
- Новые UI-сценарии проверены на реальном Android-устройстве или в Waydroid (`logcat -s AndroidRuntime:E` пуст).
