# TV Manager privileged package-management architecture

## Status

The published baseline is v0.9.32/44. Candidate v0.9.33/45 corrects the legacy authorization frame while retaining local-only operation.

**Stable implementation: v0.9.30.** The current TV Manager uses the built-in `LocalAdbShellBridge` as its only built-in privileged package-operation provider. The unreachable Shizuku permission/bind path and its dependencies were removed in the 2026-12-22 maintenance branch. The first target-device check remains read-only.

This document defines the implementation boundary for reversible package management. The original v0.9.0 implementation used a Shizuku UserService. The stable implementation replaces Shizuku as the normal user path with an embedded pure Kotlin/JVM ADB host client, while retaining durable snapshots/journal, a transactional per-package controller, manual cleanup UI and automatic batch safety gates. Automatic cleanup remains unavailable until a target-specific profile validates the full device fingerprint, optional packages and dependencies.

The local ADB bridge and package-operation flow have not yet been physically tested on Sber SDX-50U4123B / StarOS 1.103.91 / Android 9 / MT9632. The first device test must be read-only.

## Access providers

TV Manager must discover capabilities at runtime. A setting such as Android's global ADB-enabled flag is diagnostic information only; it is never proof that RFTV can execute shell commands.

1. **Ordinary Android application** — read-only PackageManager inventory and public device facts. It cannot disable unrelated system packages.
2. **Device Owner / Profile Owner — not implemented in this release.** There is no DevicePolicyManager bridge or device-admin receiver in the current app. This is a future architecture option only; do not display it as an available provider or imply that RFTV can provision the role. Hiding is not the same operation as changing enabled state.
3. **Built-in local ADB (current primary provider)** — `LocalAdbShellBridge` embeds the pure Kotlin/JVM Kadb client. On Android 11+, the owner pairs from the launcher using the six-digit code shown by Wireless debugging; mDNS discovery is restricted to addresses assigned to the TV itself. The host certificate/private key is stored in app-private `filesDir/adb/` and reused. On Android 7–10, RFTV checks TCP 5555 only on loopback and IPv4 addresses assigned to this TV with short bounded timeouts. If the OEM firmware does not expose that endpoint, package operations remain unavailable while analysis stays read-only.
4. **Shizuku — removed.** The old user-service implementation had no reachable permission-request call site and has been removed. No Shizuku or Sui integration is shipped by the current branch.
5. **External ADB host — not implemented.** There is no companion app or external bridge protocol in this release. Any future design must authenticate the host, require explicit pairing and per-session consent, restrict commands to a fixed package-operation API, and avoid exposing an unauthenticated TCP shell on the TV.

A provider is not considered available merely because a helper app is installed, USB/Wi-Fi debugging is enabled, an IP address is known, or a port is displayed. Each capability is probed independently and non-destructively.

## User-facing flow

TV Manager has four sections. TV data shows read-only information. Manager settings shows access, disabled packages and the log. Automatic and Manual cleanup use the verified profile and evidence rules.

### Automatic cleanup

1. The owner enables Developer options and ADB debugging in the TV settings.
2. RFTV detects the exact TV model, manufacturer, board, hardware/SoC, Android API, build/firmware fingerprint and ABI.
3. RFTV finds a matching, reviewed device profile. A profile is valid only for the identifiers and firmware range it explicitly covers.
4. RFTV checks the built-in local ADB connection and confirms shell UID 2000 by executing a harmless shell probe. On Android 11+, pairing is performed in the launcher with the six-digit Wireless debugging code. On Android 7–10, only addresses assigned to this TV are attempted. This proves the transport identity, not that the OEM firmware permits every package operation.
5. RFTV previews only profile-listed packages explicitly marked optional with high confidence and verified dependencies.
6. Immediately before each owner-approved change, it persists and reads back the original state snapshot, then requests the fixed package-manager operation and verifies the effective state.
7. On the first failure or unexpected state, it stops and attempts to restore the exact original state.

Developer options and the global ADB debugging toggle are not themselves a grant of shell privileges to an ordinary application. RFTV must show the exact missing step/provider. On Android 9, local ADB over TCP is firmware-dependent; RFTV does not enable it or change system settings. If a local listener is absent, package changes remain locked and analysis continues normally.

If no exact profile exists, the firmware is outside the tested range, or the privileged channel cannot perform the operation, automatic cleanup is unavailable. Manual cleanup may propose corroborated YELLOW packages under [the decision of 2026-12-23](TV_MANAGER.md). LOW-confidence/unknown candidates remain locked.

### Manual cleanup

Manual cleanup displays the installed package inventory with a per-package enable/disable switch and a clear status indicator. Each row explains the package name, display label, category, system/user status, declared permissions, exported services/components where available, known dependencies, analysis confidence and risk. The UI must distinguish facts from heuristics.

- Protected packages (RFTV, HOME/launcher, System UI, Settings, installer, permission controller, package manager, network, Bluetooth, audio/video, remote/input, update and essential OEM/SoC services) are always locked and cannot be toggled.
- Packages already disabled before RFTV are shown as already disabled and are not adopted into RFTV's restore set.
- A package with LOW confidence or unknown identity is not eligible for disable in either Automatic or Manual mode. A warning cannot replace missing evidence; the switch remains unavailable.
- MEDIUM candidates may be proposed only manually under the documented corroboration, dependency, access and confirmation checks.
- The switch is actionable only when the built-in Local ADB Binder is connected and its explicitly recorded transport mode (Local ADB shell/root) matches the actual UID 2000/0 returned by the Binder. UID 0 is accepted only when the existing ADB daemon already runs as root; RFTV never requests or enables root. This confirms a privileged channel, not the success of a particular OEM package-manager command; every owner-confirmed operation is verified after execution. Otherwise show the reason and keep the switch unavailable.
- Turning a package off first commits and verifies its exact original state snapshot. Only then may the provider execute the operation. Read the effective state back and verify it.
- Turning it back on restores the captured original enabled setting, not a generic ENABLED state. This includes restoring DEFAULT, DISABLED_USER and DISABLED_UNTIL_USED exactly.
- If a manual operation fails verification, revert the switch and report the error. Do not display a successful state based on the command exit code alone.

Automatic and manual operations share the same snapshot store, operation journal, provider verification and rollback mechanisms. Manual mode changes who selects a candidate; it does not bypass protected-package rules or access checks.

## Android 9 / target-device constraints

- Android 9 (API 28) does not have Android 11's on-device Wireless debugging pairing workflow. ADB-over-network availability and port are firmware-dependent.
- Android 9 OEM firmware may not expose an authorized adbd listener on local TCP 5555. RFTV only attempts a short connection to that local endpoint; it does not enable TCP debugging, open ports or change settings. Without a usable shell channel, TV Manager remains in read-only analysis mode.
- Device Owner package hiding is available from API 21, but only for an actual device/profile owner (or an appropriately delegated package-access role). It hides a package; it does not provide a general package-manager shell.
- RFTV must display the exact access mode and tested capabilities. Unsupported operations remain disabled in the UI.

## Package eligibility

A package may enter a proposed disable batch only when all conditions hold:

- the device fingerprint exactly matches a profile tested for the current board/hardware, device/product, Android API and relevant firmware/build;
- the package is explicitly listed as optional in that profile, with traceable evidence and a test record;
- analysis confidence is high; package identity, role and required dependencies are reviewed;
- no unresolved dependency exists;
- the package is not RFTV itself or any protected Android, TV, OEM, SoC, input, remote, network, installer, audio/video, update, account, setup or launcher component;
- the active provider identity/UID is verified; the exact package-manager command is verified by read-back only after the owner-approved operation;
- the original state snapshot has been persisted and verified before the first change.

A profile match alone is never permission to apply a profile. Unknown, low-confidence, untested, newly installed or firmware-mismatched packages are never eligible.

## State snapshot and restoration

Before a change, persist an immutable record containing at least:

- package name and user ID;
- original PackageManager enabled-setting integer (including DEFAULT, ENABLED, DISABLED, DISABLED_USER and DISABLED_UNTIL_USED);
- the observed `ApplicationInfo.enabled` flag (effective enabled state at capture time);
- Device Owner hidden state when that provider is used;
- provider and provider identity/UID;
- device fingerprint, Android build fingerprint, timestamp and operation ID.

Do not collapse DEFAULT into ENABLED: the exact original setting must be restored. Do not treat packages that were already disabled before RFTV as RFTV-managed. Restore only packages with a verified RFTV operation record, and restore each package to its captured original state rather than enabling everything.

If a snapshot cannot be saved and read back successfully, no change is allowed.

## Transaction and rollback

- Preview the complete batch: package purpose, evidence, confidence, dependencies, expected side effects, access provider and exact requested state.
- Require explicit owner confirmation immediately before execution.
- Apply one package at a time; after each operation, query and verify the resulting state.
- Stop at the first error, bridge disconnect, unexpected state or failed verification.
- Roll back already-applied changes in reverse order using their exact snapshots. Report both the original failure and every rollback result.
- Keep an append-only journal with before/after state, provider, result, timestamp and error details. Never report success based only on a zero exit code.
- Provide per-package restore and restore-all for RFTV-managed changes only.
- Re-scan after firmware or package updates. A changed fingerprint invalidates the old profile for new changes; previously saved snapshots remain available for restoration.

## Command and transport safety

- Never expose a general shell, command editor or arbitrary command execution surface in TV Manager.
- Use typed provider methods and fixed operation enums. Pass package names as validated arguments; never concatenate untrusted package names into shell command strings.
- Never uninstall packages, clear app data, disable all apps in a category, or run a generic "debloat" script.
- Do not change ADB debugging, network settings, developer options, bootloader, recovery or root configuration automatically.
- Never scan remote IP ranges. Android 7–10 checks TCP 5555 only on loopback and IPv4 addresses assigned to this TV. Android 11+ mDNS discovery accepts only addresses already assigned to the TV itself. External ADB requires an explicitly paired host and a verified transport.

## Current implementation in this branch

- Added `LocalAdbShellBridge` using Kadb 1.2.1 (Apache-2.0) and the pure-JVM SPAKE2 implementation. No ADB executable or ABI-specific native `.so` is bundled.
- Android 11+: the TV Manager exposes an in-launcher Wireless debugging pairing dialog. The owner enters the six-digit code with the remote; RFTV discovers the pairing/connect services through mDNS, performs pairing and stores the host certificate/private key in app-private `filesDir/adb/`. Reconnect reuses that identity without asking for the code again.
- Android 7–10: RFTV checks TCP 5555 only on loopback and IPv4 addresses assigned to this TV using a short socket preflight and bounded Kadb connect/socket timeouts. It does not enable TCP debugging. If the OEM endpoint is absent, the UI states that local package disabling is unavailable and leaves PackageManager inventory/traffic-light analysis available in read-only mode.
- The local ADB Binder exposes only the fixed package enabled-state operation; it does not expose arbitrary shell commands, package uninstall, data clearing or generic scripts. A harmless shell probe confirms UID 2000 before the channel is accepted.
- Shizuku API/provider dependencies, Manifest provider, bridge, permission listener and user-service were removed after the source call-graph audit. The AIDL interface remains in use by LocalAdbShellBridge.
- Added durable, synchronous before-change snapshots and an operation journal in app-private storage.
- The package controller rechecks eligibility, commits the snapshot before mutation, disables with `DISABLED_USER`, reads the effective state back, and attempts exact-state rollback on failure. Restore applies the captured integer state, including DEFAULT; restore-all processes RFTV-owned snapshots in reverse operation order.
- Automatic batch orchestration remains fail-closed. It has no eligible candidates for Sber SDX-50U4123B / Android 9 / MT9632 because no exact independently verified optional-package profile exists.
- The DPAD-operable manual cleanup list retains per-package confirmation, protected-package locks, details/return-focus, per-package restoration and restore-all for RFTV-owned snapshots. Previously disabled packages are not adopted.
- Unit tests cover pairing-code validation, allowed package-state commands, hard-protected packages and the traffic-light/profile safety rules. CI verifies the Debug APK contains no native `.so` libraries.
- The bridge and package operations have not yet been validated on physical hardware; first Sber testing remains read-only.


## Owner clarification and audit gaps — 2026-11-10

The hard-protection list must be absolute and must not be overridden by imported or online data. Required red rules include HOME, System UI, Settings, installer/package manager, network/Wi-Fi/Bluetooth, remote/input, TvInputService, shared UID `android.uid.system`, and persistent system components.

The current implementation includes explicit hard-protection checks for shared UID `android.uid.system`, `ApplicationInfo.FLAG_PERSISTENT`, and packages providing `TvInputService`, in addition to package-ID rules and dynamic HOME/Settings/IME/screensaver protection. These checks are enforced by `TvManagerPackageController.isHardProtected()` and `PackageAnalysisPolicy.isHardProtectedMetadata()`. The dynamic HOME/Settings/IME/screensaver and TV-input package sets are resolved at access time rather than retained in stale `by lazy` snapshots. A recent maintenance change also handles ambiguous Binder exceptions by re-reading package state and attempting immediate restoration when the operation may have applied before the exception. Automated JVM coverage verifies this rollback decision path; physical local ADB and package-operation validation remain pending.

Unknown packages are yellow, not safe. Green requires verified evidence. Current local donor profile records are reference-only and no exact profile matches SDX-50U4123B / Android 9 / MT9632. Automatic cleanup must remain unavailable on that target.

An eventual online profile service must distribute signed records, be generated automatically without manual owner moderation, verify signatures in the app and retain a verified cache for offline use. No such signed online database is implemented in v0.9.0.

TV Manager's local ADB path is implemented but awaits physical acceptance. Do not perform package changes during initial Sber validation; first verify connection, UID, package inventory and package details only.


Manual and Automatic cleanup must explicitly surface snapshot/journal integrity failures. They must not present unavailable previews as RED/protected packages or as an empty candidate set. Package mutation remains blocked until both snapshots and journal pass integrity validation; the operation-journal screen provides the diagnostic message.

On Android 7–10, a transport refusal can move the check to another address assigned to the TV. A timeout during authorization needs the owner to check TV settings. UID and command verification have separate feedback.

Kadb 1.2.1 waits at AdbConnection.kt:134 after sending a public-key string without the trailing NUL. Android 9 adbd rejects that frame before asking Android to display the confirmation dialog. The legacy path reuses Kadb signing and shell framing and sends a terminated public-key string. It grants access only after CNXN and successful UID and test-command read-back. [AOSP Android 9 receiver](https://android.googlesource.com/platform/system/core/+/android-9.0.0_r61/adb/adbd_auth.cpp#127) · [Kadb 1.2.1](https://github.com/flyfishxu/Kadb/blob/1.2.1/kadb/src/commonMain/kotlin/com/flyfishxu/kadb/core/AdbConnection.kt#L125).
