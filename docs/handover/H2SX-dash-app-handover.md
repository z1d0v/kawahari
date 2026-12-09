# Kawasaki Ninja H2 SX SE dash + navigation app: handover for a second opinion

*Written 2026-12-08. Language: English. Everything below is self-contained; you need no prior context.*

---

## 1. TL;DR and what feedback is wanted

**What this is.** The owner of a 2024 Kawasaki Ninja H2 SX SE wants to replace Kawasaki's phone apps (**Kawasaki SPIN**, which is a rebrand of Bosch **mySPIN**, plus **Rideology**) with **his own open-source Android app**. The app should do offline maps, offline turn-by-turn navigation (including "curvy road" routing), and show live bike data (gear, rpm, speed, fuel...) **rendered directly onto the bike's 864x320 TFT dash**, and it must keep working **with the phone screen locked**. The owner is a developer and builds with AI guidance. The project is WTFPL (do-what-you-want) open source.

**Where we are.** Research and design are done, and the hardest unknown (can a custom phone app talk to the dash at all?) was answered on **2026-12-08**: an existing open-source tool, **SpinBridge** (WTFPL, Java), connected to the dash directly (no Kawasaki SPIN involved), received live bike data at ~10 Hz, and reported the dash's exact screen spec (864x320 px, 142x52 mm). No code of our own exists yet. The UI is designed (mockups rendered below); the build plan has six phases.

**What we want from you (the reviewer).** Please be critical. In priority order, challenge:

1. **Stack choice**: Kotlin + MapLibre GL Native (offline vector tiles) + GraphHopper on-device. Is this the right call vs. alternatives (including forking SpinBridge, section 7.1)?
2. **Rendering pipeline**: how to get a MapLibre map plus our own gauge/guidance overlay rendered **offscreen at 864x320, continuously, with the phone locked**, then JPEG-encoded and sent to the dash. This is the least-proven part.
3. **Latency strategy**: handlebar button presses feel slow (full round trip dash -> phone -> render -> JPEG -> Wi-Fi -> dash). Is our plan enough?
4. **Architecture and threading** (section 7).
5. **Phase order and exit criteria** (section 8). Should anything move earlier (for example a rendering spike)?
6. **Risks we missed** (section 9): Android 17 background/permission limits, Wi-Fi radio contention, legal/redistribution, safety.
7. **Open design questions** (section 9.2).

Please answer with concrete recommendations, and mark claims you are not sure about. Several items in this document are explicitly *unverified*; they are tagged **[verify]**.

---

## 2. Goal and constraints

### Goal
A single Android app that, when the bike's ignition is on and the phone is in the pocket (screen locked), automatically connects to the bike's dash and shows on it:

- an **offline moving map** with a planned route (heading-up, auto-zoom),
- **turn-by-turn guidance** (big maneuver arrow, distance, street name, next turn),
- **speed-limit sign and offline alerts** (fixed speed cameras, average-speed sections, level crossings; sourced from OpenStreetMap),
- a compact **gauge cluster** (gear, speed, a slim rev bar) and a **status bar** (fuel, consumption, temperature, clock) in the style of the stock cluster,
- spoken guidance through the phone (helmet intercom), because audio is the primary channel on a bike.

Planning (search, curvy-route choice, quick loops) happens **on the phone** while stopped. The dash only shows the active ride plus four quick picks.

### Why not just use Kawasaki SPIN
- SPIN mirrors the phone screen using Android's MediaProjection, so it needs the phone **unlocked** and the screen on.
- Its navigation apps are online and generic; there is no offline curvy-road routing, no custom gauges.
- Button response is slow (also true of our own pipeline today, see section 5).

### Hard constraints
| Constraint | Detail |
|---|---|
| Phone | Google Pixel 9 Pro, Android 17 (API level newer than the 34 SpinBridge targets **[verify]**) |
| Works locked | Foreground service; must survive screen off / Doze for a multi-hour ride |
| Offline-first | v1 needs no network while riding: map tiles, routing graph, camera/hazard data all on device |
| Dash input | **No touch**. Only handlebar buttons: Upper MODE, Lower MODE, Middle (OK), RESET (Back), Fn. Fn and long-presses belong to the bike |
| Read-only first | Phase 1-4 never send any write opcode to the bike (section 4.3) |
| Licence | App is WTFPL open source. **Do not redistribute** Kawasaki/Bosch APKs, the Bosch SDK, or anything extracted from them; only our own code and notes |
| Firmware | Modifying dash firmware is **last and optional**; the owner accepts brick risk on his own bike, but nothing in the plan depends on it |
| Effort | One developer working with AI assistance; prefer boring, proven components |

### Non-goals for v1
Live traffic and community hazard reports (v2, need a network), lane guidance, touch interaction on the dash, track-day lap timer (SpinBridge has one; not wanted), bike settings writes.

---

## 3. Hardware and confirmed specs

All "confirmed" rows were measured on the owner's bike on 2026-12-08 unless noted.

| Item | Value | Status |
|---|---|---|
| Bike | 2024 Kawasaki Ninja H2 SX SE | given |
| Dash | 6.5" colour TFT, button-operated (no touch) | Kawasaki spec + owner |
| Dash part number (from identity message) | 25036-0039 = Ninja H2 SX SE | confirmed |
| **Dash frame** | **864 x 320 px**, **142 x 52 mm**, aspect ~2.7:1, ~6.1 px/mm | **confirmed** (dash's ClientInit message) |
| Frame area | The phone app is given the **whole** 864x320 frame (the stock SPIN map photo shows a bike-drawn header above the map, so this is worth re-checking visually with our own frames) | from ClientInit geometry; visual check pending |
| Frame transport | JPEG frames, *pulled* by the dash one request at a time | per SpinBridge docs; JPEG streaming worked in our test |
| Dash capability bits | 0x335 = phone call, screen copy, audio, packet extensions, requires focus control, two-wheeler | confirmed |
| Handlebar key codes the dash advertises | **12, 14, 30, 31** | confirmed |
| Key code -> physical button | **Unknown on this bike.** SpinBridge's docs interpret 12 = OK, 14 = Back, 30/31 = up/down ("two-way scroll wheel"). The H2 SX also handles Back itself on SpinBridge's home page, so Back never reaches the phone there | **to log** |
| mySPIN component in dash | C02.00.09 / P02.00.09 (build date May 2020), protocol version **2.0.9** | confirmed. Note: this is the Bosch module that talks to phones, **not** the dash's own firmware version, which this link does not show |
| Bike data rate | ~10 Hz (99-101 live frames per 10 s, steady) | confirmed |
| Speed accuracy | Dash/wheel speed reads **~4-6 % above GPS** (like the speedometer) | per SpinBridge's measurement on another H2 SX; not yet compared by us on this bike |
| Phone | Pixel 9 Pro, Android 17 | given |
| Stock palette (sampled from photos) | lime `#52B030`, deep green `#0C7A3C` (filled boxes only), redline red `#E43C24`, amber `#E4902F`, white, black `#000000` | sampled |
| Rev scale (stock) | 0-14 (x1000 r/min), red band 12-14 | verified from photos |

### Physical-size consequences for design
At ~6.1 px/mm: speed digits ~6.5 mm tall, gear ~7 mm, turn distance ~6 mm, bottom-bar values and clock ~3 mm, unit labels ~2 mm. Everything is drawn thick because JPEG softens thin lines.

---

## 4. Protocol summary (how the phone talks to the dash)

Source of truth: the open-source **SpinBridge** repo (`docs/PROTOCOL.md`, section 9 and 10), reverse-engineered by its author from Kawasaki SPIN 2.17.4 and Rideology 1.7.2, then **validated on the owner's 2024 bike** on 2026-12-08 for the connection and live-data parts. Upstream: <https://gitlab.com/FalkF/hackasaki-spinbridge> (WTFPL). We use the unmodified build at commit `ea0a462`.

This is **not** Bluetooth Low Energy/GATT. It is three stacked layers; **bike data does not travel over Bluetooth**, it rides the Wi-Fi TCP link.

### 4.1 Layers

```mermaid
sequenceDiagram
    autonumber
    participant D as Dash (TFT)
    participant P as Phone app
    Note over D,P: Layer 1: Bluetooth Classic RFCOMM, JSON lines. Phone is the SERVER, dash connects.
    P->>P: listen on RFCOMM service "MySpinBluetooth"<br/>UUID 31FD954E-8138-4367-A201-0276B9716FB1 (secure/bonded)
    D->>P: iviDetect / phoneInit ... (iviInitResponse version must be 3, customer Kawasaki, P2P + PIN)
    P-->>D: phone info, Wi-Fi Direct parameters
    Note over D,P: Layer 2: Wi-Fi Direct. Dash is ALWAYS group owner (GO intent 0 on phone).
    P->>D: join dash's P2P group (WPS PIN/keypad, 20 s timeout)
    D-->>P: UDP broadcast on port 8158 {hostname, port, manufacturer "Kawasaki"}
    Note over D,P: Layer 3: TCP (seen at 192.168.10.2:7195), binary "mySPIN screen protocol" 2.0.9
    P->>D: Ping(128)
    D->>P: ClientProtocolVersion(1) 2.0.x
    P->>D: ServerProtocolAck(2)  (then Ping every 500 ms)
    D->>P: ClientInit(11): 864x320, 142x52 mm, caps, key codes [12,14,30,31]
    P->>D: ServerInitAck(12), ServerInit(14), ServerInitDone(18)
    D->>P: ClientInitDone(17)
    loop every frame
        D->>P: FramebufferUpdateRequest(25)
        P-->>D: FramebufferUpdate(26) = one full-screen JPEG
    end
    D->>P: ClientCustomData(67, kind 5) = handlebar key press/release/click
    P->>D: Request(162, type 6) then OEMData(161, key 0x100)
    D-->>P: OEMData(161, key 0x300) = 33 x int32 live data (~10 Hz)
```

Key points:

- The **dash starts everything**; after ignition on it connects to the paired phone over Bluetooth by itself. The owner must additionally **select "Kawasaki SPIN"** in the dash menu to bring the phone app onto the screen.
- Screen-protocol framing: 9-byte header (`u8 type, 4 zero bytes, u32 payload length`), little-endian; strings are `u8 encoding, u16 length, bytes`. The **OEM data** (bike data) sub-channel uses `u32 command, u32 sequence, u32 payload length, payload`.
- No cryptographic authentication on the screen link; security is Bluetooth bonding + Wi-Fi Direct WPS. Our client must still validate that the TCP peer is the Bluetooth-negotiated Wi-Fi Direct group owner (SpinBridge does).
- SpinBridge waits 15 s of silence before declaring the link dead (the dash once went silent for 4 s at speed with all links still up).
- With the **launcher path** (Kawasaki SPIN installed and acting as a broker) frames are paced at max 15/20/30 fps. With **direct mode** the real frame rate is **not measured yet** (open item D5).

### 4.2 Live data

Start: send `Request(162, type 6)` then `OEMData(161)` key `0x100` (start LIVE_DATA). The dash echoes it and then streams `0x300` messages. Send at most one request at a time, >= 100 ms apart.

| Message | Direction | Meaning |
|---|---|---|
| `0x100` / `0x200` | -> dash | start / stop LIVE_DATA |
| `0x300` LIVE_DATA | <- dash | 33 x int32 (>= 132 bytes), ~10 Hz |
| `0x400` / `0x500` | -> dash | start / stop fault codes |
| `0x600` FAULT_CODE | <- dash | int16 ECU diagnostic code |
| `0x00010000` -> `0x00020000` | req / reply | INFO: odometer, trips, average consumption, range, **fuel gauge bars (6 on H2 SX)**, battery |
| `0x00030000` -> `0x00040000` | req / reply | SERVICE reminders |
| `0x000A0000` -> `0x000B0000` | req / reply | STATUS: wheel speed, gear, throttle, battery V |
| `0x000C0000` -> `0x000E0000` | req / reply | dash GENERAL settings incl. **units** (distance, fuel economy, temperature), clock |
| `0x00050000` -> `0x00070000` | req / reply | riding settings (read) |
| `0x02000000` -> `0x03000000` | req / reply | identity (part number + VIN; **we never store or publish the VIN**) |

**LIVE_DATA fields we care about** (`iN` = int32 at byte `4*N`):

| Field | Meaning | Scale / note |
|---|---|---|
| i13 | engine rpm | raw |
| i14 | wheel speed | raw; units follow i29; reads 4-6 % above GPS |
| i22 | gear | raw; encoding of neutral **[verify]** |
| i2 | coolant temperature | raw |
| i20 | throttle | raw |
| i16 | lean angle | x0.1 degrees |
| i1 | odometer | in the unit given by i29 |
| i0 | instantaneous fuel consumption | x0.1 |
| i3 | boost temperature | raw |
| i21 | boost pressure | raw ("%" in Rideology) |
| i7..i12 | IMU accel / rate X, Y, Z | 16-bit offset-binary (0x8000 = 0); accel scale 1.275e-4, rate 0.005 |
| i15 | acceleration | x0.01 |
| i19 | roll rate | x0.0078125 |
| i23 / i24 | suspension stroke rear / front | x0.015625 (SE only; read 0 on a non-SE) |
| i29..i32 | distance / mileage / temperature / tyre-pressure unit | 0 = km on i29 |

Not found in the protocol docs: an **ambient (air) temperature** source (the stock bar shows one); our mockup shows 23 C, so the data source is an open item (fallback: phone-side weather/sensor or drop it).

### 4.3 Write opcodes: NEVER send in phases 1-4

These change bike settings and some are applied **without confirmation on the dash**:

| Opcode | What it does |
|---|---|
| `0x00060000` | set riding settings (traction control, power mode, suspension...). The dash replies `0x00080000` with a rider-accept byte, so the rider must accept on the dash |
| `0x000D0000` | set general dash settings (clock, units...). **Applied without dash confirmation** |
| `0x01000000` | turn the "mail" icon on/off |

`0x00080000` is a dash *reply*, not a request. In SpinBridge the only screens that send writes are "Bike settings" and "Sync clock". Our app must contain **no code path** that emits these during phases 1-4.

---

## 5. Test log: 2026-12-08 (parked bike, phone on USB/adb)

Setup: bike parked, phone connected by USB to a laptop (adb), Bluetooth HCI snoop and logcat running, phone's own Wi-Fi hotspot **off**.

| Step | Result |
|---|---|
| Kawasaki SPIN with hotspot **off** | Wi-Fi Direct group formed with the dash in ~16 s; SPIN reached its "connected" state at 16:34 Lisbon time. The previous day the group formation had failed in a loop; the cause was the **phone hotspot being on** (the phone's Wi-Fi chip could not run hotspot and Wi-Fi Direct at the same time) |
| Rideology inside SPIN | Received live data from the dash at 10 packets/s (one every 100 ms). Values are not written to logs, and we cannot read them without root, hence the next step |
| Built SpinBridge unmodified (commit `ea0a462`), installed over USB | OK. Temporarily **disabled** Kawasaki SPIN (`pm disable-user`) because SPIN 2.26's CompanionService can relaunch SPIN when the bike appears and would steal the dash connection. Re-enabled afterwards; everything restored |
| SpinBridge **direct mode**, ignition on | Connected to the dash with **no SPIN involved in ~14 s**. 95-101 live frames per 10 s, steady for the whole session. Only read commands were sent |
| Dash ClientInit (read from the log) | 864x320 px, 142x52 mm, capabilities 0x335, key codes [12, 14, 30, 31], dash "ICC_6_5", mySPIN component C02.00.09 / P02.00.09, protocol 2.0.9, part 25036-0039 (H2 SX SE) |
| Rider observation | In the dash menu he had to choose "SPIN" before the app appeared. He reported the data on SpinBridge's Bike data page looked right (a detailed comparison against GPS is still to do) |
| Button latency | **Slow**. The rider reports button presses (e.g. scroll down in the menu) respond sluggishly with both SPIN and SpinBridge. Cause: each press goes dash -> phone (key event) -> render -> JPEG -> Wi-Fi Direct -> dash decode -> display. We have **not measured** milliseconds yet |
| Not yet done | Short ride > 1 km with SpinBridge logging to file; mapping of the 4 key codes to physical buttons; measuring frame rate and key-to-pixel latency |

Privacy note: raw logs contain the VIN and Bluetooth addresses; they are kept private and nothing in this document comes from them verbatim except protocol-level facts.

---

## 6. UX and layout plan

The full design (interactive, with controls, themes, rider flow, alerts and motion rules) lives in a separate document called "H2 SX dash app: rider flow and interactive mockups". The key decisions are reproduced here. All images below are **static renders at the real 864x320 size** of those mockups.

### 6.1 Reference: the stock cluster

Stock dash, home menu with the SPIN entry, and the stock rev-counter screen (green curved arc with a red band from 12 to 14). Third-party photos, used only as colour/layout reference; not for redistribution.

![Stock dash home menu with Kawasaki SPIN highlighted](images/stock-dash-01-home-menu-spin.png)

![Stock rev-counter screen (manufacturer render)](images/stock-dash-02-rev-counter-render.png)

![Stock rev-counter screen on a real bike](images/stock-dash-03-rev-counter-real-photo.png)

![Stock SPIN map: the bike keeps its own header above the phone's map](images/stock-dash-04-spin-map.png)

On the stock SPIN map the bike draws its own header (gear, ROAD label, speed) and footer, and the map has on-screen zoom/recenter buttons that cannot be pressed (no touch). In direct mode we receive the full frame, so we draw everything ourselves.

### 6.2 Decisions (final unless marked open)

1. **Map fills the whole frame**, heading-up, rider arrow low on screen so more road ahead is visible.
2. **Big maneuver card** at top-left (wide, short: arrow on the left, distance in the largest type, street name once, "then 90 m" only when the next turn is within ~150 m).
3. **Bottom-left black cluster (260x92 px)**: gear as a large **lime** character with no tile (turns **amber** at the shift point, does not blink), speed in white **right-aligned and shown only once** (amber when over the limit), and under them a **thin 4 px rev bar**.
4. **Rev bar (decided after several iterations)**: horizontal, solid and continuous, **only the lit part is drawn** (0 to current rpm; no empty track, no redline preview), scale 0-14k, lime up to 12k, red from 12k to 14k, meeting on a hard straight edge; only the two outer ends are rounded; no numeric rpm. The stock curved arc was rejected by the owner.
5. **Bottom status bar**, full width, 40 px (12 % of height), black with a thin lime top rule, like the stock one: fuel pump + 8-segment E-F wedge (amber with "LOW" when low), fuel consumption, ambient temperature, clock. Phone/battery/signal icons from the stock bar are left out.
6. **Speed-limit sign** at the bottom-right of the map, on the same line as the speed, for an instant comparison.
7. **Alerts** (fixed speed camera, average-speed section, red-light camera, level crossing/speed bump in v1; traffic and community hazards tagged v2): one chip at a time at the top of the map, never over the maneuver card; audio first; Middle dismisses.
8. **At 40 m before a turn** the maneuver card switches once to the accent colour and *holds* (no blinking: cheaper for JPEG and calmer).
9. **Three themes**: day (white-mode like), night (black-mode like), "sun" high-contrast; gauge cluster and bottom bar stay true black `#000000` in every theme. Automatic selection from the phone's light sensor with manual override.
10. **Menus are shallow**: max four rows plus an action, no animations or slide transitions, because every key press is a slow round trip. The dash menus: **Ready to ride** (Resume, Home, Quick loop, Free ride), **Quick loop** (length, curviness, heading, avoid, START), **Arrival** (Save ride, Park here, Home). Everything else (text search, waypoints, settings) stays on the phone.
11. **Open**: consumption units (L/100 km as drawn, or km/L like the stock bar; note the dash's own unit setting can be read read-only, so the app could simply follow it, see 9.2) and whether to keep the "38 km | 15:10" distance/arrival chip.

### 6.3 Guidance screen

Night, day and high-contrast variants (right turn in 300 m, fixed speed camera ahead, 74 km/h in 3rd gear, 80 km/h limit):

![Guidance screen, night](images/mockup-02-guidance-night.png)

![Guidance screen, day](images/mockup-01-guidance-day.png)

![Guidance screen, sun / high contrast](images/mockup-03-guidance-sun-highcontrast.png)

Annotated (numbers match the list below):

![Guidance screen annotated](images/mockup-04-guidance-night-annotated.png)

1. Maneuver arrow (one bold shape; exit number inside for roundabouts)
2. Distance to the turn (second-largest text; number first, small unit)
3. Street name
4. Speed (the only speed on screen)
5. Speed-limit sign
6. Gear (lime, amber at shift point)
7. Rev bar
8. Fuel (pump + E-F wedge)
9. Bottom bar: consumption, temperature, clock
10. Route line and rider arrow
11. Alert chip (icon, distance, enforced limit for cameras)
12. Distance left and arrival time (keep/drop undecided)

### 6.4 Other states

Turn imminent (<= 40 m, card turns accent colour and holds), off-route (rejoin without losing waypoints), roundabout with average-speed alert, and a stress state (shift point + low fuel + over the limit):

![Turn imminent](images/mockup-08-guidance-turn-imminent-night.png)

![Off route, rejoining](images/mockup-09-guidance-reroute-night.png)

![Roundabout, day, average-speed alert](images/mockup-11-guidance-roundabout-day.png)

![Shift point, low fuel, over the limit](images/mockup-10-guidance-shift-lowfuel-overlimit-night.png)

The rev bar at several rpm (1.2k, 6.8k, 11.9k, 12.6k = shift point, 13.6k = red zone):

![Rev bar states](images/mockup-12-rev-bar-states.png)

### 6.5 Dash menu screens (button-operated)

![Ready screen](images/mockup-05-ready-screen-night.png)

![Quick loop plan screen](images/mockup-06-quick-loop-plan-night.png)

![Arrival screen](images/mockup-07-arrival-night.png)

### 6.6 Phone planning screen

![Phone planning screen](images/mockup-13-phone-planning-screen-night.png)

Plans are saved on the phone and survive app close and reboot; a plan older than ~12 h asks before resuming (a starting value, not researched).

### 6.7 Handlebar controls (as designed)

| Button | Stock Kawasaki function | Use in our app | Caution |
|---|---|---|---|
| Upper MODE | highlight up; long hold changes riding mode | focus up / value up (short press only) | long hold belongs to the bike |
| Lower MODE | highlight down; long hold changes riding mode | focus down / value down | same |
| Middle (OK) | select; also opens the SPIN mirror while riding | OK: select, edit, dismiss alert, repeat last instruction | the bike also uses it to open mirroring; test what reaches the app |
| RESET | back; long hold goes to bike home | Back: cancel an edit, return to Ready | never rely on long hold |
| Fn | volume (with MODE) in SPIN Music/calls | leave to the system | not confirmed that Fn reaches the app |

Menus on the stock dash do not wrap from bottom to top and the buttons are small; hence short lists.

### 6.8 Rider flow (summary)

Plan on phone while stopped -> ignition on (service starts automatically on the bike's Bluetooth link; short chime when the dash is up) -> plan resumes after 5 s or on Middle -> active guidance with zero presses -> alert chip / off-route rejoin / link lost (phone keeps guiding by voice, dash catches up at current progress) -> arrival menu -> ignition off (ride saved, Wi-Fi Direct released). **Guidance state is owned by the phone's foreground service**; the dash is only a display that can attach and detach at any time.

### 6.9 Smooth motion (must be designed in)

| Problem | Technique |
|---|---|
| GPS ~1 Hz and noisy | small Kalman filter on position+velocity; dead-reckoning between fixes |
| Marker jumps between fixes | animate from the drawn position to each new estimate at display rate |
| Marker drifts beside the road | snap to route with segment projection and hysteresis (not nearest vertex) |
| Camera pans/rotates in steps | ease bearing and zoom continuously, wrap at 360, cap rotation speed |
| Route flickers on reroute | update one route source in place; never clear and redraw |
| Dash stream stutters | steady cadence the link can hold; drop late frames, never queue; constant JPEG quality; no full-screen flashes |
| Menu taps feel slow | render the new state on the very next frame; no transitions |

Auto-zoom starting values: zoom 14 above 90 km/h, 15 at 50-90, 16 below 50, ease to 17 inside 150 m of a turn.

---

## 7. App architecture

### 7.1 Build from scratch or fork? (please weigh in)

SpinBridge is **not just a protocol library**. It is a feature-rich WTFPL app (Java, minSdk 26, targetSdk 34, no third-party libraries beyond AndroidX) that already contains most of what we need on the *link* side and a surprising amount on the *app* side:

| In SpinBridge today | Relevance |
|---|---|
| `direct/` package (~2,600 lines Java): Bluetooth control, Wi-Fi Direct joiner (`P2pJoiner`), UDP discovery (`DashFinder`), TCP session (`DashSession`, `DashWire`), reconnect, auto-start on ignition, foreground service (`DirectLinkService`) | Exactly our link layers; **proven on the owner's bike** |
| `bike/`: decoding of LIVE_DATA/INFO/SERVICE/STATUS, unit handling, fault codes | Our BikeLink |
| `render/`: ARGB bitmap -> JPEG -> frame, capped ~30 fps; frame requests are answered once per request and held until content changes (max 1 s), JPEG encoding off the main thread | Our frame pipeline (and lessons: sending unrequested frames made request loops pile up and delayed button handling) |
| `nav/`: planner and routers for **Valhalla, OSRM, BRouter** (online, or BRouter app), "curvy routes", "I'm feeling lucky" loops, place search (Photon), GPX/KML/Google Maps link import, turn-by-turn following, spoken turns | Overlaps our routing, but **online**, not on-device GraphHopper |
| `content/` map: OpenStreetMap map in a **WebView** with caching of tiles along routes; works with the phone locked; map + HUD overlay with rpm bar | Overlaps our map, but WebView-based and **not offline-first vector** |
| Track timer, performance timing (0-100), ride log, weather, phone-notification turns, music | Mostly **not wanted** |
| Bike settings writes | **Not wanted** (write opcodes) |

So the real question is: **(A) greenfield Kotlin app that ports/uses SpinBridge's `direct/`, `bike/` and `render/` code and replaces map+routing with MapLibre+GraphHopper, or (B) fork SpinBridge and swap its map/routing/UI layers, or (C) run SpinBridge as-is and only contribute upstream.** The owner's current plan is A: his priorities are fully offline vector maps, on-device GraphHopper curvy routing, and a custom UI that matches the stock cluster, which SpinBridge's WebView/online-router architecture does not give. Please say whether A is wise or whether B saves months, and what you would do about the Java/Kotlin split.

### 7.2 Modules

```mermaid
flowchart LR
    subgraph Phone["Android app: one foreground service"]
        direction TB
        LOC["LocationSource<br/>fused GPS + Kalman + dead reckoning"]
        ROUTER["Router<br/>GraphHopper on-device<br/>profiles: fastest / curvy / extra curvy / loop"]
        NAV["GuidanceEngine<br/>snap-to-route, off-route, instructions,<br/>cue timing, alerts matcher"]
        MAP["MapEngine<br/>MapLibre GL Native, offline vector tiles,<br/>day/night/sun styles"]
        BIKE["BikeLink<br/>read-only LIVE_DATA/INFO parser"]
        STATE["RideState (single source of truth)<br/>plan, progress, bike data, alerts<br/>persisted to local storage"]
        REND["DashRenderer<br/>offscreen 864x320: map + overlay"]
        ENC["FrameEncoder<br/>JPEG, tuned quality, drop-late"]
        LINK["DashLink<br/>BT RFCOMM + Wi-Fi Direct + UDP + TCP"]
        INPUT["InputMapper<br/>key codes -> UI actions"]
        TTS["VoiceGuidance<br/>Android TTS + audio focus"]
        UI["Phone UI (Compose)<br/>planning, settings, preview of dash frame"]
        SET["Settings"]
    end
    DASH(["Bike dash<br/>864x320 TFT, 4 buttons"])
    LOC --> NAV
    ROUTER --> NAV
    NAV --> STATE
    BIKE --> STATE
    STATE --> REND
    MAP --> REND
    REND --> ENC --> LINK
    LINK <-->|"Bluetooth + Wi-Fi Direct + TCP"| DASH
    LINK -->|"key events"| INPUT --> STATE
    LINK --> BIKE
    STATE --> TTS
    UI <--> STATE
    SET --> STATE
```

| Module | Responsibility | Notes / candidate tech |
|---|---|---|
| **MapEngine** | Offline vector map, day/night/sun styles, route + alert layers, heading-up follow, auto-zoom | MapLibre GL Native for Android; tiles from an OSM extract (e.g. MBTiles/PMTiles made with Planetiler/OpenMapTiles **[verify which container the current Android SDK loads best]**); glyphs/sprites bundled |
| **Router** | Offline routing, custom models, loop generation, instructions | GraphHopper with a graph **pre-built on a PC** from the same OSM extract; encoded values incl. `curvature`; per-request custom model for Balanced/Curvy/Extra (needs flexible or landmark mode, not contraction hierarchies **[verify]**); memory-mapped storage |
| **GuidanceEngine** | Snap to route (segment projection + hysteresis), off-route detection and rejoin keeping waypoints, instruction timing by seconds-to-turn, alert matching ~15 s ahead | Own code; `maplibre-navigation-android` is a reference (a 2026 code review there flagged a vertex-only snapping regression) |
| **BikeLink** | Phase 4+: parse 0x300/INFO/STATUS, expose typed flows (rpm, speed, gear, fuel bars, consumption) | Port SpinBridge's `bike/` logic; **read-only by construction** (no write opcode constants compiled in) |
| **DashLink** | BT RFCOMM server, Wi-Fi Direct join, UDP discovery, TCP session, ping/keepalive, reconnect | Port/reuse SpinBridge's `direct/`; validates that the TCP peer = negotiated GO |
| **DashRenderer** | Compose the 864x320 frame: MapLibre map layer + our own overlays (maneuver card, cluster, bar, chips) | Overlays drawn with plain Canvas (cheap, deterministic) rather than a Compose window; **map capture is the big unknown (7.4)** |
| **FrameEncoder** | ARGB -> JPEG at tuned quality, size-capped, off the render thread | Bitmap.compress or libjpeg-turbo via JNI **[verify speed]** |
| **InputMapper** | Key codes 12/14/30/31 (+ action press/release/click/long) -> `Up/Down/OK/Back` per screen, debouncing (two Backs within a few hundred ms) | Mapping is **to be logged on the bike** |
| **VoiceGuidance** | TTS cues with audio focus ducking, intercom-friendly, early+confirm cues scaled by speed, "less chatty" mode | Android TextToSpeech |
| **ForegroundService** | Owns RideState and all of the above; started on ignition (Bluetooth ACL event) or manually; survives screen off | `foregroundServiceType` choices for Android 17 **[verify]** |
| **Settings** | Themes, units, alert types, voice, curviness defaults | DataStore |
| **Phone UI** | Planning (search, via points, curviness, loops), plan persistence, a live preview of the exact dash frame (very useful for development) | Jetpack Compose |

### 7.3 Data flow and threading

```mermaid
flowchart TB
    GPS["GPS fixes ~1 Hz"] --> KF["Kalman / dead reckoning<br/>(location thread)"]
    KF --> G["GuidanceEngine<br/>(single-thread dispatcher)"]
    R["Router calls<br/>(background executor, cancellable)"] --> G
    BL["Bike data 10 Hz<br/>(IO thread: TCP reader)"] --> S["RideState<br/>(immutable snapshots, StateFlow)"]
    G --> S
    K["Dash key events<br/>(IO thread)"] --> IM["InputMapper"] --> S
    S -->|"changed? mark dirty"| RT["Render thread<br/>(owns GL context / MapLibre)"]
    FR["Dash FramebufferUpdateRequest<br/>(IO thread)"] -->|"wants a frame"| RT
    RT --> E["Encoder thread (JPEG)"] --> W["TCP writer"] --> D(["Dash"])
    S --> V["Voice cues (TTS)"]
    S --> P["Phone UI (main thread)"]
```

Principles:

- **One source of truth** (`RideState`) written only from the guidance thread; everything else reads immutable snapshots. The dash is just another observer, so connecting or dropping the link never restarts guidance.
- **Main thread is for the phone UI only.** SpinBridge's own history (before 2026-11-06) shows what happens otherwise: frame work queued ahead of handlebar events on the main thread caused late, out-of-step button response.
- **Pull-based frames**: the dash requests, we answer **exactly one frame per request**, and hold the request until something changed (cap ~1 s so the dash does not time out). Never send unrequested frames except one kick-off frame after 3 s of silence (otherwise a second request loop starts and never ends, per SpinBridge docs).
- **Dirty-flag rendering**: re-render only when state affecting pixels changed (position tick, rpm bucket change, key press, alert change). A 10 Hz rpm feed must not cause 10 full map renders per second; quantise rpm/speed to what the pixels can show.

### 7.4 Frame pipeline and the rendering problem (the main risk)

```mermaid
flowchart LR
    A["State change<br/>or dash request"] --> B["Map layer<br/>MapLibre offscreen render<br/>864x280 map area"]
    B --> C["Compose overlays on Canvas<br/>card, cluster, bar, chips, alert"]
    C --> D["ARGB_8888 864x320"]
    D --> E["JPEG encode<br/>(q ~ 70-85, tune)"]
    E --> F["Send FramebufferUpdate(26)<br/>over Wi-Fi Direct TCP"]
    F --> G["Dash decodes and shows"]
```

Candidates for capturing MapLibre output **with the phone locked** (none of these is proven by us yet, so a **spike is planned**, see Phase 0.5):

1. **MapSnapshotter** (offscreen, asynchronous snapshots of a style/camera): simple, but built for one-off images; may be too slow for continuous 10-15 fps.
2. **MapView in texture mode** hosted in a window of a `VirtualDisplay` / `Presentation` at 864x320, read back via `ImageReader`/`PixelCopy`: continuous, independent of the phone's screen, but windowing on a locked phone and GL context lifetime under Doze are risks.
3. **Render the map ourselves** from vector tiles with our own renderer (e.g. a thin C++/Skia path or a CPU rasteriser): big effort, only if 1-2 fail.
4. **Reduce what the map has to do**: render the map at a lower rate (e.g. 5-10 fps; maps change slowly) and composite overlays/gauges at a higher rate on top of the *last map bitmap*. Probably a good idea whichever of 1-3 we choose.

(SpinBridge's solution is a WebView/Leaflet map that it screen-captures; its docs note the old map froze when the screen was off and was fixed on 2026-11-14, so a locked-screen map is possible but fragile.)

### 7.5 Latency budget and ideas

Current state (SPIN and SpinBridge direct mode on the owner's bike): sluggish key response, **not measured**. Components of key -> pixel latency:

`key press on bars -> dash MCU -> Wi-Fi Direct -> phone TCP reader -> InputMapper -> state update -> render (map? overlays only?) -> JPEG -> TCP write -> dash decode -> LCD`

Ideas, roughly in order of expected gain:

1. **Key events take a fast path**: bypass the periodic render tick; mark the state dirty and render the frame immediately on the render thread; menus have **no map** at all (flat colours, tiny JPEGs).
2. **Menu screens never touch MapLibre**; they are pure Canvas (cheap to render and very small when JPEG-encoded).
3. **Answer the pending frame request immediately** if one is waiting; if none is pending, keep ready a pre-rendered next frame ("render-ahead" for the likely next focus state, since menus have <= 5 rows, we could pre-render the 2 neighbouring states).
4. **JPEG quality and size**: SpinBridge uses q=80 (the Bosch SDK default). UI screens compress well at lower quality; map frames need more. Choose quality per screen type, size-cap each frame, keep quality constant *within* a screen type to avoid shimmer.
5. **No animation frames** in menus (one frame per state change).
6. **Drop, don't queue**: if a newer state exists when a frame is ready to send, discard the stale frame.
7. **Measure first**: log timestamps at key receive, render start/end, encode end, write end; plus the dash's own `FPS-IVI`-style counters if exposed in direct mode. Only the dash-side display delay is unobservable from the phone (it could be estimated by filming).

Targets are proposals, not measurements: aim for key->pixel well under ~200 ms median for menus and a steady >= 10 fps map **[verify what is achievable]**. Expected bottleneck is render+encode and the dash's pull cadence rather than Wi-Fi throughput (a 864x320 JPEG is on the order of tens of KB **[verify]**).

### 7.6 Locked-phone operation

- The foreground service must own the Bluetooth RFCOMM server socket, Wi-Fi Direct session, GPS subscription and the render/encode loops. SpinBridge's direct mode already works with the phone locked (its docs say the bike connects over Bluetooth also with the phone locked and the service auto-starts on the next ignition).
- Hold the right wake locks only while the link is up; show a persistent notification; handle battery optimisation exemptions.
- Reality check on power: one reviewer of another nav app measured a full battery falling to 12 % in ~50 minutes of navigation (CPU ~80 %). Rendering + JPEG + GPS + Wi-Fi Direct is power-heavy; thermal throttling in a jacket pocket or tank bag is a risk **[verify with a long test]**.

### 7.7 Testing without the bike

- A desktop **fake dash** (SpinBridge ships `tools/fake-dash.py`, TCP side only, over home Wi-Fi) to test the screen protocol and save received JPEGs.
- Recorded LIVE_DATA logs for **replay** into BikeLink and a demo-drive mode for guidance.
- Golden-image tests: render each dash screen at 864x320 and compare against the mockups in `images/`.
- Phone-side live preview of the exact frame being sent.

---

## 8. Phased development plan

Each phase ends with a demo and an exit criterion; do not start the next one until it is met. Estimates deliberately omitted; the owner is a developer using AI help and works in spare time.

| # | Phase | Deliverables | Exit criteria |
|---|---|---|---|
| **0** | **Skeleton** (phone only, no bike) | Kotlin Android project (Gradle, CI), MapLibre map, location puck, foreground-service stub, settings screen, Compose shell | App builds reproducibly; map follows GPS on the Pixel; service survives screen off for 30 min |
| **0.5** | **Rendering spike** (recommended addition) | Minimal program that renders a MapLibre map offscreen at 864x320 and writes frames continuously **with the screen locked** | Choose among options 1-4 in 7.4 with measured fps, CPU and battery numbers |
| **1** | **Offline maps** | Portugal then Iberia extract -> vector tiles; own day/night/sun styles tuned for 6 px/mm and JPEG; glyphs/sprites bundled; map data manager | Airplane-mode ride-along: pan/zoom z5-z16 all over Portugal with no network; map readable on a rendered 864x320 preview; storage size documented |
| **2** | **Offline routing** | GraphHopper graph built from the **same** extract (on PC), shipped to phone; profiles Fastest/Curvy/Extra curvy using `curvature`; loop generator (length + heading); instructions -> maneuver model; off-route + rejoin | Offline route Lisbon -> Ericeira in a few seconds; Curvy and Extra visibly and measurably curvier than Fastest; reroute keeps waypoints; unit tests over recorded routes |
| **3** | **Gauge overlay with mock data** | DashRenderer: all screens in section 6 as native Canvas; demo-drive; phone preview of dash frame; day/night/sun switching | Golden-image tests match the mockups; menu render time within a target set from the phase 0.5 measurements; no jank on a simulated 10 Hz data feed |
| **4** | **Real bike data (read-only)** | DashLink (port/reuse of SpinBridge `direct/`) + BikeLink; ride log to file; bike-link status UI; logs of **key code -> button** mapping | On a >= 1 km ride: rpm, speed, gear, fuel bars and consumption match the dash display and GPS (speed within the known 4-6 % offset); **zero write opcodes** emitted (checked by a test and by log review); key mapping documented |
| **5** | **Dash output** | Frames to the dash through the pipeline of 7.4, InputMapper -> menus, foreground service owning everything, reconnect on ignition cycle, voice | A full ride with navigation on the dash and the phone **locked**: no stalls > 1 s, sustained frame rate recorded, key->pixel latency measured and compared to SPIN/SpinBridge baseline |
| **6** | **(Optional, last) Firmware** | Understanding (and possibly modifying) the dash firmware, e.g. to improve latency or add data | Only after everything above works; brick risk is accepted by the owner; no part of 0-5 depends on it |

Later (v2, needs a network): live traffic, community hazard reports, SCDB or other licensed camera databases.

---

## 9. Risks and open questions

### 9.1 Risks

| Risk | Why it matters | Mitigation / question for the reviewer |
|---|---|---|
| **Offscreen map rendering while locked** | Core of the plan; unproven for MapLibre | Phase 0.5 spike; option 4 (low-rate map + high-rate overlays); worst case a custom renderer |
| **Android 17 background / foreground-service rules** | Newer than SpinBridge's target SDK 34; restrictions on starting FGS from background, Bluetooth/Wi-Fi Direct and location in background, "nearby devices" permissions | Early permission/FGS test on the real phone; use an exempted FGS type and Bluetooth ACL trigger **[verify the exact Android 17 rules]**. Question: what did the reviewer see change in recent Android versions? |
| **Wi-Fi radio contention** | Wi-Fi Direct to the dash conflicts with a phone hotspot (observed: the group formation failed with the hotspot on); also affects any simultaneous Wi-Fi use, so the phone is effectively **offline** while connected unless mobile data is used | Design for offline-first (that is the plan); document "turn hotspot off"; detect and warn |
| **Latency / frame rate** | Slow button response is already the main complaint | Section 7.5; measure in phase 0.5 and 4 |
| **Dash-side behaviour unknowns** | e.g. frame request cadence, what the dash shows between frames, long-press and Fn delivery, whether Middle (which opens SPIN mirroring on the bike) is delivered to us | Log everything in phase 4; keep UI usable with only up/down/OK |
| **Bike safety** | Dash writes could change riding settings (traction control, suspension) | No write opcodes compiled in until a deliberate, separate decision; test parked; rider-facing UI must be glanceable; no complex interaction while moving |
| **Rider distraction** | Small screen, gloves, speed | Audio first; one maneuver per glance; limit text; large type (design rules in section 6) |
| **Phone power and heat** | Continuous GPS, rendering, JPEG, Wi-Fi Direct | Dirty-flag rendering, quantised updates, long-run tests with battery/thermal logging |
| **GraphHopper on Android** | Recent versions are server-oriented (Java 17+, memory); graph size for Iberia; per-request custom models need non-CH modes | Prebuild graph on PC; memory-mapped storage; check APK/data size and cold-start time; consider alternatives (Valhalla, BRouter) if too heavy |
| **Data licensing** | OSM is ODbL (attribution/share-alike on derived databases); camera data from SCDB is **personal use only**, not redistributable; Waze data feed is not usable | Use OSM-derived camera/hazard data only for v1; do not bundle SCDB |
| **Legal / redistribution** | Interop with hardware the owner owns; EU Directive 2009/24/EC Art. 6 allows decompilation for interoperability within limits (SpinBridge's LEGAL.md analyses this under German law; Portuguese law not checked) | Publish only our own code and notes; never ship Kawasaki/Bosch APKs, SDK or extracted assets; not legal advice |
| **Speed-camera law** | Portugal bans devices that *detect or disturb* enforcement equipment (Código da Estrada Art. 84(3)); press treats apps showing known fixed locations as legal; Spain reportedly fines sharing of mobile-radar locations; France only allows "danger zones" | Fixed locations from OSM only; no live community police reports in v1; location-aware disabling in other countries is a possible feature |
| **Upstream drift** | Kawasaki SPIN and the dash may update; SPIN >= 2.20 loads its whitelist from a Bosch cloud service; SPIN 2.26's CompanionService relaunches SPIN when the bike appears | Direct mode does not need SPIN; keep SPIN disabled/uninstalled on the riding phone; keep a protocol test suite |
| **Maintainability** | A one-person project with AI assistance | Keep modules small, tests on protocol and rendering; stay close to SpinBridge's proven code where possible |

### 9.2 Open questions

Design:
- Consumption units: L/100 km (as drawn) vs km/L (stock). Could the app **follow the bike's own unit setting** (read-only `0x000C0000` request returns the dash's fuel-economy unit, distance and temperature units)?
- Keep or drop the "38 km | 15:10" distance/arrival chip at the bottom right?
- With only the lit part of the rev bar drawn, red appears only once past 12k, so there is no visual warning while approaching redline. Add a subtle marker at 12k, or keep as decided?
- Source for **ambient temperature** on the status bar.
- Fuel indicator: INFO message gives 6 fuel bars (H2 SX); the mockup draws 8 segments. Map 6 -> 8, or draw 6?

Protocol / hardware (to answer by logging on the bike):
- Which physical button sends key codes 12, 14, 30, 31, and do Fn or long presses ever arrive? Does the Middle button press that opens SPIN on the bike also reach the app?
- Real frame rate and key->pixel latency in direct mode (SpinBridge item D5).
- Gear field encoding (neutral), and whether the fuel bar and consumption values are available in direct mode without any write.
- Does the dash behave the same when the app starts after ignition (cold start) as on reconnect (D6)?

Architecture:
- Fork SpinBridge (B) vs greenfield (A) (section 7.1).
- Kotlin rewrite of SpinBridge's Java link code, or call it as a library?
- Map capture strategy (section 7.4).
- GraphHopper vs a lighter on-device router for the "curvy" profile.

---

## 10. References and links

**Project and protocol**
- SpinBridge (WTFPL): <https://gitlab.com/FalkF/hackasaki-spinbridge>
  - Protocol: <https://gitlab.com/FalkF/hackasaki-spinbridge/-/blob/main/docs/PROTOCOL.md> (section 9 bike data, section 10 direct connection)
  - Install / direct mode: <https://gitlab.com/FalkF/hackasaki-spinbridge/-/blob/main/docs/INSTALL.md>
  - Legal analysis: <https://gitlab.com/FalkF/hackasaki-spinbridge/-/blob/main/docs/LEGAL.md>
  - Navigation: <https://gitlab.com/FalkF/hackasaki-spinbridge/-/blob/main/docs/NAVIGATION.md>
- Kawasaki SPIN and Rideology FAQ: <https://www.global-kawasaki-motors.com/kawasaki_connect/en/spin.html>
- Bosch mySPIN press kit: <https://www.bosch-presse.de/pressportal/de/media/pressemappen/press_kit_73473_en.pdf>

**Bike manuals and reviews**
- H2 SX SE owner's manual (menus, controls): <https://blownfuse.co/kawasaki/ninja-h2-sx-se/2022-kawasaki-ninja-h2-sx-se-menu-mode-screen-owners-manual/>
- Meter and shift-up indicator: <https://blownfuse.co/kawasaki/ninja-h2-sx-se/2022-kawasaki-ninja-h2-sx-se-meter-instruments-owners-manual/>
- Kawasaki SPIN app section: <https://blownfuse.co/kawasaki/ninja-h2-sx-se/2022-kawasaki-ninja-h2-sx-se-kawasaki-spin-app-owners-manual/>
- RevZilla review (switchgear): <https://www.revzilla.com/common-tread/2025-kawasaki-h2-sx-se-vs-ninja-1100sx-se-comparison-review>
- US recall for the 2022 H2 SX SE dash software (the speedometer could blank; fix = reprogram): <https://static.oemdtc.com/Recall/22V913/RCRIT-22V913-6621.pdf>

**Stack**
- GraphHopper custom models (curvature): <https://docs.graphhopper.com/guides/custom-model>
- MapLibre Native Android: <https://maplibre.org/maplibre-native/android/>
- LocationComponent `setMaxAnimationFps`: <https://maplibre.org/maplibre-native/android/api/-map-libre%20-native%20-android/org.maplibre.android.location/-location-component/set-max-animation-fps.html>
- maplibre-navigation-android: <https://github.com/maplibre/maplibre-navigation-android>
- OSM speed cameras / enforcement relation: <https://wiki.openstreetmap.org/wiki/Relation:enforcement>
- Camera data and licence: SCDB terms <https://www.scdb.info/en/terms_of_use/>

**Law**
- Código da Estrada Art. 84 (Portugal): <https://dgsl.pt/legislacao/ce/artigo/84>

**UX research basis** (summary of the "Motorcycle turn-by-turn UX" research): voice-first guidance reduces glances; one maneuver per glance; show the road ahead; never announce a bend like a junction; recover from a missed turn by rejoining the planned route and keeping waypoints; high-contrast themes with automatic switching; controls sized for gloves or none at all; make curviness a dial; keep rider data secondary; be light on the phone.

### Files in this handover

```
h2sx-handover/
  H2SX-dash-app-handover.md      (this file)
  images/
    stock-dash-*.png             4 stock cluster photos/renders (reference only)
    mockup-*.png                 13 static renders of the final dash design (864x320 unless noted)
```
