#!/usr/bin/env python3
"""Non-destructive diagnostics for PES2018 hair MODEL v19 vertex encodings."""
from __future__ import annotations
import argparse, json, math, struct
from pathlib import Path

def u32(d, o): return struct.unpack_from(">I", d, o)[0]
def array(d, o):
    rel, count, stride = struct.unpack_from(">3I", d, o)
    start = o + rel
    if start < o + 12 or count > 100000 or stride > 4096 or start + count * stride > len(d):
        raise ValueError(f"invalid array at {o}: {(rel,count,stride)}")
    return start, count, stride

def inspect(p):
    d=p.read_bytes()
    if d[:8] != b"MODEL\0\0\0": raise ValueError("not MODEL")
    root=8+u32(d,8); sec_records,nsec,sstride=array(d,root)
    if nsec != 11: raise ValueError(f"section count {nsec}")
    sec=[root+u32(d,sec_records+4*i) for i in range(nsec)]
    # Resolve the model-local bone names, groups, and mesh links for comparison.
    names=[]
    try:
        nr,nn,ns=array(d,sec[5])
        for i in range(nn):
            rel=u32(d,nr+4*i); pos=sec[5]+rel
            end=d.find(b"\0",pos,sec[6])
            names.append(d[pos:end].decode("ascii",errors="replace") if end>=0 else "<unterminated>")
    except Exception:
        names=[]
    groups={}
    try:
        gr,gn,gs=array(d,sec[0])
        for i in range(gn):
            cb=sec[0]+u32(d,gr+4*i)
            cr,cn,cs=array(d,cb)
            for j in range(cn):
                rel,typ,n=struct.unpack_from(">3I",d,cr+j*cs)
                if typ==1:
                    raw=d[cb+rel:cb+rel+n*2]
                    groups[cb]=list(struct.unpack(">"+("H"*(len(raw)//2)),raw))
    except Exception:
        pass
    mesh_links=[]
    try:
        mr,mn,ms=array(d,sec[4])
        for i in range(mn):
            row=mr+i*ms
            geom_rel,group_rel,*_=struct.unpack_from(">iIIii",d,row)
            geom_addr=sec[4]+geom_rel
            group_ids=[]
            if group_rel:
                ar,ac,astride=array(d,sec[4]+group_rel)
                if ac==1:
                    group_addr=sec[4]+struct.unpack_from(">i",d,ar)[0]
                    group_ids=groups.get(group_addr,[])
            mesh_links.append({"mesh":i,"geometry_address":geom_addr,"bone_group_ids":group_ids,
                               "bone_group_names":[names[x] for x in group_ids if x<len(names)]})
    except Exception as exc:
        mesh_links=[{"error":str(exc)}]
    recs,ng,gstride=array(d,sec[1]); geometries=[]
    for gi in range(ng):
        g=recs+gi*gstride
        _,vs,fd,_=struct.unpack_from(">4I",d,g)
        va=sec[1]+vs; vrec,nv,vstride=array(d,va)
        if nv != 1: raise ValueError(f"geometry {gi}: vertex-set count {nv}, expected 1")
        fa=sec[1]+u32(d,vrec)
        frec,nf,fstride=array(d,fa)
        fields=[]; vertex_counts=[]
        for fi in range(nf):
            off,typ,fmt,count,unknown=struct.unpack_from(">5I",d,frec+fi*fstride)
            item={"type":typ,"format":fmt,"count":count,"offset":off,"unknown":unknown}
            vertex_counts.append(count)
            # Field 15 is often a tangent-like vector, but report magnitudes without assuming unit length.
            if typ in (2,3,15) and fmt==5 and count:
                start=sec[1]+off
                vals=struct.unpack_from(">"+("f"*(count*3)),d,start)
                mags=[math.sqrt(vals[k]**2+vals[k+1]**2+vals[k+2]**2) for k in range(0,len(vals),3)]
                item["vector_magnitude"]={"min":round(min(mags),6),"max":round(max(mags),6),"mean":round(sum(mags)/len(mags),6)}
            if typ==17:
                size={4:8,6:16}.get(fmt)
                if size:
                    raw=d[sec[1]+off:sec[1]+off+count*size]
                    item["payload_bytes"]=len(raw)
                    item["first_32_bytes_hex"]=raw[:32].hex()
                    item["first_16_u8"]=list(raw[:16])
                    item["first_8_u16_be"]=list(struct.unpack(">"+("H"*(min(8,len(raw)//2))),raw[:min(16,len(raw))]))
                    if fmt==4:
                        vals=struct.unpack(">"+("f"*(count*2)),raw)
                        pairs=list(zip(vals[0::2],vals[1::2]))
                        sums=[x+y for x,y in pairs]
                        item["float2_candidate"]={
                            "value_min":round(min(vals),8),"value_max":round(max(vals),8),
                            "sum_min":round(min(sums),8),"sum_max":round(max(sums),8),
                            "sum_mean":round(sum(sums)/len(sums),8),
                            "first_8_pairs":[[round(x,6),round(y,6)] for x,y in pairs[:8]]
                        }
            if typ==18 and fmt==8 and count:
                raw=d[sec[1]+off:sec[1]+off+count*4]
                pairs_le=[struct.unpack_from("<HH",raw,i) for i in range(0,len(raw),4)]
                pairs_be=[struct.unpack_from(">HH",raw,i) for i in range(0,len(raw),4)]
                flat_le=[v for pair in pairs_le for v in pair]
                flat_be=[v for pair in pairs_be for v in pair]
                lane_values=[raw[i::4] for i in range(4)]
                item["index_payload"]={
                    "candidate_encodings":"four-byte records; lane distributions reported without assigning semantics",
                    "first_32_bytes_hex":raw[:32].hex(),
                    "first_8_u8_quads":[list(raw[i:i+4]) for i in range(0,min(32,len(raw)),4)],
                    "u8_min":min(raw),"u8_max":max(raw),
                    "u8_unique_values":sorted(set(raw))[:128],"u8_unique_count":len(set(raw)),
                    "byte_lane_stats":[{"lane":i,"min":min(v),"max":max(v),"unique_values":sorted(set(v))[:128],"unique_count":len(set(v))} for i,v in enumerate(lane_values)],
                    "first_8_le_u16_pairs":[list(x) for x in pairs_le[:8]],
                    "first_8_be_u16_pairs":[list(x) for x in pairs_be[:8]],
                    "little_endian_value_min":min(flat_le),"little_endian_value_max":max(flat_le),
                    "big_endian_value_min":min(flat_be),"big_endian_value_max":max(flat_be)
                }
                item["group_comparison"]=[{"mesh":m["mesh"],"bone_group_size":len(m.get("bone_group_ids",[])),
                    "bone_group_ids":m.get("bone_group_ids",[]),"bone_group_names":m.get("bone_group_names",[]),
                    "u8_values_fit_group":bool(m.get("bone_group_ids")) and max(raw)<len(m["bone_group_ids"])} for m in mesh_links]
            fields.append(item)
        if vertex_counts and len(set(vertex_counts)) != 1:
            raise ValueError(f"geometry {gi}: inconsistent vertex field counts {sorted(set(vertex_counts))}")
        actual_vertex_count=vertex_counts[0] if vertex_counts else 0
        matching_meshes=[m for m in mesh_links if m.get("geometry_address")==recs+gi*gstride]
        # Test the candidate pairing of the final two byte lanes with the two float weights.
        weight_desc=next((struct.unpack_from(">5I",d,frec+fi*fstride) for fi in range(nf)
                          if struct.unpack_from(">5I",d,frec+fi*fstride)[1:3]==(17,4)),None)
        index_desc=next((struct.unpack_from(">5I",d,frec+fi*fstride) for fi in range(nf)
                         if struct.unpack_from(">5I",d,frec+fi*fstride)[1:3]==(18,8)),None)
        skin_pairing=None
        if weight_desc and index_desc and weight_desc[3]==index_desc[3]:
            woff,_,_,wc,_=weight_desc; ioff,_,_,ic,_=index_desc
            wvals=struct.unpack_from(">"+("f"*(wc*2)),d,sec[1]+woff)
            ipayload=d[sec[1]+ioff:sec[1]+ioff+ic*4]
            w0,w1=wvals[0::2],wvals[1::2]
            i0,i1=ipayload[2::4],ipayload[3::4]
            positive_slots=[0,0]; zero_weight_nonzero_index=[0,0]
            active_index_hist=[{},{}]; active_out_of_range=[0,0]
            group_size=(len(matching_meshes[0].get("bone_group_ids",[]))
                        if len(matching_meshes)==1 else None)
            for a,b,x,y in zip(w0,w1,i0,i1):
                for slot,(weight,bid) in enumerate(((a,x),(b,y))):
                    if weight>0:
                        positive_slots[slot]+=1
                        key=str(bid)
                        active_index_hist[slot][key]=active_index_hist[slot].get(key,0)+1
                        if group_size is not None and bid>=group_size:
                            active_out_of_range[slot]+=1
                    elif bid!=0:
                        zero_weight_nonzero_index[slot]+=1
            active_names=[]
            if len(matching_meshes)==1:
                local_names=matching_meshes[0].get("bone_group_names",[])
                active_names=[{"slot":slot,"local_index":int(idx),
                               "bone_name":local_names[int(idx)] if int(idx)<len(local_names) else None,
                               "active_vertex_count":count}
                              for slot,hist in enumerate(active_index_hist)
                              for idx,count in sorted(hist.items(),key=lambda x:int(x[0]))]
            skin_pairing={
                "candidate_index_byte_lanes":[2,3],
                "weight_slots":[0,1],
                "vertex_count":wc,
                "mesh_group_size":group_size,
                "active_index_histogram_by_weight_slot":active_index_hist,
                "active_index_to_bone_name":active_names,
                "positive_weight_vertex_counts_by_slot":positive_slots,
                "active_index_out_of_range_counts_by_slot":active_out_of_range,
                "zero_weight_with_nonzero_index_counts_by_slot":zero_weight_nonzero_index,
                "first_12_weight_index_records":[
                    {"weights":[round(a,6),round(b,6)],"candidate_local_indices":[x,y]}
                    for a,b,x,y in list(zip(w0,w1,i0,i1))[:12]],
                "interpretation":"Counts include only positive-weight slots; nonzero indices in zero-weight slots are inactive data."
            }
        geometries.append({"vertex_count":actual_vertex_count,"fields":fields,
                           "mesh_links":matching_meshes,"skin_pairing_candidate":skin_pairing})
    return {"file":str(p),"size_bytes":len(d),"version":struct.unpack_from(">H",d,14)[0],"geometry_count":ng,"bone_name_count":len(names),"bone_names":names,"bone_group_count":len(groups),"mesh_links":mesh_links,"geometries":geometries}

def main():
    ap=argparse.ArgumentParser(); ap.add_argument("directory",type=Path); ap.add_argument("--output",type=Path,required=True); a=ap.parse_args()
    rows=[]
    for p in sorted(a.directory.rglob("hair_d_x360.model")):
        try: rows.append(inspect(p))
        except Exception as e: rows.append({"file":str(p),"error":str(e)})
    result={"files_seen":len(rows),"models":rows,"purpose":"Observe hair vertex descriptors, field-15 vector magnitudes, and field-17/18 skinning payloads. Vertex count comes from consistent field descriptor counts; no encoding is assumed or modified."}
    a.output.parent.mkdir(parents=True,exist_ok=True); a.output.write_text(json.dumps(result,indent=2))
    print(json.dumps({"files_seen":len(rows),"errors":sum("error" in x for x in rows)}))
if __name__=="__main__": main()
