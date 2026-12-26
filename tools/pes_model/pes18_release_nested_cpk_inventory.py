#!/usr/bin/env python3
"""Inspect CPK members nested in Release ZIP/APK assets by HTTP byte range.

The ZIP central directory is read remotely. Nested CPK headers and referenced
CRI UTF metadata are parsed through a bounded seek/read adapter; CPK payload
entries are never extracted.
"""
from __future__ import annotations

import argparse
import json
from collections import Counter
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
    directory_entries = report.get("directory_entries", [])
    extension_counts: Counter[str] = Counter()
    asset_candidates = []
    for row in directory_entries:
        if not isinstance(row, dict):
            continue
        asset_path = str(row.get("path", ""))
        lower_path = asset_path.casefold()
        suffix = Path(asset_path).suffix.casefold() or "<no-extension>"
        extension_counts[suffix] += 1
        is_skeleton_or_clip = suffix in {
            ".skl", ".ask", ".frig", ".gani", ".mtar",
            ".mot", ".anm", ".anim", ".model", ".fmdl",
        }
        is_animation_sidecar = (
            suffix in {".bin", ".dat", ".json", ".xml"}
            and any(term in lower_path for term in (
                "face", "body", "anime", "animation", "skeleton", "bone"
            ))
        )
        if is_skeleton_or_clip or is_animation_sidecar:
            asset_candidates.append({
                "path": asset_path,
                "extension": suffix,
                "file_size": row.get("file_size"),
                "extract_size": row.get("extract_size"),
                "file_offset": row.get("file_offset"),
                "id": row.get("id"),
                "crc": row.get("crc"),
            })
    visual_group = ""
    visual_directory_entries = []
    # Preserve the complete metadata-only TOC path census for the MINI patch's
    # emblem and kit archives. These are source indexes, not extracted assets
    # and not a claim that club/kit mappings or runtime compatibility are proven.
    inner_basename = display_name.rsplit("::", 1)[-1].casefold()
    if inner_basename in {"emblema.cpk", "kit.cpk"}:
        visual_group = inner_basename.removesuffix(".cpk")
        for row in directory_entries:
            if not isinstance(row, dict):
                continue
            asset_path = str(row.get("path", ""))
            visual_directory_entries.append({
                "path": asset_path,
                "extension": Path(asset_path).suffix.casefold() or "<no-extension>",
                "file_size": row.get("file_size"),
                "extract_size": row.get("extract_size"),
                "file_offset": row.get("file_offset"),
                "id": row.get("id"),
                "crc": row.get("crc"),
            })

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
        "directory_extension_counts": dict(sorted(extension_counts.items())),
        "visual_source_group": visual_group or None,
        "visual_asset_directory_entry_count": len(visual_directory_entries),
        "visual_asset_directory_entries": visual_directory_entries,
        "animation_skeleton_asset_candidate_count": len(asset_candidates),
        "animation_skeleton_asset_candidates": asset_candidates[:2000],
        "packet_summary": report.get("packets", []),
        "limitations": report.get("limitations", []),
    }
    if container_details:
        result["container"] = container_details
    return result


def _inspect_cpk_stream(
    stream,
    info: zipfile.ZipInfo,
    display_name: str,
    *,
    max_inner_cpk_bytes: int = MAX_SINGLE_CPK_BYTES,
    hash_inner_cpk: bool = False,
) -> dict:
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
                if not cpk_files:
                    raise StfsError(
                        f"STFS package contains no inner CPK among {len(files)} files"
                    )

                inner_reports = []
                for inner in cpk_files:
                    inner_name = str(inner.get("name", ""))
                    inner_size = int(inner.get("size", 0))
                    inner_display_name = f"{display_name}::{inner_name}"
                    if inner_size <= 0:
                        inner_reports.append({
                            "member": inner_display_name,
                            "size_bytes": inner_size,
                            "status": "failed",
                            "error": "inner CPK is empty",
                        })
                        continue
                    if inner_size > max_inner_cpk_bytes:
                        inner_reports.append({
                            "member": inner_display_name,
                            "size_bytes": inner_size,
                            "status": "skipped_single_stfs_cpk_size_limit",
                            "error": (
                                f"inner CPK size {inner_size} exceeds "
                                f"{max_inner_cpk_bytes} byte limit"
                            ),
                        })
                        continue

                    def read_inner_at(offset: int, length: int, entry=inner) -> bytes:
                        if offset < 0 or length < 0 or offset + length > inner_size:
                            raise CpkError(
                                "inner CPK read outside STFS file bounds: "
                                f"offset={offset}, length={length}, size={inner_size}"
                            )
                        return package.read_entry_range(entry, offset, length)

                    try:
                        inner_report = inventory_cpk_reader(
                            read_inner_at, inner_size, inner_display_name
                        )
                        child = _summary_from_cpk_report(
                            inner_report,
                            info,
                            inner_display_name,
                            wrapper_type="stfs_inner_cpk",
                        )
                        child["size_bytes"] = inner_size
                        if hash_inner_cpk:
                            child["inner_cpk_full_hash"] = package.hash_entry(inner)
                    except (OSError, ValueError, RuntimeError) as exc:
                        child = {
                            "member": inner_display_name,
                            "size_bytes": inner_size,
                            "status": "failed",
                            "error": str(exc),
                        }
                    inner_reports.append(child)

                child_statuses = [str(row.get("status", "failed")) for row in inner_reports]
                child_candidates = [
                    candidate
                    for row in inner_reports
                    for candidate in row.get("database_path_candidates", [])
                ]
                child_parsed = sum(status == "parsed" for status in child_statuses)
                child_partial = sum(status == "partial" for status in child_statuses)
                child_failed = sum(status == "failed" for status in child_statuses)
                child_skipped = sum(status.startswith("skipped_") for status in child_statuses)

                if child_statuses and all(status == "parsed" for status in child_statuses):
                    outer_status = "parsed"
                elif child_statuses and all(status.startswith("skipped_") for status in child_statuses):
                    outer_status = "skipped_stfs_inner_cpk_size_limit"
                elif child_statuses and all(status == "failed" for status in child_statuses):
                    outer_status = "failed"
                else:
                    outer_status = "partial"

                cpk_mode_values = sorted({
                    row.get("cpk_mode") for row in inner_reports
                    if row.get("cpk_mode") is not None
                })
                details = {
                    "stfs_magic": package.magic,
                    "layout": package.layout,
                    "content_type": package.content_type,
                    "title_id": f"0x{package.title_id:08X}",
                    "display_name": package.display_name,
                    "package_file_count": len(files),
                    "inner_cpk_count": len(cpk_files),
                    "inner_cpk_files": [
                        {"name": str(entry.get("name", "")), "size_bytes": int(entry.get("size", 0))}
                        for entry in cpk_files
                    ],
                    "non_cpk_files": [
                        {"name": str(entry.get("name", "")), "size_bytes": int(entry.get("size", 0))}
                        for entry in files if entry not in cpk_files
                    ],
                    "inner_cpk_access": "STFS random-access; each read data block is SHA-1 checked",
                }
                result = {
                    "member": display_name,
                    "size_bytes": file_size,
                    "zip_compression_method": info.compress_type,
                    "zip_crc32": f"{info.CRC:08x}",
                    "status": outer_status,
                    "wrapper_type": "stfs",
                    "cpk_mode": cpk_mode_values[0] if len(cpk_mode_values) == 1 else None,
                    "directory_entry_count": sum(
                        int(row.get("directory_entry_count", 0) or 0)
                        for row in inner_reports
                    ),
                    "database_path_candidate_count": len(child_candidates),
                    "database_path_candidates": child_candidates,
                    "inner_cpk_reports": inner_reports,
                    "inner_cpk_parsed_count": child_parsed,
                    "inner_cpk_partial_count": child_partial,
                    "inner_cpk_failed_count": child_failed,
                    "inner_cpk_skipped_count": child_skipped,
                    "container": details,
                }
                result["packet_summary"] = [
                    {
                        "inner_cpk": row.get("member"),
                        "packets": row.get("packet_summary", []),
                    }
                    for row in inner_reports
                ]
                if len(inner_reports) == 1:
                    result["inner_cpk_name"] = str(cpk_files[0].get("name", ""))
                    result["inner_cpk_size_bytes"] = int(cpk_files[0].get("size", 0))
                result["limitations"] = [
                    "Each inner CPK in the verified STFS package is inventoried independently.",
                    "STFS block hashes are checked on every random-access data-block read.",
                    "Only CPK headers and referenced directory metadata are read; payload entries are not extracted.",
                ]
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
    selected_member_names: set[str] | None = None,
    hash_inner_cpk: bool = False,
) -> tuple[dict, int]:
    reader = HttpRangeReader(url, asset_size)
    member_reports = []
    scanned_bytes = 0
    try:
        with zipfile.ZipFile(reader) as archive:
            archive_infos = [
                info for info in archive.infolist()
                if not info.is_dir()
            ]
            if selected_member_names is None:
                cpk_infos = [
                    info for info in archive_infos
                    if info.filename.lower().endswith(".cpk")
                ]
            else:
                cpk_infos = [
                    info for info in archive_infos
                    if info.filename in selected_member_names
                ]
                found_names = {info.filename for info in cpk_infos}
                for missing_name in sorted(selected_member_names - found_names):
                    member_reports.append({
                        "member": missing_name,
                        "status": "failed",
                        "error": "explicitly selected ZIP member is missing",
                    })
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
                            stream,
                            info,
                            f"{asset_name}!/{info.filename}",
                            max_inner_cpk_bytes=max_single_cpk_bytes,
                            hash_inner_cpk=hash_inner_cpk,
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
        inner_counts = {
            "inner_cpk_count": 0,
            "inner_cpk_parsed_count": 0,
            "inner_cpk_partial_count": 0,
            "inner_cpk_failed_count": 0,
            "inner_cpk_skipped_count": 0,
        }
        for row in member_reports:
            children = row.get("inner_cpk_reports")
            if isinstance(children, list):
                inner_counts["inner_cpk_count"] += len(children)
                inner_counts["inner_cpk_parsed_count"] += int(row.get("inner_cpk_parsed_count", 0))
                inner_counts["inner_cpk_partial_count"] += int(row.get("inner_cpk_partial_count", 0))
                inner_counts["inner_cpk_failed_count"] += int(row.get("inner_cpk_failed_count", 0))
                inner_counts["inner_cpk_skipped_count"] += int(row.get("inner_cpk_skipped_count", 0))
            elif row.get("wrapper_type") == "raw_cpk":
                inner_counts["inner_cpk_count"] += 1
                status = row.get("status")
                if status == "parsed":
                    inner_counts["inner_cpk_parsed_count"] += 1
                elif status == "partial":
                    inner_counts["inner_cpk_partial_count"] += 1
                elif status == "failed":
                    inner_counts["inner_cpk_failed_count"] += 1
                elif str(status).startswith("skipped_"):
                    inner_counts["inner_cpk_skipped_count"] += 1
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
            **inner_counts,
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


def build_inventory(
    manifest: dict,
    selected_names: set[str] | None = None,
    *,
    max_single_cpk_bytes: int = MAX_SINGLE_CPK_BYTES,
    max_total_cpk_budget_bytes: int = MAX_TOTAL_CPK_BUDGET_BYTES,
    selected_member_names: set[str] | None = None,
    hash_inner_cpk: bool = False,
) -> dict:
    assets = manifest.get("assets")
    if not isinstance(assets, list):
        raise ValueError("release manifest has no assets list")
    archive_assets = sorted(
        (
            asset for asset in assets
            if isinstance(asset, dict)
            and str(asset.get("name", "")).lower().endswith(ARCHIVE_SUFFIXES)
            and (selected_names is None or asset.get("name") in selected_names)
        ),
        key=lambda asset: str(asset.get("name", "")).lower(),
    )
    if selected_names is not None:
        found = {asset.get("name") for asset in archive_assets}
        missing = sorted(selected_names - found)
        if missing:
            raise ValueError(f"selected release archives not found: {missing}")
    if max_single_cpk_bytes <= 0 or max_total_cpk_budget_bytes <= 0:
        raise ValueError("CPK scan byte budgets must be positive")
    remaining_budget = max_total_cpk_budget_bytes
    asset_reports = []
    for asset in archive_assets:
        report, used = inspect_zip_asset(
            str(asset["browser_download_url"]),
            str(asset["name"]),
            int(asset["size"]),
            max_single_cpk_bytes=max_single_cpk_bytes,
            remaining_budget_bytes=remaining_budget,
            selected_member_names=selected_member_names,
            hash_inner_cpk=hash_inner_cpk,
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
    total_inner_counts = {
        key: sum(int(asset.get(key, 0)) for asset in asset_reports)
        for key in (
            "inner_cpk_count",
            "inner_cpk_parsed_count",
            "inner_cpk_partial_count",
            "inner_cpk_failed_count",
            "inner_cpk_skipped_count",
        )
    }
    return {
        "status": "complete" if total_skipped == 0 and total_failed == 0 and total_partial == 0 else "partial",
        "release_tag": manifest.get("tag_name"),
        "archive_asset_count": len(asset_reports),
        "nested_cpk_member_count": total_cpk_count,
        "nested_cpk_parsed_count": sum(asset["cpk_parsed_count"] for asset in asset_reports),
        "nested_cpk_partial_count": total_partial,
        "nested_cpk_failed_count": total_failed,
        "nested_cpk_skipped_count": total_skipped,
        **{
            "nested_" + key: value
            for key, value in total_inner_counts.items()
        },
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
    parser.add_argument(
        "--asset", action="append", default=None,
        help="Limit to an exact release ZIP/APK name; repeatable.",
    )
    parser.add_argument("--max-single-cpk-mb", type=int, default=MAX_SINGLE_CPK_BYTES // (1024 * 1024))
    parser.add_argument("--max-total-cpk-mb", type=int, default=MAX_TOTAL_CPK_BUDGET_BYTES // (1024 * 1024))
    parser.add_argument(
        "--member", action="append", default=None,
        help="Limit to an exact ZIP member path; repeatable. Supports extensionless STFS payloads.",
    )
    parser.add_argument(
        "--hash-inner-cpk", action="store_true",
        help="Read every inner CPK and compute a SHA-256 while validating STFS block hashes.",
    )
    args = parser.parse_args()
    try:
        selected = set(args.asset) if args.asset else None
        selected_members = set(args.member) if args.member else None
        report = build_inventory(
            fetch_release_manifest(),
            selected,
            max_single_cpk_bytes=args.max_single_cpk_mb * 1024 * 1024,
            max_total_cpk_budget_bytes=args.max_total_cpk_mb * 1024 * 1024,
            selected_member_names=selected_members,
            hash_inner_cpk=args.hash_inner_cpk,
        )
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
        "inner_cpks": report["nested_inner_cpk_count"],
        "inner_cpk_parsed": report["nested_inner_cpk_parsed_count"],
        "inner_cpk_partial": report["nested_inner_cpk_partial_count"],
        "inner_cpk_failed": report["nested_inner_cpk_failed_count"],
        "inner_cpk_skipped": report["nested_inner_cpk_skipped_count"],
        "database_candidates": report["database_path_candidate_count"],
    }, ensure_ascii=False))
    return 0 if report["status"] in ("complete", "partial") else 2


if __name__ == "__main__":
    raise SystemExit(main())
