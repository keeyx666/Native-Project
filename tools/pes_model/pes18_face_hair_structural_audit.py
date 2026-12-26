#!/usr/bin/env python3
"""Audit PES18 FACE/HAIR MODEL v19 structures against the PES18 body.skl table.

This is a hierarchy correspondence report only. It deliberately does not assert
render-parent equivalence, animated deformation, or production GLB readiness.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import tempfile
import zlib
from pathlib import Path
from typing import Any

try:
    from .cpk_model_asset_census import compare_bone_payloads
    from .pes2018_model_structarray_probe import inspect as inspect_model
    from .pes2018_wesys_skl_parser import parse as parse_skeleton
except ImportError:
    from cpk_model_asset_census import compare_bone_payloads
    from pes2018_model_structarray_probe import inspect as inspect_model
    from pes2018_wesys_skl_parser import parse as parse_skeleton

MAX_DECODED_BYTES = 64 * 1024 * 1024


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def decode_wesys(raw: bytes, label: str) -> bytes:
    if len(raw) < 16 or raw[3:8] != b"WESYS":
        raise ValueError(f"{label}: expected a WESYS wrapper at bytes 3..7")
    compressed_size = int.from_bytes(raw[8:12], "big")
    decoded_size = int.from_bytes(raw[12:16], "big")
    if compressed_size != len(raw) - 16:
        raise ValueError(f"{label}: WESYS compressed-size mismatch")
    if decoded_size <= 0 or decoded_size > MAX_DECODED_BYTES:
        raise ValueError(f"{label}: decoded size outside accepted bounds: {decoded_size}")
    decoder = zlib.decompressobj()
    try:
        decoded = decoder.decompress(raw[16:], decoded_size + 1)
    except zlib.error as exc:
        raise ValueError(f"{label}: invalid WESYS zlib stream: {exc}") from exc
    # Never call an unbounded flush on an untrusted compressed stream.
    if decoder.unconsumed_tail or len(decoded) > decoded_size:
        raise ValueError(f"{label}: WESYS output exceeds declared size")
    if not decoder.eof or decoder.unused_data:
        raise ValueError(f"{label}: WESYS zlib stream is incomplete or has trailing bytes")
    if len(decoded) != decoded_size:
        raise ValueError(f"{label}: WESYS decoded-size mismatch")
    return decoded

def _basis_metrics_3x4(values: list[float], tolerance: float = 1e-4) -> dict[str, float | bool]:
    if len(values) != 12 or not all(math.isfinite(float(value)) for value in values):
        raise ValueError("expected twelve finite 3x4 matrix values")
    rows = [values[0:3], values[4:7], values[8:11]]
    lengths = [math.sqrt(sum(float(v) * float(v) for v in row)) for row in rows]
    dots = [
        sum(float(rows[a][k]) * float(rows[b][k]) for k in range(3))
        for a, b in ((0, 1), (0, 2), (1, 2))
    ]
    a, b, c = rows
    determinant = (
        a[0] * (b[1] * c[2] - b[2] * c[1])
        - a[1] * (b[0] * c[2] - b[2] * c[0])
        + a[2] * (b[0] * c[1] - b[1] * c[0])
    )
    max_length_error = max(abs(float(value) - 1.0) for value in lengths)
    max_dot_error = max(abs(float(value)) for value in dots)
    return {
        "max_row_norm_deviation": max_length_error,
        "max_abs_row_dot": max_dot_error,
        "determinant": float(determinant),
        "proper_orthonormal_basis": (
            max_length_error <= tolerance and max_dot_error <= tolerance
            and abs(float(determinant) - 1.0) <= tolerance
        ),
    }


def _inverse_orthonormal_3x4(values: list[float]) -> list[float]:
    metrics = _basis_metrics_3x4(values)
    if not metrics["proper_orthonormal_basis"]:
        raise ValueError("body.skl 3x3 basis is not proper orthonormal within 1e-4")
    rows = [values[0:3], values[4:7], values[8:11]]
    translation = (values[3], values[7], values[11])
    inverse_rows = []
    for row in range(3):
        basis = [float(rows[column][row]) for column in range(3)]
        offset = -sum(basis[column] * float(translation[column]) for column in range(3))
        inverse_rows.extend([*basis, offset])
    return inverse_rows


def _matrix4_from_3x4(values: list[float]) -> list[list[float]]:
    if len(values) != 12:
        raise ValueError("expected twelve 3x4 values")
    return [
        [float(v) for v in values[0:4]],
        [float(v) for v in values[4:8]],
        [float(v) for v in values[8:12]],
        [0.0, 0.0, 0.0, 1.0],
    ]


def _multiply4(a: list[list[float]], b: list[list[float]]) -> list[list[float]]:
    return [[sum(a[i][k] * b[k][j] for k in range(4)) for j in range(4)]
            for i in range(4)]


def _identity_residual4(matrix: list[list[float]]) -> float:
    return max(
        abs(matrix[i][j] - (1.0 if i == j else 0.0))
        for i in range(4) for j in range(4)
    )


def compare_model_to_inverse_body_skl(
    model_matrices: list[dict[str, Any]],
    skeleton_records: list[dict[str, Any]],
    *,
    max_abs_tolerance: float = 5e-5,
) -> dict[str, Any]:
    """Compare FACE matrices with the mathematical inverse of same-name body.skl transforms."""
    skeleton_by_name = {record.get("name"): record for record in skeleton_records}
    skeleton_by_index = {int(record.get("index", -1)): record for record in skeleton_records}
    rows = []
    for matrix in model_matrices:
        name = matrix.get("bone_name")
        record = skeleton_by_name.get(name)
        values = matrix.get("values")
        reference = record.get("raw_float_payload_12") if record else None
        if (not isinstance(values, list) or not isinstance(reference, list)
                or len(values) != 12 or len(reference) != 12):
            continue
        face_values = [float(value) for value in values]
        body_values = [float(value) for value in reference]
        face_basis = _basis_metrics_3x4(face_values)
        body_basis = _basis_metrics_3x4(body_values)
        if (not face_basis["proper_orthonormal_basis"]
                or not body_basis["proper_orthonormal_basis"]):
            rows.append({
                "bone_name": name,
                "comparison_supported": False,
                "reason": "FACE or body.skl basis is not proper orthonormal",
                "face_basis": face_basis,
                "body_skl_basis": body_basis,
            })
            continue
        inverse_body = _inverse_orthonormal_3x4(body_values)
        differences = [abs(face_values[i] - inverse_body[i]) for i in range(12)]
        max_difference = max(differences)
        rms_difference = math.sqrt(sum(value * value for value in differences) / 12.0)
        face_matrix = _matrix4_from_3x4(face_values)
        body_matrix = _matrix4_from_3x4(body_values)
        face_then_body = _identity_residual4(_multiply4(face_matrix, body_matrix))
        body_then_face = _identity_residual4(_multiply4(body_matrix, face_matrix))
        parent_index = int(record.get("parent_index", -1))
        parent = (
            skeleton_by_index[parent_index].get("name")
            if parent_index in skeleton_by_index else None
        )
        rows.append({
            "bone_name": name,
            "comparison_supported": True,
            "body_skl_parent": parent,
            "body_skl_parent_index": parent_index,
            "face_basis": face_basis,
            "body_skl_basis": body_basis,
            "max_absolute_difference_face_vs_inverse_body_skl": max_difference,
            "rms_element_difference_face_vs_inverse_body_skl": rms_difference,
            "face_times_body_identity_residual": face_then_body,
            "body_times_face_identity_residual": body_then_face,
            "within_max_abs_tolerance": max_difference <= max_abs_tolerance,
        })
    supported = [row for row in rows if row.get("comparison_supported")]
    differences = [
        row["max_absolute_difference_face_vs_inverse_body_skl"] for row in supported
    ]
    product_errors = [
        max(row["face_times_body_identity_residual"], row["body_times_face_identity_residual"])
        for row in supported
    ]
    matched_count = len(supported)
    passed_count = sum(row["within_max_abs_tolerance"] for row in supported)
    element_errors = []
    for row in supported:
        matrix = next(item for item in model_matrices if item.get("bone_name") == row["bone_name"])
        face_values = [float(value) for value in matrix["values"]]
        inverse_body = _inverse_orthonormal_3x4(
            [float(value) for value in skeleton_by_name[row["bone_name"]]["raw_float_payload_12"]]
        )
        element_errors.extend(face_values[i] - inverse_body[i] for i in range(12))
    aggregate_rms = (
        math.sqrt(sum(value * value for value in element_errors) / len(element_errors))
        if element_errors else None
    )
    return {
        "compared_bone_count": matched_count,
        "unsupported_bone_count": len(rows) - matched_count,
        "inverse_candidate_match_count": passed_count,
        "max_absolute_tolerance": max_abs_tolerance,
        "max_absolute_difference": max(differences, default=None),
        "aggregate_element_rms_error": aggregate_rms,
        "max_two_sided_identity_product_residual": max(product_errors, default=None),
        "all_compared_bones_within_tolerance": bool(matched_count) and passed_count == matched_count,
        "per_bone": rows,
        "interpretation": (
            "Same-name FACE type-7 matrices are numerically compared with the mathematical inverse "
            "of the body.skl 3x4 payload after verifying a proper orthonormal body basis. Both "
            "multiplication orders are reported. This supports an inverse-reference-transform "
            "correspondence candidate; it does not by itself establish renderer parenting, runtime "
            "matrix evaluation, coordinate handedness, or production inverse-bind semantics."
        ),
    }


def active_weight_names(model: dict[str, Any]) -> set[str]:
    result: set[str] = set()
    for geometry in model.get("geometries", []):
        for histogram in geometry.get("active_bone_index_histograms", []):
            counts = histogram.get("active_local_to_global_bone_counts", {})
            for key in counts:
                parts = str(key).split(":", 2)
                if len(parts) == 3 and parts[2]:
                    result.add(parts[2])
    return result


def analyze_hierarchy(model: dict[str, Any], skeleton: dict[str, Any]) -> dict[str, Any]:
    model_names = list(model.get("bone_names", []))
    if not model_names or any(not isinstance(name, str) or not name for name in model_names):
        raise ValueError("MODEL palette must contain non-empty bone names")
    if len(set(model_names)) != len(model_names):
        raise ValueError("MODEL palette contains duplicate bone names")
    if model.get("bone_matrix_count") != len(model_names):
        raise ValueError("MODEL palette/matrix counts do not match")

    records = skeleton.get("records", [])
    if not isinstance(records, list) or not records:
        raise ValueError("body.skl contains no hierarchy records")
    indices = [int(row["index"]) for row in records]
    if sorted(indices) != list(range(len(records))):
        raise ValueError("body.skl indices must cover a contiguous zero-based range")
    names = [str(row["name"]) for row in records]
    if any(not name for name in names) or len(set(names)) != len(names):
        raise ValueError("body.skl names must be non-empty and unique")
    by_name = {str(row["name"]): row for row in records}
    by_index = {int(row["index"]): row for row in records}

    # Validate every parent edge and every chain, not only the palette subset.
    for row in records:
        index = int(row["index"])
        parent_index = int(row["parent_index"])
        if parent_index < -1 or parent_index >= len(records) or parent_index == index:
            raise ValueError(f"body.skl bone {index} has invalid parent index {parent_index}")
    for start in range(len(records)):
        seen = set()
        current = start
        while current >= 0:
            if current in seen:
                raise ValueError(f"body.skl parent cycle detected from bone index {start}")
            seen.add(current)
            current = int(by_index[current]["parent_index"])

    model_palette = set(model_names)
    matched = sorted(model_palette & set(by_name))
    missing = sorted(model_palette - set(by_name))
    active = sorted(active_weight_names(model))
    active_outside_palette = sorted(set(active) - model_palette)
    if active_outside_palette:
        raise ValueError(
            "active skin-weight names are absent from the MODEL palette: "
            + ", ".join(active_outside_palette)
        )
    active_missing = sorted(set(active) - set(by_name))

    parent_edges = []
    for name in matched:
        row = by_name[name]
        parent_index = int(row["parent_index"])
        parent_name = by_index[parent_index]["name"] if parent_index >= 0 else None
        parent_edges.append({
            "bone": name,
            "body_skl_parent": parent_name,
            "body_skl_parent_index": parent_index,
        })

    missing_ancestor_rows = []
    for name in matched:
        chain = []
        current = by_name[name]
        while int(current["parent_index"]) >= 0:
            ancestor = by_index[int(current["parent_index"])]["name"]
            if ancestor not in model_palette:
                chain.append(ancestor)
            current = by_index[int(current["parent_index"])]
        if chain:
            missing_ancestor_rows.append({
                "bone": name,
                "missing_palette_ancestors": chain,
            })

    matrices = model.get("bone_matrices_in_file_order", [])
    if len(matrices) != len(model_names):
        raise ValueError("MODEL bone-matrix rows do not match palette order/count")
    raw_matrix_crosswalk = compare_bone_payloads(matrices, records) if matrices else {
        "compared_bone_count": 0, "skipped_bone_count": 0,
        "tolerance_match_counts": {}, "max_absolute_difference": None,
        "per_bone": [], "hypothesis": "No MODEL matrix rows were available."
    }
    inverse_matrix_crosswalk = compare_model_to_inverse_body_skl(matrices, records)
    geometries = [{
        "geometry_index": index,
        "vertex_count": row.get("vertex_count"),
        "triangle_count": row.get("triangle_count"),
        "skinning_present": row.get("skinning_present"),
        "skinning_descriptor_status": row.get("skinning_descriptor_status", "unknown"),
        "weight_sum_min": row.get("weight_sum_min"),
        "weight_sum_max": row.get("weight_sum_max"),
        "active_weight_bones": sorted({
            str(key).split(":", 2)[2]
            for hist in row.get("active_bone_index_histograms", [])
            for key in hist.get("active_local_to_global_bone_counts", {})
            if len(str(key).split(":", 2)) == 3
        }),
    } for index, row in enumerate(model.get("geometries", []))]
    unresolved_skinning_geometries = [
        {"geometry_index": index, "descriptor_status": row.get("skinning_descriptor_status")}
        for index, row in enumerate(model.get("geometries", []))
        if row.get("skinning_descriptor_status") not in ("complete", "not_present")
    ]
    meshes = [{
        "mesh_index": index,
        "geometry_index": row.get("geometry_index"),
        "bone_group_size": row.get("bone_group_size"),
        "bone_group_names": row.get("bone_group_names", []),
        "material_pointer_nonzero": row.get("material_pointer_nonzero"),
    } for index, row in enumerate(model.get("meshes", []))]
    ancestor_complete = not missing_ancestor_rows
    return {
        "structural_model_validated": bool(model.get("validated")),
        "body_skeleton_hierarchy_validated": True,
        "model_version": model.get("model_version"),
        "bone_name_count": len(model_names),
        "model_palette_bones_in_file_order": [
            {"model_palette_index": index, "name": name}
            for index, name in enumerate(model_names)
        ],
        "bone_matrix_count": model.get("bone_matrix_count"),
        "geometry_count": model.get("geometry_count"),
        "mesh_count": model.get("mesh_count"),
        "geometries": geometries,
        "unresolved_skinning_geometries": unresolved_skinning_geometries,
        "all_skinning_descriptors_resolved": not unresolved_skinning_geometries,
        "meshes": meshes,
        "body_skl_bone_count": len(records),
        "model_palette_bones_matching_body_skl": len(matched),
        "model_palette_bones_missing_from_body_skl": missing,
        "active_weight_bones": active,
        "active_weight_bones_missing_from_body_skl": active_missing,
        "all_active_weight_bones_present_in_body_skl": not active_missing,
        "all_model_palette_bones_present_in_body_skl": not missing,
        "model_palette_parent_chain_ancestors_missing": missing_ancestor_rows,
        "all_model_palette_parent_ancestors_present": ancestor_complete,
        "body_skl_parent_edges_for_model_palette": parent_edges,
        "model_vs_body_skl_raw_matrix_crosswalk": raw_matrix_crosswalk,
        "model_vs_inverse_body_skl_matrix_crosswalk": inverse_matrix_crosswalk,
        "gates": {
            "exact_model_to_body_skl_name_correspondence": not missing,
            "active_weight_to_body_skl_correspondence": not active_missing,
            "all_skinning_descriptors_resolved": not unresolved_skinning_geometries,
            "complete_parent_ancestor_palette": ancestor_complete,
            "render_parent_equivalence_verified": False,
            "helper_bone_semantics_verified": False,
            "animation_tracks_mapped": False,
            "animated_deformation_verified": False,
            "glb_inverse_bind_generation_approved": False,
            "inverse_body_skl_reference_transform_correspondence_candidate_verified": (
                inverse_matrix_crosswalk["all_compared_bones_within_tolerance"]
            ),
            "production_asset_approved": False,
        },
        "limits": (
            "MODEL v19 geometry/skin data and body.skl hierarchy records are compared by exact bone names. "
            "Both direct raw-to-raw values and FACE-to-inverse-body.skl values are reported separately. "
            "The inverse comparison requires a proper orthonormal body basis and records two-sided product residuals. "
            "This numeric correspondence does not establish PES renderer parent semantics, helper-bone behavior, transform spaces, "
            "animation-track mapping, animated deformation, or production GLB compatibility."
        ),
    }

def audit_model(label: str, source_path: Path, skeleton: dict[str, Any]) -> dict[str, Any]:
    raw = source_path.read_bytes()
    decoded = decode_wesys(raw, source_path.name)
    with tempfile.TemporaryDirectory(prefix="pes18-model-audit-") as directory:
        plain_path = Path(directory) / (source_path.name + ".decoded")
        plain_path.write_bytes(decoded)
        model = inspect_model(plain_path, allow_incomplete_skinning=True)
    result = analyze_hierarchy(model, skeleton)
    return {
        "asset_role": label,
        "source_path": str(source_path),
        "source_wrapper_bytes": len(raw),
        "source_wrapper_sha256": sha256(raw),
        "decoded_model_bytes": len(decoded),
        "decoded_model_sha256": sha256(decoded),
        **result,
    }


def build_report(player_id: str, face_model: Path, hair_model: Path, body_skl: Path, hair_lod_model: Path | None = None) -> dict[str, Any]:
    skeleton = parse_skeleton(body_skl)
    face = audit_model("face_head_candidate", face_model, skeleton)
    hair = audit_model("hair_high_candidate", hair_model, skeleton)
    hair_lod = audit_model("hair_lod_candidate", hair_lod_model, skeleton) if hair_lod_model else None
    return {
        "format": "keeyx-pes18-face-hair-body-skl-correspondence-v1",
        "status": "structural_and_name_correspondence_audit_completed",
        "player_id": player_id,
        "identity_scope": "Player ID is the face CPK directory / PlayerAppearance crosswalk candidate; this report does not independently validate a visible face-to-human identity.",
        "body_skeleton": {
            "source_path": str(body_skl),
            "source_sha256": skeleton["source_sha256"],
            "decoded_sha256": skeleton["decoded_sha256"],
            "bone_count": skeleton["header"]["bone_count"],
            "root_count": skeleton["validation"]["root_count"],
            "parent_chains_acyclic": skeleton["validation"]["parent_chains_acyclic"],
        },
        "face": face,
        "hair": hair,
        "hair_lod": hair_lod,
        "combined_gates": {
            "face_model_structurally_validated": face["structural_model_validated"],
            "hair_model_structurally_validated": hair["structural_model_validated"],
            "all_face_active_weights_map_to_body_skl": face["all_active_weight_bones_present_in_body_skl"],
            "all_hair_active_weights_map_to_body_skl": hair["all_active_weight_bones_present_in_body_skl"],
            "hair_lod_model_structurally_validated": hair_lod["structural_model_validated"] if hair_lod else False,
            "all_hair_lod_active_weights_map_to_body_skl": hair_lod["all_active_weight_bones_present_in_body_skl"] if hair_lod else False,
            "face_and_hair_use_same_body_skl_source": True,
            "render_parent_equivalence_verified": False,
            "head_mesh_separately_identified": False,
            "hair_low_detail_lod_paired": False,
            "hair_lod_source_audited": hair_lod is not None,
            "boots_paired": False,
            "animation_tracks_mapped": False,
            "production_glb_approved": False,
        },
        "decision": (
            "FACE/HAIR candidates are structurally audited against the PES18 body.skl name and parent table. "
            "Do not assemble as production until the missing ancestor, renderer-parent, head/LOD/boots and "
            "original animation/deformation gates are resolved."
        ),
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--player-id", required=True)
    parser.add_argument("--face-model", required=True, type=Path)
    parser.add_argument("--hair-model", required=True, type=Path)
    parser.add_argument("--body-skl", required=True, type=Path)
    parser.add_argument("--hair-lod-model", type=Path, default=None)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    result = build_report(args.player_id, args.face_model, args.hair_model, args.body_skl, args.hair_lod_model)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({
        "player_id": result["player_id"],
        "body_skl_bones": result["body_skeleton"]["bone_count"],
        "face_bones": result["face"]["bone_name_count"],
        "face_meshes": result["face"]["mesh_count"],
        "face_active_bones_match": result["face"]["all_active_weight_bones_present_in_body_skl"],
        "hair_bones": result["hair"]["bone_name_count"],
        "hair_meshes": result["hair"]["mesh_count"],
        "hair_lod_meshes": result["hair_lod"]["mesh_count"] if result["hair_lod"] else None,
        "hair_active_bones_match": result["hair"]["all_active_weight_bones_present_in_body_skl"],
        "render_parent_verified": False,
        "production_glb_approved": False,
        "output": str(args.output),
    }, indent=2))


if __name__ == "__main__":
    main()
