#!/usr/bin/env python3
"""Candidate-only CPU rest-pose consistency audit for FACE v19 hybrid rig."""
from __future__ import annotations
import argparse
import json
import math
import struct
from pathlib import Path

from dt_cpk_face_v19_mesh_geometry_audit import decode_wesys, inspect_payload

def mat4(values):
    if len(values) != 12:
        raise ValueError("expected 3x4 affine matrix")
    return [list(values[0:4]), list(values[4:8]), list(values[8:12]), [0.0, 0.0, 0.0, 1.0]]

def identity():
    return [[1.0,0.0,0.0,0.0],[0.0,1.0,0.0,0.0],[0.0,0.0,1.0,0.0],[0.0,0.0,0.0,1.0]]

def multiply(a,b):
    return [[sum(a[i][k]*b[k][j] for k in range(4)) for j in range(4)] for i in range(4)]

def inverse_rigid(m):
    r=[[m[i][j] for j in range(3)] for i in range(3)]
    t=[m[i][3] for i in range(3)]
    out=identity()
    for i in range(3):
        for j in range(3):
            out[i][j]=r[j][i]
        out[i][3]=-sum(r[j][i]*t[j] for j in range(3))
    return out

def max_matrix_delta(a,b):
    return max(abs(a[i][j]-b[i][j]) for i in range(4) for j in range(4))

def rotation_x(degrees):
    angle=math.radians(degrees)
    c,s=math.cos(angle),math.sin(angle)
    return [[1.0,0.0,0.0,0.0],[0.0,c,-s,0.0],[0.0,s,c,0.0],[0.0,0.0,0.0,1.0]]

def evaluate_candidate_pose(nodes, locals_, driver="skf_jaw", angle_degrees=8.0):
    """Apply one controlled local-X rotation without mutating rest-pose transforms."""
    if driver not in nodes:
        raise ValueError(f"synthetic pose driver is absent: {driver}")
    state={}
    posed={}
    turn=rotation_x(angle_degrees)
    def world(name):
        if state.get(name)==1:
            raise ValueError(f"pose hierarchy cycle at {name}")
        if state.get(name)==2:
            return posed[name]
        state[name]=1
        local=locals_[name]
        if name==driver:
            local=multiply(local,turn)
        parent=nodes[name].get("render_parent")
        posed[name]=multiply(world(parent),local) if parent else local
        state[name]=2
        return posed[name]
    for name in nodes:
        world(name)
    descendants=[]
    for name in nodes:
        current=name
        while nodes[current].get("render_parent") is not None:
            current=nodes[current]["render_parent"]
            if current==driver:
                descendants.append(name)
                break
    return posed,sorted(descendants)

def decode_face(payload):
    if len(payload) < 0x2E1B0 or payload[:5] != b"MODEL" or int.from_bytes(payload[12:16], "big") != 19:
        raise ValueError("not a complete MODEL v19 FACE payload")
    root_base=int.from_bytes(payload[8:12],"big")+8
    rel,count,width=struct.unpack_from(">3I",payload,root_base)
    if (count,width)!=(11,4) or rel<12:
        raise ValueError("invalid root section directory")
    records=root_base+rel
    bases=[root_base+struct.unpack_from(">I",payload,records+i*4)[0] for i in range(11)]
    section0,section5=bases[0],bases[5]
    nh=struct.unpack_from(">3I",payload,section5)
    if nh!=(12,40,4):
        raise ValueError("invalid FACE section-5 name table")
    names=[]
    for i in range(40):
        relative=struct.unpack_from(">I",payload,section5+12+i*4)[0]
        start=section5+relative
        end=payload.find(b"\0",start)
        if end<0:
            raise ValueError("unterminated FACE bone name")
        names.append(payload[start:end].decode("ascii"))
    if len(set(names))!=40:
        raise ValueError("FACE bone names are not unique")
    h=struct.unpack_from(">3I",payload,section0)
    if h!=(12,5,4):
        raise ValueError("invalid FACE section-0 pointer table")
    matrix_array=section0+struct.unpack_from(">I",payload,section0+12)[0]
    mh=struct.unpack_from(">3I",payload,matrix_array)
    if mh!=(16,40,12):
        raise ValueError("invalid FACE transform matrix array")
    inverse_binds={}
    for i,name in enumerate(names):
        rel,entry_type,entry_count=struct.unpack_from(">3I",payload,matrix_array+16+i*12)
        if entry_type!=7 or entry_count!=1:
            raise ValueError("invalid FACE type-7 transform record")
        values=struct.unpack_from(">12f",payload,matrix_array+rel)
        if not all(math.isfinite(v) for v in values):
            raise ValueError("non-finite FACE matrix")
        inverse_binds[name]=mat4(values)
    return names,inverse_binds,bases[4]

def candidate_globals(candidate, inverse_binds):
    nodes={n["name"]:n for n in candidate["nodes"]}
    globals_={}
    for name,node in nodes.items():
        if name in inverse_binds:
            globals_[name]=inverse_rigid(inverse_binds[name])
        elif node.get("body_global_reference_transform_3x4"):
            globals_[name]=mat4(node["body_global_reference_transform_3x4"])
        elif node.get("reference_position"):
            m=identity()
            for i,v in enumerate(node["reference_position"]):
                m[i][3]=float(v)
            globals_[name]=m
        else:
            raise ValueError(f"no reference transform for helper node {name}")
    state={}
    locals_={}
    def build(name):
        if state.get(name)==1:
            raise ValueError(f"hierarchy cycle at {name}")
        if state.get(name)==2:
            return
        state[name]=1
        parent=nodes[name].get("render_parent")
        if parent is not None:
            if parent not in nodes:
                raise ValueError(f"unresolved render parent {parent}")
            build(parent)
            local=multiply(inverse_rigid(globals_[parent]),globals_[name])
            locals_[name]=local
            composed=multiply(globals_[parent],local)
        else:
            locals_[name]=globals_[name]
            composed=globals_[name]
        if max_matrix_delta(composed,globals_[name])>1e-4:
            raise ValueError(f"hierarchy composition mismatch at {name}")
        state[name]=2
    for name in nodes:
        build(name)
    return nodes,globals_,locals_

def audit_model(path,candidate):
    raw=path.read_bytes()
    payload=decode_wesys(raw)
    names,inverse_binds,mesh_base=decode_face(payload)
    geometry=inspect_payload(payload,str(path))
    nodes,globals_,locals_=candidate_globals(candidate,inverse_binds)
    skin_matrices={name:multiply(globals_[name],inverse_binds[name]) for name in names}
    max_skin_delta=max(max_matrix_delta(m,identity()) for m in skin_matrices.values())
    posed_globals,jaw_descendants=evaluate_candidate_pose(nodes,locals_,"skf_jaw",8.0)
    posed_skin_matrices={name:multiply(posed_globals[name],inverse_binds[name]) for name in names}
    max_vertex_drift=0.0
    vertex_total=0
    mesh_rows=[]
    pose_max_displacement=0.0
    pose_squared_displacement=0.0
    pose_moved_vertices=0
    pose_jaw_weight_sum=0.0
    root_base=int.from_bytes(payload[8:12],"big")+8
    root_records=root_base+12
    section_ptrs=[struct.unpack_from(">I",payload,root_records+i*4)[0] for i in range(11)]
    section4=root_base+section_ptrs[4]
    for mesh in geometry["meshes"]:
        mi=mesh["mesh_index"]
        mesh_record=mesh["mesh_record_address"]
        _,group_rel,_,_,_,_=struct.unpack_from(">6I",payload,mesh_record)
        pointer_array=mesh_base+group_rel
        if struct.unpack_from(">3I",payload,pointer_array)!=(12,1,4):
            raise ValueError(f"mesh {mi} group pointer header mismatch")
        group_rel_signed=struct.unpack_from(">i",payload,pointer_array+12)[0]
        group_base=mesh_base+group_rel_signed
        if struct.unpack_from(">3I",payload,group_base)!=(16,1,12):
            raise ValueError(f"mesh {mi} group header mismatch")
        entry_rel,entry_type,group_size=struct.unpack_from(">3I",payload,group_base+16)
        if entry_type!=1 or not group_size:
            raise ValueError(f"mesh {mi} invalid bone group")
        global_ids=struct.unpack_from(">"+("H"*group_size),payload,group_base+entry_rel)
        group_names=[names[x] for x in global_ids]
        fields={f["datum_type"]:f for f in mesh["vertex_fields"]}
        pos_field=fields[2]; idx_field=fields[18]; weight_field=fields[17]
        if pos_field["format_id"]!=5 or idx_field["format_id"]!=8 or weight_field["format_id"]!=6 or weight_field["stride_bytes"]!=16:
            raise ValueError(f"mesh {mi} unsupported skin/position stream format")
        vcount=mesh["vertex_count"]
        positions=[struct.unpack_from(">3f",payload,pos_field["start"]+v*12) for v in range(vcount)]
        max_mesh_drift=0.0
        for v,p in enumerate(positions):
            indices=struct.unpack_from(">4B",payload,idx_field["start"]+v*4)
            weights=struct.unpack_from(">4f",payload,weight_field["start"]+v*weight_field["stride_bytes"])
            if abs(sum(weights)-1.0)>1e-4:
                raise ValueError(f"mesh {mi} vertex {v} weights do not sum to one")
            accum=[0.0,0.0,0.0]
            posed_accum=[0.0,0.0,0.0]
            for local_index,weight in zip(indices,weights):
                if weight<=0:
                    continue
                if local_index>=len(group_names):
                    raise ValueError(f"mesh {mi} vertex {v} local bone index out of range")
                bone=group_names[local_index]
                if bone not in skin_matrices or bone not in posed_skin_matrices:
                    raise ValueError(f"mesh {mi} influence bone {bone} has no FACE skin matrix")
                sm=skin_matrices[bone]
                pm=posed_skin_matrices[bone]
                transformed=[sum(sm[r][k]*p[k] for k in range(3))+sm[r][3] for r in range(3)]
                posed_transformed=[sum(pm[r][k]*p[k] for k in range(3))+pm[r][3] for r in range(3)]
                for k in range(3):
                    accum[k]+=weight*transformed[k]
                    posed_accum[k]+=weight*posed_transformed[k]
                if bone=="skf_jaw":
                    pose_jaw_weight_sum+=weight
            drift=max(abs(accum[k]-p[k]) for k in range(3))
            pose_delta=max(abs(posed_accum[k]-p[k]) for k in range(3))
            pose_squared_displacement+=sum((posed_accum[k]-p[k])**2 for k in range(3))
            pose_moved_vertices+=int(pose_delta>1e-8)
            pose_max_displacement=max(pose_max_displacement,pose_delta)
            max_mesh_drift=max(max_mesh_drift,drift)
        max_vertex_drift=max(max_vertex_drift,max_mesh_drift)
        vertex_total+=vcount
        mesh_rows.append({"mesh":mi,"vertices":vcount,"bone_group_size":group_size,
                          "max_bind_pose_vertex_drift":max_mesh_drift})
    synthetic_pose={
        "driver_bone":"skf_jaw",
        "local_axis":"X",
        "angle_degrees":8.0,
        "descendant_node_count":len(jaw_descendants),
        "jaw_weight_sum":pose_jaw_weight_sum,
        "vertex_count":vertex_total,
        "moved_vertex_count":pose_moved_vertices,
        "max_vertex_displacement":pose_max_displacement,
        "rms_vertex_displacement":math.sqrt(pose_squared_displacement/max(1,vertex_total*3)),
        "non_neutral_deformation_observed":pose_moved_vertices>0 and pose_max_displacement>1e-8 and pose_jaw_weight_sum>0,
        "evidence_class":"synthetic_controlled_pose_not_a_recovered_PES18_animation_clip"
    }
    return {"source":str(path),"payload_sha256":geometry["payload_sha256"],
            "face_bones":len(names),"hierarchy_nodes":len(nodes),
            "hierarchy_parent_references_resolved":True,"hierarchy_acyclic":True,
            "max_hierarchy_global_composition_error":max(
                max_matrix_delta(multiply(globals_[nodes[n]["render_parent"]],locals_[n]),globals_[n])
                for n in nodes if nodes[n].get("render_parent") is not None) if len(nodes)>len(names) else 0.0,
            "max_skin_matrix_identity_error":max_skin_delta,
            "vertex_total":vertex_total,"max_bind_pose_vertex_drift":max_vertex_drift,
            "synthetic_non_neutral_pose":synthetic_pose,
            "meshes":mesh_rows,
            "interpretation":"rest-pose identity is algebraic because FACE globals are inverted from FACE matrices; the synthetic jaw pose verifies the candidate hierarchy and actual per-vertex weights produce a non-zero controlled deformation. It is not an independent source-pose or recovered-animation parity proof."}

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("model_root",type=Path)
    ap.add_argument("--candidate",type=Path,required=True)
    ap.add_argument("--output",type=Path,required=True)
    a=ap.parse_args()
    candidate=json.loads(a.candidate.read_text(encoding="utf-8"))
    paths=sorted(a.model_root.rglob("face_high_x360.model"))
    rows=[]; rejected=[]
    for path in paths:
        try: rows.append(audit_model(path,candidate))
        except Exception as exc: rejected.append({"source":str(path),"reason":str(exc)})
    result={"tool":"dt-cpk-face-v19-hybrid-cpu-skinning-audit-v2",
            "strictly_audited_count":len(rows),"rejected_count":len(rejected),
            "models":rows,"rejected":rejected,
            "gate":"candidate_only_not_production_glb_approval"}
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps(result,indent=2),encoding="utf-8")
    reason_counts={}
    for item in rejected:
        reason=item["reason"]
        reason_counts[reason]=reason_counts.get(reason,0)+1
    print(json.dumps({"strictly_audited_count":len(rows),"rejected_count":len(rejected),
                      "max_bind_pose_vertex_drift":max((r["max_bind_pose_vertex_drift"] for r in rows),default=None),
                      "synthetic_pose_deformation_observed":all(r["synthetic_non_neutral_pose"]["non_neutral_deformation_observed"] for r in rows),
                      "reason_counts":reason_counts,"rejection_samples":rejected[:3]+rejected[-4:],
                      "gate":result["gate"]},indent=2))
    return 0 if len(rows)>=1 and not rejected else 2

if __name__=="__main__":
    raise SystemExit(main())
