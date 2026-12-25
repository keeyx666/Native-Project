#!/usr/bin/env python3
"""Metadata-only inventory of CPK archives nested inside a PES18 outer CPK.

The scanner validates outer TOC ranges, then reads only each child's CPK header
and referenced CRI UTF directory packets. It does not extract child payloads.
"""
from __future__ import annotations

import argparse
import hashlib
import json
from collections import Counter
from pathlib import PurePosixPath
from pathlib import Path
from typing import Any

try:
    from .cpk_sparse_utf_inventory import (
        CpkError,
        has_usable_cpk_directory,
        inventory_cpk_reader,
    )
    from .crilayla import CrilaylaError, extract_cpk_payload
    from .pes18_x360_database_extract import (
        DatabaseExtractError,
        cpk_entry_absolute_range,
    )
except ImportError:
    from cpk_sparse_utf_inventory import (
        CpkError,
        has_usable_cpk_directory,
        inventory_cpk_reader,
    )
    from crilayla import CrilaylaError, extract_cpk_payload
    from pes18_x360_database_extract import (
        DatabaseExtractError,
        cpk_entry_absolute_range,
    )

FORMAT = "keeyx-pes18-nested-cpk-directory-inventory-v1"
DEFAULT_MAX_SINGLE_CPK_BYTES = 128 * 1024 * 1024
DEFAULT_MAX_PACKET_READ_BYTES = 16 * 1024 * 1024
DEFAULT_MAX_TOTAL_DIRECTORY_READ_BYTES = 768 * 1024 * 1024
DEFAULT_MAX_CPK_COUNT = 5000
ANIMATION_EXTENSIONS = {".mot", ".anim", ".anm", ".motion"}


class NestedCpkInventoryError(ValueError):
    """Invalid outer CPK entry or an unsafe nested CPK inventory request."""


class NestedReadBudgetExceeded(NestedCpkInventoryError):
    """A nested CPK requests more metadata bytes than the configured budget."""


def safe_entry_path(value: Any) -> PurePosixPath:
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
        raise NestedCpkInventoryError(f"unsafe nested CPK path: {value!r}")
    return path


def _classify_extensions(counts: dict[str, int]) -> dict[str, int]:
    return {
        "bin": int(counts.get(".bin", 0)),
        "model": int(counts.get(".model", 0)),
        "skl": int(counts.get(".skl", 0)),
        "dds": int(counts.get(".dds", 0)),
        "mtl": int(counts.get(".mtl", 0)),
        "xml": int(counts.get(".xml", 0)),
        "nested_cpk": int(counts.get(".cpk", 0)),
        "animation_named": sum(int(counts.get(ext, 0)) for ext in ANIMATION_EXTENSIONS),
    }


def _directory_asset_candidates(report: dict[str, Any]) -> list[dict[str, Any]]:
    """Keep exact TOC ranges for model/skeleton/binary/animation follow-up candidates."""
    entries = report.get("directory_entries", [])
    selected_extensions = {
        ".model", ".fmdl", ".skl", ".bin",
        ".mot", ".anim", ".anm", ".motion",
    }
    candidates = []
    if not isinstance(entries, list):
        return candidates
    for row in entries:
        path = str(row.get("path", ""))
        extension = PurePosixPath(path).suffix.casefold()
        if extension not in selected_extensions:
            continue
        candidates.append({
            "path": path,
            "extension": extension,
            "file_size_stored": row.get("file_size"),
            "extract_size_cpk": row.get("extract_size"),
            "file_offset_relative": row.get("file_offset"),
            "entry_id": row.get("id"),
            "toc_crc": row.get("crc"),
        })
    return candidates


def _directory_path_candidates(report: dict[str, Any]) -> dict[str, list[str]]:
    entries = report.get("directory_entries", [])
    result = {"animation_named": [], "bin": [], "model": [], "skl": []}
    if not isinstance(entries, list):
        return result
    for row in entries:
        path = str(row.get("path", ""))
        suffix = PurePosixPath(path).suffix.casefold()
        if suffix in ANIMATION_EXTENSIONS:
            result["animation_named"].append(path)
        elif suffix == ".bin":
            result["bin"].append(path)
        elif suffix == ".model":
            result["model"].append(path)
        elif suffix == ".skl":
            result["skl"].append(path)
    return result


def _nested_reader_from_file(
    source,
    *,
    absolute_offset: int,
    nested_size: int,
    max_packet_read_bytes: int,
    remaining_total_budget: int,
) -> tuple[Any, dict[str, int]]:
    accounting = {"bytes_read": 0, "max_read_request": 0}

    def read_at(offset: int, length: int) -> bytes:
        if offset < 0 or length < 0 or offset + length > nested_size:
            raise CpkError(
                f"nested CPK read out of bounds: offset={offset}, length={length}, size={nested_size}"
            )
        if length > max_packet_read_bytes:
            raise NestedReadBudgetExceeded(
                f"nested metadata packet request {length} exceeds per-packet cap "
                f"{max_packet_read_bytes}"
            )
        if accounting["bytes_read"] + length > remaining_total_budget:
            raise NestedReadBudgetExceeded(
                "nested CPK metadata read would exceed remaining global byte budget"
            )
        source.seek(absolute_offset + offset)
        data = source.read(length)
        if len(data) != length:
            raise CpkError(
                f"short nested CPK read at {offset}: expected {length}, got {len(data)}"
            )
        accounting["bytes_read"] += length
        accounting["max_read_request"] = max(accounting["max_read_request"], length)
        return data

    return read_at, accounting


def _nested_reader_from_bytes(
    payload: bytes,
    *,
    max_packet_read_bytes: int,
    remaining_total_budget: int,
) -> tuple[Any, dict[str, int]]:
    accounting = {"bytes_read": 0, "max_read_request": 0}

    def read_at(offset: int, length: int) -> bytes:
        if offset < 0 or length < 0 or offset + length > len(payload):
            raise CpkError(
                f"nested CPK read out of bounds: offset={offset}, length={length}, size={len(payload)}"
            )
        if length > max_packet_read_bytes:
            raise NestedReadBudgetExceeded(
                f"nested metadata packet request {length} exceeds per-packet cap "
                f"{max_packet_read_bytes}"
            )
        if accounting["bytes_read"] + length > remaining_total_budget:
            raise NestedReadBudgetExceeded(
                "nested CPK metadata read would exceed remaining global byte budget"
            )
        data = payload[offset:offset + length]
        accounting["bytes_read"] += length
        accounting["max_read_request"] = max(accounting["max_read_request"], length)
        return data

    return read_at, accounting


def inventory_nested_cpk_entries(
    outer_cpk_path: Path,
    outer_inventory: dict[str, Any],
    output_path: Path,
    *,
    max_single_cpk_bytes: int = DEFAULT_MAX_SINGLE_CPK_BYTES,
    max_packet_read_bytes: int = DEFAULT_MAX_PACKET_READ_BYTES,
    max_total_directory_read_bytes: int = DEFAULT_MAX_TOTAL_DIRECTORY_READ_BYTES,
    max_cpk_count: int = DEFAULT_MAX_CPK_COUNT,
) -> dict[str, Any]:
    if not outer_cpk_path.is_file():
        raise FileNotFoundError(outer_cpk_path)
    if min(
        max_single_cpk_bytes,
        max_packet_read_bytes,
        max_total_directory_read_bytes,
        max_cpk_count,
    ) <= 0:
        raise NestedCpkInventoryError("all inventory limits must be positive")

    outer_size = outer_cpk_path.stat().st_size
    if outer_inventory.get("size_bytes") not in (None, outer_size):
        raise NestedCpkInventoryError("outer inventory/source size mismatch")
    outer_header = outer_inventory.get("header_values")
    outer_entries = outer_inventory.get("directory_entries")
    if not isinstance(outer_header, dict) or not isinstance(outer_entries, list):
        raise NestedCpkInventoryError("outer inventory is missing validated CPK header/TOC entries")

    candidates: list[tuple[PurePosixPath, dict[str, Any]]] = []
    path_counts: Counter[str] = Counter()
    for entry in outer_entries:
        path = safe_entry_path(entry.get("path"))
        if path.suffix.casefold() == ".cpk":
            candidates.append((path, entry))
            path_counts[path.as_posix().casefold()] += 1
    candidates.sort(key=lambda row: row[0].as_posix().casefold())

    if len(candidates) > max_cpk_count:
        selected = candidates[:max_cpk_count]
        unselected_count = len(candidates) - max_cpk_count
    else:
        selected = candidates
        unselected_count = 0

    results: list[dict[str, Any]] = []
    status_counts: Counter[str] = Counter()
    extension_totals: Counter[str] = Counter()
    nested_directory_entry_total = 0
    metadata_bytes_read = 0
    parsed_count = 0
    total_payload_bytes = 0

    with outer_cpk_path.open("rb") as source:
        for path, entry in selected:
            accounting = None
            row: dict[str, Any] = {
                "path": path.as_posix(),
                "entry_id": entry.get("id"),
                "stored_size_bytes": entry.get("file_size"),
                "extract_size_bytes": entry.get("extract_size"),
                "outer_file_offset_relative": entry.get("file_offset"),
                "toc_crc": entry.get("crc"),
            }

            if path_counts[path.as_posix().casefold()] != 1:
                row.update({"status": "duplicate_path_rejected"})
                results.append(row)
                status_counts[row["status"]] += 1
                continue

            stored_size = entry.get("file_size")
            extract_size = entry.get("extract_size")
            if not isinstance(stored_size, int) or not isinstance(extract_size, int):
                row.update({"status": "invalid_toc_sizes"})
                results.append(row)
                status_counts[row["status"]] += 1
                continue
            if stored_size <= 0 or extract_size <= 0:
                row.update({"status": "empty_or_invalid_entry"})
                results.append(row)
                status_counts[row["status"]] += 1
                continue
            if stored_size > max_single_cpk_bytes or extract_size > max_single_cpk_bytes:
                row.update({
                    "status": "skipped_single_cpk_size_limit",
                    "single_cpk_limit_bytes": max_single_cpk_bytes,
                })
                results.append(row)
                status_counts[row["status"]] += 1
                continue

            try:
                absolute, checked_stored, checked_extract = cpk_entry_absolute_range(
                    outer_header, entry, outer_size
                )
                if checked_stored != stored_size or checked_extract != extract_size:
                    raise NestedCpkInventoryError(
                        "outer CPK range validator disagrees with TOC sizes"
                    )
                row["outer_absolute_offset"] = absolute

                source.seek(absolute)
                prefix = source.read(min(16, stored_size))
                if len(prefix) != min(16, stored_size):
                    raise NestedCpkInventoryError("short read of nested CPK prefix")
                row["stored_prefix_hex"] = prefix.hex()

                decoded_buffer: bytes | None = None
                codec = "raw"
                if stored_size != extract_size:
                    source.seek(absolute)
                    stored = source.read(stored_size)
                    if len(stored) != stored_size:
                        raise NestedCpkInventoryError("short read of compressed nested CPK")
                    decoded_buffer, codec = extract_cpk_payload(
                        stored,
                        stored_size=stored_size,
                        extract_size=extract_size,
                        max_output_size=max_single_cpk_bytes,
                    )
                    row["stored_sha256"] = hashlib.sha256(stored).hexdigest()
                    total_payload_bytes += len(stored)
                else:
                    if prefix[:4] != b"CPK ":
                        row.update({
                            "status": "unsupported_nested_signature",
                            "signature_hex": prefix[:8].hex(),
                        })
                        results.append(row)
                        status_counts[row["status"]] += 1
                        continue

                nested_size = extract_size
                if decoded_buffer is not None:
                    nested_read_at, accounting = _nested_reader_from_bytes(
                        decoded_buffer,
                        max_packet_read_bytes=max_packet_read_bytes,
                        remaining_total_budget=(
                            max_total_directory_read_bytes - metadata_bytes_read
                        ),
                    )
                else:
                    nested_read_at, accounting = _nested_reader_from_file(
                        source,
                        absolute_offset=absolute,
                        nested_size=nested_size,
                        max_packet_read_bytes=max_packet_read_bytes,
                        remaining_total_budget=(
                            max_total_directory_read_bytes - metadata_bytes_read
                        ),
                    )

                # Refuse non-CPK members before asking the generic reader to parse them.
                if nested_read_at(0, 4) != b"CPK ":
                    row.update({"status": "unsupported_nested_signature"})
                    results.append(row)
                    status_counts[row["status"]] += 1
                    metadata_bytes_read += accounting["bytes_read"]
                    continue

                nested = inventory_cpk_reader(
                    nested_read_at, nested_size, f"{outer_cpk_path.name}!/{path.as_posix()}"
                )
                usable = has_usable_cpk_directory(nested)
                extensions = nested.get("extension_counts", {})
                if not isinstance(extensions, dict):
                    extensions = {}
                for extension, count in extensions.items():
                    extension_totals[str(extension)] += int(count or 0)

                row.update({
                    "status": "parsed" if usable else "partial",
                    "nested_cpk_size_bytes": nested_size,
                    "cpk_codec": codec,
                    "header": {
                        key: (nested.get("header_values") or {}).get(key)
                        for key in (
                            "CpkMode", "Files", "ContentOffset", "TocOffset",
                            "TocSize", "EnableFileCrc", "EnableTocCrc",
                        )
                    },
                    "directory_entry_count": nested.get("directory_entry_count", 0),
                    "extension_counts": extensions,
                    "candidate_counts": _classify_extensions(extensions),
                    "directory_table_validation": nested.get("directory_table_validation"),
                    "directory_packets": nested.get("packets", []),
                    "path_candidates": _directory_path_candidates(nested),
                    "asset_candidates": _directory_asset_candidates(nested),
                    "limitations": nested.get("limitations", []),
                    "metadata_bytes_read": accounting["bytes_read"],
                    "max_single_metadata_read": accounting["max_read_request"],
                })
                if usable:
                    parsed_count += 1
                    nested_directory_entry_total += int(nested.get("directory_entry_count", 0))
                metadata_bytes_read += accounting["bytes_read"]
            except (OSError, ValueError, RuntimeError) as exc:
                row.update({
                    "status": "failed",
                    "error": str(exc)[:700],
                })
                if accounting is not None:
                    metadata_bytes_read += accounting["bytes_read"]
            results.append(row)
            status_counts[row["status"]] += 1

    report = {
        "format": FORMAT,
        "source": {
            "file": outer_cpk_path.name,
            "size_bytes": outer_size,
            "sha256": outer_inventory.get("verified_source_sha256") or outer_inventory.get("sha256"),
            "sha256_verification": (
                "verified_by_workflow_source_pin"
                if outer_inventory.get("verified_source_sha256")
                else "not_present_in_outer_inventory"
            ),
            "nested_cpk_candidate_count": len(candidates),
        },
        "limits": {
            "max_single_cpk_bytes": max_single_cpk_bytes,
            "max_packet_read_bytes": max_packet_read_bytes,
            "max_total_directory_read_bytes": max_total_directory_read_bytes,
            "max_cpk_count": max_cpk_count,
        },
        "summary": {
            "selected_cpk_count": len(selected),
            "not_selected_due_to_count_limit": unselected_count,
            "parsed_cpk_count": parsed_count,
            "nested_directory_entry_total_for_parsed_cpk": nested_directory_entry_total,
            "metadata_bytes_read": metadata_bytes_read,
            "stored_payload_bytes_read_for_compressed_cpk": total_payload_bytes,
            "status_counts": dict(status_counts),
            "extension_totals": dict(sorted(extension_totals.items())),
            "animation_named_entry_total": sum(
                int(extension_totals.get(ext, 0)) for ext in ANIMATION_EXTENSIONS
            ),
            "animation_semantics_validated": False,
        },
        "entries": results,
    }
    output_path.parent.mkdir(parents=True, exist_ok=True)
    output_path.write_text(
        json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8"
    )
    return report


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("outer_cpk", type=Path)
    parser.add_argument("outer_inventory", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--max-single-cpk-mb", type=int, default=128)
    parser.add_argument("--max-packet-mb", type=int, default=16)
    parser.add_argument("--max-total-directory-read-mb", type=int, default=768)
    parser.add_argument("--max-cpk-count", type=int, default=DEFAULT_MAX_CPK_COUNT)
    args = parser.parse_args()

    outer_inventory = json.loads(args.outer_inventory.read_text(encoding="utf-8"))
    report = inventory_nested_cpk_entries(
        args.outer_cpk,
        outer_inventory,
        args.output,
        max_single_cpk_bytes=args.max_single_cpk_mb * 1024 * 1024,
        max_packet_read_bytes=args.max_packet_mb * 1024 * 1024,
        max_total_directory_read_bytes=(
            args.max_total_directory_read_mb * 1024 * 1024
        ),
        max_cpk_count=args.max_cpk_count,
    )
    print(json.dumps({
        "source": report["source"],
        "summary": report["summary"],
        "output": str(args.output),
    }, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
