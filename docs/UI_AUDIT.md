# RFTV UI inventory and visual cohesion audit

Current stable baseline: [v0.9.27](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.27), versionCode 39, main c670dbce78531f31061996b5a8fb42367cc041b7. PR #129 merged. Main CI 50842943744 and Publisher 50843553041 succeeded; stable APK is ABI-independent and signed by the permanent certificate. PRs #126–#128 are included in v0.9.27. Physical TV acceptance remains pending. The current source-level audit and verification boundaries are recorded at the end of this document.
Current stable baseline: PR #125 merged as `c4fb9d52705a156dd0715465dd9e4ec856b66d91`; stable v0.9.26/versionCode38 is published and verified. PR #126 merged as `a130db01db0c8a0aa4fab35e0925f0f1a82383f0`; PR CI `50836274187`, Main CI `50836752896` and Publisher `50837425562` succeeded (Publisher skipped duplicate v0.9.26 release). PR #127 merged as `092dd17e1ae785cfac6844e3cf72150a19e0191f`; PR CI `50838269000`, Main CI `50838825567` and Publisher `50839452387` succeeded (Publisher skipped duplicate v0.9.26 release). APK is ABI-independent and signed by the unchanged permanent certificate. MainActivity owns six distinct Activity executors; all six have explicit shutdown paths in `onDestroy`. The independent screensaver dashboard repository also owns a process-lifetime shared executor. Physical TV acceptance remains pending OTA installation. PR #15 is untouched. PR #128 merged as `83e62e0a0ebed50e39043349d471574a2c7463c5`; PR CI `50840400327`, Main CI `50841070145` and Publisher `50841621459` succeeded (Publisher skipped duplicate v0.9.26 release).

This document is a chronological source-level audit. Earlier entries retain the status recorded at their audit date; current v0.9.27 state supersedes candidate/pending wording in historical sections. See the latest audit entry at the end for the current baseline.
PR #85 merge commit: `3e6f5c77e3a0e35188e2c5c9a9f00a7300d16680`. PR CI `50606027486`, Main CI `50606242888`, post-doc Main CI `50606948735` and Publisher `50607167693` succeeded.  
This document separates source-level findings from physical TV acceptance. The earlier independent audit was documentation-only; the v0.9.25 user-facing corrections are recorded below and in the Sber acceptance checklist.

## 1. v0.9.25 UI acceptance corrections — PR #123

The following source changes are implemented and passed Main CI / signed Release verification. They are **not yet physically accepted** on the Sber TV; see `DEVICE_TESTING.md`.

- Control Center theme changes invalidate the old wallpaper image before capturing glass blur; after the full wallpaper is delivered, the overlay is rebuilt and restores focus to the theme tile.
- Input source selection uses a compact native list of actual selectable TV Input services; no synthetic HDMI entries are created when the OEM does not expose them.
- Control Center «Настройки ТВ» title wraps instead of truncating; source icon is clarified.
- Screensaver news row height accounts for card padding and section heading so the last news row fits.
- Light Settings sidebar labels use the primary text token for contrast. Appearance/System DPAD navigation now excludes scroll containers from action targets, falls back to Android focusSearch, and scrolls the target into view.
- Secondary panels no longer render visible Back/Close buttons. Hardware Back remains the navigation mechanism. All Apps/Hidden Apps suppress duplicate titles; All Apps focuses its first loaded item.
- App-row focus no longer scales into the adjacent settings gear.
- TV Manager has three entry sections: Automatic cleanup, Manual cleanup, TV data. Manual packages show icons, traffic-light state, enabled/disabled status and GREEN → YELLOW → RED ordering. Automatic cleanup remains a preview and does not act on entry.
- TV data exposes system information, local ADB connection and verified bulk restoration of RFTV-owned snapshots only. Pre-disabled packages are not re-enabled.
- Test coverage: existing light Settings navigation assertion was updated to require primary text in light mode; CI passed 168 JVM unit tests, Android Lint and Debug verification. Signed Release verification passed with the permanent certificate.

## 2. Existing design-system coverage

`RftvDesignSystem.kt` already defines:
- semantic light and dark text/surface palettes;
- panel, Dock, Control Center, Settings shell/sidebar/navigation, card and interactive surfaces;
- spacing, glass alpha, radii, elevation, sizing and motion tokens;
- theme-aware helpers for text and reusable surfaces;
- responsive width helpers for Control Center and Settings sidebar.

The system is substantial, but not yet universal: some drawable/resource and Home-specific colors bypass the semantic palette. A literal color is not automatically a defect (some photo overlays intentionally preserve contrast); each occurrence must be classified by role before migration.

`RftvDesignSystem.kt` also defines a resolution-independent 960×540 design grid:

- `designScalePx(widthPx, heightPx)` uses `min(maxDimension / 960, minDimension / 540)`, matching the donor's physical design-grid principle.
- `px(context, value)` scales layout/radius/spacing units against the display resolution, not the OEM's density setting.
- `sp(context, value)` converts design units into Android SP while preserving the user's font scale.
- Logical screen width/height helpers keep width policies consistent across 720p, 1080p and 4K.
- MainActivity, DockTooltipDrawable, ScreensaverActivity, RftvDreamService and the glass clock use the shared conversion.

The system is not yet a claim of pixel-perfect tvOS parity. It is an RFTV design grid and semantic palette, tested at source level. Remaining photo-specific and status/risk colors must be classified by role rather than indiscriminately replaced.

## 3. Confirmed visual inconsistencies / audit findings

Resolution status: UIA-01–04 are fixed in merged PRs #59/#61/#66/#67 and shipped by v0.9.7; UIA-05 color-role cleanup and UIA-06 sizing foundation shipped in v0.9.9; UIA-07 global design grid shipped in v0.9.9; UIA-09–13 shipped across v0.9.10–v0.9.13; UIA-14–18 shipped in v0.9.12–v0.9.13; UIA-19 shipped in v0.9.14; UIA-20 shipped in v0.9.15. Physical acceptance of the current UI on Sber remains pending. Earlier CI run IDs in individual findings are historical implementation evidence, not the current main CI.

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

### UIA-04 — Home weather pill semantic theme tokens — FIXED / RELEASED v0.9.7

- File: `app/src/main/java/com/rftv/launcher/MainActivity.kt`, Home weather creation/focus listener near lines 1114–1129 on audited base.
- Evidence on main baseline `83afd8f31251eb43abb80c829579f2320e95ed86`: resting surface `0x7A171B22`, focused surface `0xC8FFFFFF`, white resting text/icon and fixed near-black focused text/icon are inline in the Home focus listener.
- Impact: the weather action stays dark-glass regardless of selected light/dark theme while surrounding Home/Dock surfaces change. The pill must remain a translucent photo-overlay action, not become an opaque card.
- Priority: P2.
- Implemented and merged by PR #67, merge SHA `c76920687cecc51edfc0b2f2a06e7d8dc41b1fab` (feature source commit `2925e94147c25828cb0640c3aefb82fd0991929b`). Explicit light/dark resting/focused fill, stroke-alpha and text tokens are defined in `RftvDesignSystem`; label and icon share the resolved state color. `HomeWeatherPillThemeTest` verifies token mapping, translucent fills and WCAG AA contrast after compositing over black and white photo extremes. At merge, the pill used 26dp radius and 66dp height. Visual cohesion v1 deliberately recalibrates it to the shared 28dp button radius and 66dp height, with a 28dp weather glyph; the click action, padding model, focus listener and return behavior remain unchanged. The multiline placeholder fix is retained. Stable v0.9.7 now delivers UIA-04; the owner installed it but reports that the overall visual quality is still unsatisfactory. Physical visual acceptance is therefore not confirmed.

### UIA-05 — Remaining one-off color literals need role classification — BASELINE REVIEWED; NO BLANKET MIGRATION

- File: `app/src/main/java/com/rftv/launcher/MainActivity.kt`.
- Semantic roles now cover Home edge/date/weather shadows, Dock and overlay backdrop tint, panel backdrop gradient/fallback, Control Center metric progress, Settings navigation text, and theme-aware search-field fills.
- Wallpaper palette values and photo-specific contrast overlays remain intentionally photo-specific. Risk colors and permission states remain data/status-driven and must not be collapsed into generic theme colors.
- The previous hard-coded Settings navigation label/icon colors and diagnostics body text were moved to semantic theme resolution.
- Remaining one-offs require classification only when they affect visual consistency; do not replace all literals indiscriminately.
- Status: semantic implementation shipped in stable v0.9.7 and remains in current main. Physical visual acceptance is not claimed.

### UIA-06 — Screensaver sizing parity — SOURCE IMPLEMENTED; PHYSICAL ACCEPTANCE PENDING

- Files: `ScreensaverActivity.kt`, `RftvDreamService.kt`, `RftvDesignSystem.kt`.
- Both screensaver renderers now use the same 960×540 display grid for layout units and text sizing as MainActivity. The existing dark ambient presentation is intentionally retained; launcher light/dark theme is not forced onto the screensaver.
- Shared 960×540 sizing shipped in v0.9.9. Physical readability/contrast validation remains pending. Burn-in clock drift is a separate unimplemented product requirement, not covered by this sizing fix.

### UIA-07 — Global visual cohesion and density-independent geometry — DONE

- Donor review: tvOS Launcher source `src/com/techgenius/tvoslauncher/Ui.java` and screenshots `screenshots_en/Home.png`, `screenshots_en/controlpanel.png`, `screenshots_en/Setting1.png`. The useful ideas are the 960×540 design grid, clear photographic Home, luminous translucent Dock rim, large readable focus, consistent type hierarchy, and compact right-side Control Panel. No donor screen hierarchy or functionality is being copied.
- RFTV baseline: `MainActivity.dp()` used Android density while TextView sizes were passed as SP directly. This did not provide a stable physical design grid across TVs. Several dark surfaces also had 76–79% opacity, with additional backdrop scrims; generic focus scale was 1.035 and Dock scale 1.13.
- Delivered through PR #69 and the follow-up clock/Dock fixes in PR #70; stable v0.9.9 is published from main `7b5e56a41eb0360274dd2e14fb3806ef036e8ddf`.
- Implementation: central 960×540 resolution scaling for layout and text; density-independent conversion while respecting user font scale; common scale in MainActivity, DockTooltipDrawable, screensaver Activity, DreamService and glass clock.
- Material calibration: reduced opacity of dark panels/Settings/Control Center; brighter glass rim/highlights; increased backdrop saturation/brightness while retaining the existing asynchronous low-resolution blur; reduced excess backdrop tint; refined Dock, tile, Settings navigation and type sizes; unified generic/Dock/Control Center focus scales.
- Semantic roles: navigation colors, search field fills, Home photo-edge/date/shadow, backdrop tint, metric progress and fallback colors moved into the design system. Intentional wallpaper and risk/status colors remain separate.
- Scope guard: no screen tree, navigation order, feature, app action or settings persistence is changed. Existing Dock SeekBar controls gain explicit DPAD_LEFT/RIGHT handling; focus navigation and surrounding navigation order remain unchanged.
- Tests added/updated for 720p/1080p/4K scaling, density conversion, semantic navigation colors and backdrop alpha. Main CI and the signed v0.9.9 Release publisher passed. Owner confirmed the installed release works; no per-screen screenshot matrix is recorded.

### UIA-08 — Home clock typography and contrast — FIXED / RELEASED v0.9.9

- Evidence: the earlier Home clock used a custom textured glyph renderer and wallpaper-dependent contrast sampling.
- Owner feedback from Sber SDX-50U4123B: clock readability over photography needed improvement.
- Change in PR #70: render the time as a regular TextView with a clean near-white fill and a restrained dark shadow; keep the clock above decorative photo treatments.
- Keep the existing clock position, time/date update path and Home hierarchy. No new clock settings or features.
- Validation: PR #70 merged, Main CI and signed v0.9.9 Release publisher passed. Device acceptance was recorded for the release; no additional claims about individual screen/DPAD checklist items are made.
### UIA-14 — Dock spacing, focus and remote-driven ordering — IMPLEMENTED / RELEASED v0.9.12

- Owner feedback after installing v0.9.11: Dock app tiles are too far apart; both the app icon and the whole Dock tile appear focused; long-OK should expose remove/reorder actions.
- Implementation on `ui/dock-catalog-controlcenter-polish`: Dock tile width is reduced to 82 design units and horizontal gap to 4; `DockWidthPolicy` uses matching geometry and a two-tile minimum.
- The focused app keeps its existing rounded icon outline, while the whole Dock tile no longer draws a second focus surface. The All Apps action uses a dedicated four-tile vector glyph rather than a text character.
- Long-OK on a Dock app opens Move / Remove from Dock. Move mode raises the selected tile, shows a position hint, accepts DPAD_LEFT/RIGHT to preview ordering, OK to save and Back to cancel. The existing persisted favorite package order is reused; removing an app does not hide it from the app catalog.
- Preserve the All Apps action even when Dock membership becomes empty. No app is deleted and no user data is removed.
- Included in stable v0.9.12 after Main CI and signed Release verification. Owner installed v0.9.12; no detailed physical acceptance of reorder/remove is claimed.

### UIA-15 — Adaptive app catalog grid — IMPLEMENTED / RELEASED v0.9.12

- Owner feedback: large catalogs should show up to 6 columns × 4 rows and scroll vertically beyond the first viewport; small catalogs should expand across the available panel rather than retaining an unnecessarily sparse fixed grid.
- `AppCatalogPolicy` now selects a balanced column count based on app count, capped at 6. Tile height and icon size expand when the catalog contains fewer rows; dense catalogs retain compact 100-unit tiles and scroll beyond four rows.
- Preserve app sorting, icon cache, long-OK actions, click-to-launch, DPAD focus graph, scroll-into-view and return focus.
- Tests cover column caps, row counts, sparse tile/icon expansion and dense-grid sizing. Included in stable v0.9.12; detailed physical catalog/DPAD acceptance remains pending.

### UIA-16 — Control Center glyph initial tint — IMPLEMENTED / RELEASED v0.9.12

- Owner feedback: settings glyphs are not visible until focused and then remain visible after focus leaves.
- Root cause: `RftvControlIconView` defaults to the dark-theme white tint; `makeTile` only applied a theme-aware tint from the focus listener, so no correct resting tint was set at construction.
- The initial tint is now assigned when each glyph is created. Subtitle labels are tagged and restored to the secondary semantic text color when focus leaves; focused states continue using the shared focus color.
- Included in stable v0.9.12 after CI and signed Release verification. The current v0.9.13 pass separately corrects resting border consistency and simplifies two tile labels.

### UIA-17 — Full-screen weather forecast — IMPLEMENTED / RELEASED v0.9.12; VISUAL REFINEMENT IN v0.9.13

- Owner clarified the desired behavior: the Home weather pill stays exactly as it is; selecting it opens a full-screen weather window, matching the previously discussed RFTV weather sketch.
- The window uses the existing `RftvWeatherRepository`: Open-Meteo → MET Norway → wttr.in, shared 15-minute cache, and stale-cache fallback. Do not introduce a second provider stack or change the Home pill.
- Current conditions are presented as a prominent hero: city, temperature, condition, feels-like temperature, humidity and wind. A five-day forecast is shown as five compact cards with day/date, a vector weather glyph, condition and max/min temperatures.
- New `RftvWeatherIconView` draws simple vector glyphs for clear/partly-cloudy/cloud/fog/rain/snow/storm; this avoids OEM emoji-font differences and has no external image/network dependency.
- `showPanel` supports an opt-in full-screen layout used only by weather; other panels retain their previous dimensions. In v0.9.13 the weather panel hides its generic title/Back header, relies on the remote Back key, and receives more bottom inset/scroll room to prevent the lower edge from being cut off.
- The owner installed v0.9.12 and reports the weather layout is structurally good but visually weak, with the bottom boundary clipped. The v0.9.13 pass refines forecast card sizing/spacing and keeps the existing asynchronous request/cache behavior.
- v0.9.12 source and Release gates passed. v0.9.13 Main CI and Publisher passed and the owner installed it. The owner has not yet confirmed the complete weather/DPAD checklist.

### UIA-18 — Owner feedback after v0.9.12: visual and remote-control polish — IMPLEMENTED / RELEASED v0.9.13

Baseline: owner installed stable v0.9.12 and reported the overall appearance is substantially closer to usable, then identified the following specific issues. The v0.9.13 branch addresses only these items:

- Dock: the rounded outer surface contains full-size photo/tint layers; clip these layers to the rounded Dock outline to remove square translucent corner leaks.
- Home clock/date: move the lockup into the same top row as the weather pill, use the same 66-unit widget height, and use dedicated 42sp/16sp Home typography tokens. Preserve the existing 88sp/18sp screensaver tokens so the Home adjustment cannot shrink the screensaver clock.
- Weather: remove the generic "Погода" title and visible Back control; remote Back remains the only close action. Increase forecast-card breathing room and bottom scroll inset to avoid the clipped lower edge; focus the otherwise control-free ScrollView and route vertical DPAD to it so the forecast remains scrollable on shorter TVs; preserve the existing weather repository/cache/fallback.
- Control Center: remove the subtitle under Screensaver; use a clear gear glyph and the two-line label "Настройки лаунчера". Resting tile outlines must already be visible before focus and must return to the same resting appearance after focus leaves.
- Settings remote navigation: the Activity-level DPAD router previously intercepted LEFT before the focused Dock SeekBar could process it. Route LEFT/RIGHT to the focused SeekBar before Settings sidebar shortcuts, and update Dock width/height labels live while adjusting.
- Settings focus clipping: allow scaled focused items to draw outside their immediate scroll child bounds while keeping the parent panel geometry unchanged.
- Wallpaper carousel: replace per-wallpaper text toggle with an empty/filled circular marker over the photo. OK on the photo toggles carousel inclusion; the separate caption remains the explicit action for selecting the current wallpaper. After either action, restore focus to the same photo/caption and preserve the Settings detail scroll position.
- Screensaver settings: remove the separate sidebar entry and place timeout choices plus system Dream Service access under Appearance. Update the shared section glyph list and tests to four visible sections. After changing an interval, restore focus to that interval chip and retain the detail scroll position.
- TV Manager is intentionally unchanged. No package analysis, permissions, profiles, or system actions are modified.

Validation: PR #82 was merged to main at `ae41851ab2aa72827e0cf6790b8f04c07000056a`; Main CI `50599473468` and Publisher `50599684601` passed. Stable v0.9.13 / versionCode 25 was published and installed. The owner has physically confirmed the dark Dock appearance and provided a light-theme regression report; the remaining full screen/DPAD checklist is not yet accepted.

## 4. Test coverage inventory

Current JVM unit-test classes found under `app/src/test`:

- App/catalog: `AppCatalogPolicyTest`, `CatalogReturnPolicyTest`, `PackageChangePolicyTest`.
- Design/UI policy: `RftvDesignSystemTest`, `DockTooltipThemeTest`, `DockWidthPolicyTest`, `HomeWeatherPillThemeTest`, `RftvControlIconTintPolicyTest`, `RftvDialogThemePolicyTest`, `SettingsNavigationSpecTest`.
- Backdrop/diagnostics: `GlassBackdropTest`, `OverlaySnapshotSizingTest`, `OverlayDiagnosticsStoreTest`.
- Home wallpaper: `WallpaperCarouselPolicyTest`, `WallpaperImageUrlsTest`.
- Network/cache/screensaver: `RftvWeatherRepositoryTest`, `ScreensaverDashboardRepositoryTest`, `ScreensaverSessionTest`.
- TV Manager: `PackageAnalysisPolicyTest`, `PackageOperationPolicyTest`, `TvManagerProfilesTest`.
- TV input picker: `TvInputSourcePolicyTest`.

CI additionally runs Android Lint, Debug build/metadata and wallpaper asset checks; main CI builds and verifies the signed Release APK and Publisher verifies/publishes the Release artifact.

There are no instrumented/UI screenshot tests or automated DPAD traversal tests in the audited source tree. Unit tests cannot establish actual TV visual quality, OEM source switching, or full remote focus behavior.

## 5. Historical acceptance order (v0.9.17; superseded)

v0.9.17 checklist is historical. Current owner acceptance is stable v0.9.19; use [DEVICE_TESTING.md](../DEVICE_TESTING.md) and section 17 below. Do not install Debug APK.
2. Validate Home/Dock opacity and spacing, half-screen All Apps, Hidden Apps restore, long-press app details, Control Center order, Settings layout and DPAD/OK/Back on Sber.
3. Test screensaver source selection and brightness. Android Secure Dream/OEM screensaver configuration may require manual TV settings; do not claim the launcher silently disables a system saver.
4. Verify About's automatic stable-release check and OTA state, then confirm settings survive the update.
5. Keep TV Manager read-only during this first acceptance pass. Only prepare focused fixes from observed defects; do not redesign or add sections without approval.
6. Remaining one-off color literals are not a cleanup target by themselves; migrate only when a specific visual inconsistency is established.

All source-level fixes and stable releases remain distinct from physical acceptance. No instrumented/UI screenshot or OEM remote tests currently exist in CI.


## 6. Dead-code cleanup boundary (2026-12-18)

The v0.9.19 cleanup removes only verified unused implementation and packaging paths. The 20 photo wallpapers, their local cache, current clock/date styling, active Dock tokens and all user-facing flows remain. CI must validate all 20 bundled photographs and legal notices. This cleanup is not a visual redesign and must not change rendered output.


### UIA-09 — Home clock weight, scale and alignment — RELEASED v0.9.10
- Owner feedback (2026-12-18): the clock font is too bold; clock should be smaller and move into the upper-left quarter; weekday and date should sit to its right on two lines instead of below.
- Baseline: `MainActivity.kt` used a centered vertical stack, 132sp `sans-serif-medium` time and a single-line date.
- Proposed implementation: system `sans-serif-light` typeface (Android Roboto Light; no proprietary SF Pro asset), 88sp time, 18sp two-line weekday/date, horizontal row anchored at 64/104 units on the 960×540 grid. Keep the existing white/photo-safe treatment with a restrained shadow.
- Scope: only Home clock/date presentation and its design tokens; preserve the clock update cadence, locale formatting, wallpaper, weather, Dock, focus/navigation and settings.
- Delivered in PR #72 and stable v0.9.10/versionCode 22. Current physical visual/DPAD acceptance remains pending; no claim is made from the old PR-only validation snapshot.


### UIA-10 — App catalog density and chrome — RELEASED v0.9.12
- Owner feedback (2026-12-18): the current catalog feels too sparse (approximately 4 columns × 3 visible rows). Target is 6 columns × 4 visible rows.
- Remove only catalog-specific chrome: title header, Close button, count/help info card. Keep Back key as the close path and preserve focus return to the Dock catalog action.
- Compact geometry: 6 columns; 56-unit icons; 100-unit tile height; 12sp labels; taller catalog-only panel with no header. Additional apps remain reachable by vertical scrolling.
- Preserve sorting, hidden/favorite state, click-to-launch, long-OK actions, DPAD focus graph, app icon loading/cache and refresh after package changes.
- Delivered in PR #73 and stable v0.9.12. Physical TV layout/DPAD review remains pending.


### UIA-11 — App icon geometry and focused-icon outline — RELEASED v0.9.12
- Owner request (2026-12-18): all app icons in Dock and the app catalog should be equal-sized with consistent iOS-like rounded-square corners. The currently focused app icon should receive a distinct outline: white in dark theme, dark gray in light theme.
- Evidence: Dock app ImageViews used FIT_CENTER without a shared rounded mask; catalog ImageViews also used FIT_CENTER and focus styling was applied to the entire tile, not specifically to the app icon.
- Implementation in `ui/unified-app-icons-focus-ring`: shared icon frame/mask, CENTER_CROP into the same rounded-square viewport, shared radius/inset tokens, and a 2-unit contrasting focus stroke on the icon frame. Catalog tile focus fill is removed so the icon outline is the primary focus marker; Dock retains its existing glass tile feedback and tooltip.
- Scope guard: only app icon rendering/focus appearance in Dock and catalog. Preserve app icon cache/loading, tile sizes, labels, DPAD graph, OK/long-OK, launch, tooltip, scrolling and focus restoration.
- Delivered in PR #74 and stable v0.9.12; token tests are part of the source test suite. Physical TV focus/visual validation remains pending.


### UIA-12 — Control Center bounds and shared focus outline — RELEASED v0.9.12
- Owner feedback (2026-12-18): Control Center items must remain within the panel; all screens should share the same typography, sizing, spacing, colors and focus principles. Light theme/light wallpapers require a dark-gray outline; dark theme/dark wallpapers require a light-gray outline.
- Baseline evidence: Control Center tiles used a separate focus treatment; the Settings navigation used a weaker light-theme border; panel width was clamped to a minimum but not explicitly to available physical screen width. The content had no horizontal safe inset for focus scaling.
- Implementation: add horizontal safe insets and non-clipping child containers to Control Center; clamp panel width to available screen area; centralize outline color and width in RftvDesignSystem. Apply the same semantic outline to app icon frames, Control Center tiles, Settings navigation and shared interactive surfaces.
- Preserve panel placement/open/close behavior, existing tile actions, theme selection, DPAD focus graph, focus return and persisted settings.
- Delivered through PRs #74/#77 and stable v0.9.12; current Main CI and signed Release checks passed on later baselines. Physical TV focus/visual validation remains pending.


### UIA-13 — Launcher Settings information architecture and Appearance — RELEASED v0.9.13; SCALE REFINEMENT v0.9.14–0.9.15
- Owner request (2026-12-18): remove Overview and Diagnostics navigation tabs; remove unrelated donor appearance presets from Appearance; make Appearance the single place for theme, wallpaper, carousel and Dock settings.
- The v0.9.12 navigation has Appearance, Screensaver, Apps, TV Manager and About. The v0.9.13 refinement removes the separate Screensaver entry and places its timeout/Dream Service settings inside Appearance, leaving four navigation entries: Appearance, Apps, TV Manager and About. Diagnostics implementation remains untouched.
- Appearance contains Light/Dark/Automatic theme; separate day/night wallpaper selectors; per-wallpaper carousel inclusion; per-theme carousel on/off; interval choices exactly 1, 5, 10, 30, 60 minutes; and screensaver timeout/Dream Service settings. In v0.9.14 the old Dock width/height controls are removed; Dock width remains adaptive and the shared launcher scale is exposed instead.
- Legacy wallpaper carousel preferences default to all ten day/night photos enabled. At least one photo per theme must remain eligible; rotation skips excluded images.
- Remove tvOS  preset picker and the separate Dock navigation page; retain the photo wallpaper renderer and cache because the photo renderer still depends on them.
- Preserve DPAD focus graph, nested page return targets, settings persistence and all existing app/TV Manager/screensaver functions.
- Delivered in PR #75 and stable v0.9.12; Screensaver settings were consolidated into Appearance in v0.9.13. The shared scale was added in v0.9.14 and made more discoverable in v0.9.15. Physical TV acceptance remains pending.

### UIA-19 — Unified glass material, theme refresh and global element scale — RELEASED v0.9.14; PHYSICAL ACCEPTANCE PENDING

- Owner feedback after installing v0.9.13: dark Dock now looks properly translucent, but switching to the light theme exposes colors from an old wallpaper image. Owner requested a neutral light-gray glass palette, a darker counterpart for dark mode, consistent transparency across Dock/weather/settings/Control Center, common 66-unit heights, and one shared launcher-scale setting instead of separate Dock dimensions.
- Root cause: Home has no persistent hero backdrop view, so `refreshGlassBackdrop()` can return before refreshing Dock. Theme changes reused the old `homeDockBackdropView` bitmap. The old implementation also sourced the current ImageView drawable without proving it belonged to the selected wallpaper.
- Fix: track `wallpaperBitmapSelectionKey`; invalidate and clear Dock backdrop on wallpaper selection changes; render the Dock crop from the exact selected bitmap only after it loads; refresh when the selected wallpaper finishes loading; reject stale async blur generations. The photo cache and wallpaper loading strategy remain unchanged.
- Material: neutral porcelain-gray light surfaces and graphite dark surfaces now share fill/stroke roles across Dock, Home weather pill, Home settings action, Control Center tiles, weather cards and Settings shell. Resting outline alpha is aligned by theme. Light Dock receives a neutral gray tint instead of blue-black photo tint.
- Geometry: Dock, Home weather action, Home settings action and compact Control Center tiles use 66 design units. Dock retains adaptive width based on app count/screen bounds; its old per-width/per-height settings are no longer shown or read. Legacy preference keys are left untouched.
- Global scale: Appearance exposes 90/95/100/105/110%; the setting is persisted as `launcher_scale_percent` and multiplies design-grid dp/sp conversions. MainActivity, ScreensaverActivity and DreamService load the saved value. Focus/scroll are restored after choosing a scale.
- Tests cover shared glass opacity/outline tokens, 66-unit geometry and bounded scale factors. PR CI `50603060127`, Main CI `50603294446` and Publisher `50603544274` passed. Stable v0.9.14 is published with all four verified assets; signed APK SHA-256 `25c7918987538317af6c22f07c5fc0a70d27570918e195e8969969df5aea4b5e`, permanent certificate matched. Physical v0.9.14 validation remains pending OTA installation and owner feedback.


### UIA-20 — Weather typography, discoverable scale and TV input selection — RELEASED v0.9.15; PHYSICAL ACCEPTANCE PENDING

Owner feedback after v0.9.14: the launcher looks noticeably better, but the Home weather text appears heavier and softer than the clock; the shared scale control was not easy to find; and a source-selection action is wanted in Control Center.

- Home weather now uses the same `sans-serif-light` family as the clock, disables font padding, uses a restrained 1dp shadow, has a 220-unit max width, and ellipsizes after two lines. Font size and the existing weather summary/provider behavior are unchanged.
- The global scale control was already persisted and applied in v0.9.14, but its label and placement were too easy to overlook. It is now the first control in Appearance, titled `РАЗМЕР ИНТЕРФЕЙСА · N%`, with a short explanation of 90/100/110% and the existing five selectable values. Preference key and persistence remain unchanged.
- Control Center gains `Источник сигнала` beside `Настройки ТВ`. The two occupy the existing final two-column row; panel height, four-row count and explicit DPAD focus graph remain unchanged.
- Source discovery uses Android `TvInputManager`. Passthrough sources use `TvContract.buildChannelUriForPassthroughInput` and the item/channel MIME type; tuner sources use `buildChannelsUriForInput` and directory/channel MIME type. An entry is shown only when PackageManager resolves an exported system handler for that exact intent. The handler package is pinned at launch to avoid a generic chooser. Connected entries sort first; duplicate IDs and malformed/unresolvable candidates are excluded.
- This is not a universal OEM source-switch API. A source absent from TV Input services or without a resolvable handler is omitted; the empty state explicitly explains that no fake source buttons are provided. Exact HDMI/antenna behavior on Sber SDX-50U4123B remains a physical test.
- Source-level visual review: Home clock/date and weather/actions remain in separate weighted regions of the same top row; weather text is bounded to 220 design units and two lines; Control Center retains four rows of two tiles, so the new tile does not extend the panel or introduce a new vertical overlap. The existing Control Center actions are distinct; no duplicate action was found or removed.
- Tests cover filtering blank/unresolvable input candidates, de-duplication, and connected-first sorting. PR CI `50606027486`, Main CI `50606242888`, signed Release verification and Publisher `50606539666` all passed. APK SHA-256 `d19ea3ab517f875ccfb8081d713943ac2a53310dcf571c94e1367f9387e4eac6`; permanent certificate matched. Physical TV validation remains pending OTA.


## 7. Independent code and architecture audit — main v0.9.15

Audit scope: source and repository inspection only. No APK was installed on a TV and no OEM behavior/performance is inferred.

### Confirmed implementation strengths

- MainActivity owns five executor services (wallpaper, blur, app icons, network, TV Manager) and shuts all five down in `onDestroy`. ScreensaverActivity cancels pending futures and shuts its pool down in `onDestroy`; DreamService cancels refresh work and shuts its executor down. No obvious executor leak was found in these lifecycle paths.
- Weather, screensaver feeds and wallpaper downloads run off the main thread. Weather/news/wallpaper HTTP connections have explicit connect/read timeouts; weather/news responses have size limits and preserve stale cache/fallback behavior.
- AndroidManifest disables app backup and cleartext traffic. Network endpoints observed in the audited repositories are HTTPS.
- TV Manager operation store persists and reads back the original package state before a mutation; package policy denies automatic operations without exact profile, high confidence, explicit optionality and checked dependencies. This is source-level confirmation, not device validation.
- TV input picker does not fabricate inputs: it requires a nonblank input identity/URI/MIME/handler and pins the resolved handler when launching. Firmware may still expose no usable handler.

### Bitmap and executor review

- `MainActivity` keeps the app-icon `LruCache` bounded to 4 MiB. Photo wallpaper decoding is downsampled and uses `RGB_565`.
- Home blur work uses copied, downsampled snapshots (maximum 480 px wide) rather than retaining a live  bitmap in the worker. Snapshot/crop inputs are recycled in `finally`; stale blur outputs are recycled when generation checks reject them. Replaced overlay, Home glass and Dock blur bitmaps are recycled. No obvious unbounded in-memory bitmap cache was found.
- PR #109 now clears the shared dashboard wallpaper drawable and detaches the previous dashboard root when DreamService stops. This is a source-level lifecycle correction; repeated DreamService session behavior still needs physical/device validation.
- MainActivity owns five executor services (six maximum worker threads because the icon pool has two). ScreensaverActivity creates a four-thread pool (normally two submitted tasks), while the shared process-wide dashboard repository creates four request workers. The alternative DreamService path owns one worker. Activity/Service-owned pools are shut down on destruction; the repository pool has process lifetime and no idle timeout.
- The combined Activity + manual screensaver + repository path can retain/allocate up to roughly 14 worker threads after all relevant pools have been used. This is a concurrency footprint, not proof of a leak. Measure live/idle thread counts and heap on the target device before consolidating pools.
- Glass blur tasks share a single-thread executor. Generation checks prevent stale results from being displayed, but queued stale work is not cancelled when wallpaper selection changes. Coalescing/cancellation is a possible optimization only if rapid selection produces measurable backlog.

### Findings and recommendations

| Priority | Finding | Recommendation |
|---|---|---|
| P1 maintainability | `MainActivity.kt` is 5,292 lines and combines Home, focus routing, overlays, app catalog, wallpaper pipeline, Settings, TV Manager and OTA. | Do not rewrite it wholesale. After physical acceptance, extract one stable domain at a time (starting with Home wallpaper loading or overlay/focus coordination), preserving public behavior and adding regression tests. |
| P1 verification gap | Current CI has JVM unit tests, Android Lint, Debug build/metadata, wallpaper asset validation and signed Release verification. No instrumented UI/screenshot or automated DPAD traversal tests were found. | Add a narrow Android UI test harness when a reliable emulator/TV test target exists; cover initial focus, focus return, Back, nested panels and scroll. Until then, physical remote testing remains mandatory. |
| P1 performance evidence gap | No reproducible target-device measurements for cold launch, heap/native memory, frame pacing, blur latency or DPAD response are recorded. | Use the existing overlay diagnostics and collect a repeatable before/after profile on the Sber device. Do not optimize blur/threading from intuition alone. |
| P2 duplicated presentation | Both wrappers previously built duplicate dashboard cards, calendar and news UI. | PR #109 extracts `ScreensaverDashboardView`; Activity/Dream lifecycle, brightness and key-dismiss handling remain in their wrappers. Validate visual parity on the target TV. |
| P2 concurrency footprint | MainActivity declares five Activity-owned pools and shuts them down; ScreensaverActivity and DreamService also stop their own pools. `ScreensaverDashboardRepository` additionally owns a process-wide fixed four-thread pool with no explicit shutdown (process-lifetime singleton). | This is not a proven leak, but idle core threads can remain alive after screensaver use. Measure peak/idle threads and memory on target TV; consider a bounded shared executor with idle timeout only if measurements justify it. |
| P2 product gap | Weather city/provider are fixed to Chelyabinsk and feeds are hard-coded; burn-in clock drift is not implemented. README already documents these limitations. | Keep as deferred requirements; do not introduce configuration UI or behavior without owner approval. |
| P2 OEM limitation | TV Input Framework discovery and ACTION_VIEW handler resolution are valid standard paths but cannot guarantee StarOS publishes HDMI/antenna/AV inputs or a usable handler. | Verify only when the owner resumes TV testing; show unavailable rather than a fake switch. |
| P3 documentation drift | README, DEVICE_TESTING and PROJECT_MEMORY still described v0.9.6 as current; UI_AUDIT had stale UIA-09–13 statuses and repeated design-system text. | Corrected in this docs-only audit PR; keep the six current project documents synchronized on each release. |

### MainActivity dead-code candidates — static reference scan

A source-level scan of the 5,292-line `MainActivity.kt` found private declarations with no other identifier references in the class. These are cleanup candidates, not automatically safe deletions; each should be checked against resource IDs, reflection, callbacks and product intent before removal:

- Legacy wallpaper path: `currentWallpaper()`, `retryCurrentWallpaper()`, `nextWallpaper()`.
- Superseded weather helpers: `readHttpText()` and `weatherEndpoint()`; current Home weather is delegated to `RftvWeatherRepository`.
- Unreferenced panel builders: `showDiagnosticsScreen()` and `showCleaner()`. The latter currently has no call site, so README must not present TV Cleaner as an exposed user feature.
- Other unreferenced helpers: `compareVersionStrings()`, `settingSlider()`, `weightedParams()`, `readMemory()` and `glassPanel()`.

The scan is deliberately conservative: no source code was removed in this audit. A future cleanup should remove one coherent group at a time, then run unit tests, Android Lint and the full CI gate. Do not delete the live wallpaper repositories, current settings controls, TV Manager paths or overlay diagnostics based on name similarity alone.

### Deliberately not changed

- No production Kotlin/manifest/Gradle/workflow source.
- No TV Manager package profiles or operation behavior.
- No wallpaper, weather provider/cache, OTA, settings or user data.
- No executor consolidation, UI refactor or visual redesign before target-device evidence.
- No new feature proposal is being treated as approved.


## 8. Follow-up technical cleanup — merged PR #88

Merged into main as `93a9bee844bebc04b994438d174e318587c7a091`. PR CI `50614154687` and Main CI `50614385132` both completed SUCCESS. Main CI built and verified the signed Release APK, but no GitHub Release was published. Stable v0.9.15 remains the latest Release.

### MainActivity dead code

- Rechecked the complete 5,292-line file and counted identifier references for all 12 prior candidates. Each private method had only its declaration in the class; no same-class call, callback reference or Kotlin method reference remained.
- Removed `currentWallpaper()`, `retryCurrentWallpaper()`, `nextWallpaper()`, `readHttpText()`, `weatherEndpoint()`, `showDiagnosticsScreen()`, `showCleaner()`, `compareVersionStrings()`, `settingSlider()`, `weightedParams()`, `readMemory()` and `glassPanel()`.
- MainActivity is now 5,080 lines (212 lines removed). Kept `formatBytes()` because TV Manager still uses it and retained ActivityManager because active diagnostics/TV Manager code still uses it. Removed the obsolete SeekBar import and DPAD special-case left behind after the old Dock slider helper was removed.
- No screen tree, action, settings, preference, TV Manager operation, wallpaper provider/cache or OTA path was changed. The removed diagnostics panel was not the in-memory overlay diagnostics store; the latter remains intact.

### DreamService resource lifecycle

- On `onDreamingStopped()` and `onDestroy()`, clear the wallpaper ImageView drawable, detach it from the root, remove remaining root children, and null view references.
- Do not call `Bitmap.recycle()` on the former drawable: clearing UI ownership allows GC/render-thread references to drain safely without invalidating a frame that may still be in flight.
- Activity and DreamService remain separate; no shared view factory was introduced because their content/scroll/key/lifecycle behavior differs and the TV is not currently available for regression testing.

### Executor and cancellation review

- No pool was merged or resized. MainActivity's wallpaper, blur, app-icon, network and TV Manager executors have distinct workloads and all five are shut down in `onDestroy`.
- ScreensaverActivity submits dashboard and wallpaper work independently; the shared repository needs four concurrent source requests; DreamService uses its own single worker.
- MainActivity blur jobs use a single-thread executor. Results are generation-checked and stale outputs are recycled, but stale queued work can still run before being discarded. This is a source-level inefficiency risk, not a measured device defect. Avoid queue cancellation until input Bitmap ownership and cancellation are covered by tests.
- No claim of measured thread count, memory reduction or absence of leaks is made.

### Tests and verification

- Added a concurrent acquisition test: eight threads race for `ScreensaverSession`; exactly one must acquire it. Existing sequential manual/system exclusion test remains.
- Existing `ScreensaverDashboardRepositoryTest` covers source freshness and weather mapping. Existing JVM tests do not exercise Android Service/Activity lifecycle or real DPAD.
- PR CI `50614154687`: unit tests, Android Lint, Debug build/metadata and wallpaper checks — SUCCESS. Main CI `50614385132`: source/Debug and signed Release APK verification — SUCCESS. No APK was published to GitHub Releases and no OTA was triggered. Physical TV acceptance remains paused.
## 9. Glass Blur queue cancellation — feature branch perf/coalesce-glass-blur-v0.9.15

Baseline: main `49d8793b0c6b41f229eef1083c922f14899bf77f`. This is a source-level concurrency/resource review; physical TV profiling remains paused.

### Confirmed baseline behavior

- MainActivity used one Executors.newSingleThreadExecutor() for three blur producers: overlay snapshot, Dock crop, and Home hero snapshot.
- Each producer created an independent input Bitmap on the UI thread, submitted a plain Runnable, and recycled input in worker finally.
- Generation checks prevented stale results from being applied, but did not cancel stale queued work. Rapid requests across one target could leave older work ahead of the latest result.
- During Activity teardown, shutdownNow() could remove queued Runnables before their body/finally ran. Since the inputs were already allocated, a removed-but-never-started task had no deterministic cleanup path. This is a source-level resource ownership defect/risk, not a measured heap leak.
- A running blur had no cooperative interruption check inside the pixel loops. Cancelling/interruption could not stop the CPU work promptly.

### Feature-branch implementation

- Keep the same single-thread executor; do not merge or add pools.
- Add a LatestTaskSlot per target (overlay, Dock, Home). Replacing a task cancels the previous FutureTask and removes it from the ThreadPoolExecutor queue. Each target has at most one queued latest task; the executor still serializes all blur work on one worker.
- An atomic resource claim resolves the start/cancel race: cancellation before callable start releases the input through onDiscardBeforeStart; after start, only the worker owns/releases the input in finally.
- Cancelling a running task interrupts its worker. GlassBackdrop checks the interrupt between scan lines, and the worker's existing catch/finally path discards stale output and releases input.
- createBlurredSnapshot now recycles its partially-built output Bitmap before rethrowing any failure/cancellation.
- Blur parameters remain radius 7 / 3 passes; snapshot sizing, pixel algorithm, color filter, view composition and all user-visible geometry are unchanged. Blur remains asynchronous; no wait/join/get was added to UI code.
- Track generated output Bitmaps until main-thread delivery. Activity teardown drains undelivered outputs; a worker that finishes after teardown detects the destroyed state and releases its output. This also covers the race where removeCallbacksAndMessages() removes an already-posted delivery Runnable.
- The blur-result callback does not synchronously wait for worker completion. A test verifies cancel returns while worker-owned cleanup is deliberately held, and the worker releases its own resource only after it is allowed to finish.
- Tests added: queued replacement executes only the latest task; queued input is released exactly once; running task is interrupted without premature caller-side resource release or blocking cancel; pixel blur observes interruption.

### Verification status

- PR #90 CI `50616234306` on final head `ac7d3f8e440afc064f6c305c764c78b3b3d48029` completed SUCCESS: wallpaper validation, Unit Tests, Android Lint, Debug build/metadata, all 20 wallpaper assets and diagnostics upload. Signed Release job was skipped as expected for a PR.
- PR #90 is merged and post-merge Main CI `50616776000` is SUCCESS. No claim is made about measured frame pacing, UI latency, heap/native memory reduction, or physical Sber behavior. CI cannot prove absence of all leaks.

## 10. MainActivity and runtime performance audit — 2026-12-20

### Confirmed safe cleanup

- Full MainActivity source contains 5,133 lines on the main baseline. A static reference scan found one unused private helper, `MainActivity.weatherDescription`; there were no call sites. The weather UI already calls `RftvWeatherRepository.weatherDescription` directly. The duplicate helper (15 lines) was removed on feature branch `perf/audit-dead-code-ui-thread-v0.9.15`; MainActivity is now 5,118 lines. No runtime behavior or visuals change.

### Findings requiring a dedicated follow-up

- **Potential UI-thread latency — installed app inventory.** `loadInstalledApps()` performs `getInstalledApplications`, per-package launch-intent lookup, label lookup and application-icon lookup synchronously. It is called during `onCreate`, after package-change broadcasts and from manual refresh controls. This is a credible startup/broadcast jank source on devices with many packages; no timing has been measured. Do not move it asynchronously as a drive-by change: Dock population timing, focus restoration, catalog refresh and package-broadcast coalescing need explicit tests first.
- **Stale wallpaper work — shared serial executor.** `wallpaperExecutor` handles wallpaper photo loads, carousel thumbnails. `loadPhoto` validates the target tag before applying results, so stale results are discarded, but older queued requests are not cancelled and can still perform cache reads, decode or network transfer. The risk is wasted background work and delayed latest requests, not a measured frame-rate defect. A future fix should use per-target cancellation, cooperative interruption and explicit output-Bitmap delivery ownership, with JVM race tests before touching this path.
- **Executor ownership.** MainActivity retains five separate pools for wallpaper, blur, app icons, network and TV Manager. Each has a distinct workload and all are shut down in `onDestroy`; no evidence supports merging or resizing them. ScreensaverDashboardRepository uses four workers because its four data sources are fetched concurrently. No pool changes were made.
- **Package/dependency review.** Runtime dependencies include Kadb + pure-JVM SPAKE2 for the embedded local ADB bridge; Shizuku API/provider remain only for optional legacy compatibility and are not a TV Manager UI prerequisite; JUnit is test-only. The APK build verifies that no native `.so` libraries are packaged. App icon rasterization for catalog rows already runs on the two-thread app-icon executor and uses a 4 MiB LruCache.
- **Network/UI separation.** Weather requests and screensaver dashboard refreshes are executed by background workers with explicit timeouts, response-size limits and cached fallback. No synchronous HTTP request was found in the reviewed Home/weather paths.

### Verification and limitations

- PR #92 CI `50619651488` and post-merge Main CI `50619937628` SUCCESS, including Unit Tests, Android Lint, Debug build/metadata, wallpaper asset validation and signed Release APK verification. Publisher run `50620230891` SUCCESS; publication steps were skipped because v0.9.15/versionCode27 is already the current stable release.
- This audit changes no UI, focus/DPAD, navigation, settings, wallpapers, TV Manager or OTA behavior. No release or OTA was created. No physical Sber test or performance measurement is claimed.
- Current CI has JVM unit tests but no instrumented Activity lifecycle, screenshot, UI automation or real remote-control navigation tests. A package-inventory async refactor and wallpaper task cancellation both require dedicated regression coverage.


### PR #92 merge verification

- PR #92 merged to main as `6b13b4cb2d3a8983490e5ab819214cbeb753e3d1`. Its only application-source change is deletion of the unused private `MainActivity.weatherDescription` method; no visual or runtime behavior was changed.
- PR CI `50619651488`, Main CI `50619937628` and Publisher `50620230891` completed SUCCESS. Publisher skipped all Release publication steps because the stable v0.9.15/versionCode27 is already current. No new Release/OTA was created.
- No physical Sber acceptance, startup timing, frame pacing, heap or RAM measurements are claimed.


## 11. Asynchronous installed-app inventory and Dock/catalog refresh — MERGED PR #94

### Confirmed baseline defect

- On main `cbe3665b3c98f58e35d5e112caea6d229e8520d9`, `MainActivity.loadInstalledApps()` synchronously called `PackageManager.getInstalledApplications`, both Leanback/standard launch-intent lookup, `getApplicationLabel` and `getApplicationIcon`. It ran at Activity startup, after package broadcasts and from manual refresh controls. This was confirmed by source inspection; no startup timing or UI jank measurement was available.
- The catalog icon rasterizer already ran on the existing two-worker `appIconExecutor` and used a 4 MiB LruCache. The implementation therefore reuses that pool instead of creating another executor.

### Feature-branch implementation

- Introduced `AppCatalogLoader` to enumerate launchable apps, resolve labels/icons and sort the result on a worker. A per-app label failure falls back to package name; an icon failure retains the launchable app with a default icon.
- Added `LatestRequestTask`: newer requests cancel the previous FutureTask, remove it from the ThreadPoolExecutor queue, and deliver results only if their generation is still current. The callback is dispatched through the main Handler; submission does not wait for the worker.
- Worker reads use `applicationContext.packageManager`. The task's Activity callback uses `WeakReference`; onDestroy closes/cancels the coordinator before shutting down the existing icon pool. Failed inventory refresh leaves the previous catalog intact.
- `TvApp` now stores the launch Intent resolved in the worker, so DPAD/OK launch does not repeat PackageManager lookup on the UI thread.
- Favorites are reconciled in their existing user-defined order. Dock and catalog refresh capture focus at result delivery; if a focused package disappeared, `AppCatalogPolicy.resolveFocusPackage` selects the nearest surviving prior neighbor (next item wins ties), then falls back to the first available item.
- Existing 4 MiB icon LruCache remains. In-flight icon requests are deduplicated by package name; package broadcasts invalidate cache/request tokens; Activity and ImageView callback references are weak, and a completed request can populate the currently attached catalog tile.
- No new Executor, dependency, UI, view geometry, visual token, settings, TV Manager, OTA, release/signing configuration or user-data change.

### Automated coverage

- `AppCatalogLoaderTest`: launchable filtering, sorting, label fallback, icon failure retention and interruption.
- `LatestRequestTaskTest`: background execution, queued replacement, stale callback rejection, failure delivery, close/interrupt and non-blocking submission.
- `AppCatalogPolicyTest`: favorite order preservation and focus restoration/nearest-neighbor fallback.
- Existing `PackageChangePolicyTest` covers add/remove/change/replace broadcast filtering.
- These are JVM tests; they do not prove physical DPAD behavior or Android PackageManager timing on StarOS.

### Merge and CI verification

- PR #94 merged to main as `38db7a301a0f8edcec0818df4cd0810bcc49b4d9`.
- PR CI `50622906136` and Main CI `50623244247` passed Unit Tests, Android Lint, Debug build/metadata, all 20 wallpaper asset checks. Main CI also built and verified the signed Release APK: package `com.rftv.launcher`, versionName `0.9.15`, versionCode `27`, v2 signature and permanent certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` matched. The APK was an internal CI artifact only.
- Publisher `50623569570` completed SUCCESS but skipped draft refresh and all Release publication steps because stable v0.9.15/versionCode27 is already current. No Release or OTA was created.
- No physical TV test, DPAD acceptance, startup timing, frame pacing, heap or RAM measurements are claimed.


## 12. Wallpaper Pipeline cancellation and Bitmap delivery — MERGED PR #96

### Confirmed baseline issue

- On main `8c01719c9325c6935463ce95c4d143e0c02e3de1`, one serial `wallpaperExecutor` handled Home photo loading, picker thumbnails; tag/generation checks prevented stale results from replacing current UI state, but did not remove queued stale work.
- Photo downloads could remain blocked in HTTP I/O after a new selection. Bitmap results were posted through Handler without a registry to account for resources if Activity teardown removed pending callbacks.

### Implementation

- Preserved one worker and serial execution. Replaced `Executors.newSingleThreadExecutor()` with equivalent `ThreadPoolExecutor(1,1)` to support queue removal of cancelled FutureTasks.
- Added cancellation callback support to `LatestTaskSlot`. Home photo requests use one slot; each thumbnail ImageView uses its own slot.
- Replacing/cancelling a photo request removes the queued task, clears its in-flight key and disconnects the active `HttpURLConnection`. Photo reads and decodes check interruption; cancelled Bitmap results are recycled.
- Thumbnail tasks are cancelled when the picker is rebuilt or Home is recreated. Home callbacks reject a result if the target ImageView has been replaced or the active home mode is no longer photos.
- Added `PendingResourceRegistry` for Bitmap objects awaiting Handler delivery. Successful delivery transfers ownership; failed posting or Activity teardown recycles resources still pending.
- No wallpaper list, asset, cache naming, offline fallback, photo selection, visual layout or day/night behavior was changed.

### Automated verification

- Added 1 JVM test for cancellation callback of a running task.
- Added 3 JVM tests for one-time resource ownership transfer, teardown drain and duplicate registration.
- PR CI `50627957246`: Unit Tests, Android Lint, Debug build/metadata, 20 wallpaper assets — SUCCESS.
- Main CI `50628266652`: Unit Tests, Android Lint, Debug build/metadata and signed Release APK verification — SUCCESS.
- Signed internal CI APK: `com.rftv.launcher`, `0.9.15` / versionCode `27`, minSdk `24`, targetSdk `28`, compileSdk `35`; v2 signature; permanent certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`; APK SHA-256 `bae7863232cc971767a38151674eb895bc92964c2dd8cc62031bd44b570ffe89`; size 9,704,111 bytes. APK contains no native shared libraries.
- Publisher `50628613460` SUCCESS, all publication steps skipped because v0.9.15/versionCode27 is already current. No GitHub Release or OTA created.

### Limits

- JVM tests validate the task/ownership abstractions, not Android's actual Handler, BitmapFactory, HTTP implementation or Activity/View lifecycle.
- No instrumented tests, physical Sber test, RAM/frame pacing/latency measurement or FPS claim.
- No UI, DPAD, Dock, settings, TV Manager, OTA configuration, dependency or Release signing-key changes.


## 13. Memory & Lifecycle Audit — merged PR #98

Audit scope: source inspection and CI only. No heap dump, Android instrumented test, physical TV session or performance profile was available. Findings below distinguish source-level lifecycle risks from proven runtime leaks.

### Confirmed findings and changes

- **MainActivity blur Bitmap teardown:** `onDestroy` recycled Home/overlay/Dock blur bitmaps without first clearing every tracked ImageView drawable. Wallpaper ImageViews already had explicit detach-before-recycle handling. PR #98 now clears `activeGlassBackdropView`, `homeHeroBackdropView` and `homeDockBackdropView` and drops their Activity references before releasing owned blur bitmaps. This is a resource ownership safety fix; it is not evidence that a leak or crash had been observed on device.
- **DreamService pending Bitmap delivery:** decoded blur results were posted to the main Handler without being registered as pending resources. If the dream stopped and removed callbacks before delivery, the Bitmap was no longer explicitly accounted for. PR #98 reuses `PendingResourceRegistry`, drains only undelivered resources during stop/destroy, and handles failed posting. Delivered Bitmap ownership transfers to the ImageView.
- **DreamService replaced frame:** the previous `BitmapDrawable.bitmap` was immediately recycled after `setImageBitmap`. The renderer may still hold the previous frame. Immediate recycle was removed; replacing the drawable drops View ownership and the previous bitmap is left for renderer/GC release. No claim is made about native-memory release timing.
- **Screensaver dashboard Context retention:** asynchronous dashboard loading passed the Activity as Context. The repository and callers now use `applicationContext`; the worker captures only application-scoped references and a `WeakReference` for UI delivery.
- **Screensaver refresh race:** after pause/resume, an older cancelled worker could execute `finally { refreshing.set(false) }` after a newer refresh had started. A monotonic `RequestGeneration` gate now suppresses stale callbacks and only lets the current generation clear the refreshing state.

### Automated verification

- Added 2 JVM tests in `RequestGenerationTest`: newer request invalidates the previous completion; lifecycle invalidation rejects a pending completion.
- Existing `PendingResourceRegistryTest` covers one-time ownership transfer, teardown drain and duplicate registration (3 tests).
- PR CI `50630129048`: Unit Tests, Android Lint, Debug Build/metadata, 20 wallpaper assets — SUCCESS.
- Main CI `50630412057`: Unit Tests, Android Lint, Debug Build/metadata, 20 wallpaper assets and signed Release APK verification — SUCCESS.
- Signed CI artifact verified: package `com.rftv.launcher`, versionName `0.9.15`, versionCode `27`, minSdk `24`, targetSdk `28`, compileSdk `35`, ABI `armeabi-v7a`, v2 signature; permanent certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`; APK SHA-256 `22ac6603eef73d5c803b428c17eb25c3420368c9ffcd5b5d437ff51c5ac90b17`.
- Publisher `50630723902` SUCCESS; all Release publication steps skipped because v0.9.15/versionCode27 is already current. No Release/OTA was created.

### Reviewed but deliberately not changed

- MainActivity's existing executor pools are shut down in `onDestroy`; ScreensaverActivity cancels work and shuts its Activity-owned pool in `onDestroy`; DreamService cancels work on stop and shuts down its pool on destroy. No executor consolidation was justified by source inspection alone.
- `ScreensaverDashboardRepository` keeps a process-lifetime four-thread request pool without idle timeout. This is an intentional singleton lifetime, not a confirmed leak. Reducing threads or introducing a shared pool requires thread/heap measurements on the target TV.
- ScreensaverActivity and DreamService have separate presentation trees. No UI extraction was attempted because it is not required for this lifecycle fix.

### Remaining verification gaps

- No Android instrumented tests exercise actual Handler/BitmapFactory/renderer behavior or Activity/View teardown.
- No heap/native-memory, idle-thread, frame-pacing, blur-latency or DPAD-response measurements are recorded.
- No physical Sber SDX-50U4123B validation was performed; owner acceptance remains paused.
- Stable Release remains v0.9.15/versionCode27. CI APK is an internal artifact only; no new OTA.


## 14. Network & Data Pipeline lifecycle notes — PR #100

This audit changed no screen layout, visual tokens, DPAD navigation or user-visible refresh cadence. It records source-level network/lifecycle behavior relevant to the screensaver and weather UI.

- Home weather and forecast continue to display cached data first and request refreshes on background workers. The shared weather repository now serializes refresh entry using an interruptible gate; concurrent callers recheck the 15-minute cache after the active refresh rather than starting duplicate provider chains.
- Screensaver dashboard continues to render the last cached snapshot immediately. Normal refresh now schedules only missing/expired sources (weather, CBR rates, Russia RSS, World RSS); forced refresh preserves the existing all-source behavior. UI callbacks and existing Activity/DreamService lifecycle guards are unchanged.
- HTTP timeout/response limits and fallback behavior remain. Interruption checks are added around response and stream-read operations; a currently blocking socket read can still wait until the existing read timeout. No live network failure or offline device test was run.
- PR #100 CI `50631825331`: Unit Tests, Android Lint, Debug Build/metadata, 20 wallpaper asset checks — SUCCESS. Signed Release job was skipped on PR. Main CI `50632137012` and Publisher `50632370893` both completed SUCCESS; Release publication was skipped because v0.9.15/versionCode27 remains current.
- Added 6 JVM tests for dashboard source scheduling and the shared request gate. No instrumented Activity/Handler or actual HTTP integration tests. No UI, remote-control, OTA, settings, TV Manager, wallpaper content or Release signing changes. No physical Sber acceptance or performance/network traffic measurements.


## 15. Full Regression Audit & Release Preparation — PR #102 / v0.9.16

### Screensaver lifecycle finding

- **Confirmed source-level race:** `ScreensaverActivity.loadCurrentWallpaper()` stored a decoded Bitmap in a single pending field and posted a Handler callback. During `onPause`, the field could be checked/recycled before the worker assigned it, and the callback queue was then cleared. Depending on interleaving, a pending bitmap could remain without an explicit owner until another lifecycle event. This was not an observed device crash or measured leak; it was a source-level ownership race.
- **Fix in PR #102:** reuse `PendingResourceRegistry<Bitmap>` with a shared lifecycle lock. Workers register the decoded result before posting; the delivery callback claims it before `ImageView.setImageBitmap`; onPause/onDestroy drain unclaimed resources. `RequestGeneration` invalidates stale wallpaper work on pause/destroy, and `alive` is volatile because worker code now reads it.
- Added one concurrent JVM test for delivery-versus-teardown ownership. Existing registry tests and RequestGeneration tests provide the rest of the abstraction coverage. These are JVM tests, not Android Handler/BitmapFactory/Activity instrumentation.

### Regression source review

- Home: checked lifecycle scheduling of clock/weather/carousel, cached wallpaper rendering, async photo wallpaper and Dock blur ownership; no new source-level defect selected.
- Dock/catalog: checked asynchronous installed-app inventory, cached launch intents/icons, package-change refresh and existing focus restoration policies; no new source-level defect selected.
- Control Center: checked explicit four-row/two-column focus graph, initial Wi-Fi focus, DPAD movement, close/back path and restoration of the previous focus target.
- Settings: checked current four-section navigation (Appearance, Apps, TV Manager, System/OTA), nested-panel return tags, sidebar/detail scroll restoration and first-focusable routing. Removed Overview/Diagnostics tabs remain absent.
- Screensaver: checked manual Activity and system DreamService mutual exclusion, pause/stop cancellation, refresh scheduling, cached dashboard rendering, key dismissal and pending bitmap ownership. Physical StarOS DreamService behavior remains unverified.
- OTA: source-reviewed stable-release lookup, draft/prerelease rejection, asset name, SHA-256, package/version monotonicity, installed-certificate comparison, native ABI guard, 250 MiB cap, installer session and permission-return path. OTA implementation/contract was not modified.
- TV Manager: reviewed package classification, hard protection policy, manual preview and snapshot/rollback paths. No packages were disabled or modified during this audit; the real Sber/OEM dependency graph still requires read-only physical validation.

### CI and Release verification

- PR #102 CI `50633339515` SUCCESS: Unit Tests, Android Lint, Debug Build/metadata, 20 wallpaper asset checks. Main CI `50633588403` SUCCESS: same source checks plus signed Release APK verification.
- Stable Release [v0.9.16](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.16) published by Publisher `50633893637`, `draft=false`, `prerelease=false`.
- APK: package `com.rftv.launcher`, versionName `0.9.16`, versionCode `28`, minSdk `24`, targetSdk `28`, compileSdk `35`, no native libraries (ABI-independent), v2 signature. Size `9,707,027` bytes; SHA-256 `0768194402b15fbaa7ded0794887fe596f6b781a9c0b788644c83b77d8feb87b`.
- Permanent signing certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` matched. Publisher compared the GitHub `app-release.apk` asset digest and size against the signed CI artifact; both matched exactly. All four expected assets are present.

### Limitations / physical acceptance

- No screenshots or emulator/device sessions were available for visual review. DPAD/OK/Back behavior was inspected in source but not physically exercised.
- No Android instrumented tests for Handler, BitmapFactory, renderer or Activity lifecycle. No DNS/offline/HTTP interruption test on Sber. No heap/RAM/FPS/frame pacing/network traffic/latency measurements.
- CI verifies compilation, lint, test abstractions, resources and APK identity/signature; it cannot establish real StarOS/OEM behavior. Physical Sber acceptance remains outstanding.
- No UI, visual tokens, settings, DPAD behavior, wallpaper list, TV Manager operation, OTA contract, dependencies, SDK levels or signing configuration changed.


## 16. UI, app management and Settings navigation — PR #104 / v0.9.17

### Implemented changes

- Dock spacing token reduced from 4 to 2 design units. Removed the extra backdrop tint and second painted fill. Parent Dock background is now transparent rounded geometry for clipping; the single glass child draws the surface/rim. Dock and Home weather/settings resting fill tokens are asserted equal in tests.
- All Apps panel is 52% of display width and the grid caps at four columns. Hidden Apps is a grid of icons only; clicking restores an app. Explicit DPAD neighbor IDs are assigned for the hidden-app grid.
- Dock and All Apps long-press action menus now include Android App details. This uses `Settings.ACTION_APPLICATION_DETAILS_SETTINGS` with the package URI and falls back to the Android applications list if the details activity is unavailable. RFTV does not uninstall or clear app data itself; OS app details exposes the supported uninstall/cache/storage actions. Inventory refresh and focus restoration happen on return.
- Control Center Input Source and Launcher Settings tiles exchange positions; the matching explicit focus row order was changed too.
- Settings sidebar targets, icons and spacing are larger; text glyphs were replaced with shared vector icons. Removed the close X, duplicate Appearance info card and bottom OK/Back hint. Applications now contains only All Apps and Hidden Apps. About is rendered directly in the right pane; opening it checks the latest stable GitHub Release and enables download only when the numeric tag is newer than installed version.
- A source-level DPAD defect was found: the old LEFT handler always returned from any detail control to the sidebar, even when a left-hand sibling existed. New `SettingsFocusNavigationPolicy` chooses the nearest target by screen geometry; horizontal movement is constrained to the same row, vertical movement chooses the closest next row, and LEFT returns to the selected sidebar item only when no same-row target exists. Sidebar up/down links are explicit; focusing a new sidebar item also updates the detail section so RIGHT enters the matching content.
- Appearance now exposes two screensaver source choices (TV/System and RFTV), plus RFTV brightness choices TV default/10/50/100%. Both manual `ScreensaverActivity` and `RftvDreamService` apply saved `screenBrightness`. Launcher idle Activity fallback runs only in launcher mode and only when RFTV is not the preferred Android Dream component.

### Platform constraints and safety

- Android Secure Dream settings are protected. A normal third-party launcher cannot silently write `screensaver_components` / `screensaver_enabled` or force-disable an OEM screensaver. The two source buttons persist the selected RFTV mode and open Android Dream settings for manual selection. If StarOS does not expose those settings, the owner must select/disable the OEM saver in TV settings. This limitation is explained in the UI/PR; do not describe source selection as an automatic privileged switch.
- Brightness values apply to RFTV's Activity/DreamService windows. An external OEM/system screensaver owns its own brightness.
- No direct uninstall, package disable, data clearing, new permission or TV Manager operation was added. TV Manager code is unchanged.

### Tests, CI and Release

- Added `SettingsFocusNavigationPolicyTest` (3 cases), `ScreensaverDisplayPolicyTest` (4 cases) and `ReleaseVersionPolicyTest` (2 cases). Existing SettingsNavigationSpec, AppCatalogPolicy and DesignSystem tests were updated for vector icons, 4-column grid, larger sidebar/nav and shared Dock/weather fill parity.
- PR #104 CI `50639438492` SUCCESS: Unit Tests, Android Lint, Debug Build/metadata and 20 wallpaper checks. Main CI `50639661204` SUCCESS: same source checks plus signed Release APK verification. Publisher `50639964779` SUCCESS.
- Stable [v0.9.17](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.17), versionName `0.9.17`, versionCode `29`, package `com.rftv.launcher`, minSdk `24`, targetSdk `28`, compileSdk `35`, no native libraries (ABI-independent), v2 signature. APK size `9,714,659` bytes; SHA-256 `79c6414701228997789cb4272bfe3d7091da15c6dfb01620f8a53da0f2243028`. Permanent certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` matched. Publisher compared asset digest and size to signed CI artifact; all four assets are present.

### Not physically verified

- No Sber screenshot/visual comparison, DPAD/OK/Back device run, app-details uninstall/cache operation, system Dream selection or screensaver brightness measurement has been performed.
- No Android instrumented tests for real Activity/DreamService/Window behavior. No OEM settings capability confirmation, offline OTA test, RAM/FPS/frame pacing or network measurement.
- Physical Sber acceptance remains pending. CI and source review do not establish device behavior.


## 17. Owner regression feedback — UI navigation and screensaver dashboard v0.9.18 (PR #106 / stable Release)

Baseline: main `5e170dde7af6bc29e0acf9056ed3eb27a6641f35`, stable v0.9.18 (historical implementation baseline); current stable Release is v0.9.19. PR #106 is merged and the feature branch is complete. This section records source-level implementation and automated verification; it is not a physical TV acceptance.

### Confirmed source-level causes and implementation

- **Dock still too sparse:** the tile width (82 design units), inner horizontal padding and DockWidthPolicy's independent width constants all contributed; reducing only the gap did not compact the actual icon layout. Branch reduces tile width to 68, inner padding to 2, gap/margins to zero, and synchronizes DockWidthPolicy. The final rightmost tile has an explicit self-link for DPAD_RIGHT, preventing focus from escaping to the Home settings action.
- **All Apps actions:** catalog long-press reused an action list that exposed Dock-only reorder commands for favorites. The catalog menu now offers app details, favorite removal and hide/restore only; left/right reorder remains in Dock-specific actions.
- **Glass/focus:** centralized `surface` and `glassSurface` builders halve surface-fill/highlight alpha while leaving text and strokes intact. Settings/Control Center focused backgrounds are transparent with the semantic outline; focused text uses the active theme's primary text color. Selected sidebar sections, Appearance chips and wallpaper-carousel items use a subtle fill without drawing the focus outline.
- **Settings scrolling and hierarchy:** the geometric focus router previously moved focus but did not explicitly scroll the owning viewport. It now resolves the containing ScrollView, maps target bounds into its coordinates and scrolls the focused control fully into view. If no focusable target exists in the requested vertical direction, the nearest ScrollView scrolls by a bounded viewport step. Sidebar focus also scrolls into view, and switching sections resets the detail viewport to the top. Back from nested Settings pages returns to Settings; a LIFO panel-back stack preserves deeper TV Manager parent screens; header Back and remote Back share the same handler. Home always routes to launcher Home. The About/System section suppresses the redundant generic section card and duplicate title.
- **Screensaver dismissal:** the manual Activity previously finished on every ACTION_DOWN. It now consumes passive input and finishes only for Back/Home. DreamService is interactive solely to receive keys and applies the same filter.
- **Screensaver layout:** both renderers reduce the clock to 52 design SP, shift it within the left half of the top card, add a current-month Monday-first calendar and highlight today. The news region grows after removing the bottom hint. Weather is smaller and multiline; news uses compact 66-unit two-line headline cards and adds only as many complete cards as fit.
- **Rates:** CBR JSON endpoint is attempted first, with official CBR XML as fallback; decimal values are formatted using Russian locale. Interrupted requests propagate cancellation rather than starting fallback I/O.
- **News:** Google News topic feeds plus RIA/TASS for Russia and BBC Russian/DW for world are merged, deduplicated and limited to headlines. Cache/last-good values, 15-minute source TTL, 2 MiB response cap and cancellation remain. Activity refreshes on every open and every 15 minutes; DreamService forces refresh on session start and on its 15-minute cadence.

### Tests and verification

- Added tests for Russian currency formatting, headline suffix cleanup/deduplication/limit and multiple configured feeds per region.
- Updated design-system tests for effective translucent alpha and theme-readable focus; updated DockWidthPolicy tests for compact tile dimensions.
- PR CI `50648133591`, Main CI `50648490044` and Publisher `50648796080` all succeeded. Main CI passed Unit Tests, Android Lint, Debug build/metadata, 20 wallpaper checks and signed Release APK verification. Publisher compared all four Release assets to the signed CI artifact before publishing stable v0.9.18.

### Safety and scope

- TV Manager package classification/operation code is unchanged; only nested panel Back navigation is aligned. No package disable/uninstall/data clear, user data reset, new permission/dependency, SDK/ABI/native change, OTA verification-contract change or signing-key change.
- Stable [v0.9.18](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.18) is `draft=false`, `prerelease=false`. APK `com.rftv.launcher`, versionName `0.9.18`, versionCode `30`, minSdk `24`, targetSdk `28`, compileSdk `35`, no native libraries (ABI-independent), APK Signature Scheme v2; size `9,722,591` bytes; SHA-256 `26658dc41f4589bbe15f669438cf5a59d1028c3264f3b721a49a312a57227f35`. Permanent certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` matched. Physical Sber acceptance remains pending; no claim is made that sources are reachable from StarOS or that DPAD/screensaver behavior has been physically verified.


## PR #109 — source audit update

- Removed the unused legacy wallpaper selection/decoding path and the build-time asset fetch/verification path associated with it. The 20 photo wallpapers and legal notices remain required by Gradle/CI.
- Removed four unused design tokens and their stale assertions; duplicate screensaver weather mapping now delegates to `RftvWeatherRepository`.
- Appearance chip updates now rerender only the detail column and retain the existing glass shell/backdrop; settings view callbacks are released when navigating away.
- OTA work is submitted to the existing network executor via cancellable Futures; active HTTP connection is disconnected on Activity teardown.
- TV Manager inventory and package detail PackageManager queries are dispatched to `tvManagerExecutor`; package analysis and safety policies are unchanged.
- PR #109 merged; `ScreensaverDashboardView` is the shared UI implementation. MainActivity is 5,767 lines on the v0.9.18 base after cleanup; stable v0.9.19 was published after successful CI and signed APK verification. Physical validation remains pending.


## 18. Owner UI feedback — app actions, Settings list, glass opacity and screensaver v0.9.21

Baseline: main `38e707e1be5e6b5b901c1d83b874cbbdbb7ca3c7`, stable v0.9.21/versionCode33. PR #111 merged.

### Requested behavior and source changes

- Dock long-press action order is now: Move → Remove from favourites → App settings.
- All Apps long-press is now: Add/remove favourite (toggle state) → Hide app → App settings. Dock-only reordering is not exposed in the general catalog.
- Settings → Applications contains only All Apps and Hidden Apps. All Apps opens a separate wide table with icon, first-install date, installed APK/split-APK size and a right-side gear opening Android's application details page. The displayed size is package APK footprint only; private data/cache is not included because ordinary launcher access cannot reliably read it without special usage access.
- Hidden Apps remains icon-only. Click launches the app; long-press opens the restore-to-general-list action. Restore persists the existing hidden-package preference and refreshes the icon grid.
- Generic right-pane Settings title and duplicate first cards are hidden in Appearance, Applications and Settings → TV Manager. TV Manager's internal screens and package-operation implementation are unchanged. The About section is renamed to «О лаунчере».
- Settings detail pane now scrolls a newly focused DPAD target into view. Existing saved scroll positions and nested-panel return focus are retained; physical OEM-remote validation is still required.

### Glass and screensaver

- One shared opacity divisor is used by light and dark reusable glass surfaces. Base fill/highlight alpha now uses divisor 4 rather than 2 (approximately half the previous rendered fill alpha); surface stroke alpha is also reduced. This is a material change to shared glass surfaces, not a new user preference or SharedPreferences key. Focus outline remains semantically distinct.
- Screensaver background scrim is lighter. News pipeline reads up to seven titles per RSS source, merges/deduplicates up to seven per region, and renders seven compact two-line items in the available 16:9 card.
- Currency fetch now tries official CBR XML first and the existing JSON mirror second. XML parsing accounts for currency Nominal; invalid/zero values are rejected. This is a source-level correction, not proof that the target TV can reach either endpoint.

### Automated verification and limitations

- Added currency parser cases (comma decimal, nominal conversion and invalid input) and seven-headline merge coverage.
- Updated design-system assertions for the shared alpha divisor and resulting dark/light fill alpha.
- PR CI `50733529978` and Main CI `50733902817` passed unit tests, Android lint, Debug build/metadata and all 20 wallpaper checks. Signed Release verification passed; Publisher `50734264466` published stable v0.9.21.
- Stable Release [v0.9.21](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.21) is `draft=false`, `prerelease=false`, with four assets. Signed APK size 8,029,535 bytes; SHA-256 `14e28e73479443d17bdc46c63b76b8d3b64a3127a918003c68e3556b2d4ae310`; permanent certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` matched. The GitHub APK asset digest matches the signed CI artifact.
- No physical screenshots, real remote DPAD run, app install/uninstall/storage screen validation, screensaver network test or Sber performance measurement is claimed; owner physical acceptance remains pending.
- TV Manager package analysis/disable/restore code, OTA verification, permanent signing key, SDK/ABI, dependencies, wallpaper content and user data remain outside scope.


## 17. v0.9.23 stabilization pass — PR #115 merged and released

### Confirmed fixes and implementation

- **Configurable weather location:** the repository retains the existing cache preference namespace and `snapshot` key, adds separate location fields, and stores a coordinate-derived cache identity in each new snapshot. A legacy snapshot without a location key is accepted only for the existing default Chelyabinsk coordinates. This prevents a previous city's cached forecast from appearing after a city change.
- **Manual city selection:** Open-Meteo Geocoding is used for city search; results are validated for coordinate bounds and de-duplicated. The selected display name, coordinates and time zone persist.
- **Explicit location detection:** runtime coarse/fine permission is requested only after the user activates the location action. A recent last-known fix is reused; otherwise a single location update is requested with a timeout. No continuous/background location tracking is added. Reverse geocoding failure leaves a truthful generic location label; manual selection remains available.
- **HOME launcher discovery:** the System section lists HOME activities returned by PackageManager and opens the OEM/system HOME settings route. RFTV does not attempt to set itself as default programmatically. OEM absence is reported rather than simulated.
- **Screensaver news layout:** the six visible headlines consume the available news-panel height instead of being capped at a fixed row height. Existing feed merge/deduplication and dashboard cache remain.
- **Currency freshness:** a stale rates cache is explicitly labelled as previous data. A cache entry without its own `rates_at` timestamp is treated as stale and eligible for refresh rather than borrowing a newer dashboard timestamp.
- **TV Manager journal integrity:** malformed JSON or structurally invalid snapshots/journal entries throw an integrity error rather than becoming empty state. Mutations require both stores to validate; a corrupt journal blocks preview, disable and restore. The UI shows an explicit blocked state and never labels the damaged journal as an empty history.
- **PackageManager fail-closed:** if HOME/Settings/IME/TV Input dynamic protection cannot be reliably enumerated, the package is treated as protected. A PackageManager inventory error is shown as unavailable, not as an empty disabled-package list.

### Regression and verification boundaries

- Added JVM coverage for location cache isolation, legacy-cache behavior, settings navigation icon count, TV Manager journal integrity gate and dynamic protection failure.
- Existing Wallpaper Pipeline, Bitmap ownership, request-generation, catalog, screensaver and OTA code paths were reviewed; no broad refactor or executor consolidation was justified.
- PR CI, Main CI, Unit Tests, Android lint, Debug build, signed Release verification, Publisher and all 20 wallpaper validations passed. APK asset SHA-256 matches the signed CI build.
- No physical DPAD, geolocation hardware, HOME OEM chooser, screensaver visual, currency network/offline or Sber/StarOS behavior is claimed until owner OTA testing.


### Published v0.9.23 artifact

- Release: https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.23
- Package/version: `com.rftv.launcher`, `0.9.23` / versionCode `35`.
- APK size: `8,043,559` bytes; SHA-256: `08c7051c10afa4503bc2b88a24b7965fc498c306faa8b325d5634185ac65c77d`.
- Permanent certificate SHA-256: `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`.
- ABI-independent; minSdk 24, targetSdk 28, compileSdk 35.
- Stable Release is not draft/prerelease; four assets are present and Publisher verified APK size/digest against the signed build.
- Physical Sber TV behavior is not covered by CI and awaits owner OTA acceptance.


## TV Manager traffic-light branch — pending CI

- Three-mode entry surface moved to `com.rftv.launcher.tvmanager.TvManagerScreen`, using RFTV glass surfaces and Settings focus navigation policy.
- Manual package inventory now displays RED/YELLOW/GREEN labels and indicators, search/filter controls, and YELLOW warnings that cite the CleanYourTV model(s) or explicitly say the package is unknown. RED stays locked.
- Auto batch candidate selection requires GREEN policy in addition to the existing PackageOperationPolicy decision. Existing snapshots, read-back verification and reverse-order rollback remain in TvManagerPackageController.
- Disabled list separates RFTV-owned snapshots (date + original state + individual/restore-all) from packages disabled before RFTV (read-only). Integrity failure blocks recovery actions.
- Visual/DPAD acceptance remains pending physical Sber testing. CI is not yet complete.


## 19. Комплексный source-level аудит после v0.9.26 — 2026-12-21

### База и автоматическая проверка

- PR #125 merged в main: `c4fb9d52705a156dd0715465dd9e4ec856b66d91`.
- Stable Release [v0.9.26](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.26), versionCode 38. Main CI `50831327975` и Publisher `50831951284` — SUCCESS; PR CI `50824578597` — SUCCESS.
- Signed APK: package `com.rftv.launcher`, minSdk 24, targetSdk 28, compileSdk 35, ABI-independent, 20 wallpaper assets. Размер 12,309,222 bytes; SHA-256 `fcb27900de6ad432227d95275e65e3aea503d83d94048830f077c743830ff120`. Permanent certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` совпадает.
- Инвентаризация merge commit: 49 Kotlin production files, 1 Java production file, 38 JVM test files, 0 Android instrumentation tests. `MainActivity.kt` — 6,485 строк на main; шесть executor pools (wallpaper, glass blur, app icons, network, TV Manager и local ADB) имеют явные shutdown paths в `onDestroy`.
- Feature branch для аудита: `feature/audit-product-polish-v0.9.26`, основана на merge commit PR #125. Новые изменения аудита не входят в опубликованный v0.9.26.

### PR #125 — визуальные изменения, вошедшие в v0.9.26

- Appearance: две строки выбора — светлые и тёмные обои; выбранная карточка отмечается radio-индикатором; OK на карточке выбирает изображение. Существующие preference keys и индексы сохранены.
- TV Manager Manual Cleanup: полноэкранная панель без верхнего заголовка; список встроен в единый ScrollView вместо фиксированного вложенного 390dp ScrollView. Индикация фокуса добавлена для package row и Switch.
- TV Manager TV Data: панель переведена в полноэкранную геометрию, чтобы вместить системные сведения.
- Источники проверены; реальная визуальная приёмка и DPAD на Sber не выполнены.

### Source-level проверка навигации и производительности

- Control Center использует явную 4×2 DPAD focus graph. Theme tile сохраняет собственный tag для восстановления фокуса после перестроения панели.
- Найден дефект RAM tile: после обновления показателя Control Center перестраивался без стабильного tag для RAM-плитки, поэтому фокус мог возвращаться на Wi-Fi. Дополнительно обработчик принудительно вызывал `System.runFinalization()` и `Runtime.gc()`, что могло вызывать ненужную паузу на слабом TV CPU.
- Исправление в feature branch commit `088a5daa29f63c367263901bc09b5f0fd4e0e8c3`: убраны принудительные GC-вызовы, добавлен стабильный tag `control-center-ram` и явное восстановление фокуса на RAM tile после обновления. Feature CI на runtime commit `088a5daa29f63c367263901bc09b5f0fd4e0e8c3` (`50831950148`) и latest-head CI `50833068375` завершились SUCCESS: JVM tests, Android Lint и Debug verification прошли.
- Жизненный цикл MainActivity проверен на source level: callbacks удаляются, LocationListener снимается, receiver unregister, ADB disconnect, pending wallpaper/blur Bitmap ownership очищается, все шесть executor pools завершаются. Это source review, не измерение heap/FPS.
- Wallpaper pipeline использует локальные bundled assets, файловый кэш, ограничение HTTP размера/таймаутов, временный файл с атомарным commit, latest-task cancellation и отдельный pending Bitmap registry. Не найдено оснований для общего переписывания pipeline.
- Screensaver Activity/DreamService имеют разные системные entry points; общая session guard предотвращает одновременный запуск. Полное визуальное совпадение нельзя подтвердить без экрана ТВ.

### TV Manager — source-level безопасность

- Preview блокирует мутации при повреждении snapshot/journal, недоступном PackageManager, недопустимом package ID и неподтверждённом service UID.
- Перед отключением snapshot синхронно сохраняется и читается обратно; операция выполняется только после явного preview/confirmation; результат проверяется через PackageManager read-back; ошибка вызывает rollback.
- Restore ограничен активным RFTV snapshot и возвращает точный исходный enabledSetting. Пакеты, отключённые до RFTV, не попадают в RFTV-owned restore list.
- Automatic candidates требуют verifiedOptional + high confidence + verified dependencies, GREEN traffic-light и разрешённого PackageOperationPolicy. Неуспешная batch операция откатывает уже применённые изменения в обратном порядке.
- Ошибка определения dynamic protection или TV Input services трактуется fail-closed. Exact profile для Sber SDX-50U4123B / Android 9 / MT9632 не подтверждён; автоматическая очистка на этом устройстве должна оставаться недоступной.
- Это статический анализ исходников и JVM policy tests. Привилегированные package operations на физическом Sber не запускались.

### Ограничения и дальнейшая проверка

- Android instrumentation/screenshot/DPAD test suite отсутствует. JVM tests не моделируют реальное Android focus engine, OEM key routing, Activity window geometry, GPU frame pacing и TV firmware.
- Не измерялись heap/native heap, cold/warm startup, frame time, blur latency, network retry cadence или энергопотребление на устройстве.
- Следующие этапы: завершить CI feature branch; продолжить экранный source review и безопасные точечные исправления; подготовить отдельный PR; после стабильного Release выполнить физическую приёмку по `DEVICE_TESTING.md`.


## 20. Screensaver remote dismissal and TV Manager confidence gate — current feature branch

- Branch: `fix/screensaver-dismiss-tvmanager-confidence-v0.9.27`, based on main `a130db01db0c8a0aa4fab35e0925f0f1a82383f0`.
- Source review confirmed both `ScreensaverActivity` and `RftvDreamService` dismissed only on Back/Home and consumed OK/DPAD. This contradicted the project requirement that ordinary remote input ends the screensaver.
- Shared `ScreensaverDismissPolicy` now treats ordinary remote keys (DPAD, OK/Enter, Back/Home and other keys) as dismissal input. Volume keys dismiss and are still delegated to Android; Power/Sleep/Wakeup remain system-owned. JVM tests cover the policy.
- Source review confirmed `PackageOperationPolicy.Mode.MANUAL` previously allowed LOW-confidence/unknown candidates after a warning. The policy now denies LOW confidence in both modes; a warning cannot substitute for evidence. MEDIUM-confidence manual candidates retain a separate warning/confirmation path. JVM policy tests were updated.
- On Sber SDX-50U4123B / StarOS 1.103.91, no exact matching profile is validated; unmatched package candidates remain LOW confidence, so package mutations stay unavailable and initial physical validation remains read-only.
- This is source-level behavior and JVM policy coverage; physical DPAD, volume-key behavior, screenshots and TV firmware acceptance remain pending. PR CI for this branch is not yet complete.


## 21. TV Manager integrity error presentation — current feature branch

- Branch: `fix/tvmanager-integrity-feedback-v0.9.27`, based on main `092dd17e1ae785cfac6844e3cf72150a19e0191f`.
- Confirmed: `TvManagerPackageController.preview()` returns null whenever `store.integrityVerified()` is false. If snapshots are valid but the journal is corrupt, Manual cleanup previously converted every null preview to RED/protected rows; Automatic cleanup could show an empty candidate list. Mutation was still blocked, but the UI did not explain the integrity failure and misclassified the result.
- Current fix: Manual cleanup performs an explicit snapshot+journal integrity gate before rendering package rows; Automatic and cleanup summary screens preserve integrity/scan errors and show an explicit blocked state instead of claiming there are no safe candidates. The controller also checks integrity at manual/automatic disable, single restore and restore-all entry points, returning an explicit error instead of allowing recovery against a corrupt journal. Operation-log screen remains the diagnostic source.
- Existing `TvManagerStoreIntegrityPolicyTest` verifies that both snapshot and journal validity are required for mutation. The UI error path itself still requires physical/Android UI acceptance.
- No package operation, snapshot or journal content was changed by this audit. CI for this branch is pending.


## 22. Release candidate v0.9.27

- Branch: `release/v0.9.27`, based on main `83e62e0a0ebed50e39043349d471574a2c7463c5`.
- Version bump: versionName `0.9.27`, versionCode `39`; package, minSdk/targetSdk/compileSdk, ABI, preferences, OTA contract and permanent signing key unchanged.
- Changelog consolidates PR #126 (RAM focus/GC), PR #127 (screensaver remote dismissal and low-confidence TV Manager lock) and PR #128 (snapshot/journal integrity status and mutation/restore gates).
- Stable v0.9.26 remains the latest published Release until this candidate passes PR CI, Main CI signed artifact verification and Publisher. No Debug APK is to be installed.
- Physical visual, DPAD, volume-key, Sber OEM and TV Manager acceptance remain pending owner OTA installation.


## 23. Current baseline — stable v0.9.27 (2026-12-22)

- Main HEAD: c670dbce78531f31061996b5a8fb42367cc041b7; PR #129 merged. Stable Release v0.9.27 / versionCode 39 is published.
- Main Android CI [50842943744](https://github.com/gonscharovd/rftv-launcher/actions/runs/50842943744) and Publisher [50843553041](https://github.com/gonscharovd/rftv-launcher/actions/runs/50843553041) succeeded. APK size 12,310,554 bytes; SHA-256 51cb5e43e23bf9e50367598e50f14520f021973efc9c6ccad3f14d7b1a1d613f; permanent certificate fingerprint remains 22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917.
- PR #126 removed forced GC from RAM refresh and restores focus to the RAM tile.
- PR #127 makes ordinary remote input dismiss both RFTV screensaver paths and blocks LOW-confidence/unknown package mutations.
- PR #128 makes snapshot/journal integrity a mandatory gate for manual/automatic disable and restoration; invalid stores surface an explicit blocked/error state.
- Source confirms the Home clock/date lockup is in the upper-left safe area; the weather pill and Control Center trigger are in the top row. Do not copy the older product-context statement that places the Home clock in the center.
- The screensaver uses a shared dashboard: clock beside a current-month calendar, weather, centered CBR rates and one unified News card containing up to six interleaved Russia/World headlines. The calendar remains; there is no duplicate date label under the clock.
- MainActivity.kt currently contains 6,518 lines. Avoid a wholesale rewrite; extract only stable responsibilities with tests.
- Automated suite currently has JVM unit tests and Android Lint/build checks. No Android instrumentation, screenshot or automated full DPAD traversal tests were found in the repository tree.
- Physical visual, DPAD, volume-key, DreamService/OEM, OTA and Local ADB acceptance on Sber remain unverified. First TV Manager validation must remain read-only.
- This is a source/code/CI audit, not a physical device acceptance report.
