#!/usr/bin/env python3
"""Audit WESYS length fields against physical FACE texture segment boundaries."""
from __future__ import annotations
import argparse, hashlib, json, math, zipfile
from collections import Counter
from pathlib import Path

TARGETS = {"eye_occlusion.dds", "face_normal.dds"}
VALIDATION = "dt-cpk-dds-payload-validation.json"

def entropy(data: bytes) -> float:
    if not data: return 0.0
    counts = Counter(data); n = len(data)
    return -sum((c/n) * math.log2(c/n) for c in counts.values())

def audit(archive: str | Path) -> dict:
    rows=[]
    with zipfile.ZipFile(archive) as zf:
        source=json.loads(zf.read(VALIDATION))
        for item in source["files"]:
            name=item["path"].rsplit("/",1)[-1]
            if name not in TARGETS: continue
            data=zf.read("extracted/"+item["path"])
            for seg in item.get("segments",[]):
                off=seg["header_offset"]
                hdr=data[off:off+16]
                declared=int.from_bytes(hdr[8:12],"big") if len(hdr)==16 else None
                decoded=int.from_bytes(hdr[12:16],"big") if len(hdr)==16 else None
                available=max(0,len(data)-off-16)
                prefix=data[:off]; stream=data[off+16:]
                rows.append({
                    "path":item["path"],"basename":name,"file_size":len(data),
                    "header_offset":off,"header_hex":hdr.hex(),
                    "header_signature_valid":len(hdr)==16 and hdr[:8]==b"\x01\x10\x01WESYS",
                    "declared_compressed_bytes":declared,"declared_decoded_bytes":decoded,
                    "available_stream_bytes":available,
                    "declared_equals_file_minus_header":declared==len(data)-16,
                    "declared_minus_available_equals_header_offset":declared is not None and declared-available==off,
                    "stream_starts_zlib":len(stream)>=2 and stream[0]==0x78 and ((stream[0]<<8)|stream[1])%31==0,
                    "stream_first8_hex":stream[:8].hex(),
                    "prefix_length":len(prefix),"prefix_sha256":hashlib.sha256(prefix).hexdigest() if prefix else None,
                    "prefix_entropy_bits_per_byte":round(entropy(prefix),6),
                    "prefix_distinct_byte_values":len(set(prefix)),
                    "prefix_zero_ratio":round(prefix.count(0)/len(prefix),6) if prefix else 0,
                    "prior_status":seg.get("segment_status"),
                    "prior_zlib_eof":seg.get("zlib_eof"),
                    "prior_actual_decoded_bytes":seg.get("actual_decoded_bytes"),
                })
    summary={}
    for fam in sorted(TARGETS):
        subset=[r for r in rows if r["basename"]==fam]
        summary[fam]={
            "segments":len(subset),
            "header_offsets":dict(Counter(str(r["header_offset"]) for r in subset)),
            "declared_equals_file_minus_16":sum(r["declared_equals_file_minus_header"] for r in subset),
            "declared_minus_available_equals_header_offset":sum(r["declared_minus_available_equals_header_offset"] for r in subset),
            "valid_wesys_signature":sum(r["header_signature_valid"] for r in subset),
            "zlib_stream_start":sum(r["stream_starts_zlib"] for r in subset),
            "prior_status":dict(Counter(r["prior_status"] for r in subset)),
            "prefix_entropy_range":([min(r["prefix_entropy_bits_per_byte"] for r in subset if r["prefix_length"]),max(r["prefix_entropy_bits_per_byte"] for r in subset if r["prefix_length"])] if any(r["prefix_length"] for r in subset) else None),
        }
    return {"archive":str(archive),"segment_count":len(rows),"summary":summary,
            "all_headers_valid":bool(rows) and all(r["header_signature_valid"] for r in rows),
            "all_size_relations_hold":bool(rows) and all(r["declared_equals_file_minus_header"] and r["declared_minus_available_equals_header_offset"] for r in rows),
            "all_streams_start_with_zlib":bool(rows) and all(r["stream_starts_zlib"] for r in rows),"segments":rows}

def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument("archive",type=Path);p.add_argument("--output",type=Path);a=p.parse_args()
    result=audit(a.archive); out=json.dumps(result,indent=2,sort_keys=True)
    if a.output:a.output.write_text(out+"\n",encoding="utf-8")
    print(out)
    return 0 if result["all_headers_valid"] and result["all_size_relations_hold"] and result["all_streams_start_with_zlib"] else 1
if __name__=="__main__":raise SystemExit(main())
