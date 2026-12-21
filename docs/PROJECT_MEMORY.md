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

## Current work — PR #111 / v0.9.21

1. Finish PR #111 CI for the final head: Unit Tests, Android Lint, Debug build/metadata and all 20 wallpaper checks.
2. Fix any CI findings; only after PR CI passes, merge PR #111 and verify Main CI's signed Release artifact.
3. Verify APK package/versionCode/versionName/ABI/size/SHA-256 and the permanent Release certificate; check the four Release assets and Publisher before considering v0.9.21 published.
4. After the owner installs stable v0.9.21 through OTA, complete the physical checklist in `DEVICE_TESTING.md`: app menus/table/hidden restore, Appearance scrolling, light/dark glass, DPAD focus, screensaver rates/news and OTA/settings preservation.
5. Keep TV Manager internal implementation deferred until launcher UI/navigation/screensaver acceptance is complete.

## Boundaries

- No new user-facing sections, features or product-concept changes without separate approval.
- Preserve TV Manager, screensaver, OTA, settings and user data. Overlay performance diagnostics remain internal; there is no separate user-facing Diagnostics Settings screen.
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


## Current runtime optimization audit — 2026-12-20

- PR #92 merged to main `6b13b4cb2d3a8983490e5ab819214cbeb753e3d1`; PR CI `50619651488` and Main CI `50619937628` passed. Publisher `50620230891` succeeded and skipped Release publication because stable v0.9.15/versionCode27 remains current.
- PR #92 removed only the unused private `MainActivity.weatherDescription` helper (15 lines); the actual weather UI already uses the repository mapping. PR #94 then added the focused async catalog integration; MainActivity is 5,821 lines on current main after PR #106; 5,379 lines was the earlier post-PR #98 count.
- Resolved by PR #94: `loadInstalledApps()` PackageManager enumeration, launch-intent lookup, label and icon reads now run on a worker; latest-wins cancellation, main-thread generation checks, icon request deduplication and focus restoration are implemented. Resolved by PR #96: photo and per-target thumbnail tasks now use cancellable latest-task slots on the same single worker; pending Bitmap delivery is tracked through Handler/lifecycle teardown.
- Five MainActivity executors remain separate and are shut down in `onDestroy`; no pool merge/resize and no dependency removal were justified. Shizuku API/provider and JUnit are used.
- No UI, navigation, TV Manager, settings, OTA, release version, signing configuration or user data changes. No physical Sber testing or performance measurements are claimed.

## App catalog asynchronous loading — merged PR #94

- Merged to `main` as `38db7a301a0f8edcec0818df4cd0810bcc49b4d9`; implementation branch `perf/async-app-catalog-v0.9.15`.
- Confirmed UI-thread issue: `loadInstalledApps()` enumerated packages and synchronously read launch intents, labels and icons at startup, package broadcasts and manual refresh.
- Reuse existing two-thread `appIconExecutor`; no new worker pool or dependency. `LatestRequestTask` cancels queued/running stale requests and suppresses callbacks from old generations.
- `AppCatalogLoader` retains apps when individual icon lookup fails; labels fall back to package names. Launch Intents are stored in `TvApp` and reused at click time.
- Preserve existing favorites order and nearest-neighbor focus restoration when an app disappears. Keep old catalog until a successful result arrives.
- Existing 4 MiB icon cache retained; in-flight icon requests deduplicated and package change invalidates request tokens. Worker and callback use application Context/weak Activity/View references where appropriate.
- New tests: `AppCatalogLoaderTest`, `LatestRequestTaskTest`, and added `AppCatalogPolicyTest` cases. Existing package broadcast policy tests remain.
- PR CI `50622906136`, Main CI `50623244247` and Publisher `50623569570` passed. Publisher skipped all publication steps; stable v0.9.15/versionCode27 remains current. No UI/visual changes, Release/OTA, TV Manager/settings changes, physical Sber test or measured performance claim.

## Wallpaper Pipeline — merged PR #96

- Merged to `main` as `bf30ac8afcedbb6e564a95df9049a8628fbc0c15`; feature branch `perf/wallpaper-pipeline-v0.9.15`.
- Confirmed baseline issue: stale photo/thumbnail work remained queued on one serial executor. Generation/tag checks guarded UI delivery but did not cancel the underlying work.
- Reused the same single worker. Replaced the delegated single-thread executor with equivalent `ThreadPoolExecutor(1,1)` so cancelled queued FutureTasks can be removed.
- `LatestTaskSlot` now supports an `onCancel` hook. Home wallpaper, each thumbnail ImageView and photo decoding use separate slots; HTTP cancellation disconnects the active connection. The Home callback rejects results from replaced views or and stale request generations.
- `PendingResourceRegistry` tracks Bitmap objects posted to Handler. Delivery takes ownership; Activity teardown drains and recycles results whose callbacks were removed.
- 4 new JVM tests: cancellation hook for a running task; registry single transfer, teardown drain and duplicate registration. PR CI `50627957246` and Main CI `50628266652` passed Unit Tests, Android Lint, Debug build, all 20 wallpaper checks and signed Release APK verification.
- Signed internal CI artifact: package `com.rftv.launcher`, versionName `0.9.15`, versionCode `27`, minSdk `24`, targetSdk `28`, compileSdk `35`; v2 signature; permanent certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`; APK SHA-256 `bae7863232cc971767a38151674eb895bc92964c2dd8cc62031bd44b570ffe89`; size 9,704,111 bytes. No native `.so` files are packaged.
- Publisher `50628613460` succeeded but skipped Release publication because stable v0.9.15/versionCode27 remains current. No Release/OTA created.
- No UI, navigation, Dock, settings, TV Manager, wallpaper content or signing changes. No extra executor or dependency.
- JVM tests do not verify actual Android Handler, BitmapFactory, network disconnect behavior or real Activity/View teardown. Physical Sber testing and performance measurements remain pending.


## Memory & Lifecycle Audit — merged PR #98 (2026-12-20)

- Main: `9839d8ec8c15b41e2e878180113bdf1ec355f4cd`; PR #98 merged. PR CI `50630129048`, Main CI `50630412057`, Publisher `50630723902` all SUCCESS; Release publication skipped.
- MainActivity teardown now detaches the active/Home hero/Dock glass ImageViews before recycling their blur Bitmap references. This makes cleanup symmetric with the already-detached photo image views.
- DreamService pending wallpaper Bitmap deliveries are tracked by `PendingResourceRegistry`; stop/destroy drains only results not yet transferred to the ImageView. Previous displayed Bitmap is no longer manually recycled immediately after drawable replacement, leaving renderer-held frames valid until the renderer/GC releases them.
- Screensaver dashboard loading passes application Context, and the worker only captures application-scoped objects plus a WeakReference to the Activity for UI delivery. `RequestGeneration` suppresses stale callbacks and prevents a cancelled older request from clearing a newer request's refreshing flag.
- Added 2 JVM tests for request replacement and lifecycle invalidation. Existing registry tests cover exactly-once transfer, drain and duplicate registration. PR CI and Main CI passed Unit Tests, Android Lint, Debug build/metadata and all 20 wallpaper asset checks.
- Signed internal CI APK verified: package `com.rftv.launcher`, versionName `0.9.15`, versionCode `27`, minSdk `24`, targetSdk `28`, compileSdk `35`, ABI `armeabi-v7a`, v2 signature, permanent certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`, APK SHA-256 `22ac6603eef73d5c803b428c17eb25c3420368c9ffcd5b5d437ff51c5ac90b17`. Internal CI artifact only.
- Stable v0.9.15/versionCode27 remains current. Publisher skipped all publication steps; no new Release or OTA.
- No UI, navigation, settings, TV Manager, OTA, dependency, executor-count, SDK or signing-key changes. No FPS/RAM/heap measurement, Android instrumented test or physical Sber test. The shared dashboard request pool remains process-lifetime; thread consolidation is deferred until target-device profiling justifies it.


## Network & Data Pipeline Audit — merged PR #100 (2026-12-20)

- Main: `a78b9e050ad301d24adf3e78d4f10993ed36aae8`. PR #100 merged. PR CI `50631825331` passed Unit Tests, Android Lint, Debug Build/metadata and all 20 wallpaper checks; signed Release job skipped as expected for PR. Main CI `50632137012` passed source tests, Android Lint, Debug Build/metadata, all 20 wallpaper assets and signed Release APK verification. Publisher `50632370893` succeeded; all publication steps were skipped because stable v0.9.15/versionCode27 is already current.
- RftvWeatherRepository: Home, forecast and screensaver share a 15-minute SharedPreferences cache. Sources remain Open-Meteo, MET Norway and wttr.in, tried sequentially with existing 3s connect / 4s read timeouts and 2 MiB response cap. Concurrent refreshes previously could pass the stale-cache check simultaneously. A shared interruptible RequestExecutionGate now serializes refreshes; a waiter rechecks cache after the active refresh. Interrupted reads stop after the current blocking operation returns, and existing fallback/cache behavior is retained.
- ScreensaverDashboardRepository: sources remain weather, CBR rates, Russia RSS and World RSS; per-source freshness remains 15 minutes. Previously, any stale source caused all four sources to be scheduled. DashboardRefreshPolicy now schedules only missing/stale sources; explicit force=true still schedules all four. A separate interruptible gate prevents overlapping dashboard refresh batches. Existing four-worker pool, 8s HTTP timeouts, 22s per-future wait, 2 MiB cap and last-good-value fallback remain.
- RequestExecutionGate uses ReentrantLock.lockInterruptibly(); no executor/thread is created by the gate. A cancelled caller waiting for the gate exits without starting more network work.
- Added 6 JVM tests: 4 for source selection (single stale, missing, forced, all fresh) and 2 for serialized cache recheck / interruptible waiter cancellation. These do not simulate actual DNS, HTTP server failures, Android lifecycle or device offline transitions.
- OTA remains a separate user-triggered flow. Existing release lookup/download checks (HTTP timeouts, 250 MiB cap, SHA-256, package/version/ABI/signature verification) were reviewed and not changed. Wallpaper HTTP cancellation from PR #96 remains unchanged.
- No UI, refresh interval, data source, user-facing behavior, OTA contract, dependency, SDK, ABI, executor count or signing change. Stable v0.9.15/code27 remains current; no new Release/OTA.
- Remaining gap: weather/dashboard HttpURLConnection operations do not have a dedicated active-connection disconnect hook; cancellation is checked before/after response and each read, while current connect/read timeouts bound a blocked call. Real HTTP integration/instrumented and physical Sber tests remain outstanding. No network traffic, latency, RAM or FPS measurements are claimed.


## Full Regression Audit & Release Preparation — merged PR #102 (2026-12-20)

- Main: `aa8bbef389f5c749818068c0e8156397b75d230f`. PR #102 merged. PR CI `50633339515` and Main CI `50633588403` SUCCESS; Publisher `50633893637` SUCCESS.
- Confirmed a ScreensaverActivity pending-Bitmap ownership race. A worker could complete blur and post its Bitmap while onPause removed Handler callbacks. The previous single pending field did not provide an atomic handoff against teardown. The fix tracks pending bitmaps in `PendingResourceRegistry`, protects registration/drain/transfer with `pendingWallpaperLock`, invalidates stale requests using `RequestGeneration` on pause/destroy, and marks `alive` volatile for worker visibility. Main-thread delivery claims the Bitmap before assigning it to the ImageView; teardown drains resources that have not been claimed.
- Added one concurrent JVM regression test `deliveryAndTeardownCannotBothClaimTheSameResource`. Existing tests cover registry exactly-once transfer, drain, duplicate registration and RequestGeneration stale-result suppression. CI ran `:app:testDebugUnitTest`, `lintDebug`, Debug APK build/metadata and asset checks successfully.
- Stable Release [v0.9.16](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.16), versionCode 28. APK `com.rftv.launcher`, minSdk 24, targetSdk 28, compileSdk 35, ABI-independent (no native `.so`), v2 signature. Size `9,707,027` bytes; SHA-256 `0768194402b15fbaa7ded0794887fe596f6b781a9c0b788644c83b77d8feb87b`. Permanent certificate SHA-256 remains `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`.
- Publisher confirmed Release asset digest and size exactly match the verified signed CI APK. Four assets published: `app-release.apk`, `app-release.apk.sha256`, `apk-metadata.txt`, `signature.txt`.
- Source audit covered Home lifecycle/weather, Dock/catalog, Control Center focus matrix and focus restoration, Settings navigation, manual/system screensaver lifecycle, OTA validation/install, TV Manager package protection and rollback. This is source-level review; it does not establish physical DPAD or visual behavior.
- No UI, new feature, settings, user data, TV Manager action, wallpaper content, network cadence, OTA contract, dependency, SDK, ABI or signing key changes. No Debug APK installed on TV.
- Remaining: no screenshot/DPAD automation, no Android instrumented tests for actual Handler/BitmapFactory/Activity lifecycle, no real offline/DNS/server failure testing, no device RAM/FPS/latency/network measurements. Physical Sber test remains required.


## UI, app management, Settings navigation and screensaver controls — PR #104 / v0.9.17

- Main `b64074ba325d7f6dffd3ebcdbcb97aac6e3750bb`; PR #104 merged. PR CI `50639438492`, Main CI `50639661204`, Publisher `50639964779` all SUCCESS.
- Dock spacing 2 design units; duplicate painted surface/backdrop tint removed. One Dock glass fill now uses the same resting fill token as Home weather/settings pills. Transparent rounded parent remains for clipping only.
- All Apps is a 52%-width panel, maximum four columns. Hidden Apps uses icon-only restore tiles with explicit DPAD links. Long-press menus in Dock/catalog open Android application details; RFTV does not uninstall/disable apps. Package inventory refresh and focus restoration run on return.
- Control Center Input Source and Launcher Settings positions swapped.
- Settings navigation uses vector icons, larger targets/spacing, explicit sidebar up/down links and geometric detail-pane DPAD selection. Horizontal movement stays within a row; left at a row edge returns to sidebar. Close X, duplicate Appearance header card and bottom key hints removed. Applications has two entries. About/OTA content is direct, with stable release check on entry.
- Screensaver source mode (`system` / `launcher`) and RFTV brightness (`-1`/TV default, 10, 50, 100 percent) are persisted. Activity and DreamService apply brightness through Window screenBrightness. When RFTV DreamService is the preferred Android dream, the manual Activity fallback is not scheduled.
- Important limitation: a normal app cannot write protected Secure Dream settings or disable OEM-specific screensavers without privileged permission. Source buttons open Android Dream settings for the user to select TV/System or RFTV. If StarOS does not expose Android Dream settings, configure/disable the OEM saver manually. RFTV brightness only affects RFTV screensaver, not external TV saver.
- New JVM coverage: 3 Settings focus policy cases, 4 screensaver display policy cases, 2 release version comparison cases. CI ran all Unit Tests and Lint successfully. No instrumented Activity/DreamService or physical DPAD test.
- Stable [v0.9.17](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.17), versionCode29. APK 9,714,659 bytes, SHA-256 `79c6414701228997789cb4272bfe3d7091da15c6dfb01620f8a53da0f2243028`; permanent signing certificate `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`, v2 signature. Publisher verified the GitHub APK asset size and digest against the signed CI artifact.
- No new permissions, dependencies, SDK/ABI/native changes or signing changes. TV Manager package-analysis/operation code untouched. No user data or packages modified.


## Merged and released — UI navigation and screensaver dashboard v0.9.18 / PR #106

- PR #106 merged into main `5e170dde7af6bc29e0acf9056ed3eb27a6641f35`. Feature branch `ui/remote-screensaver-regression-v0.9.18` is complete.
- Dock tiles narrowed from 82 to 68 design units; horizontal padding/gap reduced; DockWidthPolicy synchronized; final Dock tile explicitly traps DPAD_RIGHT. Catalog favorites no longer expose Dock reorder commands.
- Central glass fill/highlight alpha halved; focus in Settings/Control Center is outline-only with theme-readable text; selected sidebar/Appearance/wallpaper states use fill without duplicating the focus outline.
- Vertical and horizontal panel DPAD has viewport scrolling fallback. Settings focus scrolls to the geometric target; sidebar keeps focused items visible and section changes reset the viewport. Back uses one-step navigation with a LIFO stack for nested TV Manager screens. MainActivity is singleTask and Home intents route to launcher Home.
- About/System removes duplicate labels. Both screensaver renderers show a 52sp centered clock and current-month calendar, compact weather/rates, full 66-unit headline cards and no bottom hint. Only Back/Home dismisses the RFTV screensaver.
- Rates use JSON plus CBR XML fallback. News uses Google News/RIA/TASS for Russia and Google News/BBC Russian/DW for world, interleaves/deduplicates headlines, refreshes on open and every 15 minutes. Existing cache, last-good values, response cap and cancellation are retained.
- PR CI `50648133591`, Main CI `50648490044` and Publisher `50648796080` all SUCCESS. Stable [v0.9.18](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.18) is published and verified.
- APK `com.rftv.launcher`, versionName `0.9.18`, versionCode `30`, minSdk `24`, targetSdk `28`, compileSdk `35`, no native libraries, v2 signature; size 9,722,591 bytes; SHA-256 `26658dc41f4589bbe15f669438cf5a59d1028c3264f3b721a49a312a57227f35`. Permanent certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` matched. Publisher compared Release assets to the signed CI artifact.
- TV Manager package classification/operations and user data remain untouched; only nested-panel Back navigation changed. No new permission/dependency/SDK/ABI/native change or OTA contract/signing-key change.
- Physical Sber acceptance, screenshots, DPAD, network fallback and actual DreamService behavior remain unverified until owner installs v0.9.18 via OTA.



## PR #109 — merged cleanup and stable v0.9.19

- PR #109 merged to main as `7758595887b4ec45c44e22318f384e9eb953fd7c`; stable v0.9.19 / versionCode31 was published after successful PR/Main CI and signed APK verification.
- MainActivity on the v0.9.19 baseline is 5,767 lines. This is a source-line count, not a performance measurement.
- `ScreensaverDashboardView` owns the common cards, clock/date, calendar and news rendering. ScreensaverActivity and RftvDreamService remain separate entry points and retain their own lifecycle/brightness/key handling.
- All 20 photo wallpapers, local cache, preference keys, favorites/hidden app keys, OTA signature/SHA-256 implementation and TV Manager safety policies were unchanged.
- No physical TV test or RAM/FPS/latency measurement is claimed.

## PR #110 — technical stabilization (merged)

- PR #110 merged into main and shipped as stable v0.9.20/versionCode32. Main CI `50704930652`, signed APK verification and Publisher `50705298768` succeeded.
- Changes cover screensaver lifecycle/system-key delegation, minute-aligned DreamService clock, Settings scale/theme refresh, OTA installer I/O/progress/lifecycle, bounded RSS fetches/title normalization, TV Manager rollback/dynamic protection/asynchronous inventory/cancel behavior, drawing allocation reuse and in-place blur.
- Added JVM coverage for RSS title normalization, in-place blur and Binder-exception rollback decision/transaction behavior.
- Visual design, SharedPreferences keys, SDK levels, dependencies, wallpaper packaging, permanent signing key and physical-device state are unchanged.
- Local Gradle tasks have not been run in the current execution environment (Gradle is unavailable and the repository clone could not resolve GitHub). GitHub Actions PR CI `50681900187` passed `testDebugUnitTest`, `lintDebug`, `assembleDebug`, Debug metadata and 20 wallpaper checks; signed Release verification was skipped as expected for a PR.
- No physical TV test is claimed; the signed Release build and OTA publication were verified as stable v0.9.20.



## PR #111 — UI, App Management and Screensaver v0.9.21 (merged and released)

- PR #111 merged to main as `38e707e1be5e6b5b901c1d83b874cbbdbb7ca3c7`; stable Release [v0.9.21](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.21) published.
- PR CI `50733529978`, Main CI `50733902817`, Publisher `50734264466` all SUCCESS. Main CI passed unit tests, Android lint, Debug build/metadata, all 20 wallpaper checks and signed Release verification.
- Signed APK: package `com.rftv.launcher`, versionName `0.9.21`, versionCode `33`, minSdk `24`, targetSdk `28`, compileSdk `35`; ABI-independent, APK Signature Scheme v2; size 8,029,535 bytes; SHA-256 `14e28e73479443d17bdc46c63b76b8d3b64a3127a918003c68e3556b2d4ae310`.
- Permanent certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` matched; all four Release assets are present, stable, and the APK asset digest matches the verified CI artifact.
- Dock/App actions, Settings All Apps table, Hidden Apps long-press restore, Settings header/card cleanup, About rename, focus-driven Settings scroll, shared light/dark glass opacity, CBR rates fallback and seven-item news changes are in stable.
- TV Manager package-operation implementation, OTA verification/signing key, SDK/ABI, dependencies, SharedPreferences keys and user data were not changed.
- Owner physical installation/acceptance of v0.9.21 remains pending.
