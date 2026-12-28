# <img src="assets/kawahari-logo.svg" width="32" height="32" align="absmiddle" alt="Kawahari logo" /> Kawahari (川針)

[![License: MIT](https://img.shields.io/badge/license-MIT-52B030.svg)](LICENSE)
[![Android API 29+](https://img.shields.io/badge/Android-10%2B%20(API%2029%2B)-3DDC84.svg)](app/build.gradle.kts)
[![Kotlin 2.0](https://img.shields.io/badge/Kotlin-2.0-7F52FF.svg)](gradle/libs.versions.toml)
[![CI](https://github.com/z1d0v/kawahari/actions/workflows/android-ci.yml/badge.svg)](https://github.com/z1d0v/kawahari/actions/workflows/android-ci.yml)
[![Release](https://img.shields.io/github/v/release/z1d0v/kawahari?include_prereleases&color=52B030)](https://github.com/z1d0v/kawahari/releases)

An open-source, offline-first Android navigation app — built to work **directly on your phone** as a free, private replacement for Waze, Google Maps, or Organic Maps, **and** as a locked-pocket `864×320` TFT instrument-dash companion for the **Kawasaki Ninja H2 SX SE** (2022+).

### Core Focus

Kawahari is built around three goals:

1. **Everyday Standalone Navigation (Ride & Walk, No Bike Required)** — Use Kawahari straight on your phone while walking, driving, or riding any bike. Free OpenStreetMap vector maps (offline packs + online fallback), instant multilingual search, 1-tap **Ride | Walk** routing (`Fastest`, `Curvy`, `Extra Curvy` + offline `Direct` / `Scenic` walking with `No Stairs`), 60 FPS compass viewing cone on foot, eyes-up walking pocket haptics, Park & Walk last-mile bike handoff, speed cameras, Home/Work/Favorites, GPX import/export, and **zero ads, zero accounts, and zero tracking**.
2. **Reliable, Automated H2 SX Dash Connection** — Optional read-only integration for the Ninja H2 SX SE that eliminates the hiccups, manual pairing loops, and screen-on requirement of stock Kawasaki SPIN / Rideology. Wakes on ignition, runs a direct RFCOMM → Wi-Fi Direct → TCP handshake, and mirrors to the `864×320` TFT while your phone stays **locked safely in your jacket**.
3. **Gather Real Info & Telemetry From the Bike** — When linked to an H2 SX SE, continuously reads live and diagnostic bike data (RPM, gear, wheel speed, supercharger boost, throttle, lean angle, fuel level & 19 L tank arrival reserve, coolant temperature, battery voltage, total odometer, service reminders, ECU fault codes, and dash firmware/part info), with optional high-precision trip recording & CSV/GPX export.

| Capability | Kawahari (川針) | Stock Kawasaki SPIN / Sygic | Car Nav on Bar Mount (Waze / Maps) |
| :--- | :---: | :---: | :---: |
| **Native `864×320` H2 SX TFT Dash** | ✅ | ✅ | ❌ |
| **Works with Phone Locked in Pocket** | ✅ | ❌ (screen must stay on) | ❌ (phone exposed on bars) |
| **Automatic Ignition Wake & Reconnect** | ✅ | ⚠️ Manual / fragile | ❌ |
| **100% Free Offline Maps & Curvy Routing** | ✅ | ❌ Paid subscription | ⚠️ Highway / car-biased |
| **Left Handlebar Controls & Quick Menus** | ✅ | ⚠️ Limited | ❌ |
| **Live H2 SX Telemetry & 19 L Tank Reserve** | ✅ | ❌ | ❌ |
| **Share Pins from Google Maps / Waze** | ✅ | ❌ | ✅ |
| **Zero Ads, Zero Tracking, Open Source** | ✅ | ❌ | ❌ |

> **Unofficial & ECU Read-Only Safe:** Kawahari is an independent open-source project, not affiliated with or endorsed by Kawasaki or Bosch. Powertrain, riding-mode, and KECS suspension write opcodes (`0x00060000`) **do not exist anywhere in the codebase** (enforced by CI unit tests), automatic clock/date sync (`0x000D0000`, toggleable in Settings) is strictly stationary + field-validated, and your bike's VIN is never stored, logged, or transmitted.

---

## Screenshots & Dash Views

| Night Guidance (`864×320` TFT) | Day Guidance (`864×320` TFT) |
| :---: | :---: |
| ![Night Guidance on H2 SX TFT](docs/screenshots/tft-guidance-night.png) | ![Day Guidance on H2 SX TFT](docs/screenshots/tft-guidance-day.png) |

| High-Contrast Sun (`864×320` TFT) | Handlebar Quick Menu (`864×320` TFT) |
| :---: | :---: |
| ![Sun High-Contrast TFT](docs/screenshots/tft-guidance-sun.png) | ![Handlebar Ready Menu](docs/screenshots/tft-ready-menu.png) |

<p align="center">
  <img src="docs/screenshots/phone-plan-night.png" width="320" alt="Kawahari phone route planning interface" />
</p>

---

## Features

- **Locked-Pocket H2 SX Dash Mirroring:** Direct Bosch mySPIN `2.0.9` link (Bluetooth RFCOMM → Wi-Fi Direct → TCP) owned by a wake-locked foreground service with automatic Bluetooth ignition wake.
- **Offline Curvy Motorcycle Routing:** Embedded BRouter engine with 3 motorcycle profiles (**Fastest**, **Curvy**, **Extra Curvy**), 80 km curvy loops, SRTM elevation & twistiness sparklines, and worldwide `5°×5°` `.rd5` offline sector downloads with seamless cross-border tile merging.
- **Map-First Phone UI (Light / Dark / System):** Live GPS pointer, Center-on-Me, `+`/`−` zoom, auto-appearing compass, map-tap place preview cards, multilingual OpenStreetMap live + offline search (English & local names), Quick Categories (`Fuel`, `Viewpoints`, `Cafés`, `Parking`, `Food`), Home/Work/Favorites, Recent Picks, and toggleable business POIs.
- **GPX, Share-to-Kawahari & Multi-Waypoint Shaping:** Import `.gpx` routes from Kurviger, Calimoto, or WhatsApp, share Google Maps / `geo:` pins straight into Kawahari, shape via-points on the map, and bookmark favorite rides.
- **Rally Pace-Notes, Speed Cameras & Fuel Guardian:** Real-time hairpin & sharp-bend curve warnings on the TFT dash, directional OSM speed-camera alerts, H2 SX 19 L tank range monitoring, and 1-click handlebar pit-stop routing.
- **Glove-Friendly Handlebar Controls & Helmet Intercom:** `▲`/`▼` live map zoom on the `60 fps` TFT dash, `SELECT` Quick Menu (`Favorites` including Home & Work, `Next fuel`, `Detour +2 km` / `Quick loop`, `Skip waypoint`, `Map theme`, `Voice guidance`, `End route`) with wrap-around navigation and `↩` Back support, live Bluetooth intercom audio output selector (`Auto` / `Helmet BT` / `Speaker` / `Muted`), and a 300 ms silent lead-in so Cardo/Sena never clips the first word.
- **Standalone Phone Live Ride View & High-Precision Ride Recorder:** Full-screen 3D heading-up phone navigation mode, plus optional auto-recording (`> 10 km/h`) with lean-angle/speed mini-map summaries, optional uncompressed CSV/GPX telemetry logs, and automatic 500 m home privacy trim on GPX export.
- **Persisted Mode, Powertrain, KECS & Bike Info (Zero VIN):** Displays and retains the last synced Riding Mode (`Sport`/`Road`/`Rain`/`Rider`), Power, KTRC, KQS, KEBC, KECS electronic suspension/preload/damping, odometer, dash clock, shift lamp, TPMS tyre pressures, service reminders, battery voltage, coolant/boost temp, and ECU fault codes even when the bike is off — plus an optional stationary-only **Auto-Sync Bike Clock & Date** toggle.

---

## What the Name Means

**Kawahari** combines two kanji:

- **川 (*kawa* — "river"):** a nod to Kawasaki's historic **River Mark** emblem — the stylized `川` kanji from founder Shozo Kawasaki's 1870s shipyard flag, reserved on motorcycles for the flagship supercharged **Ninja H2 / H2R / H2 SX** lineup.
- **針 (*hari* — "blade / compass pointer"):** a precision directional blade slicing cleanly through the three river strokes — representing crisp digital navigation and live cockpit telemetry.

---

## Install

### Download APK from GitHub Releases (Recommended)

Download `kawahari-<version>.apk` and `SHA256SUMS.txt` from [GitHub Releases](https://github.com/z1d0v/kawahari/releases/latest):

```bash
# Optional: verify checksum
sha256sum -c SHA256SUMS.txt --ignore-missing

# Install over USB (ADB) — or tap the APK directly on your Android phone
adb install -r kawahari-*.apk
```

### Offline Map Packs (100% Zero-Signal Navigation)

- **Quick In-App Routing:** Open **Settings → Offline Maps** and tap your GPS-detected country or any global region to download BRouter curvy routing tiles immediately.
- **Full Pack (Offline Vector Map + 1M+ Places + Speed Cameras):** Build a matched pack on your PC with `tools/map-pipeline/build_pack.py` and push over USB or Wi-Fi:

```bash
# Build a full offline region pack (e.g. switzerland, italy, france, germany, spain, portugal)
python3 tools/map-pipeline/build_pack.py --region switzerland

# Push directly via USB
python3 tools/map-pipeline/build_pack.py --region switzerland --skip-tiles --skip-routing --skip-dbs --push-adb

# Or serve over LAN Wi-Fi and sync in Settings -> Offline Maps -> Pack Server
python3 tools/map-pipeline/build_pack.py --region switzerland --serve
```

### Build From Source

Requires JDK 17 and Android SDK 35:

```bash
# Run all unit tests (pure JVM + ReadOnlySafetyTest + BRouter profiles + OSM parsers)
./gradlew test

# Build versioned APK -> app/build/outputs/apk/debug/kawahari-<version>.apk
./gradlew :app:assembleDebug

# Optional: run the desktop 864×320 fake-dash simulator (TCP :7195)
python3 tools/fake-dash/fake_dash.py
```

---

## Quick Start

1. Open **Kawahari** — it launches straight onto the **Plan** map with live GPS lock and automatically fetches your local offline routing map.
2. Search any town, street, business, café, or fuel stop (or tap/long-press anywhere on the map), compare **Fastest / Curvy / Extra Curvy**, and tap **Start Navigation** for full-screen turn-by-turn phone guidance right away (no bike needed).
3. Open **Settings (`⚙`)** anytime for Light/Dark/System theme, route line color, audio output, and additional offline European regions.
4. *(Optional — H2 SX SE)* Make sure your phone's **Wi-Fi Hotspot is OFF**, tap **Dash** (or switch to **Cockpit**), and tap **Connect H2 SX** — then lock your phone in your pocket and control alerts, fuel stops, and detours from the left handlebar switches.

---

## Architecture & Documentation

```text
kawahari/
├── app/                # Jetpack Compose UI, RideForegroundService, GNSS, Audio, Recorder, Stores
├── core/model/         # Pure JVM immutable models: RideState, BikeTelemetry, BikeProfileInfo, NavState
├── dash/
│   ├── link/           # Read-only mySPIN 2.0.9 protocol (BT RFCOMM -> Wi-Fi Direct -> TCP)
│   └── render/         # Zero-allocation 864×320 Canvas + offscreen MapLibre pipeline & JPEG encoder
├── nav/
│   ├── engine/         # Pure JVM guidance, route snapping, curve pace-notes, solar theme, handlebar state machine
│   └── data/           # Embedded BRouter, Hybrid OSM/FTS5 geocoder, directional speed cameras, GPX, RegionCatalog
├── tools/
│   ├── fake-dash/      # Python desktop 864×320 dash simulator & handlebar key injector
│   └── map-pipeline/   # OSM .pbf -> PMTiles + BRouter .rd5 + FTS5 search.db + directional hazards.db
└── docs/
    ├── BIKE_CHECKLIST.md  # Physical H2 SX SE first-connect verification checklist
    ├── ROADMAP.md         # Field checklist & future TODOs (incl. hosted offline pack CDN)
    └── screenshots/       # Dash and phone UI previews
```

- [Changelog](CHANGELOG.md) — version history and release notes
- [Privacy Policy](PRIVACY.md) — local-first data handling and optional open-data endpoints
- [Third-Party Notices](NOTICE) — open-source library, map data, and typeface attributions
- [Roadmap & Field Checklist](docs/ROADMAP.md) — H2 SX verification steps and planned upgrades
- [H2 SX Bike Checklist](docs/BIKE_CHECKLIST.md) — safe read-only first-connect verification

---

## Status & Roadmap

Kawahari is currently at **`v0.10.3` (pre-1.0)** — an R8-optimized `16 MB` `arm64-v8a` Android build verified live on the 2024 Ninja H2 SX SE `864×320` TFT dash, ready for everyday walking & riding phone navigation and locked-pocket motorcycle mirroring.

**Works today**
- Full map-first planning, live multilingual OSM + offline FTS5 search, Favorites/Home/Work, GPX import/export, Share-to-Kawahari, Saved Rides, and `+ Via` shaping
- Embedded 3-profile curvy BRouter routing, SRTM elevation/twistiness sparklines, and multi-country border merging
- `864×320` TFT pipeline with solar themes, rally curve pace-notes, directional speed cameras, fuel range guardian, and handlebar quick menus
- Full-screen standalone phone live navigation mode and high-precision ride recorder with optional CSV/GPX file logging

**Planned next**
- Physical H2 SX SE garage & road validation (`< 10 s` pocket auto-connect, chrome mode lock, switchgear keycode verification)
- Hosted European offline PMTiles pack CDN with resumable `WorkManager` downloads ([ROADMAP.md](docs/ROADMAP.md))

---

## FAQ, Privacy & Safety

**Can Kawahari accidentally change my bike's ECU, riding mode, or KECS settings?**  
**No.** Riding-mode, powertrain, and KECS suspension write opcodes (`0x00060000`) and mail-icon writes (`0x01000000`) do not exist in `:dash:link`, enforced by `ReadOnlySafetyTest` in CI. Optional clock/date sync (`0x000D0000`) is **off by default**, runs only when stationary (`0 km/h`) after validating a fresh dash read, and preserves all units, formats, and shift-lamp settings byte-for-byte.

**What leaves my phone?**  
When offline packs are installed, **nothing** is required for routing, maps, search, or speed cameras. When online and local packs aren't installed yet, map tiles stream from OpenFreeMap and live search queries OpenStreetMap Nominatim / Open-Meteo. Ride logs, favorites, and bike info stay strictly local on your device (and VIN is never stored).

**Where is local data stored on Android?**

| Data | App-Private Path (`filesDir`) |
| --- | --- |
| Offline region packs | `packs/<region>/` & `packs/_routing/` |
| Active & saved routes | `active-plan.json`, `saved-rides.json` |
| Favorites & recent picks | `places-memory.json` |
| Ride summaries & telemetry logs | `ride-history.json`, `ride-logs/ride-*.{csv,gpx}` |

---

## License

[MIT License](LICENSE).  
Do **not** commit or redistribute Kawasaki/Bosch APKs, Bosch SDK binaries, third-party stock photos, or raw logs containing VINs or MAC addresses.
