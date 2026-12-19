#!/usr/bin/env python3
"""Probe PES MODEL main payload as competing numeric encodings; no geometry schema assumed."""
from __future__ import annotations
import argparse, hashlib, json, math, struct
from pathlib import Path

def finite_float_stats(buf: bytes, endian: str) -> dict:
    n=len(buf)//4
    vals=struct.unpack(endian+str(n)+"f",buf[:n*4]) if n else ()
    finite=[x for x in vals if math.isfinite(x)]
    plausible=[x for x in finite if abs(x)<1e6]
    return {
        "float32_count":n,
        "finite_count":len(finite),
        "plausible_abs_lt_1e6":len(plausible),
        "min":min(plausible) if plausible else None,
        "max":max(plausible) if plausible else None,
        "sample_first_16":list(vals[:16])
    }

def probe(p:Path)->dict:
    b=p.read_bytes()
    if len(b)<64 or b[:5]!=b"MODEL":
        return {"file":p.name,"status":"unknown"}
    w=struct.unpack(">16I",b[:64]); bounds=list(w[10:16])
    if bounds!=sorted(bounds) or any(x<64 or x>len(b) for x in bounds):
        return {"file":p.name,"status":"bounds_review","bounds":bounds}
    start,end=bounds[0],bounds[1]
    payload=b[start:end]
    return {
        "file":p.name,"size":len(b),"main_payload":{"start":start,"end":end,"size":len(payload),
        "sha256":hashlib.sha256(payload).hexdigest(),
        "u16_be_first_32":list(struct.unpack(">16H",payload[:32])),
        "u16_le_first_32":list(struct.unpack("<16H",payload[:32])),
        "u32_be_first_16":list(struct.unpack(">8I",payload[:32])),
        "u32_le_first_16":list(struct.unpack("<8I",payload[:32])),
        "float32_be":finite_float_stats(payload,">"),
        "float32_le":finite_float_stats(payload,"<")},
        "caution":"These are competing raw interpretations, not decoded vertices, indices, or weights."
    }

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("directory",type=Path)
    ap.add_argument("--output",type=Path,required=True)
    a=ap.parse_args()
    rows=[probe(p) for p in sorted(a.directory.rglob("*.model"))]
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps(rows,indent=2),encoding="utf-8")
    print(json.dumps({"models":len(rows),"probed":sum("main_payload" in x for x in rows)}))
if __name__=="__main__": main()
