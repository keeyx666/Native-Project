#!/usr/bin/env python3
"""Validate repeated thigh metadata bytes and exact bone-name byte sequences."""
from __future__ import annotations
import argparse, hashlib, json, re, struct
from pathlib import Path

NAMES=("thigh_long.model","thigh_middle.model","thigh_short.model")
EXPECTED={"dsk_hip":64,"sk_thigh_l":72,"sk_leg_l":83,"sk_thigh_r":92,"sk_leg_r":103}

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
        names={}
        for label,offset in EXPECTED.items():
            token=label.encode("ascii")+b"\\x00"
            if chunk[offset:offset+len(token)]!=token:
                raise SystemExit(f"Name mismatch in {name} at relative byte {offset}: {label}")
            names[label]={"byte_offset":offset,"null_terminated":True}
        # Keep printable runs separate from the exact expected byte checks. The first
        # run begins one byte early because byte 63 is 0x63 ('c'), the low byte of
        # the preceding BE integer 99; it is not silently reclassified as a name.
        runs=[{"byte_offset":m.start(),"text":m.group().decode("ascii")}
              for m in re.finditer(rb"[ -~]{3,}",chunk)]
        if shared is None: shared=chunk
        same=chunk==shared
        rows.append({
            "file":name,"range_start":start,"range_end":end,"length":len(chunk),
            "range_sha256":hashlib.sha256(chunk).hexdigest(),
            "u32_be":[{"byte_offset":i*4,"value":v} for i,v in enumerate(struct.unpack(">16I",chunk[:64]))],
            "u32_le":[{"byte_offset":i*4,"value":v} for i,v in enumerate(struct.unpack("<16I",chunk[:64]))],
            "expected_bone_name_bytes":names,"printable_runs":runs,
            "exact_bytes_shared_with_first":same,
            "interpretation_limit":"Exact byte sequences validated; integer field meanings and offset base remain unassigned."
        })
    if not all(r["exact_bytes_shared_with_first"] for r in rows):
        raise SystemExit("112-byte candidate ranges are not byte-identical")
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps({"validated":True,"models":rows},indent=2),encoding="utf-8")
    print(json.dumps({"validated":True,"models":len(rows),"range_length":112,"names":len(EXPECTED)}))
if __name__=="__main__": main()
