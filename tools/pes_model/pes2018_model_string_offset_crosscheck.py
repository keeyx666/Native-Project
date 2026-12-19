#!/usr/bin/env python3
"""Validate counted base-24 bone-name offset tables across PES model tail sections."""
from __future__ import annotations
import argparse, hashlib, json, struct
from pathlib import Path

TARGETS=("arm.model","arm_cap.model","arm_half.model","thigh_long.model","thigh_middle.model","thigh_short.model","facial.model","facial2d.model")

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("directory",type=Path)
    ap.add_argument("--output",type=Path,required=True)
    args=ap.parse_args(); rows=[]
    for filename in TARGETS:
        found=list(args.directory.rglob(filename))
        if len(found)!=1: raise SystemExit(f"Expected one {filename}, found {len(found)}")
        path=found[0]; data=path.read_bytes()
        if len(data)<64 or data[:5]!=b"MODEL": raise SystemExit(f"Invalid model: {path}")
        header=struct.unpack(">16I",data[:64]); bounds=list(header[10:16])
        if bounds!=sorted(bounds) or any(v<64 or v>len(data) for v in bounds):
            raise SystemExit(f"Invalid header boundaries: {filename}")
        start,end=bounds[4],bounds[5]; section=data[start:end]
        if len(section)<32:
            rows.append({"file":filename,"section_start":start,"section_length":len(section),
                         "status":"no_candidate_table_section","resolved_count":0})
            continue
        # Candidate descriptor: the u32 at section byte 28 is the number of
        # following BE u32 offsets, beginning at section byte 36.
        count=struct.unpack(">I",section[28:32])[0]
        if count==0 or count>64 or 36+count*4>len(section):
            raise SystemExit(f"Invalid candidate name-offset count {count} in {filename}")
        offsets=list(struct.unpack(f">{count}I",section[36:36+count*4]))
        records=[]
        for index,value in enumerate(offsets):
            relative=24+value
            absolute=start+relative
            if absolute<0 or absolute>=len(data):
                raise SystemExit(f"Offset out of file bounds in {filename}: {value}")
            nul=data.find(bytes((0,)),absolute)
            if nul<0:
                raise SystemExit(f"Missing NUL terminator in {filename} entry {index}")
            raw=data[absolute:nul]
            try: name=raw.decode("ascii")
            except UnicodeDecodeError: raise SystemExit(f"Non-ASCII name in {filename} entry {index}")
            if not name.startswith(("sk","dsk")) or not name:
                raise SystemExit(f"Offset does not resolve to expected bone-name prefix in {filename}: {name!r}")
            records.append({"index":index,"stored_value":value,"base":24,
                            "section_relative_target":relative,"file_absolute_target":absolute,
                            "name":name,"nul_terminated":True})
        rows.append({
            "file":filename,"section_start":start,"section_end":end,
            "section_length":len(section),"section_sha256":hashlib.sha256(section).hexdigest(),
            "declared_entry_count_at_section_byte_28":count,
            "offset_array_start":36,"offset_array_end":36+count*4,
            "offset_values":offsets,"resolved_count":len(records),
            "all_entries_resolve":len(records)==count,"resolved_names":records,
            "interpretation_limit":"Counted relative string-offset table hypothesis validated against exact NUL-terminated ASCII bone-name strings. No geometry, vertex, index, skin-weight, or bind-pose semantics inferred."
        })
    table_rows=[r for r in rows if "declared_entry_count_at_section_byte_28" in r]
    if not table_rows or not all(r["all_entries_resolve"] for r in table_rows):
        raise SystemExit("One or more candidate offset tables failed validation")
    result={"validated":True,"base":24,"models":rows,
            "method":"Read BE u32 count at section byte 28, then count BE u32 offsets from byte 36; each target is section_start + 24 + stored_value and must resolve to a NUL-terminated ASCII string beginning with sk/dsk.",
            "limits":"This validates a name-offset table only; no renderer-ready geometry or skinning is decoded."}
    args.output.parent.mkdir(parents=True,exist_ok=True)
    args.output.write_text(json.dumps(result,indent=2),encoding="utf-8")
    print(json.dumps({"validated":True,"tables":len(table_rows),
                      "counts":{r["file"]:r["resolved_count"] for r in rows}},indent=2))
if __name__=="__main__": main()
