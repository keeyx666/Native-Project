#!/usr/bin/env python3
"""Compare extracted per-player face MODEL bytes against raw nested CPK TOC ranges."""
from __future__ import annotations
import argparse, hashlib, json
from pathlib import Path
from cricodecs import cpk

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
        row={"source_cpk":source.name,"source_cpk_sha256":sha(source.read_bytes())}
        try:
            raw=source.read_bytes()
            archive=cpk.load(raw)
            info=archive.info()
            content_offset=info.content_offset
            entries=[e for e in info.files if e.filename.lower()=="face_high_x360.model"]
            if len(entries)!=1:
                row.update({"status":"model_entry_count_unexpected","model_entry_count":len(entries)})
                rows.append(row); continue
            e=entries[0]
            extracted=a.extracted_root/source.stem/Path(e.full_path)
            erow={"entry_path":e.full_path,"file_offset":e.file_offset,
                  "content_offset":content_offset,"file_size":e.file_size,
                  "extract_size":e.extract_size,"is_compressed":e.is_compressed,
                  "extracted_path":str(extracted.relative_to(a.extracted_root)) if extracted.exists() else None}
            if not extracted.exists():
                row.update({"status":"extracted_model_missing","entry":erow})
                rows.append(row); continue
            extracted_bytes=extracted.read_bytes()
            erow["extracted_size"]=len(extracted_bytes)
            erow["extracted_sha256"]=sha(extracted_bytes)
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
            erow["source_range_candidates"]=candidates
            matches=[x["basis"] for x in candidates if x.get("matches_extracted")]
            erow["matching_offset_bases"]=matches
            erow["stored_equals_extracted_size"]=e.file_size==len(extracted_bytes)
            erow["declared_extract_equals_extracted_size"]=e.extract_size==len(extracted_bytes)
            if not e.is_compressed and len(matches)==1 and erow["stored_equals_extracted_size"]:
                status="exact_source_bytes_confirmed"
            elif not e.is_compressed and len(matches)>1:
                status="multiple_source_ranges_match"
            elif not e.is_compressed:
                status="source_range_mismatch"
            else:
                status="compressed_entry_requires_decode_comparison"
            row.update({"status":status,"entry":erow})
        except Exception as exc:
            row.update({"status":"audit_error","error":repr(exc)})
        rows.append(row)
    summary={"source_cpk_count":len(rows),
             "exact_source_bytes_confirmed":sum(x.get("status")=="exact_source_bytes_confirmed" for x in rows),
             "source_range_mismatch":sum(x.get("status")=="source_range_mismatch" for x in rows),
             "other_statuses":{s:sum(x.get("status")==s for x in rows) for s in sorted({x.get("status") for x in rows if x.get("status")!="exact_source_bytes_confirmed"})}}
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps({"summary":summary,"packages":rows},indent=2),encoding="utf-8")
    print(json.dumps(summary,indent=2))
if __name__=="__main__": main()
