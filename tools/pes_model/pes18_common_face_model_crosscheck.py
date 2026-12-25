#!/usr/bin/env python3
"""Cross-check pinned PES2018 common FACE MODEL matrices against player100117 and BODY SKL.

Common models are format-family references only. Their hierarchy is never imported as
player100117 renderParent evidence.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import struct
from pathlib import Path
from typing import Any

from dt_cpk_face_v19_mesh_geometry_audit import decode_wesys
from pes18_face_100117_inverse_reference_audit import (
    basis_metrics,
    inverse_orthonormal_3x4,
    parse_model_names_and_matrices,
)

PINNED_FACE_WRAPPER_SHA256 = "c33bfb9ba6da6796343df14ae53f6cc4b177b7ec06bcea1b10ddd37f322afa29"
PINNED_BODY_SKL_WRAPPER_SHA256 = "114e3d397e5c381047888627c0ec1fa643059c2f172753c37ae09215933b3e6e"
PINNED_BODY_SKL_DECODED_SHA256 = "e9ed0332585e3f150ef7c3282bdb899d1227a89173de6888854374f7ab5cd81a"
PINNED_COMMON_CPK_SHA256 = "4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b"
PINNED_COMMON_CPK_SIZE = 267567962
MAX_COMMON_MODEL_BYTES = 2 * 1024 * 1024
COMMON_MODEL_PATHS = (
    "common/character1/model/character/face/common/faceHi.model",
    "common/character1/model/character/face/common/headHi.model",
    "common/character1/model/character/face/common/neckHi.model",
    "common/character1/model/character/face/common/eye.model",
    "common/character1/model/character/face/common/eye_new.model",
    "common/character1/model/character/face/common/mouth.model",
)
HELPER_TARGETS = {
    "sk_belly", "sk_shoulder_l", "sk_shoulder_r",
    "skf_eye_l", "skf_eye_r", "skf_head",
    "skf_lip_volume", "skf_doublechin", "NMdriverB",
}


class CommonFaceAuditError(ValueError):
    pass


def decode_model_blob(raw: bytes) -> bytes:
    if raw[:5] == b"MODEL":
        if len(raw) > MAX_COMMON_MODEL_BYTES:
            raise CommonFaceAuditError("raw MODEL exceeds the 2 MiB decoded audit cap")
        return raw
    if len(raw) >= 16 and raw[3:8] == b"WESYS":
        declared = int.from_bytes(raw[12:16], "big")
        if declared <= 0 or declared > MAX_COMMON_MODEL_BYTES:
            raise CommonFaceAuditError("WESYS declared output exceeds the 2 MiB decoded audit cap")
        return decode_wesys(raw)
    raise CommonFaceAuditError("common model is neither raw MODEL nor bounded WESYS")


def matrix4(values: list[float] | tuple[float, ...]) -> list[list[float]]:
    return [
        [float(v) for v in values[0:4]],
        [float(v) for v in values[4:8]],
        [float(v) for v in values[8:12]],
        [0.0, 0.0, 0.0, 1.0],
    ]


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


def compare_matrix_values(a: list[float] | tuple[float, ...],
                          b: list[float] | tuple[float, ...]) -> dict[str, float]:
    if len(a) != 12 or len(b) != 12:
        raise CommonFaceAuditError("matrix comparison requires two 3x4 arrays")
    differences = [float(a[i]) - float(b[i]) for i in range(12)]
    return {
        "max_abs": max(abs(value) for value in differences),
        "rms": math.sqrt(sum(value * value for value in differences) / 12.0),
    }


def compare_external_candidate_reference_position(
    matrix_values: list[float] | tuple[float, ...],
    candidate_node: dict[str, Any],
) -> dict[str, Any] | None:
    reference = candidate_node.get("reference_position")
    if reference is None:
        return None
    if (not isinstance(reference, list) or len(reference) != 3
            or not all(type(value) in (int, float) and math.isfinite(value)
                       for value in reference)):
        return {
            "status": "invalid_external_candidate_reference_position",
            "source_status": candidate_node.get("transform_status"),
        }
    metrics = basis_metrics(matrix_values)
    if not metrics["proper_orthonormal_basis"]:
        return {
            "status": "unsupported_non_orthonormal_common_matrix",
            "matrix_basis": metrics,
            "external_candidate_reference_position": reference,
            "source_status": candidate_node.get("transform_status"),
        }
    inverse = inverse_orthonormal_3x4(matrix_values)
    inverse_translation = [inverse[3], inverse[7], inverse[11]]
    direct_translation = [
        float(matrix_values[3]), float(matrix_values[7]), float(matrix_values[11])
    ]
    inverse_distance = math.dist(inverse_translation, reference)
    direct_distance = math.dist(direct_translation, reference)
    return {
        "status": "candidate_reference_position_compared",
        "external_candidate_reference_position": [float(value) for value in reference],
        "source_status": candidate_node.get("transform_status"),
        "inverse_matrix_translation": inverse_translation,
        "raw_fourth_column_translation": direct_translation,
        "inverse_translation_distance": inverse_distance,
        "raw_fourth_column_distance": direct_distance,
        "inverse_translation_closer_than_raw_fourth_column": inverse_distance < direct_distance,
        "interpretation": (
            "The common model inverse translation is compared with a reference_position "
            "from the existing external candidate hierarchy. This is cross-reference "
            "corroboration only; the reference position is not sourced from player100117 "
            "runtime and does not establish a player-specific eye helper or render parent."
        ),
    }


def compare_common_model(
    model_path: Path,
    manifest_row: dict[str, Any],
    player_names: list[str],
    player_matrices: dict[str, tuple[float, ...]],
    body_records: dict[str, dict[str, Any]],
    candidate_nodes: dict[str, dict[str, Any]],
) -> dict[str, Any]:
    raw = model_path.read_bytes()
    if not raw or len(raw) > MAX_COMMON_MODEL_BYTES:
        raise CommonFaceAuditError("common model source exceeds the 2 MiB audit bound")
    raw_sha = hashlib.sha256(raw).hexdigest()
    if raw_sha != manifest_row.get("decoded_sha256"):
        raise CommonFaceAuditError("common model bytes do not match the extraction manifest")
    payload = decode_model_blob(raw)
    names, matrices, sections = parse_model_names_and_matrices(payload)
    if len(names) != len(matrices):
        raise CommonFaceAuditError("common model palette/matrix count mismatch")

    player_name_set = set(player_names)
    shared_player = sorted(player_name_set & set(names))
    shared_body = sorted(set(body_records) & set(names))
    common_bones = []
    for name in names:
        values = [float(value) for value in matrices[name]]
        basis = basis_metrics(values)
        candidate_node = candidate_nodes.get(name, {})
        external_reference_comparison = compare_external_candidate_reference_position(
            values, candidate_node
        )
        row: dict[str, Any] = {
            "bone_name": name,
            "common_palette_index": names.index(name),
            "basis": basis,
            "has_player100117_name_match": name in player_name_set,
            "has_body_skl_name_match": name in body_records,
            "external_candidate_render_parent_for_name": (
                candidate_node.get("render_parent")
            ),
        }
        if external_reference_comparison is not None:
            row["external_candidate_reference_position_crosscheck"] = external_reference_comparison
        if name in player_matrices:
            row["common_vs_player100117_raw_matrix"] = compare_matrix_values(
                values, player_matrices[name]
            )
        if name in body_records:
            body_values = body_records[name].get("raw_float_payload_12")
            if isinstance(body_values, list) and len(body_values) == 12:
                body_basis = basis_metrics(body_values)
                row["body_skl_basis"] = body_basis
                if basis["proper_orthonormal_basis"] and body_basis["proper_orthonormal_basis"]:
                    inverse_body = inverse_orthonormal_3x4(body_values)
                    row["common_vs_inverse_body_skl"] = compare_matrix_values(values, inverse_body)
                    row["common_times_body_identity_residual"] = identity_residual(
                        multiply4(matrix4(values), matrix4(body_values))
                    )
                    row["body_times_common_identity_residual"] = identity_residual(
                        multiply4(matrix4(body_values), matrix4(values))
                    )
                else:
                    row["body_inverse_comparison_status"] = "unsupported_non_orthonormal_basis"
        if name in HELPER_TARGETS:
            row["helper_target"] = True
        common_bones.append(row)

    helper_rows = [row for row in common_bones if row.get("helper_target")]
    external_eye_position_rows = [
        {
            "bone_name": row["bone_name"],
            **row["external_candidate_reference_position_crosscheck"],
        }
        for row in common_bones
        if row["bone_name"] in {"skf_eye_l", "skf_eye_r"}
        and "external_candidate_reference_position_crosscheck" in row
    ]
    shared_inverse_rows = [
        row for row in common_bones if "common_vs_inverse_body_skl" in row
    ]
    shared_inverse_matches = sum(
        row["common_vs_inverse_body_skl"]["max_abs"] <= 5e-5
        for row in shared_inverse_rows
    )
    return {
        "path": manifest_row["path"],
        "decoded_bytes": len(payload),
        "wrapper_or_model_bytes": len(raw),
        "decoded_sha256": hashlib.sha256(payload).hexdigest(),
        "model_magic": payload[:5].decode("ascii", errors="replace"),
        "model_version": int.from_bytes(payload[12:16], "big") if len(payload) >= 16 else None,
        "palette_count": len(names),
        "matrix_count": len(matrices),
        "player100117_shared_name_count": len(shared_player),
        "player100117_shared_names": shared_player,
        "body_skl_shared_name_count": len(shared_body),
        "body_skl_shared_names": shared_body,
        "helper_target_matrix_names": [row["bone_name"] for row in helper_rows],
        "common_to_inverse_body_pairs": len(shared_inverse_rows),
        "common_to_inverse_body_pairs_within_5e_5": shared_inverse_matches,
        "external_candidate_eye_reference_position_crosscheck": external_eye_position_rows,
        "per_bone": common_bones,
        "interpretation": (
            "Common model matrices are compared as separate format-family evidence. A same-name "
            "matrix or helper presence is not proof that the model is attached to player100117, "
            "and this report never changes or infers player100117 renderParent edges."
        ),
    }


def collect_external_eye_reference_comparisons(models: list[dict[str, Any]]) -> list[dict[str, Any]]:
    """Aggregate eye helper reference comparisons across common models without merging sources."""
    output = []
    for model in models:
        for bone in model.get("per_bone", []):
            comparison = bone.get("external_candidate_reference_position_crosscheck")
            if bone.get("bone_name") in {"skf_eye_l", "skf_eye_r"} and comparison is not None:
                output.append({
                    "model_path": model.get("path"),
                    "bone_name": bone["bone_name"],
                    **comparison,
                })
    return output


def audit(
    common_root: Path,
    extraction_manifest_path: Path,
    face_model_path: Path,
    body_skl_json_path: Path,
    candidate_path: Path | None = None,
) -> dict[str, Any]:
    manifest = json.loads(extraction_manifest_path.read_text(encoding="utf-8"))
    source = manifest.get("source_cpk", {})
    manifest_files = manifest.get("files")
    if (source.get("sha256") != PINNED_COMMON_CPK_SHA256
            or source.get("bytes") != PINNED_COMMON_CPK_SIZE
            or source.get("pinned") is not True
            or manifest.get("status") != "all_allowlisted_common_face_models_extracted"
            or not isinstance(manifest_files, list)
            or len(manifest_files) != len(COMMON_MODEL_PATHS)
            or {row.get("path") for row in manifest_files} != set(COMMON_MODEL_PATHS)):
        raise CommonFaceAuditError("common model extraction manifest does not match pinned dt32 CPK allowlist")

    face_raw = face_model_path.read_bytes()
    if hashlib.sha256(face_raw).hexdigest() != PINNED_FACE_WRAPPER_SHA256:
        raise CommonFaceAuditError("player100117 FACE wrapper SHA-256 mismatch")
    face_payload = decode_wesys(face_raw)
    face_names, face_matrices, _ = parse_model_names_and_matrices(face_payload)

    body_doc = json.loads(body_skl_json_path.read_text(encoding="utf-8"))
    if (body_doc.get("source_sha256") != PINNED_BODY_SKL_WRAPPER_SHA256
            or body_doc.get("decoded_sha256") != PINNED_BODY_SKL_DECODED_SHA256
            or len(body_doc.get("records", [])) != 76):
        raise CommonFaceAuditError("BODY SKL JSON does not match pinned 76-record source")
    body_records = {row["name"]: row for row in body_doc["records"]}

    candidate_nodes = {}
    if candidate_path:
        candidate = json.loads(candidate_path.read_text(encoding="utf-8"))
        candidate_nodes = {node["name"]: node for node in candidate.get("nodes", [])}

    rows = []
    rejected = []
    for manifest_row in manifest_files:
        target = common_root / Path(manifest_row["path"]).name
        try:
            rows.append(compare_common_model(
                target, manifest_row, face_names, face_matrices,
                body_records, candidate_nodes
            ))
        except Exception as exc:
            rejected.append({
                "path": manifest_row.get("path"),
                "reason": f"{type(exc).__name__}: {exc}",
            })

    all_helper_names = sorted({
        name for row in rows for name in row["helper_target_matrix_names"]
    })
    aggregated_eye_position_rows = collect_external_eye_reference_comparisons(rows)
    all_common_names = sorted({
        item["bone_name"] for row in rows for item in row["per_bone"]
    })
    return {
        "schema": "keeyx.pes18.common-face-model-matrix-crosscheck.v1",
        "status": "common_face_models_structurally_crosschecked" if rows else "no_common_model_parsed",
        "source": {
            "common_cpk_sha256": source["sha256"],
            "player100117_face_wrapper_sha256": hashlib.sha256(face_raw).hexdigest(),
            "player100117_face_palette_count": len(face_names),
            "body_skl_wrapper_sha256": body_doc["source_sha256"],
            "body_skl_decoded_sha256": body_doc["decoded_sha256"],
            "body_skl_bone_count": len(body_records),
        },
        "common_model_count": len(manifest.get("files", [])),
        "parsed_common_model_count": len(rows),
        "rejected_common_model_count": len(rejected),
        "common_helper_target_names_found": all_helper_names,
        "common_model_bone_name_union": all_common_names,
        "external_candidate_eye_reference_position_comparisons": aggregated_eye_position_rows,
        "models": rows,
        "rejected": rejected,
        "gates": {
            "pinned_dt32_source_verified": True,
            "player100117_and_body_skl_hashes_verified": True,
            "at_least_one_common_model_parsed": bool(rows),
            "helper_matrix_candidates_found": bool(all_helper_names),
            "both_common_eye_helper_matrices_present": (
                {"skf_eye_l", "skf_eye_r"}.issubset(set(all_common_names))
            ),
            "both_external_candidate_eye_reference_positions_crosschecked": (
                {row["bone_name"] for row in aggregated_eye_position_rows}
                == {"skf_eye_l", "skf_eye_r"}
                and len(aggregated_eye_position_rows) >= 2
            ),
            "common_eye_inverse_translation_closer_than_direct_column": (
                len(aggregated_eye_position_rows) == 4
                and all(row.get("inverse_translation_closer_than_raw_fourth_column", False)
                        for row in aggregated_eye_position_rows)
            ),
            "common_model_render_parent_source_present": False,
            "player100117_render_parent_edges_verified_from_common_models": False,
            "player100117_bind_transform_space_verified": False,
            "runtime_animation_deformation_verified": False,
            "production_skinning_approved": False,
        },
        "limitations": [
            "The assets are common FACE models, not player100117-owned assets.",
            "Common asset palette/matrix evidence can corroborate transform conventions and locate helper-bone matrix candidates, but cannot establish player100117 renderer attachment or parent links.",
            "No renderParent or sklParent relation is inferred from a common mesh palette.",
            "The common eye inverse-translation comparison uses reference_position values from the external candidate hierarchy, not player100117 runtime. It is not proof that either common eye model is attached to player100117.",
        ],
        "production_decision": "NOT_APPROVED",
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--common-root", type=Path, required=True)
    parser.add_argument("--extraction-manifest", type=Path, required=True)
    parser.add_argument("--face-model", type=Path, required=True)
    parser.add_argument("--body-skl-json", type=Path, required=True)
    parser.add_argument("--candidate-hierarchy-json", type=Path)
    parser.add_argument("--output-json", type=Path, required=True)
    args = parser.parse_args()
    report = audit(
        args.common_root, args.extraction_manifest, args.face_model,
        args.body_skl_json, args.candidate_hierarchy_json
    )
    args.output_json.parent.mkdir(parents=True, exist_ok=True)
    args.output_json.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    summary = {
        "status": report["status"],
        "common_model_count": report["common_model_count"],
        "parsed_common_model_count": report["parsed_common_model_count"],
        "rejected_common_model_count": report["rejected_common_model_count"],
        "common_helper_target_names_found": report["common_helper_target_names_found"],
        "models": [{
            "path": row["path"],
            "palette_count": row["palette_count"],
            "player100117_shared_name_count": row["player100117_shared_name_count"],
            "body_skl_shared_name_count": row["body_skl_shared_name_count"],
            "helper_target_matrix_names": row["helper_target_matrix_names"],
        } for row in report["models"]],
        "rejected": report["rejected"],
        "gates": report["gates"],
        "production_decision": report["production_decision"],
    }
    print(json.dumps(summary, indent=2, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
