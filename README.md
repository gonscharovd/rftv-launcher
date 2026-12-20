# RFTV Launcher

**Current stable release: [0.9.18](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.18) · versionCode 30 · 9,722,591 bytes.** Signed APK SHA-256: `26658dc41f4589bbe15f669438cf5a59d1028c3264f3b721a49a312a57227f35`. Release signing certificate SHA-256: `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`. Physical acceptance on the target Sber TV is pending; see [DEVICE_TESTING.md](DEVICE_TESTING.md). Portable context: [docs/PROJECT_MEMORY.md](docs/PROJECT_MEMORY.md).

A lightweight Android TV launcher with a tvOS-inspired Liquid Glass visual direction.

## Owner-approved product target — 2026-11-10

The primary product is a lightweight, attractive launcher for a broad range of Android TV devices. The Sber SDX-50U4123B (Android 9/API 28, MT9632, ARMv7, approximately 1.4 GB RAM) remains the main physical test target, not the only supported device.

The intended Home composition is now shipped in v0.9.6: five layered photographic scenes place the large glass clock **between a background image and a transparent foreground cut-out**. The existing 20-photo day/night wallpaper catalogue remains available as a separate mode.

Weather belongs beside the clock. The city and provider configuration must be changeable; neither is to remain permanently hard-coded. The Dock contains favourites and an All Apps entry. All Apps opens a compact half-screen app grid over the blurred Home backdrop. The gear opens Control Center over a full-screen blurred backdrop. Settings use tvOS-style left navigation and a right content pane, preserving focus when entering and leaving nested screens.

The screensaver is available from Control Center and, where supported by firmware, as Android DreamService. It shows clock/date, weather, CBR currency rates and Russia/world news. Burn-in clock drift is a desired requirement but is not implemented yet. Only Back or Home dismisses the manual and RFTV DreamService screensaver; other remote keys do not dismiss it.

TV Manager is retained as an existing, lower-priority subsystem. Do not expand it while the primary launcher work is in progress. Its future safety requirements are documented in [TV_MANAGER.md](TV_MANAGER.md).

## Implemented features (stable v0.9.18)

- Native Kotlin Android Views (no Compose and no third-party UI dependencies).
- Home screen with five layered photographic scenes, a glass clock/date composited between background and transparent foreground layers, compact weather status pill, five-day forecast overlay and Control Center entry point.
- Single-row Liquid Glass Dock with compact 68-unit tiles, reduced spacing, persistent app labels, larger aspect-correct icons, a clear outline focus, truncation tooltip for long names, favorite apps and All Apps entry; the right edge traps DPAD focus instead of jumping to Settings.
- Dock and catalog refresh automatically after app installation, removal or replacement, without restarting the launcher; focus and favorite ordering are preserved.
- 10 real daytime and 10 real nighttime landscape photographs from Unsplash remain bundled for first-run/offline display, alongside five layered scenes with 14 pinned donor image assets.
- Separate day/night wallpaper selection and carousel modes, with a configurable 1–60 minute interval.
- Wallpaper photographs are validated and packaged at build time, then restored into app-private cache; TV runtime access to Unsplash is not required.
- Responsive right-side Liquid Glass Control Center with adaptive width, larger TV-readable labels, vector icons, grouped Wi-Fi/Bluetooth, theme, RAM, screensaver, launcher settings and a runtime-discovered TV input source picker; it stays clear of the Dock.
- Shared launcher scale control (90/95/100/105/110%) is persisted and applies to Home, Settings and both screensaver paths; Dock width remains adaptive.
- Existing RFTV TV Manager code provides package inventory/analysis and Shizuku-backed reversible package operations. Further TV Manager development is deferred behind the launcher priorities; physical Shizuku validation has not been performed.
- Remote-control focus states and large TV-friendly controls, including larger vector-icon Settings navigation targets and a responsive Settings sidebar.
- Home clock uses the shared `sans-serif-light` typeface and restrained photo-safe text treatment; layered scenes retain their dedicated glass textures.
- Glass panels reveal more of the blurred wallpaper through translucent surfaces and restrained backdrop saturation.
- All Apps uses a responsive four-column maximum icon grid in a 52%-width panel over the blurred Home snapshot; Hidden Apps is an icon-only restore grid. Control Center also blurs the full-screen snapshot while remaining a right-side panel.
- Overlay diagnostics are retained as an in-memory ring buffer for internal performance review (last 10 All Apps/Control Center openings, capture/blur/open timings, bitmap sizes and heap deltas); this is not a separate user-facing Settings tab and is not written to disk.
- Manual screensaver and Android DreamService use the active Home wallpaper with a blurred backdrop, a smaller clock beside a current-month calendar, weather, CBR currency rates and separate Russia/World headline columns. Headlines are interleaved from multiple RSS sources, refreshed on open and every 15 minutes. Only Back/Home dismisses the RFTV screensaver. Burn-in prevention by slow clock movement is not implemented.
- Long-pressing a Dock/catalog app opens Android application details, where the OS exposes uninstall/cache/storage actions. RFTV does not directly uninstall apps; installed-app inventory and focus refresh on return.
- Settings uses larger vector navigation icons, outline-only focus with theme-readable text, distinct selected fills, vertical/horizontal DPAD viewport scrolling, one-step Back navigation and Home-to-launcher behavior. It has no close X/bottom key hints, two Applications entries (All Apps/Hidden Apps), and direct System/OTA content with stable-release checking on entry.
- Appearance offers TV/System or RFTV screensaver source and RFTV window brightness (TV default/10/50/100%). Android Dream selection/disable remains subject to OEM settings permissions; external TV screensaver brightness is controlled by firmware.

## Target device

Primary test target:
- Sber SDX-50U4123B / Salute TV (StarOS)
- Android 9 (API 28), firmware 1.103.91-b32273
- MediaTek MT9632, ARMv7 (armeabi-v7a)
- Approximately 1.36 GB RAM

Build configuration:
- Minimum Android: API 24
- Target Android: API 28
- Compile SDK: 35
- JDK: 17
- Android Gradle Plugin: 8.7.3
- Kotlin: 2.0.21

## Build

Open the project in Android Studio with JDK 17 and Android SDK platform 35, or use Gradle 8.9:

```bash
gradle --no-daemon assembleDebug
```

Debug APK: app/build/outputs/apk/debug/app-debug.apk

Stable Release APKs are published through [GitHub Releases](https://github.com/gonscharovd/rftv-launcher/releases). Stable v0.9.18 uses versionCode 30. Its signed APK is 9,722,591 bytes with SHA-256 `26658dc41f4589bbe15f669438cf5a59d1028c3264f3b721a49a312a57227f35`. Use the in-app OTA updater for upgrades; it verifies SHA-256, package identity, increasing versionCode, ARMv7 compatibility when native libraries are present, and the installed signing certificate before opening Android's installer.

GitHub Actions builds pushes to main and feature/** branches and pull requests targeting main.

## Important prototype limitations

- The manual screensaver and Android DreamService use the shared Open-Meteo → MET Norway → wttr.in weather fallback for Chelyabinsk, Bank of Russia USD/EUR rates (JSON with official XML fallback), and multiple headline feeds: Google News plus RIA Novosti/TASS for Russia, Google News plus BBC Russian/DW for world. The city and feeds are currently hard-coded in the shipped build; configurable location/provider selection remains future work. Both manual ScreensaverActivity and DreamService use the same clock/calendar, weather/rates and two-column Russia/World headline layout.
- All 20 wallpaper photos are bundled in the APK and restored to private storage. First-run display and carousel selection do not require Unsplash to be reachable from the TV.
- Liquid Glass surfaces use layered translucent fills, highlights, strokes and a blurred backdrop. Android 9 uses an asynchronously generated, downsampled snapshot blur; newer Android versions may use native blur APIs with a compatible fallback. The effect is evaluated on the target TV rather than disabled by assumption.
- Brightness, Wi-Fi and Bluetooth entries open Android settings. Direct toggles depend on StarOS permissions and firmware APIs and are not claimed to work universally.
- RAM is informational. Android controls background process lifecycle; this app does not force-stop arbitrary apps or claim to free RAM by killing protected processes.
- Theme selection, global launcher scale, favourites, per-app ordering and hidden-app state are persisted. Dock width is adaptive; separate Dock dimension controls were removed. Per-app icon sizing and a full appearance editor are not implemented.
- The screensaver must be selected by the user in Android/StarOS Settings > Display > Screen saver if the firmware exposes DreamService. Some TV firmware builds remove this system feature; this must be verified on the physical Sber TV.
- Device installation, launcher replacement behaviour, remote navigation and performance still require testing on the physical Sber TV.

## Cleaner safety

The general cleaner does not silently remove packages or clear another app's private cache. It lists non-system apps and opens Android's native uninstall confirmation.

TV Manager has a separate reversible package-management flow through Shizuku. The owner must install/start Shizuku, authorize RFTV, and confirm each manual package change. Every change stores and verifies the original PackageManager enabled state before execution; the result is read back and rollback is attempted on failure. Only RFTV-owned snapshots can be restored. Protected HOME/System UI/Settings/installer/network/media/remote/OEM/SoC packages remain locked. No package uninstall, data clearing or arbitrary shell console is provided.

Automatic cleanup requires a complete exact profile (manufacturer, model, board/hardware, device/product, Android API, build fingerprint and ABI) plus explicitly verified optional packages, high confidence and checked dependencies. Imported CleanYourTV profiles are reference-only and do not match the primary Sber SDX-50U4123B / Android 9 / MT9632 target. Automatic cleanup is therefore unavailable on that device until its own firmware and package inventory are validated.

The Shizuku bridge and cleanup flow have passed automated CI checks, but have not yet been tested on the physical Sber TV. First device validation should be read-only: Shizuku connection/UID, package inventory and package details. See [TV_MANAGER.md](TV_MANAGER.md), [TV_MANAGER_BRIDGE.md](TV_MANAGER_BRIDGE.md) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Wallpaper credits

All 20 photographs are linked to their original Unsplash photo pages and used under the Unsplash License. The app downloads optimized 1920×1080 JPEG derivatives from Unsplash's image CDN. See [WALLPAPER_CREDITS.md](WALLPAPER_CREDITS.md) for photographer attribution and original photo links.


## Visual shell implementation — historical v0.9.6 baseline

The approved visual/UX implementation and follow-up polish were merged in PRs [#43](https://github.com/gonscharovd/rftv-launcher/pull/43), [#46](https://github.com/gonscharovd/rftv-launcher/pull/46), [#47](https://github.com/gonscharovd/rftv-launcher/pull/47), [#48](https://github.com/gonscharovd/rftv-launcher/pull/48), [#49](https://github.com/gonscharovd/rftv-launcher/pull/49) and [#50](https://github.com/gonscharovd/rftv-launcher/pull/50), then published as [stable Release v0.9.6](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.6).

- Five layered Home scenes, glass clock rendering, Auto day/night scene selection, manual scene selection and the existing 20-photo wallpaper mode.
- Shared Liquid Glass design tokens/materials, two-column Control Center, Settings parent focus/scroll restoration and consistent Dock/overlay surfaces.
- All seven existing AlertDialogs use one dark glass theme; secondary panels and Settings use lightweight reveal transitions.
- Donor scene assets are pinned to upstream tvOS Launcher commit `463fa6c2a9b7322c4407f1d00db935ef09d20f4f`; Apache-2.0 LICENSE/NOTICE and attribution are included.
- Existing Dock, catalog, TV Manager, screensaver and OTA behavior are preserved.

**Automated verification:** main Android CI #49994780577 and Publisher #49995207573 succeeded. The published APK asset digest matches the verified CI APK SHA-256 `b15550f814e381cf9776f0c134afb79691ef85bb909f1a32104350e7dd1ffb78`; size 9,809,588 bytes. The permanent certificate SHA-256 is `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`. It contains 20 wallpapers, 14 layered scene images and no native libraries.

Physical acceptance on Sber SDX-50U4123B remains pending. Install only through the in-app OTA updater or the stable Release; never install a Debug APK on the TV.
