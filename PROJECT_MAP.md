# Карта проекта PcPulse

Память проекта для следующих сессий. Обновлять после каждого законченного изменения. Если карта расходится с кодом, верить коду.

Составлена по коду ветки `1.0.0`; обновлена вместе с исправлениями датчиков и клавиатуры (после `27a7c7b`).

Оглавление: [Обзор](#1-обзор) · [Дерево файлов](#2-дерево-файлов) · [Модули](#3-модули) · [Связи](#4-связи) · [Данные и настройки](#5-данные-и-настройки) · [Решения](#6-решения) · [Статус](#7-статус)

---

## 1. Обзор

PcPulse показывает состояние Windows-компьютера на телефоне по локальной сети и позволяет им управлять: загрузка и частоты CPU/GPU, температуры, RAM, диски, сеть, мониторы, диспетчер задач, питание, медиа-клавиши, скриншот, буфер обмена, сообщения, запуск программ (по умолчанию выключен). Телефон сопрягается с ПК по QR-коду.

| Часть | Стек | Результат |
|---|---|---|
| Агент на ПК | Go (модуль `pcpulse`, без CGO), WebView2 + запасной вариант через браузер, трей | `PcPulse.exe` |
| Помощник датчиков | C# net472, LibreHardwareMonitorLib 0.9.6 + WMI | `sensors.zip`, встроен в exe |
| Android | Kotlin, Compose Material3, CameraX + ZXing, OkHttp; minSdk 26, target 35 | `PcPulse.apk` |
| iOS | SwiftUI, iOS 16+, режим Swift 5, XcodeGen | неподписанный `PcPulse.ipa` |

Репозиторий: `FUJAKEY/PcPulse`, публичный, ветка по умолчанию `1.0.0`.

### Сборка

| Что | Команда | Требования |
|---|---|---|
| Windows | `build/build-windows.sh` (версия через `VERSION`) | Go (в `desktop/go.mod` указана 1.26.0), .NET SDK 8, zip, go-winres |
| Android | `android/build-android.sh` | JDK 17+, Android SDK 35, Gradle |
| iOS | `ios/build-ios.sh` (`VERSION`, `VERSION_CODE`) | macOS, Xcode, XcodeGen |

`build-android.sh` при первом запуске создаёт локальный ключ подписи и `keystore.properties` (оба в `.gitignore`). Обновления приложения должны подписываться тем же ключом.

### Проверка

| Что | Команда |
|---|---|
| Go | `go test ./...` в `desktop/` (тесты есть только для разбора EDID) |
| API агента целиком | `tests/e2e_api.py <папка конфига запущенного dev-агента>` |
| Клиент Android против живого агента | `tests/android_it.sh <та же папка>` |
| Android, протокол | `gradle testDebugUnitTest --tests '*ProtocolTest*'` |
| Android, снимки экранов | `ScreenshotTest` (Robolectric + Roborazzi, папка из `PCPULSE_SHOTS`) |
| iOS | `xcodebuild test`, затем `ios/screenshots.sh` |

На Linux агент запускается в режиме разработки: датчики имитируются (`sensors_other.go`), действия ОС являются заглушками (`actions_other.go`), окна и трея нет (`manager_other.go`). Адрес UI с ключом лежит в `instance.json` в папке конфига.

### Релиз

`.github/workflows/release.yml` (имя «Release»). Любой пуш в ветку собирает и тестирует всё, файлы остаются артефактами. Тег `vX.Y.Z` публикует GitHub Release. Из сессии Claude создать тег или релиз нельзя (прокси отвечает 403), это делает владелец репозитория.

---

## 2. Дерево файлов

```
.
├── README.md                      описание на английском, скриншоты, установка, сборка
├── LICENSE
├── PROJECT_MAP.md                 эта карта
├── .gitignore
├── .github/workflows/release.yml  CI и релизы
├── assets/                        logo.svg, pcpulse.ico, icon-16…512.png
├── build/build-windows.sh         sensors → sensors.zip → ресурсы Windows → go test → exe
├── dist/                          закоммиченные PcPulse.exe и PcPulse.apk (сборка из a4c2d22)
├── docs/screenshots/              картинки для README (desktop-*, android-*, ios-*)
├── tests/
│   ├── e2e_api.py                 сквозная проверка API
│   └── android_it.sh              ProtocolTest против живого агента
├── desktop/
│   ├── main.go                    запуск, один экземпляр, логи, связывание модулей
│   ├── go.mod, go.sum
│   ├── winres/                    winres.json и значки для ресурсов exe
│   ├── webui/
│   │   ├── embed.go               встраивает dist/
│   │   └── dist/                  index.html, app.js, app.css, i18n.js (без сборщика)
│   └── internal/
│       ├── server/
│       │   ├── agent.go           Agent: TLS-сервер, UDP-обнаружение, QR, сессии
│       │   ├── api.go             API для телефонов и WebSocket
│       │   ├── ui.go              локальный HTTP-сервер интерфейса ПК
│       │   ├── pairing.go         одноразовые коды и запросы «разрешить устройство»
│       │   ├── hub.go             pub/sub для SSE
│       │   ├── qr.go              QR в SVG
│       │   ├── logbuf.go          кольцевой буфер логов
│       │   └── goos.go
│       ├── metrics/
│       │   ├── collector.go       цикл сбора метрик и процессов, история
│       │   ├── live.go            формат строки помощника, интерфейс SensorSource
│       │   ├── sensors_windows.go распаковка и надзор за помощником
│       │   ├── sensors_other.go   имитация датчиков
│       │   ├── nvsmi.go           запасной источник GPU через nvidia-smi
│       │   ├── hwinfo.go          кэш описания железа
│       │   ├── edid.go, edid_sample.go, edid_test.go
│       │   ├── types.go           модели Snapshot, Proc и т. д.
│       │   └── admin_*.go, hide_*.go
│       ├── system/
│       │   ├── types.go           RawProc, ошибки, список защищённых процессов
│       │   ├── procs_windows.go / procs_other.go    список, kill, приоритет, suspend
│       │   ├── actions_windows.go / actions_other.go питание, медиа, буфер, скриншот, запуск
│       │   └── common.go          уменьшение картинки
│       ├── shell/
│       │   ├── manager.go         Manager (реализует server.Shell)
│       │   ├── manager_windows.go окно, трей, брандмауэр, автозапуск, повышение прав
│       │   ├── manager_other.go
│       │   └── assets/tray.ico
│       ├── config/config.go       настройки и сопряжённые устройства
│       ├── certs/certs.go         самоподписанный сертификат и отпечаток
│       └── netinfo/netinfo.go     IPv4-адреса, тип и ранг адаптера
├── sensors/
│   ├── Program.cs                 аргументы --info, --once, --interval
│   ├── Live.cs                    поток JSON-строк с датчиками
│   ├── CpuClock.cs                частоты по потокам из счётчиков Windows
│   ├── Info.cs                    разовое описание железа
│   ├── Json.cs, Wmi.cs
│   ├── PcPulse.Sensors.csproj, app.manifest (asInvoker)
├── android/
│   ├── build-android.sh, settings.gradle.kts, build.gradle.kts, gradle.properties
│   └── app/
│       ├── build.gradle.kts       versionName/Code из -PappVersion, -PappVersionCode
│       └── src/
│           ├── main/AndroidManifest.xml, res/
│           ├── main/java/app/pcpulse/mobile/
│           │   ├── App.kt             PcPulseApp, Controller, PairUi
│           │   ├── MainActivity.kt    тема, стек экранов (enum Screen)
│           │   ├── MonitorService.kt  фоновый сервис и уведомления
│           │   ├── data/              Models, PcClient, PcSession, Pairing, NetUtil, Store, Strings
│           │   └── ui/                theme/Theme.kt, components/{Common,Logo}.kt,
│           │                          screens/{Onboarding,Shell,Monitor,Tasks,Hardware,Control,Settings,Toast}.kt
│           └── test/java/app/pcpulse/mobile/ ProtocolTest.kt, ScreenshotTest.kt
└── ios/
    ├── project.yml                XcodeGen: цели PcPulse и PcPulseTests, ключи Info.plist
    ├── gen_strings.py             Strings.kt → PcPulse/Strings.swift
    ├── build-ios.sh, screenshots.sh
    ├── PcPulse/                   PcPulseApp, AppModel, Session, Client, Net, Models, Strings (генерируется),
    │                              Theme, Components, Format, Demo, Keyboard, Onboarding, MonitorView, TasksView,
    │                              HardwareView, ControlView, SettingsView, Assets.xcassets
    ├── PcPulseTests/ProtocolTests.swift
    └── PcPulseUITests/KeyboardTests.swift   клавиатура закрывается, прокрутка под статус-баром
```

Генерируются и не коммитятся: `desktop/internal/metrics/sensors.zip`, `desktop/rsrc_windows_*.syso`, `sensors/{bin,obj,out}/`, `ios/PcPulse.xcodeproj`, `ios/PcPulse/Info.plist`, `ios/{build,build-test,out,shots}/`.

---

## 3. Модули

### 3.1 Агент на ПК (`desktop/`)

**`main.go`**: флаги `--minimized` и `--takeover` (ожидание старого экземпляра после повышения прав). Второй запуск читает `instance.json` и вызывает `/ui/focus`. Дальше: конфиг → сертификат → `SensorSource` → `Collector` → `HWInfo` → `server.New` → `shell.New` → `StartNetwork`, `StartUI`, `mgr.Run`. Лог `logs/pcpulse.log`, при размере больше 2 МБ переименовывается в `.old`.

**`server.Agent`** (`agent.go`): `StartNetwork`/`StopNetwork` поднимают TLS (не ниже 1.2) на `0.0.0.0:порт`; если порт занят, пробуют следующие 19. `startDiscovery` отвечает на UDP-запрос `PCPULSE?1` данными `helloInfo`. `QRPayload` строит ссылку для QR (до 4 адресов). `onSnapshot`/`onProcs` рассылают данные сессиям и в UI. `KickDevice` разрывает сессии устройства.

**API телефонов** (`api.go`), по HTTPS; всё кроме `hello` и `pair` требует `Authorization: Bearer <token>`:

| Маршрут | Назначение | Разрешение в настройках |
|---|---|---|
| `GET /api/hello` | имя, id, версия, отпечаток, порт | — |
| `POST /api/pair` | `code, deviceId, deviceName, model` → `token, pc, perms` | — |
| `GET /api/ws` | WebSocket с метриками и процессами | — |
| `GET /api/info[?refresh=1]` | железо, разрешения, агент | — |
| `GET /api/state`, `/api/history`, `/api/processes` | снимок, история, процессы | — |
| `GET /api/process/{pid}` | подробности процесса | — |
| `POST /api/process/{pid}/{kill\|priority\|suspend\|resume}` | `tree` для kill, `level` для priority | `allowControl` |
| `POST /api/power` | `action`: lock, sleep, screen_off, hibernate, restart, shutdown, logoff, cancel; `delay` 0…3600 с | `allowPower` |
| `POST /api/media` | `key`: playpause, next, prev, stop, mute, voldown, volup; `repeat` | `allowMedia` |
| `GET /api/screenshot?w=&q=&monitor=` | JPEG | `allowScreenshot` |
| `GET`/`POST /api/clipboard` | текст (отдаётся не больше 100 000 байт) | `allowClipboard` |
| `POST /api/run` | `command` | `allowRun` (по умолчанию выкл.) |
| `POST /api/message` | `title, text` → показывается на ПК | — |
| `POST /api/unpair` | удалить это устройство | — |

Ошибки: JSON с полями `error` (код) и `message`. Коды сопряжения: `code_invalid`, `code_expired`, `busy`, `denied`, `approval_timeout`; прочие: `invalid_token`, `forbidden`, `protected`, `access_denied`, `not_found`.

**UI ПК** (`ui.go` + `webui/dist`): HTTP только на `127.0.0.1`, случайный порт и ключ на каждый запуск. Ключ в `?k=` меняется на cookie `pcp`; проверяется заголовок Host. Маршруты `/ui/`: `state`, `events` (SSE), `settings`, `pairing/refresh`, `device/{id}/{revoke,rename}`, `approval/{id}`, `firewall`, `firewall/fix`, `chrome`, `open`, `open-folder`, `admin-restart`, `driver/install`, `quit`, `info`, `history`, `logs`, `selftest`, `disconnect-all`, `focus`. Страницы интерфейса: connect, live, devices, hardware, diag, settings, about. Темы: aurora, midnight, cyber, emerald, sunset, ocean, amoled, light, а также system.

**`pairing.go`**: код из 20 символов (в QR) и ручной `XXXX-XXXX` из цифр. Одноразовый, меняется после попытки или по истечении срока; после 5 неверных вводов сгорает. `Approvals`: ожидающие запросы, на ответ 75 секунд.

**`metrics.Collector`**: `Run` снимает метрики с интервалом из настроек и хранит историю; `procLoop` раз в 2 с (или реже, по интервалу) собирает процессы, только если кто-то подписан (`WantProcs`). Данные: gopsutil + помощник датчиков; если помощник молчит больше 8 с, его данные не используются; без GPU от помощника берётся `nvidia-smi`.

**`helperSource`** (`sensors_windows.go`): распаковывает `sensors.zip` в `%LOCALAPPDATA%\PcPulse\sensors-<хэш>`, запускает `PcPulse.Sensors.exe --interval N`, читает JSON построчно, перезапускает (до 8 быстрых падений подряд). `HardwareInfo` запускает `--info` с таймаутом 90 с.

**`hwinfo.go` + `edid.go`**: кэш описания железа; мониторы дополняются разбором EDID (производитель, диагональ, родное разрешение, HDR, глубина цвета, диапазон частот).

**`system`**: защищены PID ≤ 4, сам PcPulse и системные процессы из `protectedNames`. `Kill(tree)` завершает сначала потомков.

**`shell.Manager`** (Windows): окно WebView2, без него браузер в режиме `--app`; трей; правило брандмауэра `PcPulse` через `netsh`; автозапуск через раздел реестра `Run`; перезапуск от администратора через `runas`.

### 3.2 Помощник датчиков (`sensors/`)

`Live.cs`: LibreHardwareMonitor (CPU, GPU, плата, накопители, батарея) и поток WMI (загрузка и VRAM GPU по процессам, термозона ACPI/счётчиков). `CpuClock.cs`: частота = базовая из реестра × `% Processor Performance`, по каждому потоку, без прав и драйвера. Нулевые значения датчиков отбрасываются. Выход: по одному JSON-объекту в строке. Завершается, когда родитель закрывает stdin. `Info.cs`: ОС, плата, CPU, GPU, модули RAM, диски, мониторы с EDID, сетевые адаптеры.

**Температура, мощность и частоты ядер CPU** читаются LHM 0.9.6 только через драйвер **PawnIO** (ставится отдельно) и при правах администратора. Поле `pawnio` → `sensors.driver`. Без датчика берётся термозона платы с пометкой `tempApprox` (клиенты пишут ≈). Установка: кнопка в UI ПК → `winget install --id namazso.PawnIO` в видимой консоли (без winget открывается pawnio.eu), затем `watchDriverInstall` перезапускает помощника. PawnIO проприетарный (freeware), в exe его не вкладывать.

### 3.3 Android

- **`Controller`** (`App.kt`): текущая `PcSession`, сопряжение (`startPair`, `startManual`, `retryPair`), `connect`/`forget`, реакция на смену сети.
- **`PcSession`**: цикл переподключения с задержкой до 15 с; перебор адресов (сначала своя подсеть); при неудаче поиск ПК по UDP-рассылке; WebSocket; история (300 точек); оповещения (пороги CPU/GPU, RAM ≥ 95 %, не чаще раза в 2 минуты); 401 → состояние `REMOVED`.
- **`PcClient` / `Http`**: OkHttp, доверяет ровно одному сертификату по отпечатку.
- **`Pairing`**: `QrParser`, `preflight` (нет сети, мобильный интернет), `classify` (ошибка → понятная причина), `fetchFingerprint` для ручного ввода.
- **`NetUtil.kt`** (`NetWatcher`): тип сети, IP, проверка подсети.
- **`Store`**: SharedPreferences `pcpulse`: настройки и список ПК.
- **`MonitorService`**: необязательный foreground-сервис с живыми цифрами и уведомлениями о перегреве.
- Экраны: WELCOME, SCAN, MANUAL, PAIRING, MAIN (вкладки: монитор, задачи, железо, управление, настройки), DIAG, ABOUT.
- Строки ru/en в `data/Strings.kt`. Это источник и для iOS.

### 3.4 iOS

- **`AppModel`**: настройки и список ПК в `UserDefaults`, активная сессия, тосты. Аргументы `-demo -tab N -theme X -lang L` включают демо-данные для скриншотов.
- **`PcSession`** (`Session.swift`): аналог Android, **без UDP-поиска**.
- **`PcClient` / `PinDelegate`** (`Client.swift`): URLSession с проверкой отпечатка; WebSocket по `wss`.
- **`Net.swift`**: `NetWatcher` (NWPathMonitor + getifaddrs), `QrParser`, `Pairing`.
- **Клавиатура** (`Keyboard.swift`): кнопка «Готово» над клавиатурой (`keyboardDoneButton`, на корне и листе ручного ввода) и закрытие тапом мимо поля (`KeyboardDismisser`).
- **Фонового мониторинга нет.**
- `Strings.swift` руками не править: менять `Strings.kt` и запускать `python3 ios/gen_strings.py`.

---

## 4. Связи

```mermaid
flowchart LR
  subgraph PC["Windows ПК"]
    S[PcPulse.Sensors.exe] -- JSON по stdout --> H[helperSource]
    H --> C[Collector]
    OS[gopsutil / WinAPI] --> C
    C --> A[server.Agent]
    A -- HTTP+SSE, 127.0.0.1 --> UI[webui в WebView2]
    A --> SH[shell.Manager]
    A --> SYS[system: процессы и действия]
    CFG[(config.json)] --- A
  end
  A -- HTTPS + WebSocket :47821 --> P[Android / iOS]
  P -- UDP PCPULSE?1, только Android --> A
```

**Сопряжение:** ПК показывает QR → телефон проверяет свою сеть → `GET /api/hello` по адресам из QR (сертификат сверяется с `f`, id с `id`) → `POST /api/pair` с кодом → ПК спрашивает «разрешить?» (если включено) → телефон получает токен и сохраняет ПК.

**Живые данные:** телефон открывает `/api/ws` и шлёт `{"op":"sub","metrics":true,"procs":<bool>}`. Сервер шлёт сообщения с `t`: `hello`, `m` (метрики), `p` (процессы). Есть `op: ping` → `t: pong`. Медленному клиенту кадры отбрасываются.

**Протокол реализован трижды** (Go, Kotlin, Swift). Изменение модели или маршрута требует правки в `desktop/internal/metrics/types.go` или `server/api.go`, в `android/.../data/{Models,PcClient}.kt` и в `ios/PcPulse/{Models,Client}.swift`, а для метрик ещё и в `webui/dist/app.js`.

---

## 5. Данные и настройки

### Формат QR

`pcpulse://pair?v=1&id=<id ПК>&n=<имя>&p=<порт>&h=<ip1,ip2>&f=<отпечаток>&c=<одноразовый код>`

Отпечаток: SHA-256 от DER сертификата, base64url без `=`.

### Файлы на ПК (папка `UserConfigDir()/PcPulse`)

| Файл | Содержимое |
|---|---|
| `config.json` | настройки, сопряжённые устройства (хранится только хэш токена), id ПК |
| `agent-cert.pem`, `agent-key.pem` | ECDSA P-256 на 10 лет; пересоздаётся за 90 дней до конца срока (после этого телефоны надо сопрягать заново) |
| `instance.json` | порт и ключ UI запущенного экземпляра |
| `logs/pcpulse.log` | лог |

### Настройки ПК (`config.Settings`)

`language` (en/ru, по умолчанию en), `theme` (aurora), `accent`, `pcName`, `port` (47821), `qrLifetimeSec` (180; 30…3600), `requireApproval` (true), `allowControl`, `allowPower`, `allowScreenshot`, `allowMedia`, `allowClipboard` (все true), `allowRun` (false), `minimizeToTray` (true), `startWithWindows` (false), `updateIntervalMs` (1000; 500…5000), `advancedSensors` (true), `discovery` (true), `keepAwake` (false), `animations` (true), `tempUnit` (C/F), `adapterPref`, `compact`.

### Настройки телефона

`deviceId`, `theme`, `lang`, `fahrenheit`, `keepScreenOn`, `haptics`, `alertsOn`, `cpuLimit` (90), `gpuLimit` (85), `activePc`, `pcs`; только Android: `bgMonitor`.

Сохранённый ПК (`SavedPc`): `id, name, hosts, port, fp, token, lastConnected, lastHost`.

### Переменные окружения и секреты (только имена)

- Сборка: `VERSION`, `VERSION_CODE`, `GOWINRES`, `DOTNET_ROOT`, `ANDROID_HOME`.
- Тесты: `PCPULSE_QR`, `PCPULSE_SHOTS`.
- Secrets в GitHub Actions: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`. Заданы ли они: не проверено.

---

## 6. Решения

| Решение | Почему |
|---|---|
| Агент на Go без CGO | один exe, кросс-сборка с Linux |
| Датчики отдельным процессом на C# | LibreHardwareMonitor это .NET-библиотека; падение помощника не роняет агент |
| Самоподписанный сертификат и закрепление отпечатка из QR | в локальной сети нет доверенного CA; личность ПК доказывает отпечаток, а не имя хоста |
| Одноразовый код и подтверждение на ПК | посторонний в той же сети не сможет сопрячься |
| UI на vanilla JS без сборки | простое встраивание в exe |
| APK без нативного кода | один универсальный файл для всех архитектур |
| IPA без подписи | нет платного аккаунта Apple; ставится через AltStore, Sideloadly, TrollStore |
| ATS в iOS разрешает произвольные соединения | самоподписанный сертификат на IP-адресе |
| Строки iOS генерируются из Android | одинаковые тексты |
| iOS в CI на `macos-15-intel` | arm64-раннер не выделялся |
| Релиз не зависит от успеха iOS-задачи | macOS-раннеры бывают недоступны |
| Язык по умолчанию английский | просьба владельца |

### Договорённости по репозиторию

- Коммиты от имени `FUJAKEY` (noreply-адрес GitHub), без строк `Co-Authored-By` и `Claude-Session`: так просил владелец.
- Есть и ветка, и тег с именем `1.0.0`, поэтому пушить явно: `git push origin refs/heads/1.0.0:refs/heads/1.0.0`.
- PR не создавать без просьбы.
- Владельцу отвечать по-русски.

---

## 7. Статус

### Сделано

- Агент Windows, приложения Android и iOS, CI и релизы, README на английском.
- Релизы на GitHub: `v1.0.0` (exe, apk, суммы), `v1.1.0` (exe, apk, ipa, суммы).
- CI на `7245693` прошёл: 8 модульных и 4 UI-теста iOS (клавиатура закрывается), Windows и Android собраны. Релиза с этими исправлениями ещё нет.

### Не проверено

- Работа `PcPulse.exe` на настоящей Windows (датчики, трей, брандмауэр, действия питания).
- Android и iOS на физических телефонах; сопряжение iOS с настоящим ПК.

### Замечания по коду (найдены чтением, на устройствах не воспроизводились)

1. `api.go`, `handlePower`: для sleep, hibernate, logoff, screen_off ответ уходит до действия, поэтому их ошибки видны только в логе ПК.
2. `api.go`, `requireAuth`: лишний повторный `return` (на работу не влияет).
3. `agent.go`, `updateProcDemand`: пустая функция; спрос на процессы считается в `session.setProcs`.
4. `POST /api/run` передаёт строку в `cmd /C start`: при включённом `allowRun` сопряжённый телефон может выполнить на ПК что угодно. По умолчанию выключено.
5. Ручное сопряжение (без QR) доверяет отпечатку с первого соединения, перехват в этот момент теоретически возможен.
6. Если секреты подписи Android не заданы, CI подписывает одноразовым ключом и обновление поверх установленного приложения не пройдёт.
7. `dist/` содержит сборку из `a4c2d22`; свежие файлы лежат в Releases.

### Возможные следующие шаги

- Проверить на реальной Windows и телефонах.
- Проверить на ноутбуке с i3-10110U, что после установки PawnIO появились температура, мощность и частоты.
- UDP-поиск и фоновые уведомления в iOS.
