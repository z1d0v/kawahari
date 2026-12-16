# Kawahari Offline OSM Map Pipeline

Builds a matched offline **region pack** from a single Geofabrik `.osm.pbf` extract so vector tiles, curvy routing, offline search, and directional speed cameras always agree.

## Output Pack Layout

```text
out/<region>/
├── manifest.json     # Region ID, UTC build date, file sizes, SHA-256 checksums
├── map.pmtiles       # Vector tiles (OpenMapTiles schema via Planetiler) for MapLibre Native 11.12+
├── routing/          # BRouter .rd5 segments + lookups.dat
├── search.db         # SQLite FTS5 index (places, streets, POIs)
└── hazards.db        # SQLite directional Relation:enforcement speed cameras + level crossings
```

## Build & Sync a Region Pack to Your Phone

```bash
# Optional: enable search.db & hazards.db generation
python3 -m venv tools/map-pipeline/.venv
tools/map-pipeline/.venv/bin/pip install osmium

# Build a full region pack (PMTiles + BRouter .rd5 + FTS5 + directional cameras) and push over USB
tools/map-pipeline/.venv/bin/python tools/map-pipeline/build_pack.py --region switzerland --push-adb

# Or serve over LAN Wi-Fi for one-tap sync from Kawahari Settings -> Maps
tools/map-pipeline/.venv/bin/python tools/map-pipeline/build_pack.py --region switzerland --serve
```
