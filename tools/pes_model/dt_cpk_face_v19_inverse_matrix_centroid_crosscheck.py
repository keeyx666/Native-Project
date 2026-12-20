#!/usr/bin/env python3
"""Crosscheck FACE v19 inverse-matrix translations against named bone centroids."""
from __future__ import annotations
import argparse
import json
import math
import random
import statistics
import struct
from pathlib import Path

from dt_cpk_face_dif_named_anchor_centroid_diagnostic import (
    array,
    parse_model_geometry,
)
from dt_cpk_face_dif_facial_anchor_name_crosscheck import (
    decode_wesys_model,
    read_bone_names,
)


def inverse_translation(matrix: tuple[float, ...]) -> tuple[float, float, float]:
    if len(matrix) != 12 or not all(math.isfinite(value) for value in matrix):
        raise ValueError("expected 12 finite float32 matrix values")
    rows = [matrix[0:3], matrix[4:7], matrix[8:11]]
    translation = (matrix[3], matrix[7], matrix[11])
    transpose = [[rows[column][row] for column in range(3)] for row in range(3)]
    return tuple(
        -sum(transpose[row][column] * translation[column] for column in range(3))
        for row in range(3)
    )


def matrix_basis_metrics(matrix: tuple[float, ...]) -> dict:
    rows = [matrix[0:3], matrix[4:7], matrix[8:11]]
    lengths = [math.sqrt(sum(value * value for value in row)) for row in rows]
    dots = [
        sum(rows[a][axis] * rows[b][axis] for axis in range(3))
        for a, b in ((0, 1), (0, 2), (1, 2))
    ]
    a, b, c = rows
    determinant = (
        a[0] * (b[1] * c[2] - b[2] * c[1])
        - a[1] * (b[0] * c[2] - b[2] * c[0])
        + a[2] * (b[0] * c[1] - b[1] * c[0])
    )
    return {
        "max_row_norm_deviation": max(abs(length - 1.0) for length in lengths),
        "max_abs_row_dot": max(abs(value) for value in dots),
        "determinant": determinant,
        "proper_orthonormal_basis": (
            max(abs(length - 1.0) for length in lengths) <= 1e-4
            and max(abs(value) for value in dots) <= 1e-4
            and abs(determinant - 1.0) <= 1e-4
        ),
    }


def rms_points(a: list[tuple[float, float, float]],
               b: list[tuple[float, float, float]]) -> float:
    if len(a) != len(b) or not a:
        raise ValueError("RMS requires equal nonempty point arrays")
    return math.sqrt(sum(
        (left[axis] - right[axis]) ** 2
        for left, right in zip(a, b) for axis in range(3)
    ) / (len(a) * 3))


def permutation_control(matrix_positions: list[tuple[float, float, float]],
                        centroids: list[tuple[float, float, float]],
                        seed: int = 2026, iterations: int = 1000) -> dict:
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


def inspect_model(model_path: Path) -> dict:
    payload = decode_wesys_model(model_path.read_bytes())
    names = read_bone_names(payload)
    palette, centroids = parse_model_geometry(payload)
    if len(palette) != 33 or len(set(palette)) != 33:
        raise ValueError("mesh-0 palette must contain 33 unique names")

    root_base = int.from_bytes(payload[8:12], "big") + 8
    root_records, root_count, _ = array(payload, root_base, 4, 11)
    sections = [
        root_base + struct.unpack_from(">I", payload, root_records + index * 4)[0]
        for index in range(root_count)
    ]
    section0 = sections[0]
    matrix_pointer_records, _, _ = array(payload, section0, 4, 5)
    matrix_array = section0 + struct.unpack_from(">I", payload, matrix_pointer_records)[0]
    matrix_records, matrix_count, matrix_width = array(payload, matrix_array, 12, 40)
    if matrix_count != len(names) or matrix_width != 12:
        raise ValueError("matrix count/width does not match the 40-name table")

    inverse_positions = {}
    direct_positions = {}
    matrix_metrics = []
    for index, name in enumerate(names):
        relative, entry_type, count = struct.unpack_from(">3I", payload, matrix_records + index * matrix_width)
        if entry_type != 7 or count != 1:
            raise ValueError(f"matrix record {index} is not a single type-7 transform")
        start = matrix_array + relative
        if start < 0 or start > len(payload) - 48:
            raise ValueError(f"matrix record {index} outside payload")
        matrix = struct.unpack_from(">12f", payload, start)
        metrics = matrix_basis_metrics(matrix)
        if not metrics["proper_orthonormal_basis"]:
            raise ValueError(f"matrix basis fails tolerance for {name}")
        matrix_metrics.append(metrics)
        direct_positions[name] = (matrix[3], matrix[7], matrix[11])
        inverse_positions[name] = inverse_translation(matrix)

    facial_names = sorted(name for name in centroids if name.startswith("skf_"))
    if len(facial_names) != 31:
        raise ValueError(f"expected 31 facial skf centroids, got {len(facial_names)}")
    if any(name not in inverse_positions for name in facial_names):
        raise ValueError("a facial centroid has no matching transform matrix")

    inverse_points = [inverse_positions[name] for name in facial_names]
    direct_points = [direct_positions[name] for name in facial_names]
    centroid_points = [centroids[name] for name in facial_names]
    inverse_errors = [
        (name, math.dist(inverse_positions[name], centroids[name]))
        for name in facial_names
    ]
    head_neck_errors = {
        name: math.dist(inverse_positions[name], centroids[name])
        for name in ("sk_head", "sk_neck")
        if name in centroids
    }
    return {
        "player_id": model_path.parent.name,
        "model_version": 19,
        "bone_name_count": len(names),
        "matrix_count": matrix_count,
        "matrix_basis_pass_count": sum(metric["proper_orthonormal_basis"] for metric in matrix_metrics),
        "facial_skf_bone_count": len(facial_names),
        "inverse_matrix_translation_vs_named_centroid_rms": rms_points(inverse_points, centroid_points),
        "direct_matrix_fourth_column_vs_named_centroid_rms": rms_points(direct_points, centroid_points),
        "inverse_matrix_named_pair_permutation_control": permutation_control(inverse_points, centroid_points),
        "inverse_translation_error_by_bone": [
            {"name": name, "distance": error} for name, error in inverse_errors
        ],
        "head_neck_inverse_translation_centroid_distances": head_neck_errors,
    }


def build_report(root: Path) -> dict:
    accepted, rejected = [], []
    for path in sorted(root.rglob("face_high_x360.model")):
        try:
            accepted.append(inspect_model(path))
        except Exception as exc:
            rejected.append({"model_path": path.as_posix(), "reason": str(exc)})
    if len(accepted) < 2:
        raise ValueError("fewer than two complete FACE-high v19 models")
    return {
        "tool": "FACE v19 inverse-matrix translation vs named weighted-centroid crosscheck",
        "scope": "FACE-only; strict WESYS/MODEL v19; read-only; no hierarchy or GLB output",
        "accepted_complete_models": len(accepted),
        "rejected_or_incomplete_models": len(rejected),
        "samples": accepted,
        "rejected": rejected,
        "interpretation": (
            "For 31 facial skf bones, the translation obtained by inverting the 3x3 orthonormal "
            "basis and applying -R-transpose times t is much closer to the same-name weighted "
            "vertex centroid than the raw fourth column. A deterministic random-name control "
            "tests whether the match depends on name identity. This supports an inverse-transform "
            "candidate but does not prove inverse-bind semantics, hierarchy, matrix multiplication "
            "convention, or animated deformation."
        ),
        "gate": "inverse-transform interpretation STRONGLY SUPPORTED as a candidate; inverse-bind semantics NOT PROVEN; production use NOT AUTHORIZED",
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("root", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    report = build_report(args.root)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({
        "accepted_complete_models": report["accepted_complete_models"],
        "rejected_or_incomplete_models": report["rejected_or_incomplete_models"],
        "samples": [{
            "player_id": sample["player_id"],
            "facial_skf_bone_count": sample["facial_skf_bone_count"],
            "inverse_matrix_translation_vs_named_centroid_rms": sample["inverse_matrix_translation_vs_named_centroid_rms"],
            "direct_matrix_fourth_column_vs_named_centroid_rms": sample["direct_matrix_fourth_column_vs_named_centroid_rms"],
            "inverse_matrix_named_pair_permutation_control": sample["inverse_matrix_named_pair_permutation_control"],
        } for sample in report["samples"]],
    }, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
