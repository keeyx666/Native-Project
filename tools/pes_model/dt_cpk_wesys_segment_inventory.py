#!/usr/bin/env python3
"""Inventory every aligned WESYS segment in extracted nested-CPK assets."""
from __future__ import annotations
import argparse, hashlib, json, zlib
from collections import defaultdict
from pathlib import Path

def sha(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()

def aligned_headers(raw: bytes):
    found=[]
    pos=0
    while True:
        marker=raw.find(b"WESYS",pos)
        if marker<0: break
        start=marker-3
        if start>=0 and start+16<=len(raw) and raw[start+4:start+8]==b"ESYS":
            found.append({"marker_offset":marker,"header_offset":start,
                          "compressed_bytes":int.from_bytes(raw[start+8:start+12],"big"),
                          "decoded_bytes":int.from_bytes(raw[start+12:start+16],"big")})
        pos=marker+1
    return found

def inspect(path: Path, root: Path):
    raw=path.read_bytes()
    headers=aligned_headers(raw)
    if not headers:
        return None
    segments=[]
    for i,h in enumerate(headers):
        start=h["header_offset"]
        payload_start=start+16
        next_start=headers[i+1]["header_offset"] if i+1<len(headers) else len(raw)
        available=max(0,next_start-payload_start)
        comp=h["compressed_bytes"]
        if comp==len(raw)-16:
            basis="whole_file_minus_16"
        elif comp<=available:
            basis="local_segment_length"
        else:
            basis="declared_length_exceeds_segment_boundary"
        if basis=="local_segment_length":
            payload=raw[payload_start:payload_start+comp]
        else:
            payload=raw[payload_start:next_start]
        item={**h,"next_header_offset":next_start if i+1<len(headers) else None,
              "available_payload_bytes_before_next_header_or_eof":available,
              "payload_bytes_tested":len(payload),"size_field_basis":basis,
              "compressed_length_matches_tested_payload":comp==len(payload)}
        try:
            dec=zlib.decompressobj()
            decoded=dec.decompress(payload)+dec.flush()
            magic=decoded[:16]
            if magic.startswith(b"MODEL\0\0\0"): kind="MODEL"
            elif magic.startswith(b"DDS "): kind="DDS"
            elif magic.lstrip().startswith(b"<"): kind="XML"
            else: kind="unknown"
            item.update({"zlib_eof":dec.eof,"actual_decoded_bytes":len(decoded),
                         "decoded_length_matches":len(decoded)==h["decoded_bytes"],
                         "decoded_magic_hex":magic.hex(),"decoded_kind":kind,
                         "strict_complete":dec.eof and len(decoded)==h["decoded_bytes"]})
            if item["strict_complete"]:
                item["classification"]="complete_segment"
            elif magic.startswith((b"MODEL\0\0\0",b"DDS ")) or magic.lstrip().startswith(b"<"):
                item["classification"]="recognized_partial_segment"
            else:
                item["classification"]="incomplete_or_nonmatching_segment"
        except zlib.error as exc:
            item.update({"zlib_error":str(exc),"classification":"zlib_error"})
        segments.append(item)
    return {"path":str(path.relative_to(root)),"basename":path.name,
            "size":len(raw),"sha256":sha(raw),"wesys_header_count":len(headers),
            "segments":segments}

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("root",type=Path)
    ap.add_argument("--output",type=Path,required=True)
    a=ap.parse_args()
    rows=[]
    for p in sorted(a.root.rglob("*")):
        if p.is_file():
            item=inspect(p,a.root)
            if item: rows.append(item)
    by_name=defaultdict(list)
    by_kind=defaultdict(list)
    all_segments=[s for row in rows for s in row["segments"]]
    for row in rows: by_name[row["basename"].lower()].append(row)
    for seg in all_segments: by_kind[seg.get("decoded_kind","unknown")].append(seg)
    summary={
        "files_with_wesys":len(rows),
        "files_with_multiple_wesys_headers":sum(x["wesys_header_count"]>1 for x in rows),
        "total_wesys_segments":len(all_segments),
        "segment_classifications":{k:sum(x["classification"]==k for x in all_segments) for k in sorted({x["classification"] for x in all_segments})},
        "size_field_basis_counts":{k:sum(x["size_field_basis"]==k for x in all_segments) for k in sorted({x["size_field_basis"] for x in all_segments})},
        "decoded_kind_counts":{k:len(v) for k,v in sorted(by_kind.items())},
        "file_name_summaries":{name:{
            "file_count":len(items),
            "header_count_distribution":{str(n):sum(x["wesys_header_count"]==n for x in items) for n in sorted({x["wesys_header_count"] for x in items})},
            "header_offsets":{str(off):sum(any(s["header_offset"]==off for s in x["segments"]) for x in items) for off in sorted({s["header_offset"] for x in items for s in x["segments"]})},
            "segment_status_counts":{k:sum(s["classification"]==k for x in items for s in x["segments"]) for k in sorted({s["classification"] for x in items for s in x["segments"]})}}
            for name,items in sorted(by_name.items())}}
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps({"summary":summary,"files":rows},indent=2),encoding="utf-8")
    print(json.dumps(summary,indent=2))
if __name__=="__main__": main()
