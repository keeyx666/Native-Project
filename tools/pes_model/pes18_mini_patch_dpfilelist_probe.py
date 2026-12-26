#!/usr/bin/env python3
"""Read and validate only PATCH/DpFileList.bin from the PES18 MINI patch ZIP."""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import zlib
from pathlib import Path
import zipfile
from typing import Any

try:
    from .pes18_release_zip_metadata_inventory import (
        HttpRangeReader,
        fetch_release_manifest,
    )
except ImportError:
    from pes18_release_zip_metadata_inventory import (
        HttpRangeReader,
        fetch_release_manifest,
    )

TARGET_ASSET = "MINI.PATCH.PES18.V1.zip"
TARGET_MEMBER = "PATCH/DpFileList.bin"
MAX_MEMBER_BYTES = 16 * 1024 * 1024


class DpFileListProbeError(ValueError):
    """Invalid ZIP member, CRC mismatch, or unsupported size."""


def extract_dpfilelist_bytes(reader, *, max_bytes: int = MAX_MEMBER_BYTES) -> tuple[bytes, dict[str, Any]]:
    if max_bytes <= 0:
        raise DpFileListProbeError("max_bytes must be positive")
    with zipfile.ZipFile(reader) as archive:
        try:
            info = archive.getinfo(TARGET_MEMBER)
        except KeyError as exc:
            raise DpFileListProbeError(f"required member missing: {TARGET_MEMBER}") from exc
        if info.is_dir():
            raise DpFileListProbeError("DpFileList member is a directory")
        if info.flag_bits & 0x1:
            raise DpFileListProbeError("encrypted DpFileList member is not supported")
        if info.file_size <= 0 or info.file_size > max_bytes:
            raise DpFileListProbeError(
                f"DpFileList size outside 1..{max_bytes}: {info.file_size}"
            )
        with archive.open(info, "r") as member:
            payload = member.read(max_bytes + 1)
        if len(payload) != info.file_size:
            raise DpFileListProbeError(
                f"short/oversized DpFileList read: {len(payload)}/{info.file_size}"
            )
        crc = zlib.crc32(payload) & 0xFFFFFFFF
        if crc != info.CRC:
            raise DpFileListProbeError(
                f"ZIP CRC mismatch: expected {info.CRC:08x}, got {crc:08x}"
            )
        metadata: dict[str, Any] = {
            "member": info.filename,
            "zip_member_size": info.file_size,
            "zip_member_compressed_size": info.compress_size,
            "zip_compression_method": info.compress_type,
            "zip_crc32": f"{info.CRC:08x}",
            "zip_crc32_verified": True,
            "zip_header_offset": info.header_offset,
            # Compatibility aliases for existing consumers of the older metadata shape.
            "file_size": info.file_size,
            "compressed_size": info.compress_size,
            "compression_method": info.compress_type,
            "header_offset": info.header_offset,
            "zip_member_stored_sha256": hashlib.sha256(payload).hexdigest(),
        }

    if payload[:4] in {b"CON ", b"LIVE", b"PIRS"}:
        import tempfile

        try:
            from tools.pes_model.stfs_cpk_audit import (
                StfsPackage, TITLE_ID, CONTENT_DLC,
            )
        except ModuleNotFoundError as exc:
            if exc.name not in ("tools", "tools.pes_model"):
                raise
            from stfs_cpk_audit import StfsPackage, TITLE_ID, CONTENT_DLC

        with tempfile.TemporaryDirectory(prefix="keeyx-dpfilelist-stfs-") as scratch:
            package_path = Path(scratch) / "dpfilelist-container.stfs"
            package_path.write_bytes(payload)
            with StfsPackage(package_path) as package:
                if package.magic not in {"CON ", "LIVE", "PIRS"}:
                    raise DpFileListProbeError("DpFileList wrapper has invalid STFS magic")
                if package.title_id != TITLE_ID:
                    raise DpFileListProbeError(
                        f"DpFileList STFS title ID mismatch: 0x{package.title_id:08X}"
                    )
                if package.content_type != CONTENT_DLC:
                    raise DpFileListProbeError(
                        f"DpFileList STFS content type mismatch: 0x{package.content_type:X}"
                    )
                files = [
                    row for row in package.entries
                    if not bool(row.get("directory"))
                ]
                candidates = [
                    row for row in files
                    if str(row.get("name", "")).casefold() == "dpfilelist.bin"
                ]
                if len(candidates) != 1:
                    raise DpFileListProbeError(
                        "expected exactly one inner DpFileList.bin, "
                        f"found {len(candidates)} in {len(files)} STFS files"
                    )
                inner = candidates[0]
                inner_size = int(inner.get("size", 0))
                if inner_size <= 0 or inner_size > max_bytes:
                    raise DpFileListProbeError(
                        f"inner DpFileList size outside 1..{max_bytes}: {inner_size}"
                    )
                inner_payload = package.read_entry_range(inner, 0, inner_size)
                if len(inner_payload) != inner_size:
                    raise DpFileListProbeError("short inner DpFileList read")
                metadata.update({
                    "outer_wrapper_type": "xbox_360_stfs",
                    "stfs_magic": package.magic,
                    "stfs_title_id": f"0x{package.title_id:08X}",
                    "stfs_content_type": package.content_type,
                    "stfs_layout": package.layout,
                    "stfs_display_name": package.display_name,
                    "stfs_file_count": len(files),
                    "inner_member": str(inner.get("name", "")),
                    "inner_member_size": inner_size,
                    "inner_member_sha256": hashlib.sha256(inner_payload).hexdigest(),
                    "inner_stfs_block_hashes_verified": True,
                })
                return inner_payload, metadata

    metadata.update({
        "outer_wrapper_type": "raw_dpfilelist_payload",
        "inner_member": info.filename,
        "inner_member_size": len(payload),
        "inner_member_sha256": hashlib.sha256(payload).hexdigest(),
    })
    return payload, metadata


def classify_payload_prefix(prefix: bytes) -> str:
    if prefix.startswith((b"CON ", b"LIVE", b"PIRS")):
        return "xbox_stfs_container"
    if prefix.startswith(b"CPK "):
        return "cri_cpk"
    if len(prefix) >= 8 and prefix[3:8] == b"WESYS":
        return "wesys_wrapper"
    if prefix.startswith(b"CRILAYLA"):
        return "crilayla_payload"
    if prefix.startswith(b"MODEL"):
        return "fox_engine_model"
    if prefix.startswith(b"FMDL"):
        return "fox_engine_fmdl"
    if prefix.startswith(b"DDS "):
        return "directdraw_surface"
    if prefix.startswith(b"FTEX"):
        return "fox_engine_texture"
    if prefix.startswith(bytes.fromhex("504b0304")):
        return "zip_archive"
    if prefix.startswith(b"Rar!"):
        return "rar_archive"
    if prefix.startswith(bytes.fromhex("377abcaf271c")):
        return "seven_zip_archive"
    return "unknown"


def probe_zip_member_prefixes(
    reader,
    *,
    prefix_bytes: int = 256,
    excluded_members: set[str] | None = None,
) -> dict[str, Any]:
    """Read bounded uncompressed prefixes from each ZIP member; do not claim CRC validation."""
    if prefix_bytes <= 0 or prefix_bytes > 4096:
        raise DpFileListProbeError("prefix sample must be in 1..4096 bytes")
    excluded = excluded_members or set()
    results = []
    with zipfile.ZipFile(reader) as archive:
        for info in archive.infolist():
            if info.is_dir() or info.filename in excluded or info.file_size <= 0:
                continue
            try:
                with archive.open(info, "r") as member:
                    prefix = member.read(prefix_bytes)
                results.append({
                    "path": info.filename,
                    "file_size": info.file_size,
                    "compressed_size": info.compress_size,
                    "compression_method": info.compress_type,
                    "zip_crc32": f"{info.CRC:08x}",
                    "sampled_bytes": len(prefix),
                    "prefix_hex": prefix.hex(),
                    "first_16_ascii": prefix[:16].decode("ascii", "backslashreplace"),
                    "payload_signature_candidate": classify_payload_prefix(prefix),
                    "full_member_crc_verified": False,
                    "note": "Prefix-only format discovery; full member CRC has not been recomputed.",
                })
            except (OSError, ValueError, RuntimeError, zipfile.BadZipFile) as exc:
                results.append({
                    "path": info.filename,
                    "file_size": info.file_size,
                    "status": "prefix_read_failed",
                    "error": str(exc)[:500],
                    "full_member_crc_verified": False,
                })
    return {
        "sample_bytes_per_member": prefix_bytes,
        "member_count": len(results),
        "members": results,
        "limitations": [
            "Only a bounded uncompressed prefix of each member was read.",
            "A recognized signature is a candidate classification, not full format or CRC validation.",
        ],
    }


def inspect_dpfilelist_bytes(payload: bytes, member_metadata: dict[str, Any]) -> dict[str, Any]:
    def strings_ascii(data: bytes) -> list[str]:
        values = []
        for match in re.finditer(rb"[\x20-\x7e]{4,}", data):
            value = match.group(0).decode("ascii", "replace").strip()
            if value and value not in values:
                values.append(value[:300])
            if len(values) >= 2000:
                break
        return values

    def strings_utf16(data: bytes, endian: str) -> list[str]:
        values = []
        for start in (0, 1):
            usable = data[start:len(data) - ((len(data) - start) % 2)]
            text = usable.decode("utf-16le" if endian == "little" else "utf-16be", "ignore")
            for match in re.finditer(r"[\x20-\x7e]{4,}", text):
                value = match.group(0).strip()
                if value and value not in values:
                    values.append(value[:300])
                if len(values) >= 2000:
                    return values
        return values

    ascii_values = strings_ascii(payload)
    utf16_values = strings_utf16(payload, "little")
    utf16_values.extend(value for value in strings_utf16(payload, "big") if value not in utf16_values)
    candidates = []
    for value in ascii_values + utf16_values:
        lower = value.casefold()
        if (
            ".cpk" in lower
            or ".bin" in lower
            or "dt" in lower
            or "face" in lower
            or "kit" in lower
            or "emble" in lower
            or "stadium" in lower
        ):
            candidates.append(value)
    return {
        "format": "keeyx-pes18-mini-patch-dpfilelist-probe-v1",
        "source_asset": TARGET_ASSET,
        "member": member_metadata,
        "payload_size": len(payload),
        "payload_sha256": hashlib.sha256(payload).hexdigest(),
        "first_128_bytes_hex": payload[:128].hex(),
        "ascii_string_count": len(ascii_values),
        "utf16_string_count": len(utf16_values),
        "ascii_strings": ascii_values,
        "utf16_strings": utf16_values,
        "path_or_asset_string_candidates": candidates,
        "limitations": [
            "The member is read with bounded HTTP range requests and ZIP CRC validation.",
            "String extraction is discovery evidence only; no DpFileList record schema is assumed.",
            "Referenced directory names do not prove that referenced payload files are present in this ZIP.",
        ],
    }


def build_report(*, max_member_bytes: int = MAX_MEMBER_BYTES) -> dict[str, Any]:
    manifest = fetch_release_manifest()
    assets = {
        row.get("name"): row
        for row in manifest.get("assets", [])
        if isinstance(row, dict)
    }
    asset = assets.get(TARGET_ASSET)
    if asset is None:
        raise DpFileListProbeError(f"release asset missing: {TARGET_ASSET}")
    size = int(asset["size"])
    reader = HttpRangeReader(str(asset["browser_download_url"]), size)
    try:
        payload, metadata = extract_dpfilelist_bytes(
            reader, max_bytes=max_member_bytes
        )
        report = inspect_dpfilelist_bytes(payload, metadata)
        try:
            from tools.pes_model.pes18_save_dpfile_audit import parse_dp_file_list
        except ModuleNotFoundError as exc:
            if exc.name not in ("tools", "tools.pes_model"):
                raise
            from pes18_save_dpfile_audit import parse_dp_file_list
        try:
            report["structured_dpfilelist"] = parse_dp_file_list(payload)
        except Exception as exc:
            report["structured_dpfilelist"] = {
                "status": "failed",
                "error": str(exc)[:1000],
            }
        report["release_asset_size_bytes"] = size
        report["release_asset_sha256"] = asset.get("digest")
        report["http_range_requests"] = reader.request_count
        report["http_metadata_bytes_fetched"] = reader.bytes_requested
    finally:
        reader.close()

    prefix_reader = HttpRangeReader(str(asset["browser_download_url"]), size)
    try:
        prefix_report = probe_zip_member_prefixes(
            prefix_reader,
            prefix_bytes=256,
            excluded_members={TARGET_MEMBER},
        )
        report["payload_prefix_inventory"] = prefix_report
        report["payload_prefix_http_range_requests"] = prefix_reader.request_count
        report["payload_prefix_http_bytes_fetched"] = prefix_reader.bytes_requested
    finally:
        prefix_reader.close()
    return report


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--max-member-mb", type=int, default=16)
    args = parser.parse_args()
    try:
        report = build_report(max_member_bytes=args.max_member_mb * 1024 * 1024)
    except Exception as exc:
        report = {
            "format": "keeyx-pes18-mini-patch-dpfilelist-probe-v1",
            "status": "failed",
            "error": str(exc)[:1000],
        }
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        print(json.dumps(report))
        return 2
    report["status"] = "crc_verified"
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({
        "status": report["status"],
        "member": report["member"]["member"],
        "payload_size": report["payload_size"],
        "payload_sha256": report["payload_sha256"],
        "candidate_count": len(report["path_or_asset_string_candidates"]),
        "output": str(args.output),
    }))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
