#!/usr/bin/env python3
"""Hash opaque leading regions and inter-segment gaps without interpreting them."""
from __future__ import annotations
import argparse, hashlib, json
from collections import Counter, defaultdict
from pathlib import Path

def sha(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()

def aligned_headers(raw: bytes):
    out=[]; pos=0
    while True:
        marker=raw.find(b"WESYS",pos)
        if marker<0: break
        start=marker-3
        if start>=0 and start+16<=len(raw) and raw[start+4:start+8]==b"ESYS":
            out.append({"header_offset":start,
                        "compressed_bytes":int.from_bytes(raw[start+8:start+12],"big"),
                        "decoded_bytes":int.from_bytes(raw[start+12:start+16],"big")})
        pos=marker+1
    return out

def region(data: bytes, start: int, end: int):
    block=data[start:end]
    return {"start":start,"end":end,"length":len(block),"sha256":sha(block),
            "nonzero_bytes":sum(b!=0 for b in block),"all_zero":not any(block),
            "first16_hex":block[:16].hex(),"last16_hex":block[-16:].hex()}

def inspect(path: Path, root: Path):
    raw=path.read_bytes(); headers=aligned_headers(raw)
    if not headers: return None
    row={"path":str(path.relative_to(root)),"size":len(raw),
         "sha256":sha(raw),"header_count":len(headers),
         "headers":headers,"leading_region":None,"inter_segment_gaps":[]}
    first=headers[0]["header_offset"]
    if first:
        row["leading_region"]=region(raw,0,first)
    for i in range(len(headers)-1):
        current=headers[i]; nxt=headers[i+1]["header_offset"]
        payload_end=current["header_offset"]+16+current["compressed_bytes"]
        if payload_end<=nxt:
            row["inter_segment_gaps"].append(region(raw,payload_end,nxt))
        else:
            row["inter_segment_gaps"].append({"start":payload_end,"end":nxt,
                                               "length":None,"status":"declared_segment_overlaps_next_header"})
    return row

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
    prefixes=[r["leading_region"] for r in rows if r["leading_region"]]
    gaps=[g for r in rows for g in r["inter_segment_gaps"] if g.get("length") is not None]
    p_groups=defaultdict(list)
    for r in rows:
        if r["leading_region"]:
            p_groups[(r["leading_region"]["length"],r["leading_region"]["sha256"])].append(r["path"])
    g_groups=defaultdict(list)
    for r in rows:
        for i,g in enumerate(r["inter_segment_gaps"]):
            if g.get("length") is not None:
                g_groups[(g["length"],g["sha256"])].append({"path":r["path"],"gap_index":i})
    summary={"files_with_wesys":len(rows),
             "files_with_nonempty_leading_region":len(prefixes),
             "leading_region_length_counts":dict(Counter(str(x["length"]) for x in prefixes)),
             "leading_region_unique_hashes":len(p_groups),
             "leading_region_duplicate_groups":[{"length":k[0],"sha256":k[1],"paths":v} for k,v in p_groups.items() if len(v)>1],
             "inter_segment_gap_count":len(gaps),
             "inter_segment_gap_length_counts":dict(Counter(str(x["length"]) for x in gaps)),
             "inter_segment_gap_unique_hashes":len(g_groups),
             "inter_segment_gap_duplicate_groups":[{"length":k[0],"sha256":k[1],"occurrences":v} for k,v in g_groups.items() if len(v)>1],
             "all_leading_regions_all_zero":all(x["all_zero"] for x in prefixes)}
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps({"summary":summary,"files":rows},indent=2),encoding="utf-8")
    print(json.dumps(summary,indent=2))
if __name__=="__main__": main()
