#!/usr/bin/env python3
"""Restore only previously inventoried PES18 X360 DT13 face animation inputs.

The release CPK is hash-pinned. This tool reads its validated CRI UTF directory,
then extracts only the ASK/FRIG/GANI rows already recorded by PHASE399. It does
not rebuild an inventory, scan any other archive, or modify production assets.
"""
from __future__ import annotations

import argparse
import csv
import hashlib
import json
from pathlib import Path, PurePosixPath
from typing import Any

from cpk_sparse_utf_inventory import has_usable_cpk_directory, inventory_cpk_reader
from crilayla import extract_cpk_payload

SOURCE_CPK_SIZE = 25_397_832
SOURCE_CPK_SHA256 = "83b1d65d8d36508f925846d25a0f696b8354e63b0f86b8de55e77a00b07eb766"
EXPECTED_COUNTS = {".ask": 2, ".frig": 1, ".gani": 181}


class Phase400SourceError(ValueError):
    """A pinned DT13 source or one of its selected payloads failed validation."""


def sha256_bytes(payload: bytes) -> str:
    return hashlib.sha256(payload).hexdigest()


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def safe_relative_path(value: str) -> PurePosixPath:
    if not isinstance(value, str) or not value or "\\" in value:
        raise Phase400SourceError("source path is empty or uses an unsupported separator")
    if any(part in ("", ".", "..") for part in value.split("/")):
        raise Phase400SourceError(f"unsafe source path: {value!r}")
    path = PurePosixPath(value)
    if path.is_absolute():
        raise Phase400SourceError(f"unsafe source path: {value!r}")
    return path


def source_inventory_rows(csv_path: Path) -> list[dict[str, Any]]:
    with csv_path.open("r", encoding="utf-8-sig", newline="") as stream:
        rows = list(csv.DictReader(stream))
    selected = []
    for row in rows:
        path = safe_relative_path(row.get("path", ""))
        if not path.as_posix().casefold().startswith("common/anime/foxanim/face/"):
            continue
        suffix = path.suffix.casefold()
        if suffix not in EXPECTED_COUNTS:
            continue
        for field in ("file_size", "extract_size", "file_offset", "absolute_offset"):
            try:
                row[field] = int(row[field])
            except (KeyError, TypeError, ValueError) as exc:
                raise Phase400SourceError(f"{path}: invalid {field}") from exc
        expected_hash = row.get("sha256_stored", "")
        if len(expected_hash) != 64 or any(c not in "0123456789abcdef" for c in expected_hash):
            raise Phase400SourceError(f"{path}: invalid pinned stored SHA-256")
        row["path_obj"] = path
        selected.append(row)
    return selected


def plan_extractions(
    expected_rows: list[dict[str, Any]],
    toc_entries: list[dict[str, Any]],
    archive_size: int,
    content_base: int,
) -> list[dict[str, Any]]:
    """Match PHASE399 rows to TOC rows and prove each source byte range."""
    counts: dict[str, int] = {suffix: 0 for suffix in EXPECTED_COUNTS}
    expected_by_path: dict[str, dict[str, Any]] = {}
    for row in expected_rows:
        path = row["path_obj"]
        key = path.as_posix()
        if key in expected_by_path:
            raise Phase400SourceError(f"duplicate pinned path: {key}")
        expected_by_path[key] = row
        counts[path.suffix.casefold()] += 1
    if counts != EXPECTED_COUNTS:
        raise Phase400SourceError(f"pinned source counts differ: {counts}")

    toc_by_path: dict[str, dict[str, Any]] = {}
    for entry in toc_entries:
        key = entry.get("path")
        if not isinstance(key, str) or key not in expected_by_path:
            continue
        if key in toc_by_path:
            raise Phase400SourceError(f"duplicate CPK TOC path: {key}")
        toc_by_path[key] = entry

    plan = []
    for key, expected in sorted(expected_by_path.items()):
        entry = toc_by_path.get(key)
        if entry is None:
            raise Phase400SourceError(f"pinned path missing from current CPK TOC: {key}")
        for field in ("file_size", "extract_size", "file_offset"):
            actual = entry.get(field)
            if not isinstance(actual, int) or actual != expected[field]:
                raise Phase400SourceError(
                    f"{key}: CPK {field}={actual!r} differs from PHASE399 {expected[field]}"
                )
        if entry["file_size"] <= 0 or entry["extract_size"] <= 0:
            raise Phase400SourceError(f"{key}: non-positive CPK payload size")
        absolute = content_base + entry["file_offset"]
        if absolute < content_base or absolute + entry["file_size"] > archive_size:
            raise Phase400SourceError(f"{key}: source range outside pinned CPK")
        if expected["absolute_offset"] != absolute:
            raise Phase400SourceError(f"{key}: absolute offset differs from PHASE399")
        plan.append({
            "path": key,
            "suffix": PurePosixPath(key).suffix.casefold(),
            "absolute_offset": absolute,
            "file_size": entry["file_size"],
            "extract_size": entry["extract_size"],
            "expected_stored_sha256": expected["sha256_stored"],
        })
    return plan


def extract_phase400_sources(
    cpk_path: Path,
    inventory_csv: Path,
    output_dir: Path,
) -> dict[str, Any]:
    if cpk_path.stat().st_size != SOURCE_CPK_SIZE:
        raise Phase400SourceError(
            f"DT13 CPK size mismatch: {cpk_path.stat().st_size} != {SOURCE_CPK_SIZE}"
        )
    archive_hash = sha256_file(cpk_path)
    if archive_hash != SOURCE_CPK_SHA256:
        raise Phase400SourceError(
            f"DT13 CPK SHA-256 mismatch: {archive_hash} != {SOURCE_CPK_SHA256}"
        )

    archive_size = cpk_path.stat().st_size
    def read_at(offset: int, length: int) -> bytes:
        if offset < 0 or length < 0 or offset + length > archive_size:
            raise Phase400SourceError("bounded CPK read outside source archive")
        with cpk_path.open("rb") as stream:
            stream.seek(offset)
            payload = stream.read(length)
        if len(payload) != length:
            raise Phase400SourceError("short read from pinned DT13 source")
        return payload

    # Parse only the archive directory needed to address PHASE399-pinned rows.
    report = inventory_cpk_reader(read_at, archive_size, cpk_path.name)
    if not has_usable_cpk_directory(report):
        raise Phase400SourceError("DT13 CRI UTF directory failed its schema gate")
    header = report.get("header_values") or {}
    content_offset = header.get("ContentOffset")
    toc_offset = header.get("TocOffset")
    if not isinstance(content_offset, int) or not isinstance(toc_offset, int):
        raise Phase400SourceError("DT13 CPK header lacks integer content/TOC offsets")
    if not (0 <= content_offset < archive_size and 0 <= toc_offset < archive_size):
        raise Phase400SourceError("DT13 ContentOffset/TocOffset is outside CPK bounds")
    content_base = min(content_offset, toc_offset)

    expected_rows = source_inventory_rows(inventory_csv)
    plan = plan_extractions(
        expected_rows, report.get("directory_entries", []), archive_size, content_base
    )
    output_dir.mkdir(parents=True, exist_ok=True)
    files = []
    for item in plan:
        stored = read_at(item["absolute_offset"], item["file_size"])
        stored_hash = sha256_bytes(stored)
        if stored_hash != item["expected_stored_sha256"]:
            raise Phase400SourceError(
                f"{item['path']}: extracted stored SHA-256 differs from PHASE399"
            )
        try:
            decoded, codec = extract_cpk_payload(
                stored,
                stored_size=item["file_size"],
                extract_size=item["extract_size"],
                max_output_size=32 * 1024 * 1024,
            )
        except Exception as exc:
            raise Phase400SourceError(f"{item['path']}: CPK payload decode failed: {exc}") from exc
        target = output_dir.joinpath(*PurePosixPath(item["path"]).parts)
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(decoded)
        files.append({
            **item,
            "codec": codec,
            "decoded_size": len(decoded),
            "decoded_sha256": sha256_bytes(decoded),
            "relative_output_path": PurePosixPath(item["path"]).as_posix(),
        })

    summary = {
        "format": "keeyx-pes18-phase400-dt13-face-source-extract-v1",
        "status": "verified_selected_sources_extracted",
        "source_archive": {
            "filename": cpk_path.name,
            "size_bytes": archive_size,
            "sha256": archive_hash,
            "archive_content_base": content_base,
        },
        "selected_source_counts": {
            suffix: sum(row["suffix"] == suffix for row in files)
            for suffix in EXPECTED_COUNTS
        },
        "selected_file_count": len(files),
        "selected_decoded_bytes": sum(row["decoded_size"] for row in files),
        "files": files,
        "scope": "PHASE399-pinned ASK/FRIG/GANI rows only; no unrelated CPK entries exported",
        "production_assets_modified": False,
    }
    (output_dir / "phase400-source-manifest.json").write_text(
        json.dumps(summary, indent=2) + "\n", encoding="utf-8"
    )
    return summary


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("cpk", type=Path)
    parser.add_argument("--inventory-csv", type=Path, required=True)
    parser.add_argument("--output-dir", type=Path, required=True)
    args = parser.parse_args()
    summary = extract_phase400_sources(args.cpk, args.inventory_csv, args.output_dir)
    print(json.dumps({
        "status": summary["status"],
        "source_archive": summary["source_archive"],
        "selected_source_counts": summary["selected_source_counts"],
        "selected_file_count": summary["selected_file_count"],
        "selected_decoded_bytes": summary["selected_decoded_bytes"],
    }, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
