#!/usr/bin/env python3
"""
Kawahari Offline OpenStreetMap Region-Pack Builder.

Builds a single version-matched offline pack for a European region:
  out/<region>/
    ├── manifest.json     (metadata + SHA-256 checksums)
    ├── map.pmtiles       (Planetiler OpenMapTiles vector tiles for MapLibre Native)
    ├── routing/          (BRouter .rd5 segment tiles + lookups.dat)
    ├── search.db         (SQLite FTS5 offline place/road/POI index)
    └── hazards.db        (SQLite directional speed cameras + crossings)

Examples:
  tools/map-pipeline/.venv/bin/python tools/map-pipeline/build_pack.py --region switzerland
  tools/map-pipeline/.venv/bin/python tools/map-pipeline/build_pack.py --region switzerland --push-adb
"""

import argparse
import hashlib
import json
import math
import shutil
import sqlite3
import subprocess
import sys
import urllib.request
from datetime import datetime, timezone
from pathlib import Path

REGIONS = {
    "austria": {
        "pbf_urls": [("austria-latest.osm.pbf", "https://download.geofabrik.de/europe/austria-latest.osm.pbf")],
        "rd5_tiles": ["E5_N45.rd5", "E10_N45.rd5", "E15_N45.rd5"],
    },
    "france": {
        "pbf_urls": [("france-latest.osm.pbf", "https://download.geofabrik.de/europe/france-latest.osm.pbf")],
        "rd5_tiles": ["W5_N45.rd5", "E0_N40.rd5", "E0_N45.rd5", "E5_N40.rd5", "E5_N45.rd5"],
    },
    "germany": {
        "pbf_urls": [("germany-latest.osm.pbf", "https://download.geofabrik.de/europe/germany-latest.osm.pbf")],
        "rd5_tiles": ["E5_N45.rd5", "E5_N50.rd5", "E10_N45.rd5", "E10_N50.rd5"],
    },
    "iberia": {
        "pbf_urls": [
            ("portugal-latest.osm.pbf", "https://download.geofabrik.de/europe/portugal-latest.osm.pbf"),
            ("spain-latest.osm.pbf", "https://download.geofabrik.de/europe/spain-latest.osm.pbf"),
        ],
        "rd5_tiles": ["W10_N35.rd5", "W10_N40.rd5", "W5_N35.rd5", "W5_N40.rd5", "E0_N35.rd5", "E0_N40.rd5"],
    },
    "italy": {
        "pbf_urls": [("italy-latest.osm.pbf", "https://download.geofabrik.de/europe/italy-latest.osm.pbf")],
        "rd5_tiles": ["E5_N40.rd5", "E5_N45.rd5", "E10_N35.rd5", "E10_N40.rd5", "E10_N45.rd5", "E15_N35.rd5", "E15_N40.rd5"],
    },
    "portugal": {
        "pbf_urls": [("portugal-latest.osm.pbf", "https://download.geofabrik.de/europe/portugal-latest.osm.pbf")],
        "rd5_tiles": ["W10_N35.rd5", "W10_N40.rd5"],
    },
    "spain": {
        "pbf_urls": [("spain-latest.osm.pbf", "https://download.geofabrik.de/europe/spain-latest.osm.pbf")],
        "rd5_tiles": ["W10_N35.rd5", "W10_N40.rd5", "W5_N35.rd5", "W5_N40.rd5", "E0_N35.rd5", "E0_N40.rd5"],
    },
    "switzerland": {
        "pbf_urls": [("switzerland-latest.osm.pbf", "https://download.geofabrik.de/europe/switzerland-latest.osm.pbf")],
        "rd5_tiles": ["E5_N45.rd5", "E10_N45.rd5"],
    },
}

PLANETILER_JAR_URL = "https://github.com/onthegomap/planetiler/releases/download/v0.8.4/planetiler.jar"
BROUTER_SEGMENTS_BASE = "https://brouter.de/brouter/segments4"
BROUTER_LOOKUPS_URL = "https://raw.githubusercontent.com/abrensch/brouter/master/misc/profiles2/lookups.dat"


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as fh:
        while chunk := fh.read(1024 * 1024):
            h.update(chunk)
    return h.hexdigest()


def download(url: str, dest: Path):
    dest.parent.mkdir(parents=True, exist_ok=True)
    if dest.exists() and dest.stat().st_size > 0:
        print(f"[cache] {dest.name} ({dest.stat().st_size / (1024*1024):.1f} MB)", flush=True)
        return
    tmp = dest.with_suffix(dest.suffix + ".part")
    print(f"[dl] {url} -> {dest}", flush=True)
    curl_bin = shutil.which("curl")
    if curl_bin:
        subprocess.run(
            [
                curl_bin, "-fSL", "-C", "-",
                "--retry", "5", "--retry-delay", "5",
                "--connect-timeout", "30",
                "--speed-limit", "10240", "--speed-time", "60",
                "-A", "Kawahari-MapPipeline/0.1",
                "-o", str(tmp),
                url,
            ],
            check=True,
        )
    else:
        req = urllib.request.Request(url, headers={"User-Agent": "Kawahari-MapPipeline/0.1"})
        with urllib.request.urlopen(req, timeout=180) as resp, tmp.open("wb") as out:
            shutil.copyfileobj(resp, out, length=1024 * 1024)
    tmp.replace(dest)
    print(f"[dl] done {dest.name} ({dest.stat().st_size / (1024*1024):.1f} MB)", flush=True)


def merge_pbfs_if_needed(pbf_paths: list[Path], merged_path: Path) -> Path:
    if len(pbf_paths) == 1:
        return pbf_paths[0]
    if merged_path.exists() and merged_path.stat().st_size > 0:
        print(f"[cache] {merged_path.name} ({merged_path.stat().st_size / (1024*1024):.1f} MB)")
        return merged_path

    import osmium

    print(f"[merge] merging {[p.name for p in pbf_paths]} -> {merged_path.name}...", flush=True)
    tmp = merged_path.with_name(f"{merged_path.stem}.part.osm.pbf")
    if tmp.exists():
        tmp.unlink()
    mir = osmium.MergeInputReader()
    for p in pbf_paths:
        mir.add_file(str(p))
    with osmium.SimpleWriter(str(tmp), overwrite=True) as writer:
        mir.apply(writer, simplify=True)
    tmp.replace(merged_path)
    print(f"[merge] done {merged_path.name} ({merged_path.stat().st_size / (1024*1024):.1f} MB)", flush=True)
    return merged_path


def find_java21_bin() -> str:
    candidates: list[Path] = []
    mise_java = Path.home() / ".local/share/mise/installs/java"
    if mise_java.is_dir():
        for entry in sorted(mise_java.iterdir(), reverse=True):
            if any(v in entry.name for v in ("21", "22", "23", "24", "25")):
                bin_path = entry / "bin/java"
                if bin_path.is_file():
                    candidates.append(bin_path)
    for jvm_dir in sorted(Path("/usr/lib/jvm").glob("java-2*"), reverse=True):
        bin_path = jvm_dir / "bin/java"
        if bin_path.is_file():
            candidates.append(bin_path)
    if candidates:
        return str(candidates[0])
    java_bin = shutil.which("java")
    if not java_bin:
        raise RuntimeError("java 21+ not found in PATH or mise installs")
    return java_bin


def build_pmtiles_jar(pbf_path: Path, out_pmtiles: Path, work_dir: Path, max_heap: str):
    jar_path = work_dir / "planetiler-0.8.4.jar"
    download(PLANETILER_JAR_URL, jar_path)

    java_bin = find_java21_bin()

    out_pmtiles.parent.mkdir(parents=True, exist_ok=True)
    data_dir = work_dir / "planetiler-data"
    data_dir.mkdir(parents=True, exist_ok=True)
    tmp_dir = work_dir / "planetiler-tmp"
    tmp_dir.mkdir(parents=True, exist_ok=True)

    cmd = [
        java_bin,
        f"-Xmx{max_heap}",
        "-jar", str(jar_path),
        f"--osm-path={pbf_path}",
        f"--data-dir={data_dir}",
        f"--tmpdir={tmp_dir}",
        "--download",
        f"--output={out_pmtiles}",
        "--force",
    ]
    print("[planetiler]", " ".join(cmd), flush=True)
    subprocess.run(cmd, check=True)
    print(f"[planetiler] built {out_pmtiles} ({out_pmtiles.stat().st_size / (1024*1024):.1f} MB)", flush=True)


def download_brouter_segments(region_cfg: dict, routing_dir: Path):
    routing_dir.mkdir(parents=True, exist_ok=True)
    for tile in region_cfg["rd5_tiles"]:
        download(f"{BROUTER_SEGMENTS_BASE}/{tile}", routing_dir / tile)
    download(BROUTER_LOOKUPS_URL, routing_dir / "lookups.dat")


def bearing_deg(lat1: float, lon1: float, lat2: float, lon2: float) -> float:
    rlat1, rlat2 = math.radians(lat1), math.radians(lat2)
    dlon = math.radians(lon2 - lon1)
    y = math.sin(dlon) * math.cos(rlat2)
    x = math.cos(rlat1) * math.sin(rlat2) - math.sin(rlat1) * math.cos(rlat2) * math.cos(dlon)
    return (math.degrees(math.atan2(y, x)) + 360.0) % 360.0


def parse_speed(raw: str | None) -> int | None:
    if not raw:
        return None
    digits = "".join(ch for ch in raw if ch.isdigit())
    return int(digits) if digits else None


def build_sqlite_dbs(pbf_path: Path, search_db: Path, hazards_db: Path):
    try:
        import osmium
    except ImportError:
        print(
            "[warn] pyosmium not installed — skipping search.db & hazards.db.\n"
            "       Install with: python3 -m venv tools/map-pipeline/.venv && tools/map-pipeline/.venv/bin/pip install osmium",
            file=sys.stderr,
        )
        return

    for db in (search_db, hazards_db):
        if db.exists():
            db.unlink()

    s_conn = sqlite3.connect(search_db)
    s_conn.executescript(
        """
        PRAGMA synchronous = OFF;
        PRAGMA journal_mode = MEMORY;
        CREATE TABLE places (
            id INTEGER PRIMARY KEY,
            name TEXT NOT NULL,
            subtitle TEXT,
            lat REAL NOT NULL,
            lon REAL NOT NULL,
            importance INTEGER NOT NULL DEFAULT 1
        );
        CREATE VIRTUAL TABLE places_fts USING fts5(name, subtitle, content='places', content_rowid='id');
        """
    )

    h_conn = sqlite3.connect(hazards_db)
    h_conn.executescript(
        """
        PRAGMA synchronous = OFF;
        PRAGMA journal_mode = MEMORY;
        CREATE TABLE hazards (
            id TEXT PRIMARY KEY,
            type TEXT NOT NULL,
            lat REAL NOT NULL,
            lon REAL NOT NULL,
            maxspeed INTEGER,
            bearing_deg REAL
        );
        CREATE INDEX idx_hazards_lat_lon ON hazards(lat, lon);
        """
    )

    place_importance = {
        "city": 100, "town": 80, "village": 60, "suburb": 50,
        "hamlet": 35, "locality": 25, "neighbourhood": 20,
    }

    node_coords: dict[int, tuple[float, float]] = {}
    enforcement_rels: list[tuple[int, str, int | None, int | None, int | None, int | None]] = []
    camera_nodes: dict[int, tuple[float, float, int | None]] = {}

    class Handler(osmium.SimpleHandler):
        def __init__(self):
            super().__init__()
            self.places_batch = []
            self.hazards_batch = []

        def node(self, n):
            if not n.location.valid():
                return
            tags = n.tags
            lat, lon = n.location.lat, n.location.lon

            place = tags.get("place")
            name = tags.get("name")
            name_en = tags.get("name:en")
            alt_name = tags.get("alt_name")
            extra_names = " · ".join(v for v in (name_en, alt_name) if v and v != name)
            amenity = tags.get("amenity")
            shop = tags.get("shop")
            tourism = tags.get("tourism")
            building = tags.get("building")
            if place in place_importance and name:
                sub = f"{place} · {extra_names}" if extra_names else place
                self.places_batch.append((n.id, name, sub, lat, lon, place_importance[place]))
            elif amenity == "fuel":
                brand = tags.get("brand") or tags.get("operator") or ""
                station_name = name or (f"{brand} Fuel" if brand else "Fuel Station")
                subtitle = f"fuel · {brand}" if brand else "fuel"
                self.places_batch.append((n.id, station_name, subtitle, lat, lon, 45))
            elif name and amenity in ("restaurant", "cafe", "bar", "pub", "fast_food", "pharmacy", "hospital", "parking", "motorcycle_parking"):
                self.places_batch.append((n.id, name, amenity, lat, lon, 28))
            elif name and shop:
                self.places_batch.append((n.id, name, f"shop · {shop}", lat, lon, 24))
            elif name and tourism in ("viewpoint", "hotel", "motel", "guest_house", "attraction", "museum", "camp_site"):
                self.places_batch.append((n.id, name, tourism, lat, lon, 32))
            elif name and building and building != "no":
                self.places_batch.append((n.id, name, "building", lat, lon, 15))

            if len(self.places_batch) >= 5000:
                s_conn.executemany("INSERT OR IGNORE INTO places VALUES (?,?,?,?,?,?)", self.places_batch)
                self.places_batch.clear()

            highway = tags.get("highway")
            railway = tags.get("railway")
            if highway == "speed_camera":
                maxspd = parse_speed(tags.get("maxspeed"))
                camera_nodes[n.id] = (lat, lon, maxspd)
                node_coords[n.id] = (lat, lon)
            elif railway == "level_crossing":
                self.hazards_batch.append((f"rail-{n.id}", "LEVEL_CROSSING", lat, lon, None, None))

        def relation(self, r):
            if r.tags.get("type") != "enforcement":
                return
            enf = r.tags.get("enforcement", "")
            if enf not in ("maxspeed", "average_speed", "traffic_signals"):
                return
            htype = {
                "maxspeed": "FIXED_SPEED_CAMERA",
                "average_speed": "AVERAGE_SPEED_ZONE",
                "traffic_signals": "RED_LIGHT_CAMERA",
            }[enf]
            from_id = via_id = to_id = None
            for m in r.members:
                if m.type == "n":
                    if m.role == "from":
                        from_id = m.ref
                    elif m.role in ("via", "device"):
                        via_id = m.ref
                    elif m.role == "to":
                        to_id = m.ref
            maxspd = parse_speed(r.tags.get("maxspeed"))
            enforcement_rels.append((r.id, htype, from_id, via_id, to_id, maxspd))

    print(f"[osm] scanning {pbf_path.name} for places, cameras & enforcement relations...", flush=True)
    handler = Handler()
    handler.apply_file(str(pbf_path), locations=False)
    if handler.places_batch:
        s_conn.executemany("INSERT OR IGNORE INTO places VALUES (?,?,?,?,?,?)", handler.places_batch)

    needed = {nid for _, _, f, v, t, _ in enforcement_rels for nid in (f, v, t) if nid is not None}
    if needed:
        class CoordPass(osmium.SimpleHandler):
            def node(self, n):
                if n.id in needed and n.location.valid():
                    node_coords[n.id] = (n.location.lat, n.location.lon)

        print(f"[osm] resolving {len(needed)} enforcement relation nodes for travel direction...", flush=True)
        CoordPass().apply_file(str(pbf_path), locations=False)

    directional_device_ids = set()
    for rel_id, htype, from_id, via_id, to_id, maxspd in enforcement_rels:
        device = node_coords.get(via_id) if via_id else None
        if not device:
            continue
        brg = None
        if from_id in node_coords and to_id in node_coords:
            f_lat, f_lon = node_coords[from_id]
            t_lat, t_lon = node_coords[to_id]
            brg = bearing_deg(f_lat, f_lon, t_lat, t_lon)
        elif from_id in node_coords:
            f_lat, f_lon = node_coords[from_id]
            brg = bearing_deg(f_lat, f_lon, device[0], device[1])
        h_conn.execute(
            "INSERT OR REPLACE INTO hazards VALUES (?,?,?,?,?,?)",
            (f"enf-{rel_id}", htype, device[0], device[1], maxspd, brg),
        )
        if via_id:
            directional_device_ids.add(via_id)

    for nid, (lat, lon, maxspd) in camera_nodes.items():
        if nid not in directional_device_ids:
            h_conn.execute(
                "INSERT OR IGNORE INTO hazards VALUES (?,?,?,?,?,?)",
                (f"cam-{nid}", "FIXED_SPEED_CAMERA", lat, lon, maxspd, None),
            )
    if handler.hazards_batch:
        h_conn.executemany("INSERT OR IGNORE INTO hazards VALUES (?,?,?,?,?,?)", handler.hazards_batch)

    s_conn.execute("INSERT INTO places_fts(places_fts) VALUES('rebuild')")
    s_conn.commit()
    h_conn.commit()
    p_count = s_conn.execute("SELECT COUNT(*) FROM places").fetchone()[0]
    h_count = h_conn.execute("SELECT COUNT(*) FROM hazards").fetchone()[0]
    dir_count = h_conn.execute("SELECT COUNT(*) FROM hazards WHERE bearing_deg IS NOT NULL").fetchone()[0]
    s_conn.close()
    h_conn.close()
    print(f"[osm] built search.db ({p_count} places) & hazards.db ({h_count} hazards, {dir_count} directional)", flush=True)


def write_manifest(region: str, out_dir: Path):
    files = {}
    for p in sorted(out_dir.rglob("*")):
        if p.is_file() and p.name != "manifest.json":
            rel = str(p.relative_to(out_dir))
            files[rel] = {"bytes": p.stat().st_size, "sha256": sha256_file(p)}
    manifest = {
        "region": region,
        "built_utc": datetime.now(timezone.utc).isoformat(),
        "files": files,
    }
    (out_dir / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n")
    print(f"[manifest] wrote {out_dir / 'manifest.json'} ({len(files)} files)", flush=True)


def push_adb(region: str, out_dir: Path):
    pkg = "io.github.z1d0v.kawahari"
    tmp_remote = f"/data/local/tmp/kawahari-pack-{region}"
    subprocess.run(["adb", "shell", "rm", "-rf", tmp_remote], check=True)
    subprocess.run(["adb", "push", str(out_dir), tmp_remote], check=True)
    subprocess.run(
        [
            "adb", "shell", "run-as", pkg, "sh", "-c",
            f"mkdir -p files/packs/{region} && cp -r {tmp_remote}/. files/packs/{region}/",
        ],
        check=True,
    )
    subprocess.run(["adb", "shell", "rm", "-rf", tmp_remote], check=True)
    print(f"[adb] pushed {region} pack to {pkg}/files/packs/{region}/", flush=True)


def serve_pack_http(region: str, out_dir: Path, port: int = 8088):
    import functools
    import http.server
    import socket

    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        s.connect(("8.8.8.8", 80))
        lan_ip = s.getsockname()[0]
    except Exception:
        lan_ip = "127.0.0.1"
    finally:
        s.close()

    handler = functools.partial(http.server.SimpleHTTPRequestHandler, directory=str(out_dir))
    server = http.server.ThreadingHTTPServer(("0.0.0.0", port), handler)
    print(f"\n[serve] Serving {region} pack over LAN Wi-Fi!")
    print(f"        Paste this URL in Kawahari -> Maps & Bike tab:")
    print(f"        http://{lan_ip}:{port}/manifest.json\n", flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\n[serve] stopped")


def main():
    parser = argparse.ArgumentParser(description="Build Kawahari offline OSM region pack")
    parser.add_argument("--region", choices=sorted(REGIONS.keys()), default="switzerland")
    parser.add_argument("--max-heap", default="12g", help="JVM heap for Planetiler (e.g. 12g)")
    parser.add_argument("--skip-tiles", action="store_true", help="Skip Planetiler PMTiles build")
    parser.add_argument("--skip-routing", action="store_true", help="Skip BRouter .rd5 download")
    parser.add_argument("--skip-dbs", action="store_true", help="Skip SQLite search/hazards DB build")
    parser.add_argument("--push-adb", action="store_true", help="Push built pack to connected phone via adb")
    parser.add_argument("--serve", action="store_true", help="Serve built pack over LAN HTTP for one-tap phone sync")
    parser.add_argument("--port", type=int, default=8088)
    args = parser.parse_args()

    base = Path(__file__).resolve().parent
    work_dir = base / "work"
    out_dir = base / "out" / args.region
    out_dir.mkdir(parents=True, exist_ok=True)

    if args.serve:
        serve_pack_http(args.region, out_dir, port=args.port)
        return

    cfg = REGIONS[args.region]
    pbf_paths = []
    if not args.skip_tiles or not args.skip_dbs:
        for fname, url in cfg["pbf_urls"]:
            dest = work_dir / fname
            download(url, dest)
            pbf_paths.append(dest)
        active_pbf = merge_pbfs_if_needed(pbf_paths, work_dir / f"{args.region}-merged.osm.pbf")
    else:
        active_pbf = work_dir / f"{args.region}-merged.osm.pbf"

    if not args.skip_tiles:
        build_pmtiles_jar(active_pbf, out_dir / "map.pmtiles", work_dir, max_heap=args.max_heap)

    if not args.skip_routing:
        download_brouter_segments(cfg, out_dir / "routing")

    if not args.skip_dbs:
        build_sqlite_dbs(active_pbf, out_dir / "search.db", out_dir / "hazards.db")

    write_manifest(args.region, out_dir)

    if args.push_adb:
        push_adb(args.region, out_dir)
    else:
        print(
            f"\nDone! To install onto your Android phone via USB:\n"
            f"  python3 {Path(__file__)} --region {args.region} --skip-tiles --skip-routing --skip-dbs --push-adb"
        )


if __name__ == "__main__":
    main()
