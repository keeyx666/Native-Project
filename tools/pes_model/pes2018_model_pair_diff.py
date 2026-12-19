#!/usr/bin/env python3
"""Compare byte-identical and differing fixed-size blocks between selected PES model pairs."""
from __future__ import annotations
import argparse, hashlib, json, struct
from pathlib import Path

def payload(path:Path):
    data=path.read_bytes()
    if len(data)<64 or data[:5]!=b"MODEL":
        raise ValueError(f"Not a supported MODEL header: {path}")
    words=struct.unpack(">16I",data[:64])
    start,end=words[10],words[11]
    if not (64<=start<=end<=len(data)):
        raise ValueError(f"Invalid candidate payload bounds: {path}")
    return data,start,end

def compare(a:Path,b:Path,block:int):
    da,sa,ea=payload(a); db,sb,eb=payload(b)
    pa,pb=da[sa:ea],db[sb:eb]
    common=min(len(pa),len(pb)); full=common//block
    equal=[]; different=[]
    for i in range(full):
        off=i*block
        (equal if pa[off:off+block]==pb[off:off+block] else different).append(off)
    runs=[]
    for off in different:
        if not runs or off>runs[-1][-1]+block: runs.append([off])
        else: runs[-1].append(off)
    return {
      "pair":[a.name,b.name],"block_size":block,
      "payload_sizes":[len(pa),len(pb)],"payload_sha256":[hashlib.sha256(pa).hexdigest(),hashlib.sha256(pb).hexdigest()],
      "full_blocks_compared":full,"identical_blocks":len(equal),"different_blocks":len(different),
      "identical_block_ratio":round(len(equal)/full,6) if full else None,
      "different_runs":[{"start":r[0],"end_exclusive":r[-1]+block,"length":len(r)*block} for r in runs],
      "trailing_uncompared_bytes":[len(pa)-full*block,len(pb)-full*block],
      "interpretation_limit":"Byte similarity only; does not identify geometry, topology, materials, or skinning."
    }

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("directory",type=Path)
    ap.add_argument("--output",type=Path,required=True)
    ap.add_argument("--block-size",type=int,default=16)
    a=ap.parse_args()
    root=a.directory
    pairs=[("arm.model","arm_cap.model")]
    results=[]
    for x,y in pairs:
        px=list(root.rglob(x)); py=list(root.rglob(y))
        if len(px)!=1 or len(py)!=1: raise SystemExit(f"Expected exactly one {x} and {y}")
        results.append(compare(px[0],py[0],a.block_size))
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps(results,indent=2),encoding="utf-8")
    print(json.dumps({"pairs":len(results),"block_size":a.block_size}))
if __name__=="__main__": main()
