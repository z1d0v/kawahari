# Privacy Policy — Kawahari (川針)

**Effective date:** December 28, 2026  
**Developer:** z1d0v  
**Repository:** https://github.com/z1d0v/kawahari

## Summary

**Kawahari has no user accounts, no cloud sync, no advertising SDKs, no analytics, and no tracking.**

It works standalone on any Android phone as an offline-first navigation app for riding and walking, and optionally connects read-only to compatible 6.5″ mySPIN 2.0.9 motorcycle TFT instrument displays (such as 2022–2026 Ninja H2 SX / SE). Your location, favorites, routes, trip recordings, and bike diagnostics stay strictly local on your device.

## Data Stored on Your Device

All personal and navigation data is kept inside Android's private app storage (`filesDir` and `SharedPreferences`, with Android cloud backup disabled via `android:allowBackup="false"`):

- Saved places (**Home**, **Work**, starred favorites, and recent searches)
- Active and saved routes (`active-plan.json`, `saved-rides.json`)
- Optional trip summaries and telemetry logs (`ride-history.json`, `ride-logs/*.{csv,gpx}`) — toggleable in **Settings**; GPX exports automatically trim 500 m (or imperial equivalent) around trip start and end
- Downloaded offline region packs (`packs/`)
- Optional read-only bike summary (odometer, service reminder, battery voltage, detected trim/market, dash model/part number, mySPIN version, cluster unit settings). **Your bike's VIN is never stored, logged, or transmitted.**
- Optional local crash trace (`last-crash.txt`) used only if you explicitly tap **Settings → About → Support diagnostics** to copy a redacted diagnostic report (which strips VINs and GPS coordinates and is never sent automatically).

You can delete all stored data at any time by clearing telemetry logs inside **Settings**, clearing Android app storage, or uninstalling Kawahari.

## Optional Network Requests

When full offline region packs are installed, maps, routing, place search, and speed-camera alerts work completely offline with zero network traffic.

When you are online and use live map streaming, live search, or in-app map downloads, Kawahari sends only anonymous technical requests (no accounts, cookies, advertising IDs, or device identifiers):

- **Map tiles:** OpenFreeMap (`tiles.openfreemap.org`) or the build's configured vector tile server when no local `.pmtiles` file is installed
- **Place search & reverse geocoding:** The build's configured Photon geocoder (commercial builds) or public OpenStreetMap Nominatim / Komoot Photon / Open-Meteo (open-source FOSS builds)
- **Offline region downloads:** The build's configured offline pack CDN (`catalog.json` / `.rd5` mirror) or BRouter routing tile servers when you explicitly download a region
- **User-configured LAN Pack Server:** Only if you manually enter a URL in **Settings → Offline Maps → Pack Server**

## Permissions

- **Location (`ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `ACCESS_BACKGROUND_LOCATION`):** Live GPS position, turn-by-turn guidance while locked in your pocket, speed display, and detecting your local offline map region. Never uploaded to any tracking server.
- **Notifications (`POST_NOTIFICATIONS`) & Foreground Service:** Keeps turn-by-turn voice guidance and optional locked-pocket TFT streaming alive while the screen is off or in the background.
- **Vibrate (`VIBRATE`):** Used for optional eyes-up pocket haptic turn cues during walking navigation (toggleable in **Settings**).
- **Bluetooth & Nearby Wi-Fi (`BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN`, `NEARBY_WIFI_DEVICES`):** Optional — requested only if you enable the compatible motorcycle TFT dash link. Unused during standalone phone navigation.

## Non-Affiliation Notice

Kawahari is an independent project and is not affiliated with, endorsed by, or sponsored by Kawasaki Motors or Robert Bosch GmbH. Map data © OpenStreetMap contributors.

## Contact

Questions or privacy inquiries can be opened via GitHub Issues at https://github.com/z1d0v/kawahari/issues.
