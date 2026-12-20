#!/usr/bin/env python3
"""Strictly validate DDS headers and mip payload lengths inside WESYS segments."""
from __future__ import annotations
import argparse, hashlib, json, struct, zlib
from collections import Counter
from pathlib import Path

def aligned_headers(raw: bytes):
    found=[]
    pos=0
    while True:
        marker=raw.find(b"WESYS",pos)
        if marker<0: break
        start=marker-3
        if start>=0 and start+16<=len(raw) and raw[start+4:start+8]==b"ESYS":
            found.append({"header_offset":start,
                          "compressed_bytes":int.from_bytes(raw[start+8:start+12],"big"),
                          "decoded_bytes":int.from_bytes(raw[start+12:start+16],"big")})
        pos=marker+1
    return found

def expected_dxt_bytes(width,height,mips,fourcc):
    block=8 if fourcc=="DXT1" else 16 if fourcc in ("DXT3","DXT5") else None
    if block is None: return None
    total=0
    for level in range(max(1,mips)):
        w=max(1,width>>level); h=max(1,height>>level)
        total+=max(1,(w+3)//4)*max(1,(h+3)//4)*block
    return total

def parse_dds(data: bytes):
    if len(data)<128 or data[:4]!=b"DDS ":
        return {"dds_header_status":"not_dds_or_short_header","decoded_length":len(data),
                "decoded_prefix_hex":data[:16].hex()}
    size,flags,height,width,pitch,depth,mips=struct.unpack_from("<7I",data,4)
    pf_size,pf_flags=struct.unpack_from("<2I",data,76)
    fourcc=data[84:88].decode("ascii","replace")
    rgbbits=struct.unpack_from("<I",data,88)[0]
    result={"dds_header_size":size,"pixel_format_size":pf_size,"width":width,
            "height":height,"pitch_or_linear_size":pitch,"depth":depth,
            "mip_count":mips,"pixel_format_flags":hex(pf_flags),
            "fourcc":fourcc,"rgb_bit_count":rgbbits,
            "decoded_length":len(data),"payload_bytes":len(data)-128}
    if size!=124 or pf_size!=32 or width==0 or height==0:
        result["dds_header_status"]="invalid_header_fields"
        return result
    expected=expected_dxt_bytes(width,height,mips,fourcc)
    if expected is None:
        result["dds_header_status"]="valid_header_unsupported_pixel_format"
        return result
    result["expected_dxt_payload_bytes"]=expected
    result["mip_payload_matches"]=expected==len(data)-128
    result["dds_header_status"]="valid_dxt_mip_payload" if result["mip_payload_matches"] else "dxt_mip_payload_size_mismatch"
    return result

def inspect(path: Path, root: Path):
    raw=path.read_bytes()
    headers=aligned_headers(raw)
    row={"path":str(path.relative_to(root)),"size":len(raw),
         "file_sha256":hashlib.sha256(raw).hexdigest(),"wesys_header_count":len(headers),
         "segments":[]}
    for i,h in enumerate(headers):
        start=h["header_offset"]; payload_start=start+16
        next_start=headers[i+1]["header_offset"] if i+1<len(headers) else len(raw)
        available=max(0,next_start-payload_start)
        comp=h["compressed_bytes"]
        if i+1<len(headers) and comp<=available:
            payload=raw[payload_start:payload_start+comp]
            size_basis="local_segment_length"
        else:
            payload=raw[payload_start:next_start]
            size_basis="whole_file_or_trailing_segment"
        seg={**h,"available_payload_bytes":available,"tested_payload_bytes":len(payload),
             "size_field_basis":size_basis}
        try:
            dec=zlib.decompressobj()
            decoded=dec.decompress(payload)+dec.flush()
            seg.update({"zlib_eof":dec.eof,"actual_decoded_bytes":len(decoded),
                        "decoded_length_matches":len(decoded)==h["decoded_bytes"]})
            if dec.eof and len(decoded)==h["decoded_bytes"]:
                seg["segment_status"]="strict_complete"
                seg.update(parse_dds(decoded))
            else:
                seg["segment_status"]="incomplete_stream"
                seg["decoded_prefix_hex"]=decoded[:16].hex()
        except zlib.error as exc:
            seg.update({"segment_status":"zlib_error","zlib_error":str(exc)})
        row["segments"].append(seg)
    return row

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("root",type=Path)
    ap.add_argument("--output",type=Path,required=True)
    a=ap.parse_args()
    rows=[]
    for p in sorted(a.root.rglob("*.dds")):
        row=inspect(p,a.root)
        if row["wesys_header_count"]: rows.append(row)
    segments=[s for r in rows for s in r["segments"]]
    summary={
        "dds_files_with_wesys":len(rows),
        "total_wesys_segments":len(segments),
        "segment_status_counts":dict(Counter(s["segment_status"] for s in segments)),
        "dds_validation_counts":dict(Counter(s.get("dds_header_status","not_checked") for s in segments)),
        "validated_dds_by_fourcc":dict(Counter(s.get("fourcc") for s in segments if s.get("dds_header_status")=="valid_dxt_mip_payload")),
        "validated_dds_dimensions":dict(Counter(f'{s["width"]}x{s["height"]}' for s in segments if s.get("dds_header_status")=="valid_dxt_mip_payload"))}
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps({"summary":summary,"files":rows},indent=2),encoding="utf-8")
    print(json.dumps(summary,indent=2))
if __name__=="__main__": main()
