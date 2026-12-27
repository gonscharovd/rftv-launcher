# RFTV Launcher — матрица совместимости устройств

Дата среза: 2026-12-28. Независимо проверенный stable: v0.9.71 / versionCode 83. Дополнительные проверки ниже относятся к ещё не опубликованным изменениям в main, если явно не указан stable. Цель: Android TV / TV boxes, API 24+.

> Матрица разделяет требования платформы, автоматические проверки и физическую приёмку. Реализация кода и успешная сборка не доказывают совместимость конкретной OEM-прошивки.

## 1. Базовые параметры

| Параметр | Значение | Доказательство |
|---|---|---|
| minSdk | 24 / Android 7.0 | Gradle + APK metadata CI |
| targetSdk | 28 | Gradle + APK metadata CI |
| compileSdk | 35 | Gradle + CI |
| UI | Android Views | Исходники |
| Native ABI payload | Нет .so | Debug/Release APK CI |
| ARMv7 / ARM64 | Ожидается поддержка благодаря pure JVM payload | Архитектурно; физические тесты ABI отсутствуют |
| Google services | Не обязательны для базового UI | Dependency review; Geocoder/Location зависят от OEM |
| HOME / Leanback | Два intent entry points; Leanback и touchscreen optional | Manifest |

## 2. Уровни Android API

| API | Android | Код и ограничения | Автоматическая проверка | Физический статус |
|---:|---|---|---|---|
| 24–27 | 7.0–8.1 | minSdk baseline; legacy ADB loopback probe; DreamService доступен платформенно, но системный выбор зависит от OEM | Compile/minSdk checks, JVM tests; API24 Android TV x86: 2 smoke tests (офлайн первый запуск, ручная очистка без ADB/Back), [CI 52143301294](https://github.com/gonscharovd/rftv-launcher/actions/runs/52143301294); API25–27 runtime не проверен | Не проверено |
| 28–29 | 9–10 | Основная тестовая полоса; legacy ADB зависит от OEM | Android 9/API 28: офлайн первый запуск (#225, CI 52133941615); подпись RAM, read-only список и фокус после Back из «i» (#226, CI 52137777974) | Sber Android 9: частично проверена 0.9.71 (OTA, HOME, RAM-подпись, возврат из i; без мутаций) |
| 30–32 | 11–12L | Wireless debugging pairing path; требует NSD/multicast и ручного pairing | API 30 TV Manager / ADB instrumentation CI 52137777974, JVM tests | Не проверено |
| 33–34 | 13–14 | Проверять OEM settings panels, package enumeration, installer handoff и permissions; targetSdk остаётся 28 | Официальный Android TV 14/API34 x86 rev. 3, 1920×1080: офлайн первый запуск, ручной список без ADB и Back — 2 smoke tests [CI 52169824004](https://github.com/gonscharovd/rftv-launcher/actions/runs/52169824004). API33 runtime пока не проверен | Не проверено |
| 35 | 15 | Современная runtime-среда при targetSdk 28; важны OEM activities и системные ограничения | compileSdk 35 build/lint/APK checks | Не проверено |

## 3. OEM / platform families

| Платформа | Что зависит от OEM | Статус |
|---|---|---|
| AOSP / Android TV reference | HOME role, Dream settings, NSD, PackageManager, installer | Не проверено физически |
| Google TV | HOME/default launcher policy, system panels, screen saver settings | Не проверено физически |
| Sber Salute TV / StarOS | HOME picker, location providers, DreamService settings, MediaTek services, local adbd endpoint | Частичный read-only прогон 0.9.71 (92 пакета, 11 жёлтых уже отключены, 81 красный, 0 новых отключений, без изменений пакетов); см. DEVICE_TESTING.md |
| Xiaomi / TCL / Hisense / Philips Android TV | Vendor settings, remote key mapping, background limits, screensaver policy | Не проверено физически |
| Generic AOSP-based TV boxes | Firmware fragmentation, remote mappings, missing location/GMS, low memory | Не проверено физически |

## 4. ABI

| ABI | Ожидание | Проверка |
|---|---|---|
| armeabi-v7a | ABI-independent APK, без native libraries | Release APK metadata/no-native CI; физический запуск не проверен |
| arm64-v8a | ABI-independent APK, без native libraries | Release APK metadata/no-native CI; физический запуск не проверен |
| x86_64 | Используется Android emulator в CI | CI 52123595657: API 28 и 30 instrumentation — SUCCESS |
| x86 | Не является целевым физическим ABI | Официальные Android TV API24 и API34 x86: по 2 runtime smoke tests; API28 x86 720p: проверка раскладки. Физических устройств x86 нет |

## 5. Раскладка и управление пультом

- Официальный Android TV API28 x86, 1280×720 (density 213), 50/75/100/125%: интервал обоев, рамки превью, длинное название города и погодные условия, ширина каталога приложений. На исходной раскладке правый край последней плитки выходил за сетку на 125%; после исправления три целевых теста прошли на [CI 52167659924](https://github.com/gonscharovd/rftv-launcher/actions/runs/52167659924).
- Эти проверки не доказывают работу всех экранов на каждой прошивке и не заменяют физическую проверку пульта, изображения, звука, HDMI и сна на конкретном ТВ.

## 6. Capability matrix

| Возможность | Проверка | Безопасный fallback |
|---|---|---|
| Location providers | Permission, enabled providers, фактический callback | Ручной выбор города; Home не блокируется |
| Geocoder | Обрабатывать пустой ответ/исключение | Нейтральная подпись «Моё местоположение» |
| Android DreamService | Проверить наличие и выбор в системных настройках; Manifest недостаточен | Ручная ScreensaverActivity |
| Wireless debugging | API 30+, NSD discovery, pairing endpoint, пользовательский код | Не сообщать об успешном подключении; package analysis read-only |
| Legacy local ADB | Ограниченный probe 127.0.0.1:5555 и фактический UID | Сообщить о недоступности; не менять настройки OEM |
| HOME settings | Resolve intent и реальный экран назначения | Объяснить ручной выбор в настройках ТВ |
| TV Input API | HDMI/AV passthrough only, no logical CEC child; physical count and handler depend on OEM | Объяснить недоступность источников ТВ, не выдумывать разъёмы |
| Unknown-source installer | canRequestPackageInstalls и штатный PackageInstaller | Не обходить системное подтверждение |
| App inventory | PackageManager query и обработка исключений | Явно сообщать о неполном списке |

## 7. Уровни подтверждения

- **Implemented** — есть реализация.
- **CI verified** — пройдены автоматические тесты/сборка.
- **Emulator verified** — пройден тест на эмуляторе конкретного API.
- **Physical verified** — сценарий проверен на реальном устройстве с записанной моделью и прошивкой.
- **Unsupported** — capability отсутствует на устройстве, fallback проверен.
- **Unknown** — нет достаточного доказательства.

Нельзя повышать статус до Physical verified без фактической проверки. Частичный read-only прогон не подтверждает безопасное отключение пакетов, полноту совместимости OEM или работу более новой версии. Минимальные целевые группы: Sber/StarOS API 28, Android TV API 30+ с Wireless debugging, Google TV/AOSP reference, ARM64 TV box. Это план тестирования, а не список уже подтверждённых устройств.