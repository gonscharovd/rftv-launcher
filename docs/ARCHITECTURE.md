# RFTV Launcher — архитектура

**Срез кода:** main 257e96c345738dc3a43732485f62315e0794f842 (2026-12-22; документационный merge, runtime-код не менялся).
**Package / namespace:** com.rftv.launcher
**Build:** Kotlin 2.0.21, Android Views, Gradle 8.9, AGP 8.7.3, JDK 17, compileSdk 35, minSdk 24, targetSdk 28.

## Структура

Один Android application module: :app. UI построен на Android Views, не Jetpack Compose.

### Главный экран и оболочка

- MainActivity.kt — HOME/LEANBACK entry point, Home, Dock, каталог, overlays, Control Center, Settings, weather and OTA entry points. Файл около 6,518 строк; в нём сосредоточено много UI/поведения.
- RftvDesignSystem.kt — семантические цветовые/размерные токены, surfaces, focus и motion helpers.
- RftvControlIconView.kt, RftvWeatherIconView.kt, DockTooltipDrawable.kt — переиспользуемые элементы визуального слоя.
- AppCatalogLoader.kt, AppCatalogPolicy.kt, CatalogReturnPolicy.kt — инвентаризация, правила каталога и возврат фокуса.
- SettingsNavigationSpec.kt, SettingsFocusNavigationPolicy.kt — модель навигации и DPAD focus policy.

### Обои и backdrop

- WallpaperCatalog.kt — каталог источников фотографий.
- WallpaperImageUrls.kt — ключи/пути/варианты URL и локальные asset mappings.
- WallpaperCarouselPolicy.kt — выбор и карусель.
- GlassBackdrop.kt, LatestRequestTask.kt, LatestTaskSlot.kt, PendingResourceRegistry.kt, RequestGeneration.kt — асинхронный backdrop pipeline, отмена устаревших задач и ownership ресурсов.
- 20 фотографий валидируются/упаковываются в build pipeline и доступны из локального кэша; runtime не должен зависеть от доступности Unsplash для первого отображения.

### Screensaver

- ScreensaverActivity.kt — ручной вход.
- RftvDreamService.kt — Android DreamService entry point.
- ScreensaverDashboardView.kt — общая dashboard-компоновка.
- ScreensaverDashboardRepository.kt — weather/rates/news data.
- ScreensaverSession.kt, ScreensaverDismissPolicy.kt, ScreensaverDisplayPolicy.kt — session, remote dismissal и display policy.

### TV Manager

- tvmanager/TvManagerScreen.kt — пользовательский entry/navigation.
- TvManagerPackageController.kt — preview, policy gates, package operations, verification and rollback.
- PackageAnalysisPolicy.kt, PackageTrafficLightPolicy.kt, PackageOperationPolicy.kt, TvManagerDynamicProtectionPolicy.kt — анализ, RED/YELLOW/GREEN, операция и защита.
- TvManagerProfiles.kt, TvManagerReferenceIndex.kt, CleanYourTvReferenceDatabase.kt — профили и reference-only donor catalogue.
- TvManagerOperationStore.kt, TvManagerStoreIntegrityPolicy.kt — snapshots, journal и integrity checks.
- LocalAdbShellBridge.java — embedded pure JVM ADB host bridge; AIDL contract в app/src/main/aidl.
- TvManagerShellService.kt — Binder shell service.
- TvManagerShizukuBridge.kt — legacy Shizuku transport; код подключения присутствует в MainActivity, но отдельная фактическая точка пользовательского выбора/активации требует аудита. Нельзя объявлять Shizuku неиспользуемым только по пометке legacy.

### OTA и вспомогательные политики

- ReleaseVersionPolicy.kt — release version comparison/policy.
- OtaInstallReceiver.kt — install result/receiver handling.
- DashboardRefreshPolicy.kt, AdbAccessDiagnostics.kt, OverlayDiagnosticsStore.kt, TvInputSourcePolicy.kt — изолированные политики/данные.

## TV Manager transport

- Android 11+: код реализует Wireless debugging pairing через 6-значный код, mDNS discovery и сохранение identity в app-private filesDir/adb.
- Android 7–10: bounded probe только 127.0.0.1:5555; доступность зависит от OEM firmware.
- Bridge проверяет фактический shell UID через id -u; допустимы только 0 или 2000.
- Не предоставляет произвольный shell UI, uninstall или data wipe.
- Shizuku API/provider зависимости и legacy bridge остаются в Gradle/Manifest/коде. Они не являются обязательным базовым путём Launcher. В MainActivity есть listener, ServiceConnection и bind-функция; реальная достижимость вызова bind/requestPermission требует проверки. Не удалять до завершения call-site/data-flow аудита и подтверждения, что уникальная Shizuku-совместимость не нужна.
- Наличие реализации и unit tests не подтверждает, что локальный ADB endpoint доступен на конкретной прошивке.

## Dependencies and ABI

В Gradle присутствуют:
- Shizuku API/provider (legacy optional compatibility).
- Kadb 1.2.1 и pure-JVM SPAKE2 implementation для встроенного ADB.
- JUnit 4.13.2 для JVM tests.

В проекте нет нативных ADB .so; CI проверяет отсутствие native libraries в APK. Release v0.9.27 ABI-independent. Не менять зависимость/исключения без проверки итогового APK.

## Build and verification

- Android CI запускает JVM tests, Android Lint, Debug build/metadata checks, wallpaper asset validation и Release build/signature/metadata checks в соответствующих событиях.
- Publisher запускается после успешного Main CI и публикует только проверенный signed artifact с увеличенным versionCode и постоянным сертификатом.
- В репозитории нет Android instrumentation/screenshot/full DPAD traversal test suite.
- Успешный CI не заменяет физическую проверку на Sber TV.

## Ограничения сопровождения

MainActivity.kt крупный и содержит несколько пользовательских областей. Не переписывать его целиком. Извлекать компоненты только при доказанной пользе, сохранять существующие preference keys и покрывать новые policy/logic unit tests.
