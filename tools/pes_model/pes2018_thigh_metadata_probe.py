#!/usr/bin/env python3
"""Inspect the repeated 112-byte thigh-model candidate range as raw fields and strings."""
from __future__ import annotations
import argparse,json,struct
from pathlib import Path

NAMES=("thigh_long.model","thigh_middle.model","thigh_short.model")
def main():
 ap=argparse.ArgumentParser()
 ap.add_argument("directory",type=Path); ap.add_argument("--output",type=Path,required=True)
 a=ap.parse_args(); rows=[]
 for name in NAMES:
  found=list(a.directory.rglob(name))
  if len(found)!=1: raise SystemExit(f"Expected one {name}, found {len(found)}")
  p=found[0]; b=p.read_bytes()
  if len(b)<64 or b[:5]!=b"MODEL": raise SystemExit(f"Invalid model: {p}")
  w=struct.unpack(">16I",b[:64]); offs=list(w[10:16])
  if offs!=sorted(offs) or any(x<64 or x>len(b) for x in offs): raise SystemExit(f"Bad offsets: {p}")
  # The 112-byte candidate is ordinal 5: between candidate offsets 4 and 5.
  start,end=offs[4],offs[5]; chunk=b[start:end]
  if len(chunk)!=112: raise SystemExit(f"Expected 112-byte candidate range in {name}, got {len(chunk)}")
  strings=[]; i=0
  while i<len(chunk):
   if 32<=chunk[i]<127:
    j=i
    while j<len(chunk) and 32<=chunk[j]<127: j+=1
    if j-i>=3: strings.append({"offset_in_range":i,"text":chunk[i:j].decode("ascii")})
    i=j
   else:i+=1
  rows.append({"file":name,"range_start":start,"range_end":end,"length":len(chunk),
   "hex":chunk.hex(),"u32_be_0_to_63":[{"offset":i,"value":v} for i,v in enumerate(struct.unpack(">16I",chunk[:64])) for _ in [0]],
   "u32_le_0_to_63":[{"offset":i,"value":v} for i,v in enumerate(struct.unpack("<16I",chunk[:64])) for _ in [0]],
   "printable_strings":strings,"exact_bytes_shared":True,
   "interpretation_limit":"Raw 32-bit values and printable strings only; no offset base or field semantics assigned."})
 a.output.parent.mkdir(parents=True,exist_ok=True)
 a.output.write_text(json.dumps(rows,indent=2),encoding="utf-8")
 print(json.dumps({"files":len(rows),"range_length":112}))
if __name__=="__main__":main()
