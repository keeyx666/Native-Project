#!/usr/bin/env python3
"""Static PES18 100117 uniform-stack preview; source skinning is never fabricated."""
from __future__ import annotations
import argparse, copy, hashlib, json, math, struct, tempfile
from pathlib import Path
try:
    from .pes18_playersuit_skin_glb_export import read_entry_payload
    from .pes2018_model_structarray_probe import inspect as inspect_model
except ImportError:
    from pes18_playersuit_skin_glb_export import read_entry_payload
    from pes2018_model_structarray_probe import inspect as inspect_model

PINS={"dt32_x36.cpk":(267567962,"4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b"),
      "dt35_x36.cpk":(101075947,"39facce84f3c92eb4e59d317291b47cc5843d0253d0829079bf8f9dd2304fd51")}
PARTS={
 "arm_cap":("dt32_x36.cpk","common/character1/model/character/body/arm_cap.model","a1c5b9c8fb79053f662e29435c3919a5f56cf417772ee06e3bb793c4b4458670",[.64,.47,.37,1]),
 "shirt_out":("dt32_x36.cpk","common/character1/model/character/uniform/nocloth/shirt_out.model","978f19f39111b60bf0e816cabe5c4e275de60bdefc30c7438318e31e2c101579",[.16,.20,.32,1]),
 "sleeve_short_cap_001":("dt35_x36.cpk","common/character0/model/character/uniform/nocloth/sleeve_short_cap_001.model","ca9b7381f26cf73cbd1a257445c3255328e0f766b9f40da7709aacb2d24ed301",[.16,.20,.32,1]),
 "collar_001":("dt35_x36.cpk","common/character0/model/character/uniform/nocloth/collar_001.model","8a650a73efeb249b51995df85dd49c0af79c44e675094bc6b293a83c7d491a94",[.16,.20,.32,1]),
 "thigh_short":("dt32_x36.cpk","common/character1/model/character/body/thigh_short.model","aaf53fe5b477c1fd36ed7015904fc20e0518ba9b1eac54076fed8c52c161eead",[.64,.47,.37,1]),
"pants_014_base":("dt35_x36.cpk","common/character0/model/character/uniform/nocloth/pants_014.model","620fad7071a1fc5268ef1ed37a2e02bfcc5a5f774b6e93584fa4e03acd8b24fc",[.12,.13,.15,1]),
 "pants_out_sub":("dt32_x36.cpk","common/character1/model/character/uniform/nocloth/pants_out_sub.model","4d3e1d2b64d301b85a50873f800a66500e23e1712921e1c3490ff89320010382",[.21,.22,.24,1]),
 "socks_long":("dt32_x36.cpk","common/character1/model/character/uniform/nocloth/socks_long.model","59f62394114b57ab7f3ec3d08f09e9c4e29c5f299602c820f079fc9a174cf23a",[.72,.73,.75,1])}
class AssemblyError(ValueError): pass
def digest(path):
 h=hashlib.sha256()
 with path.open("rb") as f:
  for b in iter(lambda:f.read(1048576),b""):h.update(b)
 return h.hexdigest()
def read_glb(path):
 d=path.read_bytes()
 if len(d)<28:raise AssemblyError("truncated GLB")
 magic,ver,total=struct.unpack_from("<4sII",d)
 if (magic,ver,total)!=(b"glTF",2,len(d)):raise AssemblyError("invalid GLB header")
 n,t=struct.unpack_from("<I4s",d,12)
 if t!=b"JSON" or 20+n+8>len(d):raise AssemblyError("invalid GLB JSON chunk")
 doc=json.loads(d[20:20+n].decode())
 o=20+n; bn,bt=struct.unpack_from("<I4s",d,o)
 if bt!=b"BIN\0" or o+8+bn!=len(d):raise AssemblyError("invalid GLB BIN chunk")
 return doc,bytearray(d[o+8:o+8+bn])
def write_glb(doc,binary,path):
 while len(binary)%4:binary.append(0)
 doc["buffers"]=[{"byteLength":len(binary)}]
 j=json.dumps(doc,separators=(",",":"),ensure_ascii=False).encode()
 while len(j)%4:j+=b" "
 total=12+8+len(j)+8+len(binary);path.parent.mkdir(parents=True,exist_ok=True)
 path.write_bytes(struct.pack("<4sII",b"glTF",2,total)+struct.pack("<I4s",len(j),b"JSON")+j+struct.pack("<I4s",len(binary),b"BIN\0")+binary)
def view(doc,binary,data,target):
 while len(binary)%4:binary.append(0)
 off=len(binary);binary.extend(data);v={"buffer":0,"byteOffset":off,"byteLength":len(data)}
 if target is not None:v["target"]=target
 doc.setdefault("bufferViews",[]).append(v);return len(doc["bufferViews"])-1
def accessor(doc,v,count,kind,ctype=5126,lo=None,hi=None):
 a={"bufferView":v,"componentType":ctype,"count":count,"type":kind}
 if lo is not None:a["min"]=lo
 if hi is not None:a["max"]=hi
 doc.setdefault("accessors",[]).append(a);return len(doc["accessors"])-1
def pack(rows,width,label):
 if not isinstance(rows,list) or not rows:raise AssemblyError(label+" empty")
 vals=[]
 for row in rows:
  if not isinstance(row,(list,tuple)) or len(row)!=width:raise AssemblyError(label+" row width")
  vals += [float(x) for x in row]
 if not all(math.isfinite(x) for x in vals):raise AssemblyError(label+" non-finite")
 return struct.pack("<"+"f"*len(vals),*vals)
def bounds(rows):
 if not rows:raise AssemblyError("empty positions")
 if any(len(r)!=3 or not all(math.isfinite(float(x)) for x in r) for r in rows):raise AssemblyError("invalid positions")
 return ([min(float(r[k]) for r in rows) for k in range(3)],[max(float(r[k]) for r in rows) for k in range(3)])
def append_model(doc,binary,model,name,source_path,source_sha,color):
 roots=doc.get("scenes",[{}])[int(doc.get("scene",0))].get("nodes",[])
 if len(roots)!=1:raise AssemblyError("base scene requires one root")
 root=int(roots[0]);out=[]
 for mi,m in enumerate(model["meshes"]):
  g=model["geometries"][int(m["geometry_index"])]
  pos,norm,uv,ix=g.get("_positions"),g.get("_normals"),g.get("_uvs"),g.get("_face_indices")
  if not isinstance(pos,list) or not isinstance(ix,list) or not ix or len(ix)%3:raise AssemblyError(name+" invalid mesh")
  if norm is not None and len(norm)!=len(pos):raise AssemblyError(name+" normals mismatch")
  if uv is not None and len(uv)!=len(pos):raise AssemblyError(name+" UV mismatch")
  if any(i<0 or i>=len(pos) for i in ix):raise AssemblyError(name+" index out of range")
  lo,hi=bounds(pos);attrs={}
  v=view(doc,binary,pack(pos,3,"POSITION"),34962);attrs["POSITION"]=accessor(doc,v,len(pos),"VEC3",lo=lo,hi=hi)
  if norm is not None:
   v=view(doc,binary,pack(norm,3,"NORMAL"),34962);attrs["NORMAL"]=accessor(doc,v,len(norm),"VEC3")
  if uv is not None:
   v=view(doc,binary,pack(uv,2,"UV"),34962);attrs["TEXCOORD_0"]=accessor(doc,v,len(uv),"VEC2")
  code="I" if max(ix)>65535 else "H";ctype=5125 if code=="I" else 5123
  v=view(doc,binary,struct.pack("<"+code*len(ix),*ix),34963);ia=accessor(doc,v,len(ix),"SCALAR",ctype)
  mat=len(doc.setdefault("materials",[]));doc["materials"].append({"name":name+"_NEUTRAL_STATIC","pbrMetallicRoughness":{"baseColorFactor":color,"metallicFactor":0,"roughnessFactor":.82},"extras":{"source_model":source_path,"team_kit_inferred":False}})
  mesh_id=len(doc.setdefault("meshes",[]));doc["meshes"].append({"name":name+"_MESH_"+str(mi),"primitives":[{"attributes":attrs,"indices":ia,"material":mat,"mode":4}],"extras":{"source_model":source_path,"source_sha256":source_sha,"skin_applied":False}})
  node_id=len(doc.setdefault("nodes",[]));doc["nodes"].append({"name":name+"_NODE_"+str(mi),"mesh":mesh_id,"extras":{"source_model":source_path,"source_sha256":source_sha,"source_coordinates_preserved":True,"skin_applied":False}})
  doc["nodes"][root].setdefault("children",[]).append(node_id);out.append({"node":node_id,"mesh":mesh_id,"vertices":len(pos),"triangles":len(ix)//3,"min":lo,"max":hi})
 return out
def append_static_glb(target,tbin,source_path):
 src,sbin=read_glb(source_path)
 if src.get("skins"):raise AssemblyError("boots source must be static")
 sroots=src.get("scenes",[{}])[int(src.get("scene",0))].get("nodes",[])
 troots=target.get("scenes",[{}])[int(target.get("scene",0))].get("nodes",[])
 if not sroots or len(troots)!=1:raise AssemblyError("boots/base scene roots invalid")
 while len(tbin)%4:tbin.append(0)
 bbase=len(tbin);tbin.extend(sbin);vb=len(target.setdefault("bufferViews",[]));ab=len(target.setdefault("accessors",[]))
 mb=len(target.setdefault("meshes",[]));matb=len(target.setdefault("materials",[]));nb=len(target.setdefault("nodes",[]))
 for x in src.get("bufferViews",[]):
  r=copy.deepcopy(x);r["buffer"]=0;r["byteOffset"]=int(r.get("byteOffset",0))+bbase;target["bufferViews"].append(r)
 for x in src.get("accessors",[]):
  r=copy.deepcopy(x)
  if "bufferView" in r:r["bufferView"]+=vb
  if "sparse" in r:raise AssemblyError("sparse boots accessor unsupported")
  target["accessors"].append(r)
 for x in src.get("meshes",[]):
  r=copy.deepcopy(x)
  for p in r.get("primitives",[]):
   p["attributes"]={k:v+ab for k,v in p.get("attributes",{}).items()}
   if "indices" in p:p["indices"]+=ab
   if "material" in p:p["material"]+=matb
  target["meshes"].append(r)
 target.setdefault("materials",[]).extend(copy.deepcopy(src.get("materials",[])))
 for x in src.get("nodes",[]):
  r=copy.deepcopy(x)
  if "mesh" in r:r["mesh"]+=mb
  if "skin" in r:raise AssemblyError("static boots node has skin")
  if "children" in r:r["children"]=[c+nb for c in r["children"]]
  target["nodes"].append(r)
 target["nodes"][int(troots[0])].setdefault("children",[]).extend(int(x)+nb for x in sroots)
 return [{"name":n.get("name"),"mesh":int(n["mesh"])+mb if "mesh" in n else None} for n in src.get("nodes",[]) if "mesh" in n]
def validate(path):
 doc,blob=read_glb(path);views=doc.get("bufferViews",[]);acc=doc.get("accessors",[]);meshes=doc.get("meshes",[]);nodes=doc.get("nodes",[]);skins=doc.get("skins",[])
 for i,v in enumerate(views):
  o=int(v.get("byteOffset",0));n=int(v.get("byteLength",-1))
  if o<0 or n<0 or o+n>len(blob):raise AssemblyError("bufferView out of range "+str(i))
 for i,a in enumerate(acc):
  if "bufferView" in a and not 0<=int(a["bufferView"])<len(views):raise AssemblyError("bad accessor "+str(i))
 for i,m in enumerate(meshes):
  for p in m.get("primitives",[]):
   attrs=p.get("attributes",{})
   if ("JOINTS_0" in attrs or "WEIGHTS_0" in attrs) and not any(n.get("mesh")==i and "skin" in n for n in nodes):raise AssemblyError("unskinned mesh has skin attributes")
   ids=list(attrs.values())+([p["indices"]] if "indices" in p else [])
   if any(not isinstance(x,int) or not 0<=x<len(acc) for x in ids):raise AssemblyError("bad primitive accessor")
   if "material" in p and not 0<=int(p["material"])<len(doc.get("materials",[])):raise AssemblyError("bad material")
 for i,n in enumerate(nodes):
  if "mesh" in n and not 0<=int(n["mesh"])<len(meshes):raise AssemblyError("bad node mesh")
  if "skin" in n and not 0<=int(n["skin"])<len(skins):raise AssemblyError("bad node skin")
  if any(not isinstance(c,int) or not 0<=c<len(nodes) for c in n.get("children",[])):raise AssemblyError("bad child")
 return {"valid":True,"bytes":path.stat().st_size,"sha256":digest(path),"nodes":len(nodes),"meshes":len(meshes),"skins":len(skins),"accessors":len(acc),"buffer_views":len(views),
         "static_overlay_mesh_count":sum(n.get("extras",{}).get("source_coordinates_preserved") is True for n in nodes)}
def remove_generic_playersuit_mesh(doc):
 """Remove the generic formal playersuit shell while preserving BODY skeleton transforms."""
 nodes = doc.get("nodes", [])
 matches = [(index, node) for index, node in enumerate(nodes)
            if node.get("name") == "playersuit_mesh_rest_pose_diagnostic"]
 if len(matches) != 1:
  raise AssemblyError("expected exactly one generic playersuit diagnostic node")
 node_index, node = matches[0]
 mesh_index = node.get("mesh")
 if mesh_index != 0 or not doc.get("meshes"):
  raise AssemblyError("generic playersuit mesh must be the first base mesh")
 node.pop("mesh", None)
 node.pop("skin", None)
 for other in nodes:
  if "mesh" not in other:
   continue
  current = int(other["mesh"])
  if current == mesh_index:
   raise AssemblyError("unexpected second node references generic playersuit mesh")
  if current > mesh_index:
   other["mesh"] = current - 1
 doc["meshes"].pop(mesh_index)
 return {"node_index": node_index, "removed_mesh_index": mesh_index,
         "removed_mesh_name": "PES18 playersuit (neutral diagnostic material)",
         "body_skin_palette_preserved": True}


def run(a):
 for name,(size,want) in PINS.items():
  path=a.dt32_cpk if name=="dt32_x36.cpk" else a.dt35_cpk
  if path.stat().st_size!=size or digest(path)!=want:raise AssemblyError(name+" release pin mismatch")
 invs={"dt32_x36.cpk":json.loads(a.dt32_inventory.read_text()),"dt35_x36.cpk":json.loads(a.dt35_inventory.read_text())}
 cpks={"dt32_x36.cpk":a.dt32_cpk,"dt35_x36.cpk":a.dt35_cpk}
 for k,v in invs.items():
  if v.get("size_bytes") not in (None,cpks[k].stat().st_size):raise AssemblyError(k+" inventory size mismatch")
 rows=[];models={}
 with tempfile.TemporaryDirectory(prefix="pes18-player100117-") as td:
  tmp=Path(td)
  for name,(cpkname,source_path,want,color) in PARTS.items():
   payload,meta,wrapper=read_entry_payload(cpks[cpkname],invs[cpkname]["header_values"],invs[cpkname]["directory_entries"],source_path)
   actual=hashlib.sha256(payload).hexdigest()
   if actual!=want:raise AssemblyError(name+" decoded source hash mismatch: "+actual)
   model_file=tmp/(name+".model");model_file.write_bytes(payload)
   model=inspect_model(model_file,include_buffers=True,allow_incomplete_skinning=True,allow_nonunit_tangents=True)
   if not model.get("validated") or model.get("model_version")!=19:raise AssemblyError(name+" MODEL v19 check failed")
   models[name]=model;geoms=[];vertices=triangles=0
   for gi,g in enumerate(model["geometries"]):
    pos,ix=g.get("_positions"),g.get("_face_indices")
    if not isinstance(pos,list) or not isinstance(ix,list) or not ix or len(ix)%3:raise AssemblyError(name+" geometry invalid")
    lo,hi=bounds(pos);vertices+=len(pos);triangles+=len(ix)//3;geoms.append({"geometry":gi,"vertices":len(pos),"triangles":len(ix)//3,"min":lo,"max":hi,"skinning":g.get("skinning_descriptor_status")})
   rows.append({"name":name,"source_cpk":cpkname,"source_path":source_path,"source_sha256":actual,"bytes":len(payload),
                "stored_sha256":meta.get("stored_sha256"),"stored_bytes":meta.get("stored_size"),"wesys":meta.get("wesys"),
                "model":{"bones":model.get("bone_name_count"),"meshes":model.get("mesh_count"),"geometries":model.get("geometry_count"),"vertices":vertices,"triangles":triangles,"geometry_rows":geoms},
                "wrapper_bytes":len(wrapper)})
 doc,binbuf=read_glb(a.base_glb)
 if len(doc.get("skins",[]))!=3 or len(doc.get("meshes",[]))!=8:raise AssemblyError("base BODY/FACE/HAIR assembly mismatch")
 base_sha=digest(a.base_glb)
 removed_playersuit = remove_generic_playersuit_mesh(doc) if getattr(a,"without_generic_playersuit",False) else None
 by={r["name"]:r for r in rows}
 for name,(cpkname,source_path,source_sha,color) in PARTS.items():
  by[name]["nodes"]=append_model(doc,binbuf,models[name],"PES18_100117_"+name.upper(),source_path,source_sha,color)
 boots=append_static_glb(doc,binbuf,a.boots_glb);write_glb(doc,binbuf,a.output_glb);glb_check=validate(a.output_glb)
 report={"schema":"keeyx.pes18.player100117.uniform-stack-static-preview.v1","status":"static_uniform_stack_preview_exported",
  "game":"PES 2018","platform":"Xbox 360","player_appearance_id":"100117",
  "base_assembly":{"file":a.base_glb.name,"sha256":base_sha,"body_identity":"generic playersuit mesh omitted; static DT32 arm_cap and thigh_short meshes used; identity-specific 100117 geometry not proven","generic_playersuit_shell_removed":removed_playersuit is not None,"face_hair":"exact 100117 sources; three diagnostic skins preserved","face_hierarchy":"FRIG-parent candidate; renderer equivalence unverified"},
  "uniform_configuration":{
    "source":"DT32 uniform_config.xml",
    "shirt_id":1,"shirt":"shirt_out.model",
    "pants_underlayer":"pants_out_sub.model",
    "socks_id":1,"socks":"socks_long.model",
    "short_sleeve_id":1,"short_sleeve":"sleeve_short_cap_001.model",
    "short_sleeve_source_cpk":"dt35_x36.cpk",
    "short_sleeve_bind_crosswalk_to_shirt_out":{"shared_bones":13,"max_inverse_bind_delta":0.0,"threshold":5e-5},
    "collar_candidate":"collar_001.model",
    "collar_exact_config_path":"collar.model",
    "collar_exact_source_found":False,
    "collar_candidate_bind_crosswalk_to_shirt_out":{"shared_bones":11,"max_inverse_bind_delta":0.0},
    "pants_base_candidate":"DT35 character0 pants_014.model",
    "body_parts":{"arm":"arm_cap.model","leg_skin":"thigh_short.model","playersuit_shell_removed":removed_playersuit is not None},
    "pants_bind_reason":"PHASE411: 9 shared inverse-bind matrices; max delta 1.043081283569336e-7 under 5e-5",
    "club_kit_mapping":False
},
  "components":rows,"boots":{"file":a.boots_glb.name,"sha256":digest(a.boots_glb),"mesh_nodes":boots,"skinning":"static only; boots/body renderer parity unresolved"},
  "assembly":{"file":a.output_glb.name,"bytes":a.output_glb.stat().st_size,"sha256":digest(a.output_glb),"validation":glb_check,
      "source_coordinates_translated_or_scaled":False,"uniform_weights_applied":False,"uniform_bind_matrices_rewritten":False,"boots_weights_applied":False,"body_face_hair_skins_preserved":True,"neutral_placeholder_materials":True},
  "production_gates":{"identity_specific_body":False,"club_kit_mapping":False,"uniform_runtime_skinning":False,"short_sleeve_glove_rig":False,"collar_runtime_skinning":False,"shoulder_seam_visual_validation":False,"boots_runtime_skinning":False,"face_hair_GANI_playback":False,"android_filament_validation":False,"production_player_assignment":False},
  "limitations":["DT32 pants.model/sleeve.model/referee_collar.model and exact collar.model remain unresolved; collar_001 is a diagnostic alternative only.","pants_014 is a bind-compatible diagnostic base candidate, not a confirmed retail pants.model or team kit.","shirt_out tangent field 16 was retained as source data but omitted from static preview normals; tangent semantics remain unverified.",
  "sleeve_short_cap_001 is selected by the DT32 short_sleeve id=1 config and has 13 exact shared shirt_out bind matrices; it remains static and runtime seam deformation is unverified.","All additional uniform/arm/boots meshes are static; source skin weights are not fabricated or applied.","Generic BODY, face/hair animation playback, renderer hierarchy parity and Android device validation remain unverified.","Neutral colors are placeholders; no crest, sponsor, shirt number, club color or atlas is inferred.","This is a static diagnostic preview, not a finished match-ready player."]}
 a.output_report.parent.mkdir(parents=True,exist_ok=True);a.output_report.write_text(json.dumps(report,indent=2,ensure_ascii=False)+"\n",encoding="utf-8")
 return report
def main():
 p=argparse.ArgumentParser(description=__doc__)
 for key in ("dt32-cpk","dt32-inventory","dt35-cpk","dt35-inventory","base-glb","boots-glb","output-glb","output-report"):p.add_argument("--"+key,type=Path,required=True)
 p.add_argument("--without-generic-playersuit",action="store_true")
 a=p.parse_args();r=run(a)
 print(json.dumps({"status":r["status"],"components":[{"name":x["name"],"vertices":x["model"]["vertices"],"triangles":x["model"]["triangles"]} for x in r["components"]],"boots_mesh_nodes":len(r["boots"]["mesh_nodes"]),"assembly":r["assembly"]},indent=2))
 return 0
if __name__=="__main__":raise SystemExit(main())
