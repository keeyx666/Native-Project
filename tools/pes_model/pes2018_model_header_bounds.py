#!/usr/bin/env python3
"""Validate observed PES MODEL header boundaries without assigning section semantics."""
from __future__ import annotations
import argparse, hashlib, json, struct
from pathlib import Path

def inspect(p: Path) -> dict:
    b = p.read_bytes()
    if len(b) < 64 or b[:5] != b"MODEL":
        return {"file": p.name, "size": len(b), "status": "unknown_header"}
    words = struct.unpack(">16I", b[:64])
    # Observed layout: 11 opaque 32-bit words after the 8-byte magic/prefix.
    # The last six values appear as ascending in-file offsets in this sample set.
    offsets = list(words[10:16])
    monotonic = all(x <= y for x, y in zip(offsets, offsets[1:]))
    in_bounds = all(64 <= x <= len(b) for x in offsets)
    return {
        "file": p.name,
        "size": len(b),
        "sha256": hashlib.sha256(b).hexdigest(),
        "magic": b[:8].hex(),
        "opaque_header_words_be": list(words[2:10]),
        "candidate_offsets": offsets,
        "candidate_offsets_monotonic": monotonic,
        "candidate_offsets_in_bounds": in_bounds,
        "status": "header_bounds_pass" if monotonic and in_bounds else "header_bounds_review",
        "interpretation_limit": "Offsets are observed boundary candidates only; section meanings and geometry layout remain unknown."
    }

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("directory",type=Path)
    ap.add_argument("--output",type=Path,required=True)
    a=ap.parse_args()
    rows=[inspect(p) for p in sorted(a.directory.rglob("*.model"))]
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps(rows,indent=2),encoding="utf-8")
    print(json.dumps({"models":len(rows),"bounds_pass":sum(x.get("status")=="header_bounds_pass" for x in rows),
                      "review":sum(x.get("status")!="header_bounds_pass" for x in rows)}))
if __name__=="__main__": main()
