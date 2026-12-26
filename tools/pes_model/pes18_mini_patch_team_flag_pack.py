#!/usr/bin/env python3
"""Build a small offline team-flag pack from the verified PES18 MINI patch.

The flag filenames embed PES Team IDs directly:
  common/render/symbol/flag/emblem_<TEAM_ID>_{f|r}.png
An optional _l suffix denotes a low-resolution copy. Both F and R variants
are retained exactly as sourced; this tool never swaps or guesses licensing
variants. The inner CPK is accessed through the verified STFS reader and
content-base-adjusted CPK offsets.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import shutil
import tempfile
import zipfile
from pathlib import Path, PurePosixPath
from typing import Any

try:
    from .cpk_sparse_utf_inventory import has_usable_cpk_directory, inventory_cpk_reader
    from .pes18_mini_patch_payload_probe import (
        _inner_cpk_entry_reader,
        decode_cpk_entry,
        sha256_bytes,
    )
    from .pes18_release_zip_metadata_inventory import HttpRangeReader, fetch_release_manifest
    from .pes18_x360_database_extract import cpk_content_base
    from .stfs_cpk_audit import CONTENT_DLC, TITLE_ID, StfsPackage
except ImportError:
    from cpk_sparse_utf_inventory import has_usable_cpk_directory, inventory_cpk_reader
    from pes18_mini_patch_payload_probe import _inner_cpk_entry_reader, decode_cpk_entry, sha256_bytes
    from pes18_release_zip_metadata_inventory import HttpRangeReader, fetch_release_manifest
    from pes18_x360_database_extract import cpk_content_base
    from stfs_cpk_audit import CONTENT_DLC, TITLE_ID, StfsPackage


RELEASE_ASSET = "MINI.PATCH.PES18.V1.zip"
ZIP_MEMBER = "PATCH/emblema"
EXPECTED_RELEASE_SHA256 = "992fad397b15a97729b64dc69d4ae2413da05d164caa45aba91ff6e122644f2d"
MAX_STFS_BYTES = 512 * 1024 * 1024
MAX_FLAG_BYTES = 2 * 1024 * 1024
MAX_TOTAL_FLAG_BYTES = 64 * 1024 * 1024
FLAG_RE = re.compile(
    r"^common/render/symbol/flag/emblem_(\d+)_(f|r)(_l)?\.png$",
    re.IGNORECASE,
)


class TeamFlagPackError(ValueError):
    """Invalid release source, STFS/CPK layout, or team flag payload."""


def parse_flag_path(path: str) -> dict[str, Any] | None:
    match = FLAG_RE.fullmatch(str(path).replace("\\", "/"))
    if not match:
        return None
    team_id = int(match.group(1))
    if team_id <= 0:
        return None
    return {
        "team_id": team_id,
        "variant": match.group(2).upper(),
        "resolution": "low" if match.group(3) else "full",
        "source_path": str(path),
    }


def output_pack_path(row: dict[str, Any]) -> str:
    team_id = int(row["team_id"])
    variant = str(row["variant"]).upper()
    resolution = str(row["resolution"])
    if team_id <= 0 or variant not in {"F", "R"} or resolution not in {"full", "low"}:
        raise TeamFlagPackError("invalid team flag output metadata")
    suffix = "_low" if resolution == "low" else ""
    return f"flags/{team_id}/{variant}{suffix}.png"


def build_pack(
    *,
    archive: zipfile.ZipFile,
    output_zip: Path,
    output_manifest: Path,
    max_flag_bytes: int = MAX_FLAG_BYTES,
    max_total_flag_bytes: int = MAX_TOTAL_FLAG_BYTES,
) -> dict[str, Any]:
    try:
        info = archive.getinfo(ZIP_MEMBER)
    except KeyError as exc:
        raise TeamFlagPackError(f"missing ZIP member: {ZIP_MEMBER}") from exc
    if info.is_dir() or (info.flag_bits & 0x1):
        raise TeamFlagPackError("emblema source is a directory or encrypted member")
    if info.file_size <= 0 or info.file_size > MAX_STFS_BYTES:
        raise TeamFlagPackError(f"emblema STFS size outside bounds: {info.file_size}")

    with tempfile.TemporaryDirectory(prefix="keeyx-team-flag-stfs-") as scratch:
        stfs_path = Path(scratch) / "emblema.stfs"
        outer_hash = hashlib.sha256()
        copied = 0
        with archive.open(info, "r") as source, stfs_path.open("wb") as target:
            while True:
                block = source.read(1024 * 1024)
                if not block:
                    break
                copied += len(block)
                if copied > info.file_size or copied > MAX_STFS_BYTES:
                    raise TeamFlagPackError("emblema STFS exceeded declared size or safety bound")
                outer_hash.update(block)
                target.write(block)
        if copied != info.file_size:
            raise TeamFlagPackError(f"short emblema STFS read: {copied}/{info.file_size}")
        if outer_hash.hexdigest() == "":
            raise TeamFlagPackError("could not hash emblema STFS")

        with StfsPackage(stfs_path) as package:
            if package.title_id != TITLE_ID:
                raise TeamFlagPackError(f"wrong PES18 title ID: 0x{package.title_id:08X}")
            if package.content_type != CONTENT_DLC:
                raise TeamFlagPackError(f"unexpected STFS content type: 0x{package.content_type:X}")
            if package.layout != "persistent":
                raise TeamFlagPackError(f"unexpected STFS layout: {package.layout}")
            inner_cpks = [
                row for row in package.entries
                if not row.get("directory") and str(row.get("name", "")).lower().endswith(".cpk")
            ]
            if len(inner_cpks) != 1:
                raise TeamFlagPackError(f"expected one inner emblema CPK, got {len(inner_cpks)}")
            inner = inner_cpks[0]
            inner_size = int(inner.get("size", 0))
            if inner_size <= 0:
                raise TeamFlagPackError("inner emblema CPK is empty")
            inner_hash = package.hash_entry(inner)

            def read_at(offset: int, length: int) -> bytes:
                if offset < 0 or length < 0 or offset + length > inner_size:
                    raise TeamFlagPackError("inner CPK range outside declared size")
                return package.read_entry_range(inner, offset, length)

            report = inventory_cpk_reader(read_at, inner_size, str(inner.get("name", "")))
            if not has_usable_cpk_directory(report):
                raise TeamFlagPackError("inner emblema CPK has no validated TOC directory")
            header = report.get("header_values")
            if not isinstance(header, dict):
                raise TeamFlagPackError("inner emblema CPK header values unavailable")
            read_entry, content_base = _inner_cpk_entry_reader(package, inner, inner_size, header)

            candidates = []
            seen = set()
            for row in report.get("directory_entries", []):
                meta = parse_flag_path(str(row.get("path", "")))
                if meta is None:
                    continue
                key = (meta["team_id"], meta["variant"], meta["resolution"])
                if key in seen:
                    raise TeamFlagPackError(f"duplicate team flag entry: {key}")
                seen.add(key)
                stored_size = int(row.get("file_size") or 0)
                extract_size = int(row.get("extract_size") or stored_size)
                offset = int(row.get("file_offset") or 0)
                if stored_size <= 0 or extract_size <= 0:
                    raise TeamFlagPackError(f"invalid stored/extract size for {meta['source_path']}")
                if stored_size > max_flag_bytes or extract_size > max_flag_bytes:
                    raise TeamFlagPackError(f"team flag exceeds size cap: {meta['source_path']}")
                candidates.append((row, meta, stored_size, extract_size, offset))

            if not candidates:
                raise TeamFlagPackError("no direct Team-ID flag PNG entries found in emblema CPK")

            total_budget = 0
            manifest_entries = []
            output_zip.parent.mkdir(parents=True, exist_ok=True)
            with zipfile.ZipFile(output_zip, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as target_zip:
                for row, meta, stored_size, extract_size, offset in sorted(
                    candidates, key=lambda item: (
                        item[1]["team_id"], item[1]["variant"], item[1]["resolution"]
                    )
                ):
                    total_budget += max(stored_size, extract_size)
                    if total_budget > max_total_flag_bytes:
                        raise TeamFlagPackError("total team flag extraction exceeds configured budget")
                    stored = read_entry(offset, stored_size)
                    if len(stored) != stored_size:
                        raise TeamFlagPackError(f"short CPK read: {meta['source_path']}")
                    payload, codec = decode_cpk_entry(
                        stored, extract_size, max_output_bytes=max_flag_bytes
                    )
                    if not payload.startswith(b"\x89PNG\r\n\x1a\n"):
                        raise TeamFlagPackError(f"non-PNG flag payload: {meta['source_path']}")
                    if len(payload) < 24:
                        raise TeamFlagPackError(f"truncated PNG payload: {meta['source_path']}")
                    output_path = output_pack_path(meta)
                    target_zip.writestr(output_path, payload)
                    manifest_entries.append({
                        **meta,
                        "output_path": output_path,
                        "source_stored_size": stored_size,
                        "payload_size": len(payload),
                        "codec": codec,
                        "sha256": sha256_bytes(payload),
                        "width": int.from_bytes(payload[16:20], "big"),
                        "height": int.from_bytes(payload[20:24], "big"),
                        "source_cpk_file_offset": offset,
                        "source_cpk_entry_id": row.get("id"),
                    })

                by_team: dict[int, dict[str, str]] = {}
                for row in manifest_entries:
                    by_team.setdefault(row["team_id"], {}).setdefault(
                        row["variant"] + ("_low" if row["resolution"] == "low" else "_full"),
                        row["output_path"],
                    )
                pack_manifest = {
                    "format": "keeyx-pes18-team-flag-pack-v1",
                    "source_release_tag": "leeyx-body-v11",
                    "source_archive": RELEASE_ASSET,
                    "source_archive_sha256": EXPECTED_RELEASE_SHA256,
                    "source_zip_member": ZIP_MEMBER,
                    "source_emblema_stfs_sha256": outer_hash.hexdigest(),
                    "source_inner_cpk_name": str(inner.get("name", "")),
                    "source_inner_cpk_sha256": inner_hash.get("sha256"),
                    "source_inner_cpk_crc32": inner_hash.get("crc32"),
                    "source_inner_cpk_size_bytes": inner_size,
                    "source_cpk_content_base": content_base,
                    "team_flag_entry_count": len(manifest_entries),
                    "team_id_count": len(by_team),
                    "team_ids": sorted(by_team),
                    "teams": {
                        str(team_id): dict(sorted(variants.items()))
                        for team_id, variants in sorted(by_team.items())
                    },
                    "entries": manifest_entries,
                    "variant_legend": {
                        "F": "unlicensed-team emblem resource",
                        "R": "licensed-team emblem resource",
                        "low": "lower-resolution copy",
                        "full": "full-resolution copy",
                    },
                    "limitations": [
                        "Team IDs are taken directly from the numeric segment in emblem_<TEAM_ID>_{f|r}.png filenames.",
                        "F/R source variants are retained exactly; the pack does not switch licensing variants.",
                        "Only PNG signature and declared dimensions header are checked here; no color/profile edits are made.",
                    ],
                }
                manifest_bytes = json.dumps(pack_manifest, indent=2, ensure_ascii=False).encode("utf-8")
                target_zip.writestr("manifest.json", manifest_bytes)

            output_manifest.parent.mkdir(parents=True, exist_ok=True)
            output_manifest.write_bytes(manifest_bytes)
            return {
                "status": "complete",
                "team_id_count": len(by_team),
                "entry_count": len(manifest_entries),
                "output_zip": str(output_zip),
                "output_zip_bytes": output_zip.stat().st_size,
                "manifest": pack_manifest,
            }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output-zip", type=Path, required=True)
    parser.add_argument("--output-manifest", type=Path, required=True)
    args = parser.parse_args()
    manifest = fetch_release_manifest()
    candidates = [
        row for row in manifest.get("assets", [])
        if isinstance(row, dict) and row.get("name") == RELEASE_ASSET
    ]
    if len(candidates) != 1:
        raise SystemExit(f"Expected one release asset {RELEASE_ASSET}, got {len(candidates)}")
    asset = candidates[0]
    digest = str(asset.get("digest", "")).removeprefix("sha256:")
    if digest.lower() != EXPECTED_RELEASE_SHA256:
        raise SystemExit("Pinned MINI patch release digest mismatch")
    reader = HttpRangeReader(str(asset["browser_download_url"]), int(asset["size"]))
    try:
        with zipfile.ZipFile(reader) as archive:
            result = build_pack(
                archive=archive,
                output_zip=args.output_zip,
                output_manifest=args.output_manifest,
            )
        result["http_range_requests"] = reader.request_count
        result["http_metadata_bytes_fetched"] = reader.bytes_requested
    finally:
        reader.close()
    print(json.dumps({
        "status": result["status"],
        "team_id_count": result["team_id_count"],
        "entry_count": result["entry_count"],
        "output_zip": result["output_zip"],
        "output_zip_bytes": result["output_zip_bytes"],
        "http_range_requests": result["http_range_requests"],
        "http_metadata_bytes_fetched": result["http_metadata_bytes_fetched"],
        "manifest": str(args.output_manifest),
    }, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
