#!/usr/bin/env python3
"""Describe byte ranges delimited by observed PES MODEL header values, without guessing semantics."""
from __future__ import annotations
import argparse, hashlib, json, math, struct
from collections import Counter
from pathlib import Path

def entropy(data: bytes) -> float:
    if not data: return 0.0
    counts=Counter(data); n=len(data)
    return -sum((v/n)*math.log2(v/n) for v in counts.values())

def analyze(p: Path) -> dict:
    b=p.read_bytes()
    if len(b)<64 or b[:5]!=b"MODEL":
        return {"file":p.name,"status":"unknown"}
    w=struct.unpack(">16I",b[:64])
    bounds=list(w[10:16])
    if not all(64<=x<=len(b) for x in bounds) or bounds!=sorted(bounds):
        return {"file":p.name,"status":"bounds_review","size":len(b),"bounds":bounds}
    points=[0]+bounds+[len(b)]
    ranges=[]
    for i,(s,e) in enumerate(zip(points,points[1:])):
        chunk=b[s:e]
        aligned={str(k):s%k==0 and e%k==0 for k in (2,4,8,16)}
        ranges.append({
            "ordinal":i,"start":s,"end":e,"length":len(chunk),
            "sha256":hashlib.sha256(chunk).hexdigest(),
            "entropy_bits_per_byte":round(entropy(chunk),5),
            "alignment":aligned,
            "first_32_bytes":chunk[:32].hex(),
            "u32_be_preview":list(struct.unpack(">"+str(min(len(chunk)//4,8))+"I",chunk[:(min(len(chunk)//4,8))*4])) if len(chunk)>=4 else []
        })
    return {"file":p.name,"size":len(b),"sha256":hashlib.sha256(b).hexdigest(),
            "header_words_10_15":bounds,"ranges":ranges,
            "caution":"Range ordinals are positional only; no vertex/index/material/skin semantics are assigned."}

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("directory",type=Path)
    ap.add_argument("--output",type=Path,required=True)
    a=ap.parse_args()
    rows=[analyze(p) for p in sorted(a.directory.rglob("*.model"))]
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps(rows,indent=2),encoding="utf-8")
    print(json.dumps({"models":len(rows),"valid":sum(x.get("ranges") is not None for x in rows)}))
if __name__=="__main__": main()
