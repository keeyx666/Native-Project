#!/usr/bin/env python3
"""Read-only structural preflight for big-endian Xbox 360 PES MODEL payloads.

Accepts extracted WESYS-wrapped *.model files. It never rewrites source assets.
This is a bounds/record-array validator, not a mesh decoder or GLB exporter.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import struct
import zlib
from pathlib import Path

ROOT_RECORD_SIZES = {
    0: 4,   # bone data / groups
    1: 20,  # mesh geometry
    2: 8,   # annotations
    3: 28,  # editor data
    4: 24,  # mesh definitions
    5: 4,   # bone-name pointers
    6: 4,   # material-name pointers
    7: 4,   # model metadata
    8: 4,   # optional cloth data
    9: 4,   # optional material-combination data
    10: 16, # locator data
}


class InvalidModel(Exception):
    pass


def u32(buf: bytes, off: int) -> int:
    if off < 0 or off + 4 > len(buf):
        raise InvalidModel(f"u32 out of bounds at 0x{off:x}")
    return struct.unpack_from(">I", buf, off)[0]


def record_array(buf: bytes, base: int, label: str, expected_size: int | None = None):
    if base < 0 or base + 12 > len(buf):
        raise InvalidModel(f"{label}: array header out of bounds at 0x{base:x}")
    rel, count, size = struct.unpack_from(">III", buf, base)
    # Optional section arrays use rel=0,count=0 to represent an empty array.
    if rel == 0 and count == 0:
        if expected_size is not None and size != expected_size:
            raise InvalidModel(f"{label}: empty-array record size {size}, expected {expected_size}")
        return {
            "base": base, "header_bytes": 0, "count": 0,
            "record_size": size, "records_start": base + 12,
            "records_end": base + 12, "empty": True,
        }
    if rel < 12:
        raise InvalidModel(f"{label}: header offset {rel} smaller than 12")
    if expected_size is not None and size != expected_size:
        raise InvalidModel(f"{label}: record size {size}, expected {expected_size}")
    start = base + rel
    end = start + count * size
    if start > len(buf) or end > len(buf):
        raise InvalidModel(
            f"{label}: records [{start:#x},{end:#x}) exceed payload {len(buf):#x}"
        )
    return {
        "base": base, "header_bytes": rel - 12, "count": count,
        "record_size": size, "records_start": start, "records_end": end,
    }


def decode_wrapper(raw: bytes):
    if len(raw) < 16 or raw[4:8] != b"ESYS":
        raise InvalidModel("not a recognised 16-byte WESYS wrapper")
    compressed_size = int.from_bytes(raw[8:12], "big")
    declared_size = int.from_bytes(raw[12:16], "big")
    payload = raw[16:]
    if compressed_size != len(payload):
        raise InvalidModel(
            f"compressed length mismatch: declared {compressed_size}, actual {len(payload)}"
        )
    dec = zlib.decompressobj()
    decoded = dec.decompress(payload) + dec.flush()
    if not dec.eof:
        raise InvalidModel("zlib stream did not reach EOF")
    if len(decoded) != declared_size:
        raise InvalidModel(
            f"decoded length mismatch: declared {declared_size}, actual {len(decoded)}"
        )
    return decoded


def inspect(path: Path):
    raw = path.read_bytes()
    row = {
        "path": str(path),
        "file_bytes": len(raw),
        "sha256": hashlib.sha256(raw).hexdigest(),
    }
    try:
        data = decode_wrapper(raw)
        row["wrapper"] = "WESYS"
        row["decoded_bytes"] = len(data)
        row["decoded_magic"] = data[:8].hex()
        if len(data) < 24 or data[:8] != b"MODEL\0\0\0":
            raise InvalidModel("decoded payload does not begin MODEL\\0\\0\\0")

        toc_rel, unknown1, version, unknown2, flags = struct.unpack_from(">IHHII", data, 8)
        row["header"] = {
            "section_array_relative_offset": toc_rel,
            "unknown1": unknown1, "format_version": version,
            "unknown2": unknown2, "flags": flags,
        }
        # The section-array stream begins immediately after the 8-byte magic.
        toc_base = 8 + toc_rel
        toc = record_array(data, toc_base, "section_array", expected_size=4)
        row["section_array"] = toc
        if toc["count"] != 11:
            raise InvalidModel(f"expected 11 sections, found {toc['count']}")

        sections = {}
        for idx in range(toc["count"]):
            rel = u32(data, toc["records_start"] + idx * 4)
            section_base = toc_base + rel
            if section_base < 0 or section_base + 12 > len(data):
                raise InvalidModel(f"section {idx} base out of bounds: {section_base:#x}")
            root = record_array(
                data, section_base, f"section_{idx}",
                expected_size=ROOT_RECORD_SIZES.get(idx),
            )
            sections[str(idx)] = root

        row["sections"] = sections
        row["status"] = "root_arrays_valid"
    except Exception as exc:
        row["status"] = "failed"
        row["error"] = repr(exc)
    return row


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("root", type=Path)
    ap.add_argument("--output", type=Path, default=Path("x360-model-structure.json"))
    args = ap.parse_args()
    files = sorted(args.root.rglob("*.model"))
    rows = [inspect(p) for p in files]
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(rows, indent=2), encoding="utf-8")
    print(json.dumps({
        "files": len(rows),
        "root_arrays_valid": sum(x.get("status") == "root_arrays_valid" for x in rows),
        "failed": sum(x.get("status") != "root_arrays_valid" for x in rows),
        "output": str(args.output),
    }, indent=2))
    return 0 if rows and all(x.get("status") == "root_arrays_valid" for x in rows) else 2


if __name__ == "__main__":
    raise SystemExit(main())
