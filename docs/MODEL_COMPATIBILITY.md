# Motorcycle Model-Year, Trim & Regional Compatibility Predictions

> **Independent engineering note:** Kawahari is an unofficial, clean-room mySPIN 2.0.9 companion not affiliated with Kawasaki Motors or Robert Bosch GmbH. Behaviors below distinguish between **hardware-verified** observations (2024 EU Ninja H2 SX SE) and **engineering predictions** for adjacent model years, Base (non-SE) trims, and regional markets (US, UK, Japan).

---

## 1. Model-Year & Trim Hardware Matrix (2022–2026)

Both the **Base Ninja H2 SX** and **Ninja H2 SX SE** share the same 2022+ Bosch electronics core: 6.5″ full-color TFT instrument cluster (`ICC_6_5`, `864×320` mySPIN viewport), dual Bosch ARAS radar (ACC, FCW, BSD), VHA, ESS, KTRC, KQS, KEBC, and Bosch mySPIN 2.0.9.

| Model / Year | 6.5″ TFT + mySPIN | Dual Radar (ARAS) | KECS Skyhook Suspension | Brembo Stylema | Auto High-Beam (AHB) | TPMS / Heated Grips / Cornering Lights | Kawahari Status |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :--- |
| **2022 H2 SX (Base)** | Yes | Yes | **No** (manual Showa) | No | **No** | Market-dependent / Optional | **Predicted compatible** (KECS hidden cleanly) |
| **2022 H2 SX SE** | Yes | Yes | **Yes** | Yes | **No** | Standard (most markets) | **Predicted compatible** |
| **2023 H2 SX (Base)** | Yes | Yes | **No** (manual Showa) | No | Yes (windshield cam) | Market-dependent / Optional | **Predicted compatible** |
| **2023 H2 SX SE** | Yes | Yes | **Yes** | Yes | Yes | Standard | **Predicted compatible** |
| **2024 H2 SX (Base)** | Yes | Yes | **No** (manual Showa) | No | Yes | Market-dependent / Optional | **Predicted compatible** |
| **2024 H2 SX SE (EU)** | Yes | Yes | **Yes** | Yes | Yes | Standard | **Hardware-verified** |
| **2025–2026 H2 SX / SE** | Yes | Yes | SE only | SE only | Yes | SE standard; RIDEOLOGY Cerence voice license added in select markets | **Predicted compatible** (see §3 below) |

---

## 2. Predicted Wire-Protocol Differences (Base vs SE & Model Years)

### A. Base H2 SX (Non-SE) vs H2 SX SE
1. **No KECS Electronic Suspension (`RIDING_SETTINGS 0x00070000`):**
   - **Prediction:** On a Base H2 SX (manual Showa forks/shock), the ECU either returns a shorter `RIDING_SETTINGS` frame (fewer than 16 `int32` fields) OR returns `0` / `0xFF` / `-1` sentinel values in indices `i4` (load adjust), `i5` (preload), `i7` (KECS mode), `i8..i11` (F/R compression/rebound damping), and `i12` (rider load mode).
   - **How Kawahari handles it:** `DashProtocol.parseRidingSetup()` accepts any payload `>= 7 × int32` (28 bytes), validates KECS enums strictly within `1..3` / `1..11`, sets `BikeModelProfile.trim = H2_SX_BASE` when valid Riding Mode/Power/KTRC/KQS/KEBC exist with zero KECS values, and displays *"Mechanical suspension detected (Base H2 SX — no KECS)"* instead of bogus values.
2. **Optional / Absent TPMS (`LIVE_DATA 0x00000300`):**
   - **Prediction:** Base bikes without factory TPMS sensors report `0`, `255` (`0xFF`), or out-of-range sentinel integers in `fields[4]` / `fields[5]`.
   - **How Kawahari handles it:** `DashTcpClient` rejects `0`, `255`, and values outside `10..500`, hiding the Tyre Pressure row completely when sensors are absent.
3. **Read-Only Safety Across All Trims:**
   - Kawahari **never** emits `0x00060000` (riding/KECS write) or `0x01000000` (mail write), enforced by `ReadOnlySafetyTest`. Even if future firmware alters `RIDING_SETTINGS` layouts, Kawahari cannot write corrupt parameters to the bike.

### B. 2022 vs 2023–2024 vs 2025–2026 Firmware Differences
1. **2022 MY (pre-AHB):**
   - **Prediction:** Identical mySPIN 2.0.9 screen framing (`864×320` JPEG pull, `keyCode 12/14/30/31`). `IDENTITY` part number (`25036-xxxx`) differs slightly from 2023–2024 AHB clusters, and `GENERAL_SETTINGS` may have minor enum/padding differences in unused slots.
   - **Mitigation:** `DashProtocol.encodeClockOnlyGeneralSettings()` clones all 12 `int32` fields byte-for-byte from the bike's own fresh read and mutates **only** day/month/year/hour/minute, so benign model-year enum variations are preserved untouched.
2. **2023–2024 MY (AHB added):**
   - **Prediction:** Virtually identical dash firmware; AHB is handled locally by the cluster/headlight ECU and does not change the mySPIN viewport or OEM telemetry opcodes.
3. **2025–2026 MY (RIDEOLOGY Cerence Voice Command & Firmware Refreshes):**
   - **Prediction:** Kawasaki added Cerence voice command licensing via *RIDEOLOGY THE APP MOTORCYCLE* alongside existing SPIN support. Potential subtle risks to watch for in user logs:
     - Slightly incremented mySPIN minor version (`2.0.10` / `2.1.x`) — Kawahari accepts any `major in 1..9` without hard-rejecting minor revisions.
     - Bluetooth RFCOMM contention if **both** *RIDEOLOGY* and *Kawasaki SPIN* are installed and enabled simultaneously — users should keep stock SPIN disabled while running Kawahari.
     - Possible addition of new OEM fields past `i32` in `LIVE_DATA` or extra trailing bytes in `INFO` / `GENERAL_SETTINGS` — Kawahari slices only verified leading offsets (`>= 33 * 4`, `>= 12 * 4`) so trailing extensions never break parsing.

---

## 3. Regional Specification Differences (US vs EU/UK vs Japan)

| Market | Typical Trim Availability | Cluster Distance & Speed | Fuel Economy | Temperature | Date / Clock Format | Kawahari Auto-Sync Behavior |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **EU (Continental)** | Base & SE (+ Tourer / Performance packs) | `km`, `km/h` | `L/100 km` | `°C` | `DD/MM/YYYY`, `24h` | Auto-matches Metric (`km`, `km/h`, `L/100 km`, `°C`) |
| **UK** | Base & SE | `mi`, `mph` | `mpg (UK)` | `°C` | `DD/MM/YYYY`, `24h` | Auto-matches Imperial UK (`mi`, `yd`, `mph`, `mpg`, `°C`) |
| **US / North America** | Predominantly **SE** (Base rarely/not imported) | `mi`, `mph` | `mpg (US)` | `°F` | `MM/DD/YYYY`, `12h` | Auto-matches Imperial US (`mi`, `ft`, `mph`, `mpg`, `°F`), preserves `12h` clock during clock sync |
| **Japan (JDM)** | SE & Base | `km`, `km/h` | `km/L` | `°C` | `YYYY/MM/DD`, `24h` | Auto-matches Metric + `km/L`, Japanese CJK TFT labels & `name:ja` map labels |

> **Important US / UK wire verification note:** On US/UK clusters set to `mph`, confirm on real hardware whether `LIVE_DATA.fields[14]` (wheel speed) and `INFO.fields[0]/[7]` (odometer/range) are transmitted by the ECU in canonical metric (`km/h` / `km`) or already converted to `mph` / `miles`. Kawahari's **Copy Diagnostic Report** (Settings → About) captures zero-VIN `OEM GENERAL` + `Trim` + `Market` metadata so US/UK riders can verify this in one tap.

---

## 4. Multi-OEM Android Compatibility Matrix

Locked-pocket Bluetooth RFCOMM + Wi-Fi Direct P2P behaves differently across Android vendors:

| Phone OEM | Known Quirk | Kawahari Mitigation |
| :--- | :--- | :--- |
| **Google Pixel** | Cleanest Wi-Fi Direct & CompanionDeviceManager wake; STA Wi-Fi AP still blocks P2P join | Automatic STA Wi-Fi AP preflight check + 1-tap Wi-Fi drop helper |
| **Samsung OneUI** | Aggressive "Sleeping / Deep Sleeping Apps" kills background RFCOMM listener; first `discoverPeers()` after `removeGroup()` often returns `BUSY (2)` | `OemPowerHelper` surfaces 1-tap *Unrestrict* battery banner in Cockpit/Settings; `WifiDirectJoiner` retries `discoverPeers()` with backoff up to 3 times |
| **Xiaomi / Redmi / POCO (HyperOS / MIUI)** | Strict MIUI Battery Saver + Autostart gates suspend background BLE/RFCOMM and throttle P2P scans | `OemPowerHelper` banner + `WifiDirectJoiner` automatic P2P re-scan loop |
| **OnePlus / OPPO / Realme (OxygenOS / ColorOS)** | Aggressive background app freezer after screen-off | `OemPowerHelper` *Unrestrict* guidance + CompanionDeviceManager presence wake |
| **Huawei / Honor** | PowerGenie terminates background services unless App Launch is set to Manual | `OemPowerHelper` *Unrestrict* guidance |

---

## 5. Community Verification Checklist

Help verify untested model years & regions (copy **Settings → About → Support Diagnostics** — zero VIN, zero GPS):

- [x] **2024 Ninja H2 SX SE (EU / Metric)** — Google Pixel (verified: 60 FPS TFT, handlebar `▲`/`▼`/`SELECT`/`↩`, fuel bars, range, KECS, clock sync, locked-pocket wake)
- [ ] **2022 Ninja H2 SX / SE (pre-AHB)** — verify `GENERAL_SETTINGS` clock sync & `RIDING_SETTINGS`
- [ ] **2023 Ninja H2 SX Base (non-SE)** — verify KECS-absent `RIDING_SETTINGS` payload length & TPMS suppression
- [ ] **2024–2026 Ninja H2 SX SE (US / Imperial)** — verify `12h` clock sync & raw units of `LIVE_DATA[14]` / `INFO[0]`
- [ ] **2024–2026 Ninja H2 SX SE (UK / Imperial UK)** — verify `mpg (UK)` & `yd`/`mi` formatting
- [ ] **2024–2026 Ninja H2 SX SE (Japan / JDM)** — verify `km/L` & Japanese TFT + `name:ja` map rendering
- [ ] **Samsung Galaxy S23/S24/S25 (OneUI 6/7)** & **Xiaomi HyperOS** — verify locked-pocket wake & Wi-Fi Direct join
