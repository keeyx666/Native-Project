#!/usr/bin/env python3
"""Scan PES MODEL payloads for candidate repeated-record strides using byte-lane similarity.

This is a statistical heuristic only. It does not decode vertex or index formats.
"""
from __future__ import annotations
import argparse, json, math, struct
from pathlib import Path

def get_payload(path: Path) -> bytes:
    data=path.read_bytes()
    if len(data)<64 or data[:5]!=b"MODEL":
        raise ValueError(f"Invalid MODEL file: {path}")
    words=struct.unpack(">16I",data[:64])
    start,end=words[10],words[11]
    if not 64<=start<=end<=len(data):
        raise ValueError(f"Invalid candidate payload bounds: {path}")
    return data[start:end]

def score_stride(data:bytes,stride:int)->dict:
    n=len(data)//stride
    if n<8: return {"stride":stride,"records":n,"score":None}
    lanes=[]
    for col in range(stride):
        vals=data[col:n*stride:stride]
        if len(vals)<8: continue
        counts=[0]*256
        for x in vals: counts[x]+=1
        entropy=-sum((c/len(vals))*math.log2(c/len(vals)) for c in counts if c)
        lanes.append(entropy/8.0)
    # Lower average lane entropy means byte positions repeat more across records.
    mean=sum(lanes)/len(lanes) if lanes else 1.0
    return {"stride":stride,"records":n,"mean_lane_entropy_norm":round(mean,6),
            "low_entropy_lane_count":sum(x<0.35 for x in lanes),
            "lane_count":len(lanes)}

def scan(path:Path):
    data=get_payload(path)
    candidates=[score_stride(data,s) for s in range(4,257)]
    valid=[x for x in candidates if x.get("mean_lane_entropy_norm") is not None]
    valid.sort(key=lambda x:(x["mean_lane_entropy_norm"],-x["records"]))
    return {"file":path.name,"payload_size":len(data),"top_stride_candidates":valid[:20],
            "interpretation_limit":"Low byte-lane entropy may arise from padding, headers, constants, or structured data; it does not prove a record schema."}

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("directory",type=Path); ap.add_argument("--output",type=Path,required=True)
    a=ap.parse_args()
    files=[p for p in sorted(a.directory.rglob("*.model"))]
    rows=[scan(p) for p in files]
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps(rows,indent=2),encoding="utf-8")
    print(json.dumps({"models_scanned":len(rows),"stride_range":[4,256]}))
if __name__=="__main__": main()
