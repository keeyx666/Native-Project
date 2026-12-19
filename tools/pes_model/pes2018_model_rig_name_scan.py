#!/usr/bin/env python3
"""Extract printable identifiers from PES MODEL trailing ranges for rig-name comparison."""
from __future__ import annotations
import argparse, hashlib, json, re, struct
from pathlib import Path

def scan(p: Path) -> dict:
    b=p.read_bytes()
    if len(b)<64 or b[:5]!=b"MODEL":
        return {"file":p.name,"status":"unknown"}
    words=struct.unpack(">16I",b[:64])
    bounds=list(words[10:16])
    if bounds!=sorted(bounds) or any(x<64 or x>len(b) for x in bounds):
        return {"file":p.name,"status":"bounds_review"}
    start=bounds[-1]
    tail=b[start:]
    strings=[]
    for m in re.finditer(rb"[A-Za-z0-9_]{4,}",tail):
        s=m.group().decode("ascii","replace")
        if s not in strings: strings.append(s)
    bone_like=[s for s in strings if s.startswith(("sk_","dsk_","tip_sk_"))]
    return {
        "file":p.name,"size":len(b),"sha256":hashlib.sha256(b).hexdigest(),
        "trailing_range":{"start":start,"end":len(b),"size":len(tail)},
        "strings":strings,"bone_like_names":bone_like,
        "interpretation":"Printable identifiers only. Presence of bone-like names does not establish vertex skinning or bind-pose semantics."
    }

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("directory",type=Path)
    ap.add_argument("--output",type=Path,required=True)
    a=ap.parse_args()
    rows=[scan(p) for p in sorted(a.directory.rglob("*.model"))]
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps(rows,indent=2),encoding="utf-8")
    print(json.dumps({"models":len(rows),"with_bone_names":sum(bool(x.get("bone_like_names")) for x in rows)}))
if __name__=="__main__": main()
