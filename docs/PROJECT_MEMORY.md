# RFTV Launcher — единая память проекта

Последняя сверка: 2026-12-17. Источник истины — GitHub; перед следующей работой перепроверяй репозиторий, PR, CI и Release.

## Репозиторий и стек

- Repository: https://github.com/gonscharovd/rftv-launcher
- Kotlin / Android Views; Gradle 8.9; AGP 8.7.3; JDK 17
- minSdk 24; targetSdk 28; compileSdk 35
- package `com.rftv.launcher`
- Test target: Sber SDX-50U4123B / StarOS 1.103.91 / Android 9 API 28 / ARMv7 / MediaTek MT9632. This is the first physical target, not a universal OEM profile.

## Latest stable Release and candidate

- Latest stable remains [v0.9.5](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.5), versionCode `17`, APK SHA-256 `be224eaf0d1a916b9a2b37ee09cf2c016ce807e2816d3b1f567fded1eca9304a`.
- This PR prepares v0.9.6 / versionCode `18`; no v0.9.6 Release exists until the Publisher workflow completes successfully.
- Permanent signing certificate SHA-256: `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`.
- Main CI after PR #50 (#49993881718) passed; signed Release build identity/SDK/ABI/signature and permanent certificate checks passed. It was still version 0.9.5 / code 17, not the next release.

## Merged design improvements

- PR #46: fixed a Home glass-blur Bitmap lifecycle race by isolating worker input from scene bitmap ownership.
- PR #47: persistent Dock labels, larger aspect-correct app icons, visible focus surface, lighter Dock scrim/glass rim, adaptive Control Center width.
- PR #48: photo-aware clock contrast; a small central wallpaper sample is processed on the wallpaper worker, not during clock ticks. Scene-specific glass textures remain unchanged.
- PR #49: improved TV-distance typography, 44dp Settings navigation targets, responsive Settings sidebar width and centralized text sizing.
- PR #50: restrained 1.12x saturation treatment on blurred backdrop ImageViews, reduced over-dark scrims, more translucent Settings/Control Center/panel materials and a slightly stronger specular highlight. Blur algorithm and worker/cache lifecycle remain unchanged.
- Five layered Home scenes, 14 offline scene assets, four transparent foreground cut-outs, glass clock, Auto/Photo/manual scene selection and 20-photo wallpaper mode remain intact.
- Existing Dock favorites/catalog, Control Center, Settings sections, TV Manager, screensaver and OTA behavior are retained.
- Source/PR CI for #46–#50 passed: wallpaper source validation, unit tests, Android lint and Debug build/metadata checks. Physical TV acceptance is not confirmed.

## v0.9.6 release scope

- Candidate versionName `0.9.6`, versionCode `18`.
- Includes only approved visual polish and the Home Bitmap lifecycle fix; no new user-facing sections or feature concepts.
- Release only after main CI and Publisher verify package, version, SDK, ABI, APK size, SHA-256, permanent certificate and artifact identity.
- Physical acceptance on Sber SDX-50U4123B remains unconfirmed. Use DEVICE_TESTING.md after the next stable OTA update.
- Final opacity, color and layout balance must be judged from the actual TV output; current review is source-level plus CI.

## Next work

1. Complete PR #51 and verify v0.9.6 stable Release publication.
2. Update README.md and DEVICE_TESTING.md from actual Release asset metadata.
3. Have the user update the TV through OTA and complete the physical visual/remote checklist.
4. Use observed TV screenshots and DPAD behavior for the final design calibration; do not infer physical performance from source code.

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
