#!/usr/bin/env python3
"""Read-only preflight for PES FMDL/FTEX/SKL asset folders.

This tool validates basic container signatures and records paths. It does not
parse mesh buffers, decode textures, bind skeletons, or export GLB.
"""
from __future__ import annotations
import argparse, json, struct
from collections import Counter
from pathlib import Path

FMDL_MAGIC = b"FMDL"
EXPECTED_VERSION = 2.03

def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("asset_root", type=Path)
    ap.add_argument("--output", type=Path, default=Path("pes_asset_preflight.json"))
    args = ap.parse_args()
    root = args.asset_root.resolve()
    if not root.is_dir():
        raise SystemExit(f"Asset folder not found: {root}")
    files = [p for p in root.rglob("*") if p.is_file()]
    counts = Counter(p.suffix.lower() for p in files)
    fmdl_rows = []
    for p in sorted(root.rglob("*.fmdl")):
        data = p.read_bytes()
        magic = data[:4]
        version = struct.unpack("<f", data[4:8])[0] if len(data) >= 8 else None
        table_offset = struct.unpack("<Q", data[8:16])[0] if len(data) >= 16 else None
        ok = magic == FMDL_MAGIC and version is not None and abs(version - EXPECTED_VERSION) < 0.0001 and len(data) >= 0x40 and table_offset is not None and table_offset <= len(data)
        fmdl_rows.append({"path": p.relative_to(root).as_posix(), "bytes": len(data), "magic": magic.decode("ascii", "replace"), "version": version, "table_offset": table_offset, "header_preflight": "pass" if ok else "review"})
    skl_rows = [{"path": p.relative_to(root).as_posix(), "bytes": p.stat().st_size, "first4_hex": p.read_bytes()[:4].hex()} for p in sorted(root.rglob("*.skl"))]
    ftex_rows = [{"path": p.relative_to(root).as_posix(), "bytes": p.stat().st_size, "first16_hex": p.read_bytes()[:16].hex()} for p in sorted(root.rglob("*.ftex"))]
    report = {
        "tool": "KeeyX PES asset preflight",
        "scope": "read-only signature/header inventory; not a mesh or texture conversion",
        "counts_by_extension": dict(sorted(counts.items())),
        "fmdl_total": len(fmdl_rows),
        "fmdl_header_pass": sum(x["header_preflight"] == "pass" for x in fmdl_rows),
        "fmdl_header_review": sum(x["header_preflight"] != "pass" for x in fmdl_rows),
        "skeleton_files": skl_rows,
        "fmdl_files": fmdl_rows,
        "ftex_files": ftex_rows,
        "next_required_stage": ["decode FMDL feature/buffer tables", "reconstruct meshes and vertex attributes", "resolve FTEX materials/textures", "bind SKL hierarchy and weights", "export GLB and validate in a GLB viewer"]
    }
    args.output.write_text(json.dumps(report, indent=2), encoding="utf-8")
    print(json.dumps({k: report[k] for k in ("counts_by_extension", "fmdl_total", "fmdl_header_pass", "fmdl_header_review", "skeleton_files")}, indent=2))
    print(f"Wrote {args.output}")
    return 0 if report["fmdl_header_review"] == 0 else 2

if __name__ == "__main__":
    raise SystemExit(main())
