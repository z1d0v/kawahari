# Kawahari (川針) Roadmap & Field Checklist

## Completed Core Capabilities
- **Direct Read-Only mySPIN 2.0.9 Link** (`:dash:link`) with Bluetooth RFCOMM + Wi-Fi Direct auto-join + `BikeConnectionReceiver` ignition wake.
- **VSYNC-Free `864×320` TFT Renderer** (`:dash:render`) with solar themes, rally curve pace-notes (`HAIRPIN` / `SHARP`), low-fuel range guardian, and handlebar quick-action menus.
- **100% Offline Navigation Engine** (`:nav:engine`, `:nav:data`): BRouter 3-profile curvy routing, SRTM elevation & twistiness sparklines, multi-country `.rd5` border merging, multi-pack FTS5 search, directional speed cameras, and fuel-along-route discovery.
- **GPX, Share-to-Kawahari & Saved Rides**: Android Share Sheet (`geo:`, Google Maps/OSM links, `.gpx` from WhatsApp/Kurviger/Calimoto), multi-waypoint shaping, and local Saved Rides library.
- **Silent Ride Recorder & Telemetry Summary**: Automatic >10 km/h recording, speed/lean-colored mini-map trace, max lean L/R, and 500 m privacy-trimmed GPX export.

---

## Bike Field Validation (Phase 0.1–0.3 on 2024 Ninja H2 SX SE)
Run these checks on the physical bike (see also `docs/protocol/phase-0.1-checklist.md`):
1. **Pocket Auto-Start (< 10 s):** Lock phone in pocket, turn ignition ON, verify `BikeConnectionReceiver` wakes `RideForegroundService` and renders on the TFT with zero phone taps.
2. **Viewport Geometry Lock:** Take one photo of the live TFT and confirm `Full Cluster` vs `Map Viewport Only` (avoiding any double header/footer).
3. **Handlebar Switchgear Verification:** Confirm left-bar `UP` opens **Quick Actions** (`Detour +2 km`, `Fuel along route`, `Skip waypoint`, `Helmet voice`, `Dash theme`), `DOWN` opens **Fuel Along Route**, `OK` selects/dismisses alert, and `RESET` goes back.

---

## TODO (Later)
- **[Item #5] Hosted Full Offline Pack CDN + Resumable Background Downloads**
  - Automated monthly GitHub Actions / Cloudflare R2 pipeline running `tools/map-pipeline/build_pack.py` for European regions (`portugal`, `spain`, `iberia`, `france`, `italy`, `switzerland`, `austria`, `germany`, `uk`) with `manifest.json` + SHA-256 checksums.
  - Android `WorkManager` foreground download worker with `HTTP Range` resume so multi-GB `map.pmtiles` packs finish reliably with the screen locked or across Wi-Fi interruptions, eliminating the need for a PC to sync vector map tiles, offline search, and speed cameras.
