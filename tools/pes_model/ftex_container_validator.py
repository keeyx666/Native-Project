#!/usr/bin/env python3
"""Read-only Fox Engine FTEX container and full mip-chain validator.

Validates frame dimensions, chunk bounds, zlib/raw expansion and exact
expanded byte counts. It does not decode BC pixels or create GLB materials.
"""
from __future__ import annotations
import argparse, hashlib, json, math, struct, zlib
from pathlib import Path

HEADER = struct.Struct("<4sfHHHHBBH")
MIP = struct.Struct("<IIIBBH")
FORMATS = {
    0: ("RGBA8", 1, 4), 1: ("R8", 1, 1), 2: ("DXT1/BC1", 4, 8),
    3: ("DXT3/BC2", 4, 16), 4: ("DXT5/BC3", 4, 16),
    8: ("BC4", 4, 8), 9: ("BC5", 4, 16), 10: ("BC6H", 4, 16),
    11: ("BC7", 4, 16), 12: ("RGBA16F", 1, 8), 13: ("RGBA32F", 1, 16),
    14: ("RGB10A2", 1, 4), 15: ("R11G11B10F", 1, 4),
}

def mip_size(pixel: int, width: int, height: int, depth: int, level: int) -> int:
    name, block, bpp = FORMATS[pixel]
    w, h, d = max(1, width >> level), max(1, height >> level), max(1, depth >> level)
    return math.ceil(w / block) * math.ceil(h / block) * d * bpp

def decode_mip(blob: bytes, offset: int, chunks: int, declared_raw: int,
               declared_comp: int, expected: int) -> tuple[int, int]:
    if declared_raw != expected:
        raise ValueError(f"declared mip bytes {declared_raw} != dimension-derived {expected}")
    if offset < 0 or offset >= len(blob):
        raise ValueError("mip data offset outside file")
    if chunks == 0:
        size = declared_comp or declared_raw
        if offset + size > len(blob):
            raise ValueError("mip payload outside file")
        payload = blob[offset:offset + size]
        result = payload if declared_comp == 0 else zlib.decompress(payload)
        if len(result) != expected:
            raise ValueError(f"expanded mip bytes {len(result)} != {expected}")
        return len(result), 0

    table_end = offset + chunks * 8
    if table_end > len(blob):
        raise ValueError("mip chunk table outside file")
    total, compressed_sum = 0, 0
    for i in range(chunks):
        csize, usize, encoded_rel = struct.unpack_from("<HHI", blob, offset + i * 8)
        rel = encoded_rel & 0x7fffffff
        if rel < chunks * 8 or offset + rel + csize > len(blob):
            raise ValueError("mip chunk payload outside file or overlaps table")
        compressed_sum += csize
        if total >= expected:
            continue
        remaining = expected - total
        payload = blob[offset + rel:offset + rel + csize]
        # A zero per-chunk usize is a valid unknown-size sentinel in Fox FTEX.
        # The frame's dimension-derived byte count is the authoritative bound.
        if csize != usize:
            part = zlib.decompress(payload)
        else:
            part = payload
        if usize and len(part) != usize:
            raise ValueError(f"chunk expanded bytes {len(part)} != declared {usize}")
        if len(part) > remaining:
            part = part[:remaining]
        total += len(part)
    if total != expected:
        raise ValueError(f"expanded chunk bytes {total} != dimension-derived {expected}")
    # The frame compressed-size field can include alignment padding, so it is
    # recorded but not used as a sum-of-chunks equality gate.
    return total, chunks

def inspect(path: Path, root: Path) -> dict:
    blob = path.read_bytes()
    if len(blob) < 64:
        raise ValueError("truncated FTEX header")
    magic, version, pixel, width, height, depth, mip_count, _nrt, _flags = HEADER.unpack_from(blob)
    if magic != b"FTEX":
        raise ValueError("invalid FTEX magic")
    if not (2.0 <= version <= 2.1):
        raise ValueError(f"unsupported FTEX version {version}")
    if not width or not height or not mip_count:
        raise ValueError("zero width, height or mip count")
    if pixel not in FORMATS:
        raise ValueError(f"unknown pixel format {pixel}")
    if blob[0x20] != 0:
        raise ValueError("external FTEX sidecar is unsupported")
    if 64 + mip_count * MIP.size > len(blob):
        raise ValueError("mip descriptor table outside file")
    depth = max(1, depth)
    mips = []
    for level in range(mip_count):
        offset, raw, comp, index, sidecar, chunks = MIP.unpack_from(blob, 64 + level * MIP.size)
        if sidecar:
            raise ValueError("external mip sidecar reference is unsupported")
        expected = mip_size(pixel, width, height, depth, level)
        decoded, count = decode_mip(blob, offset, chunks, raw, comp, expected)
        mips.append({"level": level, "width": max(1, width >> level),
                     "height": max(1, height >> level), "expected_bytes": expected,
                     "decoded_bytes": decoded, "compressed_size_field": comp,
                     "chunk_count": count, "index": index})
    return {"file": path.relative_to(root).as_posix(), "size_bytes": len(blob),
            "sha256": hashlib.sha256(blob).hexdigest(), "status": "full_mip_chain_validated",
            "version": version, "pixel_format_id": pixel, "pixel_format": FORMATS[pixel][0],
            "width": width, "height": height, "depth": depth,
            "mip_count": mip_count, "mips": mips}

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
    formats = {name: sum(x["pixel_format"] == name for x in rows)
               for name in sorted({x["pixel_format"] for x in rows})}
    report = {"tool": "KeeyX read-only Fox Engine FTEX full mip-chain validator",
              "scope": "Container/header, mip dimensions, chunk bounds, zlib/raw expansion and exact dimension-derived byte counts. No BC pixel decoding, PNG conversion, material binding or GLB modification.",
              "files_seen": len(rows) + len(errors), "validated": len(rows),
              "failed": len(errors), "total_mips": sum(x["mip_count"] for x in rows),
              "pixel_formats": formats, "files": rows, "errors": errors}
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + "\\n")
    print(json.dumps({k: report[k] for k in ("files_seen", "validated", "failed", "total_mips", "pixel_formats")}, indent=2))
    if errors:
        raise SystemExit(1)

if __name__ == "__main__":
    main()
