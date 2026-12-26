#!/usr/bin/env python3
"""Read-only controlled-pose skinning diagnostics for the FACE v19 sample.

The poses are synthetic controls, not recovered PES18 GANI motion. This tool
checks that the candidate hierarchy and the original 4-lane vertex skinning
streams move the full audited mesh set without changing any source asset.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import struct
from pathlib import Path
from typing import Any

from dt_cpk_face_v19_mesh_geometry_audit import decode_wesys, inspect_payload
from dt_cpk_face_v19_hybrid_cpu_skinning_audit import (
    candidate_globals,
    decode_face,
    mat4,
    multiply,
)


def rotation(axis: int, degrees: float) -> list[list[float]]:
    if axis not in (0, 1, 2):
        raise ValueError("rotation axis must be 0, 1, or 2")
    angle = math.radians(degrees)
    c, s = math.cos(angle), math.sin(angle)
    out = [[1.0, 0.0, 0.0, 0.0],
           [0.0, 1.0, 0.0, 0.0],
           [0.0, 0.0, 1.0, 0.0],
           [0.0, 0.0, 0.0, 1.0]]
    if axis == 0:
        out[1][1], out[1][2], out[2][1], out[2][2] = c, -s, s, c
    elif axis == 1:
        out[0][0], out[0][2], out[2][0], out[2][2] = c, s, -s, c
    else:
        out[0][0], out[0][1], out[1][0], out[1][1] = c, -s, s, c
    return out


def build_pose_globals(
    nodes: dict[str, dict[str, Any]],
    locals_: dict[str, list[list[float]]],
    drivers: dict[str, tuple[int, float]],
) -> dict[str, list[list[float]]]:
    state: dict[str, int] = {}
    posed: dict[str, list[list[float]]] = {}

    def visit(name: str) -> list[list[float]]:
        if state.get(name) == 1:
            raise ValueError(f"pose hierarchy cycle at {name}")
        if state.get(name) == 2:
            return posed[name]
        state[name] = 1
        local = locals_[name]
        if name in drivers:
            axis, angle = drivers[name]
            local = multiply(local, rotation(axis, angle))
        parent = nodes[name].get("render_parent")
        posed[name] = multiply(visit(parent), local) if parent else local
        state[name] = 2
        return posed[name]

    for name in nodes:
        visit(name)
    return posed


def transform_point(matrix: list[list[float]], point: tuple[float, float, float]) -> tuple[float, float, float]:
    return tuple(
        sum(matrix[row][column] * point[column] for column in range(3)) + matrix[row][3]
        for row in range(3)
    )


def extract_mesh_rows(payload: bytes, mesh_base: int, names: list[str], geometry: dict) -> list[dict]:
    rows = []
    for mesh in geometry["meshes"]:
        mesh_index = mesh["mesh_index"]
        mesh_record = mesh["mesh_record_address"]
        _, group_rel, _, _, _, _ = struct.unpack_from(">6I", payload, mesh_record)
        pointer_array = mesh_base + group_rel
        if struct.unpack_from(">3I", payload, pointer_array) != (12, 1, 4):
            raise ValueError(f"mesh {mesh_index}: bone-group pointer header mismatch")
        signed_group_rel = struct.unpack_from(">i", payload, pointer_array + 12)[0]
        group_base = mesh_base + signed_group_rel
        if struct.unpack_from(">3I", payload, group_base) != (16, 1, 12):
            raise ValueError(f"mesh {mesh_index}: bone-group header mismatch")
        entry_rel, entry_type, group_size = struct.unpack_from(">3I", payload, group_base + 16)
        if entry_type != 1 or group_size <= 0:
            raise ValueError(f"mesh {mesh_index}: invalid bone-group record")
        ids = struct.unpack_from(">" + "H" * group_size, payload, group_base + entry_rel)
        if any(index >= len(names) for index in ids):
            raise ValueError(f"mesh {mesh_index}: bone-group global index out of range")
        group_names = [names[index] for index in ids]

        fields = {field["datum_type"]: field for field in mesh["vertex_fields"]}
        pos, idx, weight = fields[2], fields[18], fields[17]
        if (pos["format_id"], idx["format_id"], weight["format_id"]) != (5, 8, 6):
            raise ValueError(f"mesh {mesh_index}: unexpected position/index/weight formats")
        if weight["stride_bytes"] != 16:
            raise ValueError(f"mesh {mesh_index}: expected four float32 weights")
        rows.append({
            "mesh_index": mesh_index,
            "vertex_count": mesh["vertex_count"],
            "group_names": group_names,
            "position_start": pos["start"],
            "index_start": idx["start"],
            "weight_start": weight["start"],
        })
    return rows


def skin_one_pose(
    payload: bytes,
    meshes: list[dict],
    skin_matrices: dict[str, list[list[float]]],
    *,
    moved_epsilon: float,
) -> dict[str, Any]:
    total_vertices = moved = active_lanes = 0
    maximum = 0.0
    square_sum = 0.0
    mesh_results = []
    weight_error_max = 0.0

    for mesh in meshes:
        mesh_index = mesh["mesh_index"]
        count = mesh["vertex_count"]
        palette = mesh["group_names"]
        mesh_moved = 0
        mesh_max = 0.0
        mesh_square_sum = 0.0

        for vertex in range(count):
            position = struct.unpack_from(">3f", payload, mesh["position_start"] + vertex * 12)
            indices = struct.unpack_from(">4B", payload, mesh["index_start"] + vertex * 4)
            weights = struct.unpack_from(">4f", payload, mesh["weight_start"] + vertex * 16)
            if not all(math.isfinite(value) for value in (*position, *weights)):
                raise ValueError(f"mesh {mesh_index} vertex {vertex}: non-finite source value")
            weight_error = abs(sum(weights) - 1.0)
            weight_error_max = max(weight_error_max, weight_error)
            if weight_error > 1e-4:
                raise ValueError(f"mesh {mesh_index} vertex {vertex}: weights do not sum to one")

            output = [0.0, 0.0, 0.0]
            for local_index, weight in zip(indices, weights):
                if weight <= 0.0:
                    continue
                if local_index >= len(palette):
                    raise ValueError(f"mesh {mesh_index} vertex {vertex}: palette index out of range")
                bone = palette[local_index]
                matrix = skin_matrices.get(bone)
                if matrix is None:
                    raise ValueError(f"mesh {mesh_index} vertex {vertex}: missing skin matrix for {bone}")
                transformed = transform_point(matrix, position)
                for axis in range(3):
                    output[axis] += weight * transformed[axis]
                active_lanes += 1

            if not all(math.isfinite(value) for value in output):
                raise ValueError(f"mesh {mesh_index} vertex {vertex}: non-finite skinned position")
            delta = [output[axis] - position[axis] for axis in range(3)]
            distance = math.sqrt(sum(value * value for value in delta))
            mesh_max = max(mesh_max, distance)
            mesh_square_sum += distance * distance
            mesh_moved += int(distance > moved_epsilon)

        mesh_results.append({
            "mesh": mesh_index,
            "vertices": count,
            "moved_vertices": mesh_moved,
            "max_displacement_m": mesh_max,
            "rms_displacement_m": math.sqrt(mesh_square_sum / max(1, count)),
        })
        total_vertices += count
        moved += mesh_moved
        maximum = max(maximum, mesh_max)
        square_sum += mesh_square_sum

    return {
        "vertex_count": total_vertices,
        "moved_vertices": moved,
        "max_displacement_m": maximum,
        "rms_displacement_m": math.sqrt(square_sum / max(1, total_vertices)),
        "max_weight_sum_error": weight_error_max,
        "active_influence_lanes": active_lanes,
        "all_finite": True,
        "moved_vertex_epsilon_m": moved_epsilon,
        "meshes": mesh_results,
    }


def run_diagnostic(model_path: Path, candidate_path: Path) -> dict[str, Any]:
    raw_model = model_path.read_bytes()
    payload = decode_wesys(raw_model)
    payload_hash = hashlib.sha256(payload).hexdigest()
    names, inverse_binds, mesh_base = decode_face(payload)
    geometry = inspect_payload(payload, str(model_path))
    candidate = json.loads(candidate_path.read_text(encoding="utf-8"))
    nodes, globals_, locals_ = candidate_globals(candidate, inverse_binds)
    mesh_rows = extract_mesh_rows(payload, mesh_base, names, geometry)
    vertex_total = sum(row["vertex_count"] for row in mesh_rows)
    if vertex_total != 2258:
        raise ValueError(f"expected the pinned 100013 FACE sample's 2258 vertices, got {vertex_total}")

    poses = {
        "neutral": {},
        "blink_synthetic": {
            "skf_eyelid_t_l": (0, -8.0),
            "skf_eyelid_b_l": (0, 6.0),
            "skf_eyelid_t_r": (0, 8.0),
            "skf_eyelid_b_r": (0, -6.0),
        },
        "mouth_synthetic": {
            "skf_lip_volume": (0, 4.0),
            "skf_lip_b_l": (0, -3.0),
            "skf_lip_b_r": (0, -3.0),
            "skf_lip_b_c": (0, -3.0),
            "skf_lip_t_l": (0, 2.0),
            "skf_lip_t_c": (0, 2.0),
            "skf_lip_t_r": (0, 2.0),
        },
        "brow_synthetic": {
            "skf_brow_o_l": (1, 5.0),
            "skf_brow_o_r": (1, -5.0),
            "skf_brow_i_l": (1, 4.0),
            "skf_brow_i_r": (1, -4.0),
        },
        "jaw_synthetic": {"skf_jaw": (0, 8.0)},
    }

    pose_results = {}
    for pose_name, drivers in poses.items():
        posed_globals = build_pose_globals(nodes, locals_, drivers)
        skin_matrices = {
            name: multiply(posed_globals[name], inverse_binds[name])
            for name in names
        }
        result = skin_one_pose(
            payload, mesh_rows, skin_matrices,
            moved_epsilon=1e-6,
        )
        result["drivers"] = {
            name: {"axis_index": axis, "angle_degrees": angle}
            for name, (axis, angle) in drivers.items()
        }
        result["classification"] = (
            "neutral_rest_consistency" if pose_name == "neutral"
            else "synthetic_controlled_pose_not_a_recovered_GANI_clip"
        )
        pose_results[pose_name] = result

    neutral = pose_results["neutral"]
    if neutral["max_displacement_m"] >= 1e-5:
        raise ValueError("neutral candidate skinning drift exceeds 1e-5 m")
    if neutral["moved_vertices"] != 0:
        raise ValueError("neutral pose moved vertices above the 1e-6 m threshold")
    for pose_name in ("blink_synthetic", "mouth_synthetic", "brow_synthetic", "jaw_synthetic"):
        result = pose_results[pose_name]
        if result["vertex_count"] != 2258 or result["moved_vertices"] == 0 or not result["all_finite"]:
            raise ValueError(f"{pose_name} did not produce finite non-neutral vertex deformation")

    return {
        "format": "keeyx-pes18-phase400-face-v19-multi-pose-diagnostic-v1",
        "source": {
            "path": str(model_path),
            "decoded_payload_sha256": payload_hash,
            "model_version": geometry["model_version"],
            "face_bone_count": len(names),
            "mesh_count": geometry["mesh_count"],
            "vertex_count": vertex_total,
        },
        "hierarchy": {
            "node_count": len(nodes),
            "parent_references_resolved": True,
            "acyclic": True,
            "candidate_global_and_local_transforms": "inverted FACE v19 matrices plus the pinned Phase394 helper references",
        },
        "poses": pose_results,
        "actual_gani_driven_deformation_validated": False,
        "ask_transform_semantics_validated": False,
        "production_skinning_validated": False,
        "production_asset_approved": False,
        "production_assets_modified": False,
        "limitations": [
            "Blink, mouth, brow, and jaw controls are synthetic local rotations, not decoded source GANI transforms.",
            "Neutral rest identity is algebraically coupled to the candidate inverse-bind construction.",
            "This diagnostic proves controlled weighted deformation through the 2258 source vertices only; it does not prove the PES engine animation convention or final visual plausibility.",
        ],
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("model", type=Path)
    parser.add_argument("--candidate", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    report = run_diagnostic(args.model, args.candidate)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({
        "vertex_count": report["source"]["vertex_count"],
        "pose_results": {
            name: {
                "moved_vertices": row["moved_vertices"],
                "max_displacement_m": row["max_displacement_m"],
                "rms_displacement_m": row["rms_displacement_m"],
                "all_finite": row["all_finite"],
            }
            for name, row in report["poses"].items()
        },
        "actual_gani_driven_deformation_validated": False,
        "production_skinning_validated": False,
        "production_assets_modified": False,
    }, indent=2, sort_keys=True))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
