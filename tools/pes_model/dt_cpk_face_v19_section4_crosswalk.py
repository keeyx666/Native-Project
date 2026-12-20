#!/usr/bin/env python3
"""Read-only FACE v19 section-4/5/6 crosswalk against section-1 targets."""
from __future__ import annotations
import argparse, hashlib, json, math, struct, zlib
from pathlib import Path

EXPECTED_SIZES = {0:4,1:20,2:8,3:28,4:24,5:4,6:4,7:4,8:4,9:4,10:16}
PAYLOAD_SIZE = 188848
CANDIDATE_BASE_OFFSET = 0x270
EXPECTED_CANDIDATE_BASE = 0x7F0

class InvalidModel(ValueError):
    pass

def decode_wesys(raw: bytes) -> bytes:
    if len(raw) < 16 or raw[4:8] != b"ESYS":
        raise InvalidModel("not a recognised 16-byte WESYS wrapper")
    comp = int.from_bytes(raw[8:12], "big")
    expected = int.from_bytes(raw[12:16], "big")
    if comp != len(raw)-16:
        raise InvalidModel("WESYS compressed-size mismatch")
    dec = zlib.decompressobj()
    payload = dec.decompress(raw[16:]) + dec.flush()
    if not dec.eof or dec.unused_data or dec.unconsumed_tail:
        raise InvalidModel("WESYS zlib stream is not strictly complete")
    if len(payload) != expected:
        raise InvalidModel("WESYS decoded-size mismatch")
    return payload

def _u32(data: bytes, off: int) -> int:
    if off < 0 or off+4 > len(data):
        raise InvalidModel(f"u32 out of bounds at 0x{off:X}")
    return struct.unpack_from(">I", data, off)[0]

def _array(data: bytes, base: int, index: int) -> dict:
    if base < 0 or base+12 > len(data):
        raise InvalidModel(f"section {index} header out of bounds")
    rel,count,width=struct.unpack_from(">III",data,base)
    expected=EXPECTED_SIZES[index]
    if width != expected:
        raise InvalidModel(f"section {index} width {width}, expected {expected}")
    if rel < 12:
        raise InvalidModel(f"section {index} relative header size is invalid")
    start=base+rel
    end=start+count*width
    if start>len(data) or end>len(data):
        raise InvalidModel(f"section {index} records exceed payload")
    return {"base":base,"relative_header_bytes":rel-12,"count":count,"record_width":width,
            "records_start":start,"records_end":end}

def _ascii_z(data: bytes, off: int) -> str:
    if off < 0 or off >= len(data):
        raise InvalidModel(f"string pointer out of bounds at 0x{off:X}")
    end=data.find(b"\0",off,min(len(data),off+128))
    if end < 0:
        raise InvalidModel(f"unterminated string at 0x{off:X}")
    raw=data[off:end]
    if not raw or any(x<0x20 or x>0x7e for x in raw):
        raise InvalidModel(f"non-printable/empty string at 0x{off:X}")
    return raw.decode("ascii")

def _floats(data: bytes, off: int, size: int) -> tuple[float,...]:
    if size%4 or off<0 or off+size>len(data):
        raise InvalidModel(f"float window out of bounds/alignment at 0x{off:X}")
    values=struct.unpack(">"+str(size//4)+"f",data[off:off+size])
    if not all(math.isfinite(x) for x in values):
        raise InvalidModel(f"non-finite float in window at 0x{off:X}")
    return values

def inspect_payload(data: bytes, source: str="") -> dict:
    if len(data)!=PAYLOAD_SIZE:
        raise InvalidModel(f"decoded payload size {len(data)}, expected {PAYLOAD_SIZE}")
    if data[:8]!=b"MODEL\0\0\0":
        raise InvalidModel("MODEL magic mismatch")
    toc_rel, unknown1, version, unknown2, flags = struct.unpack_from(">IHHII", data, 8)
    if version != 19:
        raise InvalidModel(f"MODEL version {version}, expected 19")
    toc_base=8+toc_rel
    toc=_array(data,toc_base,0)
    if toc["count"]!=11:
        raise InvalidModel("root section count is not 11")
    section_bases={i:toc_base+_u32(data,toc["records_start"]+4*i) for i in range(11)}
    arrays={i:_array(data,section_bases[i],i) for i in (1,4,5,6)}
    s1,s4,s5,s6=(arrays[i] for i in (1,4,5,6))
    if (s1["count"],s1["record_width"])!=(4,20):
        raise InvalidModel("section 1 must contain four 20-byte records")
    if (s4["count"],s4["record_width"])!=(4,24):
        raise InvalidModel("section 4 must contain four 24-byte records")
    if (s5["count"],s5["record_width"])!=(40,4):
        raise InvalidModel("section 5 must contain forty 4-byte offsets")
    if (s6["count"],s6["record_width"])!=(4,4):
        raise InvalidModel("section 6 must contain four 4-byte offsets")

    base=_u32(data,CANDIDATE_BASE_OFFSET)
    if base!=EXPECTED_CANDIDATE_BASE:
        raise InvalidModel(f"candidate base mismatch: 0x{base:X}")
    section1=[]
    c_starts=[]
    for i in range(4):
        pos=s1["records_start"]+i*20
        words=struct.unpack_from(">5I",data,pos)
        if words[0]!=1 or words[3]!=0:
            raise InvalidModel(f"section-1 record {i} invariant mismatch")
        c=base+words[4]
        if c<0 or c+80>len(data):
            raise InvalidModel(f"section-1 C candidate {i} is out of bounds")
        vals=_floats(data,c,80)
        c_starts.append(c)
        section1.append({"record":i,"c_target":f"0x{c:04X}","c_80_byte_finite_float_count":len(vals)})

    records=[]
    field1_targets=[]; field2_targets=[]; field3_targets=[]; field5_targets=[]
    for i in range(4):
        pos=s4["records_start"]+i*24
        words=struct.unpack_from(">6I",data,pos)
        signed0=struct.unpack(">i",data[pos:pos+4])[0]
        rel0=pos+signed0
        p1,p2,p3,p5=(base+words[1],base+words[2],base+words[3],base+words[5])
        for label,p,n in (("field0",rel0,4),("field1",p1,16),("field2",p2,16),("field3",p3,4),("field5",p5,12)):
            if p<0 or p+n>len(data):
                raise InvalidModel(f"section-4 record {i} {label} target out of bounds")
        f1=_floats(data,p1,16)
        f2=_floats(data,p2,16)
        f5=_floats(data,p5,12)
        field1_targets.append(p1); field2_targets.append(p2); field3_targets.append(p3); field5_targets.append(p5)
        records.append({
            "record_index":i,"record_offset":f"0x{pos:04X}",
            "raw_words":[f"0x{x:08X}" for x in words],
            "field0_signed_relative_target":f"0x{rel0:04X}",
            "field0_target_first_u32":f"0x{_u32(data,rel0):08X}",
            "field1_target":f"0x{p1:04X}","field1_four_f32":list(f1),
            "field2_target":f"0x{p2:04X}","field2_four_f32":list(f2),
            "field3_target":f"0x{p3:04X}","field3_raw_u32":f"0x{_u32(data,p3):08X}",
            "field5_target":f"0x{p5:04X}","field5_three_f32":list(f5),
            "field4_is_zero":words[4]==0
        })
        if words[4]!=0:
            raise InvalidModel(f"section-4 record {i} reserved/observed field4 is nonzero")

    if field1_targets != [c_starts[0]+16+16*i for i in range(4)]:
        raise InvalidModel("section-4 field1 does not map to four contiguous 16-byte records in C0")
    if [field1_targets[i+1]-field1_targets[i] for i in range(3)] != [16,16,16]:
        raise InvalidModel("section-4 field1 stride mismatch")
    if [field5_targets[i+1]-field5_targets[i] for i in range(3)] != [12,12,12]:
        raise InvalidModel("section-4 field5 does not map to four contiguous 12-byte records")
    c3=c_starts[3]
    if not all(c3<=p and p+12<=c3+80 for p in field5_targets):
        raise InvalidModel("section-4 field5 records fall outside C3 80-byte candidate window")

    bone_names=[]
    for i in range(40):
        rel=_u32(data,s5["records_start"]+4*i)
        bone_names.append(_ascii_z(data,s5["base"]+rel))
    material_names=[]
    for i in range(4):
        rel=_u32(data,s6["records_start"]+4*i)
        material_names.append(_ascii_z(data,s6["base"]+rel))
    if len(set(bone_names))!=40:
        raise InvalidModel("section-5 bone-name offsets do not resolve to 40 unique names")
    if len(set(material_names))!=4:
        raise InvalidModel("section-6 material-name offsets do not resolve to four unique names")

    c_gaps=[c_starts[i+1]-(c_starts[i]+80) for i in range(3)]
    field2_deltas=[field2_targets[i+1]-field2_targets[i] for i in range(3)]
    return {
        "source":source,"decoded_bytes":len(data),"format_version":version,"payload_sha256":hashlib.sha256(data).hexdigest(),
        "section_bases":{str(i):f"0x{section_bases[i]:04X}" for i in (1,4,5,6)},
        "section1_c_candidates":section1,
        "candidate_C_80_byte_windows":{"starts":[f"0x{x:04X}" for x in c_starts],
            "bytes_per_window":80,"float32_values_per_window":20,"all_values_finite":True,
            "inter_window_gaps_bytes":c_gaps,
            "qualification":"observed bounded numeric windows; no semantic type assigned"},
        "section4":{"record_count":4,"record_width":24,"records":records,
            "field1_targets_16_byte_stride":{"targets":[f"0x{x:04X}" for x in field1_targets],"stride_bytes":16,
                "maps_to":"C0 + 16, +32, +48, +64","all_four_windows_finite_f32":True},
            "field2_targets":{"targets":[f"0x{x:04X}" for x in field2_targets],
                "all_four_windows_finite_f32":True,"inter_target_deltas":field2_deltas,
                "uniform_stride_within_this_sample":len(set(field2_deltas))==1},
            "field3_targets":{"targets":[f"0x{x:04X}" for x in field3_targets],"raw_u32_only":True},
            "field5_targets_12_byte_stride":{"targets":[f"0x{x:04X}" for x in field5_targets],
                "stride_bytes":12,"record_count":4,"all_three_f32_per_record_finite":True,
                "contained_in_C3_window":True}},
        "section5_bone_names":{"count":len(bone_names),"unique_count":len(set(bone_names)),"names":bone_names},
        "section6_material_names":{"count":len(material_names),"unique_count":len(set(material_names)),"names":material_names},
        "interpretation_gate":"Section4 cross-references bounded numeric records. Float patterns and count/stride links do not identify vertex/index semantics, skinning, or mesh topology."
    }

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("root",type=Path)
    ap.add_argument("--output",type=Path,required=True)
    args=ap.parse_args()
    rows=[]
    for path in sorted(args.root.rglob("face_high_x360.model")):
        row={"path":str(path)}
        try:
            payload=decode_wesys(path.read_bytes())
            row.update({"status":"audited","audit":inspect_payload(payload,str(path))})
        except Exception as exc:
            row.update({"status":"not_supported_complete_sample","reason":repr(exc)})
        rows.append(row)
    good=[r for r in rows if r["status"]=="audited"]
    signatures={}
    for r in good:
        a=r["audit"]
        sig=(tuple(x["c_target"] for x in a["section1_c_candidates"]),
             tuple(x["field1_target"] for x in a["section4"]["records"]),
             tuple(x["field5_target"] for x in a["section4"]["records"]),
             tuple(a["section5_bone_names"]["names"]),tuple(a["section6_material_names"]["names"]))
        signatures.setdefault(repr(sig),0); signatures[repr(sig)]+=1
    audits=[r["audit"] for r in good]
    def same(path):
        values=[]
        for a in audits:
            cur=a
            for key in path: cur=cur[key]
            values.append(cur)
        return bool(values) and all(v==values[0] for v in values[1:])
    summary={"face_high_model_files":len(rows),"strictly_audited_count":len(good),
             "not_supported_complete_sample_count":len(rows)-len(good),
             "unique_structural_crosswalk_signatures":len(signatures),
             "cross_sample_invariants":{
                 "candidate_C_pointer_starts_identical":same(["candidate_C_80_byte_windows","starts"]),
                 "section4_field1_targets_identical":same(["section4","field1_targets_16_byte_stride","targets"]),
                 "section5_bone_name_lists_identical":same(["section5_bone_names","names"]),
                 "section6_material_name_lists_identical":same(["section6_material_names","names"]),
                 "section4_field5_stride_12_in_all_samples":all(a["section4"]["field5_targets_12_byte_stride"]["stride_bytes"]==12 for a in audits),
                 "section4_field2_uniform_stride_in_all_samples":all(a["section4"]["field2_targets"]["uniform_stride_within_this_sample"] for a in audits)
             },
             "warning":"Only strictly complete models with the observed v19 array grammar are audited; no geometry semantics are assigned."}
    args.output.parent.mkdir(parents=True,exist_ok=True)
    args.output.write_text(json.dumps({"summary":summary,"models":rows},indent=2),encoding="utf-8")
    print(json.dumps(summary,indent=2))

if __name__=="__main__": main()
