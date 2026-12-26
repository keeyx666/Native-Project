#!/usr/bin/env python3
"""Export bounded static PES2018 MODEL v19 geometry candidates to diagnostic GLB.

This intentionally accepts only unskinned models. Materials are neutral placeholders:
the exporter records source mesh ordering/pointers but does not claim LightMapG3
shader/material parity or production Filament readiness.
"""
from __future__ import annotations

import argparse
import json
import math
import re
import struct
from pathlib import Path
from typing import Any

try:
    from pes2018_model_structarray_probe import inspect as inspect_model
except ImportError:
    from tools.pes_model.pes2018_model_structarray_probe import inspect as inspect_model


def _float_bytes(rows: list[list[float]], width: int) -> bytes:
    if not isinstance(rows, list) or not rows:
        raise ValueError("vertex attribute is empty")
    if any(not isinstance(row, (list, tuple)) or len(row) != width for row in rows):
        raise ValueError(f"vertex attribute rows must have width {width}")
    values = [float(value) for row in rows for value in row]
    if not all(math.isfinite(value) for value in values):
        raise ValueError("vertex attribute contains non-finite values")
    return struct.pack("<" + "f" * len(values), *values)


def _accessor(
    binary: bytearray,
    views: list[dict[str, Any]],
    accessors: list[dict[str, Any]],
    payload: bytes,
    *,
    component_type: int,
    count: int,
    accessor_type: str,
    target: int,
    minimum: list[float] | list[int] | None = None,
    maximum: list[float] | list[int] | None = None,
) -> int:
    while len(binary) % 4:
        binary.append(0)
    offset = len(binary)
    binary.extend(payload)
    view_index = len(views)
    views.append({
        "buffer": 0,
        "byteOffset": offset,
        "byteLength": len(payload),
        "target": target,
    })
    row: dict[str, Any] = {
        "bufferView": view_index,
        "componentType": component_type,
        "count": count,
        "type": accessor_type,
    }
    if minimum is not None:
        row["min"] = minimum
    if maximum is not None:
        row["max"] = maximum
    accessors.append(row)
    return len(accessors) - 1


def build_glb_document(model: dict[str, Any], source_path: str) -> tuple[dict[str, Any], bytes, dict[str, Any]]:
    """Build a one-model glTF document from validated static MODEL arrays."""
    if model.get("validated") is not True or model.get("model_version") != 19:
        raise ValueError("source MODEL has not passed the MODEL v19 structural probe")
    if int(model.get("bone_name_count", 0)) != 0 or int(model.get("bone_matrix_count", 0)) != 0:
        raise ValueError("skinned/rigged MODEL cannot enter the static stadium exporter")
    geometries = model.get("geometries")
    meshes = model.get("meshes")
    if not isinstance(geometries, list) or not geometries or not isinstance(meshes, list) or not meshes:
        raise ValueError("MODEL has no geometry or mesh records")
    if len(meshes) > 4096 or len(geometries) > 4096:
        raise ValueError("MODEL geometry/mesh count exceeds exporter guard")

    binary = bytearray()
    views: list[dict[str, Any]] = []
    accessors: list[dict[str, Any]] = []
    gltf_meshes = []
    nodes = []
    rows = []
    total_vertices = 0
    total_triangles = 0
    bounds_min = [float("inf")] * 3
    bounds_max = [float("-inf")] * 3

    for mesh_index, mesh in enumerate(meshes):
        geometry_index = mesh.get("geometry_index")
        if not isinstance(geometry_index, int) or geometry_index < 0 or geometry_index >= len(geometries):
            raise ValueError(f"mesh {mesh_index} references an invalid geometry index")
        geometry = geometries[geometry_index]
        if geometry.get("skinning_present") or geometry.get("_weights") is not None or geometry.get("_boneids") is not None:
            raise ValueError(f"mesh {mesh_index} has skinning streams; static-only export refused")

        positions = geometry.get("_positions")
        normals = geometry.get("_normals")
        uvs = geometry.get("_uvs")
        indices = geometry.get("_face_indices")
        vertex_count = int(geometry.get("vertex_count", 0))
        if not isinstance(positions, list) or len(positions) != vertex_count or vertex_count <= 0:
            raise ValueError(f"mesh {mesh_index} has an invalid POSITION stream")
        if normals is not None and len(normals) != vertex_count:
            raise ValueError(f"mesh {mesh_index} NORMAL stream count differs from POSITION")
        if uvs is not None and len(uvs) != vertex_count:
            raise ValueError(f"mesh {mesh_index} TEXCOORD_0 stream count differs from POSITION")
        if not isinstance(indices, list) or not indices or len(indices) % 3:
            raise ValueError(f"mesh {mesh_index} has no triangle index stream")
        indices = [int(value) for value in indices]
        if min(indices) < 0 or max(indices) >= vertex_count:
            raise ValueError(f"mesh {mesh_index} index is outside vertex range")

        p_min = [min(float(row[axis]) for row in positions) for axis in range(3)]
        p_max = [max(float(row[axis]) for row in positions) for axis in range(3)]
        for axis in range(3):
            bounds_min[axis] = min(bounds_min[axis], p_min[axis])
            bounds_max[axis] = max(bounds_max[axis], p_max[axis])

        attributes = {
            "POSITION": _accessor(
                binary, views, accessors, _float_bytes(positions, 3),
                component_type=5126, count=vertex_count, accessor_type="VEC3",
                target=34962, minimum=p_min, maximum=p_max,
            )
        }
        if normals is not None:
            attributes["NORMAL"] = _accessor(
                binary, views, accessors, _float_bytes(normals, 3),
                component_type=5126, count=vertex_count, accessor_type="VEC3",
                target=34962,
            )
        if uvs is not None:
            attributes["TEXCOORD_0"] = _accessor(
                binary, views, accessors, _float_bytes(uvs, 2),
                component_type=5126, count=vertex_count, accessor_type="VEC2",
                target=34962,
            )
        index_payload = struct.pack("<" + "I" * len(indices), *indices)
        index_accessor = _accessor(
            binary, views, accessors, index_payload,
            component_type=5125, count=len(indices), accessor_type="SCALAR",
            target=34963, minimum=[min(indices)], maximum=[max(indices)],
        )
        gltf_mesh_index = len(gltf_meshes)
        gltf_meshes.append({
            "name": f"geometry_{geometry_index}_mesh_{mesh_index}",
            "primitives": [{
                "attributes": attributes,
                "indices": index_accessor,
                "material": 0,
                "mode": 4,
                "extras": {
                    "source_geometry_index": geometry_index,
                    "source_mesh_index": mesh_index,
                    "material_pointer_nonzero": bool(mesh.get("material_pointer_nonzero")),
                    "material_mapping_status": "unresolved_neutral_placeholder",
                },
            }],
        })
        nodes.append({"name": f"mesh_{mesh_index}", "mesh": gltf_mesh_index})
        triangles = len(indices) // 3
        total_vertices += vertex_count
        total_triangles += triangles
        rows.append({
            "mesh_index": mesh_index,
            "geometry_index": geometry_index,
            "vertices": vertex_count,
            "triangles": triangles,
            "bounds_min": p_min,
            "bounds_max": p_max,
            "normal_stream": normals is not None,
            "uv_stream": uvs is not None,
            "material_pointer_nonzero": bool(mesh.get("material_pointer_nonzero")),
        })

    document = {
        "asset": {"version": "2.0", "generator": "KeeyX PES2018 static MODEL v19 diagnostic exporter"},
        "scene": 0,
        "scenes": [{"nodes": list(range(len(nodes)))}],
        "nodes": nodes,
        "meshes": gltf_meshes,
        "materials": [{
            "name": "KeeyX neutral diagnostic material",
            "pbrMetallicRoughness": {
                "baseColorFactor": [0.62, 0.64, 0.67, 1.0],
                "metallicFactor": 0.0,
                "roughnessFactor": 0.92,
            },
        }],
        "bufferViews": views,
        "accessors": accessors,
        "extras": {
            "source_model": source_path,
            "source_model_version": 19,
            "bone_count": 0,
            "status": "diagnostic_only_not_production_ready",
            "limitations": [
                "Static unskinned geometry only; no skeleton, animation or runtime deformation.",
                "Original LightMapG3, DiffuseMap and MaskMap material/shader semantics are not decoded.",
                "Neutral material is a visualization placeholder; no retail stadium color/lighting match is claimed.",
                "Coordinate system and scale are preserved as serialized; no scene placement transform is guessed.",
            ],
        },
    }
    report = {
        "status": "static_glb_exported_diagnostic_only",
        "source_model": source_path,
        "model_version": model.get("model_version"),
        "bone_count": 0,
        "geometry_count": len(geometries),
        "mesh_count": len(meshes),
        "vertex_count": total_vertices,
        "triangle_count": total_triangles,
        "bounds_min": bounds_min,
        "bounds_max": bounds_max,
        "material_status": "unresolved_neutral_placeholder",
        "runtime_ready": False,
        "meshes": rows,
    }
    return document, bytes(binary), report


def write_glb(document: dict[str, Any], binary: bytes, output: Path) -> None:
    data = bytearray(binary)
    while len(data) % 4:
        data.append(0)
    document["buffers"] = [{"byteLength": len(data)}]
    json_bytes = json.dumps(document, separators=(",", ":"), ensure_ascii=False).encode("utf-8")
    while len(json_bytes) % 4:
        json_bytes += b" "
    header = struct.pack("<4sII", b"glTF", 2, 12 + 8 + len(json_bytes) + 8 + len(data))
    json_chunk = struct.pack("<I4s", len(json_bytes), b"JSON") + json_bytes
    bin_chunk = struct.pack("<I4s", len(data), b"BIN\x00") + bytes(data)
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_bytes(header + json_chunk + bin_chunk)


def validate_glb(path: Path) -> dict[str, Any]:
    data = path.read_bytes()
    if len(data) < 28:
        raise ValueError("GLB shorter than minimum header")
    magic, version, declared = struct.unpack_from("<4sII", data, 0)
    if magic != b"glTF" or version != 2 or declared != len(data):
        raise ValueError("GLB magic/version/length mismatch")
    json_len, json_type = struct.unpack_from("<I4s", data, 12)
    if json_type != b"JSON" or 20 + json_len + 8 > len(data):
        raise ValueError("GLB JSON chunk invalid")
    doc = json.loads(data[20:20 + json_len].decode("utf-8"))
    bin_header = 20 + json_len
    bin_len, bin_type = struct.unpack_from("<I4s", data, bin_header)
    if bin_type != b"BIN\x00" or bin_header + 8 + bin_len != len(data):
        raise ValueError("GLB BIN chunk invalid")
    if doc.get("asset", {}).get("version") != "2.0":
        raise ValueError("GLB asset version is not 2.0")
    if len(doc.get("buffers", [])) != 1 or doc["buffers"][0].get("byteLength") != bin_len:
        raise ValueError("GLB buffer length mismatch")
    for view in doc.get("bufferViews", []):
        offset = int(view.get("byteOffset", 0))
        length = int(view.get("byteLength", -1))
        if offset < 0 or length < 0 or offset + length > bin_len:
            raise ValueError("GLB bufferView exceeds binary payload")
    return {
        "valid": True,
        "version": version,
        "bytes": len(data),
        "mesh_count": len(doc.get("meshes", [])),
        "accessor_count": len(doc.get("accessors", [])),
        "buffer_view_count": len(doc.get("bufferViews", [])),
    }


def export_one(source: Path, source_root: Path, output_root: Path) -> dict[str, Any]:
    if source.stat().st_size > 64 * 1024 * 1024:
        raise ValueError("source model exceeds 64 MiB file cap")
    try:
        model = inspect_model(source, include_buffers=True)
    except Exception as exc:
        raise ValueError(f"MODEL v19 structural probe rejected: {exc}") from exc
    document, binary, report = build_glb_document(model, source.relative_to(source_root).as_posix())
    relative = source.relative_to(source_root).with_suffix(".glb")
    output = output_root / relative
    write_glb(document, binary, output)
    validation = validate_glb(output)
    report.update({
        "output_glb": str(output),
        "output_bytes": output.stat().st_size,
        "output_validation": validation,
    })
    return report


def export_directory(source_root: Path, output_root: Path, pattern: str, max_files: int, max_total_source_bytes: int) -> dict[str, Any]:
    regex = re.compile(pattern, re.IGNORECASE)
    files = [path for path in sorted(source_root.rglob("*.model")) if regex.search(path.relative_to(source_root).as_posix())]
    rows = []
    total_bytes = 0
    for path in files:
        size = path.stat().st_size
        if len(rows) >= max_files:
            rows.append({"source_model": str(path.relative_to(source_root)), "status": "skipped_file_count_limit"})
            continue
        if total_bytes + size > max_total_source_bytes:
            rows.append({"source_model": str(path.relative_to(source_root)), "status": "skipped_total_source_budget"})
            continue
        total_bytes += size
        try:
            row = export_one(path, source_root, output_root)
            row["status"] = "exported_diagnostic_only"
        except Exception as exc:
            row = {"source_model": str(path.relative_to(source_root)), "status": "rejected_or_unsupported", "reason": str(exc)[:500]}
        rows.append(row)
    exported = sum(row.get("status") == "exported_diagnostic_only" for row in rows)
    result = {
        "format": "keeyx-pes18-static-model-v19-diagnostic-glb-v1",
        "source_directory": str(source_root),
        "output_directory": str(output_root),
        "pattern": pattern,
        "candidate_models": len(files),
        "exported_models": exported,
        "rejected_or_skipped_models": len(rows) - exported,
        "total_source_bytes_considered": total_bytes,
        "runtime_ready": False,
        "entries": rows,
        "limitations": [
            "Static unskinned geometry only; no animation, skeleton or runtime deformation.",
            "Original LightMapG3 shader/material binding is unresolved; neutral material only.",
            "Coordinate system/scale is retained without guessing scene placement.",
            "This output is diagnostic and must not replace the native match scene."
        ]
    }
    output_root.mkdir(parents=True, exist_ok=True)
    (output_root / "static-model-glb-export-report.json").write_text(json.dumps(result, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return result


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source_directory", type=Path)
    parser.add_argument("--output-directory", type=Path, required=True)
    parser.add_argument("--report", type=Path, required=True)
    parser.add_argument("--match-regex", default=r"^common/bg/model/bg/(stadium/st001/model/st_(back|center|front|left|right)[1-3]\.model|pitch/st001/model/pitch\.model|goal/model/goal[LR]\.model)$")
    parser.add_argument("--max-files", type=int, default=40)
    parser.add_argument("--max-total-source-mb", type=int, default=128)
    args = parser.parse_args()
    result = export_directory(args.source_directory, args.output_directory, args.match_regex, args.max_files, args.max_total_source_mb * 1024 * 1024)
    args.report.parent.mkdir(parents=True, exist_ok=True)
    args.report.write_text(json.dumps(result, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({k: result[k] for k in ("candidate_models", "exported_models", "rejected_or_skipped_models", "runtime_ready")}, indent=2))
    if result["candidate_models"] and not result["exported_models"]:
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
