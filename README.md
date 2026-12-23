# RFTV Launcher

**Current stable release: [v0.9.30](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.30) · versionCode 42 · 12,300,502 bytes.** [Download signed APK](https://github.com/gonscharovd/rftv-launcher/releases/download/v0.9.30/app-release.apk). SHA-256: `15bd8e712283a19cf00c181c7d14371c1f477ea3a5ca356052262ad6111e0729`. Permanent Release certificate SHA-256: `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`. [Main Android CI](https://github.com/gonscharovd/rftv-launcher/actions/runs/51271571008) and [Publisher](https://github.com/gonscharovd/rftv-launcher/actions/runs/51272344957) succeeded; independently verified published APK, tag source, size, SHA-256 and embedded certificate. Physical acceptance on Sber remains pending owner OTA testing; see [DEVICE_TESTING.md](DEVICE_TESTING.md) and [docs/PROJECT_STATE.md](docs/PROJECT_STATE.md).

A lightweight Android TV launcher with a tvOS-inspired Liquid Glass visual direction.

## Owner-approved product target — 2026-11-10

The primary product is a lightweight, attractive launcher for a broad range of Android TV devices. The Sber SDX-50U4123B (Android 9/API 28, MT9632, ARMv7, approximately 1.4 GB RAM) remains the main physical test target, not the only supported device.

The Home screen uses a full-screen photograph from the 20-image day/night wallpaper catalogue, with the clock/date and weather controls placed directly over the selected photo.

Weather belongs beside the clock. The city and provider configuration must be changeable; neither is to remain permanently hard-coded. The Dock contains favourites and an All Apps entry. All Apps opens a compact half-screen app grid over the blurred Home backdrop. The gear opens Control Center over a full-screen blurred backdrop. Settings use tvOS-style left navigation and a right content pane, preserving focus when entering and leaving nested screens. The System section supports manual weather-city search, user-initiated one-shot geolocation and HOME launcher discovery through PackageManager with selection delegated to Android/StarOS.

The screensaver is available from Control Center and, where supported by firmware, as Android DreamService. It shows clock/date, weather, CBR currency rates and Russia/world news. The screensaver clock slowly shifts within a small safe area to reduce static-pixel burn-in. Any ordinary remote key (DPAD, OK/Enter, Back/Home and other buttons) dismisses the manual and RFTV DreamService screensaver. Volume keys dismiss it and are still delegated to Android; Power/Sleep/Wakeup remain system-owned.

TV Manager uses the built-in local ADB client for reversible package operations, with fail-closed snapshots and journal integrity. Android 11+ supports Wireless debugging pairing in RFTV; the app-private identity is reused on reconnect and the actual shell UID is verified. Android 7–10 checks TCP 5555 on loopback and IPv4 addresses assigned to the TV. If unavailable, package changes stay locked while package analysis and the traffic light remain available. The unreachable Shizuku transport was removed; Local ADB is the only built-in privileged provider. See [TV_MANAGER.md](TV_MANAGER.md).

The 0.9.31/43 candidate adds visible local ADB progress and failure guidance under Manager settings → Получить доступ. The full manual inventory keeps protected and unknown packages visible with locked switches and a separate Info action. The first device check remains read-only.

## Implemented features (current source; see Release for publication status)

- Native Kotlin Android Views (no Compose and no third-party UI dependencies).
- Home screen with full-screen photographic wallpaper, clock/date, compact weather status pill, five-day forecast overlay and Control Center entry point.
- Single-row Liquid Glass Dock with compact 68-unit tiles, reduced spacing, persistent app labels, larger aspect-correct icons, a clear outline focus, truncation tooltip for long names, favorite apps and All Apps entry; the right edge traps DPAD focus instead of jumping to Settings.
- Dock and catalog refresh automatically after app installation, removal or replacement, without restarting the launcher; focus and favorite ordering are preserved.
- 10 real daytime and 10 real nighttime landscape photographs from Unsplash remain bundled for first-run/offline display.
- Separate day/night wallpaper selection and carousel modes, with a configurable 1–60 minute interval.
- Appearance wallpaper picker presents two horizontal Light/Dark photo rows with independently checked carousel memberships. OK adds/removes the focused photo without immediately changing the displayed wallpaper. At least one photo stays enabled; one is fixed, several rotate at the selected interval.
- Wallpaper photographs are validated and packaged at build time, then restored into app-private cache; TV runtime access to Unsplash is not required.
- Responsive right-side Liquid Glass Control Center with adaptive width, larger TV-readable labels, vector icons, grouped Wi-Fi/Bluetooth, theme, RAM, screensaver, launcher settings and a runtime-discovered TV input source picker; it stays clear of the Dock.
- Shared launcher scale control (90/95/100/105/110%) is persisted and applies to Home, Settings and both screensaver paths; Dock width remains adaptive.
- RFTV TV Manager has four user-facing sections: TV data, Manager settings, Automatic cleanup and Manual cleanup. Manager settings contains Local ADB diagnostics and verified restoration. Automatic cleanup requires an exact verified firmware profile. Without one, Manual cleanup may propose corroborated YELLOW entries with a separate warning, verified access and local safety checks. Bulk restore is limited to verified RFTV snapshots; packages disabled before RFTV are never re-enabled automatically. The embedded pure Kotlin/JVM ADB client has no native `.so`; Android 11+ Wireless debugging identity is stored in app-private `filesDir/adb` and reused on reconnect; Android 7–10 depends on OEM local ADB availability.
- Remote-control focus states and large TV-friendly controls, including larger vector-icon Settings navigation targets and a responsive Settings sidebar.
- Home clock uses the shared `sans-serif-light` typeface and restrained photo-safe text treatment in the upper-left safe area.
- Glass panels reveal more of the blurred wallpaper through translucent surfaces and restrained backdrop saturation.
- All Apps uses a responsive four-column maximum icon grid in a 52%-width panel over the blurred Home snapshot; Hidden Apps is an icon-only restore grid. Control Center also blurs the full-screen snapshot while remaining a right-side panel.
- Overlay diagnostics are retained as an in-memory ring buffer for internal performance review (last 10 All Apps/Control Center openings, capture/blur/open timings, bitmap sizes and heap deltas); this is not a separate user-facing Settings tab and is not written to disk.
- Control Center RAM refresh no longer forces garbage collection and restores focus to the RAM tile after refresh.
- Manual and system RFTV screensavers dismiss on ordinary remote input; volume keys are delegated to Android, while Power/Sleep/Wakeup remain system-owned.
- TV Manager blocks manual changes to LOW-confidence/unknown packages and blocks package mutations/restoration whenever snapshot or journal integrity cannot be verified.
- Manual screensaver and Android DreamService use the active Home wallpaper with a blurred backdrop, a smaller clock beside a current-month calendar, weather, CBR currency rates and one unified six-headline News panel. Russia/World feeds are interleaved from multiple RSS sources, refreshed on open and every 15 minutes. Any ordinary remote key dismisses the RFTV screensaver; volume keys are still delegated to Android and Power/Sleep/Wakeup remain system-owned. The screensaver clock uses a slow, bounded drift within its card to reduce burn-in.
- Dock long-press opens Move / Remove from favourites / App settings. All Apps long-press opens Add/remove favourite / Hide / App settings. Settings → Applications has a separate installed-app table (icon, first-install date, APK size, system settings gear) and an icon-only Hidden Apps list restored by long-press. APK size excludes private app data/cache.
- Settings uses larger vector navigation icons, outline-only focus with theme-readable text, distinct selected fills, vertical/horizontal DPAD viewport scrolling, one-step Back navigation and Home-to-launcher behavior. It has no close X/bottom key hints, two Applications entries (All Apps/Hidden Apps), and direct About/OTA content with stable-release checking on entry.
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

Stable Release APKs are published through [GitHub Releases](https://github.com/gonscharovd/rftv-launcher/releases). Current stable v0.9.30 uses versionCode 42. Its signed APK is 12,300,502 bytes with SHA-256 `15bd8e712283a19cf00c181c7d14371c1f477ea3a5ca356052262ad6111e0729`. The permanent signing certificate SHA-256 is `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`. Use the in-app OTA updater for upgrades; it verifies SHA-256, package identity, increasing versionCode, ABI compatibility and the installed signing certificate before opening Android's installer. Full metadata and prior releases are recorded in [RELEASE_HISTORY.md](docs/RELEASE_HISTORY.md).

GitHub Actions builds pushes to main and pull requests targeting main.

## Important prototype limitations

- The stable v0.9.30 build uses the shared Open-Meteo → MET Norway → wttr.in weather fallback with a saved city/coordinate/time-zone selection (default Chelyabinsk), Bank of Russia USD/EUR rates (JSON with official XML fallback), and multiple Russia/World headline feeds. Location detection is one-shot and user-initiated; manual city selection remains available when permission is denied or OEM geolocation is unavailable. HOME launcher discovery uses PackageManager and delegates default selection to Android/StarOS. Both manual ScreensaverActivity and DreamService use the same clock/calendar, weather/rates and unified six-headline News layout.
- All 20 wallpaper photos are bundled in the APK and restored to private storage. First-run display and carousel selection do not require Unsplash to be reachable from the TV.
- Liquid Glass surfaces use layered translucent fills, highlights, strokes and a blurred backdrop. Android 9 uses an asynchronously generated, downsampled snapshot blur; newer Android versions may use native blur APIs with a compatible fallback. The effect is evaluated on the target TV rather than disabled by assumption.
- Brightness, Wi-Fi and Bluetooth entries open Android settings. Direct toggles depend on StarOS permissions and firmware APIs and are not claimed to work universally.
- RAM is informational. Android controls background process lifecycle; this app does not force-stop arbitrary apps or claim to free RAM by killing protected processes.
- Theme selection, global launcher scale, favourites, per-app ordering and hidden-app state are persisted. Dock width is adaptive; separate Dock dimension controls were removed. Per-app icon sizing and a full appearance editor are not implemented.
- The screensaver must be selected by the user in Android/StarOS Settings > Display > Screen saver if the firmware exposes DreamService. Some TV firmware builds remove this system feature; this must be verified on the physical Sber TV.
- Device installation, launcher replacement behaviour, remote navigation and performance still require testing on the physical Sber TV.

## Documentation map

- [Current project state](docs/PROJECT_STATE.md) — current main, Release, CI, open PRs and blockers.
- [Architecture](docs/ARCHITECTURE.md) — source modules, runtime components and build pipeline.
- [Product specification](docs/PRODUCT_SPEC.md) — approved screen behavior and boundaries.
- [Roadmap](ROADMAP.md) — active work and historical implementation journal.
- [UI audit](docs/UI_AUDIT.md) — source-level findings and physical acceptance boundary.
- [TV Manager](TV_MANAGER.md) and [ADB bridge](TV_MANAGER_BRIDGE.md) — package safety and transport constraints.
- [Device testing](DEVICE_TESTING.md) — physical Sber acceptance checklist.
- [Release history](docs/RELEASE_HISTORY.md) and [decisions](docs/DECISIONS.md).
- [Working rules](docs/WORKING_RULES.md) — project execution rules.

## Cleaner safety

The general cleaner does not silently remove packages or clear another app's private cache. It lists non-system apps and opens Android's native uninstall confirmation.

TV Manager has a built-in local ADB package-management flow. The unreachable Shizuku integration was removed; no Shizuku app or service is required. Android 11+ pairs through Wireless debugging with a six-digit code; Android 7–10 tries only local ADB endpoints on this TV and falls back to read-only analysis if unavailable. The owner confirms each manual package change. Every change stores and verifies the original PackageManager enabled state before execution; the result is read back and rollback is attempted on failure. Only RFTV-owned snapshots can be restored. Protected HOME/System UI/Settings/installer/network/media/remote/OEM/SoC packages remain locked. No package uninstall, data clearing or arbitrary shell console is provided.

Automatic cleanup requires a complete exact profile (manufacturer, model, board/hardware, device/product, Android API, build fingerprint and ABI) plus explicitly verified optional packages, high confidence and checked dependencies. Imported CleanYourTV profiles are reference-only and do not match the primary Sber SDX-50U4123B / Android 9 / MT9632 target. Automatic cleanup is therefore unavailable on that device until its own firmware and package inventory are validated.

The local ADB bridge and cleanup flow are covered by automated JVM/CI checks; real package operations remain unvalidated on the physical Sber TV and must start with read-only inventory. First device validation should be read-only: ADB connection/UID, package inventory and package details. See [TV_MANAGER.md](TV_MANAGER.md), [TV_MANAGER_BRIDGE.md](TV_MANAGER_BRIDGE.md) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Wallpaper credits

All 20 photographs are linked to their original Unsplash photo pages and used under the Unsplash License. The app downloads optimized 1920×1080 JPEG derivatives from Unsplash's image CDN. See [WALLPAPER_CREDITS.md](WALLPAPER_CREDITS.md) for photographer attribution and original photo links.


## Visual shell implementation — historical v0.9.6 baseline

The visual shell and follow-up polish were merged in PRs [#43](https://github.com/gonscharovd/rftv-launcher/pull/43), [#46](https://github.com/gonscharovd/rftv-launcher/pull/46), [#47](https://github.com/gonscharovd/rftv-launcher/pull/47), [#48](https://github.com/gonscharovd/rftv-launcher/pull/48), [#49](https://github.com/gonscharovd/rftv-launcher/pull/49) and [#50](https://github.com/gonscharovd/rftv-launcher/pull/50), then published as [stable Release v0.9.6](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.6).

- Shared Liquid Glass design tokens/materials, two-column Control Center, Settings parent focus/scroll restoration and consistent Dock/overlay surfaces.
- All seven existing AlertDialogs use one dark glass theme; secondary panels and Settings use lightweight reveal transitions.
- Existing Dock, catalog, TV Manager, screensaver and OTA behavior are preserved.

**Automated verification:** historical v0.9.6 CI and Publisher succeeded. Physical acceptance on Sber SDX-50U4123B remains pending. Install only through the in-app OTA updater or stable Release; never install a Debug APK on the TV.


## Historical v0.9.24 release verification

PR #115 is merged. Main CI and Publisher verified the signed Release APK, permanent certificate, SHA-256, ABI independence and all four Release assets. Physical Sber TV acceptance remains pending.
