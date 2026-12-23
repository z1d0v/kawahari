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


PLACE_IMPORTANCE = {
    "city": 100, "town": 80, "village": 60, "suburb": 50,
    "hamlet": 35, "locality": 25, "neighbourhood": 20,
}

AMENITY_IMPORTANCE = {
    "fuel": 45,
    "charging_station": 42,
    "hospital": 36,
    "pharmacy": 32,
    "parking": 30,
    "motorcycle_parking": 32,
    "restaurant": 28,
    "cafe": 28,
    "bar": 26,
    "pub": 26,
    "fast_food": 26,
    "supermarket": 30,
    "marketplace": 28,
    "bank": 24,
    "atm": 20,
    "clinic": 28,
    "doctors": 24,
    "dentist": 22,
    "post_office": 26,
    "police": 30,
    "library": 24,
    "cinema": 24,
    "theatre": 24,
}

TOURISM_CATEGORIES = {
    "viewpoint", "hotel", "motel", "guest_house", "hostel",
    "attraction", "museum", "camp_site", "caravan_site", "information",
}

WAY_ID_OFFSET = 1_000_000_000_000


def format_osm_address(tags) -> str:
    street = tags.get("addr:street")
    housenumber = tags.get("addr:housenumber")
    city = tags.get("addr:city") or tags.get("addr:town") or tags.get("addr:village")
    street_part = " ".join(v for v in (street, housenumber) if v)
    return ", ".join(v for v in (street_part, city) if v)


def join_subtitle(*parts: str | None) -> str:
    return " · ".join(p.strip() for p in parts if p and p.strip())


def extract_place_record(
    row_id: int,
    tags,
    lat: float,
    lon: float,
) -> tuple[int, str, str, float, float, int] | None:
    """
    Extracts a searchable SQLite `places` row from either an OSM Node or a Way (building/area).
    Preserves category prefixes (fuel, restaurant, cafe, parking, viewpoint, shop, craft, office, etc.)
    for QuickSearchCategory prefix matching while enriching subtitles with `addr:street` & alternates.
    """
    place = tags.get("place")
    name = tags.get("name")
    name_en = tags.get("name:en")
    alt_name = tags.get("alt_name")
    brand = tags.get("brand") or tags.get("operator") or ""
    extra_names = " · ".join(v for v in (name_en, alt_name) if v and v != name)
    addr = format_osm_address(tags)

    amenity = tags.get("amenity")
    shop = tags.get("shop")
    craft = tags.get("craft")
    office = tags.get("office")
    tourism = tags.get("tourism")
    building = tags.get("building")

    if place in PLACE_IMPORTANCE and name:
        sub = join_subtitle(place, extra_names)
        return (row_id, name, sub, lat, lon, PLACE_IMPORTANCE[place])

    if amenity == "fuel":
        station_name = name or (f"{brand} Fuel" if brand else "Fuel Station")
        sub = join_subtitle("fuel", brand if brand != station_name else None, addr)
        return (row_id, station_name, sub, lat, lon, AMENITY_IMPORTANCE["fuel"])

    if amenity == "charging_station":
        station_name = name or (f"{brand} Charging" if brand else "EV Charging Station")
        sub = join_subtitle("charging_station", brand if brand != station_name else None, addr)
        return (row_id, station_name, sub, lat, lon, AMENITY_IMPORTANCE["charging_station"])

    if name and amenity in AMENITY_IMPORTANCE:
        sub = join_subtitle(amenity, extra_names, addr)
        return (row_id, name, sub, lat, lon, AMENITY_IMPORTANCE[amenity])

    if shop:
        shop_name = name or brand
        if shop_name:
            sub = join_subtitle("shop", shop, extra_names, addr)
            imp = 30 if shop in ("supermarket", "motorcycle", "mall", "department_store") else 24
            return (row_id, shop_name, sub, lat, lon, imp)

    if craft:
        craft_name = name or brand
        if craft_name:
            sub = join_subtitle("craft", craft, extra_names, addr)
            return (row_id, craft_name, sub, lat, lon, 24)

    if office:
        office_name = name or brand
        if office_name:
            sub = join_subtitle("office", office, extra_names, addr)
            return (row_id, office_name, sub, lat, lon, 22)

    if name and tourism in TOURISM_CATEGORIES:
        sub = join_subtitle(tourism, extra_names, addr)
        return (row_id, name, sub, lat, lon, 32)

    if name and building and building != "no":
        sub = join_subtitle("building", extra_names, addr)
        return (row_id, name, sub, lat, lon, 16)

    # Pure street address on a building or entrance node (enables offline "Street Name 42" lookup)
    street = tags.get("addr:street")
    housenumber = tags.get("addr:housenumber")
    if street and housenumber:
        city = tags.get("addr:city") or tags.get("addr:town") or tags.get("addr:village")
        addr_name = f"{street} {housenumber}"
        sub = join_subtitle("address", city)
        return (row_id, addr_name, sub, lat, lon, 12)

    return None


def compute_way_centroid(coords: list[tuple[float, float]]) -> tuple[float, float] | None:
    if not coords:
        return None
    pts = coords[:-1] if len(coords) >= 4 and coords[0] == coords[-1] else coords
    n = len(pts)
    return (sum(p[0] for p in pts) / n, sum(p[1] for p in pts) / n)


def resolve_enforcement_bearing(
    from_pt: tuple[float, float] | None,
    device_pt: tuple[float, float] | None,
    to_pt: tuple[float, float] | None,
) -> float | None:
    if device_pt is None:
        return None
    if from_pt is not None and to_pt is not None and from_pt != to_pt:
        return bearing_deg(from_pt[0], from_pt[1], to_pt[0], to_pt[1])
    if from_pt is not None and from_pt != device_pt:
        return bearing_deg(from_pt[0], from_pt[1], device_pt[0], device_pt[1])
    if to_pt is not None and to_pt != device_pt:
        return bearing_deg(device_pt[0], device_pt[1], to_pt[0], to_pt[1])
    return None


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

    node_coords: dict[int, tuple[float, float]] = {}
    way_coords: dict[int, tuple[float, float]] = {}
    enforcement_rels: list[
        tuple[int, str, tuple[str, int] | None, int | None, tuple[str, int] | None, int | None]
    ] = []
    camera_nodes: dict[int, tuple[float, float, int | None]] = {}

    class Handler(osmium.SimpleHandler):
        def __init__(self):
            super().__init__()
            self.places_batch = []
            self.hazards_batch = []
            self.node_places = 0
            self.way_places = 0

        def _flush_places(self):
            if self.places_batch:
                s_conn.executemany("INSERT OR IGNORE INTO places VALUES (?,?,?,?,?,?)", self.places_batch)
                self.places_batch.clear()

        def node(self, n):
            if not n.location.valid():
                return
            tags = n.tags
            lat, lon = n.location.lat, n.location.lon

            rec = extract_place_record(n.id, tags, lat, lon)
            if rec is not None:
                self.places_batch.append(rec)
                self.node_places += 1
                if len(self.places_batch) >= 5000:
                    self._flush_places()

            highway = tags.get("highway")
            railway = tags.get("railway")
            if highway == "speed_camera":
                maxspd = parse_speed(tags.get("maxspeed"))
                camera_nodes[n.id] = (lat, lon, maxspd)
                node_coords[n.id] = (lat, lon)
            elif railway == "level_crossing":
                self.hazards_batch.append((f"rail-{n.id}", "LEVEL_CROSSING", lat, lon, None, None))

        def way(self, w):
            tags = w.tags
            if not tags:
                return
            # Fast reject plain road ways that carry no POI/building/address tags
            if not (
                "amenity" in tags
                or "shop" in tags
                or "craft" in tags
                or "office" in tags
                or "tourism" in tags
                or "building" in tags
                or "place" in tags
                or "addr:street" in tags
            ):
                return
            coords = [(nd.location.lat, nd.location.lon) for nd in w.nodes if nd.location.valid()]
            center = compute_way_centroid(coords)
            if center is None:
                return
            rec = extract_place_record(WAY_ID_OFFSET + w.id, tags, center[0], center[1])
            if rec is not None:
                self.places_batch.append(rec)
                self.way_places += 1
                if len(self.places_batch) >= 5000:
                    self._flush_places()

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
            from_ref: tuple[str, int] | None = None
            via_id: int | None = None
            to_ref: tuple[str, int] | None = None
            for m in r.members:
                if m.role == "from" and m.type in ("n", "w") and from_ref is None:
                    from_ref = (m.type, m.ref)
                elif m.role in ("via", "device") and m.type == "n" and via_id is None:
                    via_id = m.ref
                elif m.role == "to" and m.type in ("n", "w") and to_ref is None:
                    to_ref = (m.type, m.ref)
            maxspd = parse_speed(r.tags.get("maxspeed"))
            enforcement_rels.append((r.id, htype, from_ref, via_id, to_ref, maxspd))

    print(f"[osm] scanning {pbf_path.name} for node & building/area places, cameras & enforcement relations...", flush=True)
    handler = Handler()
    handler.apply_file(str(pbf_path), locations=True, idx="flex_mem")
    handler._flush_places()

    needed_nodes = {
        ref for _, _, f, v, t, _ in enforcement_rels
        for ref in (
            f[1] if f and f[0] == "n" else None,
            v,
            t[1] if t and t[0] == "n" else None,
        )
        if ref is not None and ref not in node_coords
    }
    needed_ways = {
        ref for _, _, f, _, t, _ in enforcement_rels
        for ref in (
            f[1] if f and f[0] == "w" else None,
            t[1] if t and t[0] == "w" else None,
        )
        if ref is not None
    }
    if needed_nodes or needed_ways:
        class CoordPass(osmium.SimpleHandler):
            def node(self, n):
                if n.id in needed_nodes and n.location.valid():
                    node_coords[n.id] = (n.location.lat, n.location.lon)

            def way(self, w):
                if w.id in needed_ways:
                    coords = [(nd.location.lat, nd.location.lon) for nd in w.nodes if nd.location.valid()]
                    center = compute_way_centroid(coords)
                    if center is not None:
                        way_coords[w.id] = center

        print(
            f"[osm] resolving {len(needed_nodes)} enforcement nodes & {len(needed_ways)} ways for travel direction...",
            flush=True,
        )
        CoordPass().apply_file(
            str(pbf_path),
            locations=bool(needed_ways),
            idx="flex_mem" if needed_ways else "none",
        )

    def lookup_ref(ref: tuple[str, int] | None) -> tuple[float, float] | None:
        if ref is None:
            return None
        return node_coords.get(ref[1]) if ref[0] == "n" else way_coords.get(ref[1])

    directional_device_ids = set()
    for rel_id, htype, from_ref, via_id, to_ref, maxspd in enforcement_rels:
        device = node_coords.get(via_id) if via_id else None
        if not device:
            continue
        brg = resolve_enforcement_bearing(lookup_ref(from_ref), device, lookup_ref(to_ref))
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

    s_conn.execute("CREATE INDEX idx_places_lat_lon ON places(lat, lon)")
    s_conn.execute("INSERT INTO places_fts(places_fts) VALUES('rebuild')")
    s_conn.commit()
    h_conn.commit()
    p_count = s_conn.execute("SELECT COUNT(*) FROM places").fetchone()[0]
    h_count = h_conn.execute("SELECT COUNT(*) FROM hazards").fetchone()[0]
    dir_count = h_conn.execute("SELECT COUNT(*) FROM hazards WHERE bearing_deg IS NOT NULL").fetchone()[0]
    s_conn.close()
    h_conn.close()
    print(
        f"[osm] built search.db ({p_count} places: {handler.node_places} nodes + {handler.way_places} ways) "
        f"& hazards.db ({h_count} hazards, {dir_count} directional)",
        flush=True,
    )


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
