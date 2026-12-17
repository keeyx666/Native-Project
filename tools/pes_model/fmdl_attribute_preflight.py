#!/usr/bin/env python3
"""Read-only FMDL attribute preflight for normals, UVs, colors and skin channels."""
from __future__ import annotations
import argparse,json,math,struct
from pathlib import Path
S0={0:48,1:8,2:32,3:48,4:16,5:68,6:4,7:4,8:4,9:8,10:8,11:4,12:8,13:32,14:16,16:16,17:8,18:8,20:128}
MESH=struct.Struct('<BB2xHHHH4xIIQ16x')

def half_at(buf,off): return struct.unpack_from('<e',buf,off)[0]
def parse_file(p,root):
 b=p.read_bytes(); n=len(b)
 if n<56 or b[:4]!=b'FMDL': raise ValueError('invalid FMDL header')
 ver,desc=struct.unpack_from('<IQ',b,4); s0c,s1c=struct.unpack_from('<II',b,32); s0off,s0len,s1off,s1len=struct.unpack_from('<IIII',b,40)
 if desc>n or s0off+s0len>n or s1off+s1len>n: raise ValueError('section bounds')
 cur=desc; b0={}; b1={}
 for _ in range(s0c):
  bid,cnt,off=struct.unpack_from('<HHI',b,cur);cur+=8
  if bid in b0: raise ValueError('duplicate section0 block')
  size=S0.get(bid)
  if size and (off>s0len or cnt*size>s0len-off): raise ValueError(f'section0 block {bid} out of bounds')
  b0[bid]=(cnt,off,size)
 for _ in range(s1c):
  bid,off,l=struct.unpack_from('<III',b,cur);cur+=12
  if bid in b1 or off>s1len: raise ValueError('invalid section1 descriptor')
  avail=s1len-off
  if l>avail or bid==3:l=avail
  b1[bid]=b[s1off+off:s1off+off+l]
 def ent(bid):
  cnt,off,size=b0.get(bid,(0,0,S0.get(bid)))
  return [b[s0off+off+i*size:s0off+off+(i+1)*size] for i in range(cnt)] if size else []
 bufo=[struct.unpack('<IIII',x)[2] for x in ent(14)]
 meshfm=[struct.unpack('<BBBBI',x) for x in ent(10)]
 vertfm=[struct.unpack('<BBH',x) for x in ent(11)]
 assigns=[]
 for raw in ent(9):
  mc,vc,_,_,fm,fv=struct.unpack('<BBBBHH',raw); field_offsets=[]
  for bid,vcount,inc,_,off in meshfm[fm:fm+mc]:
   if bid>=len(bufo): raise ValueError('format buffer id out of range')
   field_offsets.extend((bufo[bid]+off,inc) for _ in range(vcount))
  if len(field_offsets)!=vc: raise ValueError('format field count mismatch')
  assigns.append([(vertfm[fv+i][0],vertfm[fv+i][1],field_offsets[i][0]+vertfm[fv+i][2],field_offsets[i][1]) for i in range(vc)])
 vb=b1.get(2,b''); result=[]; totals={}; errs=[]
 for mi,raw in enumerate(ent(3)):
  try:
   _,_,mat,bone,fmt,vc,_,_,_=MESH.unpack(raw)
   if fmt>=len(assigns): raise ValueError('mesh format id')
   attrs=assigns[fmt]; seen=set(); per={}
   for typ,form,off,stride in attrs:
    if typ in seen: raise ValueError(f'duplicate attribute {typ}')
    seen.add(typ)
    # Attribute byte widths and supported PES FMDL encodings.
    if typ==0: width=12; ok=form==1
    elif typ in (1,3,7): width=4; ok=form in ((8,9) if typ==7 else (8,))
    elif typ in (2,14): width=8; ok=form==6
    elif typ in (8,9,10,11): width=4 if form==7 else 8 if form==2 else 0; ok=form in (7,2)
    else: raise ValueError(f'unknown attribute type {typ}')
    if not ok: raise ValueError(f'unsupported encoding attr={typ} format={form}')
    if stride<width or (vc and off+(vc-1)*stride+width>len(vb)): raise ValueError(f'attribute {typ} out of vertex buffer bounds')
    checked=0
    for vi in range(vc):
     at=off+vi*stride
     if typ==0: vals=struct.unpack_from('<3f',vb,at)
     elif typ in (2,14): vals=struct.unpack_from('<4e',vb,at)
     elif typ in (8,9,10,11): vals=struct.unpack_from('<2e' if form==7 else '<2f',vb,at)
     else: vals=struct.unpack_from('<4B',vb,at)
     if typ in (0,2,14,8,9,10,11) and not all(math.isfinite(x) for x in vals): raise ValueError(f'non-finite attribute {typ} at vertex {vi}')
     checked+=1
    per[str(typ)]={'format':form,'stride':stride,'vertices_checked':checked}
    totals[typ]=totals.get(typ,0)+checked
   if 0 not in seen: raise ValueError('position attribute missing')
   if (1 in seen)!=(7 in seen): raise ValueError('skin weights/indices channel mismatch')
   result.append({'mesh':mi,'vertices':vc,'material_instance_id':mat,'bone_group_id':bone,'attributes':per,'status':'attributes_bounds_and_numeric_valid'})
  except Exception as e: errs.append({'mesh':mi,'error':str(e)})
 return {'file':p.relative_to(root).as_posix(),'mesh_count':len(ent(3)),'validated_meshes':len(result),'attribute_vertex_samples':totals,'meshes':result,'errors':errs}

def main():
 ap=argparse.ArgumentParser();ap.add_argument('asset_root',type=Path);ap.add_argument('--output',type=Path,default=Path('fmdl_attribute_preflight.json'));a=ap.parse_args();root=a.asset_root.resolve(); files=sorted(root.rglob('*.fmdl')); rows=[]; failed=[]
 for p in files:
  try: rows.append(parse_file(p,root))
  except Exception as e: failed.append({'file':p.relative_to(root).as_posix(),'error':str(e)})
 attr_totals={}
 for row in rows:
  for k,v in row['attribute_vertex_samples'].items(): attr_totals[k]=attr_totals.get(k,0)+v
 report={'tool':'KeeyX FMDL attribute preflight','scope':'read-only validation of attribute buffer bounds and numeric values; no GLB export, texture decoding or skeleton binding','fmdl_total':len(files),'fmdl_parsed':len(rows),'mesh_total':sum(x['mesh_count'] for x in rows),'validated_meshes':sum(x['validated_meshes'] for x in rows),'attribute_vertex_samples':attr_totals,'file_errors':failed,'mesh_errors':[{'file':x['file'],**e} for x in rows for e in x['errors']],'files':rows}
 a.output.write_text(json.dumps(report,indent=2),encoding='utf8');print(json.dumps({k:report[k] for k in ('fmdl_total','fmdl_parsed','mesh_total','validated_meshes','attribute_vertex_samples')},indent=2));print('file errors',len(failed),'mesh errors',len(report['mesh_errors']))
if __name__=='__main__':main()
