#!/usr/bin/env python3
"""Export a diagnostic skinned GLB from one exact PES18 X360 MODEL + SKL pair.

This is a forensic rest-pose export only. It uses MODEL section-0 3x4 matrices
as candidate inverse-bind matrices, validates the same-name numeric relation
to the body SKL, derives local node matrices from the SKL parent table, and
checks CPU rest-pose preservation. It does not claim animation/runtime parity,
original shader conversion, player identity, or production readiness.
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
    from cpk_model_asset_census import invert_affine_3x4, compare_inverse_skl_payloads
    from pes18_x360_database_extract import (
        cpk_entry_absolute_range,
        decode_wesys_payload,
    )
    from crilayla import extract_cpk_payload
    from pes2018_model_structarray_probe import inspect as inspect_model
    from pes2018_wesys_skl_parser import parse as parse_skl
except ImportError:
    from tools.pes_model.cpk_model_asset_census import invert_affine_3x4, compare_inverse_skl_payloads
    from tools.pes_model.pes18_x360_database_extract import (
        cpk_entry_absolute_range,
        decode_wesys_payload,
    )
    from tools.pes_model.crilayla import extract_cpk_payload
    from tools.pes_model.pes2018_model_structarray_probe import inspect as inspect_model
    from tools.pes_model.pes2018_wesys_skl_parser import parse as parse_skl


MODEL_PATH = "common/character1/model/character/parts/playersuit/playersuit.model"
SKL_PATH = "common/character1/model/character/body/body.skl"
MAX_ENTRY_BYTES = 64 * 1024 * 1024


class ExportError(ValueError):
    """A candidate failed a bounded export gate."""


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as source:
        for block in iter(lambda: source.read(8 * 1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def validate_glb_container(path: Path) -> dict[str, Any]:
    data = path.read_bytes()
    if len(data) < 28:
        raise ExportError("GLB output is shorter than its header and chunk headers")
    magic, version, declared_length = struct.unpack_from("<4sII", data, 0)
    if magic != b"glTF" or version != 2 or declared_length != len(data):
        raise ExportError("GLB header magic/version/length validation failed")
    json_length, json_type = struct.unpack_from("<I4s", data, 12)
    if json_type != b"JSON" or 20 + json_length + 8 > len(data):
        raise ExportError("GLB JSON chunk header/bounds are invalid")
    try:
        document = json.loads(data[20:20 + json_length].decode("utf-8"))
    except (UnicodeDecodeError, json.JSONDecodeError) as exc:
        raise ExportError(f"GLB JSON chunk is invalid: {exc}") from exc
    bin_header = 20 + json_length
    bin_length, bin_type = struct.unpack_from("<I4s", data, bin_header)
    bin_start = bin_header + 8
    if bin_type != b"BIN\\x00" or bin_start + bin_length != len(data):
        raise ExportError("GLB BIN chunk header/length is invalid")
    if document.get("asset", {}).get("version") != "2.0":
        raise ExportError("GLB JSON asset version is not 2.0")
    buffers = document.get("buffers", [])
    if len(buffers) != 1 or buffers[0].get("byteLength") != bin_length:
        raise ExportError("GLB JSON buffer byteLength disagrees with BIN chunk")
    for view in document.get("bufferViews", []):
        offset = int(view.get("byteOffset", 0))
        length = int(view.get("byteLength", -1))
        if offset < 0 or length < 0 or offset + length > bin_length:
            raise ExportError("GLB bufferView exceeds BIN chunk bounds")
    return {
        "valid": True,
        "version": version,
        "declared_length": declared_length,
        "json_chunk_bytes": json_length,
        "binary_chunk_bytes": bin_length,
        "buffer_view_count": len(document.get("bufferViews", [])),
        "accessor_count": len(document.get("accessors", [])),
        "mesh_count": len(document.get("meshes", [])),
        "skin_count": len(document.get("skins", [])),
    }


def matrix4_from_3x4(values: list[float]) -> list[list[float]]:
    if len(values) != 12:
        raise ExportError("expected 12-float affine matrix")
    row = [float(x) for x in values]
    return [
        row[0:4],
        row[4:8],
        row[8:12],
        [0.0, 0.0, 0.0, 1.0],
    ]


def mat4_multiply(a: list[list[float]], b: list[list[float]]) -> list[list[float]]:
    return [
        [sum(a[r][k] * b[k][c] for k in range(4)) for c in range(4)]
        for r in range(4)
    ]


def mat4_inverse_affine(m: list[list[float]]) -> list[list[float]]:
    flat = [m[r][c] for r in range(3) for c in range(4)]
    return matrix4_from_3x4(invert_affine_3x4(flat))


def gltf_column_major(m: list[list[float]]) -> list[float]:
    return [float(m[r][c]) for c in range(4) for r in range(4)]


def transform_point(m: list[list[float]], p: list[float]) -> list[float]:
    v = [float(p[0]), float(p[1]), float(p[2]), 1.0]
    out = [sum(m[r][c] * v[c] for c in range(4)) for r in range(4)]
    if abs(out[3]) < 1e-12:
        raise ExportError("transformed point has near-zero homogeneous w")
    return [out[i] / out[3] for i in range(3)]


def read_entry_payload(
    cpk_path: Path,
    header: dict[str, Any],
    entries: list[dict[str, Any]],
    wanted_path: str,
) -> tuple[bytes, dict[str, Any], bytes]:
    matches = [row for row in entries if str(row.get("path", "")).replace("\\", "/") == wanted_path]
    if len(matches) != 1:
        raise ExportError(f"expected exactly one CPK entry {wanted_path!r}, found {len(matches)}")
    row = matches[0]
    stored_size = row.get("file_size")
    extract_size = row.get("extract_size")
    if not isinstance(stored_size, int) or not isinstance(extract_size, int):
        raise ExportError(f"{wanted_path}: missing integer FileSize/ExtractSize")
    if stored_size <= 0 or extract_size <= 0 or stored_size > MAX_ENTRY_BYTES or extract_size > MAX_ENTRY_BYTES:
        raise ExportError(f"{wanted_path}: size is empty or exceeds the bounded export limit")
    absolute, checked_size, checked_extract = cpk_entry_absolute_range(header, row, cpk_path.stat().st_size)
    if checked_size != stored_size or checked_extract != extract_size:
        raise ExportError(f"{wanted_path}: CPK range validator disagrees with TOC")
    with cpk_path.open("rb") as source:
        source.seek(absolute)
        stored = source.read(stored_size)
    if len(stored) != stored_size:
        raise ExportError(f"{wanted_path}: short CPK read")
    cpk_decoded, codec = extract_cpk_payload(
        stored,
        stored_size=stored_size,
        extract_size=extract_size,
        max_output_size=MAX_ENTRY_BYTES,
    )
    decoded, wesys = decode_wesys_payload(cpk_decoded, max_output_size=MAX_ENTRY_BYTES)
    return decoded, {
        "path": wanted_path,
        "absolute_offset": absolute,
        "stored_size": len(stored),
        "decoded_size": len(decoded),
        "stored_sha256": sha256(stored),
        "decoded_sha256": sha256(decoded),
        "cpk_codec": codec,
        "wesys": wesys,
    }, cpk_decoded


def append_buffer(
    binary: bytearray,
    views: list[dict[str, Any]],
    payload: bytes,
    *,
    target: int | None = None,
) -> int:
    while len(binary) % 4:
        binary.append(0)
    offset = len(binary)
    binary.extend(payload)
    view: dict[str, Any] = {
        "buffer": 0,
        "byteOffset": offset,
        "byteLength": len(payload),
    }
    if target is not None:
        view["target"] = target
    views.append(view)
    return len(views) - 1


def add_accessor(
    accessors: list[dict[str, Any]],
    view_index: int,
    *,
    component_type: int,
    count: int,
    accessor_type: str,
    minimum: list[float] | list[int] | None = None,
    maximum: list[float] | list[int] | None = None,
) -> int:
    entry: dict[str, Any] = {
        "bufferView": view_index,
        "componentType": component_type,
        "count": count,
        "type": accessor_type,
    }
    if minimum is not None:
        entry["min"] = minimum
    if maximum is not None:
        entry["max"] = maximum
    accessors.append(entry)
    return len(accessors) - 1


def flatten_float_rows(rows: list[list[float]], width: int) -> bytes:
    if any(len(row) != width for row in rows):
        raise ExportError(f"expected rows of width {width}")
    flattened = [float(value) for row in rows for value in row]
    if not all(math.isfinite(value) for value in flattened):
        raise ExportError("non-finite float in vertex/matrix buffer")
    return struct.pack("<" + "f" * len(flattened), *flattened)


def write_glb(document: dict[str, Any], binary: bytearray, output: Path) -> None:
    while len(binary) % 4:
        binary.append(0)
    document["buffers"] = [{"byteLength": len(binary)}]
    json_bytes = json.dumps(document, separators=(",", ":"), ensure_ascii=False).encode("utf-8")
    while len(json_bytes) % 4:
        json_bytes += b" "
    bin_bytes = bytes(binary)
    total = 12 + 8 + len(json_bytes) + 8 + len(bin_bytes)
    header = struct.pack("<4sII", b"glTF", 2, total)
    json_chunk = struct.pack("<I4s", len(json_bytes), b"JSON") + json_bytes
    bin_chunk = struct.pack("<I4s", len(bin_bytes), b"BIN\x00") + bin_bytes
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_bytes(header + json_chunk + bin_chunk)


def export_playersuit(
    cpk_path: Path,
    inventory_path: Path,
    output_glb: Path,
    output_report: Path,
) -> dict[str, Any]:
    if not cpk_path.is_file() or not inventory_path.is_file():
        raise FileNotFoundError("CPK source and inventory JSON must exist")
    source_cpk_sha256 = sha256_file(cpk_path)
    inventory = json.loads(inventory_path.read_text(encoding="utf-8"))
    header = inventory.get("header_values") or {}
    entries = inventory.get("directory_entries") or []
    if inventory.get("size_bytes") not in (None, cpk_path.stat().st_size):
        raise ExportError("CPK inventory size does not match source file")
    if not isinstance(header, dict):
        raise ExportError("CPK inventory header_values is missing")

    model_payload, model_source, _model_wrapper = read_entry_payload(cpk_path, header, entries, MODEL_PATH)
    skl_payload, skl_source, skl_wrapper = read_entry_payload(cpk_path, header, entries, SKL_PATH)

    with tempfile.TemporaryDirectory(prefix="pes18-playersuit-glb-") as tmp:
        tmp_root = Path(tmp)
        model_file = tmp_root / "playersuit.model"
        skl_file = tmp_root / "body.skl"
        model_file.write_bytes(model_payload)
        # The SKL parser validates and decodes the original WESYS wrapper itself.
        skl_file.write_bytes(skl_wrapper)

        model = inspect_model(model_file, include_buffers=True)
        skeleton = parse_skl(skl_file)
    if not model.get("validated") or model.get("model_version") != 19:
        raise ExportError("playersuit MODEL v19 structural validation did not pass")
    if model.get("geometry_count") != 1 or model.get("mesh_count") != 1:
        raise ExportError("diagnostic exporter currently requires exactly one geometry and one mesh")
    geom = model["geometries"][0]
    mesh = model["meshes"][0]
    positions = geom.get("_positions")
    normals = geom.get("_normals")
    uvs = geom.get("_uvs")
    weights = geom.get("_weights")
    boneids = geom.get("_boneids")
    indices = geom.get("_face_indices")
    if not all(isinstance(value, list) for value in (positions, normals, uvs, weights, boneids, indices)):
        raise ExportError("MODEL parser did not return all required diagnostic vertex buffers")
    vertex_count = int(geom.get("vertex_count", 0))
    if any(len(values) != vertex_count for values in (positions, normals, uvs, weights, boneids)):
        raise ExportError("MODEL vertex streams do not share the same vertex count")
    if len(indices) == 0 or len(indices) % 3:
        raise ExportError("MODEL face indices are missing or not triangles")
    if any(len(row) != 4 for row in weights) or any(len(row) != 4 for row in boneids):
        raise ExportError("playersuit must use four weights and four local bone-index lanes")

    bone_names = model["bone_names"]
    model_matrix_rows = model["bone_matrices_in_file_order"]
    if len(bone_names) != len(model_matrix_rows):
        raise ExportError("MODEL bone-name/matrix count mismatch")
    model_by_name = {
        row["bone_name"]: row["values"]
        for row in model_matrix_rows
        if row.get("bone_name") is not None
    }
    if len(model_by_name) != len(bone_names):
        raise ExportError("MODEL section-0 matrix names are incomplete or duplicated")

    skeleton_records = skeleton.get("records", [])
    skl_by_name = {row["name"]: row for row in skeleton_records}
    missing_names = sorted(set(bone_names) - set(skl_by_name))
    if missing_names:
        raise ExportError(f"MODEL bones are absent from body.skl: {missing_names[:12]}")
    bone_names_set = set(bone_names)
    missing_ancestors = []
    for name in bone_names:
        parent_index = skl_by_name[name]["parent_index"]
        while parent_index >= 0:
            parent_name = skeleton_records[parent_index]["name"]
            if parent_name not in bone_names_set:
                missing_ancestors.append((name, parent_name))
            parent_index = skl_by_name[parent_name]["parent_index"]
    if missing_ancestors:
        raise ExportError(f"playersuit palette is missing SKL ancestors: {missing_ancestors[:12]}")

    # The MODEL palette is the skin joint order. Its section-0 3x4 payload is
    # treated as a candidate inverse reference transform; this is an explicit
    # diagnostic hypothesis, not a production animation/renderer contract.
    global_bind: dict[str, list[list[float]]] = {}
    inverse_bind: dict[str, list[list[float]]] = {}
    for name in bone_names:
        model_inverse = matrix4_from_3x4(model_by_name[name])
        global_bind[name] = mat4_inverse_affine(model_inverse)
        inverse_bind[name] = model_inverse

    local_bind: dict[str, list[list[float]]] = {}
    child_names: dict[str, list[str]] = {name: [] for name in bone_names}
    roots = []
    for name in bone_names:
        parent_index = skl_by_name[name]["parent_index"]
        if parent_index < 0:
            roots.append(name)
            local_bind[name] = global_bind[name]
        else:
            parent_name = skeleton_records[parent_index]["name"]
            child_names[parent_name].append(name)
            parent_inverse = mat4_inverse_affine(global_bind[parent_name])
            local_bind[name] = mat4_multiply(parent_inverse, global_bind[name])

    # Build model palette -> skin joint mapping from mesh-local group IDs.
    group_ids = mesh.get("bone_group_global_ids", [])
    if not group_ids:
        raise ExportError("playersuit mesh has no local-to-global bone palette")
    joint_index_by_name = {name: index for index, name in enumerate(bone_names)}
    palette_names = [bone_names[global_id] for global_id in group_ids]
    if any(name not in joint_index_by_name for name in palette_names):
        raise ExportError("mesh bone group references a name outside the MODEL section-5 palette")
    gl_joint_indices = []
    normalized_weights = []
    weight_sums = []
    active_slot_count = 0
    for ids, raw_weights in zip(boneids, weights):
        if len(ids) != 4 or len(raw_weights) != 4:
            raise ExportError("unexpected skin influence width")
        total = sum(float(value) for value in raw_weights)
        if total <= 0:
            raise ExportError("vertex has zero total skin weight")
        weight_sums.append(total)
        local_joint_values = []
        normalized = []
        for local_id, value in zip(ids, raw_weights):
            weight = float(value)
            if weight > 0:
                if int(local_id) >= len(group_ids):
                    raise ExportError("weighted local bone index is outside the mesh group")
                global_id = group_ids[int(local_id)]
                name = bone_names[global_id]
                if name not in joint_index_by_name:
                    raise ExportError(f"weighted joint missing from skin palette: {name}")
                local_joint_values.append(joint_index_by_name[name])
                active_slot_count += 1
            else:
                local_joint_values.append(0)
            normalized.append(weight / total)
        gl_joint_indices.append(local_joint_values)
        normalized_weights.append(normalized)

    # Check that node hierarchy composition reproduces every MODEL-derived
    # global bind matrix, and that global * inverseBind leaves each vertex fixed.
    composed_global: dict[str, list[list[float]]] = {}
    visiting = set()
    def resolve_global(name: str) -> list[list[float]]:
        if name in composed_global:
            return composed_global[name]
        if name in visiting:
            raise ExportError("cycle in MODEL/SKL palette hierarchy")
        visiting.add(name)
        parent_index = skl_by_name[name]["parent_index"]
        if parent_index < 0:
            value = local_bind[name]
        else:
            parent_name = skeleton_records[parent_index]["name"]
            value = mat4_multiply(resolve_global(parent_name), local_bind[name])
        visiting.remove(name)
        composed_global[name] = value
        return value

    max_hierarchy_error = 0.0
    skin_matrices = []
    for name in bone_names:
        global_matrix = resolve_global(name)
        for r in range(4):
            for c in range(4):
                max_hierarchy_error = max(
                    max_hierarchy_error,
                    abs(global_matrix[r][c] - global_bind[name][r][c]),
                )
        skin_matrices.append(mat4_multiply(global_matrix, inverse_bind[name]))

    max_rest_error = 0.0
    for vertex_index, position in enumerate(positions):
        source = [float(position[0]), float(position[1]), float(position[2])]
        skinned = [0.0, 0.0, 0.0]
        for joint_index, weight in zip(gl_joint_indices[vertex_index], normalized_weights[vertex_index]):
            if weight == 0:
                continue
            transformed = transform_point(skin_matrices[joint_index], source)
            for axis in range(3):
                skinned[axis] += transformed[axis] * weight
        max_rest_error = max(
            max_rest_error,
            max(abs(skinned[axis] - source[axis]) for axis in range(3)),
        )
    if max_hierarchy_error > 1e-5:
        raise ExportError(f"SKL parent-composed hierarchy differs from MODEL bind matrices: {max_hierarchy_error}")
    if max_rest_error > 1e-4:
        raise ExportError(f"CPU rest-pose skinning did not preserve source vertices: {max_rest_error}")

    # Build glTF nodes and parent-child edges from the exact SKL parent indices.
    node_index_by_name = {name: index for index, name in enumerate(bone_names)}
    nodes: list[dict[str, Any]] = []
    for name in bone_names:
        node: dict[str, Any] = {
            "name": name,
            "matrix": gltf_column_major(local_bind[name]),
        }
        children = [node_index_by_name[child] for child in child_names[name]]
        if children:
            node["children"] = children
        nodes.append(node)
    mesh_node_index = len(nodes)
    nodes.append({"name": "playersuit_mesh_rest_pose_diagnostic", "mesh": 0, "skin": 0})
    scene_roots = [node_index_by_name[name] for name in roots] + [mesh_node_index]

    binary = bytearray()
    buffer_views: list[dict[str, Any]] = []
    accessors: list[dict[str, Any]] = []

    pos_min = [min(row[i] for row in positions) for i in range(3)]
    pos_max = [max(row[i] for row in positions) for i in range(3)]
    pos_view = append_buffer(binary, buffer_views, flatten_float_rows(positions, 3), target=34962)
    pos_accessor = add_accessor(accessors, pos_view, component_type=5126, count=vertex_count, accessor_type="VEC3", minimum=pos_min, maximum=pos_max)

    normal_view = append_buffer(binary, buffer_views, flatten_float_rows(normals, 3), target=34962)
    normal_accessor = add_accessor(accessors, normal_view, component_type=5126, count=vertex_count, accessor_type="VEC3")

    uv_view = append_buffer(binary, buffer_views, flatten_float_rows(uvs, 2), target=34962)
    uv_min = [min(row[i] for row in uvs) for i in range(2)]
    uv_max = [max(row[i] for row in uvs) for i in range(2)]
    uv_accessor = add_accessor(accessors, uv_view, component_type=5126, count=vertex_count, accessor_type="VEC2", minimum=uv_min, maximum=uv_max)

    joints_flat = [int(value) for row in gl_joint_indices for value in row]
    if any(value < 0 or value > 65535 for value in joints_flat):
        raise ExportError("GLB JOINTS_0 value exceeds uint16 range")
    joints_bytes = struct.pack("<" + "H" * len(joints_flat), *joints_flat)
    joints_view = append_buffer(binary, buffer_views, joints_bytes, target=34962)
    joints_accessor = add_accessor(accessors, joints_view, component_type=5123, count=vertex_count, accessor_type="VEC4", minimum=[min(joints_flat[0::4]), min(joints_flat[1::4]), min(joints_flat[2::4]), min(joints_flat[3::4])], maximum=[max(joints_flat[0::4]), max(joints_flat[1::4]), max(joints_flat[2::4]), max(joints_flat[3::4])])

    weights_view = append_buffer(binary, buffer_views, flatten_float_rows(normalized_weights, 4), target=34962)
    weights_accessor = add_accessor(accessors, weights_view, component_type=5126, count=vertex_count, accessor_type="VEC4")

    if max(indices := [int(value) for value in indices]) > 65535:
        raise ExportError("MODEL indices exceed the uint16 export path")
    index_bytes = struct.pack("<" + "H" * len(indices), *indices)
    index_view = append_buffer(binary, buffer_views, index_bytes, target=34963)
    index_accessor = add_accessor(accessors, index_view, component_type=5123, count=len(indices), accessor_type="SCALAR", minimum=[min(indices)], maximum=[max(indices)])

    inverse_bind_rows = [gltf_column_major(inverse_bind[name]) for name in bone_names]
    inverse_bind_bytes = flatten_float_rows(inverse_bind_rows, 16)
    ibm_view = append_buffer(binary, buffer_views, inverse_bind_bytes)
    ibm_accessor = add_accessor(accessors, ibm_view, component_type=5126, count=len(bone_names), accessor_type="MAT4")

    document = {
        "asset": {"version": "2.0", "generator": "KeeyX PES18 diagnostic exporter"},
        "scene": 0,
        "scenes": [{"nodes": scene_roots}],
        "nodes": nodes,
        "meshes": [{
            "name": "PES18 playersuit (neutral diagnostic material)",
            "primitives": [{
                "attributes": {
                    "POSITION": pos_accessor,
                    "NORMAL": normal_accessor,
                    "TEXCOORD_0": uv_accessor,
                    "JOINTS_0": joints_accessor,
                    "WEIGHTS_0": weights_accessor,
                },
                "indices": index_accessor,
                "material": 0,
                "mode": 4,
            }],
        }],
        "materials": [{
            "name": "PES18 Basic_CNSR neutral preview material",
            "doubleSided": True,
            "pbrMetallicRoughness": {
                "baseColorFactor": [0.72, 0.72, 0.72, 1.0],
                "metallicFactor": 0.0,
                "roughnessFactor": 0.8,
            },
            "extras": {
                "source_shader": "Basic_CNSR",
                "source_mtl": "common/character1/model/character/parts/playersuit/playersuit.mtl",
                "source_maps": [
                    "playersuit_bsm.dds",
                    "playersuit_nrm.dds",
                    "playersuit_spe.dds",
                    "playersuit_rgm.dds",
                ],
                "note": "Neutral diagnostic material. Source DDS maps and PES shader semantics are not converted into this GLB.",
            },
        }],
        "skins": [{
            "name": "PES18 body.skl 51-bone diagnostic subset",
            "joints": [node_index_by_name[name] for name in bone_names],
            "inverseBindMatrices": ibm_accessor,
        }],
        "buffers": [{"byteLength": 0}],
        "bufferViews": buffer_views,
        "accessors": accessors,
        "extras": {
            "status": "diagnostic_only_not_production",
            "source_model": MODEL_PATH,
            "source_skeleton": SKL_PATH,
            "source_cpk_sha256": source_cpk_sha256,
            "coordinate_basis": "source model coordinates preserved; no axis/handedness conversion applied",
            "bind_matrix_hypothesis": "MODEL section-0 3x4 per-bone payload is used as candidate inverse bind; numeric inverse-SKL correspondence is reported separately",
            "animation_status": "no PES18 animation clip is included or validated",
            "material_status": "neutral PBR material; original Basic_CNSR DDS maps are only referenced in extras",
        },
    }
    write_glb(document, binary, output_glb)
    glb_container = validate_glb_container(output_glb)

    inverse_crosswalk = compare_inverse_skl_payloads(model_matrix_rows, skeleton_records)
    report = {
        "status": "diagnostic_glb_exported_and_rest_pose_checked",
        "source_cpk": cpk_path.name,
        "source_cpk_sha256": inventory.get("source_sha256"),
        "model_source": model_source,
        "skeleton_source": skl_source,
        "model": MODEL_PATH,
        "skeleton": SKL_PATH,
        "model_version": model.get("model_version"),
        "geometry_count": model.get("geometry_count"),
        "mesh_count": model.get("mesh_count"),
        "vertex_count": vertex_count,
        "triangle_count": len(indices) // 3,
        "skin_joint_count": len(bone_names),
        "active_weighted_vertex_slot_count": active_slot_count,
        "root_joint_count": len(roots),
        "body_skl_root_count": skeleton.get("validation", {}).get("root_count"),
        "model_skl_inverse_numeric_crosswalk": inverse_crosswalk,
        "hierarchy_global_bind_max_abs_error": max_hierarchy_error,
        "cpu_rest_pose_max_abs_vertex_error": max_rest_error,
        "weight_sum_min": min(weight_sums),
        "weight_sum_max": max(weight_sums),
        "source_material": {
            "path": "common/character1/model/character/parts/playersuit/playersuit.mtl",
            "shader": "Basic_CNSR",
            "maps": {
                "DiffuseMap": "playersuit_bsm.dds",
                "NormalMap": "playersuit_nrm.dds",
                "SpecularMap": "playersuit_spe.dds",
                "RoughnessMap": "playersuit_rgm.dds",
            },
        },
        "glb_output": output_glb.name,
        "glb_container_validation": glb_container,
        "glb_size_bytes": output_glb.stat().st_size,
        "glb_sha256": sha256(output_glb.read_bytes()),
        "limitations": [
            "This output is a rest-pose diagnostic GLB, not an approved production player asset.",
            "The matrix composition is algebraically constructed from source MODEL matrices and SKL hierarchy; CPU rest-pose preservation is not an independent game-runtime pose test.",
            "Some same-name helper-bone MODEL payloads differ from inverse(body.skl), including dsk_deltoid_l/r; the MODEL payload is preserved per mesh rather than replaced with a shared SKL value.",
            "The SKL parent graph is used as the current diagnostic hierarchy; the exact PES18 runtime render/animation hierarchy has not been independently captured.",
            "No PES18 animation clip, player identity assignment, hair/face attachment, boots, or body-to-head assembly is included.",
            "Original Basic_CNSR material and DDS textures are inventoried but not converted; the GLB uses a neutral material.",
            "No production Android/Filament renderer or physical-device validation is claimed.",
        ],
    }
    output_report.parent.mkdir(parents=True, exist_ok=True)
    output_report.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return report


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("cpk", type=Path)
    parser.add_argument("inventory", type=Path)
    parser.add_argument("--output-glb", type=Path, required=True)
    parser.add_argument("--output-report", type=Path, required=True)
    args = parser.parse_args()
    report = export_playersuit(args.cpk, args.inventory, args.output_glb, args.output_report)
    print(json.dumps({
        "status": report["status"],
        "vertices": report["vertex_count"],
        "triangles": report["triangle_count"],
        "joints": report["skin_joint_count"],
        "cpu_rest_pose_max_abs_vertex_error": report["cpu_rest_pose_max_abs_vertex_error"],
        "glb_sha256": report["glb_sha256"],
    }, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
