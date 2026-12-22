# RFTV Launcher — единая память проекта

**Историческая сводка, не источник текущего состояния.** На 2026-12-22 актуальные сведения находятся в [PROJECT_STATE.md](PROJECT_STATE.md), согласованные требования — в [PRODUCT_SPEC.md](PRODUCT_SPEC.md), решения — в [DECISIONS.md](DECISIONS.md), а правила работы — в [WORKING_RULES.md](WORKING_RULES.md). Ниже сохранены старые срезы и записи для истории; их статусы/версии нельзя использовать как текущие без повторной проверки GitHub.

## Репозиторий и стек

- Repository: https://github.com/gonscharovd/rftv-launcher
- Kotlin / Android Views; Gradle 8.9; AGP 8.7.3; JDK 17
- minSdk 24; targetSdk 28; compileSdk 35
- package `com.rftv.launcher`
- Test target: Sber SDX-50U4123B / StarOS 1.103.91 / Android 9 API 28 / ARMv7 / MediaTek MT9632. This is the first physical target, not a universal OEM profile.

## Historical release snapshots (архив)

Сведения в этом разделе и следующих исторических записях отражают дату исходной фиксации. Текущий Release v0.9.27 и его артефакты указаны в [PROJECT_STATE.md](PROJECT_STATE.md) и [RELEASE_HISTORY.md](RELEASE_HISTORY.md).

## Latest stable Release (historical snapshot)

- [v0.9.26](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.26), versionName `0.9.26`, versionCode `38`, stable (`draft=false`, `prerelease=false`).
- Package `com.rftv.launcher`; minSdk `24`; targetSdk `28`; compileSdk `35`; no native libraries (ABI-independent).
- APK size: 12,309,222 bytes; APK SHA-256: `fcb27900de6ad432227d95275e65e3aea503d83d94048830f077c743830ff120`.
- Permanent signing certificate SHA-256: `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`.
- PR #125 merged as `c4fb9d52705a156dd0715465dd9e4ec856b66d91`; PR CI `50824578597`, Main CI `50831327975` and Publisher `50831951284` succeeded. All four assets match the verified signed APK; all 20 wallpaper assets are present.
- PR #126 merged as `a130db01db0c8a0aa4fab35e0925f0f1a82383f0`. PR latest-head CI `50836274187`, Main CI `50836752896` and Publisher `50837425562` succeeded; duplicate v0.9.26 publishing was correctly skipped.
- PR #127 merged as `092dd17e1ae785cfac6844e3cf72150a19e0191f`. PR latest-head CI `50838269000`, Main CI `50838825567` and Publisher `50839452387` succeeded. Main CI built and verified a signed v0.9.26 artifact (12,230,785 bytes, SHA-256 `59750259925b928a605492e6a0bd510ce1ab1abdaf21dea910e82bd20f09a555`, permanent certificate unchanged); Publisher correctly skipped publishing because stable versionCode 38 already exists. This newer artifact is not a published Release and must not be installed.
- PR #128 merged as `83e62e0a0ebed50e39043349d471574a2c7463c5`. PR latest-head CI `50840400327`, Main CI `50841070145` and Publisher `50841621459` succeeded; duplicate v0.9.26 publishing was correctly skipped. The new controller guards block manual/automatic disable, single restore and restore-all if snapshot or journal integrity fails.
- Current release branch: `release/v0.9.27`, versionCode `39`, versionName `0.9.27`. Changelog entry prepared; signed Release and OTA publication pending.
- Appearance wallpaper picker now uses two Light/Dark rows with selected radio indicator and card-level OK selection. TV Manager Manual Cleanup and TV Data panels use full-screen layout; manual package list no longer uses nested fixed-height scrolling.
- Physical installation/acceptance of v0.9.26 on Sber SDX-50U4123B remains pending owner confirmation.

## Current audit branch

- Previous audit branch `feature/audit-product-polish-v0.9.26` was merged through PR #126 into main `a130db01db0c8a0aa4fab35e0925f0f1a82383f0`.
- Current branch: `release/v0.9.27`, based on main `83e62e0a0ebed50e39043349d471574a2c7463c5`.
- MainActivity on merge commit: 6,485 lines; 49 Kotlin production files, 1 Java production file, 38 JVM test files, 0 Android instrumentation tests.
- Six Activity executor pools have explicit shutdown paths in `onDestroy`; source-level review found no basis for blind executor consolidation or wholesale MainActivity split.
- Confirmed Control Center RAM tile issue: forced GC/finalization on tile click could cause a pause; missing stable focus tag could return focus to Wi-Fi after metric refresh. PR #126 removed forced GC and restores focus to RAM tile. PR CI `50836274187` and Main CI `50836752896` passed. The new signed Main CI artifact is not published because it retains versionCode 38.
- TV Manager package operations remain fail-closed and snapshot/read-back/rollback based. Exact Sber SDX-50U4123B / Android 9 / MT9632 profile is not validated; automatic GREEN candidates must remain unavailable.
- PR #127 corrected screensaver dismissal for ordinary remote input and denied LOW-confidence/unknown package mutations in Manual mode. JVM tests and Main CI passed. Physical DPAD/volume behavior remains unverified.
- Current follow-up: when the operation journal is corrupt but snapshots are readable, per-package preview returns null and the manual list can misleadingly render entries as RED/protected; automatic cleanup can report an empty candidate set. The current branch makes integrity failure explicit, blocks these screens, and rechecks the gate at disable, single-restore and restore-all entry points.

## Merged design improvements through v0.9.22

- PR #46: fixed a Home glass-blur Bitmap lifecycle race by isolating worker input from UI-owned bitmap state.
- PR #47: persistent Dock labels, larger aspect-correct app icons, visible focus surface, lighter Dock scrim/glass rim, adaptive Control Center width.
- PR #48: photo-aware clock contrast; a small central wallpaper sample is processed on the wallpaper worker, not during clock ticks. The Home clock keeps its regular TextView styling.
- PR #49: improved TV-distance typography, 44dp Settings navigation targets, responsive Settings sidebar width and centralized text sizing.
- PR #50: restrained 1.12x saturation treatment on blurred backdrop ImageViews, reduced over-dark scrims, more translucent Settings/Control Center/panel materials and a slightly stronger specular highlight. Blur algorithm and worker/cache lifecycle remain unchanged.
- The 20-photo day/night wallpaper catalogue remains bundled and available offline.
- PR #83 / v0.9.14: unified light/dark glass surfaces, fixed stale Dock wallpaper backdrop, common 66-unit widget height, persisted global scale 90–110%.
- PR #85 / v0.9.15: weather font matches clock, global scale surfaced at top of Appearance, TV Input Framework source picker added to Control Center.
- PR #111 / v0.9.21: app actions, installed-app table, hidden-app restore, settings scrolling and glass transparency consolidated.
- PR #113/#114 / v0.9.22: unified light/dark focus and glass treatment; screensaver unified into one six-headline News block, date under clock removed and currency rates centered.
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
- Deferred requirement: screensaver burn-in clock drift. Configurable weather location and HOME launcher discovery are implemented on PR #115 and await merge/Release/physical acceptance. Physical testing remains pending.

## Current handoff — 2026-12-22

- Main HEAD: c670dbce78531f31061996b5a8fb42367cc041b7; PR #129 merged.
- Stable Release v0.9.27 / versionCode 39 опубликован и проверен CI/Publisher.
- Main Android CI [50842943744](https://github.com/gonscharovd/rftv-launcher/actions/runs/50842943744) и Publisher [50843553041](https://github.com/gonscharovd/rftv-launcher/actions/runs/50843553041) — SUCCESS.
- Физическая установка/приёмка на Sber не подтверждена.
- PR #15 открыт, но его ветка на 237 commits позади main; не объединять без переноса и проверки отдельных изменений.
- CleanYourTV automation branch имеет один commit поверх main; создание PR заблокировано repository Actions policy.
- Следующие приоритеты: физическая приёмка, исправление repository Actions permissions, расширение UI/DPAD автотестов и измерения производительности.
- PR #130 открыт: https://github.com/gonscharovd/rftv-launcher/pull/130; его CI выполняется.
- Используйте PROJECT_STATE.md как единственный актуальный срез. Старые разделы ниже — исторические записи, не активный backlog.

## PR #111 — UI, App Management and Screensaver v0.9.21 (merged and released)

- PR #111 merged to main as `38e707e1be5e6b5b901c1d83b874cbbdbb7ca3c7`; stable Release [v0.9.21](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.21) published.
- PR CI `50733529978`, Main CI `50733902817`, Publisher `50734264466` all SUCCESS. Main CI passed unit tests, Android lint, Debug build/metadata, all 20 wallpaper checks and signed Release verification.
- Signed APK: package `com.rftv.launcher`, versionName `0.9.21`, versionCode `33`, minSdk `24`, targetSdk `28`, compileSdk `35`; ABI-independent, APK Signature Scheme v2; size 8,029,535 bytes; SHA-256 `14e28e73479443d17bdc46c63b76b8d3b64a3127a918003c68e3556b2d4ae310`.
- Permanent certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` matched; all four Release assets are present, stable, and the APK asset digest matches the verified CI artifact.
- Dock/App actions, Settings All Apps table, Hidden Apps long-press restore, Settings header/card cleanup, About rename, focus-driven Settings scroll, shared light/dark glass opacity, CBR rates fallback and seven-item news changes are in stable.
- TV Manager package-operation implementation, OTA verification/signing key, SDK/ABI, dependencies, SharedPreferences keys and user data were not changed.
- Owner physical installation/acceptance of v0.9.21 remains pending.


## PR #115 — v0.9.23 stabilization (merged and released)

- Feature branch `stabilization/v0.9.23`, based on main `80af67a196abc2a635a479e307d05d4218de92aa`; PR #115 open.
- Version bumped to `0.9.23` / versionCode `35`; no SDK, ABI, dependency, signing-key or existing preference-key change.
- Added System settings for configurable weather location and HOME launcher discovery. Weather cache key/schema remains compatible; city-specific snapshots are isolated by coordinate identity.
- Screensaver now distributes six news rows through the full panel and marks stale currency data. Dashboard/weather cache invalidation is serialized against an in-flight dashboard refresh.
- TV Manager snapshots/journal now fail closed on parse/validation errors. Dynamic PackageManager protection lookup errors protect candidates; UI explicitly reports journal/inventory unavailability.
- Unit tests cover location cache identity, navigation mapping, journal integrity gate and unknown dynamic protection. PR CI, Main CI, signed Release verification and Publisher succeeded; stable v0.9.23 is published. Physical acceptance remains pending.


## 2026-12-21 — TV Manager traffic-light feature branch

- Branch `feat/tv-manager-traffic-light` from main `94f30182738b39ab7f632960861d600033b70a03`; no main changes; PR #15 untouched.
- Policy RED overrides all donor references. GREEN requires exact-profile match + verifiedOptional + confidenceHigh + dependenciesVerified, or explicitly reviewed safe-bloatware evidence plus verified dependencies. Unknown and cross-model references are YELLOW.
- Bundled reference JSON currently includes two existing curated Sber profiles / 53 package observations, with MIT LICENSE and NOTICE. No imported entry is marked safe. The RFTV Sber SDX-50U4123B / Android 9 / MT9632 does not match these donor profiles; automatic cleanup remains unavailable unless independently validated.
- TV Manager entry UI extracted into `tvmanager/TvManagerScreen.kt`; package controller and detailed list operations still use MainActivity's existing executor and callbacks. Do not claim a complete MainActivity TV Manager extraction yet.
- Wallpaper catalog extraction, favorite order null safety and bounded screensaver clock drift included. CI and physical device validation pending.


## 2026-12-21 — generated CleanYourTV reference catalogue

- Added `scripts/import_cleanyourtv.py` to normalize upstream `examples/*/tv.json` and `debloat*.txt` into `app/src/main/assets/tv_manager/tv_profiles.json`.
- Current upstream snapshot: 552 model records, 581 primary/variant debloat list files, 1,966 distinct package observations. The generated JSON records the source revision.
- Each model record carries manufacturer, model, board (only when explicitly found), SoC/device identifiers, Android version and firmware/build when present. Primary and alternate package lists remain separate.
- Per-model package arrays store package IDs; the shared `commonPackages` index stores short Russian purpose descriptions and the number of models where each package was observed. This keeps the asset around 2.1 MB rather than duplicating package metadata in every profile.
- Imported lists are owner-specific observations, not universal safety guarantees. No donor record grants GREEN or sets verified-optional/high-confidence/dependencies-verified flags. Platform RED protection and exact profile gates remain authoritative.
- The importer copies the upstream MIT LICENSE verbatim and writes a NOTICE. Three Python unit tests cover metadata extraction, variant separation, compact indexing and refusal of empty input.
- `.github/workflows/update-tv-profiles.yml` runs on feature-branch pushes for this PR, on main pushes, weekly, or manually. Feature-branch runs commit the generated asset to the feature branch; main runs open/update a reviewable catalogue PR.
- Android CI includes Python tooling tests. The generated asset is loaded by `CleanYourTvReferenceDatabase`; it reads compact string package IDs through the shared description index and falls back to the earlier v1 asset until the generated asset is available.
- Current data is reference-only and does not match the RFTV target Sber SDX-50U4123B / Android 9 / MT9632 as an exact validated profile. No physical package operations were performed.
