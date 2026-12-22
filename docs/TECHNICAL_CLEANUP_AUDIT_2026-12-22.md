# RFTV Launcher — техническая инвентаризация и очистка (2026-12-22)

## Scope and baseline

- Baseline: `main` after PR #131, commit `da448b204a237cfd34d86fb939548fa52cda9afe`.
- Work branch: `maintenance/remove-dead-shizuku-path-2026-12-22`.
- Product boundary: universal Android TV Launcher; TV Manager is optional; no new user-facing features.
- No changes to application identity, minSdk/targetSdk, version, ABI strategy, OTA metadata, signing configuration, persistent preference names, or user data.

## Confirmed runtime cleanup

### Shizuku transport — removed

The runtime path was unreachable from the app's own UI/code:

1. MainActivity registered `Shizuku.OnRequestPermissionResultListener`.
2. The listener called `bindTvManagerShizukuService()` only after a permission-result callback with the matching request code.
3. Repository-wide source inspection found no call site for `TvManagerShizukuBridge.requestPermission()` / `Shizuku.requestPermission()`.
4. The bind method was therefore reachable only through a callback the application never initiated. There was no other caller of the bind method.
5. All 48 runtime Java/Kotlin source files and all 39 JVM test source files were scanned on the maintenance branch: no Shizuku API, bridge, service or policy references remain after removal. The remaining `ITvManagerShellService` references belong to the Local ADB Binder implementation/controller and its AIDL contract.
6. The Shizuku Provider declaration and API/provider Gradle dependencies existed, but did not make this app path reachable.

Removed:
- `dev.rikka.shizuku:api` and `dev.rikka.shizuku:provider` dependencies;
- `ShizukuProvider` Manifest declaration;
- `TvManagerShizukuBridge.kt`;
- `TvManagerShellService.kt`;
- MainActivity permission listener, ServiceConnection, bind method, lifecycle registration and unbind calls;
- stale Shizuku policy labels.

### AIDL and Local ADB — retained

`ITvManagerShellService.aidl` is still required by `LocalAdbShellBridge.java`, which implements the Binder interface directly. The AIDL contract was intentionally retained; Local ADB pairing, persisted identity, shell UID validation, and package-state operations were not removed.

### Transport identity — corrected

Previously the package controller inferred the transport from UID alone:
- UID 0 was labelled `Shizuku root`;
- UID 2000 was labelled `Shizuku ADB` (or Local ADB in the snapshot label).

This was incorrect because Local ADB can also report UID 0. MainActivity now records an explicit transport mode (`LOCAL_ADB_ROOT` / `LOCAL_ADB_SHELL` / `NONE`). The controller checks that the current Binder UID matches the expected UID for that explicit Local ADB mode before preview, disable, or restore. New operation snapshots record `Local ADB root` or `Local ADB shell`. Existing snapshots and SharedPreferences keys are not migrated or rewritten.

The pure policy rejects an unknown transport mode even if capability flags are accidentally set.

## Second-pass dead-code cleanup

A second source-level pass found and removed small pieces that had no runtime consumer:

- Removed unused `PackageOperationPolicy.Action` and unsupported/unreferenced access modes `DEVICE_OWNER`, `EXTERNAL_ADB`, and `ROOT_SHELL`. The current policy now names only the built-in Local ADB modes and `NONE`.
- Replaced `PackageOperationPolicy.OriginalState` (whose fields were never read) with an explicit `hasOriginalState` boolean. The actual original enabled state remains in the existing TV Manager snapshot store; persisted `originalHidden` metadata and all storage keys are preserved.
- Removed the unused `knownOnOtherModels` input from the traffic-light policy. Reference observations remain available to package analysis, but only an exact model/firmware match can grant GREEN.
- Removed an unused TV inventory unknown-state counter, unused `FocusBounds.width`, and the aggregate `SUBPAGE_RETURN_TAGS` list that had no runtime consumer (individual return-tag constants remain).
- Kept `BatchResult.rollbackMessages`: it is populated during batch rollback and displayed by MainActivity, so it is not dead code.

These are internal cleanup changes only; no screen, setting, navigation behavior, persisted key, or user-facing feature was changed.

## Initial Manifest and dependency review

Manifest components retained because they have active product/system roles:
- MainActivity: HOME and LEANBACK launcher entry points;
- ScreensaverActivity: required manual RFTV screensaver;
- OtaInstallReceiver: Android package-install result callback;
- RftvDreamService: optional OEM/system DreamService integration.

Permissions reviewed against app features:
- QUERY_ALL_PACKAGES: installed-app catalog and TV Manager inventory;
- INTERNET: weather/news/FX data and OTA;
- ACCESS_WIFI_STATE / CHANGE_WIFI_MULTICAST_STATE: local ADB mDNS discovery;
- ACCESS_COARSE_LOCATION / ACCESS_FINE_LOCATION: optional location-based weather;
- REQUEST_INSTALL_PACKAGES: user-confirmed OTA package installation.

No WorkManager dependency or Worker implementation is part of the current Gradle setup. The remaining non-test runtime dependencies are Kadb and pure-JVM SPAKE2 for embedded Local ADB; JUnit is test-only. These were retained because LocalAdbShellBridge loads/uses their APIs reflectively.

This is a focused static review, not yet a full resource/unused-import scan. CI lint and tests remain required.

## GitHub inventory

At the inventory snapshot after creating this maintenance branch:
- 138 branch refs total (including main and this maintenance branch);
- 131 pull requests found across both REST pages;
- 0 open pull requests at the inventory snapshot before creating this cleanup PR (#132), which is now the sole open PR;
- 128 branch refs matched at least one PR head;
- 126 of those refs correspond to merged PRs;
- 2 refs correspond only to closed, unmerged PRs: `docs/project-memory-system` (#15) and `fix/tv-acceptance-ui-v0.9.25` (#122);
- 8 other refs have no PR association (excluding main and this maintenance branch).

Notable unmerged/orphan branches were compared with main:
- `automation/update-tv-profiles`: 1 commit ahead, 0 behind; contains an unmerged TV profile catalogue change. Preserve for review.
- `audit/product-polish-v0.9.26`: 1 commit ahead, 6 behind; contains a small MainActivity change. Preserve pending review.
- `feature/release-candidate-validation`: 1 commit ahead, 254 behind; contains a small CHANGELOG-only change. Preserve pending review.
- `feature/visual-shell-foundation`: 1 commit ahead, 116 behind; contains a standalone visual audit document. Preserve pending review.
- `docs/project-memory-system` (#15): 55 unique commits ahead and 239 behind; its documentation is superseded in part, but the unique project-memory material has not been fully audited. Preserve.
- `fix/tv-acceptance-ui-v0.9.25` (#122): 18 unique commits ahead and 10 behind, with runtime/UI changes. A later clean PR #123 was merged, but the unique branch diff has not been fully reconciled. Preserve pending review.
- `docs/release-v0.9.13-status`, `feat/system-settings-weather-home-launcher`, `feature/0.9.0-tvos-visual-wallpaper-weather`, and `stabilization/v0.9.23-polish` are behind main with no unique commits in compare results; they are deletion candidates if/when a supported branch-ref deletion operation is available.

126 refs tied to merged PRs are likely cleanup candidates, but branch deletion must still be performed only after verifying no external work depends on them. The connected GitHub toolset exposes branch listing/creation/ref update but no branch-ref deletion operation. The generic GitHub fetch action is GET-only; no DELETE request was attempted. Therefore no branch refs were deleted.

## Verification status

- Static source/call-site audit: completed for Shizuku, AIDL, Local ADB and the listed Manifest/dependency declarations.
- Runtime changes: implemented in this branch.
- Unit tests: updated with explicit Local ADB mode and unknown-transport rejection; execution pending CI.
- Gradle build, lint, test suite, API/ABI checks: pending PR CI.
- Physical TV behavior: not tested; no APK installed.
- Release/OTA: unchanged; no Release published by this documentation/code cleanup.

## Remaining audit work

- Complete the broader unused-resource, unused-import, worker/receiver, and dependency call-site scan after CI.
- Review the unique changes in the preserved orphan/unmerged branches before any deletion.
- Delete stale branch refs only when a supported deletion action is available and the candidate's unique history has been reviewed.
