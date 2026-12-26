#!/usr/bin/env python3
"""Probe and selectively extract model/rig/texture candidates from PES18 content.rar.

The outer RAR and each inner Xbox STFS package are treated as untrusted input.
Only bounded, uncompressed CPK entries with a supported path/extension are saved.
WESYS payload decoding and MODEL geometry validation are separate follow-up steps.
"""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path, PurePosixPath
import sys
import tempfile
import subprocess
from collections import Counter

MIB = 1024 * 1024
GIB = 1024 * MIB

ROLE_EXTENSIONS = {
    ".model": "mesh_model",
    ".fmdl": "fmdl_mesh",
    ".skl": "skeleton",
    ".ask": "skeleton_asset",
    ".frig": "skeleton_container",
    ".gani": "animation_clip",
    ".mtar": "animation_archive",
    ".mtl": "material",
    ".dds": "texture_dds",
    ".ftex": "texture_ftex",
    ".tga": "texture_image",
    ".png": "texture_image",
    ".mot": "animation",
    ".anm": "animation",
    ".mtn": "animation",
    ".anim": "animation",
    ".bin": "binary_character_candidate",
    ".dat": "binary_character_candidate",
    ".geom": "geometry_companion",
    ".hkx": "animation_or_physics",
    ".xml": "model_metadata",
    ".json": "model_or_animation_metadata",
    ".irv": "character_auxiliary",
    ".lmn": "character_auxiliary",
}
CHARACTER_PATH_TERMS = (
    "player", "character", "body", "face", "head", "arm", "leg",
    "skeleton", "bone", "rig", "mesh", "motion", "animation", "anim",
    "pose", "uniform", "boot", "hair", "skin", "model",
)


def safe_asset_path(value: str) -> str:
    if not value or "\x00" in value or "\\" in value:
        raise ValueError("unsafe model asset path")
    path = PurePosixPath(value)
    if path.is_absolute() or any(part in ("", ".", "..") for part in path.parts):
        raise ValueError("unsafe model asset path")
    if path.as_posix() != value:
        raise ValueError("non-canonical model asset path")
    return value


def classify_asset_path(path: str) -> list[str]:
    normalized = path.replace("\\", "/").strip("/").lower()
    suffix = PurePosixPath(normalized).suffix.lower()
    role = ROLE_EXTENSIONS.get(suffix)
    if role is None:
        return []
    if suffix in {".bin", ".dat", ".xml", ".json", ".irv", ".lmn", ".geom", ".hkx"} and not any(
        term in normalized for term in CHARACTER_PATH_TERMS
    ):
        return []
    return [role]


def asset_candidate_priority(path: str) -> int:
    """Prioritize source-authoritative face/body rig and clip assets before bulk meshes."""
    normalized = path.replace("\\", "/").casefold()
    suffix = PurePosixPath(normalized).suffix
    if "/face/characterassets/" in normalized and suffix in {".ask", ".frig", ".skl"}:
        return 0
    if "/face/animations/" in normalized and suffix == ".gani":
        return 1
    if "/mbinfo/" in normalized and suffix in {".bin", ".xml", ".json"}:
        return 2
    if "/body/characterassets/" in normalized and suffix in {".ask", ".frig", ".skl"}:
        return 3
    if "/body/" in normalized and suffix == ".mtar":
        return 4
    if suffix in {".ask", ".frig", ".skl"}:
        return 5
    if suffix in {".gani", ".mtar", ".mot", ".anm", ".mtn", ".anim"}:
        return 6
    role_order = {
        "mesh_model": 10, "fmdl_mesh": 11, "geometry_companion": 12,
        "material": 20, "texture_dds": 21, "texture_ftex": 22,
        "texture_image": 23, "binary_character_candidate": 30,
        "model_metadata": 31, "model_or_animation_metadata": 32,
        "character_auxiliary": 33, "animation_or_physics": 7,
    }
    roles = classify_asset_path(path)
    return min((role_order.get(role, 99) for role in roles), default=99) + 100


def verify_inner_cpk_file_crc(
    stored_payload: bytes, toc_crc: Any, crc_enabled: bool
) -> dict[str, Any]:
    """Verify the CRI FileSize-seeded CRC for one stored inner-CPK entry."""
    if not crc_enabled:
        return {"enabled": False, "status": "disabled_not_required"}
    if not isinstance(toc_crc, int):
        return {"enabled": True, "status": "missing_toc_crc"}
    try:
        from tools.pes_model.pes18_x360_database_extract import cri_cpk_file_crc32
    except ModuleNotFoundError as exc:
        if exc.name not in ("tools", "tools.pes_model"):
            raise
        # Direct script execution sets sys.path to tools/pes_model, not the repo root.
        module_dir = str(Path(__file__).resolve().parent)
        if module_dir not in sys.path:
            sys.path.insert(0, module_dir)
        from pes18_x360_database_extract import cri_cpk_file_crc32
    actual_crc = cri_cpk_file_crc32(stored_payload)
    return {
        "enabled": True,
        "status": "matched" if actual_crc == toc_crc else "mismatch",
        "expected": f"{toc_crc:08X}",
        "actual": f"{actual_crc:08X}",
    }


def extract_candidate_cpk_payload(
    stored_payload: bytes,
    *,
    stored_size: int,
    extract_size: int,
    max_output_size: int,
) -> tuple[bytes, str]:
    """Extract raw or CRILAYLA CPK candidate bytes with a strict output cap."""
    try:
        from tools.pes_model.crilayla import CrilaylaError, extract_cpk_payload
    except ModuleNotFoundError as exc:
        if exc.name not in ("tools", "tools.pes_model"):
            raise
        module_dir = str(Path(__file__).resolve().parent)
        if module_dir not in sys.path:
            sys.path.insert(0, module_dir)
        from crilayla import CrilaylaError, extract_cpk_payload

    return extract_cpk_payload(
        stored_payload,
        stored_size=stored_size,
        extract_size=extract_size,
        max_output_size=max_output_size,
    )


def is_cpk_directory_table(table: dict) -> bool:
    """Return true only for a real CPK filename directory, not ETOC/ITOC/GTOC metadata."""
    table_name = str(table.get("table_name", "")).casefold()
    raw_columns = table.get("columns", [])
    column_names: set[str] = set()
    if isinstance(raw_columns, (list, tuple)):
        for column in raw_columns:
            if isinstance(column, str):
                column_names.add(column)
            elif isinstance(column, dict):
                name = column.get("name")
                if isinstance(name, str):
                    column_names.add(name)
    rows = table.get("rows", [])
    required = {"FileName", "FileOffset", "FileSize", "ExtractSize"}
    if "toc" not in table_name or not required.issubset(column_names):
        return False
    return isinstance(rows, list) and any(
        isinstance(row, dict)
        and isinstance(row.get("FileName"), str)
        and bool(row["FileName"])
        for row in rows
    )


def classify_prefix(prefix: bytes) -> str:
    if len(prefix) >= 8 and prefix[3:8] == b"WESYS":
        return "WESYS"
    if prefix.startswith(b"MODEL"):
        return "MODEL"
    if prefix.startswith(b"DDS "):
        return "DDS"
    if prefix.startswith(b"FTEX"):
        return "FTEX"
    if prefix.startswith(b"FMDL"):
        return "FMDL"
    if prefix.startswith(b"CPK "):
        return "CPK"
    return "unknown"


def build_cpk_asset_candidates(read_at, file_size: int) -> tuple[dict, list[dict], list[dict]]:
    """Read CPK header and directory UTF tables, returning candidate payload metadata."""
    from cpk_sparse_utf_inventory import PACKETS, read_utf_packet

    if file_size < 16:
        raise ValueError("inner CPK is shorter than a packet header")
    header, _ = read_utf_packet(read_at, 0, b"CPK ", file_size)
    if header.get("table_name") != "CpkHeader" or not header.get("rows"):
        raise ValueError("inner CPK has no valid CpkHeader row")
    values = header["rows"][0]
    directory_tables = []
    diagnostics = []

    for offset_key, tag, label in PACKETS:
        offset = values.get(offset_key)
        if not isinstance(offset, int) or offset <= 0 or offset in (0xFFFFFFFF, 0xFFFFFFFFFFFFFFFF):
            continue
        if offset + 16 > file_size:
            continue
        size_key = offset_key.replace("Offset", "Size")
        declared_size = values.get(size_key)
        try:
            table, _ = read_utf_packet(
                read_at,
                offset,
                tag,
                file_size,
                declared_payload_size=declared_size if isinstance(declared_size, int) else None,
            )
        except Exception as exc:
            diagnostic = {"kind": label, "offset": offset, "declared_size": declared_size,
                          "error": str(exc)[:500]}
            try:
                diagnostic["packet_header_hex"] = read_at(offset, min(16, file_size - offset)).hex()
                preview_size = min(128, file_size - offset - 16)
                if preview_size > 0:
                    diagnostic["payload_prefix_hex"] = read_at(offset + 16, preview_size).hex()
            except Exception as read_exc:
                diagnostic["preview_error"] = str(read_exc)[:300]
            diagnostics.append(diagnostic)
            continue
        if is_cpk_directory_table(table):
            directory_tables.append(table)
        else:
            diagnostics.append({
                "kind": label,
                "offset": offset,
                "table_name": table.get("table_name"),
                "row_count": len(table.get("rows", [])),
                "note": "packet parsed but does not contain a complete CPK file-directory schema",
            })

    if not directory_tables:
        raise ValueError(
            "no valid CPK file-directory TOC found; ETOC/ITOC/GTOC metadata "
            "tables are not a substitute for FileName/FileOffset/FileSize/ExtractSize rows"
        )

    candidates = []
    seen = set()
    for table in directory_tables:
        if "toc" not in str(table.get("table_name", "")).lower():
            continue
        for row in table.get("rows", []):
            filename = row.get("FileName", "")
            dirname = row.get("DirName", "")
            if not filename:
                continue
            path = (str(dirname).strip("/") + "/" if dirname else "") + str(filename)
            roles = classify_asset_path(path)
            if not roles:
                continue
            try:
                safe_asset_path(path)
            except ValueError:
                continue
            stored = row.get("FileSize")
            unpacked = row.get("ExtractSize")
            relative = row.get("FileOffset")
            entry_id = row.get("ID")
            key = (path, relative, entry_id)
            if key in seen:
                continue
            seen.add(key)
            candidates.append({
                "path": path,
                "roles": roles,
                "extension": PurePosixPath(path).suffix.lower(),
                "stored_size": stored,
                "extract_size": unpacked,
                "relative_offset": relative,
                "id": entry_id,
                "toc_crc": row.get("CRC"),
                "scan_priority": asset_candidate_priority(path),
            })
    candidates.sort(key=lambda row: (
        row["scan_priority"], row["path"].casefold(), row.get("id") or 0
    ))
    return values, candidates, diagnostics


def inspect_package(
    package_path: Path,
    archive_path: str,
    package_index: int,
    asset_output: Path,
    max_file_bytes: int,
    max_package_bytes: int,
    total_budget: dict[str, int],
    max_candidates: int,
) -> dict:
    sys.path.insert(0, str(Path(__file__).resolve().parent))
    from stfs_cpk_audit import StfsPackage, TITLE_ID, CONTENT_DLC

    package_report = {
        "package_index": package_index,
        "archive_path": archive_path,
        "status": "failed",
        "candidate_count": 0,
        "raw_extracted_count": 0,
        "raw_extracted_bytes": 0,
        "candidates": [],
    }
    package_out = asset_output / f"{package_index:02d}"
    package_used = 0

    with StfsPackage(package_path) as package:
        if package.title_id != TITLE_ID:
            raise ValueError(f"wrong PES18 title ID 0x{package.title_id:08X}")
        if package.content_type != CONTENT_DLC:
            raise ValueError(f"unexpected STFS content type 0x{package.content_type:X}")
        if package.layout != "persistent":
            raise ValueError(f"unsupported STFS layout {package.layout}")
        files = [entry for entry in package.entries if not entry["directory"]]
        if len(files) != 1:
            raise ValueError(f"expected exactly one inner CPK, found {len(files)}")
        inner = files[0]
        inner_name = str(inner["name"])
        inner_size = int(inner["size"])
        package_report.update({
            "stfs_status": "verified",
            "stfs_title_id": f"0x{package.title_id:08X}",
            "stfs_display_name": package.display_name,
            "inner_cpk_name": inner_name,
            "inner_cpk_size": inner_size,
        })
        if not inner_name.lower().endswith(".cpk"):
            package_report.update({
                "status": "cpk_toc_partial",
                "cpk_toc_error": f"inner STFS payload is not CPK: {inner_name}",
            })
            return package_report

        def read_cpk(offset: int, length: int) -> bytes:
            return package.read_entry_range(inner, offset, length)

        try:
            header, candidates, packet_diagnostics = build_cpk_asset_candidates(read_cpk, inner_size)
        except Exception as exc:
            package_report.update({
                "status": "cpk_toc_partial",
                "cpk_toc_error": str(exc)[:1000],
            })
            try:
                package_report["cpk_header_probe_hex"] = read_cpk(0, min(256, inner_size)).hex()
            except Exception as read_exc:
                package_report["cpk_header_probe_error"] = str(read_exc)[:300]
            return package_report
        content_offset = header.get("ContentOffset")
        toc_offset = header.get("TocOffset")
        if (
            not isinstance(content_offset, int) or not isinstance(toc_offset, int)
            or content_offset < 0 or toc_offset < 0
            or content_offset >= inner_size or toc_offset >= inner_size
        ):
            package_report.update({
                "status": "cpk_toc_partial",
                "cpk_toc_error": "CPK ContentOffset/TocOffset are missing or outside the inner CPK",
            })
            return package_report
        # This offset convention is also used by the project's existing bounded CPK
        # body extractor. The resolved base is stored in every extraction record.
        content_base = min(content_offset, toc_offset)
        package_report.update({
            "status": "parsed",
            "stfs_title_id": f"0x{package.title_id:08X}",
            "stfs_display_name": package.display_name,
            "inner_cpk_name": inner_name,
            "inner_cpk_size": inner_size,
            "cpk_content_offset": content_offset,
            "cpk_toc_offset": toc_offset,
            "cpk_content_base_used": content_base,
            "candidate_count": len(candidates),
            "cpk_packet_diagnostics": packet_diagnostics,
        })

        for candidate_index, candidate in enumerate(candidates[:max_candidates]):
            row = dict(candidate)
            stored = row.get("stored_size")
            unpacked = row.get("extract_size")
            relative = row.get("relative_offset")
            if not all(isinstance(v, int) and v >= 0 for v in (stored, unpacked, relative)):
                row["status"] = "invalid_directory_metadata"
                package_report["candidates"].append(row)
                continue
            absolute = content_base + relative
            row["absolute_offset"] = absolute
            if absolute + stored > inner_size:
                row["status"] = "out_of_bounds"
                package_report["candidates"].append(row)
                continue
            if stored <= 0:
                row["status"] = "empty"
                package_report["candidates"].append(row)
                continue
            try:
                prefix = read_cpk(absolute, min(32, stored))
            except Exception as exc:
                row["status"] = "prefix_read_failed"
                row["error"] = str(exc)[:300]
                package_report["candidates"].append(row)
                continue
            row["prefix_hex"] = prefix.hex()
            row["prefix_class"] = classify_prefix(prefix)

            if stored > max_file_bytes:
                row["status"] = "over_file_size_limit"
                package_report["candidates"].append(row)
                continue
            if package_used + stored > max_package_bytes:
                row["status"] = "over_package_size_budget"
                package_report["candidates"].append(row)
                continue
            if total_budget["used"] + stored > total_budget["limit"]:
                row["status"] = "over_archive_size_budget"
                package_report["candidates"].append(row)
                continue

            cpk_crc_enabled = bool(header.get("EnableFileCrc"))
            try:
                payload = read_cpk(absolute, stored)
            except Exception as exc:
                row["status"] = "payload_read_failed"
                row["error"] = str(exc)[:300]
                package_report["candidates"].append(row)
                continue
            if len(payload) != stored:
                row["status"] = "short_read"
                package_report["candidates"].append(row)
                continue

            package_used += stored
            total_budget["used"] += stored
            row["cpk_file_crc"] = verify_inner_cpk_file_crc(
                payload, row.get("toc_crc"), cpk_crc_enabled
            )
            if cpk_crc_enabled and row["cpk_file_crc"].get("status") != "matched":
                row["status"] = "cpk_file_crc_rejected"
                package_report["candidates"].append(row)
                continue
            try:
                decoded, codec = extract_candidate_cpk_payload(
                    payload,
                    stored_size=stored,
                    extract_size=unpacked,
                    max_output_size=max_file_bytes,
                )
            except Exception as exc:
                row.update({
                    "status": "cpk_payload_decode_rejected",
                    "stored_sha256": hashlib.sha256(payload).hexdigest(),
                    "decode_error": str(exc)[:500],
                })
                package_report["candidates"].append(row)
                continue

            decoded_total = int(total_budget.get("decoded_used", 0))
            decoded_limit = int(total_budget.get("decoded_limit", total_budget["limit"]))
            if decoded_total + len(decoded) > decoded_limit:
                row["status"] = "over_archive_decoded_size_budget"
                package_report["candidates"].append(row)
                continue
            total_budget["decoded_used"] = decoded_total + len(decoded)

            destination = package_out / f"{candidate_index:05d}" / PurePosixPath(row["path"])
            destination.parent.mkdir(parents=True, exist_ok=True)
            destination.write_bytes(decoded)
            stored_digest = hashlib.sha256(payload).hexdigest()
            decoded_digest = hashlib.sha256(decoded).hexdigest()
            row.update({
                "status": "extracted_raw" if codec == "raw" else "extracted_crilayla",
                "cpk_codec": codec,
                "stored_sha256": stored_digest,
                "decoded_sha256": decoded_digest,
                "decoded_size": len(decoded),
                "output": str(destination),
            })
            package_report["raw_extracted_count"] += 1
            package_report["raw_extracted_bytes"] += len(decoded)
            package_report["candidates"].append(row)

        package_report["candidates_truncated"] = len(candidates) > max_candidates
        package_report["raw_asset_output_dir"] = str(package_out)
        return package_report


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--archive", type=Path, required=True)
    parser.add_argument("--asset-output", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--expected-count", type=int, default=36)
    parser.add_argument("--max-cpk-gb", type=float, default=2.5)
    parser.add_argument("--max-file-mb", type=int, default=128)
    parser.add_argument("--max-package-mb", type=int, default=256)
    parser.add_argument("--max-total-mb", type=int, default=1024)
    parser.add_argument("--max-total-decoded-mb", type=int, default=1024)
    parser.add_argument("--max-candidates-per-package", type=int, default=4000)
    args = parser.parse_args()

    if not args.archive.is_file():
        raise SystemExit(f"RAR archive not found: {args.archive}")
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.asset_output.mkdir(parents=True, exist_ok=True)

    from cpk_archive_batch_audit import parse_slt_listing, cpk_members, extract_member

    listing = subprocess.run(
        ["7z", "l", "-slt", str(args.archive)],
        capture_output=True,
        text=True,
        check=False,
    )
    if listing.returncode != 0:
        raise SystemExit(f"7z listing failed: {(listing.stderr or listing.stdout)[-1000:]}")
    members = cpk_members(parse_slt_listing(listing.stdout))
    if len(members) != args.expected_count:
        raise SystemExit(f"Expected {args.expected_count} STFS CPKs, found {len(members)}")

    max_cpk_bytes = int(args.max_cpk_gb * GIB)
    max_file_bytes = args.max_file_mb * MIB
    max_package_bytes = args.max_package_mb * MIB
    total_budget = {
        "used": 0,
        "limit": args.max_total_mb * MIB,
        "decoded_used": 0,
        "decoded_limit": args.max_total_decoded_mb * MIB,
    }
    report = {
        "source_archive": str(args.archive),
        "expected_package_count": args.expected_count,
        "listed_package_count": len(members),
        "raw_candidate_files_extracted": 0,
        "raw_candidate_bytes_extracted": 0,
        "decoded_candidate_bytes": 0,
        "decoded_candidate_files": 0,
        "max_file_bytes": max_file_bytes,
        "max_package_bytes": max_package_bytes,
        "max_archive_candidate_bytes": total_budget["limit"],
        "max_archive_decoded_bytes": total_budget["decoded_limit"],
        "outer_packages_crc_verified_count": 0,
        "stfs_packages_verified_count": 0,
        "inner_cpk_toc_parsed_count": 0,
        "packages": [],
        "limitations": [
            "Candidate paths and extensions are discovery hints, not proof of mesh/rig semantics.",
            "Raw CPK entries are saved directly; verified CRILAYLA entries are decoded under per-file and total output caps. Other codecs remain rejected.",
            "WESYS wrappers are preserved raw and must pass strict zlib/EOF checks before decoded model use.",
            "A validated MODEL structure is not enough to establish anatomical torso geometry or production compatibility.",
            "No source data is copied into Android production assets.",
        ],
    }

    with tempfile.TemporaryDirectory(prefix="keeyx-content-rar-model-probe-") as tmp:
        tmpdir = Path(tmp)
        for index, member in enumerate(members):
            outer_path = tmpdir / f"{index:02d}.stfs"
            extracted = extract_member(args.archive, member, outer_path, max_cpk_bytes)
            if extracted.get("status") != "verified":
                report["packages"].append({
                    "package_index": index,
                    "archive_path": member["path"],
                    "status": "outer_package_verification_failed",
                    "outer_package": extracted,
                    "stfs_status": "not_run",
                })
                continue
            report["outer_packages_crc_verified_count"] += 1
            try:
                package = inspect_package(
                    outer_path, str(member["path"]), index, args.asset_output,
                    max_file_bytes, max_package_bytes, total_budget,
                    args.max_candidates_per_package,
                )
                package["outer_package_sha256"] = extracted.get("sha256")
                package["outer_package_size"] = extracted.get("extracted_size")
                report["packages"].append(package)
                if package.get("stfs_status") == "verified":
                    report["stfs_packages_verified_count"] += 1
                if package.get("status") == "parsed":
                    report["inner_cpk_toc_parsed_count"] += 1
            except Exception as exc:
                report["packages"].append({
                    "package_index": index,
                    "archive_path": member["path"],
                    "status": "package_probe_failed",
                    "stfs_status": "failed_or_unresolved",
                    "error": str(exc)[:1000],
                })
            summary = report["packages"][-1]
            report["raw_candidate_files_extracted"] += int(summary.get("raw_extracted_count", 0))
            report["raw_candidate_bytes_extracted"] += int(summary.get("raw_extracted_bytes", 0))
            report["decoded_candidate_files"] += int(summary.get("raw_extracted_count", 0))
            report["decoded_candidate_bytes"] += int(summary.get("raw_extracted_bytes", 0))
            print(json.dumps({
                "package": index,
                "path": member["path"],
                "status": summary.get("status"),
                "candidates": summary.get("candidate_count", 0),
                "raw_extracted": summary.get("raw_extracted_count", 0),
                "raw_bytes": summary.get("raw_extracted_bytes", 0),
                "archive_budget_used": total_budget["used"],
                "archive_decoded_budget_used": total_budget["decoded_used"],
            }), flush=True)

    report["archive_candidate_budget_used"] = total_budget["used"]
    report["archive_decoded_budget_used"] = total_budget["decoded_used"]
    report["audit_status"] = (
        "complete"
        if len(report["packages"]) == args.expected_count
        and report["outer_packages_crc_verified_count"] == args.expected_count
        and report["stfs_packages_verified_count"] == args.expected_count
        and report["inner_cpk_toc_parsed_count"] == args.expected_count
        else "partial"
    )
    role_counts = Counter(
        role for package in report["packages"]
        for row in package.get("candidates", [])
        for role in row.get("roles", [])
    )
    prefix_counts = Counter(
        row.get("prefix_class")
        for package in report["packages"]
        for row in package.get("candidates", [])
        if row.get("prefix_class")
    )
    report["role_counts"] = dict(sorted(role_counts.items()))
    report["prefix_class_counts"] = dict(sorted(prefix_counts.items()))
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({
        "audit_status": report["audit_status"],
        "packages": len(report["packages"]),
        "raw_candidate_files_extracted": report["raw_candidate_files_extracted"],
        "raw_candidate_bytes_extracted": report["raw_candidate_bytes_extracted"],
        "outer_packages_crc_verified_count": report["outer_packages_crc_verified_count"],
        "stfs_packages_verified_count": report["stfs_packages_verified_count"],
        "inner_cpk_toc_parsed_count": report["inner_cpk_toc_parsed_count"],
        "role_counts": report["role_counts"],
        "prefix_class_counts": report["prefix_class_counts"],
        "output": str(args.output),
    }), flush=True)
    # Outer integrity failures remain visible and fatal; model decode issues do not
    # prevent the independent audit from reporting partial candidate coverage.
    # Preserve follow-on audits when the outer STFS packages are all valid but an
    # inner TOC is only partially understood. Source-integrity failures remain fatal.
    return 0 if (
        len(report["packages"]) == args.expected_count
        and report["outer_packages_crc_verified_count"] == args.expected_count
        and report["stfs_packages_verified_count"] == args.expected_count
    ) else 2


if __name__ == "__main__":
    raise SystemExit(main())
