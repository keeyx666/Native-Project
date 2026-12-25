#!/usr/bin/env python3
"""Audit PES18 FACE/HAIR MODEL v19 structures against the PES18 body.skl table.

This is a hierarchy correspondence report only. It deliberately does not assert
render-parent equivalence, animated deformation, or production GLB readiness.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import tempfile
import zlib
from pathlib import Path
from typing import Any

try:
    from .cpk_model_asset_census import compare_inverse_skl_payloads
    from .pes2018_model_structarray_probe import inspect as inspect_model
    from .pes2018_wesys_skl_parser import parse as parse_skeleton
except ImportError:
    from cpk_model_asset_census import compare_inverse_skl_payloads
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
    matrix_crosswalk = compare_inverse_skl_payloads(matrices, records) if matrices else {
        "compared_bone_count": 0, "skipped_bone_count": 0,
        "tolerance_match_counts": {}, "max_absolute_difference": None,
        "per_bone": [], "hypothesis": "No MODEL matrix rows were available."
    }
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
        "model_vs_inverse_body_skl_matrix_crosswalk": matrix_crosswalk,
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
            "production_asset_approved": False,
        },
        "limits": (
            "MODEL v19 geometry/skin data and body.skl hierarchy records are compared by exact bone names. "
            "The inverse-matrix crosswalk compares MODEL matrices with inverse numeric body.skl payloads only. "
            "This does not establish PES renderer parent semantics, helper-bone behavior, transform spaces, "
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
