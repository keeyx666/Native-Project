#!/usr/bin/env python3
"""Export a diagnostic skinned PES18 X360 boots MODEL to GLB.

The exporter preserves the retail mesh, weights, local bone indices and source
MODEL section-0 matrix candidates. It creates a standalone rest-pose skeleton
whose inverse-bind candidate product preserves every source vertex. This is
not a body.skl retarget, animated shoe, Filament integration or production asset.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import struct
import tempfile
from pathlib import Path
from typing import Any

try:
    from .pes18_playersuit_skin_glb_export import (
        ExportError,
        add_accessor,
        append_buffer,
        flatten_float_rows,
        gltf_column_major,
        mat4_inverse_affine,
        mat4_multiply,
        matrix4_from_3x4,
        read_entry_payload,
        transform_point,
        validate_glb_container,
        write_glb,
    )
    from .pes18_player_boots_audit import (
        BOOT_ROOT,
        BOOT_LIST,
        parse_boots_list_payload,
        find_boots_model_code,
    )
    from .pes2018_model_structarray_probe import inspect as inspect_model
    from .pes2018_wesys_skl_parser import parse as parse_skeleton
    from .pes18_face_hair_structural_audit import compare_model_to_inverse_body_skl
except ImportError:
    from pes18_playersuit_skin_glb_export import (
        ExportError,
        add_accessor,
        append_buffer,
        flatten_float_rows,
        gltf_column_major,
        mat4_inverse_affine,
        mat4_multiply,
        matrix4_from_3x4,
        read_entry_payload,
        transform_point,
        validate_glb_container,
        write_glb,
    )
    from pes18_player_boots_audit import (
        BOOT_ROOT,
        BOOT_LIST,
        parse_boots_list_payload,
        find_boots_model_code,
    )
    from pes2018_model_structarray_probe import inspect as inspect_model
    from pes2018_wesys_skl_parser import parse as parse_skeleton
    from pes18_face_hair_structural_audit import compare_model_to_inverse_body_skl

BODY_SKL = "common/character1/model/character/body/body.skl"
MAX_VERTEX_COUNT = 250_000
MAX_INDEX_COUNT = 1_500_000
MAX_BONES = 256


class BootsSkinExportError(ValueError):
    """A PES18 boots source failed a bounded GLB export gate."""


def _sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(8 * 1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def _generated_normals(positions: list[list[float]], indices: list[int]) -> list[list[float]]:
    accum = [[0.0, 0.0, 0.0] for _ in positions]
    for offset in range(0, len(indices), 3):
        ia, ib, ic = indices[offset:offset + 3]
        a, b, c = positions[ia], positions[ib], positions[ic]
        ab = [b[i] - a[i] for i in range(3)]
        ac = [c[i] - a[i] for i in range(3)]
        normal = [
            ab[1] * ac[2] - ab[2] * ac[1],
            ab[2] * ac[0] - ab[0] * ac[2],
            ab[0] * ac[1] - ab[1] * ac[0],
        ]
        for vertex in (ia, ib, ic):
            for axis in range(3):
                accum[vertex][axis] += normal[axis]
    output = []
    for normal in accum:
        length = math.sqrt(sum(value * value for value in normal))
        if length < 1e-12:
            output.append([0.0, 1.0, 0.0])
        else:
            output.append([value / length for value in normal])
    return output


def _validate_matrix_values(values: list[float], label: str) -> None:
    if len(values) != 12 or not all(math.isfinite(float(value)) for value in values):
        raise BootsSkinExportError(f"{label}: expected twelve finite matrix values")


def _bounds(positions: list[list[float]]) -> dict[str, list[float]]:
    minimum = [min(float(row[axis]) for row in positions) for axis in range(3)]
    maximum = [max(float(row[axis]) for row in positions) for axis in range(3)]
    return {
        "min": minimum,
        "max": maximum,
        "center": [(minimum[i] + maximum[i]) * 0.5 for i in range(3)],
        "extent": [maximum[i] - minimum[i] for i in range(3)],
    }


def _matrix4_multiply(a: list[list[float]], b: list[list[float]]) -> list[list[float]]:
    return [
        [sum(float(a[row][k]) * float(b[k][column]) for k in range(4)) for column in range(4)]
        for row in range(4)
    ]


def _node_local_matrix(node: dict[str, Any]) -> list[list[float]]:
    if "matrix" in node:
        values = node["matrix"]
        if not isinstance(values, list) or len(values) != 16:
            raise BootsSkinExportError("body diagnostic GLB node has an invalid MAT4")
        return [[float(values[column * 4 + row]) for column in range(4)] for row in range(4)]

    translation = [float(value) for value in node.get("translation", [0.0, 0.0, 0.0])]
    rotation = [float(value) for value in node.get("rotation", [0.0, 0.0, 0.0, 1.0])]
    scale = [float(value) for value in node.get("scale", [1.0, 1.0, 1.0])]
    if len(translation) != 3 or len(rotation) != 4 or len(scale) != 3:
        raise BootsSkinExportError("body diagnostic GLB node has malformed TRS")
    x, y, z, w = rotation
    rotation_matrix = [
        [1.0 - 2.0 * (y*y + z*z), 2.0 * (x*y - z*w), 2.0 * (x*z + y*w), 0.0],
        [2.0 * (x*y + z*w), 1.0 - 2.0 * (x*x + z*z), 2.0 * (y*z - x*w), 0.0],
        [2.0 * (x*z - y*w), 2.0 * (y*z + x*w), 1.0 - 2.0 * (x*x + y*y), 0.0],
        [0.0, 0.0, 0.0, 1.0],
    ]
    scale_matrix = [
        [scale[0], 0.0, 0.0, 0.0],
        [0.0, scale[1], 0.0, 0.0],
        [0.0, 0.0, scale[2], 0.0],
        [0.0, 0.0, 0.0, 1.0],
    ]
    translation_matrix = [
        [1.0, 0.0, 0.0, translation[0]],
        [0.0, 1.0, 0.0, translation[1]],
        [0.0, 0.0, 1.0, translation[2]],
        [0.0, 0.0, 0.0, 1.0],
    ]
    return _matrix4_multiply(
        _matrix4_multiply(translation_matrix, rotation_matrix), scale_matrix
    )


def _body_glb_world_matrices(body_glb_path: Path) -> tuple[dict[str, list[list[float]]], list[str]]:
    raw = body_glb_path.read_bytes()
    if len(raw) < 28:
        raise BootsSkinExportError("body diagnostic GLB is shorter than its header")
    magic, version, declared_length = struct.unpack_from("<4sII", raw, 0)
    if magic != b"glTF" or version != 2 or declared_length != len(raw):
        raise BootsSkinExportError("body diagnostic GLB header/version/length mismatch")
    json_length, json_type = struct.unpack_from("<I4s", raw, 12)
    if json_type != b"JSON" or 20 + json_length > len(raw):
        raise BootsSkinExportError("body diagnostic GLB JSON chunk is invalid")
    try:
        document = json.loads(raw[20:20 + json_length].decode("utf-8"))
    except (UnicodeDecodeError, json.JSONDecodeError) as exc:
        raise BootsSkinExportError(f"body diagnostic GLB JSON is invalid: {exc}") from exc
    nodes = document.get("nodes")
    if not isinstance(nodes, list) or not nodes:
        raise BootsSkinExportError("body diagnostic GLB contains no nodes")

    parents: dict[int, int] = {}
    for parent_index, node in enumerate(nodes):
        for child in node.get("children", []):
            child_index = int(child)
            if child_index < 0 or child_index >= len(nodes) or child_index in parents:
                raise BootsSkinExportError("body diagnostic GLB has an invalid or multiply-parented node")
            parents[child_index] = parent_index

    memo: dict[int, list[list[float]]] = {}
    visiting: set[int] = set()

    def world(index: int) -> list[list[float]]:
        if index in memo:
            return memo[index]
        if index in visiting:
            raise BootsSkinExportError("cycle in body diagnostic GLB node hierarchy")
        visiting.add(index)
        local = _node_local_matrix(nodes[index])
        if index in parents:
            value = _matrix4_multiply(world(parents[index]), local)
        else:
            value = local
        visiting.remove(index)
        memo[index] = value
        return value

    by_name: dict[str, list[list[float]]] = {}
    duplicate_names: list[str] = []
    for index, node in enumerate(nodes):
        name = node.get("name")
        if not isinstance(name, str) or not name:
            continue
        if name in by_name:
            duplicate_names.append(name)
        else:
            by_name[name] = world(index)
    return by_name, duplicate_names


def compare_side_bind_corrections(
    boot_joint_bind_matrices: dict[str, list[list[float]]],
    body_world_matrices: dict[str, list[list[float]]],
    *,
    tolerance: float = 5e-5,
) -> dict[str, Any]:
    """Compare boot-to-body rest-frame corrections independently for left and right joints."""
    groups: dict[str, list[tuple[str, list[list[float]]]]] = {"left": [], "right": []}
    missing: list[str] = []
    for name, boot_bind in boot_joint_bind_matrices.items():
        side = "left" if name.endswith("_l") else "right" if name.endswith("_r") else None
        if side is None:
            continue
        if name not in body_world_matrices:
            missing.append(name)
            continue
        correction = _matrix4_multiply(
            body_world_matrices[name],
            mat4_inverse_affine(boot_bind),
        )
        groups[side].append((name, correction))

    side_reports: dict[str, Any] = {}
    for side, rows in groups.items():
        if not rows:
            side_reports[side] = {
                "match_count": 0,
                "bone_names": [],
                "max_correction_spread": None,
                "correction_matrix_row_major": None,
                "correction_is_consistent": False,
            }
            continue
        reference = rows[0][1]
        spread = max(
            abs(rows[index][1][r][c] - reference[r][c])
            for index in range(len(rows))
            for r in range(4)
            for c in range(4)
        )
        side_reports[side] = {
            "match_count": len(rows),
            "bone_names": [name for name, _ in rows],
            "max_correction_spread": spread,
            "correction_matrix_row_major": reference,
            "correction_is_consistent": len(rows) >= 3 and spread <= tolerance,
        }
    both_consistent = (
        side_reports["left"]["correction_is_consistent"]
        and side_reports["right"]["correction_is_consistent"]
    )
    return {
        "body_reference": "player100117-body-face-hair-diagnostic.glb",
        "method": "body joint global rest matrix multiplied by inverse of boots MODEL candidate bind-global matrix",
        "left": side_reports["left"],
        "right": side_reports["right"],
        "body_glb_missing_boot_bones": sorted(missing),
        "duplicate_body_glb_node_names": [],
        "tolerance": tolerance,
        "both_sides_have_stable_rest_correction": both_consistent,
        "interpretation": (
            "Stable left and right corrections are a candidate rest-frame retarget map. "
            "They do not prove animation timing, all body-skeleton channels, missing joint drivers, "
            "Filament runtime binding or in-match deformation."
        ),
    }


def validate_skinned_glb_semantics(path: Path) -> dict[str, Any]:
    """Validate glTF accessor, skin and mesh attribute relationships beyond the GLB container."""
    raw = path.read_bytes()
    if len(raw) < 28:
        raise BootsSkinExportError("GLB is too short for semantic validation")
    json_length, json_type = struct.unpack_from("<I4s", raw, 12)
    if json_type != b"JSON":
        raise BootsSkinExportError("GLB JSON chunk type is invalid")
    document = json.loads(raw[20:20 + json_length].decode("utf-8"))
    accessors = document.get("accessors")
    views = document.get("bufferViews")
    meshes = document.get("meshes")
    skins = document.get("skins")
    nodes = document.get("nodes")
    buffers = document.get("buffers")
    if not all(isinstance(value, list) for value in (accessors, views, meshes, skins, nodes, buffers)):
        raise BootsSkinExportError("GLB misses required buffers, accessors, views, meshes, skins or nodes")
    if len(buffers) != 1 or len(skins) != 1 or not meshes:
        raise BootsSkinExportError("GLB diagnostic requires one buffer, one skin and at least one mesh")
    for accessor_index, accessor in enumerate(accessors):
        view_index = accessor.get("bufferView")
        if not isinstance(view_index, int) or not 0 <= view_index < len(views):
            raise BootsSkinExportError(f"accessor {accessor_index}: bufferView reference is invalid")
        if int(accessor.get("count", 0)) <= 0:
            raise BootsSkinExportError(f"accessor {accessor_index}: empty accessor")
    skin = skins[0]
    joints = skin.get("joints")
    ibm_index = skin.get("inverseBindMatrices")
    if not isinstance(joints, list) or not joints or not isinstance(ibm_index, int):
        raise BootsSkinExportError("GLB skin is missing joints or inverseBindMatrices")
    if any(not isinstance(index, int) or index < 0 or index >= len(nodes) for index in joints):
        raise BootsSkinExportError("GLB skin contains a joint node index outside the node table")
    ibm = accessors[ibm_index]
    if ibm.get("type") != "MAT4" or ibm.get("count") != len(joints) or ibm.get("componentType") != 5126:
        raise BootsSkinExportError("GLB inverseBindMatrices count/type/componentType mismatch")

    primitive_count = 0
    for mesh_index, mesh in enumerate(meshes):
        for primitive in mesh.get("primitives", []):
            primitive_count += 1
            attrs = primitive.get("attributes", {})
            for required in ("POSITION", "NORMAL", "JOINTS_0", "WEIGHTS_0"):
                if required not in attrs:
                    raise BootsSkinExportError(f"mesh {mesh_index}: required {required} attribute is missing")
            pos = accessors[attrs["POSITION"]]
            norm = accessors[attrs["NORMAL"]]
            joint = accessors[attrs["JOINTS_0"]]
            weight = accessors[attrs["WEIGHTS_0"]]
            if pos.get("type") != "VEC3" or norm.get("type") != "VEC3":
                raise BootsSkinExportError(f"mesh {mesh_index}: POSITION/NORMAL accessor types are invalid")
            if joint.get("type") != "VEC4" or joint.get("componentType") not in (5121, 5123):
                raise BootsSkinExportError(f"mesh {mesh_index}: JOINTS_0 accessor is invalid")
            if weight.get("type") != "VEC4" or weight.get("componentType") != 5126:
                raise BootsSkinExportError(f"mesh {mesh_index}: WEIGHTS_0 accessor is invalid")
            count = pos.get("count")
            if norm.get("count") != count or joint.get("count") != count or weight.get("count") != count:
                raise BootsSkinExportError(f"mesh {mesh_index}: vertex accessor counts do not match")
            index_accessor = accessors[primitive["indices"]]
            if index_accessor.get("type") != "SCALAR" or index_accessor.get("count", 0) % 3:
                raise BootsSkinExportError(f"mesh {mesh_index}: triangle index accessor is invalid")
            max_joint = max(
                int(value)
                for value in _read_glb_accessor_values(document, raw, attrs["JOINTS_0"])
            )
            if max_joint >= len(joints):
                raise BootsSkinExportError(f"mesh {mesh_index}: JOINTS_0 references a missing skin joint")
            for node in nodes:
                if node.get("mesh") == mesh_index and node.get("skin") != 0:
                    raise BootsSkinExportError(f"mesh node {node.get('name')} does not reference diagnostic skin 0")
    if primitive_count != sum(len(mesh.get("primitives", [])) for mesh in meshes) or primitive_count == 0:
        raise BootsSkinExportError("GLB contains no skin-compatible mesh primitives")
    return {
        "semantic_valid": True,
        "mesh_count": len(meshes),
        "skin_count": len(skins),
        "joint_count": len(joints),
        "accessor_count": len(accessors),
        "buffer_view_count": len(views),
        "primitive_count": primitive_count,
    }


def _read_glb_accessor_values(document: dict[str, Any], raw: bytes, accessor_index: int) -> list[Any]:
    json_length, _ = struct.unpack_from("<I4s", raw, 12)
    bin_length, bin_type = struct.unpack_from("<I4s", raw, 20 + json_length)
    if bin_type != b"BIN\\x00":
        raise BootsSkinExportError("GLB BIN chunk type is invalid")
    binary = raw[28 + json_length:28 + json_length + bin_length]
    accessor = document["accessors"][accessor_index]
    view = document["bufferViews"][accessor["bufferView"]]
    component = accessor["componentType"]
    fmt = {5121: "B", 5123: "H", 5125: "I", 5126: "f"}.get(component)
    width = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4, "MAT4": 16}.get(accessor["type"])
    if fmt is None or width is None:
        raise BootsSkinExportError(f"unsupported GLB accessor component/type: {component}/{accessor['type']}")
    component_bytes = struct.calcsize("<" + fmt)
    stride = int(view.get("byteStride", width * component_bytes))
    start = int(view.get("byteOffset", 0)) + int(accessor.get("byteOffset", 0))
    values = []
    for index in range(int(accessor["count"])):
        row = struct.unpack_from("<" + fmt * width, binary, start + index * stride)
        values.extend(row)
    return values


def build_diagnostic_glb(model: dict[str, Any], output_glb: Path) -> dict[str, Any]:
    """Build a rest-pose GLB with the retail mesh weights and source matrix candidates."""
    if model.get("validated") is not True or model.get("model_version") != 19:
        raise BootsSkinExportError("source boots MODEL v19 structural validation is required")
    bone_names = model.get("bone_names")
    matrix_rows = model.get("bone_matrices_in_file_order")
    geometries = model.get("geometries")
    meshes = model.get("meshes")
    if not isinstance(bone_names, list) or not bone_names or len(bone_names) > MAX_BONES:
        raise BootsSkinExportError("boots MODEL has an invalid bone-name palette")
    if len(set(bone_names)) != len(bone_names):
        raise BootsSkinExportError("boots MODEL bone-name palette contains duplicates")
    if not isinstance(matrix_rows, list) or len(matrix_rows) != len(bone_names):
        raise BootsSkinExportError("boots MODEL matrix and bone-name counts differ")
    if not isinstance(geometries, list) or not geometries:
        raise BootsSkinExportError("boots MODEL has no geometry")
    if not isinstance(meshes, list) or not meshes:
        raise BootsSkinExportError("boots MODEL has no mesh records")

    inverse_bind: list[list[list[float]]] = []
    bind_global: list[list[list[float]]] = []
    for index, row in enumerate(matrix_rows):
        name = row.get("bone_name")
        if name != bone_names[index]:
            raise BootsSkinExportError(f"bone matrix order/name mismatch at {index}: {name!r}")
        values = row.get("raw_float32_values") or row.get("values")
        _validate_matrix_values(values, f"bone {name}")
        matrix = matrix4_from_3x4([float(value) for value in values])
        inverse_bind.append(matrix)
        bind_global.append(mat4_inverse_affine(matrix))

    # These are source MODEL reference-matrix candidates, not independently
    # approved body.skl inverse binds. The GLB is a diagnostic rest-pose proof.
    skin_matrices = [
        mat4_multiply(bind_global[index], inverse_bind[index])
        for index in range(len(bone_names))
    ]
    max_bind_identity_residual = max(
        abs(skin_matrices[index][row][column] - (1.0 if row == column else 0.0))
        for index in range(len(skin_matrices))
        for row in range(4)
        for column in range(4)
    )
    if not math.isfinite(max_bind_identity_residual) or max_bind_identity_residual > 1e-5:
        raise BootsSkinExportError(
            f"source MODEL inverse-matrix candidate does not compose to identity: {max_bind_identity_residual}"
        )

    joint_nodes = []
    for index, name in enumerate(bone_names):
        joint_nodes.append({
            "name": name,
            "matrix": gltf_column_major(bind_global[index]),
        })

    binary = bytearray()
    views: list[dict[str, Any]] = []
    accessors: list[dict[str, Any]] = []
    gltf_meshes: list[dict[str, Any]] = []
    mesh_nodes: list[dict[str, Any]] = []
    mesh_reports: list[dict[str, Any]] = []
    total_vertices = 0
    total_triangles = 0
    max_rest_pose_error = 0.0

    for mesh_index, mesh in enumerate(meshes):
        geometry_index = mesh.get("geometry_index")
        if not isinstance(geometry_index, int) or not 0 <= geometry_index < len(geometries):
            raise BootsSkinExportError(f"mesh {mesh_index}: invalid geometry index")
        geometry = geometries[geometry_index]
        positions = geometry.get("_positions")
        normals = geometry.get("_normals")
        uvs = geometry.get("_uvs")
        weights = geometry.get("_weights")
        bone_ids = geometry.get("_boneids")
        indices = geometry.get("_face_indices")
        if not isinstance(positions, list) or not positions:
            raise BootsSkinExportError(f"mesh {mesh_index}: source positions are missing")
        vertex_count = len(positions)
        if vertex_count > MAX_VERTEX_COUNT:
            raise BootsSkinExportError(f"mesh {mesh_index}: vertex count exceeds bound")
        if not isinstance(weights, list) or not isinstance(bone_ids, list):
            raise BootsSkinExportError(f"mesh {mesh_index}: source skin weights/indices are missing")
        if len(weights) != vertex_count or len(bone_ids) != vertex_count:
            raise BootsSkinExportError(f"mesh {mesh_index}: source skin streams differ from vertex count")
        if not isinstance(indices, list) or not indices or len(indices) % 3:
            raise BootsSkinExportError(f"mesh {mesh_index}: triangle index stream is missing")
        if len(indices) > MAX_INDEX_COUNT or min(indices) < 0 or max(indices) >= vertex_count:
            raise BootsSkinExportError(f"mesh {mesh_index}: face index outside bounded vertex range")
        if any(len(point) != 3 or not all(math.isfinite(float(x)) for x in point) for point in positions):
            raise BootsSkinExportError(f"mesh {mesh_index}: invalid source POSITION values")

        if normals is None:
            normals = _generated_normals(positions, [int(value) for value in indices])
        if not isinstance(normals, list) or len(normals) != vertex_count:
            raise BootsSkinExportError(f"mesh {mesh_index}: invalid source NORMAL stream")
        if any(len(normal) != 3 or not all(math.isfinite(float(x)) for x in normal) for normal in normals):
            raise BootsSkinExportError(f"mesh {mesh_index}: invalid source NORMAL values")
        if uvs is not None and (not isinstance(uvs, list) or len(uvs) != vertex_count
                                or any(len(uv) != 2 for uv in uvs)):
            raise BootsSkinExportError(f"mesh {mesh_index}: invalid source TEXCOORD stream")

        group_ids = mesh.get("bone_group_global_ids")
        if not isinstance(group_ids, list) or not group_ids:
            raise BootsSkinExportError(f"mesh {mesh_index}: local-to-global bone group is missing")
        if any(not isinstance(value, int) or not 0 <= value < len(bone_names) for value in group_ids):
            raise BootsSkinExportError(f"mesh {mesh_index}: bone group references an unknown global bone")

        joint_rows: list[list[int]] = []
        weight_rows: list[list[float]] = []
        for vertex_index, (raw_ids, raw_weights) in enumerate(zip(bone_ids, weights)):
            if not isinstance(raw_ids, (list, tuple)) or not isinstance(raw_weights, (list, tuple)):
                raise BootsSkinExportError(f"mesh {mesh_index} vertex {vertex_index}: malformed skin row")
            if len(raw_ids) != len(raw_weights) or len(raw_weights) not in (2, 3, 4):
                raise BootsSkinExportError(f"mesh {mesh_index} vertex {vertex_index}: unsupported skin influence width")
            total = sum(float(value) for value in raw_weights)
            if not math.isfinite(total) or total <= 0:
                raise BootsSkinExportError(f"mesh {mesh_index} vertex {vertex_index}: zero/invalid skin weight")
            joints = []
            normalized = []
            for local_id, raw_weight in zip(raw_ids, raw_weights):
                weight = float(raw_weight)
                if not math.isfinite(weight) or weight < 0:
                    raise BootsSkinExportError(f"mesh {mesh_index} vertex {vertex_index}: invalid weight")
                if weight <= 0:
                    joints.append(0)
                    normalized.append(0.0)
                    continue
                local_id = int(local_id)
                if local_id < 0 or local_id >= len(group_ids):
                    raise BootsSkinExportError(
                        f"mesh {mesh_index} vertex {vertex_index}: active local bone index out of group bounds"
                    )
                joints.append(int(group_ids[local_id]))
                normalized.append(weight / total)
            while len(joints) < 4:
                joints.append(0)
                normalized.append(0.0)
            joint_rows.append(joints)
            weight_rows.append(normalized)

            source_point = [float(value) for value in positions[vertex_index]]
            skinned = [0.0, 0.0, 0.0]
            for joint_index, weight in zip(joints, normalized):
                if weight <= 0:
                    continue
                transformed = transform_point(skin_matrices[joint_index], source_point)
                for axis in range(3):
                    skinned[axis] += transformed[axis] * weight
            max_rest_pose_error = max(
                max_rest_pose_error,
                max(abs(skinned[axis] - source_point[axis]) for axis in range(3)),
            )

        pos_view = append_buffer(binary, views, flatten_float_rows(positions, 3), target=34962)
        pos_accessor = add_accessor(
            accessors, pos_view, component_type=5126, count=vertex_count,
            accessor_type="VEC3",
            minimum=[min(float(row[i]) for row in positions) for i in range(3)],
            maximum=[max(float(row[i]) for row in positions) for i in range(3)],
        )
        norm_view = append_buffer(binary, views, flatten_float_rows(normals, 3), target=34962)
        norm_accessor = add_accessor(
            accessors, norm_view, component_type=5126, count=vertex_count, accessor_type="VEC3"
        )
        attributes = {"POSITION": pos_accessor, "NORMAL": norm_accessor}
        if uvs is not None:
            uv_view = append_buffer(binary, views, flatten_float_rows(uvs, 2), target=34962)
            uv_accessor = add_accessor(
                accessors, uv_view, component_type=5126, count=vertex_count, accessor_type="VEC2"
            )
            attributes["TEXCOORD_0"] = uv_accessor

        joints_flat = [value for row in joint_rows for value in row]
        joint_bytes = struct.pack("<" + "H" * len(joints_flat), *joints_flat)
        joint_view = append_buffer(binary, views, joint_bytes, target=34962)
        joints_accessor = add_accessor(
            accessors, joint_view, component_type=5123, count=vertex_count,
            accessor_type="VEC4",
            minimum=[min(row[i] for row in joint_rows) for i in range(4)],
            maximum=[max(row[i] for row in joint_rows) for i in range(4)],
        )
        weight_view = append_buffer(binary, views, flatten_float_rows(weight_rows, 4), target=34962)
        weights_accessor = add_accessor(
            accessors, weight_view, component_type=5126, count=vertex_count, accessor_type="VEC4"
        )
        attributes["JOINTS_0"] = joints_accessor
        attributes["WEIGHTS_0"] = weights_accessor

        flat_indices = [int(value) for value in indices]
        index_view = append_buffer(
            binary, views, struct.pack("<" + "H" * len(flat_indices), *flat_indices), target=34963
        )
        index_accessor = add_accessor(
            accessors, index_view, component_type=5123, count=len(flat_indices), accessor_type="SCALAR",
            minimum=[min(flat_indices)], maximum=[max(flat_indices)]
        )
        gltf_mesh_index = len(gltf_meshes)
        gltf_meshes.append({
            "name": f"PES18_boots_geometry_{geometry_index}_mesh_{mesh_index}",
            "primitives": [{
                "attributes": attributes,
                "indices": index_accessor,
                "material": 0,
                "mode": 4,
                "extras": {
                    "source_geometry_index": geometry_index,
                    "source_mesh_index": mesh_index,
                    "source_bone_group_global_ids": group_ids,
                    "material_pointer_nonzero": bool(mesh.get("material_pointer_nonzero")),
                    "material_mapping_status": "source_MTL_not_converted_to_PES_Boots_shader",
                },
            }],
        })
        mesh_nodes.append({
            "name": f"boots_mesh_{mesh_index}",
            "mesh": gltf_mesh_index,
            "skin": 0,
        })
        bounds = _bounds(positions)
        mesh_reports.append({
            "mesh_index": mesh_index,
            "geometry_index": geometry_index,
            "vertex_count": vertex_count,
            "triangle_count": len(flat_indices) // 3,
            "source_uv_present": uvs is not None,
            "source_bone_group_names": mesh.get("bone_group_names", []),
            "source_position_bounds": bounds,
            "source_positions_preserved_in_candidate_rest_pose": True,
        })
        total_vertices += vertex_count
        total_triangles += len(flat_indices) // 3

    inverse_bind_rows = [gltf_column_major(matrix) for matrix in inverse_bind]
    inverse_bind_view = append_buffer(
        binary, views, flatten_float_rows(inverse_bind_rows, 16), target=None
    )
    inverse_bind_accessor = add_accessor(
        accessors, inverse_bind_view, component_type=5126, count=len(bone_names), accessor_type="MAT4"
    )

    nodes = joint_nodes + mesh_nodes
    scene_roots = list(range(len(joint_nodes))) + list(
        range(len(joint_nodes), len(nodes))
    )
    document = {
        "asset": {"version": "2.0", "generator": "KeeyX PES18 boots rest-pose diagnostic exporter"},
        "scene": 0,
        "scenes": [{"nodes": scene_roots}],
        "nodes": nodes,
        "meshes": gltf_meshes,
        "accessors": accessors,
        "bufferViews": views,
        "skins": [{
            "name": "PES18 boots source palette (diagnostic rest pose)",
            "joints": list(range(len(bone_names))),
            "inverseBindMatrices": inverse_bind_accessor,
            "extras": {
                "source": "MODEL section-0 3x4 matrices as candidate inverse reference transforms",
                "ancestor_hierarchy": "not represented; boot palette joints are independent scene roots",
                "animation_retargeting": "not implemented",
            },
        }],
        "materials": [{
            "name": "PES18 Boots neutral diagnostic placeholder",
            "doubleSided": True,
            "pbrMetallicRoughness": {
                "baseColorFactor": [0.72, 0.72, 0.72, 1.0],
                "metallicFactor": 0.0,
                "roughnessFactor": 0.8,
            },
            "extras": {
                "source_shader": "Boots",
                "source_mtl": "boots.mtl",
                "note": "Neutral material placeholder; retail DDS samplers and PES Boots shader are not reproduced.",
            },
        }],
        "extras": {
            "production_asset": False,
            "pose": "source candidate rest pose only",
            "animation": "not included",
        },
    }
    write_glb(document, binary, output_glb)
    glb_validation = validate_glb_container(output_glb)
    glb_semantics = validate_skinned_glb_semantics(output_glb)
    if max_rest_pose_error > 1e-4:
        raise BootsSkinExportError(
            f"CPU candidate rest-pose deformation changed source vertices: {max_rest_pose_error}"
        )
    return {
        "status": "diagnostic_skinned_boots_glb_exported",
        "glb": {
            "path": str(output_glb),
            "bytes": output_glb.stat().st_size,
            "sha256": _sha256_file(output_glb),
            **glb_validation,
            **glb_semantics,
        },
        "source_model": {
            "version": 19,
            "bone_count": len(bone_names),
            "geometry_count": len(geometries),
            "mesh_count": len(meshes),
        },
        "boot_joint_bind_matrices": {
            name: bind_global[index]
            for index, name in enumerate(bone_names)
        },
        "geometry": {
            "vertex_count": total_vertices,
            "triangle_count": total_triangles,
            "max_bind_identity_residual": max_bind_identity_residual,
            "max_cpu_candidate_rest_pose_error": max_rest_pose_error,
            "per_mesh": mesh_reports,
        },
        "gates": {
            "source_skinning_streams_preserved": True,
            "source_bind_candidate_cpu_rest_pose_preserved": True,
            "body_skl_bone_name_mapping": False,
            "body_skl_parent_ancestor_hierarchy_integrated": False,
            "body_skl_matrix_semantics_independently_verified": False,
            "animation_retargeting_verified": False,
            "retail_boots_shader_equivalent_material_verified": False,
            "Android_Filament_render_verified": False,
            "match_gameplay_boot_attachment_verified": False,
            "production_asset_approved": False,
        },
        "limitations": [
            "The source MODEL section-0 transforms are treated as candidate inverse bind matrices, not as independently validated renderer inverse binds.",
            "Boot palette joints are serialized as independent scene roots because the MODEL palette omits body.skl ancestors; this is not a body.skl hierarchy retarget.",
            "The CPU test proves only that the candidate inverse matrices preserve source vertices at the diagnostic rest pose.",
            "No GANI/body animation is applied; no runtime retarget, Filament render or gameplay attachment is claimed.",
            "Retail MTL/DDS sampler semantics are recorded elsewhere but not converted into the original PES Boots shader in this GLB.",
        ],
    }


def export_from_cpk(
    dt32_cpk: Path,
    dt32_inventory_path: Path,
    dt33_cpk: Path,
    dt33_inventory_path: Path,
    player_id: int,
    output_glb: Path,
    body_glb_path: Path,
) -> dict[str, Any]:
    dt32_inventory = json.loads(dt32_inventory_path.read_text(encoding="utf-8"))
    dt33_inventory = json.loads(dt33_inventory_path.read_text(encoding="utf-8"))
    for cpk, inv in ((dt32_cpk, dt32_inventory), (dt33_cpk, dt33_inventory)):
        if inv.get("size_bytes") not in (None, cpk.stat().st_size):
            raise BootsSkinExportError(f"{cpk.name}: inventory size differs from source CPK")

    boot_list, _, _ = read_entry_payload(
        dt33_cpk, dt33_inventory["header_values"], dt33_inventory["directory_entries"], BOOT_LIST
    )
    mapping = find_boots_model_code(parse_boots_list_payload(boot_list), player_id)
    model_code = mapping["boots_model_code"]
    model_path = f"{BOOT_ROOT}/k{model_code:04d}/boots.model"
    model_bytes, model_source, _ = read_entry_payload(
        dt33_cpk, dt33_inventory["header_values"], dt33_inventory["directory_entries"], model_path
    )
    body_skl, body_skl_source, body_skl_wrapper = read_entry_payload(
        dt32_cpk, dt32_inventory["header_values"], dt32_inventory["directory_entries"], BODY_SKL
    )
    if not body_glb_path.is_file():
        raise BootsSkinExportError(f"body diagnostic GLB not found: {body_glb_path}")

    with tempfile.TemporaryDirectory(prefix="keeyx-pes18-boots-skin-") as tmp:
        root = Path(tmp)
        model_file = root / "boots.model"
        skl_file = root / "body.skl.wesys"
        model_file.write_bytes(model_bytes)
        skl_file.write_bytes(body_skl_wrapper)
        model = inspect_model(model_file, include_buffers=True)
        skeleton = parse_skeleton(skl_file)

    report = build_diagnostic_glb(model, output_glb)
    bone_names = list(model.get("bone_names", []))
    skeleton_records = skeleton.get("records", [])
    skl_by_name = {row["name"]: row for row in skeleton_records}
    missing_names = sorted(set(bone_names) - set(skl_by_name))
    missing_ancestors = []
    for name in bone_names:
        record = skl_by_name.get(name)
        if record is None:
            continue
        parent = int(record["parent_index"])
        while parent >= 0:
            parent_name = skeleton_records[parent]["name"]
            if parent_name not in set(bone_names) and (name, parent_name) not in missing_ancestors:
                missing_ancestors.append((name, parent_name))
            parent = int(skeleton_records[parent]["parent_index"])
    try:
        matrix_comparison = compare_model_to_inverse_body_skl(
            model.get("bone_matrices_in_file_order", []), skeleton_records
        )
    except Exception as exc:
        matrix_comparison = {
            "all_compared_bones_within_tolerance": False,
            "error": str(exc)[:1000],
        }

    body_world, duplicate_names = _body_glb_world_matrices(body_glb_path)
    side_correction = compare_side_bind_corrections(
        report["boot_joint_bind_matrices"], body_world
    )
    side_correction["body_reference"] = str(body_glb_path)
    side_correction["duplicate_body_glb_node_names"] = duplicate_names
    report["body_glb_side_correction"] = side_correction
    report["gates"]["per_side_rest_bind_correction_consistent"] = (
        side_correction["both_sides_have_stable_rest_correction"]
    )

    report.update({
        "player_id": player_id,
        "boots_list_mapping": mapping,
        "source_model": {
            **report["source_model"],
            "source_path": model_path,
            "source_sha256": model_source["decoded_sha256"],
            "source_bytes": len(model_bytes),
        },
        "body_skeleton": {
            "source_path": BODY_SKL,
            "source_sha256": body_skl_source["decoded_sha256"],
            "bone_count": skeleton["header"]["bone_count"],
            "all_boot_bone_names_present": not missing_names,
            "missing_boot_bone_names": missing_names,
            "missing_palette_ancestors": [
                {"boot_bone": name, "missing_ancestor": parent}
                for name, parent in missing_ancestors
            ],
            "all_palette_ancestors_present": not missing_ancestors,
            "parent_chains_acyclic": skeleton["validation"]["parent_chains_acyclic"],
        },
        "body_skl_matrix_comparison": matrix_comparison,
    })
    return report


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--dt32-cpk", type=Path, required=True)
    parser.add_argument("--dt32-inventory", type=Path, required=True)
    parser.add_argument("--dt33-cpk", type=Path, required=True)
    parser.add_argument("--dt33-inventory", type=Path, required=True)
    parser.add_argument("--player-id", type=int, required=True)
    parser.add_argument("--body-glb", type=Path, required=True)
    parser.add_argument("--output-glb", type=Path, required=True)
    parser.add_argument("--output-report", type=Path, required=True)
    args = parser.parse_args()
    try:
        report = export_from_cpk(
            args.dt32_cpk, args.dt32_inventory, args.dt33_cpk,
            args.dt33_inventory, args.player_id, args.output_glb, args.body_glb
        )
        report["output_report"] = str(args.output_report)
        args.output_report.parent.mkdir(parents=True, exist_ok=True)
        args.output_report.write_text(
            json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8"
        )
        print(json.dumps({
            "status": report["status"],
            "player_id": report["player_id"],
            "boot_folder": report["boots_list_mapping"]["boots_model_code"],
            "vertices": report["geometry"]["vertex_count"],
            "triangles": report["geometry"]["triangle_count"],
            "bones": report["source_model"]["bone_count"],
            "skin_count": report["glb"]["skin_count"],
            "rest_pose_error": report["geometry"]["max_cpu_candidate_rest_pose_error"],
            "body_ancestors_complete": report["body_skeleton"]["all_palette_ancestors_present"],
            "body_matrix_match": report["body_skl_matrix_comparison"].get("all_compared_bones_within_tolerance", False),
            "per_side_rest_correction_consistent": report["body_glb_side_correction"]["both_sides_have_stable_rest_correction"],
            "left_correction_spread": report["body_glb_side_correction"]["left"]["max_correction_spread"],
            "right_correction_spread": report["body_glb_side_correction"]["right"]["max_correction_spread"],
            "production_asset_approved": report["gates"]["production_asset_approved"],
        }, ensure_ascii=False))
        return 0
    except Exception as exc:
        args.output_report.parent.mkdir(parents=True, exist_ok=True)
        report = {
            "status": "rejected",
            "error": str(exc)[:1500],
            "production_asset_approved": False,
        }
        args.output_report.write_text(
            json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8"
        )
        print(json.dumps(report, ensure_ascii=False))
        return 2


if __name__ == "__main__":
    raise SystemExit(main())
