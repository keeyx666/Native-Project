#!/usr/bin/env python3
"""Cross-check candidate base-24 string offsets in decoded PES model tail sections."""
from __future__ import annotations
import argparse, hashlib, json, re, struct
from pathlib import Path

TARGETS=("arm.model","arm_cap.model","arm_half.model","thigh_long.model","thigh_middle.model","thigh_short.model","facial.model","facial2d.model")

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("directory",type=Path)
    ap.add_argument("--output",type=Path,required=True)
    args=ap.parse_args(); models=[]
    for filename in TARGETS:
        found=list(args.directory.rglob(filename))
        if len(found)!=1: raise SystemExit(f"Expected one {filename}, found {len(found)}")
        path=found[0]; data=path.read_bytes()
        if len(data)<64 or data[:5]!=b"MODEL": raise SystemExit(f"Invalid model: {path}")
        h=struct.unpack(">16I",data[:64]); bounds=list(h[10:16])
        if bounds!=sorted(bounds) or any(v<64 or v>len(data) for v in bounds):
            raise SystemExit(f"Invalid header boundaries: {filename}")
        start,end=bounds[4],bounds[5]; section=data[start:end]
        # Recognize exact NUL-terminated printable ASCII string starts.
        starts={}
        for m in re.finditer(rb"[ -~]+" + bytes((0,)),section):
            try: value=m.group()[:-1].decode("ascii")
            except UnicodeDecodeError: continue
            starts[m.start()]=value
        # Examine aligned BE words in the leading metadata area. Keep every
        # raw value; a hit is only a value whose base-24 target is a string start.
        words=[]
        scan_end=min(200,len(section)-3)
        for offset in range(24,scan_end,4):
            value=struct.unpack(">I",section[offset:offset+4])[0]
            target=24+value
            name=starts.get(target)
            words.append({"field_byte_offset":offset,"value":value,
                          "base24_target_byte_offset":target,
                          "exact_string_start":name is not None,
                          "resolved_name":name})
        hits=[w for w in words if w["exact_string_start"]]
        models.append({
            "file":filename,"section_start":start,"section_end":end,
            "section_length":len(section),
            "section_sha256":hashlib.sha256(section).hexdigest(),
            "header_word_7_at_byte_28":h[7],
            "candidate_be_words":words,
            "base24_exact_string_start_hits":hits,
            "hit_count":len(hits),
            "interpretation_limit":"A base-24 target matching an exact NUL-terminated ASCII string start is a candidate string-offset match only. Non-matches remain raw and no field/count semantics are assigned."
        })
    result={"models":models,"base_hypothesis":24,
            "method":"For each candidate BE u32 at section-relative aligned offsets 24..196, test section-relative target 24+value against exact NUL-terminated ASCII string starts.",
            "limits":"Does not decode vertex data, indices, skin weights, bind poses, or renderer semantics."}
    args.output.parent.mkdir(parents=True,exist_ok=True)
    args.output.write_text(json.dumps(result,indent=2),encoding="utf-8")
    print(json.dumps({"models":len(models),"hits":{m["file"]:m["hit_count"] for m in models}}))
if __name__=="__main__": main()
