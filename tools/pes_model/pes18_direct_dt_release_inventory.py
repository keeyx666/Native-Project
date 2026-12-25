#!/usr/bin/env python3
"""Metadata-only inventory of direct PES18 DT CPK Release assets.

Reads CPK headers and validated CRI UTF directory tables only. It never
extracts payloads, executes game binaries, or promotes source data into
Android production assets.
"""
from __future__ import annotations
import argparse
import hashlib
import json
from pathlib import Path, PurePosixPath
from typing import Any

try:
    from .cpk_sparse_utf_inventory import has_usable_cpk_directory, inventory_cpk
except ImportError:
    from cpk_sparse_utf_inventory import has_usable_cpk_directory, inventory_cpk

FORMAT = "keeyx-pes18-direct-dt-cpk-path-inventory-v1"
DATABASE_NAMES = {
    "player.bin", "playerassignment.bin", "team.bin", "coach.bin",
    "competition.bin", "competitionentry.bin", "competitionregulation.bin",
    "stadium.bin", "tactics.bin", "tacticsformation.bin",
}
ANIMATION_SUFFIXES = {".ask", ".frig", ".gani", ".mtar", ".mot", ".anim", ".anm", ".skl"}
MODEL_SUFFIXES = {".model", ".fmdl", ".skl"}
VISUAL_SUFFIXES = {".dds", ".mtl", ".xml"}


class DirectDtAuditError(ValueError):
    """Invalid direct Release source or CPK directory evidence."""


def _safe_relative_path(value: Any) -> str | None:
    raw = str(value or "").replace("\\", "/")
    path = PurePosixPath(raw)
    parts = raw.split("/")
    if (not raw or "\x00" in raw or path.is_absolute()
            or any(part in ("", ".", "..") for part in parts)):
        return None
    return path.as_posix()


def summarize_entries(entries: list[dict[str, Any]]) -> dict[str, Any]:
    database, database_like = [], []
    animation, models, visual, nested_cpks = [], [], [], []
    unsafe_count = 0
    for entry in entries:
        path = _safe_relative_path(entry.get("path"))
        if path is None:
            unsafe_count += 1
            continue
        lower = path.casefold()
        basename = PurePosixPath(path).name.casefold()
        suffix = PurePosixPath(path).suffix.casefold()
        row = {
            "path": path,
            "file_size": entry.get("file_size"),
            "extract_size": entry.get("extract_size"),
            "file_offset": entry.get("file_offset"),
            "id": entry.get("id"),
            "crc": entry.get("crc"),
        }
        if basename in DATABASE_NAMES:
            database_like.append(row)
            if lower.startswith("common/etc/pesdb/"):
                database.append(row)
        if (suffix in ANIMATION_SUFFIXES
                or basename in {"animation.bin", "animetable.bin"}
                or (suffix == ".bin" and ("/anime/" in lower or "/animation/" in lower))):
            animation.append(row)
        if suffix in MODEL_SUFFIXES:
            models.append(row)
        if suffix in VISUAL_SUFFIXES:
            visual.append(row)
        if suffix == ".cpk":
            nested_cpks.append(row)
    return {
        "strict_pesdb_path_count": len(database),
        "strict_pesdb_paths": database[:500],
        "database_name_matches_outside_strict_pesdb_path": database_like[:500],
        "animation_or_skeleton_candidate_count": len(animation),
        "animation_or_skeleton_candidates": animation[:1000],
        "model_candidate_count": len(models),
        "model_candidates": models[:1000],
        "visual_asset_candidate_count": len(visual),
        "visual_asset_candidates": visual[:1000],
        "nested_cpk_candidate_count": len(nested_cpks),
        "nested_cpk_candidates": nested_cpks[:500],
        "unsafe_directory_path_count": unsafe_count,
        "interpretation": (
            "Exact TOC paths are discovery evidence only. A path does not prove "
            "payload integrity, file semantics, player identity, or production compatibility."
        ),
    }


def _sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def build_report(cpk_path: Path, *, expected_size: int | None = None,
                 expected_sha256: str | None = None) -> dict[str, Any]:
    if not cpk_path.is_file():
        raise DirectDtAuditError(f"CPK source file does not exist: {cpk_path}")
    size = cpk_path.stat().st_size
    if expected_size is not None and size != expected_size:
        raise DirectDtAuditError(f"Release size mismatch: expected {expected_size}, got {size}")
    digest = _sha256_file(cpk_path)
    if expected_sha256 is not None and digest.casefold() != expected_sha256.casefold():
        raise DirectDtAuditError("Release SHA-256 mismatch")
    raw = inventory_cpk(cpk_path)
    usable = has_usable_cpk_directory(raw)
    header = raw.get("header_values") or {}
    selected_header = {
        key: header.get(key)
        for key in ("ContentOffset", "ContentSize", "TocOffset", "TocSize",
                    "Files", "Dirs", "EnableTocCrc", "EnableFileCrc", "CrcMode")
        if isinstance(header.get(key), (int, float, bool, str)) or header.get(key) is None
    }
    return {
        "format": FORMAT,
        "source": {
            "file": cpk_path.name,
            "size_bytes": size,
            "sha256": digest,
            "release_tag": "leeyx-body-v11",
        },
        "status": "parsed" if usable else "partial",
        "cpk_header": selected_header,
        "directory": {
            "entry_count": raw.get("directory_entry_count", 0),
            "extension_counts": raw.get("extension_counts", {}),
            "table_validation": raw.get("directory_table_validation", {}),
            "packet_summaries": raw.get("packets", []),
        },
        "candidates": summarize_entries(raw.get("directory_entries") or []),
        "gates": {
            "release_size_and_sha256_match_expected": True,
            "cpk_header_and_directory_table_parsed": usable,
            "database_payloads_extracted": False,
            "database_schema_validated": False,
            "animation_payloads_decoded": False,
            "rig_and_track_mapping_validated": False,
            "production_asset_copy_performed": False,
        },
        "limitations": [
            "Only direct *.cpk assets from the GitHub Release are scanned.",
            "This scan reads CPK headers and CRI UTF directory tables; it does not extract file payloads.",
            "A partial or unresolved TOC means unlisted files remain unknown, not absent.",
            "Exact database-like filenames are candidates only; no IDs, player data, or mappings are inferred.",
            "No RAR volumes, ZIP patches, APKs, or STFS packages are used.",
        ],
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("cpk", type=Path)
    parser.add_argument("--expected-size", type=int, required=True)
    parser.add_argument("--expected-sha256", required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    try:
        report = build_report(args.cpk, expected_size=args.expected_size,
                              expected_sha256=args.expected_sha256)
    except Exception as exc:
        report = {
            "format": FORMAT,
            "source": {"file": args.cpk.name},
            "status": "rejected",
            "error": f"{type(exc).__name__}: {exc}",
            "limitations": ["Rejected sources are not scanned or extracted."],
        }
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n",
                               encoding="utf-8")
        print(json.dumps({"file": args.cpk.name, "status": "rejected", "error": report["error"]}))
        return 2
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n",
                            encoding="utf-8")
    print(json.dumps({
        "file": args.cpk.name,
        "status": report["status"],
        "directory_entries": report["directory"]["entry_count"],
        "strict_pesdb_paths": report["candidates"]["strict_pesdb_path_count"],
        "animation_or_skeleton_candidates": report["candidates"]["animation_or_skeleton_candidate_count"],
        "model_candidates": report["candidates"]["model_candidate_count"],
    }, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
