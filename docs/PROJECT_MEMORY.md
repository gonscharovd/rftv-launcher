# RFTV Launcher — единая память проекта

Последняя сверка: 2026-12-21. Актуальный main: `38e707e1be5e6b5b901c1d83b874cbbdbb7ca3c7`; PR #111 merged, stable v0.9.21/versionCode33 опубликован. PR CI `50733529978`, Main CI `50733902817`, Publisher `50734264466` — SUCCESS. Пользователь подтвердил установку v0.9.20; установка и физическая приёмка v0.9.21 на ТВ ещё не подтверждены. PR #15 не затрагивался. Внутренние операции TV Manager, SharedPreferences keys, SDK, dependencies, OTA verification и постоянный signing key остались вне изменений.

## Репозиторий и стек

- Repository: https://github.com/gonscharovd/rftv-launcher
- Kotlin / Android Views; Gradle 8.9; AGP 8.7.3; JDK 17
- minSdk 24; targetSdk 28; compileSdk 35
- package `com.rftv.launcher`
- Test target: Sber SDX-50U4123B / StarOS 1.103.91 / Android 9 API 28 / ARMv7 / MediaTek MT9632. This is the first physical target, not a universal OEM profile.

## Latest stable Release

- [v0.9.21](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.21), versionName `0.9.21`, versionCode `33`, stable (`draft=false`, `prerelease=false`).
- Package `com.rftv.launcher`; minSdk `24`; targetSdk `28`; compileSdk `35`; no native libraries (ABI-independent).
- APK size: 8,029,535 bytes; APK SHA-256: `14e28e73479443d17bdc46c63b76b8d3b64a3127a918003c68e3556b2d4ae310`.
- Permanent signing certificate SHA-256: `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`.
- PR #111 CI `50733529978`, Main CI `50733902817` and Publisher `50734264466` succeeded; all four stable Release assets are present and the APK asset digest matches the signed CI APK. Owner has not yet confirmed v0.9.21 installation.
- Full physical UI/DPAD/screensaver acceptance on Sber SDX-50U4123B remains pending.

## Merged design improvements through v0.9.15

- PR #46: fixed a Home glass-blur Bitmap lifecycle race by isolating worker input from UI-owned bitmap state.
- PR #47: persistent Dock labels, larger aspect-correct app icons, visible focus surface, lighter Dock scrim/glass rim, adaptive Control Center width.
- PR #48: photo-aware clock contrast; a small central wallpaper sample is processed on the wallpaper worker, not during clock ticks. The Home clock keeps its regular TextView styling.
- PR #49: improved TV-distance typography, 44dp Settings navigation targets, responsive Settings sidebar width and centralized text sizing.
- PR #50: restrained 1.12x saturation treatment on blurred backdrop ImageViews, reduced over-dark scrims, more translucent Settings/Control Center/panel materials and a slightly stronger specular highlight. Blur algorithm and worker/cache lifecycle remain unchanged.
- The 20-photo day/night wallpaper catalogue remains bundled and available offline.
- PR #83 / v0.9.14: unified light/dark glass surfaces, fixed stale Dock wallpaper backdrop, common 66-unit widget height, persisted global scale 90–110%.
- PR #85 / v0.9.15: weather font matches clock, global scale surfaced at top of Appearance, TV Input Framework source picker added to Control Center.
- Existing Dock favorites/catalog, Control Center, Settings sections, TV Manager, screensaver and OTA behavior are retained.
- Source/PR CI for #46–#50 passed: wallpaper source validation, unit tests, Android lint and Debug build/metadata checks. Physical TV acceptance is not confirmed.

## Historical v0.9.6 stable Release scope

- Includes only approved visual polish and the Home Bitmap lifecycle fix; no new user-facing sections or feature concepts.
- Release artifact, package/version, SDK, ABI, APK size, SHA-256, permanent certificate and artifact identity have been verified by main CI and Publisher.
- Physical acceptance on Sber SDX-50U4123B remains unconfirmed. Use DEVICE_TESTING.md for the OTA acceptance.
- Final opacity, color and layout balance must be judged from the actual TV output; current review is source-level plus CI.

## Current independent audit and cleanup

- Static audit is recorded in `docs/UI_AUDIT.md` and `ROADMAP.md`. Cleanup PR #88 is merged into main `93a9bee844bebc04b994438d174e318587c7a091`: 12 confirmed unreachable private MainActivity helpers plus obsolete SeekBar DPAD routing removed (212 lines), DreamService wallpaper/view references cleared on stop/destroy, and concurrent ScreensaverSession test added.
- MainActivity was 5,133 lines before the runtime audit. PR #92 removed one unused 15-line helper; PR #94 added a focused async catalog loader/coordinator and lifecycle handling. Current main MainActivity is 5,821 lines (after PR #106); the earlier 5,379-line count described the PR #98 audit baseline. No wholesale extraction or UI changes were made. PR #92 CI `50619651488`/Main CI `50619937628` and PR #94 CI `50622906136`/Main CI `50623244247` passed.
- Confirmed: inspected executor lifecycle shutdown paths exist; network repositories use timeouts/size limits/fallback; backup and cleartext traffic are disabled.
- Risks: duplicate screensaver presentation code, no instrumented/screenshot/DPAD CI tests, and no target-device performance measurements. PR #90 is merged at main `c7e6df92fd26d3b1fdb244f72fce585d5e25a3ac`; PR CI `50616509714` and Main CI `50616776000` passed. Per-target latest-task cancellation, atomic input ownership, cooperative interruption and pending-output Bitmap delivery cleanup are included. No thread/heap reduction is claimed without measurements.
- Deferred requirements: configurable weather location/providers and screensaver burn-in clock drift. Physical testing remains paused.

## Next work — physical acceptance of stable v0.9.21

1. Owner installs stable v0.9.21 through the in-app OTA updater; do not install Debug APK.
2. Check app menus/order, All Apps table (install date/APK size/system gear), Hidden Apps long-press restore, Settings scrolling/DPAD, light/dark glass transparency, screensaver currency/news, OTA behavior and settings preservation using `DEVICE_TESTING.md`.
3. Record only observed TV results; no physical acceptance is claimed until the owner reports it.
4. Keep TV Manager internal implementation deferred until launcher UI/navigation/screensaver acceptance is complete.

## PR #111 — UI, App Management and Screensaver v0.9.21 (merged and released)

- PR #111 merged to main as `38e707e1be5e6b5b901c1d83b874cbbdbb7ca3c7`; stable Release [v0.9.21](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.21) published.
- PR CI `50733529978`, Main CI `50733902817`, Publisher `50734264466` all SUCCESS. Main CI passed unit tests, Android lint, Debug build/metadata, all 20 wallpaper checks and signed Release verification.
- Signed APK: package `com.rftv.launcher`, versionName `0.9.21`, versionCode `33`, minSdk `24`, targetSdk `28`, compileSdk `35`; ABI-independent, APK Signature Scheme v2; size 8,029,535 bytes; SHA-256 `14e28e73479443d17bdc46c63b76b8d3b64a3127a918003c68e3556b2d4ae310`.
- Permanent certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` matched; all four Release assets are present, stable, and the APK asset digest matches the verified CI artifact.
- Dock/App actions, Settings All Apps table, Hidden Apps long-press restore, Settings header/card cleanup, About rename, focus-driven Settings scroll, shared light/dark glass opacity, CBR rates fallback and seven-item news changes are in stable.
- TV Manager package-operation implementation, OTA verification/signing key, SDK/ABI, dependencies, SharedPreferences keys and user data were not changed.
- Owner physical installation/acceptance of v0.9.21 remains pending.
