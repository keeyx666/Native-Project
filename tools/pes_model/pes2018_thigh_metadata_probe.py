#!/usr/bin/env python3
"""Validate repeated thigh metadata bytes and exact null-terminated name starts."""
from __future__ import annotations
import argparse, json, re, struct
from pathlib import Path

NAMES=("thigh_long.model","thigh_middle.model","thigh_short.model")
EXPECTED=("dsk_hip","sk_thigh_l","sk_leg_l","sk_thigh_r","sk_leg_r")

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("directory",type=Path)
    ap.add_argument("--output",type=Path,required=True)
    a=ap.parse_args(); rows=[]; shared=None
    for name in NAMES:
        found=list(a.directory.rglob(name))
        if len(found)!=1: raise SystemExit(f"Expected one {name}, found {len(found)}")
        p=found[0]; data=p.read_bytes()
        if len(data)<64 or data[:5]!=b"MODEL": raise SystemExit(f"Invalid model: {p}")
        words=struct.unpack(">16I",data[:64]); bounds=list(words[10:16])
        if bounds!=sorted(bounds) or any(x<64 or x>len(data) for x in bounds):
            raise SystemExit(f"Invalid candidate boundaries: {p}")
        start,end=bounds[4],bounds[5]; chunk=data[start:end]
        if len(chunk)!=112: raise SystemExit(f"Expected 112-byte range in {name}, got {len(chunk)}")
        starts=[]
        for match in re.finditer(rb"(?<![ -~])([ -~]{3,})\x00",chunk):
            try: value=match.group(1).decode("ascii")
            except UnicodeDecodeError: continue
            starts.append({"byte_offset":match.start(1),"text":value})
        exact={x["text"]:x["byte_offset"] for x in starts}
        missing=[n for n in EXPECTED if n not in exact]
        if missing: raise SystemExit(f"Missing exact null-terminated names in {name}: {missing}")
        if shared is None: shared=chunk
        same=chunk==shared
        rows.append({
            "file":name,"range_start":start,"range_end":end,"length":len(chunk),
            "range_sha256":__import__("hashlib").sha256(chunk).hexdigest(),
            "u32_be":[{"byte_offset":i*4,"value":v} for i,v in enumerate(struct.unpack(">16I",chunk[:64]))],
            "u32_le":[{"byte_offset":i*4,"value":v} for i,v in enumerate(struct.unpack("<16I",chunk[:64]))],
            "null_terminated_ascii":starts,
            "expected_name_offsets":{n:exact[n] for n in EXPECTED},
            "exact_bytes_shared_with_first":same,
            "offset_hypotheses":"Not assigned: raw integers are retained for later cross-validation; no base or field semantics inferred."
        })
    if not all(r["exact_bytes_shared_with_first"] for r in rows):
        raise SystemExit("112-byte candidate ranges are not byte-identical")
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps({"validated":True,"models":rows},indent=2),encoding="utf-8")
    print(json.dumps({"validated":True,"models":len(rows),"range_length":112,"names":len(EXPECTED)}))
if __name__=="__main__": main()
