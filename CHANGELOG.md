# Changelog

## [1.0.0] - 2026-12-28

First stable release of **Kawahari (川針)** — verified end-to-end on the 2024 Kawasaki Ninja H2 SX SE `864×320` TFT instrument dash and standalone phone Ride + Walk navigation.

### Added

- **Handlebar Favorites destination picker (`DashScreen.FAVORITES`, `InputController`, `RideController`, `DashCanvasRenderer`):** placed **Favorites** at the top of the Quick Menu (available both while navigating and free-riding), listing **Home**, **Work**, and all starred phone favorites with live distance so you can pick or switch your next destination directly from the bike.

### Improved

- **Muscle-memory Quick Menu order (`MenuState`, `InputController`):** structured around wrap-around symmetry and double-tap safety — **Destinations & Route** at the top (`Favorites` → `Next fuel` → `Detour +2 km` / `Quick loop` → `Skip waypoint`), **Cockpit controls** below (`Map theme` → `Voice guidance`), destructive `End route` safely tucked 2 taps `▲` from the top, and `Back to map` always 1 tap `▲` via wrap.
- **Regular non-bold menu typography & 5-row scrolling window (`DashCanvasRenderer`):** switched all TFT menus to clean regular-weight sans-serif with a spacious 5-row sliding window and item counter (`2/7`) for longer Favorites and Quick Menu lists.
- **Wrap-around menu rotation (`InputController`):** pressing `▲` on the first item rotates cleanly to the last item (`Back to map`) and `▼` on the last item wraps back to the first across every TFT menu.

### Fixed

- **Physical H2 SX Back button (`↩`) inside Kawahari submenus (`DashTcpClient`, `DirectBikeLinkClient`, `RideController`):** dynamically report `SERVER_STATE_LAUNCHER_APP = LAUNCHER_VISIBLE_OTHER (2)` whenever a Kawahari menu, alert, or manual zoom is active so the bike firmware forwards `↩` (`keyCode 14`) into Kawahari instead of exiting SPIN; returning to the plain map restores `LAUNCHER_VISIBLE_FIRST (1)` so `↩` still exits SPIN to the Kawasaki gauges cleanly.

## [0.10.10] - 2026-12-28

### Improved

- **Glove-first H2 SX handlebar controls (`InputController`, `MapLibreOffscreenLayer`, `DashCanvasRenderer`, `MenuState`, `RideController`):**
  - **On the map:** `UP` zooms in and `DOWN` zooms out (`±0.75` levels with a compact `ZOOM ±N` HUD badge, smoothly returning to speed-based Auto-Zoom after 20 s); `SELECT` dismisses an active hazard alert or opens the **Quick Menu**; `BACK` snaps back to Auto-Zoom or repeats the last voice cue without leaving the map.
  - **Context-aware Quick Menu (works with 3 keys alone):** `Map theme` (`Solar / Day / Night / Sun`), `Voice guidance`, `Next fuel`, `Detour +2 km` + `Skip waypoint` / `End route` (while navigating) or `Route home` + `Quick loop` (while free-riding), plus a dedicated `Back to map` row at the bottom of every menu so riders are never trapped even without a hardware `BACK` key.
- **Clean switchgear decoding & key diagnostics (`InputMapper`, `DashTcpClient`):** fire strictly on `RELEASE`/`CLICK` (ignoring `PRESS` and firmware-owned `LONG_PRESS`) with 110 ms per-action bounce protection, support Bosch mySPIN focus-control fallback codes, and log raw key events to Cockpit's Connection Log.

## [0.10.9] - 2026-12-28

### Fixed

- **Blank dark TFT dashboard map & stuck theme switching (`MapLibreOffscreenLayer`):** fixed a Kotlin property-shadowing bug inside `OffscreenMapPresentation.onCreate` where unqualified `width`/`height` inside `View.apply` resolved to `View.getWidth()`/`getHeight()` (`0`), laying out the offscreen `MapView` at `0×0 px`. Fixing the layout dimensions restores native hardware-accelerated `60 fps` `VirtualDisplay` GPU rendering (~5 ms/frame), instant `Day` / `Night` / `Sun` style switching even while parked or locked, and live route rendering without relying on the slow snapshotter fallback.
- **Pre-style frame poisoning & stationary watchdog (`MapLibreOffscreenLayer`):** wait for MapLibre GL to finish loading the active style and rendering its first real frame before publishing `ImageReader` buffers or updating the watchdog timer, trigger immediate camera/style repaints on theme switches, skip redundant GPU camera writes when parked, and track theme changes in the snapshotter fallback.
- **Auto-Solar theme before GPS lock (`SolarThemeResolver`):** fall back to the phone's local wall-clock hour (`07:00–19:59` Day, `20:00–06:59` Night) until the first GPS fix arrives so daytime garage startups no longer open in Night mode.
- **Cockpit preview background lifecycle (`CockpitTab`):** tie `setPreviewVisible` to `ON_START`/`ON_STOP` so the offscreen `VirtualDisplay` stops cleanly when Kawahari is backgrounded and not connected to the bike.

### Improved

- **Street & place label fallback (`OfflineStyleLoader`):** switched online OpenFreeMap road/place labels to `["coalesce", ["get", "name:latin"], ["get", "name"]]` and unified route-color patching cleanly across live GPU and snapshotter renders.

## [0.10.8] - 2026-12-27

### Added

- **Auto-connect on app start & non-blocking connection step banner (`MainActivity`, `DirectBikeLinkClient`, `RideState`):** automatically arms the H2 SX Bluetooth RFCOMM + Wi-Fi Direct listener on app open/resume when permissions are granted, and displays a compact, non-blocking 3-step progress bar (`1 · Bluetooth` → `2 · Wi-Fi Direct` → `3 · TFT Stream`) docked above the bottom tabs so riders can freely search and plan trips while the bike links.
- **Worldwide offline routing & collapsed Offline Maps section (`RegionCatalog`, `MapPackManager`, `OfflineMapsSection`, `PlanTab`, `PlanStateHolder`):** expanded curated touring regions across Europe, the Americas, Asia-Pacific, and Africa, added automatic `5°×5°` BRouter `.rd5` sector resolution for any coordinate on Earth, and collapsed **Offline Maps** in Settings into a 1-card summary that expands on demand.

### Improved

- **Calibrated `864×320` TFT map styles for Day, Night, and Sun — online and offline (`OfflineStyleLoader`, `MapLibreOffscreenLayer`, `kawahari-day.json`, `kawahari-night.json`, `kawahari-sun.json`):** unified online OpenFreeMap vector tiles and offline `.pmtiles` under Kawahari's cased TFT styles — eliminating Day white-clipping (`#CFD8E0` mid-tone land + dark road casings), bringing luminous cased streets and `#082D4F` water to Night (`#0D1826` midnight navy), and delivering a distinct high-contrast direct-glare Sun chart (`#FFB800` / `#FF7A00` black-cased primaries).
- **Slimmer two-facet directional chevron on TFT (`MiniH2SxIcon`):** replaced the bulky Chibi fairing icon with a narrow `19×26 px` two-facet Kawasaki Lime katana chevron (`針`) with dark + white double keylines.
- **Streamlined Cockpit, Settings & single-line typography (`CockpitTab`, `BikeLinkControlCard`, `SettingsScreen`, `BikeInfoAndAboutSection`, `KawahariComponents`):** removed the `Full Cluster` layout option (permanently `864×320` clean viewport), removed `Developer Bench Lab` and Cockpit's `Speaker | Telemetry | Phone Nav` bar, integrated the `Solar | Day | Night | Sun` switcher directly beneath the `864×320` TFT preview, consolidated Voice & Guidance and collapsible Bike Diagnostics in Settings, removed duplicated connection status badges, and enforced single-line ellipsis truncation across compact rows and headers.

### Fixed

- **Automatic H2 SX clock & date sync (`RiderPreferences`, `PreferencesStore`, `DashProtocol`, `DashTcpClient`):** enabled `Auto-Sync Bike Clock & Date` by default (upgrading existing installs via `autoSyncBikeClock_v2`), relaxed `GENERAL_SETTINGS` validation so battery-reset years (`2000+`) or non-clock firmware enum variations never block clock sync, serialized OEM commands behind a request mutex, and added automatic retry on `WRONG_STATE` (`1`) or when the TFT SPIN screen becomes visible.

## [0.10.7] - 2026-12-27

### Added

- **Mode, Powertrain & KECS suspension status card (`BikeSetupCard`, `CockpitTab`, `SettingsScreen`):** queries read-only `RIDING_SETTINGS` (`0x00050000` → `0x00070000`) on connect and every 30 s, displaying Riding Mode (`Sport` / `Road` / `Rain` / `Rider`), Power, KTRC, KQS, KEBC, and SE KECS suspension mode, rear preload, load adjust, front/rear compression & rebound damping, and solo/passenger load — persisted locally so the last known setup stays visible even when the bike is off.
- **Opt-in Auto-Sync Bike Clock & Date (`SettingsScreen`, `DashTcpClient`, `DashProtocol`):** optional toggle (off by default) that checks the dash's freshly read `GENERAL_SETTINGS` (`0x000E0000`) clock against the phone and updates ONLY `day/month/year/hour/minute` via `0x000D0000` when stationary (`0 km/h`) and drifted, after strict bounds validation while preserving all unit, format, and shift-lamp fields verbatim and verifying with a read-back. Powertrain/KECS writes (`0x00060000`) remain permanently forbidden.
- **Expanded read-only Bike Info ledger (`BikeInfoCard`):** now also surfaces and persists the bike's dash clock & sync state, shift-up lamp RPM, TPMS front/rear tyre pressures, boost temp, and max left/right lean angles.

## [0.10.6] - 2026-12-27

### Improved

- **Removed single-edge accent bars across cards, tabs, and controls (`KawahariComponents`, `MainActivity`, `RouteCommandSheet`, `ActiveRideBottomHud`, `BikeLinkControlCard`):** replaced all 2dp top/bottom colored stripes with pure surface elevation steps, ink contrast, and uniform 1dp specular hairline borders.

## [0.10.5] - 2026-12-27

### Improved

- **Ninja H2 SX SE machined de-pill redesign across the entire app:**
  - **Quiet glass-cockpit status readouts (`KawahariComponents`):** stripped `CircleShape` capsule shells and glowing borders from `StatusPill` across Cockpit, Settings, Audio, and Offline Maps — status indicators now render as a single quiet `6dp` semantic dot plus crisp tracked monospace label.
  - **Flush TFT bottom bar (`MainActivity`):** replaced the nested pill-inside-a-pill navigation bar with a flush full-width obsidian bar, `1dp` top hairline, and a razor-thin `2dp` Kawasaki Green trellis bar on the active tab (`PLAN | COCKPIT`).
  - **Zero floating pill carousels (`PlanSearchOverlay`, `PlanSearchCards`, `CockpitTab`):** folded Search planning tools (`Loop`, `Saved`, `GPX`, `Park Bike`, `POIs`, `Audio`, `+ Via`) and 5 `Nearby` categories into flush hairline-divided command grids inside the Search panel; replaced Cockpit's horizontal pill strip with a single flush switchgear action bar.
  - **Quiet TFT telemetry strips (`BikeLinkControlCard`, `SettingsScreen`, `OfflineMapsSection`, `RouteCommandSheet`, `ActiveRideBottomHud`):** introduced `TelemetryCheckStrip` (hairline-divided `● BT | ● PAIRED | ● WI-FI | ● AP` readout that only highlights amber on real issues), unified `ETA | TIME LEFT | DISTANCE` telemetry bar, flush route-option switch strip (`No Hwy | No Dirt | Speed Cams`), billet detent segmented tracks, and rectangular motorsport shift-up LED blocks (`H2TachometerCluster`).
  - **Unified machined controls (`InteractiveRouteMap`, `LiveRideScreen`, `LiveRideHudOverlays`):** aligned all map controls, live navigation action keys, and settings buttons onto tight `8dp–12dp` machined alloy radii with zero decorative `CircleShape` bubbles.

## [0.10.4] - 2026-12-27

### Improved

- **Cleaner, edge-to-edge homepage (`MainActivity`, `PlanTab`, `PlanSearchOverlay`, `PlanDialogs`):**
  - Removed the double status-bar top inset (`Scaffold` default `WindowInsets.systemBars` stacked with `.statusBarsPadding()`) and enabled true edge-to-edge rendering so the map extends smoothly behind the translucent status bar with the search bar sitting tightly below it.
  - Removed the bottom `"LONG-PRESS MAP TO PIN • PINCH TO ZOOM"` hint pill and lowered the right-edge zoom/GPS buttons to sit comfortably in the corner.
  - Moved the utility pills row (`Loop`, `Saved`, `GPX`, `Park Bike`, `POIs`, `Audio`, `+ Via`) so it only appears when Search is active (and collapses automatically as you type), leaving the idle homepage completely uncluttered.
  - Added system Back handling to dismiss active search, drawers, or place previews cleanly back to the map.

## [0.10.3] - 2026-12-27

### Added

- **Active Wi-Fi network prompt & automatic proceed (`BikePreflightInspector`, `CockpitTab`, `BikeLinkControlCard`):** detects when the phone is joined to a home/garage Wi-Fi access point (which blocks H2 SX Wi-Fi Direct), highlights `WI-FI AP!` in Cockpit's pre-flight bar, prompts to disconnect from that Wi-Fi network (while keeping Wi-Fi ON) via Android's inline Wi-Fi panel, and automatically proceeds with the bike link the instant the Wi-Fi network drops.

### Fixed

- **Locked-phone Wi-Fi Direct peer discovery (`AndroidManifest.xml`, `DashUdpFinder`):** added `android:usesPermissionFlags="neverForLocation"` on `NEARBY_WIFI_DEVICES` and `BLUETOOTH_SCAN` so Android 13–15 allows `WifiP2pManager.discoverPeers()` while locked in a pocket after `BikeCompanionService` wakes Kawahari, and added a 350 ms TCP settle retry on immediate `ECONNABORTED` after `p2p-wlan0-0` comes up.
- **No lingering lock-screen or idle notification (`RideForegroundService`, `BikeCompanionService`, `CockpitTab`):** automatically stops `RideForegroundService` when the bike turns off or disconnects (letting Android's silent `CompanionDeviceService` watch for the next ignition with zero notification), deletes the legacy louder channel, and moves active ride notifications to `IMPORTANCE_MIN` + `VISIBILITY_SECRET` (hidden from status bar and lock screen).
- **Zero stationary `libEGL` watchdog churn (`MapLibreOffscreenLayer`):** stops firing `CleanMapSnapshotter` fallbacks while the bike is parked motionless (`0 km/h`) and the GPU map frame is unchanged.

## [0.10.2] - 2026-12-27

### Added

- **Locked-phone & closed-app ignition auto-wake (`BikeCompanionService`, `BikeCompanionHelper`):** integrated Android's official `CompanionDeviceManager` (`CDM`) + `CompanionDeviceService` presence observation (the exact OS mechanism used by official Kawasaki SPIN), with a 1-tap **Auto-connect on ignition** toggle in Cockpit so Android automatically wakes Kawahari and connects to the H2 SX when ignition turns ON — even with the phone locked in a pocket and Kawahari closed.
- **Cute Chibi Ninja TFT pointer (`MiniH2SxIcon`):** simplified the top-down TFT map cursor to a crisp, charming 5-shape rounded Kawasaki Lime teardrop fairing with a glossy curved dark visor, white specular gleam, twin LED headlight dots, red tail LED, and bright white sticker halo for maximum clarity under JPEG compression.
- **Persistent dash diagnostics & 1-tap Copy Log:** mirrored `DirectBikeLinkClient` handshake/FPS diagnostics to Android `logcat` (`Kawahari/Dash`) and `filesDir/dash-connection.log`, and added a **COPY** button right on the Cockpit Connection Log header.

### Fixed

- **Android 14/15 background Bluetooth wake crash (`RideForegroundService`, `BikeConnectionReceiver`):** fixed a `SecurityException` when turning Bluetooth ON while Kawahari was in the background by starting background-woken bike links strictly with `FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE` (unless `ACCESS_BACKGROUND_LOCATION` is granted) inside a crash-proof fallback chain.
- **First-attempt bike handshake reset (`DirectBikeLinkClient`, `BluetoothControlServer`):** made `startDirectBikeListener(forceRestart = false)` idempotent so `ACTION_ACL_CONNECTED` arriving 100 ms into a bike link never tears down the live RFCOMM/Wi-Fi P2P session, added instant `BluetoothAdapter.ACTION_STATE_CHANGED` wake when BT flips OFF → ON, and moved BT RFCOMM writes off the main thread.
- **Background `libEGL` & main-thread frame-drop storm (`MapLibreOffscreenLayer`):** deferred `VirtualDisplay` creation until streaming or Cockpit preview is active, tore it down cleanly when idle, and scoped the locked-screen `CleanMapSnapshotter` watchdog strictly to active connected bike sessions without overlapping EGL teardowns.

## [0.10.1] - 2026-12-26

### Fixed

- **Zero map copyright watermark on the `864×320` TFT (`MapLibreOffscreenLayer`):** added `CleanMapSnapshotter` overriding MapLibre's `addOverlay()` so locked-screen snapshot fallbacks never stamp `© OpenFreeMap © OpenMapTiles © OpenStreetMap` onto the bike dashboard.

### Added

- **In-app OpenStreetMap attribution ledger row (`Settings → About`):** added a clickable **`© OpenStreetMap contributors`** link in the About studio ledger so map attribution lives cleanly inside the phone app while keeping the TFT uncluttered.

## [0.10.0] - 2026-12-26

### Added

- **Uncapped 60 FPS pipelined TFT renderer (`MapLibreOffscreenLayer`, `DashFramePipeline`):** switched the default `864×320` dash map engine from per-frame `MapSnapshotter` reloads to a persistent GPU `VirtualDisplay` + `ImageReader` (supporting both offline `.pmtiles` and online OpenFreeMap styles with zero logo/attribution watermarks), added framerate-independent 60 Hz camera gliding fused with 10 Hz bike ECU wheel speed, split Canvas compositing and JPEG encoding/TCP writes across a double-buffered 2-stage pipeline, added motion-adaptive JPEG quality (`62` while moving for minimal bike-side decode latency, `80` when stopped), and added a locked-screen snapshot watchdog plus low-latency Wi-Fi locking in `RideForegroundService`.
- **Top-down mini Kawasaki Ninja H2 SX SE cursor (`MiniH2SxIcon`):** replaced the generic blue navigation triangle on the TFT with a zero-allocation top-down vector Ninja H2 SX SE silhouette (ram-air nose, swept mirrors, Kawasaki Lime fairing blades, twin LED headlights + subtle beam glow, red LED taillight, rider helmet, high-contrast rim).
- **Live rerouting indicator & dash stream telemetry:** added an amber `RECALCULATING…` badge on both the TFT dash and Phone Live Ride View while recalculating off-route, and logged the bike's `ClientInit` capabilities (`JPEG` / `ZLIB` / `RAW` / `H264`, partial-frame support) plus 5-second sustained TFT `FPS`, average JPEG KB, and encode time in Cockpit's **Connection Log**.

### Changed

- **Clean `864×320` TFT viewport by default (`VIEWPORT_NO_CHROME`):** defaulted and persisted **Settings → 864×320 Dash Layout Mode** to **Clean Viewport** so Kawahari uses the full center mySPIN window without duplicating gear, speed, fuel bars, or clock already rendered by Kawasaki's permanent hardware top and bottom instrument strips (retaining the maneuver card, alerts/rerouting badge, curve pace-notes, speed limit + ETA, optional slim 6 px RPM strip, and confirmed low-fuel warning).

### Fixed

- **Exact route-to-bike alignment on departure:** applied MapLibre camera top padding (`0.52 × H`, locking the focal point at `y = 0.76 × H`), projected the eased rider coordinate directly to screen pixels via `toScreenLocation` / `pixelForLatLng`, and prepended a start connector when departing within `4–150 m` of the nearest routable node so the route line always starts cleanly underneath the mini H2 SX icon.
- **Reliable automatic off-route rerouting:** tightened `RouteSnapper` hysteresis (`22 m` snap / `35 m` off-route), replaced the permanent one-shot reroute lockout in `GuidanceEngine` with automatic 10-second retries while off-route, lowered controller reroute cooldown to 8 s, and added an automatic fallback to `Fastest` (`avoidMotorways = false`) if a curvy profile fails off-route.
- **Accurate ECU fuel level reading:** replaced the blind OEM command burst in `DashTcpClient` with a strict 1-in-flight sequential request-reply scheduler and 30-second periodic `INFO`/`STATUS` polling, added `BikeTelemetry.hasFuelReading` and `dashRangeKm`, and prevented fake 6/6 full-tank bars or range alerts from showing before real ECU `INFO` arrives.

## [0.9.9] - 2026-12-24

### Fixed

- **Real H2 SX mySPIN v3 Bluetooth RFCOMM control handshake (`ControlProtocol`, `BluetoothControlServer`):** implemented the verified phone-speaks-first mySPIN v3 JSON control state machine (`phoneDetectRequest` → `phoneInitRequest` → `phoneWlanStateNotification("READY")` / `phoneWlanStateRequest` → `phoneWlanP2P{Pbc|Pin}ConnectionRequest` → persistent RFCOMM channel sending `phoneWlanStateNotification("CONNECTED")` after Wi-Fi Direct joins) so the bike TFT recognizes Kawahari and unlocks the **SPIN** menu.
- **Wi-Fi Direct group join & UDP `8158` multicast discovery (`WifiDirectJoiner`, `DashUdpFinder`):** added `CHANGE_WIFI_MULTICAST_STATE` + `WifiManager.MulticastLock` so Android doesn't drop dash UDP broadcasts, parsed nested `identification.manufacturer` announcements, queried this phone's own P2P `deviceName` for PBC joins, cleared stale P2P groups, and bound the outgoing TCP socket directly to the Wi-Fi Direct network interface.
- **Binary mySPIN 2.0.9 screen & OEM framing (`DashProtocol`, `DashTcpClient`):** fixed all binary handshake payloads (`Ping(u32)`, `PingAck(129)`, `ServerProtocolAck(1)`, `ServerInitAck(1)`, `ServerInit`, `ServerInitDone(1)`, UTC/local clock `ServerCustomData(68)`, `ServerState(36)`), added the required 26-byte `FramebufferUpdate(26)` header before JPEG frames, fixed 9-byte `Request(162)` + `(u32 key, u16 len)` `OEMData(161)` wrapping, fixed `ClientCustomData(67)` handlebar key decoding, and supported Kawasaki reversed-hex `IDENTITY` part numbers (strictly zero-VIN, zero write opcodes).

### Added

- **Stock Kawasaki SPIN conflict detector & auto-expanded live connection log:** detects when `jp.co.khi.mce.kawasakispin` is installed and enabled (which steals `MySpinBluetooth` RFCOMM connections via `CompanionService`) with a 1-tap **DISABLE ›** shortcut to Android App Info, and keeps the timestamped step-by-step **Connection Log** visible while linking.
- **End-to-end wire protocol test suite (`MySpinWireProtocolTest`):** verifies the full RFCOMM v3 state machine, UDP `8158` sender validation, binary reversed-hex part numbers, and a live loopback TCP 2.0.9 session with JPEG headers, handlebar keys, and read-only OEM queries.

## [0.9.8] - 2026-12-24

### Added

- **Top-of-Cockpit H2 SX connection hub & pre-flight checklist:** moved the **H2 SX Dash Connection** card to the top of `Cockpit` whenever disconnected (dropping below the live `864×320` mirror and tachometer once `CONNECTED`), with a live 4-check pre-flight bar (`BT`, `Paired Bike`, `Wi-Fi`, `Hotspot`), a 1-tap Android Bluetooth Settings pairing shortcut when no bonded Kawasaki dash is found, a live 3-step handshake stepper (`1. BT Link` → `2. Wi-Fi P2P` → `3. TFT Live`), and an expandable live **Connection Log**.
- **Expanded unit test coverage:** added JVM unit test suites for `:app` (`PlacesStore`, `PlanStore`, `SavedRidesStore`, `NavFormatters`), `:dash:link` (`KawasakiDeviceMatcher`), and `:dash:render` (`MapGeoJson`).

### Changed

- **One-tap auto-connect after permission grant:** granting Bluetooth and Nearby Wi-Fi permissions from `CONNECT H2 SX` now immediately starts the bike link without requiring a second tap.
- **Cleaner planning map:** removed the floating `ONLINE MAP` badge overlay from the interactive map.
- **Modularized UI & zero-duplication architecture:** reorganized `app/ui` into focused feature packages (`ui/theme`, `ui/common`, `ui/map`, `ui/plan`, `ui/navigation`, `ui/cockpit`, `ui/settings`), replaced global mutable theme state with `CompositionLocal`, centralized `KawasakiDeviceMatcher`, `BikePreflightInspector`, `MapGeoJson`, `NavFormatters`, and `PlannedRouteJsonCodec`, and migrated Gradle scripts to the Kotlin 2.0 `compilerOptions` DSL.

### Fixed

- **Structured coroutine cancellation & SRTM elevation persistence:** rethrew `CancellationException` in `DirectBikeLinkClient` and `DashTcpClient` reconnect/bootstrap coroutines, and preserved SRTM `elevationM` coordinates when persisting active planned routes in `PlanStore`.

## [0.9.7] - 2026-12-23

### Added

- **In-navigation quick sheet (`⋮` menu):** tap `⋮` during active phone navigation to switch **Audio Output**, open **Settings & Offline Maps** (returning straight to live turn-by-turn on Back), jump to **H2 SX Cockpit** (with live connection status), minimize to **Browse Map & Search** without stopping your route, drop a **Parked Bike** pin, or explicitly **End Navigation**.
- **Live `H2 SX LIVE` pill in Phone Nav:** shows a tappable green status badge whenever phone navigation is open while simultaneously mirroring to the bike's `864×320` TFT dash.

### Fixed

- **Seamless H2 SX connect handoff during phone navigation:** automatically transitions from full-screen phone navigation to `Cockpit` when the physical H2 SX connects (and clears full-screen navigation when a new Google Maps share or GPX intent arrives), while allowing you to manually reopen Phone Nav anytime without bouncing back.
- **Settings layering over live navigation:** `Settings` now renders above `LiveRideScreen` so Back always returns directly to your active turn-by-turn view.

## [0.9.6] - 2026-12-23

### Added

- **Way/building polygon & address indexing in offline search (`build_pack.py`):** offline `search.db` packs now index businesses and landmarks mapped on building/area `Way` polygons (fuel stations, hotels, supermarkets, workshops, offices) via single-pass `pyosmium` centroid extraction, add `charging_station`, `craft=*`, `office=*`, and additional everyday amenities, enrich POI subtitles with `addr:street` + `addr:housenumber` + city, index standalone street addresses, and build a `(lat, lon)` spatial index for fast Hot Radius Ring queries.
- **Way-based directional speed cameras (`type=enforcement`):** `hazards.db` now resolves `from`/`to` enforcement relation members mapped as either `Way`s or `Node`s when computing directional camera bearings.

### Changed

- **Explicit turn-restriction handling in BRouter profiles:** set `considerTurnRestrictions = true` in all three motorcycle profiles (`motorcycle-fastest.brf`, `motorcycle-curvy.brf`, `motorcycle-extra-curvy.brf`) and `considerTurnRestrictions = false` in both walking profiles (`walk-direct.brf`, `walk-scenic.brf`) so pedestrians are never blocked by vehicle turn bans.
- **Expanded offline business filter (`SqliteFtsGeocoder`):** classifies `craft`, `office`, `bank`, `clinic`, `doctors`, `dentist`, `marketplace`, `hostel`, and `theatre` alongside shops/restaurants while keeping `fuel`, `charging_station`, and `address` always searchable even with `POIs OFF`.

## [0.9.5] - 2026-12-23

### Added

- **Ride | Walk dual-mode navigation:** added a one-tap `Ride` / `Walk` switcher inside the Route Sheet (plus a 1-tap **Walk** action on nearby place previews and an automatic short-distance walk nudge under `900 m`) powered by two new bundled offline BRouter pedestrian profiles (`walk-direct.brf` and `walk-scenic.brf`) using your existing `.rd5` region files with zero extra map downloads, `No Stairs` routing, and climb-adjusted walking ETAs.
- **60 FPS hardware-compass viewing cone:** projects a smooth translucent viewing-cone beam from your GPS puck while browsing or walking on foot (via fused `TYPE_ROTATION_VECTOR` orientation), automatically hiding at riding speeds so motorcycle magnetic fields never interfere.
- **Pedestrian guidance, dotted path & eyes-up pocket haptics:** walking routes render as spaced rounded luminous dots, zoom closer (`17.6×`) with a 1-tap **Compass-Up / North-Up** toggle, silence speed-camera and hairpin banners, use human-scale turn/arrival distances (`60 m` / `18 m`), replace the speedometer with **Walk Time Left + ETA + Distance/Climb**, and vibrate distinct pocket haptic patterns (double-tap left, long pulse right, triple pulse on arrival).
- **Park & Walk bridge (`Parked Bike` pin):** auto-saves a teal `P` **Parked Bike** pin when disconnecting from the H2 SX (or via the 1-tap **Park Bike** pill), offers a 1-tap **"Park bike & walk final X m"** last-mile handoff when stopped near a destination, lets you walk straight back to your bike from Search or the map, and clears automatically once you ride away.

### Fixed

- **Home & Work teardrop pin cutout:** replaced the overlapping CW circle + CCW cone path in `MapFavoriteLayer` with a single continuous $G^1$-tangent clockwise teardrop contour and full-silhouette rim stroke so pin fills render completely solid beneath the glyph.

## [0.9.4] - 2026-12-19

### Added

- **First-class standalone phone navigation:** use Kawahari directly without a bike as an everyday offline-first replacement for Waze, Google Maps, or Organic Maps. Tapping **Start Navigation** launches full-screen turn-by-turn guidance immediately (with a secondary **Dash** button beside it, automatically flipping when linked to an H2 SX SE).
- **Route overview & time-left HUD in live navigation:** added a one-tap **Route Overview** toggle (`Map` / `Recenter`) and combined **Speed**, **ETA**, **Time Left**, and **Remaining Distance** in the live navigation deck, now fully theme-aware across Light and Dark modes.
- **Studio About card & structured key–value ledger:** replaced the Settings footer line with an identity card featuring the framed Katana River Monogram, version pill, `川針` name origin, and hairline-separated metadata rows (including clickable GitHub profile and repository links).
- **Live bike tab status dot & edge-fade scroll cues:** added a `6 dp` live connection status dot on the `Cockpit` tab icon and subtle edge fades on scrollable Cockpit quick pills.
- **Documentation:** added [PRIVACY.md](PRIVACY.md) and [NOTICE](NOTICE).

### Changed

- **Standalone-safe permissions & foreground service:** first launch now requests only Location and Notifications; Bluetooth and Nearby Wi-Fi permissions are requested on demand only when enabling the optional H2 SX Dash Link, and Android 14+ foreground service types adapt automatically (`location` vs `connectedDevice`).
- **Glove-ready ergonomics & tabular numerals:** converted all Settings switches to full-row tappable `KawahariToggleRow` controls with `1 dp` hairline dividers, unified **Bike Info** into the same hairline ledger style, enlarged live navigation controls to `48 dp` with long-press **×** exit protection and direct 2 km detour triggering, and enabled `tnum` tabular numerals across live speed, RPM, gear, ETA, and distance readouts.

## [0.9.3] - 2026-12-15

### Added

- **Configurable curvy loop picker:** tap `Loop` on the Plan screen to choose distance (`50`, `80`, `120`, or `180 km`) and compass direction (`Any`, `N`, `E`, `S`, `W`) for spontaneous round-trip rides.
- **One-tap reverse route:** added a reverse action on every Saved Ride and on the Route Command Sheet header to ride imported GPX tracks, saved loops, or outbound routes in reverse along paved roads.
- **Smart forward-only rerouting:** off-route recalculations automatically drop the trip origin and any passed or bypassed intermediate shaping points, preventing U-turn loop-backs while preserving upcoming stops and the final destination.

### Changed

- **Curvy routing road-quality tuning:** updated the BRouter motorcycle profiles (`motorcycle-curvy.brf`, `motorcycle-extra-curvy.brf`, and `motorcycle-fastest.brf`) to avoid agricultural/forestry lanes, river fords, broken or impassable smoothness, extra unpaved surfaces (`pebblestone`, `fine_gravel`, `compacted`, `rock`, `clay`, `wood`), and single-lane (`lanes=1`) unclassified farm tracks.

## [0.9.2] - 2026-12-15

### Changed

- **R8-optimized `arm64-v8a` release APKs (`104 MB` → `15.9 MB`):** switched published APKs from unminified debug builds to R8-minified, resource-shrunk release builds with an ART Baseline Profile, shrinking `classes.dex` from `55.6 MB` to `3.65 MB` and dropping desktop emulator and 32-bit native libraries while keeping `libmaplibre.so` uncompressed for fast zero-copy startup.
- **Zero idle background dash rendering:** skips `864×320` Canvas redraws, preview bitmap copies, and JPEG encoding whenever neither the Cockpit preview tab nor the bike TFT link is active.
- **Smoother map panning and cold startup:** throttled camera bearing updates to eliminate wasted Compose recompositions while panning or zooming, cached favorite pin bitmaps per theme, and deferred `TextToSpeech` Binder IPC initialization until after the first UI frame draws.

## [0.9.1] - 2026-12-09

### Added

- **Instant offline place search:** added in-RAM fuzzy subsequence and diacritic-free place matching with a 12,000-POI local GPS hot-radius cache, bilingual European gazetteer, and bold green match highlighting.
- **Automatic initial region map setup:** prompts for required permissions on first launch, immediately downloads the local offline routing pack once GPS identifies your region (with a live `%` + MB progress bar and Cancel), and auto-computes pending routes as soon as the download completes.
- **Smart map tap and long-press address resolution:** inspects rendered MapLibre vector tiles at 0 ms to snap pins to the geometric center of tapped buildings or POIs, then runs Nominatim (`zoom=18`) and Komoot Photon in parallel (with local SQLite FTS and bundled index fallbacks) to resolve full street names, house numbers, postcodes, and cities.
- **Interactive favorite pins on the map:** renders saved **Home** (green house), **Work** (cyan briefcase), and **Starred Favorites** (amber star) as bottom-anchored teardrop pins with zoom-aware labels and 0-ms tap-to-preview on Plan (even with `POIs OFF`), plus icon-only orientation pins on Phone Live Ride View.
- **Long-press favorite management:** long-press any Home, Work, or Starred pin on the map or chip in Search to change or remove it directly, and tap any map location to assign Home, Work, or Star from the preview card.
- **Persistent active ride HUD & route line color:** keeps the active route line and live ETA/distance HUD visible on Plan across tab switches, adds **Settings → Route Line Color** (`Nav Blue` default / `Kawasaki Green`), and boosts OpenStreetMap building footprint contrast across dark, light, and offline PMTiles styles.

### Changed

- **Fastest route default & clearer labels:** keeps **Fastest** selected by default while **Curvy** computes in the background, and renamed the camera toggle pill to `Speed Cams`.
- **MIT license & Obtainium-first releases:** switched the project license to MIT, removed the in-app self-updater and `REQUEST_INSTALL_PACKAGES` permission, published non-prerelease GitHub Releases for `/releases/latest` discovery, and upgraded CI workflows to Node 24 native actions.

### Fixed

- **Persistent APK signing certificate:** replaced ephemeral CI debug keys with a persistent Kawahari signing keystore so every Obtainium update installs cleanly in-place with zero certificate mismatch or data loss.
- **BRouter pass0 15-second timeouts:** included `sett`, `cobblestone`, and `metal` as paved, replaced hard avoid-road walls with soft penalties, raised BRouter memory allocation to `256 MB` with `carMode = true`, and defaulted `avoidMotorways = false`.
- **Dash mirror UI-thread crash & route rendering:** moved MapLibre style and layer setup strictly onto the main thread in `MapLibreOffscreenLayer` and added the route overlay to online OpenFreeMap dash snapshots.

## [0.9.0] - 2026-12-09

Initial public pre-1.0 release of **Kawahari (川針)** — an offline-first Android motorcycle navigation app and read-only `864×320` TFT dash companion for the 2024 Kawasaki Ninja H2 SX SE.

### Added

- **Direct read-only mySPIN `2.0.9` link:** Bluetooth Classic RFCOMM handshake, Wi-Fi Direct auto-join, UDP discovery, `TCP_NODELAY` session with ignition-triggered background reconnect, and read-only OEM telemetry parsing.
- **VSYNC-free `864×320` TFT renderer:** locked-screen offscreen MapLibre + Canvas pipeline with astronomical Solar/Day/Night/Sun themes, rally curve pace-notes, directional speed-camera alerts, low-fuel range guardian, and handlebar menus.
- **Offline curvy routing & cross-border packs:** embedded BRouter `1.7.10` with three motorcycle profiles (`Fastest`, `Curvy`, `Extra Curvy`), SRTM elevation & twistiness sparklines, European region detection, shared cross-border `.rd5` pool, and multi-pack SQLite FTS5 search & hazard repositories.
- **Map-first phone UX:** interactive MapLibre Plan screen (Light / Dark / System), progressive bilingual search, Quick Categories, Home/Work/Favorites, GPX import & export, Android Share Sheet integration, `+ Via` waypoint shaping, full-screen 3D Phone Live Ride View, Bluetooth helmet intercom audio switcher, and silent high-precision ride recording with privacy-trimmed GPX export.
- **Tooling & CI:** custom vector Katana monogram icon, Python `fake_dash.py` desktop simulator, `tools/map-pipeline/build_pack.py` offline region compiler, and automated GitHub Actions release builds with `SHA256SUMS.txt`.

### Security

- **Read-only bike invariant:** write opcodes (`0x00060000`, `0x000D0000`, `0x01000000`) are absent by construction and enforced on every CI run by `ReadOnlySafetyTest`.
- **Zero VIN storage:** hardware identity parsing extracts only the dash part number; VINs are never stored, cached, or logged.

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
