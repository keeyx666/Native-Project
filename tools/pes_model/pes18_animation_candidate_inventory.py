#!/usr/bin/env python3
"""Inventory bounded PES18 CPK .bin payloads without guessing animation semantics.

Read-only forensic inventory: validates CPK directory/entry ranges, records source
and payload hashes plus wrapper/header evidence, and never labels a .bin as an
animation merely because of its extension.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import re
from pathlib import Path, PurePosixPath
from typing import Any

try:
    from .cpk_sparse_utf_inventory import inventory_cpk_reader
    from .crilayla import CrilaylaError, extract_cpk_payload
    from .pes18_x360_database_extract import (
        DatabaseExtractError,
        cpk_entry_absolute_range,
        cri_cpk_file_crc32,
        decode_wesys_payload,
    )
except ImportError:
    from cpk_sparse_utf_inventory import inventory_cpk_reader
    from crilayla import CrilaylaError, extract_cpk_payload
    from pes18_x360_database_extract import (
        DatabaseExtractError,
        cpk_entry_absolute_range,
        cri_cpk_file_crc32,
        decode_wesys_payload,
    )

FORMAT = "keeyx-pes18-binary-payload-inventory-v1"
HEADER_SAMPLE_BYTES = 128
STRING_SCAN_BYTES = 128 * 1024
MAX_STRINGS = 24
DEFAULT_MAX_ENTRY_BYTES = 64 * 1024 * 1024
DEFAULT_MAX_TOTAL_BYTES = 2048 * 1024 * 1024
KNOWN_HEADER_TOKENS = (
    b"@UTF", b"WESYS", b"SKL", b"MODEL", b"MOT", b"ANIM",
    b"FCL", b"BIND", b"CRID", b"CPK ", b"TOC ",
)


class AnimationInventoryError(ValueError):
    """Invalid CPK source, directory metadata, or scan limits."""


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(8 * 1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def _printable_ascii(data: bytes) -> list[str]:
    values, seen = [], set()
    for match in re.finditer(rb"[\x20-\x7e]{4,}", data[:STRING_SCAN_BYTES]):
        value = match.group(0).decode("ascii", "replace").strip()
        if value and value not in seen:
            seen.add(value)
            values.append(value[:160])
        if len(values) >= MAX_STRINGS:
            break
    return values


def _printable_utf16le(data: bytes) -> list[str]:
    values, seen = [], set()
    sample = data[:STRING_SCAN_BYTES]
    for start in (0, 1):
        usable = sample[start:]
        usable = usable[:len(usable) - (len(usable) % 2)]
        text = usable.decode("utf-16le", "ignore")
        for match in re.finditer(r"[\x20-\x7e]{4,}", text):
            value = match.group(0).strip()
            if value and value not in seen:
                seen.add(value)
                values.append(value[:160])
            if len(values) >= MAX_STRINGS:
                return values
    return values


def probe_header(data: bytes) -> dict[str, Any]:
    """Return bounded clues; token matches are not format identification."""
    prefix = data[:HEADER_SAMPLE_BYTES]
    return {
        "payload_bytes": len(data),
        "prefix_hex": prefix.hex(),
        "first_4_ascii": prefix[:4].decode("ascii", "backslashreplace"),
        "first_8_hex": prefix[:8].hex(),
        "known_token_hits_in_first_128_bytes": [
            token.decode("ascii") for token in KNOWN_HEADER_TOKENS if token in prefix
        ],
        "printable_ascii_strings": _printable_ascii(data),
        "printable_utf16le_strings": _printable_utf16le(data),
    }


def probe_wesys_wrapper(data: bytes) -> dict[str, Any] | None:
    """Capture WESYS fields even when its inner compression mode is unresolved."""
    if len(data) < 8 or data[3:8] != b"WESYS":
        return None
    if len(data) < 16:
        return {
            "status": "truncated_header",
            "wrapper_bytes": len(data),
            "wrapper_prefix_hex": data.hex(),
        }
    compressed_size = int.from_bytes(data[8:12], "big")
    uncompressed_size = int.from_bytes(data[12:16], "big")
    payload = data[16:]
    zlib_header = payload[:2]
    zlib_header_valid = False
    if len(zlib_header) == 2:
        cmf, flg = zlib_header
        zlib_header_valid = (
            (cmf & 0x0F) == 8
            and (cmf >> 4) <= 7
            and ((cmf << 8) | flg) % 31 == 0
        )
    return {
        "status": "header_observed",
        "flags_hex": data[:3].hex(),
        "declared_compressed_bytes": compressed_size,
        "declared_uncompressed_bytes": uncompressed_size,
        "actual_inner_payload_bytes": len(payload),
        "compressed_length_matches_payload": compressed_size == len(payload),
        "declared_sizes_equal": compressed_size == uncompressed_size,
        "zlib_header_hex": zlib_header.hex(),
        "zlib_header_looks_valid": zlib_header_valid,
        "inner_payload_probe": probe_header(payload),
    }


def inspect_payload(
    stored: bytes, extract_size: int, max_entry_bytes: int, *,
    toc_crc: int | None = None, crc_enabled: bool = False,
) -> dict[str, Any]:
    """Decode only supported outer wrappers; keep failures visible per entry."""
    row: dict[str, Any] = {
        "classification": "unclassified_bin_payload",
        "stored_bytes": len(stored),
        "stored_sha256": sha256_bytes(stored),
        "stored_prefix_hex": stored[:HEADER_SAMPLE_BYTES].hex(),
    }
    row["cpk_crc"] = {"enabled": crc_enabled}
    if crc_enabled:
        if not isinstance(toc_crc, int):
            row["cpk_crc"].update({"status": "missing_toc_crc"})
            row["status"] = "cpk_crc_rejected"
            return row
        computed_crc = cri_cpk_file_crc32(stored)
        row["cpk_crc"].update({
            "status": "matched" if computed_crc == toc_crc else "mismatch",
            "toc_crc": f"{toc_crc:08X}",
            "computed_file_size_seeded_crc": f"{computed_crc:08X}",
        })
        if computed_crc != toc_crc:
            row["status"] = "cpk_crc_rejected"
            return row
    else:
        row["cpk_crc"]["status"] = "disabled_not_required"
    try:
        cpk_decoded, cpk_codec = extract_cpk_payload(
            stored,
            stored_size=len(stored),
            extract_size=extract_size,
            max_output_size=max_entry_bytes,
        )
        row["cpk_decode"] = {"status": "decoded", "codec": cpk_codec}
        row["cpk_payload_bytes"] = len(cpk_decoded)
        row["cpk_payload_sha256"] = sha256_bytes(cpk_decoded)
    except (CrilaylaError, ValueError) as exc:
        row.update({
            "cpk_decode": {"status": "rejected", "error": str(exc)[:500]},
            "status": "cpk_decode_rejected",
        })
        return row

    wesys_probe = probe_wesys_wrapper(cpk_decoded)
    if wesys_probe is not None:
        row["wesys_wrapper_probe"] = wesys_probe
    try:
        decoded, wesys = decode_wesys_payload(
            cpk_decoded, max_output_size=max_entry_bytes
        )
    except (DatabaseExtractError, ValueError) as exc:
        row.update({
            "wesys_decode": {"status": "rejected", "error": str(exc)[:500]},
            "status": "wesys_decode_rejected",
        })
        return row

    row["wesys_decode"] = {
        "status": "decoded" if wesys.get("is_wesys") else "not_wrapped",
        **wesys,
    }
    row["decoded_bytes"] = len(decoded)
    row["decoded_sha256"] = sha256_bytes(decoded)
    row["header_probe"] = probe_header(decoded)
    row["status"] = "decoded_for_header_inventory"
    return row


def _range_reader(path: Path):
    stream = path.open("rb")

    def read_at(offset: int, length: int) -> bytes:
        if offset < 0 or length < 0:
            raise AnimationInventoryError("negative CPK read range")
        stream.seek(offset)
        data = stream.read(length)
        if len(data) != length:
            raise AnimationInventoryError(
                f"short CPK read at {offset}: expected {length}, got {len(data)}"
            )
        return data

    return stream, read_at


def _normalized_path(value: Any) -> str:
    return str(value or "").replace("\\", "/")


def _sample_skipped_entry(
    result: dict[str, Any], header: dict[str, Any], entry: dict[str, Any],
    cpk_size: int, read_at,
) -> None:
    """Retain range and wrapper-signature evidence even when a payload is skipped."""
    absolute, stored_size, _extract_size = cpk_entry_absolute_range(
        header, entry, cpk_size
    )
    prefix = read_at(absolute, min(stored_size, HEADER_SAMPLE_BYTES))
    result["cpk_absolute_offset"] = absolute
    result["stored_prefix_hex"] = prefix.hex()
    result["stored_signature_hits"] = [
        token.decode("ascii") for token in KNOWN_HEADER_TOKENS if token in prefix
    ]


def build_inventory(
    cpk_path: Path,
    output_path: Path,
    *,
    max_entry_bytes: int = DEFAULT_MAX_ENTRY_BYTES,
    max_total_bytes: int = DEFAULT_MAX_TOTAL_BYTES,
) -> dict[str, Any]:
    if not cpk_path.is_file():
        raise FileNotFoundError(cpk_path)
    if max_entry_bytes <= 0 or max_total_bytes <= 0:
        raise AnimationInventoryError("scan byte limits must be positive")

    cpk_size = cpk_path.stat().st_size
    source_sha256 = sha256_file(cpk_path)
    stream, read_at = _range_reader(cpk_path)
    try:
        directory = inventory_cpk_reader(read_at, cpk_size, cpk_path.name)
        header = directory.get("header_values")
        entries = directory.get("directory_entries")
        if not isinstance(header, dict) or not isinstance(entries, list) or not entries:
            raise AnimationInventoryError("CPK directory did not produce a usable TOC")

        candidates = [
            (_normalized_path(entry.get("path")), entry)
            for entry in entries
            if PurePosixPath(_normalized_path(entry.get("path"))).suffix.casefold() == ".bin"
        ]
        seen_paths: dict[str, int] = {}
        for path_text, _entry in candidates:
            key = path_text.casefold()
            seen_paths[key] = seen_paths.get(key, 0) + 1

        results: list[dict[str, Any]] = []
        processed_stored_bytes = 0
        processed_count = 0
        status_counts: dict[str, int] = {}

        for path_text, entry in candidates:
            stored_size = entry.get("file_size")
            extract_size = entry.get("extract_size")
            result: dict[str, Any] = {
                "path": path_text,
                "entry_id": entry.get("id"),
                "file_size_stored": stored_size,
                "extract_size_cpk": extract_size,
                "file_offset_relative": entry.get("file_offset"),
                "toc_crc": entry.get("crc"),
                "classification": "unclassified_bin_payload",
            }

            if seen_paths[path_text.casefold()] != 1:
                result["status"] = "duplicate_path_not_decoded"
            elif not all(isinstance(v, int) for v in (stored_size, extract_size)):
                result["status"] = "invalid_toc_sizes"
            elif stored_size == 0 and extract_size == 0:
                result["status"] = "empty_placeholder"
            elif stored_size <= 0 or extract_size <= 0:
                result["status"] = "invalid_toc_sizes"
            elif stored_size > max_entry_bytes or extract_size > max_entry_bytes:
                result.update({
                    "status": "skipped_entry_size_limit",
                    "limit_bytes_per_entry": max_entry_bytes,
                })
            elif processed_stored_bytes + stored_size > max_total_bytes:
                result.update({
                    "status": "skipped_total_budget",
                    "remaining_budget_bytes": max(0, max_total_bytes - processed_stored_bytes),
                })
            else:
                try:
                    absolute, checked_stored, checked_extract = cpk_entry_absolute_range(
                        header, entry, cpk_size
                    )
                    if checked_stored != stored_size or checked_extract != extract_size:
                        raise AnimationInventoryError(
                            "CPK range validator disagrees with TOC metadata"
                        )
                    stored = read_at(absolute, stored_size)
                    result["cpk_absolute_offset"] = absolute
                    result.update(inspect_payload(
                        stored, extract_size, max_entry_bytes,
                        toc_crc=entry.get("crc"),
                        crc_enabled=bool(header.get("EnableFileCrc")),
                    ))
                    processed_stored_bytes += stored_size
                    processed_count += 1
                except Exception as exc:
                    result.update({
                        "status": "entry_read_or_validation_error",
                        "error": str(exc)[:500],
                    })

            if result.get("status") in (
                "skipped_entry_size_limit", "skipped_total_budget"
            ):
                try:
                    _sample_skipped_entry(result, header, entry, cpk_size, read_at)
                except Exception as exc:
                    result["sample_error"] = str(exc)[:300]

            status = str(result.get("status", "unknown"))
            status_counts[status] = status_counts.get(status, 0) + 1
            results.append(result)
    finally:
        stream.close()

    report = {
        "format": FORMAT,
        "source": {
            "file": cpk_path.name,
            "size_bytes": cpk_size,
            "sha256": source_sha256,
            "cpk_header_values": {
                key: header.get(key)
                for key in (
                    "ContentOffset", "ContentSize", "TocOffset", "TocSize",
                    "Files", "EnableFileCrc", "EnableTocCrc", "CrcMode",
                )
            },
        },
        "directory": {
            "entry_count": len(entries),
            "bin_candidate_count": len(candidates),
            "directory_packets": directory.get("packets", []),
            "extension_counts": directory.get("extension_counts", {}),
        },
        "limits": {
            "max_single_stored_or_extract_bytes": max_entry_bytes,
            "max_total_stored_bytes_processed": max_total_bytes,
            "header_sample_bytes": HEADER_SAMPLE_BYTES,
            "string_scan_bytes": STRING_SCAN_BYTES,
        },
        "processing": {
            "processed_entry_count": processed_count,
            "processed_stored_bytes": processed_stored_bytes,
            "status_counts": status_counts,
            "animation_claim": False,
            "interpretation": (
                "Every .bin entry remains unclassified. Wrapper decoding and header/string "
                "probes are discovery evidence only; they do not prove animation semantics."
            ),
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
    parser.add_argument("cpk", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--max-entry-mb", type=int, default=64)
    parser.add_argument("--max-total-mb", type=int, default=2048)
    args = parser.parse_args()
    report = build_inventory(
        args.cpk, args.output,
        max_entry_bytes=args.max_entry_mb * 1024 * 1024,
        max_total_bytes=args.max_total_mb * 1024 * 1024,
    )
    print(json.dumps({
        "source": report["source"]["file"],
        "source_sha256": report["source"]["sha256"],
        "bin_candidate_count": report["directory"]["bin_candidate_count"],
        "processed_entry_count": report["processing"]["processed_entry_count"],
        "processed_stored_bytes": report["processing"]["processed_stored_bytes"],
        "status_counts": report["processing"]["status_counts"],
        "output": str(args.output),
        "animation_claim": False,
    }, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
