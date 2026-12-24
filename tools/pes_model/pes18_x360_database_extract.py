#!/usr/bin/env python3
"""Extract exact PES18 X360 player/team database entries from one STFS package.

This is research tooling only. It validates the outer STFS package and inner CPK
metadata, uses bounded random reads for CPK entries, and writes only exact known
player/team database tables. It does not alter Android production assets.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import zlib
from pathlib import Path, PurePosixPath
from typing import Any

try:
    from .stfs_cpk_audit import CONTENT_DLC, TITLE_ID, StfsPackage
    from .cpk_sparse_utf_inventory import (
        has_usable_cpk_directory,
        inventory_cpk_reader,
        is_player_database_path,
    )
    from .crilayla import CrilaylaError, extract_cpk_payload
except ImportError:
    from stfs_cpk_audit import CONTENT_DLC, TITLE_ID, StfsPackage
    from cpk_sparse_utf_inventory import (
        has_usable_cpk_directory,
        inventory_cpk_reader,
        is_player_database_path,
    )
    from crilayla import CrilaylaError, extract_cpk_payload

PRIMARY_DATABASE_NAMES = frozenset({
    "player.bin",
    "playerassignment.bin",
    "team.bin",
    "coach.bin",
    "competition.bin",
    "competitionentry.bin",
    "competitionregulation.bin",
    "stadium.bin",
    "tactics.bin",
    "tacticsformation.bin",
})
DEFAULT_MAX_ENTRY_BYTES = 64 * 1024 * 1024


class DatabaseExtractError(ValueError):
    """Invalid source package, CPK directory, or database entry metadata."""

def cri_crc32(data: bytes, seed: int = 0) -> int:
    """CRI CPK file CRC (CriCrc32): multiply-add hash with CRI finalization."""
    value = seed & 0xFFFFFFFF
    for byte in data:
        value = (value * 769 + byte) & 0xFFFFFFFF
    return (~(value if value != 0 else 1)) & 0xFFFFFFFF


def cri_cpk_file_crc32(data: bytes) -> int:
    """CRI CPK file CRC: seed the multiply-add hash with stored FileSize."""
    return cri_crc32(data, len(data))



def decode_wesys_payload(data: bytes, *, max_output_size: int = DEFAULT_MAX_ENTRY_BYTES):
    """Decode the PES18 WESYS + zlib wrapper using its big-endian size fields.

    The outer CPK FileSize/ExtractSize describes this wrapper. WESYS adds a
    second 16-byte header and a zlib stream; its decoded size is independent
    from the CPK ExtractSize field.
    """
    if len(data) < 8 or data[3:8] != b"WESYS":
        return data, {"format": "raw", "is_wesys": False}
    if len(data) < 16:
        raise DatabaseExtractError("WESYS entry is shorter than its 16-byte header")

    compressed_size = int.from_bytes(data[8:12], "big")
    uncompressed_size = int.from_bytes(data[12:16], "big")
    if compressed_size != len(data) - 16:
        raise DatabaseExtractError(
            f"WESYS compressed-size mismatch: header={compressed_size}, actual={len(data) - 16}"
        )
    if uncompressed_size > max_output_size:
        raise DatabaseExtractError(
            f"WESYS output exceeds configured limit: size={uncompressed_size}, cap={max_output_size}"
        )
    if compressed_size == 0 and uncompressed_size == 0:
        return b"", {
            "format": "wesys",
            "is_wesys": True,
            "flags_hex": data[:3].hex(),
            "compressed_size": 0,
            "uncompressed_size": 0,
        }
    if compressed_size == 0 or uncompressed_size == 0:
        raise DatabaseExtractError("WESYS empty-size fields are inconsistent")

    compressed = data[16:]
    try:
        decoder = zlib.decompressobj()
        decoded = decoder.decompress(compressed, uncompressed_size + 1)
        if decoder.unconsumed_tail or len(decoded) > uncompressed_size:
            raise DatabaseExtractError("WESYS zlib output exceeds declared uncompressed size")
        decoded += decoder.flush()
    except zlib.error as exc:
        raise DatabaseExtractError(f"WESYS zlib stream is invalid: {exc}") from exc
    if not decoder.eof or decoder.unused_data:
        raise DatabaseExtractError("WESYS zlib stream is truncated or has trailing data")
    if len(decoded) != uncompressed_size:
        raise DatabaseExtractError(
            f"WESYS output-size mismatch: header={uncompressed_size}, actual={len(decoded)}"
        )
    return decoded, {
        "format": "wesys_zlib",
        "is_wesys": True,
        "flags_hex": data[:3].hex(),
        "compressed_size": compressed_size,
        "uncompressed_size": uncompressed_size,
        "zlib_header_hex": compressed[:2].hex(),
    }


def cpk_crc_report_fields(diagnostics: dict[str, str]) -> dict[str, str]:
    """Map nested CRC diagnostics to stable flat extraction-report fields."""
    mapping = {
        "stored_crc32": "zlib_crc32_cpk_stored",
        "decoded_crc32": "zlib_crc32_cpk_decoded",
        "stored_cri_crc32": "cri_crc32_cpk_stored_seed0",
        "stored_cri_file_crc32": "cri_cpk_file_crc32_seed_file_size",
        "decoded_cri_crc32": "cri_crc32_cpk_decoded",
        "wesys_decoded_crc32": "zlib_crc32_wesys_decoded",
        "wesys_decoded_cri_crc32": "cri_crc32_wesys_decoded",
    }
    missing = [source for source in mapping.values() if source not in diagnostics]
    if missing:
        raise DatabaseExtractError(
            "CRC diagnostics are incomplete: " + ", ".join(missing)
        )
    return {target: diagnostics[source] for target, source in mapping.items()}


def cpk_crc_metadata(header_values: dict[str, Any]) -> dict[str, Any]:
    """Return JSON-safe CPK fields needed to diagnose file-CRC semantics."""
    names = (
        "ContentOffset", "ContentSize", "TocOffset", "TocSize",
        "EnableTocCrc", "EnableFileCrc", "CrcMode", "CrcTable",
    )
    result = {name: header_values.get(name) for name in names}
    table = result.get("CrcTable")
    if isinstance(table, (bytes, bytearray, memoryview)):
        raw = bytes(table)
        result["CrcTable"] = {
            "length": len(raw),
            "sha256": hashlib.sha256(raw).hexdigest(),
            "prefix_hex": raw[:64].hex(),
        }
    return result


def safe_database_relative_path(value: str) -> PurePosixPath:
    normalized = value.replace("\\", "/")
    path = PurePosixPath(normalized)
    raw_parts = normalized.split("/")
    if (
        not normalized
        or "\x00" in normalized
        or path.is_absolute()
        or any(part in ("", ".", "..") for part in raw_parts)
    ):
        raise DatabaseExtractError(f"unsafe database entry path: {value!r}")
    return path


def cpk_content_base(header_values: dict[str, Any], cpk_size: int) -> int:
    content_offset = header_values.get("ContentOffset")
    toc_offset = header_values.get("TocOffset")
    if not isinstance(content_offset, int) or not isinstance(toc_offset, int):
        raise DatabaseExtractError("CPK header is missing integer ContentOffset/TocOffset")
    if not (0 <= content_offset < cpk_size and 0 <= toc_offset < cpk_size):
        raise DatabaseExtractError("CPK ContentOffset/TocOffset is outside file bounds")
    return min(content_offset, toc_offset)


def select_pesdb_bin_entries(directory_entries: list[dict[str, Any]]):
    selected = []
    for row in directory_entries:
        path_text = str(row.get("path", ""))
        if not is_player_database_path(path_text):
            continue
        safe_path = safe_database_relative_path(path_text)
        normalized = safe_path.as_posix().casefold()
        if normalized.startswith("common/etc/pesdb/") and normalized.endswith(".bin"):
            selected.append((safe_path, row))
    return selected


def cpk_entry_offset_candidates(
    header_values: dict[str, Any], entry: dict[str, Any], cpk_size: int
) -> list[tuple[str, int, int, int]]:
    """Return bounded offset interpretations; select the CPK-defined content-relative offset."""
    content_offset = header_values.get("ContentOffset")
    toc_offset = header_values.get("TocOffset")
    relative_offset = entry.get("file_offset")
    stored_size = entry.get("file_size")
    extract_size = entry.get("extract_size")
    if not all(isinstance(value, int) for value in (
        content_offset, toc_offset, relative_offset, stored_size, extract_size
    )):
        raise DatabaseExtractError("CPK header/entry offsets and sizes must be integers")
    if not (0 <= content_offset < toc_offset <= cpk_size):
        raise DatabaseExtractError("CPK content/TOC bounds are invalid")
    if relative_offset < 0 or stored_size <= 0 or extract_size <= 0:
        raise DatabaseExtractError("CPK entry has negative offset or non-positive size")

    raw_candidates = (
        ("file_offset_absolute", relative_offset),
        ("content_offset_plus_file_offset", content_offset + relative_offset),
        ("file_offset_minus_content_offset", relative_offset - content_offset),
    )
    output = []
    seen = set()
    for basis, absolute in raw_candidates:
        if absolute in seen:
            continue
        seen.add(absolute)
        if absolute < content_offset or absolute + stored_size > toc_offset:
            continue
        output.append((basis, absolute, stored_size, extract_size))
    if not output:
        raise DatabaseExtractError("no CPK entry offset interpretation fits the content region")
    return output


def select_validated_cpk_candidate(
    candidates: list[dict[str, Any]], *, crc_enabled: bool
) -> dict[str, Any]:
    """Select only the spec-offset payload that passed decoding and enabled CPK CRC checks."""
    rejected_statuses = {"decode_rejected", "short_read", "wesys_decode_rejected"}
    matches = [
        candidate for candidate in candidates
        if candidate.get("basis") == "content_offset_plus_file_offset"
        and candidate.get("status") not in rejected_statuses
    ]
    if len(matches) != 1:
        raise DatabaseExtractError(
            "expected one decodable CPK spec-defined offset candidate, "
            f"found {len(matches)}"
        )

    selected = matches[0]
    if "_stored" not in selected or "_decoded" not in selected:
        raise DatabaseExtractError("selected CPK candidate has no validated payload bytes")
    if crc_enabled and selected.get("toc_crc_match") is not True:
        diagnostics = selected.get("crc_diagnostics", {})
        actual = selected.get("stored_cri_file_crc32")
        expected = selected.get("toc_crc")
        if expected is None:
            expected = diagnostics.get("toc_crc")
        raise DatabaseExtractError(
            "CPK stored payload CRI FileSize-seeded CRC mismatch: "
            f"TOC={expected!r}, computed={actual!r}"
        )
    return selected


def cpk_entry_absolute_range(
    header_values: dict[str, Any], entry: dict[str, Any], cpk_size: int
) -> tuple[int, int, int]:
    base = cpk_content_base(header_values, cpk_size)
    relative_offset = entry.get("file_offset")
    stored_size = entry.get("file_size")
    extract_size = entry.get("extract_size")
    if not all(isinstance(value, int) for value in (relative_offset, stored_size, extract_size)):
        raise DatabaseExtractError("CPK entry has missing/non-integer offset or size metadata")
    if relative_offset < 0 or stored_size <= 0 or extract_size <= 0:
        raise DatabaseExtractError("CPK entry has negative offset or non-positive size")
    absolute_offset = base + relative_offset
    if absolute_offset < base or absolute_offset + stored_size > cpk_size:
        raise DatabaseExtractError("CPK entry stored range exceeds inner CPK bounds")
    return absolute_offset, stored_size, extract_size


def _extract_from_verified_package(
    stfs_path: Path,
    output_dir: Path,
    *,
    max_entry_bytes: int,
) -> dict[str, Any]:
    if max_entry_bytes <= 0:
        raise DatabaseExtractError("max_entry_bytes must be positive")

    with StfsPackage(stfs_path) as package:
        if package.title_id != TITLE_ID:
            raise DatabaseExtractError(f"wrong PES18 title ID: 0x{package.title_id:08X}")
        if package.content_type != CONTENT_DLC or package.layout != "persistent":
            raise DatabaseExtractError("source is not a validated PES18 persistent DLC STFS package")

        inner_files = [entry for entry in package.entries if not bool(entry.get("directory"))]
        if len(inner_files) != 1:
            raise DatabaseExtractError(f"expected exactly one inner CPK, found {len(inner_files)}")
        inner = inner_files[0]
        inner_name = str(inner.get("name", ""))
        inner_size = int(inner.get("size", 0))
        if not inner_name.lower().endswith(".cpk") or inner_size < 16:
            raise DatabaseExtractError("STFS inner file is not a valid-sized CPK candidate")
        prefix = package.read_entry_range(inner, 0, min(5, inner_size))
        if len(prefix) != 5 or prefix[:4] != b"CPK " or prefix[4] not in (0, 0xFF):
            raise DatabaseExtractError(f"invalid inner CPK signature: {prefix.hex()}")

        # Hash the entire inner CPK first so every STFS block is validated,
        # not merely the blocks later touched by TOC/database reads.
        inner_integrity = package.hash_entry(inner)
        cpk_report = inventory_cpk_reader(
            lambda offset, length: package.read_entry_range(inner, offset, length),
            inner_size,
            inner_name,
        )
        if not has_usable_cpk_directory(cpk_report):
            raise DatabaseExtractError("inner CPK directory TOC is not schema-validated")

        header_values = cpk_report.get("header_values")
        if not isinstance(header_values, dict):
            raise DatabaseExtractError("inner CPK report has no validated CpkHeader values")
        content_base = cpk_content_base(header_values, inner_size)
        entries = select_pesdb_bin_entries(cpk_report.get("directory_entries", []))

        path_counts: dict[str, int] = {}
        for safe_path, _row in entries:
            key = safe_path.as_posix().casefold()
            path_counts[key] = path_counts.get(key, 0) + 1

        output_dir.mkdir(parents=True, exist_ok=True)
        results = []
        for safe_path, row in entries:
            path_text = safe_path.as_posix()
            result: dict[str, Any] = {
                "path": path_text,
                "file_size": row.get("file_size"),
                "extract_size": row.get("extract_size"),
                "file_offset": row.get("file_offset"),
                "toc_crc": row.get("crc"),
            }
            if path_counts[path_text.casefold()] != 1:
                result.update({"status": "rejected_duplicate_path", "error": "duplicate exact path in TOC"})
                results.append(result)
                continue
            try:
                stored_size_value = row.get("file_size")
                extract_size_value = row.get("extract_size")
                if stored_size_value == 0 and extract_size_value == 0:
                    result.update({"status": "empty_placeholder", "stored_size": 0, "extract_size": 0})
                    results.append(result)
                    continue
                candidate_ranges = cpk_entry_offset_candidates(
                    header_values, row, inner_size
                )
                _basis, _offset, stored_size, extract_size = candidate_ranges[0]
                if stored_size > max_entry_bytes or extract_size > max_entry_bytes:
                    result.update({
                        "status": "skipped_entry_size_limit",
                        "stored_size": stored_size,
                        "extract_size": extract_size,
                        "limit_bytes": max_entry_bytes,
                    })
                    results.append(result)
                    continue

                crc_enabled = bool(header_values.get("EnableFileCrc"))
                toc_crc = row.get("crc")
                if crc_enabled and not isinstance(toc_crc, int):
                    raise DatabaseExtractError("CPK enables file CRC but TOC row has no integer CRC")
                checked_candidates = []
                for basis, absolute_offset, stored_size, extract_size in candidate_ranges:
                    stored = package.read_entry_range(inner, absolute_offset, stored_size)
                    if len(stored) != stored_size:
                        checked_candidates.append({
                            "basis": basis, "absolute_offset": absolute_offset,
                            "status": "short_read",
                        })
                        continue
                    try:
                        decoded, compression = extract_cpk_payload(
                            stored,
                            stored_size=stored_size,
                            extract_size=extract_size,
                            max_output_size=max_entry_bytes,
                        )
                    except (CrilaylaError, ValueError) as decode_error:
                        checked_candidates.append({
                            "basis": basis, "absolute_offset": absolute_offset,
                            "status": "decode_rejected", "error": str(decode_error),
                        })
                        continue
                    try:
                        wesys_decoded, wesys_metadata = decode_wesys_payload(
                            decoded, max_output_size=max_entry_bytes
                        )
                    except DatabaseExtractError as wesys_error:
                        checked_candidates.append({
                            "basis": basis,
                            "absolute_offset": absolute_offset,
                            "status": "wesys_decode_rejected",
                            "error": str(wesys_error),
                        })
                        continue
                    stored_crc = zlib.crc32(stored) & 0xFFFFFFFF
                    stored_cri_crc = cri_crc32(stored)
                    stored_cri_file_crc = cri_cpk_file_crc32(stored)
                    cpk_decoded_crc = zlib.crc32(decoded) & 0xFFFFFFFF
                    cpk_decoded_cri_crc = cri_crc32(decoded)
                    wesys_decoded_crc = zlib.crc32(wesys_decoded) & 0xFFFFFFFF
                    wesys_decoded_cri_crc = cri_crc32(wesys_decoded)
                    wesys_stream = decoded[16:] if wesys_metadata.get("is_wesys") else b""
                    wesys_stream_crc = zlib.crc32(wesys_stream) & 0xFFFFFFFF
                    wesys_stream_cri_crc = cri_crc32(wesys_stream)
                    # Keep the gate on the CPK-stored payload. Other variants
                    # are diagnostic until the actual CPK CRC mode is proven.
                    crc_match = stored_cri_file_crc == int(toc_crc) if isinstance(toc_crc, int) else None
                    crc_diagnostics = {
                        "zlib_crc32_cpk_stored": f"{stored_crc:08X}",
                        "cri_crc32_cpk_stored_seed0": f"{stored_cri_crc:08X}",
                        "cri_cpk_file_crc32_seed_file_size": f"{stored_cri_file_crc:08X}",
                        "zlib_crc32_cpk_decoded": f"{cpk_decoded_crc:08X}",
                        "cri_crc32_cpk_decoded": f"{cpk_decoded_cri_crc:08X}",
                        "zlib_crc32_wesys_decoded": f"{wesys_decoded_crc:08X}",
                        "cri_crc32_wesys_decoded": f"{wesys_decoded_cri_crc:08X}",
                        "zlib_crc32_wesys_stream": f"{wesys_stream_crc:08X}",
                        "cri_crc32_wesys_stream": f"{wesys_stream_cri_crc:08X}",
                    }
                    crc_diagnostics["toc_crc_matches"] = [
                        name for name, value in crc_diagnostics.items()
                        if name != "toc_crc_matches" and value == f"{int(toc_crc):08X}"
                    ] if isinstance(toc_crc, int) else []
                    checked_candidates.append({
                        "basis": basis,
                        "absolute_offset": absolute_offset,
                        "compression": compression,
                        "wesys": wesys_metadata,
                        "stored_size": stored_size,
                        "extract_size": extract_size,
                        "stored_sha256": hashlib.sha256(stored).hexdigest(),
                        "cpk_decoded_sha256": hashlib.sha256(decoded).hexdigest(),
                        "wesys_decoded_sha256": hashlib.sha256(wesys_decoded).hexdigest(),
                        "crc_diagnostics": crc_diagnostics,
                        "cri_crc_input": "stored_packed_payload_seeded_by_FileSize",
                        "stored_cri_file_crc32": f"{stored_cri_file_crc:08X}",
                        "toc_crc": f"{int(toc_crc):08X}" if isinstance(toc_crc, int) else None,
                        "toc_crc_match": crc_match,
                        "stored_prefix_hex": stored[:32].hex(),
                        "_stored": stored,
                        "_decoded": wesys_decoded,
                    })

                # Only the CPK-defined ContentOffset + FileOffset range is eligible.
                # When file CRC is enabled, its FileSize-seeded CRI checksum must match
                # the TOC before bytes can be written or called validated.
                try:
                    selected = select_validated_cpk_candidate(
                        checked_candidates, crc_enabled=crc_enabled
                    )
                except DatabaseExtractError as selection_error:
                    message = str(selection_error)
                    result.update({
                        "status": (
                            "rejected_cpk_crc_mismatch"
                            if message.startswith("CPK stored payload CRI FileSize-seeded CRC mismatch")
                            else "rejected_cpk_spec_offset_unavailable"
                        ),
                        "candidate_checks": [
                            {key:value for key,value in candidate.items() if not key.startswith("_")}
                            for candidate in checked_candidates
                        ],
                        "error": message,
                    })
                    results.append(result)
                    continue

                stored = selected["_stored"]
                decoded = selected["_decoded"]
                absolute_offset = selected["absolute_offset"]
                compression = selected["compression"]
                wesys_metadata = selected.get("wesys", {"format": "raw", "is_wesys": False})
                destination = output_dir / safe_path
                destination.parent.mkdir(parents=True, exist_ok=True)
                destination.write_bytes(decoded)
                result.update({
                    "status": "extracted_validated",
                    "offset_basis": selected["basis"],
                    "compression": compression,
                    "wesys": wesys_metadata,
                    "absolute_offset": absolute_offset,
                    "stored_size": stored_size,
                    "extract_size": extract_size,
                    "stored_sha256": hashlib.sha256(stored).hexdigest(),
                    "sha256": hashlib.sha256(decoded).hexdigest(),
                    **cpk_crc_report_fields(selected["crc_diagnostics"]),
                    "crc_diagnostics": selected["crc_diagnostics"],
                    "cri_crc_input": selected.get("cri_crc_input", "stored_packed_payload"),
                    "stored_cri_file_crc32": selected.get("stored_cri_file_crc32"),
                    "toc_crc_match": selected.get("toc_crc_match"),
                    "offset_validation": "CPK_ContentOffset_plus_FileOffset",
                    "crc_validation": (
                        "CRI_CPK_file_crc_seeded_by_stored_FileSize"
                        if crc_enabled else "file_crc_disabled"
                    ),
                    "candidate_checks": [
                        {key:value for key,value in candidate.items() if not key.startswith("_")}
                        for candidate in checked_candidates
                    ],
                    "output": str(destination),
                })
            except (DatabaseExtractError, CrilaylaError, OSError, ValueError) as exc:
                result.update({"status": "rejected_entry", "error": str(exc)})
            results.append(result)

        extracted_names = {
            PurePosixPath(row["path"]).name.casefold()
            for row in results if row.get("status") == "extracted_validated"
        }
        stfs_sha256 = hashlib.sha256()
        with stfs_path.open("rb") as source_stream:
            for chunk in iter(lambda: source_stream.read(8 * 1024 * 1024), b""):
                stfs_sha256.update(chunk)

        return {
            "status": "complete" if any(r.get("status") == "extracted_validated" for r in results) else "no_validated_database_payloads",
            "stfs_title_id": f"0x{package.title_id:08X}",
            "stfs_layout": package.layout,
            "stfs_display_name": package.display_name,
            "stfs_package_sha256": stfs_sha256.hexdigest(),
            "inner_cpk_name": inner_name,
            "inner_cpk_size": inner_size,
            "inner_cpk_integrity": inner_integrity,
            "cpk_content_base": content_base,
            "cpk_crc_metadata": cpk_crc_metadata(header_values),
            "toc_directory_entry_count": cpk_report.get("directory_entry_count"),
            "database_candidate_count": len(entries),
            "missing_primary_names": sorted(PRIMARY_DATABASE_NAMES - extracted_names),
            "entries": results,
            "entry_status_counts": {
                status: sum(1 for row in results if row.get("status") == status)
                for status in sorted({row.get("status", "unknown") for row in results})
            },
            "rejection_samples": [
                {
                    "path": row.get("path"),
                    "status": row.get("status"),
                    "error": row.get("error"),
                    "candidate_checks": row.get("candidate_checks"),
                }
                for row in results
                if row.get("status") not in ("extracted_validated", "empty_placeholder")
            ][:8],
            "limitations": [
                "Only exact known player/team database table basenames are extracted.",
                "Compressed entries are accepted only with an exact CRILAYLA signature and matching output size.",
                "TOC CRC variants are reported diagnostically; CrcMode=0 semantics are unresolved and no CRC variant is treated as validated.",
                "The resulting files remain research evidence and are not copied into Android production assets.",
            ],
        }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--stfs-package", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--max-entry-mb", type=int, default=64)
    args = parser.parse_args()
    try:
        report = _extract_from_verified_package(
            args.stfs_package,
            args.output,
            max_entry_bytes=args.max_entry_mb * 1024 * 1024,
        )
    except (OSError, DatabaseExtractError, ValueError) as exc:
        report = {"status": "rejected", "error": str(exc), "source": args.stfs_package.name}
        args.output.mkdir(parents=True, exist_ok=True)
    report_path = args.output / "pes18-x360-database-extraction.json"
    report_path.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({
        "status": report.get("status"),
        "inner_cpk": report.get("inner_cpk_name"),
        "database_candidates": report.get("database_candidate_count"),
        "extracted": sum(row.get("status") == "extracted_validated" for row in report.get("entries", [])),
        "missing_primary_names": report.get("missing_primary_names"),
        "entry_status_counts": report.get("entry_status_counts"),
        "rejection_samples": report.get("rejection_samples"),
        "error": report.get("error"),
    }, ensure_ascii=False))
    return 0 if report.get("status") in ("complete", "no_validated_database_payloads") else 2


if __name__ == "__main__":
    raise SystemExit(main())
