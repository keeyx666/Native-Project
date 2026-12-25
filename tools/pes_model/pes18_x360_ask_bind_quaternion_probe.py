#!/usr/bin/env python3
"""Probe the 27x16-byte X360 ASK rest-rotation candidate against FACE MODEL matrices."""
from __future__ import annotations
import argparse
import json
import math
import struct
import tempfile
from pathlib import Path

try:
    from .pes18_x360_face_bind_skinning_proof import (
        decode_wesys, inv_affine, mul, parse_ask_bytes, NAMES, ASK_PINS,
    )
    from .pes2018_model_structarray_probe import inspect as inspect_model
except ImportError:
    from pes18_x360_face_bind_skinning_proof import (
        decode_wesys, inv_affine, mul, parse_ask_bytes, NAMES, ASK_PINS,
    )
    from pes2018_model_structarray_probe import inspect as inspect_model

Q_TABLE_START = 0x3A0
Q_TABLE_COUNT = 27
Q_TABLE_STRIDE = 16
Q_TABLE_END = Q_TABLE_START + Q_TABLE_COUNT * Q_TABLE_STRIDE
ASK_RECORDS_END = 0x394
ASK_DATA_END = 0x55C
IDENTITY = (0.0, 0.0, 0.0, 1.0)

class AskQuaternionProbeError(ValueError):
    pass

def parse_quaternion_table(data: bytes):
    if len(data) != 1827:
        raise AskQuaternionProbeError("ASK physical size differs from pinned X360 v2 size")
    if Q_TABLE_START % 16 or Q_TABLE_END != 0x550 or Q_TABLE_END > ASK_DATA_END:
        raise AskQuaternionProbeError("27-entry quaternion candidate table bounds are inconsistent")
    if ASK_RECORDS_END > Q_TABLE_START:
        raise AskQuaternionProbeError("quaternion candidate overlaps the 31-record table")
    rows = []
    for i in range(Q_TABLE_COUNT):
        values = struct.unpack_from(">4f", data, Q_TABLE_START + i * Q_TABLE_STRIDE)
        if not all(math.isfinite(v) for v in values):
            raise AskQuaternionProbeError(f"non-finite quaternion candidate at table index {i}")
        norm = math.sqrt(sum(v * v for v in values))
        if not math.isfinite(norm) or abs(norm - 1.0) > 1e-4:
            raise AskQuaternionProbeError(f"non-unit quaternion candidate at table index {i}: {norm}")
        rows.append({
            "table_index": i,
            "ask_bone_index_candidate": i + 2,
            "ask_bone_name_candidate": NAMES[i + 2],
            "xyzw": [float(v) for v in values],
            "norm": norm,
        })
    return {
        "start_offset": Q_TABLE_START,
        "end_offset_exclusive": Q_TABLE_END,
        "stride_bytes": Q_TABLE_STRIDE,
        "entry_count": Q_TABLE_COUNT,
        "byte_order_candidate": "big-endian float32",
        "component_order_candidate": "xyzw",
        "prefix_0x394_to_0x3a0_hex": data[ASK_RECORDS_END:Q_TABLE_START].hex(),
        "suffix_0x550_to_0x55c_hex": data[Q_TABLE_END:ASK_DATA_END].hex(),
        "rows": rows,
    }

def matrix3_from_affine(m):
    return [[m[0],m[1],m[2]],[m[4],m[5],m[6]],[m[8],m[9],m[10]]]

def quat_from_rotation(r):
    trace = r[0][0] + r[1][1] + r[2][2]
    if trace > 0:
        s = math.sqrt(max(0.0, trace + 1.0)) * 2.0
        qw = 0.25 * s
        qx = (r[2][1] - r[1][2]) / s
        qy = (r[0][2] - r[2][0]) / s
        qz = (r[1][0] - r[0][1]) / s
    elif r[0][0] > r[1][1] and r[0][0] > r[2][2]:
        s = math.sqrt(max(0.0, 1.0 + r[0][0] - r[1][1] - r[2][2])) * 2.0
        qw = (r[2][1] - r[1][2]) / s
        qx = 0.25 * s
        qy = (r[0][1] + r[1][0]) / s
        qz = (r[0][2] + r[2][0]) / s
    elif r[1][1] > r[2][2]:
        s = math.sqrt(max(0.0, 1.0 + r[1][1] - r[0][0] - r[2][2])) * 2.0
        qw = (r[0][2] - r[2][0]) / s
        qx = (r[0][1] + r[1][0]) / s
        qy = 0.25 * s
        qz = (r[1][2] + r[2][1]) / s
    else:
        s = math.sqrt(max(0.0, 1.0 + r[2][2] - r[0][0] - r[1][1])) * 2.0
        qw = (r[1][0] - r[0][1]) / s
        qx = (r[0][2] + r[2][0]) / s
        qy = (r[1][2] + r[2][1]) / s
        qz = 0.25 * s
    q = [qx, qy, qz, qw]
    norm = math.sqrt(sum(v * v for v in q))
    if norm <= 0 or not math.isfinite(norm):
        raise AskQuaternionProbeError("matrix-to-quaternion conversion failed")
    return [v / norm for v in q]

def quaternion_angle_degrees(a, b):
    na = math.sqrt(sum(x*x for x in a))
    nb = math.sqrt(sum(x*x for x in b))
    if na <= 0 or nb <= 0:
        raise AskQuaternionProbeError("zero-length quaternion in comparison")
    dot = abs(sum(x*y for x,y in zip(a,b)) / (na*nb))
    dot = min(1.0, max(0.0, dot))
    return math.degrees(2.0 * math.acos(dot))

def rotation_quality(r):
    cols = [[r[row][col] for row in range(3)] for col in range(3)]
    residual = max(
        abs(sum(cols[i][k] * cols[j][k] for k in range(3)) - (1.0 if i == j else 0.0))
        for i in range(3) for j in range(3)
    )
    det = (
        r[0][0]*(r[1][1]*r[2][2]-r[1][2]*r[2][1])
        - r[0][1]*(r[1][0]*r[2][2]-r[1][2]*r[2][0])
        + r[0][2]*(r[1][0]*r[2][1]-r[1][1]*r[2][0])
    )
    return residual, det

def read_face_model_matrices(path: Path):
    raw = path.read_bytes()
    payload = decode_wesys(raw)
    with tempfile.TemporaryDirectory() as td:
        decoded = Path(td) / "face_high_x360.model"
        decoded.write_bytes(payload)
        model = inspect_model(decoded, include_buffers=False)
    if (model.get("model_version"), model.get("bone_name_count"), model.get("geometry_count"),
        model.get("mesh_count")) != (19, 38, 4, 4):
        raise AskQuaternionProbeError("100117 FACE MODEL structure differs from Phase402 source census")
    rows = model.get("bone_matrices_in_file_order", [])
    matrices = {r["bone_name"]: r["raw_float32_values"] for r in rows}
    if len(matrices) != 38 or any(len(v) != 12 for v in matrices.values()):
        raise AskQuaternionProbeError("100117 FACE MODEL Section-0 matrix table is incomplete")
    return raw, payload, matrices

def compare_table_to_model(table, ask, globals_by_name):
    by_index = {row["index"]: row for row in ask["bones"]}
    comparisons = []
    for qrow in table["rows"]:
        bone_index = qrow["ask_bone_index_candidate"]
        bone = by_index.get(bone_index)
        if bone is None or bone["name"] != qrow["ask_bone_name_candidate"]:
            raise AskQuaternionProbeError("candidate 27-entry ASK order does not match parsed name records")
        if bone["name"] not in globals_by_name:
            comparisons.append({"bone": bone["name"], "status": "face_matrix_missing"})
            continue
        parent = bone["parent_name"]
        parent_model_name = "sk_head" if parent == "skf_head" else parent
        if parent_model_name not in globals_by_name:
            comparisons.append({"bone": bone["name"], "status": "ask_parent_matrix_missing",
                                 "ask_parent": parent, "model_parent_candidate": parent_model_name})
            continue
        local = mul(inv_affine(globals_by_name[parent_model_name]), globals_by_name[bone["name"]])
        r = matrix3_from_affine(local)
        ortho_error, determinant = rotation_quality(r)
        model_q = quat_from_rotation(r)
        angle = quaternion_angle_degrees(qrow["xyzw"], model_q)
        comparisons.append({
            "bone": bone["name"], "ask_bone_index": bone_index,
            "ask_parent": parent, "model_parent_candidate": parent_model_name,
            "ask_quaternion_xyzw": qrow["xyzw"],
            "face_model_local_quaternion_xyzw": model_q,
            "angular_error_degrees": angle,
            "matrix_orthogonality_max_error": ortho_error,
            "matrix_rotation_determinant": determinant,
            "status": "match_within_0.01_degree" if angle <= 0.01 else "unresolved_parent_or_bind_semantics",
        })
    valid = [x for x in comparisons if "angular_error_degrees" in x]
    matches = sum(x["angular_error_degrees"] <= 0.01 for x in valid)
    return {
        "compared_bone_count": len(valid),
        "match_threshold_degrees": 0.01,
        "matrix_local_quaternion_matches": matches,
        "unresolved_count": len(valid) - matches,
        "max_matrix_orthogonality_error": max((x["matrix_orthogonality_max_error"] for x in valid), default=None),
        "comparisons": comparisons,
    }


def compare_table_to_root(table, ask, globals_by_name, root_name="sk_head"):
    """Compare candidate ASK rotations in one shared FACE root frame; not a renderer-parent assertion."""
    if root_name not in globals_by_name:
        raise AskQuaternionProbeError(f"shared candidate root {root_name} is missing from FACE matrices")
    root_inverse = inv_affine(globals_by_name[root_name])
    by_index = {row["index"]: row for row in ask["bones"]}
    comparisons = []
    for qrow in table["rows"]:
        bone_index = qrow["ask_bone_index_candidate"]
        bone = by_index.get(bone_index)
        if bone is None or bone["name"] != qrow["ask_bone_name_candidate"]:
            raise AskQuaternionProbeError("root-frame table mapping differs from parsed ASK record")
        name = bone["name"]
        if name not in globals_by_name:
            comparisons.append({"bone": name, "status": "face_matrix_missing"})
            continue
        local = mul(root_inverse, globals_by_name[name])
        rotation = matrix3_from_affine(local)
        ortho_error, determinant = rotation_quality(rotation)
        model_q = quat_from_rotation(rotation)
        angle = quaternion_angle_degrees(qrow["xyzw"], model_q)
        comparisons.append({
            "bone": name,
            "ask_bone_index": bone_index,
            "reference_root": root_name,
            "angular_error_degrees": angle,
            "matrix_orthogonality_max_error": ortho_error,
            "matrix_rotation_determinant": determinant,
            "status": "match_within_0.01_degree" if angle <= 0.01 else "unresolved_root_frame_rotation",
        })
    valid = [row for row in comparisons if "angular_error_degrees" in row]
    matches = sum(row["angular_error_degrees"] <= 0.01 for row in valid)
    return {
        "reference_root": root_name,
        "compared_bone_count": len(valid),
        "match_threshold_degrees": 0.01,
        "matches": matches,
        "unresolved_count": len(valid) - matches,
        "comparisons": comparisons,
    }


def best_parent_rotation_candidates(table, globals_by_name):
    """Search source MODEL matrices for angular matches; returned parents are hypotheses only."""
    rows = []
    for qrow in table["rows"]:
        child = qrow["ask_bone_name_candidate"]
        if child not in globals_by_name:
            rows.append({"bone": child, "best_parent_candidate": None,
                         "best_angular_error_degrees": None})
            continue
        candidates = []
        for parent, parent_global in globals_by_name.items():
            if parent == child:
                continue
            try:
                local = mul(inv_affine(parent_global), globals_by_name[child])
                rotation = matrix3_from_affine(local)
                quat = quat_from_rotation(rotation)
                error = quaternion_angle_degrees(qrow["xyzw"], quat)
            except (AskQuaternionProbeError, ZeroDivisionError):
                continue
            candidates.append((error, parent))
        candidates.sort()
        best = candidates[0] if candidates else (None, None)
        nxt = candidates[1] if len(candidates) > 1 else (None, None)
        rows.append({
            "bone": child,
            "best_parent_candidate": best[1],
            "best_angular_error_degrees": best[0],
            "next_parent_candidate": nxt[1],
            "next_angular_error_degrees": nxt[0],
            "interpretation": "matrix-search candidate only; does not establish runtime parent semantics",
        })
    return rows

def audit(face_model_path: Path, anim_path: Path, render_path: Path):
    model_raw, payload, matrices = read_face_model_matrices(face_model_path)
    globals_by_name = {name: inv_affine(value) for name, value in matrices.items()}
    ask_results = {}
    parsed = {}
    for path in (anim_path, render_path):
        raw = path.read_bytes()
        parsed[path.name] = parse_ask_bytes(raw, path.name, verify_source=True)
        table = parse_quaternion_table(raw)
        comparison = compare_table_to_model(table, parsed[path.name], globals_by_name)
        is_identity = all(all(abs(v-e) <= 1e-7 for v,e in zip(row["xyzw"], IDENTITY))
                          for row in table["rows"])
        ask_results[path.name] = {
            "variant": parsed[path.name]["variant"],
            "source_sha256": parsed[path.name]["sha256"],
            "quaternion_table": {k:v for k,v in table.items() if k != "rows"},
            "all_entries_unit_length_within_1e-4": True,
            "all_entries_identity_quaternion": is_identity,
            "matrix_local_crosscheck": comparison,
            "rows": table["rows"],
        }
    anim_graph = [(x["index"], x["name"], x["parent_index"]) for x in parsed[anim_path.name]["bones"]]
    render_graph = [(x["index"], x["name"], x["parent_index"]) for x in parsed[render_path.name]["bones"]]
    if anim_graph != render_graph:
        raise AskQuaternionProbeError("animation/render ASK names or parent graph differ")
    render = ask_results[render_path.name]
    mismatch_names = [x["bone"] for x in render["matrix_local_crosscheck"]["comparisons"]
                      if x.get("status") == "unresolved_parent_or_bind_semantics"]
    render_table = parse_quaternion_table(render_path.read_bytes())
    render_parsed = parsed[render_path.name]
    root_crosscheck = compare_table_to_root(render_table, render_parsed, globals_by_name, "sk_head")
    parent_candidates = best_parent_rotation_candidates(render_table, globals_by_name)
    if render["matrix_local_crosscheck"]["matrix_local_quaternion_matches"] != 20:
        raise AskQuaternionProbeError("render ASK parent-local quaternion cross-check changed from pinned 20/27 result")
    if root_crosscheck["matches"] != 23:
        raise AskQuaternionProbeError("render ASK sk_head-relative quaternion cross-check changed from pinned 23/27 result")
    return {
        "format": "keeyx-pes18-x360-ask-bind-quaternion-table-probe-v1",
        "status": "27_ENTRY_BIG_ENDIAN_FLOAT4_XYZW_TABLE_CANDIDATE_WITH_PARTIAL_FACE_MATRIX_CROSSCHECK",
        "sources": {
            "face_model_wrapper_sha256": __import__("hashlib").sha256(model_raw).hexdigest(),
            "face_model_decoded_sha256": __import__("hashlib").sha256(payload).hexdigest(),
            "face_anim_ask_sha256": ask_results[anim_path.name]["source_sha256"],
            "face_render_ask_sha256": ask_results[render_path.name]["source_sha256"],
        },
        "candidate_layout": {
            "start_offset_hex": "0x3A0", "end_offset_exclusive_hex": "0x550",
            "entry_count": 27, "entry_stride_bytes": 16,
            "encoding_candidate": "27 consecutive big-endian float32 xyzw unit quaternions",
            "candidate_ask_bone_indices": "2..28 inclusive in source ASK name-table order",
            "prefix_and_suffix_bytes": "12-byte opaque prefix at 0x394 and 12-byte opaque suffix at 0x550",
        },
        "variants": ask_results,
        "render_matrix_local_crosscheck": {
            "matches_within_0_01_degree": render["matrix_local_crosscheck"]["matrix_local_quaternion_matches"],
            "compared": render["matrix_local_crosscheck"]["compared_bone_count"],
            "unresolved_bones": mismatch_names,
        },
        "render_matrix_root_relative_crosscheck": root_crosscheck,
        "best_parent_candidates": parent_candidates,
        "limits": [
            "The contiguous 27-entry table is a strong quaternion-format candidate, not a complete ASK transform definition.",
            "The 27-entry order candidate is retained only after validating each row against the corresponding parsed ASK record index/name.",
            "Seven render entries do not match the local rotation reconstructed under the ASK parent graph. Under a shared sk_head reference frame, the three lower-lip rotations match, raising the rotation-only comparison to 23/27; their XYZ translations still fit the ASK jaw-parent interpretation better. Four eyelid/helper rotations remain open. Candidate parent-search results are not runtime hierarchy proof.",
            "This does not decode GANI packed quaternion axes/signs, vector units, tick timebase, or interpolation.",
            "No actual animation-driven mesh deformation or production GLB/APK approval is claimed.",
        ],
        "gates": {
            "ask_v2_source_hashes_verified": True,
            "27_entry_table_bounds_and_unit_lengths_valid": True,
            "render_table_xyzw_candidate_matches_face_model_parent_local_for_20_of_27": render["matrix_local_crosscheck"]["matrix_local_quaternion_matches"] == 20,
            "render_table_xyzw_candidate_matches_face_model_sk_head_relative_for_23_of_27": root_crosscheck["matches"] == 23,
            "all_27_bone_bind_rotations_proven": False,
            "actual_animation_driven_skinning_validated": False,
            "production_asset_approved": False,
        },
    }

def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--face-model", type=Path, required=True)
    ap.add_argument("--face-anim-ask", type=Path, required=True)
    ap.add_argument("--face-render-ask", type=Path, required=True)
    ap.add_argument("--output", type=Path, required=True)
    args = ap.parse_args()
    try:
        result = audit(args.face_model, args.face_anim_ask, args.face_render_ask)
        code = 0
    except Exception as exc:
        result = {"format": "keeyx-pes18-x360-ask-bind-quaternion-table-probe-v1",
                  "status": "rejected", "error": f"{type(exc).__name__}: {exc}"}
        code = 2
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({
        "status": result.get("status"),
        "render_crosscheck": result.get("render_matrix_local_crosscheck"),
        "gates": result.get("gates"),
        "error": result.get("error"),
    }, indent=2))
    return code

if __name__ == "__main__":
    raise SystemExit(main())
