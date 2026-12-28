# <img src="assets/kawahari-logo.svg" width="32" height="32" align="absmiddle" alt="Kawahari logo" /> Kawahari (川針)

[![License: MIT](https://img.shields.io/badge/license-MIT-52B030.svg)](LICENSE)
[![Android 10+](https://img.shields.io/badge/Android-10%2B%20(API%2029%2B)-3DDC84.svg)](app/build.gradle.kts)
[![Kotlin 2.0](https://img.shields.io/badge/Kotlin-2.0-7F52FF.svg)](gradle/libs.versions.toml)
[![CI](https://github.com/z1d0v/kawahari/actions/workflows/android-ci.yml/badge.svg)](https://github.com/z1d0v/kawahari/actions/workflows/android-ci.yml)
[![Release](https://img.shields.io/github/v/release/z1d0v/kawahari?color=52B030)](https://github.com/z1d0v/kawahari/releases)

An open-source, offline-first Android navigation app built to work **directly on your phone** as a private everyday replacement for Google Maps, Waze, or Organic Maps — and optionally as a **locked-pocket `864×320` TFT instrument-dash companion** for compatible mySPIN 2.0.9 motorcycles (such as the 2022–2026 Kawasaki Ninja H2 SX / SE).

| Capability | Kawahari (川針) | Stock SPIN / Sygic | Phone-Mount Car Nav |
| :--- | :---: | :---: | :---: |
| **Native `60 fps` `864×320` TFT Mirroring** | ✅ | ✅ | ❌ |
| **Works Locked in Jacket Pocket** | ✅ | ❌ (screen must stay on) | ❌ (phone exposed on bars) |
| **Auto-Wake on Ignition** | ✅ | ⚠️ Manual | ❌ |
| **Free Worldwide Offline Maps & Curvy Routing** | ✅ | ❌ Paid subscription | ⚠️ Highway-biased |
| **Ride & Walk Navigation (No Bike Required)** | ✅ | ❌ | ✅ |
| **Handlebar Zoom, Favorites & Quick Menus** | ✅ | ⚠️ Limited | ❌ |
| **Live ECU Telemetry, KECS & 19 L Tank Reserve** | ✅ | ❌ | ❌ |
| **8 Languages & Metric / Imperial Units** | ✅ | ✅ | ✅ |
| **Zero Ads, Accounts, or Tracking** | ✅ | ❌ | ❌ |

> **Independent & ECU Read-Only Safe:** Kawahari is an independent open-source project and is not affiliated with, endorsed by, or sponsored by Kawasaki Motors or Robert Bosch GmbH. Powertrain, riding-mode, and KECS suspension write opcodes do not exist anywhere in the codebase (enforced by CI tests), optional clock sync runs strictly while stationary without altering cluster units, and your bike's VIN is never stored, logged, or transmitted.

---

## Previews

| Night Guidance (`864×320` TFT) | Day Guidance (`864×320` TFT) |
| :---: | :---: |
| ![Night Guidance on TFT](docs/screenshots/tft-guidance-night.png) | ![Day Guidance on TFT](docs/screenshots/tft-guidance-day.png) |

| High-Contrast Sun (`864×320` TFT) | Handlebar Quick Menu (`864×320` TFT) |
| :---: | :---: |
| ![High-Contrast Sun TFT](docs/screenshots/tft-guidance-sun.png) | ![Handlebar Quick Menu](docs/screenshots/tft-ready-menu.png) |

<p align="center">
  <img src="docs/screenshots/phone-plan-night.png" width="300" alt="Kawahari phone route planning interface" />
</p>

---

## Highlights

- **Everyday Ride & Walk Navigation:** Fast map-first planning (Light / Dark / System), offline curvy motorcycle routing (`Fastest`, `Curvy`, `Extra Curvy`, plus configurable round-trip loops), offline walking routing (`Direct`, `Scenic`, `No Stairs`), 60 FPS compass cone on foot, pocket walking haptics, **Park & Walk** last-mile handoff, GPX import/export, and Google Maps / `geo:` share links.
- **Locked-Pocket `60 fps` TFT Dash:** Direct Bluetooth RFCOMM → Wi-Fi Direct → TCP link with automatic ignition wake, calibrated Day / Night / High-Contrast Sun map styles, slim directional katana pointer, rally curve pace-notes, directional speed cameras, and 19 L tank range alerts.
- **Glove-First Handlebar Controls:** Smooth `▲`/`▼` live map zoom with auto-zoom return, wrap-around **Quick Menu** (`Favorites`, `Next fuel`, `Detour`, `Quick loop`, `Map theme`, `Voice guidance`, `End route`), and full hardware Back (`↩`) support.
- **Bike Telemetry & Zero-VIN Diagnostics:** Live RPM, gear, speed, fuel bars, and range, plus persisted read-only **Mode, Powertrain & KECS** setup (with automatic Base mechanical vs SE KECS detection), odometer, shift-lamp RPM, TPMS, battery voltage, automatic stationary clock sync, and privacy-trimmed GPX trip recording.
- **Worldwide Ready — 8 Languages & Metric / Imperial Units:** Native UI, spoken voice guidance, TFT menus, and OSM map labels in **English, Spanish, French, Italian, Japanese, Portuguese (PT), Portuguese (BR), and German**. Supports **Auto (Bike)**, **Metric**, **US (`mi`/`ft`/`mph`/`°F`)**, and **UK (`mi`/`yd`/`mph`/`°C`)**, automatically matching the connected bike's cluster units.
- **Multi-OEM & Self-Hosted Ready:** Wi-Fi Direct discovery retries and battery-optimization guidance for Samsung OneUI, Xiaomi HyperOS, and OnePlus, plus turnkey self-hosted Photon geocoding and CDN pack publishing (`infra/`).

---

## What the Name Means

**Kawahari (川針)** combines **川** (*kawa*, river — a subtle nod to the historic River Mark) with **針** (*hari*, needle — the precision blade of a touring compass).

---

## Install

### Download APK (GitHub Releases / Obtainium)

Download `kawahari-<version>.apk` and `SHA256SUMS.txt` from [GitHub Releases](https://github.com/z1d0v/kawahari/releases/latest) (or track the repository directly in **Obtainium**):

```bash
sha256sum -c SHA256SUMS.txt --ignore-missing
adb install -r kawahari-*.apk
```

### Quick Start

1. Open **Kawahari** — it launches directly onto the map and downloads your local offline routing region automatically.
2. Search any town, street, business, or fuel stop (or tap the map), switch between **Ride** and **Walk**, and tap **Start Ride** / **Start Walk** for standalone phone navigation.
3. Open **Settings (`⚙`)** to pick your language, units (`Auto (Bike)` / `Metric` / `US` / `UK`), theme, audio output, or additional global offline regions.
4. *(Optional — Compatible Bike TFT)* Pair your bike once in Android Bluetooth settings, make sure **Phone Hotspot is OFF** (and disconnect from home Wi-Fi while leaving Wi-Fi ON), then open **Cockpit** and tap **Connect** (enable **Auto-Wake** for hands-free pocket reconnection on ignition).

### Build From Source

Requires JDK 17 and Android SDK 35:

```bash
# Run all unit tests (routing, guidance, units, 8 languages, protocol, read-only safety)
./gradlew test

# Build open-source release APK (foss) or Google Play release bundle (play)
./gradlew :app:assembleFossRelease
./gradlew :app:bundlePlayRelease

# Optional: desktop 864×320 dash simulator
python3 tools/fake-dash/fake_dash.py
```

---

## Project Layout & Docs

```text
kawahari/
├── app/                # Compose UI, 8-language resources, foreground service, GNSS, TTS, stores
├── core/model/         # Immutable state, unit conversion, 8-language TFT & voice phrasebooks
├── dash/
│   ├── link/           # Read-only mySPIN 2.0.9 link (BT RFCOMM -> Wi-Fi Direct -> TCP)
│   └── render/         # 864×320 Canvas + offscreen 60 fps MapLibre GPU renderer
├── nav/
│   ├── engine/         # Guidance engine, route snapping, curve warnings, handlebar state machine
│   └── data/           # Embedded BRouter, hybrid/self-hosted geocoder, CDN pack downloader
├── infra/              # Self-hosted Photon Docker + Caddy stack & R2/S3 CDN setup
├── tools/              # Offline region compiler, CDN catalog publisher & fake-dash simulator
└── docs/               # Model compatibility, Play Store guide, checklists & screenshots
```

- [Changelog](CHANGELOG.md) — release history
- [Model-Year & Regional Compatibility](docs/MODEL_COMPATIBILITY.md) — 2022–2026 Base vs SE, US/EU/UK/JP, and multi-OEM Android notes
- [Privacy Policy](PRIVACY.md) — local-first storage and network behavior
- [Play Store & Self-Hosted Guide](docs/PLAY_STORE_GUIDE.md) — commercial `play` flavor and infrastructure checklist
- [Third-Party Notices](NOTICE) — open-source library, map data, and font attributions

---

## Privacy & Safety FAQ

**Can Kawahari modify my bike's riding modes, ECU, or KECS settings?**  
**No.** Riding-mode, powertrain, and KECS write opcodes do not exist in the app and are blocked by automated CI tests. Automatic clock/date sync runs only while stopped (`0 km/h`), copies all other cluster fields verbatim, and can be toggled off in **Settings**.

**What data leaves my phone?**  
With offline packs installed, maps, routing, search, and camera alerts work completely offline. Online lookups send only anonymous map/search requests with no accounts, analytics, or tracking. Favorites, routes, trip logs, and bike diagnostics stay strictly on-device (and VIN is never stored).

---

## License

Released under the [MIT License](LICENSE). Map data © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright).
