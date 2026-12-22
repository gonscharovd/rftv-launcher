# RFTV Launcher — находки и кандидаты на оптимизацию

> **Historical snapshot / plan.** This file is retained as dated audit evidence and is not the current project state. Use [docs/PROJECT_STATE.md](../PROJECT_STATE.md) for the live baseline and [docs/ROADMAP.md](../ROADMAP.md) for active work. Revalidate any branch, version, status or candidate against current GitHub before acting.


База: main `94f30182738b39ab7f632960861d600033b70a03`.  
Статус: аудит/классификация; удаление кода выполняется только после доказательства безопасности.

## P0 — важные исправления и интеграционные риски

### P0.1 — PR #117: локальный ADB reconnect и проверка UID

**Наблюдение до исправления:** `LocalAdbShellBridge.connectPaired()` существовал, но UI его не вызывал. На Android 11+ экран каждый раз показывал ввод нового кода, хотя RSA identity сохранялась в `filesDir/adb`. Кроме того, Binder сообщал UID 2000 константой после проверки только echo-команды.

**Исправление в PR #117:** добавлена проверка наличия сохранённой identity, повторное подключение без нового кода, выполнение `id -u` и принятие только UID 0/2000. UID передаётся в контроллер по фактическому результату. Добавлены unit tests для парсера UID. UI callback защищён от завершённой Activity; executor останавливается перед отключением моста.

**Проверка:** PR #117 merged squash; финальный PR CI и Main CI прошли. Release v0.9.24 опубликован. Физическое pairing на Android 11+ не подтверждено. На Android 9 ожидается только legacy loopback TCP/5555 при условии, что OEM уже предоставляет такой endpoint; иначе остаётся read-only анализ.

### P0.2 — безопасность TV Manager

Сохранять текущие ограничения:
- анализ PackageManager read-only;
- никаких автоматических package mutations без точного профиля и подтверждённых кандидатов;
- snapshot до операции, read-back после операции, журнал и rollback;
- системные/OEM/SoC/network/input/TV input компоненты защищены;
- неизвестные зависимости не трактовать как безопасные;
- Android 9 не считать совместимым с Android 11/13 donor profiles.

PR #117 прошёл автоматические проверки, но не считается физически проверенным. Его traffic-light, bridge и package-operation flow должны оставаться непроверенными на реальном ТВ до подтверждения пользователя. После аудита добавлены reconnect по сохранённой identity, проверка фактического UID и тесты; PR #117 merged; Main CI `50785581553` и Publisher `50786102811` — SUCCESS.

### P0.3 — потеря двух Sber reference profiles при загрузке новой базы

**Наблюдение:** в PR #117 добавлен `tv_profiles.json` (schema v2, 552 профиля), но загрузчик выбирал либо новый файл, либо старый `cleanyourtv-reference.json` (schema v1). В новой базе отсутствуют профили `sber-at30a6` и `sber-pb766`, поэтому после появления v2 они переставали загружаться.

**Исправление в PR #117:** загрузчик теперь читает оба каталога, поддерживает schema v1/v2 и объединяет профили по ID, сохраняя curated Sber records. Добавлен unit test на сохранение двух Sber profiles и дедупликацию. Все записи остаются reference-only; donor data не получает GREEN и не разрешает отключение пакетов.

## P1 — подтверждённые архитектурные и build проблемы

### P1.1 — wallpaper source coupling

На main Gradle task и Python validator парсят URL из `MainActivity.kt`. Это связывает сборку с UI-классом и ломается при косметическом рефакторинге.

PR #117 уже переносит метаданные 20 фото в `WallpaperCatalog.kt`; Gradle и validator переключены на этот файл. Это правильное направление. `WallpaperImageUrls.kt` при этом не дублирует каталог: он отвечает за thumbnail/cache key/asset paths.

### P1.2 — двойная загрузка 20 фотографий в CI

Android CI скачивает 20 URL в `check_wallpaper_urls.py`, проверяет полный decode через Pillow, а затем Gradle `packageWallpapers` скачивает те же 20 URL ещё раз для APK. Удалять полную проверку нельзя: она проверяет декодирование и размеры. Исправлено в PR #117: Gradle сначала скачивает и упаковывает изображения, затем Python запускается с `--assets-dir` и проверяет те же локальные файлы полным Pillow decode. Прямая network validation сохранена для ручного запуска без аргумента. Таким образом, CI больше не скачивает 20 фото дважды. Финальный PR CI, Main CI и Publisher прошли; Release v0.9.24 опубликован и проверен.

### P1.3 — повторный поиск в TV Manager reference catalogue

В `TvManagerPackageController.preview()` до исправления каждый установленный пакет проходил полный `referenceProfiles.filter { profile.packages.any ... }` по 552+ профилям. При построении списка пакетов это повторялось для каждого приложения.

Исправлено в PR #117: добавлен lazy package-to-profile index и set точных reference package names. Результат и порядок reference profiles сохраняются; добавлены unit tests для lookup и deduplication. Это переносит построение индекса в один проход и убирает повторный полный обход каталога для каждой строки.

### P1.4 — повторные PackageManager-запросы при анализе пакетов

До исправления getters `dynamicProtectedPackages` и `tvInputServicePackages` выполняли запросы PackageManager при каждом обращении. Один `preview()` повторно обращался к ним несколько раз, а списки пакетов вызывают preview для множества приложений.

Исправлено в PR #117: добавлен единый lazy `ProtectionSnapshot`, который получает динамически защищённые пакеты и TV Input services один раз на inventory scan. Snapshot обновляется перед новым сканированием, деталями пакета и ручной операцией; автоматическая операция использует один snapshot на batch. Это сокращает повторные PackageManager queries без постоянного кэширования между сканированиями.

### P1.5 — MainActivity монолит

6,347 строк и смешанные обязанности усложняют сопровождение. Это не доказательство мёртвого кода. Не делать массовый split. Приоритетные кандидаты для постепенного extraction:
1. TV Manager UI (примерно участок 4,500–5,700 строк на baseline) — политики/controller/store уже отдельные, но большая часть экранов ещё в Activity.
2. OTA flow — только после фиксации публичного контракта/SharedPreferences и тестов.
3. Home/Dock/Control Center — после карты callbacks/focus ownership.
4. Glass backdrop/blur — уже частично отделён; сначала найти фактические границы и не дублировать существующие task slots.

Каждый extraction — отдельный небольшой commit с сохранением поведения.

## P2 — кандидаты, требующие аккуратной проверки

### P2.1 — возможные дубли task helpers

`LatestRequestTask` и `LatestTaskSlot` похожи по названию, но имеют разные контракты: первый управляет latest-result generation/callback, второй — владением ресурсом и освобождением отменённой queued-задачи. Не объединять без доказательства эквивалентности.

`RequestGeneration` и `RequestExecutionGate` также решают разные задачи: stale completion invalidation и interruptible serialization. Сохранить.

### P2.2 — два screensaver entry point

`ScreensaverActivity` и `RftvDreamService` имеют пересекающийся dashboard rendering, но это разные Android entry points: ручной и системный DreamService. Они используют общие `ScreensaverDashboardView`/repository и `ScreensaverSession`. Не удалять один путь как «дубликат».

### P2.3 — ресурсы

На main только шесть resource files. Быстрая проверка связей показывает:
- `rftv_banner.xml` используется в Manifest;
- dialog drawables/colors/styles связаны через `RftvDialogThemePolicy` и XML;
- `rftv_dream.xml` — metadata системной заставки.

Оснований для удаления этих ресурсов нет.

### P2.4 — Gradle wrapper

Gradle wrapper в репозитории отсутствует; CI явно ставит Gradle 8.9. Это не runtime-дефект. Добавление wrapper может улучшить воспроизводимость локальной сборки, но потребует отдельного решения и проверки бинарного wrapper JAR; в текущей уборке не обязательно.

### P2.5 — R8/minify

Оставить выключенным. Reflection используется в ADB bridge; есть Shizuku/AIDL и OEM-specific paths. Не включать ради уменьшения APK без отдельной матрицы тестов.

## P3 — документация

- Синхронизировать stale SHA в `ROADMAP.md` и `docs/UI_AUDIT.md` с итоговым main после merge.
- [x] Согласовать TV_MANAGER.md/TV_MANAGER_BRIDGE.md с фактическим bridge после merge PR #117; проверить unsupported Device Owner/External ADB как future-only.
- Проверить release/version claims в README/CHANGELOG только после создания Release.
- Не помечать TV Manager или Android 11+ pairing как физически протестированные.

## 7. Ветки

На момент инвентаризации: 123 ветки. Сравнение каждой ветки с main выявило следующие ветки с `ahead_by = 0` и без открытого PR — их head уже является предком main, поэтому они технически безопасны для удаления:

- `docs/record-v0.9.14-release`
- `docs/record-v0.9.15-release`
- `docs/release-v0.9.13-status`
- `feat/system-settings-weather-home-launcher`
- `feature/iteration-1-security-grid-blur`
- `feature/iteration-2-overlay-dock-settings`
- `feature/iteration-3-settings-dock-replica`
- `feature/iteration-4-catalog-focus-glass`
- `feature/launcher-release-hardening`
- `feature/liquid-glass-home`
- `feature/0.8.0-release-audit-docs`
- `feature/0.9.0-tvos-visual-wallpaper-weather`
- `stabilization/v0.9.23-polish`
- `ui/weather-input-visual-audit-v0.9.15`

Остальные проверенные ветки в основном имеют уникальные commits (ahead_by > 0) и diverged history. Их нельзя удалять только по возрасту или названию. PR #15 оставить открытым и не трогать. PR #117, #118 и #120 merged; их ветки технически безопасны к удалению, как и merged revert branch #119.

Инструмент GitHub, доступный в этой сессии, не предоставляет операцию удаления branch ref. Поэтому эти 14 веток классифицированы как safe-to-delete, но не удалены. Не создавать обходной workflow с широкими правами только ради удаления веток.

## 8. Что не удалять

- Shizuku API/provider: остаётся fallback transport для поддерживаемых конфигураций.
- `TvManagerShellService` и `LocalAdbShellBridge`: два разных transport implementations с общим AIDL контрактом.
- `WallpaperImageUrls` и `WallpaperCatalog`: разные ответственности.
- `LatestRequestTask` и `LatestTaskSlot`: разные cancellation/resource ownership contracts.
- `ScreensaverActivity` и `RftvDreamService`: ручной и системный entry points.
- Существующие resource XML и styles: связи подтверждены.


## 9. Итог Release v0.9.24

- PR #117 merged squash в main `d4308014743148d45eb4a421bc9fa29bd3dcba39`.
- Main CI `50785581553` и Publisher `50786102811` — SUCCESS.
- Stable Release `v0.9.24`, versionCode `36`, APK `12,311,034` bytes, SHA-256 `9592b4be3872b1853c7b003b975c18a21cdae966697dcffe45636f191b19a0d5`.
- Сертификат совпадает с постоянным Release key; APK Signature Scheme v2 verified; native libraries отсутствуют.
- Физическое тестирование на Sber не выполнялось.

## 10. Финальная классификация веток

К 14 исходным safe-to-delete branches добавились 4 merged branches:
- `feat/tv-manager-traffic-light` (PR #117);
- `docs/repository-optimization-plan` (PR #118);
- `revert/restore-main-after-audit-doc-commit` (PR #119);
- `chore/repository-optimization-v0.9.24` (PR #120).

Все 18 refs технически безопасны к удалению, поскольку их изменения уже находятся в main. GitHub connector в этой сессии не предоставляет branch-delete operation; refs не удалялись. PR #15 и ветки с уникальными commits сохранены.
