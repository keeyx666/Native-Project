#!/usr/bin/env python3
"""Assemble pinned PES18 body, FACE and hair rest-pose GLBs into one diagnostic GLB.

This operation preserves each source skin palette and inverse-bind accessor.
Five FACE anchors are reused from the body MODEL palette; face-only joints are
kept as global-bind diagnostic nodes. Hair joints are kept as an independent
six-joint palette. No animation hierarchy or runtime retargeting is inferred.
"""
from __future__ import annotations

import argparse
import copy
import hashlib
import json
import math
import struct
from pathlib import Path
from typing import Any


class MergeError(ValueError):
    pass


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def read_glb(path: Path) -> tuple[dict[str, Any], bytearray]:
    data = path.read_bytes()
    if len(data) < 28:
        raise MergeError(f"{path}: GLB too short")
    magic, version, declared = struct.unpack_from("<4sII", data, 0)
    if magic != b"glTF" or version != 2 or declared != len(data):
        raise MergeError(f"{path}: invalid GLB v2 header/length")
    json_len, json_type = struct.unpack_from("<I4s", data, 12)
    if json_type != b"JSON" or 20 + json_len + 8 > len(data):
        raise MergeError(f"{path}: invalid JSON chunk")
    doc = json.loads(data[20:20 + json_len].decode("utf-8"))
    bin_header = 20 + json_len
    bin_len, bin_type = struct.unpack_from("<I4s", data, bin_header)
    if bin_type != b"BIN\x00" or bin_header + 8 + bin_len != len(data):
        raise MergeError(f"{path}: invalid BIN chunk")
    if doc.get("asset", {}).get("version") != "2.0":
        raise MergeError(f"{path}: not glTF 2.0")
    return doc, bytearray(data[bin_header + 8:bin_header + 8 + bin_len])


def write_glb(doc: dict[str, Any], binary: bytearray, path: Path) -> None:
    while len(binary) % 4:
        binary.append(0)
    doc["buffers"] = [{"byteLength": len(binary)}]
    json_data = json.dumps(doc, separators=(",", ":"), ensure_ascii=False).encode("utf-8")
    while len(json_data) % 4:
        json_data += b" "
    total = 12 + 8 + len(json_data) + 8 + len(binary)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(
        struct.pack("<4sII", b"glTF", 2, total)
        + struct.pack("<I4s", len(json_data), b"JSON") + json_data
        + struct.pack("<I4s", len(binary), b"BIN\x00") + bytes(binary)
    )


def mesh_stats(doc: dict[str, Any]) -> dict[str, int]:
    vertices = triangles = 0
    for mesh in doc.get("meshes", []):
        for primitive in mesh.get("primitives", []):
            pos_index = primitive.get("attributes", {}).get("POSITION")
            if pos_index is not None:
                vertices += int(doc["accessors"][pos_index]["count"])
            index = primitive.get("indices")
            if index is not None:
                count = int(doc["accessors"][index]["count"])
                if count % 3:
                    raise MergeError("source primitive index count is not a triangle list")
                triangles += count // 3
    return {"vertices": vertices, "triangles": triangles}


def _append_source(
    target: dict[str, Any],
    target_bin: bytearray,
    source: dict[str, Any],
    source_bin: bytearray,
    *,
    label: str,
    root_node_children: list[int],
    existing_nodes_by_name: dict[str, int],
    reuse_named_joints: bool,
    name_prefix: str = "",
) -> tuple[int, list[int], list[str], int]:
    if len(source.get("skins", [])) != 1:
        raise MergeError(f"{label}: expected exactly one source skin")
    src_skin = source["skins"][0]
    src_joint_ids = list(src_skin.get("joints", []))
    if not src_joint_ids:
        raise MergeError(f"{label}: empty source joint palette")

    while len(target_bin) % 4:
        target_bin.append(0)
    bin_base = len(target_bin)
    target_bin.extend(source_bin)

    view_base = len(target.get("bufferViews", []))
    accessor_base = len(target.get("accessors", []))
    mesh_base = len(target.get("meshes", []))
    material_base = len(target.get("materials", []))
    skin_index = len(target.get("skins", []))

    for view in source.get("bufferViews", []):
        new_view = copy.deepcopy(view)
        new_view["buffer"] = 0
        new_view["byteOffset"] = int(new_view.get("byteOffset", 0)) + bin_base
        target.setdefault("bufferViews", []).append(new_view)

    for accessor in source.get("accessors", []):
        new_accessor = copy.deepcopy(accessor)
        if "bufferView" in new_accessor:
            new_accessor["bufferView"] += view_base
        target.setdefault("accessors", []).append(new_accessor)

    for mesh in source.get("meshes", []):
        new_mesh = copy.deepcopy(mesh)
        for primitive in new_mesh.get("primitives", []):
            primitive["attributes"] = {
                key: value + accessor_base
                for key, value in primitive.get("attributes", {}).items()
            }
            if "indices" in primitive:
                primitive["indices"] += accessor_base
            if "material" in primitive:
                primitive["material"] += material_base
        target.setdefault("meshes", []).append(new_mesh)

    target.setdefault("materials", []).extend(copy.deepcopy(source.get("materials", [])))

    joint_map: dict[int, int] = {}
    new_joint_nodes: list[int] = []
    source_joint_names: list[str] = []
    for joint_node_id in src_joint_ids:
        if joint_node_id < 0 or joint_node_id >= len(source.get("nodes", [])):
            raise MergeError(f"{label}: joint node index out of range")
        source_node = source["nodes"][joint_node_id]
        name = source_node.get("name")
        if not name:
            raise MergeError(f"{label}: unnamed joint node")
        source_joint_names.append(name)
        if reuse_named_joints and name in existing_nodes_by_name:
            joint_map[joint_node_id] = existing_nodes_by_name[name]
            continue
        node = copy.deepcopy(source_node)
        node.pop("children", None)
        node.pop("mesh", None)
        node.pop("skin", None)
        node["name"] = f"{name_prefix}{name}" if name_prefix else name
        node.setdefault("extras", {})["merge_role"] = f"{label.lower()}_global_bind_diagnostic_joint"
        new_index = len(target["nodes"])
        target["nodes"].append(node)
        joint_map[joint_node_id] = new_index
        new_joint_nodes.append(new_index)
        root_node_children.append(new_index)

    source_mesh_nodes = [
        (index, node) for index, node in enumerate(source.get("nodes", []))
        if "mesh" in node
    ]
    if len(source_mesh_nodes) != len(source.get("meshes", [])):
        raise MergeError(f"{label}: every source mesh must have exactly one scene node")

    new_mesh_nodes: list[int] = []
    for _, source_node in source_mesh_nodes:
        node = copy.deepcopy(source_node)
        node.pop("children", None)
        node["name"] = f"{name_prefix}{node.get('name', label + '_mesh')}"
        node["mesh"] = int(node["mesh"]) + mesh_base
        if "skin" in source_node:
            node["skin"] = skin_index
        else:
            node.pop("skin", None)
        new_index = len(target["nodes"])
        target["nodes"].append(node)
        new_mesh_nodes.append(new_index)
        root_node_children.append(new_index)

    skin = copy.deepcopy(src_skin)
    skin["name"] = f"{label}_DIAGNOSTIC_SKIN"
    skin["joints"] = [joint_map[index] for index in src_joint_ids]
    if "inverseBindMatrices" in skin:
        skin["inverseBindMatrices"] += accessor_base
    target.setdefault("skins", []).append(skin)

    return skin_index, new_joint_nodes + new_mesh_nodes, source_joint_names, mesh_base


def validate_merged_glb(path: Path) -> dict[str, Any]:
    doc, binary = read_glb(path)
    if len(doc.get("meshes", [])) != 8:
        raise MergeError(f"expected 8 merged meshes, got {len(doc.get('meshes', []))}")
    if len(doc.get("skins", [])) != 3:
        raise MergeError(f"expected 3 source skins, got {len(doc.get('skins', []))}")
    for skin in doc["skins"]:
        if not skin.get("joints"):
            raise MergeError("empty skin palette in merged asset")
        if any(j < 0 or j >= len(doc["nodes"]) for j in skin["joints"]):
            raise MergeError("merged skin references an invalid joint node")
    for node in doc["nodes"]:
        if "mesh" in node:
            if node["mesh"] < 0 or node["mesh"] >= len(doc["meshes"]):
                raise MergeError("merged node references invalid mesh")
            if "skin" in node and not (0 <= node["skin"] < len(doc["skins"])):
                raise MergeError("merged mesh node references invalid skin")
            if "skin" not in node:
                primitives = doc["meshes"][node["mesh"]].get("primitives", [])
                if any("JOINTS_0" in primitive.get("attributes", {}) or "WEIGHTS_0" in primitive.get("attributes", {}) for primitive in primitives):
                    raise MergeError("unskinned merged mesh still has JOINTS_0/WEIGHTS_0 attributes")
    for mesh in doc["meshes"]:
        for primitive in mesh.get("primitives", []):
            if "material" in primitive and not (0 <= primitive["material"] < len(doc.get("materials", []))):
                raise MergeError("primitive references invalid material")
            for accessor_id in list(primitive.get("attributes", {}).values()) + ([primitive["indices"]] if "indices" in primitive else []):
                if not (0 <= accessor_id < len(doc["accessors"])):
                    raise MergeError("primitive references invalid accessor")
    for view in doc.get("bufferViews", []):
        start = int(view.get("byteOffset", 0))
        end = start + int(view["byteLength"])
        if start < 0 or end > len(binary):
            raise MergeError("bufferView exceeds merged BIN chunk")
    return {
        "valid": True,
        "bytes": path.stat().st_size,
        "sha256": sha256(path.read_bytes()),
        "nodes": len(doc["nodes"]),
        "meshes": len(doc["meshes"]),
        "skins": len(doc["skins"]),
        "skin_joint_counts": [len(s["joints"]) for s in doc["skins"]],
        "materials": len(doc.get("materials", [])),
        "accessors": len(doc.get("accessors", [])),
        "buffer_views": len(doc.get("bufferViews", [])),
    }


def merge_assets(body_path: Path, face_path: Path, hair_path: Path,
                 output_glb: Path, output_report: Path) -> dict[str, Any]:
    body, body_bin = read_glb(body_path)
    face, face_bin = read_glb(face_path)
    hair, hair_bin = read_glb(hair_path)

    if len(body.get("skins", [])) != 1 or len(body.get("meshes", [])) != 1:
        raise MergeError("body source must contain one mesh and one skin")
    if len(face.get("skins", [])) != 1 or len(face.get("meshes", [])) != 4:
        raise MergeError("FACE source must contain four meshes and one skin")
    if len(hair.get("skins", [])) != 1 or len(hair.get("meshes", [])) != 3:
        raise MergeError("hair source must contain two weighted meshes, one static mesh, and one skin palette")
    if len(body.get("scenes", [])) != 1:
        raise MergeError("body source must contain one scene")

    body_nodes_by_name = {
        node["name"]: index for index, node in enumerate(body["nodes"])
        if node.get("name")
    }
    body_scene_roots = list(body["scenes"][0].get("nodes", []))
    root_children: list[int] = []

    body_skin_names = [body["nodes"][node_id]["name"] for node_id in body["skins"][0]["joints"]]
    face_names = [face["nodes"][node_id]["name"] for node_id in face["skins"][0]["joints"]]
    face_shared = [name for name in face_names if name in body_nodes_by_name]
    if len(face_shared) != 5:
        raise MergeError(f"expected five verified shared BODY/FACE palette names, got {face_shared}")

    face_skin_index, face_added_nodes, _, _ = _append_source(
        body, body_bin, face, face_bin, label="FACE",
        root_node_children=root_children, existing_nodes_by_name=body_nodes_by_name,
        reuse_named_joints=True
    )

    face_node_names = set(face_names)
    hair_names = [hair["nodes"][node_id]["name"] for node_id in hair["skins"][0]["joints"]]
    if set(hair_names) - face_node_names:
        raise MergeError(f"hair palette names are not a subset of FACE palette: {sorted(set(hair_names)-face_node_names)}")
    hair_skin_index, hair_added_nodes, _, _ = _append_source(
        body, body_bin, hair, hair_bin, label="HAIR",
        root_node_children=root_children, existing_nodes_by_name=body_nodes_by_name,
        reuse_named_joints=False, name_prefix="PES18_HAIR_"
    )

    root_index = len(body["nodes"])
    root_children = body_scene_roots + root_children
    root = {
        "name": "PES18_PLAYER_100117_BODY_FACE_HAIR_DIAGNOSTIC_ROOT",
        "children": root_children,
        "extras": {
            "status": "DIAGNOSTIC_ONLY_NOT_PRODUCTION",
            "player_identity_matched": False,
            "body_asset": "generic PES18 X360 common playersuit MODEL",
            "face_asset": "DT36 player-folder candidate 100117 FACE high",
            "hair_asset": "DT36 player-folder candidate 100117 HAIR high",
            "face_binding": "five exact-name BODY MODEL palette anchors reused; remaining facial bones use source global binds",
            "hair_binding": "independent six-bone palette retained without inferred parent edges",
            "animation": "disabled; GANI transform basis/timebase and runtime facial parent graph remain unproven",
            "materials": "source material slot names retained; PES shaders and DDS channels not converted",
            "static_hair_geometry": "source hair mesh 0 has 4 vertices and bone IDs but no weight stream; retained as static unskinned geometry without invented weights",
        },
    }
    body["nodes"].append(root)
    body["scenes"][0]["nodes"] = [root_index]
    for skin in body["skins"]:
        skin["skeleton"] = root_index

    stats = {
        "body": mesh_stats(read_glb(body_path)[0]),
        "face": mesh_stats(face),
        "hair": mesh_stats(hair),
    }
    write_glb(body, body_bin, output_glb)
    glb_validation = validate_merged_glb(output_glb)

    report = {
        "status": "DIAGNOSTIC_BODY_FACE_HAIR_RESTPOSE_MERGED",
        "output": output_glb.name,
        "glb": glb_validation,
        "sources": {
            "body_glb_sha256": sha256(body_path.read_bytes()),
            "face_glb_sha256": sha256(face_path.read_bytes()),
            "hair_glb_sha256": sha256(hair_path.read_bytes()),
        },
        "geometry": stats,
        "combined_geometry": {
            "vertices": sum(x["vertices"] for x in stats.values()),
            "triangles": sum(x["triangles"] for x in stats.values()),
        },
        "skeleton": {
            "body_joint_count": len(body_skin_names),
            "face_joint_count": len(face_names),
            "face_shared_body_anchor_names": face_shared,
            "face_added_joint_node_count": len(face_added_nodes) - 4,
            "hair_joint_count": len(hair_names),
            "hair_palette_names": hair_names,
            "skin_count": 3,
        },
        "limitations": [
            "This merged file is a static diagnostic assembly, not an approved production player asset.",
            "The playersuit is generic and has not been identity-matched to player folder 100117.",
            "Five shared FACE/BODY palette names are reused; facial helper-node parent semantics are not proven.",
            "Hair keeps its own six-joint palette; the four-vertex source mesh without weights is preserved as static unskinned geometry.",
            "Neutral materials are used. PES Wrinkle_Face, Wrinkle, Hair, Constant, Overlay and Basic_CNSR shaders and DDS channels are not converted.",
            "No GANI animation is included; quaternion basis, translation units/timebase and live animated deformation remain unproven.",
            "No Android Filament or physical-device rendering test is claimed.",
        ],
    }
    output_report.parent.mkdir(parents=True, exist_ok=True)
    output_report.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return report


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--body", type=Path, required=True)
    parser.add_argument("--face", type=Path, required=True)
    parser.add_argument("--hair", type=Path, required=True)
    parser.add_argument("--output-glb", type=Path, required=True)
    parser.add_argument("--output-report", type=Path, required=True)
    args = parser.parse_args()
    report = merge_assets(args.body, args.face, args.hair, args.output_glb, args.output_report)
    print(json.dumps({
        "status": report["status"],
        "glb": report["glb"],
        "geometry": report["combined_geometry"],
        "skeleton": report["skeleton"],
    }, indent=2))


if __name__ == "__main__":
    main()
