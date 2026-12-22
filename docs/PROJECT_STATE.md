# RFTV Launcher — актуальное состояние и карта готовности

**Срез:** 2026-12-22  
**Репозиторий:** https://github.com/gonscharovd/rftv-launcher  
**Основная ветка:** `main`  
**Main HEAD на момент актуализации:** `0034e88f04719878f51d3b63510f8fceabd0a817`  
**Последнее изменение main:** PR #136 — исправление повторного использования устаревших wallpaper assets и актуализация технической документации.  
**Целевая совместимость:** universal Android TV / TV boxes, API 24+; Sber/StarOS — одна из тестовых сред, не универсальная основа.

> Этот документ — текущая сводка. Статусы CI, PR и Releases сверяются с GitHub; наличие кода или JVM-теста не означает физическую приёмку на устройстве.

## 1. Текущий Release и CI

### Stable Release

- [RFTV Launcher v0.9.28](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.28) — опубликован 2026-12-22; `draft=false`, `prerelease=false`.
- Package: `com.rftv.launcher`.
- versionName / versionCode: `0.9.28 / 40`.
- minSdk / targetSdk / compileSdk: `24 / 28 / 35`.
- APK: `app-release.apk`, 12,292,610 bytes.
- SHA-256: `997295de4d7c9921566b0a342449da0b183844e8bf9d61e6fad1ae4847514f58`.
- В Release опубликованы APK, SHA-256 checksum, APK metadata и signature report.
- Signed Release verification прошла в CI; workflow проверяет package, SDK, ABI/native payload, подпись и checksum. Постоянный Release signing key не менялся.

### Подтверждённые workflow

| Проверка | Run | Результат |
|---|---:|---|
| Проверка | Run | Результат |
|---|---:|---|
| Main Android CI after PR #136 | [51004481223](https://github.com/gonscharovd/rftv-launcher/actions/runs/51004481223) | SUCCESS — unit tests, lint, Debug, signed Release build, wallpaper/APK checks |
| Stable Release Publisher after PR #136 | [51005044888](https://github.com/gonscharovd/rftv-launcher/actions/runs/51005044888) | SUCCESS — повторная публикация пропущена: versionCode 40 уже покрыт v0.9.28 |
| TV Profiles updater | [51004481227](https://github.com/gonscharovd/rftv-launcher/actions/runs/51004481227) | SUCCESS — importer tests и PR update step |
| TV Profiles PR CI | [51004536894](https://github.com/gonscharovd/rftv-launcher/actions/runs/51004536894) | ACTION_REQUIRED — jobs не стартовали; это не результат проваленной сборки |

### PR

- [PR #134](https://github.com/gonscharovd/rftv-launcher/pull/134) — merged в main; Keystore HMAC для store TV Manager, ограниченная миграция legacy snapshots, проверки package identity и restore.
- [PR #136](https://github.com/gonscharovd/rftv-launcher/pull/136) — merged в main (`0034e88`); исправлено повторное использование JPEG после изменения URL wallpaper source, обновлена карта готовности/архитектура/release history.
- [PR #135](https://github.com/gonscharovd/rftv-launcher/pull/135) — открыт; обновляет только upstream revision/import date справочного CleanYourTV каталога. Его CI run получил `action_required`, поэтому автоматические проверки PR не подтверждены. Не считать его частью main и не сливать до успешной проверки.
- На момент среза других открытых PR API GitHub не вернул.

## 2. Архитектура и объём

- Один Android application module `:app`, Kotlin + Android Views; Compose не используется.
- Gradle 8.9, AGP 8.7.3, Kotlin 2.0.21, JDK 17; package/namespace `com.rftv.launcher`.
- 51 production-файл в `app/src/main/java`, 41 JVM test-файл в `app/src/test`.
- `MainActivity.kt` — 6,473 строки / около 339 KB; объединяет HOME, Dock, каталог, overlays, Control Center, Settings и часть lifecycle/OTA wiring. Это заметный maintenance-риск, но не основание для переписывания без конкретной причины.
- Политики и сервисы вынесены в отдельные классы: каталог, фокус Settings, wallpaper carousel, backdrop task ownership/cancellation, weather, screensaver, OTA versioning, TV Manager analysis/operation/store.
- Основные входы приложения — HOME и LEANBACK_LAUNCHER; touchscreen и Leanback feature объявлены optional.

## 3. Карта готовности пользовательских сценариев

| Область | Реализация | Автоматическая проверка | Физическая проверка |
|---|---|---|---|
| HOME: часы, дата, погода, фотофон | Реализовано; weather repository с кэшем и fallback | Weather repository/policy tests; сборка и проверка 20 изображений | Не подтверждена |
| День/ночь, ручной выбор и карусель обоев | 20 фотографий, 10 day + 10 night; локальные assets и runtime cache | Carousel/URL tests; CI проверяет 20 JPEG в APK | Не подтверждена |
| Dock, каталог, избранное, скрытые приложения, запуск | Реализовано | Loader/policy/return tests | DPAD, запуск и возврат не подтверждены |
| Control Center, Settings, overlays, dialogs | Реализовано в Views; есть отдельные navigation/focus policies | Settings navigation/focus и backdrop policy tests | Полный обход пультом и возврат фокуса не подтверждены |
| Screensaver | Ручной Activity и optional DreamService; общий dashboard, cache, dismiss/session policy | Repository/session/dismiss/display tests | Ручной запуск, таймеры, OEM DreamService и выход пультом не подтверждены |
| TV Manager: сведения, анализ, профили, операции | Реализованы диагностика, traffic-light policy, preview, snapshots/journal, read-back/rollback и store integrity | Policy, package identity, integrity, MAC и rollback tests | Реальные package operations не проводились |
| Local ADB | Pure JVM/Kotlin/Java host; API 11+ wireless pairing в коде; API 24–30 legacy loopback probe зависит от OEM | LocalAdbShellBridge JVM tests | Pairing/reconnect/UID/endpoint на ТВ не подтверждены |
| OTA | Stable Releases, checksum, package/version/ABI/signature checks, штатный Android installer | ReleaseVersionPolicy tests; signed artifact и publisher CI успешны | Реальная установка и сохранение настроек не подтверждены |

**Физическая приёмка:** ни один текущий экран/сценарий не отмечается как пройденный на телевизоре на основании только CI. Последняя подтверждённая аппаратная матрица отсутствует.

## 4. Universal compatibility и системные зависимости

- `minSdk=24` (Android 7.0), `targetSdk=28`, `compileSdk=35`. Не повышать SDK без отдельного compatibility/policy прохода.
- В CI проверяется отсутствие ABI-specific native libraries; ADB implementation использует pure JVM dependencies. Это снижает ABI-риск, но не доказывает совместимость с каждым OEM.
- Manifest объявляет Leanback и touchscreen optional. HOME/LEANBACK intent filters обеспечивают launcher entry points.
- `DreamService` зарегистрирован, но доступность и возможность выбора зависят от прошивки/OEM; ручной Screensaver Activity — отдельный путь.
- Android 11+ wireless debugging требует системной поддержки Wireless debugging, mDNS/network discovery и пользовательского pairing. На Android 7–10 предусмотрен ограниченный loopback probe на 127.0.0.1:5555; это не универсальный Android API и может быть закрыт OEM.
- Wi-Fi multicast discovery зависит от Wi-Fi/network stack и multicast lock. System settings panels и TV Input API зависят от OEM; отсутствие должно вести к fallback, а не к фиктивному успешному переключателю.
- Manifest permissions: INTERNET, ACCESS_WIFI_STATE, CHANGE_WIFI_MULTICAST_STATE, ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION, QUERY_ALL_PACKAGES, REQUEST_INSTALL_PACKAGES. Реальное предоставление location, package visibility и unknown-source install permission зависит от Android/OEM/пользователя.
- Weather repository имеет Chelyabinsk как начальную локацию и сохраняемые location coordinates/name/timezone. Это fallback, не универсальное определение местоположения; доступность геопровайдеров на TV не гарантирована.
- Нет доказанной матрицы физических устройств API 24/28/30/33/35, ARMv7/ARM64 и OEM skins. Универсальность пока подтверждена архитектурными ограничениями и CI, но не широким аппаратным тестированием.

## 5. Фоновые процессы и ресурсы

- Weather: Open-Meteo с независимыми fallback sources, 15-минутная freshness cache, bounded response size/timeouts; не должен выполняться на main thread.
- Screensaver dashboard: независимое получение категорий, ограниченные сетевые таймауты, кэш последнего успешного ответа; новости используют ограниченный executor.
- Backdrop/blur: async request generation, latest-task slots, cancellation и pending resource registry для отмены устаревших задач и освобождения ресурсов.
- Wallpaper: изображения упаковываются в APK на этапе сборки; runtime не обязан обращаться к Unsplash для первого отображения.
- Риск: сборка обоев зависит от внешней сети/Unsplash; CI может быть заблокирован сетевой недоступностью источника. URL и контент не закреплены криптографическими digest в каталоге.

## 6. Найденные риски и приоритеты

| Приоритет | Риск | Почему важно | Действие |
|---|---|---|---|
| P1 | Нет instrumentation/UI suite для полного DPAD/focus/lifecycle | JVM policy tests не ловят реальные focus traps, overlay layering, возврат из приложений и OEM remote behavior | Следующий крупный этап — тестируемые UI-сценарии и физическая матрица; без переписывания UI |
| P1 | Универсальность не проверена на разных API/OEM | Optional APIs, DreamService, NSD, system panels и package operations имеют разные OEM-поведения | Capability matrix + безопасные fallbacks; подтверждать на реальных устройствах |
| P1 | MainActivity — 6,473 строки | Высокая связанность и стоимость регрессии | Извлекать только изолированные блоки по мере исправления конкретных дефектов |
| P1 | Weather initial location — Chelyabinsk fallback | На другом устройстве/регионе пользователь может видеть неподходящий город при отсутствии location | Проверить UX выбора/сохранения города и fallback; не считать GPS обязательным |
| P2 | Local ADB transport зависит от firmware | API 24+ не гарантирует локальный adbd или wireless debugging | Сначала read-only проверка UID/inventory; не выполнять package mutations без device-specific подтверждения |
| P2 | DreamService и system controls OEM-dependent | Код/manifest не гарантируют доступность настроек/системных экранов | Capability checks и понятные unsupported states |
| P2 | Wallpaper build source mutable/network-dependent | Внешний источник может поменять/удалить изображение или быть недоступен | Проверять URL/source state и целостность; позже закрепить content digests |
| P2 | QUERY_ALL_PACKAGES и REQUEST_INSTALL_PACKAGES | Возможны ограничения отдельных OEM/дистрибуционных каналов | Сохранять обоснование и тестировать фактические permissions/install flow |

## 7. Завершённое исправление build pipeline

В ходе инвентаризации найден воспроизводимый дефект build pipeline: при изменении URL фотографии Gradle запускал `packageWallpapers`, но задача пропускала скачивание, если в build directory уже лежал JPEG больше 10 KB. APK мог получить старое изображение под новым URL. Исправление добавляет source URL marker вне Android assets и повторно скачивает изображение при изменении источника. Изменение merged в PR #136; PR CI [51003925247](https://github.com/gonscharovd/rftv-launcher/actions/runs/51003925247) и main CI [51004481223](https://github.com/gonscharovd/rftv-launcher/actions/runs/51004481223) завершились SUCCESS.

## 8. Ограничения и правила следующих итераций

- Не добавлять новые пользовательские функции до закрытия P1 по стабильности и совместимости.
- Не менять дизайн/SharedPreferences keys/minSdk/targetSdk без конкретного дефекта и проверки миграций.
- Не переписывать MainActivity целиком.
- TV Manager не удаляет пакеты и не отключает автоматически неизвестные/критические/низкоуверенные компоненты; профиль донора — только reference data.
- Любая package mutation требует preview, явного подтверждения, сохранённого original state, read-back и rollback.
- Release публиковать только после успешного CI, проверки signed APK, package/version/ABI/size/SHA-256/certificate и соответствия опубликованного asset собранному артефакту.
- Физическую проверку на ТВ отмечать отдельно от CI и JVM tests.
