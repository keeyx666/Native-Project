#!/usr/bin/env python3
"""Decode WESYS-wrapped PES2018 body/model/material candidates, including DDS texture headers."""
from __future__ import annotations
import argparse, hashlib, json, zlib
from pathlib import Path

def sha(b: bytes) -> str:
    return hashlib.sha256(b).hexdigest()

def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("source", type=Path, help="directory containing extracted candidate-files")
    ap.add_argument("--output", type=Path, required=True)
    a = ap.parse_args()
    manifest = []
    for src in sorted(a.source.rglob("*")):
        if not src.is_file() or src.suffix.lower() not in {".model", ".mtl", ".skl", ".bin", ".dds"}:
            continue
        raw = src.read_bytes()
        item = {"source": str(src), "stored_size": len(raw), "stored_sha256": sha(raw)}
        if len(raw) < 16 or raw[3:8] != b"WESYS":
            item["status"] = "not_wesys"
            manifest.append(item)
            continue
        try:
            decoded = zlib.decompress(raw[16:])
        except zlib.error as exc:
            item["status"] = "decode_failed"
            item["error"] = str(exc)
            manifest.append(item)
            continue
        rel = src.relative_to(a.source)
        out = a.output / rel
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_bytes(decoded)
        item.update({
            "status": "decoded",
            "decoded_path": str(out),
            "decoded_size": len(decoded),
            "decoded_sha256": sha(decoded),
            "decoded_magic": decoded[:8].hex(),
            "format_tag": decoded[:5].decode("ascii", "replace") if decoded[:5].isalpha() else None,
        })
        if decoded.startswith(b"DDS ") and len(decoded) >= 128:
            import struct
            dds_size, flags, height, width, pitch, depth, mip_count = struct.unpack_from("<7I", decoded, 4)
            pf_size, pf_flags, fourcc = struct.unpack_from("<3I", decoded, 76)
            if dds_size != 124 or pf_size != 32:
                item["status"] = "invalid_dds_header"
                item["error"] = f"unexpected DDS header sizes: {dds_size}/{pf_size}"
                manifest.append(item)
                continue
            item["dds"] = {
                "width": width, "height": height, "mip_count": mip_count,
                "fourcc": fourcc.to_bytes(4, "little").decode("ascii", "replace"),
                "pixel_format_flags": pf_flags, "decoded_size": len(decoded)
            }
        if decoded.startswith(b"MODEL") and len(decoded) >= 48:
            # Preserve raw header words as evidence; do not assign semantic meaning yet.
            import struct
            item["model_header_u32_be"] = list(struct.unpack_from(">12I", decoded, 0))
        if decoded.lstrip().startswith(b"<"):
            item["text_preview"] = decoded[:256].decode("utf-8", "replace")
        manifest.append(item)
    a.output.mkdir(parents=True, exist_ok=True)
    (a.output / "wesys_decode_manifest.json").write_text(
        json.dumps(manifest, indent=2), encoding="utf-8"
    )
    print(json.dumps({"files_seen": len(manifest),
                      "decoded": sum(x.get("status") == "decoded" for x in manifest),
                      "failed": sum(x.get("status") == "decode_failed" for x in manifest)}))

if __name__ == "__main__":
    main()
