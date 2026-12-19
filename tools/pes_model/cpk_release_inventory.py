#!/usr/bin/env python3
"""First-pass, read-only inventory of CRI CPK binaries.

This scanner does not extract or modify assets and does not claim to parse the
full CRI UTF table. It records signatures, hashes, and printable path-like
strings so a later focused parser can target the correct tables.
"""
from __future__ import annotations
import argparse, hashlib, json, re
from pathlib import Path

EXTS = (b".skl", b".ask", b".model", b".mot", b".anm", b".bin", b".xml", b".fmdl")
MAGICS = (b"CPK ", b"@UTF", b"CRID", b"@SFL", b"@SFV", b"WESYS", b"MODEL")

def scan(path: Path):
    sha = hashlib.sha256()
    size = 0
    hits = []
    carry = b""
    pattern = re.compile(rb"[ -~]{5,260}")
    with path.open("rb") as f:
        while True:
            block = f.read(4 * 1024 * 1024)
            if not block:
                break
            sha.update(block)
            size += len(block)
            data = carry + block
            base = size - len(data)
            for m in pattern.finditer(data):
                s = m.group()
                low = s.lower()
                if any(ext in low for ext in EXTS):
                    item = {"offset": base + m.start(), "text": s.decode("ascii", "replace")[:260]}
                    if item not in hits:
                        hits.append(item)
            carry = data[-512:]
    signatures = {magic.decode("ascii", "replace"): [] for magic in MAGICS}
    carry = b""
    scanned = 0
    max_magic = max(len(x) for x in MAGICS)
    with path.open("rb") as f:
        while True:
            block = f.read(4 * 1024 * 1024)
            if not block:
                break
            data = carry + block
            base = scanned - len(carry)
            for magic in MAGICS:
                key = magic.decode("ascii", "replace")
                start = 0
                while len(signatures[key]) < 200:
                    pos = data.find(magic, start)
                    if pos < 0:
                        break
                    absolute = base + pos
                    if absolute not in signatures[key]:
                        signatures[key].append(absolute)
                    start = pos + 1
            scanned += len(block)
            carry = data[-(max_magic - 1):]
    return {
        "file": path.name, "size_bytes": size, "sha256": sha.hexdigest(),
        "signatures": signatures, "path_like_strings_count": len(hits),
        "path_like_strings": hits[:500],
        "limitations": "First-pass printable-string/signature scan only; not a complete CRI UTF/CPK table parser and not proof that a listed file is an actual entry."
    }

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("cpk", type=Path)
    ap.add_argument("--output", type=Path, required=True)
    a = ap.parse_args()
    report = scan(a.cpk)
    a.output.write_text(json.dumps(report, indent=2), encoding="utf-8")
    print(json.dumps({"file": report["file"], "size_bytes": report["size_bytes"],
                      "sha256": report["sha256"],
                      "path_like_strings_count": report["path_like_strings_count"],
                      "output": str(a.output)}))
if __name__ == "__main__":
    main()
