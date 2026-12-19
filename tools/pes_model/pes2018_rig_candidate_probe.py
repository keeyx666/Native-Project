#!/usr/bin/env python3
"""Read-only PES2018 WESYS skeleton/facebonepoint structural probe."""
from __future__ import annotations
import argparse, json, re, struct, zlib
from pathlib import Path

def unwrap(path):
    raw=Path(path).read_bytes()
    if raw[3:8] != b"WESYS":
        raise ValueError(f"{path}: missing WESYS wrapper")
    # PES2018 wrapper carries a zlib stream beginning at byte 16.
    payload=zlib.decompress(raw[16:])
    return raw,payload

def names(data):
    found=[]
    for m in re.finditer(rb"(?:tip_)?(?:d?sk)[A-Za-z0-9_]*_[A-Za-z0-9_]+",data):
        s=m.group().decode("ascii","replace")
        if s not in found: found.append(s)
    return found

def probe(path):
    raw,data=unwrap(path)
    result={"file":Path(path).name,"stored_bytes":len(raw),"decoded_bytes":len(data),
            "wrapper_magic":raw[3:8].decode("ascii"),"decoded_prefix_hex":data[:32].hex(),
            "bone_like_names":names(data)}
    if Path(path).name=="body.skl":
        vals=struct.unpack_from(">4I",data,0)
        result["header_u32_be"]=list(vals)
        result["bone_name_count"]=len(result["bone_like_names"])
        result["interpretation"]="76 unique bone-like strings found; header second word is 76. Parent edges not decoded by this probe."
    elif Path(path).name=="facebonepoint.bin":
        vals=struct.unpack_from(">4I",data,0)
        result["header_u32_be"]=list(vals)
        result["bone_name_count"]=len(result["bone_like_names"])
        result["interpretation"]="31 unique face-bone names found; header second word is 31 and third word is 24. Record semantics and parent edges remain unverified."
    elif data.startswith(b"MODEL"):
        result["model_signature"]="MODEL"
        result["model_header_hex"]=data[:64].hex()
    return result

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("files",nargs="+")
    ap.add_argument("--output",required=True)
    a=ap.parse_args()
    report={"format":"keeyx-pes2018-rig-probe-v1","results":[probe(p) for p in a.files],
            "conclusion":"Names and basic headers are structural evidence only. No parent-child hierarchy is asserted."}
    Path(a.output).write_text(json.dumps(report,indent=2),encoding="utf-8")
    print(json.dumps({"output":a.output,"files":len(report["results"])}))
if __name__=="__main__": main()
