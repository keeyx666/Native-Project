#!/usr/bin/env python3
"""Find long monotonic 16-bit runs in PES MODEL payloads without assigning semantics."""
from __future__ import annotations
import argparse,json,struct
from pathlib import Path

def get_payload(p):
    b=p.read_bytes()
    if len(b)<64 or b[:5]!=b"MODEL": raise ValueError(f"Invalid MODEL file: {p}")
    w=struct.unpack(">16I",b[:64]); s,e=w[10],w[11]
    if not 64<=s<=e<=len(b): raise ValueError(f"Invalid bounds: {p}")
    return b[s:e]

def runs(data,minimum):
    out=[]
    # Scan both byte orders, all 2-byte aligned offsets.
    for endian in (">","<"):
        vals=struct.unpack(endian+str(len(data)//2)+"H",data[:len(data)//2*2])
        i=0
        while i<len(vals):
            j=i+1
            step=vals[j]-vals[i] if j<len(vals) else 0
            if step not in (1,-1):
                i+=1; continue
            while j<len(vals) and vals[j]-vals[j-1]==step: j+=1
            if j-i>=minimum:
                out.append({"endian": "BE" if endian==">" else "LE","byte_offset":i*2,
                            "element_count":j-i,"step":step,"first":vals[i],"last":vals[j-1]})
            i=j
    return out

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("directory",type=Path); ap.add_argument("--output",type=Path,required=True)
    ap.add_argument("--minimum",type=int,default=8)
    a=ap.parse_args()
    files=[]
    for p in sorted(a.directory.rglob("thigh_*.model")):
        b=get_payload(p); files.append({"file":p.name,"payload_size":len(b),"monotonic_u16_runs":runs(b,a.minimum)})
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps(files,indent=2),encoding="utf-8")
    print(json.dumps({"thigh_models":len(files),"minimum_run":a.minimum}))
if __name__=="__main__": main()
