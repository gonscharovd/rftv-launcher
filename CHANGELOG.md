# Changelog

## 0.9.87 - faster Home return and precise service status (versionCode 99)

- Remove the configured 100 ms delay for scoped Home window events and request no transition animation only for the explicit RFTV redirect. Keep exact target checks, duplicate gate, loop protection and unchanged stock packages.
- Distinguish the native configured accessibility switch (on/off/unknown), actual binding and active target. Read the exact service component state without granting access or retaining other configured components.
- Android 9 and Android 11 tests verify the restricted redirect intent, service configuration, actual foreground return and stock restoration. TCL Home worked in 0.9.86 with a brief visible stock screen; OEM firmware may still display that screen before delivering the window event. Physical latency acceptance remains pending.

## 0.9.86 - Home setup compatibility and physical input labels (versionCode 98)

- Route Home setup through available callable system accessibility or TV settings rather than relying on one settings action. Provide a manual native-settings path and on-demand diagnostics for registration, consent, binding and the scoped stock HOME redirect outcome. A launch request alone does not establish foreground success.
- Keep a single optional Home compatibility mechanism. Stop on launch refusal and retain the reason; no broader event scope, global key filtering, automatic permission grants or stock package changes.
- Canonicalize physical HDMI and AV labels by input type, group verified tuner routes under one TV entry and preserve distinct physical ports and tuner modes.
- Android 9 and Android 11 checks passed before versioning. Actual TCL Home behavior and Xiaomi source-list behavior require physical acceptance.

## 0.9.85 - clearer settings and beginner guides (versionCode 97)

- Add built-in RFTV and TV Manager guides, covering Home, remote shortcuts, optional cleanup, access and recovery. Preserve five settings sections and existing navigation.
- Explain normal USB/network debugging before optional Wi-Fi pairing, traffic-light classifications and scoped recovery. No package-operation policy, permissions or app states changed.
- Test remote navigation and exact Back focus at different scales on Android 9, with Android 11 regression checks. Physical Home behavior on TCL/Xiaomi remains unresolved.

## 0.9.84 - return to stock launcher (versionCode 96)

- Add an always-visible, cancel-first “Return to stock launcher” action in Launcher and updates. Disarm both current and legacy Home interception and stop the compatibility service before returning. Preserve wallpaper, Dock, preferences and package states.
- Return to an already-selected stock HOME, clear only RFTV's own legacy preferred activities where supported, or use the existing verified ADB assignment path with exact native HOME readback. Refuse ambiguous or externally changed defaults; otherwise open the native chooser and explain unresolved selection. No automatic permission grants or package disabling.
- Android 9 and Android 11 regression tests cover consent, disarming, stock Home staying foreground and unchanged system default. Physical TCL/Xiaomi acceptance remains pending.

## 0.9.83 - unified Home compatibility and remote focus recovery (versionCode 95)

- Replace the two experimental compatibility modes with one optional Home control. Automatically identify the exact safe stock HOME component (including firmware that refuses to change the Android default), refuse ambiguous or shared TV-viewer candidates, and redirect only that window with loop protection. No global key filtering, screen-content access, automatic permission grant or stock package changes. Show actual service connection separately from permission; owners who used direct interception must opt in to the remaining service.
- Restore visible Dock focus when Home loses focus, including during app-inventory loading, after returning to Home and on the first directional/OK gesture without activating an unfocused shortcut. Keep other remote keys on their normal path.
- Android 9 and Android 11 emulator regression tests cover an actual stock Home launch, explicit service connection, unchanged system HOME selection and focus recovery. TCL/Xiaomi hardware acceptance, Bluetooth search and normal remote behavior remain unverified.

## 0.9.82 - experimental direct Home key and TV Bluetooth settings (versionCode 94)

- Add a separate, optional Home-key accessibility service for firmware that keeps the stock launcher selected. Requires explicit RFTV choice and separate Android consent. Handles the Home gesture only; other keys are passed through, no screen content or key logging, no automatic permission grant, and no stock launcher or package-state changes. Existing window-only compatibility retains its original permissions. Physical TCL/Xiaomi Home delivery and volume hold must be tested; disable the mode if the firmware or another remapper conflicts.
- Open the native Android TV accessory pairing route from Control Center before ordinary Bluetooth settings. Try only enabled, exported, callable system activities and provide a clear general-settings fallback. No Bluetooth scanning, pairing or permissions are performed by RFTV. Physical device search on TCL remains unverified.

## 0.9.81 - experimental Home compatibility and clearer lock reasons (versionCode 93)

- Add an optional compatibility mode for firmware that opens a separate stock Home activity even when Android resolves RFTV as the default. Requires explicit choice and Android accessibility consent; observes only the chosen exact window, never reads screen contents or intercepts keys, never disables packages, and stops on repeated redirects. Shared TV viewers and setup/settings/fallback homes are excluded. Physical Xiaomi and TCL remote behavior remains unverified.
- When the actual Android Home selection differs, offer an explicit reversible local ADB assignment only with existing verified access, user 0, and a complete unique HOME candidate in both packages. Record the previous owner durably, check exact readback, and leave the normal system chooser for unsupported or ambiguous cases. Cancel-first fresh remote confirmation protects assignment, restore and compatibility activation.
- Show the specific observed protection, dependency, conflict or unavailable-check reason in ordinary red package details while retaining the existing lock, classification, access and recovery rules. No expanded package eligibility is claimed.

## 0.9.80 - initial compatibility and usability corrections (versionCode 92)

- On a fresh dock, prioritize already installed, launchable popular video services (Russian online cinema leaders and international TV platforms), ordinary apps only as a fallback when no ranked service is installed. No installation, telemetry, reordering existing favorites, or re-seeding a deliberately empty dock. A single service is pinned once. Sources: [ICMR](https://www.icmr.ru/news/icmr-gfk-news-rost-podpisok-online-kinoteatry-2025/), [Nielsen](https://www.nielsen.com/news-center/2026/tv-viewing-cools-off-in-nielsens-august-gauge-reports-as-sports-take-a-breather-and-school-resumes/); curated mixed priority, not an asserted global rank.
- When cleanup access is verified, the manual list colors reflect available switches; a blocked recommendation is shown as locked, with the original evidence retained in the decision report and the specific block reason in details. Offline list is explicitly read-only. No package authorization is loosened.
- Protect native system viewers declaring TV-channel MIME types in addition to TV input services; missing role evidence fails closed. Native input help remains available if an OEM input is absent or fails. If the tuner is absent and the documented native Xiaomi TV viewer is installed, enabled, marked as a system app and launchable, offer its actual application shortcut without claiming a physical tuner or signal measurement.
- Explain that Android's HOME selection is not evidence that the remote Home button actually works. Encourage checking familiar apps, channels and HDMI before any cleanup. Show an actionable error if a saved app can no longer be started.
- Group multiple tuner services into one TV source row; retain distinct analogue/digital or undocumented routes inside the TV choice. Preserve every physical HDMI/AV socket.
- Apply RFTV screensaver visual dimming at 10% and 50% on every manufacturer/Android version, alongside the window-only brightness request. Never change global screen brightness; follow-TV and 100% do not dim.
- Start with all ten light and all ten dark bundled wallpapers in the carousel only on fresh preferences; persist defaults immediately and retain existing user selection on update.
- Keep ordinary local/USB-debug-enabled ADB as the first transport, present system settings and retry on failure; Wi-Fi pairing becomes a separate optional action, never an unsolicited code dialog. Do not treat USB-only physical access as a local transport.
- Physical Xiaomi 3796 playback, HOME and blocked package causes remain unverified. These changes do not guarantee that all OEM functions are exposed.

## 0.9.79 - built-in tuner source (versionCode 91)

- Add the built-in system hardware tuner where Android exposes a compatible viewer; retain HDMI/AV and exclude virtual CEC children. Improved HOME-choice guidance and remote confirmation navigation. Physical Xiaomi acceptance is still open.

## 0.9.78 - avoid re-decoding unchanged Home wallpaper (versionCode 90)

- When returning from the app catalog with Back, reuse the existing completed wallpaper bitmap only if the selected, requested, displayed and complete keys agree and the previous dimensions still match. No retained Home view tree, additional cache or preview masquerading as a completed photo.
- When the automatic theme changes while the catalog is open, load the newly selected photo normally. Two targeted official Android TV 720p tests passed, including repeated Back at all four scales: unchanged photo stays the identical bitmap with zero new requests; changed theme causes one fresh request. Physical speed improvement is not yet measured.

## 0.9.77 - clip shortcut rows below the fixed heading (versionCode 89)

- On the physical SaluteTV at 125%, scrolling to the last row of the new shortcut picker revealed an upper row drawing over the fixed heading. Clip the scroll viewport and use the compact heading; preserve the tested icon grid, navigation and selection behavior.
- Exercise remote-only vertical traversal to a lower/partial row, real icon/label visibility and clipping, then add and return to the exact Settings entry. No package classification or cleanup changes.

## 0.9.76 - smoother settings navigation and shortcut icons (versionCode 88)

- Show actual application icons and labels in the Add shortcuts picker. Adding from Settings keeps the picker open for further selections; Back restores the Applications entry. Adding directly from Home keeps its original shortcut workflow.
- Consume held Back repeats so one gesture cannot close multiple screens. Keep horizontal wallpaper navigation in its own light or dark row without jumping to the other theme.
- Change screensaver mode without leaving RFTV settings. Separate the optional Android system settings button and preserve the selected section, exact focus and scroll when rebuilding the detail.
- Add narrowly reviewed manual evidence for two Xiaomi MiTV-MSSP2 Android 9 firmware variants (PI.6305 and PI.5514), four separately observed packages each. No additional automatic permission or protection exception.
- Five targeted official Android TV API28 720p input/UI tests passed on the candidate across the applicable appearance scales. Physical acceptance remains separate.

## 0.9.75 - more robust TV recognition, Dock and recovery (versionCode 87)

- Keep ordinary and physical-input Dock shortcuts movable/removable/re-addable across all four appearance scales; ellipsize long labels and keep the tooltip inside the screen during rapid focus changes.
- Refine 29 explicitly observed Android device names in the imported reference catalogue without granting clearance from a marketing name alone. Add narrowly reviewed manual evidence for three TCL G08 profiles; exact automatic allowance and system protection gates are unchanged.
- Isolate unavailable or invalid catalogue assets, preserve independent fallback and prevent invalid metadata from contaminating accepted sources. Reconcile an already-restored RFTV-owned package only after verified identity, journal and state checks; no unnecessary second shell command.
- Preserve valid physical HDMI/AV inputs when one OEM entry fails; stop obsolete requests and keep focus. Never invent ports or bypass checks.
- Remove unused legacy ADB diagnostic code, retain required ADB transports and refresh technical and compatibility documentation. Product source passed Source/API28/API30/signed APK verification and 24/24 targeted official Android TV 7, 9 (720p), 14 emulator scenarios before the version bump. New release and physical acceptance remain separate; modern wireless pairing still requires a genuine supported device.

## 0.9.74 - clearer settings and universal weather setup (versionCode 86)

- Organize settings into five sections: appearance, screensaver and weather, applications and shortcuts, TV Manager, launcher and updates. Keep the existing visual style and remote-control navigation.
- Make the physical HDMI/AV shortcut movable alongside app shortcuts and restorable at its previous position; use small green/gray connection indicators instead of status text.
- Make cleanup access and recovery understandable without exposing debug reports. Keep scoped recovery first, explicit confirmation and protected package safeguards.
- Display standard Android firmware fields on non-StarOS televisions; preserve the vendor-specific display where applicable. Offer a direct ADB retry after a transient failure.
- On a fresh installation, let the user choose a weather city or skip; preserve existing configured cities and compatible legacy forecasts. Avoid weather requests until a city is available.
- Verified Source/API28/API30 checks for #317–#319, combined #321 and #322. Physical acceptance of this release remains pending. No new automatic cleanup authority or package-safety rules.

## 0.9.73 - simpler TV Manager and resilient Dock shortcuts (versionCode 85)

- Ordinary TV Manager shows only the information needed for safe decisions: automatic cleanup of verified packages, warned manual recommendations, locked protected packages and recovery. Technical diagnostics remain debug-only. Safety classification and operation gates are unchanged.
- Keep an empty Dock compact and centered with a `+` shortcut to add apps, and a removable physical-input shortcut by default. Restore the input shortcut from the add page or application settings. App selection adds a shortcut without launching the app.
- Isolate slow OEM HDMI/AV discovery from RAM and TV Manager processing. Cancel obsolete requests and guard focus restoration; no stale input dialog may displace a later screen.
- PR #312/#313/#315 Source/API28/API30 passed; additional official Android TV API28 720p Dock scenarios passed (four scales, missing favorite, unavailable inputs). Physical acceptance of this release remains pending. Older compatibility tests remain historical, not certification of every device.

## 0.9.72 - overnight performance, TV Manager and remote usability (versionCode 84)

- Keep live Dock, catalog, application-table and hidden-app focus across unchanged inventory and artwork-only updates. Load visible artwork and wallpaper thumbnails on demand, coalesce duplicate icon requests, abandon stale work when leaving a screen. Preserve intentional forced refreshes.
- Improve weather and first-run city handling: readable city and conditions, truthful cached/offline states, no late search dialogs, save the selected city while old forecasts are pending, separate OTA checks from weather. Keep native HOME consent user-controlled.
- TV Manager: clearer package purposes, decision reasons and verified report context; asynchronous inventory, diagnostics, journal, recovery and retry paths. Keep local protection, dependency, ADB, journal and firmware checks. Never grant automatic cleanup from a similar model alone.
- Refresh the embedded CleanYourTV reference catalogue from 562 to 565 primary profiles, 1992 to 1995 unique IDs. Scope reboot-confirmed evidence and explicit KEEP to applicable identities; exclude conditional/nonpersistent and unrelated alternate lists from standalone positive evidence.
- Improve compact (720p) layout, four appearance scales, wallpaper selection, long-press navigation, RAM status, and physical HDMI/AV source discovery. Verified official Android TV API24, API28 720p, API30 and API34 emulator scenarios. Physical device acceptance remains separate.
- Keep OTA restricted to the owned stable GitHub asset and verified redirects, size, digest, signing certificate, manifest and version. See [complete overnight sprint report](docs/NIGHT_SPRINT_20261228.md) for all verified changes and measurements.

## 0.9.71 - manual cleanup return and RAM label (versionCode 83)

- Return from package details to the previous list immediately, keeping the selected filter, scroll position and Info focus. The list remains read-only during a fresh scan. Switches, batch actions, recovery and report export are available only after the current scan confirms them.
- Fit the RAM tile label at all launcher scales with «Очистить». Keep the full accessible description «Очистить память».
- Cover offline first launch with an empty weather cache and failed providers. City dialog, Back, skip and HOME return to a usable launcher without an automatic ADB attempt.

## 0.9.70 - optional first launch and scoped recovery (versionCode 82)

- On a fresh install, show optional city selection, the native HOME picker and a finish/skip action. Resume interrupted setup; do not interrupt existing users or OTA updates, change HOME automatically, request privileged access or clean packages.
- Add separate «Отменить очистку RFTV» with authenticated RFTV-owned operation scope and revalidation. Preserve unrelated previously disabled packages and all original package, firmware, access and journal safety gates. Keep explicit broad restoration separate.
- Six focused JVM tests, Source/API28/API30 PR #223 CI 52117348539, merged main CI 52123595657 and catalogue 52123595602 passed. Physical first-run, OEM HOME selection and restoration remain pending; this is not universal device compatibility certification.

## 0.9.69 - RAM cleanup and lighter TV Manager (versionCode 81)

- RAM control now runs one explicit cached-process cleanup through verified local ADB, when authorized, instead of redrawing the control panel. Keep focus, show actual available-memory change, suppress repeated OK while busy and explain missing access. No recurring cleanup, force-stop or package changes; memory gain is not guaranteed.
- Decode manual package-list icons only when their rows become visible. Preserve full inventory, filters and all safety gates.
- Reduce catalogue processing overhead with precompiled version-label patterns and early unrelated identity rejection. All 12,074 held-out source-stage decisions and 554 exact automatic sets are identical before/after. Local warmed replay median 1859.97 to 1738.18 ms; exact-only many-device sweep 37.58 to 9.19 ms. These are JVM measurements, not physical TV speed.
- PRs #220 and #221 passed Source/API28/API30; combined-main CI 52104892853 and catalogue 52104892836 passed. Physical RAM effect and UI acceptance remain pending.

## 0.9.68 - physical signal inputs only (versionCode 80)

- Show only actual HDMI and AV passthrough inputs in the signal-source picker; exclude virtual tuner applications and logical HDMI-CEC children. Preserve disconnected hardware inputs, deduplicate by input ID and normalize reported connector labels.
- Keep existing resolved launch routing and avoid inventing port counts or numbers. Four focused JVM cases and PR #218 Android 9/11 checks passed; merged-main source, signed build and catalogue checks passed. Physical port enumeration and switching still need device acceptance.
- TV Manager, settings and package states are unchanged.

## 0.9.67 - unified Lucide icons (versionCode 79)

- Replace hand-drawn launcher controls, settings, Dock and information glyphs with 18 pinned Lucide vector icons. Installed application logos remain unchanged; no new runtime library or network dependency.
- Home weather now reflects the actual cached or refreshed WMO observation; forecast uses the same eight weather glyphs. Preserve existing layout, focus, tint and navigation at all four appearance scales.
- Bundle the complete upstream ISC/Feather MIT license, deterministic drawable generation and vector-rendering regression tests. PR #216 and merged-main Android 9/11, source, signed build and catalogue checks passed. Physical TV acceptance remains pending; TV Manager classification and package operations are unchanged.

## 0.9.66 - broader reviewed media evidence (versionCode 78)

- Review independent same-SDK evidence from additional public device reports, including the Android 9 aquaman Netflix report with before/after/reboot inventory; no broad import of unvalidated debloat lists.
- Extend the existing strict individual manual-warning route to two reviewed ordinary media clients: Google TV / Play Movies and YouTube Music TV. Require real local nonprivileged media-app metadata, exported launcher and existing role, UID, dependency, access and warning gates; no general Google exception or automatic authority.
- Held-out replay on 12,074 actual listed-package cases: 114 reviewed media source matches instead of 34 (+80, including five Android 9 cases); exact automatic sets unchanged. Source matches are not real-device switch counts.
- PRs #212 and #213 passed Source/API28/API30 and merged-main signed APK and catalogue checks. Dynamic filter membership and locked-switch regression coverage strengthened. Physical acceptance pending.

## 0.9.65 - independent evidence for standalone media preloads (versionCode 77)

- When ordinary model matching fails, consider reviewed standalone media preloads using three independent manufacturers, distinct primary firmware and inventory evidence on the same Android SDK, and at least one full-fingerprint reboot observation. Require local ordinary system-app installation, exported media launcher activity, application UID and absence of protected roles, conflicting sources or unsafe dependencies.
- Strictly individual manual warning; no new automatic-cleanup authority or dependency exception corroboration. Held-out catalogue replay: 34 additional source matches for reviewed media clients across 12,074 scenarios, not real-device switch counts. Default matrix and exact automatic sets unchanged.
- PR #210 and merged Source/API28/API30/signed main CI and catalogue validation passed. Version 0.9.65 was published and independently verified; physical acceptance remains pending.

## 0.9.64 - precise legacy SDK dependency evaluation (versionCode 76)

- Recognize two narrowly scoped optional SDK service contracts on the compatible-donor manual path: non-exported Google measurement JobService and the newer companion callback only when both the boot-framework class and declared permission are absent on pre-31 Android. Unknown roles, external/isolated components, protected permissions and newer or backported platform contracts remain blocked.
- Preserve source corroboration, strict exact-profile automatic cleanup, warning, rollback and protected UID/role/capability checks. No device or package allowlist.
- Add cross-brand recorded-identity regression coverage and positive/negative library-contract tests. PR #207 and merged Source/API28/API30/signed main CI and catalogue validation passed. Partial physical read-only acceptance of 0.9.64 confirmed the optional SDK contract correction without changing package state.

## 0.9.63 - conditional source evidence and reviewed Sony firmware (versionCode 75)

- Treat prerequisite-dependent and owner-choice package rows as device-footprint evidence, not independent positive disable or reboot observations. Preserve independently supported ordinary manual candidates and do not create a universal KEEP from a conditional row.
- Recognize two explicitly reviewed Sony KD-55XF7596 primary-unit Discover observations on the pinned catalogue; deduplicate the identical shared firmware with KD-55XF8096. No new automatic cleanup permission.
- Actual-catalogue replay: 12,074 source-stage scenarios; 15 conditional-only eligibility removals, no new eligibility, all 554 exact automatic sets unchanged. Source/API28/API30 and signed main CI, plus catalogue validation, passed for #204. Physical TV acceptance remains pending.

## 0.9.62 - resilient update lookup (versionCode 74)

- Recover from GitHub API DNS, connection and timeout failures through the official stable-release page and tag-pinned checksum/APK assets. Never substitute third-party mirrors or recover from invalid release metadata or certificate verification errors.
- Preserve the exact APK SHA-256, size, signer, package, version, SDK and ABI checks before installation; explain DNS/connectivity errors in Russian.
- 11 focused local tests and Source/API28/API30/signed main CI passed for #202. Actual fallback reachability and OTA installation on a physical TV remain to be verified. No TV Manager package decision policy changed.

## 0.9.61 - reviewed catalogue refresh and understandable recommendations (versionCode 73)

- Update CleanYourTV to source revision d91ee8b08864e39164218bc880ddebe323ac41c1: 562 primary reports and 1992 distinct package observations. Keep the primary model/firmware separate from alternate lists; correct metadata for 24 profiles compared with the raw automated import.
- Explain up to three comparable reports and the number of yellow switches actually available. These counts can overlap; they do not enable bulk cleanup. Add 42 reviewed Russian package-purpose descriptions without granting package permissions.
- Preserve the nine independently reviewed PB766 source observations. The new catalogue replay adds 62 eligible source-stage scenarios and 14 exact-source candidates; local safety checks, access, warning and rollback requirements remain independent.
- Add a real-catalogue recorded-identity regression matrix, and refresh the read-only physical acceptance checklist. No physical TV test or package changes are claimed for this version.

## 0.9.60 - recorded product and build evidence (versionCode 72)

- Preserve partial fingerprints from 12 primary source reports without inventing their missing suffixes. Use a matching current build only for strict individual manual review.
- Preserve 223 recorded Android product codes and compare the actual product, device and SDK, with confirmed source firmware or two other reboot-checked OEM anchors. Keep all existing automatic-profile requirements, local safeguards and warnings.
- Reuse model comparison facts within one read-only inventory scan; every operation still rechecks live metadata. In a cloud JVM benchmark, 860 decisions were identical and classifier-only time improved 3.8–8.8× across five synthetic inventories.
- Source, Android 9 and Android 11 CI passed for both changes. Source-level candidates are not guarantees of physical package eligibility.

## 0.9.59 - clearer TV Manager and scale-aware icons (versionCode 71)

- Distinguish no exact firmware profile, missing ADB access and no currently eligible actions; show all three package colors and a direct link to manual cleanup.
- Align available yellow counts and manual selection with the actual switch eligibility. Keep all existing classification, protection and rollback rules.
- Decode app icons at the current display size instead of reusing incorrect-sized rasters across launcher scales; avoid decoding obsolete queued requests and rebuilding rows when the active filter is selected again.
- Source and Android API 28/30 checks passed for both changes. Physical acceptance is still pending.

## 0.9.58 - independent firmware provenance (versionCode 70)

- Correct 181 source board fields and keep explicitly separate Android firmware lists from contaminating each other; compare semantic catalogue changes before refresh.
- Recognize independent reboot-checked alternate firmware reports for JVC LT-58N785, TCL 50P7K AS23 and Xiaomi MiTV-AYFR0 Android 11 build 1546. A total of 42 source-positive entries are candidates before runtime checks, not guaranteed actions.
- Require the recorded device and firmware identity, preserve local safety checks, and offer only individual manual warning for alternate firmware. Automatic cleanup still requires an exact trusted primary profile.
- Source and Android API 28/30 checks passed for the changes; physical eligibility remains device-specific.

## 0.9.57 - verified optional Android feature evidence (versionCode 69)

- Manual cleanup can recognize the original Android 9/11 print spooler across manufacturers only when printing is not supported, no print service or configuration exists, the stock package contract and runtime checks agree, and independent reports on the same Android version confirm disabling after reboot.
- The new evidence never enables automatic cleanup and does not override protected roles, identity, UID or dependency restrictions. Unknown facts remain locked. No broad frequency-based allowlist.
- Automated API 28/30 checks passed for the policy; actual device eligibility still needs physical acceptance.

## 0.9.56 - source-backed model and firmware recognition (versionCode 68)

- Recognize recorded Android model strings independently of retail model names, requiring an unambiguous exact fingerprint, actual device properties and verified owner evidence. Refuse ambiguous shared firmware and require real board codes, not prose.
- Correct 56 source device-code fields, keep ambiguous or missing data unset, and prevent alternate units from contaminating the primary device record.
- Distinguish conditional keep advice from unconditional contraindications. Preserve owner-choice and dependent batches for manual review only. The same runtime role, UID, dependency, access and rollback protections still apply.
- Verified source-derived test fixtures now recognize specific Philips, TCL and Next exact builds and additional compatible Grundig/Master-G evidence. These tests are not physical TV clearance or a universal package count.

## 0.9.55 - TV Manager recommendations on compatible TVs (versionCode 67)

- Manual cleanup can now show a yellow recommendation even when few installed apps match a known TV. The new check uses a confirmed disable after reboot on the same Android version and either matching product details or a matching maker with two other manufacturer apps.
- Each new recommendation requires local safety checks, verified ADB access and an individual warning before disabling. Automatic cleanup still requires an exact verified model and firmware profile.
- The offline report records which compatibility check matched. Connecting ADB affects the controls and leaves the recommendation color unchanged.

## 0.9.54 - authenticated settings recovery (versionCode 66)

- Recover previously enabled packages from RFTV's authenticated, positively verified disable history even if catalogue evidence changes, only through the confirmed Settings recovery plan on the same firmware and installed package identity.
- Keep red manual switches locked, live role/UID and access safeguards intact; never use the recovery exception for a new disable or unrelated disabled package.
- Separate counts of owned restores and other eligible enables in the confirmation.

## 0.9.53 - TV Manager runtime roles and conflicting owner evidence (versionCode 65)

- Classify component-inert game-controller stubs from current local roles and manifest evidence, with compatible owner reports and individual manual warning only. Actual remote/input services stay protected.
- Distinguish newly installed active entries from re-enabled, reinstalled or untested reports; late installation is manual-only evidence.
- Preserve inspected KEEP blocks and distinguish owner preference. Real Xiaomi/Redmi MOOQ-family reports disagree on the quick-settings package, so the positive list alone is not sufficient.
- A changed previously reviewed local contract cannot fall back to weaker heuristics.


## 0.9.52 - TV Manager evidence and exact firmware (versionCode 64)

- Preserve complete primary Android firmware identity (139 profiles, including 93 recorded fingerprints); match both build ID and incremental, and the full fingerprint when available.
- Recognize explicitly recorded Android model, manufacturer and device values for compatible owner-list review. Preserve applied primary-list observations without treating conditional display-only variants as general evidence.
- Add local package-decision explanations and opt-in JSONL diagnostics; no automatic upload or state change.
- Retain protection, access, dependency, conflict and rollback checks. An exact owner profile alone is not permission to disable a package. No universal guarantee of a particular package count.

## 0.9.51 - package footprint matching (versionCode 63)

- Rank nearby models using actual OEM package overlap across multiple vendor namespaces, rather than a single dominant namespace or model name.
- Include compatible owner lists with incomplete model metadata for manual review only. Common Android, chipset and streaming apps do not establish device similarity.
- Keep explicit high-risk, related KEEP, hardware roles, UID, dependency and operation safeguards; an unrelated OEM KEEP is not a manual veto but still prevents automatic cleanup.
- Add regression tests for mixed vendor namespaces, incomplete metadata, generic matches and conflicting evidence.

## 0.9.50 - universal TV Manager evidence and ADB (versionCode 62)

- Recognize owner-tested active debloat lists as manual evidence even without a reboot phrase. Keep alternate list safety notes.
- Exact validated firmware profiles support automatic cleanup only after strict local checks and user confirmation.
- Preserve evidence color separately from operation access, installed state, and pending local checks.
- Android 11 OEM legacy local ADB transport supported alongside Wi-Fi pairing. Add Android 11 CI.


## 0.9.49 - firmware-specific donor records (versionCode 61)

- Preserve two documented Android 11 Xiaomi MiTV-MOOQ1 owner observations missing from the primary Android 10 list.
- Match model IDs inside marketing names and device codenames.
- Exact upstream owner reports stay manual when no independently validated RFTV profile exists.
- Keep hard protections, dependency and access checks unchanged. Add synthetic build 9406 regression tests.


## 0.9.48 — scale and focus polish (versionCode 60)

- Settings sidebar chrome is width-capped at 125%, while text retains the requested scale.
- Full-width navigation and settings cards keep stable geometry and use a focus outline, preventing clipping at 50% and 75%.
- Short automatic-theme label and clearer incomplete safety-check note. Package classification and permissions are unchanged.
- Regression tests cover all four scales, sidebar width and TV Manager focus bounds.

## 0.9.47 — кандидат (versionCode 59)

- Цвет проверенного пакета не зависит от подключения ADB; переключатели и операции всё так же заблокированы без подтверждённого доступа. Сохраняется выбранный фильтр при переподключении. Однократное восстановление ранее разрешённого подключения при входе в менеджер.

## 0.9.46 — кандидат (versionCode 58)

- Заставка больше не анимирует почти неподвижные часы целую минуту при запуске; сдвиг раз в 15 минут сохраняется коротким переходом. Улучшена читаемость Dock и светлого пункта управления поверх фотографии.

- Обои проверяют размеры до декодирования; ограничены размеры bitmap для низкой памяти, обычные встроенные фото сохраняют прежнее качество.
- Кеш значков освобождает ссылки при нехватке памяти, а настройки не перерисовывают неизменившиеся строки; часы не обновляют одинаковый текст.

## 0.9.45 — кандидат (versionCode 57)

- Для обычной системной возможности одного совместимого донорского отчёта достаточно при проверенной обязательной роли; связь с реальным ТВ-входом и низкоуровневые разрешения остаются защищёнными.

## 0.9.44 — кандидат (versionCode 56)

- Жёлтые пакеты определяются с учётом близости моделей и совпадения установленных пакетов; обычные зависимости допускают индивидуальное ручное предупреждение, проверенный точный профиль остаётся обязательным для зелёной автоматической очистки.

## 0.9.43 — кандидат (versionCode 55)

- Добавлена строгая версионированная запись проверенной необязательной зависимости Survey/StarLiveTv на конкретной платформе SaluteTV Android 9. Применяется только к ручному жёлтому предупреждению, если точные APK, разрешения, компоненты, потребители и доноры подтверждены заново; автоматическое и массовое отключение исключено. Защита системных компонентов не меняется.

## 0.9.42 — кандидат (versionCode 54)

- Светлые диалоги RFTV используют светлую тему Android, контрастные надписи и фон; тёмная тема и действия диалогов сохранены.
- Для текстовых светлых панелей и настроек повышена читаемость на контрастных фото без изменения главного экрана и Dock.
- Масштаб 50/75/100/125%; прежние 90–110% переходят на ближайшие 100%, ширина Dock учитывает доступное место. Интервал смены помещён перед двумя каруселями; фото и галочка ограничены скруглённой рамкой. Виджеты погоды и настроек имеют одинаковую читаемую заливку на разных фото.
- Локально: 32/32 JVM tests и aapt2 resource compile/link. Все 20 фото проверены численно; полная Android CI и физическая приёмка ещё не выполнены.

## 0.9.41 — кандидат (versionCode 53)

- Раздел «Заставка и погода»: настройки заставки и города доступны без прокрутки каруселей обоев. Понятные подписи для системной заставки и RFTV, его таймера и яркости.
- Выбор лаунчера первым пунктом «Система», список доступных лаунчеров ниже; без автоматической смены HOME.
- Более понятные действия Dock; сохранены существующие разделы TV Manager, возвраты и настройки. JVM 15/15; Android CI и приёмка на ТВ ещё не выполнены.

## 0.9.37 — локальная подготовка, не опубликовано

- TV Manager: отсечение содержимого прокрутки границами панели, независимый маркер выбранного фильтра, начальный фокус после автоанализа, количество действительно доступных жёлтых пакетов и видимое объяснение ограничений. Защитные проверки не ослаблены.
- Информация о ТВ: отдельная версия OEM StarOS при доступности свойства, сборка Android отдельно, без повторов модели.
- HOME: известная пустая системная активность StarOS отсекается; честное объяснение и системные маршруты без автоматической смены HOME.
- Интерфейс: компактный Пункт управления и надписи погоды/курсов, реальные переносы в списке HOME-приложений, улучшенные Info и предупреждения, возврат к журналу.
- JVM-проверки локально 12/12; полноценная Android-сборка и API28 тестирование ожидают среду CI.

## [0.9.36] — candidate, versionCode 48 (not released)

- Review optional Sber content apps against two primary reboot-checked CleanYourTV configurations. The pin to the reviewed upstream revision is mandatory for the package-level exception; re-enabled/session-installed and commented entries do not qualify. Local hard protection, dynamic roles and dependency checks remain authoritative.
- Manual Yellow filter offers an explicitly selected, initially unchecked batch. Preview again, warn separately, revalidate color before each command, save snapshots, read back and reverse prior changes on failure. Automatic cleanup remains exact GREEN only.
- Compact one-screen TV overview, all RED statuses visibly red, separate focusable switch and info control, manager journal entry and clear bundled database update explanation.
- Try native HOME/default-app settings, otherwise explain firmware limitation and expose the existing HOME app's system settings without changing defaults.
- Request RFTV screensaver window brightness after entry and restore the original value at exit. Sber Android 9–10 adds a visible pixel-dimming fallback at 10% and 50%; this is not measured hardware backlight control and no global setting is written.
- Candidate only: targeted JVM policy tests passed locally (50); full Android/CI and physical acceptance remain required.

## [0.9.33] — candidate, versionCode 45

- Fix the Android 9 legacy ADB public-key terminator and distinguish pending consent from shell checks.
- Evaluate corroborated donor records across manufacturers and keep local safety checks.
- Show package counts on TV data. Manager settings exposes access and a safe batch restore preview.

## [0.9.32] — candidate, versionCode 44

- Tighter TV Manager layouts, separate access feedback and a compact package info button. Focus stays on the actionable control.
- Separately report ADB authorization, UID and command checks. Try only addresses assigned to the TV after a transport failure.
- Protect the Android captive portal sign-in component.

## [0.9.31] — stable, versionCode 43

- TV Manager shows connection progress, firmware errors and an Android settings handoff on the focused access control.
- Package rows retain locked applications and show their state and a separate Info button. Back restores manual filters and focus.
- Preinstallation alone neither authorizes nor blocks a package. Critical roles and shared UIDs remain protected. Automatic cleanup requires an exact profile. Manual cleanup may propose corroborated YELLOW observations only after local checks and an explicit warning.
- Wi-Fi and GPS hardware are optional for Android TV.

## [0.9.30] — published, physical acceptance pending

- Dock: measured text height, safe viewport margins, scrollable modal and focus outline without scaled/clipped buttons.
- Wallpaper settings: checkmarked day/night carousel memberships; OK toggles membership (never the active index directly); at least one photo, multiple photos rotate; existing explicit collections preserved.
- TV Manager: Android 7–10 local ADB checks only addresses assigned to the TV, permits time for RSA authorization, reports distinguishable connection errors and actual verified port/UID. No remote-host discovery or relaxed package protections.
- TV Manager: wrong-type operation preferences fail closed rather than escaping the worker; package read failures show a diagnostic instead of jumping Back, export handlers are guarded, package list icons decode at row size. An API28 test reproduced a pre-existing launcher crash in TV data → Installed packages: the same list was attached to two parents. Removed the redundant ScrollView; physical retest still required.
- Regression tests cover Dock action visibility, carousel membership, all four manager sections and nested read-only paths, and corrupt operation storage. CI and signed release are required before publication.

## [0.9.29] — 2026-12-23 — stable Release

- Dock: long-press OK/ENTER opens a modal inside the Home window; preserves DPAD focus and restores the original tile on dismissal.
- Theme: automatic day/night updates the actual focused views, Control Center and Dock outlines without replacing focus or restarting Home.
- Wallpapers: bounded retry after temporary failure (30 s / 2 min / 5 min); temporary fallback does not overwrite the selected preference.
- Screensaver: common local-only wallpaper loader for manual Activity and DreamService, selected bundled asset when cache is absent; wallpaper loading no longer waits for online dashboard, lifecycle generation guards prevent stale results.
- TV Manager: exactly four destinations; package disable in either mode requires a verified exact firmware profile. Imported CleanYourTV observations are reference-only. Removed unused design tokens and helpers.
- OTA: independent verification of actual APK identity and digest, recheck before installation and after unknown-source permission resume; permanent signing certificate unchanged.
- Package: `com.rftv.launcher`, versionName `0.9.29`, versionCode `41`, minSdk 24, targetSdk 28; verification and publication via existing CI/Publisher.
- Stable [Release](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.29) is published from `952dbc85e8ead15085f182af6cc7b2c8e91442e9` · 12,297,334 bytes · SHA-256 `a2166cdd8b30540180ed1955b6beaf013dab5d7240b061961a3dfe1b18f2f0a1` · permanent signer unchanged. [Main CI](https://github.com/gonscharovd/rftv-launcher/actions/runs/51256957985) and [Publisher](https://github.com/gonscharovd/rftv-launcher/actions/runs/51257623685) succeeded; published bytes, ZIP integrity, ABI independence and embedded certificate checked independently. Physical acceptance remains pending.

## [0.9.28] — 2026-12-22 — stable Release

- TV Manager: snapshot и журнал операций защищены HMAC-SHA256 с неэкспортируемым ключом Android Keystore.
- TV Manager: новые операции блокируются при нарушении целостности хранилища; для старых snapshot предусмотрен ограниченный restore-only сценарий с проверкой fingerprint и доказательств операции.
- TV Manager: перед восстановлением сверяется идентичность пакета (firstInstallTime и SHA-256 сертификата подписи); переустановка или смена signer блокирует восстановление.
- Если пакет уже находится в исходном состоянии, snapshot можно безопасно закрыть без ADB-команды.
- Package: `com.rftv.launcher`, versionName `0.9.28`, versionCode `40`.
- Stable Release: [v0.9.28](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.28), published 2026-12-22; four assets, draft=false, prerelease=false.
- Signed APK: 12,292,610 bytes; SHA-256 `997295de4d7c9921566b0a342449da0b183844e8bf9d61e6fad1ae4847514f58`; permanent Release signing certificate retained and verified by CI.
- Main Android CI [51001848849](https://github.com/gonscharovd/rftv-launcher/actions/runs/51001848849) — SUCCESS; Stable Release Publisher [51002412209](https://github.com/gonscharovd/rftv-launcher/actions/runs/51002412209) — SUCCESS.
- Физическая приёмка на Android TV не подтверждена.


## [0.9.27] — 2026-12-21 — stable Release

- Control Center: обновление показателя RAM больше не запускает принудительный GC/finalization; после обновления плитки фокус возвращается на RAM, а не перескакивает на Wi-Fi.
- Заставка: обычная кнопка пульта (DPAD, OK/Enter, Back/Home и другие клавиши) закрывает ручную и системную заставку. Клавиши громкости закрывают заставку и передаются Android; Power/Sleep/Wakeup остаются системными.
- TV Manager: ручное отключение LOW-confidence и неизвестных пакетов заблокировано даже после предупреждения. Недостаток данных не заменяется подтверждением владельца.
- TV Manager: проверка snapshot/journal обязательна перед ручным и автоматическим отключением, одиночным восстановлением и восстановлением всех пакетов. При нарушении целостности интерфейс показывает явную блокировку, а не ложный статус RED или пустой список кандидатов.
- Сохранены package `com.rftv.launcher`, существующие ключи SharedPreferences, minSdk `24`, targetSdk `28`, compileSdk `35`, ABI и OTA-контракт. Постоянный Release signing key не менялся.
- Package: `com.rftv.launcher`, versionName `0.9.27`, versionCode `39`.
- Stable Release: [v0.9.27](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.27), published 2026-12-21; four assets, draft=false, prerelease=false.
- Signed APK: 12,310,554 bytes; SHA-256 `51cb5e43e23bf9e50367598e50f14520f021973efc9c6ccad3f14d7b1a1d613f`; permanent certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`.

## [0.9.26] — 2026-12-21 — stable Release

- В настройках «Внешний вид» убраны отдельные кнопки включения дневной и ночной карусели и подписи «Выбрать обои».
- Светлые и тёмные обои представлены двумя отдельными горизонтальными рядами миниатюр. Текущие обои отмечены круглым radio-индикатором прямо на превью; выбор выполняется нажатием на саму миниатюру.
- Сохранены существующие ключи настроек, выбранные индексы обоев, расписание/интервал и ранее сохранённое состояние карусели.
- Package: `com.rftv.launcher`, versionName `0.9.26`, versionCode `38`.
- TV Manager: в ручной очистке усилена индикация фокуса на названии пакета и переключателе; список переведён в общий вертикальный скролл панели вместо вложенной области фиксированной высоты. Заголовок ручной очистки убран из верхней шапки. Экран «Данные по ТВ» переведён в увеличенную полноэкранную компоновку для предотвращения тесного размещения карточек.

- Stable Release: [v0.9.26](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.26), package `com.rftv.launcher`, versionCode `38`, minSdk `24`, targetSdk `28`, compileSdk `35`; ABI-independent.
- APK size `12,309,222` bytes; SHA-256 `fcb27900de6ad432227d95275e65e3aea503d83d94048830f077c743830ff120`.
- Permanent certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` unchanged; APK Signature Scheme v2 verified; no native libraries.
- PR CI `50824578597`, Main CI `50831327975` and Publisher `50831951284` — SUCCESS; all four stable Release assets verified and published (`draft=false`, `prerelease=false`).


## [0.9.25] — 2026-12-21 — stable Release

- Control Center: смена темы больше не захватывает старые обои в стеклянный blur; после загрузки новой фотографии фон обновляется, фокус остаётся на выборе темы.
- Источник сигнала открывает компактный список доступных TV Input источников; обновлена пиктограмма. Текст «Настройки ТВ» не обрезается.
- Исправлены контраст выбранного пункта боковой навигации светлой темы и DPAD-переходы по разделам «Внешний вид» и «Система».
- Убраны дублирующие заголовки и видимые кнопки Back/Close во вторичных панелях; аппаратная кнопка Back сохранена. Фокус в списке приложений больше не перекрывает кнопку настроек.
- Заставка: скорректирована высота новостных строк с учётом внутренних отступов карточки.
- TV Manager сокращён до трёх разделов: автоматическая очистка (только предпросмотр кандидатов), ручная очистка (иконки, светофор, статус и сортировка GREEN → YELLOW → RED), данные по ТВ (характеристики, ADB, безопасное восстановление snapshots RFTV).
- Ручной жёлтый статус различает наблюдения на других конфигурациях и отсутствие точного подтверждения. Массовое восстановление требует проверенного журнала и shell-доступа; исходно отключённые пользователем пакеты не затрагиваются.
- Stable Release: [v0.9.25](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.25), package `com.rftv.launcher`, versionCode `37`, minSdk `24`, targetSdk `28`, compileSdk `35`; ABI-independent.
- APK size `12,310,842` bytes; SHA-256 `ea3fddcb121b234607183ae5e019083406f9686fef5443c565fdbdc09f517f0c`.
- Permanent certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` unchanged; APK Signature Scheme v2 verified; no native libraries. All 20 bundled wallpaper photographs validated.
- Main CI `50798229495` and Publisher `50798668334` — SUCCESS; four stable Release assets verified and published (`draft=false`, `prerelease=false`).
- Physical Sber/StarOS UI and DPAD acceptance remains pending owner OTA installation and feedback.

## [0.9.24] — 2026-12-21 — stable Release

- PR #117 merged (squash): встроенный LocalAdbShellBridge на чистом Kotlin/JVM, без native `.so`; Android 11+ Wireless debugging pairing с повторным подключением по сохранённой identity; Android 7–10 — OEM-зависимый loopback `127.0.0.1:5555`.
- UID ADB bridge проверяется фактической командой `id -u`; принимаются только наблюдённые UID 0/2000. Root не запрашивается и не включается.
- TV Manager: полный reference catalogue CleanYourTV объединён с двумя curated Sber profiles; donor data остаётся справочной и не повышает пакет до GREEN. Добавлены package index и кэширование dynamic protection snapshot на один scan.
- Wallpaper URLs вынесены из MainActivity в WallpaperCatalog; CI упаковывает 20 фото один раз, затем валидирует локальные assets через Pillow.
- Stable Release: [v0.9.24](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.24), package `com.rftv.launcher`, versionCode `36`, minSdk `24`, targetSdk `28`, compileSdk `35`; ABI-independent.
- APK size `12,311,034` bytes; SHA-256 `9592b4be3872b1853c7b003b975c18a21cdae966697dcffe45636f191b19a0d5`; permanent certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`.
- Main CI `50785581553` и Publisher `50786102811` — SUCCESS; APK v2 signature, package/version/SDK, ABI, SHA-256 и Release asset size проверены. Четыре Release assets опубликованы (`draft=false`, `prerelease=false`).
- Физическая приёмка на Sber TV ожидает OTA-установку владельцем. Android 11+ pairing не проверен на физическом устройстве.

## [0.9.23] — 2026-12-21 — stable Release

- Новый раздел «Система»: ручной поиск города, разовое определение местоположения с runtime permission и список доступных HOME-приложений со штатным переходом в настройки выбора лаунчера.
- Погодный кэш изолирован по координатам; прежний snapshot не отображается для другого города. Существующий snapshot key и cache namespace сохранены.
- Заставка: шесть новостей равномерно занимают высоту блока; устаревшие курсы валют явно маркируются и кэш без собственного timestamp считается stale.
- TV Manager: повреждённый журнал/snapshot не превращается в пустую историю; неизвестная целостность и ошибки PackageManager блокируют опасные операции и отображаются в UI.
- Stable Release: [v0.9.23](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.23), package `com.rftv.launcher`, versionCode `35`, ABI-independent.
- APK size `8,043,559` bytes; SHA-256 `08c7051c10afa4503bc2b88a24b7965fc498c306faa8b325d5634185ac65c77d`; permanent certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`.
- Main CI `50748021942` and Publisher `50748381405` succeeded; four Release assets verified against the signed build. Physical Sber TV acceptance awaits owner OTA testing.

## [0.9.22] — 2026-12-21 — stable Release

- PR #113/#114 merged; stable Release [v0.9.22](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.22), versionCode `34`, четыре assets, `draft=false`, `prerelease=false`.
- APK: 8,029,419 bytes; SHA-256 `6c5ad1ddad03fec2567d0aeca1db2e75ac4053513c37e6c197d7c81487193201`; permanent certificate unchanged.
- Единая визуальная логика светлой/тёмной темы и фокуса; заставка объединяет российскую и мировую ленты в один блок «Новости» из шести заголовков, дата под часами убрана, курсы валют центрированы.
- Физическая проверка на Sber TV ожидает OTA-установку владельцем.


## [0.9.21] — 2026-12-21 — stable Release

- Stable versionName `0.9.21`, versionCode `33`; PR CI `50733529978`, Main CI `50733902817`, Publisher `50734264466` — SUCCESS.
- Stable Release [v0.9.21](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.21), package `com.rftv.launcher`, minSdk `24`, targetSdk `28`, compileSdk `35`; ABI-independent.
- APK: 8,029,535 bytes; SHA-256 `14e28e73479443d17bdc46c63b76b8d3b64a3127a918003c68e3556b2d4ae310`; APK Signature Scheme v2 verified.
- Permanent certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` unchanged; four Release assets published (`draft=false`, `prerelease=false`).
- Physical installation/acceptance of v0.9.21 on Sber remains pending owner OTA installation and feedback.
- Dock long-press: переместить → убрать из избранного → настройки приложения.
- All Apps long-press: добавить/убрать избранное → скрыть → настройки приложения.
- Settings → Applications: отдельная таблица установленных приложений с иконкой, датой установки, размером APK/split APK и шестерёнкой системных настроек; Hidden Apps — только иконки, восстановление через long-press.
- Убраны дублирующие заголовок/плашка в Appearance, Applications и Settings → TV Manager; «О системе» переименован в «О лаунчере». Внутренняя реализация TV Manager не меняется.
- Исправлена прокрутка правой области Settings вслед за DPAD-фокусом.
- Общий коэффициент прозрачности стеклянных поверхностей усилен в обеих темах; заставка стала прозрачнее.
- Курсы валют: официальный CBR XML primary, JSON mirror fallback; XML parser учитывает Nominal. News pipeline и карточки увеличены до семи заголовков.
- PR #111; CI pending. No stable APK published for this candidate.

## [0.9.20] — 2026-12-21 — stable Release

- Исправлены lifecycle/OTA/TV Manager issues из PR #110; versionName `0.9.20`, versionCode `32`.
- PR CI `50704292686`, Main CI `50704930652`, Publisher `50705298768` — SUCCESS.
- Stable Release [v0.9.20](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.20), package `com.rftv.launcher`, minSdk `24`, targetSdk `28`, compileSdk `35`; ABI-independent.
- APK: 8,023,731 bytes; SHA-256 `56dd4e8c571517090d4f63ca37a1f2a84ae569255dfc709e637539246819d0dc`.
- Permanent certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` unchanged; four Release assets published.
- Owner confirms v0.9.20 installation; full physical UI/DPAD/screensaver acceptance remains pending.


- Исправлена гонка загрузки обоев в ScreensaverActivity: запуск загрузки выполняется после перехода Activity в active/resumed state.
- Системные клавиши громкости и питания передаются Android в обоих screensaver wrappers; Back/Home остаются единственными клавишами закрытия заставки.
- DreamService выравнивает обновление часов по границе минуты.
- Настройки пересоздают оболочку только при изменении глобального масштаба; боковые заголовки корректно обновляют цвета при смене темы.
- OTA: запись APK в PackageInstaller выполняется в фоне, progress callback ограничен по частоте, lifecycle callback защищены.
- RSS: отдельный таймаут для каждого источника, заголовки Google News нормализуются отдельно; внутренние дефисы остальных лент сохраняются.
- TV Manager: Binder ambiguity вызывает немедленную проверку и откат, dynamic HOME/Settings/IME/TV input protection вычисляется заново, инвентаризация/снимки не читаются на UI thread; отмена Switch confirmation сохраняет текущий список и скролл.
- Убраны аллокации Paint/Path/RectF из draw callbacks; blur использует in-place буфер, сохраняя копирующий API для тестов.
- Удалены подтверждённые неиспользуемые wallpaper quick settings и Home hero backdrop references.
- PR #110 CI `50681900187` на итоговом head: Unit Tests, Android Lint, Debug build/metadata и 20 wallpaper checks — SUCCESS; Signed Release verification skipped for PR.

## [0.9.19] — 2026-12-20 — stable Release

- Удалён неиспользуемый legacy wallpaper scene pipeline; 20 фотообоев, кэш и legal notices сохранены.
- Удалены подтверждённые мёртвые дизайн-токены и дублирующее описание погоды.
- OTA network tasks используют cancellable Futures; PackageManager inventory/detail queries TV Manager вынесены с UI thread.
- Manual ScreensaverActivity и Android DreamService используют общий ScreensaverDashboardView.
- Appearance refresh сохраняет стеклянную оболочку при обычном изменении chips.
- PR #109 merged; PR CI `50663799179`, Main CI `50675561552`, Publisher `50675854459` — SUCCESS.
- Stable Release [v0.9.19](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.19), versionCode `31`, package `com.rftv.launcher`, minSdk `24`, targetSdk `28`, compileSdk `35`.
- APK: 8,020,143 bytes; SHA-256 `128ae71d2f3d5e4c628244d4850e6ada1a2eba419e5e28547658b4408232746c`; APK Signature Scheme v2; ABI-independent.
- Permanent certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` unchanged.
- Physical Sber acceptance remains pending owner OTA installation and feedback.

## [0.9.18] — 2026-12-20

### Исправлено
- Уплотнён Dock: уменьшена ширина плиток, убраны лишние промежутки; крайняя правая плитка больше не переводит фокус на кнопку настроек.
- В All Apps убраны команды перемещения избранного приложения влево/вправо; изменение порядка остаётся доступно из Dock.
- Стеклянные поверхности стали заметно прозрачнее. В настройках фокус отображается контуром без белой заливки; выбранный раздел отделён от фокуса.
- Исправлена прокрутка Settings: вертикальный DPAD прокручивает правую область к выбранному элементу; переходы между sidebar и содержимым сохраняют ожидаемую логику.
- В разделе «О системе» убраны дублирующие подписи.
- Back возвращает на предыдущий уровень меню, Home возвращает на главный экран.
- Заставка закрывается только Back/Home; удалена нижняя подсказка о любой кнопке.
- На заставке часы уменьшены, рядом отображается календарь текущего месяца с выделением сегодняшней даты.
- Погода занимает компактный многострочный блок без обрезания текста; курсы валют используют JSON-источник с XML fallback.
- Новостные карточки стали компактнее и показывают только целые заголовки; добавлены дополнительные RSS-источники для России и мира, дедупликация и обновление при открытии/каждые 15 минут.

### Технически
- Сохранены 15-минутный кэш, last-good-value fallback, ограничение размера сетевого ответа и отмена прерванных запросов.
- Обновлены JVM tests для дизайна, Dock, валют и объединения новостных лент.
- Код анализа пакетов и операций TV Manager, постоянный OTA signing key, minSdk/targetSdk и пользовательские данные не менялись; для вложенных экранов TV Manager унифицирована только навигация Back.

### Stable Release
- [Stable Release v0.9.18](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.18), versionCode 30; `draft=false`, `prerelease=false`. PR #106 merged.
- PR CI `50648133591`, Main CI `50648490044` and Publisher `50648796080` succeeded. Publisher verified the four Release assets against the signed CI artifact before publishing.
- APK: `com.rftv.launcher`, versionName `0.9.18`, versionCode `30`, minSdk `24`, targetSdk `28`, compileSdk `35`; ABI-independent (no native libraries), APK Signature Scheme v2; 9,722,591 bytes.
- APK SHA-256: `26658dc41f4589bbe15f669438cf5a59d1028c3264f3b721a49a312a57227f35`.
- Permanent signing certificate SHA-256: `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` (unchanged).
- Physical Sber acceptance remains pending owner OTA installation and feedback.



## 0.9.17 (2026-12-20) — stable Release

- [Stable Release v0.9.17](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.17), versionCode 29; `draft=false`, `prerelease=false`.
- Dock spacing reduced by half and redundant backdrop tint/fill removed so the single Dock glass material matches Home weather/settings opacity.
- All Apps is a 52%-width four-column maximum panel; Hidden Apps is an icon-only restore grid. Long-press menus in Dock/catalog open Android app details for OS-managed uninstall/cache/storage actions.
- Control Center Input Source and Launcher Settings positions swapped.
- Settings sidebar uses larger vector icons and navigation targets; removed close X, duplicate Appearance heading and bottom OK/Back hint. Applications has only All Apps/Hidden Apps. About is direct and checks stable OTA on entry. Right-pane DPAD traversal is deterministic.
- Added System/RFTV screensaver source mode and RFTV brightness choices (TV default/10/50/100%) for Activity and DreamService. Protected Android Dream/OEM settings still require manual user selection where firmware does not expose the control.
- Added JVM tests for focus geometry, screensaver mode/brightness and release version comparison.
- PR CI `50639438492`, Main CI `50639661204` and Publisher `50639964779` succeeded. Main CI verified Unit Tests, Android Lint, Debug metadata, 20 wallpapers and signed Release APK.
- APK: `com.rftv.launcher`, versionName `0.9.17`, versionCode `29`, minSdk `24`, targetSdk `28`, compileSdk `35`; ABI-independent (no native libraries), APK Signature Scheme v2; 9,714,659 bytes.
- APK SHA-256: `79c6414701228997789cb4272bfe3d7091da15c6dfb01620f8a53da0f2243028`.
- Permanent signing certificate SHA-256: `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` (unchanged).
- Publisher verified the Release APK asset digest and size against the signed CI artifact and published all four assets.
- No new permissions, dependencies, SDK/ABI/native libraries, signing configuration, TV Manager operations or user-data changes. Physical Sber acceptance remains pending.


## 0.9.16 (2026-12-20) — stable Release
- [Stable Release v0.9.16](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.16), versionCode 28; `draft=false`, `prerelease=false`.
- Fixed a confirmed ScreensaverActivity pending-Bitmap ownership race during pause/destroy. Pending wallpaper results are tracked until UI delivery or lifecycle drain; stale requests are invalidated with RequestGeneration.
- Added one concurrent JVM regression test for delivery-versus-teardown ownership.
- APK: `com.rftv.launcher`, versionName `0.9.16`, versionCode `28`, minSdk `24`, targetSdk `28`, compileSdk `35`; ABI-independent (no native libraries), APK Signature Scheme v2; 9,707,027 bytes.
- APK SHA-256: `0768194402b15fbaa7ded0794887fe596f6b781a9c0b788644c83b77d8feb87b`.
- Permanent signing certificate SHA-256: `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` (matches the established permanent Release signing certificate).
- PR CI `50633339515`, Main CI `50633588403` and Publisher `50633893637` succeeded. Publisher verified the Release APK asset digest and size against the signed CI artifact and published all four assets.
- No UI, navigation, wallpaper selection/content, screensaver concept, OTA contract, dependencies, SDK levels or signing configuration changed. Physical Sber acceptance remains pending.


## 0.9.15 (2026-12-20) — stable Release

- [Stable Release v0.9.15](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.15), versionCode 27; `draft=false`, `prerelease=false`.
- PR #85 merged; Main CI `50606242888`, post-doc Main CI `50606948735` and Publisher `50607167693` succeeded. Docs PR #86 also merged after CI success.
- APK: `com.rftv.launcher`, versionName `0.9.15`, versionCode `27`, 9,695,883 bytes; no native libraries (ABI-independent).
- APK SHA-256: `d19ea3ab517f875ccfb8081d713943ac2a53310dcf571c94e1367f9387e4eac6`; permanent signing certificate matched; v2 signature valid.
- Home weather uses the same light typeface as the clock with a restrained shadow and bounded width. The global scale control is the first Appearance setting. Control Center adds a TV Input Framework source picker that lists only inputs with a resolvable handler.
- Physical Sber/StarOS acceptance is pending owner OTA installation and feedback.

## 0.9.14 (2026-12-20) — stable Release

- Unified light/dark glass surfaces, aligned common widget geometry, corrected stale Dock wallpaper backdrop, and added persisted global scale 90–110%.
- Physical acceptance pending.

## 0.9.13 (2026-12-20) — stable Release

- Refined Home/Dock/Control Center/Settings layout, focus treatment and screensaver settings placement.

## 0.9.7 (2026-12-18) — stable Release

- [Stable Release v0.9.7](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.7) published successfully; `draft=false`, `prerelease=false`.
- PR #68 merged into main at `17273fc07aac5ec5bb003e312287e148bcf0d971`; Main CI `50230108037` and Publisher workflow `50230439274` succeeded.
- APK: `com.rftv.launcher`, versionName `0.9.7`, versionCode `19`, 9,815,712 bytes; no native libraries (ABI-independent).
- APK SHA-256: `efac8f3699b6ae56f9f919c33d987e9a2cde8a557eea3d404ca474bd38edf29c`.
- Release signing certificate SHA-256: `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` (matches the permanent signing certificate).
- Release contains `app-release.apk`, `app-release.apk.sha256`, `apk-metadata.txt`, and `signature.txt`; publisher verified the APK digest and size against the signed CI artifact.
- Contains UIA-04 semantic Home weather photo-overlay tokens and the earlier Dock tooltip improvements. Physical visual acceptance is not confirmed; the owner reports that the current appearance remains unsatisfactory.

## 0.9.6 (2026-12-17) — stable Release

- Fix Home glass-backdrop Bitmap ownership so wallpaper switching cannot recycle an image while the blur worker is reading it.
- Refine the Home Dock: persistent app labels, larger aspect-correct icons, clearer focused state, lighter scrim and a visible glass rim.
- Make Control Center width adapt to screen size and improve TV-distance text sizing.
- Adapt the glass clock foreground to the luminance behind it on photo wallpapers; the regular Home clock remains consistent across wallpapers.
- Improve Settings readability, DPAD navigation target height and responsive sidebar width.
- Increase Liquid Glass translucency and restrained color saturation while keeping the existing low-resolution asynchronous blur pipeline.
- Preserve favorites, Dock sizing preferences, app catalog, Settings sections, TV Manager, screensaver and OTA behavior.
- [Stable Release v0.9.6](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.6) published successfully; `draft=false`, `prerelease=false`.
- APK: `com.rftv.launcher`, versionName `0.9.6`, versionCode `18`, 9,809,588 bytes; no native libraries (ABI-independent).
- APK SHA-256: `b15550f814e381cf9776f0c134afb79691ef85bb909f1a32104350e7dd1ffb78`.
- Release signing certificate SHA-256: `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` (matches the permanent signing certificate).
- Main Android CI #49994780577 and Publisher #49995207573 succeeded. Publisher verified the signed CI artifact and confirmed the Release asset digest matches the APK.
- Physical acceptance on Sber SDX-50U4123B remains pending.

## 0.9.5 (2026-11-14) — stable Release

- [Stable Release v0.9.5](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.5) published successfully; `draft=false`, `prerelease=false`.
- PR #43 merged into main at `d218dd744c816e4607e45a054e2c9ba089ceb976`; Publisher workflow fix PR #44 merged at `0e7ce1e5b9e8d9bcf5b06a5793249c7ad59466c7`.
- APK: `com.rftv.launcher`, versionName `0.9.5`, versionCode `17`, 9,837,340 bytes; no native libraries (ABI-independent).
- APK SHA-256: `be224eaf0d1a916b9a2b37ee09cf2c016ce807e2816d3b1f567fded1eca9304a`.
- Release signing certificate SHA-256: `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` (matches the permanent signing certificate).
- Main Android CI #43616923593 and Publisher #43617178052 succeeded. The Publisher verified artifact identity, checksum and signature before publishing.
- APK contains 20 offline wallpaper photographs, donor LICENSE/NOTICE and source attribution.
- Implements the shared Liquid Glass design system, glass clock, two-column Control Center, Settings focus/scroll restoration, unified glass dialogs and secondary-panel reveal transitions.
- Physical acceptance on Sber SDX-50U4123B remains pending; automated checks do not replace the TV test.

## 0.9.4 (2026-11-10) — stable Release

- [Stable Release v0.9.4](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.4) published; PR #42 merged into main (merge commit `4981dce3629592ac1edb243ba2e6c7cae2fe23fa`).
- APK: `com.rftv.launcher`, versionName `0.9.4`, versionCode `16`, 7,993,855 bytes; no native libraries (ABI-independent).
- APK SHA-256: `398ec55a1ce62cccde33afccc7827356016c145c1e097e745b4551457a1174c7`.
- Release signing certificate SHA-256 remains `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`.
- Iteration 4A: repaired catalog focus restoration after Back/Close and after returning from an external app.
- Iteration 4B: Dock width adapts to favorites plus All Apps while preserving existing size preferences and ordering.
- Iteration 4C: unified real backdrop blur for Dock, Control Center, catalog and Settings.
- Physical acceptance on Sber SDX-50U4123B remains pending.

## 0.9.3 (2026-11-10) — stable Release

- [Stable Release v0.9.3](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.3) published after successful Android CI #42865839755 and Publisher #42866314971.
- APK: `com.rftv.launcher`, versionName `0.9.3`, versionCode `15`, 7,990,843 bytes; no native libraries (ABI-independent).
- APK SHA-256: `ce7bfcd6639ab9df57b1982518a867089ecd99bd0fac339dda3cb5840f11240e`.
- Release certificate SHA-256 remains `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`.
- Fixed the crash when opening Launcher Settings: all eight sections now have navigation glyphs, with a regression test.
- Reworked Dock geometry and focus to match measured tvOS Launcher values while retaining RFTV favorites, app catalog and installed-app refresh.
- Refined Control Center capsules and Settings navigation surfaces using donor-measured dimensions and colors.
- Updated Apache-2.0 attribution for Dock, Control Center and Settings UI references.

## 0.9.2 (2026-11-10) — Iteration 2 candidate

- Overlay capture now draws the Home root directly into a <=480 px wide bitmap using a scaled Canvas; it no longer allocates a full-resolution screenshot on the UI thread or downsamples it again on the worker.
- Added separate debug performance markers for synchronous overlay view construction (build_ms) and first pre-draw (layout_ms); existing release Diagnostics UI and stored fields are unchanged.
- Control Center reorganized into compact full-width connectivity pills and two-column action rows; existing Wi-Fi, Bluetooth, theme, RAM, screensaver, launcher settings and TV settings actions are retained. RAM alone receives a quantitative progress indicator. No VPN or Recent Apps action was added because neither is part of the current RFTV Control Center behavior.
- Dock app tiles no longer contain expanding labels or scale as a whole. Icons scale within fixed-height tiles; focused app names appear in a separate tooltip above the Dock pill.
- Settings now has a fixed bottom remote-control hint that changes with the active section.
- Version candidate: com.rftv.launcher, versionName 0.9.2, versionCode 14. This is not a published Release; 0.9.1 remains the latest stable version until PR approval, merge, and verified publication.

## 0.9.1 (2026-11-10) — stable Release

- [Stable Release v0.9.1](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.1) published after successful main CI and signed Release verification (CI run 42822789300; publisher run 42823200090).
- APK: `com.rftv.launcher`, versionName `0.9.1`, versionCode `13`, minSdk `24`, targetSdk `28`, 7,985,259 bytes; no native libraries (ABI-independent).
- APK SHA-256: `ef03ecf77a13604ec3834bc47ad8c93ccfe1df615522f81c271235a704944167`.
- Release signing certificate SHA-256: `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`.
- Iteration 1: hard protection for system shared UID, persistent applications and TV input services; All Apps icon grid with DPAD/focus restoration; asynchronous full-screen snapshot blur for All Apps and Control Center.
- Added a release-visible Diagnostics screen with the latest 10 overlay openings, cold/repeat classification, capture/blur/open timings, source/blurred bitmap sizes, Java/native heap before/after, open counter, and device/build details. Data is process-memory-only; no new permissions, disk writes or network access.
- Debug-only RFTV_PERF log format remains unchanged.
- Physical acceptance on Sber SDX-50U4123B remains pending.

## 0.9.0 (2026-11-10)

- Stable Release [v0.9.0](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.0) published; PR #36 merged into main (merge commit f4ab471e7f433e18ce96d507e9880ae5655379ee).
- Android CI run 42810753407 and publisher run 42811138590 succeeded.
- APK: com.rftv.launcher, versionName 0.9.0, versionCode 12, minSdk 24, targetSdk 28, 7,972,147 bytes.
- SHA-256: d4a2941add01cfb6c7c56845005f02939eceef3ed9c05c2e04b8c0839539e31c; permanent signing certificate SHA-256: 22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917.
- Home: full-screen photo and central clock. Dock: single dark glass capsule with focus lift. Control Center: floating right panel above Dock. Settings: clearer sidebar/content hierarchy.
- All 20 real Unsplash photographs are downloaded and validated during build, packaged in the APK and available without runtime Unsplash access. CI verifies all JPEG assets and Apache notices in Debug/Release APKs.
- Home/forecast/screensaver use a shared cache and Open-Meteo → MET Norway → wttr.in fallback.
- No new user-facing functionality was added. Physical acceptance on Sber SDX-50U4123B remains pending.

# RFTV Launcher — Changelog

## 0.8.0 (2026-11-09)

- Стабильный Release опубликован: [v0.8.0](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.8.0), versionCode 11. PR #34 слит в main (merge `86b9d3d`).
- Android CI run `42619490305` и Release publisher run `42619792984` завершились успешно. Опубликованный APK: 817 577 байт; SHA-256 `1ab18c47b66bf3b45636b7e4fa97c516397be5105a66aa71a790917ec2df2f0a`; постоянный certificate SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`.
- OTA `/releases/latest` обнаруживает стабильный v0.8.0 (не draft/prerelease). Установка и физическое поведение на ТВ ещё не подтверждены.

- Добавлен live CI-аудит всех 20 фотообоев. Run 42618685512 на PR HEAD подтвердил 10/10 дневных и 10/10 ночных URL: HTTP 200, image/jpeg, полное Pillow decode и 1920×1080 для каждого изображения.
- Добавлен технический отчёт [V0.8.0_IMPLEMENTATION_AUDIT.md](docs/V0.8.0_IMPLEMENTATION_AUDIT.md) с архитектурой, результатами донорского аудита, проверками APK и списком физической приёмки.


- Уточнено визуальное требование v0.8.0: полноценный Liquid Glass blur обязателен; на Android 9 используется асинхронный blur уменьшенного snapshot, на новых API — нативные возможности с fallback. Предварительный запрет на размытие снят по подтверждённому опыту владельца с tvOS Launcher на том же ТВ.

- Зафиксирован согласованный план v0.8.0 по результатам OTA-приёмки v0.7.2: исправление фотообоев и данных заставки; стеклянные часы и погодный прогноз; одностраничный Dock с отдельным каталогом; полно-высотный Control Center; переработка заставки и навигации Settings. Подробности и донорский аудит — docs/POST_0.7.2_FEEDBACK_PLAN.md.
- Добавлен legacy Liquid Glass blur для Android 9: уменьшенный snapshot активных обоев размывается асинхронно несколькими box-blur проходами и переиспользуется для Control Center, Settings и панелей.
- Home получил крупные часы в новой гарнитуре, встроенные в фотографию через настоящий размытый стеклянный backdrop, и текущую погоду рядом; погодная карточка открывает прогноз Open-Meteo на пять дней.
- Dock переведён на одну адаптивную строку, добавлена отдельная плитка «Все приложения», удалены кнопка обоев на Home и раскрытие Dock по DPAD Down.
- Control Center получил собственные vector-иконки и группировку быстрых действий в две колонки в стиле iOS.
- У Settings удалена кнопка закрытия; переходы DPAD Left/Right между боковой навигацией и содержимым заданы явно.
- Ручная ScreensaverActivity и системный DreamService используют единый по структуре dashboard: стеклянные часы, курсы ЦБ РФ, погода и две колонки RSS-новостей поверх размытого активного wallpaper. Источники вынесены в общий ScreensaverDashboardRepository: параллельное получение, независимая свежесть четырёх источников и сохранение последнего успешного значения при сбое. Добавлены unit tests маппинга погоды и срока свежести кэша.

- Загрузчик обоев теперь сначала показывает доступный кэшированный preview, затем проверяет полноразмерный кэш и только после этого обращается к сети; при повторном запуске не скачивается лишнее превью, если оригинал уже сохранён.
- При смене обоев и ручном повторе загрузки последнее успешно показанное изображение остаётся на экране до готовности нового, без пустого/чёрного перехода.
- PR #32 слит: настройки получили многослойную стеклянную оболочку, отдельную поверхность навигации и контрастные состояния выбранного раздела/DPAD-фокуса.

- Dock получил более цельную стеклянную подложку: убраны постоянные контуры неактивных плиток, фокус стал заметнее, подписи получили мягкую тень для читаемости на светлых обоях.
- Настройки получили многослойную стеклянную оболочку, отдельную поверхность боковой навигации и контрастное выделение выбранного/сфокусированного раздела.
- Кнопки и интерактивные карточки используют единое градиентное стекло; при фокусе меняются заливка, контур и цвет текста, чтобы состояние было понятно с расстояния на ТВ.
- Маршрутная карта обновлена: визуальная доводка — текущий приоритет; физическая приёмка на ТВ остаётся обязательной перед закрытием этапа.

- Панель управления больше не перекрывает Dock: высота рассчитывается с учётом фактической высоты Dock и отступа.
- Навигация настроек прокручивается независимо, поэтому нижние разделы не обрезаются на компактных экранах.
- Усилено затемнение фона при открытом Control Center для лучшего отделения стеклянной панели.

- Обои на главном экране загружаются прогрессивно: сначала компактный предварительный вариант, затем полноэкранное изображение; сетевые таймауты сокращены, кэш превью и оригинала разделён.
- Если полноразмерная фотография не загрузилась, уже показанное превью сохраняется вместо сброса обоев в состояние ошибки.


## 0.7.0

- Унифицирован Control Center: общие градиенты, стеклянные поверхности, размеры, радиусы, типографика и состояния DPAD-фокуса вынесены в RftvDesignSystem.
- Исправлено восстановление фокуса после закрытия Control Center: возврат на элемент, с которого панель была открыта, с безопасным fallback на кнопку панели.
- Добавлено лёгкое появление Control Center без тяжёлого blur и дополнительных GPU-эффектов.
- Настройки и стандартные панели дополнительно переведены на общие токены типографики, размеров и прозрачности.
- Заставка приведена к общей эстетике RFTV: согласованный градиент, стеклянная карточка данных и общие токены типографики/отступов.
- Сохранены существующие функции, настройки, OTA и механизмы безопасного управления пакетами.

## 0.6.0

- TV Manager получил Shizuku UserService для работы с привилегиями ADB shell/root после отдельной авторизации.
- Добавлена ручная очистка: поиск по пакетам, индивидуальные переключатели, предупреждения и блокировка защищённых Android/TV/OEM/SoC-компонентов.
- Добавлены сохранение исходного PackageManager enabled state, синхронный snapshot, журнал операций, проверка результата и автоматический откат при ошибке.
- Добавлено восстановление одного пакета и всех изменений RFTV в обратном порядке; ранее отключённые пользователем пакеты не затрагиваются.
- Добавлен автоматический пакетный механизм с fail-fast и reverse-order rollback. Он остаётся закрытым без точного проверенного профиля и явных optional/dependency-меток.
- Добавлен экспорт полного fingerprint устройства для подготовки проверенных профилей.
- Распознавание профиля усилено: производитель, модель, плата/hardware, device/product, API, точный Build fingerprint и полный набор ABI.
- Донорские профили CleanYourTV оставлены справочными и не могут автоматически отключать пакеты без дополнительной проверки.
- Добавлены динамическая защита HOME/Settings/клавиатуры/заставки, защита приостановленных пакетов и проверка UID Shizuku непосредственно перед операцией.
- Обновлена документация TV Manager; физическая проверка Shizuku и операций на целевом Sber TV ещё не выполнена.

## 0.5.0

- Переработан корневой экран настроек: боковая навигация слева, контекстная область справа, единый фокус и управление с пульта.
- Параметры категорий доступны прямо в правой области; Back возвращает в выбранную категорию и восстанавливает фокус.
- OTA сведено к одной команде «Скачать и установить»: RFTV само ищет последний стабильный Release, загружает APK, проверяет SHA-256/пакет/версию/ABI/сертификат и передаёт его штатному установщику Android.
- Dock и кнопка смены обоев синхронно меняют положение при изменении высоты и раскрытии Dock; стандартные панели используют общие размеры и card tokens.
- TV Manager получил объяснение назначения пакетов на основе PackageManager: наблюдаемые факты, категорию, уровень риска и уверенность.
- Чувствительные разрешения больше не трактуются как доказательство слежки или передачи данных.
- Защищённые системные идентификаторы отмечаются критическими; неизвестные пакеты остаются непроверенными.
- Добавлены unit-тесты аналитики пакетов и зафиксирован аудит донорских проектов.
- Отключение пакетов не включено; привилегированный мост ещё не реализован.

## 0.4.1

- Перестроено меню настроек: основные параметры разделены на понятные категории с отдельными экранами.
- Улучшены сценарии настройки внешнего вида, Dock, заставки и приложений с сохранением управления пультом.
- OTA-кнопка переименована в «Скачать и установить обновление»; после выдачи разрешения на установку процесс автоматически продолжается.
- Сохранены обязательные проверки SHA-256, package name, versionCode, ABI и сертификата до передачи APK системному установщику.

## 0.4.0

- Dock и каталог приложений автоматически обновляются после установки, удаления и обновления приложений без перезапуска лаунчера.
- При обновлении приложения сохраняются избранное и текущий фокус пульта; намеренно пустой список избранного больше не заполняется заново.
- Дата в ручной и системной заставках обновляется вместе с часами.
- Погодный экран использует ограниченные тайм-ауты сети и не перезаписывает новый экран устаревшим ответом.
- Визуальные параметры главного экрана, Dock и стеклянных поверхностей сведены в общую дизайн-систему без тяжёлого blur.
- Усилены unit-тесты политик каталога и визуальных параметров.

## 0.3.0

- Переработан Control Center: стеклянные плитки, управление с пульта и возврат фокуса.
- Добавлена полноэкранная заставка с часами, погодой, курсами ЦБ РФ и новостями.
- Добавлен настраиваемый таймер бездействия: выкл./5/15/30/60 минут.
- Добавлены кэширование данных заставки и резервный источник погоды.
- Усилен CI: Android lint, unit-тесты и проверка подписанного APK.
- Публикация OTA стала версионной: версия берётся из APK, проверяется увеличение versionCode и запрещена перезапись существующего Release.


## 0.2.0 (Release candidate)

- Обновлён главный экран с центральными часами, датой и автоматическими дневной/ночной темами.
- Добавлены независимые наборы дневных и ночных фотографических обоев, ручной выбор, карусель и локальный кэш.
- Улучшены Dock, каталог приложений, избранное, скрытие и сортировка.
- Добавлены быстрые настройки обоев в Control Center и улучшено управление фокусом с TV-пульта.
- Расширены сведения о приложениях и разрешениях в TV Manager.
- Усилен OTA-контур: проверка SHA-256, package name, versionCode и сертификата подписи до запуска системного установщика.
- Исправлены ошибки навигации и обновления интерфейса после изменения избранного и скрытых приложений.

> Release candidate. Перед официальной публикацией необходима проверка подписанного APK и приёмочное тестирование на целевом телевизоре.
