#!/usr/bin/env python3
"""Read-only FMDL skin/bone-group/material reference validation.

This validates FMDL's embedded skeleton and per-mesh bone-group references.
It does not decode external .skl files, FTEX pixels, or export glTF/GLB.
"""
from __future__ import annotations
import argparse, json, math, struct
from collections import Counter
from pathlib import Path

S0={0:48,1:8,2:32,3:48,4:16,5:68,6:4,7:4,8:4,9:8,10:8,11:4,12:8,13:32,14:16,16:16,17:8,18:8,20:128}
MESH=struct.Struct('<BB2xHHHH4xIIQ16x')

def parse_file(p:Path, root:Path):
    b=p.read_bytes(); n=len(b)
    if n<56 or b[:4]!=b'FMDL': raise ValueError('invalid FMDL header')
    _,desc=struct.unpack_from('<IQ',b,4)
    s0c,s1c=struct.unpack_from('<II',b,32); s0off,s0len,s1off,s1len=struct.unpack_from('<IIII',b,40)
    if desc>n or s0off+s0len>n or s1off+s1len>n: raise ValueError('section bounds')
    cur=desc; b0={}; b1={}
    for _ in range(s0c):
        bid,cnt,off=struct.unpack_from('<HHI',b,cur); cur+=8
        if bid in b0: raise ValueError(f'duplicate block {bid}')
        size=S0.get(bid)
        if size and (off>s0len or cnt*size>s0len-off): raise ValueError(f'block {bid} bounds')
        b0[bid]=(cnt,off,size)
    for _ in range(s1c):
        bid,off,l=struct.unpack_from('<III',b,cur); cur+=12
        if bid in b1 or off>s1len: raise ValueError('invalid section1 descriptor')
        l=min(l,s1len-off)
        if bid==3: l=s1len-off
        b1[bid]=b[s1off+off:s1off+off+l]
    def entries(bid):
        cnt,off,size=b0.get(bid,(0,0,S0.get(bid)))
        return [b[s0off+off+i*size:s0off+off+(i+1)*size] for i in range(cnt)] if size else []
    # Resolve string records against section-1 string block 3.
    strings=[]; stringbuf=b1.get(3,b'')
    for raw in entries(12):
        block_id,length,offset=struct.unpack('<HHI',raw)
        if block_id not in b1: raise ValueError(f'string references missing section1 block {block_id}')
        data=b1[block_id]
        if offset+length>len(data): raise ValueError('string range out of bounds')
        strings.append(data[offset:offset+length].decode('utf-8'))
    boxes=entries(13)
    bones=[]
    for raw in entries(0):
        name_id,parent,bbox_id,_,_,*rest=struct.unpack('<HhHHQ4f4f',raw)
        if name_id>=len(strings): raise ValueError('bone name string id out of range')
        if bbox_id>=len(boxes): raise ValueError('bone bounding box id out of range')
        if parent < -1 or parent>=len(entries(0)): raise ValueError('bone parent id out of range')
        if parent==len(bones): raise ValueError('bone self-parent')
        bones.append({'name':strings[name_id],'parent':parent})
    for i in range(len(bones)):
        seen=set(); j=i
        while j>=0:
            if j in seen: raise ValueError(f'bone parent cycle at bone {i}')
            seen.add(j); j=bones[j]['parent']
    bone_groups=[]
    for raw in entries(5):
        _,count=struct.unpack_from('<HH',raw,0)
        if count>32: raise ValueError(f'bone group count {count} exceeds 32')
        ids=list(struct.unpack_from('<'+'H'*count,raw,4)) if count else []
        if any(x>=len(bones) for x in ids): raise ValueError('bone group references missing bone')
        bone_groups.append(ids)
    # Resolve material instance -> texture/material references.
    materials=[]
    for raw in entries(8):
        shader_id,technique_id=struct.unpack('<HH',raw)
        if max(shader_id,technique_id)>=len(strings): raise ValueError('material string id out of range')
        materials.append({'shader':strings[shader_id],'technique':strings[technique_id]})
    textures=[]
    for raw in entries(6):
        filename_id,directory_id=struct.unpack('<HH',raw)
        if max(filename_id,directory_id)>=len(strings): raise ValueError('texture string id out of range')
        textures.append({'filename':strings[filename_id],'directory':strings[directory_id]})
    assignments=[]
    for raw in entries(7):
        name_id,ref_id=struct.unpack('<HH',raw)
        if name_id>=len(strings): raise ValueError('material assignment string id out of range')
        assignments.append((strings[name_id],ref_id))
    material_instances=[]
    for raw in entries(4):
        name_id,_,mat_id,tc,pc,first_tex,first_param,_=struct.unpack('<HHHBBHHI',raw)
        if name_id>=len(strings) or mat_id>=len(materials): raise ValueError('material instance reference out of range')
        if first_tex+tc>len(assignments) or first_param+pc>len(assignments): raise ValueError('material assignment range out of bounds')
        texrefs=[]
        for nm,tid in assignments[first_tex:first_tex+tc]:
            if tid>=len(textures): raise ValueError('material texture id out of range')
            texrefs.append({'slot':nm,**textures[tid]})
        material_instances.append({'name':strings[name_id],'material':materials[mat_id],'textures':texrefs})
    # Skin channels from the same vertex-format assignment table used by Phase 146.
    bufo=[struct.unpack('<IIII',x)[2] for x in entries(14)]
    meshfm=[struct.unpack('<BBBBI',x) for x in entries(10)]
    vertfm=[struct.unpack('<BBH',x) for x in entries(11)]
    assigns=[]
    for raw in entries(9):
        mc,vc,_,_,fm,fv=struct.unpack('<BBBBHH',raw); offsets=[]
        for bid,vcount,inc,_,off in meshfm[fm:fm+mc]:
            if bid>=len(bufo): raise ValueError('mesh format buffer id out of range')
            offsets.extend((bufo[bid]+off,inc) for _ in range(vcount))
        if len(offsets)!=vc or fv+vc>len(vertfm): raise ValueError('vertex format assignment range mismatch')
        assigns.append([(vertfm[fv+i][0],vertfm[fv+i][1],offsets[i][0]+vertfm[fv+i][2],offsets[i][1]) for i in range(vc)])
    vb=b1.get(2,b''); mesh_rows=[]; errors=[]; stats=Counter(); weight_sums=Counter(); active=0; skinned=0
    for mi,raw in enumerate(entries(3)):
        try:
            _,_,mat_id,bgid,fmt,vc,_,_,_=MESH.unpack(raw)
            if mat_id>=len(material_instances): raise ValueError('mesh material instance id out of range')
            if fmt>=len(assigns): raise ValueError('mesh vertex format id out of range')
            attrs={a[0]:a for a in assigns[fmt]}
            if 1 in attrs or 7 in attrs:
                if 1 not in attrs or 7 not in attrs: raise ValueError('weights/indices channel mismatch')
                if bgid>=len(bone_groups): raise ValueError('mesh bone group id out of range')
                group=bone_groups[bgid]; skinned+=1; bad=0; sums=Counter(); used=set()
                _,wf,wo,ws=attrs[1]; _,inf,io,is_=attrs[7]
                if wf!=8 or inf not in (8,9) or ws<4 or is_<4: raise ValueError('unsupported skin channel encoding')
                if vc and (wo+(vc-1)*ws+4>len(vb) or io+(vc-1)*is_+4>len(vb)): raise ValueError('skin attribute buffer bounds')
                for vi in range(vc):
                    w=vb[wo+vi*ws:wo+vi*ws+4]; ix=vb[io+vi*is_:io+vi*is_+4]
                    total=sum(w); sums[total]+=1
                    if total: active+=1
                    for weight,index in zip(w,ix):
                        if weight:
                            used.add(index)
                            if index>=len(group): bad+=1
                if bad: raise ValueError(f'{bad} active vertex bone indices exceed bone group size {len(group)}')
                weight_sums.update(sums); stats['skinned_vertices']+=vc; stats['bone_group_refs_valid']+=1
                resolved = [{'local_slot':slot,'fmdl_bone_index':group[slot],'bone_name':bones[group[slot]]['name']} for slot in sorted(used) if slot < len(group)]
                mesh_rows.append({'mesh':mi,'vertices':vc,'bone_group_id':bgid,'bone_group_size':len(group),'active_local_bone_indices':sorted(used),'resolved_active_influences':resolved,'material_instance':material_instances[mat_id]['name'],'skin_status':'active_local_indices_resolve_to_fmdl_bone_names'})
            else:
                mesh_rows.append({'mesh':mi,'vertices':vc,'bone_group_id':bgid,'bone_group_size':0,'material_instance':material_instances[mat_id]['name'],'skin_status':'unskinned'})
            stats['meshes_validated']+=1
        except Exception as e: errors.append({'mesh':mi,'error':str(e)})
    return {'file':p.relative_to(root).as_posix(),'bone_count':len(bones),'bone_names':[x['name'] for x in bones],'bone_group_count':len(bone_groups),'material_instance_count':len(material_instances),'material_instances':material_instances,'mesh_count':len(entries(3)),'validated_meshes':stats['meshes_validated'],'skinned_meshes':skinned,'skinned_vertices':stats['skinned_vertices'],'weight_sum_histogram':dict(sorted(weight_sums.items())),'meshes':mesh_rows,'errors':errors}

def main():
    ap=argparse.ArgumentParser(); ap.add_argument('asset_root',type=Path); ap.add_argument('--output',type=Path,default=Path('fmdl_skin_material_preflight.json')); a=ap.parse_args(); root=a.asset_root.resolve()
    rows=[]; failed=[]
    for p in sorted(root.rglob('*.fmdl')):
        try: rows.append(parse_file(p,root))
        except Exception as e: failed.append({'file':p.relative_to(root).as_posix(),'error':str(e)})
    report={'tool':'KeeyX FMDL skin and material reference preflight','scope':'read-only FMDL embedded bone hierarchy, bone-group local index validation, skin weight channel inspection, and material/texture reference validation; external SKL decoding, FTEX decoding, transforms and GLB export are not performed','fmdl_total':len(list(root.rglob('*.fmdl'))),'fmdl_parsed':len(rows),'mesh_total':sum(x['mesh_count'] for x in rows),'validated_meshes':sum(x['validated_meshes'] for x in rows),'skinned_meshes':sum(x['skinned_meshes'] for x in rows),'skinned_vertices':sum(x['skinned_vertices'] for x in rows),'bone_count':sum(x['bone_count'] for x in rows),'bone_group_count':sum(x['bone_group_count'] for x in rows),'material_instance_count':sum(x['material_instance_count'] for x in rows),'weight_sum_histogram':dict(sorted(Counter({}).items())),'file_errors':failed,'mesh_errors':[{'file':x['file'],**e} for x in rows for e in x['errors']],'files':rows}
    hist=Counter()
    for row in rows: hist.update(row['weight_sum_histogram'])
    report['weight_sum_histogram']=dict(sorted(hist.items()))
    a.output.write_text(json.dumps(report,indent=2),encoding='utf8')
    print(json.dumps({k:report[k] for k in ('fmdl_total','fmdl_parsed','mesh_total','validated_meshes','skinned_meshes','skinned_vertices','bone_count','bone_group_count','material_instance_count','weight_sum_histogram')},indent=2))
    print('file errors',len(failed),'mesh errors',len(report['mesh_errors']))
if __name__=='__main__': main()
