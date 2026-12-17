## Описание изменений

<!-- Кратко опишите, что изменено и какую задачу решает этот Pull Request. -->

- **Связанный Issue:** #
- **Область:** `core` / `ui-motion` / `neural-studio` / `docs` / `ci`

---

## Чеклист приватности и безопасности (обязательно)

- [ ] В `AndroidManifest.xml` и зависимостях **НЕ добавлены** `android.permission.INTERNET` и `android.permission.CAMERA`.
- [ ] Новые/изменённые файлы не содержат ключей подписи, паролей, `keystore.properties` или `local.properties`.
- [ ] При изменениях в ИИ-Студии сохранена декларативная песочница `ExtensionValidator` (0 `eval`, белый список URI).

## Чеклист производительности (устройства от 2 ГБ ОЗУ)

- [ ] Используются только чистый Kotlin и нативные Android `View` / `Canvas` / SQLite WAL (без Jetpack Compose и тяжёлых библиотек).
- [ ] В `onDraw()` / `dispatchDraw()` отсутствуют лишние аллокации объектов на каждом кадре.
- [ ] Новые анимации используют композитные свойства (`translationX/Y`, `scaleX/Y`, `alpha`, `rotation`) и корректно отключаются в `PerformanceTier.ULTRA_LIGHT` и при системном `Reduced Motion`.
- [ ] Изменения схемы SQLite включают безопасную миграцию существующих БД без потери данных.

## Проверка и верификация

- [ ] `./gradlew testDebugUnitTest` — все юнит-тесты пройдены
- [ ] `./gradlew lintVitalRelease assembleRelease` — сборка успешна
- [ ] `aapt2 dump permissions` подтверждает отсутствие `INTERNET` и `CAMERA`
- [ ] Визуальная проверка на Android / Waydroid (`logcat -s AndroidRuntime:E` без фатальных сбоев)

### Скриншоты / замеры (если затронут UI или сайт)

<!-- Приложите скриншоты «До / После» или вывод `dumpsys gfxinfo` / `meminfo`. -->
