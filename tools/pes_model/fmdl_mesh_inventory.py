#!/usr/bin/env python3
"""Read-only inventory of PES FMDL mesh records (container section 0, block 3)."""
from __future__ import annotations
import argparse, json, struct
from collections import Counter
from pathlib import Path

MAGIC = b"FMDL"
S0_ENTRY_SIZES = {0:48,1:8,2:32,3:48,4:16,5:68,6:4,7:4,8:4,9:8,10:8,11:4,12:8,13:32,14:16,16:16,17:8,18:8,20:128}
MESH = struct.Struct("<BB2xHHHH4xIIQ16x")

def inspect(path: Path, root: Path):
    b = path.read_bytes()
    if len(b) < 56 or b[:4] != MAGIC:
        raise ValueError("invalid or truncated FMDL header")
    version, desc = struct.unpack_from("<IQ", b, 4)
    s0off, s0len, s1off, s1len = struct.unpack_from("<IIII", b, 40)
    s0count, s1count = struct.unpack_from("<II", b, 32)
    if desc > len(b) or s0off > len(b) or s0len > len(b)-s0off or s1off > len(b) or s1len > len(b)-s1off:
        raise ValueError("section/descriptor bounds outside file")
    cursor = desc
    blocks = {}
    for _ in range(s0count):
        if cursor+8 > len(b): raise ValueError("truncated section-0 descriptor")
        bid, count, rel = struct.unpack_from("<HHI", b, cursor); cursor += 8
        if bid in blocks: raise ValueError(f"duplicate section-0 block {bid}")
        blocks[bid] = (count, rel)
    for _ in range(s1count):
        if cursor+12 > len(b): raise ValueError("truncated section-1 descriptor")
        cursor += 12
    rows=[]
    if 3 in blocks:
        count, rel = blocks[3]
        if rel > s0len or count*MESH.size > s0len-rel:
            raise ValueError("mesh block exceeds section-0 bounds")
        for i in range(count):
            vals = MESH.unpack_from(b, s0off+rel+i*MESH.size)
            alpha, shadow, material_id, bone_group_id, format_id, vertex_count, first_face_vertex, face_vertex_count, face_index_id = vals
            rows.append({"index":i,"alpha_flags":alpha,"shadow_flags":shadow,"material_instance_id":material_id,"bone_group_id":bone_group_id,"vertex_format_id":format_id,"vertex_count":vertex_count,"first_face_vertex_index":first_face_vertex,"face_vertex_count":face_vertex_count,"face_index_id":face_index_id})
    return {"path":path.relative_to(root).as_posix(),"bytes":len(b),"version_hex":f"0x{version:08x}","section0_blocks":{str(k):{"entry_count":v[0],"entry_size_known":S0_ENTRY_SIZES.get(k),"relative_offset":v[1]} for k,v in sorted(blocks.items())},"mesh_count":len(rows),"meshes":rows}

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("asset_root",type=Path)
    ap.add_argument("--output",type=Path,default=Path("fmdl_mesh_inventory.json"))
    a=ap.parse_args(); root=a.asset_root.resolve()
    files=sorted(root.rglob("*.fmdl"))
    results=[]; errors=[]
    for p in files:
        try: results.append(inspect(p,root))
        except Exception as e: errors.append({"path":p.relative_to(root).as_posix(),"error":str(e)})
    mesh_total=sum(x["mesh_count"] for x in results)
    vertex_total=sum(m["vertex_count"] for x in results for m in x["meshes"])
    fmt_counts=Counter(str(m["vertex_format_id"]) for x in results for m in x["meshes"])
    report={"tool":"KeeyX FMDL mesh-record inventory","scope":"read-only descriptor and mesh-record extraction; vertex/index buffers are not decoded","fmdl_total":len(files),"fmdl_parsed":len(results),"fmdl_errors":errors,"mesh_total":mesh_total,"vertex_count_sum_from_mesh_records":vertex_total,"vertex_format_id_counts":dict(sorted(fmt_counts.items())),"files":results,"next_stage":"decode buffer-offset and mesh-format tables, then unpack vertex attributes and face indices"}
    a.output.write_text(json.dumps(report,indent=2),encoding="utf-8")
    print(json.dumps({k:report[k] for k in ("fmdl_total","fmdl_parsed","mesh_total","vertex_count_sum_from_mesh_records","vertex_format_id_counts","fmdl_errors")},indent=2))
    print(f"Wrote {a.output}")
    return 0 if not errors else 2
if __name__=="__main__": raise SystemExit(main())
