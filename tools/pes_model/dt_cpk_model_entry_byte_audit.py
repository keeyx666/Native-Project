#!/usr/bin/env python3
"""Compare extracted FACE model and texture asset bytes against nested CPK TOC ranges."""
from __future__ import annotations
import argparse, hashlib, json
from collections import defaultdict
from pathlib import Path
from cricodecs import cpk

ASSET_NAMES={"face_high_x360.model","hair_d_x360.model","hair_high_x360.model",
             "face.dds","face_normal.dds","face_specular_roughness.dds",
             "eye_occlusion.dds","hair_col.dds","hair_spe.dds",
             "hair_parts_col.dds","hair_parts_spe.dds","face.mtl","oral_x360.model"}

def sha(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("--source-cpk-root",type=Path,required=True)
    ap.add_argument("--extracted-root",type=Path,required=True)
    ap.add_argument("--output",type=Path,required=True)
    a=ap.parse_args()
    rows=[]
    for source in sorted(a.source_cpk_root.glob("cpk_*.cpk")):
        try:
            raw=source.read_bytes()
            archive=cpk.load(raw)
            info=archive.info()
            content_offset=info.content_offset
            entries=[e for e in info.files if e.filename.lower() in ASSET_NAMES]
            if not entries:
                continue
            for e in entries:
                family=e.filename.lower()
                extracted=a.extracted_root/source.stem/Path(e.full_path)
                row={"source_cpk":source.name,"source_cpk_sha256":sha(raw),
                     "family":family,"entry_path":e.full_path,
                     "file_offset":e.file_offset,"content_offset":content_offset,
                     "file_size":e.file_size,"extract_size":e.extract_size,
                     "is_compressed":e.is_compressed,
                     "extracted_path":str(extracted.relative_to(a.extracted_root)) if extracted.exists() else None}
                if not extracted.exists():
                    row["status"]="extracted_model_missing"
                    rows.append(row); continue
                extracted_bytes=extracted.read_bytes()
                row.update({"extracted_size":len(extracted_bytes),
                            "extracted_sha256":sha(extracted_bytes)})
                candidates=[]
                for basis,off in (("content_offset_plus_file_offset",content_offset+e.file_offset),
                                  ("file_offset_from_cpk_start",e.file_offset)):
                    item={"basis":basis,"absolute_offset":off}
                    if off>=0 and e.file_size>=0 and off+e.file_size<=len(raw):
                        block=raw[off:off+e.file_size]
                        item.update({"in_bounds":True,"stored_sha256":sha(block),
                                     "matches_extracted":len(block)==len(extracted_bytes) and block==extracted_bytes})
                    else:
                        item["in_bounds"]=False
                    candidates.append(item)
                row["source_range_candidates"]=candidates
                matches=[x["basis"] for x in candidates if x.get("matches_extracted")]
                row["matching_offset_bases"]=matches
                row["stored_equals_extracted_size"]=e.file_size==len(extracted_bytes)
                row["declared_extract_equals_extracted_size"]=e.extract_size==len(extracted_bytes)
                if not e.is_compressed and len(matches)==1 and row["stored_equals_extracted_size"]:
                    row["status"]="exact_source_bytes_confirmed"
                elif not e.is_compressed and len(matches)>1:
                    row["status"]="multiple_source_ranges_match"
                elif not e.is_compressed:
                    row["status"]="source_range_mismatch"
                else:
                    row["status"]="compressed_entry_requires_decode_comparison"
                rows.append(row)
        except Exception as exc:
            rows.append({"source_cpk":source.name,"status":"audit_error","error":repr(exc)})
    per_family=defaultdict(list)
    for row in rows:
        if "family" in row:
            per_family[row["family"]].append(row)
    summary={"asset_entry_count":sum(len(v) for v in per_family.values()),
             "family_summaries":{family:{
                 "entry_count":len(items),
                 "status_counts":{s:sum(x.get("status")==s for x in items) for s in sorted({x.get("status") for x in items})},
                 "file_offset_matches":sum("file_offset_from_cpk_start" in x.get("matching_offset_bases",[]) for x in items),
                 "content_offset_plus_file_offset_matches":sum("content_offset_plus_file_offset" in x.get("matching_offset_bases",[]) for x in items)}
                 for family,items in sorted(per_family.items())},
             "all_model_status_counts":{s:sum(x.get("status")==s for x in rows) for s in sorted({x.get("status") for x in rows})}}
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps({"summary":summary,"entries":rows},indent=2),encoding="utf-8")
    print(json.dumps(summary,indent=2))
if __name__=="__main__": main()
