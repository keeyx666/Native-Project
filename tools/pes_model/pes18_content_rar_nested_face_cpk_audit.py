#!/usr/bin/env python3
"""Audit per-player face CPK directory TOCs nested in content.rar package 16.

The RAR/STFS/parent-CPK layers are treated as untrusted. The parent CPK is
hash-pinned, CPK FileOffset values are resolved through ContentOffset, and
every random-access read is served by the STFS reader (which checks touched
block SHA-1 values). Child payload files are not extracted.
"""
from __future__ import annotations

import argparse
import json
from collections import Counter
from pathlib import Path, PurePosixPath
import subprocess
import sys
import tempfile
from typing import Any

try:
    from .cpk_archive_batch_audit import cpk_members, extract_member, parse_slt_listing
    from .cpk_sparse_utf_inventory import CpkError, has_usable_cpk_directory, inventory_cpk_reader
    from .pes18_x360_database_extract import cpk_entry_absolute_range
    from .stfs_cpk_audit import CONTENT_DLC, TITLE_ID, StfsError, StfsPackage
except ImportError:
    from cpk_archive_batch_audit import cpk_members, extract_member, parse_slt_listing
    from cpk_sparse_utf_inventory import CpkError, has_usable_cpk_directory, inventory_cpk_reader
    from pes18_x360_database_extract import cpk_entry_absolute_range
    from stfs_cpk_audit import CONTENT_DLC, TITLE_ID, StfsError, StfsPackage

EXPECTED_PARENT_CPK_SHA256 = "526136a125954f63d6e122ad506158cb0ba63e9fd936fb609ac54c781d797571"
EXPECTED_PARENT_CPK_SIZE = 1_439_908_184
EXPECTED_FACE_CPK_COUNT = 983
FACE_ROOT = "common/character0/model/character/face/real/"
SOURCE_EXTENSIONS = {".skl", ".ask", ".frig", ".gani", ".mtar", ".mot", ".anim", ".anm"}
SOURCE_TOKENS = (
    "face_skel", "face_anim_skel", "face_render_skel", "face_anim",
    "face/animations/", "foxanim", "animation.bin", "animetable.bin",
    "body_anim_skel", "body_skel", "skeleton", "bone",
)


def classify_source_path(path: str) -> list[str]:
    normalized = path.replace("\\", "/").casefold()
    suffix = PurePosixPath(normalized).suffix.casefold()
    reasons: list[str] = []
    if suffix in SOURCE_EXTENSIONS:
        reasons.append("source_extension")
    for token in SOURCE_TOKENS:
        if token in normalized:
            reasons.append("source_path_token:" + token)
    return sorted(set(reasons))



def _local_file_range_reader(path: Path, file_size: int):
    """Read bounded random ranges from a parent CPK already stream-verified."""
    def read_at(offset: int, length: int) -> bytes:
        if offset < 0 or length < 0 or offset + length > file_size:
            raise CpkError(
                f"local CPK read out of bounds: offset={offset}, length={length}, size={file_size}"
            )
        with path.open("rb") as stream:
            stream.seek(offset)
            data = stream.read(length)
        if len(data) != length:
            raise CpkError(f"short local CPK read: {len(data)}/{length}")
        return data
    return read_at


def build_audit(
    archive: Path,
    output: Path,
    *,
    package_index: int = 16,
    max_child_cpk_bytes: int = 16 * 1024 * 1024,
    max_total_toc_read_bytes: int = 256 * 1024 * 1024,
) -> dict[str, Any]:
    if not archive.is_file():
        raise FileNotFoundError(archive)
    if package_index != 16:
        raise ValueError("this bounded audit is pinned to package index 16")
    if max_child_cpk_bytes <= 0 or max_total_toc_read_bytes <= 0:
        raise ValueError("scan limits must be positive")

    listing = subprocess.run(
        ["7z", "l", "-slt", str(archive)],
        capture_output=True, text=True, check=False,
    )
    if listing.returncode:
        raise RuntimeError("7z RAR listing failed: " + (listing.stderr or listing.stdout)[-2000:])
    members = cpk_members(parse_slt_listing(listing.stdout))
    if len(members) != 36:
        raise RuntimeError(f"expected 36 STFS members, found {len(members)}")
    member = members[package_index]
    if not str(member["path"]).endswith("/16-ELITTEE_SOOCCER.cpk"):
        raise RuntimeError(f"package index 16 path mismatch: {member['path']}")

    with tempfile.TemporaryDirectory(prefix="keeyx-content-rar-face-") as scratch:
        stfs_path = Path(scratch) / "16-ELITTEE_SOOCCER.stfs"
        outer = extract_member(archive, member, stfs_path, max_cpk_bytes=2_500 * 1024 * 1024)
        if outer.get("status") != "verified":
            raise RuntimeError("package 16 outer STFS CRC/size verification failed: " + str(outer))

        with StfsPackage(stfs_path) as package:
            if package.title_id != TITLE_ID or package.content_type != CONTENT_DLC or package.layout != "persistent":
                raise StfsError("package 16 is not the expected persistent PES18 DLC STFS")
            files = [entry for entry in package.entries if not bool(entry.get("directory"))]
            if len(files) != 1:
                raise StfsError(f"expected one inner CPK, found {len(files)}")
            parent = files[0]
            parent_name = str(parent.get("name") or "")
            parent_size = int(parent.get("size") or 0)
            if parent_name != "16-ELITTEE_SOOCCER.cpk" or parent_size != EXPECTED_PARENT_CPK_SIZE:
                raise StfsError(f"package 16 inner CPK identity/size mismatch: {parent_name} {parent_size}")
            # Sequentially stream the non-consecutive STFS entry once. This checks
            # every STFS data-block SHA-1 and pins the complete parent CPK before TOC reads.
            # Random STFS range reads repeatedly walk the block chain from its start;
            # doing that for 983 child CPK offsets is unnecessarily quadratic.
            parent_cpk_path = Path(scratch) / "16-ELITTEE_SOOCCER.cpk"
            parent_materialized = package.stream_entry(parent, parent_cpk_path)
            if (
                parent_materialized.get("size") != parent_size
                or parent_materialized.get("sha256") != EXPECTED_PARENT_CPK_SHA256
            ):
                raise StfsError("package 16 parent CPK SHA-256 does not match the audited source pin")
            parent_read_at = _local_file_range_reader(parent_cpk_path, parent_size)

            # The RAR is no longer needed once package 16 and its inner CPK have
            # been verified and materialized. Keep only the bounded parent CPK.
            archive.unlink(missing_ok=True)

            parent_report = inventory_cpk_reader(
                parent_read_at,
                parent_size, parent_name,
            )
            if not has_usable_cpk_directory(parent_report):
                raise CpkError("package 16 parent CPK directory is not usable")
            header = parent_report["header_values"]
            candidates = [
                row for row in parent_report["directory_entries"]
                if str(row.get("path") or "").casefold().startswith(FACE_ROOT)
                and PurePosixPath(str(row.get("path") or "")).suffix.casefold() == ".cpk"
            ]
            if len(candidates) != EXPECTED_FACE_CPK_COUNT:
                raise CpkError(f"expected {EXPECTED_FACE_CPK_COUNT} per-player face CPKs, found {len(candidates)}")

            total_read = [0]
            child_reports: list[dict[str, Any]] = []
            ext_counts: Counter[str] = Counter()
            matched_paths: list[dict[str, Any]] = []
            nested_child_cpk_paths: list[dict[str, Any]] = []
            parsed = partial = failed = skipped = 0

            for index, row in enumerate(candidates):
                child_path = str(row["path"])
                try:
                    absolute, stored_size, extract_size = cpk_entry_absolute_range(header, row, parent_size)
                    if stored_size != extract_size:
                        skipped += 1
                        child_reports.append({
                            "path": child_path, "status": "skipped_compressed_child",
                            "stored_size": stored_size, "extract_size": extract_size,
                        })
                        continue
                    if stored_size <= 0 or stored_size > max_child_cpk_bytes:
                        skipped += 1
                        child_reports.append({
                            "path": child_path, "status": "skipped_child_size_limit",
                            "stored_size": stored_size, "limit": max_child_cpk_bytes,
                        })
                        continue

                    def read_child_at(offset: int, length: int, base: int = absolute, bound: int = stored_size) -> bytes:
                        if offset < 0 or length < 0 or offset + length > bound:
                            raise CpkError("child CPK read outside declared child bounds")
                        if total_read[0] + length > max_total_toc_read_bytes:
                            raise CpkError("nested face CPK TOC scan byte budget exceeded")
                        total_read[0] += length
                        return parent_read_at(base + offset, length)

                    if read_child_at(0, 4) != b"CPK ":
                        failed += 1
                        child_reports.append({
                            "path": child_path, "status": "no_cpk_magic",
                            "stored_size": stored_size, "absolute_offset": absolute,
                        })
                        continue

                    child = inventory_cpk_reader(read_child_at, stored_size, child_path)
                    if not has_usable_cpk_directory(child):
                        partial += 1
                        child_reports.append({
                            "path": child_path, "status": "partial",
                            "stored_size": stored_size, "absolute_offset": absolute,
                            "directory_entry_count": child.get("directory_entry_count"),
                            "unresolved_toc_packets": (child.get("directory_table_validation") or {}).get("unresolved_toc_packets", []),
                        })
                        continue

                    parsed += 1
                    child_exts: Counter[str] = Counter()
                    child_matches = []
                    child_nested = []
                    for entry in child.get("directory_entries", []):
                        path = str(entry.get("path") or "").replace("\\", "/")
                        suffix = PurePosixPath(path).suffix.casefold() or "<no-extension>"
                        child_exts[suffix] += 1
                        ext_counts[suffix] += 1
                        reasons = classify_source_path(path)
                        if suffix == ".cpk":
                            child_nested.append(path)
                            child_nested_cpk_paths.append({"face_cpk": child_path, "path": path})
                        if reasons:
                            match = {
                                "face_cpk": child_path, "path": path, "extension": suffix,
                                "file_size": entry.get("file_size"), "extract_size": entry.get("extract_size"),
                                "file_offset": entry.get("file_offset"), "id": entry.get("id"),
                                "reasons": reasons,
                            }
                            child_matches.append(match)
                            matched_paths.append(match)

                    child_reports.append({
                        "path": child_path, "status": "parsed",
                        "stored_size": stored_size, "absolute_offset": absolute,
                        "directory_entry_count": child.get("directory_entry_count"),
                        "extension_counts": dict(sorted(child_exts.items())),
                        "source_path_match_count": len(child_matches),
                        "nested_cpk_count": len(child_nested),
                    })
                except Exception as exc:
                    failed += 1
                    child_reports.append({
                        "path": child_path, "status": "failed",
                        "file_size": row.get("file_size"), "error": str(exc)[:500],
                    })

            status = "complete" if parsed == len(candidates) and partial == 0 and failed == 0 and skipped == 0 else "partial"
            return {
                "format": "keeyx-pes18-content-rar-nested-face-cpk-audit-v1",
                "source_archive": str(archive),
                "source_package_index": package_index,
                "source_outer_stfs": {
                    "archive_member": member["path"], "size": outer.get("extracted_size"),
                    "crc32": outer.get("extracted_crc32"), "sha256": outer.get("sha256"),
                    "title_id": f"0x{package.title_id:08X}", "layout": package.layout,
                },
                "parent_cpk": {
                    "name": parent_name, "size": parent_size, "sha256": parent_materialized["sha256"],
                    "cpk_mode": header.get("CpkMode"), "content_offset": header.get("ContentOffset"),
                    "enable_file_crc": bool(header.get("EnableFileCrc")),
                    "nested_face_cpk_count": len(candidates),
                },
                "scan": {
                    "status": status, "child_parsed": parsed, "child_partial": partial,
                    "child_failed": failed, "child_skipped": skipped,
                    "stfs_data_block_sha1_checked_on_parent_cpk_sequential_materialization": True,
                    "parent_cpk_sha256_verified_before_random_toc_reads": True,
                    "nested_child_cpk_file_crc_checked": False,
                    "directory_payloads_extracted": False,
                    "range_bytes_read": total_read[0],
                    "range_read_budget": max_total_toc_read_bytes,
                    "aggregate_child_extension_counts": dict(sorted(ext_counts.items())),
                    "skeleton_animation_path_match_count": len(matched_paths),
                    "nested_child_cpk_path_count": len(nested_child_cpk_paths),
                },
                "skeleton_animation_path_matches": matched_paths,
                "nested_child_cpk_paths": nested_child_cpk_paths,
                "children": child_reports,
                "limitations": [
                    "Only child CPK headers and their directory TOC metadata were read.",
                    "Child CPK per-entry CRI File CRC was not recomputed; the complete parent CPK was sequentially materialized with STFS block SHA-1 checks and its pinned SHA-256 verified before local TOC reads.",
                    "No child CPK payload entry was extracted or semantically decoded.",
                    "The scan covers package 16's 983 per-player face CPKs, not the unresolved top-level CPK index 3.",
                ],
            }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--archive", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--package-index", type=int, default=16)
    parser.add_argument("--max-child-cpk-mb", type=int, default=16)
    parser.add_argument("--max-total-toc-read-mb", type=int, default=256)
    args = parser.parse_args()
    report = build_audit(
        args.archive, args.output,
        package_index=args.package_index,
        max_child_cpk_bytes=args.max_child_cpk_mb * 1024 * 1024,
        max_total_toc_read_bytes=args.max_total_toc_read_mb * 1024 * 1024,
    )
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps(report["scan"], ensure_ascii=False), flush=True)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
