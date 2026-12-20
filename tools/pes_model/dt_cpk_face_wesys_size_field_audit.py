#!/usr/bin/env python3
"""Audit WESYS size-field arithmetic for FACE DDS entries without altering payloads."""
from __future__ import annotations
import argparse, json, zipfile, zlib
from collections import Counter
from pathlib import Path

TARGETS={"eye_occlusion.dds","face_normal.dds"}

def inspect_archive(path: str | Path) -> dict:
    with zipfile.ZipFile(path) as zf:
        inventory=json.loads(zf.read("dt-cpk-wesys-segment-inventory.json"))
        rows=[]
        for item in inventory["files"]:
            if item["basename"] not in TARGETS:
                continue
            raw=zf.read("extracted/"+item["path"])
            seg=item["segments"][0]
            offset=seg["header_offset"]
            header=raw[offset:offset+16]
            if len(header)!=16 or header[:7]!=b"\x01\x10\x01WESYS":
                raise ValueError(f"invalid WESYS header: {item['path']}")
            declared_comp=int.from_bytes(header[8:12],"big")
            declared_dec=int.from_bytes(header[12:16],"big")
            payload=raw[offset+16:]
            dec=zlib.decompressobj()
            decoded_len=0
            error=None
            try:
                for start in range(0,len(payload),1024):
                    decoded_len+=len(dec.decompress(payload[start:start+1024]))
            except zlib.error as exc:
                error=str(exc)
            if error is None:
                try:
                    decoded_len+=len(dec.flush())
                except zlib.error as exc:
                    error=str(exc)
            rows.append({
                "path":item["path"],"file_size":len(raw),"header_offset":offset,
                "declared_compressed_field":declared_comp,
                "declared_decoded_field":declared_dec,
                "physical_payload_bytes":len(payload),
                "declared_field_equals_file_minus_16":declared_comp==len(raw)-16,
                "field_minus_physical_payload":declared_comp-len(payload),
                "field_delta_equals_header_offset":declared_comp-len(payload)==offset,
                "decoded_bytes_before_end_or_error":decoded_len,
                "decoded_length_matches_field":decoded_len==declared_dec,
                "zlib_eof":dec.eof,"zlib_error":error,
                "unused_data_bytes":len(dec.unused_data),
                "unconsumed_tail_bytes":len(dec.unconsumed_tail),
            })
    offsets=Counter(str(r["header_offset"]) for r in rows)
    return {
        "target_entries":len(rows),
        "header_offset_counts":dict(sorted(offsets.items(),key=lambda x:int(x[0]))),
        "field_equals_file_minus_16":sum(r["declared_field_equals_file_minus_16"] for r in rows),
        "field_delta_equals_header_offset":sum(r["field_delta_equals_header_offset"] for r in rows),
        "zlib_eof_count":sum(r["zlib_eof"] for r in rows),
        "zlib_error_count":sum(bool(r["zlib_error"]) for r in rows),
        "rows":rows,
    }

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("archive",type=Path); p.add_argument("--output",type=Path)
    a=p.parse_args(); result=inspect_archive(a.archive)
    rendered=json.dumps(result,indent=2,sort_keys=True)
    if a.output:a.output.write_text(rendered+"\n",encoding="utf-8")
    print(rendered)
if __name__=="__main__": main()
