#!/usr/bin/env python3
"""Extract and inspect only PES18 dt90 anime debug scripts/test JSON references.

This is a read-only debug-reference audit. It does not execute Lua, parse or
fabricate motion tracks, or promote debug menu data to animation clips.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import re
from pathlib import Path, PurePosixPath
from typing import Any

try:
    from .crilayla import CrilaylaError, extract_cpk_payload
    from .pes18_x360_database_extract import (
        DatabaseExtractError,
        cpk_entry_absolute_range,
        cri_cpk_file_crc32,
    )
except ImportError:
    from crilayla import CrilaylaError, extract_cpk_payload
    from pes18_x360_database_extract import (
        DatabaseExtractError,
        cpk_entry_absolute_range,
        cri_cpk_file_crc32,
    )

FORMAT = "keeyx-pes18-dt90-animation-debug-reference-audit-v1"
EXPECTED_SIZE = 1_819_080
EXPECTED_SHA256 = "2900002264f39493102116593be050b882a8099c588d661dee216963ab39b786"
DEFAULT_MAX_TOTAL_EXTRACT_BYTES = 2 * 1024 * 1024
DEFAULT_MAX_SINGLE_ENTRY_BYTES = 32 * 1024
TOKEN_PATTERN = re.compile(
    r"(?i)(anime|animation|motion|face|bone|skeleton|skf_|dsk_hair|"
    r"clip|keyframe|frame|joint|set.*rot|get.*rot|addbonerot|animeno|animeid)"
)


class AnimeDebugAuditError(ValueError):
    """Unsafe dt90 source, TOC range, or extraction budget."""


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def safe_path(value: Any) -> PurePosixPath:
    text = str(value or "").replace("\\", "/")
    path = PurePosixPath(text)
    parts = text.split("/")
    if (
        not text
        or "\x00" in text
        or path.is_absolute()
        or (len(text) >= 2 and text[0].isalpha() and text[1] == ":")
        or any(part in ("", ".", "..") for part in parts)
    ):
        raise AnimeDebugAuditError(f"unsafe dt90 entry path: {value!r}")
    return path


def is_anime_debug_reference(path: PurePosixPath) -> bool:
    text = path.as_posix().casefold()
    if text.startswith("test/debugdata/anime/") and path.suffix.casefold() == ".json":
        return True
    if text.startswith("test/scripts/debug/anime/") and path.suffix.casefold() == ".lua":
        return True
    if (
        text.startswith("test/flow/usertest/")
        and "animetest" in path.name.casefold()
        and path.suffix.casefold() == ".json"
    ):
        return True
    if (
        text == "test/scripts/debug/match/menudataanime.lua"
    ):
        return True
    return False


def _lua_registry_controls(text: str) -> list[dict[str, Any]]:
    controls = []
    for line_number, line in enumerate(text.splitlines(), 1):
        if "member" not in line or "registry" not in line:
            continue
        member = re.search(r'member\s*=\s*"?([A-Za-z0-9_]+)"?', line)
        if not member:
            continue
        control: dict[str, Any] = {
            "line": line_number,
            "member": member.group(1),
        }
        for field in ("add", "min", "max", "set"):
            match = re.search(rf"\b{field}\s*=\s*(-?\d+(?:\.\d+)?)", line)
            if match:
                value = float(match.group(1))
                control[field] = int(value) if value.is_integer() else value
        loop = re.search(r"\bloop\s*=\s*(true|false)", line, re.I)
        if loop:
            control["loop"] = loop.group(1).casefold() == "true"
        title = re.search(r'title\s*=\s*"([^"]+)"', line)
        if title:
            control["title"] = title.group(1)
        controls.append(control)
    return controls


def _movement_test_records(text: str) -> list[dict[str, Any]]:
    records = []
    for line_number, line in enumerate(text.splitlines(), 1):
        if '"frame"' not in line or '"angle"' not in line:
            continue
        record: dict[str, Any] = {"line": line_number}
        for field in ("frame", "angle", "targetX", "targetY", "targetZ",
                      "speedType", "moveType", "moveMode"):
            match = re.search(rf'"{field}"\s*:\s*(-?\d+(?:\.\d+)?)', line)
            if not match:
                continue
            value = float(match.group(1))
            record[field] = int(value) if value.is_integer() else value
        if "frame" in record and "angle" in record:
            records.append(record)
    return records


def _text_evidence(decoded: bytes, path: str) -> dict[str, Any]:
    try:
        text = decoded.decode("utf-8-sig", "strict")
        encoding = "utf-8"
    except UnicodeDecodeError:
        text = decoded.decode("shift_jis", "replace")
        encoding = "shift_jis_with_replacement"
    lines = text.splitlines()
    hits = []
    for number, line in enumerate(lines, 1):
        if TOKEN_PATTERN.search(line):
            hits.append({
                "line": number,
                "text": line[:300],
            })
            if len(hits) >= 100:
                break

    result: dict[str, Any] = {
        "text_encoding": encoding,
        "line_count": len(lines),
        "keyword_line_hit_count_capped": len(hits),
        "keyword_line_hits": hits,
    }
    if PurePosixPath(path).suffix.casefold() == ".json":
        try:
            value = json.loads(text)
            result["json_parse_status"] = "valid"
            result["json_root_type"] = type(value).__name__
            if isinstance(value, dict):
                result["json_root_keys"] = sorted(str(key) for key in value.keys())[:100]
            elif isinstance(value, list):
                result["json_root_item_count"] = len(value)
        except json.JSONDecodeError as exc:
            result["json_parse_status"] = "invalid"
            result["json_parse_error"] = str(exc)[:300]
    if PurePosixPath(path).suffix.casefold() == ".lua":
        controls = _lua_registry_controls(text)
        if controls:
            result["animation_debug_registry_controls"] = controls
    if PurePosixPath(path).name.casefold().startswith("animeautomove"):
        records = _movement_test_records(text)
        result["frame_angle_movement_test_record_count"] = len(records)
        result["frame_angle_movement_test_records"] = records[:100]
    return result


def build_audit(
    cpk_path: Path,
    inventory_path: Path,
    output_path: Path,
    *,
    max_total_extract_bytes: int = DEFAULT_MAX_TOTAL_EXTRACT_BYTES,
    max_single_entry_bytes: int = DEFAULT_MAX_SINGLE_ENTRY_BYTES,
) -> dict[str, Any]:
    if not cpk_path.is_file() or not inventory_path.is_file():
        raise FileNotFoundError("dt90 source CPK and its parsed TOC report are required")
    if min(max_total_extract_bytes, max_single_entry_bytes) <= 0:
        raise AnimeDebugAuditError("extraction limits must be positive")

    raw_inventory = json.loads(inventory_path.read_text(encoding="utf-8"))
    source_size = cpk_path.stat().st_size
    if source_size != EXPECTED_SIZE or raw_inventory.get("size_bytes") != EXPECTED_SIZE:
        raise AnimeDebugAuditError("dt90 source size does not match pinned release metadata")
    digest = hashlib.sha256()
    with cpk_path.open("rb") as source:
        for block in iter(lambda: source.read(8 * 1024 * 1024), b""):
            digest.update(block)
    source_sha = digest.hexdigest()
    if source_sha != EXPECTED_SHA256:
        raise AnimeDebugAuditError("dt90 source SHA-256 mismatch")

    header = raw_inventory.get("header_values")
    rows = raw_inventory.get("directory_entries")
    if not isinstance(header, dict) or not isinstance(rows, list):
        raise AnimeDebugAuditError("dt90 TOC report has no parsed directory rows")

    selected = []
    path_counts: dict[str, int] = {}
    for row in rows:
        path = safe_path(row.get("path"))
        if is_anime_debug_reference(path):
            key = path.as_posix().casefold()
            path_counts[key] = path_counts.get(key, 0) + 1
            selected.append((path, row))
    selected.sort(key=lambda item: item[0].as_posix().casefold())

    results = []
    total_read = 0
    total_decoded = 0
    status_counts: dict[str, int] = {}

    with cpk_path.open("rb") as source:
        for path, row in selected:
            result: dict[str, Any] = {
                "path": path.as_posix(),
                "entry_id": row.get("id"),
                "file_size_stored": row.get("file_size"),
                "extract_size_cpk": row.get("extract_size"),
                "file_offset_relative": row.get("file_offset"),
                "toc_crc": row.get("crc"),
                "classification": "debug_script_or_test_data_candidate",
            }
            stored_size = row.get("file_size")
            extract_size = row.get("extract_size")
            if path_counts[path.as_posix().casefold()] != 1:
                result["status"] = "duplicate_path_rejected"
            elif not all(isinstance(v, int) for v in (stored_size, extract_size)):
                result["status"] = "invalid_toc_sizes"
            elif stored_size <= 0 or extract_size <= 0:
                result["status"] = "empty_or_invalid_entry"
            elif stored_size > max_single_entry_bytes or extract_size > max_single_entry_bytes:
                result["status"] = "skipped_single_entry_size_limit"
            elif total_read + stored_size > max_total_extract_bytes:
                result["status"] = "skipped_total_extract_budget"
            else:
                try:
                    absolute, checked_stored, checked_extract = cpk_entry_absolute_range(
                        header, row, source_size
                    )
                    if checked_stored != stored_size or checked_extract != extract_size:
                        raise AnimeDebugAuditError("CPK range disagrees with TOC")
                    source.seek(absolute)
                    stored = source.read(stored_size)
                    if len(stored) != stored_size:
                        raise AnimeDebugAuditError("short source entry read")
                    if bool(header.get("EnableFileCrc")):
                        if not isinstance(row.get("crc"), int):
                            raise AnimeDebugAuditError("enabled CPK file CRC missing from TOC")
                        actual_crc = cri_cpk_file_crc32(stored)
                        result["cpk_file_crc"] = {
                            "expected": f"{int(row['crc']):08X}",
                            "actual": f"{actual_crc:08X}",
                            "matched": actual_crc == int(row["crc"]),
                        }
                        if actual_crc != int(row["crc"]):
                            raise AnimeDebugAuditError("CPK FileSize-seeded CRC mismatch")
                    decoded, codec = extract_cpk_payload(
                        stored,
                        stored_size=stored_size,
                        extract_size=extract_size,
                        max_output_size=max_single_entry_bytes,
                    )
                    total_read += len(stored)
                    total_decoded += len(decoded)
                    result.update({
                        "status": "extracted_for_debug_reference_audit",
                        "absolute_offset": absolute,
                        "cpk_codec": codec,
                        "stored_sha256": sha256(stored),
                        "decoded_bytes": len(decoded),
                        "decoded_sha256": sha256(decoded),
                        "content_evidence": _text_evidence(decoded, path.as_posix()),
                    })
                    result["classification"] = (
                        "json_debug_test_data"
                        if path.suffix.casefold() == ".json"
                        else "lua_debug_menu_or_test_script"
                    )
                except (OSError, ValueError, CrilaylaError, DatabaseExtractError) as exc:
                    result.update({
                        "status": "entry_extract_or_validation_failed",
                        "error": str(exc)[:500],
                    })
            status = str(result.get("status", "unknown"))
            status_counts[status] = status_counts.get(status, 0) + 1
            results.append(result)

    report = {
        "format": FORMAT,
        "source": {
            "file": cpk_path.name,
            "size_bytes": source_size,
            "sha256": source_sha,
            "sha256_verification": "matched_release_source_pin",
            "directory_entry_count": len(rows),
            "selected_debug_reference_count": len(selected),
        },
        "limits": {
            "max_single_entry_bytes": max_single_entry_bytes,
            "max_total_extract_bytes": max_total_extract_bytes,
        },
        "summary": {
            "selected_entry_count": len(selected),
            "extracted_entry_count": sum(
                row.get("status") == "extracted_for_debug_reference_audit" for row in results
            ),
            "status_counts": status_counts,
            "files_containing_animation_related_tokens": sum(
                bool((row.get("content_evidence") or {}).get("keyword_line_hits"))
                for row in results
            ),
            "lua_debug_registry_entry_count": sum(
                len((row.get("content_evidence") or {}).get("animation_debug_registry_controls", []))
                for row in results
            ),
            "manual_bone_rotation_control_count": sum(
                1
                for row in results
                for control in (row.get("content_evidence") or {}).get("animation_debug_registry_controls", [])
                if str(control.get("member", "")).startswith("animeBone")
                and all(field in control for field in ("add", "min", "max"))
            ),
            "anime_mode_debug_member_reference_count": sum(
                1
                for row in results
                for control in (row.get("content_evidence") or {}).get("animation_debug_registry_controls", [])
                if control.get("member") in ("AnimeMoveMode", "useAnimeTrans", "defenceAnimeCheck")
            ),
            "frame_angle_movement_test_record_count": sum(
                int((row.get("content_evidence") or {}).get("frame_angle_movement_test_record_count", 0))
                for row in results
            ),
            "animation_clip_or_track_decoded": False,
            "face_skeleton_source_found": False,
        },
        "entries": results,
        "interpretation_limit": (
            "Lua/JSON debug and test references can reveal engine debug interfaces or "
            "test-data names. They are not motion clips, keyframe streams, skeleton "
            "records, or proof of a PES18 production animation container."
        ),
    }
    output_path.parent.mkdir(parents=True, exist_ok=True)
    output_path.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return report


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("cpk", type=Path)
    parser.add_argument("inventory", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--max-total-kb", type=int, default=2048)
    parser.add_argument("--max-single-kb", type=int, default=32)
    args = parser.parse_args()
    report = build_audit(
        args.cpk,
        args.inventory,
        args.output,
        max_total_extract_bytes=args.max_total_kb * 1024,
        max_single_entry_bytes=args.max_single_kb * 1024,
    )
    print(json.dumps({
        "source": report["source"],
        "summary": report["summary"],
        "output": str(args.output),
    }, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
