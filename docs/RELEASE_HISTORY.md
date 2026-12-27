# RFTV Launcher — история стабильных Release

Источник артефактных сведений — GitHub Releases и Publisher. История не заменяет проверку live Release при каждом обновлении.

## v0.9.71 — stable, 2026-12-27

- [Release](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.71), versionCode 83, tag commit `a6fde99e12df0087adeab8752e52b1b3ce283b03`, package `com.rftv.launcher`, API 24/28/35, 12 465 401 bytes; SHA-256 `b44c64e1c8c3d487354052c7396439eda7dc2e8fdc80818efe326be661537920`.
- Все четыре опубликованных файла сверены по размеру и SHA-256; действительная подпись APK v2 и единственный сертификат `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917` подтверждены apksigner, манифест aapt2. Нативных библиотек нет. [Android CI](https://github.com/gonscharovd/rftv-launcher/actions/runs/52140828940) · [Publisher](https://github.com/gonscharovd/rftv-launcher/actions/runs/52141788084).
- 27 декабря на Sber Android 9 установлен проверенный APK с сохранением данных. Подпись RAM полностью видна на 100%; возврат из i сохраняет жёлтый фильтр и фокус, блокирует изменения до свежей проверки. 92 пакета, 11 отключённых, яркость 255 и HOME не изменились. Реальная RAM-операция и восстановление пакетов не запускались.

## v0.9.70 — stable, 2026-12-27

- [Release](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.70), versionCode 82, commit `a304062c70e1de4de3658b782d609646450d0c3b`; 12 464 205 bytes; SHA-256 `96d22383df62378a906884dea2ca75e4d13b0a394f607bc58a23dc2c019a7ddc`. [CI](https://github.com/gonscharovd/rftv-launcher/actions/runs/52133600292) · [Publisher](https://github.com/gonscharovd/rftv-launcher/actions/runs/52134376098). Подпись и манифест независимо проверены; OTA на Sber не открывает первичную настройку, preview «Отменить очистку RFTV» обнаружил 11 подходящих снимков, исполнение отменено.

Промежуточные стабильные версии и изменения доступны в [GitHub Releases](https://github.com/gonscharovd/rftv-launcher/releases) и [CHANGELOG.md](../CHANGELOG.md).

## v0.9.31 — stable, 2026-12-23 (historical)

- versionCode 43, `com.rftv.launcher`, API 24/28/35, 12 312 078 байт. SHA-256 `f4f509077ee84e0a86ff568d8b2647dba036e171dbb048e8d83d0caf3e9c4246`. Тег указывает на `600413f39d14f3e50d73955ab05edf3347051909`. [Release](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.31)
- APK, контрольная сумма, метаданные и отчёт о подписи сверены с опубликованными размерами и SHA-256. ZIP проверен. Нативных библиотек нет. apksigner подтвердил APK Signature Scheme v2 и сертификат `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`. [Android CI](https://github.com/gonscharovd/rftv-launcher/actions/runs/51289188431) · [Publisher](https://github.com/gonscharovd/rftv-launcher/actions/runs/51290328096)
- На физической проверке зафиксированы тайм-аут ADB, перекрытия, крупные заголовки и фокус на всей строке пакета. Исправления готовятся для 0.9.32/44.

## v0.9.30 — stable, 2026-12-23

- [Release](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.30) · versionCode 42 · main `52e6603e49bbb3f2a1f1d0d58f3000aed988a567`.
- com.rftv.launcher · API 24/28/35 · 12,300,502 bytes · SHA-256 `15bd8e712283a19cf00c181c7d14371c1f477ea3a5ca356052262ad6111e0729`.
- Сертификат SHA-256 `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`.
- [Android CI 51271571008](https://github.com/gonscharovd/rftv-launcher/actions/runs/51271571008) и [Publisher 51272344957](https://github.com/gonscharovd/rftv-launcher/actions/runs/51272344957) завершены успешно.
- Исправлено повторное добавление списка «Установленные пакеты» в иерархию View. Обновлены Dock, выбор участников карусели и локальный ADB. Владелец установил OTA. Физическая приёмка остаётся открытой.

## v0.9.29 — stable, 2026-12-23

- [Release](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.29) · versionCode 41 · main `952dbc85e8ead15085f182af6cc7b2c8e91442e9`.
- 12,297,334 bytes · SHA-256 `a2166cdd8b30540180ed1955b6beaf013dab5d7240b061961a3dfe1b18f2f0a1`.

## v0.9.28 — stable, 2026-12-22

- [GitHub Release](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.28)
- PR #134 merged в main: `f250bcd586be94e432e22037789926212e95202b`.
- versionName / versionCode: 0.9.28 / 40.
- APK: 12,292,610 bytes.
- SHA-256: 997295de4d7c9921566b0a342449da0b183844e8bf9d61e6fad1ae4847514f58.
- Permanent certificate SHA-256: 22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917; retained and verified by CI.
- Package `com.rftv.launcher`; minSdk 24, targetSdk 28, compileSdk 35; no native libraries.
- Four assets: app-release.apk, app-release.apk.sha256, apk-metadata.txt, signature.txt.
- Main CI [51001848849](https://github.com/gonscharovd/rftv-launcher/actions/runs/51001848849) — SUCCESS.
- Publisher [51002412209](https://github.com/gonscharovd/rftv-launcher/actions/runs/51002412209) — SUCCESS.
- Содержит TV Manager snapshot/journal HMAC authentication, ограниченный legacy restore-only migration и package install identity verification.
- Физическая приёмка на Android TV не подтверждена.


Источник артефактных сведений — GitHub Releases и Publisher. История не заменяет проверку live Release при каждом обновлении.

## v0.9.27 — stable, 2026-12-21

- [GitHub Release](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.27)
- PR #129 merged в main c670dbce78531f31061996b5a8fb42367cc041b7.
- versionName / versionCode: 0.9.27 / 39.
- APK: 12,310,554 bytes.
- SHA-256: 51cb5e43e23bf9e50367598e50f14520f021973efc9c6ccad3f14d7b1a1d613f.
- Permanent certificate SHA-256: 22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917.
- Package com.rftv.launcher; minSdk 24, targetSdk 28, compileSdk 35; no native libraries.
- Four assets: app-release.apk, app-release.apk.sha256, apk-metadata.txt, signature.txt.
- Main CI [50842943744](https://github.com/gonscharovd/rftv-launcher/actions/runs/50842943744) — SUCCESS.
- Publisher [50843553041](https://github.com/gonscharovd/rftv-launcher/actions/runs/50843553041) — SUCCESS.
- Содержит исправления PR #126 (RAM/focus), #127 (screensaver remote dismissal и LOW-confidence package guard), #128 (snapshot/journal integrity gates).
- Физическая приёмка на Sber не подтверждена.

## v0.9.26 — stable, 2026-12-21

- [GitHub Release](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.26)
- versionName / versionCode: 0.9.26 / 38.
- APK: 12,309,222 bytes.
- SHA-256: fcb27900de6ad432227d95275e65e3aea503d83d94048830f077c743830ff120.
- Permanent certificate SHA-256: 22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917.
- Four assets; stable, not draft/prerelease.
- Wallpaper picker Light/Dark rows and TV Manager layout/focus improvements.
- Физическая приёмка не подтверждена.

## v0.9.25 — stable, 2026-12-21

- [GitHub Release](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.25)
- versionName / versionCode: 0.9.25 / 37.
- APK: 12,310,842 bytes.
- SHA-256: ea3fddcb121b234607183ae5e019083406f9686fef5443c565fdbdc09f517f0c.
- Permanent certificate SHA-256: 22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917.
- TV Manager three-section UI, weather/input/focus refinements, screensaver news layout.
- Physical acceptance pending at the time of publication.

## v0.9.24 — stable, 2026-12-21

- [GitHub Release](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.24)
- versionName / versionCode: 0.9.24 / 36.
- APK: 12,311,034 bytes.
- SHA-256: 9592b4be3872b1853c7b003b975c18a21cdae966697dcffe45636f191b19a0d5.
- Permanent certificate SHA-256: 22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917.
- Integrated Local ADB bridge and reference catalogue; physical Sber testing was not performed.

## Release verification rules

For each new stable Release, record tag, versionCode, package, size, APK SHA-256, permanent certificate fingerprint, asset list, CI and Publisher runs. Never infer physical acceptance from CI/Publisher success.
