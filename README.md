# RFTV Launcher

**Download the [latest signed stable release](https://github.com/gonscharovd/rftv-launcher/releases/latest)** (choose `app-release.apk`). RFTV is one standard Android TV launcher, not a separate device-specific edition. Check the release's APK checksum and signing metadata; the permanent certificate SHA-256 is `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`. For the dated latest verified results, see [current status](docs/CURRENT_STATUS.md), [DEVICE_TESTING.md](DEVICE_TESTING.md) and [docs/RELEASE_HISTORY.md](docs/RELEASE_HISTORY.md).

A lightweight Android TV launcher with a tvOS-inspired Liquid Glass visual direction.

## First installation on a new TV / Первый запуск

1. Confirm the TV runs Android TV or Google TV (Android 7/API 24 or newer). VIDAA, Tizen and webOS do not run this APK natively. API 24 is the build minimum, not a guarantee of every OEM firmware or ADB implementation.
2. Download only the signed `app-release.apk` from [the latest stable release](https://github.com/gonscharovd/rftv-launcher/releases/latest), and install it. Keep the original Home app installed; first launch RFTV as an ordinary app. The welcome screen offers optional weather-city selection and the Android HOME picker. Both can be skipped.
3. Check D-pad/Home/Back, your normal streaming or TV apps, HDMI/AV inputs, audio, Wi-Fi and standby/wake. Verify you can return to the original Home using the TV's native settings before choosing RFTV as default. If the HOME picker is unavailable, you may still use the app separately. If the selected HOME is ignored, the optional Home compatibility mode can be tried; keep the stock launcher installed and verify the actual remote button. See [Home compatibility](docs/home-compatibility.md).
4. Open TV Manager only after normal operation is confirmed. Start with read-only inventory. Automatic cleanup is for an exact, confirmed firmware profile only; yellow entries require verified access and manual confirmation with warnings, red entries are locked. Do not select batches simply to reach a target number. If ADB is unavailable, retain read-only analysis.
5. Keep three recovery paths separate: return to the stock Home via system settings; use «Отменить очистку RFTV» to preview and restore eligible, recorded RFTV changes; if the app itself needs a rollback, use an independently verified, same-signature forward hotfix with a higher versionCode. Do not uninstall or clear RFTV app data while cleanup changes remain outstanding: this can erase the private recovery journal without re-enabling packages. Ordinary in-place installation of a lower versionCode is blocked by Android.

See the [physical acceptance checklist](DEVICE_TESTING.md) for what has actually been tested.

## Owner-approved product target — 2026-11-10

The primary product is a lightweight, attractive launcher for a broad range of Android TV devices. The Sber SDX-50U4123B (Android 9/API 28, MT9632, ARMv7, approximately 1.4 GB RAM) remains the main physical test target, not the only supported device.

The Home screen uses a full-screen photograph from the 20-image day/night wallpaper catalogue, with the clock/date and weather controls placed directly over the selected photo.

Weather belongs beside the clock. The city and provider configuration must be changeable; neither is to remain permanently hard-coded. The Dock contains favourites and an All Apps entry. All Apps opens a compact half-screen app grid over the blurred Home backdrop. The gear opens Control Center over a full-screen blurred backdrop. Settings use tvOS-style left navigation and a right content pane, preserving focus when entering and leaving nested screens. The System section supports manual weather-city search, user-initiated one-shot geolocation and HOME launcher discovery through PackageManager with selection delegated to Android/StarOS.

The screensaver is available from Control Center and, where supported by firmware, as Android DreamService. It shows clock/date, weather, CBR currency rates and Russia/world news. The screensaver clock slowly shifts within a small safe area to reduce static-pixel burn-in. Any ordinary remote key (DPAD, OK/Enter, Back/Home and other buttons) dismisses the manual and RFTV DreamService screensaver. Volume keys dismiss it and are still delegated to Android; Power/Sleep/Wakeup remain system-owned.

TV Manager uses the built-in local ADB client for reversible package operations, with fail-closed snapshots and journal integrity. Android 11+ supports Wireless debugging pairing in RFTV; the app-private identity is reused on reconnect and the actual shell UID is verified. Android 7–10 checks TCP 5555 on loopback and IPv4 addresses assigned to the TV. If unavailable, package changes stay locked while package analysis and the traffic light remain available. The unreachable Shizuku transport was removed; Local ADB is the only built-in privileged provider. See [TV_MANAGER.md](TV_MANAGER.md).

Manager settings → Получить доступ shows local ADB progress and failure guidance. The full manual inventory keeps protected and unknown packages visible with locked switches and a separate Info action. The first device check remains read-only.

## Implemented features (current source; see Release for publication status)

- Native Kotlin Android Views (no Compose and no third-party UI dependencies).
- Home screen with full-screen photographic wallpaper, clock/date, compact weather status pill, five-day forecast overlay and Control Center entry point.
- Single-row Liquid Glass Dock with compact 68-unit tiles, reduced spacing, persistent app labels, larger aspect-correct icons, a clear outline focus, truncation tooltip for long names, favorite apps and All Apps entry; the right edge traps DPAD focus instead of jumping to Settings.
- Dock and catalog refresh automatically after app installation, removal or replacement, without restarting the launcher; focus and favorite ordering are preserved.
- 10 real daytime and 10 real nighttime landscape photographs from Unsplash remain bundled for first-run/offline display.
- Separate day/night wallpaper selection and carousel modes, with a configurable 1–60 minute interval.
- Appearance wallpaper picker presents two horizontal Light/Dark photo rows with independently checked carousel memberships. OK adds/removes the focused photo without immediately changing the displayed wallpaper. At least one photo stays enabled; one is fixed, several rotate at the selected interval.
- Wallpaper photographs are validated and packaged at build time, then restored into app-private cache; TV runtime access to Unsplash is not required.
- Appearance can import a user-selected photo through the Android file picker, store a bounded private copy and use it for Home and RFTV screensavers offline without changing the bundled day/night carousel. Returning to bundled photos restores normal rotation. If a picker or image is unavailable, bundled wallpapers remain usable. This is a current-source feature, not yet in the last published release.
- Responsive right-side Liquid Glass Control Center with adaptive width, larger TV-readable labels, vector icons, grouped Wi-Fi/Bluetooth, theme, RAM, screensaver, launcher settings and a runtime-discovered TV input source picker; it stays clear of the Dock.
- Shared launcher scale control (50/75/100/125%) is persisted and applies to Home, Settings and both screensaver paths; Dock width remains adaptive.
- RFTV TV Manager has four user-facing sections: TV data, Manager settings, Automatic cleanup and Manual cleanup. Automatic cleanup requires an exact verified firmware profile. Without one, Manual cleanup may propose corroborated YELLOW entries with verified access, a warning and local safety checks. «Отменить очистку RFTV» restores eligible authenticated RFTV-owned snapshots only; the broader explicit «Включить все отключённые пакеты» action remains separate and revalidates eligible pre-existing disabled entries. On Back from Info, the cached list is display-only until a fresh scan finishes. The pure Kotlin/JVM local ADB client has no native `.so`; Android 11+ pairs through Wireless debugging; Android 7–10 depends on OEM local ADB availability.
- Remote-control focus states and large TV-friendly controls, including larger vector-icon Settings navigation targets and a responsive Settings sidebar.
- Home clock uses the shared `sans-serif-light` typeface and restrained photo-safe text treatment in the upper-left safe area.
- Glass panels reveal more of the blurred wallpaper through translucent surfaces and restrained backdrop saturation.
- All Apps uses a responsive four-column maximum icon grid in a 52%-width panel over the blurred Home snapshot; Hidden Apps is an icon-only restore grid. Control Center also blurs the full-screen snapshot while remaining a right-side panel.
- Overlay diagnostics are retained as an in-memory ring buffer for internal performance review (last 10 All Apps/Control Center openings, capture/blur/open timings, bitmap sizes and heap deltas); this is not a separate user-facing Settings tab and is not written to disk.
- With verified local ADB access the RAM tile explicitly asks Android to clear eligible cached/background processes and updates the actual available-memory measurement in place. It does not force-stop arbitrary apps, alter package states or promise a memory gain.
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

Stable Release APKs are published through [GitHub Releases/latest](https://github.com/gonscharovd/rftv-launcher/releases/latest). The permanent signing certificate SHA-256 is `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`. Use the in-app OTA updater for upgrades; it verifies SHA-256, package identity, increasing versionCode, ABI compatibility and the installed signing certificate before opening Android's installer. Full metadata and prior releases are recorded in [RELEASE_HISTORY.md](docs/RELEASE_HISTORY.md).

GitHub Actions builds pushes to main and pull requests targeting main.

## Important prototype limitations

- RFTV uses the shared Open-Meteo → MET Norway → wttr.in weather fallback with a saved city/coordinate/time-zone selection (fresh installs have no preset city; upgraded installations retain the existing selection), Bank of Russia USD/EUR rates (JSON with official XML fallback), and multiple Russia/World headline feeds. Location detection is one-shot and user-initiated; manual city selection remains available when permission is denied or OEM geolocation is unavailable. HOME launcher discovery uses PackageManager and delegates default selection to Android/StarOS. Both manual ScreensaverActivity and DreamService use the same clock/calendar, weather/rates and unified six-headline News layout.
- All 20 wallpaper photos are bundled in the APK and restored to private storage. First-run display and carousel selection do not require Unsplash to be reachable from the TV.
- Liquid Glass surfaces use layered translucent fills, highlights, strokes and a blurred backdrop. Android 9 uses an asynchronously generated, downsampled snapshot blur; newer Android versions may use native blur APIs with a compatible fallback. The effect is evaluated on the target TV rather than disabled by assumption.
- Brightness, Wi-Fi and Bluetooth entries open Android settings. Direct toggles depend on StarOS permissions and firmware APIs and are not claimed to work universally.
- RAM cleanup requires verified local ADB and an explicit press. Android selects the eligible cached processes; a measured gain is not guaranteed. Without access the tile reports that cleanup is unavailable.
- Theme selection, global launcher scale, favourites, per-app ordering and hidden-app state are persisted. Dock width is adaptive; separate Dock dimension controls were removed. Per-app icon sizing and a full appearance editor are not implemented.
- The screensaver must be selected by the user in Android/StarOS Settings > Display > Screen saver if the firmware exposes DreamService. Some TV firmware builds remove this system feature; this must be verified on the physical Sber TV.
- Physical Sber Android 9 checks are documented, including signed OTA, Home and input navigation, package-list state and read-only recovery preview. Real results on other firmware, fresh-install wizard and restoration execution remain separate physical acceptance checks. A physical v0.9.78 RAM test reported 52% → 48% with approximately 43.5 MiB more available memory; the result depends on workload.

## Documentation map

- [Current project state](docs/PROJECT_STATE.md) — current main, Release, CI, open PRs and blockers.
- [Architecture](docs/ARCHITECTURE.md) — source modules, runtime components and build pipeline.
- [Product specification](docs/PRODUCT_SPEC.md) — approved screen behavior and boundaries.
- [Roadmap](ROADMAP.md) — active work and historical implementation journal.
- [UI audit](docs/UI_AUDIT.md) — source-level findings and physical acceptance boundary.
- [TV Manager](TV_MANAGER.md) and [ADB bridge](TV_MANAGER_BRIDGE.md) — package safety and transport constraints.
- [Device testing](DEVICE_TESTING.md) — physical Sber acceptance checklist.
- [Release history](docs/RELEASE_HISTORY.md) and [decisions](docs/DECISIONS.md).
- [Privacy, permissions and feedback](docs/PRIVACY.md) — plain-language explanation of local data, external requests and voluntary bug reports.
- [Working rules](docs/WORKING_RULES.md) — project execution rules.

## Cleaner safety

The general cleaner does not silently remove packages or clear another app's private cache. It lists non-system apps and opens Android's native uninstall confirmation.

TV Manager has a built-in local ADB package-management flow. The unreachable Shizuku integration was removed; no Shizuku app or service is required. Android 11+ pairs through Wireless debugging with a six-digit code; Android 7–10 tries only local ADB endpoints on this TV and falls back to read-only analysis if unavailable. The owner confirms each manual package change. Every change stores and verifies the original PackageManager enabled state before execution; the result is read back and rollback is attempted on failure. RFTV-only undo restores eligible authenticated RFTV-owned snapshots; broader explicit enable is a separate action subject to its own checks. Protected HOME/System UI/Settings/installer/network/media/remote/OEM/SoC packages remain locked. No package uninstall, data clearing or arbitrary shell console is provided.

Automatic cleanup requires a complete exact profile (manufacturer, model, board/hardware, device/product, Android API, build fingerprint and ABI) plus explicitly verified optional packages, high confidence and checked dependencies. The embedded CleanYourTV catalogue is evidence, not permission to disable arbitrary apps. Only independently qualified exact profiles and local safety checks can authorize automatic cleanup. The main Sber SDX-50U4123B / Android 9 / MT9632 test target has no confirmed automatic set.

The local ADB bridge and cleanup flow are covered by automated JVM/CI checks. Physical Sber read-only checks and recovery preview are recorded; execution of restoration in the latest release has not been physically verified. New-device evaluation must start with read-only inventory. First device validation should be read-only: ADB connection/UID, package inventory and package details. See [TV_MANAGER.md](TV_MANAGER.md), [TV_MANAGER_BRIDGE.md](TV_MANAGER_BRIDGE.md) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Wallpaper credits

All 20 photographs are linked to their original Unsplash photo pages and used under the Unsplash License. The build downloads optimized 1920×1080 JPEG derivatives from Unsplash's image CDN and packages them in the APK. No runtime Unsplash request is needed. See [WALLPAPER_CREDITS.md](WALLPAPER_CREDITS.md) for photographer attribution and original photo links.


## Visual shell implementation — historical v0.9.6 baseline

The visual shell and follow-up polish were merged in PRs [#43](https://github.com/gonscharovd/rftv-launcher/pull/43), [#46](https://github.com/gonscharovd/rftv-launcher/pull/46), [#47](https://github.com/gonscharovd/rftv-launcher/pull/47), [#48](https://github.com/gonscharovd/rftv-launcher/pull/48), [#49](https://github.com/gonscharovd/rftv-launcher/pull/49) and [#50](https://github.com/gonscharovd/rftv-launcher/pull/50), then published as [stable Release v0.9.6](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.6).

- Shared Liquid Glass design tokens/materials, two-column Control Center, Settings parent focus/scroll restoration and consistent Dock/overlay surfaces.
- All seven existing AlertDialogs use one dark glass theme; secondary panels and Settings use lightweight reveal transitions.
- Existing Dock, catalog, TV Manager, screensaver and OTA behavior are preserved.

**Automated verification:** historical v0.9.6 CI and Publisher succeeded. Physical acceptance on Sber SDX-50U4123B remains pending. Install only through the in-app OTA updater or stable Release; never install a Debug APK on the TV.


## Historical v0.9.24 release verification

PR #115 is merged. Main CI and Publisher verified the signed Release APK, permanent certificate, SHA-256, ABI independence and all four Release assets. Physical Sber TV acceptance remains pending.
