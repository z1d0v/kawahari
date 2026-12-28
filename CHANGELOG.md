# Changelog

All notable changes to **Kawahari (川針)** are documented in this file.

## [1.1.1] - 2026-12-28

### Changed

- **Cleaner first launch:** removed the startup safety popup dialog (the non-affiliation and safety notice remains available anytime in **Settings → About**).

## [1.1.0] - 2026-12-28

Worldwide readiness release: 8 languages, Metric & Imperial units with bike-cluster auto-sync, 2022–2026 Base vs SE compatibility, multi-OEM Android resilience, and commercial self-hosted backend support.

### Added

- **8 languages:** full native translations for **English**, **Spanish**, **French**, **Italian**, **Japanese**, **Portuguese (Portugal)**, **Portuguese (Brazil)**, and **German** across the phone UI, spoken turn-by-turn voice guidance, `864×320` TFT menus (with crisp Japanese rendering), and localized OSM map labels — switchable instantly in Settings.
- **Imperial & Metric units with automatic bike sync:** choose **Auto (Bike)**, **Metric** (`km`, `km/h`, `L/100 km`, `°C`), **US** (`mi`, `ft`, `mph`, `mpg`, `°F`), or **UK** (`mi`, `yd`, `mph`, `mpg`, `°C`). Auto mode mirrors the connected bike cluster's units across phone HUD, voice guidance, ride logs, and the TFT dash.
- **Model-year (2022–2026), Base vs SE & regional resilience:** detects Base (mechanical suspension) vs SE (KECS Skyhook) trims and EU/UK, North America, and Japan specs without storing VIN, suppresses invalid TPMS values when sensors are absent, and documents predicted differences in [MODEL_COMPATIBILITY.md](docs/MODEL_COMPATIBILITY.md).
- **Multi-OEM Android link resilience:** automatic Wi-Fi Direct discovery retries for Samsung OneUI, Xiaomi HyperOS, and OnePlus phones, plus one-tap battery optimization guidance in Cockpit and Settings.
- **Self-hosted backend & store flavors:** added `foss` (GitHub / Obtainium) and `play` (Google Play) build flavors, configurable self-hosted Photon geocoding, SHA-256 verified CDN offline pack catalogs, turnkey Docker/Caddy backend deployment ([infra/](infra/)), and [PLAY_STORE_GUIDE.md](docs/PLAY_STORE_GUIDE.md).
- **About legal ledger & redacted diagnostics:** added trademark-clean labeling, Privacy Policy link, non-affiliation notice in **Settings → About**, and a one-tap redacted support report (zero VIN, zero GPS).

## [1.0.0] - 2026-12-28

First stable release — verified end-to-end on the 2024 Ninja H2 SX SE `864×320` TFT dash and standalone phone Ride + Walk navigation.

### Added

- **Handlebar Favorites picker:** placed **Favorites** (Home, Work, and starred places with live distances) at the top of the TFT Quick Menu to start or switch destinations straight from the handlebar.

### Improved

- **Muscle-memory Quick Menu order:** organized around wrap-around symmetry and glove safety (`Favorites` → `Next fuel` → `Detour` / `Quick loop` → `Skip waypoint` → `Map theme` → `Voice guidance` → `End route` → `Back to map`).
- **Cleaner TFT menus:** switched menus to regular-weight typography with a 5-row sliding window, position indicator, and wrap-around scrolling from top to bottom.

### Fixed

- **Hardware Back (`↩`) inside TFT menus:** forwards Back presses into Kawahari menus and alerts while keeping Back returning to the motorcycle gauges from the main map.

## [0.10.10] - 2026-12-28

### Improved

- **Glove-first handlebar controls:** added `▲`/`▼` live map zoom (returning automatically to speed-based zoom), `SELECT` to dismiss alerts or open the Quick Menu, `BACK` to reset zoom or repeat voice prompts, and clean button debouncing.

## [0.10.9] - 2026-12-28

### Fixed

- **Restored `60 fps` GPU map rendering on TFT:** fixed an offscreen layout sizing bug that caused dark/blank TFT maps and stalled Day/Night/Sun theme switching while parked or locked.
- **Daytime startup theme before GPS lock:** Auto-Solar now checks local time until GPS locks instead of starting in Night mode.
- **Background preview cleanup:** stops offscreen TFT preview rendering cleanly when Cockpit is backgrounded without a connected bike.

## [0.10.8] - 2026-12-27

### Added

- **Auto-connect on launch & non-blocking progress bar:** arms the bike link automatically on startup with a slim 3-step connection banner that stays out of the way while planning.
- **Worldwide offline routing & compact Offline Maps card:** added curated touring regions across Europe, the Americas, Asia-Pacific, and Africa plus global `5°×5°` offline sector downloads in a collapsed-by-default Settings card.

### Improved

- **Calibrated Day, Night & Sun TFT styles:** eliminated white-clipping in Day mode, brightened cased streets in Night mode, and added a dedicated high-contrast Sun chart.
- **Slimmer directional chevron & streamlined screens:** replaced the wide bike icon with a crisp two-facet katana pointer, removed unused developer toggles, and unified Voice, Cockpit, and Bike Diagnostics views.

### Fixed

- **Automatic bike clock & date sync:** enabled stationary-only clock sync by default with strict bounds checking, sequential OEM replies, and automatic retry when the dash is ready.

## [0.10.7] - 2026-12-27

### Added

- **Mode, Powertrain & KECS status card:** reads and retains Riding Mode, Power, KTRC, KQS, KEBC, and SE KECS suspension setup even when the bike is turned off.
- **Optional stationary bike clock sync:** syncs dash date and time when parked (`0 km/h`) while preserving all cluster units and shift-lamp settings verbatim.
- **Expanded Bike Info ledger:** added dash clock, shift-up lamp RPM, TPMS tyre pressures, boost temp, and max left/right lean angles (strictly zero VIN).

## [0.10.6] - 2026-12-27

### Improved

- **Cleaner card framing:** removed single-edge accent stripes across cards, tabs, and controls in favor of subtle elevation and uniform `1 dp` hairline borders.

## [0.10.5] - 2026-12-27

### Improved

- **Machined cockpit redesign:** replaced floating pills and capsule badges with flush hairline-divided telemetry strips, billet segmented detents, a flush bottom navigation bar, and rectangular motorsport shift-up LEDs.

## [0.10.4] - 2026-12-27

### Improved

- **Edge-to-edge homepage:** removed double top padding and hint overlays, tucked planning tools inside Search so the idle map stays clean, and added Back button dismissal for search and previews.

## [0.10.3] - 2026-12-27

### Added

- **Active Wi-Fi disconnect prompt:** warns when home/garage Wi-Fi is blocking Wi-Fi Direct, opens Android's Wi-Fi panel, and automatically connects as soon as the network drops.

### Fixed

- **Locked-pocket Wi-Fi Direct discovery & quiet notifications:** enabled locked-screen peer discovery on Android 13–15, stopped lingering notifications after bike disconnect, and eliminated idle snapshot churn while parked.

## [0.10.2] - 2026-12-27

### Added

- **Ignition auto-wake while locked:** uses Android Companion Device presence so the bike wakes and connects Kawahari automatically even when the phone is locked and closed.
- **1-tap diagnostic log copy:** saves dash link logs locally and adds a quick **Copy** action in Cockpit.

### Fixed

- **Android 14/15 Bluetooth wake & handshake stability:** fixed a crash when toggling Bluetooth in the background and prevented duplicate Bluetooth events from resetting active links.

## [0.10.1] - 2026-12-26

### Added & Fixed

- **Clean TFT map canvas:** removed the map copyright watermark from the `864×320` TFT stream and added clickable OpenStreetMap attribution in **Settings → About**.

## [0.10.0] - 2026-12-26

### Added

- **Pipelined `60 fps` TFT renderer:** switched dash mirroring to a persistent GPU offscreen pipeline with motion-adaptive JPEG quality, live `RECALCULATING…` badge, and clean full-viewport framing without duplicated cluster gauges.

### Fixed

- **Departure alignment, automatic rerouting & real fuel bars:** aligned the route start cleanly under the rider marker, enabled continuous off-route rerouting with retries, and switched ECU fuel polling to sequential reads so bars reflect real tank level.

## [0.9.9] - 2026-12-24

### Fixed

- **Full mySPIN v3 Bluetooth + Wi-Fi Direct + binary TCP stack:** completed the end-to-end handshake so the bike recognizes Kawahari and unlocks the SPIN menu, with a conflict detector when stock SPIN is still enabled.

## [0.9.8] - 2026-12-24

### Added & Improved

- **Cockpit connection hub & modular UI refactor:** added pre-flight radio checks, 3-step handshake progress, expanded unit test coverage, and modularized UI screens.

## [0.9.7] - 2026-12-23

### Added & Fixed

- **In-navigation menu (`⋮`) & seamless bike handoff:** switch audio, open Settings, browse the map, or park your bike without stopping active navigation, with automatic handoff when linking to the bike.

## [0.9.6] - 2026-12-23

### Added & Changed

- **Richer offline search & turn restrictions:** indexed building polygons, addresses, and EV chargers in offline packs, added directional enforcement cameras, and enabled vehicle turn restrictions on motorcycle profiles.

## [0.9.5] - 2026-12-23

### Added

- **Ride | Walk dual-mode navigation:** added offline pedestrian routing (`Direct` / `Scenic`, `No Stairs`), 60 FPS compass viewing cone, dotted walking paths, pocket haptic turn cues, and **Park & Walk** last-mile handoff.

## [0.9.4] - 2026-12-19

### Added

- **Standalone phone navigation & About ledger:** full-screen turn-by-turn guidance with route overview, time-left HUD, Light/Dark themes, structured About card, and privacy/notice docs.

## [0.9.3] - 2026-12-15

### Added & Changed

- **Curvy loop picker, route reversal & smart rerouting:** generate round-trip curvy loops by distance and direction, reverse saved/GPX routes in one tap, and drop passed waypoints during reroutes.

## [0.9.2] - 2026-12-15

### Changed

- **R8-optimized `arm64-v8a` builds (`104 MB` → `15.9 MB`):** switched releases to R8-minified, resource-shrunk APKs with faster startup and zero idle background dash work.

## [0.9.1] - 2026-12-09

### Added & Fixed

- **Instant search, tap-to-address & map favorites:** added offline fuzzy search, auto-detected initial region download, building-center address snapping, interactive Home/Work/Favorite map pins, route color choice, MIT license, and persistent APK signing for Obtainium.

## [0.9.0] - 2026-12-09

Initial pre-1.0 release: read-only mySPIN `2.0.9` TFT dash link, embedded BRouter offline curvy routing, `864×320` renderer, phone planning UI, GPX support, and automated CI builds.

[1.1.1]: https://github.com/z1d0v/kawahari/compare/v1.1.0...v1.1.1
[1.1.0]: https://github.com/z1d0v/kawahari/compare/v1.0.0...v1.1.0
[1.0.0]: https://github.com/z1d0v/kawahari/compare/v0.10.10...v1.0.0
[0.10.10]: https://github.com/z1d0v/kawahari/compare/v0.10.9...v0.10.10
[0.10.9]: https://github.com/z1d0v/kawahari/compare/v0.10.8...v0.10.9
[0.10.8]: https://github.com/z1d0v/kawahari/compare/v0.10.7...v0.10.8
[0.10.7]: https://github.com/z1d0v/kawahari/compare/v0.10.6...v0.10.7
[0.10.6]: https://github.com/z1d0v/kawahari/compare/v0.10.5...v0.10.6
[0.10.5]: https://github.com/z1d0v/kawahari/compare/v0.10.4...v0.10.5
[0.10.4]: https://github.com/z1d0v/kawahari/compare/v0.10.3...v0.10.4
[0.10.3]: https://github.com/z1d0v/kawahari/compare/v0.10.2...v0.10.3
[0.10.2]: https://github.com/z1d0v/kawahari/compare/v0.10.1...v0.10.2
[0.10.1]: https://github.com/z1d0v/kawahari/compare/v0.10.0...v0.10.1
[0.10.0]: https://github.com/z1d0v/kawahari/compare/v0.9.9...v0.10.0
[0.9.9]: https://github.com/z1d0v/kawahari/compare/v0.9.8...v0.9.9
[0.9.8]: https://github.com/z1d0v/kawahari/compare/v0.9.7...v0.9.8
[0.9.7]: https://github.com/z1d0v/kawahari/compare/v0.9.6...v0.9.7
[0.9.6]: https://github.com/z1d0v/kawahari/compare/v0.9.5...v0.9.6
[0.9.5]: https://github.com/z1d0v/kawahari/compare/v0.9.4...v0.9.5
[0.9.4]: https://github.com/z1d0v/kawahari/compare/v0.9.3...v0.9.4
[0.9.3]: https://github.com/z1d0v/kawahari/compare/v0.9.2...v0.9.3
[0.9.2]: https://github.com/z1d0v/kawahari/compare/v0.9.1...v0.9.2
[0.9.1]: https://github.com/z1d0v/kawahari/compare/v0.9.0...v0.9.1
[0.9.0]: https://github.com/z1d0v/kawahari/releases/tag/v0.9.0
