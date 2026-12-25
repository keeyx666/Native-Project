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
MAX_ENTRY_DECODED_BYTES = 2 * 1024 * 1024
MAX_TOTAL_DECODED_BYTES = 4 * 1024 * 1024
FACE_ROOT = "common/anime/foxanim/face/"
GANI_ROOT = FACE_ROOT + "animations/"
CHARACTER_ROOT = FACE_ROOT + "characterassets/"
EXPECTED_FACE_ASSETS = {
    "face_anim_skel.ask": (1827, "742d55c3c467bfc5c618e071b307e73745435c6277d00561a8027f419d4499ad"),
    "face_render_skel.ask": (1827, "81db41cc0197328492c9d79a25a44728240da631475158cb9536f5e1b02714c1"),
    "face_skel.frig": (2200, "d06de8db39fa6e7e7b2692341edb5bfada7d060dcd7e32acd0f560c6f22a214a"),
}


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


def _is_sha256(value: str) -> bool:
    return isinstance(value, str) and len(value) == 64 and all(
        char in "0123456789abcdef" for char in value.casefold()
    )


def source_inventory_rows(csv_path: Path) -> list[dict[str, Any]]:
    required = {"path", "file_size", "extract_size", "file_offset", "absolute_offset", "sha256_stored"}
    with csv_path.open("r", encoding="utf-8-sig", newline="") as stream:
        reader = csv.DictReader(stream)
        if not reader.fieldnames or not required.issubset(set(reader.fieldnames)):
            raise Phase400SourceError("PHASE399 inventory is missing required columns")
        rows = list(reader)

    selected = []
    seen_paths: set[str] = set()
    for row in rows:
        path = safe_relative_path(row.get("path", ""))
        key = path.as_posix()
        folded = key.casefold()
        if not folded.startswith(FACE_ROOT):
            continue
        suffix = path.suffix.casefold()
        if suffix not in EXPECTED_COUNTS:
            continue
        if folded in seen_paths:
            raise Phase400SourceError(f"duplicate or case-colliding pinned path: {key}")
        seen_paths.add(folded)
        if suffix == ".gani":
            relative = key.casefold()[len(GANI_ROOT):] if folded.startswith(GANI_ROOT) else ""
            if not relative or not (relative.startswith("base/") or relative.startswith("add/")):
                raise Phase400SourceError(f"{key}: GANI is outside the Face Base/Add folders")
        else:
            if not folded.startswith(CHARACTER_ROOT):
                raise Phase400SourceError(f"{key}: ASK/FRIG is outside Face CharacterAssets")
            expected_names = {name.casefold() for name in EXPECTED_FACE_ASSETS}
            if path.name.casefold() not in expected_names:
                raise Phase400SourceError(f"{key}: unexpected Face ASK/FRIG filename")

        for field in ("file_size", "extract_size", "file_offset", "absolute_offset"):
            try:
                row[field] = int(row[field])
            except (KeyError, TypeError, ValueError) as exc:
                raise Phase400SourceError(f"{key}: invalid {field}") from exc
        if row["file_size"] <= 0 or row["extract_size"] <= 0:
            raise Phase400SourceError(f"{key}: non-positive CPK payload size")
        if row["file_size"] > MAX_ENTRY_DECODED_BYTES or row["extract_size"] > MAX_ENTRY_DECODED_BYTES:
            raise Phase400SourceError(f"{key}: per-entry payload exceeds the bounded limit")
        if row["file_size"] != row["extract_size"]:
            raise Phase400SourceError(f"{key}: Phase399 inventory requires stored/extracted sizes to match")
        if row["file_offset"] < 0 or row["absolute_offset"] < 0:
            raise Phase400SourceError(f"{key}: negative CPK offset")
        expected_hash = row.get("sha256_stored", "").casefold()
        if not _is_sha256(expected_hash):
            raise Phase400SourceError(f"{key}: invalid pinned stored SHA-256")
        row["sha256_stored"] = expected_hash
        row["path_obj"] = path
        selected.append(row)

    return selected


def expected_decoded_payloads(gani_summary_csv: Path, face_summary_json: Path) -> dict[str, dict[str, Any]]:
    """Load independent Phase399 decoded-payload hashes for the selected 184 files."""
    with gani_summary_csv.open("r", encoding="utf-8-sig", newline="") as stream:
        reader = csv.DictReader(stream)
        if not reader.fieldnames or not {"path", "bytes", "sha256"}.issubset(set(reader.fieldnames)):
            raise Phase400SourceError("Phase399 GANI summary is missing required columns")
        gani_rows = list(reader)

    expected: dict[str, dict[str, Any]] = {}
    family_counts = {"base": 0, "add": 0}
    for row in gani_rows:
        relative = safe_relative_path(row.get("path", ""))
        rel = relative.as_posix()
        folded = rel.casefold()
        if not (folded.startswith("animations/base/") or folded.startswith("animations/add/")):
            raise Phase400SourceError(f"unexpected GANI summary path: {rel}")
        try:
            size = int(row["bytes"])
        except (KeyError, TypeError, ValueError) as exc:
            raise Phase400SourceError(f"{rel}: invalid decoded byte count") from exc
        digest = row.get("sha256", "").casefold()
        if size <= 0 or size > MAX_ENTRY_DECODED_BYTES or not _is_sha256(digest):
            raise Phase400SourceError(f"{rel}: invalid decoded payload size/hash")
        key = (GANI_ROOT + rel).casefold()
        if key in expected:
            raise Phase400SourceError(f"duplicate GANI decoded hash row: {rel}")
        expected[key] = {"decoded_size": size, "decoded_sha256": digest}
        family_counts["base" if folded.startswith("animations/base/") else "add"] += 1

    if len(gani_rows) != EXPECTED_COUNTS[".gani"] or family_counts != {"base": 166, "add": 15}:
        raise Phase400SourceError(
            f"Phase399 GANI summary counts differ: rows={len(gani_rows)}, families={family_counts}"
        )

    try:
        face_summary = json.loads(face_summary_json.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as exc:
        raise Phase400SourceError(f"cannot read Phase399 face validation summary: {exc}") from exc

    source = face_summary.get("source_archive") or {}
    if source.get("filename") != "dt13_x36.cpk" or source.get("size_bytes") != SOURCE_CPK_SIZE or source.get("sha256") != SOURCE_CPK_SHA256:
        raise Phase400SourceError("Phase399 Face summary is not pinned to the expected DT13 CPK")
    rig = face_summary.get("face_rig") or {}
    if (
        rig.get("ask_bone_count") != 31
        or rig.get("frig_unit_count") != 32
        or rig.get("frig_channel_count") != 59
        or rig.get("all_gani_units_match_frig_channel_id_sets") is not True
        or rig.get("all_frig_channels_0_to_58_covered") is not True
    ):
        raise Phase400SourceError("Phase399 Face rig summary violates the 31/32/59 contract")

    pinned = {}
    for row in face_summary.get("pinned_face_assets", []):
        path = safe_relative_path(row.get("path", "")).as_posix()
        folded_path = path.casefold()
        if not folded_path.startswith(CHARACTER_ROOT):
            continue
        name = path.rsplit("/", 1)[-1].casefold()
        if name in pinned:
            raise Phase400SourceError(f"duplicate pinned Face asset in Phase399 summary: {name}")
        pinned[name] = row
    if set(pinned) != {name.casefold() for name in EXPECTED_FACE_ASSETS}:
        raise Phase400SourceError("Phase399 CharacterAssets summary must pin exactly the two ASK variants and one FRIG")
    for name, (size, digest) in EXPECTED_FACE_ASSETS.items():
        row = pinned[name.casefold()]
        if row.get("size_bytes") != size or row.get("sha256") != digest:
            raise Phase400SourceError(f"Phase399 pinned Face asset hash/size mismatch: {name}")
        key = (CHARACTER_ROOT + name).casefold()
        expected[key] = {"decoded_size": size, "decoded_sha256": digest}

    if len(expected) != sum(EXPECTED_COUNTS.values()):
        raise Phase400SourceError("Phase399 decoded hash references do not cover all 184 expected sources")
    return expected

def plan_extractions(
    expected_rows: list[dict[str, Any]],
    toc_entries: list[dict[str, Any]],
    archive_size: int,
    content_base: int,
    decoded_references: dict[str, dict[str, Any]] | None = None,
) -> list[dict[str, Any]]:
    """Match Phase399 inventory rows to TOC rows and prove unique bounded ranges."""
    if not isinstance(archive_size, int) or archive_size <= 0 or not isinstance(content_base, int) or content_base < 0:
        raise Phase400SourceError("invalid CPK archive size/content base")
    counts: dict[str, int] = {suffix: 0 for suffix in EXPECTED_COUNTS}
    expected_by_path: dict[str, dict[str, Any]] = {}
    for row in expected_rows:
        path = row.get("path_obj")
        if not isinstance(path, PurePosixPath):
            raise Phase400SourceError("inventory row has no validated relative path")
        key = path.as_posix()
        folded = key.casefold()
        if folded in expected_by_path:
            raise Phase400SourceError(f"duplicate pinned path: {key}")
        expected_by_path[folded] = row
        suffix = path.suffix.casefold()
        if suffix not in counts:
            raise Phase400SourceError(f"unsupported pinned payload suffix: {suffix}")
        counts[suffix] += 1
    if counts != EXPECTED_COUNTS:
        raise Phase400SourceError(f"pinned source counts differ: {counts}")

    if decoded_references is not None and set(decoded_references) != set(expected_by_path):
        missing = sorted(set(expected_by_path) - set(decoded_references))
        extra = sorted(set(decoded_references) - set(expected_by_path))
        raise Phase400SourceError(
            "decoded Phase399 hash references do not match pinned inventory paths; "
            f"missing={missing[:5]} extra={extra[:5]}"
        )

    toc_by_path: dict[str, dict[str, Any]] = {}
    for entry in toc_entries:
        key = entry.get("path")
        if not isinstance(key, str):
            continue
        folded = key.casefold()
        if folded not in expected_by_path:
            continue
        if folded in toc_by_path:
            raise Phase400SourceError(f"duplicate CPK TOC path: {key}")
        toc_by_path[folded] = entry

    plan = []
    intervals = []
    total_decoded = 0
    for folded, expected in sorted(expected_by_path.items()):
        path = expected["path_obj"]
        key = path.as_posix()
        entry = toc_by_path.get(folded)
        if entry is None:
            raise Phase400SourceError(f"pinned path missing from current CPK TOC: {key}")
        for field in ("file_size", "extract_size", "file_offset"):
            actual = entry.get(field)
            if isinstance(actual, bool) or not isinstance(actual, int) or actual != expected[field]:
                raise Phase400SourceError(
                    f"{key}: CPK {field}={actual!r} differs from PHASE399 {expected[field]}"
                )
        if entry["file_size"] <= 0 or entry["extract_size"] <= 0:
            raise Phase400SourceError(f"{key}: non-positive CPK payload size")
        if entry["file_size"] > MAX_ENTRY_DECODED_BYTES or entry["extract_size"] > MAX_ENTRY_DECODED_BYTES:
            raise Phase400SourceError(f"{key}: CPK payload exceeds the per-entry limit")
        if entry["file_size"] != entry["extract_size"]:
            raise Phase400SourceError(f"{key}: stored/extracted size differs from Phase399 inventory")
        if entry["file_offset"] < 0:
            raise Phase400SourceError(f"{key}: negative file offset")
        absolute = content_base + entry["file_offset"]
        if absolute < content_base or absolute + entry["file_size"] > archive_size:
            raise Phase400SourceError(f"{key}: source range outside pinned CPK")
        if expected["absolute_offset"] != absolute:
            raise Phase400SourceError(f"{key}: absolute offset differs from PHASE399")
        reference = decoded_references.get(folded) if decoded_references is not None else None
        if reference:
            if reference["decoded_size"] != entry["extract_size"]:
                raise Phase400SourceError(f"{key}: decoded size differs from independent Phase399 summary")
            decoded_hash = reference["decoded_sha256"]
        else:
            decoded_hash = expected["sha256_stored"]
        total_decoded += entry["extract_size"]
        intervals.append((absolute, absolute + entry["file_size"], key))
        plan.append({
            "path": key,
            "suffix": path.suffix.casefold(),
            "absolute_offset": absolute,
            "file_size": entry["file_size"],
            "extract_size": entry["extract_size"],
            "expected_stored_sha256": expected["sha256_stored"],
            "expected_decoded_sha256": decoded_hash,
        })

    if total_decoded > MAX_TOTAL_DECODED_BYTES:
        raise Phase400SourceError(
            f"selected decoded output exceeds aggregate limit: {total_decoded} > {MAX_TOTAL_DECODED_BYTES}"
        )
    intervals.sort()
    for previous, current in zip(intervals, intervals[1:]):
        if current[0] < previous[1]:
            raise Phase400SourceError(
                f"overlapping pinned CPK payload ranges: {previous[2]} and {current[2]}"
            )
    return plan

def extract_phase400_sources(
    cpk_path: Path,
    inventory_csv: Path,
    output_dir: Path,
    gani_summary_csv: Path,
    face_summary_json: Path,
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

    report = inventory_cpk_reader(read_at, archive_size, cpk_path.name)
    if not has_usable_cpk_directory(report):
        raise Phase400SourceError("DT13 CRI UTF directory failed its schema gate")
    header = report.get("header_values") or {}
    content_offset = header.get("ContentOffset")
    toc_offset = header.get("TocOffset")
    if isinstance(content_offset, bool) or isinstance(toc_offset, bool) or not isinstance(content_offset, int) or not isinstance(toc_offset, int):
        raise Phase400SourceError("DT13 CPK header lacks integer content/TOC offsets")
    if not (0 <= content_offset < archive_size and 0 <= toc_offset < archive_size):
        raise Phase400SourceError("DT13 ContentOffset/TocOffset is outside CPK bounds")
    content_base = min(content_offset, toc_offset)

    expected_rows = source_inventory_rows(inventory_csv)
    decoded_references = expected_decoded_payloads(gani_summary_csv, face_summary_json)
    plan = plan_extractions(
        expected_rows, report.get("directory_entries", []), archive_size, content_base,
        decoded_references=decoded_references,
    )
    output_dir.mkdir(parents=True, exist_ok=True)
    root = output_dir.resolve()
    files = []
    total_decoded = 0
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
                max_output_size=MAX_ENTRY_DECODED_BYTES,
            )
        except Exception as exc:
            raise Phase400SourceError(f"{item['path']}: CPK payload decode failed: {exc}") from exc
        decoded_hash = sha256_bytes(decoded)
        if len(decoded) != item["extract_size"] or decoded_hash != item["expected_decoded_sha256"]:
            raise Phase400SourceError(
                f"{item['path']}: decoded payload size/hash differs from independent Phase399 evidence"
            )
        total_decoded += len(decoded)
        if total_decoded > MAX_TOTAL_DECODED_BYTES:
            raise Phase400SourceError("aggregate decoded payload budget exceeded during extraction")
        target = output_dir.joinpath(*PurePosixPath(item["path"]).parts)
        target.parent.mkdir(parents=True, exist_ok=True)
        if not target.resolve().is_relative_to(root):
            raise Phase400SourceError(f"{item['path']}: output path escapes extraction root")
        target.write_bytes(decoded)
        files.append({
            **item,
            "decoded_size": len(decoded),
            "decoded_sha256": decoded_hash,
            "codec": codec,
            "relative_output_path": PurePosixPath(item["path"]).as_posix(),
        })

    selected_counts = {
        suffix: sum(row["suffix"] == suffix for row in files)
        for suffix in EXPECTED_COUNTS
    }
    summary = {
        "format": "keeyx-pes18-phase400-dt13-face-source-extract-v2",
        "status": "verified_selected_sources_extracted",
        "source_archive": {
            "filename": cpk_path.name,
            "size_bytes": archive_size,
            "sha256": archive_hash,
            "archive_content_base": content_base,
        },
        "selected_source_counts": selected_counts,
        "selected_file_count": len(files),
        "selected_decoded_bytes": total_decoded,
        "independent_phase399_decoded_hashes_verified": len(files),
        "aggregate_decoded_budget_bytes": MAX_TOTAL_DECODED_BYTES,
        "files": files,
        "scope": "Phase399-pinned Face ASK/FRIG/GANI only; decoded payload hashes matched the independent Phase399 summaries; no unrelated CPK entries exported",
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
    parser.add_argument("--gani-summary-csv", type=Path, required=True)
    parser.add_argument("--face-summary-json", type=Path, required=True)
    args = parser.parse_args()
    summary = extract_phase400_sources(args.cpk, args.inventory_csv, args.output_dir, args.gani_summary_csv, args.face_summary_json)
    print(json.dumps({
        "status": summary["status"],
        "source_archive": summary["source_archive"],
        "selected_source_counts": summary["selected_source_counts"],
        "selected_file_count": summary["selected_file_count"],
        "selected_decoded_bytes": summary["selected_decoded_bytes"],
        "independent_phase399_decoded_hashes_verified": summary["independent_phase399_decoded_hashes_verified"],
    }, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
