#!/usr/bin/env python3
"""Integrate PES18 shirt-out UV geometry and club kit atlases into the match GLB.

The existing player torso entities and their animation transforms remain unchanged.
Four torso mesh variants are upgraded to the UV-bearing PES18 shirt-out geometry and
six team/role texture materials are embedded in the GLB for runtime material selection.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import struct
from pathlib import Path
from typing import Any

from PIL import Image

GLB_MAGIC = 0x46546C67
JSON_CHUNK = 0x4E4F534A
BIN_CHUNK = 0x004E4942
TORSO_MESHES = (17, 18, 19, 20)
SOURCE_SHIRT_NODE = "PES18_100117_SHIRT_OUT_NODE_0"
SOURCE_SHIRT_SHA256 = "978f19f39111b60bf0e816cabe5c4e275de60bdefc30c7438318e31e2c101579"
MATERIALS = (
    (100, "p1", "KX_PES18_TEAM_100_P1", "u0100p1.dds", "DEF_1st"),
    (100, "p2", "KX_PES18_TEAM_100_P2", "u0100p2.dds", "DEF_2nd"),
    (100, "g1", "KX_PES18_TEAM_100_G1", "u0100g1.dds", "DEF_GK1st"),
    (101, "p1", "KX_PES18_TEAM_101_P1", "u0101p1.dds", "DEF_1st"),
    (101, "p2", "KX_PES18_TEAM_101_P2", "u0101p2.dds", "DEF_2nd"),
    (101, "g1", "KX_PES18_TEAM_101_G1", "u0101g1.dds", "DEF_GK1st"),
)
COMPONENTS = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4}
COMPONENT_FORMATS = {5121: ("B", 1), 5123: ("H", 2), 5125: ("I", 4), 5126: ("f", 4)}


class IntegrationError(ValueError):
    pass


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def read_glb(path: Path) -> tuple[dict[str, Any], bytearray]:
    raw = path.read_bytes()
    if len(raw) < 20:
        raise IntegrationError(f"GLB too small: {path}")
    magic, version, total = struct.unpack_from("<III", raw, 0)
    if magic != GLB_MAGIC or version != 2 or total != len(raw):
        raise IntegrationError(f"invalid GLB header: {path}")
    offset, doc, binary = 12, None, None
    while offset < len(raw):
        if offset + 8 > len(raw):
            raise IntegrationError("truncated GLB chunk header")
        length, kind = struct.unpack_from("<II", raw, offset)
        offset += 8
        if length % 4 or offset + length > len(raw):
            raise IntegrationError("invalid GLB chunk bounds/alignment")
        payload = raw[offset:offset + length]
        offset += length
        if kind == JSON_CHUNK:
            if doc is not None:
                raise IntegrationError("duplicate GLB JSON chunk")
            doc = json.loads(payload.decode("utf-8").rstrip(" \t\r\n\0"))
        elif kind == BIN_CHUNK:
            if binary is not None:
                raise IntegrationError("duplicate GLB BIN chunk")
            binary = bytearray(payload)
    if doc is None or binary is None or len(doc.get("buffers", [])) != 1:
        raise IntegrationError("GLB must have one JSON, one BIN chunk and one buffer")
    declared = int(doc["buffers"][0].get("byteLength", -1))
    if declared < 0 or declared > len(binary) or len(binary) - declared > 3:
        raise IntegrationError("GLB binary buffer length mismatch")
    return doc, binary[:declared]


def write_glb(doc: dict[str, Any], binary: bytearray, path: Path) -> None:
    while len(binary) % 4:
        binary.append(0)
    doc["buffers"][0]["byteLength"] = len(binary)
    json_bytes = json.dumps(doc, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    while len(json_bytes) % 4:
        json_bytes += b" "
    total = 12 + 8 + len(json_bytes) + 8 + len(binary)
    out = bytearray(struct.pack("<III", GLB_MAGIC, 2, total))
    out += struct.pack("<II", len(json_bytes), JSON_CHUNK) + json_bytes
    out += struct.pack("<II", len(binary), BIN_CHUNK) + binary
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(out)


def read_accessor(doc: dict[str, Any], binary: bytes | bytearray, index: int):
    acc = doc["accessors"][index]
    if "bufferView" not in acc or "sparse" in acc:
        raise IntegrationError("sparse or bufferless accessors are not supported")
    view = doc["bufferViews"][int(acc["bufferView"])]
    if int(view.get("buffer", 0)) != 0:
        raise IntegrationError("accessor references non-zero GLB buffer")
    component_type = int(acc["componentType"])
    if component_type not in COMPONENT_FORMATS:
        raise IntegrationError(f"unsupported accessor componentType: {component_type}")
    fmt, size = COMPONENT_FORMATS[component_type]
    components = COMPONENTS.get(acc.get("type"))
    if components is None:
        raise IntegrationError(f"unsupported accessor type: {acc.get('type')}")
    count = int(acc["count"])
    packed = size * components
    stride = int(view.get("byteStride", packed))
    if stride < packed:
        raise IntegrationError("accessor byteStride smaller than element")
    start = int(view.get("byteOffset", 0)) + int(acc.get("byteOffset", 0))
    end = start + ((count - 1) * stride + packed if count else 0)
    if start < 0 or end > len(binary):
        raise IntegrationError("accessor data outside binary buffer")
    rows = [struct.unpack_from("<" + fmt * components, binary, start + i * stride) for i in range(count)]
    return rows, acc


def append_view(doc, binary: bytearray, data: bytes, target: int | None = None) -> int:
    while len(binary) % 4:
        binary.append(0)
    offset = len(binary)
    binary.extend(data)
    row = {"buffer": 0, "byteOffset": offset, "byteLength": len(data)}
    if target is not None:
        row["target"] = target
    doc.setdefault("bufferViews", []).append(row)
    return len(doc["bufferViews"]) - 1


def append_accessor(doc, view: int, count: int, kind: str, component: int = 5126,
                    minimum=None, maximum=None) -> int:
    row = {"bufferView": view, "componentType": component, "count": count, "type": kind}
    if minimum is not None:
        row["min"] = minimum
    if maximum is not None:
        row["max"] = maximum
    doc.setdefault("accessors", []).append(row)
    return len(doc["accessors"]) - 1


def write_float_accessor(doc, binary, rows, kind):
    dims = COMPONENTS[kind]
    if not rows or any(len(row) != dims or not all(math.isfinite(float(v)) for v in row) for row in rows):
        raise IntegrationError(f"invalid or empty {kind} accessor data")
    flat = [float(v) for row in rows for v in row]
    view = append_view(doc, binary, struct.pack("<" + "f" * len(flat), *flat), 34962)
    mins = [min(row[i] for row in rows) for i in range(dims)]
    maxs = [max(row[i] for row in rows) for i in range(dims)]
    return append_accessor(doc, view, len(rows), kind, 5126, mins, maxs)


def write_index_accessor(doc, binary, values, component_type):
    fmt, size = COMPONENT_FORMATS.get(component_type, (None, None))
    if not values or fmt not in ("H", "I"):
        raise IntegrationError("source shirt indices must be unsigned short or unsigned int")
    if min(values) < 0 or max(values) >= (1 << (size * 8)):
        raise IntegrationError("source shirt index does not fit source component type")
    view = append_view(doc, binary, struct.pack("<" + fmt * len(values), *values), 34963)
    return append_accessor(doc, view, len(values), "SCALAR", component_type,
                           [float(min(values))], [float(max(values))])


def fit_shirt_to_torso(source, target):
    if not source or not target:
        raise IntegrationError("shirt or torso geometry is empty")
    src_min = [min(row[i] for row in source) for i in range(3)]
    src_max = [max(row[i] for row in source) for i in range(3)]
    dst_min = [min(row[i] for row in target) for i in range(3)]
    dst_max = [max(row[i] for row in target) for i in range(3)]
    scale = []
    for axis in range(3):
        src_extent, dst_extent = src_max[axis] - src_min[axis], dst_max[axis] - dst_min[axis]
        if src_extent <= 1e-6 or dst_extent <= 1e-6:
            raise IntegrationError("shirt-to-torso bounds contain a degenerate axis")
        scale.append(dst_extent / src_extent)
    fitted = [tuple(dst_min[a] + (row[a] - src_min[a]) * scale[a] for a in range(3)) for row in source]
    return fitted, {
        "source_bounds_min": src_min,
        "source_bounds_max": src_max,
        "target_torso_bounds_min": dst_min,
        "target_torso_bounds_max": dst_max,
        "scale_xyz": scale,
        "position_fit": "axis-aligned PES18 shirt-out bounds fitted to existing runtime torso bounds",
    }


def transform_normals(normals, scale):
    output = []
    for row in normals:
        transformed = [float(row[i]) / scale[i] for i in range(3)]
        length = math.sqrt(sum(v * v for v in transformed))
        if not math.isfinite(length) or length < 1e-8:
            raise IntegrationError("source shirt contains an invalid normal")
        output.append(tuple(v / length for v in transformed))
    return output


def decode_texture_to_png(path: Path):
    if not path.is_file():
        raise IntegrationError(f"required kit texture missing: {path}")
    source = path.read_bytes()
    if not source.startswith(b"DDS ") or len(source) < 128 or struct.unpack_from("<I", source, 4)[0] != 124:
        raise IntegrationError(f"kit texture is not a decoded DDS payload: {path.name}")
    flags, height, width, linear_size, depth, mip_count = struct.unpack_from("<6I", source, 8)
    pf_flags, fourcc = struct.unpack_from("<2I", source, 80)
    fmt = fourcc.to_bytes(4, "little").decode("ascii", "replace")
    block_bytes = {"DXT1": 8, "DXT3": 16, "DXT5": 16}.get(fmt)
    if block_bytes is None or not (pf_flags & 0x4):
        raise IntegrationError(f"unsupported kit DDS FOURCC/format: {path.name} {fmt}")
    if width <= 0 or height <= 0 or width > 8192 or height > 8192:
        raise IntegrationError(f"invalid DDS dimensions: {path.name} {width}x{height}")
    mip_levels = max(1, mip_count)
    if mip_levels > max(width, height).bit_length():
        raise IntegrationError(f"invalid DDS mip count: {path.name} {mip_levels}")
    base_size, chain_size = 0, 0
    w, h = width, height
    for level in range(mip_levels):
        level_size = ((w + 3) // 4) * ((h + 3) // 4) * block_bytes
        chain_size += level_size
        if level == 0:
            base_size = level_size
        w, h = max(1, w // 2), max(1, h // 2)
    if len(source) != 128 + chain_size or linear_size not in (0, base_size, chain_size):
        raise IntegrationError(f"DDS block/mip-chain size mismatch: {path.name}")
    from io import BytesIO
    try:
        with Image.open(path) as image:
            image.load()
            rgba = image.convert("RGBA")
            if rgba.size != (width, height):
                raise IntegrationError(f"Pillow DDS dimension mismatch: {path.name}")
            out = BytesIO()
            rgba.save(out, format="PNG", optimize=True, compress_level=9)
            png = out.getvalue()
    except Exception as exc:
        raise IntegrationError(f"DDS decode failed for {path.name}: {exc}") from exc
    return png, {
        "source_file": path.name, "source_size_bytes": len(source), "source_sha256": sha256(source),
        "decoded_width": width, "decoded_height": height, "source_fourcc": fmt,
        "mip_count": mip_levels, "base_level_payload_bytes": base_size,
        "mip_chain_payload_bytes": chain_size, "png_size_bytes": len(png),
        "png_sha256": sha256(png), "decoder": "Pillow DDS plugin",
    }


def integrate_match_glb(match_glb: Path, source_shirt_glb: Path, texture_paths: dict,
                         output_glb: Path, report_path: Path):
    required = {(team_id, role) for team_id in (100, 101) for role in ("p1", "p2", "g1")}
    missing = required - set(texture_paths)
    if missing:
        raise IntegrationError(f"missing Team-ID/role kit atlases: {sorted(missing)}")

    target_doc, target_bin = read_glb(match_glb)
    source_doc, source_bin = read_glb(source_shirt_glb)
    source_nodes = [row for row in source_doc.get("nodes", []) if row.get("name") == SOURCE_SHIRT_NODE]
    if len(source_nodes) != 1 or "mesh" not in source_nodes[0]:
        raise IntegrationError(f"source shirt node {SOURCE_SHIRT_NODE} not found exactly once")
    source_mesh = source_doc["meshes"][int(source_nodes[0]["mesh"])]
    if len(source_mesh.get("primitives", [])) != 1:
        raise IntegrationError("PES18 shirt-out source must contain one primitive")
    primitive = source_mesh["primitives"][0]
    attrs = primitive.get("attributes", {})
    if not all(k in attrs for k in ("POSITION", "NORMAL", "TEXCOORD_0")):
        raise IntegrationError("PES18 shirt-out source requires POSITION, NORMAL and TEXCOORD_0")
    source_pos, _ = read_accessor(source_doc, source_bin, int(attrs["POSITION"]))
    source_normals, _ = read_accessor(source_doc, source_bin, int(attrs["NORMAL"]))
    source_uv, _ = read_accessor(source_doc, source_bin, int(attrs["TEXCOORD_0"]))
    source_indices, source_index_accessor = read_accessor(source_doc, source_bin, int(primitive["indices"]))
    indices = [int(row[0]) for row in source_indices]
    if not source_pos or len(source_pos) != len(source_normals) or len(source_pos) != len(source_uv):
        raise IntegrationError("PES18 shirt-out vertex attribute counts do not match")
    if not indices or len(indices) % 3 or min(indices) < 0 or max(indices) >= len(source_pos):
        raise IntegrationError("PES18 shirt-out index data is invalid")
    if any(not 0.0 <= float(v) <= 1.0 for row in source_uv for v in row[:2]):
        raise IntegrationError("PES18 shirt-out UV coordinates outside 0..1")

    target_positions, _ = read_accessor(
        target_doc, target_bin,
        int(target_doc["meshes"][TORSO_MESHES[0]]["primitives"][0]["attributes"]["POSITION"])
    )
    fitted_pos, fit = fit_shirt_to_torso(source_pos, target_positions)
    scale = fit["scale_xyz"]
    fitted_normals = transform_normals(source_normals, scale)
    pos_accessor = write_float_accessor(target_doc, target_bin, fitted_pos, "VEC3")
    normal_accessor = write_float_accessor(target_doc, target_bin, fitted_normals, "VEC3")
    uv_accessor = write_float_accessor(target_doc, target_bin, [(float(row[0]), float(row[1])) for row in source_uv], "VEC2")
    index_accessor = write_index_accessor(target_doc, target_bin, indices, int(source_index_accessor["componentType"]))
    shared_attributes = {"POSITION": pos_accessor, "NORMAL": normal_accessor, "TEXCOORD_0": uv_accessor}

    mesh_reports = []
    for mesh_index in TORSO_MESHES:
        mesh = target_doc["meshes"][mesh_index]
        if len(mesh.get("primitives", [])) != 1:
            raise IntegrationError(f"torso mesh {mesh_index} must contain one primitive")
        current = mesh["primitives"][0]
        if int(current.get("mode", 4)) != 4:
            raise IntegrationError(f"torso mesh {mesh_index} is not triangle geometry")
        original_material = current.get("material")
        current["attributes"] = dict(shared_attributes)
        current["indices"] = index_accessor
        current["mode"] = 4
        mesh.setdefault("extras", {})["pes18ShirtOutGeometry"] = {
            "source_model": "common/character1/model/character/uniform/nocloth/shirt_out.model",
            "source_model_sha256": SOURCE_SHIRT_SHA256,
            "source_glb_mesh": source_mesh.get("name"),
            "source_glb_vertices": len(source_pos),
            "source_glb_triangles": len(indices) // 3,
            "source_uv_preserved": True,
            "runtime_skinning": False,
            "animation_binding": "existing player torso transform (rigid torso segment)",
            "original_fallback_material": original_material,
        }
        mesh_reports.append({"mesh_index": mesh_index, "mesh_name": mesh.get("name"),
                             "vertices": len(fitted_pos), "triangles": len(indices) // 3,
                             "texcoord_accessor": uv_accessor})

    sampler_index = len(target_doc.setdefault("samplers", []))
    target_doc["samplers"].append({"magFilter": 9729, "minFilter": 9987, "wrapS": 10497, "wrapT": 10497})
    texture_reports, texture_indices = [], {}
    for team_id, role, material_name, file_name, descriptor in MATERIALS:
        png, info = decode_texture_to_png(texture_paths[(team_id, role)])
        view = append_view(target_doc, target_bin, png)
        image_index = len(target_doc.setdefault("images", []))
        target_doc["images"].append({"name": f"PES18_TEAM_{team_id}_{role.upper()}_ATLAS",
                                     "bufferView": view, "mimeType": "image/png"})
        texture_index = len(target_doc.setdefault("textures", []))
        target_doc["textures"].append({"name": f"PES18_TEAM_{team_id}_{role.upper()}_TEXTURE",
                                       "sampler": sampler_index, "source": image_index})
        material_index = len(target_doc.setdefault("materials", []))
        target_doc["materials"].append({
            "name": material_name,
            "pbrMetallicRoughness": {
                "baseColorFactor": [1.0, 1.0, 1.0, 1.0],
                "baseColorTexture": {"index": texture_index, "texCoord": 0},
                "metallicFactor": 0.0, "roughnessFactor": 0.82,
            },
            "extras": {
                "source_release": "leeyx-body-v11", "team_id": team_id,
                "kit_variant": role, "source_descriptor_variant": descriptor,
                "source_texture": file_name, "source_dds_sha256": info["source_sha256"],
                "decoded_png_sha256": info["png_sha256"],
            },
        })
        texture_indices[(team_id, role)] = texture_index
        texture_reports.append({**info, "team_id": team_id, "role": role,
                                "texture_index": texture_index, "material_index": material_index,
                                "material_name": material_name, "descriptor_variant": descriptor})

    target_doc.setdefault("asset", {}).setdefault("extras", {})["pes18KitTextureIntegration"] = {
        "status": "source_assets_embedded_uv_geometry_replaced",
        "source_model": "common/character1/model/character/uniform/nocloth/shirt_out.model",
        "source_model_sha256": SOURCE_SHIRT_SHA256,
        "team_ids": [100, 101], "variants": ["p1", "p2", "g1"],
        "torso_meshes": list(TORSO_MESHES),
        "torso_mesh_geometry_vertices": len(fitted_pos),
        "torso_mesh_geometry_triangles": len(indices) // 3,
        "uv_source": "PES18 shirt_out.MODEL v19 UVs, preserved without reprojection",
        "runtime_skinning": False,
        "runtime_binding": "FilamentMatchSceneView assigns named per-player MaterialInstance to existing torso renderable; torso transforms remain unchanged",
        "fit": fit,
    }
    write_glb(target_doc, target_bin, output_glb)
    final_doc, final_bin = read_glb(output_glb)
    for mesh_index in TORSO_MESHES:
        attrs = final_doc["meshes"][mesh_index]["primitives"][0]["attributes"]
        if "TEXCOORD_0" not in attrs:
            raise IntegrationError(f"integrated torso mesh {mesh_index} lost TEXCOORD_0")
        for key in ("POSITION", "NORMAL", "TEXCOORD_0"):
            values, _ = read_accessor(final_doc, final_bin, int(attrs[key]))
            if len(values) != len(fitted_pos):
                raise IntegrationError(f"integrated torso mesh {mesh_index} {key} count mismatch")
    for row in MATERIALS:
        if not any(m.get("name") == row[2] for m in final_doc.get("materials", [])):
            raise IntegrationError(f"integrated material missing: {row[2]}")

    report = {
        "format": "keeyx-pes18-runtime-match-kit-texture-integration-v1",
        "status": "complete",
        "source_match_glb_sha256": sha256(match_glb.read_bytes()),
        "output_match_glb": str(output_glb),
        "output_match_glb_size_bytes": output_glb.stat().st_size,
        "output_match_glb_sha256": sha256(output_glb.read_bytes()),
        "source_shirt_glb_sha256": sha256(source_shirt_glb.read_bytes()),
        "source_shirt_model_sha256": SOURCE_SHIRT_SHA256,
        "fit": fit, "integrated_torso_meshes": mesh_reports, "textures": texture_reports,
        "materials": [{"name": row[2], "team_id": row[0], "role": row[1],
                       "texture_index": texture_indices[(row[0], row[1])]} for row in MATERIALS],
        "runtime_constraints": [
            "PES18 shirt-out UVs and geometry are preserved from the pinned player100117 diagnostic GLB source.",
            "The shirt-out geometry replaces the existing four torso mesh variants; each player retains the existing torso transform and deterministic animation updates.",
            "This is rigid torso-segment animation, not vertex skinning or cloth simulation.",
            "Automatic club materials are embedded for Team IDs 100 and 101 (P1, P2, G1); other clubs retain their current fallback material until their atlas is validated.",
            "Runtime selects P1 for home outfield players, P2 for away outfield players, and G1 for either goalkeeper when the corresponding Team ID is one of the validated clubs 100 or 101.",
        ],
    }
    report_path.parent.mkdir(parents=True, exist_ok=True)
    report_path.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\\n", encoding="utf-8")
    return report


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--match-glb", type=Path, required=True)
    parser.add_argument("--source-shirt-glb", type=Path, required=True)
    parser.add_argument("--output-glb", type=Path, required=True)
    parser.add_argument("--report", type=Path, required=True)
    for team_id in (100, 101):
        for role in ("p1", "p2", "g1"):
            parser.add_argument(f"--team{team_id}-{role}", type=Path, required=True)
    args = parser.parse_args()
    paths = {
        (100, "p1"): args.team100_p1, (100, "p2"): args.team100_p2, (100, "g1"): args.team100_g1,
        (101, "p1"): args.team101_p1, (101, "p2"): args.team101_p2, (101, "g1"): args.team101_g1,
    }
    report = integrate_match_glb(args.match_glb, args.source_shirt_glb, paths, args.output_glb, args.report)
    print(json.dumps({"status": report["status"], "output_glb": report["output_match_glb"],
                      "output_size": report["output_match_glb_size_bytes"],
                      "vertices": report["integrated_torso_meshes"][0]["vertices"],
                      "textures": len(report["textures"]), "sha256": report["output_match_glb_sha256"]}))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
