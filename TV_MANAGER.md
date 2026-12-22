# RFTV TV Manager

## Priority and current implementation status

**Current stable implementation: v0.9.28 (versionCode 40).** The three-state traffic-light policy, bundled CleanYourTV reference asset, three-mode TV Manager entry screen and separated view of RFTV-owned versus previously disabled packages are merged into main and included in the stable Release. Package operations remain fail-closed and use the built-in local ADB bridge; Android 11+ uses Wireless debugging pairing, Android 7–10 probes loopback TCP 5555. If the OEM firmware does not expose a usable ADB endpoint, analysis and the traffic light remain available in read-only mode.



The initial PackageManager inventory and Shizuku-based operation foundation shipped in **RFTV Launcher v0.9.0** (versionCode 12). The embedded Local ADB bridge, traffic-light policy and current three-section UI were integrated later (v0.9.24–v0.9.28). The local ADB bridge and package-operation flow have not yet been validated on the target Sber TV; initial acceptance is read-only.

- Device and package inventory through Android PackageManager.
- Package details: requested permissions, granted/denied state, declared services/receivers/activities, category, risk, confidence and analysis limitations.
- Sensitive permissions are metadata, not proof of recording, tracking or data transmission.
- Built-in pure Kotlin/JVM ADB host client with a narrow local Binder adapter; no ADB executable or ABI-specific native libraries are packaged.
- Manual cleanup UI with a searchable package list, per-package switches, package-specific confirmation, protected-package locks and DPAD navigation.
- Durable before-change snapshots, operation journal, read-back verification, exact-state restoration and reverse-order restore-all.
- Automatic batch orchestration with fail-fast behavior and reverse-order rollback. It remains unavailable until an exact tested profile explicitly marks optional packages, high confidence and verified dependencies.
- No package was disabled during development. Physical device testing has not yet been performed; the first target-device validation must remain read-only.

## Stable v0.9.28 interface structure and acceptance rules

The v0.9.27 TV Manager entry surface contains exactly three user-facing sections:

1. **Automatic cleanup** — performs a read-only candidate scan and displays only GREEN candidates that pass exact model/firmware matching, high-confidence analysis, dependency verification and protected-package checks. Entering the screen never disables packages.
2. **Manual cleanup** — searchable package inventory with app icon, package name, traffic-light indicator and enabled/disabled status. Rows are sorted GREEN, then YELLOW, then RED. GREEN means verified for the exact device/firmware; YELLOW means reference observations exist on other configurations or no exact confirmation exists; RED means system/protected and cannot be disabled.
3. **TV data** — model/Android/firmware/hardware information, local ADB connection status and connection action, package inventory/diagnostics, and a bulk restoration action.

Bulk restoration is intentionally limited to packages with intact, verified RFTV-owned before-change snapshots and requires a working shell provider. It restores the recorded original state, not an unconditional enabled state. Packages disabled by the owner or firmware before RFTV are excluded. If the journal is damaged or shell access is unavailable, restoration is blocked and the UI reports why.

On the confirmed Sber SDX-50U4123B / StarOS 1.103.91 target, no exact imported profile match exists. Therefore, an empty GREEN automatic-cleanup result is expected and correct until the exact firmware and inventory are independently reviewed. YELLOW is not a claim that a package is safe on this target.

Secondary panels rely on the physical Back key; redundant visible Back/Close buttons have been removed. First physical acceptance must remain read-only.

In v0.9.27, Manual cleanup is presented as a full-screen panel without a duplicate top header. The package inventory is part of the panel's single vertical ScrollView (no nested fixed-height package scroller), and both the package row and Switch expose a visible focus treatment. TV data also uses the full-screen panel geometry to avoid crowding long device-information content. These changes passed CI; physical Sber layout/DPAD acceptance remains pending.

## Pending TV Manager work on the current feature branch

The branch `feature/tv-manager-ux-safety-2026-12-22` is based on the DPAD stabilization branch and is not yet merged or released. It restructures the Settings → TV Manager area into four destinations, in this order:

1. **Данные о ТВ** — model, firmware, CPU, memory, display and installed-package inventory. The read-only inventory retains its own search.
2. **Настройки менеджера** — Local ADB connection and actual permissions, exact-profile status, operation-store integrity, restore-all, disabled-package inventory and operation journal.
3. **Автоматическая очистка** — read-only preview; only exact-profile, high-confidence, dependency-verified GREEN candidates can be offered.
4. **Ручная очистка** — the full installed-package list, sorted GREEN → YELLOW → RED, with color filters but no name-search field. Package-specific details remain available.

ADB diagnostics and restoration controls are moved out of the device-information page into Manager Settings. The disabled-package and journal views are reachable from that section. The previously unreachable standalone three-tile TV Manager screen and its obsolete entry methods are removed rather than maintained as duplicate navigation paths.

The manual Switch policy has explicit states: an enabled package with no RFTV snapshot may be disabled only when the current decision allows it; a package disabled by RFTV may restore only its recorded snapshot; a package already disabled before RFTV remains locked; an enabled package with a still-active snapshot is restored through the explicit restore action, not by changing the Switch. Cancelling a confirmation restores both the previous checked state and the policy-derived enabled/disabled state of the Switch.

Package inventory scans now verify snapshot/journal integrity once per scan and reuse already-read PackageManager metadata for hard-protection checks. If a preview is unavailable, the UI reports an unverified state rather than treating missing evidence as proof that a package is critical or safe. These changes do not broaden package-operation permissions or add package deletion.

Acceptance remains pending CI and physical testing. No package is disabled during development. The target Sber TV's first acceptance remains read-only.

## Package analysis: evidence and limits

The report reads declared permissions and component metadata from PackageManager. A requested permission is not proof that an app used the capability. A shared system UID can make permission grants appear on unrelated packages. Internet access alone is not evidence of tracking or exfiltration.

This screen does not read AppOps history, packet captures, runtime sensor use or remote endpoints. Where sensitive permissions and network access coexist, the report requests review with low confidence; it does not assert surveillance. Declared services and receivers do not prove that a component is currently running.

Package dependencies are not fully resolvable through PackageManager on all supported TV builds. Unknown dependencies remain unknown and trigger a manual warning; they are never treated as safe.

## Reference catalogue and attribution

Reference data adapted from [Gathin23/CleanYourTV](https://github.com/Gathin23/cleanyourtv), distributed under the MIT License.

The generated `app/src/main/assets/tv_manager/tv_profiles.json` catalogue is built from all upstream `examples/*/tv.json` model records and their `debloat*.txt` package lists. The primary list and additional variant lists remain separate. The top-level `commonPackages` index aggregates package observations across models and records exactly where each package appeared. The loader also merges the two curated Sber profiles from the retained v1 reference asset; profile IDs are deduplicated, so the generated catalogue does not hide the Sber observations.

The importer is `scripts/import_cleanyourtv.py`. The scheduled/manual GitHub Actions workflow `.github/workflows/update-tv-profiles.yml` refreshes the data weekly and opens or updates a reviewable PR. It copies the upstream MIT `LICENSE` verbatim and regenerates `NOTICE`.

Package identifiers and device notes are reference material. A package appearing in a donor debloat list is not universally safe and does not grant RFTV GREEN status. Imported safety flags remain false; exact device matching, platform RED protection and independent dependency verification remain mandatory. RFTV summaries do not claim that a package is safe on another model.

## Exact profile matching

Automatic cleanup requires every identity dimension below to match:

- manufacturer and retail model;
- board/hardware and device/product identifiers;
- exact Android SDK/API level;
- exact build fingerprint (firmware);
- exact supported ABI set.

All fields must be explicitly present in a reviewed profile. Empty manufacturer/model/build/ABI fields are a hard non-match. No substring or generic platform match is accepted. This intentionally favors false negatives over applying a profile to the wrong television.

A profile match alone is not permission to disable packages. Every automatic candidate must additionally be explicitly marked optional, have high-confidence analysis, have verified dependencies and pass the protected-package policy.

The primary RFTV target, Sber SDX-50U4123B on Android 9 / API 28 with MediaTek MT9632 / ARMv7, does not match any imported reference profile, including the two curated Sber entries; their hardware and firmware identifiers differ. Its exact build fingerprint and package inventory have not yet been validated. Automatic cleanup is therefore unavailable on this target; manual cleanup is the only supported selection mode once local ADB is connected.

## Privileged access

An ordinary Android application runs under its own UID. Enabling Developer options or ADB debugging does not grant the app ADB Shell permissions. RFTV therefore uses an embedded ADB host client, not app-UID shell commands.

- Android 11+: the TV Manager exposes a six-digit Wireless debugging pairing screen. RFTV discovers the pairing/connect endpoints over local mDNS, performs the ADB pairing protocol, and stores the host private key under the app-private `filesDir/adb/` directory. A previously paired key is reused on later launches.
- Android 7–10: RFTV makes a bounded connection attempt to `127.0.0.1:5555`. It does not enable TCP debugging or change system settings. If the OEM build does not expose an authorized local ADB listener, package changes remain unavailable and the traffic-light analysis continues in read-only mode.
- The bridge exposes only the existing fixed package enabled-state AIDL operation; it does not expose arbitrary shell commands, package uninstall, data clearing or generic scripts.
- A connected ADB transport is verified by executing a harmless shell probe. A successful socket open alone is not considered a connection.
- ADB host identity is kept in app-private storage and is not written to SharedPreferences or external storage.
- Shizuku transport was removed on 2026-12-22 after call-site audit proved the permission request path unreachable. Local ADB is the only built-in privileged provider; the AIDL contract remains because LocalAdbShellBridge implements it.
- Root is not assumed or requested. The bridge verifies the actual UID with `id -u` and accepts only UID 2000 (ADB shell) or UID 0 (only when the OEM already exposes a root ADB daemon). The observed UID is reported to the controller; it is never hardcoded. Each package operation still requires the existing snapshot, explicit confirmation, policy checks and read-back verification.

The local ADB implementation is provided by Kadb (Apache-2.0), a pure Kotlin/JVM client. The Android dependency uses the platform Conscrypt provider; RFTV does not package ABI-specific `.so` files for ADB.

## Manual cleanup safety

- Each package is shown with display label, package ID, system/user state, enabled state and protection status.
- Package details expose requested permissions and declared component counts. Unknown dependencies are explicitly identified.
- The owner must confirm each disable operation separately. The warning explains that the app or dependent TV features may stop working.
- A package with LOW analysis confidence or unknown identity is not disableable even in Manual cleanup; a warning is not a substitute for evidence. Such entries remain read-only. MEDIUM-confidence manual candidates may proceed only through a package-specific warning and explicit confirmation; HIGH-confidence candidates still require the normal preview and confirmation.
- The current Sber SDX-50U4123B / StarOS 1.103.91 profile is not validated. Because unmatched packages are LOW confidence, manual package changes on this target remain unavailable; the initial TV Manager acceptance is read-only.
- If snapshot/journal integrity validation fails, Manual and Automatic cleanup must show an explicit blocked/error state rather than treating missing previews as RED/protected packages or reporting an empty safe-candidate list. Package mutation remains blocked until integrity can be verified; the operation journal screen provides the diagnostic message.
- Protected packages are locked: RFTV, HOME/launchers, System UI, Settings, installer, permission controller, package manager, input methods, active screensaver, network, Bluetooth, audio/video, remote/input and known OEM/SoC components.
- Packages already disabled before RFTV are not adopted into its restore set.
- Only primary Android user 0 is supported by the package bridge.
- No package uninstall, data clearing, generic debloat script or arbitrary shell command is exposed.
- Disabling uses the reversible DISABLED_USER state.
- Before every change, RFTV synchronously saves and reads back the original PackageManager enabled-setting integer, effective ApplicationInfo.enabled flag, provider, user and device build fingerprint.
- After the command, PackageManager state is read back. A zero exit code alone is not considered success.
- If the result cannot be verified, RFTV attempts immediate exact-state rollback. If rollback also fails, the snapshot remains available for recovery.
- Restore applies the captured original state (DEFAULT, ENABLED, DISABLED, DISABLED_USER or DISABLED_UNTIL_USED), never a generic ENABLED state.
- Restore-all processes only RFTV-owned snapshots in reverse operation order. Packages disabled by the owner or another app are not changed.
- The journal is app-private, bounded to the latest 500 events and records before/after state, provider, timestamp and result.
- Stable v0.9.23 validates the snapshot store and journal before any package mutation. Malformed JSON or structurally invalid entries are integrity failures, never an empty history; disable/restore operations fail closed until the store can be read and validated.
- If PackageManager cannot reliably enumerate HOME/Settings/IME/TV Input protection, the candidate is treated as protected. Inventory/journal failures are reported as unavailable in the UI rather than presented as an empty list.

Restoring an exact RFTV-owned snapshot is allowed even if a package became protected after a later app/profile update; disabling that package remains blocked.

## Verification and limitations

- Unit tests cover package policy, profile matching, protected identities, exact enabled-state enum handling, unknown/manual warnings, dependencies, snapshot requirements and rollback decisions.
- CI builds Debug for diagnostics and verifies a signed Release APK using the persistent Release key.
- CI does not prove the local ADB endpoint or Wireless debugging pairing works on a particular OEM firmware.
- No physical test has yet been performed on Sber SDX-50U4123B / StarOS 1.103.91 / Android 9 / MT9632.
- Do not disable any package on the TV until the owner has confirmed that local ADB connects and the package inventory matches the TV. First physical validation should be read-only: connection, UID, inventory and package details.

## Adding a model profile

A new profile must be based on a traceable source and a verified inventory from the exact model/firmware. It must include:
- manufacturer, retail model, board/hardware, device/product, exact build fingerprint, Android API and ABI set;
- package IDs, human-readable purpose and evidence;
- explicit keep/protected list;
- optional packages with confidence and dependency review;
- test scope: cold boot, reboot, HOME, remote, HDMI, audio/video, networking, standby and OTA;
- known side effects and exact restoration steps;
- source URL, author attribution and applicable license.

A reference-only profile may identify a model, but it must not enable automatic cleanup without an independently tested optional-package list.


## Historical audit note — superseded by current implementation

The following paragraphs were written during the 2026-11-10 source audit and are retained only as historical context. They are **not current implementation gaps**: later source changes added the protections described below.

Current main includes hard-protection checks for shared UID android.uid.system, persistent applications and packages providing TvInputService, in addition to explicit package rules and dynamic HOME/Settings/IME/screensaver/TV input protection. This is implemented in PackageTrafficLightPolicy.kt and TvManagerPackageController.kt, with JVM policy/controller tests.

Current safety contract:
- RED protection is absolute and cannot be overridden by imported donor data.
- GREEN requires an exact model/firmware profile, explicit optional-package evidence, high confidence and verified dependencies.
- All unmatched/unknown packages remain YELLOW; LOW-confidence and unknown packages cannot be disabled in Manual mode.
- Snapshot and journal integrity must be verified before manual/automatic disable, single restore or restore-all. Failure blocks the operation and must be shown as an explicit error state.
- Restore returns only to a verified RFTV-owned original snapshot; it never enables every package or adopts packages disabled before RFTV.
- The current Sber SDX-50U4123B / StarOS 1.103.91 / Android 9 / MT9632 has no validated exact profile. Automatic GREEN candidates must remain unavailable, and first physical validation must be read-only.
- No signed online profile database is implemented. Bundled CleanYourTV records are local reference-only observations and never grant GREEN status.
- The bridge, pairing and package operations are source/CI tested but have not been physically validated on the target Sber TV.
