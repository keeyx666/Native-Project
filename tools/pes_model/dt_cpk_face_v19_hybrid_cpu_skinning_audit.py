#!/usr/bin/env python3
"""Candidate-only CPU rest-pose consistency audit for FACE v19 hybrid rig."""
from __future__ import annotations
import argparse
import hashlib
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

def inverse_affine(m):
    # Full 3x3 inverse, not transpose-only. FACE matrices are not assumed to
    # be pure rotations; reject singular matrices instead of guessing.
    a,b,c=m[0][:3]
    d,e,f=m[1][:3]
    g,h,i=m[2][:3]
    det = (a*(e*i-f*h) - b*(d*i-f*g) + c*(d*h-e*g))
    if not math.isfinite(det) or abs(det) < 1e-12:
        raise ValueError("singular/non-finite affine transform")
    inv = [
        [(e*i-f*h)/det, (c*h-b*i)/det, (b*f-c*e)/det],
        [(f*g-d*i)/det, (a*i-c*g)/det, (c*d-a*f)/det],
        [(d*h-e*g)/det, (b*g-a*h)/det, (a*e-b*d)/det],
    ]
    t=[m[row][3] for row in range(3)]
    out=identity()
    for row in range(3):
        for col in range(3):
            out[row][col]=inv[row][col]
        out[row][3]=-sum(inv[row][col]*t[col] for col in range(3))
    return out

def max_matrix_delta(a,b):
    return max(abs(a[i][j]-b[i][j]) for i in range(4) for j in range(4))

def decode_face(payload):
    if len(payload) < 0x18 or payload[:5] != b"MODEL":
        raise ValueError("not a complete bounded MODEL payload")
    root_base = int.from_bytes(payload[8:12], "big") + 8
    if root_base < 0x18 or root_base + 12 > len(payload):
        raise ValueError("MODEL root section directory is out of bounds")
    rel, section_count, pointer_width = struct.unpack_from(">3I", payload, root_base)
    if rel != 12 or section_count != 11 or pointer_width != 4:
        raise ValueError("invalid root section directory")
    records = root_base + rel
    if records + section_count * pointer_width > len(payload):
        raise ValueError("MODEL root section pointers exceed payload")
    bases = [
        root_base + struct.unpack_from(">I", payload, records + i * 4)[0]
        for i in range(section_count)
    ]
    section0, section5 = bases[0], bases[5]
    if section5 < 0 or section5 + 12 > len(payload):
        raise ValueError("MODEL section-5 palette header is out of bounds")
    name_rel, name_count, name_width = struct.unpack_from(">3I", payload, section5)
    if (name_rel, name_width) != (12, 4) or not 1 <= name_count <= 256:
        raise ValueError("invalid MODEL section-5 palette table")
    name_records = section5 + name_rel
    if name_records + name_count * name_width > len(payload):
        raise ValueError("MODEL section-5 name pointers exceed payload")
    names = []
    for i in range(name_count):
        relative = struct.unpack_from(">I", payload, name_records + i * 4)[0]
        start = section5 + relative
        if relative < name_rel + name_count * name_width or start >= len(payload):
            raise ValueError(f"MODEL bone name pointer out of bounds: {i}")
        end = payload.find(b"\0", start)
        if end < 0:
            raise ValueError(f"unterminated MODEL bone name: {i}")
        name = payload[start:end].decode("ascii")
        if not name or name in names:
            raise ValueError("MODEL bone names are empty or duplicated")
        names.append(name)

    if section0 < 0 or section0 + 12 > len(payload):
        raise ValueError("MODEL section-0 matrix pointer table is out of bounds")
    matrix_rel, matrix_pointer_count, matrix_pointer_width = struct.unpack_from(">3I", payload, section0)
    if (matrix_rel, matrix_pointer_count, matrix_pointer_width) != (12, 5, 4):
        raise ValueError("invalid MODEL section-0 matrix pointer table")
    matrix_array_pointer = struct.unpack_from(">I", payload, section0 + 12)[0]
    matrix_array = section0 + matrix_array_pointer
    if matrix_array < 0 or matrix_array + 16 > len(payload):
        raise ValueError("MODEL matrix array header is out of bounds")
    matrix_header, matrix_count, matrix_width = struct.unpack_from(">3I", payload, matrix_array)
    if (matrix_header, matrix_count, matrix_width) != (16, len(names), 12):
        raise ValueError("MODEL matrix/name counts or record width disagree")
    matrix_records = matrix_array + matrix_header
    if matrix_records + matrix_count * matrix_width > len(payload):
        raise ValueError("MODEL matrix records exceed payload")

    inverse_binds = {}
    for i, name in enumerate(names):
        rel, entry_type, entry_count = struct.unpack_from(">3I", payload, matrix_records + i * 12)
        data_start = matrix_array + rel
        if entry_type != 7 or entry_count != 1 or rel < matrix_header + matrix_count * matrix_width:
            raise ValueError(f"invalid MODEL type-7 transform record for {name}")
        if data_start + 48 > len(payload):
            raise ValueError(f"MODEL 3x4 transform exceeds payload for {name}")
        values = struct.unpack_from(">12f", payload, data_start)
        if not all(math.isfinite(v) for v in values):
            raise ValueError(f"non-finite MODEL transform for {name}")
        inverse_binds[name] = mat4(values)
    return names, inverse_binds, bases[4]


def select_candidate_subgraph(candidate, inverse_binds):
    raw_nodes = candidate.get("nodes")
    if not isinstance(raw_nodes, list):
        raise ValueError("candidate hierarchy lacks node list")
    all_nodes = {node.get("name"): node for node in raw_nodes}
    if len(all_nodes) != len(raw_nodes) or None in all_nodes:
        raise ValueError("candidate hierarchy has duplicate or empty node names")
    required = set(inverse_binds)
    for bone in inverse_binds:
        if bone not in all_nodes:
            raise ValueError(f"candidate hierarchy has no parent node for MODEL bone {bone}")
        current = bone
        seen = set()
        while current is not None:
            if current in seen:
                raise ValueError(f"candidate hierarchy cycle while resolving {bone}")
            seen.add(current)
            node = all_nodes.get(current)
            if node is None:
                raise ValueError(f"candidate hierarchy lacks required parent {current}")
            parent = node.get("render_parent")
            if parent is not None:
                if parent not in all_nodes:
                    raise ValueError(f"candidate hierarchy has unresolved parent {parent}")
                required.add(parent)
            current = parent
    selected = [node for node in raw_nodes if node["name"] in required]
    return {**candidate, "nodes": selected}


def candidate_globals(candidate, inverse_binds, body_skl_records=None):
    candidate = select_candidate_subgraph(candidate, inverse_binds)
    nodes={n["name"]:n for n in candidate["nodes"]}
    body_skl_records = body_skl_records or {}
    globals_={}
    for name,node in nodes.items():
        body_record = body_skl_records.get(name)
        body_values = body_record.get("raw_float_payload_12") if body_record else None
        if isinstance(body_values, list) and len(body_values) == 12:
            # This is an independently pinned body.skl source transform, used
            # for named shared bones only. It is not assumed to be renderParent.
            globals_[name]=mat4(body_values)
        elif name in inverse_binds:
            # FACE-only bones remain candidate transforms until a separate source is found.
            globals_[name]=inverse_affine(inverse_binds[name])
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
            local=multiply(inverse_affine(globals_[parent]),globals_[name])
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

def audit_model(path,candidate,body_skl_records=None):
    raw=path.read_bytes()
    payload=decode_wesys(raw)
    names,inverse_binds,mesh_base=decode_face(payload)
    geometry=inspect_payload(payload,str(path))
    body_skl_records = body_skl_records or {}
    nodes,globals_,locals_=candidate_globals(candidate,inverse_binds,body_skl_records)
    skin_matrices={name:multiply(globals_[name],inverse_binds[name]) for name in names}
    max_skin_delta=max(max_matrix_delta(m,identity()) for m in skin_matrices.values())
    shared_body_bones = sorted(set(names) & set(body_skl_records))
    shared_body_skin_residuals = {
        name: max_matrix_delta(skin_matrices[name], identity())
        for name in shared_body_bones
    }
    max_vertex_drift=0.0
    body_skl_only_vertex_count=0
    body_skl_only_vertex_max_drift=0.0
    body_skl_only_vertex_squared_error=0.0
    body_skl_only_vertex_axis_count=0
    vertex_total=0
    mesh_rows=[]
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
        if entry_rel < 0 or group_base + entry_rel + group_size * 2 > len(payload):
            raise ValueError(f"mesh {mi} bone-group indices exceed payload")
        global_ids=struct.unpack_from(">"+("H"*group_size),payload,group_base+entry_rel)
        if any(global_id >= len(names) for global_id in global_ids):
            raise ValueError(f"mesh {mi} global bone-group index exceeds MODEL palette")
        group_names=[names[x] for x in global_ids]
        fields={f["datum_type"]:f for f in mesh["vertex_fields"]}
        pos_field=fields[2]; idx_field=fields[18]; weight_field=fields[17]
        if pos_field["format_id"]!=5 or idx_field["format_id"]!=8 or weight_field["format_id"]!=6 or weight_field["stride_bytes"]!=16:
            raise ValueError(f"mesh {mi} unsupported skin/position stream format")
        vcount=mesh["vertex_count"]
        positions=[struct.unpack_from(">3f",payload,pos_field["start"]+v*12) for v in range(vcount)]
        max_mesh_drift=0.0
        mesh_body_skl_only_vertex_count=0
        mesh_body_skl_only_vertex_max_drift=0.0
        weight_sums=[]
        slot_activity=[0,0,0,0]
        max_influences_per_vertex=0
        active_bones=set()
        for v,p in enumerate(positions):
            indices=struct.unpack_from(">4B",payload,idx_field["start"]+v*4)
            weights=struct.unpack_from(">4f",payload,weight_field["start"]+v*weight_field["stride_bytes"])
            if not all(math.isfinite(weight) and 0.0 <= weight <= 1.0 for weight in weights):
                raise ValueError(f"mesh {mi} vertex {v} has invalid/non-finite weight")
            weight_sum=sum(weights)
            weight_sums.append(weight_sum)
            if abs(weight_sum-1.0)>1e-4:
                raise ValueError(f"mesh {mi} vertex {v} weights do not sum to one")
            accum=[0.0,0.0,0.0]
            active_influences=0
            active_vertex_bones=set()
            for slot,(local_index,weight) in enumerate(zip(indices,weights)):
                if weight<=0:
                    continue
                active_influences+=1
                slot_activity[slot]+=1
                if local_index>=len(group_names):
                    raise ValueError(f"mesh {mi} vertex {v} local bone index out of range")
                bone=group_names[local_index]
                active_bones.add(bone)
                active_vertex_bones.add(bone)
                if bone not in skin_matrices:
                    raise ValueError(f"mesh {mi} influence bone {bone} has no FACE inverse bind")
                sm=skin_matrices[bone]
                transformed=[sum(sm[r][k]*p[k] for k in range(3))+sm[r][3] for r in range(3)]
                for k in range(3):
                    accum[k]+=weight*transformed[k]
            if active_influences < 1:
                raise ValueError(f"mesh {mi} vertex {v} has no positive-weight influence")
            max_influences_per_vertex=max(max_influences_per_vertex,active_influences)
            drift=max(abs(accum[k]-p[k]) for k in range(3))
            max_mesh_drift=max(max_mesh_drift,drift)
            if active_vertex_bones and active_vertex_bones.issubset(set(body_skl_records)):
                body_skl_only_vertex_count += 1
                mesh_body_skl_only_vertex_count += 1
                body_skl_only_vertex_max_drift = max(body_skl_only_vertex_max_drift, drift)
                mesh_body_skl_only_vertex_max_drift = max(mesh_body_skl_only_vertex_max_drift, drift)
                body_skl_only_vertex_squared_error += sum((accum[k] - p[k]) ** 2 for k in range(3))
                body_skl_only_vertex_axis_count += 3
        max_vertex_drift=max(max_vertex_drift,max_mesh_drift)
        vertex_total+=vcount
        mesh_rows.append({
            "mesh":mi,"vertices":vcount,"bone_group_size":group_size,
            "active_weight_bones":sorted(active_bones),
            "active_weight_bone_count":len(active_bones),
            "active_weight_slots_per_lane":slot_activity,
            "max_influences_per_vertex":max_influences_per_vertex,
            "weight_sum_min":min(weight_sums),"weight_sum_max":max(weight_sums),
            "max_bind_pose_vertex_drift":max_mesh_drift,
            "body_skl_only_influence_vertex_count":mesh_body_skl_only_vertex_count,
            "body_skl_only_influence_vertex_max_drift":mesh_body_skl_only_vertex_max_drift,
        })
    hierarchy_error=max(
        (max_matrix_delta(multiply(globals_[nodes[n]["render_parent"]],locals_[n]),globals_[n])
         for n in nodes if nodes[n].get("render_parent") is not None),
        default=0.0,
    )
    return {"source":str(path),
            "source_wrapper_bytes":len(raw),
            "source_wrapper_sha256":hashlib.sha256(raw).hexdigest(),
            "decoded_model_bytes":len(payload),
            "payload_sha256":geometry["payload_sha256"],
            "face_bones":len(names),"hierarchy_nodes":len(nodes),
            "body_skl_shared_model_bones":shared_body_bones,
            "body_skl_shared_model_bone_count":len(shared_body_bones),
            "body_skl_shared_skin_matrix_residuals":shared_body_skin_residuals,
            "body_skl_shared_skin_matrix_max_residual":max(shared_body_skin_residuals.values(), default=None),
            "body_skl_only_influence_vertex_count":body_skl_only_vertex_count,
            "body_skl_only_influence_vertex_max_drift":body_skl_only_vertex_max_drift,
            "body_skl_only_influence_vertex_rms_drift":(
                math.sqrt(body_skl_only_vertex_squared_error / body_skl_only_vertex_axis_count)
                if body_skl_only_vertex_axis_count else None
            ),
            "candidate_helper_nodes":[name for name in nodes if name not in inverse_binds],
            "candidate_hierarchy_source_scope":candidate.get("sources"),
            "hierarchy_parent_references_resolved":True,"hierarchy_acyclic":True,
            "max_hierarchy_global_composition_error":hierarchy_error,
            "max_skin_matrix_identity_error":max_skin_delta,
            "vertex_total":vertex_total,"max_bind_pose_vertex_drift":max_vertex_drift,
            "meshes":mesh_rows,
            "gates":{
                "original_model_matrix_palette_decoded":len(names)==len(inverse_binds),
                "actual_mesh_vertex_and_weight_streams_parsed":True,
                "all_vertex_weight_sums_within_1e_4":True,
                "all_positive_weight_local_indices_resolve":True,
                "candidate_hierarchy_acyclic_and_composable":hierarchy_error<=1e-4,
                "candidate_algebraic_rest_pose_identity":max_vertex_drift<=1e-4,
                "body_skl_raw_matrix_candidate_used_for_shared_bones":bool(shared_body_bones),
                "body_skl_only_influence_vertices_cross_file_candidate_evaluated":body_skl_only_vertex_count>0,
                "renderer_parent_equivalence_verified":False,
                "full_bind_transform_space_verified":False,
                "engine_basis_orientation_verified":False,
                "runtime_animation_deformation_verified":False,
                "production_skinning_approved":False,
            },
            "interpretation":"Actual 100117 source vertices, weights, palette indices and FACE matrices are evaluated. Same-name raw body.skl 3x4 records are supplied as independent cross-file transform candidates for shared names; their engine/global semantics are not assumed proven. FACE-only facial bones still use an inverse-MODEL candidate. The body.skl-only influence vertex subset is a partial numerical cross-file candidate check, not full renderer-parent, source-pose, animation or runtime parity proof."}

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("model_root",type=Path)
    ap.add_argument("--candidate",type=Path,required=True)
    ap.add_argument("--output",type=Path,required=True)
    ap.add_argument("--min-model-count",type=int,default=2)
    ap.add_argument("--body-skl-json",type=Path)
    a=ap.parse_args()
    if a.min_model_count < 1:
        raise SystemExit("--min-model-count must be at least 1")
    candidate=json.loads(a.candidate.read_text(encoding="utf-8"))
    body_skl_records={}
    body_skl_source_hashes={}
    if a.body_skl_json:
        body_doc=json.loads(a.body_skl_json.read_text(encoding="utf-8"))
        if (body_doc.get("source_sha256") != "114e3d397e5c381047888627c0ec1fa643059c2f172753c37ae09215933b3e6e"
                or body_doc.get("decoded_sha256") != "e9ed0332585e3f150ef7c3282bdb899d1227a89173de6888854374f7ab5cd81a"):
            raise SystemExit("body.skl audit JSON does not match the pinned source hashes")
        rows=body_doc.get("records")
        if not isinstance(rows,list) or len(rows) != 76:
            raise SystemExit("body.skl audit JSON must contain the pinned 76 records")
        body_skl_records={row["name"]:row for row in rows}
        body_skl_source_hashes={
            "source_sha256":body_doc["source_sha256"],
            "decoded_sha256":body_doc["decoded_sha256"],
            "bone_count":len(rows),
        }
        if len(body_skl_records)!=len(rows):
            raise SystemExit("body.skl audit JSON has duplicate names")
    paths=sorted(a.model_root.rglob("face_high_x360.model"))
    rows=[]; rejected=[]
    for path in paths:
        try: rows.append(audit_model(path,candidate,body_skl_records))
        except Exception as exc: rejected.append({"source":str(path),"reason":str(exc)})
    result={"tool":"dt-cpk-face-v19-hybrid-cpu-skinning-audit-v2",
            "strictly_audited_count":len(rows),"rejected_count":len(rejected),
            "body_skl_source":body_skl_source_hashes,
            "models":rows,"rejected":rejected,
            "gates":{
                "at_least_minimum_model_count_audited":len(rows)>=a.min_model_count,
                "actual_source_geometry_and_weights_parsed":bool(rows),
                "candidate_rest_pose_algebraic_probe_passed":bool(rows) and all(
                    model["gates"]["candidate_algebraic_rest_pose_identity"] for model in rows
                ),
                "body_skl_shared_reference_inputs_used":bool(rows) and all(
                    model["gates"]["body_skl_raw_matrix_candidate_used_for_shared_bones"] for model in rows
                ),
                "body_skl_only_influence_vertex_subset_evaluated":bool(rows) and any(
                    model["gates"]["body_skl_only_influence_vertices_cross_file_candidate_evaluated"] for model in rows
                ),
                "renderer_parent_equivalence_verified":False,
                "full_bind_transform_space_verified":False,
                "runtime_animation_deformation_verified":False,
                "production_skinning_approved":False,
            },
            "gate":"candidate_only_not_production_glb_approval"}
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps(result,indent=2),encoding="utf-8")
    reason_counts={}
    for item in rejected:
        reason=item["reason"]
        reason_counts[reason]=reason_counts.get(reason,0)+1
    print(json.dumps({"strictly_audited_count":len(rows),"rejected_count":len(rejected),
                      "max_bind_pose_vertex_drift":max((r["max_bind_pose_vertex_drift"] for r in rows),default=None),
                      "reason_counts":reason_counts,"rejection_samples":rejected[:3]+rejected[-4:],
                      "gate":result["gate"]},indent=2))
    return 0 if len(rows)>=a.min_model_count else 2

if __name__=="__main__":
    raise SystemExit(main())
