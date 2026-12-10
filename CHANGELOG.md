# Changelog

All notable changes to **Kawahari (川針)** are documented in this file.

## [0.9.1] - 2026-12-09

### Added

- **Monodrive-Style Instant In-RAM Search (`MonodrivePlaceIndex`):** Bundles **22,907 Iberian cities, towns, villages, suburbs, passes, viewpoints & fuel stations** in a `310 KB` compressed asset loaded into flat bitmask-prefiltered RAM arrays (~1–3 ms per keystroke, 100% offline out of the box), adds a dynamic **12,000-POI local GPS hot-radius RAM ring** from installed `search.db`, supports fuzzy subsequence matching (`"sntra"` → `Sintra`, `"obidos"` → `Óbidos`), incremental keystroke narrowing, and **bold Kawasaki-green match highlighting**.
- **Zero-Tap Initial Local Map Setup & Onboarding:** Automatically requests location, notification, and Bluetooth/Wi-Fi permissions on first open; as soon as GPS detects your region on a fresh install, Kawahari automatically starts downloading the local offline routing pack right away (with a live determinate `%` + MB progress bar and Cancel) and auto-computes any pending route the instant the download finishes.
- **Smart Map Tap / Long-Press Building Center Snap & Full House-Number Resolution:** Tapping or long-pressing anywhere on the Plan map inspects rendered MapLibre vector tiles at **0 ms** to snap the green pin directly to the **geometric center** of the tapped building footprint or POI, extracts any rendered building/street/house number, and runs **Nominatim (`zoom=18`) + Komoot Photon (`limit=5`)** in parallel (with offline SQLite FTS + bundled 22,907-place `MonodrivePlaceIndex` fallback) so you get the full street + building number + postcode + city instead of raw coordinates. Long-pressing to set Home or Work also saves the resolved street address and snapped location.
- **Favorites Visible on the Map:** Saved **Home** (Kawasaki green house badge), **Work** (sky-cyan briefcase badge), and **Starred Favorites** (amber-gold star badge) render natively on the MapLibre canvas with zoom-aware labels and 0-ms tap-to-preview/route on Plan (even when `POIs OFF`), plus subtle icon-only orientation badges on Phone Live Ride View.
- **Persistent Active Ride HUD on Plan (`ActiveRideBottomHudCard`):** While a route is active, Plan keeps the vivid route line visible across tab switches and displays **ETA**, **Time Left**, **Distance Remaining**, next maneuver, and 1-tap `LIVE RIDE VIEW`, `COCKPIT`, and `END`.
- **Route Line Color Setting & Crisp OSM Buildings:** Added **Settings → Route Line Color** (`Nav Blue` default / `Kawasaki Green`) live across Plan, Cockpit `864×320` dash mirror, and Live Ride View, plus high-contrast OpenStreetMap building footprints across Dark, Light, and offline PMTiles styles.

### Changed

- **Fastest Route Selected by Default & Clearer Labels:** Route planning keeps **Fastest** selected by default while **Curvy** computes in the background (1 tap to switch), and renamed the `Cameras` toggle pill to **`Speed Cams`**.
- **Obtainium-Only Updates & MIT License:** Switched project license to **MIT**, removed the in-app self-updater and `REQUEST_INSTALL_PACKAGES` permission so permissions stay minimal, published non-prerelease GitHub Releases (`prerelease: false`) for out-of-the-box Obtainium `/releases/latest` discovery, and upgraded CI workflows to Node 24 native actions.

### Fixed

- **Permanent Consistent APK Signing Certificate (Obtainium Updates Fixed):** Replaced ephemeral GitHub runner debug keys with a persistent Kawahari signing keystore (stored in GitHub Actions secrets and matched locally) so every future release updates seamlessly in-place via **Obtainium** with zero `"signing certificate mismatch"` or `"failureConflict"` errors.
- **Eliminated `BRouter: pass0 timeout after 15 seconds`:** Included Portuguese `surface=sett`, `cobblestone`, and `metal` as paved, replaced hard `10000` avoid-road walls with soft cost penalties, raised BRouter `memoryclass` from `64` → `256` MB with `carMode = true`, and defaulted `avoidMotorways = false` (Lisbon → Ericeira `0.69 s`, Lisbon → Faro `1.55 s`, Lisbon → Porto `2.34 s`).
- **Fixed `CalledFromWorkerThreadException` & Cockpit Route Line:** Moved MapLibre `Style.Builder`, `GeoJsonSource`, and `LineLayer` setup strictly onto the UI thread in `MapLibreOffscreenLayer` so the `864×320` Cockpit dash mirror renders routes cleanly online and offline without crashing.
- **README Alignment:** Vertically aligned the `32×32` Katana monogram logo with the title on GitHub.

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

[0.9.1]: https://github.com/z1d0v/kawahari/releases/tag/v0.9.1
[0.9.0]: https://github.com/z1d0v/kawahari/releases/tag/v0.9.0
