#!/usr/bin/env python3
"""Evidence-only boots-vs-BODY bind-matrix crosswalk for PES18 player 100117.

This tool compares the pinned k2011 boots MODEL against the matching generic
playersuit MODEL and body.skl. It does not export a skinned mesh or infer a
renderer bind convention. A shared object-space transform is reported only if
the same matrix relation holds numerically for all eight boot palette joints.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
from pathlib import Path
from typing import Any

try:
    from .pes2018_model_structarray_probe import inspect as inspect_model
    from .pes2018_wesys_skl_parser import parse as parse_skeleton
except ImportError:
    from pes2018_model_structarray_probe import inspect as inspect_model
    from pes2018_wesys_skl_parser import parse as parse_skeleton


EXPECTED_BOOT_BYTES = 86_688
EXPECTED_BOOT_SHA256 = "5684f99271ec86e25464790e1de8f016ea7b04e23b729a666bf027761e059278"
EXPECTED_BODY_SHA256 = "91c663058de8a7b1dd9816fdd3ae3944c6265684aa857bcd3098e8ff8110d39c"
EXPECTED_SKL_DECODED_SHA256 = "e9ed0332585e3f150ef7c3282bdb899d1227a89173de6888854374f7ab5cd81a"
DEFAULT_TOLERANCE = 5e-5


class CrosswalkError(ValueError):
    pass


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def matrix4_from_3x4(values: list[float]) -> list[list[float]]:
    if len(values) != 12 or not all(math.isfinite(float(v)) for v in values):
        raise CrosswalkError("matrix must contain twelve finite float values")
    return [
        [float(v) for v in values[0:4]],
        [float(v) for v in values[4:8]],
        [float(v) for v in values[8:12]],
        [0.0, 0.0, 0.0, 1.0],
    ]


def matrix_multiply(a: list[list[float]], b: list[list[float]]) -> list[list[float]]:
    return [[sum(a[r][k] * b[k][c] for k in range(4)) for c in range(4)] for r in range(4)]


def matrix_inverse(matrix: list[list[float]]) -> list[list[float]]:
    work = [
        list(map(float, row))
        + [1.0 if r == c else 0.0 for c in range(4)]
        for r, row in enumerate(matrix)
    ]
    for col in range(4):
        pivot = max(range(col, 4), key=lambda row: abs(work[row][col]))
        if abs(work[pivot][col]) < 1e-12:
            raise CrosswalkError("singular matrix in bind crosswalk")
        work[col], work[pivot] = work[pivot], work[col]
        scale = work[col][col]
        work[col] = [value / scale for value in work[col]]
        for row in range(4):
            if row == col:
                continue
            factor = work[row][col]
            work[row] = [work[row][i] - factor * work[col][i] for i in range(8)]
    return [row[4:] for row in work]


def max_matrix_difference(a: list[list[float]], b: list[list[float]]) -> float:
    return max(abs(a[r][c] - b[r][c]) for r in range(4) for c in range(4))


def matrix_rms_difference(a: list[list[float]], b: list[list[float]]) -> float:
    values = [(a[r][c] - b[r][c]) ** 2 for r in range(4) for c in range(4)]
    return math.sqrt(sum(values) / len(values))


def matrix_relation_rows(
    boot_matrices: dict[str, list[list[float]]],
    body_matrices: dict[str, list[list[float]]],
    tolerance: float = DEFAULT_TOLERANCE,
) -> dict[str, Any]:
    names = sorted(boot_matrices)
    if not names or set(names) - set(body_matrices):
        raise CrosswalkError("boot palette is empty or contains joints absent from playersuit MODEL")
    left_rows = []
    right_rows = []
    bone_rows = []
    for name in names:
        boot = boot_matrices[name]
        body = body_matrices[name]
        inverse_body = matrix_inverse(body)
        left = matrix_multiply(boot, inverse_body)
        right = matrix_multiply(inverse_body, boot)
        left_rows.append(left)
        right_rows.append(right)
        bone_rows.append({
            "bone": name,
            "boot_vs_body_max_abs_difference": max_matrix_difference(boot, body),
            "boot_vs_body_rms_difference": matrix_rms_difference(boot, body),
            "boot_times_inverse_body": left,
            "inverse_body_times_boot": right,
        })

    left_anchor = left_rows[0]
    right_anchor = right_rows[0]
    left_deviations = [max_matrix_difference(left_anchor, value) for value in left_rows[1:]]
    right_deviations = [max_matrix_difference(right_anchor, value) for value in right_rows[1:]]
    left_max = max(left_deviations, default=0.0)
    right_max = max(right_deviations, default=0.0)
    return {
        "compared_bone_count": len(names),
        "bones": bone_rows,
        "boot_times_inverse_body": {
            "max_cross_bone_matrix_deviation": left_max,
            "consistent_with_one_shared_transform": left_max <= tolerance,
            "reference_transform": left_anchor,
        },
        "inverse_body_times_boot": {
            "max_cross_bone_matrix_deviation": right_max,
            "consistent_with_one_shared_transform": right_max <= tolerance,
            "reference_transform": right_anchor,
        },
    }


def model_matrix_map(path: Path, expected_sha256: str | None = None) -> tuple[dict[str, list[list[float]]], dict[str, Any]]:
    digest = sha256_file(path)
    if expected_sha256 and digest != expected_sha256:
        raise CrosswalkError(f"{path}: source SHA-256 mismatch: {digest}")
    model = inspect_model(path, include_buffers=True)
    if not model.get("validated") or model.get("model_version") != 19:
        raise CrosswalkError(f"{path}: MODEL v19 structural validation failed")
    rows = model.get("bone_matrices_in_file_order", [])
    matrices: dict[str, list[list[float]]] = {}
    for row in rows:
        name = row.get("bone_name")
        values = row.get("values")
        if not isinstance(name, str) or not name or name in matrices:
            raise CrosswalkError(f"{path}: empty or duplicate matrix bone name")
        matrices[name] = matrix4_from_3x4(values)
    if not matrices:
        raise CrosswalkError(f"{path}: no named section-0 matrices found")
    return matrices, {
        "path": str(path),
        "bytes": path.stat().st_size,
        "sha256": digest,
        "bone_count": len(model.get("bone_names", [])),
        "matrix_count": len(matrices),
        "geometry_count": model.get("geometry_count"),
        "mesh_count": model.get("mesh_count"),
        "vertex_count": model.get("vertex_count"),
        "triangle_count": model.get("triangle_count"),
    }


def _ancestor_indices(skeleton: dict[str, Any], parent_index: int) -> list[int]:
    indices: list[int] = []
    while parent_index >= 0:
        indices.append(parent_index)
        parent_index = int(skeleton["records"][parent_index]["parent_index"])
    return indices


def audit_crosswalk(
    body_model_path: Path,
    boots_model_path: Path,
    body_skl_path: Path,
    tolerance: float = DEFAULT_TOLERANCE,
) -> dict[str, Any]:
    if tolerance <= 0 or not math.isfinite(tolerance):
        raise CrosswalkError("tolerance must be a positive finite number")
    body_matrices, body_info = model_matrix_map(body_model_path, EXPECTED_BODY_SHA256)
    boots_matrices, boots_info = model_matrix_map(boots_model_path, EXPECTED_BOOT_SHA256)
    skeleton = parse_skeleton(body_skl_path)
    if skeleton.get("decoded_sha256") != EXPECTED_SKL_DECODED_SHA256:
        raise CrosswalkError("body.skl decoded SHA-256 does not match pinned source")
    skeleton_by_name = {row["name"]: row for row in skeleton.get("records", [])}

    missing_from_body_model = sorted(set(boots_matrices) - set(body_matrices))
    missing_from_body_skl = sorted(set(boots_matrices) - set(skeleton_by_name))
    if missing_from_body_skl:
        raise CrosswalkError(f"boot joints absent from body.skl: {missing_from_body_skl}")

    shared_body_model_names = sorted(set(boots_matrices) & set(body_matrices))
    if not shared_body_model_names:
        raise CrosswalkError("no boot joints overlap the playersuit BODY model palette")
    boots_shared = {name: boots_matrices[name] for name in shared_body_model_names}
    body_shared = {name: body_matrices[name] for name in shared_body_model_names}
    body_model_relation = matrix_relation_rows(boots_shared, body_shared, tolerance)

    # The full SKL has all eight boot joints even where the generic playersuit
    # MODEL palette omits one. Its raw 3x4 payload is the global-bind candidate;
    # invert it to obtain the corresponding inverse-reference matrix map.
    body_skl_inverse_bind: dict[str, list[list[float]]] = {}
    for name in boots_matrices:
        raw_skl_matrix = matrix4_from_3x4(skeleton_by_name[name]["raw_float_payload_12"])
        body_skl_inverse_bind[name] = matrix_inverse(raw_skl_matrix)
    body_skl_relation = matrix_relation_rows(boots_matrices, body_skl_inverse_bind, tolerance)

    parent_crosswalk = []
    ancestor_names: set[str] = set()
    for name in sorted(boots_matrices):
        record = skeleton_by_name[name]
        ancestors = _ancestor_indices(skeleton, int(record["parent_index"]))
        ancestor_names.update(
            skeleton["records"][parent_index]["name"]
            for parent_index in ancestors
            if skeleton["records"][parent_index]["name"] not in boots_matrices
        )
        parent_crosswalk.append({
            "bone": name,
            "body_skl_index": record["index"],
            "body_skl_parent_index": record["parent_index"],
            "body_skl_parent": (
                skeleton["records"][record["parent_index"]]["name"]
                if record["parent_index"] >= 0 else None
            ),
            "body_model_palette_present": name in body_matrices,
        })

    body_skl_right_consistent = body_skl_relation["inverse_body_times_boot"]["consistent_with_one_shared_transform"]
    body_skl_left_consistent = body_skl_relation["boot_times_inverse_body"]["consistent_with_one_shared_transform"]
    body_model_right_consistent = body_model_relation["inverse_body_times_boot"]["consistent_with_one_shared_transform"]
    body_model_left_consistent = body_model_relation["boot_times_inverse_body"]["consistent_with_one_shared_transform"]
    return {
        "format": "keeyx-pes18-player100117-boots-body-bind-crosswalk-v2",
        "status": "SOURCE_MATRIX_CROSSWALK_ONLY",
        "sources": {
            "body_model": body_info,
            "boots_model": boots_info,
            "body_skl": {
                "path": str(body_skl_path),
                "decoded_sha256": skeleton["decoded_sha256"],
                "bone_count": skeleton["header"]["bone_count"],
                "root_count": skeleton["validation"]["root_count"],
                "parent_chains_acyclic": skeleton["validation"]["parent_chains_acyclic"],
            },
        },
        "summary": {
            "boot_palette_bones": len(boots_matrices),
            "boot_joints_shared_with_body_model": len(shared_body_model_names),
            "boot_joints_missing_from_body_model_palette": missing_from_body_model,
            "all_boot_bones_present_in_body_skl": True,
            "boot_palette_parent_ancestors_missing": sorted(ancestor_names),
            "body_model_shared_transform_relation_found": body_model_left_consistent or body_model_right_consistent,
            "body_skl_inverse_bind_shared_transform_relation_found": body_skl_left_consistent or body_skl_right_consistent,
            "body_skl_inverse_body_times_boot_consistent": body_skl_right_consistent,
            "body_skl_boot_times_inverse_body_consistent": body_skl_left_consistent,
            "body_model_inverse_body_times_boot_consistent": body_model_right_consistent,
            "body_model_boot_times_inverse_body_consistent": body_model_left_consistent,
            "safe_to_export_skinned_boots": False,
        },
        "body_skl_parent_crosswalk": parent_crosswalk,
        "matrix_relations": {
            "shared_body_model_palette": body_model_relation,
            "all_boot_joints_vs_inverse_body_skl": body_skl_relation,
        },
        "gates": {
            "boot_source_matrix_semantics_verified": False,
            "boot_to_body_inverse_bind_mesh_transform_candidate": body_skl_right_consistent,
            "skinned_boots_rest_pose_cpu_verified": False,
            "renderer_parenting_verified": False,
            "gani_deformation_verified": False,
            "production_player_assignment_approved": False,
        },
        "limitations": [
            "The generic playersuit BODY MODEL palette does not contain every boot joint; the full body.skl record table is used for the eight-joint comparison.",
            "A constant inverse(body inverse-bind) * boot inverse-bind relation is only a mesh-node transform candidate; it does not prove game renderer semantics.",
            "No transform is applied to the boots mesh, no SKL ancestors are synthesized, and no skinned GLB is exported by this audit.",
            "The BODY/BOOTS section-0 matrix values are compared numerically as 3x4 affine candidates; game runtime matrix interpretation remains unproven.",
            "The BOOTS geometry and weights remain unchanged in the pinned MODEL source.",
        ],
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--body-model", required=True, type=Path)
    parser.add_argument("--boots-model", required=True, type=Path)
    parser.add_argument("--body-skl", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--tolerance", type=float, default=DEFAULT_TOLERANCE)
    args = parser.parse_args()
    result = audit_crosswalk(args.body_model, args.boots_model, args.body_skl, args.tolerance)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({
        "status": result["status"],
        "summary": result["summary"],
        "matrix_relations": {
            label: {
                "compared_bone_count": relation["compared_bone_count"],
                "boot_times_inverse_body": {
                    "max_cross_bone_matrix_deviation": relation["boot_times_inverse_body"]["max_cross_bone_matrix_deviation"],
                    "consistent": relation["boot_times_inverse_body"]["consistent_with_one_shared_transform"],
                },
                "inverse_body_times_boot": {
                    "max_cross_bone_matrix_deviation": relation["inverse_body_times_boot"]["max_cross_bone_matrix_deviation"],
                    "consistent": relation["inverse_body_times_boot"]["consistent_with_one_shared_transform"],
                },
            }
            for label, relation in result["matrix_relations"].items()
        },
        "gates": result["gates"],
        "output": str(args.output),
    }, indent=2))


if __name__ == "__main__":
    main()
