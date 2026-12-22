# RFTV Launcher — дорожная карта

Последняя актуализация: 2026-12-22. Для текущих фактов приоритет имеет [PROJECT_STATE.md](docs/PROJECT_STATE.md). Этот файл содержит активный backlog и ниже — исторический журнал работ; старые статусы в журнале не являются текущими.

## Текущее состояние

- Main: 257e96c345738dc3a43732485f62315e0794f842 (PR #130 documentation reconciliation merged).
- Последний стабильный Release: [v0.9.27](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.27), versionName 0.9.27, versionCode 39, stable, четыре assets.
- APK: com.rftv.launcher, minSdk 24, targetSdk 28, compileSdk 35, ABI-independent, 12,310,554 bytes; SHA-256 51cb5e43e23bf9e50367598e50f14520f021973efc9c6ccad3f14d7b1a1d613f.
- Permanent signing certificate SHA-256: 22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917.
- Main Android CI [50842943744](https://github.com/gonscharovd/rftv-launcher/actions/runs/50842943744) — SUCCESS. Publisher [50843553041](https://github.com/gonscharovd/rftv-launcher/actions/runs/50843553041) — SUCCESS; v0.9.27 опубликован.
- PR #129 merged в main. Включены PR #126 (RAM refresh/focus), #127 (screensaver dismissal и LOW-confidence package guard), #128 (snapshot/journal integrity gates).
- Физическая установка и приёмка v0.9.27 на Sber SDX-50U4123B не подтверждены. Не считать UI/DPAD/OTA/ADB поведение физически проверенным.
- PR #15 закрыт без merge как superseded PR #130. Его ветка сохранена до проверки и очистки refs.
- PR #130 merged в main; Android CI на его head завершился SUCCESS.
- automation/update-tv-profiles содержит один commit e98475c5c8a313f3300982560d00efc7237a051a поверх main и обновляет только reference catalogue. Автоматический PR не создан: run [50842943807](https://github.com/gonscharovd/rftv-launcher/actions/runs/50842943807) завершился ошибкой GitHub Actions policy «not permitted to create or approve pull requests». Импорт и тесты прошли; изменение не объединено.
- Предыдущая инвентаризация обнаружила 136 branch refs. Массовое удаление не выполнять: каждый ref классифицировать по открытым PR, уникальным commits, merged/superseded истории и возможности восстановления.

## Закрытые без merge, но superseded PR

- PR #122 superseded merged PR #123.
- PR #79, #80 и #81 superseded merged PR #82.
- Ветки не удалялись: отдельная проверка каждого ref требуется перед удалением.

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

## Активные задачи

Продуктовый объём зафиксирован 2026-12-22. Новые пользовательские функции заморожены. Дальнейшие задачи — завершение и упрощение уже существующего продукта.

| Приоритет | Задача | Статус | Следующий шаг |
|---|---|---|---|
| P0 | Удаление недостижимого Shizuku transport | IMPLEMENTED / CI_PENDING | Удалены Shizuku API/provider, Manifest Provider, bridge, user-service и MainActivity wiring; AIDL сохранён для Local ADB. Проверить CI и продолжить общий unused-code scan. |
| P0 | Очистка Git refs и PR | IN_PROGRESS | PR #15 закрыт без merge. Сопоставить оставшиеся ветки с PR и main; закрыть устаревшие PR, удалить только доказанно ненужные ветки. |
| P1 | Стабильность базового Launcher | ACTIVE | Устранять дефекты Home, Dock, каталога, Control Center, Settings, заставки, OTA и сетевых pipeline без расширения продуктового объёма. |
| P1 | Снизить связанность MainActivity | DEFERRED | Точечное извлечение при необходимости; без полного переписывания. |
| P1 | Минимальная автоматизация ключевых пользовательских сценариев | PLANNED | Добавлять точечные тесты на регрессии навигации/состояния и доступные UI paths без чрезмерной тестовой инфраструктуры. |
| P2 | TV Manager как дополнительный сервис | DEFERRED | Сохранять safe-by-default; очистка только при подтверждённом доступе и безопасном профиле, иначе диагностика. |

## Правила прохождения задач

- Исправления существующих функций и согласованных требований выполняются автономно.
- Новые пользовательские функции, разделы, сценарии и изменения концепции предварительно согласуются.
- Работа ведётся в feature-ветке от актуального main и проходит PR.
- Статусы IMPLEMENTED, AUTO_TESTED, CI_PASSED, RELEASED и DEVICE_TESTED не взаимозаменяемы.
- Не публиковать Release при провале сборки, тестов, подписи, проверки артефакта или OTA.
- Не устанавливать Debug APK на основной телевизор.
- Системные пакеты не удалять; неизвестные, критические и LOW-confidence кандидаты не отключать.
- См. [WORKING_RULES.md](docs/WORKING_RULES.md).

## Исторический журнал реализации

ROADMAP ранее совмещал актуальный backlog с большим журналом. Сохранённые ниже записи относятся к состоянию на указанную в каждой записи дату. При конфликте с текущим состоянием используйте PROJECT_STATE и live GitHub.

## 2026-12-21 — Большая стабилизация v0.9.23 (PR #115)

- Согласованный раздел «Система» добавляет ручной поиск города через Open-Meteo Geocoding и разовый запрос координат только после явного выбора владельца; отказ в разрешении не блокирует ручной выбор.
- Погодные координаты/название/time zone сохраняются в существующем weather preferences namespace. Ключ snapshot cache сохранён; старый кэш допускается только для прежнего города, данные другого города не показываются.
- HOME-приложения перечисляются через PackageManager; системный экран HOME/Default Apps открывается штатным Intent. Программное назначение лаунчера не выполняется.
- Screensaver: шесть строк распределяются по доступной высоте; stale CBR cache маркируется как «последние данные», timestamp отсутствующего rates_at считается устаревшим.
- TV Manager: повреждённые snapshots/journal больше не превращаются в пустые структуры. Неизвестная целостность хранилища и ошибки динамического PackageManager protection блокируют операции; UI явно сообщает о недоступности журнала/инвентаризации.
- Никаких удалений пакетов, массовых операций, очистки пользовательских данных, изменения OTA signing config, SDK или SharedPreferences keys не добавлено.
- CI/Release/физическая приёмка фиксируются только после фактического завершения соответствующих этапов.

## Завершённая задача — безопасная очистка и оптимизация

1. [x] Проверить актуальный main, открытые PR, PR #87 и PR #88; оба PR слиты после успешных проверок.
2. [x] Перечитать ROADMAP, UI_AUDIT и PROJECT_MEMORY; повторно проверить MainActivity, screensaver Activity/Service, repository, session и executor ownership.
3. [x] Удалить 12 приватных методов MainActivity, у которых в полном файле оставалось только объявление: `currentWallpaper`, `retryCurrentWallpaper`, `nextWallpaper`, `readHttpText`, `weatherEndpoint`, `showDiagnosticsScreen`, `showCleaner`, `compareVersionStrings`, `settingSlider`, `weightedParams`, `readMemory`, `glassPanel`. Удалено 212 строк вместе с устаревшим SeekBar DPAD-роутингом и импортом, оставшимися после удаления `settingSlider`; действующие общие helpers и используемые импорты сохранены.
4. [x] В DreamService очищать wallpaper drawable, ImageView и дерево представлений при остановке/уничтожении заставки. Bitmap не recycle() вручную: сначала снимаются ссылки UI, дальнейшее освобождение оставлено GC/рендереру.
5. [x] Усилить `ScreensaverSessionTest`: параллельная попытка восьми потоков должна дать ровно одного владельца сессии.
6. [x] PR #88 CI `50614154687`: Unit tests, Android Lint, Debug build/metadata и 20 wallpaper checks — SUCCESS.
7. [x] PR #88 merged в `main`; Main CI `50614385132`: Source/Debug и Signed Release APK verification — SUCCESS. Release не публиковался: пользовательского поведения/версии APK задача не меняет.

## Завершённая задача — Glass Blur: отмена устаревших задач

База: main `49d8793b0c6b41f229eef1083c922f14899bf77f`. Feature branch: `perf/coalesce-glass-blur-v0.9.15`.

- [x] Повторно проверить MainActivity, GlassBackdrop и текущие тесты. Один однопоточный executor обслуживает три независимые цели: overlay, Dock и Home hero.
- [x] Подтвердить проблему очереди: generation checks отбрасывают результат после вычисления, но не удаляют устаревшие queued jobs. shutdownNow() также мог снять ещё не запущенные Runnable, не выполнив их finally, из-за чего созданный input Bitmap оставался без явного release.
- [x] Добавить отдельные LatestTaskSlot для overlay/Dock/Home поверх того же single-thread executor. На каждую цель остаётся не более одной актуальной queued задачи; замена удаляет FutureTask из очереди.
- [x] Разделить владение input Bitmap: если FutureTask отменён до старта, slot освобождает input; после старта input принадлежит worker и освобождается только в finally. Используется атомарный claim, закрывающий race между стартом и отменой.
- [x] Отмена запущенной устаревшей задачи посылает interrupt; GlassBackdrop проверяет interrupt между строками blur и прекращает лишнее вычисление. Выходной Bitmap освобождается внутри createBlurredSnapshot, если blur прерван/падает.
- [x] Сохранить исходные размеры snapshot, radius 7, passes 3, конфигурацию Bitmap, алгоритм box blur и single-thread concurrency. UI capture/отрисовка остаются на прежних местах; blur не выполняется и не ожидается на UI thread.
- [x] Добавить JVM tests для замены queued задачи, освобождения невостребованного input ровно один раз, прерывания работающей задачи, non-blocking cancel и cooperative blur cancellation.
- [x] Отслеживать готовые output Bitmap до передачи UI: callback удаляет запись при доставке; onDestroy освобождает ожидающие результаты, а поздно завершившиеся workers сами освобождают output. Это закрывает race с removeCallbacksAndMessages().
- [x] PR #90 CI `50616234306` на итоговом head `ac7d3f8e440afc064f6c305c764c78b3b3d48029`: wallpaper validation, Unit Tests, Android Lint, Debug build, Debug metadata, все 20 wallpaper assets и diagnostics upload — SUCCESS. Signed Release job skipped штатно на PR.
- [x] PR #90 слит в main (`c7e6df92...`); Main CI `50616776000` прошёл оба job. Release/OTA не публиковались: пользовательский интерфейс и версия APK не меняются.

Ограничение проверки: JVM tests и CI подтверждают протокол задач/исходники, но не измеряют frame pacing, UI latency, native heap или реальное поведение GPU на Sber. Физическая приёмка остаётся приостановленной.


## Завершённая задача — асинхронная загрузка приложений и каталога Dock

База: main `cbe3665b3c98f58e35d5e112caea6d229e8520d9`. Feature branch: `perf/async-app-catalog-v0.9.15`.

- [x] Подтвердить UI-thread проблему: `loadInstalledApps()` вызывал `getInstalledApplications`, leanback/обычный launch-intent lookup, label и icon reads синхронно при старте, package broadcasts и ручном обновлении.
- [x] Перенести инвентаризацию в фон на существующий двухпоточный `appIconExecutor`; не добавлять новый Executor и не менять число потоков.
- [x] Добавить latest-wins FutureTask с отменой предыдущего запроса, удалением queued задачи из существующего ThreadPoolExecutor и generation check перед main-thread callback.
- [x] Использовать application Context/PackageManager в worker; callback удерживает Activity через WeakReference. onDestroy закрывает coordinator, отменяет запрос и очищает pending completion.
- [x] Не очищать действующий список до успешного ответа. При ошибке PackageManager старый каталог остаётся доступен.
- [x] Перенести разрешение launch Intent в фон и сохранять Intent в TvApp; запуск из Dock/каталога больше не выполняет PackageManager lookup на UI-потоке.
- [x] Сохранить favorites в пользовательском порядке; удалять только недоступные/скрытые пакеты. Для удалённого focused app выбирается ближайший сохранившийся сосед, при равном расстоянии предпочтение следующему.
- [x] Сохранить текущий 4 MiB LruCache; добавить дедупликацию in-flight icon decode по packageName, защиту от устаревшего package generation и weak references для Activity/ImageView callback.
- [x] Добавить JVM tests для background loader, label/icon fallback, launchable filtering, latest request replacement, stale callback rejection, cancellation/close, non-blocking submit, favorites ordering и focus fallback.
- [x] PR #94 merged в main `38db7a301a0f8edcec0818df4cd0810bcc49b4d9`. Итоговый PR CI `50622906136`: Unit Tests, Android Lint, Debug Build/metadata, 20 wallpaper assets — SUCCESS. Main CI `50623244247`: Source/Debug и Signed Release APK verification — SUCCESS. Publisher `50623569570` — SUCCESS, все Release publication steps skipped, поскольку stable v0.9.15/versionCode27 уже актуален.

Визуальная структура, Dock geometry, каталог, DPAD/OK/Back, launch flow, TV Manager, Settings, OTA, wallpapers, release signing и user data не менялись. Новый Release/OTA не создавался. Физический ТВ и измерения производительности не выполнялись.

## Подтверждённые риски и отложенные решения

- Пять MainActivity executor'ов выполняют разные типы задач и корректно завершаются в `onDestroy`; слепое объединение не выполняется.
- ScreensaverActivity использует свой pool для двух параллельных задач (dashboard и wallpaper); repository использует четыре worker'а для четырёх независимых сетевых источников. DreamService имеет отдельный single-thread executor и иной lifecycle.
- Glass Blur остаётся на одном worker thread. На feature branch введены три независимых latest-task slots (overlay/Dock/Home), отмена queued FutureTask с удалением из очереди, безопасный ownership input Bitmap и cooperative interruption между строками box blur. Сохранены алгоритм/параметры blur. PR CI `50616509714` и Main CI `50616776000` подтвердили source/tests/lint/debug/assets и signed Release APK verification. Физические показатели не измерены.
- MainActivity остаётся крупным монолитом (5,821 строка на текущем main после PR #106; 5,379 строк было в более раннем аудите после PR #98). Извлечение доменов — отдельные небольшие этапы после регрессионного покрытия.
- ScreensaverActivity и DreamService визуально дублируют часть карточек, но отличаются списком/прокруткой новостей, системным lifecycle и обработкой пульта. Общую фабрику Views отложить до физической приёмки, чтобы не менять визуальное/пультовое поведение вслепую.
- Сборка/CI не доказывают отсутствие утечек и не заменяют измерения heap, thread count, frame pacing и DPAD на целевом ТВ.

## Ограничения

- Не устанавливать Debug APK на ТВ; физическое тестирование приостановлено.
- Не менять пользовательский UI, цвета, размеры, прозрачность, анимации, расположение и поведение экранов.
- Не расширять TV Manager и не добавлять функции.
- Не удалять пользовательские данные, настройки, избранное или системные пакеты.
- Не менять постоянный Release signing key, minSdk, OTA и release pipeline без причины.
- Не затрагивать PR #15.
- Не заявлять физическую проверку/приёмку без подтверждения владельца.

## Минимальный Release gate

- Следующий versionCode должен быть не ниже 31 и увеличиваться только при публикации нового проверенного Release; новый Release не нужен ради номера версии.
- Использовать только постоянный Release signing key; ожидаемый сертификат SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`.
- Проверить package, versionName/versionCode, min/target/compile SDK, ABI, размер, SHA-256, подпись и соответствие GitHub Release asset проверенному APK.
- Source tests, Android Lint, Debug build/metadata и все обязательные CI jobs должны пройти на итоговом SHA.
- Publisher workflow — часть доставки: проверить фактическую публикацию stable Release и все четыре assets.
- Физическая проверка ТВ — отдельная стадия после OTA. Не выдавать CI за приёмку.

## Рабочий протокол между сессиями — ОБЯЗАТЕЛЕН

1. Перед работой полностью прочитать актуальный `ROADMAP.md`; для UI также прочитать `docs/UI_AUDIT.md`.
2. Проверить GitHub: main, ветки, PR, diff, CI, Releases и APK assets. Не считать старые SHA актуальными.
3. Работать в feature-ветке; не менять main напрямую и не затрагивать PR #15.
4. Один PR — один логически цельный результат. Для итогового SHA выполнить source tests, lint, build и один CI gate.
5. Разделять исходники/тесты, CI, подписанный APK/Release и физическую проверку ТВ.
6. Синхронизировать ROADMAP и UI_AUDIT в содержательном PR.
7. Каждый ответ по RFTV заканчивать разделом «Промпт для продолжения» с актуальной контрольной точкой. Если CI ожидается — следующий шаг только проверить его и продолжить при успехе.

## Журнал выполнения

### 2026-12-20 — Post-v0.9.12 UI polish — RELEASED v0.9.13
- Owner installed stable v0.9.12 and reported the overall appearance was substantially closer to usable.
- Baseline main `2023be149089ddd00194ebc6df708930bfac2e61`; stable v0.9.12/versionCode 24. Main CI `50301676774` SUCCESS; Publisher `50302193681` SUCCESS; APK/4 assets/persistent signing certificate verified.
- Created feature branch `ui/tv-ui-polish-v0.9.13`. PR #82 merged; main HEAD `ae41851ab2aa72827e0cf6790b8f04c07000056a`. PR CI passed; Main CI `50599473468` SUCCESS and Publisher `50599684601` SUCCESS.
- Stable v0.9.13/versionCode 25: APK 9,689,575 bytes; SHA-256 `09e5bcc3c090bfa01d85af9c20c6ccc1012a38fd672b52afdad74a35eba7a087`; permanent signing certificate matched; all four assets verified.
- Implemented: rounded Dock outline clipping; Home clock/date in shared 66-unit top row with weather (42sp/16sp); weather header hidden and bottom scroll inset improved; Control Center Screensaver subtitle removed, Settings title split over two lines and gear glyph redrawn; resting outlines made consistent before/after focus; SeekBar LEFT/RIGHT routed before Settings navigation shortcuts; settings scroll containers made focus-scale tolerant; carousel membership represented by a circle on the wallpaper image; Screensaver timeout/Dream Service settings moved into Appearance; Settings nav reduced to four entries with updated glyph mapping.
- Owner installed v0.9.13 and confirmed dark Dock appearance; switching to light theme showed stale wallpaper image colors. This is partial physical feedback, not full acceptance.
- TV Manager and user data/settings outside the named UI controls were not changed.

### 2026-12-20 — Unified glass and launcher scale — RELEASED v0.9.14 / AWAITING PHYSICAL ACCEPTANCE
- Feature branch `design/unified-glass-scale-v0.9.14` created from main `ae41851ab2aa72827e0cf6790b8f04c07000056a`; PR #83 merged to main `877998c5e5fc411b5cf5f2231ae0f8fd66929db6`.
- PR CI `50603060127`, Main CI `50603294446` and Publisher `50603544274` all SUCCESS. 93 unit tests, Android Lint, Debug verification and signed Release gate passed.
- Stable v0.9.14/versionCode26 published. APK 9,690,891 bytes; SHA-256 `25c7918987538317af6c22f07c5fc0a70d27570918e195e8969969df5aea4b5e`; permanent certificate `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` matched; v2 signature valid; ABI-independent. Publisher verified the release asset digest/size and all four assets.
- Unified neutral light-gray glass and graphite dark surfaces; aligned Dock/weather/settings/Control Center tile heights to 66 units; common resting outline alpha; light Dock tint neutral.
- Fixed stale Dock image path: track active wallpaper key, clear old blur on theme/wallpaper changes, refresh from exact loaded bitmap and reject stale async generations.
- Removed Dock-only width/height controls while retaining adaptive Dock width and leaving legacy preferences untouched. Added persisted 90–110% global scale in 5% steps, applied to MainActivity, ScreensaverActivity and DreamService.
- Physical v0.9.14 validation is pending OTA installation and owner feedback. TV Manager, app lists, wallpaper providers/cache and OTA implementation remain unchanged.


### 2026-12-18 — Safe dead-code cleanup — CHECKS PASSED / AWAITING MERGE
- Baseline: main `7b5e56a41eb0360274dd2e14fb3806ef036e8ddf`, stable v0.9.9/versionCode 21; Main CI `50273329733` and Publisher `50273770647` passed.
- Read-only scan covered all 85 tracked files. Confirmed unused contrast-sampling bitmap (loaded/recycled but never rendered), clock contrast sampling whose result no longer affects the white Home clock, obsolete `RftvGlassClockTextView`, unused Dock-label/legacy clock tokens, and test-only `SOURCE_BASE_URL`.
- Active wallpaper photographs, photo wallpaper assets, current clock/date tokens, Dock geometry/focus tokens, user preferences and OTA are out of scope.
- Feature branch: `chore/safe-dead-code-cleanup`; PR #71. CI `50277398869` SUCCESS: wallpaper packaging, unit tests, Android Lint, Debug build, Debug package metadata, all 20 wallpaper assets and Apache legal notices verified. CI Debug artifact uploaded for diagnostics only; not installed on TV.
- Release signing job was skipped on the PR branch as designed. No Release was published; versionCode remains 21 because this is an internal cleanup, and stable v0.9.9 already uses 21. Main CI/Publisher after merge must still be checked. No physical-device changes or OTA.

### 2026-12-18 — Visual cohesion v1 — IN PROGRESS
- Получена обратная связь владельца после OTA v0.9.7: текущий внешний вид не соответствует ожидаемому премиальному качеству. Владелец разрешил полный визуальный проход без изменения структуры.
- Изучены актуальные экраны tvOS Launcher (Home, Control Panel, Appearance/Settings) и его `Ui.java`: донор масштабирует размеры относительно сетки 960×540.
- В RFTV выявлена зависимость размеров от Android density и текста от SP, из-за чего пропорции могли различаться на телевизорах. В `RftvDesignSystem` добавлены физическая сетка 960×540, `designScalePx`, преобразование px/sp и размеры логического экрана.
- Применена общая сетка в MainActivity, ScreensaverActivity, RftvDreamService и glass clock; экранная структура, действия и DPAD-навигация не менялись.
- Настроены прозрачность панелей/Control Center/Settings/Dock, подсветка стекла, backdrop tint, размеры типографики, dock/control tiles, Settings nav targets и focus scale. Повторяющиеся цвета навигации, метрик, теней и backdrop вынесены в semantic tokens.
- Добавлены тесты сетки 720p/1080p/4K, density-independent SP, семантических цветов и backdrop. CI ещё не запускался; физическая приёмка не подтверждена.
- Feature branch: `feature/visual-cohesion-v1`; PR #15 не затрагивался.


### 2026-12-17 — UIA-01: Dock tooltip semantic theme variant — DONE
- PR #66 merged через squash; merge commit / актуальный main: `83afd8f31251eb43abb80c829579f2320e95ed86`.
- PR CI `50035906058` и main CI `50036340303` — success; main CI включает Signed Release APK verification. Stable v0.9.6/versionCode 18 не менялся.
- Реализованы semantic light/dark tooltip tokens, theme-aware drawable и передача активной темы из MainActivity. Unit test проверяет mapping и WCAG AA contrast после alpha compositing. DPAD/focus/visibility/positioning не изменялись.
- Физическая проверка ТВ не проводилась.

### 2026-12-17 — UIA-04: Home Weather Pill semantic photo-overlay tokens — IN PROGRESS
- Владелец отдельно подтвердил реализацию. Feature branch `feature/uia-04-home-weather-photo-overlay` создана от main `83afd8f31251eb43abb80c829579f2320e95ed86`; PR #67 открыт.
- PR #67 HEAD `971f3e81fb951dfe643cfff20450ee61ab6f733f`; implementation commit `94a42e2f2d83c71dc93579ea2db78424fa772a94`, follow-up с исправлением placeholder string и синхронизацией журнала `971f3e81fb951dfe643cfff20450ee61ab6f733f`.
- Добавлены отдельные light/dark tokens для resting/focused fill, stroke alpha и text. Иконка и текст используют общий цвет состояния; исходная фотография остаётся видимой через translucent surface.
- Добавлен `HomeWeatherPillThemeTest`: проверка mapping токенов, полупрозрачности и WCAG AA после alpha compositing на чёрном/белом backdrop. Расчётные минимумы: dark resting 6.92:1, dark focused 10.50:1, light resting 7.64:1, light focused 11.15:1.
- Сохранены click action, 26dp radius, 66dp height, padding, DPAD/focus listener и focus scale. UIA-05/06 не начинать; PR #15 не изменять.
- PR CI `50054894718` и push CI `50054887276` на verification checkpoint `6812f6598e1a9d2b8c7c8fa7ed46b1b837e78c12` завершены success: unit tests, Android Lint, Debug build, metadata и 20 wallpaper checks — success; Signed Release job skipped штатно для PR. Последующая синхронизация документации включена в тот же PR.


### 2026-12-17 — PR #61: theme-aware app-action dialog / UIA-03 — MERGED
- PR #61 слит через squash; merge commit `a07c6e37671472cbd3d5bc0525ac30001ffb23d2`.
- Feature HEAD перед merge: `f57973c20e57f08a5e09ef42308e563aaea8cbb1`; CI run `50028855355` — source tests, Android Lint, Debug build, metadata, 20 wallpaper checks и diagnostics upload success; Signed Release job skipped (ожидаемо для PR).
- `showAppActions()` выбирает тему через `RftvDialogThemePolicy.styleFor(isDarkTheme())`; светлая тема использует porcelain-glass ресурсы, тёмная сохраняет исходную тему. Добавлены unit tests для обеих тем.
- Сохранены Material AlertDialog, DPAD/OK, Back/dismiss и существующая логика возврата фокуса. Физическая проверка UI/DPAD на ТВ не выполнялась.
- Main после merge: `a07c6e37671472cbd3d5bc0525ac30001ffb23d2`; push CI run `50029317125` полностью success, включая Signed Release APK verification.
- Publisher run `50029821595` success; stable Release publication skipped because `versionCode 18` уже соответствует v0.9.6. Никакой новый Release не опубликован.

### 2026-12-17 — PR #62: обязательный протокол продолжения — MERGED
- PR #62 squash merge commit `5d9d50f2fda3a55f5d1ac3413429c641b171172f`; CI `50028088870` — обязательные source/Debug checks success.
- Main push CI `50028584747` на этом commit полностью success: source/Debug job и Signed Release APK verification; артефакт CI проверен, GitHub Release не публиковался.

### 2026-12-17 — UIA-02: динамический tint theme glyph — DONE
- PR #59 merged через squash; merge commit `b04a220cde3671e37914f86506c184bc0b766405`.
- `RftvControlIconView.drawTheme()` получает цвет заливки из актуального `paint.color`, который устанавливает `setTint()`, вместо фиксированного `CONTROL_CENTER_ICON`.
- `RftvControlIconTintPolicyTest` проверяет четыре варианта — dark/light × focused/unfocused.
- CI run `50021086845`: unit tests, Android Lint, Debug build, metadata и 20 wallpaper checks — success. Signed Release job skipped; физический тест ТВ не выполнялся.
- Изменения ограничены UIA-02; UIA-01/03/04/05/06 не затронуты.

### 2026-12-17 — PR #58: карта экранов и аудит
- PR #58 merged через squash; merge commit `9e127b02a330aac72fdf81ac9d399304ef464d73`.
- CI run `50019971596`: source tests, Android Lint, Debug build, APK metadata и 20 wallpaper checks — success; Signed Release job skipped as expected for documentation-only changes.
- `docs/UI_AUDIT.md` зафиксировал UIA-02 как P1: заливка theme glyph использует фиксированный `CONTROL_CENTER_ICON`, игнорируя `setTint()`.
- Начат UIA-02 в feature branch `fix/uia-02-control-icon-dynamic-tint`; другие findings не затрагиваются.

### 2026-12-17 — PR #57 и аудит этапа 0
- PR #57 merged; merge commit `44a9681682016bbae6326f3e6698546764621044`.
- CI run `50019323037`: wallpaper source/package checks, unit tests, Android Lint, Debug build, Debug APK metadata, 20 wallpaper asset verification and diagnostics upload — success. Signed Release verification skipped as expected for docs-only PR.
- Source inventory and first-pass design audit recorded in `docs/UI_AUDIT.md`. Confirmed primary Activity is programmatic Views (no XML screen layouts); screens and supporting components are enumerated.
- Confirmed visual inconsistencies: Dock tooltip is dark-only despite global light theme; theme glyph's filled half ignores dynamic tint; global RftvDialogTheme is dark-only and used by app-action AlertDialog; Home weather pill uses hard-coded dark-only colors; several one-off colors remain in MainActivity and should be classified before changing.
- No production code changed in this audit. Next: validate these issues in theme context and make a focused visual consistency PR (tooltip + icon tint first, dialogs/weather after checking all usages).

### 2026-12-17 — PR #55 и PR #56
- PR #55 `feat(ui): complete semantic light and dark glass palettes` слит в main; CI source tests, lint, Debug build и metadata/wallpaper checks — success.
- PR #56 `fix(ui): use semantic focus colors in both themes` слит в main; merge commit `14131f3c22adee7430c8c1bb5bd1c986946593a7`.
- PR #56 CI run `50017949075`: source tests, Android Lint, Debug verification, APK metadata/wallpaper checks — success; signed Release job skipped/not part of this PR.
- Source audit confirmed Control Center hides Dock with GONE, restores previous visibility, attempts to restore prior focus, then falls back to trigger; Back closes overlay; DPAD is constrained to overlay.
- Source audit confirmed Home uses photo background, centered clock/date, weather pill and horizontal glass Dock. Not a physical test.
- Next: complete screen/component inventory and audit design tokens across existing screens. No Release created; physical TV acceptance remains pending.


### 2026-12-17 — PR #64 и main CI
- PR #64 merged; merge SHA `c56ea0c80ff322f4292ab7b0a01c2dcc60647f4b`; PR CI `50031584541` source/Debug success (docs-only PR, Signed Release job skipped).
- Main CI `50032528197` на merge SHA полностью success: source tests, Android Lint, Debug build, metadata, 20 wallpaper checks, Signed Release APK build and verification (persistent certificate, package/SDK/ABI, signature, checksum, artifact upload). Diagnostics upload skipped штатно.
- Release v0.9.6/versionCode 18 остаётся последним стабильным; новый Release не публиковался. Физическая приёмка не проводилась.

## Завершённая задача — UI navigation and screensaver dashboard v0.9.18 (PR #106)

- PR #106 слит в main `5e170dde7af6bc29e0acf9056ed3eb27a6641f35`; PR CI `50648133591`, Main CI `50648490044` и Publisher `50648796080` завершились SUCCESS.
- Dock: плитки 68 design units, gap/margins сведены к нулю, DockWidthPolicy синхронизирован; крайний правый элемент удерживает DPAD-фокус. В All Apps удалены Dock-only команды перестановки избранного.
- Glass/focus: централизованные fill/highlight alpha уменьшены вдвое. Фокус Settings/Control Center — контуром без заливки; текст остаётся контрастным. Выбранные категории, Appearance options и обои используют отдельную мягкую заливку.
- Navigation: вертикальный и горизонтальный DPAD имеют fallback-прокрутку ближайшего ScrollView/HorizontalScrollView; Settings detail скроллит к геометрически выбранной цели, sidebar удерживает фокусируемый элемент в видимой области. Back и экранная кнопка Back используют единый обработчик; LIFO-стек возвращает через вложенные экраны TV Manager. Home intent/KEYCODE_HOME возвращает на стартовую страницу лаунчера через singleTask MainActivity.
- About/System очищен от повторяющихся подписей.
- Screensaver Activity и DreamService: часы 52sp центрированы в первой половине верхней карточки, календарь текущего месяца с понедельником первым и выделением сегодняшнего дня занимает вторую половину. Погода сокращена и ограничена тремя строками; курсы используют JSON + CBR XML fallback. Новости — только целые компактные заголовки, 66-unit карточки, без нижней подсказки; три независимых источника на регион, дедупликация, чередование лент, обновление при открытии и каждые 15 минут. Только Back/Home завершают заставку.
- Добавлены/обновлены JVM tests для дизайна, Dock, валют, новостей и числа источников. Main CI также проверил Debug metadata, 20 wallpaper assets и подписанный Release APK.
- Stable [v0.9.18](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.18), `draft=false`, `prerelease=false`. APK 9,722,591 bytes; SHA-256 `26658dc41f4589bbe15f669438cf5a59d1028c3264f3b721a49a312a57227f35`; package `com.rftv.launcher`, versionCode `30`, minSdk `24`, targetSdk `28`, compileSdk `35`, v2 signature, no native libraries. Permanent certificate SHA-256 matched. Publisher compared all four Release assets to the signed CI artifact.
- TV Manager package classification/operation code and user data remain unchanged; only nested-panel Back navigation was aligned. No new permission/dependency/SDK/ABI/native change, OTA contract change or signing-key change.
- Физическая проверка на Sber/StarOS, скриншоты, фактический DPAD, сетевые fallback и поведение DreamService на ТВ не проверялись. Они остаются пользовательской приёмкой после OTA.

## Журнал обновлений дорожной карты

- 2026-12-17: создана актуальная рабочая очередь и протокол продолжения; исторические записи ниже сохранены.
- 2026-12-17: PR #57 merged; CI green. Добавлена карта UI и первичный аудит: `docs/UI_AUDIT.md`.
- 2026-12-17: PR #58 merged (CI `50019971596` green).
- 2026-12-17: PR #59 merged (CI `50021086845` green); UIA-02 закрыт на уровне исходников и unit tests. Физическая приёмка не проводилась.
- 2026-12-17: PR #60 merged; его main HEAD `b0a83211b707713e7753fb266131d380d069c5dc`.
- 2026-12-17: PR #62 merged; main HEAD `5d9d50f2fda3a55f5d1ac3413429c641b171172f`; PR CI `50028088870` success; main CI `50028584747` полностью success, включая Signed Release APK verification (без публикации Release).
- 2026-12-17: PR #61 merged; merge SHA `a07c6e37671472cbd3d5bc0525ac30001ffb23d2`; PR CI `50028855355` source/Debug success; main push CI `50029317125` запущен после merge.
- 2026-12-17: обновлены правила Release: владелец заранее разрешил самостоятельную публикацию стабильного Release при выполнении полного технического gate; постоянный ключ защищён.
- 2026-12-17: ранняя запись о PR #61 (CI `50026313887`, открытый PR) относится к состоянию до обновления ветки и финального CI `50028855355`; она superseded записью о merge PR #61 выше. В этой же ранней синхронизации PR #62 добавил обязательный Continuation Protocol.

- 2026-12-18: подтверждено завершение PR #67 и Main CI `50059508105`; подготовка v0.9.7/versionCode 19 для доставки UIA-04. Перестроен рабочий приоритет: Release → OTA/проверка ТВ → точечные исправления; UIA-05/06 не являются блокерами.

Historical roadmap and release notes follow. Treat dated status snapshots below as history, not as current repository state.

# RFTV Launcher — Product Roadmap

## Owner-approved direction — 2026-11-10

The primary product is a lightweight, premium-feeling Android TV launcher for a range of Android TV devices. The Sber SDX-50U4123B / StarOS 1.103.91 / Android 9 / API 28 / MT9632 / ARMv7 / approximately 1.4 GB RAM is the main physical acceptance target, not the only supported device.

### Product requirements

- Home: large clock/date directly over one full-screen photograph from the 20-image day/night wallpaper catalogue.
- Weather beside the clock. City and provider sources must be configurable.
- Dock: favourites plus All Apps. All Apps opens a grid over a full-screen blurred background.
- Gear opens Control Center over a full-screen blurred background.
- Settings: tvOS-style sidebar and right content area, with nested focus position restored on return.
- Screensaver: clock/date, weather, CBR currency rates, Russia/world news; slow clock drift to reduce burn-in; launch manually from Control Center and through Android DreamService where firmware supports it; remote key dismisses it where key events are delivered.
- TV Manager remains in the repository but is lower priority and frozen for feature development while launcher work proceeds.

### Agreed implementation order

1. Measure current behavior on the target TV: memory, frame pacing, cold launch, overlay open time and blur cost. Distinguish measured values from estimates. No physical measurements are currently recorded.
2. Full-screen blur for All Apps and Control Center.
3. Full-screen photo wallpaper, clock/date contrast and photo carousel.
4. Settings focus restoration.
5. Screensaver polish, including burn-in drift and DreamService remote behavior.

Stability, remote navigation and performance remain constraints throughout. No new TV Manager feature work until the primary launcher scope is complete.

## Historical release baseline — v0.9.0

- Stable Release: [v0.9.0 / versionCode 12](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.0), published 2026-11-10.
- Android CI run 42810753407 and publisher run 42811138590 are recorded as successful in the release audit.
- APK SHA-256: `d4a2941add01cfb6c7c56845005f02939eceef3ed9c05c2e04b8c0839539e31c`.
- Release certificate SHA-256: `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`.
- Physical acceptance of v0.9.0 on Sber SDX-50U4123B has not been confirmed. The owner reported v0.8.0 visual, wallpaper and weather failures; v0.9.0 contains automated remediation, but no claim is made that those issues are resolved on the TV.
- Detailed artifact evidence: [docs/V0.9.0_RELEASE_AUDIT.md](docs/V0.9.0_RELEASE_AUDIT.md). Physical checklist: [DEVICE_TESTING.md](DEVICE_TESTING.md).

## Shipped v0.9.0 versus target design

v0.9.0 contains 20 flat bundled photographs, a centered clock over one photograph, a fixed Chelyabinsk weather location with three-provider fallback/cache, a snapshot blur implementation, a floating Control Center, a Settings sidebar, and a manual/system screensaver dashboard. These are existing implementation facts, not proof that the new owner-approved depth composition, configurable weather, measured blur performance, full nested focus restoration, or burn-in drift are complete.

The prior roadmap's statement that development should stop after v0.9.0 acceptance and only fix regressions is superseded by the owner-approved implementation order above. The v0.8.0 and earlier release audit material below is retained as historical evidence only.

## Safety and release rules

- Keep CI verification separate from physical TV acceptance.
- Never claim a physical test without owner confirmation.
- Measure memory, frame pacing and blur cost on target hardware; do not infer them from source code or CI.
- Keep minSdk 24 and native Kotlin Android Views unless a concrete compatibility reason requires change.
- Release only with increased versionCode, the persistent signing certificate, and verified package/version/SDK/ABI/size/SHA-256/certificate/artifact identity.
- Never replace the persistent signing key, delete user data, reset the TV or disable packages without the required safety process.
- TV Manager's existing code is retained but is not the current development priority.



## Архив предыдущих этапов

Ниже сохранена прежняя дорожная карта и release-аудиты как историческая запись. Её старые планы и формулировки статуса не заменяют актуальное направление и порядок работ в начале этого файла.

## Исторический Release Audit — RFTV 0.8.0

- **Исходники:** PR [#34](https://github.com/gonscharovd/rftv-launcher/pull/34) слит в `main` 2026-11-09. Merge commit: `86b9d3db913f3abe512770fcb88a7058b8d0a50c`.
- **Автоматические проверки:** GitHub Actions [Android CI #42619490305](https://github.com/gonscharovd/rftv-launcher/actions/runs/42619490305) — success. Успешны проверка 20 фотоисточников с декодированием, unit tests, Android lint, Debug build/metadata и сборка/проверка подписанного Release APK.
- **Публикация:** [стабильный Release v0.8.0](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.8.0), draft=false, prerelease=false. Публикация [workflow #42619792984](https://github.com/gonscharovd/rftv-launcher/actions/runs/42619792984) — success.
- **APK:** `com.rftv.launcher`, versionName `0.8.0`, versionCode `11`, minSdk `24`, targetSdk `28`, native-библиотеки отсутствуют (APK ABI-independent, ARMv7-совместимость не ограничивается отдельной ABI-библиотекой). Размер 817 577 байт.
- **SHA-256 APK:** `1ab18c47b66bf3b45636b7e4fa97c516397be5105a66aa71a790917ec2df2f0a`.
- **Release certificate SHA-256:** `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` — постоянный сертификат.
- **Сверка CI → Release:** publisher скачал signed artifact именно из Android CI run #42619490305, сверил его SHA-256, метаданные, сертификат и размер; затем сверил digest/size загруженного Release APK с проверенным артефактом до публикации stable. Publish workflow завершился успешно.
- **OTA endpoint:** `/releases/latest` сейчас возвращает `v0.8.0`, draft=false, prerelease=false. Клиент RFTV читает этот endpoint, требует SHA-256 из asset digest, проверяет package, увеличенный versionCode, сертификат установленного приложения и наличие ARMv7 ABI при наличии native-библиотек, затем передаёт APK штатному Android PackageInstaller.
- **Физическая приёмка:** НЕ ПРОВЕДЕНА. Никакие DPAD/OEM/blur/performance/DreamService/Local ADB/OTA-install проверки на физическом ТВ не отмечаются пройденными без подтверждения владельца.

Этот раздел — исторический аудит v0.8.0. Текущий стабильный релиз и физический статус приведены в начале документа.


### Этап 1. Release pipeline и интеграция PR #7 — ВЫПОЛНЕН

Фактически выполнено:
- Release publisher получает versionName/versionCode из проверенного APK metadata, не привязан к v0.2.0.
- Публикация защищена от перезаписи стабильного Release; versionCode сравнивается с последней стабильной версией.
- Проверяются package, minSdk, targetSdk, ABI, размер, SHA-256, постоянный сертификат и результат `apksigner`.
- APK публикуется сначала как draft; assets проверяются по SHA-256/размеру и только после этого Release становится stable.
- При повторной сборке workflow обновляет assets только внутри неопубликованного draft; уже опубликованный Release не перезаписывается.
- Повторный запуск с уже выпущенным versionCode безопасно пропускает публикацию.
- В CI включены unit tests, Android Lint, Debug metadata и отдельная signed Release verification.
- PR #7 слит; исправления баннера/Typeface включены; Control Center и заставка прошли автоматические проверки.
- Опубликован стабильный Release **v0.3.0 / versionCode 3**; APK и три контрольных файла доступны в GitHub Releases.

**Критерий этапа 1 выполнен:** новый стабильный Release опубликован, APK и assets проверены, OTA endpoint обнаруживает v0.3.0. Физический тест ТВ остаётся отдельным пунктом этапа 2.

### Этап 2. Приёмка на целевом ТВ и стабилизация
Цель: подтвердить работу уже реализованных функций на Sber SDX-50U4123B / StarOS / Android 9.

Проверить:
- запуск, часы, дата, погода и системные индикаторы;
- 10 дневных и 10 ночных обоев, выбор, карусель, автоматическая тема, кэш и офлайн;
- Dock, каталог, избранное, сортировка, скрытие и запуск приложений;
- Control Center: открытие справа, размер, все плитки, фокус внутри, возврат фокуса;
- DPAD, OK/Enter, Back, длинные сессии и отсутствие зависаний;
- ручной и автоматический запуск заставки, таймер, закрытие только Back/Home, передача системных клавиш громкости/питания Android, DreamService на данной прошивке;
- OTA и сохранность пользовательских настроек после обновления.

Все дефекты, обнаруженные при приёмке, исправлять в отдельном feature/fix PR и включать в ближайший Release.

Критерий завершения: пользователь подтвердил прохождение чек-листа на ТВ; критические дефекты отсутствуют.

### Этап 3. Главный экран и визуальная система
Цель: довести уже согласованную концепцию RFTV Liquid Glass до цельного премиального вида без потери производительности.

Работы:
- унифицировать токены цветов, прозрачности, размеров, отступов, радиусов, теней, типографики и фокуса;
- проверить часы по центру и их читаемость на всех дневных/ночных фонах;
- проверить корректное переключение день/ночь/авто/ручной режим;
- устранить повторные загрузки изображений при тиках часов, мерцание и лишнюю перерисовку;
- проверить кэш, очистку/ограничение хранения и fallback при недоступной сети;
- реализовать и измерить Liquid Glass backdrop blur: Android 9 snapshot/downsample/box-blur pipeline и нативный blur на поддерживаемых API; не выполнять дорогой blur на каждом кадре.

Критерий завершения: стабильная отрисовка, корректные настройки и плавная работа на целевом ТВ.

### Этап 4. Dock и каталог приложений
Цель: надёжное управление большим количеством приложений с пульта.

Работы:
- проверить обнаружение установки/удаления/обновления приложений;
- сохранить порядок и избранное после перезапуска и OTA;
- проверить скрытие, сортировку, заполнение Dock и переходы в каталог;
- проверить DPAD/OK, длинные списки, начальный и возвратный фокус;
- исключить запуск неактивных или отсутствующих пакетов и корректно обновлять каталог.

Критерий завершения: каталог остаётся актуальным, все действия доступны с пульта, настройки сохраняются.

### Этап 5. TV Manager — безопасный анализ устройств и пакетов
Цель: превратить справочную инвентаризацию в понятный и безопасный менеджер без риска сломать ТВ.

Работы:
- улучшить описание назначения пакетов, доказательства, уверенность и последствия; отделять факты от предположений;
- собирать профиль конкретной модели/прошивки; не применять чужие профили автоматически;
- исследовать реальные возможности Android 9/StarOS для привилегированного управления; не обещать операции, недоступные обычному приложению;
- до любых действий спроектировать предпросмотр, точную запись исходного состояния, журнал, пакетное поэтапное применение, проверку результата и rollback;
- защищать HOME/Launcher, System UI, Settings, Package Installer, сеть, аудио/видео, пульт и OEM/SoC-службы;
- не удалять пакеты и не отключать автоматически критические, неизвестные, зависимые или низкоуверенные компоненты;
- восстановление должно вернуть исходные состояния, включая пакеты, уже отключённые пользователем до работы RFTV.

Критерий завершения: сначала read-only анализ и тесты; изменение системных пакетов допускается только после доказанной совместимости, обратимого механизма и отдельной проверки на точной модели.

### Этап 6. Производительность, совместимость и безопасность OTA
Цель: укрепить продукт для широкого спектра Android TV.

Работы:
- профилировать память, CPU/GPU, фоновые задачи, сеть и утечки;
- проверять API 24–35, OEM-различия, ARMv7/ARM64 и отсутствие неподдерживаемых API;
- обрабатывать отсутствие сети, таймауты, ошибки провайдеров, пустые ответы и повреждённый кэш;
- проверять OTA на отсутствие релизов, prerelease/draft, неподходящую ABI, неверный hash/подпись, отказ пользователя и ошибки установки;
- сохранять настройки при каждом обновлении и не терять постоянный signing key;
- расширять автоматические тесты для критических .

Критерий завершения: повторяемый CI, безопасная публикация и OTA, отсутствие регрессий на поддерживаемых конфигурациях.

## Очерёдность и ближайшее действие

Работаем строго по порядку: **1 → 2 → 3 → 4 → 5 → 6**. Исправления безопасности и блокирующие OTA-дефекты имеют право приоритета над очередностью.

Историческая запись на момент v0.9.0: физическая приёмка этого релиза ожидалась отдельно. Актуальный статус и ближайшие действия см. в блоке Current project status в начале файла.


## Донорские проекты и анализ Aerial TV

### Aerial TV — https://github.com/pengchujin/aerial-tv
Дата первичного анализа: 2026-11-09. Репозиторий активен; проверенная на дату анализа версия — 1.88. Лицензия репозитория — MIT. Основной стек донора: Kotlin + Jetpack Compose, minSdk 21, targetSdk 34; RFTV остаётся на Kotlin + Android Views, поэтому переносим идеи и алгоритмы, а не UI-компоненты напрямую.

Что изучать и использовать как технические ориентиры:
- **Каталог и плитки приложений:** объединение LEANBACK_LAUNCHER/LAUNCHER без дублей; кэш готовых изображений плиток на диске с ключом от времени обновления приложения, размера, локали, стиля и версии; приоритетная подготовка первых видимых плиток до полной загрузки каталога.
- **Организация Dock/каталога:** сохранение порядка, папок и скрытых приложений по package name; временно отсутствующие приложения не теряют своё место и возвращаются в прежнюю позицию.
- **Пульт и фокус:** отдельные pressable-компоненты, контролируемая обработка DPAD/OK/Back, проверка повторных событий и удержания кнопок; изучать как UX/тестовые , не копировать Compose-код.
- **Control Center:** группировка системных действий, сигналы источников, настройки, звук/яркость и персонализация; каждое действие должно проверять реальную возможность на текущей модели и иметь честный fallback.
- **Обои и заставка:** единый источник/позиция воспроизведения для фонового видео и заставки, освобождение Media3/декодера при смене окон, переход без чёрного кадра; локальные видео и fallback при ошибках декодирования.
- **Производительность:** файловый кэш плиток, предварительная загрузка только видимой части, Baseline Profile, измерение frame time/p90/p99 и раздельная диагностика холодного запуска и стабильной работы.
- **Профили устройств:** данные по конкретным моделям/прошивкам отдельно от общей логики, возможность переопределения профиля конкретного ТВ, документирование источника и фактической проверки каждого workaround.
- **Диагностика:** формировать отчёт с моделью, прошивкой, API, ABI, разрешением, памятью, HOME-разрешением и состоянием функций; исключать личные данные, SSID, адреса, токены и полный список приложений.

Ограничения и запреты при адаптации:
- В Aerial есть HOME Guard на AccessibilityService, Notification Listener, Usage Stats, WRITE_SECURE_SETTINGS, SYSTEM_ALERT_WINDOW и механизмы повторного запуска. Это существенно повышает привилегии и может вмешиваться в работу OEM. Не переносить и не включать такую защиту автоматически; сначала доказать необходимость, совместимость, поведение с DPAD и возможность полного отключения.
- Сам Aerial документирует случаи, когда фильтрация клавиш вызывает двойное перемещение/неверное удержание кнопок, а OEM может очищать службы. Поэтому не считать guard универсальным решением и не вмешиваться в системный HOME на Sber/StarOS без отдельного исследования.
- В репозитории есть Android 9 / API 28 / 32-bit ARM опыт на отдельных устройствах, но это не подтверждает совместимость с Sber SDX-50U4123B, StarOS 1.103.91 или MediaTek MT9632. Нужен отдельный профиль и проверка на нашем ТВ.
- Вендорские операции яркости, HDMI/TV input, системных настроек и пробуждения применять только при подтверждённом совпадении модели/прошивки; названия бренда или SoC недостаточно.
- Не переносить целиком архитектуру, зависимости, Compose UI, updater или установочные скрипты. RFTV сохраняет свой стек, package name, minSdk/targetSdk, signing key, OTA и собственную навигацию.
- MIT разрешает адаптацию при соблюдении условий лицензии. При фактическом заимствовании исходного кода сохранить copyright/license notice и зафиксировать происхождение изменённого файла/фрагмента; отдельно проверить лицензии ресурсов, шрифтов, иконок и зависимостей.

**Решение для RFTV:** Aerial TV принят как третий донор для анализа. На ближайшем этапе используем его только для технического аудита и идей по кэшу плиток, каталогизации, фокусу, заставке, профилям устройств и диагностике. Это не согласие на добавление новых пользовательских разделов или на внедрение Home Guard. Новые функции по-прежнему согласуются отдельно.


## 0.9.0 — tvOS visual redesign and media reliability (released)

- Визуальный референс: tvOS Launcher (Apache-2.0) — крупная типографика, тёмные стеклянные поверхности, dock с чистыми иконками и выразительным фокусом, плавающий Control Center, двухколоночные Settings. Переносится дизайн-язык, не функциональность донора.
- Home: часы — главный центральный элемент на полноэкранной фотографии; погода — компактный интерактивный pill.
- Dock: единая стеклянная капсула; невыбранные иконки без индивидуальных рамок; подпись появляется у элемента в фокусе.
- Control Center: отдельная плавающая панель справа, нижняя граница выше Dock.
- Обои: все 20 настоящих Unsplash-фото пакуются в APK на этапе сборки и восстанавливаются в локальный кэш; picker preview создаётся из локального full image.
- Погода: Open-Meteo → MET Norway → wttr.in, общий кэш для Home/прогноза/заставки.
- versionName 0.9.0 / versionCode 12. Stable Release опубликован 2026-11-10. Физическая приёмка v0.9.0 не проводилась.


### 2026-12-18 — Home clock typography and placement — IN PROGRESS
- Owner request: часы выглядят слишком жирными и крупными; перенести их в левую верхнюю четверть, дату и день недели поставить справа в две строки.
- Baseline: main `d0e3ddf0569bfe211f21d2e925f24fd9ed46fc2a`, stable v0.9.9/versionCode 21; Main CI `50278341278` SUCCESS.
- Feature branch: `ui/home-clock-left-layout`.
- Planned implementation: Android system `sans-serif-light` (Roboto Light fallback, no bundled proprietary Apple font), 88sp clock, 18sp weekday/date, horizontal lockup anchored at 64/104 design units. Time format/update cadence and all other Home behavior stay unchanged.
- Release target: v0.9.10/versionCode 22 after all source/CI/signed APK checks pass. Never install Debug APK on the TV; physical review only after OTA and owner feedback.


### 2026-12-18 — App catalog compact 6×4 grid — IN PROGRESS
- Owner request: replace the current sparse 4×3 visible layout with a denser 6-column × 4-row viewport; remove catalog title, Close button and count/help hints.
- Baseline: PR #72 merged at `ed178ea273ba831410d4f13fe2480c0ed24b4283`; PR CI `50287080328` SUCCESS. Stable release remains v0.9.9 until signed v0.9.10 passes all release checks.
- Scope: catalog presentation only. Preserve installed/hidden/favorite app logic, launch, long-OK actions, focus restore, DPAD grid navigation, Back close and scrolling beyond 24 apps.
- Planned geometry: six columns, 56-unit icons, 100-unit tile height, 12sp labels, catalog-only taller panel without header.
- Version remains 0.9.10 / versionCode 22; do not increment again for this same unreleased delivery.


### 2026-12-18 — Unified app icons and focus ring — IN PROGRESS
- Owner request: app icons in Dock and the full app catalog should share a consistent iOS-like square size and rounded corners. The focused app icon itself must have a clear white outline in dark theme and dark outline in light theme.
- Baseline: PR #73 (catalog 6-column layout and removal of header/close/help chrome) merged at `1a87024841882f404758a53e4f304c065be2455a`; PR CI run `50288726102` SUCCESS. Main CI for merge SHA is pending confirmation.
- Feature branch: `ui/unified-app-icons-focus-ring`.
- Implementation: shared rounded image mask and frame in Dock/catalog; equal icon geometry; theme-aware 2-unit outline on the focused app only. Preserve DPAD, OK, long-OK, launch, scrolling, tooltip and focus restore.
- No weather-window redesign has been implemented yet; it remains a separate approved task. Do not claim it is delivered.
- Validation: source review, unit tests, Android Lint, Debug build and CI required. Debug APK is CI-only; TV physical acceptance only after signed Release OTA and owner confirmation.


### 2026-12-18 — Control Center bounds and shared focus outline — IN PROGRESS
- Owner request: keep every Control Center item inside the panel; use one visual language across Dock, catalog, Control Center and Settings: typography, sizes, spacing, colors and focus treatment.
- Theme rule: light theme / light wallpapers use a dark-gray focused outline; dark theme / dark wallpapers use a light-gray focused outline.
- Implementation: add safe horizontal content insets and clip-safe focus scaling inside Control Center; clamp panel width to available screen width; centralize focus outline color/width in RftvDesignSystem and apply it to app icons, Control Center tiles, Settings navigation and shared interactive surfaces.
- Preserve current panel opening/closing, actions, settings, DPAD graph, focus return and persistence.
- Validation: source tests, Android Lint, Debug build and CI for final PR head. No Debug APK on TV; no physical acceptance until signed Release OTA and owner feedback.


### 2026-12-18 — Simplify Launcher Settings and Appearance — IN PROGRESS
- Owner request: remove the Overview and Diagnostics tabs; remove unrelated unrelated donor appearance presets from Appearance; keep only theme mode, day/night wallpaper selection, per-wallpaper carousel inclusion, carousel interval (1/5/10/30/60 minutes), and Dock size controls inside Appearance. Remove the separate Dock menu entry.
- Implementation: Settings navigation reduced to Appearance, Screensaver, Apps, TV Manager and About. Appearance owns theme selection, day/night wallpaper selection, per-image carousel eligibility, per-theme carousel toggles, the five exact interval choices, and Dock width/height.
- Carousel: store enabled wallpaper indexes independently for day/night; older installs default to all ten enabled. Rotation skips excluded images and never permits disabling the final available wallpaper.
- Preserve existing theme persistence, selected wallpapers, photo caching, launcher actions, DPAD navigation, nested settings return targets and screensaver/TV Manager behavior.
- Validation pending: unit tests, Android Lint, Debug build and CI. Do not install Debug APK on TV; no Release/OTA until full signed-artifact checks.


### 2026-12-18 — Release consolidation preparation — IN PROGRESS
- Owner requested one stable OTA delivery containing all current UI/settings changes.
- PR #75 merged to main as `ea4a90defae21564835df5aa3b779d953688ccb1`. Existing stable `v0.9.10` points to older commit `ed178ea273ba831410d4f13fe2480c0ed24b4283`, so it omits PR #73–#75.
- Main CI run `50293236220`: source tests, wallpaper source validation, Android Lint, signed Release build, 20 wallpaper asset checks, APK identity/SDK/ABI/signature and SHA-256 verification passed; remaining Debug verification steps were still running at journal update.
- Existing stable v0.9.10 already uses versionCode 22. Release publisher correctly skips a build with an already-covered versionCode. Prepare next monotonic version `0.9.11` / versionCode `23` in a dedicated release-prep branch. No signing key changes.
- Next: CI for version-bump PR, merge, Main CI signed artifact gate, verify Publisher creates stable v0.9.11 with all four assets and matching SHA/signature. Only then tell owner OTA is ready. Physical TV acceptance remains pending.


### 2026-12-20 — Weather typography, global scale visibility and TV input picker — RELEASED v0.9.15

- PR #85 merged into main: `3e6f5c77e3a0e35188e2c5c9a9f00a7300d16680`.
- Home weather uses the same `sans-serif-light` typeface as the clock, a restrained shadow, 220 design-unit max width and two-line ellipsis.
- Appearance now starts with the visible global scale control and current percentage. Existing preference key and 90/95/100/105/110% behavior remain unchanged.
- Control Center includes `Источник сигнала` beside `Настройки ТВ`; the same four-row/two-column layout and DPAD focus graph are retained. The source picker enumerates Android TV inputs, uses passthrough/channel URIs with their MIME types, rejects generic ResolverActivity and omits unavailable handlers.
- Unit tests cover candidate validation, duplicate IDs and connected-first sorting. PR CI `50606027486` SUCCESS; Main CI `50606242888` SUCCESS; Publisher `50606539666` SUCCESS.
- Stable Release `v0.9.15`, versionCode 27, published with all four verified assets. APK size 9,695,883 bytes; SHA-256 `d19ea3ab517f875ccfb8081d713943ac2a53310dcf571c94e1367f9387e4eac6`; permanent signing certificate matched; v2 signature valid.
- Physical TV acceptance remains pending OTA installation and owner feedback.


### 2026-12-20 — Независимый source-level аудит и документационная синхронизация

- Проверен актуальный main `23a420d757ee7cac822ea2b9ba81918589f775ea`, PR #85/#86, PR CI, Main CI и Publisher. Stable v0.9.15 остаётся последним Release; physical acceptance pending.
- Проведён статический аудит lifecycle и executor ownership: MainActivity останавливает все пять собственных executor services в `onDestroy`; ScreensaverActivity и DreamService также отменяют задачи и останавливают собственные pools. `ScreensaverDashboardRepository` использует process-wide fixed pool из четырёх потоков без явного shutdown; это может удерживать idle core threads до завершения процесса, но не доказывает утечку. Измерить до оптимизации.
- Сетевые источники используют HTTPS, явные connect/read timeouts, ограничения размера ответов и fallback/cache. Manifest: backup отключён, cleartext traffic запрещён.
- Зафиксированы архитектурные риски: MainActivity — 5,292 строки и совмещает UI/навигацию/каталог/обои/Control Center/TV Manager/OTA; ScreensaverActivity и DreamService имеют повторяющуюся разметку; нет instrumented/UI screenshot/реального DPAD тестового слоя; target-device performance metrics отсутствуют.
- Продуктовые gap'ы: город/провайдеры погоды пока зафиксированы на Челябинске; burn-in clock drift в заставке не реализован (это явно указано в README). Не менять без согласования концепции/объёма.
- Source-level review TV input picker подтверждает безопасное поведение при отсутствии Android TV input handler: входы без резолвящегося ACTION_VIEW обработчика не показываются. Универсального OEM source-switch API нет; физическая проверка отложена.
- Код приложения не изменялся. Обновлены ROADMAP/UI_AUDIT/PROJECT_MEMORY/README/CHANGELOG/DEVICE_TESTING в docs-only PR. Никакого нового APK/Release не создавалось.



### 2026-12-20 — MainActivity and runtime performance audit — SOURCE REVIEW

- База аудита: main `244f5361ca51e553fbeac98f599744fcfe2dbe63` после слияния документационного PR #91. PR #91 CI `50617078313` и Main CI `50619111104` — SUCCESS. Publisher `50619384388` завершился SUCCESS, но шаги публикации Release были штатно skipped: versionCode 27 уже представлен стабильным v0.9.15. Новый Release/OTA не создавался.
- Повторно просмотрен полный MainActivity: 5,133 строки на базовом main, пять отдельных executor'ов (wallpaper, Glass Blur, app icons, network, TV Manager); все пять завершаются в onDestroy. Пулы не объединялись.
- Удалён один подтверждённо неиспользуемый приватный helper `MainActivity.weatherDescription` (15 строк). Вызовов helper не было; экран погоды уже использует `RftvWeatherRepository.weatherDescription`. После удаления в feature branch MainActivity — 5,118 строк. Поведение не меняется.
- Риск UI-задержек от синхронного `loadInstalledApps()` подтверждён и устранён PR #94: PackageManager enumeration, launch intent, labels и icons теперь загружаются в фоне; latest-wins cancellation и сохранение фокуса покрыты JVM tests. Startup latency/jank на устройстве не измерялись.
- Подтверждён риск лишней фоновой работы: один wallpaper executor обслуживает фотообои и миниатюры. Проверки tag/generation не дают показать устаревший результат, но не отменяют уже поставленные задачи `loadPhoto`; после быстрой смены обоев старые задачи могут всё ещё читать/декодировать файлы или завершать загрузку. Это не измеренный дефект скорости. Нужен отдельный per-target cancellable coordinator с тестами владения Bitmap до изменения.
- `loadCatalogIcon()` уже выполняет получение/растеризацию иконок вне UI-потока с LruCache. Weather и TV Manager также используют фоновые executor'ы. Screensaver dashboard запускает четыре независимых источника параллельно; его вызовы из Activity/DreamService идут с фоновых worker'ов. Существующие тайм-ауты и cache/fallback сохранены.
- Runtime-зависимости включают Kadb + чисто JVM SPAKE2 для локального ADB; JUnit используется только тестами. Shizuku API/provider и недостижимый user-service путь удалены в технической ветке 2026-12-22.
- Изменение кода ограничено удалением неиспользуемого helper. UI, фокус/DPAD, навигация, wallpapers, TV Manager, настройки, OTA, версия приложения и signing configuration не менялись. Новых тестов для чистого удаления метода не требовалось; обязательные CI проверки выполняются на PR.
- Ограничения: CI не измеряет startup latency, frame pacing, heap или количество пакетов на реальном ТВ. Нет instrumented/UI/DPAD tests. Физическое тестирование Sber не проводилось.


### 2026-12-20 — MainActivity runtime audit cleanup — MERGED PR #92

- PR #92 merged as `6b13b4cb2d3a8983490e5ab819214cbeb753e3d1`; removed one unused private `MainActivity.weatherDescription` helper (15 lines). No UI or runtime behavior changed.
- PR CI `50619651488` and Main CI `50619937628` SUCCESS: Unit Tests, Android Lint, Debug build/metadata, wallpaper assets, signed Release APK identity/ABI/signature/SHA-256 verification.
- Publisher `50620230891` SUCCESS; Release publication steps skipped because stable v0.9.15/versionCode27 already exists. No new Release or OTA.
- Source-level findings and deferred risks are recorded in section 10 of `docs/UI_AUDIT.md`. Physical TV and performance metrics remain unverified.


### 2026-12-20 — Wallpaper Pipeline — MERGED PR #96

- PR #96 merged в main `bf30ac8afcedbb6e564a95df9049a8628fbc0c15`. Подтверждённый baseline: один последовательный wallpaper executor обслуживал Home-фото, миниатюры и ; старые queued задачи могли продолжать работу после смены выбранного изображения.
- Сохранён один worker и serial execution; executor стал явным `ThreadPoolExecutor(1, 1)`, чтобы удалять отменённые FutureTask из очереди.
- Home photo requests and per-ImageView thumbnails use separate `LatestTaskSlot` на том же executor. Новая задача отменяет старую; HTTP cancellation disconnect'ит активное соединение; workers проверяют interruption и освобождают отменённые Bitmap.
- Добавлен `PendingResourceRegistry`: Bitmap, ожидающие Handler callback, остаются под учётом до передачи UI либо lifecycle drain при `onDestroy`.
- Добавлены 4 JVM-теста: 1 тест cancellation hook в `LatestTaskSlotTest` и 3 теста ownership/drain в `PendingResourceRegistryTest`. PR CI `50627957246`: Unit Tests, Android Lint, Debug build/metadata, all 20 wallpaper assets — SUCCESS.
- Main CI `50628266652` — SUCCESS. Signed Release artifact проверен: `com.rftv.launcher`, versionName `0.9.15`, versionCode `27`, minSdk `24`, targetSdk `28`, compileSdk `35`, v2 signature, постоянный certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`, APK SHA-256 `bae7863232cc971767a38151674eb895bc92964c2dd8cc62031bd44b570ffe89`, размер 9,704,111 bytes. В APK нет native `.so` payload.
- Publisher `50628613460` SUCCESS; публикация Release/OTA пропущена, так как стабильный v0.9.15/versionCode27 уже существует. Внутренний CI APK не является опубликованным Release.
- UI/визуал, состав обоев, offline fallback, Dock, DPAD, настройки, TV Manager, OTA-конфигурация, signing key и зависимости не менялись. Новый executor не добавлялся.
- Не добавлялись Android instrumented tests для реального Handler/BitmapFactory/Activity; нет физического Sber теста и измерений RAM/FPS/latency. Эти проверки остаются отдельным этапом.


## Завершённая задача — Memory & Lifecycle Audit (2026-12-20)

- PR #98 merged в main коммитом `9839d8ec8c15b41e2e878180113bdf1ec355f4cd`; feature branch `fix/memory-lifecycle-audit-v0.9.15`.
- Подтверждён риск владения Home blur Bitmap: при `MainActivity.onDestroy` соответствующие ImageView могли ещё держать drawable-ссылки в момент ручного recycle. Теперь ссылки снимаются до освобождения принадлежащих Activity blur Bitmap.
- В `RftvDreamService` добавлен учёт Bitmap, ожидающих доставки через Handler. При остановке/уничтожении заставки ожидающие ресурсы дренируются; после замены drawable предыдущий Bitmap больше не recycle'ится немедленно, чтобы не инвалидировать последний кадр рендерера.
- Dashboard worker заставки теперь использует application Context и WeakReference для UI callback; generation token не позволяет старому запросу сбросить флаг нового запроса или обновить экран после pause/resume.
- Добавлен `RequestGeneration` и 2 JVM-теста: latest request invalidates previous completion; lifecycle invalidation rejects pending completion. Существующие 3 `PendingResourceRegistryTest` покрывают ownership transfer, teardown drain и duplicate registration.
- PR CI `50630129048`: Unit Tests, Android Lint, Debug Build/metadata, 20 wallpapers — SUCCESS. Main CI `50630412057`: Source tests, Lint, Debug Build/metadata, 20 wallpapers и signed Release verification — SUCCESS.
- Внутренний подписанный APK проверен: `com.rftv.launcher`, v0.9.15/code27, minSdk24/targetSdk28/compileSdk35, ABI armeabi-v7a, v2 signature; certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`; APK SHA-256 `22ac6603eef73d5c803b428c17eb25c3420368c9ffcd5b5d437ff51c5ac90b17`.
- Publisher `50630723902` SUCCESS, публикация Release/OTA штатно skipped, поскольку v0.9.15/versionCode27 уже актуален. Новый Release не создан.
- Не менялись executor count, зависимости, SDK, UI, DPAD, настройки, TV Manager, OTA-конфигурация и постоянный signing key. Нет измерений FPS/RAM/heap/frame pacing и нет Android instrumented/физических тестов.
- Остаточные риски: process-lifetime 4-thread pool dashboard repository и суммарный thread footprint не оптимизировались без профиля на целевом ТВ; реальный Android Handler/BitmapFactory/renderer lifecycle остаётся не подтверждён инструментальными тестами. Физическая приёмка Sber приостановлена владельцем.


## Завершённая задача — Network & Data Pipeline Audit (2026-12-20)

- PR #100 merged в main коммитом `a78b9e050ad301d24adf3e78d4f10993ed36aae8`; feature branch `perf/network-data-pipeline-audit-v0.9.15`.
- Аудит подтвердил две проблемы: параллельные потребители могли одновременно начать погодный refresh до обновления общего 15-минутного SharedPreferences cache; dashboard repository имел отдельные freshness timestamps, но при устаревании одного источника ставил в очередь все четыре (weather, CBR rates, Russia RSS, World RSS).
- Добавлен RequestExecutionGate на ReentrantLock.lockInterruptibly(). Погодный и dashboard repositories сериализуют refresh; ожидающий caller после завершения активного запроса заново читает cache, а отменённый waiter выходит до начала сетевой работы. Executor pools не добавлялись и не объединялись.
- Добавлен DashboardRefreshPolicy: при обычном refresh запрашиваются только отсутствующие/устаревшие источники; принудительный refresh сохраняет прежнее поведение и запрашивает все четыре.
- В weather/dashboard HTTP read добавлены проверки interruption до/после получения response и в цикле чтения. Существующие таймауты, лимит ответа 2 MiB, fallback-провайдеры, 15-минутные TTL и сохранение последнего успешного кэша сохранены. Блокирующий socket read может завершиться по существующему read timeout; немедленный disconnect для этих двух репозиториев не внедрялся.
- Добавлено 6 JVM-тестов: четыре  DashboardRefreshPolicy и два  RequestExecutionGate (повторная проверка cache после конкурентного refresh; отменённый waiter не входит в блок обновления).
- PR CI `50631825331` SUCCESS: Unit Tests, Android Lint, Debug Build/metadata и все 20 wallpaper assets. Main CI `50632137012` SUCCESS: source tests, Lint, Debug metadata/assets и signed Release APK verification. Publisher `50632370893` SUCCESS, публикация skipped, так как v0.9.15/versionCode27 уже актуален.
- Проверенные источники: Open-Meteo → MET Norway → wttr.in для погоды; CBR XML и два RSS feed для заставки; локальные SharedPreferences caches. OTA проверка/скачивание остаётся отдельным user-triggered flow с timeout, size cap, SHA-256 и certificate verification; OTA код не менялся. Wallpaper network cancellation из PR #96 не менялся.
- Не менялись UI, дизайн, частота пользовательского обновления, содержимое данных, настройки, TV Manager, OTA contract, SDK, ABI, dependencies, executor count и release signing. Стабильный Release остаётся v0.9.15/versionCode27; новый Release/OTA не создавался.
- Нет реальных сетевых интеграционных тестов, Android instrumented tests, DNS/offline simulation на устройстве или физической проверки Sber. JVM tests подтверждают policy/gate, но не поведение реальных HttpURLConnection при сетевых сбоях. RAM/latency/network traffic не измерялись.


## Завершённая задача — Full Regression Audit & Release Preparation v0.9.16 (2026-12-20)

- PR #101 documentation-only merged; Main CI `50633021766` and Publisher `50633317781` succeeded. The Publisher correctly skipped publication because v0.9.15/code27 was still current.
- PR #102 merged into main as `aa8bbef389f5c749818068c0e8156397b75d230f`.
- Confirmed lifecycle race in `ScreensaverActivity`: a decoded wallpaper Bitmap could be posted between lifecycle cancellation and Handler callback removal, leaving no explicit owner while the Activity remained paused. Replaced the single pending Bitmap field with `PendingResourceRegistry`, guarded registration/drain/transfer with a shared lock, invalidated stale wallpaper requests on pause/destroy with `RequestGeneration`, and made `alive` volatile for worker visibility. The View receives ownership only after the delivery callback claims the resource.
- Added one concurrent JVM regression test proving delivery and teardown cannot both claim the same pending resource. Existing `RequestGenerationTest` covers invalidation; `PendingResourceRegistryTest` now covers four ownership scenarios.
- PR CI `50633339515` SUCCESS: Unit Tests, Android Lint, Debug Build/metadata and all 20 wallpaper checks. Main CI `50633588403` SUCCESS: Unit Tests, Android Lint, Debug Build/metadata/assets and Signed Release APK verification.
- Signed APK: `com.rftv.launcher`, versionName `0.9.16`, versionCode `28`, minSdk `24`, targetSdk `28`, compileSdk `35`, no native libraries (ABI-independent), APK Signature Scheme v2. APK size `9,707,027` bytes; SHA-256 `0768194402b15fbaa7ded0794887fe596f6b781a9c0b788644c83b77d8feb87b`. Permanent signing certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`.
- Publisher `50633893637` SUCCESS. Stable [v0.9.16](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.16) published (`draft=false`, `prerelease=false`). Release `app-release.apk` digest and size match the signed CI artifact; all four assets (`app-release.apk`, `.sha256`, `apk-metadata.txt`, `signature.txt`) are present and verified.
- Source review also covered Home lifecycle/weather, wallpaper/cache use, Dock/catalog focus restoration, Control Center's 4×2 explicit focus graph, Settings section navigation, screensaver Activity and DreamService, OTA verification/install flow, and TV Manager protected-package/rollback policies. No other source-level defect was selected for change.
- No UI, DPAD behavior, settings, TV Manager operations, wallpaper list/content, network cadence, OTA contract, dependency, SDK, ABI or signing configuration changed. No user data was changed. No Debug APK installed on TV.
- Limitations: no automated screenshot/DPAD/device UI suite, no Android instrumented tests for Activity/Handler/BitmapFactory, no actual offline/DNS/HTTP-failure simulation on device, no heap/frame pacing/network/latency measurements. Physical Sber acceptance remains pending owner installation and feedback.


## Завершённая задача — UI, app management, screensaver and Settings navigation v0.9.17

- PR #104 merged into main `b64074ba325d7f6dffd3ebcdbcb97aac6e3750bb`.
- Dock tile gap reduced from 4 to 2 design units. Removed the redundant backdrop tint and second painted Dock fill; transparent parent shape now only supplies rounded clipping, while one glass child draws the rim/fill. Dock and Home weather/settings resting fill tokens are tested for exact color equality.
- All Apps panel width is 52% of display with a four-column maximum. Hidden Apps is an icon-only grid; click restores an app. Both grids have explicit DPAD focus links.
- Long-press context menus in Dock and All Apps include Android App details. RFTV does not uninstall apps itself; the OS details page provides supported uninstall/cache/storage actions. Installed-app inventory refresh and focus restoration run on return.
- Control Center swaps the Input Source and Launcher Settings positions.
- Settings sidebar now uses larger 40-unit vector icons, 62-unit minimum navigation targets, wider sidebar and larger vertical gaps. Removed the close X, duplicate Appearance title card and bottom OK/Back hint. Applications contains only All Apps and Hidden Apps. About is direct in the right pane and checks the latest stable GitHub Release when opened.
- Settings DPAD traversal is deterministic: sidebar up/down links are explicit; detail-pane movement selects the nearest geometric target; horizontal movement stays within the current row; left at a row boundary returns to the selected sidebar item. Added 3 JVM tests for the focus policy.
- Appearance has two screensaver-source choices (TV/system or RFTV) and RFTV brightness choices TV default/10/50/100%. Both ScreensaverActivity and RftvDreamService apply the saved window brightness. Source mode controls the launcher Activity fallback and avoids starting it when RFTV DreamService is the preferred Android dream.
- Platform limitation: an ordinary launcher cannot silently write protected Android Secure Dream settings or disable an OEM-specific screensaver. Source buttons persist RFTV mode and open Android Dream settings for manual selection. If StarOS does not expose those settings, the user must configure/disable the TV saver in OEM settings. Brightness selection affects RFTV screensaver only; an external TV saver owns its own brightness.
- Added JVM tests for screensaver mode/brightness (4) and numeric release comparison (2), alongside the 3 focus-policy tests. No new permission, dependency, SDK, ABI, native library, signing or TV Manager changes.
- PR CI `50639438492`, Main CI `50639661204`, Publisher `50639964779` all SUCCESS. Main CI verified Unit Tests, Android Lint, Debug Build/metadata, 20 wallpaper assets and signed Release APK.
- Stable [v0.9.17](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.17), `draft=false`, `prerelease=false`. APK `com.rftv.launcher`, versionName `0.9.17`, versionCode `29`, minSdk `24`, targetSdk `28`, compileSdk `35`, no native libraries (ABI-independent), APK Signature Scheme v2; size `9,714,659` bytes; SHA-256 `79c6414701228997789cb4272bfe3d7091da15c6dfb01620f8a53da0f2243028`. Permanent certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` matched. Publisher compared asset digest and size to the signed CI APK; all four assets are present.
- No physical Sber test, screenshot review, remote-control test, Android instrumented screensaver test, offline OEM Dream settings test or RAM/FPS measurement has been performed. These remain user acceptance tasks.


## PR #109 — cleanup candidate

- MainActivity сокращена с 5,821 строк на базовом main до 5,767 строк в feature-ветке после удаления неиспользуемого wallpaper path и связанных внутренних переработок.
- ScreensaverActivity и RftvDreamService используют общий `ScreensaverDashboardView`; обе точки входа и собственные lifecycle/brightness/key handling сохранены.
- Все 20 фотообоев, локальный кэш, ключи настроек, OTA signature/SHA-256 verification и TV Manager safety policies остаются вне изменений.
- PR #109 merged; stable v0.9.19/versionCode31 опубликован и проверен (Main CI `50675561552`, Publisher `50675854459`).


## Выпущено — UI / App Management / Screensaver v0.9.21

PR #111 merged в main commit `38e707e1be5e6b5b901c1d83b874cbbdbb7ca3c7`. PR CI `50733529978`, Main CI `50733902817`, Publisher `50734264466` — SUCCESS. Stable Release v0.9.21/versionCode33 опубликован и проверен.

- Dock long-press: переместить → убрать из избранного → настройки приложения.
- All Apps long-press: добавить/убрать из избранного → скрыть приложение → настройки приложения.
- Settings → Applications: All Apps открывает отдельную широкую таблицу с иконкой, датой установки, размером APK/split APK и системной шестерёнкой; Hidden Apps — icon-only, long-press restore.
- Settings: скрыт дублирующий правый заголовок «Настройки» и первая информационная карточка в Appearance / Applications / TV Manager; «О системе» переименован в «О лаунчере». Внутренняя реализация TV Manager не менялась.
- Detail ScrollView Settings прокручивается за DPAD-фокусом.
- Glass opacity scale единый для светлой и тёмной тем: fill divisor 4 вместо 2, stroke alpha уменьшен; Screensaver scrim прозрачнее.
- Screensaver rates: официальный CBR XML primary, JSON mirror fallback; XML parser учитывает Nominal. News pipeline и карточки показывают до 7 заголовков на регион.
- JVM tests, lint, Debug build/metadata, 20 wallpaper checks, signed Release identity/certificate/SHA-256 and Publisher all passed.
- Не менялись SharedPreferences keys, SDK/ABI, dependencies, OTA verification/signing key, пользовательские данные и TV Manager package operations.
- Следующий gate: владелец устанавливает v0.9.21 через OTA и проверяет физический UI/DPAD/заставку.


## 2026-12-21 — TV Manager traffic-light feature branch

- Feature branch: `feat/tv-manager-traffic-light`, based on stable main `94f30182738b39ab7f632960861d600033b70a03`; PR #15 untouched.
- Added `PackageTrafficLightPolicy`: RED platform protection is absolute; GREEN requires an exact profile plus explicit optionality, high confidence and verified dependencies (or reviewed safe-bloatware evidence plus dependency validation); all other packages remain YELLOW.
- Added JVM policy tests for each RED signal, conflicting GREEN/RED evidence, exact-profile gates, dependency validation, unknown system packages and other-model references.
- Bundled the generated CleanYourTV reference catalogue under `app/src/main/assets/tv_manager/tv_profiles.json` with upstream MIT LICENSE/NOTICE. The importer snapshot contains 552 model records and 1,966 unique package observations; entries are reference-only and never grant GREEN by themselves.
- TV Manager root navigation is extracted to `tvmanager/TvManagerScreen.kt` with three DPAD sections. Manual list adds traffic-light badges, search filters and model-aware YELLOW confirmation; automatic candidates are now filtered through GREEN policy. Disabled packages are split by RFTV ownership; external/system-disabled packages remain read-only. Existing controller snapshot/read-back/rollback and store-integrity gates are retained.
- Added `LocalAdbShellBridge` using Kadb and pure-JVM SPAKE2: Android 11+ Wireless debugging pairing accepts a six-digit code from the remote; the host identity is stored under app-private `filesDir/adb/` and reused for reconnect. Android 7–10 probes only `127.0.0.1:5555` with bounded timeouts and falls back to read-only analysis when the OEM firmware exposes no local endpoint. No ADB executable or native ADB `.so` is bundled.
- The unreachable Shizuku permission/bind path was removed in the 2026-12-22 maintenance branch; Local ADB remains the sole built-in privileged transport. README and TV Manager documentation describe this boundary.
- Wallpaper metadata extracted to `WallpaperCatalog.kt`; Gradle packager reads the new file. Favorite-order null handling and bounded screensaver clock drift fixed.
- Unit tests and Android lint passed on the pre-fix head. The first Debug build exposed a duplicate SPAKE2 class caused by excluding the wrong transitive artifact; the exclusion was corrected to keep only the pure-JVM SPAKE2 module. CI for the final documentation/dependency head is running. Local pairing and package operations have not been physically tested on Sber; first device validation remains read-only.
