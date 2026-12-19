#!/usr/bin/env python3
"""Read-only glTF 2.0 GLB bind-pose consistency check (no export or mutation)."""
from __future__ import annotations
import argparse, json, struct
from pathlib import Path
import numpy as np

COMPONENTS = {5120: ('b',1), 5121: ('B',1), 5122: ('h',2), 5123: ('H',2), 5125: ('I',4), 5126: ('f',4)}
WIDTHS = {'SCALAR':1, 'VEC2':2, 'VEC3':3, 'VEC4':4, 'MAT2':4, 'MAT3':9, 'MAT4':16}

def read_glb(path):
    data=Path(path).read_bytes()
    if len(data)<20: raise ValueError('GLB too small')
    magic,version,total=struct.unpack_from('<4sII',data)
    if magic!=b'glTF' or version!=2 or total!=len(data): raise ValueError('invalid GLB 2.0 header/length')
    pos=12; doc=None; binary=None
    while pos<len(data):
        length,kind=struct.unpack_from('<II',data,pos); pos+=8
        chunk=data[pos:pos+length]; pos+=length
        if kind==0x4E4F534A: doc=json.loads(chunk.decode('utf-8').rstrip('\0 '))
        elif kind==0x004E4942: binary=chunk
    if doc is None: raise ValueError('missing JSON chunk')
    return doc,binary

def accessor(doc,binary,index):
    a=doc['accessors'][index]; view=doc['bufferViews'][a['bufferView']]
    fmt,size=COMPONENTS[a['componentType']]; width=WIDTHS[a['type']]
    stride=view.get('byteStride',size*width)
    start=view.get('byteOffset',0)+a.get('byteOffset',0)
    out=np.empty((a['count'],width),dtype=np.dtype(fmt))
    for i in range(a['count']): out[i]=struct.unpack_from('<'+fmt*width,binary,start+i*stride)
    return out

def node_matrix(node):
    if 'matrix' in node: return np.asarray(node['matrix'],dtype=float).reshape((4,4),order='F')
    t=np.asarray(node.get('translation',[0,0,0]),dtype=float)
    q=np.asarray(node.get('rotation',[0,0,0,1]),dtype=float)
    s=np.asarray(node.get('scale',[1,1,1]),dtype=float)
    x,y,z,w=q
    r=np.array([[1-2*(y*y+z*z),2*(x*y-z*w),2*(x*z+y*w)],
                [2*(x*y+z*w),1-2*(x*x+z*z),2*(y*z-x*w)],
                [2*(x*z-y*w),2*(y*z+x*w),1-2*(x*x+y*y)]])
    m=np.eye(4); m[:3,:3]=r@np.diag(s); m[:3,3]=t
    return m

def main():
    ap=argparse.ArgumentParser(); ap.add_argument('glb'); ap.add_argument('--tolerance',type=float,default=1e-5); args=ap.parse_args()
    doc,blob=read_glb(args.glb)
    if blob is None: raise ValueError('missing BIN chunk')
    nodes=doc.get('nodes',[]); parents={}
    for i,n in enumerate(nodes):
        for child in n.get('children',[]):
            if child in parents: raise ValueError('node has multiple parents')
            parents[child]=i
    local=[node_matrix(n) for n in nodes]; cache={}
    def world(i,stack=()):
        if i in cache: return cache[i]
        if i in stack: raise ValueError('node hierarchy cycle')
        cache[i]=world(parents[i],stack+(i,))@local[i] if i in parents else local[i]
        return cache[i]
    results=[]
    for skin_index,skin in enumerate(doc.get('skins',[])):
        ib=accessor(doc,blob,skin['inverseBindMatrices'])
        if len(ib)!=len(skin['joints']): raise ValueError('inverse-bind count differs from joint count')
        per=[]
        for j,node_index in enumerate(skin['joints']):
            inverse_bind=ib[j].reshape((4,4),order='F')
            per.append(float(np.max(np.abs(world(node_index)@inverse_bind-np.eye(4)))))
        results.append({'skin':skin_index,'joints':len(per),'max_matrix_error':max(per,default=0.0),'mean_matrix_error':float(np.mean(per)) if per else 0.0})
    vertex_results=[]
    for node_index,node in enumerate(nodes):
        if 'mesh' not in node or 'skin' not in node: continue
        skin=doc['skins'][node['skin']]; mesh_world=world(node_index)
        ib=accessor(doc,blob,skin['inverseBindMatrices'])
        palette=[np.linalg.inv(mesh_world)@world(j)@ib[k].reshape((4,4),order='F') for k,j in enumerate(skin['joints'])]
        mesh=doc['meshes'][node['mesh']]
        for pi,primitive in enumerate(mesh['primitives']):
            attrs=primitive['attributes']
            if not all(k in attrs for k in ('POSITION','JOINTS_0','WEIGHTS_0')): continue
            pos=accessor(doc,blob,attrs['POSITION']).astype(float)
            joints=accessor(doc,blob,attrs['JOINTS_0']).astype(int)
            weights=accessor(doc,blob,attrs['WEIGHTS_0']).astype(float)
            if 'JOINTS_1' in attrs and 'WEIGHTS_1' in attrs:
                joints=np.concatenate([joints,accessor(doc,blob,attrs['JOINTS_1']).astype(int)],axis=1)
                weights=np.concatenate([weights,accessor(doc,blob,attrs['WEIGHTS_1']).astype(float)],axis=1)
            if np.any(joints[weights>0]>=len(palette)): raise ValueError('active vertex joint index out of skin range')
            sums=weights.sum(axis=1)
            if np.any(np.abs(sums-1)>1e-4): raise ValueError('vertex weights do not sum to one within tolerance')
            hp=np.concatenate([pos,np.ones((len(pos),1))],axis=1)
            skinned=np.zeros_like(hp)
            for slot in range(joints.shape[1]):
                for joint_index in np.unique(joints[:,slot][weights[:,slot]>0]):
                    mask=(joints[:,slot]==joint_index)&(weights[:,slot]>0)
                    skinned[mask]+= (palette[joint_index]@hp[mask].T).T*weights[mask,slot,None]
            err=float(np.max(np.abs(skinned[:,:3]-pos)))
            vertex_results.append({'node':node_index,'mesh':node['mesh'],'primitive':pi,'vertices':len(pos),'max_position_error':err})
    passed=all(x['max_matrix_error']<=args.tolerance for x in results) and all(x['max_position_error']<=args.tolerance for x in vertex_results)
    print(json.dumps({'glb':str(args.glb),'nodes':len(nodes),'skins':results,'rest_pose_primitives':vertex_results,'tolerance':args.tolerance,'passed':passed},indent=2))
if __name__=='__main__': main()
