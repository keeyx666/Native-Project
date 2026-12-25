#!/usr/bin/env python3
"""Read-only crosscheck of the PES18 FACE v19 candidate against pinned PES2018 data."""
from __future__ import annotations
import argparse
import ast
import hashlib
import json
import math
import random
from pathlib import Path

from pes2018_face_model_body_skl_matrix_crosswalk import (
    parse_model, validate_body_skl_audit, inverse_orthonormal_affine,
    _matrix3x4, basis_metrics, build_crosswalk,
)

REFERENCE_COMMIT = "353ac378daf33de8247d02561b93004bd5a38fdd"
REFERENCE_BLOB = "56da7eebf98716f022848481ac44a4d9ab9c7bfa"


class AuditError(ValueError):
    pass


def parse_reference_source(path: Path) -> dict:
    """Read literal tables through AST; do not import or execute reference code."""
    source = path.read_text(encoding="utf-8")
    tree = ast.parse(source, filename=str(path))
    positions, render_parents = {}, {}
    bone_rows = face_rows = 0
    for node in ast.walk(tree):
        if not isinstance(node, ast.For) or not isinstance(node.target, ast.Tuple):
            continue
        target = tuple(item.id if isinstance(item, ast.Name) else "" for item in node.target.elts)
        try:
            rows = ast.literal_eval(node.iter)
        except Exception:
            continue
        if not isinstance(rows, list):
            continue
        if target == ("name", "position"):
            for row in rows:
                if len(row) == 2 and isinstance(row[0], str):
                    value = [float(v) for v in row[1]]
                    if len(value) == 3 and all(math.isfinite(v) for v in value):
                        positions[row[0]] = value
        elif target == ("name", "sklParent", "renderParent", "startPosition", "endPosition"):
            for row in rows:
                if len(row) == 5 and isinstance(row[0], str):
                    name, _, parent, _, _ = row
                    if name in render_parents and render_parents[name] != parent:
                        raise AuditError(f"conflicting reference render parents: {name}")
                    render_parents[name] = parent
                    bone_rows += 1
        elif target == ("name", "renderParent", "directionVector"):
            for row in rows:
                if len(row) == 3 and isinstance(row[0], str):
                    name, parent, _ = row
                    if name in render_parents and render_parents[name] != parent:
                        raise AuditError(f"conflicting FACE render parents: {name}")
                    render_parents[name] = parent
                    face_rows += 1
    if not positions or not render_parents:
        raise AuditError("pinned reference did not expose expected literal tables")
    return {
        "positions": positions, "render_parents": render_parents,
        "bone_rows": bone_rows, "face_rows": face_rows,
        "source_sha256": hashlib.sha256(source.encode("utf-8")).hexdigest(),
    }


def validate_candidate(candidate: dict, reference: dict, body_by_name: dict, body_by_index: dict) -> dict:
    nodes = candidate.get("nodes")
    if not isinstance(nodes, list) or candidate.get("face_bone_count") != 40 or len(nodes) != 45:
        raise AuditError("expected 40 FACE bones and 5 helper nodes")
    by_name = {str(row.get("name")): row for row in nodes}
    if len(by_name) != len(nodes):
        raise AuditError("duplicate candidate node names")
    mismatches, unresolved = [], []
    for row in nodes:
        name, parent, source = row["name"], row.get("render_parent"), row.get("render_parent_source")
        if parent is not None and parent not in by_name:
            unresolved.append(name)
        if source == "PES2018 PesSkeletonData.py":
            expected = reference["render_parents"].get(name, "__MISSING__")
            if expected == "__MISSING__" or expected != parent:
                mismatches.append({"bone":name,"candidate_parent":parent,"reference_parent":expected})
        elif source == "Body Global body.skl":
            body = body_by_name.get(name)
            if body is None:
                mismatches.append({"bone":name,"reason":"missing_body_record"})
            else:
                pi = int(body["parent_index"])
                expected = None if pi < 0 else body_by_index[pi]["name"]
                if expected != parent:
                    mismatches.append({"bone":name,"candidate_parent":parent,"body_skl_parent":expected})
        else:
            mismatches.append({"bone":name,"reason":"unknown_parent_provenance"})
    state = {}
    def visit(name):
        if state.get(name) == 1:
            raise AuditError(f"hierarchy cycle at {name}")
        if state.get(name) == 2:
            return
        state[name] = 1
        parent = by_name[name].get("render_parent")
        if parent is not None:
            if parent not in by_name:
                raise AuditError(f"unresolved parent {name}->{parent}")
            visit(parent)
        state[name] = 2
    for name in by_name:
        visit(name)
    eye_positions = []
    for name in ("skf_eye_l", "skf_eye_r"):
        node = by_name.get(name)
        if node is None or name not in reference["positions"]:
            raise AuditError(f"missing translation-only reference helper {name}")
        pos = [float(v) for v in node.get("reference_position", [])]
        if len(pos) != 3:
            raise AuditError(f"invalid candidate eye-helper position {name}")
        err = max(abs(pos[i] - reference["positions"][name][i]) for i in range(3))
        eye_positions.append({"name":name,"max_abs_position_error":err})
        if err > 1e-7:
            mismatches.append({"bone":name,"reason":"eye_helper_position_mismatch","error":err})
    return {
        "node_count":len(nodes), "face_bone_count":40, "helper_node_count":5,
        "parent_references_resolved":not unresolved, "acyclic":True,
        "reference_row_count":reference["bone_rows"] + reference["face_rows"],
        "unresolved_parent_nodes":unresolved, "render_parent_mismatch_count":len(mismatches),
        "render_parent_mismatches":mismatches,
        "translation_only_eye_helper_positions":eye_positions,
        "all_candidate_edges_match_pinned_references":not mismatches and not unresolved,
    }


def build_report(model_path: Path, body_path: Path, candidate_path: Path, reference_path: Path) -> dict:
    face = parse_model(model_path)
    body_audit = json.loads(body_path.read_text(encoding="utf-8"))
    body_by_name, body_by_index = validate_body_skl_audit(body_audit)
    reference = parse_reference_source(reference_path)
    candidate = json.loads(candidate_path.read_text(encoding="utf-8"))
    hierarchy = validate_candidate(candidate, reference, body_by_name, body_by_index)
    names = face["bone_names"]
    skf_names = [name for name in names if name.startswith("skf_")]
    if len(skf_names) != 31:
        raise AuditError(f"expected 31 FACE skf names, got {len(skf_names)}")
    missing = [name for name in skf_names if name not in reference["positions"]]
    if missing:
        raise AuditError(f"missing reference positions for {missing}")
    inverse_points, inverse_errors, direct_errors, per_bone = [], [], [], []
    for index, name in enumerate(names):
        matrix = _matrix3x4(face["bone_matrices_12f"][index])
        if not basis_metrics(matrix)["proper_orthonormal_basis"]:
            raise AuditError(f"non-orthonormal FACE matrix basis: {name}")
        if not name.startswith("skf_"):
            continue
        inverse = inverse_orthonormal_affine(matrix)
        inv_pos = [inverse[row][3] for row in range(3)]
        direct_pos = [matrix[row][3] for row in range(3)]
        ref_pos = reference["positions"][name]
        inv_error, direct_error = math.dist(inv_pos, ref_pos), math.dist(direct_pos, ref_pos)
        inverse_points.append(inv_pos)
        inverse_errors.append(inv_error)
        direct_errors.append(direct_error)
        per_bone.append({"bone":name,"inverse_translation_error":inv_error,"direct_fourth_column_error":direct_error})
    inv_rms = math.sqrt(sum(v*v for v in inverse_errors) / len(inverse_errors))
    direct_rms = math.sqrt(sum(v*v for v in direct_errors) / len(direct_errors))
    rng = random.Random(20261225)
    random_rms = []
    reference_points = [reference["positions"][name] for name in skf_names]
    for _ in range(1000):
        shuffled = reference_points[:]
        rng.shuffle(shuffled)
        random_rms.append(math.sqrt(sum(math.dist(a,b)**2 for a,b in zip(inverse_points,shuffled))/len(inverse_points)))
    body_crosswalk = build_crosswalk(model_path, body_path)
    summary = body_crosswalk["summary"]
    matrix_pairs = [row for row in body_crosswalk["matches"] if row.get("candidate_affine_3x4") is not None]
    reciprocal = sum(row["candidate_affine_3x4"]["passes_reciprocal_tolerance_1e_4"] for row in matrix_pairs)
    return {
        "format":"keeyx-pes18-face-v19-rig-reference-batch-v1",
        "sources":{
            "face_model":model_path.name,
            "face_model_bytes":face["model_size_bytes"],
            "face_model_sha256":face["model_sha256"],
            "body_skl_wrapper_sha256":body_audit["source_sha256"],
            "body_skl_decoded_sha256":body_audit["decoded_sha256"],
            "PES2018_reference_commit":REFERENCE_COMMIT,
            "PES2018_reference_blob":REFERENCE_BLOB,
            "PES2018_reference_text_sha256":reference["source_sha256"],
        },
        "face_model":{
            "version":face["model_version"],"root_sections":face["root_section_count"],
            "bone_names":face["bone_name_count"],"matrices":face["bone_matrix_count"],
            "all_40_bases_proper_orthonormal":all(row["proper_orthonormal_basis"] for row in face["face_basis_metrics"]),
            "mesh_group_sizes":[row["bone_group_size"] for row in face["mesh_bone_groups"]],
            "hierarchy_embedded_in_model":False,
        },
        "body_skl_crosswalk":{
            "body_records":len(body_by_name),
            "same_name_matches":summary["same_name_match_count"],
            "face_names_missing_from_body":summary["face_palette_names_missing_from_body_skl_count"],
            "matched_names":summary["matched_names"],
            "reciprocal_matrix_pairs_at_1e_4":reciprocal,
            "max_bidirectional_identity_error":summary["max_bidirectional_matrix_identity_error"],
        },
        "PES2018_render_hierarchy_candidate":hierarchy,
        "face_inverse_matrix_vs_reference_positions":{
            "matched_skf_joints":len(inverse_errors),
            "inverse_translation_rms":inv_rms,
            "inverse_translation_max":max(inverse_errors),
            "direct_fourth_column_rms":direct_rms,
            "random_permutation_trials":len(random_rms),
            "random_permutation_median_rms":sorted(random_rms)[len(random_rms)//2],
            "random_permutation_min_rms":min(random_rms),
            "random_permutations_as_good_or_better":sum(v<=inv_rms for v in random_rms),
            "per_bone":per_bone,
        },
        "evidence_gate":{
            "hierarchy":"PES2018 render-parent candidate independently matched to pinned source; not embedded in X360 MODEL",
            "matrix_semantics":"inverse-reference-transform correspondence supported; exact X360 runtime bind/inverse-bind and coordinate convention not proven",
            "animation_clip_decoded":False,
            "animation_tracks_mapped":False,
            "real_animation_deformation_validated":False,
            "production_asset_approved":False,
        },
    }


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--model",type=Path,required=True)
    ap.add_argument("--body-skl",type=Path,required=True)
    ap.add_argument("--candidate",type=Path,required=True)
    ap.add_argument("--reference",type=Path,required=True)
    ap.add_argument("--output",type=Path,required=True)
    args = ap.parse_args()
    report = build_report(args.model,args.body_skl,args.candidate,args.reference)
    args.output.parent.mkdir(parents=True,exist_ok=True)
    args.output.write_text(json.dumps(report,indent=2,ensure_ascii=False)+"\n",encoding="utf-8")
    print(json.dumps({k:v for k,v in report.items() if k not in ("face_inverse_matrix_vs_reference_positions",)},indent=2,ensure_ascii=False))


if __name__ == "__main__":
    main()
