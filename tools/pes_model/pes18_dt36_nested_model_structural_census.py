#!/usr/bin/env python3
"""Strictly decode and structurally validate MODEL files in dt36 nested face CPKs.

This is an evidence census only. It does not export GLB files, infer player
identity, assign assets, or approve production renderer use.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import tempfile
from collections import Counter
from pathlib import Path, PurePosixPath
from typing import Any

try:
    from .crilayla import CrilaylaError, extract_cpk_payload
    from .pes18_x360_database_extract import (
        DatabaseExtractError,
        cpk_entry_absolute_range,
        cri_cpk_file_crc32,
        decode_wesys_payload,
    )
    from .pes2018_model_structarray_probe import inspect as inspect_model
except ImportError:
    from crilayla import CrilaylaError, extract_cpk_payload
    from pes18_x360_database_extract import (
        DatabaseExtractError,
        cpk_entry_absolute_range,
        cri_cpk_file_crc32,
        decode_wesys_payload,
    )
    from pes2018_model_structarray_probe import inspect as inspect_model

FORMAT = "keeyx-pes18-dt36-nested-model-structural-census-v1"
BODY_ANCHOR_MATRIX_BONES = frozenset({
    "sk_chest",
    "sk_head",
    "sk_neck",
    "dsk_clavicle_l",
    "dsk_clavicle_r",
    "dsk_neckback",
    "dsk_scm",
})
EXPECTED_SOURCE_SHA256 = "182b30bb61f809f7ba70878afb45dbde122b8b177bf4d92b4ccee172bceac347"
DEFAULT_MAX_ENTRY_STORED_BYTES = 16 * 1024 * 1024
DEFAULT_MAX_ENTRY_DECODED_BYTES = 32 * 1024 * 1024
DEFAULT_MAX_TOTAL_STORED_BYTES = 768 * 1024 * 1024
DEFAULT_MAX_TOTAL_DECODED_BYTES = 1536 * 1024 * 1024


class NestedModelCensusError(ValueError):
    """Unsafe nested-model source, range, or budget metadata."""


def safe_relative_path(value: Any) -> PurePosixPath:
    text = str(value or "").replace("\\", "/")
    path = PurePosixPath(text)
    parts = text.split("/")
    if (
        not text
        or "\x00" in text
        or path.is_absolute()
        or (len(text) >= 2 and text[0].isalpha() and text[1] == ":")
        or any(part in ("", ".", "..") for part in parts)
    ):
        raise NestedModelCensusError(f"unsafe nested model path: {value!r}")
    return path


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def _candidate_key(parent_path: Any, model_path: Any) -> tuple[str, str]:
    return (
        safe_relative_path(parent_path).as_posix().casefold(),
        safe_relative_path(model_path).as_posix().casefold(),
    )


def _prefix_evidence_map(prefix_report: dict[str, Any]) -> dict[tuple[str, str], dict[str, Any]]:
    rows = prefix_report.get("models")
    if not isinstance(rows, list):
        raise NestedModelCensusError("prefix-probe report has no model rows")
    output: dict[tuple[str, str], dict[str, Any]] = {}
    for row in rows:
        key = _candidate_key(row.get("parent_cpk_path"), row.get("path"))
        if key in output:
            raise NestedModelCensusError(f"duplicate prefix-probe row for {key[0]}!/{key[1]}")
        output[key] = row
    return output


def _active_weight_bones(geometries: list[dict[str, Any]]) -> list[str]:
    names: set[str] = set()
    for geometry in geometries:
        for histogram in geometry.get("active_bone_index_histograms", []):
            counts = histogram.get("active_local_to_global_bone_counts", {})
            if not isinstance(counts, dict):
                continue
            for key, count in counts.items():
                if not isinstance(count, int) or count <= 0:
                    continue
                parts = str(key).split(":", 2)
                if len(parts) == 3 and parts[2]:
                    names.add(parts[2])
    return sorted(names)


def _model_structure_summary(report: dict[str, Any]) -> dict[str, Any]:
    geometries = report.get("geometries", [])
    meshes = report.get("meshes", [])
    geometry_rows = []
    for index, geometry in enumerate(geometries):
        geometry_rows.append({
            "geometry_index": index,
            "vertex_count": geometry.get("vertex_count"),
            "triangle_count": geometry.get("triangle_count"),
            "skinning_present": geometry.get("skinning_present"),
            "skinning_descriptor_status": geometry.get("skinning_descriptor_status"),
            "weight_sum_min": geometry.get("weight_sum_min"),
            "weight_sum_max": geometry.get("weight_sum_max"),
            "vector_stats": geometry.get("vector_stats", {}),
            "uv_stats": geometry.get("uv_stats"),
        })
    mesh_rows = []
    for index, mesh in enumerate(meshes):
        mesh_rows.append({
            "mesh_index": index,
            "geometry_index": mesh.get("geometry_index"),
            "bone_group_size": mesh.get("bone_group_size"),
            "bone_group_names": mesh.get("bone_group_names", []),
            "material_pointer_nonzero": mesh.get("material_pointer_nonzero"),
        })
    skin_complete = sum(
        geometry.get("skinning_descriptor_status") == "complete"
        for geometry in geometries
    )
    skin_unresolved = sum(
        geometry.get("skinning_descriptor_status") not in ("complete", "not_present")
        for geometry in geometries
    )
    matrix_records = [
        {
            "bone_name": str(row.get("bone_name")),
            "values": row.get("values"),
            "raw_float32_values": row.get(
                "raw_float32_values", row.get("values")
            ),
        }
        for row in report.get("bone_matrices_in_file_order", [])
        if str(row.get("bone_name")) in BODY_ANCHOR_MATRIX_BONES
        and isinstance(row.get("values"), list)
        and len(row.get("values")) == 12
        and isinstance(
            row.get("raw_float32_values", row.get("values")), list
        )
        and len(row.get("raw_float32_values", row.get("values"))) == 12
    ]
    return {
        "model_version": report.get("model_version"),
        "validated": bool(report.get("validated")),
        "body_anchor_matrix_records": matrix_records,
        "bone_name_count": report.get("bone_name_count"),
        "bone_names": report.get("bone_names", []),
        "bone_matrix_count": report.get("bone_matrix_count"),
        "bone_group_count": len(report.get("bone_groups", [])),
        "bone_group_sizes": report.get("bone_group_sizes", []),
        "geometry_count": report.get("geometry_count"),
        "mesh_count": report.get("mesh_count"),
        "skin_complete_geometry_count": skin_complete,
        "skin_unresolved_geometry_count": skin_unresolved,
        "active_weight_bone_names": _active_weight_bones(geometries),
        "geometries": geometry_rows,
        "meshes": mesh_rows,
    }


def _decode_one_model(
    source,
    outer_size: int,
    parent: dict[str, Any],
    candidate: dict[str, Any],
    prefix_row: dict[str, Any] | None,
    *,
    max_entry_stored_bytes: int,
    max_entry_decoded_bytes: int,
    remaining_stored_budget: int,
    remaining_decoded_budget: int,
    temp_directory: Path,
    sequence: int,
) -> tuple[dict[str, Any], int, int]:
    parent_path = safe_relative_path(parent.get("path")).as_posix()
    model_path = safe_relative_path(candidate.get("path")).as_posix()
    row: dict[str, Any] = {
        "parent_cpk_path": parent_path,
        "path": model_path,
        "entry_id": candidate.get("entry_id"),
        "file_size_stored": candidate.get("file_size_stored"),
        "extract_size_cpk": candidate.get("extract_size_cpk"),
        "file_offset_relative": candidate.get("file_offset_relative"),
        "toc_crc": candidate.get("toc_crc"),
    }

    if prefix_row is None:
        row.update({"status": "skipped_no_prefix_evidence"})
        return row, 0, 0
    if prefix_row.get("status") != "prefix_probed":
        row.update({
            "status": "skipped_prefix_probe_not_complete",
            "prefix_probe_status": prefix_row.get("status"),
        })
        return row, 0, 0
    valid_offsets = prefix_row.get("validated_wesys_length_offsets", [])
    candidates = prefix_row.get("wesys_candidates", [])
    offset_zero = [
        item for item in candidates
        if item.get("wrapper_offset") == 0
        and item.get("compressed_size_matches_file_tail") is True
        and item.get("zlib_header_looks_valid") is True
    ]
    if 0 not in valid_offsets or len(offset_zero) != 1:
        row.update({"status": "skipped_no_strict_offset_zero_wesys_evidence"})
        return row, 0, 0
    if parent.get("status") != "parsed" or parent.get("cpk_codec") != "raw":
        row.update({"status": "skipped_parent_cpk_not_raw_parsed"})
        return row, 0, 0

    child_header = parent.get("header")
    if not isinstance(child_header, dict):
        row.update({"status": "missing_child_cpk_header"})
        return row, 0, 0
    stored_size = candidate.get("file_size_stored")
    extract_size = candidate.get("extract_size_cpk")
    relative_offset = candidate.get("file_offset_relative")
    if not all(isinstance(value, int) for value in (stored_size, extract_size, relative_offset)):
        row.update({"status": "invalid_model_toc_metadata"})
        return row, 0, 0
    if stored_size <= 0 or extract_size <= 0 or relative_offset < 0:
        row.update({"status": "invalid_model_toc_metadata"})
        return row, 0, 0
    if stored_size > max_entry_stored_bytes or extract_size > max_entry_decoded_bytes:
        row.update({
            "status": "skipped_model_entry_size_limit",
            "max_entry_stored_bytes": max_entry_stored_bytes,
            "max_entry_decoded_bytes": max_entry_decoded_bytes,
        })
        return row, 0, 0
    if stored_size > remaining_stored_budget:
        row.update({"status": "skipped_total_stored_read_budget"})
        return row, 0, 0
    if bool(child_header.get("EnableFileCrc")) and not isinstance(candidate.get("toc_crc"), int):
        row.update({"status": "missing_toc_crc_for_enabled_child_cpk"})
        return row, 0, 0

    try:
        parent_offset = parent.get("outer_absolute_offset")
        parent_size = parent.get("nested_cpk_size_bytes")
        if not isinstance(parent_offset, int) or not isinstance(parent_size, int):
            raise NestedModelCensusError("parent CPK has no verified outer range")
        child_entry = {
            "path": model_path,
            "file_size": stored_size,
            "extract_size": extract_size,
            "file_offset": relative_offset,
        }
        nested_asset_offset, checked_stored, checked_extract = cpk_entry_absolute_range(
            child_header, child_entry, parent_size
        )
        if checked_stored != stored_size or checked_extract != extract_size:
            raise NestedModelCensusError("child model range size differs from TOC")
        absolute = parent_offset + nested_asset_offset
        if absolute < parent_offset or absolute + stored_size > parent_offset + parent_size:
            raise NestedModelCensusError("model stored range exceeds child CPK boundary")
        if absolute + stored_size > outer_size:
            raise NestedModelCensusError("model stored range exceeds outer CPK boundary")
    except (DatabaseExtractError, NestedModelCensusError, ValueError) as exc:
        row.update({"status": "invalid_model_source_range", "error": str(exc)[:500]})
        return row, 0, 0

    source.seek(absolute)
    stored = source.read(stored_size)
    if len(stored) != stored_size:
        row.update({"status": "short_model_source_read"})
        return row, len(stored), 0

    if bool(child_header.get("EnableFileCrc")):
        actual_crc = cri_cpk_file_crc32(stored)
        expected_crc = int(candidate["toc_crc"])
        row["cpk_file_crc"] = {
            "expected": f"{expected_crc:08X}",
            "actual": f"{actual_crc:08X}",
            "matched": actual_crc == expected_crc,
        }
        if actual_crc != expected_crc:
            row.update({"status": "child_cpk_file_crc_mismatch"})
            return row, len(stored), 0

    try:
        cpk_payload, cpk_codec = extract_cpk_payload(
            stored,
            stored_size=stored_size,
            extract_size=extract_size,
            max_output_size=max_entry_decoded_bytes,
        )
    except (CrilaylaError, ValueError) as exc:
        row.update({"status": "child_cpk_payload_decode_failed", "error": str(exc)[:500]})
        return row, len(stored), 0

    if len(cpk_payload) < 16 or cpk_payload[3:8] != b"WESYS":
        row.update({
            "status": "offset_zero_wesys_missing",
            "cpk_codec": cpk_codec,
            "cpk_payload_prefix_hex": cpk_payload[:32].hex(),
        })
        return row, len(stored), len(cpk_payload)

    declared_decoded_size = int.from_bytes(cpk_payload[12:16], "big")
    if declared_decoded_size <= 0 or declared_decoded_size > max_entry_decoded_bytes:
        row.update({
            "status": "wesys_decoded_size_limit",
            "declared_wesys_decoded_bytes": declared_decoded_size,
            "max_entry_decoded_bytes": max_entry_decoded_bytes,
        })
        return row, len(stored), len(cpk_payload)
    if declared_decoded_size > remaining_decoded_budget:
        row.update({
            "status": "skipped_total_decoded_output_budget",
            "declared_wesys_decoded_bytes": declared_decoded_size,
        })
        return row, len(stored), len(cpk_payload)

    try:
        decoded, wesys = decode_wesys_payload(
            cpk_payload, max_output_size=max_entry_decoded_bytes
        )
    except (DatabaseExtractError, ValueError) as exc:
        row.update({
            "status": "strict_wesys_decode_failed",
            "error": str(exc)[:500],
            "cpk_codec": cpk_codec,
            "wesys_wrapper_bytes": len(cpk_payload),
        })
        return row, len(stored), len(cpk_payload)

    row.update({
        "cpk_codec": cpk_codec,
        "wesys": wesys,
        "decoded_model_bytes": len(decoded),
        "decoded_model_sha256": sha256_bytes(decoded),
        "stored_sha256": sha256_bytes(stored),
    })
    if not decoded.startswith(b"MODEL\x00\x00\x00"):
        row.update({
            "status": "decoded_payload_not_model_v19_magic",
            "decoded_model_prefix_hex": decoded[:32].hex(),
        })
        return row, len(stored), len(cpk_payload)

    temp_path = temp_directory / f"{sequence:05d}.model"
    temp_path.write_bytes(decoded)
    skinning_incomplete = False
    try:
        try:
            structural = inspect_model(temp_path)
        except Exception as strict_error:
            # Preserve the strict failure, but inspect geometry in the parser's
            # explicit diagnostic mode when the only blocker is incomplete skinning.
            if "incomplete skinning descriptors" not in str(strict_error):
                raise
            structural = inspect_model(temp_path, allow_incomplete_skinning=True)
            skinning_incomplete = True
    except Exception as exc:
        row.update({
            "status": "model_v19_structure_rejected",
            "error": str(exc)[:700],
            "model_signature": decoded[:8].hex(),
        })
        return row, len(stored), len(cpk_payload)
    finally:
        temp_path.unlink(missing_ok=True)

    summary = _model_structure_summary(structural)
    if summary.get("validated") is not True or summary.get("model_version") != 19:
        row.update({
            "status": "model_v19_structure_rejected",
            "structural_summary": summary,
        })
        return row, len(stored), len(cpk_payload)

    if skinning_incomplete or summary.get("skin_unresolved_geometry_count", 0) > 0:
        row.update({
            "status": "model_v19_geometry_validated_skinning_incomplete",
            "strict_validation_blocker": "incomplete skinning descriptors",
            "structural_summary": summary,
        })
    else:
        row.update({
            "status": "model_v19_structurally_validated",
            "structural_summary": summary,
        })
    return row, len(stored), len(cpk_payload)


def build_census(
    outer_cpk_path: Path,
    nested_inventory_path: Path,
    prefix_probe_path: Path,
    output_path: Path,
    *,
    max_entry_stored_bytes: int = DEFAULT_MAX_ENTRY_STORED_BYTES,
    max_entry_decoded_bytes: int = DEFAULT_MAX_ENTRY_DECODED_BYTES,
    max_total_stored_bytes: int = DEFAULT_MAX_TOTAL_STORED_BYTES,
    max_total_decoded_bytes: int = DEFAULT_MAX_TOTAL_DECODED_BYTES,
) -> dict[str, Any]:
    if not outer_cpk_path.is_file():
        raise FileNotFoundError(outer_cpk_path)
    if not nested_inventory_path.is_file() or not prefix_probe_path.is_file():
        raise FileNotFoundError("nested-directory and prefix-probe reports are required")
    if min(
        max_entry_stored_bytes,
        max_entry_decoded_bytes,
        max_total_stored_bytes,
        max_total_decoded_bytes,
    ) <= 0:
        raise NestedModelCensusError("all census limits must be positive")

    nested = json.loads(nested_inventory_path.read_text(encoding="utf-8"))
    prefix = json.loads(prefix_probe_path.read_text(encoding="utf-8"))
    source_meta = nested.get("source") or {}
    prefix_source = prefix.get("source") or {}
    outer_size = outer_cpk_path.stat().st_size
    if source_meta.get("size_bytes") != outer_size or prefix_source.get("size_bytes") != outer_size:
        raise NestedModelCensusError("dt36 source size differs from the verified inventory reports")
    if source_meta.get("sha256_verification") != "verified_by_workflow_source_pin":
        raise NestedModelCensusError("nested inventory source SHA-256 is not workflow-verified")
    if source_meta.get("sha256") != EXPECTED_SOURCE_SHA256 or prefix_source.get("sha256") != EXPECTED_SOURCE_SHA256:
        raise NestedModelCensusError("nested/prefix report source SHA-256 differs from pinned dt36")
    prefix_summary = prefix.get("summary") or {}
    if prefix_summary.get("animation_semantics_validated") is not False:
        raise NestedModelCensusError("prefix report has an unexpected animation-validation claim")

    parents = nested.get("entries")
    if not isinstance(parents, list):
        raise NestedModelCensusError("nested directory report has no child CPK entries")
    prefix_rows = _prefix_evidence_map(prefix)
    candidates = [
        (parent, candidate)
        for parent in parents
        for candidate in parent.get("asset_candidates", [])
        if candidate.get("extension") == ".model"
    ]
    if int(prefix_summary.get("model_candidate_count", -1)) != len(candidates):
        raise NestedModelCensusError("prefix-probe model count differs from nested CPK TOC model count")
    if int(prefix_summary.get("prefix_probed_count", -1)) != len(candidates):
        raise NestedModelCensusError("not every nested model has a completed prefix probe")

    results: list[dict[str, Any]] = []
    status_counts: Counter[str] = Counter()
    model_versions: Counter[str] = Counter()
    unique_bone_names: set[str] = set()
    total_stored_read = 0
    total_cpk_payload_bytes = 0
    total_wesys_decoded_bytes = 0
    total_triangles = 0
    total_vertices = 0
    total_skin_complete_geometries = 0
    total_skin_unresolved_geometries = 0
    skinning_descriptor_status_counts: Counter[str] = Counter()
    total_geometry_count = 0

    with outer_cpk_path.open("rb") as source_handle, tempfile.TemporaryDirectory(
        prefix="keeyx-dt36-model-census-"
    ) as temp:
        temp_directory = Path(temp)
        for sequence, (parent, candidate) in enumerate(candidates):
            try:
                key = _candidate_key(parent.get("path"), candidate.get("path"))
            except NestedModelCensusError as exc:
                row = {
                    "parent_cpk_path": parent.get("path"),
                    "path": candidate.get("path"),
                    "status": "unsafe_model_reference",
                    "error": str(exc)[:400],
                }
                results.append(row)
                status_counts[row["status"]] += 1
                continue
            prefix_row = prefix_rows.get(key)
            row, stored_used, cpk_payload_used = _decode_one_model(
                source_handle,
                outer_size,
                parent,
                candidate,
                prefix_row,
                max_entry_stored_bytes=max_entry_stored_bytes,
                max_entry_decoded_bytes=max_entry_decoded_bytes,
                remaining_stored_budget=max_total_stored_bytes - total_stored_read,
                remaining_decoded_budget=max_total_decoded_bytes - total_wesys_decoded_bytes,
                temp_directory=temp_directory,
                sequence=sequence,
            )
            total_stored_read += stored_used
            total_cpk_payload_bytes += cpk_payload_used
            if isinstance(row.get("decoded_model_bytes"), int):
                total_wesys_decoded_bytes += row["decoded_model_bytes"]
            structural = row.get("structural_summary")
            if row.get("status") in (
                "model_v19_structurally_validated",
                "model_v19_geometry_validated_skinning_incomplete",
            ) and isinstance(structural, dict):
                model_versions[str(structural.get("model_version"))] += 1
                unique_bone_names.update(str(name) for name in structural.get("bone_names", []))
                for geometry in structural.get("geometries", []):
                    total_geometry_count += 1
                    total_vertices += int(geometry.get("vertex_count") or 0)
                    total_triangles += int(geometry.get("triangle_count") or 0)
                    descriptor_status = str(geometry.get("skinning_descriptor_status") or "unknown")
                    skinning_descriptor_status_counts[descriptor_status] += 1
                    if descriptor_status == "complete":
                        total_skin_complete_geometries += 1
                    elif descriptor_status not in ("not_present", "unknown"):
                        total_skin_unresolved_geometries += 1
            results.append(row)
            status_counts[str(row.get("status", "unknown"))] += 1

    validated_rows = [
        row for row in results
        if row.get("status") == "model_v19_structurally_validated"
    ]
    incomplete_skinning_rows = [
        row for row in results
        if row.get("status") == "model_v19_geometry_validated_skinning_incomplete"
    ]
    geometry_validated_count = len(validated_rows) + len(incomplete_skinning_rows)
    report = {
        "format": FORMAT,
        "source": {
            "file": outer_cpk_path.name,
            "size_bytes": outer_size,
            "sha256": source_meta.get("sha256"),
            "sha256_verification": source_meta.get("sha256_verification"),
            "nested_cpk_count": source_meta.get("nested_cpk_candidate_count"),
            "model_candidate_count": len(candidates),
        },
        "limits": {
            "max_entry_stored_bytes": max_entry_stored_bytes,
            "max_entry_decoded_bytes": max_entry_decoded_bytes,
            "max_total_stored_bytes": max_total_stored_bytes,
            "max_total_wesys_decoded_bytes": max_total_decoded_bytes,
        },
        "summary": {
            "model_candidate_count": len(candidates),
            "prefix_evidence_model_count": len(prefix_rows),
            "strict_wesys_and_model_v19_validated_count": len(validated_rows),
            "model_v19_geometry_validated_skinning_incomplete_count": len(incomplete_skinning_rows),
            "model_v19_geometry_validated_total_count": geometry_validated_count,
            "failed_or_skipped_count": len(results) - geometry_validated_count,
            "status_counts": dict(status_counts),
            "model_version_counts": dict(model_versions),
            "unique_bone_name_count": len(unique_bone_names),
            "unique_bone_names": sorted(unique_bone_names),
            "total_source_stored_bytes_read": total_stored_read,
            "total_cpk_payload_bytes": total_cpk_payload_bytes,
            "total_wesys_decoded_bytes": total_wesys_decoded_bytes,
            "total_geometry_count": total_geometry_count,
            "total_vertex_count": total_vertices,
            "total_triangle_count": total_triangles,
            "skinning_descriptor_status_counts": dict(skinning_descriptor_status_counts),
            "total_skin_complete_geometry_count": total_skin_complete_geometries,
            "total_skin_unresolved_geometry_count": total_skin_unresolved_geometries,
            "animation_tracks_decoded": False,
            "posed_deformation_validated": False,
            "production_asset_approved": False,
        },
        "models": results,
    }
    output_path.parent.mkdir(parents=True, exist_ok=True)
    output_path.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return report


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("outer_cpk", type=Path)
    parser.add_argument("nested_inventory", type=Path)
    parser.add_argument("prefix_probe", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--max-entry-stored-mb", type=int, default=16)
    parser.add_argument("--max-entry-decoded-mb", type=int, default=32)
    parser.add_argument("--max-total-stored-mb", type=int, default=768)
    parser.add_argument("--max-total-decoded-mb", type=int, default=1536)
    args = parser.parse_args()
    report = build_census(
        args.outer_cpk,
        args.nested_inventory,
        args.prefix_probe,
        args.output,
        max_entry_stored_bytes=args.max_entry_stored_mb * 1024 * 1024,
        max_entry_decoded_bytes=args.max_entry_decoded_mb * 1024 * 1024,
        max_total_stored_bytes=args.max_total_stored_mb * 1024 * 1024,
        max_total_decoded_bytes=args.max_total_decoded_mb * 1024 * 1024,
    )
    print(json.dumps({"source": report["source"], "summary": report["summary"], "output": str(args.output)}, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
