#!/usr/bin/env python3
"""Build a source-backed, diagnostic FACE hierarchy candidate for PES18 100117.

The candidate uses the audited FRIG unit-parent table, aliases FRIG skf_head to
the existing BODY sk_head anchor, and converts each FACE joint's global rest
matrix into a local matrix without changing its world-space rest pose. Hair
joints are shared only when their source global matrices match the candidate
BODY/FACE node within tolerance. No production/runtime hierarchy is asserted.
"""
from __future__ import annotations

import argparse
import csv
import hashlib
import json
import math
import struct
from pathlib import Path
from typing import Any

from tools.pes_model.pes18_merge_player100117_body_face_hair_glb import read_glb, write_glb


class CandidateError(ValueError):
    pass


IDENTITY = [
    [1.0, 0.0, 0.0, 0.0],
    [0.0, 1.0, 0.0, 0.0],
    [0.0, 0.0, 1.0, 0.0],
    [0.0, 0.0, 0.0, 1.0],
]
HEAD_ALIAS = {"skf_head": "sk_head"}
HAIR_PREFIX = "PES18_HAIR_"
FACE_SKIN_NAME = "FACE_DIAGNOSTIC_SKIN"
HAIR_SKIN_NAME = "HAIR_DIAGNOSTIC_SKIN"
WORLD_TOLERANCE = 5e-5
HAIR_REUSE_TOLERANCE = 1e-4


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def mat_mul(a: list[list[float]], b: list[list[float]]) -> list[list[float]]:
    return [[sum(a[r][k] * b[k][c] for k in range(4)) for c in range(4)] for r in range(4)]


def mat_inverse(m: list[list[float]]) -> list[list[float]]:
    work = [list(map(float, row)) + [1.0 if r == c else 0.0 for c in range(4)] for r, row in enumerate(m)]
    for col in range(4):
        pivot = max(range(col, 4), key=lambda row: abs(work[row][col]))
        if abs(work[pivot][col]) < 1e-12:
            raise CandidateError("singular parent world matrix")
        work[col], work[pivot] = work[pivot], work[col]
        scale = work[col][col]
        work[col] = [value / scale for value in work[col]]
        for row in range(4):
            if row == col:
                continue
            factor = work[row][col]
            work[row] = [work[row][i] - factor * work[col][i] for i in range(8)]
    return [row[4:] for row in work]


def gltf_matrix_to_rows(values: list[float]) -> list[list[float]]:
    if len(values) != 16 or not all(math.isfinite(float(value)) for value in values):
        raise CandidateError("invalid/non-finite glTF node matrix")
    return [[float(values[c * 4 + r]) for c in range(4)] for r in range(4)]


def rows_to_gltf_matrix(matrix: list[list[float]]) -> list[float]:
    return [float(matrix[r][c]) for c in range(4) for r in range(4)]


def node_local_matrix(node: dict[str, Any]) -> list[list[float]]:
    if "matrix" in node:
        return gltf_matrix_to_rows(node["matrix"])
    translation = node.get("translation", [0.0, 0.0, 0.0])
    scale = node.get("scale", [1.0, 1.0, 1.0])
    rotation = node.get("rotation", [0.0, 0.0, 0.0, 1.0])
    if len(translation) != 3 or len(scale) != 3 or len(rotation) != 4:
        raise CandidateError("unsupported glTF TRS node")
    x, y, z, w = map(float, rotation)
    sx, sy, sz = map(float, scale)
    tx, ty, tz = map(float, translation)
    return [
        [(1 - 2*(y*y + z*z))*sx, (2*(x*y - z*w))*sy, (2*(x*z + y*w))*sz, tx],
        [(2*(x*y + z*w))*sx, (1 - 2*(x*x + z*z))*sy, (2*(y*z - x*w))*sz, ty],
        [(2*(x*z - y*w))*sx, (2*(y*z + x*w))*sy, (1 - 2*(x*x + y*y))*sz, tz],
        [0.0, 0.0, 0.0, 1.0],
    ]


def node_graph(document: dict[str, Any]) -> tuple[dict[int, int], list[int]]:
    nodes = document.get("nodes", [])
    parents: dict[int, int] = {}
    for parent_index, node in enumerate(nodes):
        for child_index in node.get("children", []):
            if not isinstance(child_index, int) or child_index < 0 or child_index >= len(nodes):
                raise CandidateError(f"node {parent_index} has an out-of-range child")
            if child_index in parents:
                raise CandidateError(f"node {child_index} has more than one parent")
            parents[child_index] = parent_index
    scenes = document.get("scenes", [])
    scene_index = int(document.get("scene", 0))
    if scene_index < 0 or scene_index >= len(scenes):
        raise CandidateError("invalid active glTF scene")
    roots = list(scenes[scene_index].get("nodes", []))
    if any(root in parents for root in roots):
        raise CandidateError("scene root is already parented")
    return parents, roots


def world_matrices(document: dict[str, Any]) -> dict[int, list[list[float]]]:
    parents, roots = node_graph(document)
    nodes = document["nodes"]
    memo: dict[int, list[list[float]]] = {}
    active: set[int] = set()

    def resolve(index: int) -> list[list[float]]:
        if index in memo:
            return memo[index]
        if index in active:
            raise CandidateError("cycle in glTF node graph")
        active.add(index)
        local = node_local_matrix(nodes[index])
        parent = parents.get(index)
        value = local if parent is None else mat_mul(resolve(parent), local)
        active.remove(index)
        memo[index] = value
        return value

    for root in roots:
        resolve(root)
    for index in range(len(nodes)):
        resolve(index)
    return memo


def max_matrix_difference(a: list[list[float]], b: list[list[float]]) -> float:
    return max(abs(a[r][c] - b[r][c]) for r in range(4) for c in range(4))


def unique_node_names(document: dict[str, Any]) -> dict[str, int]:
    result: dict[str, int] = {}
    duplicates: set[str] = set()
    for index, node in enumerate(document.get("nodes", [])):
        name = node.get("name")
        if not name:
            continue
        if name in result:
            duplicates.add(name)
        else:
            result[name] = index
    if duplicates:
        raise CandidateError(f"duplicate node names make bone resolution ambiguous: {sorted(duplicates)}")
    return result


def find_skin(document: dict[str, Any], name: str) -> dict[str, Any]:
    matches = [skin for skin in document.get("skins", []) if skin.get("name") == name]
    if len(matches) != 1:
        raise CandidateError(f"expected one {name}, found {len(matches)}")
    return matches[0]


def parse_frig_rows(path: Path) -> tuple[list[dict[str, Any]], dict[int, dict[str, Any]]]:
    rows: list[dict[str, Any]] = []
    with path.open("r", encoding="utf-8-sig", newline="") as stream:
        for raw in csv.DictReader(stream):
            unit = int(raw["unit_index"])
            names = [value for value in raw.get("ask_bone_names", "").split(";") if value]
            parent_value = raw.get("parent_unit_index", "").strip()
            parent_unit = int(parent_value) if parent_value else None
            parent_name = raw.get("parent_ask_bone_name", "").strip() or None
            rows.append({
                "unit_index": unit,
                "bone_names": names,
                "parent_unit_index": parent_unit,
                "parent_ask_bone_name": parent_name,
                "bone_count": int(raw.get("bone_count") or len(names)),
            })
    rows.sort(key=lambda item: item["unit_index"])
    by_unit = {row["unit_index"]: row for row in rows}
    if len(by_unit) != len(rows) or not rows:
        raise CandidateError("FRIG unit indices are empty or duplicated")
    for row in rows:
        parent = row["parent_unit_index"]
        if parent is None:
            continue
        if parent not in by_unit:
            raise CandidateError(f"unit {row['unit_index']} references missing parent unit {parent}")
        parent_row = by_unit[parent]
        if row["parent_ask_bone_name"]:
            parent_names = parent_row["bone_names"]
            if row["parent_ask_bone_name"] not in parent_names:
                raise CandidateError(
                    f"unit {row['unit_index']} parent name disagrees with parent unit {parent}"
                )
    return rows, by_unit


def remove_child(document: dict[str, Any], parent_index: int, child_index: int) -> None:
    children = document["nodes"][parent_index].get("children", [])
    if child_index not in children:
        raise CandidateError(f"node {child_index} is not a child of expected parent {parent_index}")
    children.remove(child_index)


def add_child(document: dict[str, Any], parent_index: int, child_index: int) -> None:
    children = document["nodes"][parent_index].setdefault("children", [])
    if child_index in children:
        raise CandidateError(f"node {child_index} is already a child of {parent_index}")
    children.append(child_index)


def set_local_matrix(node: dict[str, Any], matrix: list[list[float]]) -> None:
    node.pop("translation", None)
    node.pop("rotation", None)
    node.pop("scale", None)
    node["matrix"] = rows_to_gltf_matrix(matrix)


def build_candidate(input_glb: Path, frig_csv: Path, output_glb: Path, output_report: Path) -> dict[str, Any]:
    document, binary = read_glb(input_glb)
    if len(document.get("skins", [])) != 3:
        raise CandidateError("merged source must preserve BODY, FACE and HAIR skins")
    parents_before, roots = node_graph(document)
    if len(roots) != 1:
        raise CandidateError("merged source must have exactly one scene root")
    root_index = roots[0]
    names = unique_node_names(document)
    face_skin = find_skin(document, FACE_SKIN_NAME)
    hair_skin = find_skin(document, HAIR_SKIN_NAME)
    face_joint_ids = list(face_skin.get("joints", []))
    hair_joint_ids = list(hair_skin.get("joints", []))
    if not face_joint_ids or not hair_joint_ids:
        raise CandidateError("FACE or HAIR palette is empty")
    face_name_to_index = {document["nodes"][index].get("name"): index for index in face_joint_ids}
    if len(face_name_to_index) != len(face_joint_ids):
        raise CandidateError("FACE palette has duplicate or unnamed joints")
    world_before = world_matrices(document)
    frig_rows, frig_by_unit = parse_frig_rows(frig_csv)

    moved_edges: list[dict[str, Any]] = []
    unresolved: list[dict[str, Any]] = []
    moved_node_ids: set[int] = set()
    for row in frig_rows:
        if row["bone_count"] <= 0 or row["unit_index"] == 0:
            continue
        for bone_name in row["bone_names"]:
            if bone_name in HEAD_ALIAS:
                # FRIG's head root is an alias to the existing BODY head joint.
                if HEAD_ALIAS[bone_name] not in names:
                    unresolved.append({"bone": bone_name, "reason": "head_alias_target_missing"})
                continue
            child_index = face_name_to_index.get(bone_name)
            if child_index is None:
                unresolved.append({"bone": bone_name, "reason": "bone_not_in_player100117_face_palette"})
                continue
            parent_name = row["parent_ask_bone_name"]
            if not parent_name:
                unresolved.append({"bone": bone_name, "reason": "parent_unit_has_no_named_ask_bone"})
                continue
            parent_model_name = HEAD_ALIAS.get(parent_name, parent_name)
            parent_index = names.get(parent_model_name)
            if parent_index is None:
                unresolved.append({"bone": bone_name, "parent": parent_model_name, "reason": "parent_node_missing"})
                continue
            if child_index == parent_index:
                raise CandidateError(f"bone {bone_name} resolves to itself as parent")
            old_parent = parents_before.get(child_index)
            if old_parent is None:
                raise CandidateError(f"FACE joint {bone_name} has no original parent")
            desired_world = world_before[child_index]
            parent_world = world_before[parent_index]
            local = mat_mul(mat_inverse(parent_world), desired_world)
            remove_child(document, old_parent, child_index)
            add_child(document, parent_index, child_index)
            set_local_matrix(document["nodes"][child_index], local)
            moved_node_ids.add(child_index)
            moved_edges.append({
                "unit_index": row["unit_index"],
                "bone": bone_name,
                "parent_unit_index": row["parent_unit_index"],
                "parent_bone": parent_name,
                "resolved_parent_node": parent_model_name,
            })

    # Recalculate after the candidate hierarchy is assembled. Reparenting must
    # not move any FACE joint away from its source global rest-pose transform.
    world_after_face = world_matrices(document)
    max_world_error = max(
        (max_matrix_difference(world_before[index], world_after_face[index]) for index in moved_node_ids),
        default=0.0,
    )
    if max_world_error > WORLD_TOLERANCE:
        raise CandidateError(f"FACE world-rest transform changed by {max_world_error:.9g}")

    # Reuse a BODY/FACE node for a HAIR joint only when the source world matrix
    # matches. Keep an independent joint when evidence does not support reuse.
    hair_reuse: list[dict[str, Any]] = []
    hair_removed: list[int] = []
    parent_after_face, _ = node_graph(document)
    for hair_joint_id in hair_joint_ids:
        hair_node = document["nodes"][hair_joint_id]
        hair_node_name = hair_node.get("name", "")
        if not hair_node_name.startswith(HAIR_PREFIX):
            raise CandidateError(f"unexpected HAIR joint name {hair_node_name!r}")
        source_name = hair_node_name[len(HAIR_PREFIX):]
        target_index = names.get(source_name)
        if target_index is None or target_index == hair_joint_id:
            hair_reuse.append({"bone": source_name, "reused": False, "reason": "matching_BODY_FACE_node_missing"})
            continue
        source_world = world_after_face[hair_joint_id]
        target_world = world_after_face[target_index]
        difference = max_matrix_difference(source_world, target_world)
        reused = difference <= HAIR_REUSE_TOLERANCE
        hair_reuse.append({
            "bone": source_name,
            "reused": reused,
            "target_node": source_name if reused else None,
            "max_world_matrix_difference": difference,
            "reason": "global_bind_matrix_match" if reused else "global_bind_matrix_mismatch",
        })
        if reused:
            parent = parent_after_face.get(hair_joint_id)
            if parent is not None:
                remove_child(document, parent, hair_joint_id)
            hair_removed.append(hair_joint_id)
            hair_joint_ids[hair_joint_ids.index(hair_joint_id)] = target_index
    hair_skin["joints"] = hair_joint_ids

    world_final = world_matrices(document)
    final_world_error = max(
        (max_matrix_difference(world_before[index], world_final[index]) for index in moved_node_ids),
        default=0.0,
    )
    if final_world_error > WORLD_TOLERANCE:
        raise CandidateError(f"final FACE world-rest transform changed by {final_world_error:.9g}")

    # Preserve the original root and static/unresolved diagnostic nodes. The
    # disconnected duplicate HAIR joints are retained in the node table only
    # when they are no longer referenced by the HAIR skin.
    root = document["nodes"][root_index]
    root.setdefault("extras", {})["face_hierarchy_candidate"] = "FRIG parentUnit table; diagnostic only"
    root["extras"]["face_hierarchy_production_approved"] = False

    write_glb(document, binary, output_glb)
    check_doc, _ = read_glb(output_glb)
    glb = output_glb.read_bytes()
    report = {
        "format": "keeyx-pes18-player100117-frig-parent-candidate-v1",
        "status": "DIAGNOSTIC_FRIG_PARENT_CANDIDATE_EXPORTED",
        "source_merged_glb": input_glb.name,
        "source_merged_glb_sha256": sha256_file(input_glb),
        "frig_units_csv": frig_csv.name,
        "frig_units_csv_sha256": sha256_file(frig_csv),
        "output": output_glb.name,
        "glb": {
            "valid": True,
            "bytes": len(glb),
            "sha256": hashlib.sha256(glb).hexdigest(),
            "nodes": len(check_doc.get("nodes", [])),
            "meshes": len(check_doc.get("meshes", [])),
            "skins": len(check_doc.get("skins", [])),
            "skin_joint_counts": [len(skin.get("joints", [])) for skin in check_doc.get("skins", [])],
        },
        "face_hierarchy": {
            "fr ig_unit_count": len(frig_rows),
            "mapped_edge_count": len(moved_edges),
            "edges": moved_edges,
            "unresolved_bones": unresolved,
            "max_world_rest_matrix_error": max_world_error,
            "final_max_world_rest_matrix_error": final_world_error,
            "tolerance": WORLD_TOLERANCE,
        },
        "hair_joint_reuse": {
            "matched_count": sum(1 for row in hair_reuse if row["reused"]),
            "total": len(hair_reuse),
            "removed_duplicate_nodes_from_scene": len(hair_removed),
            "joints": hair_reuse,
            "reuse_tolerance": HAIR_REUSE_TOLERANCE,
        },
        "production_gates": {
            "frig_parent_table_mapped_to_100117_palette": not unresolved,
            "renderer_parent_equivalence_verified": False,
            "face_runtime_skinning_verified": False,
            "hair_runtime_attachment_verified": False,
            "gani_deformation_verified": False,
            "original_shader_parity_verified": False,
            "player_identity_body_verified": False,
            "production_player_assignment_approved": False,
        },
        "limitations": [
            "FRIG parentUnit edges are source-backed animation-rig evidence, not proof that retail renderer parents use identical semantics.",
            "The candidate preserves each moved FACE joint's original global rest matrix; this does not validate the transform-space or runtime skinning convention.",
            "skf_head is aliased to the BODY sk_head anchor; unmapped helpers remain diagnostic roots and are not guessed.",
            "HAIR joints are shared only when source global bind matrices match within the explicit tolerance; this does not prove live head attachment.",
            "GANI quaternion/vector decoding, timing, interpolation and animation-driven deformation remain fail-closed.",
            "The BODY mesh remains the generic common playersuit source, not independently identity-certified for player 100117.",
            "Materials, boots assembly, Filament rendering and production player assignment remain unapproved.",
        ],
    }
    report["face_hierarchy"]["frig_unit_count"] = len(frig_rows)
    report["face_hierarchy"].pop("fr ig_unit_count", None)
    output_report.parent.mkdir(parents=True, exist_ok=True)
    output_report.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return report


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--input-glb", type=Path, required=True)
    parser.add_argument("--frig-units-csv", type=Path, required=True)
    parser.add_argument("--output-glb", type=Path, required=True)
    parser.add_argument("--output-report", type=Path, required=True)
    args = parser.parse_args()
    report = build_candidate(args.input_glb, args.frig_units_csv, args.output_glb, args.output_report)
    print(json.dumps({
        "status": report["status"],
        "glb": report["glb"],
        "face_hierarchy": {
            "mapped_edge_count": report["face_hierarchy"]["mapped_edge_count"],
            "max_world_rest_matrix_error": report["face_hierarchy"]["max_world_rest_matrix_error"],
            "unresolved_bones": report["face_hierarchy"]["unresolved_bones"],
        },
        "hair_joint_reuse": report["hair_joint_reuse"],
        "production_gates": report["production_gates"],
    }, indent=2))


if __name__ == "__main__":
    main()
