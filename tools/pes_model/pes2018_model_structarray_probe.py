#!/usr/bin/env python3
"""Validate PES MODEL v19 Big Endian sections, mesh geometry, vertex buffers and skinning references."""
from __future__ import annotations
import argparse, json, math, struct
from pathlib import Path

TARGETS=("arm.model","arm_cap.model","arm_half.model","thigh_long.model","thigh_middle.model","thigh_short.model","facial.model","facial2d.model")
SIZES={1:2,2:4,3:4,4:8,5:12,6:16,7:48,8:4,9:4}

def u32(d,o):
    if o<0 or o+4>len(d): raise ValueError(f"u32 out of bounds: {o}")
    return struct.unpack_from(">I",d,o)[0]

def arr(d,b,sizes=None,headers=None):
    if b<0 or b+12>len(d): raise ValueError(f"array header out of bounds: {b}")
    ro,n,rs=struct.unpack_from(">3I",d,b); hs=ro-12
    if hs<0 or (sizes is not None and rs not in sizes) or (headers is not None and hs not in headers):
        raise ValueError(f"invalid array layout at {b}: {(ro,n,rs)}")
    rb=b+ro
    if rb+n*rs>len(d): raise ValueError(f"array exceeds file at {b}")
    return {"count":n,"size":rs,"header":d[b+12:rb],"records":rb}

def cstr(d,o,limit):
    if o<0 or o>=limit: raise ValueError(f"string offset outside section: {o}")
    e=d.find(b"\0",o,limit)
    if e<0: raise ValueError(f"unterminated string at {o}")
    return d[o:e].decode("ascii")


def select_bone_index_lanes(index_bytes, weight_slot_count):
    """MODEL v19 stores influence indices in the trailing lanes of a 4-byte record."""
    if len(index_bytes) != 4:
        raise ValueError(f"expected four bone-index lanes, got {len(index_bytes)}")
    if weight_slot_count not in (2, 3, 4):
        raise ValueError(f"unsupported influence slot count: {weight_slot_count}")
    return tuple(index_bytes[4-weight_slot_count:])

def validate_vector_magnitudes(field_type, magnitudes, *, allow_nonunit_tangents=False):
    """Keep surface normals strict; optionally allow source tangent length in field 16."""
    if not all(math.isfinite(float(value)) for value in magnitudes):
        raise ValueError(f"non-finite vector data in field {field_type}")
    require_unit = field_type == 3 or (field_type == 16 and not allow_nonunit_tangents)
    if require_unit and any(abs(float(magnitude) - 1.0) > 0.002 for magnitude in magnitudes):
        raise ValueError(f"non-unit normal/tangent vector in field {field_type}")


def inspect(p, *, include_buffers=False, allow_incomplete_skinning=False, allow_nonunit_tangents=False):
    d=p.read_bytes()
    if len(d)<36 or d[:8]!=b"MODEL\0\0\0": raise ValueError("invalid MODEL header")
    toc=u32(d,8); unknown,version,unknown2,flags=struct.unpack_from(">HHII",d,12)
    if version!=19 or unknown!=0 or flags not in (0,4): raise ValueError(f"unexpected header: version={version}, fields={(unknown,unknown2,flags)}")
    root=8+toc; a=arr(d,root,{4},{0})
    if a["count"]!=11: raise ValueError(f"expected 11 sections, got {a['count']}")
    sec=[root+u32(d,a["records"]+4*i) for i in range(11)]
    if any(x<0 or x>=len(d) for x in sec): raise ValueError("section pointer out of file bounds")

    # Bone-name table, section 5.
    na=arr(d,sec[5],{4},{0}); names=[]
    for i in range(na["count"]):
        names.append(cstr(d,sec[5]+u32(d,na["records"]+4*i),sec[6]))

    # Section 0: bone matrices and bone groups.
    ba=arr(d,sec[0],{4},{0}); matrices=0; groups={}; matrix_records=[]
    for i in range(ba["count"]):
        cb=sec[0]+u32(d,ba["records"]+4*i); ca=arr(d,cb,{12},{4})
        if u32(d,cb+12)!=2: raise ValueError("section 0 child header mismatch")
        for j in range(ca["count"]):
            er,typ,count=struct.unpack_from(">3I",d,ca["records"]+12*j)
            if typ==7:
                if count!=1 or cb+er+48>sec[1]: raise ValueError("invalid bone matrix range")
                vals=struct.unpack_from(">12f",d,cb+er)
                if not all(math.isfinite(x) for x in vals): raise ValueError("non-finite bone matrix")
                matrix_records.append({
                    "bone_name": names[matrices] if matrices < len(names) else None,
                    "values": [round(x, 7) for x in vals],
                    "raw_float32_values": [float(x) for x in vals],
                })
                matrices+=1
            elif typ==1:
                raw=d[cb+er:cb+er+count*2]
                if len(raw)!=count*2 or cb+er+count*2>sec[1]: raise ValueError("invalid bone group range")
                ids=list(struct.unpack(">"+("H"*count),raw)) if count else []
                if any(x>=len(names) for x in ids): raise ValueError("bone group ID outside bone-name table")
                groups[cb]=ids
    if matrices!=len(names): raise ValueError(f"bone names/matrices mismatch: {len(names)}/{matrices}")

    # Section 1: geometry records and all vertex/face buffers.
    ga=arr(d,sec[1],{16,20},{0}); geoms=[]; gaddrs=[]
    for gi in range(ga["count"]):
        addr=ga["records"]+gi*ga["size"]; gaddrs.append(addr)
        unk,vs,fd,unk2=struct.unpack_from(">4I",d,addr)
        if unk!=1 or unk2!=0: raise ValueError(f"geometry constants mismatch: {gi}")
        vsa=arr(d,sec[1]+vs,{4},{0})
        if vsa["count"]!=1: raise ValueError(f"vertex set count mismatch: {gi}")
        flds=arr(d,sec[1]+u32(d,vsa["records"]),{20},{8})
        if any(flds["header"]): raise ValueError(f"vertex field header nonzero: {gi}")
        fields=[]; vc=None; weights=None; boneids=None; positions=None; normals=None; uvs=None; vector_stats={}; uv_stats=None
        for fi in range(flds["count"]):
            off,typ,fmt,count,unknown5=struct.unpack_from(">5I",d,flds["records"]+20*fi)
            if unknown5 or fmt not in SIZES: raise ValueError(f"bad vertex descriptor {gi}:{fi}")
            if vc is None: vc=count
            elif vc!=count: raise ValueError(f"vertex count mismatch {gi}:{fi}")
            size=SIZES[fmt]*count; start=sec[1]+off; end=start+size
            if start<sec[1] or end>sec[2]: raise ValueError(f"vertex buffer outside section 1 {gi}:{fi}")
            fields.append({"type":typ,"format":fmt,"count":count,"offset":off,"bytes":size})
            if typ in (2,3,15,16):
                if fmt!=5: raise ValueError(f"unexpected vector format for field type {typ}")
                vals=struct.unpack(">"+("f"*(count*3)),d[start:end])
                if not all(math.isfinite(x) for x in vals): raise ValueError(f"non-finite vector data in field {typ}")
                triples=[vals[k:k+3] for k in range(0,len(vals),3)]
                if typ==2: positions=[list(v) for v in triples]
                elif typ==3: normals=[list(v) for v in triples]
                mags=[math.sqrt(sum(v*v for v in xyz)) for xyz in triples]
                validate_vector_magnitudes(typ, mags, allow_nonunit_tangents=allow_nonunit_tangents)
                vector_stats[str(typ)]={"min":[round(min(v[j] for v in triples),6) for j in range(3)],
                    "max":[round(max(v[j] for v in triples),6) for j in range(3)],
                    "magnitude_min":round(min(mags),6),"magnitude_max":round(max(mags),6)}
            if typ==7 and fmt==4:
                vals=struct.unpack(">"+("f"*(count*2)),d[start:end])
                if not all(math.isfinite(x) for x in vals): raise ValueError("non-finite UV data")
                uvs=[list(vals[k:k+2]) for k in range(0,len(vals),2)]
                uv_stats={"min":round(min(vals),6),"max":round(max(vals),6)}
            if typ==17:
                if fmt not in (4,5,6): raise ValueError(f"unsupported bone-weight format {fmt}")
                slots={4:2,5:3,6:4}[fmt]
                vals=struct.unpack(">"+("f"*(count*slots)),d[start:end])
                if not all(math.isfinite(x) and x>=0 for x in vals): raise ValueError("invalid bone weights")
                weights=[vals[k:k+slots] for k in range(0,len(vals),slots)]
            if typ==18:
                if fmt!=8: raise ValueError("unexpected bone-index format")
                boneids=[d[start+4*k:start+4*k+4] for k in range(count)]
        if vc is None: raise ValueError("geometry has no vertex fields")
        fa=arr(d,sec[1]+fd,{24},{0})
        if fa["count"]!=1: raise ValueError("face descriptor count != 1")
        fo,u,fmt,fc,lod,lo=struct.unpack_from(">6I",d,fa["records"])
        if u!=1 or fmt!=1 or fc%3: raise ValueError("invalid face descriptor")
        start=sec[1]+fo; end=start+2*fc
        if start<sec[1] or end>sec[2]: raise ValueError("face buffer outside section 1")
        inds=struct.unpack_from(">"+("H"*fc),d,start) if fc else ()
        if inds and max(inds)>=vc: raise ValueError("face index outside vertex table")
        face_indices=list(inds) if include_buffers else None
        incomplete_skinning = (weights is None) != (boneids is None)
        if incomplete_skinning and not allow_incomplete_skinning:
            raise ValueError("incomplete skinning descriptors")
        descriptor_status = (
            "complete" if weights is not None and boneids is not None else
            "bone_indices_without_weights" if boneids is not None else
            "weights_without_bone_indices" if weights is not None else
            "not_present"
        )
        sums=[sum(x) for x in weights] if weights is not None and boneids is not None else []
        if sums and (min(sums)<0.98 or max(sums)>1.02): raise ValueError("bone weight sums outside 0.98..1.02")
        if weights is not None and boneids is not None:
            # Weight formats 4/5/6 contain 2/3/4 floats; the matching IDs are
            # right-aligned in the 4-byte bone-index record (e.g. hair uses [2:4]).
            slots=len(weights[0])
            boneids=[select_bone_index_lanes(ids,slots) for ids in boneids]
        geoms.append({"vertex_count":vc,"face_vertex_count":fc,"triangle_count":fc//3,
          "max_face_index":max(inds) if inds else None,"fields":fields,
          "skinning_present":descriptor_status=="complete",
          "skinning_descriptor_status":descriptor_status,
          "weight_sum_min":round(min(sums),6) if sums else None,
          "weight_sum_max":round(max(sums),6) if sums else None,
          "vector_stats":vector_stats,"uv_stats":uv_stats,
          "_weights":weights,"_boneids":boneids,
          **({"_positions":positions,"_normals":normals,"_uvs":uvs,
              "_face_indices":face_indices} if include_buffers else {})})

    # Section 4: resolve mesh -> geometry and mesh -> local bone group.
    ma=arr(d,sec[4],{20,24},{0}); meshes=[]
    for mi in range(ma["count"]):
        r=ma["records"]+mi*ma["size"]
        gr,bgr,ann,mr,s10=struct.unpack_from(">iI I i i".replace(" ",""),d,r)
        ga_addr=sec[4]+gr
        if ga_addr not in gaddrs: raise ValueError(f"mesh geometry pointer unresolved: {mi}")
        gi=gaddrs.index(ga_addr); group_size=None
        if bgr:
            bga=arr(d,sec[4]+bgr,{4},{0})
            if bga["count"]>1: raise ValueError("unexpected bone-group pointer count")
            if bga["count"]==1:
                group_addr=sec[4]+struct.unpack_from(">i",d,bga["records"])[0]
                if group_addr not in groups: raise ValueError(f"mesh bone-group pointer unresolved: {mi}")
                group_size=len(groups[group_addr])
        g=geoms[gi]; group_ids=groups.get(group_addr,[]) if bgr and bga["count"]==1 else []
        if g["skinning_present"]:
            if group_size is None: raise ValueError("skinned mesh has no bone group")
            active_hist={}; active_slots=[0,0,0,0]
            for ids,ws in zip(g["_boneids"],g["_weights"]):
                for slot,(bid,w) in enumerate(zip(ids,ws)):
                    if w>0:
                        active_slots[slot]+=1
                        if bid>=group_size:
                            raise ValueError(f"weighted bone index outside local group: mesh {mi}")
                        global_id=group_ids[bid]
                        key="{}:{}:{}".format(bid,global_id,names[global_id])
                        active_hist[key]=active_hist.get(key,0)+1
            g.setdefault("active_bone_index_histograms",[]).append({
                "mesh_index":mi,"active_vertex_counts_by_weight_slot":active_slots,
                "active_local_to_global_bone_counts":active_hist})
        meshes.append({"geometry_index":gi,"bone_group_size":group_size,
            "bone_group_global_ids":group_ids,
            "bone_group_names":[names[x] for x in group_ids],
            "material_pointer_nonzero":mr!=0})
    if not include_buffers:
        for g in geoms:
            g.pop("_weights"); g.pop("_boneids")
    return {"file":p.name,"model_version":version,"section_count":len(sec),
      "bone_name_count":len(names),"bone_names":names,"bone_matrix_count":matrices,
      "bone_matrices_in_file_order":matrix_records,
      "bone_groups":[{"global_ids":ids,"names":[names[x] for x in ids]} for ids in groups.values()],
      "bone_group_sizes":[len(x) for x in groups.values()],
      "geometry_count":len(geoms),"mesh_count":len(meshes),
      "geometries":geoms,"meshes":meshes,"validated":True}

def main():
    ap=argparse.ArgumentParser(); ap.add_argument("directory",type=Path); ap.add_argument("--output",type=Path,required=True); a=ap.parse_args()
    rows=[]
    for name in TARGETS:
        found=list(a.directory.rglob(name))
        if len(found)!=1: raise SystemExit(f"Expected one decoded {name}, found {len(found)}")
        try: rows.append(inspect(found[0]))
        except Exception as e: raise SystemExit(f"{name}: {e}") from e
    result={"validated":True,"byte_order":"big-endian","model_version":19,"models":rows,
      "method":"Validated global section table, Section 0 bone matrices/groups, Section 1 vertex/face buffers, finite vectors (unit-length checks for normals and tangent field 16), finite UV values, Section 4 mesh pointers, and Section 5 bone names. Supports four-weight format 6 and two-weight format 4; two-weight local indices use byte lanes 2 and 3 as observed in the hair diagnostic.",
      "limits":"Structural validation only; no GLB export, material shader interpretation, animation playback, or renderer integration."}
    a.output.parent.mkdir(parents=True,exist_ok=True); a.output.write_text(json.dumps(result,indent=2),encoding="utf-8")
    print(json.dumps({"validated":True,"models":len(rows),"geometry_counts":{x["file"]:[g["vertex_count"] for g in x["geometries"]] for x in rows}},indent=2))
if __name__=="__main__": main()
