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
        return payload, {
            "member": info.filename,
            "file_size": info.file_size,
            "compressed_size": info.compress_size,
            "compression_method": info.compress_type,
            "zip_crc32": f"{info.CRC:08x}",
            "zip_crc32_verified": True,
            "header_offset": info.header_offset,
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
        report["release_asset_size_bytes"] = size
        report["release_asset_sha256"] = asset.get("digest")
        report["http_range_requests"] = reader.request_count
        report["http_metadata_bytes_fetched"] = reader.bytes_requested
        return report
    finally:
        reader.close()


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
        args.output.write_text(json.dumps(report, indent=2) + "\\n", encoding="utf-8")
        print(json.dumps(report))
        return 2
    report["status"] = "crc_verified"
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\\n", encoding="utf-8")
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
