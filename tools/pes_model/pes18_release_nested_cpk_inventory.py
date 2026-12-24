#!/usr/bin/env python3
"""Inspect CPK members nested in Release ZIP/APK assets by HTTP byte range.

The ZIP central directory is read remotely. Nested CPK headers and referenced
CRI UTF metadata are parsed through a bounded seek/read adapter; CPK payload
entries are never extracted.
"""
from __future__ import annotations

import argparse
import json
from pathlib import Path
import shutil
import tempfile
import zipfile

try:
    from .cpk_sparse_utf_inventory import (
        CpkError,
        has_usable_cpk_directory,
        inventory_cpk_reader,
    )
    from .stfs_cpk_audit import CONTENT_DLC, TITLE_ID, StfsError, StfsPackage
    from .pes18_release_zip_metadata_inventory import (
        HttpRangeReader,
        fetch_release_manifest,
    )
except ImportError:
    # Script execution from tools/pes_model has no package context.
    from cpk_sparse_utf_inventory import (
        CpkError,
        has_usable_cpk_directory,
        inventory_cpk_reader,
    )
    from stfs_cpk_audit import CONTENT_DLC, TITLE_ID, StfsError, StfsPackage
    from pes18_release_zip_metadata_inventory import (
        HttpRangeReader,
        fetch_release_manifest,
    )


MAX_SINGLE_CPK_BYTES = 64 * 1024 * 1024
MAX_TOTAL_CPK_BUDGET_BYTES = 768 * 1024 * 1024
ARCHIVE_SUFFIXES = (".zip", ".apk")


def _summary_from_cpk_report(
    report: dict,
    info: zipfile.ZipInfo,
    display_name: str,
    *,
    wrapper_type: str,
    container_details: dict | None = None,
) -> dict:
    usable = has_usable_cpk_directory(report)
    header = report.get("header_values") or {}
    result = {
        "member": display_name,
        "size_bytes": info.file_size,
        "zip_compression_method": info.compress_type,
        "zip_crc32": f"{info.CRC:08x}",
        "status": "parsed" if usable else "partial",
        "wrapper_type": wrapper_type,
        "cpk_mode": header.get("CpkMode"),
        "directory_entry_count": report.get("directory_entry_count", 0),
        "toc_table_validation": report.get("directory_table_validation"),
        "database_path_candidate_count": report.get("database_path_candidate_count", 0),
        "database_path_candidates": report.get("database_path_candidates", []),
        "packet_summary": report.get("packets", []),
        "limitations": report.get("limitations", []),
    }
    if container_details:
        result["container"] = container_details
    return result


def _inspect_cpk_stream(stream, info: zipfile.ZipInfo, display_name: str) -> dict:
    """Inspect either a raw CPK member or a CPK carried inside an Xbox 360 STFS package."""
    file_size = info.file_size
    stream.seek(0)
    signature = stream.read(4)
    stream.seek(0)

    if signature == b"CPK ":
        def read_at(offset: int, length: int) -> bytes:
            if offset < 0 or length < 0 or offset + length > file_size:
                raise CpkError(
                    f"nested CPK read outside member bounds: offset={offset}, length={length}, size={file_size}"
                )
            stream.seek(offset)
            payload = stream.read(length)
            if len(payload) != length:
                raise CpkError(
                    f"short nested CPK read at {offset}: {len(payload)}/{length}"
                )
            return payload

        report = inventory_cpk_reader(read_at, file_size, display_name)
        return _summary_from_cpk_report(
            report, info, display_name, wrapper_type="raw_cpk"
        )

    if signature in {b"CON ", b"LIVE", b"PIRS"}:
        # The .cpk ZIP member is an Xbox 360 STFS content package. Materialize only
        # the bounded outer container in scratch space; inspect the inner CPK by
        # STFS random-access reads so no inner game payload is extracted.
        with tempfile.TemporaryDirectory(prefix="keeyx-stfs-cpk-") as scratch:
            package_path = Path(scratch) / "nested-package.stfs"
            with package_path.open("wb") as sink:
                shutil.copyfileobj(stream, sink, length=1024 * 1024)
            copied_size = package_path.stat().st_size
            if copied_size != file_size:
                raise CpkError(
                    f"STFS ZIP member short copy: {copied_size}/{file_size}"
                )

            with StfsPackage(package_path) as package:
                if package.title_id != TITLE_ID:
                    raise StfsError(
                        f"wrong PES18 title ID 0x{package.title_id:08X}"
                    )
                if package.content_type != CONTENT_DLC:
                    raise StfsError(
                        f"not PES18 DLC content type: 0x{package.content_type:X}"
                    )

                files = [
                    entry for entry in package.entries
                    if not bool(entry.get("directory"))
                ]
                cpk_files = [
                    entry for entry in files
                    if str(entry.get("name", "")).lower().endswith(".cpk")
                ]
                if len(cpk_files) != 1:
                    raise StfsError(
                        "expected exactly one inner CPK in DLC STFS package, "
                        f"found {len(cpk_files)} among {len(files)} files"
                    )
                inner = cpk_files[0]
                inner_name = str(inner.get("name", ""))
                inner_size = int(inner.get("size", 0))
                if inner_size <= 0:
                    raise StfsError("inner CPK is empty")
                if inner_size > MAX_SINGLE_CPK_BYTES:
                    return {
                        "member": display_name,
                        "size_bytes": file_size,
                        "zip_compression_method": info.compress_type,
                        "zip_crc32": f"{info.CRC:08x}",
                        "status": "skipped_stfs_inner_cpk_size_limit",
                        "wrapper_type": "stfs",
                        "inner_cpk_name": inner_name,
                        "inner_cpk_size_bytes": inner_size,
                        "stfs_magic": package.magic,
                        "stfs_title_id": f"0x{package.title_id:08X}",
                        "limitations": [
                            "The outer STFS header, file table and data-block hashes were checked.",
                            "The inner CPK exceeds the configured metadata-scan size limit and was not parsed.",
                        ],
                    }

                def read_inner_at(offset: int, length: int) -> bytes:
                    return package.read_entry_range(inner, offset, length)

                inner_display_name = f"{display_name}::{inner_name}"
                report = inventory_cpk_reader(
                    read_inner_at, inner_size, inner_display_name
                )
                details = {
                    "stfs_magic": package.magic,
                    "layout": package.layout,
                    "content_type": package.content_type,
                    "title_id": f"0x{package.title_id:08X}",
                    "display_name": package.display_name,
                    "inner_cpk_name": inner_name,
                    "inner_cpk_size_bytes": inner_size,
                    "package_file_count": len(files),
                    "non_cpk_files": [
                        {"name": str(entry.get("name", "")), "size_bytes": int(entry.get("size", 0))}
                        for entry in files if entry is not inner
                    ],
                    "inner_cpk_access": "STFS random-access; each read data block is SHA-1 checked",
                }
                result = _summary_from_cpk_report(
                    report,
                    info,
                    display_name,
                    wrapper_type="stfs",
                    container_details=details,
                )
                result["inner_cpk_display_name"] = inner_display_name
                result["inner_cpk_size_bytes"] = inner_size
                return result

    raise CpkError(
        f"unsupported nested .cpk member signature {signature!r} "
        f"(hex={signature.hex()}); expected CPK or Xbox 360 STFS CON/LIVE/PIRS"
    )


def inspect_zip_asset(
    url: str,
    asset_name: str,
    asset_size: int,
    *,
    max_single_cpk_bytes: int = MAX_SINGLE_CPK_BYTES,
    remaining_budget_bytes: int = MAX_TOTAL_CPK_BUDGET_BYTES,
) -> tuple[dict, int]:
    reader = HttpRangeReader(url, asset_size)
    member_reports = []
    scanned_bytes = 0
    try:
        with zipfile.ZipFile(reader) as archive:
            cpk_infos = [
                info for info in archive.infolist()
                if not info.is_dir() and info.filename.lower().endswith(".cpk")
            ]
            for info in cpk_infos:
                if info.flag_bits & 0x1:
                    member_reports.append({
                        "member": info.filename,
                        "size_bytes": info.file_size,
                        "status": "skipped_encrypted_zip_member",
                    })
                    continue
                if info.file_size > max_single_cpk_bytes:
                    member_reports.append({
                        "member": info.filename,
                        "size_bytes": info.file_size,
                        "status": "skipped_single_cpk_size_limit",
                    })
                    continue
                if scanned_bytes + info.file_size > remaining_budget_bytes:
                    member_reports.append({
                        "member": info.filename,
                        "size_bytes": info.file_size,
                        "status": "skipped_total_scan_budget",
                    })
                    continue
                try:
                    with archive.open(info, "r") as stream:
                        result = _inspect_cpk_stream(
                            stream, info, f"{asset_name}!/{info.filename}"
                        )
                    scanned_bytes += info.file_size
                    member_reports.append(result)
                except (OSError, ValueError, RuntimeError, zipfile.BadZipFile) as exc:
                    member_reports.append({
                        "member": info.filename,
                        "size_bytes": info.file_size,
                        "status": "failed",
                        "error": str(exc),
                    })
                    scanned_bytes += info.file_size

        failures = sum(row.get("status") == "failed" for row in member_reports)
        skipped = sum(str(row.get("status", "")).startswith("skipped_") for row in member_reports)
        parsed = sum(row.get("status") == "parsed" for row in member_reports)
        partial = sum(row.get("status") == "partial" for row in member_reports)
        candidates = [
            candidate
            for row in member_reports
            for candidate in row.get("database_path_candidates", [])
        ]
        report = {
            "asset": asset_name,
            "asset_size_bytes": asset_size,
            "zip_member_count": len(member_reports),
            "cpk_scanned_count": parsed + partial + failures,
            "cpk_parsed_count": parsed,
            "cpk_partial_count": partial,
            "cpk_failed_count": failures,
            "cpk_skipped_count": skipped,
            "cpk_uncompressed_bytes_budgeted": scanned_bytes,
            "database_path_candidate_count": len(candidates),
            "database_path_candidates": candidates,
            "members": member_reports,
            "http_range_requests": reader.request_count,
            "http_metadata_bytes_fetched": reader.bytes_requested,
        }
        if failures or skipped:
            report["status"] = "partial"
        else:
            report["status"] = "complete"
        return report, scanned_bytes
    finally:
        reader.close()


def build_inventory(manifest: dict) -> dict:
    assets = manifest.get("assets")
    if not isinstance(assets, list):
        raise ValueError("release manifest has no assets list")
    archive_assets = sorted(
        (
            asset for asset in assets
            if isinstance(asset, dict)
            and str(asset.get("name", "")).lower().endswith(ARCHIVE_SUFFIXES)
        ),
        key=lambda asset: str(asset.get("name", "")).lower(),
    )
    remaining_budget = MAX_TOTAL_CPK_BUDGET_BYTES
    asset_reports = []
    for asset in archive_assets:
        report, used = inspect_zip_asset(
            str(asset["browser_download_url"]),
            str(asset["name"]),
            int(asset["size"]),
            remaining_budget_bytes=remaining_budget,
        )
        asset_reports.append(report)
        remaining_budget -= used

    all_candidates = [
        candidate
        for asset in asset_reports
        for candidate in asset.get("database_path_candidates", [])
    ]
    total_cpk_count = sum(asset["zip_member_count"] for asset in asset_reports)
    total_skipped = sum(asset["cpk_skipped_count"] for asset in asset_reports)
    total_failed = sum(asset["cpk_failed_count"] for asset in asset_reports)
    total_partial = sum(asset["cpk_partial_count"] for asset in asset_reports)
    return {
        "status": "complete" if total_skipped == 0 and total_failed == 0 and total_partial == 0 else "partial",
        "release_tag": manifest.get("tag_name"),
        "archive_asset_count": len(asset_reports),
        "nested_cpk_member_count": total_cpk_count,
        "nested_cpk_parsed_count": sum(asset["cpk_parsed_count"] for asset in asset_reports),
        "nested_cpk_partial_count": total_partial,
        "nested_cpk_failed_count": total_failed,
        "nested_cpk_skipped_count": total_skipped,
        "nested_cpk_uncompressed_bytes_budgeted": sum(
            asset["cpk_uncompressed_bytes_budgeted"] for asset in asset_reports
        ),
        "database_path_candidate_count": len(all_candidates),
        "database_path_candidates": all_candidates,
        "assets": asset_reports,
        "limitations": [
            "Only nested CPK members in top-level Release ZIP/APK assets were scanned.",
            "CPK payload entries were not extracted or decompressed.",
            "ZIP members above the per-CPK or total budget are explicitly skipped.",
            "A parsed CPK TOC establishes directory names only, not database record schema or payload semantics.",
            "DT10 CPKs published as standalone Release assets were already inventoried separately.",
        ],
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    try:
        report = build_inventory(fetch_release_manifest())
    except Exception as exc:
        report = {"status": "rejected", "error": str(exc)}
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        print(json.dumps(report))
        return 2

    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({
        "status": report["status"],
        "nested_cpk_members": report["nested_cpk_member_count"],
        "parsed": report["nested_cpk_parsed_count"],
        "partial": report["nested_cpk_partial_count"],
        "failed": report["nested_cpk_failed_count"],
        "skipped": report["nested_cpk_skipped_count"],
        "database_candidates": report["database_path_candidate_count"],
    }, ensure_ascii=False))
    return 0 if report["status"] in ("complete", "partial") else 2


if __name__ == "__main__":
    raise SystemExit(main())
