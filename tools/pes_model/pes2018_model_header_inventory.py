#!/usr/bin/env python3
"""Byte-level inventory for PES MODEL files; deliberately does not decode geometry."""
from __future__ import annotations
import argparse, hashlib, json, struct
from pathlib import Path

def inspect(path: Path) -> dict:
    b = path.read_bytes()
    result = {
        "file": path.name,
        "size": len(b),
        "sha256": hashlib.sha256(b).hexdigest(),
        "magic_ascii": b[:8].decode("ascii", "replace"),
        "header_hex_64": b[:64].hex(),
        "header_u32_be": list(struct.unpack(">16I", b[:64])) if len(b) >= 64 else None,
        "header_u32_le": list(struct.unpack("<16I", b[:64])) if len(b) >= 64 else None,
        "printable_runs": [],
        "limitations": [
            "Header words are reported as raw values only; no field semantics are assumed.",
            "No vertex, index, submesh, material-slot, skin-weight, or bone-index decoding is performed."
        ]
    }
    i = 0
    while i < len(b):
        if 32 <= b[i] < 127:
            j = i
            while j < len(b) and 32 <= b[j] < 127 and j-i < 128:
                j += 1
            if j-i >= 4:
                result["printable_runs"].append({"offset": i, "text": b[i:j].decode("ascii")})
            i = j
        else:
            i += 1
    result["printable_runs"] = result["printable_runs"][:256]
    return result

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("directory", type=Path)
    ap.add_argument("--output", type=Path, required=True)
    a = ap.parse_args()
    files = sorted(a.directory.rglob("*.model"))
    report = [inspect(p) for p in files]
    a.output.parent.mkdir(parents=True, exist_ok=True)
    a.output.write_text(json.dumps(report, indent=2), encoding="utf-8")
    print(json.dumps({"models": len(report), "output": str(a.output)}))

if __name__ == "__main__":
    main()
