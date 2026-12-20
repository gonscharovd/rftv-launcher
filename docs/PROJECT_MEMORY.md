# RFTV Launcher — единая память проекта

Последняя сверка: 2026-12-20. Актуальный main после документационного PR #89: `49d8793b0c6b41f229eef1083c922f14899bf77f`. Main CI `50614914928` завершился SUCCESS, включая проверку подписанного Release APK. Источник истины — GitHub; перед следующей работой перепроверяй репозиторий, PR, CI и Release.

## Репозиторий и стек

- Repository: https://github.com/gonscharovd/rftv-launcher
- Kotlin / Android Views; Gradle 8.9; AGP 8.7.3; JDK 17
- minSdk 24; targetSdk 28; compileSdk 35
- package `com.rftv.launcher`
- Test target: Sber SDX-50U4123B / StarOS 1.103.91 / Android 9 API 28 / ARMv7 / MediaTek MT9632. This is the first physical target, not a universal OEM profile.

## Latest stable Release

- [v0.9.15](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.15), versionName `0.9.15`, versionCode `27`, stable (not draft/prerelease).
- APK size: 9,695,883 bytes; APK SHA-256: `d19ea3ab517f875ccfb8081d713943ac2a53310dcf571c94e1367f9387e4eac6`.
- Permanent signing certificate SHA-256: `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`; v2 signature valid; no native libraries (ABI-independent).
- PR #85 CI `50606027486`, Main CI `50606242888`, post-doc Main CI `50606948735`, Publisher `50607167693`, docs PR #86 CI `50606696857`, docs PR #87 CI `50611486101` and Main CI after PR #87 `50612898179`, PR #88 CI `50614154687` and Main CI after PR #88 `50614385132` succeeded.
- Physical acceptance on Sber SDX-50U4123B is pending; owner has paused OTA installation/testing.

## Merged design improvements through v0.9.15

- PR #46: fixed a Home glass-blur Bitmap lifecycle race by isolating worker input from scene bitmap ownership.
- PR #47: persistent Dock labels, larger aspect-correct app icons, visible focus surface, lighter Dock scrim/glass rim, adaptive Control Center width.
- PR #48: photo-aware clock contrast; a small central wallpaper sample is processed on the wallpaper worker, not during clock ticks. Scene-specific glass textures remain unchanged.
- PR #49: improved TV-distance typography, 44dp Settings navigation targets, responsive Settings sidebar width and centralized text sizing.
- PR #50: restrained 1.12x saturation treatment on blurred backdrop ImageViews, reduced over-dark scrims, more translucent Settings/Control Center/panel materials and a slightly stronger specular highlight. Blur algorithm and worker/cache lifecycle remain unchanged.
- Five layered Home scenes, 14 offline scene assets, four transparent foreground cut-outs, glass clock, Auto/Photo/manual scene selection and 20-photo wallpaper mode remain intact.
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
- MainActivity is 5,080 lines after the cleanup; no wholesale extraction or UI changes were made. PR CI `50614154687` and Main CI `50614385132` passed; Main CI verified a signed Release APK, but no GitHub Release or OTA update was published.
- Confirmed: inspected executor lifecycle shutdown paths exist; network repositories use timeouts/size limits/fallback; backup and cleartext traffic are disabled.
- Risks: duplicate screensaver presentation code, no instrumented/screenshot/DPAD CI tests, and no target-device performance measurements. Feature branch `perf/coalesce-glass-blur-v0.9.15` implements per-target latest-task cancellation, atomic input ownership, cooperative interruption and pending-output Bitmap delivery cleanup; CI on the latest head is pending. No thread/heap reduction is claimed without measurements.
- Deferred requirements: configurable weather location/providers and screensaver burn-in clock drift. Physical testing remains paused.

## Next work

1. PR #90 feature branch `perf/coalesce-glass-blur-v0.9.15` introduces per-target latest-task cancellation for overlay/Dock/Home blur while retaining one worker. Final PR CI `50616234306` passed on head `ac7d3f8e440afc064f6c305c764c78b3b3d48029`; docs sync and merge remain.
2. Do not publish a Release/OTA for this internal optimization. Stable v0.9.15/versionCode27 remains current.
3. Owner is taking a pause; do not request OTA installation or physical tests until they return.
4. On return, continue physical v0.9.15 acceptance, then full visual/DPAD/screensaver review. TV Manager remains deferred.
5. Do not infer physical performance, OEM source switching or focus behavior from source code.

## Boundaries

- No new user-facing sections, features or product-concept changes without separate approval.
- Preserve TV Manager, Diagnostics, screensaver, OTA, settings and user data.
- Never clear data, reset DB/settings, uninstall system packages or perform irreversible device operations.
- Never install Debug APK on the TV. Physical testing uses only a verified signed stable Release through OTA.
- Do not claim physical acceptance without user confirmation.
- Do not replace, recreate, lose or disclose the permanent Release signing key.
- Work in feature branches and PRs; do not modify main directly unless unavoidable.
- Merge only after required checks pass. The user has authorized normal PR creation, merge and verified stable Release publication; no repeat permission is needed for those steps.

## Project documents

- [README](../README.md)
- [ROADMAP](../ROADMAP.md)
- [CHANGELOG](../CHANGELOG.md)
- [DEVICE_TESTING](../DEVICE_TESTING.md)
- [Third-party notices](../THIRD_PARTY_NOTICES.md)
- [Donor analysis](../DONOR_ANALYSIS.md)
- [Iteration 4 acceptance](ITERATION_4_ACCEPTANCE.md)
