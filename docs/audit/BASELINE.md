# RFTV Launcher — исходная точка технического аудита

Дата проверки: 2026-12-21  
Базовая ветка: `main`  
Базовый commit: `94f30182738b39ab7f632960861d600033b70a03`  
План работ: PR #118 (`docs/repository-optimization-plan`), merged 2026-12-21 (squash).

## 1. Состояние GitHub

- Открытые PR на момент исходной инвентаризации: #15, #117, #118. PR #118 впоследствии merged; PR #119 использован для безопасного отката двух audit-файлов, случайно попавших в default branch.
- PR #15 — `docs/project-memory-system`; не изменять.
- PR #117 — `feat/tv-manager-traffic-light`; после доработок 34 изменённых файла и 121 коммит в истории ветки, не влит. При интеграции предпочесть squash, чтобы не добавлять длинную несвязанную историю в main. Проверять diff и CI; при интеграции предпочесть squash, чтобы не добавлять длинную несвязанную историю в main.
- PR #118 — документационный план оптимизации; merged в main. Текущий main после merge плана и безопасного revert: `375b76b3c17606f73d496e25260349a8b11c86e2`.
- Последний стабильный Release: `v0.9.23`, не draft/prerelease.
- Release APK: 8,043,559 байт; SHA-256 предыдущей проверки: `08c7051c10afa4503bc2b88a24b7965fc498c306faa8b325d5634185ac65c77d`.
- Main Android CI на baseline SHA: run `50749022335`, success. Успешны Source tests/Debug verification и Signed Release APK verification. CI проверил unit tests, lint, Debug и подписанный Release APK.

## 2. Инвентаризация

На baseline SHA найдено 111 отслеживаемых файлов:

| Область | Количество |
|---|---:|
| Kotlin production source | 44 |
| Kotlin JVM unit tests | 35 |
| Android instrumentation tests | 0 |
| Android resource files | 6 |
| GitHub Actions workflows | 2 |

В репозитории не обнаружены `gradlew`, `gradlew.bat` или `gradle/wrapper/gradle-wrapper.properties`. CI устанавливает Gradle 8.9 через `gradle/actions/setup-gradle@v4`.

Основные версии сборки на main:
- Kotlin Gradle plugin 2.0.21.
- Android Gradle Plugin 8.7.3.
- Gradle в CI 8.9.
- JDK 17.
- minSdk 24, targetSdk 28, compileSdk 35.
- applicationId `com.rftv.launcher`.
- R8/minify не включать без отдельной проверки reflection, Shizuku/AIDL и OEM.

## 3. Крупные архитектурные узлы

`MainActivity.kt` на baseline:
- 6,347 строк;
- 350,127 байт;
- 180 объявлений методов, включая callbacks/overrides и локальные методы.

Основные зоны ответственности:
- lifecycle, навигация, DPAD и focus;
- загрузка приложений, Dock и каталог;
- Home, погода и Control Center;
- заставка/системные настройки;
- OTA;
- настройки и выбор обоев;
- TV Manager;
- glass backdrop/blur и общие UI helpers.

Статический поиск не обнаружил private-методов MainActivity, у которых есть только объявление и нет других текстовых ссылок в этом файле. Это не доказывает отсутствие мёртвых классов в проекте, но не даёт основания массово удалять методы Activity.

## 4. Сборка и релизный процесс

- `app/build.gradle.kts` содержит custom task `packageWallpapers`.
- На main task ищет 20 URL регулярным выражением прямо в `MainActivity.kt`. Это хрупкая связь Gradle с экраном.
- `scripts/check_wallpaper_urls.py` также читает список обоев из `MainActivity.kt`.
- Android CI сначала скачивает и полностью проверяет 20 фото Python-скриптом, затем Gradle task скачивает те же фото повторно для APK. Это подтверждённое дублирование сетевой работы.
- CI проверяет 20 упакованных фотографий и legal notices.
- Signed Release job работает только на main; publisher получает именно артефакт этого CI run и проверяет SHA-256, metadata и закреплённый сертификат.
- Постоянный Release signing key не изменять и не пересоздавать.

## 5. Документация

- `ROADMAP.md` и `docs/UI_AUDIT.md` содержат устаревший SHA main: `1e45c7d1cb028d31c9d580ce9107383864930a5a`.
- `TV_MANAGER.md` и `TV_MANAGER_BRIDGE.md` на main описывают старую Shizuku-centric модель. PR #117 содержит актуализацию под локальный ADB; до его интеграции main-документы остаются устаревшими относительно предлагаемой реализации.
- README/DEVICE_TESTING/CHANGELOG нужно сверять с фактически выпущенным Release, а не с открытыми PR.

## 6. Ограничения этого baseline

Это зафиксированная исходная точка по GitHub tree, ключевым исходникам, Gradle, Manifest, тестам, workflows, открытым PR и Release. Физическое устройство не проверялось. Отсутствие Android instrumentation tests означает, что фокус/DPAD, OEM API и реальные package operations требуют отдельной проверки на ТВ.

Никакие runtime-файлы main этим документом не изменялись.
