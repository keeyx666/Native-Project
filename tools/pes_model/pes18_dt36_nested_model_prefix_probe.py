#!/usr/bin/env python3
"""Bounded WESYS/prefix signature census for MODEL files in dt36 child CPKs."""
from __future__ import annotations

import argparse
import json
import struct
from collections import Counter
from pathlib import Path, PurePosixPath
from typing import Any

try:
    from .crilayla import CrilaylaError, extract_cpk_payload
    from .pes18_x360_database_extract import (
        DatabaseExtractError,
        cpk_entry_absolute_range,
    )
except ImportError:
    from crilayla import CrilaylaError, extract_cpk_payload
    from pes18_x360_database_extract import (
        DatabaseExtractError,
        cpk_entry_absolute_range,
    )

FORMAT = "keeyx-pes18-dt36-nested-model-prefix-probe-v1"
DEFAULT_PREFIX_BYTES = 16 * 1024
DEFAULT_TOTAL_READ_BYTES = 128 * 1024 * 1024
DEFAULT_MAX_ENTRY_BYTES = 16 * 1024 * 1024
KNOWN_PREFIX_OFFSETS = (0, 4096, 8192)


class ModelPrefixProbeError(ValueError):
    """Invalid nested-model reference or unsafe probe limit."""


def safe_relative_path(value: Any) -> PurePosixPath:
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
        raise ModelPrefixProbeError(f"unsafe nested model path: {value!r}")
    return path


def _zlib_header_valid(data: bytes) -> bool:
    if len(data) < 2:
        return False
    cmf, flg = data[0], data[1]
    return (
        (cmf & 0x0F) == 8
        and (cmf >> 4) <= 7
        and ((cmf << 8) | flg) % 31 == 0
    )


def _wesys_candidates(prefix: bytes, payload_size: int) -> list[dict[str, Any]]:
    result = []
    cursor = 0
    while True:
        marker = prefix.find(b"WESYS", cursor)
        if marker < 0:
            break
        cursor = marker + 1
        wrapper_offset = marker - 3
        if wrapper_offset < 0 or wrapper_offset + 16 > len(prefix):
            continue
        compressed_size = struct.unpack_from(">I", prefix, wrapper_offset + 8)[0]
        uncompressed_size = struct.unpack_from(">I", prefix, wrapper_offset + 12)[0]
        expected_compressed_size = payload_size - wrapper_offset - 16
        zlib_header = prefix[wrapper_offset + 16:wrapper_offset + 18]
        result.append({
            "wrapper_offset": wrapper_offset,
            "known_prefix_offset": wrapper_offset if wrapper_offset in KNOWN_PREFIX_OFFSETS else None,
            "compressed_size_declared": compressed_size,
            "uncompressed_size_declared": uncompressed_size,
            "compressed_size_matches_file_tail": compressed_size == expected_compressed_size,
            "expected_compressed_size_from_file": expected_compressed_size,
            "zlib_header_hex": zlib_header.hex(),
            "zlib_header_looks_valid": _zlib_header_valid(zlib_header),
        })
    return result


def _scan_candidate(
    source,
    outer_size: int,
    parent: dict[str, Any],
    candidate: dict[str, Any],
    *,
    prefix_bytes: int,
    max_entry_bytes: int,
) -> tuple[dict[str, Any], int]:
    path = safe_relative_path(candidate.get("path"))
    row: dict[str, Any] = {
        "parent_cpk_path": parent.get("path"),
        "path": path.as_posix(),
        "entry_id": candidate.get("entry_id"),
        "file_size_stored": candidate.get("file_size_stored"),
        "extract_size_cpk": candidate.get("extract_size_cpk"),
        "file_offset_relative": candidate.get("file_offset_relative"),
        "toc_crc": candidate.get("toc_crc"),
    }
    stored_size = row["file_size_stored"]
    extract_size = row["extract_size_cpk"]
    nested_offset = parent.get("outer_absolute_offset")
    nested_size = parent.get("nested_cpk_size_bytes")
    child_header = parent.get("header")
    child_codec = parent.get("cpk_codec")

    try:
        row["parent_cpk_path"] = safe_relative_path(parent.get("path")).as_posix()
    except ModelPrefixProbeError as exc:
        row.update({"status": "unsafe_parent_cpk_path", "error": str(exc)[:300]})
        return row, 0
    if parent.get("status") != "parsed" or child_codec != "raw":
        row["status"] = "skipped_parent_cpk_not_raw_parsed"
        return row, 0
    if not isinstance(nested_offset, int) or not isinstance(nested_size, int):
        row["status"] = "invalid_parent_cpk_range"
        return row, 0
    if not isinstance(child_header, dict):
        row["status"] = "missing_child_cpk_header"
        return row, 0
    if not all(isinstance(value, int) for value in (stored_size, extract_size)):
        row["status"] = "invalid_model_sizes"
        return row, 0
    if stored_size <= 0 or extract_size <= 0:
        row["status"] = "empty_model_entry"
        return row, 0
    if stored_size > max_entry_bytes or extract_size > max_entry_bytes:
        row["status"] = "skipped_model_size_limit"
        return row, 0
    if bool(child_header.get("EnableFileCrc")):
        row["status"] = "skipped_crc_enabled_requires_full_entry_validation"
        return row, 0

    child_entry = {
        "path": path.as_posix(),
        "file_size": stored_size,
        "extract_size": extract_size,
        "file_offset": candidate.get("file_offset_relative"),
    }
    try:
        nested_asset_offset, checked_stored, checked_extract = cpk_entry_absolute_range(
            child_header, child_entry, nested_size
        )
    except (DatabaseExtractError, ValueError) as exc:
        row.update({"status": "invalid_child_asset_range", "error": str(exc)[:400]})
        return row, 0
    if checked_stored != stored_size or checked_extract != extract_size:
        row["status"] = "child_asset_range_size_mismatch"
        return row, 0
    absolute = nested_offset + nested_asset_offset
    if absolute < nested_offset or absolute + stored_size > nested_offset + nested_size:
        row["status"] = "child_asset_outside_nested_cpk"
        return row, 0
    if absolute + stored_size > outer_size:
        row["status"] = "child_asset_outside_outer_cpk"
        return row, 0
    row["outer_absolute_offset"] = absolute

    if stored_size == extract_size:
        read_length = min(stored_size, prefix_bytes)
        source.seek(absolute)
        prefix = source.read(read_length)
        if len(prefix) != read_length:
            row["status"] = "short_model_prefix_read"
            return row, len(prefix)
        payload_size = extract_size
        row["payload_codec"] = "raw"
        row["status"] = "prefix_probed"
        read_bytes = len(prefix)
    else:
        source.seek(absolute)
        stored = source.read(stored_size)
        if len(stored) != stored_size:
            row["status"] = "short_model_payload_read"
            return row, len(stored)
        try:
            decoded, codec = extract_cpk_payload(
                stored,
                stored_size=stored_size,
                extract_size=extract_size,
                max_output_size=max_entry_bytes,
            )
        except (CrilaylaError, ValueError) as exc:
            row.update({
                "status": "model_cpk_decode_rejected",
                "error": str(exc)[:400],
            })
            return row, len(stored)
        prefix = decoded[:prefix_bytes]
        payload_size = len(decoded)
        row["payload_codec"] = codec
        row["status"] = "prefix_probed"
        read_bytes = len(stored)

    row.update({
        "prefix_bytes_read": len(prefix),
        "prefix_hex_128": prefix[:128].hex(),
        "prefix_first_8_ascii": prefix[:8].decode("ascii", "backslashreplace"),
        "wesys_candidates": _wesys_candidates(prefix, payload_size),
    })
    offsets = [
        item["wrapper_offset"] for item in row["wesys_candidates"]
        if item["compressed_size_matches_file_tail"]
    ]
    row["validated_wesys_length_offsets"] = offsets
    row["known_prefix_offset_matches"] = [
        offset for offset in offsets if offset in KNOWN_PREFIX_OFFSETS
    ]
    return row, read_bytes


def probe_nested_model_prefixes(
    outer_cpk_path: Path,
    nested_inventory_path: Path,
    output_path: Path,
    *,
    prefix_bytes: int = DEFAULT_PREFIX_BYTES,
    max_total_read_bytes: int = DEFAULT_TOTAL_READ_BYTES,
    max_entry_bytes: int = DEFAULT_MAX_ENTRY_BYTES,
) -> dict[str, Any]:
    if not outer_cpk_path.is_file():
        raise FileNotFoundError(outer_cpk_path)
    if min(prefix_bytes, max_total_read_bytes, max_entry_bytes) <= 0:
        raise ModelPrefixProbeError("all probe limits must be positive")

    inventory = json.loads(nested_inventory_path.read_text(encoding="utf-8"))
    source_meta = inventory.get("source") or {}
    if source_meta.get("size_bytes") != outer_cpk_path.stat().st_size:
        raise ModelPrefixProbeError("outer CPK size differs from nested inventory source")
    parents = inventory.get("entries")
    if not isinstance(parents, list):
        raise ModelPrefixProbeError("nested inventory has no child CPK rows")

    model_candidates = [
        (parent, candidate)
        for parent in parents
        for candidate in parent.get("asset_candidates", [])
        if candidate.get("extension") == ".model"
    ]
    results: list[dict[str, Any]] = []
    status_counts: Counter[str] = Counter()
    wrapper_offset_counts: Counter[str] = Counter()
    known_prefix_counts: Counter[str] = Counter()
    bytes_read = 0
    budget_skipped = 0

    with outer_cpk_path.open("rb") as source:
        for parent, candidate in model_candidates:
            remaining = max_total_read_bytes - bytes_read
            if remaining <= 0:
                row = {
                    "parent_cpk_path": parent.get("path"),
                    "path": candidate.get("path"),
                    "status": "skipped_total_read_budget",
                }
                budget_skipped += 1
                results.append(row)
                status_counts[row["status"]] += 1
                continue
            stored_size = candidate.get("file_size_stored")
            extract_size = candidate.get("extract_size_cpk")
            if (
                isinstance(stored_size, int)
                and isinstance(extract_size, int)
                and stored_size != extract_size
                and stored_size > remaining
            ):
                row = {
                    "parent_cpk_path": parent.get("path"),
                    "path": candidate.get("path"),
                    "status": "skipped_total_read_budget",
                    "error": "compressed model requires reading its full stored entry",
                }
                budget_skipped += 1
                results.append(row)
                status_counts[row["status"]] += 1
                continue
            if parent.get("cpk_codec") == "raw":
                max_prefix_now = min(prefix_bytes, remaining)
            else:
                max_prefix_now = prefix_bytes
            row, used = _scan_candidate(
                source,
                outer_cpk_path.stat().st_size,
                parent,
                candidate,
                prefix_bytes=max_prefix_now,
                max_entry_bytes=max_entry_bytes,
            )
            bytes_read += used
            for item in row.get("wesys_candidates", []):
                offset = int(item["wrapper_offset"])
                wrapper_offset_counts[str(offset)] += 1
            for offset in row.get("known_prefix_offset_matches", []):
                known_prefix_counts[str(offset)] += 1
            results.append(row)
            status_counts[row["status"]] += 1

    report = {
        "format": FORMAT,
        "source": {
            "file": outer_cpk_path.name,
            "size_bytes": outer_cpk_path.stat().st_size,
            "sha256": source_meta.get("sha256"),
            "sha256_verification": source_meta.get("sha256_verification"),
            "nested_cpk_candidate_count": source_meta.get("nested_cpk_candidate_count"),
        },
        "limits": {
            "prefix_bytes_per_model": prefix_bytes,
            "max_total_source_bytes_read": max_total_read_bytes,
            "max_entry_bytes_for_optional_cpk_decode": max_entry_bytes,
        },
        "summary": {
            "model_candidate_count": len(model_candidates),
            "prefix_probed_count": status_counts.get("prefix_probed", 0),
            "failed_or_skipped_count": len(model_candidates) - status_counts.get("prefix_probed", 0),
            "source_bytes_read": bytes_read,
            "status_counts": dict(status_counts),
            "wesys_wrapper_offset_occurrences": dict(wrapper_offset_counts),
            "known_prefix_offset_matches": dict(known_prefix_counts),
            "animation_semantics_validated": False,
        },
        "models": results,
    }
    output_path.parent.mkdir(parents=True, exist_ok=True)
    output_path.write_text(
        json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8"
    )
    return report


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("outer_cpk", type=Path)
    parser.add_argument("nested_inventory", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--prefix-kb", type=int, default=16)
    parser.add_argument("--max-total-read-mb", type=int, default=128)
    parser.add_argument("--max-entry-mb", type=int, default=16)
    args = parser.parse_args()

    report = probe_nested_model_prefixes(
        args.outer_cpk,
        args.nested_inventory,
        args.output,
        prefix_bytes=args.prefix_kb * 1024,
        max_total_read_bytes=args.max_total_read_mb * 1024 * 1024,
        max_entry_bytes=args.max_entry_mb * 1024 * 1024,
    )
    print(json.dumps({
        "source": report["source"],
        "summary": report["summary"],
        "output": str(args.output),
    }, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
