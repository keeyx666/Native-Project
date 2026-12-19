#!/usr/bin/env python3
"""Join decoded SKL hierarchy and MODEL bone-group names without guessing transforms."""
from __future__ import annotations
import argparse, json
from pathlib import Path

def load(path):
    return json.loads(Path(path).read_text(encoding="utf-8"))

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("body_skeleton",type=Path)
    ap.add_argument("model_report",type=Path)
    ap.add_argument("rig_candidates",type=Path)
    ap.add_argument("--output",type=Path,required=True)
    a=ap.parse_args()
    skl=load(a.body_skeleton); models=load(a.model_report); rig=load(a.rig_candidates)
    body_records=skl.get("records",[])
    body_by_name={r["name"]:r for r in body_records}
    face_row=next((r for r in rig.get("results",[]) if r.get("file")=="facebonepoint.bin"),{})
    face_names=set(face_row.get("bone_like_names",[]))
    rows=[]
    for model in models.get("models",[]):
        model_names=set(model.get("bone_names",[]))
        body_overlap=sorted(model_names & set(body_by_name))
        face_overlap=sorted(model_names & face_names)
        mesh_rows=[]
        for mesh in model.get("meshes",[]):
            names=mesh.get("bone_group_names",[])
            mesh_rows.append({
                "geometry_index":mesh.get("geometry_index"),
                "local_group_size":mesh.get("bone_group_size"),
                "local_group_names":names,
                "body_skl_name_matches":sum(n in body_by_name for n in names),
                "facebonepoint_name_matches":sum(n in face_names for n in names),
                "unmatched_names":[n for n in names if n not in body_by_name and n not in face_names]
            })
        rows.append({
            "model":model.get("file"),
            "model_bone_name_count":len(model_names),
            "body_skl_exact_name_overlap":len(body_overlap),
            "body_skl_missing_names":sorted(model_names-set(body_by_name)),
            "facebonepoint_exact_name_overlap":len(face_overlap),
            "facebonepoint_missing_names":sorted(model_names-set(face_names)),
            "mesh_groups":mesh_rows
        })
    report={
        "tool":"KeeyX SKL-MODEL-FACE rig correspondence audit",
        "inputs":{"body_skeleton":str(a.body_skeleton),"model_report":str(a.model_report),"rig_candidates":str(a.rig_candidates)},
        "body_skl_bone_count":len(body_records),
        "body_skl_parent_edges":[{"name":r["name"],"index":r["index"],"parent_index":r["parent_index"],
            "parent_name":body_records[r["parent_index"]]["name"] if r["parent_index"]>=0 else None} for r in body_records],
        "facebonepoint_name_count":len(face_names),
        "models":rows,
        "gates":{
            "body_model_exact_name_correspondence_observed":all(not r["body_skl_missing_names"] for r in rows if not r["model"].startswith("facial")),
            "facial_model_facebonepoint_name_correspondence_observed":next((r["facebonepoint_exact_name_overlap"]>0 for r in rows if r["model"]=="facial.model"),False),
            "facebonepoint_record_semantics_verified":False,
            "model_matrix_semantics_verified":False,
            "skl_transform_space_equivalence_verified":False,
            "inverse_bind_matrices_verified":False,
            "glb_skin_export_approved":False
        },
        "limits":"Exact name and group correspondence only. Does not equate MODEL matrices with SKL transforms, infer facebonepoint hierarchy, or generate inverse-bind matrices."
    }
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps(report,indent=2)+"\n",encoding="utf-8")
    print(json.dumps({"body_skl_bones":len(body_records),"facebonepoint_names":len(face_names),
        "models":len(rows),"output":str(a.output),"gates":report["gates"]},indent=2))
if __name__=="__main__": main()
