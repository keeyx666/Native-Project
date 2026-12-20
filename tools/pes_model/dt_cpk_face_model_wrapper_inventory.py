#!/usr/bin/env python3
"""Read-only WESYS boundary classifier for per-player face and hair MODEL files."""
from __future__ import annotations
import argparse, hashlib, json, zlib
from collections import defaultdict
from pathlib import Path

MODEL_FAMILIES={"face_high_x360.model","hair_d_x360.model","hair_high_x360.model"}

def inspect(path: Path, root: Path):
    raw=path.read_bytes()
    row={"path":str(path.relative_to(root)),"family":path.name,"size":len(raw),
         "sha256":hashlib.sha256(raw).hexdigest(),"prefix16_hex":raw[:16].hex(),
         "wesys_magic_offsets":[]}
    pos=0
    while True:
        pos=raw.find(b"WESYS",pos)
        if pos<0: break
        row["wesys_magic_offsets"].append(pos); pos+=1
    if not row["wesys_magic_offsets"]:
        row["classification"]="unrecognized_outer_prefix"
        return row
    off=row["wesys_magic_offsets"][0]
    wrapper_start=off-3
    if wrapper_start<0 or wrapper_start+16>len(raw) or raw[wrapper_start+4:wrapper_start+8]!=b"ESYS":
        row["classification"]="wesys_signature_without_valid_header_alignment"
        return row
    compressed=int.from_bytes(raw[wrapper_start+8:wrapper_start+12],"big")
    declared=int.from_bytes(raw[wrapper_start+12:wrapper_start+16],"big")
    payload=raw[wrapper_start+16:]
    row.update({"wrapper_signature_offset":off,"wrapper_header_offset":wrapper_start,
                "prefix_bytes_before_wrapper":wrapper_start,
                "declared_compressed_bytes":compressed,"actual_zlib_payload_bytes":len(payload),
                "declared_decoded_bytes":declared,
                "declared_compressed_matches_payload":compressed==len(payload),
                "declared_compressed_matches_file_minus_16":compressed==len(raw)-16,
                "compressed_size_minus_payload":compressed-len(payload)})
    try:
        dec=zlib.decompressobj()
        decoded=dec.decompress(payload)+dec.flush()
        row.update({"zlib_eof":dec.eof,"actual_decoded_bytes":len(decoded),
                    "decoded_length_matches":len(decoded)==declared,
                    "decoded_magic_hex":decoded[:8].hex(),
                    "decoded_model_magic":decoded[:8]==b"MODEL\\0\\0\\0"})
        if dec.eof and len(decoded)==declared and decoded.startswith(b"MODEL\\0\\0\\0"):
            row["classification"]="wesys_model_candidate_valid"
        elif decoded.startswith(b"MODEL\\0\\0\\0"):
            row["classification"]="wesys_model_stream_incomplete"
        else:
            row["classification"]="wesys_stream_nonmodel_or_incomplete"
    except zlib.error as exc:
        row.update({"zlib_error":str(exc),"classification":"wesys_candidate_zlib_error"})
    return row

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("root",type=Path); ap.add_argument("--output",type=Path,required=True)
    a=ap.parse_args()
    files=sorted(p for p in a.root.rglob("*.model") if p.name.lower() in MODEL_FAMILIES)
    rows=[inspect(p,a.root) for p in files]
    families={}
    for family in sorted(MODEL_FAMILIES):
        selected=[x for x in rows if x["family"].lower()==family]
        families[family]={
            "model_count":len(selected),
            "classification_counts":{k:sum(x["classification"]==k for x in selected) for k in sorted({x["classification"] for x in selected})},
            "wrapper_offset_counts":{str(k):sum(x.get("wrapper_header_offset")==k for x in selected) for k in sorted({x.get("wrapper_header_offset") for x in selected if x.get("wrapper_header_offset") is not None})},
            "compressed_size_matches_file_minus_16":sum(x.get("declared_compressed_matches_file_minus_16") is True for x in selected)}
    by_folder=defaultdict(dict)
    for row in rows:
        by_folder[str(Path(row["path"]).parent)][row["family"].lower()]=row
    face_hair_d=[]
    for folder, items in sorted(by_folder.items()):
        face=items.get("face_high_x360.model"); hair=items.get("hair_d_x360.model")
        if face and hair:
            face_off=face.get("wrapper_header_offset"); hair_off=hair.get("wrapper_header_offset")
            face_hair_d.append({"player_folder":folder,"face_wrapper_offset":face_off,
                                "hair_d_wrapper_offset":hair_off,
                                "same_wrapper_offset":face_off is not None and face_off==hair_off})
    groups=defaultdict(list)
    for r in rows: groups[r["prefix16_hex"]].append(r["path"])
    summary={"model_count":len(rows),"family_summaries":families,
             "classification_counts":{k:sum(x["classification"]==k for x in rows) for k in sorted({x["classification"] for x in rows})},
             "face_hair_d_paired_folder_count":len(face_hair_d),
             "face_hair_d_same_wrapper_offset_count":sum(x["same_wrapper_offset"] for x in face_hair_d),
             "unique_prefix_count":len(groups),
             "prefix_groups":[{"prefix16_hex":k,"count":len(v),"paths":v} for k,v in sorted(groups.items())]}
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps({"summary":summary,"face_hair_d_pairs":face_hair_d,"models":rows},indent=2),encoding="utf-8")
    print(json.dumps(summary,indent=2))
if __name__=="__main__": main()
