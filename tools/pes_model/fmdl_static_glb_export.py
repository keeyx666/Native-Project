#!/usr/bin/env python3
"""Experimental static-geometry FMDL -> GLB exporter. Skinning/materials are intentionally omitted."""
from __future__ import annotations
import argparse, json, math, struct
from pathlib import Path
import numpy as np
import trimesh
S0={0:48,1:8,2:32,3:48,4:16,5:68,6:4,7:4,8:4,9:8,10:8,11:4,12:8,13:32,14:16,16:16,17:8,18:8,20:128}
MESH=struct.Struct('<BB2xHHHH4xIIQ16x')
def read_fmdl(path:Path):
 b=path.read_bytes(); n=len(b)
 if n<56 or b[:4]!=b'FMDL': raise ValueError('invalid FMDL')
 _,desc=struct.unpack_from('<IQ',b,4); s0c,s1c=struct.unpack_from('<II',b,32); s0off,s0len,s1off,s1len=struct.unpack_from('<IIII',b,40)
 if desc>n or s0off+s0len>n or s1off+s1len>n: raise ValueError('section bounds')
 cur=desc; b0={}; b1={}
 for _ in range(s0c):
  bid,cnt,off=struct.unpack_from('<HHI',b,cur);cur+=8
  if bid in b0: raise ValueError('duplicate block')
  size=S0.get(bid)
  if size and (off>s0len or cnt*size>s0len-off): raise ValueError(f'block {bid} bounds')
  b0[bid]=(cnt,off,size)
 for _ in range(s1c):
  bid,off,l=struct.unpack_from('<III',b,cur);cur+=12
  if bid in b1 or off>s1len: raise ValueError('section1 descriptor')
  l=s1len-off if bid==3 else min(l,s1len-off)
  b1[bid]=b[s1off+off:s1off+off+l]
 def entries(bid):
  cnt,off,size=b0.get(bid,(0,0,S0.get(bid)))
  return [b[s0off+off+i*size:s0off+off+(i+1)*size] for i in range(cnt)] if size else []
 bufo=[struct.unpack('<IIII',x)[2] for x in entries(14)]
 mf=[struct.unpack('<BBBBI',x) for x in entries(10)]; vf=[struct.unpack('<BBH',x) for x in entries(11)]
 assignments=[]
 for raw in entries(9):
  mc,vc,_,_,firstmf,firstvf=struct.unpack('<BBBBHH',raw); fields=[]
  for bid,vcnt,inc,_,off in mf[firstmf:firstmf+mc]:
   if bid>=len(bufo): raise ValueError('buffer id')
   fields.extend((bufo[bid]+off,inc) for _ in range(vcnt))
  if len(fields)!=vc or firstvf+vc>len(vf): raise ValueError('vertex format mismatch')
  assignments.append([(vf[firstvf+i][0],vf[firstvf+i][1],fields[i][0]+vf[firstvf+i][2],fields[i][1]) for i in range(vc)])
 vb=b1.get(2,b''); out=[]
 for mi,raw in enumerate(entries(3)):
  _,_,mat,bgid,fmt,vc,firstfv,fvcount,faceid=MESH.unpack(raw)
  if fmt>=len(assignments) or faceid>=len(entries(17)): raise ValueError(f'mesh {mi} descriptor')
  ffirst,fcount=struct.unpack('<II',entries(17)[faceid])
  attrs=assignments[fmt]; pos=[a for a in attrs if a[0]==0]
  if len(pos)!=1 or pos[0][1]!=1: raise ValueError(f'mesh {mi} unsupported position')
  po,inc=pos[0][2],pos[0][3]
  if vc and po+(vc-1)*inc+12>len(vb): raise ValueError(f'mesh {mi} position bounds')
  xyz=np.array([struct.unpack_from('<3f',vb,po+i*inc) for i in range(vc)],dtype=np.float32)
  faceoff=bufo[2]+(firstfv+ffirst)*2; end=faceoff+fcount*2
  if end>len(vb) or fcount%3: raise ValueError(f'mesh {mi} face bounds/count')
  inds=np.frombuffer(vb,dtype='<u2',count=fcount,offset=faceoff).astype(np.int64).reshape((-1,3))
  if len(inds) and inds.max()>=vc: raise ValueError(f'mesh {mi} index out of range')
  if not np.isfinite(xyz).all(): raise ValueError(f'mesh {mi} nonfinite position')
  out.append((mi,xyz,inds))
 return out

def main():
 ap=argparse.ArgumentParser();ap.add_argument('fmdl',type=Path);ap.add_argument('--output',type=Path,required=True);ap.add_argument('--report',type=Path,required=True);a=ap.parse_args()
 meshes=read_fmdl(a.fmdl); scene=trimesh.Scene(); rows=[]
 for mi,verts,faces in meshes:
  geom=trimesh.Trimesh(vertices=verts,faces=faces,process=False,validate=False)
  geom.remove_unreferenced_vertices()
  scene.add_geometry(geom,geom_name=f'fmdl_mesh_{mi}',node_name=f'fmdl_mesh_{mi}')
  rows.append({'mesh':mi,'vertices':int(len(verts)),'triangles':int(len(faces)),'bounds':geom.bounds.tolist(),'watertight':bool(geom.is_watertight)})
 a.output.parent.mkdir(parents=True,exist_ok=True); scene.export(a.output,file_type='glb')
 # Re-open exported GLB to validate container/geometry roundtrip.
 loaded=trimesh.load(a.output,force='scene'); geoms=list(loaded.geometry.values())
 report={'tool':'experimental FMDL static geometry GLB exporter','source':str(a.fmdl),'output':str(a.output),'mesh_count':len(rows),'vertex_count':sum(x['vertices'] for x in rows),'triangle_count':sum(x['triangles'] for x in rows),'export_bytes':a.output.stat().st_size,'roundtrip_geometry_count':len(geoms),'roundtrip_vertex_count':sum(len(g.vertices) for g in geoms),'roundtrip_face_count':sum(len(g.faces) for g in geoms),'meshes':rows,'limitations':['Static geometry only; no SKL decode or skinning joints/weights.','No FMDL material/shader/texture binding; exported meshes use default material.','No FTEX conversion, animation, morph targets, or complete player assembly.','This is a single source FMDL component, not a complete footballer model.']}
 a.report.parent.mkdir(parents=True,exist_ok=True);a.report.write_text(json.dumps(report,indent=2)+'\n')
 print(json.dumps({k:report[k] for k in ['mesh_count','vertex_count','triangle_count','export_bytes','roundtrip_geometry_count','roundtrip_vertex_count','roundtrip_face_count']},indent=2))
if __name__=='__main__':main()
