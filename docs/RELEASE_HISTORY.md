# RFTV Launcher — история стабильных Release

Источник артефактных сведений — GitHub Releases и Publisher. История не заменяет проверку live Release при каждом обновлении.

## v0.9.72–v0.9.78 — stable (28–29 декабря 2026)

Сверено 30 декабря по официальному GitHub Releases API: все семь релизов опубликованы, не draft/prerelease, у каждого четыре файла (APK, SHA-256, метаданные, подпись); CI соответствующих commit успешна. Значения SHA-256 в таблице — опубликованный digest APK GitHub, не новая независимая загрузка бинарника.

| Релиз | versionCode | Дата UTC | Commit | Байты APK | SHA-256 | Android CI |
|---|---:|---|---|---:|---|---|
| [v0.9.78](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.78) | 90 | 2026-12-29 | `b3bfe4743c1c7244f9d00d885eb63d41bc7a2dda` | 12526233 | `fa0db904afe8269b3f3381ddf6aa5ec99ee1ddfc984d69c7cffab02960bcfd59` | [CI 52479272992](https://github.com/gonscharovd/rftv-launcher/actions/runs/52479272992) |
| [v0.9.77](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.77) | 89 | 2026-12-29 | `05816d99a04cd1e1ad1f8417c17841db13aef56e` | 12525665 | `36d5095d28304ba3b69e1b169c668b179d94c73791b3cc87a901d006047d56c2` | [CI 52466144090](https://github.com/gonscharovd/rftv-launcher/actions/runs/52466144090) |
| [v0.9.76](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.76) | 88 | 2026-12-29 | `9160126299aef6e4a2e1a1cd57afa2c68a9441ae` | 12525669 | `7ad760626db16408a5fd8f2f33a17498d9e0773419a2670182a6b605d80e545a` | [CI 52456916498](https://github.com/gonscharovd/rftv-launcher/actions/runs/52456916498) |
| [v0.9.75](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.75) | 87 | 2026-12-29 | `0b0a536dab80aaac899c18653d0fbd79cdac05b6` | 12523669 | `70a6539a06d6bdfc98c7572fa6705aef041f6403bbef3fa4599480a1235877d2` | [CI 52426887042](https://github.com/gonscharovd/rftv-launcher/actions/runs/52426887042) |
| [v0.9.74](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.74) | 86 | 2026-12-28 | `6986c4611d195c0ad91840439053cf5869272b84` | 12522425 | `59a36bfb06753b90240737d18c610bb817ee97a6f6256e97827bcff892b4216d` | [CI 52328134797](https://github.com/gonscharovd/rftv-launcher/actions/runs/52328134797) |
| [v0.9.73](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.73) | 85 | 2026-12-28 | `9d317ab50641bdd659360a7a44c462b6f0690b5c` | 12513853 | `083a61d07039f0d1eb0661bad266b48fe273fad3e14f4d1a12cc7ca8425e2e10` | [CI 52277467821](https://github.com/gonscharovd/rftv-launcher/actions/runs/52277467821) |
| [v0.9.72](https://github.com/gonscharovd/rftv-launcher/releases/tag/v0.9.72) | 84 | 2026-12-28 | `2807df0a6a4e95f2cf84d71bc95ea3db61af6ffc` | 12510953 | `5b295cf8ab12390fc7e17a57688e3bfa290fb1750a39a40414a0521eb64fb925` | [CI 52217762428](https://github.com/gonscharovd/rftv-launcher/actions/runs/52217762428) |

Последний опубликованный релиз — v0.9.78/90. Подпись и SHA-256 ранее проверены независимо при установке на основном Sber Android 9. Установка поверх v0.9.77 сохранила HOME, настройки и состав пакетов. Реальный RAM-тест показал 52% → 48%, около 43,5 МиБ прироста MemAvailable; это измерение в конкретной нагрузке, не гарантия прироста. Физические другие ТВ, активный HDMI, беспроводное сопряжение Android 11+ и полный цикл очистки/восстановления остаются отдельными проверками. Незавершённые изменения main после v0.9.78 не являются релизом.

Постоянный сертификат: `22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917`. Для установки сверяйте текущие артефакты и сертификат.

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
