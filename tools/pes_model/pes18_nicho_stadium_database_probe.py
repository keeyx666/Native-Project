#!/usr/bin/env python3
"""Selectively extract PES18 nicho_stadium database tables from a large STFS-wrapped CPK.

The outer STFS member is fully CRC-streamed from the release ZIP into bounded
scratch space. Its single inner CPK is SHA-256 pinned, STFS block hashes are
verified by StfsPackage, and only four exact PESDB CPK entry ranges are decoded.
No payload is copied to Android production assets.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import shutil
import tempfile
import zipfile
from pathlib import Path
from typing import Any, Callable

try:
    from .crilayla import CrilaylaError, extract_cpk_payload
    from .cpk_sparse_utf_inventory import has_usable_cpk_directory, inventory_cpk_reader
    from .pes18_release_zip_metadata_inventory import HttpRangeReader, fetch_release_manifest
    from .pes18_x360_database_extract import (
        CONTENT_DLC,
        TITLE_ID,
        StfsPackage,
        cpk_crc_metadata,
        cpk_entry_offset_candidates,
        cri_cpk_file_crc32,
        decode_wesys_payload,
    )
except ImportError:
    from crilayla import CrilaylaError, extract_cpk_payload
    from cpk_sparse_utf_inventory import has_usable_cpk_directory, inventory_cpk_reader
    from pes18_release_zip_metadata_inventory import HttpRangeReader, fetch_release_manifest
    from pes18_x360_database_extract import (
        CONTENT_DLC,
        TITLE_ID,
        StfsPackage,
        cpk_crc_metadata,
        cpk_entry_offset_candidates,
        cri_cpk_file_crc32,
        decode_wesys_payload,
    )


RELEASE_ASSET = "MINI.PATCH.PES18.V1.zip"
RELEASE_SHA256 = "992fad397b15a97729b64dc69d4ae2413da05d164caa45aba91ff6e122644f2d"
ZIP_MEMBER = "PATCH/nicho_stadium"
EXPECTED_OUTER_STFS_BYTES = 947_531_776
EXPECTED_INNER_CPK_BYTES = 941_903_872
EXPECTED_INNER_CPK_SHA256 = "a037c04a1189a3cf0dec66a8617c7b47c0550fa0a236863b67b38135e6f9acda"
MAX_OUTER_STFS_BYTES = 1024 * 1024 * 1024
MAX_SELECTED_ENTRY_BYTES = 4 * 1024 * 1024
TARGET_PATHS = (
    "common/etc/pesdb/Stadium.bin",
    "common/etc/pesdb/StadiumOrder.bin",
    "common/etc/pesdb/StadiumOrderInConfederation.bin",
    "common/etc/pesdb/Team.bin",
)


class StadiumDatabaseProbeError(ValueError):
    pass


def select_target_rows(directory_entries: list[dict[str, Any]]) -> list[tuple[str, dict[str, Any]]]:
    """Select exactly one safe CPK TOC row for each named stadium database."""
    selected: list[tuple[str, dict[str, Any]]] = []
    for target in TARGET_PATHS:
        matches = [
            row for row in directory_entries
            if str(row.get("path", "")).replace("\\", "/") == target
        ]
        if len(matches) != 1:
            raise StadiumDatabaseProbeError(
                f"expected exactly one CPK row for {target}, found {len(matches)}"
            )
        row = matches[0]
        for field in ("file_offset", "file_size", "extract_size"):
            if not isinstance(row.get(field), int):
                raise StadiumDatabaseProbeError(f"{target}: missing integer {field}")
        if row["file_offset"] < 0 or row["file_size"] <= 0 or row["extract_size"] <= 0:
            raise StadiumDatabaseProbeError(f"{target}: invalid offset or size")
        if row["file_size"] > MAX_SELECTED_ENTRY_BYTES or row["extract_size"] > MAX_SELECTED_ENTRY_BYTES:
            raise StadiumDatabaseProbeError(f"{target}: selected entry exceeds 4 MiB cap")
        selected.append((target, row))
    return selected


def _selected_entry_offset_candidates(
    header_values: dict[str, Any],
    row: dict[str, Any],
    cpk_size: int,
) -> list[tuple[str, int, int, int]]:
    """Enumerate bounded CRI CPK offsets using both aligned and legacy TOC bases."""
    content_offset = header_values.get("ContentOffset")
    toc_offset = header_values.get("TocOffset")
    relative_offset = row.get("file_offset")
    stored_size = row.get("file_size")
    extract_size = row.get("extract_size")
    if not all(isinstance(value, int) for value in (
        content_offset, toc_offset, relative_offset, stored_size, extract_size
    )):
        raise StadiumDatabaseProbeError(
            "CPK header/TOC offsets and entry sizes must be integers"
        )
    if not (0 <= toc_offset < cpk_size):
        raise StadiumDatabaseProbeError(
            f"CPK TocOffset outside CPK bounds: TocOffset={toc_offset}, size={cpk_size}"
        )
    if relative_offset < 0 or stored_size <= 0 or extract_size <= 0:
        raise StadiumDatabaseProbeError("CPK entry has invalid offset or size")

    content_valid = 0 <= content_offset < cpk_size
    if content_valid:
        aligned_base = min(content_offset, toc_offset, 0x800)
        legacy_base = min(content_offset, toc_offset)
    else:
        # Some CPK headers leave ContentOffset as an all-ones sentinel. The
        # validated TOC still bounds the CPK; try the documented TOC/0x800 base
        # and the absolute offset, then require a unique WESYS-valid payload.
        aligned_base = min(toc_offset, 0x800)
        legacy_base = aligned_base

    raw_candidates = [
        ("cri_cpk_aligned_base_plus_file_offset", aligned_base + relative_offset),
        ("cri_cpk_unaligned_base_plus_file_offset", legacy_base + relative_offset),
        ("file_offset_absolute", relative_offset),
    ]
    if content_valid:
        raw_candidates.extend([
            ("content_offset_plus_file_offset", content_offset + relative_offset),
            ("file_offset_minus_content_offset", relative_offset - content_offset),
        ])

    output: list[tuple[str, int, int, int]] = []
    seen: set[int] = set()
    for basis, absolute in raw_candidates:
        if absolute in seen:
            continue
        seen.add(absolute)
        if absolute < 0 or absolute + stored_size > cpk_size:
            continue
        output.append((basis, absolute, stored_size, extract_size))
    if not output:
        raise StadiumDatabaseProbeError(
            "no CPK entry offset interpretation fits file bounds: "
            f"ContentOffset={content_offset}, TocOffset={toc_offset}, "
            f"FileOffset={relative_offset}, FileSize={stored_size}, CPKSize={cpk_size}"
        )
    return output


def decode_selected_entry(
    read_at: Callable[[int, int], bytes],
    cpk_size: int,
    header_values: dict[str, Any],
    row: dict[str, Any],
) -> dict[str, Any]:
    """Select a unique bounded CPK range that passes CPK and WESYS decoding."""
    candidates = _selected_entry_offset_candidates(header_values, row, cpk_size)
    candidate_checks: list[dict[str, Any]] = []
    valid_candidates: list[dict[str, Any]] = []

    for basis, absolute_offset, stored_size, extract_size in candidates:
        if stored_size > MAX_SELECTED_ENTRY_BYTES or extract_size > MAX_SELECTED_ENTRY_BYTES:
            raise StadiumDatabaseProbeError("entry exceeds selected payload size cap")
        stored = read_at(absolute_offset, stored_size)
        if len(stored) != stored_size:
            candidate_checks.append({
                "basis": basis,
                "absolute_offset": absolute_offset,
                "status": "short_read",
                "actual_bytes": len(stored),
            })
            continue
        try:
            cpk_decoded, compression = extract_cpk_payload(
                stored,
                stored_size=stored_size,
                extract_size=extract_size,
                max_output_size=MAX_SELECTED_ENTRY_BYTES,
            )
        except (CrilaylaError, ValueError) as exc:
            candidate_checks.append({
                "basis": basis,
                "absolute_offset": absolute_offset,
                "status": "cpk_decode_rejected",
                "error": str(exc)[:500],
                "stored_prefix_hex": stored[:24].hex(),
            })
            continue

        try:
            wesys_decoded, wesys_info = decode_wesys_payload(
                cpk_decoded,
                max_output_size=MAX_SELECTED_ENTRY_BYTES,
            )
        except ValueError as exc:
            # A plausible CPK offset can still point at unrelated bytes that
            # happen to pass the outer CPK decoder. Treat a malformed WESYS
            # wrapper as a rejected offset candidate, not as a fatal probe
            # error; later bounded offset interpretations must still be tried.
            candidate_checks.append({
                "basis": basis,
                "absolute_offset": absolute_offset,
                "status": "wesys_decode_rejected",
                "error": str(exc)[:500],
                "cpk_prefix_hex": cpk_decoded[:24].hex(),
            })
            continue
        if not bool(wesys_info.get("is_wesys")):
            candidate_checks.append({
                "basis": basis,
                "absolute_offset": absolute_offset,
                "status": "not_a_valid_wesys_database_payload",
                "compression": compression,
                "cpk_prefix_hex": cpk_decoded[:24].hex(),
                "wesys": wesys_info,
            })
            continue

        check = {
            "basis": basis,
            "absolute_offset": absolute_offset,
            "stored_size": stored_size,
            "extract_size": extract_size,
            "compression": compression,
            "stored_sha256": hashlib.sha256(stored).hexdigest(),
            "cpk_decoded_sha256": hashlib.sha256(cpk_decoded).hexdigest(),
            "wesys": wesys_info,
            "decoded_sha256": hashlib.sha256(wesys_decoded).hexdigest(),
        }
        candidate_checks.append({
            **check,
            "status": "valid_wesys_database_payload",
        })
        valid_candidates.append({
            **check,
            "_stored": stored,
            "_cpk_decoded": cpk_decoded,
            "_decoded": wesys_decoded,
        })

    if len(valid_candidates) != 1:
        raise StadiumDatabaseProbeError(
            "expected exactly one offset candidate with a valid WESYS payload, "
            f"found {len(valid_candidates)}; "
            f"ContentOffset={header_values.get('ContentOffset')}, "
            f"TocOffset={header_values.get('TocOffset')}, "
            f"FileOffset={row.get('file_offset')}, "
            f"checks={json.dumps(candidate_checks, ensure_ascii=False)[:3500]}"
        )

    selected = valid_candidates[0]
    stored = selected.pop("_stored")
    cpk_decoded = selected.pop("_cpk_decoded")
    decoded = selected.pop("_decoded")
    crc_enabled = bool(header_values.get("EnableFileCrc"))
    toc_crc = row.get("crc")
    crc_result: dict[str, Any] = {
        "enabled": crc_enabled,
        "toc_crc": toc_crc,
        "verified": False,
    }
    if crc_enabled:
        if not isinstance(toc_crc, int):
            raise StadiumDatabaseProbeError(
                "CPK enables file CRC but selected TOC row has no integer CRC"
            )
        actual_crc = cri_cpk_file_crc32(stored)
        crc_result.update({
            "computed_cri_file_crc32": f"{actual_crc:08X}",
            "verified": actual_crc == (toc_crc & 0xFFFFFFFF),
        })
        if not crc_result["verified"]:
            raise StadiumDatabaseProbeError(
                f"CRI CPK FileSize-seeded CRC mismatch: "
                f"TOC={toc_crc:08X}, computed={actual_crc:08X}"
            )
    return {
        **selected,
        "offset_basis": selected["basis"],
        "decoded": decoded,
        "crc": crc_result,
        "offset_candidate_checks": candidate_checks,
    }


def extract_nicho_stadium_database(output_dir: Path) -> dict[str, Any]:
    manifest = fetch_release_manifest()
    assets = [
        item for item in manifest.get("assets", [])
        if isinstance(item, dict) and item.get("name") == RELEASE_ASSET
    ]
    if len(assets) != 1:
        raise StadiumDatabaseProbeError(
            f"expected exactly one release asset {RELEASE_ASSET}, found {len(assets)}"
        )
    asset = assets[0]
    asset_size = int(asset["size"])
    asset_url = str(asset["browser_download_url"])
    declared_digest = str(asset.get("digest") or "").removeprefix("sha256:").lower()
    if declared_digest != RELEASE_SHA256:
        raise StadiumDatabaseProbeError(
            f"release asset digest changed: expected {RELEASE_SHA256}, got {declared_digest}"
        )

    if EXPECTED_OUTER_STFS_BYTES > MAX_OUTER_STFS_BYTES:
        raise StadiumDatabaseProbeError("pinned outer STFS exceeds configured size cap")
    reader = HttpRangeReader(asset_url, asset_size)
    outer_sha = hashlib.sha256()
    outer_bytes = 0
    output_dir.mkdir(parents=True, exist_ok=True)

    with tempfile.TemporaryDirectory(prefix="keeyx-nicho-stadium-") as scratch:
        stfs_path = Path(scratch) / "nicho-stadium.stfs"
        try:
            with zipfile.ZipFile(reader) as archive:
                matches = [
                    info for info in archive.infolist()
                    if info.filename == ZIP_MEMBER and not info.is_dir()
                ]
                if len(matches) != 1:
                    raise StadiumDatabaseProbeError(
                        f"expected exactly one {ZIP_MEMBER} ZIP member, found {len(matches)}"
                    )
                info = matches[0]
                if info.flag_bits & 0x1:
                    raise StadiumDatabaseProbeError("nicho_stadium ZIP member is encrypted")
                if info.file_size != EXPECTED_OUTER_STFS_BYTES:
                    raise StadiumDatabaseProbeError(
                        f"outer STFS size changed: {info.file_size}"
                    )
                if info.file_size > MAX_OUTER_STFS_BYTES:
                    raise StadiumDatabaseProbeError("outer STFS exceeds configured size cap")
                with archive.open(info, "r") as source, stfs_path.open("wb") as sink:
                    while True:
                        chunk = source.read(1024 * 1024)
                        if not chunk:
                            break
                        outer_bytes += len(chunk)
                        if outer_bytes > info.file_size or outer_bytes > MAX_OUTER_STFS_BYTES:
                            raise StadiumDatabaseProbeError(
                                "decompressed outer STFS exceeded declared size or configured cap"
                            )
                        outer_sha.update(chunk)
                        sink.write(chunk)
                if outer_bytes != info.file_size:
                    raise StadiumDatabaseProbeError(
                        f"short outer STFS stream: {outer_bytes}/{info.file_size}"
                    )
                # Reaching EOF through ZipExtFile verifies the ZIP member's CRC32.
                zip_crc = f"{info.CRC:08X}"
        finally:
            reader.close()

        with StfsPackage(stfs_path) as package:
            if package.magic not in {"CON ", "LIVE", "PIRS"}:
                raise StadiumDatabaseProbeError("outer package lacks a valid STFS signature")
            if package.title_id != TITLE_ID or package.content_type != CONTENT_DLC:
                raise StadiumDatabaseProbeError("STFS is not the expected PES18 DLC package")
            if package.layout != "persistent":
                raise StadiumDatabaseProbeError("STFS package is not a persistent layout")

            files = [entry for entry in package.entries if not bool(entry.get("directory"))]
            cpk_files = [
                entry for entry in files
                if str(entry.get("name", "")).lower().endswith(".cpk")
            ]
            if len(cpk_files) != 1:
                raise StadiumDatabaseProbeError(
                    f"expected one inner CPK in nicho_stadium STFS, found {len(cpk_files)}"
                )
            inner = cpk_files[0]
            inner_name = str(inner.get("name", ""))
            inner_size = int(inner.get("size", 0))
            if inner_name.lower() != "nicho_stadium.cpk" or inner_size != EXPECTED_INNER_CPK_BYTES:
                raise StadiumDatabaseProbeError("inner CPK name or size changed from audited source")
            inner_integrity = package.hash_entry(inner)
            if inner_integrity.get("sha256") != EXPECTED_INNER_CPK_SHA256:
                raise StadiumDatabaseProbeError(
                    "inner CPK SHA-256 differs from the completed nested-CPK audit"
                )

            def read_inner_at(offset: int, length: int) -> bytes:
                if offset < 0 or length < 0 or offset + length > inner_size:
                    raise StadiumDatabaseProbeError("inner CPK range is outside declared bounds")
                return package.read_entry_range(inner, offset, length)

            cpk_report = inventory_cpk_reader(read_inner_at, inner_size, inner_name)
            if not has_usable_cpk_directory(cpk_report):
                raise StadiumDatabaseProbeError("inner CPK TOC did not pass schema validation")
            header_values = cpk_report.get("header_values")
            directory_entries = cpk_report.get("directory_entries")
            if not isinstance(header_values, dict) or not isinstance(directory_entries, list):
                raise StadiumDatabaseProbeError("CPK report is missing validated header/TOC rows")
            targets = select_target_rows(directory_entries)

            output_rows = []
            for path, row in targets:
                extracted = decode_selected_entry(
                    read_inner_at, inner_size, header_values, row
                )
                filename = Path(path).name
                destination = output_dir / filename
                destination.write_bytes(extracted.pop("decoded"))
                output_rows.append({
                    "path": path,
                    "status": "extracted_validated_range",
                    "output_file": filename,
                    "output_bytes": destination.stat().st_size,
                    **extracted,
                })

            report = {
                "format": "keeyx-pes18-nicho-stadium-database-probe-v1",
                "status": "complete",
                "execution_status": "complete",
                "source_asset": RELEASE_ASSET,
                "source_release_sha256": declared_digest,
                "zip_member": ZIP_MEMBER,
                "zip_member_size": outer_bytes,
                "zip_crc32": zip_crc,
                "zip_crc_verified": True,
                "outer_stfs_sha256": outer_sha.hexdigest(),
                "stfs_magic": package.magic,
                "stfs_title_id": f"0x{package.title_id:08X}",
                "stfs_content_type": package.content_type,
                "stfs_layout": package.layout,
                "inner_cpk_name": inner_name,
                "inner_cpk_size": inner_size,
                "inner_cpk_integrity": inner_integrity,
                "cpk_header": cpk_crc_metadata(header_values),
                "cpk_directory_entry_count": cpk_report.get("directory_entry_count"),
                "selected_database_count": len(output_rows),
                "entries": output_rows,
                "production_asset_installed": False,
                "runtime_ready": False,
                "limitations": [
                    "Only the four exact CPK TOC database paths are read; no other payload in the 941 MiB inner CPK is extracted.",
                    "Candidate ranges are bounded against the CPK size; exactly one must pass CPK decoding and the WESYS database wrapper before extraction.",
                    "STFS data-block SHA-1 values are checked on every touched block; the inner CPK is fully read and SHA-256 pinned before extraction.",
                    "Database record schemas and stadium ID semantics are not inferred by this extraction step.",
                    "Extracted files remain diagnostic research evidence and are not copied into Android production assets.",
                ],
            }
            report["status"] = "complete" if len(output_rows) == len(TARGET_PATHS) else "partial"

    report_path = output_dir / "nicho-stadium-database-report.json"
    report_path.write_text(
        json.dumps(report, indent=2, ensure_ascii=False) + "\n",
        encoding="utf-8",
    )
    return report


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output-dir", type=Path, required=True)
    args = parser.parse_args()
    try:
        report = extract_nicho_stadium_database(args.output_dir)
    except Exception as exc:
        args.output_dir.mkdir(parents=True, exist_ok=True)
        report = {
            "format": "keeyx-pes18-nicho-stadium-database-probe-v1",
            "status": "rejected",
            "execution_status": "rejected",
            "error": str(exc)[:1200],
            "production_asset_installed": False,
            "runtime_ready": False,
        }
        (args.output_dir / "nicho-stadium-database-report.json").write_text(
            json.dumps(report, indent=2, ensure_ascii=False) + "\n",
            encoding="utf-8",
        )
    print(json.dumps({
        "status": report.get("status"),
        "inner_cpk_name": report.get("inner_cpk_name"),
        "inner_cpk_sha256": (report.get("inner_cpk_integrity") or {}).get("sha256"),
        "database_entries": [
            {
                "path": row.get("path"),
                "status": row.get("status"),
                "bytes": row.get("output_bytes"),
                "sha256": row.get("decoded_sha256"),
            }
            for row in report.get("entries", [])
        ],
        "error": report.get("error"),
        "output_dir": str(args.output_dir),
    }, ensure_ascii=False))
    return 0 if report.get("status") == "complete" else 2


if __name__ == "__main__":
    raise SystemExit(main())
