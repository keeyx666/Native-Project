#!/usr/bin/env python3
"""Bounded WESYS decoder for PES2018 model, skeleton and animation candidates."""
from __future__ import annotations

import argparse
import hashlib
import json
import struct
import zlib
from pathlib import Path
from typing import Any

SUPPORTED_SUFFIXES = {
    ".model", ".mtl", ".skl", ".ask", ".frig", ".gani", ".mtar",
    ".bin", ".dds",
}
DEFAULT_MAX_DECODED_BYTES = 128 * 1024 * 1024


def sha(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def wesys_header_sizes(raw: bytes) -> dict[str, Any] | None:
    """Identify the WESYS size-field byte order from the exact physical payload length.

    PES18 model-family wrappers encountered in dt30 store both uint32 sizes as
    little-endian. Existing sources/tests also use big-endian wrappers, so
    accept either only when the compressed-size field exactly matches the
    bytes following the 16-byte header.
    """
    if len(raw) < 16 or raw[3:8] != b"WESYS":
        return None
    actual_compressed = len(raw) - 16
    matches = []
    for byte_order in ("little", "big"):
        compressed_size = int.from_bytes(raw[8:12], byte_order)
        declared_size = int.from_bytes(raw[12:16], byte_order)
        if compressed_size == actual_compressed:
            matches.append({
                "byte_order": byte_order,
                "compressed_size": compressed_size,
                "declared_uncompressed_size": declared_size,
            })
    if not matches:
        return None
    # In the extremely unlikely ambiguous case, prefer the candidate with a
    # bounded declared output, then the smallest declared output.
    matches.sort(key=lambda item: (
        item["declared_uncompressed_size"] > DEFAULT_MAX_DECODED_BYTES,
        item["declared_uncompressed_size"],
        item["byte_order"] != "little",
    ))
    return matches[0]


def decode_wesys_payload(raw: bytes, *, max_output_size: int = DEFAULT_MAX_DECODED_BYTES) -> tuple[bytes | None, dict[str, Any]]:
    """Decode only a length-consistent WESYS/zlib wrapper with strict EOF checks."""
    if max_output_size <= 0:
        raise ValueError("max_output_size must be positive")
    if len(raw) < 8 or raw[3:8] != b"WESYS":
        return None, {"status": "not_wesys"}
    if len(raw) < 16:
        return None, {"status": "truncated_header", "wrapper_bytes": len(raw)}

    header = wesys_header_sizes(raw)
    compressed = raw[16:]
    if header is None:
        return None, {
            "status": "rejected",
            "actual_compressed_size": len(compressed),
            "little_endian_compressed_size": int.from_bytes(raw[8:12], "little"),
            "big_endian_compressed_size": int.from_bytes(raw[8:12], "big"),
            "error": "WESYS compressed-size field does not match physical payload in either byte order",
        }
    compressed_size = header["compressed_size"]
    declared_size = header["declared_uncompressed_size"]
    details = {
        "status": "rejected",
        "byte_order": header["byte_order"],
        "compressed_size": compressed_size,
        "actual_compressed_size": len(compressed),
        "declared_uncompressed_size": declared_size,
    }
    if declared_size > max_output_size:
        details["error"] = "WESYS declared output exceeds configured size cap"
        return None, details

    decoder = zlib.decompressobj()
    try:
        decoded = decoder.decompress(compressed, max_output_size + 1)
        if len(decoded) > max_output_size or decoder.unconsumed_tail:
            details["error"] = "WESYS output exceeds configured size cap"
            return None, details
        remaining = max_output_size + 1 - len(decoded)
        if remaining <= 0:
            details["error"] = "WESYS output exceeds configured size cap"
            return None, details
        decoded += decoder.flush(remaining)
    except zlib.error as exc:
        details["error"] = f"WESYS zlib decode failed: {exc}"
        return None, details

    if len(decoded) > max_output_size:
        details["error"] = "WESYS output exceeds configured size cap"
        return None, details
    if not decoder.eof:
        details["error"] = "WESYS zlib stream did not reach EOF"
        return None, details
    if decoder.unused_data or decoder.unconsumed_tail:
        details["error"] = "WESYS zlib stream has trailing or unconsumed bytes"
        return None, details
    if len(decoded) != declared_size:
        details["error"] = "WESYS decoded size does not match its declared size"
        details["actual_uncompressed_size"] = len(decoded)
        return None, details

    return decoded, {
        **details,
        "status": "decoded",
        "actual_uncompressed_size": len(decoded),
        "decoded_sha256": sha(decoded),
    }


def build_manifest(
    source: Path,
    output: Path,
    *,
    max_decoded_bytes: int = DEFAULT_MAX_DECODED_BYTES,
    max_total_decoded_bytes: int = 512 * 1024 * 1024,
) -> dict[str, Any]:
    if not source.is_dir():
        raise FileNotFoundError(source)
    if max_decoded_bytes <= 0 or max_total_decoded_bytes <= 0:
        raise ValueError("decoded byte limits must be positive")
    manifest = []
    total_decoded_bytes = 0
    output.mkdir(parents=True, exist_ok=True)

    for src in sorted(source.rglob("*")):
        if not src.is_file() or src.suffix.casefold() not in SUPPORTED_SUFFIXES:
            continue
        raw = src.read_bytes()
        item: dict[str, Any] = {
            "source": str(src.relative_to(source)),
            "extension": src.suffix.casefold(),
            "stored_size": len(raw),
            "stored_sha256": sha(raw),
        }
        if len(raw) >= 16 and raw[3:8] == b"WESYS":
            header = wesys_header_sizes(raw)
            declared_size = (
                header["declared_uncompressed_size"]
                if header is not None else max_decoded_bytes + 1
            )
            if total_decoded_bytes + declared_size > max_total_decoded_bytes:
                item["status"] = "skipped_total_decoded_budget"
                item["wesys"] = {
                    "status": "skipped_total_decoded_budget",
                    "declared_uncompressed_size": declared_size,
                    "byte_order": header["byte_order"] if header is not None else None,
                    "header_valid": header is not None,
                }
                manifest.append(item)
                continue
        decoded, details = decode_wesys_payload(
            raw, max_output_size=max_decoded_bytes
        )
        item["wesys"] = details
        if decoded is not None:
            total_decoded_bytes += len(decoded)
            relative = src.relative_to(source)
            destination = output / relative
            destination.parent.mkdir(parents=True, exist_ok=True)
            destination.write_bytes(decoded)
            item.update({
                "status": "decoded",
                "decoded_path": str(destination),
                "decoded_size": len(decoded),
                "decoded_sha256": sha(decoded),
                "decoded_magic": decoded[:16].hex(),
                "format_tag": decoded[:8].decode("ascii", "replace"),
            })
            if decoded.startswith(b"DDS ") and len(decoded) >= 128:
                dds_size, flags, height, width, pitch, depth, mip_count = struct.unpack_from("<7I", decoded, 4)
                pf_size, pf_flags, fourcc = struct.unpack_from("<3I", decoded, 76)
                item["dds_header_valid"] = dds_size == 124 and pf_size == 32
                if item["dds_header_valid"]:
                    item["dds"] = {
                        "width": width, "height": height, "mip_count": mip_count,
                        "fourcc": fourcc.to_bytes(4, "little").decode("ascii", "replace"),
                        "pixel_format_flags": pf_flags,
                    }
            if decoded.startswith(b"MODEL") and len(decoded) >= 48:
                item["model_header_u32_be"] = list(struct.unpack_from(">12I", decoded, 0))
        else:
            item["status"] = details.get("status", "not_wesys")
        manifest.append(item)

    report = {
        "source_directory": str(source),
        "decoded_directory": str(output),
        "max_decoded_bytes_per_file": max_decoded_bytes,
        "max_total_decoded_bytes": max_total_decoded_bytes,
        "total_decoded_bytes": total_decoded_bytes,
        "files_seen": len(manifest),
        "decoded": sum(item.get("status") == "decoded" for item in manifest),
        "decode_failed_or_rejected": sum(
            item.get("status") not in ("decoded", "not_wesys")
            for item in manifest
        ),
        "entries": manifest,
        "limitations": [
            "WESYS/zlib container validation does not parse ASK, FRIG, GANI, or MTAR semantics.",
            "A successful wrapper decode does not establish skeleton identity or animation-track correctness.",
            "The decoded output is forensic evidence only and is not copied into production assets.",
        ],
    }
    (output / "wesys_decode_manifest.json").write_text(
        json.dumps(report, indent=2, ensure_ascii=False) + "\n",
        encoding="utf-8",
    )
    return report


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--max-decoded-mb", type=int, default=128)
    parser.add_argument("--max-total-decoded-mb", type=int, default=512)
    args = parser.parse_args()
    report = build_manifest(
        args.source, args.output,
        max_decoded_bytes=args.max_decoded_mb * 1024 * 1024,
        max_total_decoded_bytes=args.max_total_decoded_mb * 1024 * 1024,
    )
    print(json.dumps({
        "files_seen": report["files_seen"],
        "decoded": report["decoded"],
        "decode_failed_or_rejected": report["decode_failed_or_rejected"],
        "total_decoded_bytes": report["total_decoded_bytes"],
        "output": str(args.output),
    }))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
