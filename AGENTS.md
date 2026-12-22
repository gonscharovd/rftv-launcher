# RFTV Launcher — repository working contract

## Start here
Read docs/PROJECT_STATE.md, README.md, ROADMAP.md, docs/ARCHITECTURE.md, docs/UI_AUDIT.md, DEVICE_TESTING.md, docs/RELEASE_HISTORY.md, TV_MANAGER.md, TV_MANAGER_BRIDGE.md and CHANGELOG.md as applicable. Verify current main, open PRs, head SHAs, Actions jobs and latest stable Release against GitHub; historical status documents are not live CI evidence.

## Execution
- Complete agreed RFTV scope; do not introduce new user-facing features or new sections without owner approval. Priorities: safety, stability, remote/focus, visuals, performance, compatibility, OTA.
- Work on feature branches; review exact diff and dependencies; run source tests, lint, builds and real API 28 instrumentation. Merge only tested changes, then verify main CI. Do not equate compilation or a PR with completion.
- While CI runs, continue independent safe work in separate branches. Avoid diagnostic-only loops, blind retries, skipped assertions and speculative refactors. Record exact failing test and evidence.
- Preserve Android Views/Kotlin, minSdk 24, targetSdk 28, compileSdk 35, package com.rftv.launcher, settings/data and existing release certificate. Refactor isolated code only as needed.
- Verify every screen with DPAD/OK/Enter/Back and focus restore. Preserve unified RFTV glass design, real bundled photographs, day/night and offline behavior. Optional OEM controls must reflect actual capability.
- TV Manager: no deletion, no automatic changes to critical/unknown/low-confidence packages. Explicit confirmed candidate preview, journal original states, verify read-back, rollback on failure; protect HOME/System UI/Settings/installer/network/media/input/OEM/SoC. Donor data is evidence, not proof. First physical audit read-only; no unsolicited ADB or destructive actions.
- Release only from verified main with increased versionCode and permanent signing key. Independently check APK package, version, SDK/ABI, bytes, SHA-256 and certificate; verify published stable asset matches. No debug APK on target TV, no draft/prerelease as OTA. Never create or replace the release key.
- Distinguish source checks, CI, signed artifact, Release publication and physical acceptance. Never claim a device test without owner confirmation. 1.0 requires actual acceptance.
- Before a handoff, update docs/PROJECT_STATE.md with confirmed SHA, PRs, CI runs, remaining blockers, exact next task and release status. Do not promise unattended work unless an execution mechanism is actually active.
