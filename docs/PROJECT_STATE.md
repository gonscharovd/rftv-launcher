# RFTV Launcher — текущее состояние проекта

**Срез:** 2026-12-22
**Репозиторий:** https://github.com/gonscharovd/rftv-launcher
**Основная ветка:** main
**Main HEAD:** 257e96c345738dc3a43732485f62315e0794f842
**Последний merged PR:** [#129 — release: prepare stable RFTV Launcher 0.9.27](https://github.com/gonscharovd/rftv-launcher/pull/129)

> Это единственный актуальный сводный источник текущего состояния. Исторические документы и handoff-файлы не заменяют live GitHub.

## Стабильный Release

- Release: [RFTV Launcher v0.9.27](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.27)
- Статус: stable, опубликован 2026-12-21; draft=false, prerelease=false.
- Package: com.rftv.launcher
- versionName / versionCode: 0.9.27 / 39
- minSdk / targetSdk / compileSdk: 24 / 28 / 35
- APK asset: app-release.apk
- Размер: 12,310,554 bytes
- SHA-256: 51cb5e43e23bf9e50367598e50f14520f021973efc9c6ccad3f14d7b1a1d613f
- ABI: native libraries отсутствуют; APK ABI-independent.
- Постоянный signing certificate SHA-256: 22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917.
- Release содержит четыре assets: APK, checksum, apk metadata и signature report.

### CI / Publisher

| Проверка | Run | Результат |
|---|---:|---|
| Main Android CI | [50842943744](https://github.com/gonscharovd/rftv-launcher/actions/runs/50842943744) | SUCCESS |
| Stable Release Publisher | [50843553041](https://github.com/gonscharovd/rftv-launcher/actions/runs/50843553041) | SUCCESS |
| CleanYourTV catalogue updater | [50842943807](https://github.com/gonscharovd/rftv-launcher/actions/runs/50842943807) | FAILURE — только создание PR |

PR #129 merged в main; его исходная ветка release/v0.9.27. Publisher подтвердил Release v0.9.27. Это не означает физическую приёмку на телевизоре.

## Зафиксированная граница продукта (2026-12-22)

- Универсальный базовый Android TV Launcher; Sber — тестовая среда, не единственная целевая платформа.
- TV Manager — необязательный дополнительный сервис; при отсутствии привилегий остаётся диагностическим.
- Ручная заставка обязательна; DreamService — OEM-зависимое дополнение.
- Каталог сохраняет текущую сортировку и избранное; расширение сортировки не планируется.
- Редактор внешнего вида не добавляется; дизайн-система и текущие настройки фиксируются.
- Новые пользовательские функции заморожены; приоритет — стабильность и удаление неиспользуемых механизмов.

## Реализация на текущем main

- Нативное Android-приложение на Kotlin + Android Views, один app module :app.
- Home с фотографическими обоями, часами и датой в верхней левой области, погодной плашкой и входом в Control Center в верхнем ряду.
- Dock с избранными приложениями, All Apps, перемещением избранных, запуском, скрытием/восстановлением приложений и сохранением порядка.
- Каталог приложений, скрытые приложения, настройки и Control Center с DPAD-навигацией и возвратом фокуса.
- 20 реальных фотографических обоев (10 дневных, 10 ночных), выбор/карусель и локальный кэш.
- Общий экран заставки для ручного Activity и DreamService: часы рядом с календарём, погода, центрированные курсы ЦБ РФ и единая лента «Новости» до шести заголовков.
- TV Manager (дополнительный сервис): три раздела — Automatic cleanup, Manual cleanup, TV data; traffic-light policy, встроенный Local ADB, сохранение исходного состояния, журнал, read-back, rollback и integrity gates. Без привилегированного транспорта доступна только диагностика.
- OTA: получение стабильного Release и проверка package/version/ABI/SHA-256/signing certificate перед штатной установкой Android.

## Границы и непроверенные утверждения

- Физическая установка v0.9.27 и приёмка на Sber SDX-50U4123B **не подтверждены**.
- Local ADB pairing/reconnect и реальные package operations на Sber Android 9 **не подтверждены физически**. Первая проверка должна быть read-only: соединение, фактический UID, inventory и package details.
- Shizuku удалён из runtime: requestPermission не имел call site, поэтому пользовательский путь подключения был недостижим. AIDL сохранён для Local ADB; transport identity теперь задаётся явно как Local ADB root/shell и сверяется с фактическим UID.
- Android 11+ Wireless debugging реализован в коде; на отдельном Android 11+ физическом устройстве в рамках этого аудита не проверялся.
- Automatic cleanup не должен выдавать GREEN-кандидатов для Sber SDX-50U4123B: точный firmware/profile и optional-package inventory не подтверждены.
- DreamService availability, OEM remote handling, физический DPAD, визуальная читаемость, FPS/heap/blur latency требуют устройства.
- CI содержит JVM tests, Android Lint и сборочные/артефактные проверки. Android instrumentation, screenshot и полные автоматические DPAD traversal tests в дереве не обнаружены.
- MainActivity.kt — 6,518 строк на текущем main. Это поддерживаемый долг сопровождения, а не повод для безусловного переписывания.

## Pull requests и ветки

### Открытые PR

- [PR #15 — portable project memory system](https://github.com/gonscharovd/rftv-launcher/pull/15) закрыт без merge как superseded актуальной документацией PR #130.
- Его ветка docs/project-memory-system имеет 55 commits ahead и 237 commits behind относительно текущего main; merge base — 3b871fd2916ffe8b05fc8c3ee57e0451bab8c1b2.
- В PR полезны идеи автономных инженерных действий, единого продуктового gate и запрета копировать функции доноров без согласования. Эти принципы перенесены в актуальные документы отдельной feature-ветки. Сами 11 файлов PR основаны на состоянии 2026-11-09 и не должны сливаться как есть.
- Ветка `docs/project-memory-system` пока сохранена; удаление refs выполняется после отдельной проверки уникальных commits.
- [PR #130 — documentation reconciliation](https://github.com/gonscharovd/rftv-launcher/pull/130) merged в main (squash commit `257e96c345738dc3a43732485f62315e0794f842`); Android CI на head `85a7b13025908f34548aa32a7e1d46479e12a0f7` — SUCCESS.

### CleanYourTV automation

- Ветка automation/update-tv-profiles находится на commit e98475c5c8a313f3300982560d00efc7237a051a, на один commit впереди main.
- Изменяется только app/src/main/assets/tv_manager/tv_profiles.json.
- Импорт и unit tests в workflow прошли; шаг создания PR упал: GitHub Actions не разрешено создавать/одобрять PR.
- pull-requests: write в YAML недостаточно, если repository setting запрещает Actions создавать PR. Для восстановления нужно включить соответствующий repository setting либо настроить ограниченный PAT/GitHub App token. Не обходить это широкими разрешениями без необходимости.
- PR для этой ветки не существует. Каталог остаётся reference-only; не объединять без проверки diff и источника данных.

### Закрытые, но не объединённые PR

- PR #122 закрыт без merge; соответствующая работа продолжена и merged через PR #123.
- PR #79, #80 и #81 закрыты без merge; последующий PR #82 с тем же направлением UI-polish merged.
- Эти PR не являются открытой работой; их исторические ветки не удалялись в рамках аудита.

### Branches without an open PR

The following refs were compared against main. No automatic cherry-pick or deletion was performed.

| Branch | Difference from main | Contents / assessment |
|---|---:|---|
| automation/update-tv-profiles | 1 ahead / 0 behind | Current reference catalogue update; import and tests passed, PR creation blocked by Actions repository policy. No PR exists. |
| audit/product-polish-v0.9.26 | 1 ahead / 4 behind | Its unique commit duplicates the RAM focus/no-forced-GC fix already merged through PR #126. No additional feature work to merge. |
| feature/release-candidate-validation | 1 ahead / 252 behind | One CHANGELOG-only edit to old release-candidate wording; obsolete and not a release source. |
| feature/visual-shell-foundation | 1 ahead / 114 behind | One old docs/TVOS_VISUAL_AUDIT.md donor audit from 2026-11-10; contains superseded product geometry and must not override current PRODUCT_SPEC. |
| docs/release-v0.9.13-status | 0 ahead / 75 behind | Fully behind; no unique changes. |
| feat/system-settings-weather-home-launcher | 0 ahead / 16 behind | Fully behind; no unique changes. |
| feature/0.9.0-tvos-visual-wallpaper-weather | 0 ahead / 220 behind | Fully behind; no unique changes. |
| stabilization/v0.9.23-polish | 0 ahead / 16 behind | Fully behind; no unique changes. |

### Historical refs already associated with merged PRs

- refactor/dock-visual-tokens — PR #18 merged.
- refactor/home-dock-visual-consistency — PR #19 merged.
- refactor/glass-surface-consistency — PR #20 merged.
- fix/weather-network-timeouts — PR #22 merged; current weather architecture has since moved to RftvWeatherRepository and networkExecutor.
- release/0.4.0-candidate — PR #23 merged; old v0.4.0 candidate, not an active release branch.

These branch refs may still appear ahead in GitHub compare because merge commits were squashed/rebased. They are historical refs, not proof of unmerged active work. Other old branches associated with merged PRs remain until a separate safe cleanup pass; no branch deletion was performed.

### Остальные ветки

Инвентаризация GitHub вернула 136 branch refs (включая текущую audit branch). Возраст/название не доказывают, что ветка безопасна к удалению. В рамках этого аудита ветки не удалялись. Для каждой ветки с уникальными commits требуется отдельная проверка сравнения с main и связи с PR.

## Следующие задачи

| P0 | Удаление недостижимого Shizuku transport | IMPLEMENTED / CI_PENDING | Удалены зависимости, Provider, bridge, user-service и MainActivity wiring; AIDL оставлен для Local ADB. Проверить CI PR и оставшиеся source references. |
| P0 | Инвентаризация остальных неиспользуемых механизмов | IN_PROGRESS | Продолжить проверку ресурсов, permissions, workers, экранов и зависимостей после первого CI-прохода. |
| P1 | Очистка веток и закрытие устаревших PR | IN_PROGRESS | PR #15 закрыт без merge; проверить все refs и сохранить только нужные активные/исторически полезные ветки. |

| ID | Задача | Статус | Следующий шаг |
|---|---|---|---|
| P0 | Физическая приёмка v0.9.27 на Sber | BLOCKED / DEVICE_TESTED отсутствует | Владелец устанавливает Release через OTA и проходит DEVICE_TESTING.md. |
| P1 | Разрешение на PR из GitHub Actions | BLOCKED | Настроить repository setting или scoped token; повторно запустить updater. |
| P1 | UI/DPAD automation | PLANNED | Определить instrumentation harness и добавить точечные тесты. |
| P1 | Измерения производительности | PLANNED | Снять воспроизводимые метрики на Sber после OTA. |
| P2 | Снижение связанности MainActivity | DEFERRED | Точечное извлечение компонентов при необходимости, без wholesale rewrite. |

## Документы

- [ARCHITECTURE.md](ARCHITECTURE.md) — структура исходников и runtime.
- [PRODUCT_SPEC.md](PRODUCT_SPEC.md) — согласованное поведение продукта.
- [ROADMAP.md](../ROADMAP.md) — активные задачи и исторический журнал.
- [UI_AUDIT.md](UI_AUDIT.md) — аудит интерфейса.
- [TV_MANAGER.md](../TV_MANAGER.md), [TV_MANAGER_BRIDGE.md](../TV_MANAGER_BRIDGE.md) — пакетная безопасность и ADB.
- [DEVICE_TESTING.md](../DEVICE_TESTING.md) — физическая приёмка.
- [RELEASE_HISTORY.md](RELEASE_HISTORY.md) — стабильные выпуски.
- [DECISIONS.md](DECISIONS.md) — журнал решений.
- [WORKING_RULES.md](WORKING_RULES.md) — правила работы.
- [PROJECT_MEMORY.md](PROJECT_MEMORY.md) — исторические записи, не текущий источник состояния.
