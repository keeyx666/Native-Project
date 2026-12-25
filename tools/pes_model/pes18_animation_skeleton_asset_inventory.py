#!/usr/bin/env python3
"""Bounded forensic inventory of PES18 face/body skeleton and animation candidates."""
from __future__ import annotations

import argparse
import hashlib
import json
import re
from pathlib import Path
from typing import Any

TARGET_SUFFIXES = {".ask", ".frig", ".gani", ".mtar", ".skl"}
ANIMATION_METADATA_NAMES = {"animation.bin", "animetable.bin"}
DEFAULT_MAX_FILE_BYTES = 128 * 1024 * 1024
DEFAULT_MAX_TOTAL_BYTES = 512 * 1024 * 1024
STRING_SAMPLE_BYTES = 128 * 1024
MAX_STRINGS = 80
TOKENS = (
    "face", "body", "bone", "joint", "skeleton", "anim", "frame",
    "key", "track", "interpol", "transform", "rotation", "translation",
)


class AssetInventoryError(ValueError):
    """Invalid source directory, limits, or asset inventory state."""


def _is_target(path: Path) -> bool:
    lower_path = path.as_posix().casefold()
    return (
        path.suffix.casefold() in TARGET_SUFFIXES
        or path.name.casefold() in ANIMATION_METADATA_NAMES
        or (
            path.suffix.casefold() == ".bin"
            and any(token in lower_path for token in ("anime", "/anim", "animation"))
        )
    )


def _ascii_strings(data: bytes) -> list[str]:
    values = []
    for match in re.finditer(rb"[\\x20-\\x7e]{4,}", data[:STRING_SAMPLE_BYTES]):
        value = match.group(0).decode("ascii", "replace").strip()
        if value and value not in values:
            values.append(value[:200])
        if len(values) >= MAX_STRINGS:
            break
    return values


def _utf16le_strings(data: bytes) -> list[str]:
    sample = data[:STRING_SAMPLE_BYTES]
    values = []
    for start in (0, 1):
        usable = sample[start:]
        usable = usable[:len(usable) - (len(usable) % 2)]
        text = usable.decode("utf-16le", "ignore")
        for value in re.findall(r"[\\x20-\\x7e]{4,}", text):
            value = value.strip()
            if value and value not in values:
                values.append(value[:200])
            if len(values) >= MAX_STRINGS:
                return values
    return values


def _sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def inspect_candidate(path: Path, root: Path, stage: str) -> dict[str, Any]:
    size = path.stat().st_size
    with path.open("rb") as stream:
        sample = stream.read(STRING_SAMPLE_BYTES)
    lower = path.as_posix().casefold()
    if "/face/" in lower or "face_" in path.name.casefold():
        asset_family = "face"
    elif "/body/" in lower or "body_" in path.name.casefold():
        asset_family = "body"
    elif "mbinfo" in lower or path.name.casefold() in ANIMATION_METADATA_NAMES:
        asset_family = "animation_metadata"
    else:
        asset_family = "character_animation_or_skeleton_unclassified"

    result: dict[str, Any] = {
        "stage": stage,
        "path": path.relative_to(root).as_posix(),
        "asset_family": asset_family,
        "extension": path.suffix.casefold(),
        "size_bytes": size,
        "sha256": _sha256_file(path),
        "header_hex_128": sample[:128].hex(),
        "first_8_ascii": sample[:8].decode("ascii", "backslashreplace"),
        "looks_like_wesys": len(sample) >= 8 and sample[3:8] == b"WESYS",
        "ascii_strings_sample": _ascii_strings(sample),
        "utf16le_strings_sample": _utf16le_strings(sample),
        "keyword_hits_in_sample": {
            token: sample.lower().count(token.encode("ascii"))
            for token in TOKENS
            if token.encode("ascii") in sample.lower()
        },
        "semantic_parse_performed": False,
    }
    if result["looks_like_wesys"] and len(sample) >= 16:
        result["wesys_declared_compressed_bytes"] = int.from_bytes(sample[8:12], "big")
        result["wesys_declared_uncompressed_bytes"] = int.from_bytes(sample[12:16], "big")
    return result


def build_inventory(
    raw_root: Path,
    decoded_root: Path,
    output_path: Path,
    *,
    max_file_bytes: int = DEFAULT_MAX_FILE_BYTES,
    max_total_bytes: int = DEFAULT_MAX_TOTAL_BYTES,
) -> dict[str, Any]:
    if not raw_root.is_dir() or not decoded_root.is_dir():
        raise FileNotFoundError("raw and decoded asset directories must both exist")
    if max_file_bytes <= 0 or max_total_bytes <= 0:
        raise AssetInventoryError("inventory byte limits must be positive")

    entries = []
    skipped = []
    processed_bytes = 0
    for stage, root in (("raw", raw_root), ("decoded_wesys", decoded_root)):
        for path in sorted(root.rglob("*")):
            if not path.is_file() or not _is_target(path):
                continue
            size = path.stat().st_size
            relative = path.relative_to(root).as_posix()
            if size <= 0:
                skipped.append({"stage": stage, "path": relative, "status": "empty"})
                continue
            if size > max_file_bytes:
                skipped.append({
                    "stage": stage, "path": relative, "status": "skipped_file_limit",
                    "size_bytes": size,
                })
                continue
            if processed_bytes + size > max_total_bytes:
                skipped.append({
                    "stage": stage, "path": relative, "status": "skipped_total_budget",
                    "size_bytes": size,
                })
                continue
            entries.append(inspect_candidate(path, root, stage))
            processed_bytes += size

    report = {
        "format": "keeyx-pes18-animation-skeleton-asset-inventory-v1",
        "raw_source_directory": str(raw_root),
        "decoded_source_directory": str(decoded_root),
        "candidate_count": len(entries),
        "processed_bytes": processed_bytes,
        "limits": {
            "max_single_file_bytes": max_file_bytes,
            "max_total_processed_bytes": max_total_bytes,
            "sample_bytes_per_file": STRING_SAMPLE_BYTES,
        },
        "stage_counts": {
            stage: sum(row["stage"] == stage for row in entries)
            for stage in ("raw", "decoded_wesys")
        },
        "asset_family_counts": {
            family: sum(row["asset_family"] == family for row in entries)
            for family in sorted({row["asset_family"] for row in entries})
        },
        "entries": entries,
        "skipped": skipped,
        "gates": {
            "source_payload_hashes_recorded": True,
            "bounded_header_and_string_evidence_recorded": True,
            "ask_skeleton_semantics_decoded": False,
            "frig_skeleton_semantics_decoded": False,
            "gani_animation_tracks_decoded": False,
            "mtar_animation_tracks_decoded": False,
            "animation_tracks_mapped_to_face_skeleton": False,
            "posed_deformation_validated": False,
        },
        "limitations": [
            "Names, extensions, strings, and header samples are discovery evidence only.",
            "No ASK, FRIG, GANI, or MTAR structure or animation track semantics are inferred.",
            "Raw and WESYS-decoded instances are separate observations and retain separate hashes.",
            "No asset is promoted to runtime or copied into Android production resources.",
        ],
    }
    output_path.parent.mkdir(parents=True, exist_ok=True)
    output_path.write_text(
        json.dumps(report, indent=2, ensure_ascii=False) + "\\n",
        encoding="utf-8",
    )
    return report


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("raw_directory", type=Path)
    parser.add_argument("decoded_directory", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--max-file-mb", type=int, default=128)
    parser.add_argument("--max-total-mb", type=int, default=512)
    args = parser.parse_args()
    report = build_inventory(
        args.raw_directory, args.decoded_directory, args.output,
        max_file_bytes=args.max_file_mb * 1024 * 1024,
        max_total_bytes=args.max_total_mb * 1024 * 1024,
    )
    print(json.dumps({
        "candidate_count": report["candidate_count"],
        "processed_bytes": report["processed_bytes"],
        "skipped_count": len(report["skipped"]),
        "stage_counts": report["stage_counts"],
        "asset_family_counts": report["asset_family_counts"],
        "output": str(args.output),
    }))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
