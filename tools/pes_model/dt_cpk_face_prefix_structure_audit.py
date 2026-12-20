#!/usr/bin/env python3
"""Characterize opaque leading regions before WESYS headers in FACE DT CPK textures."""
from __future__ import annotations
import argparse, collections, hashlib, json, zipfile, zlib
from pathlib import Path

ENTRY_AUDIT="dt-cpk-face-asset-entry-byte-audit.json"
REGION_INVENTORY="dt-cpk-wesys-region-inventory.json"
TARGETS={"eye_occlusion.dds","face_normal.dds"}
SIGNATURES={"DDS":b"DDS ","CPK":b"CPK ","WESYS":b"WESYS","PNG":b"\x89PNG\r\n\x1a\n","JPEG":b"\xff\xd8\xff","ZIP":b"PK\x03\x04"}

def audit(archive: str|Path)->dict:
    with zipfile.ZipFile(archive) as zf:
        entries=json.loads(zf.read(ENTRY_AUDIT))["entries"]
        inventory={x["path"]:x for x in json.loads(zf.read(REGION_INVENTORY))["files"]}
        rows=[]
        for entry in entries:
            family=entry["family"]
            if family not in TARGETS: continue
            item=inventory.get(entry["extracted_path"])
            if not item or not item.get("leading_region"): continue
            region=item["leading_region"]; length=region["length"]
            data=zf.read("extracted/"+entry["extracted_path"]); prefix=data[:length]
            if len(prefix)!=length: raise ValueError("leading region exceeds extracted entry")
            raw=zf.read("nested-cpk-source/"+entry["source_cpk"])
            start,end=entry["file_offset"],entry["file_offset"]+entry["file_size"]
            if end>len(raw): raise ValueError("CPK entry range out of bounds")
            if raw[start:end]!=data: raise ValueError("raw CPK entry differs from extracted member")
            hits={name:[i for i in range(len(prefix)) if prefix.startswith(sig,i)] for name,sig in SIGNATURES.items()}
            candidates=[]; probes=[]
            for i in range(len(prefix)-1):
                a,b=prefix[i],prefix[i+1]
                if a==0x78 and ((a<<8)|b)%31==0 and (b&0x20)==0:
                    candidates.append(i)
                    try:
                        stream=zlib.decompressobj(); decoded=stream.decompress(prefix[i:])
                        probes.append({"offset":i,"status":"eof" if stream.eof else "incomplete","decoded_bytes":len(decoded)})
                    except zlib.error as exc:
                        probes.append({"offset":i,"status":"zlib_error","error":str(exc)})
            rows.append({"source_cpk":entry["source_cpk"],"family":family,"entry_path":entry["entry_path"],
                "cpk_file_offset":start,"cpk_entry_size":entry["file_size"],"prefix_length":length,
                "prefix_sha256":hashlib.sha256(prefix).hexdigest(),
                "prefix_entropy_bits_per_byte":region.get("shannon_entropy_bits_per_byte"),
                "prefix_distinct_byte_values":region.get("distinct_byte_values"),
                "signature_offsets":hits,"zlib_header_candidate_offsets":candidates,
                "zlib_probe_results":probes,"raw_cpk_entry_matches_extracted":True})
    summaries={}
    for family in sorted(TARGETS):
        subset=[r for r in rows if r["family"]==family]
        summaries[family]={"prefix_count":len(subset),
            "prefix_lengths":dict(collections.Counter(str(r["prefix_length"]) for r in subset)),
            "unique_prefix_hashes":len({r["prefix_sha256"] for r in subset}),
            "zlib_header_candidate_count":sum(len(r["zlib_header_candidate_offsets"]) for r in subset),
            "zlib_probe_statuses":dict(collections.Counter(p["status"] for r in subset for p in r["zlib_probe_results"])),
            "known_signature_hits":{sig:sum(len(r["signature_offsets"][sig]) for r in subset) for sig in SIGNATURES}}
    return {"scope":"FACE DT CPK only; original assets read-only; no Body Global; no prefix transformation or GLB export",
        "prefix_count":len(rows),"all_raw_cpk_entries_match_extracted":bool(rows) and all(r["raw_cpk_entry_matches_extracted"] for r in rows),
        "family_summaries":summaries,"rows":rows}

def main()->int:
    p=argparse.ArgumentParser(description=__doc__);p.add_argument("archive",type=Path);p.add_argument("--output",type=Path);a=p.parse_args()
    result=audit(a.archive); rendered=json.dumps(result,indent=2,sort_keys=True)
    if a.output:a.output.write_text(rendered+"\n",encoding="utf-8")
    print(rendered);return 0 if result["all_raw_cpk_entries_match_extracted"] else 1
if __name__=="__main__":raise SystemExit(main())
