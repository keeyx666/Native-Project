#!/usr/bin/env python3
"""Export a candidate skinned GLB for one complete FACE v19 sample.

The exporter preserves the source mesh streams and four-lane influences. It uses
the audited hybrid render-parent candidate and inverse-reference matrices. The
output is a trial artifact, not a production asset.
"""
from __future__ import annotations
import argparse
import json
import math
import struct
import zlib
from pathlib import Path
import xml.etree.ElementTree as ET

from dt_cpk_face_v19_mesh_geometry_audit import decode_wesys, inspect_payload
from dt_cpk_face_v19_hybrid_cpu_skinning_audit import decode_face, candidate_globals, inverse_rigid

def decode_wesys_any(raw: bytes) -> bytes:
    if len(raw)<16 or raw[3:8]!=b"WESYS":
        raise ValueError("not a byte-zero 16-byte WESYS wrapper")
    compressed=int.from_bytes(raw[8:12],"big")
    expected=int.from_bytes(raw[12:16],"big")
    if compressed!=len(raw)-16:
        raise ValueError("WESYS compressed-size mismatch")
    dec=zlib.decompressobj()
    payload=dec.decompress(raw[16:])+dec.flush()
    if not dec.eof or dec.unused_data or dec.unconsumed_tail:
        raise ValueError("WESYS zlib stream is not strictly complete")
    if len(payload)!=expected:
        raise ValueError("WESYS decoded-size mismatch")
    return payload

def png_chunk(kind: bytes, data: bytes) -> bytes:
    return struct.pack(">I",len(data))+kind+data+struct.pack(">I",zlib.crc32(kind+data)&0xffffffff)

def dxt1_png(dds: bytes) -> bytes:
    if len(dds)<128 or dds[:4]!=b"DDS ":
        raise ValueError("diffuse texture is not a complete DDS")
    height,width=struct.unpack_from("<II",dds,12)
    fourcc=dds[84:88]
    if fourcc!=b"DXT1":
        raise ValueError(f"trial exporter requires DXT1 diffuse texture, got {fourcc!r}")
    payload=dds[128:]
    bx,by=(width+3)//4,(height+3)//4
    expected=bx*by*8
    if len(payload)<expected:
        raise ValueError("DXT1 top-mip payload is truncated")
    pixels=bytearray(width*height*4)
    def rgb565(v):
        return (((v>>11)&31)*255//31,((v>>5)&63)*255//63,(v&31)*255//31,255)
    for yb in range(by):
        for xb in range(bx):
            off=(yb*bx+xb)*8
            c0,c1,bits=struct.unpack_from("<HHI",payload,off)
            p0,p1=rgb565(c0),rgb565(c1)
            if c0>c1:
                p2=tuple((2*p0[i]+p1[i])//3 for i in range(3))+(255,)
                p3=tuple((p0[i]+2*p1[i])//3 for i in range(3))+(255,)
            else:
                p2=tuple((p0[i]+p1[i])//2 for i in range(3))+(255,)
                p3=(0,0,0,0)
            palette=(p0,p1,p2,p3)
            for py in range(4):
                for px in range(4):
                    x,y=xb*4+px,yb*4+py
                    if x>=width or y>=height: continue
                    ci=(bits>>(2*(py*4+px)))&3
                    pos=(y*width+x)*4
                    pixels[pos:pos+4]=bytes(palette[ci])
    scan=bytearray()
    stride=width*4
    for y in range(height):
        scan.append(0)
        scan.extend(pixels[y*stride:(y+1)*stride])
    ihdr=struct.pack(">2I5B",width,height,8,6,0,0,0)
    return b"\x89PNG\r\n\x1a\n"+png_chunk(b"IHDR",ihdr)+png_chunk(b"IDAT",zlib.compress(bytes(scan),9))+png_chunk(b"IEND",b"")

def glb_matrix(m):
    return [float(m[r][c]) for c in range(4) for r in range(4)]

class Builder:
    def __init__(self):
        self.bin=bytearray()
        self.views=[]
        self.accessors=[]
    def add(self,data,target=None):
        while len(self.bin)%4:self.bin.append(0)
        off=len(self.bin);self.bin.extend(data)
        row={"buffer":0,"byteOffset":off,"byteLength":len(data)}
        if target is not None:row["target"]=target
        self.views.append(row)
        return len(self.views)-1
    def accessor(self,data,component_type,count,typ,target=None,minimum=None,maximum=None):
        view=self.add(data,target)
        row={"bufferView":view,"componentType":component_type,"count":count,"type":typ}
        if minimum is not None:row["min"]=minimum
        if maximum is not None:row["max"]=maximum
        self.accessors.append(row)
        return len(self.accessors)-1

def export(model_path:Path,asset_dir:Path,candidate_path:Path,out_path:Path,report_path:Path):
    raw=model_path.read_bytes()
    payload=decode_wesys(raw)
    names,inverse_binds,mesh_base=decode_face(payload)
    candidate=json.loads(candidate_path.read_text(encoding="utf-8"))
    nodes_by_name,globals_,locals_=candidate_globals(candidate,inverse_binds)
    geometry=inspect_payload(payload,str(model_path))
    if len(geometry["meshes"])!=4:
        raise ValueError("expected four FACE meshes")
    joint_names=[node["name"] for node in candidate["nodes"]]
    joint_index={name:i for i,name in enumerate(joint_names)}
    builder=Builder()
    primitives=[]
    report_meshes=[]
    root_base=int.from_bytes(payload[8:12],"big")+8
    root_records=root_base+12
    ptrs=[struct.unpack_from(">I",payload,root_records+i*4)[0] for i in range(11)]
    for mesh in geometry["meshes"]:
        mi=mesh["mesh_index"]
        mesh_record=mesh["mesh_record_address"]
        _,group_pointer,_,_,_,_=struct.unpack_from(">6I",payload,mesh_record)
        pointer_array=mesh_base+group_pointer
        if struct.unpack_from(">3I",payload,pointer_array)!=(12,1,4):
            raise ValueError(f"mesh {mi} bone-group pointer header mismatch")
        group_rel=struct.unpack_from(">i",payload,pointer_array+12)[0]
        group_base=mesh_base+group_rel
        if struct.unpack_from(">3I",payload,group_base)!=(16,1,12):
            raise ValueError(f"mesh {mi} bone-group header mismatch")
        entry_rel,entry_type,group_size=struct.unpack_from(">3I",payload,group_base+16)
        if entry_type!=1 or not group_size:raise ValueError(f"mesh {mi} invalid bone group")
        global_ids=struct.unpack_from(">"+("H"*group_size),payload,group_base+entry_rel)
        group_names=[names[i] for i in global_ids]
        fields={f["datum_type"]:f for f in mesh["vertex_fields"]}
        for required in (2,17,18):
            if required not in fields:raise ValueError(f"mesh {mi} missing datum {required}")
        posf,weightf,indexf=fields[2],fields[17],fields[18]
        if posf["format_id"]!=5 or weightf["format_id"]!=6 or indexf["format_id"]!=8:
            raise ValueError(f"mesh {mi} has unsupported position/weight/index formats")
        vc=mesh["vertex_count"]
        pos_values=[struct.unpack_from(">3f",payload,posf["start"]+v*12) for v in range(vc)]
        pos_bytes=b"".join(struct.pack("<3f",*v) for v in pos_values)
        mins=[min(v[i] for v in pos_values) for i in range(3)]
        maxs=[max(v[i] for v in pos_values) for i in range(3)]
        attrs={"POSITION":builder.accessor(pos_bytes,5126,vc,"VEC3",34962,mins,maxs)}
        if 3 in fields and fields[3]["format_id"]==5:
            nf=fields[3]
            vals=[struct.unpack_from(">3f",payload,nf["start"]+v*12) for v in range(vc)]
            attrs["NORMAL"]=builder.accessor(b"".join(struct.pack("<3f",*x) for x in vals),5126,vc,"VEC3",34962)
        if 7 in fields and fields[7]["format_id"]==4:
            uvf=fields[7]
            vals=[struct.unpack_from(">2f",payload,uvf["start"]+v*8) for v in range(vc)]
            attrs["TEXCOORD_0"]=builder.accessor(b"".join(struct.pack("<2f",*x) for x in vals),5126,vc,"VEC2",34962)
        joints_bytes=bytearray();weights_bytes=bytearray()
        for v in range(vc):
            local=struct.unpack_from(">4B",payload,indexf["start"]+v*4)
            weights=struct.unpack_from(">4f",payload,weightf["start"]+v*16)
            converted=[]
            for li,w in zip(local,weights):
                if w>0:
                    if li>=len(group_names):raise ValueError(f"mesh {mi} vertex {v} local index out of range")
                    name=group_names[li]
                    if name not in joint_index:raise ValueError(f"mesh {mi} bone {name} missing from candidate joints")
                    converted.append(joint_index[name])
                else:converted.append(0)
            joints_bytes.extend(struct.pack("<4H",*converted))
            weights_bytes.extend(struct.pack("<4f",*weights))
        attrs["JOINTS_0"]=builder.accessor(bytes(joints_bytes),5123,vc,"VEC4",34962)
        attrs["WEIGHTS_0"]=builder.accessor(bytes(weights_bytes),5126,vc,"VEC4",34962)
        index_start=mesh["index"]["start"];ic=mesh["index"]["index_count"]
        indices=struct.unpack_from(">"+("H"*ic),payload,index_start)
        if max(indices)>=vc:raise ValueError(f"mesh {mi} index exceeds vertex count")
        index_accessor=builder.accessor(b"".join(struct.pack("<I",x) for x in indices),5125,ic,"SCALAR",34963,[min(indices)],[max(indices)])
        primitives.append({"attributes":attrs,"indices":index_accessor,"material":mesh["material"]["slot"],"mode":4})
        report_meshes.append({"mesh":mi,"vertices":vc,"triangles":ic//3,"material":mesh["material"]["name"],"group_size":group_size})
    # Embed the source FACE diffuse map as PNG; no guessed replacement for unavailable maps.
    diffuse_path=asset_dir/"face.dds"
    diffuse=decode_wesys_any(diffuse_path.read_bytes())
    png=dxt1_png(diffuse)
    image_view=builder.add(png)
    material_names=geometry["materials"]
    materials=[]
    for name in material_names:
        mat={"name":name,"pbrMetallicRoughness":{"baseColorFactor":[1,1,1,1],"metallicFactor":0,"roughnessFactor":1}}
        if name in ("face_phong","head_phong"):
            mat["pbrMetallicRoughness"]["baseColorTexture"]={"index":0}
        elif name=="eyelash_mat":
            mat["alphaMode"]="BLEND";mat["doubleSided"]=True
        elif name=="eyeocclusion_lambert":
            mat["alphaMode"]="BLEND";mat["doubleSided"]=True
        materials.append(mat)
    # Joint nodes and parent-child relationships.
    gltf_nodes=[]
    for name in joint_names:
        node={"name":name,"matrix":glb_matrix(locals_[name])}
        gltf_nodes.append(node)
    for name,node in nodes_by_name.items():
        parent=node.get("render_parent")
        if parent is not None:
            gltf_nodes[joint_index[parent]].setdefault("children",[]).append(joint_index[name])
    mesh_node_indices=[]
    for i in range(len(primitives)):
        mesh_node_indices.append(len(gltf_nodes))
        gltf_nodes.append({"name":f"FACE_mesh_{i}","mesh":i,"skin":0})
    root_nodes=[joint_index[n["name"]] for n in candidate["nodes"] if n.get("render_parent") is None]+mesh_node_indices
    # All joint inverse-bind matrices are the original FACE matrices or inverses of helper globals.
    ibm=bytearray()
    for name in joint_names:
        inv=inverse_binds.get(name,inverse_rigid(globals_[name]))
        ibm.extend(struct.pack("<16f",*glb_matrix(inv)))
    ibm_accessor=builder.accessor(bytes(ibm),5126,len(joint_names),"MAT4")
    # Add texture PNG to the binary buffer after accessor views.
    texture_view=image_view
    gltf={"asset":{"version":"2.0","generator":"KeeyX FACE v19 hybrid trial exporter"},
          "scene":0,"scenes":[{"nodes":root_nodes}],
          "nodes":gltf_nodes,
          "meshes":[{"name":f"FACE_mesh_{i}","primitives":[primitives[i]]} for i in range(len(primitives))],
          "skins":[{"name":"FACE_hybrid_candidate","inverseBindMatrices":ibm_accessor,
                    "skeleton":joint_index["sk_belly"],"joints":[joint_index[n] for n in joint_names]}],
          "materials":materials,
          "textures":[{"source":0}],
          "images":[{"bufferView":texture_view,"mimeType":"image/png","name":"face_diffuse"}],
          "samplers":[{"magFilter":9729,"minFilter":9987,"wrapS":33071,"wrapT":33071}],
          "buffers":[{"byteLength":len(builder.bin)}],
          "bufferViews":builder.views,"accessors":builder.accessors}
    gltf["textures"][0]["sampler"]=0
    js=json.dumps(gltf,separators=(",",":"),ensure_ascii=False).encode("utf-8")
    while len(js)%4:js+=b" "
    while len(builder.bin)%4:builder.bin.append(0)
    total=12+8+len(js)+8+len(builder.bin)
    glb=struct.pack("<4sII",b"glTF",2,total)+struct.pack("<I4s",len(js),b"JSON")+js+struct.pack("<I4s",len(builder.bin),b"BIN\0")+bytes(builder.bin)
    out_path.parent.mkdir(parents=True,exist_ok=True);out_path.write_bytes(glb)
    # Re-open and validate the GLB container and core skin references.
    magic,version,length=struct.unpack_from("<4sII",glb,0)
    if magic!=b"glTF" or version!=2 or length!=len(glb):raise ValueError("GLB header validation failed")
    jlen,jtype=struct.unpack_from("<I4s",glb,12)
    if jtype!=b"JSON":raise ValueError("GLB JSON chunk missing")
    parsed=json.loads(glb[20:20+jlen])
    if len(parsed["skins"][0]["joints"])!=45:raise ValueError("GLB skin joint count mismatch")
    if len(parsed["meshes"])!=4:raise ValueError("GLB mesh count mismatch")
    report={"status":"trial_export_validated","output":str(out_path),"bytes":len(glb),
            "sample":"player3214","mesh_count":len(report_meshes),"meshes":report_meshes,
            "joint_count":45,"texture":"face.dds DXT1 -> embedded PNG",
            "limitations":["face_normal.dds source stream is not strict-complete and was not embedded",
                           "eyelash and eye-occlusion external textures were not embedded",
                           "eye helper nodes use reference positions with identity rotation",
                           "trial export requires visual and posed-animation validation before production"]}
    report_path.parent.mkdir(parents=True,exist_ok=True);report_path.write_text(json.dumps(report,indent=2),encoding="utf-8")
    print(json.dumps(report,indent=2))

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("model",type=Path)
    ap.add_argument("--asset-dir",type=Path,required=True)
    ap.add_argument("--candidate",type=Path,required=True)
    ap.add_argument("--output",type=Path,required=True)
    ap.add_argument("--report",type=Path,required=True)
    a=ap.parse_args()
    export(a.model,a.asset_dir,a.candidate,a.output,a.report)

if __name__=="__main__":
    main()
