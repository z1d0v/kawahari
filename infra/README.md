# Kawahari Commercial / Self-Hosted Backend Infrastructure

When distributing Kawahari commercially (e.g. Google Play) or scaling to many riders, do **not** point builds at free public OpenStreetMap Nominatim (`nominatim.openstreetmap.org`) or Komoot demo Photon (`photon.komoot.io`).

This directory provides a minimal, low-cost (~€10–€25/month) self-hosted backend matching `ServiceEndpoints` in `:nav:data`:

1. **Self-Hosted Photon Geocoder (`docker-compose.yml` + `Caddyfile`)** — handles forward place/address search (`/api`) and tap-to-address reverse geocoding (`/reverse`) with automatic HTTPS and zero user logging.
2. **Static Pack & Routing CDN (Cloudflare R2 / Hetzner Object Storage / S3)** — hosts pre-built regional offline packs (`catalog.json` + `<region>/manifest.json`, `map.pmtiles`, `search.db`, `hazards.db`, `.rd5` segments) with zero egress fees on Cloudflare R2.

## 1. Deploy Self-Hosted Photon

On a Linux VPS (8–16 GB RAM, 60–120 GB NVMe depending on regional vs planet index):

```bash
cd infra
cat <<'EOF' > .env
GEOCODER_DOMAIN=geocode.example.com
PHOTON_REGION=planet
PHOTON_JAVA_PARAMS=-Xmx10g
EOF
docker compose up -d
```

Verify health:

```bash
curl "https://geocode.example.com/api?q=Stelvio&limit=3"
curl "https://geocode.example.com/reverse?lat=46.5286&lon=10.4530&limit=3"
```

## 2. Build & Publish Hosted Regional Offline Packs

Build regional bundles using `tools/map-pipeline/build_pack.py` and generate the global CDN `catalog.json`:

```bash
python3 tools/map-pipeline/build_pack.py --region alps --pbf /path/to/alps-latest.osm.pbf --out tools/map-pipeline/out/alps
python3 tools/map-pipeline/publish_catalog.py \
  --packs-root tools/map-pipeline/out \
  --base-url https://packs.example.com
```

Upload `tools/map-pipeline/out/` to Cloudflare R2 (or S3/Hetzner) using `rclone`:

```bash
rclone sync tools/map-pipeline/out r2:kawahari-packs --fast-list --transfers 8
```

Optional: mirror BRouter `.rd5` routing tiles into `https://packs.example.com/routing/` so global 5°×5° offline routing also comes off your own CDN instead of `brouter.de`.

## 3. Build Commercial Google Play Bundle with Custom Endpoints

Pass your backend URLs as Gradle properties or environment variables when building the `play` flavor:

```bash
./gradlew :app:bundlePlayRelease \
  -PKAWAHARI_PHOTON_URL=https://geocode.example.com \
  -PKAWAHARI_PACK_CATALOG_URL=https://packs.example.com/catalog.json \
  -PKAWAHARI_ROUTING_CDN_URL=https://packs.example.com/routing
```

When `KAWAHARI_PHOTON_URL` is set on the `play` flavor, `BuildConfig.ALLOW_PUBLIC_FALLBACK` automatically switches to `false`, guaranteeing zero calls to public OSM Nominatim or Komoot demo servers.
