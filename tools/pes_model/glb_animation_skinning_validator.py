#!/usr/bin/env python3
"""Read-only glTF 2.0 animation sampler and CPU skinning smoke test."""
from __future__ import annotations
import json, math, struct, sys
from pathlib import Path
import numpy as np

COMPONENTS={5120:('b',1),5121:('B',1),5122:('h',2),5123:('H',2),5125:('I',4),5126:('f',4)}
WIDTHS={'SCALAR':1,'VEC2':2,'VEC3':3,'VEC4':4,'MAT4':16}

def load_glb(path):
    data=Path(path).read_bytes()
    magic,version,total=struct.unpack_from('<4sII',data)
    if magic!=b'glTF' or version!=2 or total!=len(data): raise ValueError('invalid GLB 2.0 container')
    pos=12; doc=None; binary=None
    while pos<len(data):
        length,kind=struct.unpack_from('<II',data,pos); pos+=8
        chunk=data[pos:pos+length]; pos+=length
        if kind==0x4E4F534A: doc=json.loads(chunk.decode('utf-8').rstrip('\0 '))
        elif kind==0x004E4942: binary=chunk
    if doc is None or binary is None: raise ValueError('missing GLB JSON/BIN chunk')
    return doc,binary

def accessor(doc,binary,index):
    a=doc['accessors'][index]; view=doc['bufferViews'][a['bufferView']]
    fmt,size=COMPONENTS[a['componentType']]; width=WIDTHS[a['type']]
    stride=view.get('byteStride',size*width); start=view.get('byteOffset',0)+a.get('byteOffset',0)
    return np.asarray([struct.unpack_from('<'+fmt*width,binary,start+i*stride) for i in range(a['count'])],dtype=float)

def node_matrix(tr):
    t=np.asarray(tr['translation']); q=np.asarray(tr['rotation']); s=np.asarray(tr['scale'])
    x,y,z,w=q
    r=np.array([[1-2*(y*y+z*z),2*(x*y-z*w),2*(x*z+y*w)],
                [2*(x*y+z*w),1-2*(x*x+z*z),2*(y*z-x*w)],
                [2*(x*z-y*w),2*(y*z+x*w),1-2*(x*x+y*y)]])
    m=np.eye(4); m[:3,:3]=r@np.diag(s); m[:3,3]=t
    return m

def slerp(a,b,t):
    a=a/np.linalg.norm(a); b=b/np.linalg.norm(b); dot=float(np.dot(a,b))
    if dot<0: b=-b; dot=-dot
    if dot>0.9995:
        q=a+t*(b-a); return q/np.linalg.norm(q)
    angle=math.acos(np.clip(dot,-1,1))
    return (math.sin((1-t)*angle)*a+math.sin(t*angle)*b)/math.sin(angle)

def sample(times,values,t,path,interpolation):
    if t<=times[0]: return values[0]
    if t>=times[-1]: return values[-1]
    j=int(np.searchsorted(times,t,side='right')-1)
    if interpolation=='STEP': return values[j]
    u=(t-times[j])/(times[j+1]-times[j])
    return slerp(values[j],values[j+1],u) if path=='rotation' else values[j]*(1-u)+values[j+1]*u

def main(path):
    doc,binary=load_glb(path); nodes=doc.get('nodes',[])
    parents={child:i for i,n in enumerate(nodes) for child in n.get('children',[])}
    base=[{'translation':np.asarray(n.get('translation',[0,0,0]),float),
           'rotation':np.asarray(n.get('rotation',[0,0,0,1]),float),
           'scale':np.asarray(n.get('scale',[1,1,1]),float)} for n in nodes]
    meshes=[]
    for ni,node in enumerate(nodes):
        if 'mesh' not in node or 'skin' not in node: continue
        skin=doc['skins'][node['skin']]
        ib=accessor(doc,binary,skin['inverseBindMatrices']).reshape(-1,4,4)
        for pi,primitive in enumerate(doc['meshes'][node['mesh']]['primitives']):
            attrs=primitive['attributes']
            if not all(k in attrs for k in ('POSITION','JOINTS_0','WEIGHTS_0')): continue
            pos=accessor(doc,binary,attrs['POSITION'])
            joints=accessor(doc,binary,attrs['JOINTS_0']).astype(int)
            weights=accessor(doc,binary,attrs['WEIGHTS_0'])
            if 'JOINTS_1' in attrs and 'WEIGHTS_1' in attrs:
                joints=np.concatenate((joints,accessor(doc,binary,attrs['JOINTS_1']).astype(int)),axis=1)
                weights=np.concatenate((weights,accessor(doc,binary,attrs['WEIGHTS_1'])),axis=1)
            if np.any(joints[weights>0]>=len(skin['joints'])): raise ValueError('active joint index outside skin palette')
            if np.any(np.abs(weights.sum(axis=1)-1)>1e-4): raise ValueError('vertex weights do not sum to one')
            meshes.append((ni,skin,ib,pos,joints,weights))
    def evaluate(animation,t):
        trs=[{k:v.copy() for k,v in tr.items()} for tr in base]
        for channel in animation['channels']:
            sampler=animation['samplers'][channel['sampler']]
            path_name=channel['target']['path']; node=channel['target']['node']
            times=accessor(doc,binary,sampler['input']).ravel()
            values=accessor(doc,binary,sampler['output'])
            trs[node][path_name]=sample(times,values,t,path_name,sampler.get('interpolation','LINEAR'))
        local=[node_matrix(tr) for tr in trs]; cache={}
        def world(i,stack=()):
            if i in cache:return cache[i]
            if i in stack:raise ValueError('node hierarchy cycle')
            cache[i]=world(parents[i],stack+(i,))@local[i] if i in parents else local[i]
            return cache[i]
        max_displacement=0.0
        for node_index,skin,ib,pos,joints,weights in meshes:
            mesh_world=world(node_index)
            palette=np.asarray([np.linalg.inv(mesh_world)@world(j)@ib[k] for k,j in enumerate(skin['joints'])])
            homogeneous=np.column_stack((pos,np.ones(len(pos))))
            transformed=np.einsum('nvij,nj->nvi',palette[joints],homogeneous)
            skinned=np.sum(transformed*weights[:,:,None],axis=1)
            if not np.isfinite(skinned).all(): raise ValueError('non-finite skinned vertex result')
            max_displacement=max(max_displacement,float(np.max(np.linalg.norm(skinned[:,:3]-pos,axis=1))))
        return max_displacement
    results=[]; overall=True
    for ai,animation in enumerate(doc.get('animations',[])):
        issues=[]; bounds=[]
        for channel in animation['channels']:
            sampler=animation['samplers'][channel['sampler']]
            times=accessor(doc,binary,sampler['input']).ravel()
            values=accessor(doc,binary,sampler['output'])
            interpolation=sampler.get('interpolation','LINEAR')
            if len(times)==0 or not np.isfinite(times).all() or np.any(np.diff(times)<=0):issues.append('invalid or non-increasing input times')
            if not np.isfinite(values).all():issues.append('non-finite output values')
            if interpolation not in ('LINEAR','STEP'):issues.append('unsupported interpolation '+interpolation)
            if len(values)!=len(times):issues.append('input/output key count mismatch')
            if channel['target']['path']=='rotation' and interpolation!='CUBICSPLINE':
                norms=np.linalg.norm(values,axis=1)
                if np.any(norms<1e-8) or np.any(np.abs(norms-1)>1e-3):issues.append('rotation quaternion norm out of tolerance')
            if len(times):bounds.extend((float(times[0]),float(times[-1])))
        sample_count=0; maximum=0.0
        if not issues and bounds:
            lo,hi=min(bounds),max(bounds)
            for t in np.linspace(lo,hi,5):
                maximum=max(maximum,evaluate(animation,float(t))); sample_count+=1
        else: issues.append('deformation sampling skipped')
        status='PASS' if not issues and sample_count==5 else 'BLOCKED'
        overall &= status=='PASS'
        results.append({'name':animation.get('name',f'animation_{ai}'),'channels':len(animation['channels']),
                        'sample_points':sample_count,'duration_seconds':max(bounds)-min(bounds) if bounds else 0,
                        'max_vertex_displacement_in_model_units':maximum,'status':status,'issues':sorted(set(issues))})
    print(json.dumps({'glb':str(path),'animations':results,'overall_pass':overall},indent=2))

if __name__=='__main__': main(sys.argv[1])
