#!/usr/bin/env python3
"""Crosswalk dt36 face-model bone palettes against the exact PES18 body.skl."""
from __future__ import annotations

import argparse
import json
from collections import Counter
from pathlib import Path, PurePosixPath
from typing import Any

try:
    from .cpk_model_asset_census import compare_inverse_skl_payloads
except ImportError:
    from cpk_model_asset_census import compare_inverse_skl_payloads

FORMAT = "keeyx-pes18-dt36-face-body-skl-crosswalk-v1"
EXPECTED_DT36_SHA256 = "182b30bb61f809f7ba70878afb45dbde122b8b177bf4d92b4ccee172bceac347"


class FaceBodySklCrosswalkError(ValueError):
    """Invalid face structural census or body.skl evidence."""


def _parent_ancestors_missing_from_palette(
    bone_name: str,
    palette: set[str],
    by_name: dict[str, dict[str, Any]],
    by_index: dict[int, dict[str, Any]],
) -> list[str]:
    current = by_name[bone_name]
    seen: set[int] = set()
    missing: list[str] = []
    while int(current["parent_index"]) >= 0:
        parent_index = int(current["parent_index"])
        if parent_index in seen:
            raise FaceBodySklCrosswalkError(
                f"body.skl parent cycle while walking {bone_name}"
            )
        seen.add(parent_index)
        parent = by_index.get(parent_index)
        if parent is None:
            raise FaceBodySklCrosswalkError(
                f"body.skl parent index {parent_index} is missing for {bone_name}"
            )
        parent_name = str(parent["name"])
        if parent_name not in palette:
            missing.append(parent_name)
        current = parent
    return missing


def build_crosswalk(
    structural_census_path: Path,
    body_skl_audit_path: Path,
    output_path: Path,
) -> dict[str, Any]:
    if not structural_census_path.is_file() or not body_skl_audit_path.is_file():
        raise FileNotFoundError("structural census and body.skl audit JSON are required")

    census = json.loads(structural_census_path.read_text(encoding="utf-8"))
    skl = json.loads(body_skl_audit_path.read_text(encoding="utf-8"))
    source = census.get("source") or {}
    if source.get("sha256_verification") != "verified_by_workflow_source_pin":
        raise FaceBodySklCrosswalkError("dt36 source hash was not workflow-verified")
    if source.get("sha256") != EXPECTED_DT36_SHA256:
        raise FaceBodySklCrosswalkError("dt36 structural report is not from the pinned source")

    body_rows = skl.get("records")
    body_header = skl.get("header") or {}
    body_validation = skl.get("validation") or {}
    if not isinstance(body_rows, list) or not body_rows:
        raise FaceBodySklCrosswalkError("body.skl audit has no parsed bone records")
    if body_validation.get("record_count_matches_header") is not True:
        raise FaceBodySklCrosswalkError("body.skl record count did not pass parser validation")
    if body_validation.get("bone_names_unique") is not True:
        raise FaceBodySklCrosswalkError("body.skl bone names are not verified unique")
    if body_validation.get("parent_chains_acyclic") is not True:
        raise FaceBodySklCrosswalkError("body.skl parent graph is not verified acyclic")

    by_name = {str(row["name"]): row for row in body_rows}
    by_index = {int(row["index"]): row for row in body_rows}
    if len(by_name) != len(body_rows) or len(by_index) != len(body_rows):
        raise FaceBodySklCrosswalkError("body.skl bone name/index lookup is ambiguous")

    models = census.get("models")
    if not isinstance(models, list):
        raise FaceBodySklCrosswalkError("structural census has no model rows")

    model_results: list[dict[str, Any]] = []
    status_counts: Counter[str] = Counter()
    family_counts: dict[str, dict[str, Any]] = {}
    palette_frequency: Counter[str] = Counter()
    active_frequency: Counter[str] = Counter()
    group_frequency: Counter[str] = Counter()
    missing_palette_frequency: Counter[str] = Counter()
    missing_active_frequency: Counter[str] = Counter()
    missing_group_frequency: Counter[str] = Counter()
    missing_ancestor_frequency: Counter[str] = Counter()
    matrix_compared_bone_frequency: Counter[str] = Counter()
    matrix_tolerance_match_totals: Counter[str] = Counter()
    matrix_exact_match_total = 0
    matrix_comparison_model_count = 0
    matrix_maximum_difference = 0.0
    matrix_component_profiles: dict[str, dict[str, Any]] = {}

    for row in models:
        path = str(row.get("path", ""))
        family = PurePosixPath(path).name
        validation_status = str(row.get("status", "unknown"))
        result: dict[str, Any] = {
            "parent_cpk_path": row.get("parent_cpk_path"),
            "path": path,
            "model_family": family,
            "model_validation_status": validation_status,
        }
        structural = row.get("structural_summary")
        if not isinstance(structural, dict) or structural.get("validated") is not True:
            result.update({"status": "no_validated_model_palette"})
            model_results.append(result)
            status_counts[result["status"]] += 1
            continue

        palette = sorted({str(name) for name in structural.get("bone_names", [])})
        active = sorted({str(name) for name in structural.get("active_weight_bone_names", [])})
        group_names = sorted({
            str(name)
            for mesh in structural.get("meshes", [])
            for name in mesh.get("bone_group_names", [])
        })
        palette_set = set(palette)
        body_names = set(by_name)
        missing_palette = sorted(palette_set - body_names)
        missing_active = sorted(set(active) - body_names)
        missing_groups = sorted(set(group_names) - body_names)
        matched = sorted(palette_set & body_names)

        missing_ancestor_rows = []
        for name in matched:
            missing = _parent_ancestors_missing_from_palette(
                name, palette_set, by_name, by_index
            )
            if missing:
                missing_ancestor_rows.append({
                    "bone": name,
                    "missing_palette_ancestors": missing,
                })
                missing_ancestor_frequency.update(missing)

        matrix_records = structural.get("body_anchor_matrix_records", [])
        if not isinstance(matrix_records, list):
            raise FaceBodySklCrosswalkError(
                f"matrix anchor records are malformed for {row.get('path')}"
            )
        matrix_comparison = compare_inverse_skl_payloads(matrix_records, body_rows)
        matrix_compared_names = [
            str(item.get("bone_name")) for item in matrix_comparison.get("per_bone", [])
        ]
        if matrix_comparison.get("compared_bone_count", 0) > 0:
            matrix_comparison_model_count += 1
            matrix_exact_match_total += int(matrix_comparison.get("exact_numeric_match_count", 0))
            matrix_tolerance_match_totals.update(
                matrix_comparison.get("tolerance_match_counts", {})
            )
            for item in matrix_comparison.get("per_bone", []):
                bone_name = str(item.get("bone_name"))
                matrix_compared_bone_frequency[bone_name] += 1
                matrix_maximum_difference = max(
                    matrix_maximum_difference,
                    float(item.get("max_absolute_difference", 0.0)),
                )
                component_differences = item.get("component_signed_differences")
                if isinstance(component_differences, list) and len(component_differences) == 12:
                    profile = matrix_component_profiles.setdefault(bone_name, {
                        "comparison_count": 0,
                        "max_absolute_difference_by_component": [0.0] * 12,
                        "comparison_count_over_1e-5_by_component": [0] * 12,
                        "sample_signed_difference_by_component": None,
                    })
                    profile["comparison_count"] += 1
                    if profile["sample_signed_difference_by_component"] is None:
                        profile["sample_signed_difference_by_component"] = [
                            round(float(value), 12) for value in component_differences
                        ]
                    for component_index, value in enumerate(component_differences):
                        absolute = abs(float(value))
                        profile["max_absolute_difference_by_component"][component_index] = max(
                            profile["max_absolute_difference_by_component"][component_index],
                            absolute,
                        )
                        if absolute > 1e-5:
                            profile["comparison_count_over_1e-5_by_component"][component_index] += 1

        palette_frequency.update(palette)
        active_frequency.update(active)
        group_frequency.update(group_names)
        missing_palette_frequency.update(missing_palette)
        missing_active_frequency.update(missing_active)
        missing_group_frequency.update(missing_groups)

        palette_ok = not missing_palette
        active_ok = not missing_active
        groups_ok = not missing_groups
        ancestors_ok = not missing_ancestor_rows
        result.update({
            "status": "all_model_bone_names_present_in_body_skl" if palette_ok and active_ok and groups_ok else "missing_model_bone_names_in_body_skl",
            "model_version": structural.get("model_version"),
            "bone_name_count": len(palette),
            "active_weight_bone_count": len(active),
            "mesh_bone_group_name_count": len(group_names),
            "body_skl_bone_match_count": len(matched),
            "missing_palette_bones": missing_palette,
            "missing_active_weight_bones": missing_active,
            "missing_mesh_bone_group_names": missing_groups,
            "missing_palette_parent_ancestors": missing_ancestor_rows,
            "all_palette_bones_present_in_body_skl": palette_ok,
            "all_active_weight_bones_present_in_body_skl": active_ok,
            "all_mesh_bone_group_names_present_in_body_skl": groups_ok,
            "all_palette_parent_ancestors_in_model_palette": ancestors_ok,
            "body_anchor_matrix_names_in_model": matrix_compared_names,
            "body_anchor_matrix_comparison": matrix_comparison,
            "skinning_complete_geometry_count": structural.get("skin_complete_geometry_count"),
            "skinning_unresolved_geometry_count": structural.get("skin_unresolved_geometry_count"),
        })
        model_results.append(result)
        status_counts[result["status"]] += 1

        family = result["model_family"]
        family_row = family_counts.setdefault(family, {
            "model_count": 0,
            "model_validation_status_counts": Counter(),
            "crosswalk_status_counts": Counter(),
            "all_palette_bones_present_count": 0,
            "all_active_weight_bones_present_count": 0,
            "all_mesh_group_names_present_count": 0,
            "all_parent_ancestors_in_palette_count": 0,
        })
        family_row["model_count"] += 1
        family_row["model_validation_status_counts"][validation_status] += 1
        family_row["crosswalk_status_counts"][result["status"]] += 1
        family_row["all_palette_bones_present_count"] += int(palette_ok)
        family_row["all_active_weight_bones_present_count"] += int(active_ok)
        family_row["all_mesh_group_names_present_count"] += int(groups_ok)
        family_row["all_parent_ancestors_in_palette_count"] += int(ancestors_ok)

    serialised_family_counts = {}
    for family, row in sorted(family_counts.items()):
        serialised_family_counts[family] = {
            **{key: value for key, value in row.items()
               if key not in ("model_validation_status_counts", "crosswalk_status_counts")},
            "model_validation_status_counts": dict(row["model_validation_status_counts"]),
            "crosswalk_status_counts": dict(row["crosswalk_status_counts"]),
        }

    component_labels = [
        f"row_{index // 4 + 1}_col_{index % 4 + 1}" for index in range(12)
    ]
    matrix_component_profile_report = {
        bone_name: {
            "comparison_count": profile["comparison_count"],
            "component_layout": "row-major 3x4; component labels use one-based row/column numbers",
            "component_labels": component_labels,
            "max_absolute_difference_by_component": [
                round(value, 12)
                for value in profile["max_absolute_difference_by_component"]
            ],
            "comparison_count_over_1e-5_by_component": profile[
                "comparison_count_over_1e-5_by_component"
            ],
            "sample_signed_difference_by_component": profile[
                "sample_signed_difference_by_component"
            ],
        }
        for bone_name, profile in sorted(matrix_component_profiles.items())
    }

    complete = sum(status_counts.get("all_model_bone_names_present_in_body_skl", 0) for _ in [0])
    report = {
        "format": FORMAT,
        "source": {
            "dt36_file": source.get("file"),
            "dt36_size_bytes": source.get("size_bytes"),
            "dt36_sha256": source.get("sha256"),
            "dt36_sha256_verification": source.get("sha256_verification"),
            "model_candidate_count": source.get("model_candidate_count"),
            "body_skl_source_file": skl.get("source_file"),
            "body_skl_source_sha256": skl.get("source_sha256"),
            "body_skl_decoded_sha256": skl.get("decoded_sha256"),
        },
        "body_skl": {
            "bone_count": body_header.get("bone_count"),
            "root_count": body_validation.get("root_count"),
            "record_count_matches_header": body_validation.get("record_count_matches_header"),
            "bone_names_unique": body_validation.get("bone_names_unique"),
            "parent_chains_acyclic": body_validation.get("parent_chains_acyclic"),
        },
        "summary": {
            "model_candidate_count": len(models),
            "model_with_validated_structure_count": sum(
                row.get("status") != "no_validated_model_palette" for row in model_results
            ),
            "all_model_bone_names_present_in_body_skl_count": complete,
            "models_with_missing_body_skl_bone_names_count": status_counts.get(
                "missing_model_bone_names_in_body_skl", 0
            ),
            "no_validated_model_palette_count": status_counts.get(
                "no_validated_model_palette", 0
            ),
            "status_counts": dict(status_counts),
            "unique_model_palette_bone_names": len(palette_frequency),
            "unique_active_weight_bone_names": len(active_frequency),
            "unique_mesh_bone_group_names": len(group_frequency),
            "models_with_all_palette_parent_ancestors_in_palette_count": sum(
                1 for row in model_results
                if row.get("all_palette_parent_ancestors_in_model_palette") is True
            ),
            "palette_bones_missing_from_body_skl": dict(missing_palette_frequency),
            "active_weight_bones_missing_from_body_skl": dict(missing_active_frequency),
            "mesh_group_bones_missing_from_body_skl": dict(missing_group_frequency),
            "body_skl_ancestors_not_in_model_palette": dict(missing_ancestor_frequency),
            "models_with_body_anchor_matrix_comparisons": matrix_comparison_model_count,
            "body_anchor_matrix_comparison_bone_frequency": dict(matrix_compared_bone_frequency),
            "body_anchor_matrix_exact_numeric_match_count": matrix_exact_match_total,
            "body_anchor_matrix_tolerance_match_totals": dict(matrix_tolerance_match_totals),
            "body_anchor_matrix_max_absolute_difference": round(matrix_maximum_difference, 12),
            "body_anchor_matrix_component_profiles": matrix_component_profile_report,
            "body_anchor_matrix_hypothesis": (
                "MODEL 3x4 payload compared with inverse same-name body.skl 3x4 payload; "
                "numeric correspondence only, not transform-space/runtime/animation proof"
            ),
            "all_runtime_render_parent_semantics_verified": False,
            "all_model_transform_spaces_verified": False,
            "animation_tracks_mapped": False,
            "posed_deformation_validated": False,
            "production_asset_approved": False,
        },
        "model_family_summary": serialised_family_counts,
        "models": model_results,
    }
    output_path.parent.mkdir(parents=True, exist_ok=True)
    output_path.write_text(
        json.dumps(report, indent=2, ensure_ascii=False) + "\n",
        encoding="utf-8",
    )
    return report


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("structural_census", type=Path)
    parser.add_argument("body_skl_audit", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    report = build_crosswalk(args.structural_census, args.body_skl_audit, args.output)
    print(json.dumps({
        "source": report["source"],
        "body_skl": report["body_skl"],
        "summary": report["summary"],
        "output": str(args.output),
    }, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
