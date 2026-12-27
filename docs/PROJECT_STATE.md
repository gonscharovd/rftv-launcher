## Release candidate 0.9.71/83

- Stable 0.9.70/82 at `a304062c70e1de4de3658b782d609646450d0c3b`. Main CI 52133600292 and Publisher 52134376098 passed. Owner physically checked 0.9.70 on Sber. The candidate awaits physical acceptance.
- Base `728ac6b1b2b0a65ee6fea17c041b0cb973b74ae9` includes #225 and #226. API 28 remote-input CI 52133941615 covered first launch with an empty cache and deterministic weather provider failures. API 28 CI 52137777974 covered the short RAM label and the read-only return from Info while the fresh scan was paused. The API 30 TV Manager/ADB suite passed on both runs.
- After Back from Info, the previous list appears while a fresh scan runs. Package changes, batch actions, recovery and export wait for current results. An active filter keeps focus when the scan completes. RAM shows «Очистить», with «Очистить память» retained for accessibility.
- This candidate changes Gradle version fields and release documentation. Verify Android CI on the exact candidate and the base main run before merge. Signed APK verification and physical acceptance are separate.

## Family acceptance before 31 December (0.9.70/82 history)

- Stable 0.9.69/81 at 0a82fea1b85d3bdae28a32be716a161bd600b713, signed APK SHA-256 b9ee4b8ae02b72abef75150dc6ab6404aecd4411ace9e57352f38141cc77b626. Main CI 52111721938, catalogue 52111721842, publisher 52112616532 passed. Actual manifest and signature independently checked. Physical acceptance of this version is pending.
- Provide separate, prominent recovery-only action «Отменить очистку RFTV». Its confirmed plan must be scoped to authenticated RFTV-owned operations, never enable packages disabled by others, and recheck the same scope before executing; keep existing broad «Включить все отключённые пакеты» action explicit and separate. Preserve every existing package safety, identity, ADB, journal and catalogue check. Existing externally disabled packages remain untouched by the new action. Scope regression and no-access remote-input case added. Local compilation using API35 and actual project/bridge signatures, four focused JVM tests and 34 Python tests passed.
- First launch presents a short optional setup for city search, native HOME settings and a finish/skip action. Show on empty preferences plus fresh install, or interrupted setup. Existing users and OTA updates are not interrupted. No location or ADB request by default, no HOME mutation or package cleanup. Reuse existing city lookup and OEM-compatible HOME fallback; display actual resolved status and refresh on return. Two pure policy tests and remote-input regression cover skip/city dialog at all four scales. PR #223 Source/API28/API30 CI 52117348539 passed, merged 4f96b60dfc26f4a5ed2e8d9c90c93155b8319de7; exact tree ca88498e0d261bdd02737619a1818fac338849e5 and nine changed blobs verified. Main CI 52123595657 all four jobs and catalogue 52123595602 passed. Release candidate requires its own CI and signed publisher verification.
- Family deployment readiness is not a guarantee of ADB or OEM compatibility. Obtain actual model/OS/build; non-Android VIDAA/Tizen/webOS cannot install this APK natively. Read-only package inventory, exact match or manual-only warnings, no auto without confirmed exact firmware. Confirm ordinary TV playback, inputs, remote, Wi-Fi, sound, standby/wake, HOME/default launcher recovery, settings and OTA before selecting optional packages. Never disable a real package as a test without consent. Preserve stock launcher and existing package states. Do not equate emulator success with acceptance on the parent's physical device.

## RAM control, viewport-aware package icons and catalogue CPU (verified stable 0.9.69/81)

- Verified stable 0.9.68/80 at 9461af50658906f0574bf03329f45524a598234a; APK 12,454,069 bytes, SHA-256 76afb26ad0c9a5f2e9c3fe40977d052db54849539c3defaa1262bdd954dfe098. Main CI 52089990567, catalogue 52089990462, publisher 52090696732 passed; independent manifest, signature and ZIP checks passed. Physical acceptance pending.
- Owner requested actual RAM cleanup on 27 Dec. Replace the old 500 ms overlay rebuild with one explicit, serialized background task and an in-place metric/status update. Use only a verified local ADB connection, or reconnect an existing previously authorized identity on explicit click; if unavailable report that access is required. Fixed `am kill-all` (Android-selected safe cached/background processes), no force-stop, no change to package enable/disable state, no root escalation, no recurring task. See AOSP ActivityManagerShellCommand and Android developer guidance on unnecessary process killing. Only report measured available-memory delta; no promise that all RAM is free or the TV is faster. Preserve focus and panel identity, suppress repeated presses while busy.
- TV Manager manual inventory keeps all rows/filter semantics and safety decisions intact, but requests rasterized package icons only on first actual visibility, with layout/scroll delivery and detached/filter-pending cleanup. This removes eager icon decoding for offscreen entries; actual latency/frame timing on physical TV remains unmeasured. Existing app-icon cache and async dedup remain unchanged. No new package classifications or automatic actions.
- Local API35 Kotlin compile against project/bridge signatures, 3 focused JVM tests and 34 Python repository tests passed. Added actual-entry DPAD RAM test with injected controlled cleanup, local shell transport fixture for successful/failed fixed command, viewport regression in manual-list test. PR #220 Source/API28/API30 CI 52101470376 passed, merged 59eefc3616b55666aeeaf6cde011b4a34d7e5c2e; tree and eight blobs verified. Its main run was cancelled by the subsequent merge; catalogue passed. Physical RAM effect, visual scales and actual input transitions need device acceptance.
- PR #221 precompiled version-label patterns and moved cheap identity checks before version parsing. Actual 566 profiles, 8,760 equivalent label cases, all 12,074 source-stage decisions and 554 exact sets unchanged. Six JVM tests, 3,898 identity regressions; source/API28/API30 CI 52102101447 passed. Local warm median full replay improved 1859.97 to 1738.18 ms, exact-only sweep 37.58 to 9.19 ms; no physical speed claim. See [CPU audit](PERFORMANCE_AUDIT_20261227.md). Merged 473df888fa64156c89439392f5ba50101a6c3089, exact combined tree cdf432de04a7cf9fdb51f986075ff34ecba0f151 and all eleven changed blobs verified. All four combined-main CI jobs 52104892853 and catalogue 52104892836 passed. Release candidate requires its own CI and publisher verification.

## Physical signal source picker (verified stable 0.9.68/80)

- Stable 0.9.67/79 at efe42758ec331f9b427e68f4d23fc30d4d144c57, signed APK SHA-256 0e46b898c8b8cac2ef9027e0a7d38aeefdade488654cffd5935c6ee1bafe99ea. Main CI 52075959801 and catalogue 52075959803, publisher 52076654931 passed; independently checked manifest, certificate and signature. Physical acceptance pending.
- Owner reports apps in signal sources on 27 Dec. Previous picker enumerated all framework inputs, including virtual tuners. Restrict to HDMI or AV analogue connector types, passthrough only, no logical CEC child; preserve disconnected real ports, unique input IDs, resolved handler and exact passthrough URI. Normalize recognized port labels; never infer a socket number from a hardware ID or invent a source when OEM does not expose it. Exclude tuners and unrelated sources per owner request. No changes to TV Manager, settings or input launch routing.
- Four focused JVM tests pass (mixed virtual/hardware inventory, misleading labels, CEC, disconnected, analog, empty/malformed/duplicate). MainActivity and policy compile locally against existing API35 framework and project signatures. PR #218 Source/API28/API30 CI 52080501402 passed; merged 2880f47c2cd14bbb18ad1044a7caa0f03965641d with verified four-file tree 904fc94c6a02406767bae3c7b4d08b8c44a54176. Main CI 52083282486 all four jobs and catalogue 52083282528 passed. Release candidate requires its own CI and publisher verification; physical HDMI/AV enumeration and switching still need device acceptance.

## Lucide icon refresh (release candidate 0.9.67/79)

- Stable 0.9.66/78 at dac86f4d463522aab1c3e4f0ac3d6c9738b097a0, signed APK SHA-256 443620292043c4656d52c5d36dbe4292a91fd90f656d55d817f9d3945445d596. Main CI 52022766345 and catalogue 52022766470, publisher 52023475826 verified. PR #215 regression-only main 8a6f7f9575e8a2645e428d7c3b9dc09438d5c563 passed main CI 52064112866 and catalogue 52064112876. No physical acceptance since 0.9.64.
- Owner approved Lucide UI and weather glyphs on 27 Dec. Pinned 18 upstream vectors, complete ISC/MIT license in the APK, deterministic conversion and source inventory check. Replaces hand-drawn settings/control/dock icons and the text gear; installed app icons, dimensions, focus/navigation, weather provider, package analysis and automatic cleanup rules stay unchanged. Home weather uses the actual cached/refreshed WMO code rather than a static cloud/sun; forecast uses the same mapping including a no-observation placeholder.
- PR #216 head fc1b4077fbd531c097fb5de35ffd5210c5cd26ab passed Source/API28/API30 CI 52067633975. Merged eee3e5b1b607c35aec5015ff8de08882e824277e; tree a18dd401c8db1b80a95ba017446bd66de907b36b equals the verified 48-file PR tree. All four main jobs 52069754994 and catalogue 52069754981 passed, including signed APK, vector rendering/tint and Android 9/11 regression checks. Release candidate 0.9.67/79 awaits its own CI and publication; physical TV remains pending.
 
## Expanded independent media evidence (merged; release candidate 0.9.66/78)

- Stable 0.9.65/77, source 27aaea7c252dd072d4f49548f21f09ce219e565e, CI 51953588462 all four jobs and catalogue 51953588424 passed, publisher 51954255735 passed. Independently verified APK SHA-256 bf2baae4b278b143b14909edac613de6c8b9689a4ef61d8b97e22e7990f2e7ec, persistent certificate. Last physical read-only test remains 0.9.64; no physical result claimed for newer versions.
- PR #212 reviewed external reports, using only Netflix from independently recorded aquaman API28 full-fingerprint before/after/reboot evidence within the existing strict manual path. Merge b8ce6fdb7feb99273ddf332a6dc414bbf7e2f28d, PR CI 51998992224, main 52000175675, catalogue 52000175683 all passed. Injected Android 9 source-stage cases 43/558 vs zero; actual listed holdout 34 unchanged.
- PR #213 covers Google TV/Play Movies and YouTube Music TV only: ordinary nonprivileged local preload, audio/video category and exported actual local launcher, same-SDK independent evidence, existing protections and individual warning. No generic Google override, no new automatic authorization, no dependency exception. Held-out real catalogue source-stage matches 34 to 114 in 12,074 cases, +56 Movies, +24 Music (five Android 9 cases); all 554 automatic sets unchanged. 23 JVM tests; PR CI 52012506236 Source/API28/API30 passed (including new media fixture and dynamic filter lock/inventory regression); merged f5ffcd4cb76e88face1930086e35c10b9dd83279, seven changed blobs match. Main CI 52015941890 all four jobs, catalogue 52015941970 passed. Release candidate CI, publisher verification and independent APK check pending. See [source intake](EXTERNAL_SOURCE_INTAKE_20261227.md). No claim of additional switches on Sber.

## Independent evidence for reviewed standalone media preloads (verified stable 0.9.65/77)

- Stable 0.9.64/76, source 7d470ecb5276cd641e78d716a0420d3d56fa0d45, CI 51931233292 and catalogue 51931233235 passed, publisher 51932006639 passed. Verified signed APK SHA-256 024d378a48149742f77a9901d0ef14822e2277152133095bc24e7a56a63aa141. Physical Android 9 read-only test confirmed the legacy optional contract correction: 92 total, 11 yellow, 10 previously disabled and one active eligible for individual disable; all package states unchanged. Seven other donors have real platform dependencies. No claim that 18-22 packages are safe on every firmware.
- Held-out replay on the real loaded catalogue (566 records including supplemental references), removing the target model's own report: 12,074 scenarios. Requiring three distinct manufacturers, distinct firmware and package sets and at least one full-fingerprint reboot observation gives 89 additional hypothetical source matches when the local app flag is artificially true, including 34 matches for four reviewed ordinary media clients. The other 55 include consent, QA, telemetry and token-management components: no eligibility for them via this route. Local evidence is not simulated as a physical result. Default full-catalogue replay is byte-identical to the previous 12,074-scenario matrix including all exact automatic sets.
- The new fallback is only for reviewed public standalone media clients with an exported local launcher activity (including a disabled activity for restoration), an ordinary system/app preload path, media/game category, application UID and no persistent/updated-system flag. Requires source evidence as above and no same-SDK KEEP or risk/conditional/provisional/variant conflict; strictly manual with an individual warning, never contributes corroboration to a local dependency exception. Existing UID, capabilities, roles, dependencies, signature, access, journal and automatic gates remain mandatory. No brand-specific authorization or unsupported package overrides.
- 22 focused source JVM tests and local Kotlin/Android 35 signatures compile pass. Added Android instrumentation for local positive/negative conditions and a real Panasonic/Prime Video held-out source fixture. PR #210 head a96243146ff7d4db172d4dc279f68b48c3984832 passed Source/API28/API30 CI 51945012784. Squash merged e806d108555dd9be1622180004c8d9991dc618fe; all seven changed blobs match. Main CI 51946865846 passed all four jobs including signed APK; catalogue 51946865892 passed. Version 0.9.65 release CI 51953588462, catalogue 51953588424 and publisher 51954255735 passed; independent APK verified as above. Physical acceptance remains pending.

## Legacy SDK library dependency gate (verified stable 0.9.64/76)

- Stable 0.9.63/75 at 8adc4685f3e469f029307e75f8a5ec00e9163285 was physically installed and tested on Android 9; no package state changed. PR #206 regression-only merge 0b02b69c1de2654af6f1abe402c97bbe4948b502 passed main CI 51903097655 and catalogue 51903097647.
- A donor-supported smart-home application was blocked by the local service gate even though its manifest contained a non-exported Google measurement JobService and a newer companion callback whose platform permission is absent on Android 9. Admit only these exact library contracts, with same-package ownership, no isolated/external-service flags, known current roles, verified platform job permission, and (for CompanionDeviceService) pre-31 SDK plus both absent boot-framework class and absent declared permission. See https://developer.android.com/reference/android/companion/CompanionDeviceService and https://developer.android.com/reference/android/app/job/JobService. Preserve dependency/UID/role/capability protections, ordinary unknowns, source corroboration, strict exact/auto gates and manual warning/rollback. No device or package allowlist. Warn explicitly about smart-home/accessory features.
- Local Kotlin source/test compile (Android API35 stubs) and the new synthetic two-vendor contract regression pass; PR #207 head bb274c52736a54f7644738e944626ab73f2c3715 passed Source/API28/API30 CI 51923079263; merged main 5bbbca91a8a4cb20ccdd2a6c225a915288380ff9, all four changed blobs match. Main CI 51924801128 passed Source/API28/API30/signed APK; catalogue 51924801091 passed. Stable 0.9.64/76 independently verified as above; partial physical read-only acceptance confirmed one previously blocked active yellow can be disabled with warning. No package state changed.


## Conditional source rows and unit-scoped Sony evidence (verified stable 0.9.63/75)

- PR #204 head 5088ca5b13ca60a13d6346620305e844ef869570; PR CI 51834071216 passed Source/API28/API30 after replacing the conditional TCL sparse fixture with the ordinary com.tcl.bi anchor and adding negative assertions. Merged main 50a4a7ede10cf7a8c26d93ea70a6516577936876; all five changed blobs match the tested head. Main CI 51836969274 passed all four jobs including signed APK; catalogue validation 51836968858 passed. Stable 0.9.63 at 8adc4685f3e469f029307e75f8a5ec00e9163285; main CI 51844059859 and publisher 51844859910 passed, verified APK SHA-256 f111da0c49a37c17e2e385d6362c01bf0fe8422faf47a11956691a13d52add50. Partial physical read-only acceptance completed; no package state changed.

- Baseline stable 0.9.62/74 at 92f8e304990f2909ab732726060416efe42bb2dd. Reproduced on the actual bundled catalogue: TCL 43S434 AP12 donor (Android 9) and synthetic TCL 50S434 AR02 inventory (Android 11) overlap 17/23, including 7/10 TCL IDs. Three owner-choice voice packages previously appeared as reboot-checked ordinary candidates; preserve the raw installed footprint but exclude conditional source rows from positive listed/tested/reboot sets, the primary projection, manual positives and sparse anchors. An independent unconditional source can still qualify; no universal KEEP created. TCL analytics com.tcl.bi remains eligible. All 80 flagged source pairs (35 previously reboot-confirmed) are now excluded from those positive sets.
- Sony KD-55XF7596 primary report at pinned CleanYourTV d91ee8b08864e39164218bc880ddebe323ac41c1 describes six batches and reboot; second-unit note does not invalidate this primary. Review only com.sony.dtv.discovery and com.sony.dtv.bivlinfo; do not promote already-disabled or owner-choice rows, later-unit observations or automatic cleanup. Use its recorded full fingerprint as the display/evidence firmware, exactly the same as KD-55XF8096 so the two retail reports count as one firmware corroboration. A changed source revision needs re-review.
- Local actual-loader JVM replay: 12,074 full-list synthetic source-stage scenarios; conditional fix removed 15 eligible scenarios with no gains, 818 observation/decision changes. Sony evidence changed 48 source traces, no further eligibility gains/losses. All 554 exact-source automatic sets unchanged in both comparisons, 29 focused JVM tests and 3,787 recorded-identity regression cases passed (24 positive reports). These are source-stage results, not physical switches. Added real-asset Android regressions, passed on API28/API30. No TV access or package changes.


## OTA transport recovery (verified stable 0.9.62/74)

- PR #202 head 5ff861c7b50b4c30153667b27dc045a097c77e0f, PR CI 51787742426; merged f90d16ff48bbbb70c945bc6f0e58a875e4400909 (tree 80db9da72cffbddd1e73f1d054b295a667c5ebe0). Main CI 51788904345 all four jobs passed (including signed APK); catalogue validation 51788904678 passed. Stable 0.9.62 at 92f8e304990f2909ab732726060416efe42bb2dd; main CI 51796225585 and catalogue 51796225544 passed, publisher 51797421809 passed; official APK independently verified 12,436,550 bytes, SHA-256 cd40b1fb4b9d1474794e26416a9c5d7bec14a15774d8397fdc40ea5deb2c7e3a. Physical TV access still pending.
- Owner observed DNS resolution failure for api.github.com on the TV running 0.9.60. VPN restored downloading; the exact ISP cause is not established. Stable 0.9.61 was independently published at 4aa108bf91bb35aaa7ee73098c88d9158f11fe79.
- After DNS/connect/timeout failure, try the same official GitHub stable-release redirect, pin the numeric tag, read its published checksum asset and obtain the exact APK size via HTTPS HEAD. Never use a third-party mirror or recover from a certificate/metadata verification failure. The existing package, version, SHA-256, size, SDK, ABI and installed signer checks remain mandatory before installation. If both endpoints fail, explain the network problem in Russian.
- Cloud check of the actual 0.9.61 redirect, checksum and HEAD returns the same 12,433,290-byte APK and SHA-256 0780329eed4823d9e9e63a75208bea801f05dd3861a380fff371fb8f1fdc1dbb as the signed release. No claim that this route is reachable from the owner's TV. Physical access remains withheld.

## v0.9.61 verified stable (versionCode 73)

- Batch #197 (comparable-source report and 42 reviewed descriptions), #199 (catalogue identity regression) and #200 (reviewed upstream refresh). User TV/PC not accessed; local synthetic evidence is not runtime or physical operation clearance.
- Stable published at 4aa108bf91bb35aaa7ee73098c88d9158f11fe79. Main CI 51765239923 and catalogue 51765239919 passed; publisher 51766039210 passed. Official release assets independently verified: 12,433,290 bytes, SHA-256 0780329eed4823d9e9e63a75208bea801f05dd3861a380fff371fb8f1fdc1dbb. Physical test follows explicit owner access.

## v0.9.60 release (versionCode 72)

- Includes #194 and #195. Source and API 28/30 CI passed for both (51750352081, 51752015466). Product/build evidence is strict manual only; local checks and automatic eligibility requirements remain unchanged.
- Signed release follows normal CI. Physical acceptance pending; no TV access or package changes.

## Source-recorded Android product codes (retail / OEM alias matching)

- TestOS scores Build.PRODUCT via broad metadata substrings. Preserve the useful signal without fuzzy text or static brand-family guesses: 223 primary source records provide an explicitly labelled product code or a code inside the recorded fingerprint, 182 have a distinct recorded product and device code, 41 of those contain reboot-checked entries. Reject ambiguous primary codes, never read secondary/alternate unit labels as the primary, never treat a product code as a retail model or automatic proof.
- Manual path, only if existing compatible routes produce no donor: the actual Build.PRODUCT and Build.DEVICE must exactly match distinct, non-generic recorded codes and the SDK must agree; preserve explicitly reported board/product identity constraints. Require source reboot-positive entry and either the reported full build pair (and full fingerprint if present) or two other installed, reboot-positive OEM anchors; no conditional packages, provisional source, platform/SoC fallback, automatic permission or capability corroboration. KEEP on a matching product also remains negative evidence. Local UID, role, dependency, access, journal and confirmation checks remain mandatory.
- Real-catalogue differential probe: 41 eligible source families (839 source reboot-positive observations), 5,873 synthetic cases using OEM-alias identity and sparse, two-anchor, complete-list and wrong-product/device/SDK fixtures. The new route produces 145 additional source-evidence candidates in sparse exact-build fixtures, 198 in compatible two-anchor fixtures and 56 in full-list fixtures across 20 source records; zero lost candidates, no gains in any negative-control fixture, exact automatic package sets unchanged in every case. Counts are scenario decisions, not unique physical device grants or certified safe packages. 30 importer/script tests and 26 focused JVM tests passed; actual on-TV validation remains pending. Real-catalogue Android instrumentation verifies an Aurzen build and the negative controls.

## Inventory evidence performance

- TestOS's current read-only reference main a765318b577e66fae66a8ffe28439dcd6233f38f scores close hardware and installed OEM package footprints before offering a source list. RFTV already uses both signals; the TestOS list count is not clearance because the RFTV checks additionally verify source contraindications, actual UID/roles/dependencies and action access. Keep TestOS unmodified.
- Profiling RFTV showed the same profile projection, overlap, OEM-family grouping and prefix/variant identity checks were repeated per package even though the read-only inventory is fixed. Scoped cache now keeps only those read-only facts for one scan (including negative proximity results); no full package-row map or persistent cache. Changing the device/inventory bypasses the cached evaluation, source identity keys preserve distinct reports, and mutations still perform fresh metadata and permission checks. Avoid creating union sets just to test one package ID.
- Local JVM benchmark with actual 556 loaded profiles and five synthetic installed inventories (Sber, Xiaomi, TCL, Sony, Indurama/KTC; 860 assessed rows) asserted complete Assessment equality across every cached and fresh result. Eight alternating timed rounds after warmup: median classifier-only time 56.8–75.3 ms without reuse vs 6.5–19.7 ms with reuse, 3.8–8.8× faster in this run. This measures catalogue classification in the cloud JVM only, not Android PackageManager, rendering, or TV end-to-end speed. 25 focused JVM tests and local Android source/instrumentation compile passed; added real bundled-catalogue equality check to Android instrumentation. No package decision, security rule or operation policy changed.

## CleanYourTV source matching and partial fingerprint evidence

- Pinned MIT upstream 2e51b2920d3c1162cdc1cbbcb760ff745a34e29a contains 552 primary profiles and 29 alternate lists (581 lists in total). Its tools/match.py is an offline tally of active/commented package IDs and notes, explicitly not a selection or safety verdict. tools/disable.sh applies an explicitly chosen list with hard core/TV middleware, first-run Wi-Fi, HOME and further runtime guards. RFTV cannot substitute list frequency for those checks; retail identity and full firmware evidence remain distinct from compatible/manual evidence.
- Twelve primary reports give a truncated fingerprint (brand/product/device/release/build/incremental), not the full Android fingerprint. Preserve the observed prefix as a separate field, not a fabricated complete identity; secondary reports, ambiguous prefixes and placeholders are rejected. Only use the prefix after existing compatible routes find no donor, when the target's complete fingerprint has the exact prefix and valid suffix, actual device/SDK/build/incremental agree, reported hardware constraints agree, and the particular active package was reboot-checked. No automatic trust, no platform/SoC fallback, no conditional batch, no capability corroboration, no bypass of local guards. Explicit KEEP on the matching build also counts even where retail and OEM labels differ.
- In the pinned data three prefix reports have reboot-checked source positives (Indurama/KTC, Sony TL2, Toshiba finch). Real catalogue JVM probe: 219 cases across sparse, full-list and wrong-product fixtures; nine extra initially unrecognized entries on the Indurama/KTC build in sparse and full cases, zero losses, zero gains on wrong-product fixtures. These are source-evidence decisions, not runtime-cleared packages; real Android package checks may lock them. Exact 556-profile matrix unchanged. 29 Python tests and 24 focused JVM tests passed, local Android compilation passed; CI and physical acceptance pending.

## v0.9.59 release (versionCode 71)

- Includes #191 and #192. Source, API 28 and API 30 CI passed for both PRs (51740371297, 51745041550); no changes to classification or package-operation authority.
- Signed release follows normal CI; physical acceptance is pending. No new package eligibility is claimed.

## Scale-aware app icon rasters and manual filter performance (after #191)

- Source audit found icon cache/delivery keyed by package and logical dp; a raster decoded at 50% was reused at 125%, or vice versa, until eviction. Key by actual pixel size and invalidate every size of a changed package; on an actual scale change invalidate queued requests from the old layout and skip stale work before drawing. Decode only the displayed frame size for the grid/hidden apps and installed-app table; no extra worker or cache budget. E.g. 48px vs 96px at equal scale is one quarter of raster pixels, not a measured runtime speedup.
- Re-selecting the active manual traffic filter no longer recreates every package row and requests icons again. Controller decisions, action gates, filter semantics and screen layout remain unchanged.
- Added real Android instrumentation for 50→125→50 raster dimensions with a repeated package and for keeping existing package rows when OK is pressed on the current filter. Source compilation locally verified where Android dependencies available; full CI/physical acceptance pending.

## TV Manager readable decisions (after v0.9.58 release main)

- On the 0.9.58 source the automatic page conflated no exact list and an empty eligible result; manual list used evidence-only text on locked yellow rows and did not display all three color counts in its default view. The separately identified alternate firmware report was also described as unknown on this very firmware. Correct these user-facing distinctions without changing the model/firmware classifier or controller action authority.
- Make the yellow actionable count and manual multi-select use the same local UI eligibility as the switch (including store integrity, suspension and owned rollback). Show separate no-profile/access/no-current-action messages; explicit manual-cleanup link, compact count and correct same-firmware warning. Keep all existing protection, confirmation and rollback requirements.
- Unit cases cover access vs decision and variant-specific statements; real API28/30 checks pending. Physical acceptance of these changes is not claimed.

## v0.9.58 release (versionCode 70)

- Includes #188 and #189; both passed source, API 28 and API 30 CI. Catalogue semantic refresh also passed for #188. No new physical package eligibility is claimed until tested.
- Signed release and physical validation follow the normal release workflow; no package operations performed by this version bump.

## Independent alternate firmware manual evidence (follow-up to #188)

- Source audit: 29 alternate files, three independently identified reboot-checked lists with distinguishable firmware identities: JVC LT-58N785 (14 candidate entries), TCL 50P7K AS23 (19), Xiaomi MiTV-AYFR0 Android 11 build 1546 (9). Total 42 candidate observations before runtime safety, not certified actions. Same-build market/display-only/owner-choice lists do not gain separate authority. Two primary firmware labels were taken from alternate reports; corrected Hikeen to PTT1.190222.001/mzh03151811 and TCL G09 to STT2.230203.001/AS24.
- Require real target manufacturer/model/device/SDK and complete joined build/incremental (plus fingerprint where recorded). Variant-only packages no longer leak into the parent's donor footprint; matched variants cannot inherit the primary list or become exact automatic profiles. Nonpositive/KEEP on the matching variant wins over unrelated donor evidence. Owner-choice, prerequisites, late/adverse and selected protected roles excluded from source-positive variant records. Variant uses strict local UID/identity/role/capability/dependency and manual-only warning, no capability corroboration.
- Pinned source semantic audit: only 3 additionalLists and 2 firmware fields changed; no new/removal profile IDs, common package IDs or primary package lists. 556-profile exact matrix unchanged (13 exact matches/168 candidates). Sparse fixture gained 32 source-evidence candidates on JVC/TCL, withheld 18 misattributed Xiaomi positives; full listed-package fixture 14/18/8 variant-positive, no automatic grants. Model/build/SDK/maker/device mismatch fails; this is synthetic, not physical TV clearance. 28 Python tests and Android source/instrumentation compile passed; real API 28/30 and source CI passed (51736077255).

## Primary board and explicitly separated firmware provenance (after v0.9.57)

- Stable v0.9.57 has been installed and read-only tested on Sber Android 9: 92 total / 11 yellow / 10 actionable. Exactly one changed decision, the stock print spooler; zero package state changes.
- Keep automated refresh #153 unmerged until provenance is corrected. The pinned source has the same 552 profiles and 1,966 package IDs. New importer re-reads only explicitly labelled primary board fields; 181 board values change (179 cleared, two correct replacements), 68 existing board codes remain. BenQ E55-750 = m7632, RCA RC50A21S = mac6p, Kagis and TCL 55Q6CX1 do not declare a primary board. Platform, package IDs, prose and other units are not board identity.
- Xiaomi MiTV-AYFR0 source explicitly says not to combine its Android 11 and 14 lists. The primary is Android 14 UKG3.250107.001/V816.0.26.6.10.UZFAATK, not the Android 11 marketing metadata. Two PatchWall package observations with re-enable notes on Android 11 are withheld for all unknown/other targets. Restore only primary manual owner-list evidence on actual matching full fingerprint, model, maker, device, build and SDK; no new reboot or automatic authority. Default variant contraindications and independent runtime protection remain. Sony display-only and TCL 50P7K KEEP remain conservative without explicit separate firmware identity.
- Generated/bundled catalogue semantic diff: no new/removal profile IDs, common package IDs, or primary lists. Three variant safety annotations, one primary firmware/SDK corrected. Local Kotlin real-catalogue matrix (556 loaded profiles including curated records) unchanged 13 exact matches and 168 candidate entries; verified Xiaomi strict positive/negative fixtures with no automatic grant. Python 27 tests, focused JVM 26 tests and Android source/instrumentation compile passed; real API28/30 CI pending. No new physical package-count claim.
- Refresh pipeline outputs a semantic identity/safety/list diff; same revision changing primary membership fails. Identical semantic imports preserve previous ordering/date. Review future refresh proposals rather than trust unchanged totals.

## v0.9.57 release preparation (versionCode 69)

- PR #186 merged after successful source/debug and API 28/30 instrumentation. Package the reviewed optional-feature contract for read-only physical validation. No real package changes authorized by this test. Publish only after signed main CI, publisher and artifact validation; no claim of improved physical package count until measured.

## Optional standard Android feature evidence (after v0.9.56)

- Physical Sber Android 9 on 0.9.56: 92 total / 45 primary-list matches / 10 yellow / 9 actionable, unchanged. Verified raw donor intersections 21 and 19; system UID, actual role/capability and consumer restrictions remain intact. No package state changed.
- Introduce one reviewed cross-OEM optional-feature contract, the stock print spooler for API 28/30, not a frequency allowlist. Primary independent reboot-positive full-fingerprint reports: Sony and TCL (API 28), KIVI and Nokia (API 30); no generic capability corroboration or automatic privilege. See AOSP `android-9.0.0_r61` and `android-11.0.0_r48` PrintSpooler manifest and SystemServer feature gate. Requires unsupported feature, absent advertised feature, no print service or enabled print service, exact stock system manifest and permissions, no foreign permission consumer, signed identity, single app UID, full live role and capability checks. Any missing or changed fact fails closed. Manual individual warning only. No expansion to other packages from name/frequency alone.
- Real Sber read-only evidence: package version 28, stock `/system/app/PrintSpooler/PrintSpooler.apk`, exact declared AOSP permissions and components, no external consumers of its declarations, unsupported printing feature, no print service detected. Physical action eligibility with new code NOT verified yet. User-level APK remains v0.9.56 until CI and release validation.

## v0.9.56 release preparation (versionCode 68)

- Package the reviewed conditional-owner-note, exact fingerprint/model and primary-device provenance improvements together. Stable release was v0.9.55 at preparation time. Publish only after PR and main CI, signed artifact and release publisher succeed. Physical Sber and other real TV acceptance pending; do not imply a package count improvement on Sber. No device action overnight.

## Reported Android model formats (follow-up to primary device provenance)

- Source model records also use `model string` and `model` fields. Accept only the primary recorded product matching its complete fingerprint; plain `model` additionally requires the separately labelled device code. Reject conflicting device data. A real board token still constrains exact matching; legacy prose is not a board ID and cannot be required as one.
- Seven added reported-model fields (15 total). With the source-recorded Android models and complete fingerprint, Next Start Pro 4K and TCL 55Q6CX1 move from zero to 17 candidate entries each before local checks; unresolved Sony 55XF8096/55XF7596 sharing the same fingerprint no longer grants 31 auto candidates. Philips 65OLED807 remains ambiguous. Four unambiguous reported-model profiles yield 58 entries (4, 20, 17, 17) before local safety checks, not physical eligibility.
- Explicit owner-choice unnumbered sections, prerequisite sections and individual conditions are excluded from automation; for Next, seven packages including launcher/setup and accessibility/owner-choice apps are withheld. All existing role, UID, dependency, access and rollback gates remain unchanged.
- 24 Python tests, direct Kotlin real-catalogue differential, negative model/build/maker checks. API 28/30 CI and physical acceptance remain separate.

## Primary device provenance after #183

- Base `e8dd4dab285614233fa315ea1fb951283286f17d`, stable v0.9.55. The 552-profile device metadata is regenerated from first-primary-record explicit device/codename fields, Android product properties, or full fingerprint, never later units or alternate lists. Conflicting declarations remain unset. No board/variant refresh in this patch.
- Previously, the importer dropped 336 device fields relative to the bundle. This patch changes 56 bundled fields: 14 newly evidenced, nine corrected (Tornado SW4H rather than the second realme's SW4H_FF), 33 cleared because the original text was prose, a different unit or insufficient/conflicting evidence. Device-field drift is now zero against the pinned source. Board (187) and alternate lists (3) still require separate review.
- On 9,697 primary profile/package cases with source device code and deliberately different retail model/board, 26 evidence-only manual candidates became eligible (14 Grundig, eight Master-G mountbaker, four Master-G martin), no lost eligibility or changed conflicts. Exact-profile matrix unchanged. These are catalogue simulations, not physical TV clearance or automatic authority; existing runtime role, dependency and UID checks are unchanged.
- Python importer tests and Android 9/11 CI cover primary/secondary separation, ambiguous identity and the real catalogue Grundig donor. No version bump or physical device test yet.

## Exact Android identity audit after #182

- Base `01680d4ac11b6e9a161e639657cfeaaf669d2ea5`, stable v0.9.55. No release or version changes. Check Android CI on the PR head for API 28 navigation and API 30 catalogue tests. Physical device acceptance remains unverified.
- The first primary header links an Android model to a full fingerprint in eight pinned profiles. Use the recorded product manufacturer when present. A quoted “reports as” model still needs a matching manufacturer and fingerprint brand. Require OS, hardware, real Build.FINGERPRINT, ID and incremental. The retail title cannot substitute for a recorded Android model. Exclude conditional batches and withhold automation if a sibling sharing the fingerprint has not been resolved.
- With the recorded models the previous selector found zero of those eight. Three match the Android identity now. Philips 65OLED807 shares its fingerprint with four other catalogue entries and yields no automatic list. Philips 77OLED810 supplies 4 entries and TCL 43S434 supplies 20 before package-level checks (exclude the three voice assistants explicitly disabled off by choice). TCL manufacturer is a fixture assumption based on the recorded brand, not a device reading. Five lack exact owner certification. Xiaomi MiTV-MOOQ1 9406 has no exact record. Reproduce with ManualEvidenceAndroidTest on an emulator.
- Run `python3 scripts/audit_tv_catalogue.py PATH_TO_CLEANYOURTV --details` on a clean checkout of `2e51b2920d3c1162cdc1cbbcb760ff745a34e29a`. Each detail row contains the profile, field, bundled value and regenerated value. The legacy extractor from `da51a37` reproduces all 552 bundled board/device pairs. The stricter grammar in `23aae8b` would drop 330 device codes and 163 board values and replace 6 and 24 respectively. The same change added variant note extraction. Missing metadata concerns Sony UR3 display-only KEEP, TCL G09 50P7K KEEP and Xiaomi AYFR0 Android 11 packages returning after updates. These variant observations must be scoped before wholesale regeneration. This patch preserves existing fields and imports only primary model evidence and batch exclusions.

## Conditional owner notes after v0.9.55/67

- Stable main `2917b4b29800c013b4a548808d93d7c59052ab33` includes #181. No version change or release in this branch. Check the PR head for Android CI on API 28 and 30. Physical package metadata and functionality remain unverified.
- At pinned upstream `2e51b2920d3c1162cdc1cbbcb760ff745a34e29a`, two active lines say to keep an app if used. Preserve KEEP and mark that subset in Sony KDL-43W950D and Xiaomi Projector L1 Pro. The line supplies no positive observation. Only an independent compatible primary reboot record from the same maker and Android version can support strict individual manual review. A real KEEP, a high-risk observation or an unresolved local contract still blocks operations. Automatic cleanup remains vetoed.
- Source comparison on 556 profiles used each primary list as synthetic inventory, the recorded maker/model/board/device, a different build and SDK inferred from the profile. Of 12,403 profile/ID pairs, only Sony Smart Help changed eligibility in 23 synthetic inventories. This measures matching only. It predicts no physical-device count.
- The two importer versions reproduce identical output apart from the new notes. The existing full regeneration differs from the shipped snapshot on 336 device fields, 187 board fields and three additional-list arrays. Keep those unrelated differences out of this change and verify them before a future catalogue refresh.

## Release candidate 0.9.55/67 (24 December 2026)

- Stable v0.9.54/66 remains published. [PR #181](https://github.com/gonscharovd/rftv-launcher/pull/181) passed [Android CI 51652861659](https://github.com/gonscharovd/rftv-launcher/actions/runs/51652861659) on `4fb7996f8b03f1630c8bc08d03a67595384a9019`, including the API 28 manual inventory switch and API 30 evidence tests. The version bump changes only Gradle version fields, release notes and this document.
- Check the new PR head and attached Android CI before merge. Signed APK verification on main, stable publication and physical acceptance remain pending.

### Compatible primary observations

- Base `7bb7e3e493e81a507c363441aa8fea1fd6f146b0` includes #180. This branch leaves the pinned catalogue, exact green, operation/restore rules and ADB protection unchanged. No physical device or release work.
- Only when existing compatibility finds no positive donor, require a primary reboot-confirmed ID with a numbered firmware and the same Android SDK. Accept matching manufacturer/model/device properties or matching maker plus two other reboot-confirmed OEM IDs. Conflicts and platform protection still veto. Additional observations cannot corroborate dependencies. Require strict local clearance, individual warning and verified access for a manual change. The trace records `SPARSE_PRIMARY` and `PRODUCT_REBOOT` or `OEM_REBOOT`.
- Reproduce the source-only comparison by running `SparseCatalogueSampleTest` on an isolated emulator with this test also copied unchanged into the baseline. Use `gradle connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.rftv.launcher.SparseCatalogueSampleTest` and inspect `RFTV_SPARSE` in the emulator log. Equivalent local JVM sweep over the bundled data found 56 → 878 eligible observations in 988 synthetic profile/package cases. All 56 retained, 758 new maker matches, 64 new product matches, 110 still rejected. These deliberately sparse fixtures use packages selected from the source itself. They measure coverage of the compatibility gate, with no estimate of physical-device eligibility or safety.

## Release candidate 0.9.54/66 (24 December 2026)

- Stable 0.9.53/65 published after exact PR #179 and main CI. On the physical Android 9 test TV, 92 installed packages, 10 yellow/9 available, 0 disabled and HOME/brightness unchanged. No physical second-device claim.
- Correct the settings-only restore deadlock when newer catalogue checks reject a formerly eligible package. A MAC-verified active snapshot and matching positive DISABLED journal entry, unchanged firmware/install/signing identity, user 0, formerly enabled state, current DISABLED_USER, single UID owner, known unprotected live roles and verified ADB are required. No manual-red switch unlock, no new disable permission. Restored state must be read back. 22 targeted JVM tests passed; Android instrumentation/CI pending.

## Release candidate 0.9.53/65 (24 December 2026)

- Stable v0.9.52 installed; PR #179 first head 052d0e5e8ffc14582b93cc5854fc683cb3d73aaa passed [Android CI 51631285068](https://github.com/gonscharovd/rftv-launcher/actions/runs/51631285068) and its verified debug APK was physically previewed on Android 9. 10 yellow candidates (9 local checks passed, debug ADB not connected), versus 9 yellow/8 eligible on stable. The real game-controller stub now has individual warning; no package disabled. Debug removed, stable HOME restored, same 92 installed packages, 0 disabled, brightness unchanged.
- Additional real catalogue conflict regression: Xiaomi A43 9021 versus Redmi MOOQ3 8237 and the reviewed Mi TV 4A 9021 explicit quick-settings KEEP; simulated 9406 stays non-exact. Owner preference is not a hard KEEP. 57 JVM and 11 Python tests passed before candidate version bump; final Android API 28/30 and signed release are pending. No claim about actual second-TV state or final actionable count until verified.

## Release candidate 0.9.52/64 (24 December 2026)

- PR #178: source tests, Android 9 and Android 11 instrumentation passed on c433776bd92451164cbc05dabfb50ad062482125 ([CI 51617263886](https://github.com/gonscharovd/rftv-launcher/actions/runs/51617263886)). This version bump changes metadata and the diagnostic policy label, not any package gate. Recheck CI on the exact new head before merge.
- Stable main is still 0.9.51/63. No actual package was disabled or new Sber count claimed. Signed build, release checksum, version and certificate require independent verification before physical acceptance.

## Current candidate — full primary Android firmware identity (24 December 2026)

- Catalogue-provenance Android CI [51613864063](https://github.com/gonscharovd/rftv-launcher/actions/runs/51613864063) passed source tests and both API 28/30 instrumentation on head cf06caf6deb209dc70b559a1ad967934915f329e. Stable main remains v0.9.51/63; nothing installed or disabled.
- Parse complete build ID and incremental only from the first primary-device description, preserving full fingerprint when explicitly supplied. Multiple conflicting builds fail closed. 139 profiles now have structured primary firmware; 93 include full fingerprints. No packet lists changed. E.g. real TCL 43S434 AP12 used to be rejected by the display-string grammar, now matches only AP12 and the exact fingerprint, never AP13.
- Exact-owner certification, Android SDK, manufacturer, model, board/codename, conflicts, UID, local dependencies and existing operation/rollback checks stay in place. Structured identity never promotes a provisional report by itself.
- Added real catalogue API 28/30 test and independent JVM/Python regression controls (50 JVM, 10 Python importer/replay tests passed). Policy marker 0.9.51-63-primary-build; no claim of actual green count or Sber improvement until real-device verification.

## Current candidate — catalogue provenance (24 December 2026)

- Continues PR #178, previous diagnostic head d5dfa02eff9c87d82ad893443a62a6aa58a5b17d. Stable main remains v0.9.51/63; no new release or TV modifications.
- Actual primary source properties recovered for seven profiles of Panavox, Philips and RCA; matching an explicit manufacturer, Android model and device codename additionally requires significant installed-package overlap. This introduces manual evidence only, not automatic cleanup.
- Philips 55OLED820: source explicitly applied the primary 15-package list and verified persistence across a reboot. The "not applied" note refers to a different commented-out group. Its active observations are retained. The source does not establish a new exact automatic profile.
- Sony display-only variants remain visible in the reference index but cannot independently grant ordinary manual evidence for variant-only entries. The old primary lists and package protections are unchanged.
- Replay policy identifier 0.9.51-63-catalogue-context distinguishes changed donor provenance; final gates and previous report replay stay unchanged. Local checks passed: 49 JVM and 9 Python importer/replay tests; 5 unrelated release-verification tests require Bash unavailable on Windows. Android CI must verify the exact head, then real-device acceptance. No claim of more available Sber candidates before measurement.

## TV Manager decision trace — review branch

- Base 357d42d92a1eb4a1b826507d205e1158daa6951f, stable v0.9.51/63. [Base Android CI](https://github.com/gonscharovd/rftv-launcher/actions/runs/51593144313) passed. No new release, merge or physical TV changes.
- Branch `feat/tv-manager-decision-trace` adds opt-in local evidence export and offline replay. [PR and checks for this branch](https://github.com/gonscharovd/rftv-launcher/pulls?q=is%3Apr+head%3Afeat%2Ftv-manager-decision-trace). Verify the current head and its Android CI separately from base.
- Local checks cover 70 selected JVM tests, 13 Python tests and a synthetic Kotlin → JSONL → Python round trip. Android emulator acceptance and physical measurements must be tracked independently.
- [Report collection, privacy, replay and next-stage criteria](TV_MANAGER_DECISION_TRACE.md). Next step after review is comparison of read-only reports. No new authorization decisions in this stage.

## 0.9.50/62 candidate - 24 Dec 2026

- 0.9.49/61 merged via PR #175, signed stable release published.
- Xiaomi friend's second screen: 72 raw matches, 0 donor-confirmed, 0 yellow and ADB pairing unavailable. No further access/screens from friend; no claim of physical validation.
- Systemic audit: 552 catalogues, 1966 unique IDs, 118 prior accepted notes. Source declares all active lists owner run records. Separate weaker manual evidence, exact reboot-checked profile, actual local safety/permissions and action availability.
- Candidate has a real strict exact-profile route, individual warning fallback, protected-role metadata checks, local ADB legacy-first fallback on API30+, and dedicated API30 CI. Physical Sber remains the available device for non-mutating acceptance.
- 38 targeted local JUnit tests, 67 local Kotlin source symbols and generated Java interfaces checked; complete Gradle CI and physical acceptance required.

## 0.9.49/61 candidate - 24 Dec 2026

- 0.9.48/60 published and physical Sber scale audit completed (50/75/100/125%, no package mutations).
- Second TV report: Xiaomi MiTV-MOOQ1, tarzan, Android 11 SDK30, RTM4.220307.164/9406, 123 installed/7 disabled; no actual package inventory or remote connection available.
- CleanYourTV pinned README describes identical model/codename builds 9021 and 8277 with individual lists, applied and reboot-checked in single sessions. Build 9406 is not certified. Preserve positive manual observations; do not activate automatic cleanup for this build.
- Regression tests cover synthetic inventory and real bundled catalogue. Pending CI and feedback from the second TV.

## 0.9.48/60 candidate - 24 Dec 2026

- Verified published base 0.9.47/59 main 279671c9ee64295443bc18f55f683d630beb066f, PR #173 CI 51558984071, Publisher 51561540356. On physical Sber, 8 yellow packages stayed visible offline; reconnect restored 8 available, zero packages disabled.
- Physical 0.9.47 scale audit: 50/75% wide focused TV Manager card clipped, 125% sidebar took excess space and auto theme word wrapped. Home and Control Center fit all four sizes; long-press dock menu fit at 100/125%. User scale restored to 100%.
- 0.9.48 candidate changes only layout/focus and labels. Sidebar width capped at the 100% physical width, tighter large-scale navigation chrome, no geometric enlargement of wide cards. Local design-system JUnit 14/14. Android CI, publication and physical acceptance pending; next: verify exact PR, main and publisher; repeat physical scale audit without package changes.

# RFTV Launcher — актуальное состояние и карта готовности

**Срез:** 2026-12-23 • Road to 1.0
**Репозиторий:** https://github.com/gonscharovd/rftv-launcher
**Основная ветка:** `main`
**Source commit опубликованного v0.9.31** `600413f39d14f3e50d73955ab05edf3347051909`.
**Целевая совместимость:** universal Android TV / TV boxes, API 24+; Sber/StarOS — физическая тестовая площадка, не архитектурная основа.

> Проверять current GitHub CI/Releases перед каждой итерацией. Source, unit и emulator CI не являются доказательством приёмки на физическом ТВ.

## Кандидат 0.9.42/54 — контраст после физической приёмки 0.9.41/53 (24.12.2026)

- Установленный официальный v0.9.41/53 с main `098c8bd6e5f0d323259c8637b056425f7cfa659d`, CI 51513663988, Publisher 51514433604, SHA256 APK `28e5398495c26bc0b4dcc791add33e71ba3832d687d8b4b1440fb834682647ae`, приёмка фактического 1080p/90%. HOME RFTV, 93 приложения/4 исходно отключённых, все сохранены. Новые разделы/DPAD и четыре жёлтых переключателя подтверждены; никаких операций с пакетами не выполняли.
- Физический дефект светлой темы: HOME fallback native dialog тёмный фон и тёмные надписи; secondary text на нижних частях прозрачной панели сливается с фото. Локальный патч `fix/dot-light-contrast`: Material.Light parent + явный light builder, предыдущий dark builder без изменения, контрастный ink и минимальная альфа 0xC8 только на светлых settings/general text panels. Проверены 16/16 JVM тестов и aapt2 compile/link (SDK34); добавлена instrumentation проверка Android dialog contrast. Полная Android CI и физическая приёмка ещё не выполнены. Кандидат 0.9.42/54; стабильный релиз и установленная версия остаются 0.9.41/53. PR, новый релиз и физическая приёмка ещё не выполнялись.
- Дополнение владельца (10:29): 50/75/100/125% с реальным масштабом и миграцией старых 90–110% в 100%; ширина Dock ограничена с учётом масштаба, плитки настроек измеряются с переносом строк. Интервал теперь выше обоев, PhotoView и галочка обрезаются круглой рамкой, семантика карусели сохранена. Реальная заливка home weather/gear больше не уменьшается вчетверо; выборочная численная проверка top-right 96×54 всех 20 фото официального APK 0.9.41, обе темы: старый минимум ниже 4.5:1 у 20/20, исправленный 20/20 не ниже 4.63:1. Это расчёт, не физические скриншоты 0.9.42.
- Итог локальных JVM тестов 32/32; добавлены Android-тесты реального выбора масштаба на 50% и 125%, фокуса, округлённой рамки, расположения интервала и геометрии Home. 720p compact CI запускает новые сценарии. Android CI и физическая проверка кандидата ещё не выполнены.
- Следующий шаг: независимое ревью, PR и CI кандидата, и только с разрешения владельца физическая проверка. Пакетные политики, HOME state, TestOS и принятый дизайн главного экрана не меняются.

## Кандидат 0.9.41/53 — согласованная компоновка настроек (24.12.2026)

- База: опубликованный main 0.9.40/52, `cb2d96979434fe7e9c94096849408b64cd0878e8`. Локальная ветка `fix/dot-rftv-0941`; PR, CI и релиз кандидата ещё не подтверждены. TV Manager 0.9.40, безопасность, домашний экран и положение часов не меняются.
- Внешний вид сохраняет размер, тему и карусель. Новый раздел «Заставка и погода» содержит тип, таймер RFTV, яркость RFTV и ранее существующие погодные настройки. «Система» сначала предлагает штатный выбор лаунчера, ниже список. Два пункта долгого нажатия на Dock названы понятнее. Назначение HOME остаётся системным.
- Обновлена модель разделов и callback OTA/погоды; порядок TV Manager и теги возврата сохранены. JVM: 15/15 (SettingsNavigationSpecTest, SettingsFocusNavigationPolicyTest, ScreensaverDisplayPolicyTest). Локальный Gradle offline не разрешает AGP 8.7.3; SDK35 не установлен. Добавлен обязательный D-pad сценарий для масштаба 90/110% в обычном и компактном 720p CI.
- Следующий шаг: PR с точным diff, source/unit/lint/debug + API28 instrumentation и проверка подписанного APK из main. Физическая приёмка отложена до включения телевизора владельцем; не устанавливать и не будить ТВ этой ночью.

## Кандидат 0.9.40/52 — поиск подтверждений по всему каталогу

- База `a85c729a2dbe5c3d60979168e63d8afafcf3d584`. **Уточнение владельца от 24.12.2026, 00:19 (UTC+05).** Для ручного жёлтого кандидата достаточно одной достоверной записи об отключении точного ID пакета с проверкой после перезапуска на другой модели или прошивке из всего каталога. Производитель и наличие отдельного описания не ограничивают поиск. Для действия обязательны локальные проверки и предупреждение. Точный проверенный профиль по-прежнему обязателен для зелёного цвета и автоочистки.
- Startube упоминается в основном списке AT30A6 с пометкой о повторной установке после перезапуска. В PB766 установлен во время сессии, в T5D закомментирован. Подтверждения устойчивого отключения нет. Для `ru.sberdevices.subscriptions` есть одно подходящее наблюдение AT30A6. Доступность на Sber зависит от его локальных проверок.
- Полировка PR #166: карточка показывает решение и опыт CleanYourTV выше технических признаков. Счётчики относятся к пакетам, кнопка доступа занимает ширину строки, журнал показывает понятные состояния с исходными кодами. Скан списка прекращается после закрытия экрана. Список разрешений переиспользуется только внутри одной read-only проверки, а операции заново получают актуальные данные.


## Кандидат 0.9.39/51 — сверка журнала TV Manager

- База `7baa6dafe3522dc773cdf4d1ea09c10a773204bc`. Для пакета, который уже вернулся в исходное состояние, действие «Сверить журнал» повторно проверяет HMAC, запись, прошивку, идентичность и состояние PackageManager. При совпадении добавляет запись о восстановлении и закрывает снимок. Диалог сверки не меняет состояние пакета.
- PrintSpooler остаётся красным. Android 9 `service check print` выдаёт `not found` и при отсутствии сервиса, и при отказе `svc_can_find`. Даже с известным APK и отсутствием FEATURE_PRINTING этот ответ не доказывает отсутствие сервиса на прошивке производителя. Для исключения нужна независимая проверка видимости сервиса на этой прошивке. [Service manager AOSP](https://android.googlesource.com/platform/frameworks/native/+/android-9.0.0_r1/cmds/servicemanager/service_manager.c#178)
- В фильтре «Жёлтые» отдельно показаны число пакетов с подтверждениями CleanYourTV и число доступных для отключения. Защита системных ролей и зависимостей сохранена.

## 0. Кандидат RFTV 0.9.38/50 — цвета и действия ручной очистки

- Уточнение владельца от 23.12.2026, 22:25: жёлтый пакет с подтверждённым опытом CleanYourTV должен иметь доступный переключатель. Жёлтое отключение подтверждается отдельно. Конкретная локальная блокировка, конфликт журнала или отсутствие проверенного доступа переводят строку в красную группу, а i показывает причину и сохраняет донорские сведения.
- На физическом Sber с 0.9.37 сообщено о 93 пакетах и 8 жёлтых строках. Одна допускала изменение, шесть блокировались локальными зависимостями, одна — прежней операцией. Критерии доказательности CleanYourTV и защитные проверки не изменены. Автоочистка по-прежнему требует точного профиля и зелёного пакета. Кандидат проверяется без действий на физическом ТВ.

## Предыдущий handoff. Актуальный handoff 23.12.2026 — RFTV 0.9.37/49 (локальная рабочая ветка)

- Подтверждённое main: `ffb86e95e238e7fb8c0f64febf0681c764e2e022` (PR #162, 0.9.36/48, [stable Release](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.36)). Main Android CI и подписанный Publisher завершились успешно, APK проверен и установлен владельцем/агентом на ТВ. В локальной копии merge object недоступен; `37e05ff` имеет идентичное дерево `8d1e173eef72323597f6db0a8abc0af703c821ad`.
- Физическая приёмка 0.9.36: 43 PNG, отчёт `C:\Projects\rftv-dot-0936-20261223\visual-audit\036\ACCEPTANCE-0.9.36.md`. Sber API28, 93 пакета/0 отключённых, 0 GREEN/8 YELLOW/85 RED. Из жёлтых 1 доступен, 6 блокированы проверками зависимостей, 1 имеет старый snapshot. Выбранная вручную Beta дошла до подтверждения, операция отменена. Доступ ADB успешен; TV Info на одном экране. Заставка 10% даёт визуальное затемнение и window override25/255; после Back −1. Физическая подсветка не измерена. HOME возвращён к исходному, яркость255, пакеты не изменены.
- В 0.9.37 исправляется визуальное наложение прокрутки, независимая индикация выбранного фильтра, фокус после авто-скана, ясный счёт доступных жёлтых, описание ограничений, компактность Info/предупреждений, журнал, OEM build read-only, погода/курсы, HOME picker. Стандартные настройки HOME и default apps на Sber разрешаются в `com.android.tv.settings/.EmptyStubActivity`; эта заглушка отсекается, есть объясняющий fallback без самоназначения. Доступ к данным производителя не меняет точность профиля.
- Старый snapshot не удаляется принудительно: только подтверждённое совпадение исходного состояния и идентичности закрывает запись без команды; отличающееся состояние не перезаписывается, запись сохраняется. Политики классификации и локальных ограничений не изменены.
- Локальная Gradle-сборка/линт/API28 заблокированы отсутствующим AGP8.7.3 в кэше (имеется8.5.2), Android35 и API28 AVD отсутствуют. Kotlin1.9.23 + Android34 stubs: 12 JVM-тестов погоды и навигационной политики PASSED. Добавлены API28 smoke assertions (viewport clipping, фокус Auto, выбранность фильтра отдельно от фокуса); до выполнения CI не считать проверенными. Следующий шаг — review точного patch, CI unit/lint/debug/API28, затем физическая приёмка нового подписанного релиза только после согласования. 0.9.37 не опубликована и не установлена. testOS не трогать.

## 0. Актуальный handoff 23.12.2026 — RFTV 0.9.36/48

- Проверенный main до этого изменения: 3d035856d05335d7f4457d132161c54b97d1ae60 (#161), версия 0.9.35/47, [stable Release](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.35). Main Android CI [51331769260](https://github.com/gonscharovd/rftv-launcher/actions/runs/51331769260), Publisher [51333223465](https://github.com/gonscharovd/rftv-launcher/actions/runs/51333223465), completed SUCCESS. Открытый #153 — обновление справочника без новых проверенных профилей, не часть этого изменения.
- Рабочая ветка fix/dot-rftv-0936 основана на указанном main; кандидат НЕ выпущен. Дополнительные шесть точных package ID проверены по первичным спискам и README двух моделей Sber (ревизия 2e51b2920d3c1162cdc1cbbcb760ff745a34e29a), но цвет/доступ определяются текущими UID, ролями, зависимостями, HMAC-журналом и ADB. На Sber API28 нет точного GREEN профиля. Ничего не отключалось.
- Список жёлтых допускает только явно выбранную ручную операцию с отдельным предупреждением; автоматическая очистка по-прежнему только для точного GREEN. Сохранены снимки, read-back и обратный порядок отката.
- Данные ТВ компактно на одном экране. HOME picker использует системную настройку или объясняющий fallback. Яркость RFTV заставки запрашивается у Android на уровне окна, исходное значение восстанавливается. Для Sber API≤29 — визуальное затемнение при 10/50%, физическая подсветка не измерена; глобальные настройки не изменяются.
- Локальная проверка: 50 JUnit-тестов политик прошли с Kotlin compiler 1.9.23 / Android 34 compile stubs. Это не сборка AGP/Kotlin 2.0.21 и не API28 instrumentation. Дальше: точный PR head, Android CI (unit/lint/Debug/API28), review и только затем интеграция; независимая проверка подписанного Release и реальная приёмка на ТВ. Код приложения testOS не трогали.
- Ниже — исторические статусы, не текущие результаты 0.9.36.

## 1. Текущий Release и CI

- Физическая проверка 0.9.31 от 23.12.2026 выявила тайм-аут ADB, перекрытия, крупные блоки и фокус на всей строке. В 0.9.32/44 обновлён верх четырёх разделов и перенесён фокус на переключатель или кнопку i. ADB разделяет ошибки подключения, проверки UID и тестовой команды. Подключение на Sber требует повторной физической проверки.
- Для авторизации требуется системное разрешение владельца. Первая приёмка проходит только в режиме просмотра. Проверить Dock, обе карусели, четыре экрана, возврат к кнопке i, память и отзывчивость пульта.

- Ревью [#157](https://github.com/gonscharovd/rftv-launcher/pull/157) после [CI 51285094676](https://github.com/gonscharovd/rftv-launcher/actions/runs/51285094676) на 05fb6af выявило лишнюю блокировку предустановленных приложений. Добавлена проверка от ApplicationInfo до переключателя с фиктивным UID shell и реальным справочником. Сверить новый head и его CI перед интеграцией. Сравнение на одном AVD доступно в журнале API 28 по RFTV_SAMPLE. Данные эмулятора не подтверждают плавность на ТВ.

- Текущий опубликованный stable — [v0.9.31](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.31), versionCode 43, package com.rftv.launcher, 12,312,078 bytes, SHA-256 `f4f509077ee84e0a86ff568d8b2647dba036e171dbb048e8d83d0caf3e9c4246`, minSdk 24 / targetSdk 28 / compileSdk 35, без native libraries.
- [Android CI 51289188431](https://github.com/gonscharovd/rftv-launcher/actions/runs/51289188431) и [Publisher 51290328096](https://github.com/gonscharovd/rftv-launcher/actions/runs/51290328096) завершены успешно.
- Не менять signing key, package, существующие SharedPreferences/OTA, SDK24/28/35, ABI. Постоянный сертификат SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`.
- Владелец установил 0.9.30 через OTA. Сообщил о незаметной реакции подключения ADB и отсутствии ожидаемых элементов строк пакетов. В 0.9.30 исправлено падение списка (двойной родитель View, CI 51263620394). Физическая проверка списка, Dock и обеих каруселей открыта.
- Кандидат 0.9.32/44. RFTV — лёгкий лаунчер для разных Android TV. TV Manager помогает новичку понять назначение установленных приложений и безопасно отключить только проверенные необязательные пакеты. Сканирование выполняется при входе в раздел. Справочник CleanYourTV обновляет workflow update-tv-profiles через проверяемый PR. ТВ читает включённую в APK копию. Точный профиль определяет возможность автоматической очистки. Правила ручного предложения приведены в TV_MANAGER.md.

- «Получить доступ» в настройках менеджера запускает локальную проверку. Отладку и сопряжение разрешает владелец штатными средствами Android. Возврат из настроек запускает повторную проверку. Без подтверждённого shell/root UID и тестовой команды доступен только просмотр. Root не требуется.
- Ручной список показывает все доступные PackageManager пакеты, включая RFTV, в порядке зелёные → жёлтые → красные. Есть цветовые фильтры. Справа от названия видны состояние и отдельная кнопка i. Пульт пропускает заблокированный переключатель.
- Предустановка и обновление системного приложения сами по себе не определяют цвет. Критические UID, общие UID, постоянные службы, защищённые роли и выявленные конфликты блокируют отключение. Если проверка недоступна, переключатель неактивен. Для жёлтого предложения нужен подтверждённый опыт других ТВ, для зелёного — точный проверенный профиль. Оба режима проверяют локальные зависимости.
- Без подтверждений пакет остаётся в красной группе с отдельной меткой «Недостаточно данных». Известные защищённые компоненты отмечены подписью «Защита системы». Восстановление пакета по снимку RFTV зависит от идентичности, текущего состояния и защиты, независимо от группы.

Базовая локальная проверка 52e6603 прошла (194 JVM, 8 Python, lint 0 ошибок, Debug APK). Открытый PR #153 обновляет только каталог, этот кандидат его не меняет. Перед интеграцией сверить точный head, API 28 и результаты CI. До подтверждения владельца не считать 1.0 принятой.

**Решение владельца от 23.12.2026, 13:09 (UTC+05).** Полная блокировка ручного режима без точного профиля из #152 отменена (superseded). Автоочистка по-прежнему требует точного профиля модели и сборки, явной необязательности пакета, высокой уверенности и проверенных зависимостей. Без точного профиля разрешено предложить жёлтый пакет только вручную, если подтверждён опыт отключения на сопоставимых устройствах. Нужны понятное назначение, проверка местных ограничений, доступ, исправный журнал и отдельное подтверждение с предупреждением. Неизвестные и красные остаются видимыми и заблокированными.

Рабочая сверка PR #157. На c5725a6 прошли [CI и 10 тестов API 28](https://github.com/gonscharovd/rftv-launcher/actions/runs/51282983199). Следующая ревизия вводит ручную политику из решения 13:09, проверку каталога и расширенные сценарии интерфейса. Результаты c5725a6 относятся только к предыдущему коду. Сверить новый head после запуска CI.

### Аудит кандидата [#157](https://github.com/gonscharovd/rftv-launcher/pull/157)

| Область | Результат проверки |
|---|---|
| Управление пультом | У переключателя появилась соседняя кнопка i. Явные переходы влево и вправо пропускают заблокированные переключатели. Возврат восстанавливает фильтр или поиск и фокус. |
| Доступ | Ранее запуск сопровождался временным Toast, а запрет доступа при проверке порта терялся. Теперь состояние остаётся на кнопке. Повторный OK во время подключения игнорируется. Ответ после таймаута не выдаёт полномочий. Причина отказа на конкретном ТВ без его диагностики неизвестна. |
| Защита и данные | Повторная проверка перед изменением, журнал, снимки и проверка результата сохранены. Отсутствующие данные не дают разрешения. При повреждённом журнале инвентаризация остаётся доступной. Для предложения проверяются также дата установки и доступность подписи для восстановления. |
| Ресурсы и жизненный цикл | Проверены отмена фоновых задач, освобождение изображений и жизненный цикл заставки. В инвентаризации индекс профиля строится один раз. Повторное создание списка на каждую букву поиска остаётся кандидатом для замера на слабом ТВ. |
| Сеть и OTA | Проверены сетевые таймауты, лимиты погоды и новостей, проверка подписи, версии, ABI и SHA-256. Оба запроса метаданных релиза теперь ограничены 2 МиБ. Геолокация запрашивается при выборе определения города, установка APK проходит через штатный установщик. |
| Зависимости | Проверены сигнатуры вызовов Kadb 1.2.1. Три предупреждения TrustAllX509TrustManager относятся к Kadb и Bouncy Castle. Они не подавлены. Нужна отдельная проверка поведения Android 11+ на реальном устройстве. |
| Локальные проверки | 201 JVM, 8 Python, lint 0 ошибок и 30 предупреждений. Сборка Debug и тестового APK. CI запускает API 28 с TV-профилем. Подписанная сборка пропускается на PR. |
| Интерфейс | Светлая тема и карусель, автоматическая тема и возврат фокуса, тёмная тема и геометрия часов, все пять разделов настроек, скрытые приложения, четыре входа TV Manager. Удалён неиспользуемый тег отдельного раздела журнала. Обработано отсутствие браузера на ТВ. |
| Измерения | На GitHub-hosted эмуляторе API 28 скрипт measure_tv_emulator.sh измеряет отдельный запуск Debug, память и кадры. Результаты зависят от виртуальной машины. На физическом ТВ измерений нет. |

### Подтверждённые изменения

| Область | Проверки |
|---|---|
| #134–#146 | История v0.9.28: HMAC snapshot/journal, safety policy и APK integrity. #140 — 4 раздела TV Manager; #142/#144 — проверка metadata и неизменной identity перед install/permission resume; #143 — blur/crop; #145/#146 — input regression tests. Все объединены. |
| #149 — Dock | PR CI [51168972427](https://github.com/gonscharovd/rftv-launcher/actions/runs/51168972427) SUCCESS, merge 722b84e; main CI [51171174308](https://github.com/gonscharovd/rftv-launcher/actions/runs/51171174308) SUCCESS. Модальное меню в окне Home вместо гонки window focus, явный DPAD и восстановление фокуса. |
| #150 — заставка | CI [51165629628](https://github.com/gonscharovd/rftv-launcher/actions/runs/51165629628) SUCCESS, merge c02a588; main [51172558568](https://github.com/gonscharovd/rftv-launcher/actions/runs/51172558568) SUCCESS. Local wallpaper независимо от online dashboard; generation guards и защита rejected manual session. |
| #148 — автоматическая day/night тема | CI [51173836958](https://github.com/gonscharovd/rftv-launcher/actions/runs/51173836958) SUCCESS с новым API28 тестом; merge 56f64a8; main [51177590368](https://github.com/gonscharovd/rftv-launcher/actions/runs/51177590368) SUCCESS. Цвета/обводки и стеклянные поверхности обновляются с сохранением actual focus. |
| #152 — TV Manager и сокращение кода | CI [51181338672](https://github.com/gonscharovd/rftv-launcher/actions/runs/51181338672) SUCCESS; merge 0c7bb6b, main [51246563815](https://github.com/gonscharovd/rftv-launcher/actions/runs/51246563815) SUCCESS. Удалено 92 неиспользуемых токена и 4 мёртвых helper, в #152 блокировались оба режима. Для ручного режима действует более позднее решение 13:09. |
| #151 — wallpaper retry | CI [51247773171](https://github.com/gonscharovd/rftv-launcher/actions/runs/51247773171) SUCCESS после синхронизации, merge d313532, main [51249894493](https://github.com/gonscharovd/rftv-launcher/actions/runs/51249894493) SUCCESS. 30с/2мин/5мин, временный fallback не изменяет выбранное фото. |
| #154 — offline screensaver wallpaper | CI [51249872262](https://github.com/gonscharovd/rftv-launcher/actions/runs/51249872262) SUCCESS; merge 96859a1. Общий local-only loader для Activity/DreamService, cache optional и fallback на встроенную выбранную фотографию; независимый API28 тест day/night при отсутствующем cache. Интеграционный CI [51252206928](https://github.com/gonscharovd/rftv-launcher/actions/runs/51252206928) SUCCESS до интеграции версии. |
| #147 — релиз | PR CI [51252862694](https://github.com/gonscharovd/rftv-launcher/actions/runs/51252862694) SUCCESS; merged `952dbc8`, main [51256957985](https://github.com/gonscharovd/rftv-launcher/actions/runs/51256957985) SUCCESS, Publisher [51257623685](https://github.com/gonscharovd/rftv-launcher/actions/runs/51257623685) SUCCESS. Published stable v0.9.29/41, exact bytes and signer independently verified. |
| #153 — бот обновления справочника | Только изменение importedAt, unchanged sourceRevision и данные; bot PR CI action_required, не является блокировкой релиза текущего проверенного источника. Не назначать imported reference флагам право отключения. |

## 2. Архитектура и объём

- Один Android application module `:app`, Kotlin + Android Views; Compose не используется.
- Gradle 8.9, AGP 8.7.3, Kotlin 2.0.21, JDK 17; package/namespace `com.rftv.launcher`.
- 53 production-файла в `app/src/main/java`, 43 JVM test-файла в `app/src/test`.
- `MainActivity.kt` — 6,810 строк / около 370 KB; объединяет HOME, Dock, каталог, overlays, Control Center, Settings и часть lifecycle/OTA wiring. Это заметный maintenance-риск, но не основание для переписывания без конкретной причины.
- Политики и сервисы вынесены в отдельные классы: каталог, фокус Settings, wallpaper carousel, backdrop task ownership/cancellation, weather, screensaver, OTA versioning, TV Manager analysis/operation/store.
- Основные входы приложения — HOME и LEANBACK_LAUNCHER; touchscreen и Leanback feature объявлены optional.

## 3. Карта готовности пользовательских сценариев

| Область | Реализация | Автоматическая проверка | Физическая проверка |
|---|---|---|---|
| HOME: часы, дата, погода, фотофон | Реализовано; weather repository с кэшем и fallback | Weather repository/policy tests; сборка и проверка 20 изображений | Не подтверждена |
| День/ночь, ручной выбор и карусель обоев | 20 фотографий, 10 day + 10 night; локальные assets и runtime cache | Carousel/URL/retry tests; CI проверяет 20 JPEG в APK; bounded retry и выбор без перезаписи | Не подтверждена |
| Dock, каталог, избранное, скрытые приложения, запуск | Реализовано | Loader/policy/return tests; API28 DPAD/OK/Enter smoke | DPAD, запуск и возврат не подтверждены |
| Control Center, Settings, overlays, dialogs | Реализовано в Views; есть отдельные navigation/focus policies | Settings navigation/focus и backdrop policy tests; автоматическая смена темы с сохранением фокуса | Полный обход пультом и возврат фокуса не подтверждены |
| Screensaver | Ручной Activity и optional DreamService; общий dashboard, local-only bundled wallpaper fallback, dismiss/session policy | Repository/session/dismiss/display tests; API28 offline assets / rejected session | Ручной запуск, таймеры, OEM DreamService и выход пультом не подтверждены |
| TV Manager: сведения, анализ, профили, операции | Реализованы диагностика, traffic-light policy, preview, snapshots/journal, read-back/rollback и store integrity | Policy, package identity, integrity, MAC и rollback tests; точная прошивка обязательна для автоочистки | Реальные package operations не проводились |
| Local ADB | Pure JVM/Kotlin/Java host; Android 11/API 30+ wireless pairing в коде; API 24–29 local ADB зависит от OEM | LocalAdbShellBridge JVM tests | Pairing/reconnect/UID/endpoint на ТВ не подтверждены |
| OTA | Stable Releases, checksum, package/version/ABI/signature checks, штатный Android installer | ReleaseVersionPolicy/OtaArtifactIdentity tests; signed artifact и publisher CI проверяют фактические bytes, package, signer и version | Реальная установка и сохранение настроек не подтверждены |

**Физическая приёмка:** ни один текущий экран/сценарий не отмечается как пройденный на телевизоре на основании только CI. Последняя подтверждённая аппаратная матрица отсутствует.

## 4. Universal compatibility и системные зависимости

- `minSdk=24` (Android 7.0), `targetSdk=28`, `compileSdk=35`. Не повышать SDK без отдельного compatibility/policy прохода.
- В CI проверяется отсутствие ABI-specific native libraries; ADB implementation использует pure JVM dependencies. Это снижает ABI-риск, но не доказывает совместимость с каждым OEM.
- Manifest объявляет Leanback и touchscreen optional. HOME/LEANBACK intent filters обеспечивают launcher entry points.
- `DreamService` зарегистрирован, но доступность и возможность выбора зависят от прошивки/OEM; ручной Screensaver Activity — отдельный путь.
- Android 11+ wireless debugging требует системной поддержки Wireless debugging, mDNS/network discovery и пользовательского pairing. На Android 7–10 предусмотрен опрос TCP 5555 только на loopback и собственных IPv4-адресах ТВ; это не универсальный Android API и может быть закрыт OEM.
- Wi-Fi multicast discovery зависит от Wi-Fi/network stack и multicast lock. System settings panels и TV Input API зависят от OEM; отсутствие должно вести к fallback, а не к фиктивному успешному переключателю.
- Manifest permissions: INTERNET, ACCESS_WIFI_STATE, CHANGE_WIFI_MULTICAST_STATE, ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION, QUERY_ALL_PACKAGES, REQUEST_INSTALL_PACKAGES. Реальное предоставление location, package visibility и unknown-source install permission зависит от Android/OEM/пользователя.
- Weather repository имеет Chelyabinsk как начальную локацию и сохраняемые location coordinates/name/timezone. Это fallback, не универсальное определение местоположения; доступность геопровайдеров на TV не гарантирована.
- Нет доказанной матрицы физических устройств API 24/28/30/33/35, ARMv7/ARM64 и OEM skins. Универсальность пока подтверждена архитектурными ограничениями и CI, но не широким аппаратным тестированием.

## 5. Фоновые процессы и ресурсы

- Weather: Open-Meteo с независимыми fallback sources, 15-минутная freshness cache, bounded response size/timeouts; не должен выполняться на main thread.
- Screensaver dashboard: независимое получение категорий, ограниченные сетевые таймауты, кэш последнего успешного ответа; новости используют ограниченный executor.
- Backdrop/blur: async request generation, latest-task slots, cancellation и pending resource registry для отмены устаревших задач и освобождения ресурсов.
- Wallpaper: изображения упаковываются в APK на этапе сборки; runtime не обязан обращаться к Unsplash для первого отображения.
- Риск: сборка обоев зависит от внешней сети/Unsplash; CI может быть заблокирован сетевой недоступностью источника. URL и контент не закреплены криптографическими digest в каталоге.



## 6. Остаточные риски и аппаратная приёмка

- Физическая DPAD/OK/Enter/Back навигация, читаемость экранов, текущий фокус, переключение day/night, 20 фото, offline и повторные заставки, таймер 0/5/15/30/60, weather/cache, OTA и сохранение настроек — только по `DEVICE_TESTING.md`.
- Universal OEM: API 24+, Android TV/Google TV; отсутствие точного профиля Sber/StarOS 1.103.91 и рабочего ADB → read-only диагностика. На реальном устройстве никаких package mutations до отдельного согласованного теста. Проверить Local ADB capability/UID без попыток отключения.
- MainActivity остаётся крупным maintenance-риском, дальнейшая декомпозиция только конкретных изолированных блоков после стабилизации, без полной переписи.
- Действующие manifest permissions проверены по call-sites: Wi-Fi/multicast нужны для Local ADB discovery, coarse/fine — явной геолокации weather, QUERY_ALL_PACKAGES — launcher inventory, REQUEST_INSTALL_PACKAGES — OTA. Не удалять без доказательства.
- Обои валидируются/пакуются на сборке; runtime first display и screensaver не требуют сети. Mutable build source и воспроизводимость по digest — отдельная задача после стабильной приёмки; источник/лицензия сохранены.
- CleanYourTV справочник — 552 профиля и 1 966 package identifiers, и отдельные подтверждённые наблюдения для ручного режима. Никакой GREEN без точного верифицированного RFTV profile и независимой проверки.

## 10. История остановок и фактические причины

- **PR #135 / TV Profiles:** ранее автоматизация не могла открыть PR из-за repository setting, запрещавшего Actions создавать PR. Пользователь включил разрешение; PR #135 затем был merged, importer/main CI и Publisher прошли. Прежний статус action_required больше не актуален.
- **PR #138 / Dock focus:** run 51052835531 показал, что тест ожидал неправильный элемент (последний favourite вместо первого). Исправлено ожидание по реально построенному Dock; асинхронный initial focus ограничен отсутствием пользовательского взаимодействия.
- **PR #138 / Dialog:** run 51053970565 выявил недоступность Cancel кнопки через DPAD; run 51055140391 — потерю фокуса после Back. Стандартный список AlertDialog заменяется вертикальным набором явно focusable действий; возврат фокуса привязан к исходному Dock tile и восстановлению window focus.
- **PR #138 / Control Center:** run 51055140391 выявил возврат фокуса в root вместо исходного trigger. Исправлено отложенное восстановление после удаления overlay. Повторные «overlay missing» в runs 51056362683, 51058076714 и 51060695094 были race в instrumentation: тест программно ставил фокус до окончания async app catalog load, после чего законный initial-focus callback перемещал его в Dock. Тесты теперь ждут реального заполнения Dock перед программным фокусом; ожидание не ослабляет production focus policy.
- **Повторные остановки после отчётов:** технические действия оставались доступными, но сессии завершались на промежуточном статусе/ожидании CI. Исправлено #149: доказанная гонка фокуса двух окон устранена переносом модального меню в окно Home; последующие интеграционные CI подтверждены. PR или компиляция не считаются конечным результатом.



## 11. Решения владельца и release gate

- Часы крупные сверху слева. TV Manager ровно четыре раздела: «Данные о ТВ», «Настройки менеджера», «Автоматическая очистка», «Ручная очистка». Outline-only focus: светлая тема чёрный текст/тёмно-серая обводка, тёмная белый текст/светло-серая обводка. Новые подтверждённые решения имеют приоритет.
- Не расширять product scope, не переписывать MainActivity, не удалять историю, ветки, релизы или пользовательские данные и не менять постоянный signing key.
- База 0.9.31/43 опубликована. Перед выпуском кандидата требуются проверка head, зелёный CI и решение руководителя.
- Следующая точка: физическая приёмка по DEVICE_TESTING.md на Sber/StarOS, включая OTA и сохранность настроек, пульт, визуальный язык, day/night, офлайн-заставку и четыре раздела TV Manager только read-only. 1.0 не утверждать до приёмки владельца.
- После приёмки — исправлять только реальные UX/совместимость/ресурсные регрессии, затем финальное решение владельца.
- TV Manager dependency evidence is typed (clear, individual warning, hard block, unknown). An owned plain signature permission with no enabled authorized external client may allow an individually confirmed, foreign-donor yellow action after the current-user package/application inventories agree. Critical/unknown consumers and public/privileged declarations or external components remain blocked; individually warned candidates cannot enter batches or exact-green automatic cleanup. Fresh dependency and warning-class checks apply immediately before mutation. PrintSpooler remains blocked because the app transport cannot independently establish absence of the print service; imported KEEP remains conservative because the importer does not distinguish it from DO NOT DISABLE.


## Comparable source report presentation

- Use the evidence already gathered for the manual inventory; in the existing report dialog show up to three source reports ranked by distinct package recommendations, with separate count of yellow switches actually available. Reboot evidence and available count break ties. Exclude conflicted source observations; deduplicate each source/package pair, explicitly say that counts overlap and do not form an actionable cleanup list. No second catalogue scan, no new model selector, no mutable operation inputs, no added export metadata.
- Report total available yellow now uses the same editable predicate as the real manual controls, including current ADB, journal, disabled state and owned rollback. Explain no compatible recommendations separately from no currently available switches.
- Four local presentation JVM tests passed and Android source compilation passed. Added actual API28 remote-input report assertion; full CI/physical acceptance pending.

## Reviewed package purposes for novice information screen

- Reviewed repeated functional inline comments in the pinned CleanYourTV primary lists and added 42 exact-ID Russian descriptions (3,884 list occurrences across 501 source profiles). Include functional consequences of disabling voice, accessibility, casting, launcher, account and setup features; descriptions explicitly warn of device differences for demo/Input and multifunction agents. Never infer eligibility or permission from these descriptions or their frequency.
- Prefer the reviewed purpose in the package info screen even when the preview cannot be obtained. When an exact-profile entry supplies only a generic validation note, a reviewed functional purpose is now shown first. Existing fallback analysis remains labelled as a technical hint; no classifier, risk, policy, source list, operation or export schema changes.
- 31 focused JVM tests and local Android source compilation passed. Purpose alone never makes an assessment eligible, including protected-feature IDs and missing source evidence.

## Whole catalogue recorded-identity regression

- The API 30 evidence suite exercises the actual bundled donor catalogue through sparse and two-anchor synthetic inventories. Current run evaluated 3,571 decisions and observed strict manual evidence for 23 distinct reported profiles (21 product-code, 3 fingerprint-prefix; one overlap).
- Every positive recorded-identity recommendation is challenged with unrelated device, Android version, missing installed package, mismatched board when recorded, plus unrelated product or fingerprint and insufficient build/anchor evidence. Reject only the invalidated route, not legitimate independent evidence. A synthetic retail alias must not become an exact automatic profile. No package is disabled and no physical compatibility is claimed.
- Local JVM run with real asset loader and mock Android Context passed in 2.8 seconds. Android instrumentation pending.

## Catalogue refresh d91ee8b and primary metadata isolation (2026-12-25)

- Automated proposal #198 was independently reproduced from the current upstream commit d91ee8b08864e39164218bc880ddebe323ac41c1; source grows 552 → 562 primary records and 1966 → 1992 distinct package IDs. The generated PR itself is not a safety approval.
- The sorted alternate list had overwritten Xiaomi MiTV-MOSR4's primary firmware: the Android 11 primary header records RTM5.220609.003.1585; the Android 14 UKN3.250415.088... report is separate and provisional. Fix primary metadata provenance and prefer a directly corroborated single Android/Google TV release over an incidental comparison model. Version-specific alternate-only rows are reference-only unless independently validated as their own manual report.
- Semantic comparison against the raw automatic import corrects 24 identity fields/profiles (16 firmware, 11 Android label changes, overlaps), no safety/list changes from the parser fix itself. Existing ambiguous OnePlus Android 11 / Google TV 14 remains ambiguous. The Sber PB766 three reviewed files (README, primary list, tv.json) are byte-identical across old and new revisions; preserve the same nine reviewed reboot-positive IDs only for those reviewed commits.
- Local real-loader replay on 12,074 synthetic full-list decisions: 62 additional source-level eligible observations, one legitimate loss from new Realme stock-Home recommendation KEEP, 14 additional exact-source candidates on the new Homatics Dongle R 4K report; wrong model/device/manufacturer, firmware, SDK negative checks passed. These are source-stage results, not operation permissions or physical-TV counts. 3,635 recorded-identity regression cases passed under the new catalogue. 32 Python tests passed and exact pinned asset regeneration has zero semantic differences. Android CI pending.
