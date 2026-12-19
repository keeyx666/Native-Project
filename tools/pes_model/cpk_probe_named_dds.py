#!/usr/bin/env python3
"""Read-only extraction, WESYS decoding, and structural validation of named DDS entries."""
from __future__ import annotations
import argparse, hashlib, json, struct, zlib
from pathlib import Path

TARGETS = {
    "common/character1/model/character/d/low_normal.dds",
    "common/character1/model/character/face/common/hair_parts_roughness.dds",
    "common/character1/model/character/face/common/EyeOcclusion00.DDS",
    "common/character1/model/character/face/common/EyeOcclusion01.DDS",
}

def inspect_dds(data: bytes) -> dict:
    result = {"byte_length": len(data), "sha256": hashlib.sha256(data).hexdigest(),
              "magic_hex": data[:4].hex(), "magic_ascii": data[:4].decode("ascii", "replace")}
    if len(data) < 128:
        result.update(status="truncated_before_dds_header", required_minimum=128)
        return result
    if data[:4] != b"DDS ":
        result.update(status="invalid_magic")
        return result
    size, flags, height, width, pitch, depth, mipmaps = struct.unpack_from("<7I", data, 4)
    pf_size, pf_flags = struct.unpack_from("<2I", data, 76)
    fourcc = data[84:88]
    rgb_bits = struct.unpack_from("<I", data, 88)[0]
    result.update(dds_header_size=size, flags=flags, height=height, width=width,
                  pitch_or_linear_size=pitch, depth=depth, mipmap_count=mipmaps,
                  pixel_format_size=pf_size, pixel_format_flags=pf_flags,
                  fourcc=fourcc.decode("ascii", "replace"), rgb_bit_count=rgb_bits)
    if size != 124 or pf_size != 32 or width == 0 or height == 0:
        result["status"] = "invalid_header_fields"
    elif fourcc == b"DX10":
        result["status"] = "dds_dx10_header_present"
        result["required_minimum"] = 148
        if len(data) < 148:
            result["status"] = "truncated_dx10_header"
    else:
        result["status"] = "dds_header_valid"
    return result

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("cpk", type=Path)
    ap.add_argument("inventory", type=Path)
    ap.add_argument("--output", type=Path, required=True)
    a = ap.parse_args()
    inv = json.loads(a.inventory.read_text(encoding="utf-8"))
    rows = {e.get("path", "").lstrip("/"): e for e in inv.get("directory_entries", [])
            if e.get("path", "").lstrip("/") in TARGETS}
    missing = sorted(TARGETS - set(rows))
    if missing:
        raise SystemExit("Target DDS path(s) missing from TOC: " + ", ".join(missing))
    a.output.mkdir(parents=True, exist_ok=True)
    report = []
    cpk_size = a.cpk.stat().st_size
    with a.cpk.open("rb") as src:
        for path in sorted(TARGETS):
            e = rows[path]
            stored, unpack, rel = e.get("file_size"), e.get("extract_size"), e.get("file_offset")
            item = {"path": path, "toc_file_offset": rel, "stored_size": stored,
                    "extract_size": unpack, "offset_basis": "pes_effective_content_base_0x800"}
            if not all(isinstance(v, int) for v in (stored, unpack, rel)) or stored < 0 or rel < 0 or stored != unpack:
                item["status"] = "invalid_or_compressed_toc_entry"
                report.append(item)
                continue
            off = 0x800 + rel
            item["absolute_offset"] = off
            if off + stored > cpk_size:
                item["status"] = "out_of_bounds"
                report.append(item)
                continue
            src.seek(off)
            payload = src.read(stored)
            item["stored_sha256"] = hashlib.sha256(payload).hexdigest()
            decoded = payload
            if len(payload) >= 16 and payload[3:8] == b"WESYS":
                item["container"] = "WESYS"
                item["wesys_prefix_hex"] = payload[:16].hex()
                try:
                    decoded = zlib.decompress(payload[16:])
                    item["decode_status"] = "wesys_zlib_decoded"
                except zlib.error as exc:
                    item["decode_status"] = "wesys_zlib_failed"
                    item["decode_error"] = str(exc)
                    item["status"] = "decode_failed"
                    report.append(item)
                    continue
            else:
                item["container"] = "raw"
                item["decode_status"] = "not_wrapped"
            check = inspect_dds(decoded)
            item["decoded"] = check
            if check["status"] in ("dds_header_valid", "dds_dx10_header_present"):
                out = a.output / Path(path).name
                out.write_bytes(decoded)
                item["output"] = str(out)
                item["status"] = "decoded_dds_valid"
            else:
                item["status"] = "decoded_payload_not_valid_dds"
                # Preserve decoded bytes for inspection, but do not label them a valid DDS.
                out = a.output / (Path(path).name + ".decoded.bin")
                out.write_bytes(decoded)
                item["decoded_output"] = str(out)
            report.append(item)
    (a.output / "manifest.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    print(json.dumps(report, indent=2))

if __name__ == "__main__":
    main()
