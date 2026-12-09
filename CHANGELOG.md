# Changelog

All notable changes to **Kawahari (川針)** are documented in this file.

## [0.9.6] - 2026-12-09

### Added

- **Instant Building, POI & Street Address Resolution on Map Long-Press / Tap:** Tapping or long-pressing anywhere on the Plan map now inspects rendered MapLibre vector tiles (`queryRenderedFeatures`) at **0 ms** for the exact building, POI, house number, or street under your finger (works both online and 100% offline with PMTiles), then enriches it with full street address, house number, postcode, and city via **Nominatim (`zoom=18`)**, automatic **Komoot Photon reverse** fallback, local SQLite FTS, and the bundled 22,907-place `MonodrivePlaceIndex`. Long-pressing to pick Home or Work also resolves and stores the real street address instead of raw coordinates.

### Fixed

- **Permanent Consistent APK Signing Certificate (Obtainium Updates Fixed):** Replaced ephemeral GitHub runner debug keys with a persistent Kawahari signing keystore (stored in GitHub Actions secrets and matched locally) and fixed the GitHub Actions workflow condition so CI publishes cleanly signed APKs — every future release updates seamlessly in-place via **Obtainium** with zero `"signing certificate mismatch"` or `"failureConflict"` errors.
- **Never Stuck on "Resolving address…":** Added a subtle live spinner on the Place Preview card while reverse-geocoding and clean fallbacks when completely offline in remote areas.

## [0.9.5] - 2026-12-09

### Fixed

- **Permanent Consistent APK Signing Certificate (Obtainium Updates Fixed):** Replaced ephemeral GitHub runner debug keys with a persistent Kawahari signing keystore (stored in GitHub Actions secrets and matched locally) so every future release updates seamlessly in-place via **Obtainium** with zero `"signing certificate mismatch"` or `"failureConflict"` errors.

## [0.9.4] - 2026-12-09

### Changed

- **Fastest Route Selected by Default:** Route planning now keeps **Fastest** selected by default while **Curvy** computes in the background (1 tap to switch to Curvy or Extra Curvy).
- **Crisp OpenStreetMap Building Footprints:** Boosted dark-mode building contrast on OpenFreeMap Dark (`#24303E` fill + `#3A4D63` outline) and Light mode (`#D8CFC7` + `#B4A89D`) across Plan and Live Ride View, and added dedicated `building` vector layers to offline PMTiles `kawahari-night.json` and `kawahari-day.json` styles.
- **Clearer Speed Camera Pill:** Renamed the `Cameras` toggle pill on the route sheet to **`Speed Cams`**.

## [0.9.3] - 2026-12-09

### Fixed

- **Crash on Route Rendering (`CalledFromWorkerThreadException`):** Moved `MapLibre` `Style.Builder`, `GeoJsonSource`, and `LineLayer` instantiation inside `mainHandler.post` in `MapLibreOffscreenLayer` so the `864×320` Cockpit dash mirror draws the active route cleanly on the UI thread without crashing.

### Changed

- **Obtainium-Only Updates:** Removed the built-in self-updater, `FileProvider`, and `REQUEST_INSTALL_PACKAGES` permission to keep permissions minimal and let **Obtainium** manage GitHub Release updates cleanly.

## [0.9.2] - 2026-12-09

### Added

- **First-Open Permission Onboarding & Predictive Local Map Setup:** Automatically requests location, notification, and Bluetooth/Wi-Fi permissions on first install so GPS locks immediately, detects your country, prompts to download the local offline map, and auto-computes any pending route the instant the download completes.
- **Launch Update Prompt Dialog:** Quietly checks GitHub Releases in the background on app open and immediately prompts with a 1-tap `UPDATE NOW` / `Later` dialog (with live `%` + MB download bar and SHA-256 verification) whenever a newer release is available.
- **Route Line Color Setting:** Added **Settings → Route Line Color** (`Nav Blue` default / `Kawasaki Green`) that updates live across Plan, Cockpit `864×320` dash mirror, and Live Ride View.
- **Persistent Active Ride HUD on Plan (`ActiveRideBottomHudCard`):** While a route is active, Plan keeps the vivid route line visible across tab switches and displays core live ride info (**ETA**, **Time Left**, **Distance Remaining**, next maneuver, plus 1-tap `LIVE RIDE VIEW`, `COCKPIT`, and `END`).

### Fixed

- **Blue Route Line on Cockpit `864×320` Dash Mirror (Online & Offline):** Added the electric-blue (`#1EA7FF`) route GeoJSON source and casing/line layers to `MapLibreOffscreenLayer` when rendering online OpenFreeMap styles, immediately refreshes snapshots on route change, aligns stationary start bearing down the route, and unified all maps (`Plan`, `Cockpit`, `LiveRideScreen`) on vivid navigation blue.
- **Obtainium Release Compatibility:** Published tagged releases as non-prerelease (`prerelease: false`) so GitHub's `/releases/latest` API works out of the box with Obtainium.

## [0.9.1] - 2026-12-09

### Added

- **Monodrive-Style Instant In-RAM Search (`MonodrivePlaceIndex`):** Bundles **22,907 Iberian cities, towns, villages, suburbs, passes, viewpoints & fuel stations** in a `310 KB` compressed asset loaded into flat bitmask-prefiltered RAM arrays (~1–3 ms per keystroke, 100% offline out of the box), adds a dynamic **12,000-POI local GPS hot-radius RAM ring** from installed `search.db`, supports fuzzy subsequence matching (`"sntra"` → `Sintra`, `"obidos"` → `Óbidos`), incremental keystroke narrowing, and **bold Kawasaki-green match highlighting**.
- **In-App GitHub Release Auto-Updater (`AppUpdateManager`):** Quietly checks GitHub Releases on startup (plus manual **Settings → App Updates**), streams newer `kawahari-*.apk` releases with a live `%` + MB progress bar, verifies the asset's **SHA-256 digest**, and launches Android's 1-tap Package Installer via `FileProvider`.
- **Map Long-Press to Pin & Favorite:** Long-press anywhere on the map (even while inspecting a route) to drop a reverse-geocoded pin with 1-tap **`ROUTE`**, **`Star`**, and **`Home`** actions.
- **Smooth Multi-Tile Download Progress Bar:** Replaced `"..."` on Plan map-download banners with a live determinate Kawasaki-green progress bar, `%` badge, MB + tile counter, Cancel, and Retry.

### Fixed

- **Eliminated `BRouter: pass0 timeout after 15 seconds`:** Included Portuguese `surface=sett`, `cobblestone`, and `metal` as paved, replaced hard `10000` avoid-road deadlocks with soft cost penalties, raised BRouter `memoryclass` from `64` → `256` MB with `carMode = true`, and defaulted `avoidMotorways = false` (Lisbon → Ericeira `0.69 s`, Lisbon → Faro `1.55 s`, Lisbon → Porto `2.34 s`).
- **License & CI Polish:** Switched project license to **MIT**, aligned README header logo vertically at `32×32` on GitHub, and upgraded all GitHub Actions workflows to Node 24 native versions (`checkout@v7`, `setup-java@v6`, `setup-gradle@v6`, `upload-artifact@v7`, `action-gh-release@v3`).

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

[0.9.6]: https://github.com/z1d0v/kawahari/releases/tag/v0.9.6
[0.9.5]: https://github.com/z1d0v/kawahari/releases/tag/v0.9.5
[0.9.4]: https://github.com/z1d0v/kawahari/releases/tag/v0.9.4
[0.9.3]: https://github.com/z1d0v/kawahari/releases/tag/v0.9.3
[0.9.2]: https://github.com/z1d0v/kawahari/releases/tag/v0.9.2
[0.9.1]: https://github.com/z1d0v/kawahari/releases/tag/v0.9.1
[0.9.0]: https://github.com/z1d0v/kawahari/releases/tag/v0.9.0
