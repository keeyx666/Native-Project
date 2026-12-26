#!/usr/bin/env python3
"""Export a hash-pinned PES18 Player 100117 k2011 boots MODEL as static GLB geometry.

Source weights and bone IDs are retained in the original MODEL and audit report.
They are not applied because the local boots palette omits required body.skl ancestors.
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
except ImportError:
    from pes2018_model_structarray_probe import inspect as inspect_model

EXPECTED_BYTES = 86_688
EXPECTED_SHA256 = "5684f99271ec86e25464790e1de8f016ea7b04e23b729a666bf027761e059278"
EXPECTED_BONES = 8
EXPECTED_GEOMETRIES = 2
EXPECTED_MESHES = 2
EXPECTED_VERTICES = 1_064
EXPECTED_TRIANGLES = 1_428


class BootsExportError(ValueError):
    """Invalid pinned boots model or generated static-preview GLB."""


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def pack_float_rows(rows: Any, width: int, label: str) -> bytes:
    if not isinstance(rows, list) or not rows:
        raise BootsExportError(f"{label}: missing source array")
    flattened: list[float] = []
    for row in rows:
        if not isinstance(row, (list, tuple)) or len(row) != width:
            raise BootsExportError(f"{label}: expected rows of width {width}")
        flattened.extend(float(value) for value in row)
    if not all(math.isfinite(value) for value in flattened):
        raise BootsExportError(f"{label}: non-finite source component")
    return struct.pack("<" + "f" * len(flattened), *flattened)


def append_buffer(
    binary: bytearray,
    views: list[dict[str, Any]],
    payload: bytes,
    target: int,
) -> int:
    while len(binary) % 4:
        binary.append(0)
    offset = len(binary)
    binary.extend(payload)
    views.append({
        "buffer": 0,
        "byteOffset": offset,
        "byteLength": len(payload),
        "target": target,
    })
    return len(views) - 1


def add_accessor(
    accessors: list[dict[str, Any]],
    view_index: int,
    count: int,
    kind: str,
    *,
    component_type: int = 5126,
    minimum: list[float] | list[int] | None = None,
    maximum: list[float] | list[int] | None = None,
) -> int:
    row: dict[str, Any] = {
        "bufferView": view_index,
        "componentType": component_type,
        "count": count,
        "type": kind,
    }
    if minimum is not None:
        row["min"] = minimum
    if maximum is not None:
        row["max"] = maximum
    accessors.append(row)
    return len(accessors) - 1


def write_glb(document: dict[str, Any], binary: bytearray, output: Path) -> None:
    while len(binary) % 4:
        binary.append(0)
    document["buffers"] = [{"byteLength": len(binary)}]
    json_bytes = json.dumps(
        document, separators=(",", ":"), ensure_ascii=False
    ).encode("utf-8")
    while len(json_bytes) % 4:
        json_bytes += b" "
    bin_bytes = bytes(binary)
    total = 12 + 8 + len(json_bytes) + 8 + len(bin_bytes)
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_bytes(
        struct.pack("<4sII", b"glTF", 2, total)
        + struct.pack("<I4s", len(json_bytes), b"JSON")
        + json_bytes
        + struct.pack("<I4s", len(bin_bytes), b"BIN\x00")
        + bin_bytes
    )


def validate_glb(path: Path) -> dict[str, Any]:
    data = path.read_bytes()
    if len(data) < 28:
        raise BootsExportError("GLB is truncated")
    magic, version, declared_length = struct.unpack_from("<4sII", data, 0)
    if (magic, version, declared_length) != (b"glTF", 2, len(data)):
        raise BootsExportError("GLB header/length mismatch")

    json_length, json_type = struct.unpack_from("<I4s", data, 12)
    if json_type != b"JSON" or 20 + json_length + 8 > len(data):
        raise BootsExportError("GLB JSON chunk bounds invalid")
    document = json.loads(data[20:20 + json_length].decode("utf-8"))
    bin_offset = 20 + json_length
    bin_length, bin_type = struct.unpack_from("<I4s", data, bin_offset)
    if bin_type != b"BIN\x00" or bin_offset + 8 + bin_length != len(data):
        raise BootsExportError("GLB BIN chunk bounds invalid")

    meshes = document.get("meshes", [])
    mesh_nodes = [node for node in document.get("nodes", []) if "mesh" in node]
    if len(meshes) != EXPECTED_MESHES or len(mesh_nodes) != EXPECTED_MESHES:
        raise BootsExportError("boots preview must retain exactly two source mesh records")
    if document.get("skins"):
        raise BootsExportError("static boots preview must not declare a skin")

    accessors = document.get("accessors", [])
    for node in mesh_nodes:
        if "skin" in node:
            raise BootsExportError("static boots node unexpectedly references a skin")
        mesh_index = node.get("mesh")
        if not isinstance(mesh_index, int) or not 0 <= mesh_index < len(meshes):
            raise BootsExportError("boots node references an invalid mesh")
        for primitive in meshes[mesh_index].get("primitives", []):
            attributes = primitive.get("attributes", {})
            if "JOINTS_0" in attributes or "WEIGHTS_0" in attributes:
                raise BootsExportError("static preview must not fabricate skin attributes")
            accessor_ids = list(attributes.values())
            if "indices" in primitive:
                accessor_ids.append(primitive["indices"])
            if any(not isinstance(aid, int) or not 0 <= aid < len(accessors)
                   for aid in accessor_ids):
                raise BootsExportError("boots primitive references an invalid accessor")

    return {
        "valid": True,
        "bytes": len(data),
        "sha256": sha256(data),
        "meshes": len(meshes),
        "mesh_nodes": len(mesh_nodes),
        "skins": len(document.get("skins", [])),
        "accessors": len(accessors),
    }


def export_boots(
    model_path: Path,
    output_glb: Path,
    output_report: Path,
) -> dict[str, Any]:
    raw = model_path.read_bytes()
    if len(raw) != EXPECTED_BYTES or sha256(raw) != EXPECTED_SHA256:
        raise BootsExportError("source does not match the hash-pinned DT33 k2011 decoded MODEL")

    model = inspect_model(model_path, include_buffers=True)
    if not model.get("validated") or model.get("model_version") != 19:
        raise BootsExportError("boots MODEL v19 structural validation failed")
    if (model.get("bone_name_count") != EXPECTED_BONES
            or model.get("geometry_count") != EXPECTED_GEOMETRIES
            or model.get("mesh_count") != EXPECTED_MESHES):
        raise BootsExportError("boots model bone/geometry/mesh census changed")

    palette = model.get("bone_names", [])
    if len(palette) != EXPECTED_BONES or len(set(palette)) != EXPECTED_BONES:
        raise BootsExportError("boots source bone palette is incomplete or duplicated")

    binary = bytearray()
    buffer_views: list[dict[str, Any]] = []
    accessors: list[dict[str, Any]] = []
    meshes: list[dict[str, Any]] = []
    nodes: list[dict[str, Any]] = [{
        "name": "PES18_BOOTS_100117_STATIC_ROOT",
        "children": [],
        "extras": {
            "status": "STATIC_DIAGNOSTIC_ONLY",
            "source_model": "DT33/common/character0/model/character/boots/k2011/boots.model",
            "skin_exported": False,
            "reason": "Source skinning is audited, but full ancestor palette and renderer bind semantics are not proven.",
        },
    }]
    materials: list[dict[str, Any]] = []
    mesh_reports: list[dict[str, Any]] = []
    total_vertices = 0
    total_triangles = 0

    for mesh_index, mesh in enumerate(model["meshes"]):
        geometry_index = int(mesh["geometry_index"])
        geometry = model["geometries"][geometry_index]
        positions = geometry.get("_positions")
        normals = geometry.get("_normals")
        uvs = geometry.get("_uvs")
        indices = geometry.get("_face_indices")
        if not isinstance(positions, list) or not positions:
            raise BootsExportError(f"geometry {geometry_index}: positions missing")
        if not isinstance(indices, list) or not indices or len(indices) % 3:
            raise BootsExportError(f"geometry {geometry_index}: invalid triangle index stream")
        if any(not isinstance(index, int) or index < 0 or index >= len(positions)
               for index in indices):
            raise BootsExportError(f"geometry {geometry_index}: index outside position array")
        if normals is not None and len(normals) != len(positions):
            raise BootsExportError(f"geometry {geometry_index}: normal count mismatch")
        if uvs is not None and len(uvs) != len(positions):
            raise BootsExportError(f"geometry {geometry_index}: UV count mismatch")

        position_min = [min(float(row[k]) for row in positions) for k in range(3)]
        position_max = [max(float(row[k]) for row in positions) for k in range(3)]
        position_view = append_buffer(
            binary, buffer_views, pack_float_rows(positions, 3, "POSITION"), 34962
        )
        position_accessor = add_accessor(
            accessors, position_view, len(positions), "VEC3",
            minimum=position_min, maximum=position_max,
        )
        attributes: dict[str, int] = {"POSITION": position_accessor}

        if normals is not None:
            normal_view = append_buffer(
                binary, buffer_views, pack_float_rows(normals, 3, "NORMAL"), 34962
            )
            attributes["NORMAL"] = add_accessor(
                accessors, normal_view, len(normals), "VEC3"
            )
        if uvs is not None:
            uv_view = append_buffer(
                binary, buffer_views, pack_float_rows(uvs, 2, "TEXCOORD_0"), 34962
            )
            attributes["TEXCOORD_0"] = add_accessor(
                accessors, uv_view, len(uvs), "VEC2"
            )

        index_view = append_buffer(
            binary, buffer_views, struct.pack("<" + "I" * len(indices), *indices), 34963
        )
        index_accessor = add_accessor(
            accessors, index_view, len(indices), "SCALAR",
            component_type=5125,
            minimum=[min(indices)], maximum=[max(indices)],
        )
        meshes.append({
            "name": f"PES18_BOOTS_GEOMETRY_{geometry_index}_MESH_{mesh_index}",
            "primitives": [{
                "attributes": attributes,
                "indices": index_accessor,
                "material": mesh_index,
                "mode": 4,
            }],
        })
        nodes.append({
            "name": f"PES18_BOOTS_GEOMETRY_{geometry_index}_MESH_{mesh_index}",
            "mesh": mesh_index,
            "extras": {
                "source_geometry_index": geometry_index,
                "source_mesh_index": mesh_index,
                "skinning_status": "static preview; source weights remain in source model/audit",
            },
        })
        materials.append({
            "name": f"BOOTS_{mesh_index}_NEUTRAL_DIAGNOSTIC",
            "pbrMetallicRoughness": {
                "baseColorFactor": [0.55, 0.55, 0.55, 1.0],
                "metallicFactor": 0.0,
                "roughnessFactor": 0.75,
            },
            "extras": {
                "source_material": "DT33 boots.mtl",
                "source_textures": ["k2011_c.dds", "k2011_n.dds", "k2011_sr.dds"],
                "pbr_mapping_verified": False,
            },
        })

        triangles = len(indices) // 3
        mesh_reports.append({
            "mesh_index": mesh_index,
            "geometry_index": geometry_index,
            "vertices": len(positions),
            "triangles": triangles,
            "source_skinning_descriptor": geometry.get("skinning_descriptor_status"),
        })
        total_vertices += len(positions)
        total_triangles += triangles

    if (total_vertices != EXPECTED_VERTICES
            or total_triangles != EXPECTED_TRIANGLES):
        raise BootsExportError("boots vertex/triangle census changed")
    nodes[0]["children"] = list(range(1, len(nodes)))

    document = {
        "asset": {
            "version": "2.0",
            "generator": "KeeyX PES18 static boots diagnostic exporter",
        },
        "scene": 0,
        "scenes": [{"nodes": [0]}],
        "nodes": nodes,
        "meshes": meshes,
        "materials": materials,
        "bufferViews": buffer_views,
        "accessors": accessors,
        "extras": {
            "player_appearance_id": "100117",
            "boots_runtime_model_code": 2011,
            "boots_runtime_folder": "k2011",
            "edit_save_boots_id": 4015,
            "skin_exported": False,
            "production_player_assignment": False,
        },
    }
    write_glb(document, binary, output_glb)
    glb_info = validate_glb(output_glb)
    report = {
        "format": "keeyx-pes18-boots100117-static-preview-v1",
        "status": "STATIC_DIAGNOSTIC_GLB_EXPORTED",
        "source": {
            "path": str(model_path),
            "bytes": len(raw),
            "sha256": sha256(raw),
        },
        "boots_runtime_mapping": {
            "player_id": 100117,
            "runtime_model_code": 2011,
            "folder": "k2011",
            "edit_save_boots_id": 4015,
        },
        "model": {
            "version": model.get("model_version"),
            "bone_palette": palette,
            "geometry_count": model.get("geometry_count"),
            "mesh_count": model.get("mesh_count"),
            "vertices": total_vertices,
            "triangles": total_triangles,
            "meshes": mesh_reports,
        },
        "glb": glb_info,
        "limitations": [
            "The source skin weights and bone IDs remain in the verified MODEL and boots audit report but are not applied in this static preview.",
            "The local boots palette omits body.skl ancestors; no parent transforms are inferred.",
            "Neutral materials are used; original MTL and DDS textures are packaged separately.",
            "No GANI-driven animation or production player assignment is enabled.",
        ],
    }
    output_report.parent.mkdir(parents=True, exist_ok=True)
    output_report.write_text(
        json.dumps(report, indent=2, ensure_ascii=False) + "\n",
        encoding="utf-8",
    )
    return report


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--model", type=Path, required=True)
    parser.add_argument("--output-glb", type=Path, required=True)
    parser.add_argument("--output-report", type=Path, required=True)
    args = parser.parse_args()
    print(json.dumps(
        export_boots(args.model, args.output_glb, args.output_report),
        indent=2,
    ))


if __name__ == "__main__":
    main()
