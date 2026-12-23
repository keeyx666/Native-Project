#!/usr/bin/env python3
"""Rank decoded MODEL candidates for torso relevance using explicit rig/mesh evidence."""
from __future__ import annotations
import argparse,json
from pathlib import Path

CHAIN=("sk_belly","sk_chest","sk_neck","sk_head")
TORSO_BONES=("sk_belly","sk_chest","sk_spine","sk_pelvis","sk_waist","sk_abdomen","sk_upperbody","sk_lowerbody")

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("structural_report",type=Path)
    ap.add_argument("--output",type=Path,required=True)
    a=ap.parse_args()
    report=json.loads(a.structural_report.read_text(encoding="utf-8"))
    rows=[]
    for model in report.get("models",[]):
        # Reports from the focused body probe may include bone_names, while the
        # broad nested MODEL probe exposes names through mesh bone groups and
        # active per-vertex weight histograms. Merge all three evidence sources.
        names=set(model.get("bone_names",[]))
        groups=[set(x.get("bone_group_names",[])) for x in model.get("meshes",[])]
        for group in groups:
            names.update(group)
        weighted_names=set()
        for geom in model.get("geometries",[]):
            for hist in geom.get("active_bone_index_histograms",[]):
                for key,count in hist.get("active_local_to_global_bone_counts",{}).items():
                    if count>0:
                        parts=key.split(":",2)
                        if len(parts)==3: weighted_names.add(parts[2])
        names.update(weighted_names)
        chain_present=[n for n in CHAIN if n in names]
        torso_present=[n for n in TORSO_BONES if n in names]
        weighted_torso=sorted(weighted_names & set(TORSO_BONES))
        mesh_torso_groups=[i for i,g in enumerate(groups) if g & set(TORSO_BONES)]
        rows.append({
            "file":model.get("file"),
            "model_version":model.get("model_version"),
            "structurally_validated":bool(model.get("validated")),
            "geometry_count":model.get("geometry_count",0),
            "mesh_count":model.get("mesh_count",0),
            "bone_count":model.get("bone_name_count",len(names)),
            "bone_names_evidence_count":len(names),
            "shared_face_body_chain_present":chain_present,
            "torso_related_bones_present":torso_present,
            "torso_bones_with_active_vertex_weights":weighted_torso,
            "meshes_with_torso_bone_groups":mesh_torso_groups,
            "score":len(torso_present)*3+len(weighted_torso)*5+len(mesh_torso_groups)*4+len(chain_present),
            "classification":"torso_candidate_requires_visual_and_bind_validation" if model.get("validated") and (weighted_torso or mesh_torso_groups) else "not_proven_torso"
        })
    rows.sort(key=lambda x:(-x["score"],x["file"] or ""))
    result={
        "candidate_count":len(rows),
        "torso_candidates":sum(x["classification"]=="torso_candidate_requires_visual_and_bind_validation" for x in rows),
        "models":rows,
        "shared_attachment_chain":list(CHAIN),
        "limitations":"Heuristic evidence ranking only. Bone names and active weights do not prove anatomical torso geometry, transform-space equivalence, inverse-bind correctness, seam fit, or production readiness."
    }
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps(result,indent=2)+"\n",encoding="utf-8")
    print(json.dumps({"candidate_count":len(rows),"torso_candidates":result["torso_candidates"]}))
if __name__=="__main__":main()
