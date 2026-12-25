#!/usr/bin/env python3
"""Extract and inspect a bounded set of PES18 payloads from verified MINI patch STFS/CPK layers.

This is a read-only research probe. Every outer ZIP member is CRC-checked by zipfile,
every STFS read checks block SHA-1, and inner CPK containers are pinned by SHA-256.
No payload is copied into Android production assets.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
from pathlib import Path, PurePosixPath
import shutil
import tempfile
import zipfile
import zlib

try:
    from .cpk_sparse_utf_inventory import has_usable_cpk_directory, inventory_cpk_reader
    from .pes18_release_zip_metadata_inventory import HttpRangeReader, fetch_release_manifest
    from .stfs_cpk_audit import CONTENT_DLC, TITLE_ID, StfsPackage
except ImportError:
    from cpk_sparse_utf_inventory import has_usable_cpk_directory, inventory_cpk_reader
    from pes18_release_zip_metadata_inventory import HttpRangeReader, fetch_release_manifest
    from stfs_cpk_audit import CONTENT_DLC, TITLE_ID, StfsPackage


RELEASE_ASSET = "MINI.PATCH.PES18.V1.zip"
MIB = 1024 * 1024
MAX_OUTER_STFS_BYTES = 600 * MIB
MAX_EXTRACTED_ENTRY_BYTES = 16 * MIB
MAX_SINGLE_NESTED_CPK_BYTES = 64 * MIB
MAX_TOTAL_NESTED_CPK_BYTES = 256 * MIB

TARGETS = [
    {
        "zip_member": "PATCH/etc",
        "cpk_entry": "common/character1/model/character/body/body.skl",
        "output_name": "etc-body.skl",
        "role": "body-skeleton-candidate",
    },
    {
        "zip_member": "PATCH/kit",
        "cpk_entry": "common/character1/model/character/body/body.skl",
        "output_name": "kit-body.skl",
        "role": "body-skeleton-candidate",
    },
    {
        "zip_member": "PATCH/face",
        "cpk_entry": "common/character0/model/character/face/real/105029/face.xml",
        "output_name": "face-105029.xml",
        "role": "face-model-metadata",
    },
    {
        "zip_member": "PATCH/face",
        "cpk_entry": "common/character0/model/character/face/real/105029/face_high_x360.model",
        "output_name": "face-105029.model",
        "role": "face-mesh-model",
    },
    {
        "zip_member": "PATCH/face",
        "cpk_entry": "common/character0/model/character/face/real/105029/hair_d_x360.model",
        "output_name": "face-105029-hair-d.model",
        "role": "face-hair-model",
    },
    {
        "zip_member": "PATCH/face",
        "cpk_entry": "common/character0/model/character/face/real/105029/hair_high_x360.model",
        "output_name": "face-105029-hair-high.model",
        "role": "face-hair-model",
    },
    {
        "zip_member": "PATCH/face",
        "cpk_entry": "common/character0/model/character/face/real/105029/oral_x360.model",
        "output_name": "face-105029-oral.model",
        "role": "face-oral-model",
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/demo/anime/FoxAnim/FixDemo/Animations/dml_mobH_audi_yell_fence_03.gani",
        "output_name": "demo-dml_mobH_audi_yell_fence_03.gani",
        "role": "demo-animation-clip",
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/demo/anime/FoxAnim/FixDemo/Animations/dml_mobH_audi_yell_southAmerica_08.gani",
        "output_name": "demo-dml_mobH_audi_yell_southAmerica_08.gani",
        "role": "demo-animation-clip",
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/demo/anime/FoxAnim/FixDemo/Animations/dml_mobH_audi_yell_southAmerica_09.gani",
        "output_name": "demo-dml_mobH_audi_yell_southAmerica_09.gani",
        "role": "demo-animation-clip",
    },
]

SKELETON_OR_CLIP_SUFFIXES = {".skl", ".ask", ".frig", ".gani", ".mtar", ".mot", ".anm", ".anim", ".motion"}


class ProbeError(ValueError):
    pass


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def decode_cpk_entry(stored: bytes, expected_size: int, *, max_output_bytes: int) -> tuple[bytes, str]:
    """Decode one CPK entry as raw or zlib, with a strict output cap."""
    if expected_size < 0 or expected_size > max_output_bytes:
        raise ProbeError(f"declared extract size {expected_size} exceeds cap {max_output_bytes}")
    if len(stored) == expected_size:
        return stored, "raw"
    if len(stored) < 2 or stored[0] != 0x78:
        raise ProbeError("stored size differs from extract size and payload is not zlib")
    decoder = zlib.decompressobj()
    decoded = decoder.decompress(stored, max_output_bytes + 1)
    if len(decoded) > max_output_bytes or decoder.unconsumed_tail:
        raise ProbeError("zlib output exceeds configured cap")
    if not decoder.eof:
        raise ProbeError("zlib stream is incomplete or exceeds configured output cap")
    tail = decoder.flush()
    decoded += tail
    if len(decoded) != expected_size:
        raise ProbeError(f"decoded size {len(decoded)} differs from declared {expected_size}")
    return decoded, "zlib"


def probe_payload_signature(payload: bytes) -> dict:
    """Identify the known WESYS wrapper without guessing other binary formats."""
    result = {
        "prefix_hex": payload[:16].hex(),
        "wesys_marker_at_offset_3": len(payload) >= 8 and payload[3:8] == b"WESYS",
    }
    if not result["wesys_marker_at_offset_3"]:
        result["classification"] = "unrecognized_header"
        return result
    if len(payload) < 17:
        result["classification"] = "truncated_wesys_wrapper"
        return result
    try:
        decoder = zlib.decompressobj()
        decoded = decoder.decompress(payload[16:], 16 * MIB + 1)
        if len(decoded) > 16 * MIB or decoder.unconsumed_tail or not decoder.eof:
            result["classification"] = "wesys_decode_over_limit_or_incomplete"
            return result
        decoded += decoder.flush()
    except zlib.error as exc:
        result["classification"] = "wesys_decode_failed"
        result["error"] = str(exc)
        return result
    stripped = decoded.lstrip()
    if stripped.startswith(b"<materialset"):
        result["classification"] = "wesys_materialset_xml"
    elif stripped.startswith((b"<?xml", b"<")):
        result["classification"] = "wesys_xml_payload"
    else:
        result["classification"] = "wesys_binary_payload"
    result["decoded_size_bytes"] = len(decoded)
    result["decoded_sha256"] = sha256_bytes(decoded)
    result["decoded_prefix_hex"] = decoded[:32].hex()
    return result


def summarize_evidence(results: list[dict]) -> dict:
    """Keep execution success separate from whether every selected payload is usable."""
    payload_rows = [
        payload
        for member in results
        for payload in member.get("selected_payloads", [])
    ]
    nested_rows = [
        child
        for member in results
        for child in (member.get("nested_cpk_probe") or {}).get("children", [])
    ]
    payload_extracted = sum(row.get("status") == "extracted" for row in payload_rows)
    opaque = sum(row.get("status") == "opaque_non_cpk_magic" for row in nested_rows)
    nested_parsed = sum(row.get("status") == "parsed" for row in nested_rows)
    nested_partial = sum(row.get("status") == "partial" for row in nested_rows)
    nested_failed = sum(row.get("status") in {"failed", "invalid_size"} for row in nested_rows)
    nested_skipped = sum(str(row.get("status", "")).startswith("skipped_") for row in nested_rows)
    unresolved_payloads = len(payload_rows) - payload_extracted
    unresolved_members = sum(row.get("status") != "parsed" for row in results)
    unresolved_children = opaque + nested_partial + nested_failed + nested_skipped
    status = "complete" if not (unresolved_payloads or unresolved_members or unresolved_children) else "partial"
    return {
        "status": status,
        "selected_payload_count": len(payload_rows),
        "selected_payload_extracted_count": payload_extracted,
        "selected_payload_unresolved_count": unresolved_payloads,
        "nested_cpk_count": len(nested_rows),
        "nested_cpk_parsed_count": nested_parsed,
        "nested_cpk_opaque_non_magic_count": opaque,
        "nested_cpk_partial_count": nested_partial,
        "nested_cpk_failed_count": nested_failed,
        "nested_cpk_skipped_count": nested_skipped,
        "unresolved_member_count": unresolved_members,
        "unresolved_nested_cpk_count": unresolved_children,
    }


def summarize_cpk_report(report: dict) -> dict:
    rows = report.get("directory_entries")
    if not isinstance(rows, list):
        raise ProbeError("CPK parser did not return complete directory entries")
    extensions: dict[str, int] = {}
    nested_cpks: list[dict] = []
    skeleton_clips: list[dict] = []
    for row in rows:
        path = str(row.get("path", ""))
        suffix = PurePosixPath(path).suffix.lower()
        extensions[suffix or "<no-extension>"] = extensions.get(suffix or "<no-extension>", 0) + 1
        compact = {
            "path": path,
            "file_size": row.get("file_size"),
            "extract_size": row.get("extract_size"),
            "file_offset": row.get("file_offset"),
            "id": row.get("id"),
        }
        if suffix == ".cpk":
            nested_cpks.append(compact)
        if suffix in SKELETON_OR_CLIP_SUFFIXES:
            skeleton_clips.append(compact)
    return {
        "directory_entry_count": len(rows),
        "extension_counts": dict(sorted(extensions.items())),
        "nested_cpk_count": len(nested_cpks),
        "nested_cpk_candidates": nested_cpks,
        "skeleton_clip_count": len(skeleton_clips),
        "skeleton_clip_candidates": skeleton_clips,
        "header_values": report.get("header_values", {}),
        "tables": report.get("tables", []),
        "directory_table_validation": report.get("directory_table_validation", {}),
        "packets": report.get("packets", []),
        "limitations": report.get("limitations", []),
        "usable_directory": has_usable_cpk_directory(report),
    }


def inspect_nested_cpks(
    parent_read_at,
    parent_rows: list[dict],
    *,
    display_name: str,
    total_budget: int = MAX_TOTAL_NESTED_CPK_BYTES,
) -> dict:
    """Inspect bounded CPK children embedded as entries in a parent CPK."""
    result = []
    budget_used = 0
    for row in parent_rows:
        path = str(row.get("path", ""))
        if PurePosixPath(path).suffix.lower() != ".cpk":
            continue
        stored_size = int(row.get("file_size") or 0)
        extract_size = int(row.get("extract_size") or stored_size)
        offset = int(row.get("file_offset") or 0)
        base = {
            "path": path,
            "stored_size": stored_size,
            "extract_size": extract_size,
            "file_offset": offset,
        }
        if stored_size <= 0 or extract_size <= 0:
            result.append({**base, "status": "invalid_size"})
            continue
        if stored_size > MAX_SINGLE_NESTED_CPK_BYTES or extract_size > MAX_SINGLE_NESTED_CPK_BYTES:
            result.append({**base, "status": "skipped_single_nested_cpk_limit"})
            continue
        if budget_used + stored_size > total_budget:
            result.append({**base, "status": "skipped_nested_cpk_budget"})
            continue
        stored = parent_read_at(offset, stored_size)
        budget_used += stored_size
        try:
            payload, codec = decode_cpk_entry(
                stored, extract_size, max_output_bytes=MAX_SINGLE_NESTED_CPK_BYTES
            )
            if payload[:4] != b"CPK ":
                result.append({
                    **base,
                    "status": "opaque_non_cpk_magic",
                    "codec": codec,
                    "prefix_hex": payload[:8].hex(),
                    "note": "The entry has a .cpk filename but does not begin with a CPK header; its encoding is not inferred.",
                })
                continue
            child_report = inventory_cpk_reader(
                lambda child_offset, length, data=payload: data[child_offset:child_offset + length],
                len(payload),
                f"{display_name}!/{path}",
            )
            child_summary = summarize_cpk_report(child_report)
            result.append({
                **base,
                "status": "parsed" if has_usable_cpk_directory(child_report) else "partial",
                "codec": codec,
                "payload_sha256": sha256_bytes(payload),
                "cpk_mode": (child_report.get("header_values") or {}).get("CpkMode"),
                **child_summary,
            })
        except (OSError, ValueError, RuntimeError, ProbeError) as exc:
            result.append({**base, "status": "failed", "error": str(exc)})
    return {
        "nested_cpk_count": len(result),
        "nested_cpk_parsed_count": sum(row["status"] == "parsed" for row in result),
        "nested_cpk_partial_count": sum(row["status"] == "partial" for row in result),
        "nested_cpk_failed_count": sum(row["status"] == "failed" for row in result),
        "nested_cpk_skipped_count": sum(str(row["status"]).startswith("skipped_") for row in result),
        "nested_cpk_opaque_non_magic_count": sum(row["status"] == "opaque_non_cpk_magic" for row in result),
        "stored_bytes_read": budget_used,
        "children": result,
    }


def probe_one_stfs_member(archive: zipfile.ZipFile, info: zipfile.ZipInfo, output_dir: Path) -> dict:
    if info.flag_bits & 0x1:
        raise ProbeError(f"encrypted ZIP member is not supported: {info.filename}")
    if info.file_size <= 0 or info.file_size > MAX_OUTER_STFS_BYTES:
        raise ProbeError(f"outer STFS size outside limits: {info.file_size}")
    output_dir.mkdir(parents=True, exist_ok=True)

    with tempfile.TemporaryDirectory(prefix="keeyx-mini-patch-stfs-") as scratch:
        stfs_path = Path(scratch) / "selected.stfs"
        outer_sha = hashlib.sha256()
        written = 0
        with archive.open(info, "r") as source, stfs_path.open("wb") as sink:
            while True:
                chunk = source.read(1024 * 1024)
                if not chunk:
                    break
                written += len(chunk)
                if written > info.file_size or written > MAX_OUTER_STFS_BYTES:
                    raise ProbeError("decompressed STFS member exceeded declared size or limit")
                outer_sha.update(chunk)
                sink.write(chunk)
        if written != info.file_size:
            raise ProbeError(f"short STFS extraction: {written}/{info.file_size}")

        with StfsPackage(stfs_path) as package:
            if package.title_id != TITLE_ID:
                raise ProbeError(f"wrong PES18 title ID 0x{package.title_id:08X}")
            if package.content_type != CONTENT_DLC:
                raise ProbeError(f"unexpected STFS content type 0x{package.content_type:X}")
            if package.layout != "persistent":
                raise ProbeError(f"unexpected STFS layout {package.layout}")
            files = [entry for entry in package.entries if not entry.get("directory")]
            inner_cpks = [
                entry for entry in files
                if str(entry.get("name", "")).lower().endswith(".cpk")
            ]
            if len(inner_cpks) != 1:
                raise ProbeError(f"expected one inner CPK, found {len(inner_cpks)}")
            inner = inner_cpks[0]
            inner_size = int(inner.get("size", 0))
            if inner_size <= 0:
                raise ProbeError("inner CPK is empty")
            inner_hash = package.hash_entry(inner)
            inner_name = str(inner["name"])

            def read_inner_at(offset: int, length: int) -> bytes:
                if offset < 0 or length < 0 or offset + length > inner_size:
                    raise ProbeError("inner CPK range is outside declared bounds")
                return package.read_entry_range(inner, offset, length)

            cpk_report = inventory_cpk_reader(read_inner_at, inner_size, inner_name)
            if not has_usable_cpk_directory(cpk_report):
                raise ProbeError("inner CPK does not have a usable directory schema")
            summary = summarize_cpk_report(cpk_report)
            selected = [
                target for target in TARGETS
                if target["zip_member"] == info.filename
            ]
            extracted = []
            for target in selected:
                matches = [
                    row for row in cpk_report["directory_entries"]
                    if str(row.get("path", "")) == target["cpk_entry"]
                ]
                if len(matches) != 1:
                    extracted.append({
                        **target,
                        "status": "missing" if not matches else "duplicate_path",
                        "match_count": len(matches),
                    })
                    continue
                row = matches[0]
                stored_size = int(row.get("file_size") or 0)
                extract_size = int(row.get("extract_size") or stored_size)
                offset = int(row.get("file_offset") or 0)
                if stored_size <= 0 or stored_size > MAX_EXTRACTED_ENTRY_BYTES:
                    extracted.append({**target, "status": "skipped_stored_size_limit", "stored_size": stored_size})
                    continue
                if extract_size > MAX_EXTRACTED_ENTRY_BYTES:
                    extracted.append({**target, "status": "skipped_extract_size_limit", "extract_size": extract_size})
                    continue
                stored = read_inner_at(offset, stored_size)
                if len(stored) != stored_size:
                    raise ProbeError(f"short CPK entry read for {target['cpk_entry']}")
                try:
                    payload, codec = decode_cpk_entry(
                        stored, extract_size, max_output_bytes=MAX_EXTRACTED_ENTRY_BYTES
                    )
                except ProbeError as exc:
                    extracted.append({
                        **target,
                        "status": "decode_failed",
                        "stored_size": stored_size,
                        "extract_size": extract_size,
                        "stored_sha256": sha256_bytes(stored),
                        "stored_prefix_hex": stored[:32].hex(),
                        "stored_suffix_hex": stored[-16:].hex(),
                        "error": str(exc),
                    })
                    continue
                output_name = str(target["output_name"])
                if Path(output_name).name != output_name:
                    raise ProbeError("unsafe output filename in built-in target")
                target_path = output_dir / output_name
                target_path.write_bytes(payload)
                extracted.append({
                    **target,
                    "status": "extracted",
                    "file_offset": offset,
                    "stored_size": stored_size,
                    "extract_size": extract_size,
                    "codec": codec,
                    "stored_sha256": sha256_bytes(stored),
                    "payload_sha256": sha256_bytes(payload),
                    "format_probe": probe_payload_signature(payload),
                    "output_file": output_name,
                })

            nested = inspect_nested_cpks(
                read_inner_at,
                cpk_report["directory_entries"],
                display_name=f"{info.filename}::{inner_name}",
            )
            return {
                "status": "parsed",
                "zip_member": info.filename,
                "zip_member_size": info.file_size,
                "zip_crc32": f"{info.CRC:08x}",
                "zip_crc_verified": True,
                "outer_stfs_sha256": outer_sha.hexdigest(),
                "stfs_magic": package.magic,
                "stfs_title_id": f"0x{package.title_id:08X}",
                "stfs_content_type": package.content_type,
                "stfs_layout": package.layout,
                "stfs_display_name": package.display_name,
                "inner_cpk_name": inner_name,
                "inner_cpk_size": inner_size,
                "inner_cpk_sha256": inner_hash["sha256"],
                "inner_cpk_crc32": inner_hash["crc32"],
                "inner_cpk_blocks_verified": inner_hash["blocks_read"],
                "cpk_header_values": cpk_report.get("header_values", {}),
                **summary,
                "selected_payloads": extracted,
                "nested_cpk_probe": nested,
            }


def build_probe(output_dir: Path, output_report: Path) -> dict:
    manifest = fetch_release_manifest()
    assets = [
        item for item in manifest.get("assets", [])
        if isinstance(item, dict) and item.get("name") == RELEASE_ASSET
    ]
    if len(assets) != 1:
        raise ProbeError(f"expected one release asset {RELEASE_ASSET}, found {len(assets)}")
    asset = assets[0]
    asset_size = int(asset["size"])
    asset_url = str(asset["browser_download_url"])
    asset_digest = str(asset.get("digest") or "")
    selected_members = {target["zip_member"] for target in TARGETS}

    reader = HttpRangeReader(asset_url, asset_size)
    try:
        with zipfile.ZipFile(reader) as archive:
            results = []
            for member_name in sorted(selected_members):
                matches = [info for info in archive.infolist() if info.filename == member_name and not info.is_dir()]
                if len(matches) != 1:
                    results.append({
                        "zip_member": member_name,
                        "status": "missing" if not matches else "duplicate_member",
                        "match_count": len(matches),
                    })
                    continue
                try:
                    results.append(probe_one_stfs_member(archive, matches[0], output_dir))
                except (OSError, ValueError, RuntimeError, zipfile.BadZipFile, ProbeError) as exc:
                    results.append({
                        "zip_member": member_name,
                        "status": "failed",
                        "error": str(exc),
                    })
        evidence = summarize_evidence(results)
        report = {
            "format": "keeyx-pes18-mini-patch-payload-probe-v1",
            "status": evidence["status"],
            "execution_status": "complete",
            "evidence_summary": evidence,
            "source_asset": RELEASE_ASSET,
            "release_tag": manifest.get("tag_name"),
            "release_asset_size": asset_size,
            "release_asset_digest": asset_digest,
            "release_asset_provenance": "User-provided GitHub release overlay; not proven to be the original retail base-game dt13_x36 or base CPK set.",
            "http_range_requests": reader.request_count,
            "http_metadata_bytes_fetched": reader.bytes_requested,
            "selected_stfs_members": results,
            "limitations": [
                "ZIP CRC is verified while each selected STFS member is fully streamed.",
                "STFS data-block SHA-1 is checked by the independent STFS reader for every requested range.",
                "Inner CPK SHA-256/CRC32 is recomputed before selected entries are read.",
                "Only the built-in bounded payload list and bounded nested .cpk children are extracted/inspected.",
                "Entries named .cpk without a CPK header are reported as opaque; encryption or codec is not inferred.",
                "Known WESYS wrappers are signature-checked; other payload headers are not decoded or classified as encrypted.",
                "Demo GANI files remain classified as demo clips and are not treated as player-face animation.",
                "No payload from this probe is installed into Android production assets.",
            ],
        }
    finally:
        reader.close()

    output_report.parent.mkdir(parents=True, exist_ok=True)
    output_report.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return report


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--output-dir", type=Path, required=True)
    parser.add_argument("--output-report", type=Path, required=True)
    args = parser.parse_args()
    try:
        report = build_probe(args.output_dir, args.output_report)
    except Exception as exc:
        report = {
            "format": "keeyx-pes18-mini-patch-payload-probe-v1",
            "status": "rejected",
            "execution_status": "rejected",
            "error": str(exc),
        }
        args.output_report.parent.mkdir(parents=True, exist_ok=True)
        args.output_report.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        print(json.dumps(report))
        return 2
    summary = []
    for row in report.get("selected_stfs_members", []):
        summary.append({
            "zip_member": row.get("zip_member"),
            "status": row.get("status"),
            "inner_cpk_sha256": row.get("inner_cpk_sha256"),
            "directory_entry_count": row.get("directory_entry_count"),
            "selected_payload_statuses": [item.get("status") for item in row.get("selected_payloads", [])],
            "nested_cpk_count": (row.get("nested_cpk_probe") or {}).get("nested_cpk_count"),
            "nested_cpk_parsed": (row.get("nested_cpk_probe") or {}).get("nested_cpk_parsed_count"),
            "nested_cpk_partial": (row.get("nested_cpk_probe") or {}).get("nested_cpk_partial_count"),
            "nested_cpk_failed": (row.get("nested_cpk_probe") or {}).get("nested_cpk_failed_count"),
        })
    print(json.dumps({
        "status": report["status"],
        "execution_status": report.get("execution_status"),
        "evidence_summary": report.get("evidence_summary"),
        "release_tag": report.get("release_tag"),
        "selected_member_count": len(report.get("selected_stfs_members", [])),
        "selected_members": summary,
        "output_report": str(args.output_report),
        "output_dir": str(args.output_dir),
    }, ensure_ascii=False))
    return 0 if report.get("execution_status") == "complete" else 2


if __name__ == "__main__":
    raise SystemExit(main())
