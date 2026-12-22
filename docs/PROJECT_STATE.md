# RFTV Launcher — актуальное состояние и карта готовности

**Срез:** 2026-12-23 (рабочий проход Road to 1.0)  
**Репозиторий:** https://github.com/gonscharovd/rftv-launcher  
**Основная ветка:** `main`  
**Main HEAD на момент актуализации:** `54bdf4795c62a10ea65bf63aae6435c0bc37fc3f`  
**Последнее изменение main:** #144 — повторная верификация APK перед установкой/permission resume; #142, #145, #146 также объединены. Стабильный релиз пока v0.9.28.  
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
| Main Android CI after PR #135 | [51049100707](https://github.com/gonscharovd/rftv-launcher/actions/runs/51049100707) | SUCCESS — unit tests, lint, Debug, signed Release verification, wallpaper/APK checks |
| Stable Release Publisher after PR #135 | [51049536805](https://github.com/gonscharovd/rftv-launcher/actions/runs/51049536805) | SUCCESS — stable v0.9.28 / versionCode 40 проверен; постоянная подпись сохранена |
| TV Profiles updater/importer | [51049094102](https://github.com/gonscharovd/rftv-launcher/actions/runs/51049094102) | SUCCESS — импорт 552 профилей и 1 966 package identifiers |
| PR #138 DPAD instrumentation | [51133973441](https://github.com/gonscharovd/rftv-launcher/actions/runs/51133973441) | SUCCESS — 5/5 API 28, source checks |
| Main CI after #138 | [51134920649](https://github.com/gonscharovd/rftv-launcher/actions/runs/51134920649) | FAILURE — Dock dialog Back; source и signed APK verification прошли |

### PR

- [PR #134](https://github.com/gonscharovd/rftv-launcher/pull/134) — merged в main; Keystore HMAC для store TV Manager, ограниченная миграция legacy snapshots, проверки package identity и restore.
- [PR #136](https://github.com/gonscharovd/rftv-launcher/pull/136) — merged в main (`0034e88`); исправлено повторное использование JPEG после изменения URL wallpaper source, обновлена карта готовности/архитектура/release history.
- [PR #135](https://github.com/gonscharovd/rftv-launcher/pull/135) — merged в main (b2c7edb9); обновлён CleanYourTV catalogue: 552 профиля, 1 966 package identifiers. Main CI и Release Publisher завершились SUCCESS.
- [PR #138](https://github.com/gonscharovd/rftv-launcher/pull/138) — merged (`4cdd5788`); повторная проверка main выявила нестабильность Dock dialog.
- [PR #141](https://github.com/gonscharovd/rftv-launcher/pull/141) — merged через ancestry #140 (head c033c102).
- [PR #140](https://github.com/gonscharovd/rftv-launcher/pull/140) — merged в 8f12022d28814bae2fb0c20e5bcfe73384555278. Четыре раздела TV Manager, безопасные переключатели, exact confirmed batch и свежая проверка защит; включает #141. PR CI 51140792059 и main CI 51144766720 успешны.
- [PR #142](https://github.com/gonscharovd/rftv-launcher/pull/142) — открыт, head 5b703ce0d3d3afaaab021a7acc3a13e6da7daec1. Source checks прошли; CI 51144951407 упал на ENTER long-press instrumentation. Не сливать до зелёной проверки актуального head.
- [PR #143](https://github.com/gonscharovd/rftv-launcher/pull/143) — merged в e2add2f542a32dc290a2af9eb560b308aa40869e; PR CI 51145012827 успешен, main CI 51145998216 FAILED: source и signed Release verification SUCCESS, API28 ENTER long-press dialog timeout.
- [PR #144](https://github.com/gonscharovd/rftv-launcher/pull/144) — открыт, head 829b7ff1b6e2201cca8925a3e4d8ac066876626a, CI 51145932750 SUCCESS (source + API28, signed job skipped for PR). Требуется синхронизация с текущим main. OTA: exact size, SHA-256, tag/versionName, package, signer, minSdk, versionCode, ABI устройства; private APK storage, повторная верификация перед установкой и после возврата разрешения; отказ при отсутствии immutable pending identity, abandon failed session. Legacy pending update без identity требует новой загрузки. JVM regression tests добавлены, физическая установка не проверена.
- [PR #145](https://github.com/gonscharovd/rftv-launcher/pull/145) — открыт, head a5dd587a9b36d32aff7ab2431f01fd71a8408987. Android 9 shell longpress создаёт synthetic sequence; DPAD_CENTER сохраняет эту проверку, ENTER проверяется через global input с удержанием до появления диалога, repeat/release, Back и точным числом коротких запусков. Это улучшение теста, не доказательство устранения production race.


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
| Local ADB | Pure JVM/Kotlin/Java host; Android 11/API 30+ wireless pairing в коде; API 24–30 legacy loopback probe зависит от OEM | LocalAdbShellBridge JVM tests | Pairing/reconnect/UID/endpoint на ТВ не подтверждены |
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
| P1 | DPAD instrumentation нестабильна | #140/#141 и #143 прошли PR CI; #142 вновь упал на ENTER long-press | Проверить #145 (51146777065); при падении выяснить production vs test race; не отключать assertions |
| P1 | Универсальность не проверена на разных API/OEM | Optional APIs, DreamService, NSD, system panels и package operations имеют разные OEM-поведения | Capability matrix + безопасные fallbacks; подтверждать на реальных устройствах |
| P1 | MainActivity — 6,473 строки | Высокая связанность и стоимость регрессии | Извлекать только изолированные блоки по мере исправления конкретных дефектов |
| P1 | Weather initial location — Chelyabinsk fallback | На другом устройстве/регионе пользователь может видеть неподходящий город при отсутствии location | Проверить UX выбора/сохранения города и fallback; не считать GPS обязательным |
| P2 | Local ADB transport зависит от firmware | API 24+ не гарантирует локальный adbd или wireless debugging | Сначала read-only проверка UID/inventory; не выполнять package mutations без device-specific подтверждения |
| P2 | DreamService и system controls OEM-dependent | Код/manifest не гарантируют доступность настроек/системных экранов | Capability checks и понятные unsupported states |
| P2 | Wallpaper build source mutable/network-dependent | Внешний источник может поменять/удалить изображение или быть недоступен | Проверять URL/source state и целостность; позже закрепить content digests |
| P2 | QUERY_ALL_PACKAGES и REQUEST_INSTALL_PACKAGES | Возможны ограничения отдельных OEM/дистрибуционных каналов | Сохранять обоснование и тестировать фактические permissions/install flow |

## 7. Завершённое исправление build pipeline

В ходе инвентаризации найден воспроизводимый дефект build pipeline: при изменении URL фотографии Gradle запускал `packageWallpapers`, но задача пропускала скачивание, если в build directory уже лежал JPEG больше 10 KB. APK мог получить старое изображение под новым URL. Исправление добавляет source URL marker вне Android assets и повторно скачивает изображение при изменении источника. Изменение merged в PR #136; PR CI [51003925247](https://github.com/gonscharovd/rftv-launcher/actions/runs/51003925247) и main CI [51004481223](https://github.com/gonscharovd/rftv-launcher/actions/runs/51004481223) завершились SUCCESS.

## 9. Рабочая карта A/B/C/D

### A. Завершено и подтверждено

- Main source HEAD: e2add2f542a32dc290a2af9eb560b308aa40869e; #140/#141, #143 merged. CI #140 и main после #140 прошли; актуальный main run 51145998216 FAILED на ENTER long-press; signed Release/source checks SUCCESS.
- Stable Release v0.9.28, versionCode 40, package com.rftv.launcher; signed Release CI и Publisher run 51049536805 успешны. Signing key не менялся.
- TV Profiles в main: 552 профиля и 1 966 package identifiers; importer и main CI успешны.
- TV Manager не выполнял package mutations на реальном устройстве; destructive operations не запускались.

### B. Реализовано, но не подтверждено

- DPAD: остаётся intermittent ENTER dialog failure (run 51144951407). #145 проверяет timed held input; CI ещё не подтверждён.
- #142: independent APK certificate/metadata verification, source checks успешны, instrumentation failed; синхронизировать с актуальным main после решения #145.
- #144: integrity/permission-resume OTA fix и regression tests; CI 51145932750 SUCCESS. Проверить совместимость с merged #143/#145, синхронизировать и повторно проверить перед merge.
- #143: исправление merged; main CI failed на ENTER long-press, визуал физически не проверен.
- Автоматические тесты и CI не заменяют DPAD/ADB/OTA проверку на физическом Sber TV.

### C. Обнаружено и требует исправления

- Home clock оставляем крупным в верхней левой части фотографического фона: владелец подтвердил 2026-12-23 01:49 (UTC+05). Центрирование отклонено; проверить геометрию, читаемость и отсутствие наложений.
- Автоматическая смена day/night theme должна обновлять все поверхности и иконки без перезапуска Home.
- Dock glass backdrop: #143 интегрирован, визуальная проверка day/night и смены фотографий на ТВ ещё обязательна.
- Ошибка загрузки wallpaper блокирует повторную попытку на весь процесс; нужна ограниченная retry/backoff policy, не бесконечные запросы.
- MainActivity остаётся крупным maintenance-риском; декомпозиция — только изолированными блоками после стабилизации.
- Текущие C-пункты не блокируют независимую работу по TV Manager и визуальной/производительной регрессии.

### D. Внешние блокировки

- Физическая приёмка на Sber SDX-50U4123B / StarOS 1.103.91 / Android 9 / ARMv7 / MT9632: окно/фокус, реальный пульт, OEM ADB endpoint, пакетный inventory, screensaver, OTA и сохранность настроек.
- На целевом ТВ нет подтверждённого точного firmware/profile match. Автоматическое отключение пакетов остаётся заблокированным; первое аппаратное тестирование только read-only.
- Локальная среда ассистента не содержит Android SDK/Gradle; сборка и реальные API 28 проверки выполняются через GitHub Actions. KVM preflight в проверенных прогонах прошёл; строки `echo ::error` в распечатанном скрипте не являются доказательством отказа KVM.

## 10. История остановок и фактические причины

- **PR #135 / TV Profiles:** ранее автоматизация не могла открыть PR из-за repository setting, запрещавшего Actions создавать PR. Пользователь включил разрешение; PR #135 затем был merged, importer/main CI и Publisher прошли. Прежний статус action_required больше не актуален.
- **PR #138 / Dock focus:** run 51052835531 показал, что тест ожидал неправильный элемент (последний favourite вместо первого). Исправлено ожидание по реально построенному Dock; асинхронный initial focus ограничен отсутствием пользовательского взаимодействия.
- **PR #138 / Dialog:** run 51053970565 выявил недоступность Cancel кнопки через DPAD; run 51055140391 — потерю фокуса после Back. Стандартный список AlertDialog заменяется вертикальным набором явно focusable действий; возврат фокуса привязан к исходному Dock tile и восстановлению window focus.
- **PR #138 / Control Center:** run 51055140391 выявил возврат фокуса в root вместо исходного trigger. Исправлено отложенное восстановление после удаления overlay. Повторные «overlay missing» в runs 51056362683, 51058076714 и 51060695094 были race в instrumentation: тест программно ставил фокус до окончания async app catalog load, после чего законный initial-focus callback перемещал его в Dock. Тесты теперь ждут реального заполнения Dock перед программным фокусом; ожидание не ослабляет production focus policy.
- **Повторные остановки после отчётов:** технические действия оставались доступными, но сессии завершались на промежуточном статусе/ожидании CI. Текущая процедура требует параллельно выполнять независимую работу, возвращаться к CI по завершении и не считать отчёт, PR или компиляцию конечным результатом.

## 11. Ограничения и правила следующих итераций

- Не добавлять новые пользовательские функции до закрытия P1 по стабильности и совместимости.
- Не менять дизайн/SharedPreferences keys/minSdk/targetSdk без конкретного дефекта и проверки миграций.
- Не переписывать MainActivity целиком.
- TV Manager не удаляет пакеты и не отключает автоматически неизвестные/критические/низкоуверенные компоненты; профиль донора — только reference data.
- Любая package mutation требует preview, явного подтверждения, сохранённого original state, read-back и rollback.
- Release публиковать только после успешного CI, проверки signed APK, package/version/ABI/size/SHA-256/certificate и соответствия опубликованного asset собранному артефакту.
- Физическую проверку на ТВ отмечать отдельно от CI и JVM tests.

## 12. Следующая точка продолжения Road to 1.0

1. Main run 51145998216 failed на ENTER; #144 run 51145932750 success. Проверить #145 run 51146777065 по текущему head. Не считать pending успешным. Если #145 падает — исследовать путь реального key dispatch и window focus; не ослаблять проверку.
2. Синхронизировать #142 и #144 с актуальным main, сохранив изменения #143/#145; провести diff review и обязательный CI. Объединять только проверенные PR; после merge проверять main CI.
3. Независимые дефекты: retry/backoff wallpaper, автоматическая смена темы, visual consistency, безопасные fallback и capability matrix. Не расширять продуктовый scope.
4. После стабилизации подготовить согласованное обновление с увеличенным versionCode; проверить реальные signed APK bytes и опубликованный asset. Не объявлять 1.0 до аппаратной приёмки. Не менять signing key.
5. После OTA — физический checklist DEVICE_TESTING.md, сначала TV Manager read-only; никаких package mutations без подтверждённых возможностей, зависимостей и безопасных кандидатов.


## Product Audit 360 — 2026-12-23 handoff

Scope freeze: stabilize existing functionality; no new user-facing features. Recheck live main and PRs before acting; this is a findings list, not proof of completion.

- P0: review and integrate PR #142 (independent signed APK verification) and #144 (OTA install boundary). Observed CI success runs 51150385050 and 51145932750 respectively; recheck current heads and integration CI. Preserve permanent signer.
- P1: MainActivity wallpaperFailedKeys can suppress retry after transient failure; implement bounded retry/backoff. Keep temporary fallback separate from persisted user selection. refreshHomeThemeSurfaces passes focused=false; preserve actual focus. Regression-test theme/backdrop consistency and DPAD/OK/Enter/Back across all surfaces.
- P1: RftvDreamService loads dashboard data before wallpaper preparation; decouple local wallpaper from network latency. Test session rejection lifecycle and stale results in both screensavers.
- P0 safety: TV Manager remains read-only on unverified Sber firmware; no automatic system package disabling. Verify snapshot/journal integrity, exact-state rollback and ADB availability; donor catalogue is reference only.
- P2: inspect multicast/fine location permissions and transitive dependencies before removal; assess reproducible wallpaper assets with licensing and hashes. R8 is optional after stability, not a release prerequisite. Replace navigation keyed by localized panel title with stable identity when safe. Measure focus traversal before optimization.
- Reconcile existing product docs with owner requirements (large top-left clock (owner confirmed 01:49), outline-only focus, unified news, wallpaper selection, Dock reorder only in Dock). Do not silently adopt contradictory mockups. Historical branches are not runtime bloat; no deletion without review and authorization.
- Release gate: regression/integration CI, independently verified signed APK package/version/ABI/size/SHA-256/certificate, stable OTA, then owner physical acceptance. No physical acceptance claimed. Full resource/workflow inventory remains incomplete.


## Актуальный инженерный checkpoint — 2026-12-23 01:54 (UTC+05)

Этот раздел имеет приоритет над более ранними сведениями в данном файле. Перепроверять live GitHub перед каждым циклом.

**Решения владельца:** крупные часы остаются в верхней левой части. В TV Manager четыре раздела: «Данные о ТВ», «Настройки менеджера», «Автоматическая очистка», «Ручная очистка» (#140). Приоритет у новых подтверждённых решений; при явном противоречии в продуктовых требованиях уточнять у владельца. Технические изменения в пределах утверждённого продукта автономны; разрешены ветки, коммиты, PR, тесты, merge проверенных PR и публикация проверенного stable OTA. Не удалять историю, ветки, релизы или данные, не заменять постоянный signing key. Физическая приёмка отдельно.

**Live main:** `54bdf4795c62a10ea65bf63aae6435c0bc37fc3f`. PR #142, #144, #145, #146 merged. Main CI 51162101277: source и signed Release verification SUCCESS, API 28 instrumentation FAILED на «The dialog must initially focus Move». Stable v0.9.28 / versionCode 40 остаётся последним известным релизом, новый релиз не опубликован.

| PR | Head/CI | Следующий шаг |
|---|---|---|
| #149 | `830c95fe873dffe363c77ca13e07c13655aa8f99`; source+API28 CI 51164678899 SUCCESS, повтор API28 запущен | Проверить повтор, diff и актуальный main, затем merge и интеграционный CI. Исправление initial focus — кандидат, не считать intermittent defect закрытым до проверки. |
| #150 | `54df60c1119a12204b521b03bb843be5b6a92a3d`; CI 51165629628 SUCCESS | Dream local wallpaper независим от сети, generation gates, rejected manual session guard и regression test. Проверить diff, синхронизировать с main после #149, CI/merge. |
| #148 | `59b9f389a3d4b6bc15c89d5291f1b1e9bcc68cb6`; CI 51162175692 SUCCESS | Синхронизировать с main, проверить точный diff/CI перед merge. |
| #147 | docs-only Product Audit 360, ранее падал на том же Dock тесте | Сверить текущий checkpoint, повторить CI на исправленном main. |

**Незакрытые задачи:** ограниченный retry/backoff обоев без изменения выбранного пользователем фото; автоматическая смена темы и синхронизация стеклянных поверхностей; регрессии навигации и заставки; проверка безопасных capability fallback TV Manager; инвентаризация ресурсов, разрешений, фоновых задач и зависимостей. Не переписывать MainActivity целиком. После закрытия существенных дефектов — полный CI main, versionCode↑, независимая проверка APK и существующей подписи, stable Release/OTA, checklist физической приёмки. Не утверждать 1.0 до реального теста владельца.
