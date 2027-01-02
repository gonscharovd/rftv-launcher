# RFTV Launcher — архитектура

**Срез на 02.01.2027:** stable v0.9.87/99, main `b005e5e983b3afcbfe1edc290a89a0372347046d`. [Актуальные проверки](CURRENT_STATUS.md). Архитектурное описание ниже основано на срезе 29.12.2026; Android Views и локальный ADB сохранены.
**Package / namespace:** com.rftv.launcher
**Build:** Kotlin 2.0.21, Android Views, Gradle 8.9, AGP 8.7.3, JDK 17, compileSdk 35, minSdk 24, targetSdk 28.

## Структура

Один Android application module: :app. UI построен на Android Views, не Jetpack Compose.

### Главный экран и оболочка

- MainActivity.kt — HOME/LEANBACK entry point, Home, Dock, каталог, overlays, Control Center, Settings, weather and OTA entry points. Файл 8 287 строк в указанном срезе; в нём сосредоточено много UI/поведения.
- RftvDesignSystem.kt — семантические цветовые/размерные токены, surfaces, focus и motion helpers.
- RftvControlIconView.kt, RftvWeatherIconView.kt, DockTooltipDrawable.kt — переиспользуемые элементы визуального слоя.
- AppCatalogLoader.kt, AppCatalogPolicy.kt, CatalogReturnPolicy.kt — инвентаризация, правила каталога и возврат фокуса.
- SettingsNavigationSpec.kt, SettingsFocusNavigationPolicy.kt — модель навигации и DPAD focus policy.

- HomeCompatibility.kt, HomeCompatibilityPolicy.kt, HomeCompatibilityService.kt — одна добровольная точечная совместимость Home, отдельные состояния разрешения/подключения/цели и остановка при повторном переходе. Не глобальный перехват; штатные пакеты не изменяются.

### Обои и backdrop

- WallpaperCatalog.kt — каталог источников фотографий.
- WallpaperImageUrls.kt — ключи/пути/варианты URL и локальные asset mappings.
- WallpaperCarouselPolicy.kt — выбор и карусель.
- GlassBackdrop.kt, LatestRequestTask.kt, LatestTaskSlot.kt, PendingResourceRegistry.kt, RequestGeneration.kt — асинхронный backdrop pipeline, отмена устаревших задач и ownership ресурсов.
- 20 фотографий валидируются/упаковываются в build pipeline и доступны из локального кэша; runtime не должен зависеть от доступности Unsplash для первого отображения. Build-time source URL markers хранятся вне assets; при изменении URL старый JPEG больше не переиспользуется.

### Screensaver

- ScreensaverActivity.kt — ручной вход.
- RftvDreamService.kt — Android DreamService entry point.
- ScreensaverDashboardView.kt — общая dashboard-компоновка.
- ScreensaverDashboardRepository.kt — weather/rates/news data.
- ScreensaverSession.kt, ScreensaverDismissPolicy.kt, ScreensaverDisplayPolicy.kt — session, remote dismissal и display policy.

### TV Manager

- tvmanager/TvManagerScreen.kt — пользовательский entry/navigation.
- TvManagerPackageController.kt — preview, policy gates, package operations, verification and rollback.
- PackageAnalysisPolicy.kt, PackageTrafficLightPolicy.kt, PackageOperationPolicy.kt — анализ, RED/YELLOW/GREEN, операция и защита. Фактические динамические роли и неполные данные проверяет TvManagerPackageController; старый TvManagerDynamicProtectionPolicy используется только в отдельном модульном тесте.
- TvManagerProfiles.kt, TvManagerReferenceIndex.kt, CleanYourTvReferenceDatabase.kt, ManualPackageEvidence.kt — точный профиль для автоочистки и отдельные наблюдения для ручной проверки.
- TvManagerOperationStore.kt, TvManagerStoreIntegrityPolicy.kt — snapshots, journal и integrity checks.
- LocalAdbShellBridge.java — embedded pure JVM ADB host bridge; AIDL contract в app/src/main/aidl.
- AIDL contract ITvManagerShellService — ограниченный Binder API, который реализует LocalAdbShellBridge; контракт сохранён, поскольку Local ADB использует его напрямую.
- Shizuku user-service путь удалён после call-graph аудита: в MainActivity не было достижимого вызова requestPermission; listener ожидал callback, который приложение само не инициировало. TvManagerShellService и TvManagerShizukuBridge не имели другого runtime-потребителя.

### OTA и вспомогательные политики

- ReleaseVersionPolicy.kt — release version comparison/policy.
- OtaInstallReceiver.kt — install result/receiver handling.
- DashboardRefreshPolicy.kt, OverlayDiagnosticsStore.kt, TvInputSourcePolicy.kt — изолированные политики/данные.

## TV Manager transport

- Android 11+: код реализует Wireless debugging pairing через 6-значный код, mDNS discovery и сохранение identity в app-private filesDir/adb.
- Android 7–10: проверка TCP 5555 только на loopback и собственных IPv4-адресах ТВ; доступность зависит от OEM firmware.
- Bridge проверяет фактический shell UID через id -u; допустимы только 0 или 2000.
- Не предоставляет произвольный shell UI, uninstall или data wipe.
- Shizuku API/provider dependencies, Manifest provider, bridge, permission listener и user-service удалены в технической ветке 2026-12-22: полный call-site аудит показал, что requestPermission нигде не вызывался, а bind был достижим только из callback этого запроса. Local ADB и его AIDL контракт не затронуты.
- Наличие реализации и unit tests не подтверждает, что локальный ADB endpoint доступен на конкретной прошивке.

## Dependencies and ABI

В Gradle присутствуют:
- Kadb 1.2.1 и pure-JVM SPAKE2 implementation для встроенного ADB.
- JUnit 4.13.2 для JVM tests.

В проекте нет нативных ADB .so; CI проверяет отсутствие native libraries в APK. Release v0.9.28 прошёл signed artifact verification; CI проверяет отсутствие неожиданных native payload/ABI и подпись. Не менять зависимость/исключения без проверки итогового APK.

## Build and verification

- Android CI запускает JVM tests, Android Lint, Debug build/metadata checks, wallpaper asset validation и Release build/signature/metadata checks в соответствующих событиях.
- Publisher запускается после успешного Main CI и публикует только проверенный signed artifact с увеличенным versionCode и постоянным сертификатом.
- Android instrumentation: полный remote-input набор на Android 9/API28, целевые TV Manager/ADB тесты на Android 11/API30; отдельные официальные ТВ-образы API24, API28 720p и API34. Тесты проверяют реальную навигацию пультом, границы UI, фокус, действия по тестовым инвентарям, но не заменяют физическую проверку каждого OEM.
- Успешный CI не заменяет физическую проверку на Sber TV.

## Ограничения сопровождения

MainActivity.kt крупный и содержит несколько пользовательских областей. Не переписывать его целиком. Извлекать компоненты только при доказанной пользе, сохранять существующие preference keys и покрывать новые policy/logic unit tests.
