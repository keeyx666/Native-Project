#!/usr/bin/env python3
"""Structural audit of PES2018 facebonepoint.bin 24-byte records."""
from __future__ import annotations
import argparse,json,struct
from pathlib import Path

def inspect(path):
    d=Path(path).read_bytes()
    if len(d)<12: raise ValueError("truncated header")
    magic,count,stride,version=struct.unpack_from(">4I",d,0)
    if magic!=12 or stride!=24 or count<=0: raise ValueError("unexpected header")
    table_end=12+count*stride
    if table_end>len(d): raise ValueError("record table exceeds file")
    rows=[]; errors=[]
    for i in range(count):
        vals=struct.unpack_from(">6I",d,12+i*stride)
        flag,name_off,p1,p2,reserved,p3=vals
        if name_off<table_end or name_off>=len(d):
            errors.append("record {} name offset out of range".format(i)); name=None
        else:
            end=d.find(b"\0",name_off)
            try: name=d[name_off:end].decode("ascii") if end>=0 else None
            except UnicodeDecodeError: name=None
        rows.append({"index":i,"flag":flag,"name_offset":name_off,"name":name,
            "field_2_offset":p1,"field_3_offset":p2,"reserved":reserved,
            "field_5_offset":p3})
    names=[r["name"] for r in rows]
    if any(n is None for n in names): errors.append("invalid or unterminated name")
    if len(set(names))!=len(names): errors.append("duplicate names")
    # Offsets are only checked as file-relative pointers; their payload meanings remain unknown.
    for r in rows:
        for key in ("field_2_offset","field_3_offset","field_5_offset"):
            if r[key]>=len(d): errors.append("record {} {} outside file".format(r["index"],key))
    return {"file":Path(path).name,"size_bytes":len(d),"header":{"magic":magic,"record_count":count,"record_size":stride,"version_or_flag":version},
      "record_table_end":table_end,"records":rows,"errors":errors,
      "gate":{"24_byte_record_layout_observed":True,"name_offsets_valid":not errors,
        "remaining_pointer_semantics_verified":False,"face_bone_parent_hierarchy_verified":False,
        "face_animation_channels_verified":False,"glb_face_rig_export_approved":False},
      "limits":"The three additional offsets are reported as opaque file-relative fields; no transform, parent, or animation meaning is inferred."}

def main():
    ap=argparse.ArgumentParser();ap.add_argument("file",type=Path);ap.add_argument("--output",type=Path,required=True);a=ap.parse_args()
    r=inspect(a.file);a.output.parent.mkdir(parents=True,exist_ok=True);a.output.write_text(json.dumps(r,indent=2)+"\n",encoding="utf-8")
    print(json.dumps({"records":len(r["records"]),"errors":r["errors"],"gate":r["gate"]},indent=2))
if __name__=="__main__":main()
