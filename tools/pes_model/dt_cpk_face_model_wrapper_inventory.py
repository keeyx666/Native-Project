#!/usr/bin/env python3
"""Read-only classifier for per-player FACE MODEL outer wrappers; no guessed decoding."""
from __future__ import annotations
import argparse, hashlib, json, struct, zlib
from collections import defaultdict
from pathlib import Path

def inspect(path: Path, root: Path):
    raw=path.read_bytes()
    row={"path":str(path.relative_to(root)),"size":len(raw),
         "sha256":hashlib.sha256(raw).hexdigest(),"prefix16_hex":raw[:16].hex(),
         "wesys_magic_offsets":[]}
    pos=0
    while True:
        pos=raw.find(b"WESYS",pos)
        if pos<0: break
        row["wesys_magic_offsets"].append(pos); pos+=1
    if row["wesys_magic_offsets"]:
        off=row["wesys_magic_offsets"][0]
        row["classification"]="wesys_signature_present"
        if off==3 and len(raw)>=16:
            compressed=int.from_bytes(raw[8:12],"big")
            declared=int.from_bytes(raw[12:16],"big")
            payload=raw[16:]
            row.update({"wrapper_signature_offset":off,"declared_compressed_bytes":compressed,
                        "actual_payload_bytes":len(payload),"declared_decoded_bytes":declared,
                        "compressed_length_matches":compressed==len(payload)})
            try:
                dec=zlib.decompressobj()
                decoded=dec.decompress(payload)+dec.flush()
                row.update({"zlib_eof":dec.eof,"actual_decoded_bytes":len(decoded),
                            "decoded_length_matches":len(decoded)==declared,
                            "decoded_magic_hex":decoded[:8].hex(),
                            "decoded_model_magic":decoded[:8]==b"MODEL\\0\\0\\0"})
                row["classification"]="wesys_model_candidate_valid" if dec.eof and len(decoded)==declared and decoded.startswith(b"MODEL\\0\\0\\0") else "wesys_candidate_incomplete_or_nonmodel"
            except zlib.error as exc:
                row.update({"zlib_error":str(exc),"classification":"wesys_candidate_zlib_error"})
        else:
            row["classification"]="wesys_signature_at_unexpected_offset"
    else:
        row["classification"]="unrecognized_outer_prefix"
    return row

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("root",type=Path); ap.add_argument("--output",type=Path,required=True)
    a=ap.parse_args()
    rows=[inspect(p,a.root) for p in sorted(a.root.rglob("face_high_x360.model"))]
    groups=defaultdict(list)
    for r in rows: groups[r["prefix16_hex"]].append(r["path"])
    summary={"model_count":len(rows),
             "classification_counts":{k:sum(x["classification"]==k for x in rows) for k in sorted({x["classification"] for x in rows})},
             "unique_prefix_count":len(groups),
             "prefix_groups":[{"prefix16_hex":k,"count":len(v),"paths":v} for k,v in sorted(groups.items())]}
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps({"summary":summary,"models":rows},indent=2),encoding="utf-8")
    print(json.dumps(summary,indent=2))
if __name__=="__main__": main()
