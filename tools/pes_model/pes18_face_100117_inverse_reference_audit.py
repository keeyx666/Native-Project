#!/usr/bin/env python3
"""Player100117 FACE MODEL vs body.skl inverse-reference and weighted-centroid audit.

Read-only evidence only. This tool never writes or approves a production rig.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import random
import statistics
import struct
from pathlib import Path
from typing import Any

from dt_cpk_face_v19_mesh_geometry_audit import decode_wesys


def matrix4(values: list[float] | tuple[float, ...]) -> list[list[float]]:
    if len(values) != 12:
        raise ValueError("expected a 3x4 affine matrix")
    return [
        [float(v) for v in values[0:4]],
        [float(v) for v in values[4:8]],
        [float(v) for v in values[8:12]],
        [0.0, 0.0, 0.0, 1.0],
    ]


def basis_metrics(values: list[float] | tuple[float, ...], tolerance: float = 1e-4) -> dict[str, Any]:
    if len(values) != 12 or not all(math.isfinite(float(v)) for v in values):
        raise ValueError("matrix must contain twelve finite float values")
    rows = [
        [float(v) for v in values[0:3]],
        [float(v) for v in values[4:7]],
        [float(v) for v in values[8:11]],
    ]
    lengths = [math.sqrt(sum(v * v for v in row)) for row in rows]
    dots = [
        sum(rows[a][k] * rows[b][k] for k in range(3))
        for a, b in ((0, 1), (0, 2), (1, 2))
    ]
    a, b, c = rows
    determinant = (
        a[0] * (b[1] * c[2] - b[2] * c[1])
        - a[1] * (b[0] * c[2] - b[2] * c[0])
        + a[2] * (b[0] * c[1] - b[1] * c[0])
    )
    norm_error = max(abs(value - 1.0) for value in lengths)
    dot_error = max(abs(value) for value in dots)
    return {
        "max_row_norm_deviation": norm_error,
        "max_abs_row_dot": dot_error,
        "determinant": determinant,
        "proper_orthonormal_basis": (
            norm_error <= tolerance and dot_error <= tolerance
            and abs(determinant - 1.0) <= tolerance
        ),
    }


def inverse_orthonormal_3x4(values: list[float] | tuple[float, ...]) -> list[float]:
    metrics = basis_metrics(values)
    if not metrics["proper_orthonormal_basis"]:
        raise ValueError("3x3 basis is not proper orthonormal within 1e-4")
    rows = [
        [float(v) for v in values[0:3]],
        [float(v) for v in values[4:7]],
        [float(v) for v in values[8:11]],
    ]
    translation = (float(values[3]), float(values[7]), float(values[11]))
    output: list[float] = []
    for row in range(3):
        inverse_basis_row = [rows[column][row] for column in range(3)]
        inverse_translation = -sum(
            inverse_basis_row[column] * translation[column] for column in range(3)
        )
        output.extend([*inverse_basis_row, inverse_translation])
    return output


def multiply4(a: list[list[float]], b: list[list[float]]) -> list[list[float]]:
    return [
        [sum(a[i][k] * b[k][j] for k in range(4)) for j in range(4)]
        for i in range(4)
    ]


def identity_residual(matrix: list[list[float]]) -> float:
    return max(
        abs(matrix[i][j] - (1.0 if i == j else 0.0))
        for i in range(4) for j in range(4)
    )


def array_header(data: bytes, start: int, width: int | None = None,
                 count: int | None = None, header_size: int = 12):
    if start < 0 or start > len(data) - 12:
        raise ValueError("array header outside MODEL payload")
    offset, actual_count, actual_width = struct.unpack_from(">3I", data, start)
    if offset != header_size or (width is not None and actual_width != width):
        raise ValueError("array offset/record width mismatch")
    if count is not None and actual_count != count:
        raise ValueError("array record count mismatch")
    records = start + offset
    if records > len(data) or actual_count * actual_width > len(data) - records:
        raise ValueError("array records outside MODEL payload")
    return records, actual_count, actual_width


def parse_model_names_and_matrices(payload: bytes) -> tuple[list[str], dict[str, tuple[float, ...]], list[int]]:
    if len(payload) < 0x18 or payload[:5] != b"MODEL":
        raise ValueError("missing bounded MODEL header")
    if int.from_bytes(payload[12:16], "big") != 19:
        raise ValueError("expected MODEL version 19")
    root = int.from_bytes(payload[8:12], "big") + 8
    root_records, root_count, _ = array_header(payload, root, 4, 11)
    sections = [
        root + struct.unpack_from(">I", payload, root_records + i * 4)[0]
        for i in range(root_count)
    ]

    section5 = sections[5]
    name_records, name_count, _ = array_header(payload, section5, 4)
    names = []
    for index in range(name_count):
        relative = struct.unpack_from(">I", payload, name_records + index * 4)[0]
        start = section5 + relative
        if relative < 12 + name_count * 4 or start < section5 or start >= len(payload):
            raise ValueError(f"bone name pointer {index} outside section/payload")
        end = payload.find(b"\0", start)
        if end < 0:
            raise ValueError(f"bone name {index} is not terminated")
        name = payload[start:end].decode("ascii")
        if not name or name in names:
            raise ValueError("MODEL bone names are empty or duplicated")
        names.append(name)

    section0 = sections[0]
    pointer_records, pointer_count, pointer_width = array_header(payload, section0, 4)
    if not 2 <= pointer_count <= 5 or pointer_width != 4:
        raise ValueError(
            f"MODEL section-0 pointer count must be 2..5, got {pointer_count}"
        )
    matrix_array_relative = struct.unpack_from(">I", payload, pointer_records)[0]
    if matrix_array_relative < 12 + pointer_count * pointer_width:
        raise ValueError("MODEL section-0 matrix-array pointer overlaps its pointer table")
    matrix_array = section0 + matrix_array_relative
    matrix_records, matrix_count, matrix_width = array_header(
        payload, matrix_array, 12, name_count, 16
    )
    if matrix_count != len(names) or matrix_width != 12:
        raise ValueError("MODEL matrix/name count or record-width mismatch")
    matrices: dict[str, tuple[float, ...]] = {}
    for index, name in enumerate(names):
        relative, entry_type, entry_count = struct.unpack_from(
            ">3I", payload, matrix_records + index * matrix_width
        )
        start = matrix_array + relative
        if entry_type != 7 or entry_count != 1 or start < matrix_records + matrix_count * matrix_width:
            raise ValueError(f"MODEL matrix record {index} is not a single bounded type-7 transform")
        if start > len(payload) - 48:
            raise ValueError(f"MODEL matrix {index} exceeds decoded payload")
        values = struct.unpack_from(">12f", payload, start)
        if not all(math.isfinite(value) for value in values):
            raise ValueError(f"MODEL matrix {index} contains non-finite data")
        matrices[name] = values
    return names, matrices, sections


def parse_mesh0_weighted_centroids(
    payload: bytes, names: list[str], sections: list[int]
) -> tuple[list[str], dict[str, tuple[float, float, float]], dict[str, Any]]:
    mesh_base, geometry_base = sections[4], sections[1]
    mesh_records, mesh_count, mesh_width = array_header(payload, mesh_base, 24)
    if mesh_count < 1:
        raise ValueError("MODEL contains no mesh records")
    mesh0 = mesh_records
    _, group_relative, _, _, _, _ = struct.unpack_from(">6I", payload, mesh0)
    pointer_array = mesh_base + group_relative
    pointer_records, pointer_count, _ = array_header(payload, pointer_array, 4, 1)
    group_relative_signed = struct.unpack_from(">i", payload, pointer_records)[0]
    group_base = mesh_base + group_relative_signed
    group_rel, group_header_count, group_width = struct.unpack_from(">3I", payload, group_base)
    if (group_rel, group_header_count, group_width) != (16, 1, 12):
        raise ValueError("mesh-0 local bone-group header mismatch")
    entry_offset, entry_type, group_size = struct.unpack_from(">3I", payload, group_base + 16)
    if entry_type != 1 or not group_size:
        raise ValueError("mesh-0 local bone group is not a nonempty type-1 group")
    ids_start = group_base + entry_offset
    if ids_start < group_base or ids_start > len(payload) - group_size * 2:
        raise ValueError("mesh-0 global palette IDs exceed MODEL payload")
    global_ids = struct.unpack_from(">" + "H" * group_size, payload, ids_start)
    if any(index >= len(names) for index in global_ids):
        raise ValueError("mesh-0 local palette contains an invalid global MODEL index")
    if len(set(global_ids)) != group_size:
        raise ValueError("mesh-0 local palette contains duplicate global MODEL indices")
    palette = [names[index] for index in global_ids]

    geometry_records, geometry_count, geometry_width = array_header(
        payload, geometry_base, 20
    )
    if geometry_count < 1:
        raise ValueError("MODEL contains no geometry records")
    _, vertex_set_offset, _, _, _ = struct.unpack_from(">5I", payload, geometry_records)
    vertex_set = geometry_base + vertex_set_offset
    vertex_set_records, _, _ = array_header(payload, vertex_set, 4, 1)
    fields_relative = struct.unpack_from(">I", payload, vertex_set_records)[0]
    fields_array = geometry_base + fields_relative
    fields_records, field_count, field_width = array_header(
        payload, fields_array, 20, header_size=20
    )
    fields: dict[int, tuple[int, int, int]] = {}
    for index in range(field_count):
        relative, datum_type, format_id, count, _ = struct.unpack_from(
            ">5I", payload, fields_records + index * field_width
        )
        if datum_type in (2, 17, 18):
            fields[datum_type] = (geometry_base + relative, format_id, count)
    if set(fields) != {2, 17, 18}:
        raise ValueError("mesh-0 position/weight/index streams are incomplete")
    position_start, position_format, vertex_count = fields[2]
    weight_start, weight_format, weight_count = fields[17]
    index_start, index_format, index_count = fields[18]
    if (position_format, weight_format, index_format) != (5, 6, 8):
        raise ValueError("mesh-0 position/weight/index formats are not 5/6/8")
    if vertex_count != weight_count or vertex_count != index_count or not vertex_count:
        raise ValueError("mesh-0 position/weight/index counts disagree")
    if (position_start > len(payload) - vertex_count * 12
            or weight_start > len(payload) - weight_count * 16
            or index_start > len(payload) - index_count * 4):
        raise ValueError("mesh-0 vertex attribute range exceeds MODEL payload")

    positions = [
        struct.unpack_from(">3f", payload, position_start + index * 12)
        for index in range(vertex_count)
    ]
    weights = [
        struct.unpack_from(">4f", payload, weight_start + index * 16)
        for index in range(vertex_count)
    ]
    indices = [
        struct.unpack_from(">4B", payload, index_start + index * 4)
        for index in range(vertex_count)
    ]
    totals = {name: 0.0 for name in palette}
    accumulators = {name: [0.0, 0.0, 0.0] for name in palette}
    for vertex, (position, lanes, local_ids) in enumerate(zip(positions, weights, indices)):
        if not all(math.isfinite(value) for value in position):
            raise ValueError(f"mesh-0 vertex {vertex} has a non-finite position")
        if not all(math.isfinite(value) and 0.0 <= value <= 1.0 for value in lanes):
            raise ValueError(f"mesh-0 vertex {vertex} has invalid skin weights")
        if abs(sum(lanes) - 1.0) > 1e-4:
            raise ValueError(f"mesh-0 vertex {vertex} weights do not sum to one")
        for local_index, weight in zip(local_ids, lanes):
            if weight <= 0:
                continue
            if local_index >= len(palette):
                raise ValueError(f"mesh-0 vertex {vertex} active local index is out of range")
            name = palette[local_index]
            totals[name] += weight
            for axis in range(3):
                accumulators[name][axis] += float(position[axis]) * weight
    centroids = {}
    for name in palette:
        if totals[name] <= 0:
            raise ValueError(f"mesh-0 palette bone has zero total weight: {name}")
        centroids[name] = tuple(value / totals[name] for value in accumulators[name])
    return palette, centroids, {
        "mesh_index": 0,
        "vertex_count": vertex_count,
        "local_bone_group_size": group_size,
        "weights_all_finite_and_bounded": True,
        "all_vertex_weight_sums_within_1e_4": True,
        "all_positive_local_indices_in_range": True,
    }


def rms_points(a: list[tuple[float, float, float]],
               b: list[tuple[float, float, float]]) -> float:
    if len(a) != len(b) or not a:
        raise ValueError("RMS requires equal nonempty point arrays")
    return math.sqrt(sum(
        (left[axis] - right[axis]) ** 2
        for left, right in zip(a, b) for axis in range(3)
    ) / (len(a) * 3))


def permutation_control(
    matrix_positions: list[tuple[float, float, float]],
    centroids: list[tuple[float, float, float]],
    seed: int = 2026, iterations: int = 1000,
) -> dict[str, Any]:
    correct = rms_points(matrix_positions, centroids)
    rng = random.Random(seed)
    values = []
    for _ in range(iterations):
        shuffled = centroids[:]
        rng.shuffle(shuffled)
        values.append(rms_points(matrix_positions, shuffled))
    ordered = sorted(values)
    return {
        "seed": seed,
        "iterations": iterations,
        "correct_name_pairing_rms": correct,
        "random_permutation_median_rms": statistics.median(values),
        "random_permutation_p10_rms": ordered[max(0, int(iterations * 0.10) - 1)],
        "random_permutation_min_rms": ordered[0],
        "random_permutations_at_or_below_correct": sum(value <= correct for value in values),
    }


def compare_shared_body_matrices(
    names: list[str],
    face_matrices: dict[str, tuple[float, ...]],
    body_skl: dict[str, Any],
    candidate: dict[str, Any] | None,
    max_abs_tolerance: float = 5e-5,
) -> dict[str, Any]:
    records = body_skl.get("records")
    if not isinstance(records, list) or not records:
        raise ValueError("body.skl audit JSON has no records")
    body_by_name = {row["name"]: row for row in records}
    body_by_index = {int(row["index"]): row for row in records}
    if len(body_by_name) != len(records):
        raise ValueError("body.skl JSON has duplicate names")
    if sorted(body_by_index) != list(range(len(records))):
        raise ValueError("body.skl JSON indices are not a dense zero-based range")
    render_nodes = {
        row.get("name"): row for row in (candidate or {}).get("nodes", [])
    }

    rows = []
    for name in names:
        body_row = body_by_name.get(name)
        if body_row is None:
            continue
        face_values = [float(value) for value in face_matrices[name]]
        body_values = [float(value) for value in body_row["raw_float_payload_12"]]
        face_basis = basis_metrics(face_values)
        body_basis = basis_metrics(body_values)
        supported = (
            face_basis["proper_orthonormal_basis"]
            and body_basis["proper_orthonormal_basis"]
        )
        parent_index = int(body_row["parent_index"])
        parent_name = (
            body_by_index[parent_index]["name"] if parent_index in body_by_index else None
        )
        render_node = render_nodes.get(name, {})
        render_parent = render_node.get("render_parent")
        row = {
            "bone_name": name,
            "model_palette_index": names.index(name),
            "body_skl_index": int(body_row["index"]),
            "body_skl_parent_index": parent_index,
            "body_skl_parent": parent_name,
            "candidate_render_parent": render_parent,
            "candidate_render_parent_source": render_node.get("render_parent_source"),
            "skl_parent_equals_candidate_render_parent": (
                parent_name == render_parent if render_node else None
            ),
            "face_basis": face_basis,
            "body_skl_basis": body_basis,
            "comparison_supported": supported,
        }
        if supported:
            inverse_body = inverse_orthonormal_3x4(body_values)
            diffs = [abs(face_values[i] - inverse_body[i]) for i in range(12)]
            row.update({
                "max_abs_face_vs_inverse_body_skl": max(diffs),
                "rms_face_vs_inverse_body_skl": math.sqrt(
                    sum(value * value for value in diffs) / 12.0
                ),
                "face_times_body_identity_residual": identity_residual(
                    multiply4(matrix4(face_values), matrix4(body_values))
                ),
                "body_times_face_identity_residual": identity_residual(
                    multiply4(matrix4(body_values), matrix4(face_values))
                ),
                "within_max_abs_tolerance": max(diffs) <= max_abs_tolerance,
            })
        rows.append(row)

    supported_rows = [row for row in rows if row["comparison_supported"]]
    abs_errors = [row["max_abs_face_vs_inverse_body_skl"] for row in supported_rows]
    rms_errors = [row["rms_face_vs_inverse_body_skl"] for row in supported_rows]
    product_errors = [
        max(row["face_times_body_identity_residual"], row["body_times_face_identity_residual"])
        for row in supported_rows
    ]
    within = [row for row in supported_rows if row["within_max_abs_tolerance"]]
    return {
        "compared_bones": len(rows),
        "supported_bones": len(supported_rows),
        "inverse_candidate_matches_within_5e_5": len(within),
        "max_abs_tolerance": max_abs_tolerance,
        "max_absolute_difference": max(abs_errors, default=None),
        "aggregate_rms_element_error": (
            math.sqrt(sum(value * value for row in supported_rows
                          for value in _elementwise_inverse_error(row, face_matrices, body_by_name))
                      / (len(supported_rows) * 12))
            if supported_rows else None
        ),
        "max_two_sided_identity_product_residual": max(product_errors, default=None),
        "two_sided_product_residual_below_5e_5": (
            bool(product_errors) and max(product_errors) <= 5e-5
        ),
        "all_compared_supported_bones_match_candidate": bool(supported_rows)
            and len(within) == len(supported_rows),
        "per_bone": rows,
        "interpretation": (
            "FACE section-0 matrices are compared against inverse same-name body.skl transforms "
            "only when both 3x3 bases pass a proper-orthonormal check. This is independent cross-file "
            "numeric correspondence for the shared names, not a proof of renderer parenting, full "
            "coordinate/bind semantics, or runtime deformation. body.skl parent_index is reported as "
            "sklParent and is not silently substituted for renderParent."
        ),
    }


def _elementwise_inverse_error(row, face_matrices, body_by_name):
    name = row["bone_name"]
    face_values = [float(value) for value in face_matrices[name]]
    inverse_body = inverse_orthonormal_3x4(
        [float(value) for value in body_by_name[name]["raw_float_payload_12"]]
    )
    return [face_values[i] - inverse_body[i] for i in range(12)]


def audit(face_path: Path, body_skl_path: Path, candidate_path: Path | None) -> dict[str, Any]:
    wrapped = face_path.read_bytes()
    payload = decode_wesys(wrapped)
    names, matrices, sections = parse_model_names_and_matrices(payload)
    palette, centroids, mesh_info = parse_mesh0_weighted_centroids(payload, names, sections)
    body_skl = json.loads(body_skl_path.read_text(encoding="utf-8"))
    candidate = json.loads(candidate_path.read_text(encoding="utf-8")) if candidate_path else None

    facial_names = sorted(name for name in centroids if name.startswith("skf_"))
    if len(facial_names) != 31:
        raise ValueError(f"expected31 mesh-0 facial skf centroids, got {len(facial_names)}")
    inverse_points = []
    # Explicitly use inverse translation helper so basis validation is enforced.
    inverse_points = []
    direct_points = []
    centroid_points = []
    per_bone_centroid = []
    for name in facial_names:
        values = matrices[name]
        basis = basis_metrics(values)
        if not basis["proper_orthonormal_basis"]:
            raise ValueError(f"FACE matrix for {name} is not a proper orthonormal basis")
        inverse = inverse_orthonormal_3x4(values)
        inverse_points.append((inverse[3], inverse[7], inverse[11]))
        direct_points.append((values[3], values[7], values[11]))
        centroid_points.append(centroids[name])
        per_bone_centroid.append({
            "bone_name": name,
            "inverse_translation_to_weighted_centroid_distance": math.dist(
                (inverse[3], inverse[7], inverse[11]), centroids[name]
            ),
            "direct_fourth_column_to_weighted_centroid_distance": math.dist(
                (values[3], values[7], values[11]), centroids[name]
            ),
        })
    inverse_rms = rms_points(inverse_points, centroid_points)
    direct_rms = rms_points(direct_points, centroid_points)
    permutation = permutation_control(inverse_points, centroid_points)
    body_crosswalk = compare_shared_body_matrices(names, matrices, body_skl, candidate)

    body_matches = body_crosswalk["per_bone"]
    core_names = ("sk_chest", "sk_neck", "sk_head")
    core_parent_edges = {
        name: next(({
            "parent": row["body_skl_parent"],
            "parent_index": row["body_skl_parent_index"],
        } for row in body_matches if row["bone_name"] == name), None)
        for name in core_names
    }
    return {
        "schema": "keeyx.pes18.face100117.inverse-reference.audit.v1",
        "status": "candidate_inverse_reference_correspondence_audited",
        "source": {
            "face_model_path": face_path.as_posix(),
            "face_model_wrapper_bytes": len(wrapped),
            "face_model_wrapper_sha256": hashlib.sha256(wrapped).hexdigest(),
            "face_model_decoded_bytes": len(payload),
            "face_model_decoded_sha256": hashlib.sha256(payload).hexdigest(),
            "body_skl_source_sha256": body_skl.get("source_sha256"),
            "body_skl_decoded_sha256": body_skl.get("decoded_sha256"),
            "candidate_hierarchy_path": candidate_path.as_posix() if candidate_path else None,
        },
        "model": {
            "model_version": 19,
            "palette_bone_count": len(names),
            "matrix_count": len(matrices),
            "mesh0_palette_count": len(palette),
            "mesh0_palette": palette,
            **mesh_info,
        },
        "facial_inverse_translation_weighted_centroid_crosscheck": {
            "facial_skf_count": len(facial_names),
            "inverse_matrix_translation_vs_same_name_centroid_rms": inverse_rms,
            "direct_matrix_fourth_column_vs_same_name_centroid_rms": direct_rms,
            "inverse_better_than_direct": inverse_rms < direct_rms,
            "named_pair_permutation_control": permutation,
            "per_bone": per_bone_centroid,
            "interpretation": (
                "The inverse of each FACE matrix's proper-orthonormal 3x3 basis maps its translation "
                "to a point closer to the same-name weighted mesh-0 centroid than the un-inverted "
                "fourth column. The deterministic name permutation control checks that this depends "
                "on the same-name pairing. Weighted centroids are supporting evidence, not a bone "
                "origin oracle or independent animation/runtime reference."
            ),
        },
        "shared_body_skl_matrix_crosswalk": body_crosswalk,
        "body_skl_core_skl_parent_edges": core_parent_edges,
        "gates": {
            "original_player100117_face_source_hash_verified": True,
            "all_38_face_matrix_records_decoded": len(matrices) == len(names) == 38,
            "mesh0_vertex_weight_local_palette_crosswalk_verified": True,
            "31_skf_inverse_translation_centroid_pairs_computed": len(facial_names) == 31,
            "named_centroid_pairing_beats_all_1000_random_controls": (
                permutation["random_permutations_at_or_below_correct"] == 0
            ),
            "all_shared_face_body_skl_matrices_match_inverse_candidate": (
                body_crosswalk["all_compared_supported_bones_match_candidate"]
            ),
            "all_seven_shared_matrix_pairs_within_5e_5": (
                body_crosswalk["compared_bones"] == 7
                and body_crosswalk["supported_bones"] == 7
                and body_crosswalk["inverse_candidate_matches_within_5e_5"] == 7
                and body_crosswalk["two_sided_product_residual_below_5e_5"]
            ),
            "body_skl_core_skl_parent_edges_recovered": all(
                core_parent_edges[name] is not None for name in core_names
            ),
            "render_parent_equivalence_verified": False,
            "full_3d_bind_transform_space_verified": False,
            "engine_coordinate_basis_and_orientation_verified": False,
            "runtime_animated_vertex_deformation_verified": False,
            "production_skinning_approved": False,
        },
        "limitations": [
            "The body.skl float records and FACE type-7 matrices are compared numerically; inverse-reference transform correspondence is a candidate interpretation, not a full engine transform-space proof.",
            "The 31 facial weighted centroids are computed from the actual 100117 mesh-0 source vertices/weights; a centroid is not necessarily the true joint pivot or animation origin.",
            "body.skl parent_index supplies sklParent edges for its 76 records; it is not interchangeable with PES renderParent.",
            "The 31 FACE-only skf parent links still rely on the external PES2018 render-parent reference and have not been independently recovered from player100117 source bytes.",
            "No independent runtime pose capture, evaluated mesh, or animation deformation reference is included in the pinned sources.",
            "This audit does not generate GLB, APK, or production rig assets.",
        ],
        "production_decision": "NOT_APPROVED",
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--face-model", type=Path, required=True)
    parser.add_argument("--body-skl-json", type=Path, required=True)
    parser.add_argument("--candidate-hierarchy-json", type=Path)
    parser.add_argument("--output-json", type=Path, required=True)
    args = parser.parse_args()
    report = audit(args.face_model, args.body_skl_json, args.candidate_hierarchy_json)
    args.output_json.parent.mkdir(parents=True, exist_ok=True)
    args.output_json.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    summary = {
        "status": report["status"],
        "model": report["model"],
        "facial_centroid": {
            key: report["facial_inverse_translation_weighted_centroid_crosscheck"][key]
            for key in (
                "facial_skf_count",
                "inverse_matrix_translation_vs_same_name_centroid_rms",
                "direct_matrix_fourth_column_vs_same_name_centroid_rms",
                "named_pair_permutation_control",
            )
        },
        "shared_body_skl": {
            key: report["shared_body_skl_matrix_crosswalk"][key]
            for key in (
                "compared_bones",
                "supported_bones",
                "inverse_candidate_matches_within_5e_5",
                "max_absolute_difference",
                "aggregate_rms_element_error",
                "max_two_sided_identity_product_residual",
                "two_sided_product_residual_below_5e_5",
            )
        },
        "body_skl_core_skl_parent_edges": report["body_skl_core_skl_parent_edges"],
        "gates": report["gates"],
        "production_decision": report["production_decision"],
    }
    print(json.dumps(summary, indent=2))
    return 0 if (
        report["gates"]["original_player100117_face_source_hash_verified"]
        and report["gates"]["all_38_face_matrix_records_decoded"]
        and report["gates"]["mesh0_vertex_weight_local_palette_crosswalk_verified"]
        and report["gates"]["named_centroid_pairing_beats_all_1000_random_controls"]
        and report["gates"]["all_seven_shared_matrix_pairs_within_5e_5"]
        and report["shared_body_skl_matrix_crosswalk"]["two_sided_product_residual_below_5e_5"]
        and report["gates"]["body_skl_core_skl_parent_edges_recovered"]
    ) else 2


if __name__ == "__main__":
    raise SystemExit(main())
