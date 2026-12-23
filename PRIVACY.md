# Privacy Policy — Kawahari (川針)

**Effective date:** December 19, 2026  
**Developer:** z1d0v  
**Repository:** https://github.com/z1d0v/kawahari

## Summary

**Kawahari has no user accounts, no cloud sync, no advertising SDKs, no analytics, and no tracking.**

It works standalone on any Android phone as an offline-first navigation app and optionally connects read-only to a Kawasaki Ninja H2 SX SE instrument dash. Your location, favorites, routes, trip recordings, and bike diagnostics stay strictly local on your device.

## Data Stored on Your Device

All personal and navigation data is kept inside Android's private app storage (`filesDir` and `SharedPreferences`, with Android cloud backup disabled via `android:allowBackup="false"`):

- Saved places (**Home**, **Work**, starred favorites, and recent searches)
- Active and saved routes (`active-plan.json`, `saved-rides.json`)
- Optional trip summaries and telemetry logs (`ride-history.json`, `ride-logs/*.{csv,gpx}`) — toggleable in **Settings**; GPX exports automatically trim 500 m around trip start and end
- Downloaded offline region packs (`packs/`)
- Optional read-only bike summary (odometer, service reminder, battery voltage, dash model/part number, mySPIN version). **Your bike's VIN is never stored, logged, or transmitted.**

You can delete all stored data at any time by clearing telemetry logs inside **Settings**, clearing Android app storage, or uninstalling Kawahari.

## Optional Network Requests

When full offline region packs are installed, maps, routing, place search, and speed-camera alerts work completely offline with zero network traffic.

When you are online and use live map streaming, live search, or in-app map downloads, Kawahari contacts only public open-data endpoints (no API keys or user identifiers are sent by Kawahari):

- **OpenFreeMap** (`tiles.openfreemap.org`) — vector map tiles when no local `.pmtiles` file is installed
- **OpenStreetMap Nominatim** (`nominatim.openstreetmap.org`) and **Komoot Photon** (`photon.komoot.io`) — live place search and tap-to-address lookup
- **BRouter routing tile servers** — downloading offline `.rd5` region routing segments you explicitly request (or auto-download for your detected region)
- **User-configured LAN Pack Server** — only if you manually enter a local URL in **Settings → Offline Maps → Pack Server**

## Permissions

- **Location (`ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `ACCESS_BACKGROUND_LOCATION`):** Live GPS position, turn-by-turn guidance, speed display, and detecting your local offline map region. Never uploaded to any Kawahari server.
- **Notifications (`POST_NOTIFICATIONS`) & Foreground Service:** Keeps turn-by-turn voice guidance and optional locked-pocket dash streaming alive while the screen is off or in the background.
- **Vibrate (`VIBRATE`):** Used for optional eyes-up pocket haptic turn cues during walking navigation (toggleable in the Route Sheet or **Settings**).
- **Bluetooth & Nearby Wi-Fi (`BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN`, `NEARBY_WIFI_DEVICES`):** Optional — requested only if you enable the Kawasaki Ninja H2 SX SE dash link. Unused during standalone phone navigation.

## Contact

Questions or privacy inquiries can be opened via GitHub Issues at https://github.com/z1d0v/kawahari/issues.
