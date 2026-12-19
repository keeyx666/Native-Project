#!/usr/bin/env python3
"""Read-only Fox Engine PES 2019-2021 FTEX container/mip validator.

This tool validates the inline FTEX container and decompresses mip payloads
for byte-count checks. It does not decode BC pixel blocks or create images.
"""
from __future__ import annotations
import argparse
import hashlib
import json
import struct
import zlib
from pathlib import Path

HEADER = struct.Struct("<4sfHHHHBBH")
MIP = struct.Struct("<IIIBBH")
KNOWN_FORMATS = {0: "RGBA8", 1: "R8", 2: "DXT1/BC1", 3: "DXT3/BC2",
                 4: "DXT5/BC3", 8: "BC4", 9: "BC5", 10: "BC6H",
                 11: "BC7", 12: "RGBA16F", 13: "RGBA32F",
                 14: "RGB10A2", 15: "R11G11B10F"}

def decode_mip(blob: bytes, offset: int, chunks: int, uncomp: int, comp: int) -> bytes:
    if offset < 0 or offset > len(blob):
        raise ValueError("mip data offset outside file")
    if chunks == 0:
        stored = comp == 0
        size = uncomp if stored else comp
        if offset + size > len(blob):
            raise ValueError("mip payload outside file")
        payload = blob[offset:offset + size]
        result = payload if stored else zlib.decompress(payload)
    else:
        table_end = offset + chunks * 8
        if table_end > len(blob):
            raise ValueError("mip chunk table outside file")
        parts = []
        cursor = offset
        for _ in range(chunks):
            csize, usize, rel = struct.unpack_from("<HHI", blob, cursor)
            cursor += 8
            raw = bool(rel & 0x80000000) or csize == usize
            rel &= 0x7fffffff
            start = offset + rel
            if start < table_end or start + csize > len(blob):
                raise ValueError("mip chunk payload outside file")
            part = blob[start:start + csize]
            if not raw:
                try:
                    part = zlib.decompress(part)
                except zlib.error:
                    # PES stores some tiny terminal blocks uncompressed.
                    if csize != usize:
                        raise
            if len(part) != usize:
                raise ValueError("mip chunk decoded size mismatch")
            parts.append(part)
        result = b"".join(parts)
    if len(result) != uncomp:
        raise ValueError(f"mip decoded size {len(result)} != declared {uncomp}")
    return result

def inspect(path: Path, root: Path) -> dict:
    blob = path.read_bytes()
    row = {"file": path.relative_to(root).as_posix(), "size_bytes": len(blob),
           "sha256": hashlib.sha256(blob).hexdigest()}
    if len(blob) < 64 or len(blob) < HEADER.size:
        raise ValueError("truncated FTEX header")
    magic, version, pixel, width, height, depth, mip_count, _nrt, _flags = HEADER.unpack_from(blob)
    if magic != b"FTEX":
        raise ValueError("invalid FTEX magic")
    if not (2.0 <= version <= 2.1):
        raise ValueError(f"unsupported FTEX version {version}")
    if not width or not height or not depth or not mip_count:
        raise ValueError("zero dimension/depth/mip count")
    if pixel not in KNOWN_FORMATS:
        raise ValueError(f"unknown pixel format {pixel}")
    if blob[0x20] != 0:
        raise ValueError("external FTEX sidecar is not supported by this validator")
    if 64 + mip_count * MIP.size > len(blob):
        raise ValueError("mip descriptor table outside file")
    cursor = 64
    mips = []
    for level in range(mip_count):
        offset, usize, csize, index, sidecar, chunks = MIP.unpack_from(blob, cursor)
        cursor += MIP.size
        if sidecar != 0:
            raise ValueError("external mip sidecar reference is unsupported")
        data = decode_mip(blob, offset, chunks, usize, csize)
        mips.append({"level": level, "offset": offset, "compressed_size": csize,
                     "uncompressed_size": usize, "chunk_count": chunks,
                     "decoded_size": len(data), "index": index})
    row.update({"status": "container_and_mips_validated", "version": version,
                "pixel_format_id": pixel, "pixel_format": KNOWN_FORMATS[pixel],
                "width": width, "height": height, "depth": depth,
                "mip_count": mip_count, "mips": mips})
    return row

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("asset_root", type=Path)
    ap.add_argument("--output", type=Path, required=True)
    args = ap.parse_args()
    root = args.asset_root.resolve()
    rows, errors = [], []
    for path in sorted(root.rglob("*.ftex")):
        try:
            rows.append(inspect(path, root))
        except Exception as exc:
            errors.append({"file": path.relative_to(root).as_posix(), "error": str(exc)})
    report = {"tool": "KeeyX read-only Fox Engine FTEX validator",
              "scope": "Container header, inline mip table, zlib/raw chunk expansion and declared byte counts. No BC pixel decoding, PNG conversion, material binding, or GLB modification.",
              "files_seen": len(rows) + len(errors), "validated": len(rows),
              "failed": len(errors), "total_mips": sum(x["mip_count"] for x in rows),
              "pixel_formats": dict(sorted({x["pixel_format"]: sum(1 for y in rows if y["pixel_format"] == x["pixel_format"]) for x in rows}.items())),
              "files": rows, "errors": errors}
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + "\\n")
    print(json.dumps({k: report[k] for k in ("files_seen", "validated", "failed", "total_mips", "pixel_formats")}, indent=2))
    if errors:
        raise SystemExit(1)

if __name__ == "__main__":
    main()
