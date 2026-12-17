# RFTV Launcher — рабочая дорожная карта и журнал выполнения

Последняя актуализация: 2026-12-17. Источник истины: GitHub, актуальные PR, CI и Releases. Этот верхний блок — единственный актуальный план; всё ниже маркера «Историческая дорожная карта» сохранено как архив и не является текущим статусом.

## Текущее состояние

- Актуальный `main`: `83afd8f31251eb43abb80c829579f2320e95ed86`; PR #66 (UIA-01) merged в этот commit.
- Main CI run `50036340303` на актуальном main: оба job success, включая unit tests, Android Lint, Debug build/metadata, wallpaper checks и Signed Release APK verification.
- Текущая feature-ветка: `feature/uia-04-home-weather-photo-overlay`, создана от указанного main; UIA-04 выполняется.
- Последний стабильный Release: [v0.9.6](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.6), versionCode 18; Release APK и постоянный сертификат сохранены без изменений.
- PR #15 остаётся открытым и не затрагивается. Других открытых PR, кроме #15, нет. Физическая приёмка Sber TV не проводилась.
- Последние изменения: PR #55 — семантическая светлая/тёмная палитра; PR #56 — theme-aware цвета фокуса. Оба слиты.
- Последний стабильный Release: [v0.9.6](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.6), versionCode 18.
- Release APK: 9,809,588 bytes; SHA-256 `b15550f814e381cf9776f0c134afb79691ef85bb909f1a32104350e7dd1ffb78`.
- Постоянный сертификат: SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`. Не заменять и не пересоздавать ключ.
- PR #56 CI: source tests, Android Lint, Debug build и APK metadata/wallpaper checks — success. Signed Release в этом PR не собирался.
- PR #57: `docs: establish visual foundation roadmap and work log`, merge commit `44a9681682016bbae6326f3e6698546764621044`; CI run `50019323037` — source tests, lint, Debug build, APK metadata и 20 wallpaper checks success; signed Release job skipped (документационный PR).
- PR #58: `docs: inventory UI screens and record design audit`, squash merge commit `9e127b02a330aac72fdf81ac9d399304ef464d73`; CI run `50019971596` — source tests, Android Lint, Debug build, metadata и 20 wallpaper checks success; signed Release job skipped (docs-only PR).
- PR #59: `fix(ui): keep theme glyph fill in sync with dynamic tint`, squash merge commit `b04a220cde3671e37914f86506c184bc0b766405`; CI run `50021086845` — source tests, Android Lint, Debug build, metadata и 20 wallpaper checks success; Signed Release job skipped.
- PR #60: `docs: record UIA-02 completion`, squash merge commit `b0a83211b707713e7753fb266131d380d069c5dc`; документационная синхронизация ROADMAP/UI_AUDIT после PR #59.
- PR #61: `fix(ui): make app action dialog theme-aware`, squash merge commit `a07c6e37671472cbd3d5bc0525ac30001ffb23d2`; CI run `50028855355` на HEAD `f57973c20e57f08a5e09ef42308e563aaea8cbb1` — source tests, Android Lint, Debug build, metadata, 20 wallpaper checks и diagnostics upload — success; Signed Release job skipped (ожидаемо для PR).
- PR #62: `docs: enforce mandatory continuation protocol`, squash merge commit `5d9d50f2fda3a55f5d1ac3413429c641b171172f`; CI run `50028088870` — обязательные source/Debug проверки success.
- Main CI run `50028584747` на commit `5d9d50f2fda3a55f5d1ac3413429c641b171172f` — оба job success, включая Signed Release APK verification: подписанный APK собран, проверены 20 wallpaper assets, package/SDK/ABI, подпись и checksum; артефакт загружен в CI. Это проверка артефакта, не публикация GitHub Release.
- Main CI run `50029317125` на commit `a07c6e37671472cbd3d5bc0525ac30001ffb23d2` полностью завершён success: source tests, Android Lint, Debug build/metadata, 20 wallpaper checks и Signed Release APK verification — success.
- Publisher run `50029821595` завершён success; публикация Release пропущена штатно: `versionCode 18` уже покрыт стабильным v0.9.6. Новый Release не создан.
- PR #63: `docs: sync roadmap and UI audit after UIA-03 merge`, squash merge commit `cef4f78f21a33e7a03f6cc40117bcc85d923fe00`; PR CI `50030022320` — success.
- Main CI run `50030429265` на HEAD `cef4f78f21a33e7a03f6cc40117bcc85d923fe00` — оба job полностью success. Source/Debug: unit tests, Android Lint, Debug build, metadata и 20 wallpaper checks success; diagnostics upload skipped штатно. Signed Release APK: build, 20 wallpaper assets, package/SDK/ABI, certificate/signature, checksum и internal artifact upload success.
- Publisher run `50030951841` — success; artifact/version verification success, публикация Release пропущена штатно, так как текущий stable v0.9.6 уже использует `versionCode 18`. Последний stable Release остаётся v0.9.6; повторной публикации не было.
- PR #64: `docs: sync roadmap after PR #63 and main CI`, squash merge commit `c56ea0c80ff322f4292ab7b0a01c2dcc60647f4b`; PR CI `50031584541` — Source/Debug checks success (unit tests, lint, Debug build, metadata, 20 wallpaper checks); Signed Release job skipped штатно для docs-only PR.
- Main CI run `50032528197` на HEAD `c56ea0c80ff322f4292ab7b0a01c2dcc60647f4b` — оба job success. Source/Debug: unit tests, Android Lint, Debug build, metadata и 20 wallpaper checks success; diagnostics upload skipped штатно. Signed Release APK verification: build, 20 wallpaper assets, package/SDK/ABI, persistent certificate/signature, checksum и CI artifact upload success. GitHub Release не публиковался; stable v0.9.6/versionCode 18 остаётся актуальным.
- PR #65: `docs: sync roadmap after PR #64 and main CI`, squash merge commit `508eefae00b08952b677a4f0c303d1a36e417da5`; PR CI `50033970043` — Source/Debug checks success (unit tests, Android Lint, Debug build, metadata и 20 wallpaper checks); Signed Release job skipped штатно для docs-only PR.
- Main CI run `50034358757` на HEAD `508eefae00b08952b677a4f0c303d1a36e417da5` — оба job success. Source/Debug: unit tests, Android Lint, Debug build, metadata и 20 wallpaper checks success. Signed Release APK verification: постоянные signing secrets, build, 20 wallpaper assets, package/SDK/ABI, certificate/signature, checksum и artifact upload — success. Stable v0.9.6/versionCode 18; Release не публиковался.
- UIA-01 выполняется в PR #66 (`feature/uia-01-dock-tooltip-theme`), базовый main `508eefae00b08952b677a4f0c303d1a36e417da5`; implementation commit `4daa5402a8154aeb538102f1e2fe2796bc69d0a6`. Добавлены semantic light/dark tooltip tokens, theme-aware Drawable и передача активной темы из MainActivity; DPAD/focus/visibility/positioning не менялись. Добавлен `DockTooltipThemeTest` с compositing и WCAG contrast assertion > 4.5. PR CI run `50035434978` на итоговом HEAD `82d09d5b64ac1a669fd25801678130bd90023f71` полностью завершён success: unit tests, Android Lint, Debug build, metadata, 20 wallpaper checks и diagnostics upload. Signed Release job skipped штатно для PR; физическая приёмка не проводилась.
- Физическая приёмка на Sber SDX-50U4123B не подтверждена. Исходный код и CI не заменяют тест на ТВ.
- Подтверждённый кодом UX: Control Center скрывает Dock через `GONE`, сохраняет/восстанавливает его видимость и возвращает фокус; Home содержит фото-сцену, крупные часы, погоду и Dock. Это пока source-level verification, не физическая приёмка.

## Цель текущего цикла

Сначала закончить визуальный каркас и привести все существующие экраны к единой дизайн-системе RFTV/tvOS Liquid Glass. Новые пользовательские функции и разделы не добавлять. После визуальной стабилизации переходить к отдельным функциональным блокам. Стабильность, DPAD и производительность обязательны на каждом этапе.

## План работ — актуальная очередь

Статусы: `TODO` — не начато; `IN PROGRESS` — выполняется; `BLOCKED` — нужен внешний ввод/физический тест; `DONE` — завершено и проверено. Статус DONE требует указания доказательства (PR/CI/тест), а не только чтения кода.

### Этап 0. Базовая фиксация и аудит — IN PROGRESS

PR #58–#66 merged. UIA-01 завершена: PR #66 squash-merged в `83afd8f31251eb43abb80c829579f2320e95ed86`; PR CI `50035906058` success, main CI `50036340303` оба job success, включая Signed Release APK verification. UIA-02 завершён (PR #59, CI `50021086845`), UIA-03 реализован и слит через PR #61 (CI `50028855355`). Stable v0.9.6/versionCode 18 остаётся актуальным. UIA-04 выполняется в `feature/uia-04-home-weather-photo-overlay`; отдельные изменения пользовательских функций не добавляются.

1. [x] Сверить main, последние PR, CI и стабильный Release.
2. [x] Проверить актуальную реализацию Control Center/Dock: скрытие Dock, сохранение видимости, возврат фокуса, Back и границы DPAD.
3. [x] Проверить базовую композицию Home и структуру Dock на уровне исходников.
4. [x] Составить карту экранов/компонентов и точек входа — `docs/UI_AUDIT.md`.
5. [x] Провести первичную инвентаризацию дизайн-токенов и найти конкретные hard-coded исключения — `docs/UI_AUDIT.md`.
6. [ ] Проверить каждую поверхность в light/dark theme и состояния default/focused/pressed/disabled (поэкрано, не завершено).
7. [x] Зафиксировать подтверждённые визуальные несоответствия с файлами/символами и приоритетом — `docs/UI_AUDIT.md`.

**Выход этапа:** карта экранов, список проверяемых дефектов и последовательность небольших PR. Не делать косметические изменения наугад.

### Этап 1. Визуальный каркас — ПЕРВЫЙ ПРИОРИТЕТ

Порядок аудита и доводки существующих экранов:

1. [ ] Home: баланс фотографии/слоёв/часов/даты/погоды; читаемость на разных фото; отсутствие лишних карточек и конфликтов слоёв.
2. [ ] Dock: единая стеклянная капсула, масштаб и подписи иконок с дистанции ТВ, focus ring/scale, длинный список, обрезка и скролл.
3. [ ] Control Center: правая геометрия, безопасные отступы, визуальный вес, внутренний скролл, полное отсутствие Dock под панелью, фокус/Back.
4. [ ] Settings: единые navigation/content surfaces, ширина sidebar, заголовки, карточки, формы, вложенные экраны и восстановление фокуса.
5. [ ] App Catalog: сетка/плитки, фон и blur, категории/пустые состояния, читаемость, focus/scroll/Back.
6. [ ] Weather/forecast и screensaver: привести существующие окна к общей визуальной системе без добавления новых возможностей.
7. [ ] TV Manager и Diagnostics: только визуальное выравнивание уже существующего функционала; функциональное расширение заморожено.
8. [ ] Dialogs, pickers, tooltips и все вторичные окна: единые радиусы, отступы, типографика, контраст и DPAD.

Для каждого экрана: описать дефект → исправить на feature-ветке → добавить/обновить unit/UI checks, если возможно → Android Lint → Debug build → CI → PR → merge после зелёных обязательных checks.

**Критерий завершения:** единая визуальная система на всех существующих экранах, корректные состояния обеих тем, отсутствие focus traps/обрезаний/случайного Dock-underlay, автоматические проверки зелёные. Физическая визуальная приёмка всё равно отдельна.

### Этап 2. Проверка визуального результата на ТВ — BLOCKED

1. [ ] Дождаться подготовленного стабильного подписанного Release; Debug APK на ТВ не ставить.
2. [ ] Пользователь обновляет Sber ТВ только через штатный OTA.
3. [ ] Проверить Home, дневные/ночные фото, часы/дату/погоду, Dock, каталог, Control Center, Settings, Back и полный DPAD.
4. [ ] Зафиксировать фото/видео экрана и конкретные замечания (геометрия, контраст, размер, скорость, фокус).
5. [ ] Внести калибровки по реальным наблюдениям; не выдавать source-level review за экранный результат.

**Критерий завершения:** пользователь подтвердил прохождение физического чек-листа. Не выполнять reset, очистку данных или системные изменения.

### Этап 3. Стабилизация и производительность существующего UI

1. [ ] Проверить повторные загрузки фото, кэш и обновление часов без перерисовки изображений.
2. [ ] Проверить жизненный цикл bitmap/blur, отмену фоновых задач и отсутствие утечек.
3. [ ] Проверить холодный/повторный запуск, открытие/закрытие overlay, длинные сессии и нехватку памяти.
4. [ ] Проверить офлайн и сетевые ошибки, fallback и отсутствие фиктивных данных.
5. [ ] Собирать реальные метрики на целевом ТВ только после физического теста; не подменять измерения оценками.

### Этап 4. Функциональная надёжность существующих разделов

Переходить после визуального каркаса. Не добавлять новых концепций без отдельного согласования.

1. [ ] Dock/каталог: обновление при install/uninstall/update, сохранение порядка/избранного/скрытых приложений, корректный запуск.
2. [ ] DPAD: начальный фокус, все направления, OK/Enter, Back, возврат в исходный элемент, отсутствие тупиков на OEM-пультах.
3. [ ] Settings: сохранение настроек, корректные переходы и восстановление вложенного фокуса.
4. [ ] Wallpaper/theme: день/ночь/авто/ручной режим, карусель, кэш, offline и fallback.
5. [ ] Screensaver: текущие режимы запуска/таймер/выход любой кнопкой, DreamService только если прошивка реально поддерживает.
6. [ ] OTA: latest stable only, version/changelog, SHA-256, package/versionCode/ABI/certificate, штатный installer, отказ/ошибки и сохранность настроек.

### Этап 5. TV Manager — заморожен для расширения

Сохранять существующее. Возвращаться к функциональной доработке только после этапов 1–4 либо при исправлении критической ошибки безопасности. Запрещены удаление пакетов и автоматическое отключение системных компонентов. Любые будущие действия должны быть обратимы, с записью исходного состояния, проверкой зависимостей, предпросмотром, журналом и rollback.

### Этап 6. Release и OTA

- Увеличивать versionCode для каждого Release.
- Использовать только постоянный signing key и сверять сертификат с установленной версией.
- До публикации проверять package, versionName/versionCode, min/target SDK, ABI, размер, SHA-256, сертификат и идентичность APK/asset.
- Отдельно фиксировать исходники/тесты, CI, signed Release verification и физическую приёмку.
- Владелец проекта заранее разрешил самостоятельно публиковать стабильные Release без дополнительного подтверждения, если технический руководитель считает сборку готовой.
- Решение о публикации принимает технический руководитель по фактической готовности; разрешение не означает автоматическую публикацию каждого CI-артефакта.
- Не публиковать Release при провале любого обязательного шага. До публикации проверить package, versionName/versionCode, min/target SDK, ABI, размер, SHA-256, постоянный сертификат и идентичность APK/asset. Увеличить versionCode; не заменять signing key.
- Успешная Signed Release verification в CI сама по себе не означает публикацию Release и не подтверждает физическую приёмку на ТВ.

## Рабочий протокол между сессиями — ОБЯЗАТЕЛЕН

Этот протокол предотвращает потерю контекста между чатами. `ROADMAP.md` — обязательная точка входа и главный источник очереди работ; память чата и старые промпты не заменяют актуальную проверку репозитория.

### Обязательный старт каждой сессии / продолжения
1. Первым делом открыть и полностью прочитать актуальный верхний блок `ROADMAP.md`, включая текущий статус, очередь, рабочий протокол и последние записи журнала.
2. Если задача затрагивает UI — прочитать актуальный `docs/UI_AUDIT.md`. Прочитать и другие профильные документы, указанные в соответствующем пункте ROADMAP.
3. Проверить GitHub: HEAD `main`, текущую feature-ветку, открытые PR, их base/head SHA и diff, статусы и результаты обязательных CI jobs, последние стабильные Releases. Проверить фактическое состояние инструментами; не считать сведения из предыдущего чата актуальными.
4. Сопоставить фактическое состояние GitHub с ROADMAP. Если обнаружено расхождение — сначала исправить/зафиксировать документацию отдельной feature-веткой и PR, затем продолжать работу.
5. Определить ровно следующий незавершённый пункт актуальной очереди. Не перепрыгивать через BLOCKED/IN PROGRESS, обязательные проверки, согласования и незакрытые PR.

### Обязательный рабочий цикл
6. Работать в feature-ветке. Не редактировать `main` напрямую без необходимости.
7. Один PR — один логически цельный блок. Сначала доказать дефект, затем исправить, покрыть тестами, выполнить lint/build/CI и проверить итоговый diff.
8. Не переходить к следующему пункту, пока текущий блок не достигнет определённой контрольной точки. Если есть незавершённый CI/PR/проверка — продолжать именно его.
9. После каждого завершённого действия обновлять ROADMAP: статус, изменения, ветка, commit SHA, PR, CI run и следующий шаг. Не отмечать DONE без проверяемого доказательства.
10. Разделять source-level проверки, CI, signed Release verification и физическую проверку ТВ. Не заявлять неподтверждённое.

### ЖЁСТКОЕ ПРАВИЛО ЗАВЕРШЕНИЯ КАЖДОГО ОТВЕТА
11. Каждый пользовательский ответ по проекту RFTV, включая промежуточный ответ при остановке/ожидании CI, ОБЯЗАН заканчиваться отдельным разделом **«Промпт для продолжения»** с готовым к копированию промптом. Это не опционально и не зависит от того, просил ли пользователь напомнить.
12. Промпт должен начинаться с команды: «Продолжи RFTV Launcher. Сначала прочитай актуальный ROADMAP.md целиком и выполни обязательный стартовый протокол из него. Для UI-задач также прочитай docs/UI_AUDIT.md».
13. В промпте обязательно указывать репозиторий, подтверждённые текущие ветку/PR/HEAD/CI, конкретную незавершённую задачу, что уже сделано, что запрещено повторять, условия продолжения и действующие ограничения проекта. Не запрещать Release без причины: публикация стабильного Release заранее разрешена владельцем, но допустима только после полного gate-проверочного цикла. Не заявлять физическую приёмку без подтверждения владельца.
14. Промпт должен ставить одну следующую задачу и сохранять контрольную точку. Если текущая задача не завершена, прямо запретить начинать следующую.
15. Нельзя писать «всё завершено» или заканчивать ответ без промпта-продолжения. Перед отправкой ответа выполнить финальную самопроверку: «Есть ли в конце готовый следующий промпт?» Если нет — дополнить ответ.
16. Если следующий шаг зависит от внешнего события (например, CI), промпт должен инструктировать повторно проверить событие по GitHub и продолжить только при выполнении условий; не выдавать ожидание за результат.



## Журнал выполнения

### 2026-12-17 — UIA-01: Dock tooltip semantic theme variant — DONE
- PR #66 merged через squash; merge commit / актуальный main: `83afd8f31251eb43abb80c829579f2320e95ed86`.
- PR CI `50035906058` и main CI `50036340303` — success; main CI включает Signed Release APK verification. Stable v0.9.6/versionCode 18 не менялся.
- Реализованы semantic light/dark tooltip tokens, theme-aware drawable и передача активной темы из MainActivity. Unit test проверяет mapping и WCAG AA contrast после alpha compositing. DPAD/focus/visibility/positioning не изменялись.
- Физическая проверка ТВ не проводилась.

### 2026-12-17 — UIA-04: Home Weather Pill semantic photo-overlay tokens — IN PROGRESS
- Владелец отдельно подтвердил реализацию. Feature branch `feature/uia-04-home-weather-photo-overlay` создана от main `83afd8f31251eb43abb80c829579f2320e95ed86`.
- Исходный дефект подтверждён в Home: inline resting fill `0x7A171B22`, focused fill `0xC8FFFFFF`, жёстко заданные белый/тёмный text/icon colors в focus listener.
- Цель: semantic light/dark photo-overlay tokens для resting/focused состояний; оставить pill полупрозрачным, проверить contrast после compositing на чёрном/белом backdrop, не менять обработку OK/DPAD/focus/геометрию.
- UIA-05/06 не начинать. PR #15 не изменять.
- Создана ветка `feature/uia-01-dock-tooltip-theme` от main `508eefae00b08952b677a4f0c303d1a36e417da5`; PR #66 открыт: https://github.com/gonscharovd/rftv-launcher/pull/66.
- Implementation commit `4daa5402a8154aeb538102f1e2fe2796bc69d0a6`: semantic tokens для light/dark fill/stroke/text в `RftvDesignSystem`; `DockTooltipDrawable` принимает тему; `MainActivity` передаёт актуальные цвета при создании/показе tooltip.
- DPAD, focus, visibility, tooltip geometry и anchor positioning не изменялись.
- `DockTooltipThemeTest` проверяет mapping токенов и contrast ratio после alpha compositing на black/white backdrop; вычисленный минимум для выбранных палитр: dark 13.20:1, light 13.52:1. Unit test/Android Lint/Debug build/wallpaper/metadata checks ещё ожидают CI.
- Первые CI runs `50035258661` (push) и `50035276877` (PR) были запущены на implementation commit; документация синхронизируется в этом же PR, отдельный docs-only PR не создаётся.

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

Historical roadmap and release notes follow. Treat dated status snapshots below as history, not as current repository state.

# RFTV Launcher — Product Roadmap

## Owner-approved direction — 2026-11-10

The primary product is a lightweight, premium-feeling Android TV launcher for a range of Android TV devices. The Sber SDX-50U4123B / StarOS 1.103.91 / Android 9 / API 28 / MT9632 / ARMv7 / approximately 1.4 GB RAM is the main physical acceptance target, not the only supported device.

### Product requirements

- Home: large iOS-style clock embedded between a full-screen photo background and a separate transparent foreground cut-out that overlaps the clock. Start with 3–5 layered scenes, not a 20-photo flat library.
- Weather beside the clock. City and provider sources must be configurable.
- Dock: favourites plus All Apps. All Apps opens a grid over a full-screen blurred background.
- Gear opens Control Center over a full-screen blurred background.
- Settings: tvOS-style sidebar and right content area, with nested focus position restored on return.
- Screensaver: clock/date, weather, CBR currency rates, Russia/world news; slow clock drift to reduce burn-in; launch manually from Control Center and through Android DreamService where firmware supports it; remote key dismisses it where key events are delivered.
- TV Manager remains in the repository but is lower priority and frozen for feature development while launcher work proceeds.

### Agreed implementation order

1. Measure current behavior on the target TV: memory, frame pacing, cold launch, overlay open time and blur cost. Distinguish measured values from estimates. No physical measurements are currently recorded.
2. Full-screen blur for All Apps and Control Center.
3. Layered photographic scenes and clock-between-layers composition.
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
- **Физическая приёмка:** НЕ ПРОВЕДЕНА. Никакие DPAD/OEM/blur/performance/DreamService/Shizuku/OTA-install сценарии на физическом ТВ не отмечаются пройденными без подтверждения владельца.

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
- ручной и автоматический запуск заставки, таймер, выход любой кнопкой, DreamService на данной прошивке;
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
- расширять автоматические тесты для критических сценариев.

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
- **Пульт и фокус:** отдельные pressable-компоненты, контролируемая обработка DPAD/OK/Back, проверка повторных событий и удержания кнопок; изучать как UX/тестовые сценарии, не копировать Compose-код.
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
