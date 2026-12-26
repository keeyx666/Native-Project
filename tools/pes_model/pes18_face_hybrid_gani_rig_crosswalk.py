#!/usr/bin/env python3
"""Audit Face GANI ASK units against a candidate hybrid FACE GLB skin palette.

This is a name/weight coverage report only. It does not decode, retarget, or
apply GANI transforms and must never be treated as animation playback proof.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import struct
from collections import Counter
from pathlib import Path
from typing import Any

COMPONENT_FORMATS = {5121: "B", 5123: "H", 5125: "I", 5126: "f"}
TYPE_COMPONENTS = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4, "MAT4": 16}


class CrosswalkError(ValueError):
    pass


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def load_glb(path: Path) -> tuple[dict[str, Any], bytes]:
    data = path.read_bytes()
    if len(data) < 20 or data[:4] != b"glTF":
        raise CrosswalkError("input is not a GLB v2 file")
    _, version, total = struct.unpack_from("<4sII", data, 0)
    if version != 2 or total != len(data):
        raise CrosswalkError("invalid GLB version or declared length")
    offset = 12
    doc = None
    binary = None
    while offset < len(data):
        if offset + 8 > len(data):
            raise CrosswalkError("truncated GLB chunk header")
        size, kind = struct.unpack_from("<II", data, offset)
        offset += 8
        if offset + size > len(data):
            raise CrosswalkError("GLB chunk exceeds declared file length")
        chunk = data[offset:offset + size]
        offset += size
        if kind == 0x4E4F534A:
            if doc is not None:
                raise CrosswalkError("duplicate GLB JSON chunk")
            doc = json.loads(chunk.rstrip(b" \t\r\n\0").decode("utf-8"))
        elif kind == 0x004E4942:
            if binary is not None:
                raise CrosswalkError("duplicate GLB BIN chunk")
            binary = chunk
    if doc is None or binary is None:
        raise CrosswalkError("GLB JSON/BIN chunk missing")
    return doc, binary


def read_accessor(doc: dict[str, Any], binary: bytes, accessor_index: int) -> list[tuple[Any, ...]]:
    try:
        accessor = doc["accessors"][accessor_index]
        view = doc["bufferViews"][accessor["bufferView"]]
        fmt = COMPONENT_FORMATS[accessor["componentType"]]
        components = TYPE_COMPONENTS[accessor["type"]]
    except (KeyError, IndexError) as exc:
        raise CrosswalkError(f"unsupported or invalid accessor {accessor_index}") from exc
    scalar_size = struct.calcsize("<" + fmt)
    row_size = scalar_size * components
    stride = view.get("byteStride", row_size)
    start = view.get("byteOffset", 0) + accessor.get("byteOffset", 0)
    count = accessor["count"]
    if stride < row_size or start < 0 or count < 0 or start + max(0, count - 1) * stride + row_size > len(binary):
        raise CrosswalkError(f"accessor {accessor_index} exceeds GLB binary buffer")
    return [struct.unpack_from("<" + fmt * components, binary, start + i * stride)
            for i in range(count)]


def collect_skin_influences(doc: dict[str, Any], binary: bytes, skin_index: int = 0):
    try:
        skin = doc["skins"][skin_index]
        joint_names = [doc["nodes"][index].get("name", f"node_{index}")
                       for index in skin["joints"]]
    except (KeyError, IndexError) as exc:
        raise CrosswalkError("candidate skin palette is missing") from exc
    influence_vertices: Counter[int] = Counter()
    mesh_details = []
    for mesh_index, mesh in enumerate(doc.get("meshes", [])):
        local = Counter()
        vertex_count = 0
        for primitive in mesh.get("primitives", []):
            attributes = primitive.get("attributes", {})
            if "JOINTS_0" not in attributes or "WEIGHTS_0" not in attributes:
                continue
            joints = read_accessor(doc, binary, attributes["JOINTS_0"])
            weights = read_accessor(doc, binary, attributes["WEIGHTS_0"])
            if len(joints) != len(weights):
                raise CrosswalkError("JOINTS_0 and WEIGHTS_0 vertex counts differ")
            vertex_count += len(joints)
            for joint_row, weight_row in zip(joints, weights):
                active_for_vertex = set()
                for joint_index, weight in zip(joint_row, weight_row):
                    ji = int(joint_index)
                    if weight < -1e-8:
                        raise CrosswalkError("negative skin weight encountered")
                    if weight > 1e-8:
                        if ji < 0 or ji >= len(joint_names):
                            raise CrosswalkError(f"vertex references joint {ji} outside skin palette")
                        active_for_vertex.add(ji)
                for ji in active_for_vertex:
                    local[ji] += 1
        influence_vertices.update(local)
        if vertex_count:
            mesh_details.append({"mesh_index": mesh_index, "mesh_name": mesh.get("name", f"mesh_{mesh_index}"),
                                 "vertices": vertex_count, "active_joint_count": len(local)})
    return joint_names, dict(influence_vertices), mesh_details


def build_crosswalk(ask_bones: list[dict[str, Any]], joint_names: list[str],
                    influence_vertices: dict[int, int], *, face_hybrid_prefix: str = "FACE_HYBRID_"):
    name_to_index = {name: index for index, name in enumerate(joint_names)}
    rows = [{
        "unit_index": 0, "ask_bone_index": None, "ask_bone_name": "RIG_ROOT",
        "mapping_status": "root_motion_not_a_skinned_joint", "candidate_joint_name": None,
        "candidate_joint_index": None, "weighted_vertex_count": 0,
    }]
    for bone in ask_bones:
        name = bone["name"]
        target = None
        status = "unmatched"
        for candidate in (name, face_hybrid_prefix + name):
            if candidate in name_to_index:
                target = candidate
                status = "exact_name"
                break
        if target is None and name == "skf_head":
            for candidate in ("sk_head", face_hybrid_prefix + "sk_head"):
                if candidate in name_to_index:
                    target = candidate
                    status = "candidate_alias_skf_head_to_sk_head"
                    break
        joint_index = name_to_index.get(target) if target else None
        rows.append({
            "unit_index": int(bone["index"]) + 1,
            "ask_bone_index": int(bone["index"]),
            "ask_bone_name": name,
            "mapping_status": status,
            "candidate_joint_name": target,
            "candidate_joint_index": joint_index,
            "weighted_vertex_count": influence_vertices.get(joint_index, 0) if joint_index is not None else 0,
        })
    counts = Counter(row["mapping_status"] for row in rows)
    return {
        "unit_count": len(rows),
        "root_unit_count": counts["root_motion_not_a_skinned_joint"],
        "exact_name_count": counts["exact_name"],
        "candidate_alias_count": counts["candidate_alias_skf_head_to_sk_head"],
        "unmatched_count": counts["unmatched"],
        "rows": rows,
    }


def audit(face_glb: Path, ask_json: Path) -> dict[str, Any]:
    doc, binary = load_glb(face_glb)
    ask_doc = json.loads(ask_json.read_text(encoding="utf-8"))
    ask_bones = ask_doc.get("animation_ask", {}).get("bones")
    if not isinstance(ask_bones, list) or len(ask_bones) != 31:
        raise CrosswalkError("expected the pinned 31-bone animation ASK layout")
    joint_names, influence_vertices, mesh_details = collect_skin_influences(doc, binary, 0)
    crosswalk = build_crosswalk(ask_bones, joint_names, influence_vertices)
    weighted_joint_names = [joint_names[index] for index in sorted(influence_vertices)]
    return {
        "format": "keeyx-pes18-face-hybrid-gani-rig-crosswalk-v1",
        "status": "BONE_IDENTITY_CROSSWALK_CANDIDATE_ONLY",
        "source_face": {"file": face_glb.name, "bytes": face_glb.stat().st_size,
                        "sha256": sha256(face_glb.read_bytes())},
        "source_ask_layout": {"file": ask_json.name, "sha256": sha256(ask_json.read_bytes()),
                              "bone_count": len(ask_bones)},
        "candidate_skin": {
            "joint_count": len(joint_names),
            "weighted_joint_count": len(weighted_joint_names),
            "weighted_joint_names": weighted_joint_names,
            "unweighted_joint_names": [name for i, name in enumerate(joint_names) if i not in influence_vertices],
            "mesh_details": mesh_details,
        },
        "crosswalk": crosswalk,
        "production_gates": {
            "bone_identity_mapping_complete": crosswalk["unmatched_count"] == 0,
            "packed_quaternion_axis_sign_convention_verified": False,
            "animation_to_render_retarget_verified": False,
            "vector_basis_scale_and_timing_verified": False,
            "animated_mesh_deformation_verified": False,
            "android_filament_playback_verified": False,
            "production_animation_approved": False,
        },
        "limitations": [
            "skf_head -> sk_head is a candidate alias, not an exact-name join.",
            "NMdriverB has no verified candidate FACE joint mapping; do not substitute skf_lip_volume without source proof.",
            "GANI group-to-FRIG-to-ASK identity mapping does not prove quaternion composition, vector semantics, timebase, or mesh deformation.",
            "The source GLB contains no animation clips; this report does not embed or apply GANI tracks.",
        ],
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--face-glb", required=True, type=Path)
    parser.add_argument("--ask-layout", required=True, type=Path)
    parser.add_argument("--output-json", required=True, type=Path)
    args = parser.parse_args()
    result = audit(args.face_glb, args.ask_layout)
    args.output_json.parent.mkdir(parents=True, exist_ok=True)
    args.output_json.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"status": result["status"], "crosswalk": {
        key: result["crosswalk"][key] for key in
        ("unit_count", "root_unit_count", "exact_name_count", "candidate_alias_count", "unmatched_count")
    }, "production_gates": result["production_gates"]}, indent=2))


if __name__ == "__main__":
    main()
