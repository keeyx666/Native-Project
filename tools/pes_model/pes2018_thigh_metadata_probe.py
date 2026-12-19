#!/usr/bin/env python3
"""Validate thigh metadata name offsets against the adjacent NUL-terminated string table."""
from __future__ import annotations
import argparse, hashlib, json, re, struct
from pathlib import Path

MODEL_NAMES=("thigh_long.model","thigh_middle.model","thigh_short.model")
EXPECTED=("dsk_hip","sk_thigh_l","sk_leg_l","sk_thigh_r","sk_leg_r","dsk_knee_l","dsk_knee_r")
CANDIDATE_BASES=tuple(range(0,65,4))

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("directory",type=Path)
    ap.add_argument("--output",type=Path,required=True)
    args=ap.parse_args()
    rows=[]; shared=None
    for filename in MODEL_NAMES:
        matches=list(args.directory.rglob(filename))
        if len(matches)!=1: raise SystemExit(f"Expected one {filename}, found {len(matches)}")
        path=matches[0]; data=path.read_bytes()
        if len(data)<64 or data[:5]!=b"MODEL": raise SystemExit(f"Invalid model: {path}")
        header=struct.unpack(">16I",data[:64]); bounds=list(header[10:16])
        if bounds!=sorted(bounds) or any(x<64 or x>len(data) for x in bounds):
            raise SystemExit(f"Invalid candidate boundaries: {path}")
        start,end=bounds[4],bounds[5]; block=data[start:end]
        if len(block)!=112: raise SystemExit(f"Expected 112-byte metadata block in {filename}, got {len(block)}")
        if shared is None: shared=block
        same=block==shared
        # Seven consecutive BE u32 values at block byte offsets 36..60.
        offsets=list(struct.unpack(">7I",block[36:64]))
        if offsets != [40,48,59,68,79,88,99]:
            raise SystemExit(f"Unexpected offset sequence in {filename}: {offsets}")
        base_results=[]
        for base in CANDIDATE_BASES:
            resolved=[]
            for value in offsets:
                pos=base+value
                endnul=data.find(bytes((0,)),start+pos)
                raw=data[start+pos:endnul] if endnul!=-1 else b""
                try: text=raw.decode("ascii")
                except UnicodeDecodeError: text=""
                resolved.append(text)
            base_results.append({"base":base,"resolved":resolved,
                                 "exact_sequence_match":tuple(resolved)==EXPECTED})
        chosen_base=24
        resolved_records=[]
        for value,expected in zip(offsets,EXPECTED):
            relative=chosen_base+value
            absolute=start+relative
            token=expected.encode("ascii")+bytes((0,))
            if data[absolute:absolute+len(token)]!=token:
                raise SystemExit(f"Offset hypothesis failed for {filename}: base 24 + {value} != {expected}")
            resolved_records.append({"stored_value":value,"base":chosen_base,
                                      "relative_to_block":relative,"absolute_file_offset":absolute,
                                      "name":expected,"nul_terminated":True})
        rows.append({
            "file":filename,"block_start":start,"block_end":end,"block_length":len(block),
            "block_sha256":hashlib.sha256(block).hexdigest(),
            "stored_be_u32_offsets":{"block_byte_start":36,"values":offsets},
            "offset_base_hypothesis":chosen_base,
            "resolved_name_records":resolved_records,
            "base_hypothesis_comparison":base_results,
            "block_identical_to_first":same
        })
    if not all(r["block_identical_to_first"] for r in rows):
        raise SystemExit("Thigh metadata blocks differ")
    if not all(any(x["base"]==24 and x["exact_sequence_match"] for x in r["base_hypothesis_comparison"]) for r in rows):
        raise SystemExit("Base-24 hypothesis did not resolve all names")
    result={
        "validated":True,
        "offset_base_hypothesis_validated_against_expected_names":True,
        "interpretation":"Seven BE u32 values at block offsets 36..60 resolve to seven exact NUL-terminated bone-name strings when added to base 24 relative to the 112-byte block start.",
        "limitations":"This validates a string-offset table hypothesis only. It does not identify vertex attributes, indices, skin weights, bind poses, or renderer-ready geometry.",
        "models":rows
    }
    args.output.parent.mkdir(parents=True,exist_ok=True)
    args.output.write_text(json.dumps(result,indent=2),encoding="utf-8")
    print(json.dumps({"validated":True,"models":len(rows),"offsets":len(EXPECTED),"base":24}))
if __name__=="__main__": main()
