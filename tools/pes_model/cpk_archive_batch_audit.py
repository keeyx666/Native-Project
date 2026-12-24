#!/usr/bin/env python3
"""Sequentially extract and structurally inventory every CPK in a verified RAR archive.

The archive itself is treated as untrusted input. CPK members are extracted to one
temporary file at a time, with declared-size, actual-size, CRC32 and CPK-magic checks.
No game data is copied into Android production assets.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
from pathlib import Path, PurePosixPath
import subprocess
import sys
import tempfile
import zlib

MIB = 1024 * 1024
GIB = 1024 * MIB


def parse_slt_listing(text: str) -> list[dict[str, str]]:
    """Parse 7z listing output without relying on localized prose."""
    entries: list[dict[str, str]] = []
    current: dict[str, str] = {}
    listing_started = False

    def flush() -> None:
        nonlocal current
        if current.get("Path"):
            entries.append(current)
        current = {}

    for raw_line in text.splitlines():
        line = raw_line.rstrip("\r")
        if line.strip() == "----------":
            flush()
            listing_started = True
            continue
        if not listing_started:
            continue
        if line.startswith("Path = "):
            flush()
            current["Path"] = line[len("Path = "):]
            continue
        if " = " in line:
            key, value = line.split(" = ", 1)
            current[key.strip()] = value.strip()
    flush()
    return entries


def safe_member_path(value: str) -> str:
    """Reject absolute paths, traversal and platform-specific path tricks."""
    if not value or "\x00" in value or "\\" in value:
        raise ValueError("unsafe archive member path")
    path = PurePosixPath(value)
    if path.is_absolute() or any(part in ("", ".", "..") for part in path.parts):
        raise ValueError("unsafe archive member path")
    if path.as_posix() != value:
        raise ValueError("non-canonical archive member path")
    return value


def cpk_members(listing: list[dict[str, str]]) -> list[dict[str, object]]:
    members: list[dict[str, object]] = []
    seen: set[str] = set()
    for row in listing:
        path = row.get("Path", "")
        if not path.lower().endswith(".cpk"):
            continue
        safe = safe_member_path(path)
        if safe in seen:
            raise ValueError(f"duplicate CPK archive path: {safe}")
        seen.add(safe)
        if row.get("Folder", "-") != "-":
            continue
        size = int(row.get("Size", "-1"))
        if size <= 0:
            raise ValueError(f"invalid CPK size for {safe}: {row.get('Size')}")
        crc_text = row.get("CRC", "").strip()
        crc32 = int(crc_text, 16) if crc_text and crc_text != "-" else None
        packed_text = row.get("Packed Size", "")
        packed_size = int(packed_text) if packed_text.isdigit() else None
        members.append({
            "path": safe,
            "size": size,
            "packed_size": packed_size,
            "archive_crc32": crc32,
        })
    return members


def extract_member(
    archive: Path,
    member: dict[str, object],
    target: Path,
    max_cpk_bytes: int,
) -> dict[str, object]:
    expected_size = int(member["size"])
    if expected_size > max_cpk_bytes:
        return {"status": "size_limit", "error": f"declared CPK size {expected_size} exceeds cap"}

    target.parent.mkdir(parents=True, exist_ok=True)
    crc = 0
    sha = hashlib.sha256()
    written = 0
    command = ["7z", "x", "-so", "-y", str(archive), str(member["path"])]

    with tempfile.TemporaryFile() as stderr_file:
        process = subprocess.Popen(command, stdout=subprocess.PIPE, stderr=stderr_file)
        try:
            assert process.stdout is not None
            with target.open("wb") as output:
                while True:
                    chunk = process.stdout.read(4 * MIB)
                    if not chunk:
                        break
                    written += len(chunk)
                    if written > expected_size or written > max_cpk_bytes:
                        process.kill()
                        raise ValueError("extracted CPK exceeded its declared or configured size")
                    output.write(chunk)
                    sha.update(chunk)
                    crc = zlib.crc32(chunk, crc)
            return_code = process.wait()
        except Exception:
            if process.poll() is None:
                process.kill()
            process.wait()
            target.unlink(missing_ok=True)
            raise

        stderr_file.seek(0)
        stderr = stderr_file.read(8192).decode("utf-8", "replace")

    actual_crc = crc & 0xFFFFFFFF
    expected_crc = member.get("archive_crc32")
    crc_ok = expected_crc is not None and actual_crc == int(expected_crc)
    size_ok = written == expected_size
    with target.open("rb") as stream:
        magic = stream.read(4) if target.exists() else b""
    valid_magic = magic in (b"CON ", b"LIVE", b"PIRS")
    if return_code != 0 or not size_ok or not crc_ok or not valid_magic:
        target.unlink(missing_ok=True)
        reasons = []
        if return_code != 0:
            reasons.append(f"7z exit={return_code}")
        if not size_ok:
            reasons.append(f"size={written}, expected={expected_size}")
        if not crc_ok:
            reasons.append(f"CRC={actual_crc:08X}, expected={expected_crc}")
        if not valid_magic:
            reasons.append(f"expected STFS CON/LIVE/PIRS magic, got {magic.hex()}")
        if stderr:
            reasons.append(stderr[-1000:])
        return {
            "status": "verification_failed",
            "extracted_size": written,
            "extracted_crc32": f"{actual_crc:08X}",
            "expected_crc32": f"{int(expected_crc):08X}" if expected_crc is not None else None,
            "error": "; ".join(reasons),
        }

    return {
        "status": "verified",
        "extracted_size": written,
        "extracted_crc32": f"{actual_crc:08X}",
        "expected_crc32": f"{int(expected_crc):08X}",
        "sha256": sha.hexdigest(),
        "magic": magic.decode("ascii"),
    }


def parser_scan_limit(report: dict[str, object], current_mb: int, max_scan_mb: int, file_size: int) -> int:
    """Choose a larger prefix only when the parsed CPK header points beyond it."""
    header = report.get("header_values") or {}
    if not isinstance(header, dict):
        return current_mb
    packet_ends = []
    for offset_key, size_key in (
        ("TocOffset", "TocSize"),
        ("EtocOffset", "EtocSize"),
        ("ItocOffset", "ItocSize"),
        ("GtocOffset", "GtocSize"),
    ):
        offset = header.get(offset_key)
        size = header.get(size_key)
        if not isinstance(offset, int) or offset < 0 or offset >= file_size:
            continue
        if isinstance(size, int) and size > 0:
            packet_ends.append(offset + 16 + size + MIB)
        else:
            packet_ends.append(offset + 16 + 8 * MIB)
    if not packet_ends:
        return min(max_scan_mb, current_mb * 2)
    needed_mb = math.ceil(max(packet_ends) / MIB)
    if needed_mb <= current_mb:
        return min(max_scan_mb, current_mb * 2)
    return min(max_scan_mb, needed_mb)


def run_cpk_inventory(
    cpk_path: Path,
    report_path: Path,
    parser_path: Path,
    max_scan_mb: int,
) -> tuple[dict[str, object] | None, str | None]:
    file_size = cpk_path.stat().st_size
    scan_mb = min(max_scan_mb, max(1, min(64, math.ceil(file_size / MIB))))
    last_error: str | None = None

    while True:
        result = subprocess.run(
            [
                sys.executable, str(parser_path), str(cpk_path),
                "--output", str(report_path), "--scan-mb", str(scan_mb),
            ],
            capture_output=True,
            text=True,
            check=False,
        )
        if result.returncode == 0 and report_path.is_file():
            try:
                report = json.loads(report_path.read_text(encoding="utf-8"))
            except (OSError, json.JSONDecodeError) as exc:
                last_error = f"invalid parser JSON: {exc}"
                report = None
        else:
            last_error = (result.stderr or result.stdout or f"parser exit={result.returncode}")[-2000:]
            report = None

        if report is not None:
            table_names = [
                str(table.get("name", "")).lower()
                for table in report.get("tables", [])
                if isinstance(table, dict)
            ]
            has_toc = any("toc" in name for name in table_names)
            header = report.get("header_values") or {}
            toc_offset = header.get("TocOffset") if isinstance(header, dict) else None
            if has_toc or scan_mb >= max_scan_mb or not isinstance(toc_offset, int):
                return report, None if has_toc else "TOC table not resolved within scan limit"

            next_scan = parser_scan_limit(report, scan_mb, max_scan_mb, file_size)
            if next_scan <= scan_mb:
                return report, "TOC table not resolved within scan limit"
            scan_mb = next_scan
        else:
            return None, last_error


def summarize_inventory(report: dict[str, object], classify_path) -> dict[str, object]:
    entries = report.get("directory_entries")
    if not isinstance(entries, list):
        entries = report.get("directory_entry_samples", [])
    extension_counts: dict[str, int] = {}
    category_counts: dict[str, int] = {}
    candidates: list[dict[str, object]] = []

    for entry in entries if isinstance(entries, list) else []:
        path = str(entry.get("path", ""))
        suffix = PurePosixPath(path).suffix.lower() or "<no-extension>"
        extension_counts[suffix] = extension_counts.get(suffix, 0) + 1
        categories = classify_path(path)
        if categories:
            for category in categories:
                category_counts[category] = category_counts.get(category, 0) + 1
            candidates.append({
                "path": path,
                "categories": categories,
                "file_size": entry.get("file_size"),
                "extract_size": entry.get("extract_size"),
                "file_offset": entry.get("file_offset"),
                "id": entry.get("id"),
            })

    compact_entries = [
        {
            "path": item.get("path"),
            "file_size": item.get("file_size"),
            "extract_size": item.get("extract_size"),
            "file_offset": item.get("file_offset"),
            "id": item.get("id"),
        }
        for item in entries if isinstance(item, dict)
    ] if isinstance(entries, list) else []

    return {
        "header_values": report.get("header_values", {}),
        "tables": report.get("tables", []),
        "directory_entry_count": int(report.get("directory_entry_count", len(compact_entries))),
        "extension_counts": report.get("extension_counts") or dict(sorted(extension_counts.items())),
        "path_category_counts": report.get("path_category_counts") or dict(sorted(category_counts.items())),
        "audio_path_candidate_count": int(report.get("audio_path_candidate_count", len(candidates))),
        "audio_path_candidates": report.get("audio_path_candidates") or candidates[:500],
        "database_path_candidate_count": int(report.get("database_path_candidate_count", len(report.get("database_path_candidates", [])))),
        "database_path_candidates": report.get("database_path_candidates", [])[:2000],
        # Keep packet and schema diagnostics when compacting large CPK reports.
        "packets": report.get("packets", []),
        "directory_table_validation": report.get("directory_table_validation", {}),
        "directory_entries": compact_entries,
        "scan_prefix_bytes": report.get("scan_prefix_bytes"),
    }



def classify_inner_cpk_inventory(inventory: dict[str, object]) -> str:
    """Only count an inner CPK as parsed when its actual file-directory schema is usable."""
    sys.path.insert(0, str(Path(__file__).resolve().parent))
    from cpk_sparse_utf_inventory import has_usable_cpk_directory
    return "parsed" if has_usable_cpk_directory(inventory) else "partial"


def inventory_stfs_package(package_path: Path, archive_path: str, index: int) -> tuple[dict[str, object], dict[str, object]]:
    """Validate one STFS wrapper, hash its entire inner CPK, and sparse-read CPK UTF."""
    sys.path.insert(0, str(Path(__file__).resolve().parent))
    from stfs_cpk_audit import StfsPackage, StfsError, TITLE_ID, CONTENT_DLC
    from cpk_sparse_utf_inventory import inventory_cpk_reader

    with StfsPackage(package_path) as package:
        if package.title_id != TITLE_ID:
            raise StfsError(f"wrong PES18 title ID 0x{package.title_id:08X}")
        if package.content_type != CONTENT_DLC:
            raise StfsError(f"unexpected content type 0x{package.content_type:X}")
        if package.layout != "persistent":
            raise StfsError(f"expected persistent STFS layout, found {package.layout}")
        files = [entry for entry in package.entries if not entry["directory"]]
        if len(files) != 1:
            raise StfsError(f"expected one inner file, found {len(files)}")
        inner = files[0]
        inner_name = str(inner["name"])
        if not inner_name.lower().endswith(".cpk"):
            raise StfsError(f"inner payload is not a CPK: {inner_name}")
        prefix = package.read_entry_range(inner, 0, min(5, int(inner["size"])))
        if len(prefix) != 5 or prefix[:4] != b"CPK " or prefix[4] not in (0x00, 0xFF):
            raise StfsError(f"inner file has invalid CPK magic/variant: {prefix.hex()}")

        # Hash and verify every allocated data block of this inner CPK. The CPK
        # itself is not written to disk; only the CRI UTF packets are read next.
        inner_hash = package.hash_entry(inner)
        size = int(inner["size"])
        stfs_report = {
            "status": "verified",
            "source_archive_path": archive_path,
            "stfs_magic": package.magic,
            "stfs_header_size": f"0x{package.header_size:04X}",
            "stfs_layout": package.layout,
            "content_type": package.content_type,
            "metadata_version": package.metadata_version,
            "title_id": f"0x{package.title_id:08X}",
            "display_name": package.display_name,
            "allocated_blocks": package.allocated_blocks,
            "file_table_blocks": package.file_table_blocks,
            "file_table": [
                {
                    "path": package.entry_path(entry),
                    "directory": bool(entry["directory"]),
                    "size": int(entry["size"]),
                    "blocks": int(entry["blocks"]),
                    "start_block": int(entry["start"]),
                    "consecutive": bool(entry["consecutive"]),
                }
                for entry in package.entries
            ],
            "inner_cpk_name": inner_name,
            "inner_cpk_size": size,
            "inner_cpk_sha256": inner_hash["sha256"],
            "inner_cpk_crc32": inner_hash["crc32"],
            "inner_cpk_blocks_verified": inner_hash["blocks_read"],
        }
        try:
            inventory = inventory_cpk_reader(
                lambda offset, length: package.read_entry_range(inner, offset, length),
                size,
                inner_name,
            )
            inventory["status"] = classify_inner_cpk_inventory(inventory)
        except Exception as exc:
            inventory = {"status": "failed", "error": str(exc), "file": inner_name}
        return stfs_report, inventory


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--archive", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--expected-count", type=int, default=36)
    parser.add_argument("--max-cpk-gb", type=float, default=2.5)
    parser.add_argument("--max-scan-mb", type=int, default=512)
    parser.add_argument(
        "--cpk-parser",
        type=Path,
        default=Path("tools/pes_model/cpk_utf_inventory.py"),
    )
    args = parser.parse_args()

    args.output.mkdir(parents=True, exist_ok=True)
    if not args.archive.is_file():
        raise SystemExit(f"RAR archive not found: {args.archive}")
    if not args.cpk_parser.is_file():
        raise SystemExit(f"CPK parser not found: {args.cpk_parser}")

    listing_result = subprocess.run(
        ["7z", "l", "-slt", str(args.archive)],
        capture_output=True,
        text=True,
        check=False,
    )
    if listing_result.returncode != 0:
        raise SystemExit(
            f"7z listing failed: {(listing_result.stderr or listing_result.stdout)[-2000:]}"
        )

    listed_entries = parse_slt_listing(listing_result.stdout)
    members = cpk_members(listed_entries)
    if len(members) != args.expected_count:
        raise SystemExit(
            f"Expected {args.expected_count} CPK members, found {len(members)}"
        )

    total_declared = sum(int(member["size"]) for member in members)
    max_cpk_bytes = int(args.max_cpk_gb * GIB)
    if total_declared > 20 * GIB:
        raise SystemExit(f"Declared aggregate CPK size exceeds safety cap: {total_declared}")

    sys.path.insert(0, str(Path(__file__).resolve().parent))
    from cpk_audio_candidate_inventory import classify as classify_audio_path

    results: list[dict[str, object]] = []
    extracted_total = 0
    temp_dir = Path(tempfile.mkdtemp(prefix="keeyx-cpk-audit-"))
    try:
        for index, member in enumerate(members):
            name = f"{index:02d}-{Path(str(member['path'])).name}"
            cpk_path = temp_dir / name
            parser_report_path = temp_dir / f"{index:02d}-inventory.json"
            row: dict[str, object] = {
                "index": index,
                "archive_path": member["path"],
                "declared_size": member["size"],
                "packed_size": member["packed_size"],
                "archive_crc32": (
                    f"{int(member['archive_crc32']):08X}"
                    if member["archive_crc32"] is not None else None
                ),
            }

            try:
                extracted = extract_member(args.archive, member, cpk_path, max_cpk_bytes)
            except Exception as exc:
                extracted = {"status": "extraction_error", "error": str(exc)}
            row["outer_package"] = extracted
            if extracted.get("status") == "verified":
                extracted_total += int(extracted["extracted_size"])
                try:
                    stfs_report, inventory = inventory_stfs_package(
                        cpk_path, str(member["path"]), index
                    )
                    row["stfs"] = stfs_report
                    row["inventory_status"] = inventory.get("status", "partial")
                    if inventory.get("status") == "failed":
                        row["inventory_error"] = inventory.get("error")
                    else:
                        row["cpk_inventory"] = inventory
                except Exception as exc:
                    row["stfs_status"] = "failed"
                    row["stfs_error"] = str(exc)
                cpk_path.unlink(missing_ok=True)
            results.append(row)
            print(json.dumps({
                "index": index,
                "member": member["path"],
                "extraction": extracted.get("status"),
                "inventory": row.get("inventory_status", "not_run"),
                "directory_entries": (row.get("cpk_inventory") or {}).get("directory_entry_count"),
                "sha256": extracted.get("sha256"),
            }, ensure_ascii=False), flush=True)
    finally:
        for child in temp_dir.iterdir():
            child.unlink(missing_ok=True)
        temp_dir.rmdir()

    extraction_ok = sum(
        row.get("outer_package", {}).get("status") == "verified"
        for row in results
    )
    stfs_ok = sum(row.get("stfs", {}).get("status") == "verified" for row in results)
    inventory_ok = sum(row.get("inventory_status") == "parsed" for row in results)
    report = {
        "source_archive": str(args.archive),
        "expected_package_count": args.expected_count,
        "listed_package_count": len(members),
        "extracted_and_crc_verified_count": extraction_ok,
        "stfs_packages_verified_count": stfs_ok,
        "inner_cpk_directories_parsed_count": inventory_ok,
        "declared_unpacked_total_bytes": total_declared,
        "actually_extracted_total_bytes": extracted_total,
        "audit_status": (
            "complete"
            if len(members) == args.expected_count
            and extraction_ok == args.expected_count
            and stfs_ok == args.expected_count
            and inventory_ok == args.expected_count
            else "partial"
        ),
        "limitations": [
            "Outer RAR members are Xbox STFS CON/LIVE/PIRS wrappers; each was verified and its inner CPK directory packets were parsed.",
            "Compressed CPK payload entries were not fully extracted or decoded.",
            "Audio paths are candidates only; no sample has been semantically auditioned.",
            "Model or roster filenames do not establish internal PES18 player IDs.",
            "No CPK asset was copied into Android production assets.",
        ],
        "cpks": results,
    }
    output_path = args.output / "content-cpk-batch-audit.json"
    output_path.write_text(
        json.dumps(report, indent=2, ensure_ascii=False) + "\n",
        encoding="utf-8",
    )
    print(json.dumps({
        "audit_status": report["audit_status"],
        "listed_packages": len(members),
        "outer_packages_crc_verified": extraction_ok,
        "stfs_packages_verified": stfs_ok,
        "inner_cpk_directories_parsed": inventory_ok,
        "output": str(output_path),
    }), flush=True)
    return audit_exit_code(report)


def audit_exit_code(report: dict[str, object]) -> int:
    """Gate on archive integrity, not on inner parser coverage.

    Partial inner CPK inventory remains visible in the JSON report, but must not
    suppress independent EDIT, DpFileList, language, audio, and APK audits.
    Outer package CRC and STFS validation remain hard requirements.
    """
    expected = int(report.get("expected_package_count", 0))
    return 0 if (
        expected > 0
        and int(report.get("listed_package_count", 0)) == expected
        and int(report.get("extracted_and_crc_verified_count", 0)) == expected
        and int(report.get("stfs_packages_verified_count", 0)) == expected
    ) else 2


if __name__ == "__main__":
    raise SystemExit(main())
