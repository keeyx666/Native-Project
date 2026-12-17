#!/usr/bin/env python3
"""Read-only PES FMDL vertex/index buffer preflight; does not export or modify assets."""
from __future__ import annotations
import argparse, json, math, struct
from pathlib import Path
S0={0:48,1:8,2:32,3:48,4:16,5:68,6:4,7:4,8:4,9:8,10:8,11:4,12:8,13:32,14:16,16:16,17:8,18:8,20:128}
S0DESC=struct.Struct('<HHI'); S1DESC=struct.Struct('<III')
MESH=struct.Struct('<BB2xHHHH4xIIQ16x')

def half(h): return struct.unpack('<e',struct.pack('<H',h))[0]
def parse(p,root):
 b=p.read_bytes(); n=len(b)
 if n<56 or b[:4]!=b'FMDL': raise ValueError('bad header')
 ver,desc=struct.unpack_from('<IQ',b,4); s0c,s1c=struct.unpack_from('<II',b,32); s0off,s0len,s1off,s1len=struct.unpack_from('<IIII',b,40)
 if desc>n or s0off+s0len>n or s1off+s1len>n: raise ValueError('section bounds')
 cur=desc; b0={}; b1={}
 for _ in range(s0c):
  bid,cnt,off=S0DESC.unpack_from(b,cur);cur+=8
  if bid in b0: raise ValueError('duplicate s0 block')
  size=S0.get(bid)
  if size and (off>s0len or cnt*size>s0len-off): raise ValueError(f'block {bid} bounds')
  b0[bid]=(cnt,off,size)
 for _ in range(s1c):
  bid,off,l=S1DESC.unpack_from(b,cur);cur+=12
  if bid in b1: raise ValueError('duplicate s1 block')
  # mirror PES reader's liberal block-3 handling, otherwise enforce file bounds
  if off>s1len: raise ValueError('s1 offset')
  avail=s1len-off
  if l>avail or bid==3:l=avail
  start=s1off+off
  if start+l>n: raise ValueError('s1 block bounds')
  b1[bid]=b[start:start+l]
 def entries(bid):
  cnt,off,size=b0.get(bid,(0,0,S0.get(bid)))
  return [b[s0off+off+i*size:s0off+off+(i+1)*size] for i in range(cnt)] if size else []
 # Buffer offsets (block 14)
 bufo=[]
 for raw in entries(14):
  eof,length,offset,pad=struct.unpack('<IIII',raw);bufo.append(offset)
 # Format tables
 mf=[struct.unpack('<BBBBI',x) for x in entries(10)]
 vf=[struct.unpack('<BBH',x) for x in entries(11)]
 assignments=[]
 for raw in entries(9):
  mc,vc,firstuv,uvcnt,firstmf,firstvf=struct.unpack('<BBBBHH',raw); fields=[]
  for bid,vcnt,inc,mtype,off in mf[firstmf:firstmf+mc]:
   if bid>=len(bufo): raise ValueError('mesh format buffer id')
   fields.extend((bufo[bid]+off,inc) for _ in range(vcnt))
  if len(fields)!=vc: raise ValueError('format field count mismatch')
  assignments.append([(vf[firstvf+i][0],vf[firstvf+i][1],fields[i][0]+vf[firstvf+i][2],fields[i][1]) for i in range(vc)])
 vb=b1.get(2,b''); meshes=[]; valid=0; errors=[]; verts_total=faces_total=0
 for i,raw in enumerate(entries(3)):
  try:
   alpha,shadow,mat,bone,fmt,vcount,firstfv,fvcount,faceid=MESH.unpack(raw)
   if fmt>=len(assignments): raise ValueError('mesh format id')
   if faceid>=len(entries(17)): raise ValueError('face index id')
   ffirst,fcount=struct.unpack('<II',entries(17)[faceid])
   if fcount%3: raise ValueError('face index count not divisible by 3')
   attrs=assignments[fmt]; pos=[x for x in attrs if x[0]==0]
   if len(pos)!=1 or pos[0][1]!=1: raise ValueError('position field absent/unsupported')
   po,inc=pos[0][2],pos[0][3]
   if inc<=0 or (vcount and (po+(vcount-1)*inc+12)>len(vb)): raise ValueError('vertex buffer range')
   face_off=bufo[2] if len(bufo)>2 else None
   if face_off is None: raise ValueError('face buffer offset missing')
   start=face_off+(firstfv+ffirst)*2; end=start+fcount*2
   if end>len(vb): raise ValueError('face index buffer range')
   # Decode positions for finite values and indices for range validation.
   for vi in range(vcount):
    xyz=struct.unpack_from('<3f',vb,po+vi*inc)
    if not all(math.isfinite(q) for q in xyz): raise ValueError('non-finite vertex position')
   idx=struct.unpack_from('<'+'H'*fcount,vb,start) if fcount else ()
   if idx and max(idx)>=vcount: raise ValueError('face references vertex outside mesh')
   valid+=1; verts_total+=vcount; faces_total+=fcount//3
   meshes.append({'mesh':i,'vertices':vcount,'triangles':fcount//3,'vertex_format_id':fmt,'position_stride':inc,'position_offset':po,'face_buffer_offset':start,'status':'positions_and_indices_valid'})
  except Exception as e:
   errors.append({'mesh':i,'error':str(e)})
 return {'file':p.relative_to(root).as_posix(),'mesh_count':len(entries(3)),'validated_meshes':valid,'vertices_validated':verts_total,'triangles_validated':faces_total,'mesh_results':meshes,'errors':errors}

def main():
 ap=argparse.ArgumentParser();ap.add_argument('asset_root',type=Path);ap.add_argument('--output',type=Path,default=Path('fmdl_vertex_preflight.json'));a=ap.parse_args();root=a.asset_root.resolve();files=sorted(root.rglob('*.fmdl'));results=[];fails=[]
 for p in files:
  try: results.append(parse(p,root))
  except Exception as e:fails.append({'file':str(p.relative_to(root)),'error':str(e)})
 report={'tool':'KeeyX FMDL vertex/index preflight','scope':'read-only decoding and bounds checks for position attributes and triangle indices; no GLB export, textures or skinning','fmdl_total':len(files),'fmdl_parsed':len(results),'fmdl_file_errors':fails,'mesh_total':sum(x['mesh_count'] for x in results),'validated_meshes':sum(x['validated_meshes'] for x in results),'vertices_validated':sum(x['vertices_validated'] for x in results),'triangles_validated':sum(x['triangles_validated'] for x in results),'mesh_errors':[{'file':x['file'],**e} for x in results for e in x['errors']],'files':results}
 a.output.write_text(json.dumps(report,indent=2),encoding='utf8');print(json.dumps({k:report[k] for k in ('fmdl_total','fmdl_parsed','mesh_total','validated_meshes','vertices_validated','triangles_validated')},indent=2));print('file errors',len(fails),'mesh errors',len(report['mesh_errors']));return 0
if __name__=='__main__':raise SystemExit(main())
