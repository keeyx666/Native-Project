#!/usr/bin/env python3
"""Bounds-checked structural inventory for FACE v5 DIF payloads in face.xml."""
from __future__ import annotations
import argparse, base64, hashlib, json, math, struct, zlib
from collections import Counter
from statistics import mean
from pathlib import Path
import xml.etree.ElementTree as ET

TOTAL_SIZE=0x3C0
HEADER_SIZE=0x50
GROUP_A_RECORD_COUNT=33
BLOCK_COUNT=6
GROUP_A_START=0xF0
BLOCK_START=0x300
BLOCK_SIZE=0x20
EXPECTED_BLOCK=(0.0,0.0,0.0,1.0,1.0,1.0,0.0,0.0)

def decode_face_xml(raw: bytes):
    if len(raw)<16 or raw[3:8]!=b"WESYS":
        raise ValueError("not a byte-zero WESYS wrapper")
    comp=int.from_bytes(raw[8:12],"big")
    expected=int.from_bytes(raw[12:16],"big")
    if comp!=len(raw)-16:
        raise ValueError("WESYS compressed-size mismatch")
    dec=zlib.decompressobj()
    decoded=dec.decompress(raw[16:])+dec.flush()
    if not dec.eof or dec.unused_data or dec.unconsumed_tail or len(decoded)!=expected:
        raise ValueError("WESYS stream incomplete or decoded-size mismatch")
    root=ET.fromstring(decoded)
    nodes=[n for n in root.iter() if n.tag.split("}")[-1].lower()=="dif"]
    if len(nodes)!=1:
        raise ValueError(f"expected exactly one DIF element, found {len(nodes)}")
    text="".join((nodes[0].text or "").split())
    return base64.b64decode(text,validate=True)

def inspect_dif(data: bytes):
    if len(data)!=TOTAL_SIZE:
        raise ValueError(f"DIF size mismatch: expected {TOTAL_SIZE}, got {len(data)}")
    if data[:4]!=b"FACE":
        raise ValueError("DIF magic mismatch")
    version=int.from_bytes(data[4:8],"big")
    if version!=5:
        raise ValueError(f"unsupported FACE version: {version}")
    group_a_record_count=int.from_bytes(data[0x48:0x4C],"big")
    block_count=int.from_bytes(data[0x4C:0x50],"big")
    if (group_a_record_count,block_count)!=(GROUP_A_RECORD_COUNT,BLOCK_COUNT):
        raise ValueError(f"unexpected record counts: {group_a_record_count}, {block_count}")
    offsets=[int.from_bytes(data[o:o+4],"big") for o in range(0x50,0xEC,4)]
    expected=[GROUP_A_START+16*i for i in range(GROUP_A_RECORD_COUNT)]+[BLOCK_START+BLOCK_SIZE*i for i in range(BLOCK_COUNT)]
    if offsets!=expected or data[0xEC:0xF0]!=b"\x00"*4:
        raise ValueError("offset directory or terminal sentinel does not match bounded v5 record layout")
    group_a_records=[]
    for i in range(GROUP_A_RECORD_COUNT):
        off=offsets[i]
        if off+16>len(data):
            raise ValueError(f"group A record {i} out of bounds")
        xyz=struct.unpack(">3f",data[off:off+12])
        pad=int.from_bytes(data[off+12:off+16],"big")
        if not all(math.isfinite(v) for v in xyz) or pad!=0:
            raise ValueError(f"group A record {i} invalid float/padding")
        group_a_records.append(xyz)
    blocks=[]
    for i in range(BLOCK_COUNT):
        off=offsets[GROUP_A_RECORD_COUNT+i]
        if off+BLOCK_SIZE>len(data):
            raise ValueError(f"fixed block {i} out of bounds")
        values=struct.unpack(">8f",data[off:off+BLOCK_SIZE])
        if not all(math.isfinite(v) for v in values):
            raise ValueError(f"fixed block {i} contains non-finite values")
        blocks.append(values)
    return {
        "magic":"FACE","version":version,"total_bytes":len(data),
        "directory":{"group_a_record_count":group_a_record_count,"fixed_block_count":block_count,
                     "offset_count":len(offsets),"terminal_sentinel_zero":True,"directory_start":0x50,"directory_end":0xF0},
        "group_a_records":{"start":GROUP_A_START,"record_size":16,"count":group_a_record_count,
                         "three_float32_be":True,"trailing_u32_zero_count":sum(
                             int.from_bytes(data[offsets[i]+12:offsets[i]+16],"big")==0 for i in range(group_a_record_count)),
                         "finite_triplet_count":len(group_a_records)},
        "fixed_blocks":{"start":BLOCK_START,"record_size":BLOCK_SIZE,"count":block_count,
                        "all_match_observed_constant_pattern":all(v==EXPECTED_BLOCK for v in blocks),
                        "unique_block_byte_sequences":len({data[offsets[GROUP_A_RECORD_COUNT+i]:offsets[GROUP_A_RECORD_COUNT+i]+BLOCK_SIZE] for i in range(block_count)})},
        "opaque_header_bytes":{"start":8,"end":0x48,"sha256":hashlib.sha256(data[8:0x48]).hexdigest()},
        "sha256":hashlib.sha256(data).hexdigest()
    }

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("root",type=Path)
    ap.add_argument("--output",type=Path,required=True)
    a=ap.parse_args()
    rows=[]
    triplets_by_slot=[[] for _ in range(GROUP_A_RECORD_COUNT)]
    component_values=[[] for _ in range(3)]
    header_words=[[] for _ in range(16)]
    first_three_header_words_equal_count=0
    for path in sorted(a.root.rglob("face.xml")):
        row={"path":str(path)}
        try:
            dif=decode_face_xml(path.read_bytes())
            details=inspect_dif(dif)
            first_three_header_words_equal_count += int(dif[0x08:0x0C]==dif[0x0C:0x10]==dif[0x10:0x14])
            for word_index in range(16):
                header_words[word_index].append(dif[0x08+word_index*4:0x0C+word_index*4])
            for slot in range(GROUP_A_RECORD_COUNT):
                triplet=struct.unpack(">3f",dif[GROUP_A_START+slot*16:GROUP_A_START+slot*16+12])
                triplets_by_slot[slot].append(triplet)
                for component,value in enumerate(triplet):
                    component_values[component].append(value)
            row.update({"status":"structurally_valid","player_folder":path.parent.name,
                        "dif":details})
        except Exception as exc:
            row.update({"status":"rejected","error":repr(exc)})
        rows.append(row)
    valid=[r for r in rows if r["status"]=="structurally_valid"]
    summary={
        "face_xml_count":len(rows),"dif_structurally_valid_count":len(valid),
        "rejected_count":len(rows)-len(valid),
        "dif_size_counts":dict(Counter(str(r["dif"]["total_bytes"]) for r in valid)),
        "version_counts":dict(Counter(str(r["dif"]["version"]) for r in valid)),
        "unique_dif_hashes":len({r["dif"]["sha256"] for r in valid}),
        "group_a_record_count_values":dict(Counter(str(r["dif"]["directory"]["group_a_record_count"]) for r in valid)),
        "fixed_block_count_values":dict(Counter(str(r["dif"]["directory"]["fixed_block_count"]) for r in valid)),
        "all_fixed_blocks_match_observed_pattern":sum(r["dif"]["fixed_blocks"]["all_match_observed_constant_pattern"] for r in valid),
        "header_word_statistics":[{"word_index":i,"byte_offset":f"0x{0x08+i*4:02X}",
            "unique_raw_word_count":len(set(values)),
            "zero_word_count":sum(v==b"\\x00"*4 for v in values),
            "most_common_word_frequency":Counter(values).most_common(1)[0][1] if values else 0}
            for i,values in enumerate(header_words)],
        "samples_with_first_three_header_words_equal":first_three_header_words_equal_count,
        "triplet_component_statistics":[{"component_index":i,"value_count":len(values),
            "unique_value_count":len(set(values)),"minimum":min(values) if values else None,
            "maximum":max(values) if values else None,"mean":mean(values) if values else None,
            "zero_count":sum(v==0.0 for v in values),"negative_count":sum(v<0.0 for v in values)}
            for i,values in enumerate(component_values)],
        "triplet_slot_variation":[{"slot_index":i,"sample_count":len(values),
            "unique_triplet_count":len(set(values)),"all_samples_unique":len(values)>0 and len(set(values))==len(values)}
            for i,values in enumerate(triplets_by_slot)],
        "slots_unique_across_all_samples":sum(len(v)>0 and len(set(v))==len(v) for v in triplets_by_slot),
        "warning":"Field semantics are not assigned. Record labels describe only observed byte layout."
    }
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps({"summary":summary,"files":rows},indent=2),encoding="utf-8")
    print(json.dumps(summary,indent=2))
if __name__=="__main__": main()
