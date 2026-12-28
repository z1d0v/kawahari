#!/usr/bin/env python3
"""
Generate SHA-256-verified regional manifests and a global CDN `catalog.json`
for Kawahari's hosted one-tap offline region packs (`MapPackDownloader`).

Expected directory layout under --packs-root:
    <packs-root>/<region_id>/manifest.json
    <packs-root>/<region_id>/map.pmtiles
    <packs-root>/<region_id>/search.db
    <packs-root>/<region_id>/hazards.db
    <packs-root>/<region_id>/routing/*.rd5

Usage:
    python3 tools/map-pipeline/publish_catalog.py \
        --packs-root tools/map-pipeline/out \
        --base-url https://packs.example.com
"""

from __future__ import annotations

import argparse
import datetime as dt
import hashlib
import json
from pathlib import Path
from typing import Dict, Any


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def ensure_region_manifest(region_dir: Path, verify_sha256: bool = True) -> Dict[str, Any]:
    manifest_path = region_dir / "manifest.json"
    existing: Dict[str, Any] = {}
    if manifest_path.is_file():
        existing = json.loads(manifest_path.read_text(encoding="utf-8"))

    files_meta: Dict[str, Dict[str, Any]] = {}
    total_bytes = 0
    for file_path in sorted(p for p in region_dir.rglob("*") if p.is_file()):
        rel = file_path.relative_to(region_dir).as_posix()
        if rel == "manifest.json" or rel.endswith(".part"):
            continue
        size = file_path.stat().st_size
        total_bytes += size
        prev = existing.get("files", {}).get(rel, {})
        sha = prev.get("sha256")
        if verify_sha256 or not sha or prev.get("bytes") != size:
            sha = sha256_file(file_path)
        files_meta[rel] = {"bytes": size, "sha256": sha}

    updated_at = dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    manifest = {
        "schema_version": 2,
        "region": region_dir.name,
        "updated_at": updated_at,
        "total_bytes": total_bytes,
        "files": files_meta,
    }
    manifest_path.write_text(json.dumps(manifest, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    return manifest


def build_catalog(packs_root: Path, base_url: str, verify_sha256: bool = True) -> Dict[str, Any]:
    clean_base = base_url.rstrip("/")
    regions: Dict[str, Any] = {}
    for child in sorted(packs_root.iterdir()):
        if not child.is_dir() or child.name.startswith("_") or child.name.startswith("."):
            continue
        has_pack_files = any(
            (child / name).is_file() for name in ("map.pmtiles", "search.db", "hazards.db", "manifest.json")
        ) or (child / "routing").is_dir()
        if not has_pack_files:
            continue
        manifest = ensure_region_manifest(child, verify_sha256=verify_sha256)
        if not manifest["files"]:
            continue
        regions[child.name] = {
            "manifest": f"{child.name}/manifest.json",
            "total_bytes": manifest["total_bytes"],
            "updated_at": manifest["updated_at"],
            "file_count": len(manifest["files"]),
        }

    catalog = {
        "version": 1,
        "generated_at": dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "base_url": clean_base,
        "regions": regions,
    }
    out_path = packs_root / "catalog.json"
    out_path.write_text(json.dumps(catalog, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    return catalog


def main() -> None:
    parser = argparse.ArgumentParser(description="Build SHA-256 manifests and global CDN catalog.json for Kawahari.")
    parser.add_argument("--packs-root", required=True, type=Path, help="Directory containing built <region>/ pack folders")
    parser.add_argument("--base-url", required=True, help="Public CDN base URL (e.g. https://packs.example.com)")
    parser.add_argument("--skip-rehash", action="store_true", help="Reuse cached SHA-256 if file byte size is unchanged")
    args = parser.parse_args()

    if not args.packs_root.is_dir():
        raise SystemExit(f"Packs root does not exist: {args.packs_root}")

    catalog = build_catalog(args.packs_root, args.base_url, verify_sha256=not args.skip_rehash)
    print(f"Wrote {args.packs_root / 'catalog.json'} with {len(catalog['regions'])} region(s).")
    for rid, info in catalog["regions"].items():
        mb = info["total_bytes"] / (1024 * 1024)
        print(f"  - {rid}: {mb:.1f} MB ({info['file_count']} files)")


if __name__ == "__main__":
    main()
