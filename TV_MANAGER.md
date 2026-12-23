# RFTV TV Manager

## Candidate 0.9.36/48 — manual selected packages and evidence

- New manual-only Yellow selection: nothing checked by default. Only enabled, locally allowed YELLOW entries appear; user selects a subset and confirms the full list and warning. Re-check the exact list, color, dependencies, access and store before mutations and before each command. A failed operation triggers reverse rollback attempts; a failed rollback remains in the journal. Automatic cleanup is still exact GREEN only.
- The pinned pb766 donor report is adverse as a whole because some packages were re-enabled. Only individually reviewed primary entries which are not listed as re-enabled or installed during the run contribute: music, videos, sberplay, starbrowser, starlivetv, com.salute.star and the three already-reviewed entries. Other donor reports must independently corroborate the candidates; local protection/dependency checks can lock or turn them RED. No risk status is inferred from comments or from matching package names alone.
- Device info is a compact read-only overview, and Manager Settings links directly to the operation journal. Database updates remain bundled with verified RFTV releases; no unsupported live refresh is advertised.
- Candidate, not stable; no physical package mutation or acceptance asserted.

## Priority and current implementation status

**Stable v0.9.32/44. Candidate v0.9.33/45.** Four user-facing TV Manager sections, strict three-state traffic-light policy, bundled CleanYourTV reference data and separated RFTV-owned/pre-existing disabled states are integrated in main (#140, #152). Package operations are fail-closed and use built-in Local ADB; Android 11+ wireless pairing, Android 7–10 OEM local endpoint check. Without access all operations remain locked. Only automatic cleanup always requires the exact verified firmware profile. Initial target-device acceptance is read-only.

- Device and package inventory through Android PackageManager.
- Package details: requested permissions, granted/denied state, declared services/receivers/activities, category, risk, confidence and analysis limitations.
- Sensitive permissions are metadata, not proof of recording, tracking or data transmission.
- Built-in pure Kotlin/JVM ADB host client with a narrow local Binder adapter; no ADB executable or ABI-specific native libraries are packaged.
- Manual cleanup UI with a complete color-filtered package list without search, per-package switches, package-specific confirmation, protected-package locks and DPAD navigation.
- Durable before-change snapshots, operation journal, read-back verification, exact-state restoration and reverse-order restore-all.
- Automatic batch orchestration with fail-fast behavior and reverse-order rollback. It remains unavailable until an exact tested profile explicitly marks optional packages, high confidence and verified dependencies.
- No package was disabled during development. Physical device testing has not yet been performed; the first target-device validation must remain read-only.

- «Получить доступ» в настройках менеджера запускает локальную проверку. Отладку и сопряжение разрешает владелец штатными средствами Android. Возврат из настроек запускает повторную проверку. Без подтверждённого shell/root UID и тестовой команды доступен только просмотр. Root не требуется.
- Ручной список показывает все доступные PackageManager пакеты, включая RFTV, в порядке зелёные → жёлтые → красные. Есть цветовые фильтры. Справа от названия видны состояние и отдельная кнопка i. Пульт пропускает заблокированный переключатель.
- Предустановка и обновление системного приложения сами по себе не определяют цвет. Критические UID, общие UID, постоянные службы, защищённые роли и выявленные конфликты блокируют отключение. Если проверка недоступна, переключатель неактивен. Для жёлтого предложения нужен подтверждённый опыт других ТВ, для зелёного — точный проверенный профиль. Оба режима проверяют локальные зависимости. С 0.9.38 зелёный и жёлтый переключатели доступны только после проверки доступа, состояния пакета и журнала. Если локальная проверка запрещает изменение или нет доступа, пакет находится в красной группе. Кнопка i показывает конкретную причину и сохраняет сведения CleanYourTV, если они есть. Отдельное восстановление по снимку остаётся доступным после независимых проверок.
- Без подтверждений пакет остаётся в красной группе с отдельной меткой «Недостаточно данных». Известные защищённые компоненты отмечены подписью «Защита системы». Восстановление пакета по снимку RFTV зависит от идентичности, текущего состояния и защиты, независимо от группы.

## Ручная очистка без точного профиля

**Решение владельца от 23.12.2026, 13:09 (UTC+05).** Полная блокировка ручного режима без точного профиля из #152 отменена (superseded). Автоочистка по-прежнему требует точного профиля модели и сборки, явной необязательности пакета, высокой уверенности и проверенных зависимостей. Без точного профиля разрешено предложить жёлтый пакет только вручную, если подтверждён опыт отключения на сопоставимых устройствах. Нужны понятное назначение, проверка местных ограничений, доступ, исправный журнал и отдельное подтверждение с предупреждением. Неизвестные и красные остаются видимыми и заблокированными.

**Уточнение владельца от 24.12.2026, 00:19 (UTC+05).** Для ручного жёлтого кандидата достаточно одной достоверной записи об отключении точного ID пакета с проверкой после перезапуска на другой модели или прошивке из всего каталога. Производитель и наличие отдельного описания не ограничивают поиск. Для действия обязательны локальные проверки и предупреждение. Точный проверенный профиль по-прежнему обязателен для зелёного цвета и автоочистки.

1. Индекс сопоставляет полные package ID из PackageManager со всеми записями CleanYourTV. Дополнительные варианты списков видны в справке. Для предложения учитывается только основной debloat.txt, запись владельца с конкретными моделью и сборкой, отметкой reboot-checked и без признаков неудачи. Наличие в списке само по себе ничего не разрешает.
2. Одна запись подходит для совпадающего производителя и модели либо кода устройства. Иначе нужны две разные конфигурации, в том числе от разных производителей. Для Sber PB766 проверены опросы, отчёты о сбоях и очистка памяти отдельно от приложений, которые прошивка включила повторно. Нужен проверенный текст назначения из записи низкого риска или проверенное описание роли. Автоматические подсказки импортёра по части имени не считаются доказательством.
3. Для сверки использованы [описание списков](https://github.com/Gathin23/cleanyourtv/blob/2e51b2920d3c1162cdc1cbbcb760ff745a34e29a/examples/README.md), [at30a6](https://github.com/Gathin23/cleanyourtv/blob/2e51b2920d3c1162cdc1cbbcb760ff745a34e29a/examples/sber-salute-tv-at30a6/debloat.txt), [t5d](https://github.com/Gathin23/cleanyourtv/blob/2e51b2920d3c1162cdc1cbbcb760ff745a34e29a/examples/sber-salute-tv-t5d/debloat.txt), [TCL](https://github.com/Gathin23/cleanyourtv/blob/2e51b2920d3c1162cdc1cbbcb760ff745a34e29a/examples/tcl-43s434/debloat.txt) и [Sony](https://github.com/Gathin23/cleanyourtv/blob/2e51b2920d3c1162cdc1cbbcb760ff745a34e29a/examples/sony-kd-43x8000g/debloat.txt). Примеры назначения — опросы, отчёты о сбоях и отзывы. Удаление подтверждений из каталога снимает предложение.
4. Запреты платформы, критические роли и противопоказания приоритетны. Проверяются общий UID, администраторы устройства, специальные службы, провайдеры и объявленные разрешения. Ошибка проверки блокирует действие. Android не позволяет доказать отсутствие всех скрытых зависимостей. Поэтому кнопка i и подтверждение показывают примеры других прошивок и предупреждают о неопределённости.
5. Автоматическая очистка не использует эти наблюдения. При наличии точного профиля ручной выбор не обходит его ограничения. Перед изменением проверки повторяются. Переключатель показывает последнее прочитанное состояние до подтверждения результата.

## Current interface structure and acceptance rules

Four destinations in the agreed order (#140):

1. **Данные о ТВ** — model, firmware, CPU and ABI, memory, storage, display and read-only counts of installed and disabled packages.
2. **Настройки менеджера** — two actions. Get cleanup access and enable all eligible disabled packages. The confirmation shows excluded counts. The journal is available from the preview.
3. **Автоматическая очистка** — read-only preview; only exact-profile, high-confidence, dependency-verified GREEN candidates can be offered.
4. **Ручная очистка** — the full installed-package list, sorted GREEN → YELLOW → RED, with filters but no name-search field. Package-specific details remain available.

The device page shows firmware, CPU, memory and display. «Подробности устройства» shows build identity and ABI locally.

ADB diagnostics and restoration controls are moved out of the device-information page into Manager Settings. The disabled-package and journal views are reachable from that section. The previously unreachable standalone three-tile TV Manager screen and its obsolete entry methods are removed rather than maintained as duplicate navigation paths.

The manual Switch policy has explicit states: an enabled package with no RFTV snapshot may be disabled only when the current decision allows it; a package disabled by RFTV may restore only its recorded snapshot; a previously disabled GREEN or YELLOW package can be enabled after local verification; an enabled package with a still-active snapshot is restored through the explicit restore action, not by changing the Switch. Cancelling a confirmation restores both the previous checked state and the policy-derived enabled/disabled state of the Switch.

Package inventory scans now verify snapshot/journal integrity once per scan and reuse already-read PackageManager metadata for hard-protection checks. If a preview is unavailable, the UI reports an unverified state rather than treating missing evidence as proof that a package is critical or safe. These changes do not broaden package-operation permissions or add package deletion.

The #140 and #152 changes passed PR/integration CI. Physical testing remains pending. No package is disabled during development; the target Sber TV first acceptance must remain read-only.

## Package analysis: evidence and limits

The report reads declared permissions and component metadata from PackageManager. A requested permission is not proof that an app used the capability. A shared system UID can make permission grants appear on unrelated packages. Internet access alone is not evidence of tracking or exfiltration.

This screen does not read AppOps history, packet captures, runtime sensor use or remote endpoints. Where sensitive permissions and network access coexist, the report requests review with low confidence; it does not assert surveillance. Declared services and receivers do not prove that a component is currently running.

Package dependencies are not fully resolvable through PackageManager on all supported TV builds. Unknown dependencies remain unknown and do not authorize package disabling. Warnings alone never grant permission.

## Reference catalogue and attribution

Reference data adapted from [Gathin23/CleanYourTV](https://github.com/Gathin23/cleanyourtv), distributed under the MIT License.

The generated `app/src/main/assets/tv_manager/tv_profiles.json` catalogue is built from all upstream `examples/*/tv.json` model records and their `debloat*.txt` package lists. The primary list and additional variant lists remain separate. The top-level `commonPackages` index aggregates package observations across models and records exactly where each package appeared. The loader also merges the two curated Sber profiles from the retained v1 reference asset; profile IDs are deduplicated, so the generated catalogue does not hide the Sber observations.

The importer is `scripts/import_cleanyourtv.py`. The scheduled/manual GitHub Actions workflow `.github/workflows/update-tv-profiles.yml` refreshes the data weekly and opens or updates a reviewable PR. It copies the upstream MIT `LICENSE` verbatim and regenerates `NOTICE`.

Package identifiers and device notes are reference material. A package appearing in a donor debloat list is not universally safe and does not grant RFTV GREEN status. Imported safety flags remain false; platform RED protection and dependency checks remain mandatory. RFTV summaries do not claim that a package is safe on another model.

## Exact profile matching

Automatic cleanup requires every identity dimension below to match:

- manufacturer and retail model;
- board/hardware and device/product identifiers;
- exact Android SDK/API level;
- exact build fingerprint (firmware);
- exact supported ABI set.

All fields must be explicitly present in a reviewed profile. Empty manufacturer/model/build/ABI fields are a hard non-match. No substring or generic platform match is accepted. This intentionally favors false negatives over applying a profile to the wrong television.

A profile match alone is not permission to disable packages. Every automatic candidate must additionally be explicitly marked optional, have high-confidence analysis, have verified dependencies and pass the protected-package policy.

The primary RFTV target, Sber SDX-50U4123B on Android 9 / API 28 with MediaTek MT9632 / ARMv7, does not match any imported reference profile, including the two curated Sber entries; their hardware and firmware identifiers differ. Its exact build fingerprint and package inventory have not yet been validated. Automatic cleanup is therefore unavailable on this target; manual proposals follow the 13:09 policy above. ADB alone grants no proposal.

## Privileged access

An ordinary Android application runs under its own UID. Enabling Developer options or ADB debugging does not grant the app ADB Shell permissions. RFTV therefore uses an embedded ADB host client, not app-UID shell commands.

- Android 11+: the TV Manager exposes a six-digit Wireless debugging pairing screen. RFTV discovers the pairing/connect endpoints over local mDNS, performs the ADB pairing protocol, and stores the host private key under the app-private `filesDir/adb/` directory. A previously paired key is reused on later launches.
- Android 7–10: RFTV makes bounded connection attempts on TCP 5555 at loopback and IPv4 addresses assigned to the TV. It does not enable TCP debugging or change system settings. If the OEM build does not expose an authorized local ADB listener, package changes remain unavailable and the traffic-light analysis continues in read-only mode.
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
- A package with LOW analysis confidence or unknown identity is not disableable even in Manual cleanup; a warning is not a substitute for evidence. Such entries remain read-only. MEDIUM candidates may be proposed only manually under the documented corroboration, dependency, access and confirmation checks.
- The current Sber SDX-50U4123B / StarOS 1.103.91 profile is not validated. Initial TV Manager acceptance is read-only, even if the UI offers a manual candidate.
- If snapshot/journal integrity validation fails, Manual and Automatic cleanup must show an explicit blocked/error state and keep missing previews neutral in the unavailable group. Package mutation remains blocked until integrity can be verified; the operation journal screen provides the diagnostic message.
- Protected packages are locked: RFTV, HOME/launchers, System UI, Settings, installer, permission controller, package manager, input methods, active screensaver, network, Bluetooth, audio/video, remote/input and known OEM/SoC components.
- Packages already disabled before RFTV are not adopted into its restore set.
- Only primary Android user 0 is supported by the package bridge.
- No package uninstall, data clearing, generic debloat script or arbitrary shell command is exposed.
- Disabling uses the reversible DISABLED_USER state.
- Before every change, RFTV synchronously saves and reads back the original PackageManager enabled-setting integer, effective ApplicationInfo.enabled flag, provider, user and device build fingerprint.
- After the command, PackageManager state is read back. A zero exit code alone is not considered success.
- If the result cannot be verified, RFTV attempts immediate exact-state rollback. If rollback also fails, the snapshot remains available for recovery.
- Restore applies the captured original state (DEFAULT, ENABLED, DISABLED, DISABLED_USER or DISABLED_UNTIL_USED), never a generic ENABLED state.
- The enable-all action previews verified RFTV-owned restorations and explicit enables of eligible previously disabled packages. Previously disabled states use a separate rollback record, and blocked packages are counted by reason.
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
- Platform protection is absolute and cannot be overridden by imported donor data.
- GREEN requires an exact model/firmware profile, explicit optional-package evidence, high confidence and verified dependencies.
- Yellow requires corroborated evidence and successful local checks. Unconfirmed packages have a neutral mark in the red group alongside protected packages. Only protected components get the red protection mark.
- Snapshot and journal integrity must be verified before manual/automatic disable, single restore or restore-all. Failure blocks the operation and must be shown as an explicit error state.
- Restore uses verified RFTV-owned snapshots. Explicit enable only accepts verified GREEN or YELLOW packages in DISABLED or DISABLED_USER and never adopts them as RFTV-owned.
- The current Sber SDX-50U4123B / StarOS 1.103.91 / Android 9 / MT9632 has no validated exact profile. Automatic GREEN candidates must remain unavailable, and first physical validation must be read-only.
- No signed online profile database is implemented. Bundled CleanYourTV records are local reference-only observations and never grant GREEN status.
- The bridge, pairing and package operations are source/CI tested but have not been physically validated on the target Sber TV.
