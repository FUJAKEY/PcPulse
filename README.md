<div align="center">

<img src="assets/icon-256.png" width="120" alt="PcPulse logo" />

# PcPulse

**Your Windows PC in your pocket.**
Live CPU / GPU load, clocks and temperatures, a full task manager and remote control — on your **Android** phone or **iPhone**, over your local network.

[![Release](https://img.shields.io/github/v/release/FUJAKEY/PcPulse?style=for-the-badge&color=7c5cff)](https://github.com/FUJAKEY/PcPulse/releases)
![Windows](https://img.shields.io/badge/Windows-10%20%2F%2011-22d3ee?style=for-the-badge&logo=windows&logoColor=white)
![Android](https://img.shields.io/badge/Android-8.0%2B-34d399?style=for-the-badge&logo=android&logoColor=white)
![iOS](https://img.shields.io/badge/iOS-16%2B-a78bfa?style=for-the-badge&logo=apple&logoColor=white)
![No cloud](https://img.shields.io/badge/cloud-none-fbbf24?style=for-the-badge)

</div>

<p align="center">
  <img src="docs/screenshots/android-overview.png" alt="PcPulse for Android" />
</p>

---

## Contents

[How it works](#-how-it-works) · [Features](#-features) · [Screenshots](#-screenshots) · [Install](#-install--quick-start) · [Security](#-security) · [Troubleshooting](#-troubleshooting) · [Build from source](#-build-from-source) · [Releases](#-automatic-releases) · [Repository layout](#-repository-layout)

## ✨ How it works

1. **Run `PcPulse.exe` on your PC.** A window opens with a **QR code** and step-by-step instructions.
2. **Connect your phone to the same Wi-Fi network** as the PC and open the PcPulse app.
3. **Scan the QR code** and tap *Allow* on the PC. Done — the phone now shows everything live.

If the phone is on another network, on mobile data, behind a VPN, or the network changed, the app tells you exactly what is wrong and suggests to *check which network you are on and try a new QR code*.

## 🚀 Features

### 📱 Mobile apps (Android & iOS)

The Android app is the reference client; the **iPhone / iPad app** (SwiftUI) offers the same live monitor, task manager, hardware info, remote control, 8 themes and connection doctor. Differences on iOS: no background-monitoring notification (iOS suspends apps), and no automatic re-discovery of a PC whose IP changed (UDP broadcast needs an Apple-restricted entitlement) — just scan the QR code again.

| | |
|---|---|
| **Live monitor** | CPU and GPU **load in % and in MHz**, temperatures, power draw, fan speeds, VRAM, per-core load, 5-minute history graphs |
| **Memory & storage** | RAM used / free / page file, drives with fill level, read/write speed, temperature and SSD life |
| **Task manager** | Search, sort by **CPU / GPU / RAM / name / PID**, group by program, **end task / end process tree**, change priority, suspend / resume; per-process CPU, GPU, RAM and VRAM usage |
| **Hardware info** | CPU, GPUs + drivers, RAM modules, disks and health, **full monitor details** (model, size, resolution, refresh rate, HDR, colour depth, production date — read from EDID), OS, motherboard, BIOS |
| **Remote control** | Lock, sleep, hibernate, restart, shut down (with timer), cancel · volume & media keys · **PC screenshots** (per monitor, pinch-to-zoom, save / share) · clipboard sync · pop-up message on the PC · launch programs (off by default) |
| **Connection doctor** | Detects *no Wi-Fi / mobile data / different subnet / VPN / certificate mismatch / expired code / denied / timeout* and shows what to check; built-in network diagnostics; automatic reconnect and PC re-discovery if its IP changes |
| **Personalisation** | 8 themes (Aurora, Midnight, Cyberpunk, Emerald, Sunset, Ocean, AMOLED, Light), English / Russian, °C / °F, overheating alerts, optional background notification with live stats, multiple PCs |

### 🖥️ Windows app

* Beautiful glass-style window with **9 themes** (incl. *System*) and a custom accent colour, English / Russian
* **Connect** page: QR code that auto-refreshes, manual code `XXXX-XXXX`, detected network adapters, step-by-step instructions and a *Can't connect?* checklist
* **Live monitor**, **Hardware**, **Devices** (rename / revoke phones), **Diagnostics** (adapters, self-test, sensors, log) and **Settings**
* Fine-grained permissions: process control, power, screenshots, media keys, clipboard, launching programs
* Tray icon, start with Windows, one-click Windows Firewall rule, run-as-administrator restart and a one-click sensor driver install (both needed for CPU temperature)

## 🖼️ Screenshots

<table>
  <tr>
    <td><img src="docs/screenshots/desktop-connect.png" alt="Connect page with QR code" /></td>
    <td><img src="docs/screenshots/desktop-live.png" alt="Live monitor" /></td>
  </tr>
  <tr>
    <td align="center"><sub><b>Connect</b> — QR code and instructions</sub></td>
    <td align="center"><sub><b>Live monitor</b></sub></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/desktop-hardware.png" alt="Hardware page" /></td>
    <td><img src="docs/screenshots/desktop-settings.png" alt="Settings" /></td>
  </tr>
  <tr>
    <td align="center"><sub><b>Hardware</b></sub></td>
    <td align="center"><sub><b>Settings</b></sub></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/desktop-cyber.png" alt="Cyberpunk theme" /></td>
    <td><img src="docs/screenshots/desktop-light.png" alt="Light theme" /></td>
  </tr>
  <tr>
    <td align="center"><sub><b>Cyberpunk</b> theme</sub></td>
    <td align="center"><sub><b>Light</b> theme</sub></td>
  </tr>
</table>

<p align="center">
  <img src="docs/screenshots/android-themes-and-warnings.png" alt="Android themes and connection warnings" /><br/>
  <sub>Android: Cyberpunk and Light themes, settings with theme picker, and the connection warnings (different network / offline).</sub>
</p>

<p align="center">
  <img src="docs/screenshots/ios-overview.png" alt="PcPulse for iPhone" /><br/>
  <sub>iPhone: monitor, task manager, hardware, control and settings (iOS Simulator).</sub>
</p>

<p align="center">
  <img src="docs/screenshots/ios-themes.png" alt="PcPulse for iPhone: themes and languages" /><br/>
  <sub>iPhone: Cyberpunk and Light themes, Russian localisation.</sub>
</p>

> The iOS app is built and unit-tested in CI and its screens are rendered in the iOS Simulator, but it has not been run on a physical iPhone against a real PC yet — please report problems in the issues.

> The screenshots are rendered from development builds with **sample / simulated data**; real values come from your PC's sensors.

## 📦 Install & quick start

1. Download **`PcPulse.exe`** and **`PcPulse.apk`** (Android) or **`PcPulse.ipa`** (iPhone) from the [latest release](https://github.com/FUJAKEY/PcPulse/releases/latest).
2. **PC:** run `PcPulse.exe` (Windows 10/11, x64). No installer needed.
   * Windows SmartScreen may warn because the file is not signed by a publisher → *More info → Run anyway*.
   * If Windows Firewall asks, allow **private networks** (or press *Fix* on the Connect page).
3. **Phone:** install `PcPulse.apk` (Android 8.0+, universal — works on arm64, armeabi-v7a, x86 and x86_64). Allow installing from your browser/file manager when asked.
   **iPhone / iPad:** `PcPulse.ipa` (iOS 16+) is **unsigned** — Apple does not allow installing unsigned apps by tapping. Install it with [AltStore](https://altstore.io), [Sideloadly](https://sideloadly.io) (they sign it with your own Apple ID; free accounts must re-sign every 7 days) or [TrollStore](https://github.com/opa334/TrollStore). When the app asks, allow **Camera** (QR scanning) and **Local Network** (talking to your PC).
4. Put both devices on the **same Wi-Fi** and turn off VPN / mobile data on the phone.
5. In the app tap **Connect a PC**, scan the QR code on the PC screen and press **Allow** on the PC.

> **CPU temperature, power and core clocks** need two things on Windows: PcPulse running **as administrator** and the free [PawnIO](https://pawnio.eu/) sensor driver, which LibreHardwareMonitor uses to read the processor. Both are one click away on the *Diagnostics* page (the driver is installed with `winget`). Without them PcPulse shows the board's thermal zone, marked with ≈, when the PC has one.

## 🔒 Security

* Everything stays on your **local network** — no cloud, no accounts, no telemetry.
* The API is served over **HTTPS with a self-signed certificate**. The certificate's **SHA-256 fingerprint is embedded in the QR code**, and the phone accepts *only* that certificate (certificate pinning).
* The QR code carries a **one-time pairing code**: it expires (3 minutes by default), is single-use, and 5 wrong attempts burn it. By default every new device must be **approved on the PC**.
* Device tokens are stored on the PC only as **SHA-256 hashes** and can be revoked any time on the *Devices* page.
* Dangerous features can be switched off individually in the PC app; *Launch programs* is **disabled by default**.
* When you connect **manually** (without the QR code) the certificate fingerprint is learned on first connect (trust on first use) — prefer the QR code.

## 🩺 Troubleshooting

| Symptom | What to check |
|---|---|
| *"Phone and PC are on different networks"* | Both devices must be on the same Wi-Fi / router. The app shows both IP addresses so you can compare them |
| *"The computer does not answer"* | PcPulse is running · Windows Firewall allows it (press *Fix* on the Connect page) · guest Wi-Fi / **client isolation** is off · VPN is off |
| *"QR code expired"* / *"Invalid code"* | Codes are single-use. Press **New QR code** on the PC and scan again |
| *"Certificate mismatch"* | You scanned a QR from another PC, or something on the network is intercepting traffic. Refresh the QR and rescan |
| CPU temperature / power shows "—" | Run PcPulse **as administrator** and install the sensor driver (*Diagnostics → Install driver*). Some anti-cheats (e.g. FACEIT) block the driver |
| Integrated GPU shows no temperature or clock | Windows does not report them for integrated graphics; it shares the chip with the CPU |
| Antivirus warning | Hardware sensor tools and their drivers ([LibreHardwareMonitor](https://github.com/LibreHardwareMonitor/LibreHardwareMonitor), PawnIO) are occasionally flagged by security software |

## 🛠️ Build from source

```bash
# Windows app (Linux / macOS / Windows with git-bash): Go ≥ 1.24, .NET SDK 8, zip
build/build-windows.sh                 # -> dist/PcPulse.exe

# Android app: JDK 17+, Android SDK 35, Gradle 8.x
android/build-android.sh               # -> dist/PcPulse.apk  (creates a local signing key on first run)

# iOS app (macOS + Xcode 16 + XcodeGen): unsigned IPA for sideloading
VERSION=1.0.0 ios/build-ios.sh          # -> ios/out/PcPulse.ipa

# Tests
cd desktop && go test ./...
tests/e2e_api.py <agent config dir>    # API end-to-end test against a dev agent (Linux build)
tests/android_it.sh <agent config dir> # Android client protocol tests against a live agent
```

The Windows app is cross-compiled — it is pure Go (no CGO) plus a small C# helper (`sensors/`) that reads hardware sensors through LibreHardwareMonitor and WMI.

## 🤖 Automatic releases

`.github/workflows/release.yml` builds `PcPulse.exe`, a signed universal `PcPulse.apk` and an unsigned `PcPulse.ipa` (macOS runner; unit tests + simulator screenshots run there too) and publishes a GitHub Release with checksums:

```bash
git tag v1.1.0 && git push origin v1.1.0      # version number is taken from the tag
```

To keep APK updates installable, always sign with the same key. Add these repository secrets (*Settings → Secrets and variables → Actions*):

| Secret | Value |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | `base64 -w0 pcpulse-release.jks` |
| `ANDROID_KEYSTORE_PASSWORD` | keystore password |
| `ANDROID_KEY_ALIAS` | key alias (e.g. `pcpulse`) |
| `ANDROID_KEY_PASSWORD` | key password (if different) |

Without the secrets the workflow signs with a throw-away key (and prints a warning): such an APK installs fine but cannot update builds signed with another key.

## 🗂️ Repository layout

```
desktop/   Go agent (API server, collectors, QR pairing, tray) + web UI of the PC window
sensors/   C# helper — LibreHardwareMonitor + WMI sensors, hardware inventory, EDID
android/   Kotlin + Jetpack Compose client (CameraX + ZXing for QR, OkHttp with certificate pinning)
ios/       SwiftUI client (AVFoundation QR scanner, URLSession with certificate pinning), XcodeGen project, tests
assets/    logo and icons
build/     build scripts      tests/   end-to-end tests      docs/   screenshots
```

<div align="center"><sub>Made with care for tinkerers who like to see what their PC is doing. ⚡</sub></div>
