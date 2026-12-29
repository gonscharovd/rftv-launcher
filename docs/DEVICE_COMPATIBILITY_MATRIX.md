# RFTV Launcher — матрица совместимости устройств

Дата среза: 2026-12-29. Независимо проверенный опубликованный релиз: v0.9.76 / versionCode 88, протестирован на реальном SaluteTV Android 9. Кандидат 0.9.77 устраняет обнаруженное физически наложение заголовка; физическая приёмка исправления впереди. Цель: Android TV / TV boxes, API 24+.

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
| 24–27 | 7.0–8.1 | minSdk baseline; legacy ADB loopback probe; DreamService доступен платформенно, но системный выбор зависит от OEM | Compile/minSdk, JVM; официальный Android TV 7/API24 x86: 5/5 smoke tests, [CI 52410216723](https://github.com/gonscharovd/rftv-launcher/actions/runs/52410216723). API25–27 runtime не проверен | Не проверено |
| 28–29 | 9–10 | Основная тестовая полоса; legacy ADB зависит от OEM | Android 9/API28: полный remote suite [CI 52410152705](https://github.com/gonscharovd/rftv-launcher/actions/runs/52410152705); официальный Android TV 720p: 14/14 [CI 52410216696](https://github.com/gonscharovd/rftv-launcher/actions/runs/52410216696). API29 отдельно не проверен | Sber Android 9: частично проверена 0.9.74, без мутаций пакетов; 0.9.76 установлена и проверена на Sber; активный сигнал и мутации пакетов отдельно не проверены |
| 30–32 | 11–12L | Wireless debugging pairing path; требует NSD/multicast и ручного pairing | API30 TV Manager / ADB instrumentation 55/55 [CI 52410152705](https://github.com/gonscharovd/rftv-launcher/actions/runs/52410152705), JVM tests; реальное беспроводное сопряжение ещё не подтверждено | Не проверено |
| 33–34 | 13–14 | Проверять OEM settings panels, package enumeration, installer handoff и permissions; targetSdk остаётся 28 | Официальный Android TV 14/API34 x86, 1920×1080: 5/5 smoke tests [CI 52410216771](https://github.com/gonscharovd/rftv-launcher/actions/runs/52410216771). API33 runtime пока не проверен | Не проверено |
| 35 | 15 | Современная runtime-среда при targetSdk 28; важны OEM activities и системные ограничения | compileSdk 35 build/lint/APK checks | Не проверено |

## 3. OEM / platform families

| Платформа | Что зависит от OEM | Статус |
|---|---|---|
| AOSP / Android TV reference | HOME role, Dream settings, NSD, PackageManager, installer | Не проверено физически |
| Google TV | HOME/default launcher policy, system panels, screen saver settings | Не проверено физически |
| Sber Salute TV / StarOS | HOME picker, location providers, DreamService settings, MediaTek services, local adbd endpoint | Частичный read-only прогон 0.9.74: 93 приложения, 11 жёлтых ранее отключены, 82 красных, 0 зелёных; HOME, пять настроек, AV/HDMI, доступ, список, восстановление без операции, заставка; настройки и состав пакетов сохранены. Активный HDMI, RAM и изменение пакетов не проверены |
| Xiaomi / TCL / Hisense / Philips Android TV | Vendor settings, remote key mapping, background limits, screensaver policy | Не проверено физически |
| Generic AOSP-based TV boxes | Firmware fragmentation, remote mappings, missing location/GMS, low memory | Не проверено физически |

## 4. ABI

| ABI | Ожидание | Проверка |
|---|---|---|
| armeabi-v7a | ABI-independent APK, без native libraries | Release APK metadata/no-native CI; физический запуск не проверен |
| arm64-v8a | ABI-independent APK, без native libraries | Release APK metadata/no-native CI; физический запуск не проверен |
| x86_64 | Используется Android emulator в CI | [CI 52410152705](https://github.com/gonscharovd/rftv-launcher/actions/runs/52410152705): API28 и API30 — SUCCESS |
| x86 | Не является целевым физическим ABI | Официальные Android TV API24 и API34 x86: по 5 runtime smoke tests; API28 x86 720p: 14 целевых тестов. Физических устройств x86 нет |

## 5. Раскладка и управление пультом

- Официальный Android TV API28 x86, 1280×720 (density 213), 50/75/100/125%: интервал обоев, рамки превью, длинное название города и погодные условия, ширина каталога приложений. На исходной раскладке правый край последней плитки выходил за сетку на 125%; после исправления три целевых теста прошли на [CI 52167659924](https://github.com/gonscharovd/rftv-launcher/actions/runs/52167659924).
- Расширенный 720p-прогон 0.9.74: 9/9 тестов, 50/75/100/125%, включая настройки, ручной список, восстановление и перемещение/возврат HDMI/AV в док: [CI 52317475975](https://github.com/gonscharovd/rftv-launcher/actions/runs/52317475975). Для API24 и API34 — 4/4 на каждом (всего 17 целевых тестов). Тестовая ветка отличается от исходников релиза только конфигурацией пилотных workflow и одной строкой фикстуры (не зависит от количества предустановленных приложений); поведение продукта не менялось.
- Финальный исходный срез `62189f34` (до смены версии): [пилот #334](https://github.com/gonscharovd/rftv-launcher/pull/334), тестовый commit `4057cb4ecbc474b8cd1cc64c9784013b8bd6f334`, без изменений продуктового кода. 24/24 целевых сценария: 5 на API24, 14 на API28 720p, 5 на API34 1080p. На 720p — 13 сценариев на исходном образе и перемещение/удаление/возврат обычных ярлыков после установки девяти одноразовых тестовых APK. Проверены четыре масштаба, пустой и заполненный док, длинная подпись с эллипсисом, настройки, погодный виджет, каталог, TV Manager и отказ отдельного OEM-входа. Main: все четыре стандартные проверки и каталог успешны; проверен сертификат ещё версии 86. Релиз 0.9.75 требует отдельной сборки и физической проверки.
- Диагностика беспроводного сопряжения на официальном API34 не подтвердила подключение эмулятора к виртуальной Wi-Fi сети, поэтому реальное pairing не заявляется.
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

### Дополнительная проверка навигации 0.9.76

[Официальный Android TV API28, 1280×720 — 5/5](https://github.com/gonscharovd/rftv-launcher/actions/runs/52453408415), точный кандидат `af428534ee3982916d54c080b9047cca9a89465c`. Проверены значки в добавлении ярлыков, удержание Назад, возврат к разделу приложений, навигация светлых и тёмных обоев в своём ряду, сохранение фокуса при выборе заставки и существующие сценарии пустого дока/доступности погоды. Четыре масштаба в новых сценариях. Тесты не подтверждают физический сигнал, подсветку, беспроводное сопряжение или изменение пакетов.


### Физическая приёмка 0.9.76 на SaluteTV

На реальном Android 9, 1920×1080, проверены установка поверх 0.9.75, Home и каталог, оба режима заставки без выхода и отдельное открытие системных настроек с возвратом, оба горизонтальных ряда обоев, реальная сетка значков на 125% и добавление/удаление одного тестового ярлыка с возвратом к исходному разделу, ADB, ручной список (93, 0 зелёных, 11 жёлтых, 82 красных), отсутствие автоочистки без точного списка, экран восстановления и все четыре физических входа без сигнала. Исходный масштаб, порядок дока, режим заставки, состояние пакетов и системная яркость сохранены. Выявлен дефект: при прокрутке сетки на 125% верхний ряд перекрывает заголовок; исправление кандидата 0.9.77 проверяется отдельно. Активный HDMI, второй ТВ, физическая очистка и сопряжение на новых Android не подтверждены.
