# RFTV UI inventory and first-pass design audit

Audit date: 2026-12-18  
Inventory baseline: `main` at `c76920687cecc51edfc0b2f2a06e7d8dc41b1fab` (after PR #67 merge). UIA-01 through UIA-04 are implemented in main. PR #67 merge SHA is `c76920687cecc51edfc0b2f2a06e7d8dc41b1fab`; PR CI `50055664454`, push CI `50055653591`, and Main CI `50059508105` passed. Main CI included Source tests and Debug verification plus Signed Release APK verification. The verified main APK was versionName `0.9.6` / versionCode `18`, package `com.rftv.launcher`, ABI-independent, SHA-256 `c6963f7fb3f2f7a099ac90b547266e7d0a2ef047f1785967e5ce71c5ab891b15`, signed with the persistent certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`. Stable Release v0.9.6/versionCode 18 remains current pending v0.9.7 release preparation. No physical display inspection was performed.  
Scope: source-level inventory and static theme/token review. No physical display inspection was performed. No production code was changed by this audit.

## 1. Application entry points and screen map

The UI is implemented programmatically with Android Views. There are no XML screen layouts under `app/src/main/res/layout`.

### Manifest entry points

- `.MainActivity`: HOME / DEFAULT and LEANBACK_LAUNCHER; landscape.
- `.ScreensaverActivity`: manually launched full-screen screensaver Activity; landscape.
- `.RftvDreamService`: Android DreamService entry point, gated by OS/firmware availability and user selection in system settings.
- `.OtaInstallReceiver`: internal receiver for OTA installation result.
- Shizuku provider and AIDL shell service support TV Manager operations; they are not user-facing screens.

### MainActivity screens and overlays

| Screen / surface | Main implementation | Entry / role |
|---|---|---|
| Home scene | `showHome`, `applyHomeScene`, `activatePhotoWallpapers` | Main launcher surface: layered photo scene, clock/date, weather pill, top actions and Dock |
| Dock | `buildDockContent`, `buildAppRow`, `updateDockTooltip` | Favourite apps, launch, focus and tooltip |
| Control Center | `showControlCenter`, `closeControlCenter`, `controlTile` | Right-side quick controls and shortcuts |
| Weather details | `showWeather` | Current weather and five-day forecast panel |
| Generic glass panel | `showPanel` | Shared panel shell/header/body/close behavior |
| Settings hub | `showLauncherSettings` | Sidebar and right content area |
| Appearance settings | `showAppearanceSettings` | Theme and visual settings |
| Dock settings | `showDockSettings` | Existing Dock size/proportion controls |
| Screensaver settings | `showScreensaverSettings` | Existing screensaver timer/settings |
| App settings | `showAppSettings` | Existing catalogue/favourite/hidden-app settings |
| Wallpaper quick settings | `showWallpaperQuickSettings` | Existing wallpaper selection and carousel controls |
| Wallpaper picker | `wallpaperPicker`, `addWallpaperSettings` | Existing day/night wallpaper selection |
| App catalog | `showAppCatalog` | Installed-app grid and launch |
| Hidden apps | `showHiddenApps`, `showHiddenAppsPage` | Hidden-app management |
| App action dialog | `showAppActions` | Favourite/order/hide actions; Android AlertDialog |
| Diagnostics | `showDiagnosticsScreen` | Overlay open timing and memory diagnostics |
| About / OTA | `showAboutSystem`, `downloadLatestAndInstall`, `showPanel` | Version and updater status/actions |
| TV Manager hub | `showTvManager` | Device/package/cleanup navigation |
| TV device information | `showTvDeviceInfo` | Device and firmware facts |
| Package list | `showTvPackages` | Installed package classification/search |
| Package details | `showTvPackageDetails` | Per-package explanation and supported operations |
| ADB diagnostics | `showTvAdb` | ADB state/capability information |
| Cleanup overview | `showTvCleanup` | Safe candidate/profile overview |
| Automatic cleanup | `showTvAutomaticCleanup` | Existing automatic profile flow; safety checks required |
| Manual cleanup | `showTvManualCleanup` | Existing manual selection flow |
| Disabled packages | `showTvDisabledPackages` | Existing state/recovery view |
| Operation log | `showTvOperationLog` | Existing operation history |
| TV Manager profile | `showTvManagerProfile` | Existing profile detail |
| TV Cleaner | `showCleaner` | Existing user-app uninstall entry; Android confirmation remains authoritative |

### Separate screensaver surfaces

- `ScreensaverActivity.buildScreen`: manually launched dashboard screen.
- `RftvDreamService.buildScreen`: system DreamService presentation.
- Shared repositories/session: `ScreensaverDashboardRepository`, `ScreensaverSession`, `RftvWeatherRepository`.

### Shared UI and policy components

- `RftvDesignSystem.kt`: color, spacing, alpha, radius, elevation, size, motion tokens; theme-aware surface helpers.
- `RftvGlassClockTextView.kt`: glass clock text shader/rim.
- `RftvControlIconView.kt`: vector icons for Control Center.
- `DockTooltipDrawable.kt`: floating Dock label.
- `GlassBackdrop.kt`: low-resolution snapshot blur.
- `RftvHomeSceneSpec.kt`, `ClockContrastPolicy.kt`, `DockWidthPolicy.kt`, `OverlaySnapshotSizing.kt`, `AppCatalogPolicy.kt`, `CatalogReturnPolicy.kt`, `SettingsNavigationSpec.kt`: presentation/navigation policies.
- `OverlayDiagnosticsStore.kt`: diagnostics persistence.
- TV Manager policies/controllers: `PackageAnalysisPolicy`, `PackageChangePolicy`, `PackageOperationPolicy`, `TvManagerProfiles`, `TvManagerOperationStore`, `TvManagerPackageController`, `TvManagerShellService`, `TvManagerShizukuBridge`, `AdbAccessDiagnostics`.
- OTA: `OtaInstallReceiver.kt` and OTA methods in MainActivity.

### Resource surfaces

- `drawable/rftv_dialog_glass.xml`: Android dialog glass background.
- `values/colors.xml`, `values/styles.xml`: app-action dialog palette/theme.
- `drawable/rftv_banner.xml`: launcher banner.
- `xml/rftv_dream.xml`: DreamService metadata.
- No XML screen layouts; the screens are assembled in Kotlin.

## 2. Existing design-system coverage

`RftvDesignSystem.kt` already defines:
- semantic light and dark text/surface palettes;
- panel, Dock, Control Center, Settings shell/sidebar/navigation, card and interactive surfaces;
- spacing, glass alpha, radii, elevation, sizing and motion tokens;
- theme-aware helpers for text and reusable surfaces;
- responsive width helpers for Control Center and Settings sidebar.

The system is substantial, but not yet universal: some drawable/resource and Home-specific colors bypass the semantic palette. A literal color is not automatically a defect (some scene overlays intentionally preserve contrast); each occurrence must be classified by role before migration.

## 3. Confirmed visual inconsistencies / audit findings

Resolution status: **UIA-01 fixed** by PR #66 (merge `83afd8f31251eb43abb80c829579f2320e95ed86`); **UIA-02 fixed** by PR #59 (`b04a220cde3671e37914f86506c184bc0b766405`); **UIA-03 fixed** by PR #61 (`a07c6e37671472cbd3d5bc0525ac30001ffb23d2`); **UIA-04 fixed** by PR #67 (merge `c76920687cecc51edfc0b2f2a06e7d8dc41b1fab`). PR CI `50055664454`, push CI `50055653591`, and Main CI `50059508105` passed. Main CI verified the signed Release APK. Physical TV visual/DPAD acceptance remains outstanding. UIA-05 and UIA-06 are deferred audit items, not release blockers. No physical TV validation is implied.

Severity describes visual consistency risk, not a runtime crash.

### UIA-01 — Dock tooltip is dark-only — FIXED by PR #66

- File: `app/src/main/java/com/rftv/launcher/DockTooltipDrawable.kt`
- Evidence: fill is fixed to `0xEB1C1E24`; border fixed to `0x2EFFFFFF`; the constructor receives no theme.
- Impact: in light theme, the Dock name tooltip remains a dark bubble while other Dock surfaces switch to the porcelain palette. This may be a deliberate contrast choice, but currently it is not expressed as a semantic theme variant and cannot be tuned consistently.
- Priority: P2.
- Resolution: PR #66 merged at `83afd8f31251eb43abb80c829579f2320e95ed86`. Semantic light/dark fill, stroke and text tokens are defined in `RftvDesignSystem`; `DockTooltipDrawable` consumes resolved colors; `MainActivity` applies the active theme at creation and display. `DockTooltipThemeTest` checks both token sets and WCAG contrast after compositing translucent fills over black and white backdrops; minimums are 13.20:1 (dark) and 13.52:1 (light). PR CI `50035906058` and main CI `50036340303` passed. DPAD/focus/visibility/positioning were preserved. Physical TV visual/DPAD acceptance remains outstanding.

### UIA-02 — Theme glyph fill ignores its dynamic tint — FIXED by PR #59

- File: `app/src/main/java/com/rftv/launcher/RftvControlIconView.kt`
- Evidence: `setTint(color)` changes the instance `paint`, but `drawTheme()` creates a separate `fill` Paint using fixed `ColorTokens.CONTROL_CENTER_ICON`.
- Impact: the filled half of the theme icon can remain the dark-theme icon color when the rest of the glyph is tinted for the light theme/focus state.
- Priority: P1 (small, directly reproducible code-path mismatch).
- Resolution: `drawTheme()` now takes the fill color from the current instance `paint.color` through `RftvControlIconTintPolicy`; `RftvControlIconTintPolicyTest` covers light/dark × focused/unfocused. CI run `50021086845` passed. No physical TV validation is implied.

### UIA-03 — App-action AlertDialog theme parity — FIXED

- Files: `app/src/main/res/values/colors.xml`, `app/src/main/res/values/styles.xml`, `app/src/main/res/drawable/rftv_dialog_glass.xml`, use in `MainActivity.showAppActions`.
- Evidence before the fix: `RftvDialogTheme` defined white primary/secondary text and a dark glass gradient, and `showAppActions` explicitly wrapped the AlertDialog in that theme. The light variant did not exist. This condition was corrected by PR #61; current implementation and CI evidence are recorded below.
- Impact: the app action menu does not follow the active light theme, unlike the rest of the launcher surfaces.
- Priority: P1.
- Fixed by PR #61 (merge `a07c6e37671472cbd3d5bc0525ac30001ffb23d2`; CI run `50028855355`): `showAppActions()` selects `RftvDialogTheme` or `RftvDialogThemeLight` through `RftvDialogThemePolicy` using the launcher's manual/automatic `isDarkTheme()` decision. The light variant retains the Material AlertDialog interaction and rounded layered porcelain-glass treatment. Unit tests cover both style mappings; unit tests, Android Lint, Debug build, Debug metadata, 20 wallpaper checks and diagnostics upload passed. Existing DPAD/OK, Back/dismiss and focus-return code paths were preserved rather than rewritten. Physical DPAD/TV visual validation remains outstanding. Do not globally restyle Android system dialogs.

### UIA-04 — Home weather pill uses hard-coded dark glass colors

- File: `app/src/main/java/com/rftv/launcher/MainActivity.kt`, Home weather creation/focus listener near lines 1114–1129 on audited base.
- Evidence on main baseline `83afd8f31251eb43abb80c829579f2320e95ed86`: resting surface `0x7A171B22`, focused surface `0xC8FFFFFF`, white resting text/icon and fixed near-black focused text/icon are inline in the Home focus listener.
- Impact: the weather action stays dark-glass regardless of selected light/dark theme while surrounding Home/Dock surfaces change. The pill must remain a translucent photo-overlay action, not become an opaque card.
- Priority: P2.
- Implemented and merged by PR #67, merge SHA `c76920687cecc51edfc0b2f2a06e7d8dc41b1fab` (feature source commit `2925e94147c25828cb0640c3aefb82fd0991929b`). Explicit light/dark resting/focused fill, stroke-alpha and text tokens are defined in `RftvDesignSystem`; label and icon share the resolved state color. `HomeWeatherPillThemeTest` verifies token mapping, translucent fills and WCAG AA contrast after compositing over black and white photo extremes. Existing 26dp radius, 66dp height, padding, click action, focus scale and listener behavior are preserved. Also fixed multiline weather placeholder newline behavior. PR CI `50055664454`, push CI `50055653591`, and Main CI `50059508105` passed. Main CI verified the signed Release APK; stable v0.9.6 still needs the versionCode bump/release path to deliver this change to the TV. Physical TV visual/DPAD acceptance remains outstanding.

### UIA-05 — Remaining one-off color literals need role classification

- File: `app/src/main/java/com/rftv/launcher/MainActivity.kt`.
- Evidence on audited base: wallpaper fallback gradients (around 688), Home overlay/date contrast (1097, 1124, 1128–1129, 1139, 1172, 1175), diagnostics progress tint (1834–1835), a system-info label (2022), and Settings navigation label colors (2488–2489).
- Impact: palette changes may not propagate consistently; some literals are intentionally scene-specific and should stay separate.
- Priority: P2 audit item, not an instruction to replace all literals.
- Follow-up: annotate/classify each as scene treatment, semantic state, status color or accidental duplicate. Migrate only accidental duplicates.

### UIA-06 — Screensaver theme parity is not yet demonstrated

- Files: `ScreensaverActivity.kt`, `RftvDreamService.kt`, `RftvDesignSystem.kt`.
- Evidence: screensaver uses a dedicated dark gradient and dedicated text/glass tokens; no light/dark selection path was confirmed in this static pass.
- Impact: may be intentional (ambient screensaver is consistently dark), but this is not yet documented as a product rule.
- Priority: P3.
- Follow-up: confirm desired invariant. If screensaver is intentionally always dark, document and test it rather than forcing launcher theme into it.

## 4. Test coverage inventory

Existing unit tests include:
- design system: `RftvDesignSystemTest`;
- Home scene and clock contrast: `RftvHomeSceneSpecTest`, `ClockContrastPolicyTest`;
- Dock width: `DockWidthPolicyTest`;
- backdrop and sizing: `GlassBackdropTest`, `OverlaySnapshotSizingTest`;
- catalogue return/policy: `AppCatalogPolicyTest`, `CatalogReturnPolicyTest`;
- Settings navigation: `SettingsNavigationSpecTest`;
- weather and wallpaper source/repository: `RftvWeatherRepositoryTest`, `WallpaperImageUrlsTest`;
- screensaver state/data: `ScreensaverSessionTest`, `ScreensaverDashboardRepositoryTest`;
- TV Manager safety policies/state: `PackageAnalysisPolicyTest`, `PackageChangePolicyTest`, `PackageOperationPolicyTest`, `TvManagerProfilesTest`, `OverlayDiagnosticsStoreTest`.

There are no instrumented/UI screenshot tests in the audited source tree. Unit tests cannot establish actual TV visual quality or full OEM DPAD behavior.

## 5. Recommended implementation order

1. UIA-01 Dock tooltip semantic theme variant — DONE (PR #66).
2. UIA-04 Home weather action semantic photo-overlay tokens — DONE (PR #67, merge `c76920687cecc51edfc0b2f2a06e7d8dc41b1fab`).
3. Next product step: deliver UIA-04 in stable v0.9.7, then validate on the target TV and fix concrete findings.
4. UIA-05 remaining color literals and UIA-06 screensaver theme parity — DEFERRED; neither is a release blocker. Resume only if a real defect or agreed design decision makes it valuable.

UIA-02 and UIA-03 are implemented and covered by CI. UIA-03 still requires physical visual/DPAD acceptance as part of the target-TV checklist.

Keep one logical change per PR. No new user-facing feature or screen is proposed. All findings are source-level; validate the result on a signed Release build and the target TV before claiming physical acceptance.
