#!/usr/bin/env python3
"""Audit a PES18 boots-to-BODY rest-frame retarget candidate without approving runtime animation.

This audit uses the pinned boots MODEL palette, body.skl parent records and the
hash-pinned BODY diagnostic GLB. It tests per-side bind corrections and whether
the source skin weights keep each vertex on one side. It does not rewrite a GLB,
retarget GANI, or approve production rendering.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import struct
from pathlib import Path
from typing import Any

try:
    from .pes2018_model_structarray_probe import inspect as inspect_model
    from .pes2018_wesys_skl_parser import parse as parse_skeleton
    from .pes18_boots_skinned_glb_export import (
        BootsSkinExportError,
        _matrix4_multiply,
        _node_local_matrix,
    )
    from .pes18_playersuit_skin_glb_export import (
        mat4_inverse_affine,
        matrix4_from_3x4,
        transform_point,
    )
except ImportError:
    from pes2018_model_structarray_probe import inspect as inspect_model
    from pes2018_wesys_skl_parser import parse as parse_skeleton
    from pes18_boots_skinned_glb_export import (
        BootsSkinExportError,
        _matrix4_multiply,
        _node_local_matrix,
    )
    from pes18_playersuit_skin_glb_export import (
        mat4_inverse_affine,
        matrix4_from_3x4,
        transform_point,
    )

EXPECTED_BOOT_MODEL_SHA256 = "5684f99271ec86e25464790e1de8f016ea7b04e23b729a666bf027761e059278"
EXPECTED_BODY_SKL_DECODED_SHA256 = "e9ed0332585e3f150ef7c3282bdb899d1227a89173de6888854374f7ab5cd81a"
EXPECTED_BODY_GLB_SHA256 = "d07c7a9826de160c3c6ac2cf958c746d9ec3f19c3c6fb562f56d401af5fa7ced"
EXPECTED_BOOT_BYTES = 86_688
EXPECTED_BODY_GLB_BYTES = 791_352
DEFAULT_TOLERANCE = 5e-5
# This is only a rest-bind alias candidate. The original body.skl does not
# make dsk_foot_r a child/alias of sk_foot_r, so animation equivalence remains open.
REST_BIND_ALIAS_CANDIDATES = {"dsk_foot_r": "sk_foot_r"}


class RetargetAuditError(ValueError):
    """A bounded source or body-GLB retarget audit failed."""


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def matrix_max_difference(a: list[list[float]], b: list[list[float]]) -> float:
    return max(abs(float(a[r][c]) - float(b[r][c])) for r in range(4) for c in range(4))


def matrix_spread(rows: list[tuple[str, list[list[float]]]]) -> float:
    if len(rows) < 2:
        return 0.0
    reference = rows[0][1]
    return max(matrix_max_difference(reference, matrix) for _, matrix in rows[1:])


def load_body_glb_graph(path: Path) -> dict[str, Any]:
    raw = path.read_bytes()
    if len(raw) < 28:
        raise RetargetAuditError("BODY GLB is shorter than its header")
    magic, version, declared_length = struct.unpack_from("<4sII", raw, 0)
    if magic != b"glTF" or version != 2 or declared_length != len(raw):
        raise RetargetAuditError("BODY GLB header/version/length mismatch")
    json_length, json_type = struct.unpack_from("<I4s", raw, 12)
    if json_type != b"JSON" or 20 + json_length > len(raw):
        raise RetargetAuditError("BODY GLB JSON chunk is invalid")
    try:
        document = json.loads(raw[20:20 + json_length].decode("utf-8"))
    except (UnicodeDecodeError, json.JSONDecodeError) as exc:
        raise RetargetAuditError(f"BODY GLB JSON is invalid: {exc}") from exc
    nodes = document.get("nodes")
    if not isinstance(nodes, list) or not nodes:
        raise RetargetAuditError("BODY GLB contains no nodes")

    parents: dict[int, int] = {}
    for parent_index, node in enumerate(nodes):
        for child in node.get("children", []):
            if not isinstance(child, int) or not 0 <= child < len(nodes) or child in parents:
                raise RetargetAuditError("BODY GLB has an invalid or multiply-parented node")
            parents[child] = parent_index

    memo: dict[int, list[list[float]]] = {}
    visiting: set[int] = set()

    def resolve_world(index: int) -> list[list[float]]:
        if index in memo:
            return memo[index]
        if index in visiting:
            raise RetargetAuditError("cycle in BODY GLB node graph")
        visiting.add(index)
        local = _node_local_matrix(nodes[index])
        parent = parents.get(index)
        result = local if parent is None else _matrix4_multiply(resolve_world(parent), local)
        visiting.remove(index)
        memo[index] = result
        return result

    world = {index: resolve_world(index) for index in range(len(nodes))}
    by_name: dict[str, int] = {}
    duplicates: list[str] = []
    for index, node in enumerate(nodes):
        name = node.get("name")
        if not isinstance(name, str) or not name:
            continue
        if name in by_name:
            duplicates.append(name)
        else:
            by_name[name] = index
    if duplicates:
        raise RetargetAuditError(f"BODY GLB node names are ambiguous: {sorted(set(duplicates))}")
    return {
        "document": document,
        "nodes": nodes,
        "parents": parents,
        "world": world,
        "by_name": by_name,
        "sha256": hashlib.sha256(raw).hexdigest(),
        "bytes": len(raw),
    }


def node_ancestor_names(
    node_index: int,
    nodes: list[dict[str, Any]],
    parents: dict[int, int],
) -> list[str]:
    result: list[str] = []
    seen: set[int] = set()
    current = parents.get(node_index)
    while current is not None:
        if current in seen:
            raise RetargetAuditError("cycle while resolving BODY GLB node ancestors")
        seen.add(current)
        name = nodes[current].get("name")
        if isinstance(name, str) and name:
            result.append(name)
        current = parents.get(current)
    return result


def skeleton_ancestor_names(name: str, skeleton_by_name: dict[str, dict[str, Any]],
                            skeleton_records: list[dict[str, Any]]) -> list[str]:
    if name not in skeleton_by_name:
        return []
    result: list[str] = []
    parent = int(skeleton_by_name[name]["parent_index"])
    seen: set[int] = set()
    while parent >= 0:
        if parent in seen:
            raise RetargetAuditError(f"cycle in source SKL parent chain for {name}")
        seen.add(parent)
        parent_name = str(skeleton_records[parent]["name"])
        result.append(parent_name)
        parent = int(skeleton_records[parent]["parent_index"])
    return result


def audit_weight_side_partition(model: dict[str, Any]) -> dict[str, Any]:
    bone_names = model.get("bone_names")
    geometries = model.get("geometries")
    meshes = model.get("meshes")
    if not isinstance(bone_names, list) or not isinstance(geometries, list) or not isinstance(meshes, list):
        raise RetargetAuditError("MODEL parser omitted bones, geometries or meshes")

    mesh_rows = []
    total_side_vertices = {"left": 0, "right": 0}
    total_mixed_vertices = 0
    total_unclassified_vertices = 0
    for mesh_index, mesh in enumerate(meshes):
        geometry_index = mesh.get("geometry_index")
        group_ids = mesh.get("bone_group_global_ids")
        if not isinstance(geometry_index, int) or not 0 <= geometry_index < len(geometries):
            raise RetargetAuditError(f"mesh {mesh_index}: invalid geometry index")
        if not isinstance(group_ids, list) or not group_ids:
            raise RetargetAuditError(f"mesh {mesh_index}: local bone group is missing")
        geometry = geometries[geometry_index]
        weights = geometry.get("_weights")
        bone_ids = geometry.get("_boneids")
        positions = geometry.get("_positions")
        if not all(isinstance(value, list) for value in (weights, bone_ids, positions)):
            raise RetargetAuditError(f"mesh {mesh_index}: source position/skin streams are missing")
        if not (len(weights) == len(bone_ids) == len(positions)):
            raise RetargetAuditError(f"mesh {mesh_index}: source streams have different vertex counts")

        active_bone_counts: dict[str, int] = {}
        side_vertex_counts = {"left": 0, "right": 0}
        mixed_examples = []
        unclassified_examples = []
        weight_sum_error = 0.0
        for vertex_index, (local_ids, raw_weights) in enumerate(zip(bone_ids, weights)):
            if len(local_ids) != len(raw_weights):
                raise RetargetAuditError(f"mesh {mesh_index} vertex {vertex_index}: skin row widths differ")
            total_weight = sum(float(value) for value in raw_weights)
            weight_sum_error = max(weight_sum_error, abs(total_weight - 1.0))
            active_sides: set[str] = set()
            for local_id, raw_weight in zip(local_ids, raw_weights):
                weight = float(raw_weight)
                if not math.isfinite(weight) or weight < 0:
                    raise RetargetAuditError(f"mesh {mesh_index} vertex {vertex_index}: invalid weight")
                if weight <= 0:
                    continue
                if int(local_id) < 0 or int(local_id) >= len(group_ids):
                    raise RetargetAuditError(f"mesh {mesh_index} vertex {vertex_index}: local joint outside group")
                global_id = int(group_ids[int(local_id)])
                if global_id < 0 or global_id >= len(bone_names):
                    raise RetargetAuditError(f"mesh {mesh_index}: global joint outside MODEL palette")
                bone_name = str(bone_names[global_id])
                active_bone_counts[bone_name] = active_bone_counts.get(bone_name, 0) + 1
                side = "left" if bone_name.endswith("_l") else "right" if bone_name.endswith("_r") else None
                if side is not None:
                    active_sides.add(side)
            if len(active_sides) == 1:
                side = next(iter(active_sides))
                side_vertex_counts[side] += 1
            elif len(active_sides) > 1:
                if len(mixed_examples) < 12:
                    mixed_examples.append(vertex_index)
            else:
                if len(unclassified_examples) < 12:
                    unclassified_examples.append(vertex_index)

        mixed_count = sum(1 for row in range(len(weights)) if False)  # count is calculated below from samples-free scan
        # Re-scan only the small bounded weight table to obtain exact mixed/unclassified counts.
        mixed_count = 0
        unclassified_count = 0
        for local_ids, raw_weights in zip(bone_ids, weights):
            sides = set()
            for local_id, raw_weight in zip(local_ids, raw_weights):
                if float(raw_weight) <= 0:
                    continue
                name = str(bone_names[int(group_ids[int(local_id)])])
                if name.endswith("_l"):
                    sides.add("left")
                elif name.endswith("_r"):
                    sides.add("right")
            if len(sides) > 1:
                mixed_count += 1
            elif len(sides) == 0:
                unclassified_count += 1

        for side in ("left", "right"):
            total_side_vertices[side] += side_vertex_counts[side]
        total_mixed_vertices += mixed_count
        total_unclassified_vertices += unclassified_count
        mesh_rows.append({
            "mesh_index": mesh_index,
            "geometry_index": geometry_index,
            "vertex_count": len(weights),
            "triangle_count": len(geometry.get("_face_indices") or []) // 3,
            "side_vertex_counts": side_vertex_counts,
            "mixed_side_vertex_count": mixed_count,
            "unclassified_vertex_count": unclassified_count,
            "mixed_vertex_examples": mixed_examples,
            "unclassified_vertex_examples": unclassified_examples,
            "max_weight_sum_abs_error": weight_sum_error,
            "active_weight_bone_influence_counts": dict(sorted(active_bone_counts.items())),
            "all_vertices_belong_to_one_side": mixed_count == 0 and unclassified_count == 0
                and sum(side_vertex_counts.values()) == len(weights),
        })

    all_isolated = (
        total_mixed_vertices == 0
        and total_unclassified_vertices == 0
        and all(row["all_vertices_belong_to_one_side"] for row in mesh_rows)
    )
    return {
        "status": "PASS" if all_isolated else "FAIL",
        "mesh_count": len(mesh_rows),
        "per_mesh": mesh_rows,
        "total_vertex_side_counts": total_side_vertices,
        "total_mixed_side_vertex_count": total_mixed_vertices,
        "total_unclassified_vertex_count": total_unclassified_vertices,
        "all_vertices_are_side_isolated": all_isolated,
    }


def audit_body_retarget_candidate(
    model: dict[str, Any],
    body_graph: dict[str, Any],
    skeleton_records: list[dict[str, Any]],
    *,
    tolerance: float = DEFAULT_TOLERANCE,
) -> dict[str, Any]:
    if tolerance <= 0 or not math.isfinite(tolerance):
        raise RetargetAuditError("tolerance must be a positive finite number")
    bone_names = model.get("bone_names")
    matrix_rows = model.get("bone_matrices_in_file_order")
    if not isinstance(bone_names, list) or not isinstance(matrix_rows, list):
        raise RetargetAuditError("MODEL parser omitted bone names/matrices")
    if len(bone_names) != len(matrix_rows) or len(set(bone_names)) != len(bone_names):
        raise RetargetAuditError("MODEL palette names/matrix rows are inconsistent")

    boot_bind: dict[str, list[list[float]]] = {}
    for index, row in enumerate(matrix_rows):
        name = row.get("bone_name")
        if name != bone_names[index]:
            raise RetargetAuditError(f"MODEL matrix order mismatch at palette index {index}")
        raw_values = row.get("raw_float32_values") or row.get("values")
        boot_bind[str(name)] = mat4_inverse_affine(matrix4_from_3x4([float(v) for v in raw_values]))

    nodes = body_graph["nodes"]
    parents = body_graph["parents"]
    world = body_graph["world"]
    by_name = body_graph["by_name"]
    skl_by_name = {str(row["name"]): row for row in skeleton_records}
    missing_from_skl = sorted(set(bone_names) - set(skl_by_name))
    if missing_from_skl:
        raise RetargetAuditError(f"boot palette bones missing from body.skl: {missing_from_skl}")

    joint_map: dict[str, str] = {}
    mapping_rows = []
    exact_missing = []
    for name in bone_names:
        if name in by_name:
            target = name
            method = "exact_name"
        else:
            target = REST_BIND_ALIAS_CANDIDATES.get(name, "")
            if not target or target not in by_name or target not in boot_bind:
                exact_missing.append(name)
                continue
            bind_difference = matrix_max_difference(boot_bind[name], boot_bind[target])
            if bind_difference > tolerance:
                raise RetargetAuditError(
                    f"rest-bind alias {name}->{target} differs by {bind_difference:.9g}"
                )
            method = "duplicate_rest_bind_alias_candidate"
        joint_map[name] = target
        target_index = by_name[target]
        source_parents = skeleton_ancestor_names(name, skl_by_name, skeleton_records)
        body_parents = node_ancestor_names(target_index, nodes, parents)
        exact_parent_chain = (method == "exact_name" and set(source_parents).issubset(set(body_parents)))
        mapping_rows.append({
            "boot_joint": name,
            "body_glb_joint": target,
            "mapping_method": method,
            "boot_bind_alias_max_difference": (
                0.0 if method == "exact_name"
                else matrix_max_difference(boot_bind[name], boot_bind[target])
            ),
            "body_glb_node_index": target_index,
            "source_body_skl_ancestor_chain": source_parents,
            "body_glb_ancestor_chain": body_parents,
            "exact_name_parent_chain_preserved": exact_parent_chain if method == "exact_name" else None,
            "animation_channel_equivalence_verified": False,
        })
    if exact_missing:
        raise RetargetAuditError(f"boot joints have no BODY GLB mapping candidate: {exact_missing}")

    corrections: dict[str, list[tuple[str, list[list[float]]]]] = {"left": [], "right": []}
    mapped_corrections: dict[str, list[list[float]]] = {}
    for name in bone_names:
        side = "left" if name.endswith("_l") else "right" if name.endswith("_r") else None
        if side is None:
            raise RetargetAuditError(f"unclassified side for boot joint {name}")
        body_matrix = world[by_name[joint_map[name]]]
        correction = _matrix4_multiply(body_matrix, mat4_inverse_affine(boot_bind[name]))
        mapped_corrections[name] = correction
        corrections[side].append((name, correction))

    side_reports = {}
    for side, rows in corrections.items():
        spread = matrix_spread(rows)
        side_reports[side] = {
            "joint_count": len(rows),
            "joint_names": [name for name, _ in rows],
            "max_correction_spread": spread,
            "correction_is_consistent": len(rows) >= 3 and spread <= tolerance,
            "reference_correction_matrix_row_major": rows[0][1] if rows else None,
        }

    partition = audit_weight_side_partition(model)
    max_candidate_cpu_error = 0.0
    if partition["all_vertices_are_side_isolated"]:
        for mesh in model["meshes"]:
            geometry = model["geometries"][mesh["geometry_index"]]
            group_ids = mesh["bone_group_global_ids"]
            for vertex_index, (local_ids, weights, position) in enumerate(zip(
                    geometry["_boneids"], geometry["_weights"], geometry["_positions"])):
                total_weight = sum(float(value) for value in weights)
                output = [0.0, 0.0, 0.0]
                active_side = None
                for local_id, raw_weight in zip(local_ids, weights):
                    weight = float(raw_weight)
                    if weight <= 0:
                        continue
                    bone_name = bone_names[int(group_ids[int(local_id)])]
                    side = "left" if bone_name.endswith("_l") else "right"
                    if active_side is not None and active_side != side:
                        raise RetargetAuditError(
                            f"mixed-side vertex escaped partition gate: mesh {mesh.get('geometry_index')}:{vertex_index}"
                        )
                    active_side = side
                    point = transform_point(mapped_corrections[bone_name], [float(x) for x in position])
                    for axis in range(3):
                        output[axis] += point[axis] * (weight / total_weight)
                if active_side is None:
                    raise RetargetAuditError(f"vertex has no active side: {vertex_index}")
                reference = side_reports[active_side]["reference_correction_matrix_row_major"]
                expected = transform_point(reference, [float(x) for x in position])
                max_candidate_cpu_error = max(
                    max_candidate_cpu_error,
                    max(abs(output[axis] - expected[axis]) for axis in range(3)),
                )

    parent_chain_rows = [row for row in mapping_rows if row["mapping_method"] == "exact_name"]
    parent_chains_preserved = bool(parent_chain_rows) and all(
        row["exact_name_parent_chain_preserved"] for row in parent_chain_rows
    )
    corrections_consistent = all(row["correction_is_consistent"] for row in side_reports.values())
    alias_rows = [row for row in mapping_rows if row["mapping_method"] != "exact_name"]
    cpu_pass = partition["all_vertices_are_side_isolated"] and max_candidate_cpu_error <= tolerance
    rest_pose_candidate = corrections_consistent and cpu_pass and len(mapping_rows) == len(bone_names)

    return {
        "format": "keeyx-pes18-boots-body-glb-rest-retarget-audit-v1",
        "status": "REST_FRAME_RETARGET_CANDIDATE" if rest_pose_candidate else "REST_FRAME_RETARGET_REJECTED",
        "source_palette_bone_count": len(bone_names),
        "body_glb_node_count": len(nodes),
        "body_glb_sha256": body_graph["sha256"],
        "body_glb_bytes": body_graph["bytes"],
        "joint_mapping": {
            "mapped_joint_count": len(mapping_rows),
            "exact_name_match_count": len(mapping_rows) - len(alias_rows),
            "rest_bind_alias_candidate_count": len(alias_rows),
            "missing_joint_count": len(exact_missing),
            "rows": mapping_rows,
            "aliases": alias_rows,
        },
        "body_hierarchy": {
            "exact_name_joint_parent_chains_preserved": parent_chains_preserved,
            "exact_name_joint_parent_chain_count": len(parent_chain_rows),
            "source_skl_parent_hierarchy_is_acyclic": True,
            "note": (
                "The boots palette is a weighted-joint subset. Its parent ancestors do not need to be "
                "duplicated into a separate boots palette when the existing BODY GLB nodes are reused."
            ),
        },
        "per_side_rest_corrections": side_reports,
        "weight_side_partition": partition,
        "cpu_candidate_rest_frame": {
            "max_deviation_from_one_correction_per_side": max_candidate_cpu_error,
            "within_tolerance": cpu_pass,
        },
        "gates": {
            "all_boot_palette_joints_have_body_glb_rest_mapping": len(mapping_rows) == len(bone_names),
            "per_side_bind_corrections_consistent": corrections_consistent,
            "source_vertices_are_side_isolated": partition["all_vertices_are_side_isolated"],
            "cpu_candidate_rest_frame_consistent": cpu_pass,
            "body_joint_parent_chains_crosswalked": parent_chains_preserved,
            "dsk_foot_r_animation_alias_verified": False,
            "body_GANI_animation_retarget_verified": False,
            "retail_boots_shader_verified": False,
            "Android_Filament_render_verified": False,
            "match_gameplay_boot_attachment_verified": False,
            "production_asset_approved": False,
        },
        "limitations": [
            "The result is a mathematical BODY GLB rest-frame retarget candidate, not a production skin or runtime inverse-bind contract.",
            "dsk_foot_r is mapped to sk_foot_r only as a duplicate-rest-bind alias candidate; source body.skl gives them different hierarchy records and animation-driver equivalence is not verified.",
            "Per-side correction consistency and side-isolated weights do not prove animated deformation, foot contact, renderer matrix semantics or gameplay attachment.",
            "The diagnostic BODY GLB is itself a source-derived rest-pose candidate and does not include the game's body GANI runtime.",
            "Original PES Boots MTL/DDS shader semantics are not evaluated by this audit.",
        ],
    }


def audit_files(boot_model_path: Path, body_skl_path: Path, body_glb_path: Path,
                output_path: Path, *, tolerance: float = DEFAULT_TOLERANCE,
                pin_sources: bool = True) -> dict[str, Any]:
    for path in (boot_model_path, body_skl_path, body_glb_path):
        if not path.is_file():
            raise FileNotFoundError(f"required source file not found: {path}")
    if pin_sources:
        if boot_model_path.stat().st_size != EXPECTED_BOOT_BYTES:
            raise RetargetAuditError("decoded boots MODEL size differs from pinned source")
        if sha256_file(boot_model_path) != EXPECTED_BOOT_MODEL_SHA256:
            raise RetargetAuditError("decoded boots MODEL SHA-256 differs from pinned source")
        if body_glb_path.stat().st_size != EXPECTED_BODY_GLB_BYTES:
            raise RetargetAuditError("BODY GLB size differs from pinned diagnostic source")
        if sha256_file(body_glb_path) != EXPECTED_BODY_GLB_SHA256:
            raise RetargetAuditError("BODY GLB SHA-256 differs from pinned diagnostic source")

    model = inspect_model(boot_model_path, include_buffers=True)
    skeleton = parse_skeleton(body_skl_path)
    if skeleton.get("decoded_sha256") != EXPECTED_BODY_SKL_DECODED_SHA256:
        raise RetargetAuditError("body.skl decoded SHA-256 differs from pinned source")
    graph = load_body_glb_graph(body_glb_path)
    report = audit_body_retarget_candidate(
        model, graph, skeleton.get("records", []), tolerance=tolerance
    )
    report["sources"] = {
        "boots_model": {
            "path": str(boot_model_path),
            "bytes": boot_model_path.stat().st_size,
            "sha256": sha256_file(boot_model_path),
            "bone_names": model["bone_names"],
            "mesh_count": model["mesh_count"],
            "geometry_count": model["geometry_count"],
        },
        "body_skl": {
            "path": str(body_skl_path),
            "decoded_sha256": skeleton["decoded_sha256"],
            "bone_count": skeleton["header"]["bone_count"],
            "parent_chains_acyclic": skeleton["validation"]["parent_chains_acyclic"],
        },
        "body_glb": {
            "path": str(body_glb_path),
            "bytes": graph["bytes"],
            "sha256": graph["sha256"],
        },
    }
    report["output_report"] = str(output_path)
    output_path.parent.mkdir(parents=True, exist_ok=True)
    output_path.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return report


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--boot-model", type=Path, required=True)
    parser.add_argument("--body-skl", type=Path, required=True)
    parser.add_argument("--body-glb", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--tolerance", type=float, default=DEFAULT_TOLERANCE)
    parser.add_argument("--skip-source-pins", action="store_true")
    args = parser.parse_args()
    try:
        report = audit_files(
            args.boot_model, args.body_skl, args.body_glb, args.output,
            tolerance=args.tolerance, pin_sources=not args.skip_source_pins,
        )
        print(json.dumps({
            "status": report["status"],
            "joint_mapping": {
                "mapped_joint_count": report["joint_mapping"]["mapped_joint_count"],
                "exact_name_match_count": report["joint_mapping"]["exact_name_match_count"],
                "rest_bind_alias_candidate_count": report["joint_mapping"]["rest_bind_alias_candidate_count"],
            },
            "per_side_rest_corrections": {
                side: {
                    "joint_count": row["joint_count"],
                    "max_correction_spread": row["max_correction_spread"],
                    "consistent": row["correction_is_consistent"],
                }
                for side, row in report["per_side_rest_corrections"].items()
            },
            "weight_side_partition": {
                "vertex_side_counts": report["weight_side_partition"]["total_vertex_side_counts"],
                "mixed": report["weight_side_partition"]["total_mixed_side_vertex_count"],
                "unclassified": report["weight_side_partition"]["total_unclassified_vertex_count"],
            },
            "cpu_candidate_rest_frame": report["cpu_candidate_rest_frame"],
            "gates": report["gates"],
            "output": str(args.output),
        }, ensure_ascii=False, indent=2))
        # A rest-frame candidate is an expected positive diagnostic result.
        # Runtime/production gates intentionally remain false in this command.
        return 0 if report["status"] == "REST_FRAME_RETARGET_CANDIDATE" else 2
    except Exception as exc:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        report = {"status": "rejected", "error": str(exc)[:1500], "production_asset_approved": False}
        args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
        print(json.dumps(report, ensure_ascii=False))
        return 2


if __name__ == "__main__":
    raise SystemExit(main())
