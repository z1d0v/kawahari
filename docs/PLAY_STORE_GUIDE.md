# Google Play Launch & Commercial Release Guide

This guide covers everything needed to publish the commercial `play` flavor of **Kawahari** on Google Play cleanly and compliantly.

---

## 1. Flavor Architecture (`foss` vs `play`)

| Flavor | Audience / Channel | Backend Defaults | Output |
| :--- | :--- | :--- | :--- |
| **`foss`** | GitHub Releases & Obtainium (free, MIT open source) | Community OpenFreeMap + rate-limited Nominatim + BRouter `.rd5` | `kawahari-<version>.apk` |
| **`play`** | Google Play Store (paid app or commercial release) | Dedicated self-hosted Photon + Cloudflare R2/S3 pack CDN (`ALLOW_PUBLIC_FALLBACK=false` once `KAWAHARI_PHOTON_URL` is configured) | `kawahari-<version>-play.apk` / `.aab` |

Build a signed Play Store App Bundle (`.aab`):

```bash
./gradlew :app:bundlePlayRelease \
  -PKAWAHARI_PHOTON_URL=https://geocode.example.com \
  -PKAWAHARI_PACK_CATALOG_URL=https://packs.example.com/catalog.json \
  -PKAWAHARI_ROUTING_CDN_URL=https://packs.example.com/routing
```

---

## 2. Trademark-Safe Store Listing Copy

Never use third-party trademarks (*Kawasaki*, *Ninja*, *H2 SX*, *SPIN*, *Bosch*) in the app title, launcher icon, or brand name. Use factual nominative compatibility phrasing only:

- **App Title (30 chars max):** `Kawahari — Offline Moto Nav`
- **Short Description (80 chars max):** `Offline curvy motorcycle & walking GPS with 6.5" mySPIN 2.0.9 TFT dash support.`
- **Compatibility & Non-Affiliation Paragraph (include in Full Description):**
  > *Kawahari works standalone on any Android phone for motorcycle riding and walking, and optionally pairs read-only with compatible 6.5″ mySPIN 2.0.9 motorcycle TFT displays (such as 2022–2026 Ninja H2 SX / SE) directly from your locked pocket.*
  > *Disclaimer: Kawahari is an independent project and is not affiliated with, endorsed by, or sponsored by Kawasaki Motors or Robert Bosch GmbH. Compatibility with future motorcycle firmware updates cannot be guaranteed.*

---

## 3. Google Play Sensitive Permission Declarations

### A. `ACCESS_BACKGROUND_LOCATION`
- **Core feature justification:** Turn-by-turn motorcycle and walking navigation while the phone screen is turned off in a rider's jacket pocket (both for Bluetooth helmet voice guidance and for projecting live navigation onto a compatible motorcycle TFT display).
- **Prominent in-app disclosure & demo video (required by Play review):** Record a 30–45 s screen capture showing:
  1. Launching Kawahari and accepting the riding safety notice.
  2. Granting location permission and starting an active route.
  3. Locking the screen / backgrounding the app while the persistent navigation notification continues live GPS turn-by-turn guidance.

### B. Foreground Service Types (`location`, `connectedDevice`)
- **`location`:** Active turn-by-turn navigation & optional ride trip recording while screen is off.
- **`connectedDevice`:** Maintaining the local Bluetooth RFCOMM + Wi-Fi Direct session with the paired motorcycle TFT display while the phone stays locked in the rider's pocket.

### C. Privacy Policy & Data Safety Form
- **Privacy Policy URL:** `https://github.com/z1d0v/kawahari/blob/main/PRIVACY.md` (or mirror on your domain).
- **Data Safety answers:**
  - *Does your app collect or share user data?* **No** (no accounts, no analytics, no ad SDKs, no cloud sync; location stays on-device; optional search queries go only to your configured geocoder without user identifiers).

---

## 4. Pre-Launch Checklist

- [ ] Deploy self-hosted Photon (`infra/docker-compose.yml`) and verify HTTPS `/api` & `/reverse`.
- [ ] Publish regional offline packs + `catalog.json` (`tools/map-pipeline/publish_catalog.py`) to Cloudflare R2 / S3.
- [ ] Upload `app-play-release.aab` to Play Console Closed Testing track (personal developer accounts require **12+ opted-in testers for 14 continuous days**; organization accounts with D-U-N-S skip the 14-day gate).
- [ ] Verify Google Play App Signing key vs GitHub keystore (keep Play App Signing distinct from FOSS Obtainium signing, or enroll your upload key carefully).
- [ ] Complete multi-OEM testing (Pixel + Samsung OneUI + Xiaomi HyperOS) and US/UK Imperial unit verification.
- [ ] Verify all 8 localized store listings (`en`, `es`, `fr`, `it`, `ja`, `pt-PT`, `pt-BR`, `de`).
