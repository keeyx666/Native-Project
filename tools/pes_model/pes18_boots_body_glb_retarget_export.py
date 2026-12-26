#!/usr/bin/env python3
"""Append PES18 boots to the hash-pinned BODY GLB as a diagnostic rest-pose candidate.

The exporter reuses the BODY GLB joint nodes, applies the audited per-side
rest-bind correction through glTF inverseBindMatrices, and preserves source
boots positions, normals, UVs, indices, weights and local bone mappings.
It does not retarget GANI, reproduce the retail Boots shader, or approve runtime use.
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
    from .pes18_boots_body_glb_retarget_audit import (
        DEFAULT_TOLERANCE,
        EXPECTED_BOOT_MODEL_SHA256,
        EXPECTED_BODY_GLB_BYTES,
        EXPECTED_BODY_GLB_SHA256,
        REST_BIND_ALIAS_CANDIDATES,
        RetargetAuditError,
        audit_body_retarget_candidate,
        load_body_glb_graph,
    )
    from .pes18_boots_skinned_glb_export import _generated_normals
    from .pes18_playersuit_skin_glb_export import (
        add_accessor,
        append_buffer,
        flatten_float_rows,
        gltf_column_major,
        mat4_inverse_affine,
        matrix4_from_3x4,
        transform_point,
        validate_glb_container,
        write_glb,
    )
    from .pes2018_model_structarray_probe import inspect as inspect_model
    from .pes2018_wesys_skl_parser import parse as parse_skeleton
except ImportError:
    from pes18_boots_body_glb_retarget_audit import (
        DEFAULT_TOLERANCE,
        EXPECTED_BOOT_MODEL_SHA256,
        EXPECTED_BODY_GLB_BYTES,
        EXPECTED_BODY_GLB_SHA256,
        REST_BIND_ALIAS_CANDIDATES,
        RetargetAuditError,
        audit_body_retarget_candidate,
        load_body_glb_graph,
    )
    from pes18_boots_skinned_glb_export import _generated_normals
    from pes18_playersuit_skin_glb_export import (
        add_accessor,
        append_buffer,
        flatten_float_rows,
        gltf_column_major,
        mat4_inverse_affine,
        matrix4_from_3x4,
        transform_point,
        validate_glb_container,
        write_glb,
    )
    from pes2018_model_structarray_probe import inspect as inspect_model
    from pes2018_wesys_skl_parser import parse as parse_skeleton


MAX_VERTEX_COUNT = 250_000
MAX_INDEX_COUNT = 1_500_000


class BootsBodyGlbExportError(ValueError):
    """A source, retarget, or GLB semantic gate rejected the diagnostic export."""


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def read_glb(path: Path) -> tuple[dict[str, Any], bytearray]:
    raw = path.read_bytes()
    if len(raw) < 28:
        raise BootsBodyGlbExportError("BODY GLB is shorter than its header")
    magic, version, declared_length = struct.unpack_from("<4sII", raw, 0)
    if magic != b"glTF" or version != 2 or declared_length != len(raw):
        raise BootsBodyGlbExportError("BODY GLB header/version/length mismatch")
    json_length, json_type = struct.unpack_from("<I4s", raw, 12)
    if json_type != b"JSON":
        raise BootsBodyGlbExportError("BODY GLB JSON chunk type is invalid")
    json_start, json_end = 20, 20 + json_length
    if json_end + 8 > len(raw):
        raise BootsBodyGlbExportError("BODY GLB JSON chunk exceeds file bounds")
    try:
        document = json.loads(raw[json_start:json_end].decode("utf-8"))
    except (UnicodeDecodeError, json.JSONDecodeError) as exc:
        raise BootsBodyGlbExportError(f"BODY GLB JSON chunk is invalid: {exc}") from exc
    bin_length, bin_type = struct.unpack_from("<I4s", raw, json_end)
    bin_start = json_end + 8
    if bin_type != b"BIN\x00" or bin_start + bin_length != len(raw):
        raise BootsBodyGlbExportError("BODY GLB BIN chunk header/length is invalid")
    buffers = document.get("buffers")
    if not isinstance(buffers, list) or len(buffers) != 1:
        raise BootsBodyGlbExportError("BODY GLB must contain exactly one embedded buffer")
    if int(buffers[0].get("byteLength", -1)) != bin_length:
        raise BootsBodyGlbExportError("BODY GLB buffer byteLength disagrees with BIN chunk")
    views = document.get("bufferViews")
    if not isinstance(views, list):
        raise BootsBodyGlbExportError("BODY GLB bufferViews table is missing")
    for index, view in enumerate(views):
        offset = int(view.get("byteOffset", 0))
        length = int(view.get("byteLength", -1))
        if offset < 0 or length < 0 or offset + length > bin_length:
            raise BootsBodyGlbExportError(f"BODY GLB bufferView {index} exceeds BIN chunk")
    return document, bytearray(raw[bin_start:bin_start + bin_length])


def matrix_multiply(a: list[list[float]], b: list[list[float]]) -> list[list[float]]:
    return [
        [sum(float(a[row][k]) * float(b[k][column]) for k in range(4)) for column in range(4)]
        for row in range(4)
    ]


def matrix_max_difference(a: list[list[float]], b: list[list[float]]) -> float:
    return max(abs(float(a[r][c]) - float(b[r][c])) for r in range(4) for c in range(4))


def resolve_body_root(document: dict[str, Any], graph: dict[str, Any]) -> tuple[int, str]:
    scene_index = int(document.get("scene", 0))
    scenes = document.get("scenes")
    if not isinstance(scenes, list) or not 0 <= scene_index < len(scenes):
        raise BootsBodyGlbExportError("BODY GLB active scene is invalid")
    roots = scenes[scene_index].get("nodes", [])
    root_candidates = [
        index for index in roots
        if isinstance(index, int)
        and 0 <= index < len(graph["nodes"])
        and graph["nodes"][index].get("name") == "PES18_PLAYER_100117_BODY_FACE_HAIR_DIAGNOSTIC_ROOT"
    ]
    if len(root_candidates) != 1:
        raise BootsBodyGlbExportError(
            "expected exactly one active PES18_PLAYER_100117_BODY_FACE_HAIR_DIAGNOSTIC_ROOT"
        )
    return root_candidates[0], str(graph["nodes"][root_candidates[0]].get("name"))


def _validate_model_geometry(model: dict[str, Any]) -> tuple[list[str], list[dict[str, Any]], list[dict[str, Any]]]:
    names = model.get("bone_names")
    matrices = model.get("bone_matrices_in_file_order")
    geometries = model.get("geometries")
    meshes = model.get("meshes")
    if not isinstance(names, list) or not names or len(names) > 256 or len(set(names)) != len(names):
        raise BootsBodyGlbExportError("boots MODEL has an invalid or duplicate bone palette")
    if not isinstance(matrices, list) or len(matrices) != len(names):
        raise BootsBodyGlbExportError("boots MODEL matrix/name palette counts differ")
    if not isinstance(geometries, list) or not geometries or not isinstance(meshes, list) or not meshes:
        raise BootsBodyGlbExportError("boots MODEL has no geometry or mesh records")
    for index, row in enumerate(matrices):
        values = row.get("raw_float32_values") or row.get("values")
        if row.get("bone_name") != names[index] or not isinstance(values, list) or len(values) != 12:
            raise BootsBodyGlbExportError(f"boots MODEL matrix record {index} is malformed")
        if not all(math.isfinite(float(value)) for value in values):
            raise BootsBodyGlbExportError(f"boots MODEL matrix record {index} contains non-finite values")
    return names, geometries, meshes


def _resolve_skin_palette(
    model: dict[str, Any],
    graph: dict[str, Any],
    audit: dict[str, Any],
    root_index: int,
    tolerance: float,
) -> tuple[list[int], dict[str, int], list[list[float]], dict[str, Any]]:
    bone_names, _, _ = _validate_model_geometry(model)
    rows = audit["joint_mapping"]["rows"]
    target_by_boot = {row["boot_joint"]: row["body_glb_joint"] for row in rows}
    if set(target_by_boot) != set(bone_names):
        raise BootsBodyGlbExportError("retarget audit does not map every boot palette joint")

    unique_targets: list[str] = []
    inverse_bind_by_target: dict[str, list[list[float]]] = {}
    source_matrix_by_name = {
        row["bone_name"]: row.get("raw_float32_values") or row["values"]
        for row in model["bone_matrices_in_file_order"]
    }
    for boot_name in bone_names:
        target = target_by_boot[boot_name]
        source_inverse_bind = matrix4_from_3x4([float(value) for value in source_matrix_by_name[boot_name]])
        if target not in inverse_bind_by_target:
            unique_targets.append(target)
            inverse_bind_by_target[target] = source_inverse_bind
        else:
            difference = matrix_max_difference(inverse_bind_by_target[target], source_inverse_bind)
            if difference > tolerance:
                raise BootsBodyGlbExportError(
                    f"multiple boot joints mapped to {target} have incompatible inverse binds: {difference:.9g}"
                )

    target_to_skin_index = {name: index for index, name in enumerate(unique_targets)}
    target_to_node_index = graph["by_name"]
    joint_nodes = [target_to_node_index[name] for name in unique_targets]
    if len(set(joint_nodes)) != len(joint_nodes):
        raise BootsBodyGlbExportError("BODY skin joint table contains duplicate node indices")
    if any(node_index == root_index for node_index in joint_nodes):
        raise BootsBodyGlbExportError("BODY root cannot be used as a boot skin joint")
    boot_to_skin_index = {
        boot_name: target_to_skin_index[target_by_boot[boot_name]]
        for boot_name in bone_names
    }

    root_world = graph["world"][root_index]
    root_inverse = mat4_inverse_affine(root_world)
    skin_matrices_by_boot: dict[str, list[list[float]]] = {}
    corrections_by_side: dict[str, list[tuple[str, list[list[float]]]]] = {"left": [], "right": []}
    for boot_name in bone_names:
        target = target_by_boot[boot_name]
        joint_world = graph["world"][target_to_node_index[target]]
        correction = matrix_multiply(
            matrix_multiply(root_inverse, joint_world),
            matrix4_from_3x4([float(value) for value in source_matrix_by_name[boot_name]]),
        )
        skin_matrices_by_boot[boot_name] = correction
        side = "left" if boot_name.endswith("_l") else "right" if boot_name.endswith("_r") else None
        if side is None:
            raise BootsBodyGlbExportError(f"boot bone has no left/right side: {boot_name}")
        corrections_by_side[side].append((boot_name, correction))

    side_reports = {}
    for side, values in corrections_by_side.items():
        if len(values) < 3:
            raise BootsBodyGlbExportError(f"not enough {side} boot joints for a stable correction")
        reference = values[0][1]
        spread = max(matrix_max_difference(reference, matrix) for _, matrix in values[1:])
        side_reports[side] = {
            "joint_count": len(values),
            "joint_names": [name for name, _ in values],
            "max_correction_spread": spread,
            "consistent": spread <= tolerance,
            "reference_correction": reference,
        }
        if spread > tolerance:
            raise BootsBodyGlbExportError(
                f"{side} BODY-relative boot correction spread exceeds tolerance: {spread:.9g}"
            )

    return joint_nodes, boot_to_skin_index, [
        inverse_bind_by_target[name] for name in unique_targets
    ], {
        "root_world_matrix": root_world,
        "body_relative_skin_matrices": skin_matrices_by_boot,
        "per_side_rest_corrections": side_reports,
        "unique_joint_targets": unique_targets,
        "target_by_boot_joint": target_by_boot,
    }


def _append_mesh(
    model: dict[str, Any],
    mesh: dict[str, Any],
    mesh_index: int,
    binary: bytearray,
    buffer_views: list[dict[str, Any]],
    accessors: list[dict[str, Any]],
    body_to_boot_skin_index: dict[str, int],
    bone_names: list[str],
    skin_matrices_by_boot: dict[str, list[list[float]]],
    side_reference_matrices: dict[str, list[list[float]]],
    tolerance: float,
) -> tuple[dict[str, Any], dict[str, Any], float]:
    geometry_index = mesh.get("geometry_index")
    geometries = model["geometries"]
    if not isinstance(geometry_index, int) or not 0 <= geometry_index < len(geometries):
        raise BootsBodyGlbExportError(f"boot mesh {mesh_index}: geometry index invalid")
    geometry = geometries[geometry_index]
    positions = geometry.get("_positions")
    normals = geometry.get("_normals")
    uvs = geometry.get("_uvs")
    weights = geometry.get("_weights")
    bone_ids = geometry.get("_boneids")
    indices = geometry.get("_face_indices")
    if not isinstance(positions, list) or not positions:
        raise BootsBodyGlbExportError(f"boot mesh {mesh_index}: source positions missing")
    vertex_count = len(positions)
    if vertex_count > MAX_VERTEX_COUNT:
        raise BootsBodyGlbExportError(f"boot mesh {mesh_index}: vertex count exceeds bound")
    if not isinstance(weights, list) or not isinstance(bone_ids, list) or len(weights) != vertex_count or len(bone_ids) != vertex_count:
        raise BootsBodyGlbExportError(f"boot mesh {mesh_index}: source skin streams do not match vertex count")
    if not isinstance(indices, list) or not indices or len(indices) % 3 or len(indices) > MAX_INDEX_COUNT:
        raise BootsBodyGlbExportError(f"boot mesh {mesh_index}: invalid triangle index stream")
    if min(indices) < 0 or max(indices) >= vertex_count:
        raise BootsBodyGlbExportError(f"boot mesh {mesh_index}: face index outside vertex range")
    if any(len(row) != 3 or not all(math.isfinite(float(v)) for v in row) for row in positions):
        raise BootsBodyGlbExportError(f"boot mesh {mesh_index}: invalid source position")

    if normals is None:
        normals = _generated_normals(positions, [int(value) for value in indices])
    if not isinstance(normals, list) or len(normals) != vertex_count:
        raise BootsBodyGlbExportError(f"boot mesh {mesh_index}: normal stream mismatch")
    if any(len(row) != 3 or not all(math.isfinite(float(v)) for v in row) for row in normals):
        raise BootsBodyGlbExportError(f"boot mesh {mesh_index}: invalid source normals")
    if uvs is not None and (
        not isinstance(uvs, list) or len(uvs) != vertex_count
        or any(len(row) != 2 or not all(math.isfinite(float(v)) for v in row) for row in uvs)
    ):
        raise BootsBodyGlbExportError(f"boot mesh {mesh_index}: invalid UV stream")

    group_ids = mesh.get("bone_group_global_ids")
    if not isinstance(group_ids, list) or not group_ids:
        raise BootsBodyGlbExportError(f"boot mesh {mesh_index}: local bone group missing")
    joint_rows: list[list[int]] = []
    weight_rows: list[list[float]] = []
    total_weight_error = 0.0
    mesh_cpu_rest_error = 0.0
    per_side_reference: dict[str, list[list[float]]] = {}
    for vertex_index, (local_ids, raw_weights) in enumerate(zip(bone_ids, weights)):
        if len(local_ids) != len(raw_weights) or len(raw_weights) not in (2, 3, 4):
            raise BootsBodyGlbExportError(f"boot mesh {mesh_index} vertex {vertex_index}: influence width invalid")
        weight_sum = sum(float(value) for value in raw_weights)
        if not math.isfinite(weight_sum) or weight_sum <= 0:
            raise BootsBodyGlbExportError(f"boot mesh {mesh_index} vertex {vertex_index}: weight sum invalid")
        total_weight_error = max(total_weight_error, abs(weight_sum - 1.0))
        joints = []
        normalized = []
        active_sides = set()
        skinned = [0.0, 0.0, 0.0]
        source_point = [float(value) for value in positions[vertex_index]]
        for local_id, raw_weight in zip(local_ids, raw_weights):
            weight = float(raw_weight)
            if not math.isfinite(weight) or weight < 0:
                raise BootsBodyGlbExportError(f"boot mesh {mesh_index} vertex {vertex_index}: weight invalid")
            if weight <= 0:
                joints.append(0)
                normalized.append(0.0)
                continue
            local_id = int(local_id)
            if local_id < 0 or local_id >= len(group_ids):
                raise BootsBodyGlbExportError(f"boot mesh {mesh_index} vertex {vertex_index}: local joint outside group")
            global_id = int(group_ids[local_id])
            if global_id < 0 or global_id >= len(bone_names):
                raise BootsBodyGlbExportError(f"boot mesh {mesh_index}: global joint outside palette")
            boot_name = bone_names[global_id]
            side = "left" if boot_name.endswith("_l") else "right" if boot_name.endswith("_r") else None
            if side is None:
                raise BootsBodyGlbExportError(f"boot mesh {mesh_index}: unclassified boot joint {boot_name}")
            active_sides.add(side)
            skin_index = body_to_boot_skin_index[boot_name]
            joints.append(skin_index)
            normalized_weight = weight / weight_sum
            normalized.append(normalized_weight)
            transformed = transform_point(skin_matrices_by_boot[boot_name], source_point)
            for axis in range(3):
                skinned[axis] += transformed[axis] * normalized_weight
        if len(active_sides) != 1:
            raise BootsBodyGlbExportError(
                f"boot mesh {mesh_index} vertex {vertex_index} mixes sides or has no active side"
            )
        side = next(iter(active_sides))
        expected = transform_point(side_reference_matrices[side], source_point)
        mesh_cpu_rest_error = max(
            mesh_cpu_rest_error,
            max(abs(skinned[axis] - expected[axis]) for axis in range(3)),
        )
        while len(joints) < 4:
            joints.append(0)
            normalized.append(0.0)
        joint_rows.append(joints)
        weight_rows.append(normalized)

    pos_accessor = add_accessor(
        accessors,
        append_buffer(binary, buffer_views, flatten_float_rows(positions, 3), target=34962),
        component_type=5126, count=vertex_count, accessor_type="VEC3",
        minimum=[min(float(row[i]) for row in positions) for i in range(3)],
        maximum=[max(float(row[i]) for row in positions) for i in range(3)],
    )
    norm_accessor = add_accessor(
        accessors,
        append_buffer(binary, buffer_views, flatten_float_rows(normals, 3), target=34962),
        component_type=5126, count=vertex_count, accessor_type="VEC3",
    )
    attributes = {"POSITION": pos_accessor, "NORMAL": norm_accessor}
    if uvs is not None:
        uv_accessor = add_accessor(
            accessors,
            append_buffer(binary, buffer_views, flatten_float_rows(uvs, 2), target=34962),
            component_type=5126, count=vertex_count, accessor_type="VEC2",
        )
        attributes["TEXCOORD_0"] = uv_accessor
    joint_flat = [value for row in joint_rows for value in row]
    joint_accessor = add_accessor(
        accessors,
        append_buffer(binary, buffer_views, struct.pack("<" + "H" * len(joint_flat), *joint_flat), target=34962),
        component_type=5123, count=vertex_count, accessor_type="VEC4",
        minimum=[min(row[i] for row in joint_rows) for i in range(4)],
        maximum=[max(row[i] for row in joint_rows) for i in range(4)],
    )
    weight_accessor = add_accessor(
        accessors,
        append_buffer(binary, buffer_views, flatten_float_rows(weight_rows, 4), target=34962),
        component_type=5126, count=vertex_count, accessor_type="VEC4",
    )
    attributes["JOINTS_0"] = joint_accessor
    attributes["WEIGHTS_0"] = weight_accessor
    flat_indices = [int(value) for value in indices]
    if max(flat_indices) > 65535:
        raise BootsBodyGlbExportError(f"boot mesh {mesh_index}: exceeds uint16 index path")
    index_accessor = add_accessor(
        accessors,
        append_buffer(binary, buffer_views, struct.pack("<" + "H" * len(flat_indices), *flat_indices), target=34963),
        component_type=5123, count=len(flat_indices), accessor_type="SCALAR",
        minimum=[min(flat_indices)], maximum=[max(flat_indices)],
    )
    primitive = {
        "attributes": attributes,
        "indices": index_accessor,
        "material": 0,
        "mode": 4,
        "extras": {
            "source_geometry_index": geometry_index,
            "source_mesh_index": mesh_index,
            "source_bone_group_global_ids": group_ids,
            "material_status": "neutral_PBR_placeholder_not_retail_Boots_shader",
        },
    }
    gltf_mesh = {
        "name": f"PES18_BOOTS_BODY_RESTPOSE_MESH_{mesh_index}",
        "primitives": [primitive],
    }
    report = {
        "mesh_index": mesh_index,
        "geometry_index": geometry_index,
        "vertex_count": vertex_count,
        "triangle_count": len(flat_indices) // 3,
        "max_source_weight_sum_abs_error": total_weight_error,
        "max_cpu_rest_frame_error": mesh_cpu_rest_error,
        "side_isolated": True,
    }
    if mesh_cpu_rest_error > tolerance:
        raise BootsBodyGlbExportError(
            f"boot mesh {mesh_index}: CPU rest-frame error exceeds tolerance: {mesh_cpu_rest_error:.9g}"
        )
    return gltf_mesh, report, mesh_cpu_rest_error


def export_combined_diagnostic_glb(
    model: dict[str, Any],
    skeleton_records: list[dict[str, Any]],
    body_glb_path: Path,
    output_glb: Path,
    *,
    tolerance: float = DEFAULT_TOLERANCE,
    pin_body_source: bool = True,
) -> dict[str, Any]:
    if tolerance <= 0 or not math.isfinite(tolerance):
        raise BootsBodyGlbExportError("tolerance must be positive and finite")
    body_sha = sha256_file(body_glb_path)
    if pin_body_source:
        if body_glb_path.stat().st_size != EXPECTED_BODY_GLB_BYTES:
            raise BootsBodyGlbExportError("BODY GLB byte size differs from pinned diagnostic source")
        if body_sha != EXPECTED_BODY_GLB_SHA256:
            raise BootsBodyGlbExportError("BODY GLB SHA-256 differs from pinned diagnostic source")

    graph = load_body_glb_graph(body_glb_path)
    audit = audit_body_retarget_candidate(model, graph, skeleton_records, tolerance=tolerance)
    if audit.get("status") != "REST_FRAME_RETARGET_CANDIDATE":
        raise BootsBodyGlbExportError("BODY GLB rest-frame audit did not produce a candidate")
    document, binary = read_glb(body_glb_path)
    root_index, root_name = resolve_body_root(document, graph)
    joint_nodes, boot_to_skin_index, inverse_bind_rows, skin_info = _resolve_skin_palette(
        model, graph, audit, root_index, tolerance
    )
    bone_names, _, source_meshes = _validate_model_geometry(model)

    materials = document.setdefault("materials", [])
    if not isinstance(materials, list):
        raise BootsBodyGlbExportError("BODY GLB materials table is malformed")
    material_index = len(materials)
    materials.append({
        "name": "PES18 Boots BODY retarget candidate • neutral diagnostic",
        "doubleSided": True,
        "pbrMetallicRoughness": {
            "baseColorFactor": [0.72, 0.72, 0.72, 1.0],
            "metallicFactor": 0.0,
            "roughnessFactor": 0.8,
        },
        "extras": {
            "source_shader": "Boots",
            "source_mtl": "common/character0/model/character/boots/k2011/boots.mtl",
            "status": "neutral_placeholder_only",
            "note": "Retail Boots shader, DDS sampler interpretation and source material parameters are not converted.",
        },
    })

    meshes = document.setdefault("meshes", [])
    nodes = document.get("nodes")
    skins = document.setdefault("skins", [])
    accessors = document.setdefault("accessors", [])
    buffer_views = document.setdefault("bufferViews", [])
    if not all(isinstance(value, list) for value in (meshes, nodes, skins, accessors, buffer_views)):
        raise BootsBodyGlbExportError("BODY GLB node/mesh/skin/accessor tables are malformed")
    skin_index = len(skins)
    ibm_payload = b"".join(
        struct.pack("<16f", *gltf_column_major(matrix))
        for matrix in inverse_bind_rows
    )
    ibm_accessor = add_accessor(
        accessors,
        append_buffer(binary, buffer_views, ibm_payload, target=None),
        component_type=5126,
        count=len(joint_nodes),
        accessor_type="MAT4",
    )
    skin_index = len(skins)
    skins.append({
        "name": "PES18 Boots BODY rest-frame candidate • diagnostic only",
        "joints": joint_nodes,
        "inverseBindMatrices": ibm_accessor,
        "extras": {
            "boot_palette_joint_count": len(bone_names),
            "unique_body_joint_count": len(joint_nodes),
            "boot_to_body_joint_aliases": [
                {"boot_joint": name, "body_joint": target}
                for name, target in REST_BIND_ALIAS_CANDIDATES.items()
                if skin_info["target_by_boot_joint"].get(name) == target
            ],
            "bind_source": "PES18 boots MODEL section-0 3x4 source matrix candidates",
            "status": "rest_pose_candidate_only",
            "animation_retargeting": "not implemented",
        },
    })

    mesh_reports = []
    appended_node_indices = []
    total_vertices = 0
    total_triangles = 0
    max_cpu_rest_pose_error = 0.0
    for mesh_index, source_mesh in enumerate(source_meshes):
        gltf_mesh, mesh_report, _ = _append_mesh(
            model, source_mesh, mesh_index, binary, buffer_views, accessors,
            boot_to_skin_index, bone_names,
            skin_info["body_relative_skin_matrices"],
            {
                side: report["reference_correction"]
                for side, report in skin_info["per_side_rest_corrections"].items()
            },
            tolerance,
        )
        for primitive in gltf_mesh["primitives"]:
            primitive["material"] = material_index
        gltf_mesh_index = len(meshes)
        meshes.append(gltf_mesh)
        node_index = len(nodes)
        nodes.append({
            "name": f"PES18_BOOTS_BODY_RESTPOSE_NODE_{mesh_index}",
            "mesh": gltf_mesh_index,
            "skin": skin_index,
            "extras": {
                "diagnostic_only": True,
                "source_boot_runtime_model_folder": "k2011",
                "body_root_parent": root_name,
                "retarget_status": "rest_frame_candidate_not_animated",
            },
        })
        appended_node_indices.append(node_index)
        mesh_reports.append(mesh_report)
        max_cpu_rest_pose_error = max(max_cpu_rest_pose_error, mesh_report["max_cpu_rest_frame_error"])
        total_vertices += mesh_report["vertex_count"]
        total_triangles += mesh_report["triangle_count"]

    root_children = nodes[root_index].setdefault("children", [])
    if not isinstance(root_children, list):
        raise BootsBodyGlbExportError("BODY root children table is malformed")
    if any(index in root_children for index in appended_node_indices):
        raise BootsBodyGlbExportError("BODY root already contains one of the boot diagnostic nodes")
    root_children.extend(appended_node_indices)

    document.setdefault("extras", {})
    document["extras"]["boots_body_retarget_candidate"] = {
        "format": "keeyx-pes18-boots-body-combined-restpose-v1",
        "production_asset": False,
        "source_boot_runtime_model_folder": "k2011",
        "body_root": root_name,
        "status": "diagnostic_rest_pose_candidate",
        "animation": "not included",
        "dsk_foot_r_mapping": "rest-bind alias candidate to sk_foot_r only; not animation-proven",
        "material": "neutral placeholder; retail Boots shader not converted",
    }

    write_glb(document, binary, output_glb)
    container_report = validate_glb_container(output_glb)
    final_document, _ = read_glb(output_glb)
    if len(final_document.get("skins", [])) != skin_index + 1:
        raise BootsBodyGlbExportError("combined BODY GLB did not preserve/add the expected skin table")
    if final_document["skins"][skin_index].get("joints") != joint_nodes:
        raise BootsBodyGlbExportError("combined boot skin joint list changed during serialization")
    for node_index in appended_node_indices:
        node = final_document["nodes"][node_index]
        if node.get("skin") != skin_index or node.get("mesh") is None:
            raise BootsBodyGlbExportError("appended boots node is not attached to the new diagnostic skin")

    side_reports = skin_info["per_side_rest_corrections"]
    max_cpu_rest_error = 0.0
    max_correction_spread = max(
        side_reports["left"]["max_correction_spread"],
        side_reports["right"]["max_correction_spread"],
    )
    if max_correction_spread > tolerance:
        raise BootsBodyGlbExportError("combined GLB per-side rest correction exceeded tolerance")
    # Confirm the exact matrices that glTF will evaluate (inverse mesh/root world * joint world * IBM)
    # still differ from one correction per side by no more than the declared tolerance.
    for side in ("left", "right"):
        reference = side_reports[side]["reference_correction"]
        for boot_name in side_reports[side]["joint_names"]:
            actual = skin_info["body_relative_skin_matrices"][boot_name]
            if matrix_max_difference(actual, reference) > tolerance:
                raise BootsBodyGlbExportError(f"{side} skin matrix drifted after BODY-root normalization")

    return {
        "status": "BODY_PLUS_BOOTS_DIAGNOSTIC_RESTPOSE_EXPORTED",
        "output_glb": {
            "path": str(output_glb),
            "bytes": output_glb.stat().st_size,
            "sha256": sha256_file(output_glb),
            **container_report,
        },
        "body_source": {
            "path": str(body_glb_path),
            "bytes": graph["bytes"],
            "sha256": graph["sha256"],
            "root_node_index": root_index,
            "root_name": root_name,
        },
        "source_boots": {
            "model_version": model.get("model_version"),
            "palette_bone_count": len(bone_names),
            "source_mesh_count": len(source_meshes),
            "geometry_count": model.get("geometry_count"),
            "vertex_count": total_vertices,
            "triangle_count": total_triangles,
            "mesh_rows": mesh_reports,
        },
        "combined_skin": {
            "skin_index": skin_index,
            "unique_body_joint_count": len(joint_nodes),
            "boot_palette_joint_count": len(bone_names),
            "body_joint_node_indices": joint_nodes,
            "boot_to_body_skin_joint_indices": boot_to_skin_index,
            "per_side_rest_corrections": side_reports,
            "max_correction_spread": max_correction_spread,
            "max_cpu_candidate_rest_pose_error": audit["cpu_candidate_rest_frame"]["max_deviation_from_one_correction_per_side"],
            "max_cpu_combined_glb_rest_pose_error": max_cpu_rest_pose_error,
        },
        "audit_reference": {
            "status": audit["status"],
            "weight_side_partition": audit["weight_side_partition"],
            "body_hierarchy": audit["body_hierarchy"],
            "joint_mapping": audit["joint_mapping"],
        },
        "gates": {
            "body_rest_frame_candidate_exported": True,
            "body_source_asset_hash_verified": True,
            "source_boot_mesh_and_skin_streams_preserved": True,
            "dsk_foot_r_rest_bind_alias_used": "dsk_foot_r" in boot_to_skin_index,
            "dsk_foot_r_animation_alias_verified": False,
            "body_GANI_animation_retarget_verified": False,
            "retail_boots_shader_verified": False,
            "Android_Filament_render_verified": False,
            "match_gameplay_boot_attachment_verified": False,
            "production_asset_approved": False,
        },
        "limitations": [
            "This combined GLB is a visual diagnostic rest-pose candidate, not a production player asset.",
            "dsk_foot_r reuses the sk_foot_r BODY node only for duplicate rest-bind placement; matching animation drivers/channels are not verified.",
            "No GANI clip is retargeted or played, and no animated foot contact/deformation is claimed.",
            "The added material is a neutral PBR placeholder; the retail PES Boots shader and DDS sampling remain unimplemented.",
            "Android Filament rendering and match gameplay attachment are not verified by the offline GLB exporter.",
        ],
    }


def export_from_files(
    boot_model_path: Path,
    body_skl_path: Path,
    body_glb_path: Path,
    output_glb: Path,
    output_report: Path,
    *,
    tolerance: float = DEFAULT_TOLERANCE,
    pin_sources: bool = True,
) -> dict[str, Any]:
    for path in (boot_model_path, body_skl_path, body_glb_path):
        if not path.is_file():
            raise FileNotFoundError(f"required source is missing: {path}")
    if pin_sources:
        if sha256_file(boot_model_path) != EXPECTED_BOOT_MODEL_SHA256:
            raise BootsBodyGlbExportError("decoded boots MODEL SHA-256 differs from pinned PES18 source")
    model = inspect_model(boot_model_path, include_buffers=True)
    skeleton = parse_skeleton(body_skl_path)
    if skeleton.get("decoded_sha256") != "e9ed0332585e3f150ef7c3282bdb899d1227a89173de6888854374f7ab5cd81a":
        raise BootsBodyGlbExportError("body.skl decoded SHA-256 differs from pinned PES18 source")
    report = export_combined_diagnostic_glb(
        model, skeleton.get("records", []), body_glb_path, output_glb,
        tolerance=tolerance, pin_body_source=pin_sources,
    )
    report["sources"] = {
        "boots_model": {"path": str(boot_model_path), "bytes": boot_model_path.stat().st_size, "sha256": sha256_file(boot_model_path)},
        "body_skl": {"path": str(body_skl_path), "decoded_sha256": skeleton["decoded_sha256"], "bone_count": skeleton["header"]["bone_count"]},
        "body_glb": {"path": str(body_glb_path), "bytes": body_glb_path.stat().st_size, "sha256": sha256_file(body_glb_path)},
    }
    report["output_report"] = str(output_report)
    output_report.parent.mkdir(parents=True, exist_ok=True)
    output_report.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return report


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--boot-model", type=Path, required=True)
    parser.add_argument("--body-skl", type=Path, required=True)
    parser.add_argument("--body-glb", type=Path, required=True)
    parser.add_argument("--output-glb", type=Path, required=True)
    parser.add_argument("--output-report", type=Path, required=True)
    parser.add_argument("--tolerance", type=float, default=DEFAULT_TOLERANCE)
    parser.add_argument("--skip-source-pins", action="store_true")
    args = parser.parse_args()
    try:
        report = export_from_files(
            args.boot_model, args.body_skl, args.body_glb,
            args.output_glb, args.output_report,
            tolerance=args.tolerance, pin_sources=not args.skip_source_pins,
        )
        print(json.dumps({
            "status": report["status"],
            "output_glb": report["output_glb"],
            "source_boots": report["source_boots"],
            "combined_skin": {
                "unique_body_joint_count": report["combined_skin"]["unique_body_joint_count"],
                "boot_palette_joint_count": report["combined_skin"]["boot_palette_joint_count"],
                "max_correction_spread": report["combined_skin"]["max_correction_spread"],
                "max_cpu_candidate_rest_pose_error": report["combined_skin"]["max_cpu_candidate_rest_pose_error"],
            },
            "gates": report["gates"],
            "output_report": str(args.output_report),
        }, ensure_ascii=False, indent=2))
        return 0
    except Exception as exc:
        args.output_report.parent.mkdir(parents=True, exist_ok=True)
        report = {"status": "rejected", "error": str(exc)[:1600], "production_asset_approved": False}
        args.output_report.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
        print(json.dumps(report, ensure_ascii=False))
        return 2


if __name__ == "__main__":
    raise SystemExit(main())
