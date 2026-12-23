# RFTV Launcher — актуальное состояние и карта готовности

**Срез:** 2026-12-23 • Road to 1.0
**Репозиторий:** https://github.com/gonscharovd/rftv-launcher
**Основная ветка:** `main`
**Source commit опубликованного v0.9.31** `600413f39d14f3e50d73955ab05edf3347051909`.
**Целевая совместимость:** universal Android TV / TV boxes, API 24+; Sber/StarOS — физическая тестовая площадка, не архитектурная основа.

> Проверять current GitHub CI/Releases перед каждой итерацией. Source, unit и emulator CI не являются доказательством приёмки на физическом ТВ.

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
