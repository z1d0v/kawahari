# Changelog

All notable changes to **Kawahari (川針)** are documented in this file.

## [0.9.0] - 2026-12-09

First public pre-1.0 release of **Kawahari (川針)** — offline-first Android motorcycle navigation and read-only `864×320` TFT instrument-dash companion for the Kawasaki Ninja H2 SX SE.

### Added

- **Direct Read-Only mySPIN `2.0.9` Link (`:dash:link`):** Bluetooth Classic RFCOMM handshake → Wi-Fi Direct auto-join → UDP discovery → `TCP_NODELAY` session with ignition-triggered `BikeConnectionReceiver`, elapsed handshake timing, and strict read-only OEM telemetry parsing (`LIVE_DATA`, `INFO`, `SERVICE`, `STATUS`, `IDENTITY` part number only, `FAULT_CODE`).
- **Zero-Allocation `864×320` TFT Renderer (`:dash:render`):** VSYNC-free offscreen render/JPEG pipeline with bundled `Barlow Condensed` typography, astronomical Solar/Day/Night/Sun themes, real MapLibre offscreen rendering (offline PMTiles or online OpenFreeMap fallback), rally curve pace-notes (`HAIRPIN` / `SHARP`), directional speed-camera chips, low-fuel range guardian, and glove-friendly handlebar menus (`Quick Actions` & `Fuel Along Route`).
- **Offline Curvy Routing & Cross-Border Multi-Pack Engine (`:nav:engine`, `:nav:data`):** Embedded BRouter `1.7.10` with 3 verified motorcycle profiles (`Fastest`, `Curvy`, `Extra Curvy`), progressive Fastest-first streaming & on-demand Extra Curvy with instant cancellation and in-memory LRU route cache, 80 km quick loops, SRTM elevation extraction, geometric curve & twistiness analyzer, European `RegionCatalog` with polygon country detection, shared cross-border `.rd5` pool, and multi-pack SQLite FTS5 search & directional hazard repositories.
- **Map-First Phone UX (`:app`):**
  - Full-bleed interactive MapLibre `Plan` screen with live cyan GPS pointer, `+`/`−` zoom, auto-appearing North-Up compass, Fit Route, Center-on-Me, collapsible route command sheet, elevation & twistiness sparkline, and map-tap Place Preview Cards with reverse geocoding.
  - Progressive zero-flicker bilingual search combining 0 ms Favorites/Recents, persistent cached SQLite FTS5 `search.db`, built-in European gazetteer, LRU prefix-refinement cache, and parallel HTTP/2 Open-Meteo + OpenStreetMap Nominatim streaming, plus 1-tap `GO` routing, Quick Categories (`Fuel`, `Viewpoints`, `Cafés`, `Parking`, `Food`), editable `Home` / `Work` / starred Favorites, and Latest Picks.
  - GPX 1.0/1.1 import & export, Android Share Sheet (`geo:`, Google Maps / OSM links, `.gpx`), Saved Rides library, and `+ Via` waypoint shaping.
  - Full-screen 3D heading-up **Phone Live Ride View** (`LiveRideScreen`) for standalone or bar-mounted riding.
  - Live Bluetooth helmet intercom audio output selector (`Auto` / `Helmet BT` / `Speaker` / `Muted`) with 300 ms silent lead-in, **System / Light / Dark** app appearance, **Show Businesses & POIs** toggle, **Telemetry ON/OFF** toggle, and a dedicated **Bike Info (Read-Only)** section in Settings.
  - High-precision silent ride recorder (`> 10 km/h`) with GPS drift filtering, speed/lean-colored mini-map summaries, optional uncompressed CSV + GPX file logging, and 500 m home privacy trim on GPX export.
- **Branding & Tooling:** Custom pure-vector **Katana River Monogram** adaptive icon & SVG logo (`assets/kawahari-logo.svg`), desktop Python `fake_dash.py` simulator, `tools/map-pipeline/build_pack.py` offline region compiler, and automated GitHub Actions CI & release workflow producing versioned `kawahari-<version>.apk` artifacts with `SHA256SUMS.txt`.

### Security & Safety

- **Read-Only Bike Invariant:** Write opcodes (`0x00060000`, `0x000D0000`, `0x01000000`) are absent by construction and enforced on every CI run by `ReadOnlySafetyTest`.
- **Zero VIN Storage:** Hardware identity parsing extracts only the dash part number; VINs are never stored, cached, or logged.

[0.9.0]: https://github.com/z1d0v/kawahari/releases/tag/v0.9.0
