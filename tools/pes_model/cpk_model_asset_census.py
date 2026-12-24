#!/usr/bin/env python3
"""Path-agnostic census of model/skeleton entries in a validated PES18 CPK.

The tool inventories every .model/.fmdl/.skl entry, not only paths whose names
contain 'body' or 'torso'. It performs bounded CPK/CRILAYLA/WESYS decoding and
runs the existing MODEL v19 structural validator where applicable. It writes
metadata only; original game assets are never modified or copied to production.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import struct
import tempfile
from collections import Counter
from pathlib import Path, PurePosixPath
from typing import Any

try:
    from pes18_x360_database_extract import (
        cpk_entry_absolute_range,
        decode_wesys_payload,
    )
    from crilayla import CrilaylaError, extract_cpk_payload
    from pes2018_model_structarray_probe import inspect as inspect_model
    from pes2018_wesys_skl_parser import parse as parse_skl
    from fmdl_mesh_inventory import inspect as inspect_fmdl
except ImportError:
    from tools.pes_model.pes18_x360_database_extract import (
        cpk_entry_absolute_range,
        decode_wesys_payload,
    )
    from tools.pes_model.crilayla import CrilaylaError, extract_cpk_payload
    from tools.pes_model.pes2018_model_structarray_probe import inspect as inspect_model
    from tools.pes_model.pes2018_wesys_skl_parser import parse as parse_skl
    from tools.pes_model.fmdl_mesh_inventory import inspect as inspect_fmdl

MODEL_EXTENSIONS = {".model", ".fmdl", ".skl"}
CORE_RIG_BONES = {
    "sk_belly", "sk_chest", "sk_neck", "sk_head",
    "sk_shoulder_l", "sk_shoulder_r",
    "sk_upperarm_l", "sk_upperarm_r",
    "sk_forearm_l", "sk_forearm_r",
    "sk_hand_l", "sk_hand_r",
    "sk_thigh_l", "sk_thigh_r",
    "sk_leg_l", "sk_leg_r",
    "sk_foot_l", "sk_foot_r",
}
MAX_CANDIDATES = 5000
DEFAULT_MAX_FILE_BYTES = 128 * 1024 * 1024
DEFAULT_MAX_TOTAL_BYTES = 512 * 1024 * 1024


class CensusError(ValueError):
    """Invalid or unsafe CPK census input."""


def safe_cpk_path(value: Any) -> PurePosixPath:
    text = str(value or "").replace("\\", "/")
    path = PurePosixPath(text)
    parts = text.split("/")
    if (
        not text
        or "\x00" in text
        or path.is_absolute()
        or any(part in ("", ".", "..") for part in parts)
    ):
        raise CensusError(f"unsafe CPK path: {value!r}")
    return path


def select_model_entries(entries: list[dict[str, Any]]) -> list[tuple[PurePosixPath, dict[str, Any]]]:
    """Select model files by extension only; path names do not determine eligibility."""
    selected = []
    for row in entries:
        path = safe_cpk_path(row.get("path"))
        if path.suffix.casefold() in MODEL_EXTENSIONS:
            selected.append((path, row))
    selected.sort(key=lambda item: item[0].as_posix().casefold())
    if len(selected) > MAX_CANDIDATES:
        raise CensusError(
            f"model candidate count exceeds configured hard cap: {len(selected)}"
        )
    return selected


def classify_asset_path(path: str) -> str:
    low = path.casefold()
    if any(token in low for token in ("/face/", "/facial", "face_high", "face_low")):
        return "face"
    if any(token in low for token in ("/body/", "/torso", "/chest", "/arm.", "/thigh")):
        return "body_or_limb"
    if any(token in low for token in ("uniform", "/kit/", "/boots/", "/glove")):
        return "clothing_or_equipment"
    if any(token in low for token in ("stadium", "pitch", "turf", "advert", "billboard", "crowd")):
        return "environment"
    if "/character/" in low or "/player/" in low:
        return "character_unclassified"
    return "unclassified"


def core_rig_evidence(
    bone_names: set[str], active_bones: set[str], body_skl_names: set[str],
    path_category: str | None,
) -> dict[str, Any]:
    """Report full-body rig-name/weight coverage without claiming a complete player."""
    core_present = sorted(bone_names & CORE_RIG_BONES)
    active_core = sorted(active_bones & CORE_RIG_BONES)
    skl_overlap = sorted(bone_names & body_skl_names)
    skl_missing = sorted(bone_names - body_skl_names) if body_skl_names else []
    candidate = (
        len(core_present) >= 14
        and len(active_core) >= 12
        and "sk_belly" in active_bones
        and "sk_chest" in active_bones
        and path_category != "face"
    )
    return {
        "core_rig_bones_present": core_present,
        "active_core_rig_bones": active_core,
        "body_skl_exact_name_overlap_count": len(skl_overlap),
        "body_skl_missing_bone_names": skl_missing,
        "body_core_rig_coverage": {
            "bone_names_present": len(core_present),
            "active_weighted_core_bones": len(active_core),
            "expected_core_bone_count": len(CORE_RIG_BONES),
        },
        "full_body_rig_coverage_candidate": candidate,
    }

def select_body_skeleton(
    skeleton_rows: list[dict[str, Any]], requested_path: str | None = None
) -> dict[str, Any]:
    """Select exactly one validated body.skl; never merge unrelated skeletons."""
    candidates = []
    for row in skeleton_rows:
        path = safe_cpk_path(row.get("path"))
        candidates.append((path, row))
    candidates.sort(key=lambda item: item[0].as_posix().casefold())

    if requested_path:
        requested = safe_cpk_path(requested_path).as_posix()
        matches = [(path, row) for path, row in candidates if path.as_posix() == requested]
        if len(matches) == 1:
            path, row = matches[0]
            return {
                "status": "selected_explicit_path",
                "selected_path": path.as_posix(),
                "candidate_count": len(candidates),
                "candidate_paths": [p.as_posix() for p, _ in candidates],
                "skeleton": row.get("skeleton") or {},
            }
        return {
            "status": "requested_body_skl_not_found" if not matches else "requested_body_skl_ambiguous",
            "selected_path": None,
            "requested_path": requested,
            "candidate_count": len(candidates),
            "candidate_paths": [p.as_posix() for p, _ in candidates],
            "skeleton": None,
        }

    canonical = [
        (path, row) for path, row in candidates
        if path.suffix.casefold() == ".skl"
        and path.name.casefold() == "body.skl"
        and path.parent.name.casefold() == "body"
    ]
    if len(canonical) == 1:
        path, row = canonical[0]
        return {
            "status": "selected_unique_canonical_body_skl",
            "selected_path": path.as_posix(),
            "candidate_count": len(candidates),
            "canonical_match_count": 1,
            "candidate_paths": [p.as_posix() for p, _ in candidates],
            "skeleton": row.get("skeleton") or {},
        }
    return {
        "status": "body_skl_reference_not_found" if not canonical else "body_skl_reference_ambiguous",
        "selected_path": None,
        "candidate_count": len(candidates),
        "canonical_match_count": len(canonical),
        "candidate_paths": [p.as_posix() for p, _ in candidates],
        "skeleton": None,
    }


def compare_bone_payloads(
    model_matrices: list[dict[str, Any]], skeleton_records: list[dict[str, Any]],
    *, tolerance: float = 1e-5, include_values: bool = False,
) -> dict[str, Any]:
    """Compare same-name 12-float payloads without assigning transform semantics."""
    skeleton_by_name = {record.get("name"): record for record in skeleton_records}
    compared = 0
    exact = 0
    near = 0
    max_diff = 0.0
    rows = []
    for matrix in model_matrices:
        name = matrix.get("bone_name")
        record = skeleton_by_name.get(name)
        values = matrix.get("values")
        reference = record.get("raw_float_payload_12") if record else None
        if not isinstance(values, list) or not isinstance(reference, list) or len(values) != 12 or len(reference) != 12:
            continue
        diffs = [abs(float(a) - float(b)) for a, b in zip(values, reference)]
        delta = max(diffs, default=0.0)
        compared += 1
        exact_match = all(diff == 0.0 for diff in diffs)
        near_match = delta <= tolerance
        exact += int(exact_match)
        near += int(near_match)
        max_diff = max(max_diff, delta)
        bone_row = {
            "bone_name": name,
            "exact_numeric_match": exact_match,
            "within_tolerance": near_match,
            "max_absolute_difference": round(delta, 9),
        }
        if include_values:
            bone_row["model_raw_float_payload_12"] = [float(x) for x in values]
            bone_row["skeleton_raw_float_payload_12"] = [float(x) for x in reference]
        rows.append(bone_row)
    return {
        "compared_bone_count": compared,
        "exact_numeric_match_count": exact,
        "within_tolerance_match_count": near,
        "max_absolute_difference": round(max_diff, 9),
        "tolerance": tolerance,
        "per_bone": rows,
        "interpretation": "Raw numeric correspondence only; does not identify matrix layout, transform space, or inverse-bind semantics.",
    }

def companion_asset_detail(
    source, entry: dict[str, Any], header: dict[str, Any], cpk_size: int,
    *, max_bytes: int = 4 * 1024 * 1024,
) -> dict[str, Any]:
    """Decode a bounded same-directory companion and report text/DDS header metadata only."""
    path = safe_cpk_path(entry.get("path"))
    stored_size = entry.get("file_size")
    extract_size = entry.get("extract_size")
    if type(stored_size) is not int or type(extract_size) is not int:
        raise CensusError("companion entry has missing/non-integer sizes")
    if stored_size <= 0 or extract_size <= 0:
        return {"path": path.as_posix(), "status": "empty_placeholder"}
    if stored_size > max_bytes or extract_size > max_bytes:
        return {"path": path.as_posix(), "status": "over_companion_size_limit"}
    absolute, checked_size, checked_extract = cpk_entry_absolute_range(header, entry, cpk_size)
    if checked_size != stored_size or checked_extract != extract_size:
        raise CensusError("companion entry range disagrees with CPK TOC")
    source.seek(absolute)
    stored = source.read(stored_size)
    if len(stored) != stored_size:
        raise CensusError("short read while inspecting companion asset")
    decoded, codec = extract_cpk_payload(
        stored, stored_size=stored_size, extract_size=extract_size,
        max_output_size=max_bytes,
    )
    payload, wesys = decode_wesys_payload(decoded, max_output_size=max_bytes)
    result: dict[str, Any] = {
        "path": path.as_posix(),
        "file_size": stored_size,
        "extract_size": extract_size,
        "absolute_offset": absolute,
        "cpk_codec": codec,
        "wesys": wesys,
        "decoded_size": len(payload),
        "stored_sha256": _sha256(stored),
        "decoded_sha256": _sha256(payload),
        "prefix_hex": payload[:32].hex(),
    }
    suffix = path.suffix.casefold()
    if suffix == ".dds":
        if len(payload) >= 128 and payload[:4] == b"DDS " and struct.unpack_from("<I", payload, 4)[0] == 124:
            pixel_flags = struct.unpack_from("<I", payload, 80)[0]
            fourcc = payload[84:88].decode("ascii", "replace").rstrip("\x00")
            dds = {
                "header_valid": True,
                "width": struct.unpack_from("<I", payload, 16)[0],
                "height": struct.unpack_from("<I", payload, 12)[0],
                "mipmap_count": max(1, struct.unpack_from("<I", payload, 28)[0]),
                "pixel_format_flags": pixel_flags,
                "fourcc": fourcc,
                "rgb_bit_count": struct.unpack_from("<I", payload, 88)[0],
            }
            if fourcc == "DX10" and len(payload) >= 148:
                dds["dx10_format"] = struct.unpack_from("<I", payload, 128)[0]
                dds["dx10_resource_dimension"] = struct.unpack_from("<I", payload, 132)[0]
                dds["dx10_array_size"] = struct.unpack_from("<I", payload, 140)[0]
            result["dds"] = dds
            result["status"] = "dds_header_validated"
        else:
            result["status"] = "dds_signature_or_header_rejected"
    elif suffix in {".mtl", ".xml"}:
        text = payload.decode("utf-8", "replace")
        printable = sum(ch.isprintable() or ch in "\r\n\t" for ch in text)
        ratio = printable / max(1, len(text))
        result["text_preview"] = text[:4096] if ratio >= 0.9 else ""
        result["text_printable_ratio"] = round(ratio, 4)
        result["status"] = "text_preview_validated" if ratio >= 0.9 else "text_payload_not_plain_text"
    else:
        result["status"] = "companion_payload_decoded"
    return result

def _sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def _structural_summary(model: dict[str, Any]) -> dict[str, Any]:
    """Keep the same evidence fields consumed by the torso rig evidence ranker."""
    geometries = []
    for row in model.get("geometries", []):
        geometries.append({
            "vertex_count": row.get("vertex_count"),
            "triangle_count": row.get("triangle_count"),
            "skinning_present": row.get("skinning_present"),
            "weight_sum_min": row.get("weight_sum_min"),
            "weight_sum_max": row.get("weight_sum_max"),
            "fields": row.get("fields", []),
            "vector_stats": row.get("vector_stats", {}),
            "uv_stats": row.get("uv_stats"),
            "active_bone_index_histograms": row.get("active_bone_index_histograms", []),
        })
    meshes = []
    for row in model.get("meshes", []):
        meshes.append({
            "geometry_index": row.get("geometry_index"),
            "bone_group_size": row.get("bone_group_size"),
            "bone_group_names": row.get("bone_group_names", []),
            "material_pointer_nonzero": row.get("material_pointer_nonzero"),
        })
    return {
        "validated": bool(model.get("validated")),
        "model_version": model.get("model_version"),
        "bone_name_count": model.get("bone_name_count"),
        "bone_matrix_count": model.get("bone_matrix_count"),
        "bone_matrices_in_file_order": model.get("bone_matrices_in_file_order", []),
        "bone_names": model.get("bone_names", []),
        "geometry_count": model.get("geometry_count", 0),
        "mesh_count": model.get("mesh_count", 0),
        "geometries": geometries,
        "meshes": meshes,
    }


def census_cpk(
    cpk_path: Path,
    inventory: dict[str, Any],
    *,
    max_file_bytes: int = DEFAULT_MAX_FILE_BYTES,
    max_total_bytes: int = DEFAULT_MAX_TOTAL_BYTES,
    max_total_decoded_bytes: int = DEFAULT_MAX_TOTAL_BYTES,
    body_skl_path: str | None = None,
) -> dict[str, Any]:
    if not cpk_path.is_file():
        raise FileNotFoundError(cpk_path)
    limits = (max_file_bytes, max_total_bytes, max_total_decoded_bytes)
    if any(type(value) is not int or value <= 0 for value in limits):
        raise CensusError("file, stored-read, and decoded-output byte limits must be positive integers")
    if not isinstance(inventory, dict):
        raise CensusError("CPK inventory root must be an object")
    if inventory.get("size_bytes") not in (None, cpk_path.stat().st_size):
        raise CensusError("CPK inventory/source size mismatch")

    header = inventory.get("header_values") or {}
    if not isinstance(header, dict):
        raise CensusError("CPK inventory header_values is missing")
    content_offset = header.get("ContentOffset")
    toc_offset = header.get("TocOffset")
    if not isinstance(content_offset, int) or not isinstance(toc_offset, int):
        raise CensusError("CPK inventory has no validated integer ContentOffset/TocOffset")
    if not (
        0 <= content_offset < cpk_path.stat().st_size
        and 0 <= toc_offset < cpk_path.stat().st_size
    ):
        raise CensusError("CPK ContentOffset/TocOffset is outside the source file")
    content_base = min(content_offset, toc_offset)

    directory_entries = inventory.get("directory_entries", [])
    if not isinstance(directory_entries, list) or any(not isinstance(row, dict) for row in directory_entries):
        raise CensusError("CPK inventory directory_entries must be a list of objects")
    extension_counts: Counter[str] = Counter()
    for entry in directory_entries:
        candidate_path = safe_cpk_path(entry.get("path"))
        extension_counts[candidate_path.suffix.casefold() or "<no-extension>"] += 1
    candidates = select_model_entries(directory_entries)
    results = []
    total_read = 0
    total_decoded = 0
    status_counts: Counter[str] = Counter()
    category_counts: Counter[str] = Counter()
    with cpk_path.open("rb") as source, tempfile.TemporaryDirectory(prefix="pes18-model-census-") as temp:
        temp_root = Path(temp)
        for path, row in candidates:
            rel = path.as_posix()
            category = classify_asset_path(rel)
            item: dict[str, Any] = {
                "path": rel,
                "extension": path.suffix.casefold(),
                "path_category": category,
                "file_size": row.get("file_size"),
                "extract_size": row.get("extract_size"),
                "file_offset": row.get("file_offset"),
                "status": "pending",
            }
            category_counts[category] += 1
            try:
                stored_size = row.get("file_size")
                extract_size = row.get("extract_size")
                if type(stored_size) is not int or type(extract_size) is not int:
                    raise CensusError("missing or non-integer FileSize/ExtractSize")
                if stored_size == 0 or extract_size == 0:
                    item["status"] = "empty_placeholder"
                    results.append(item)
                    status_counts[item["status"]] += 1
                    continue
                if extract_size > max_file_bytes:
                    item["status"] = "over_file_size_limit"
                    results.append(item)
                    status_counts[item["status"]] += 1
                    continue
                if total_read + stored_size > max_total_bytes:
                    item["status"] = "total_read_budget_reached"
                    item["error"] = "stopped before reading this candidate to respect total byte budget"
                    results.append(item)
                    status_counts[item["status"]] += 1
                    continue
                absolute, checked_size, checked_extract_size = cpk_entry_absolute_range(
                    header, row, cpk_path.stat().st_size
                )
                if checked_size != stored_size or checked_extract_size != extract_size:
                    raise CensusError("CPK range validator disagrees with TOC sizes")
                source.seek(absolute)
                stored = source.read(stored_size)
                if len(stored) != stored_size:
                    raise CensusError(f"short read: {len(stored)}/{stored_size}")
                total_read += stored_size
                item["absolute_offset"] = absolute
                item["stored_sha256"] = _sha256(stored)
                cpk_decoded, cpk_codec = extract_cpk_payload(
                    stored,
                    stored_size=stored_size,
                    extract_size=extract_size,
                    max_output_size=max_file_bytes,
                )
                item["cpk_codec"] = cpk_codec
                item["cpk_decoded_size"] = len(cpk_decoded)
                item["cpk_decoded_sha256"] = _sha256(cpk_decoded)

                # Predict the second-layer WESYS output before allocating it.
                # A WESYS entry carries its expanded size in a big-endian DWORD.
                if len(cpk_decoded) >= 16 and cpk_decoded[3:8] == b"WESYS":
                    advertised_decoded_size = int.from_bytes(cpk_decoded[12:16], "big")
                else:
                    advertised_decoded_size = len(cpk_decoded)
                item["advertised_decoded_size"] = advertised_decoded_size
                if advertised_decoded_size > max_file_bytes:
                    item["status"] = "over_file_size_limit"
                    item["error"] = "declared post-WESYS output exceeds the per-file limit"
                    results.append(item)
                    status_counts[item["status"]] += 1
                    continue
                if total_decoded + advertised_decoded_size > max_total_decoded_bytes:
                    item["status"] = "decoded_output_budget_reached"
                    item["error"] = "stopped before WESYS decode to respect cumulative decoded-output budget"
                    results.append(item)
                    status_counts[item["status"]] += 1
                    continue

                wesys_decoded, wesys_meta = decode_wesys_payload(
                    cpk_decoded, max_output_size=max_file_bytes
                )
                if len(wesys_decoded) != advertised_decoded_size:
                    raise CensusError("decoded output length disagrees with advertised WESYS size")
                total_decoded += len(wesys_decoded)
                item["wesys"] = wesys_meta
                item["decoded_size"] = len(wesys_decoded)
                item["decoded_sha256"] = _sha256(wesys_decoded)
                item["decoded_prefix_hex"] = wesys_decoded[:16].hex()

                if path.suffix.casefold() == ".model":
                    if not wesys_decoded.startswith(b"MODEL"):
                        item["status"] = "model_signature_not_found"
                    else:
                        probe_path = temp_root / f"{len(results):05d}.model"
                        probe_path.write_bytes(wesys_decoded)
                        try:
                            structural = inspect_model(probe_path)
                            item.update(_structural_summary(structural))
                            item["status"] = "model_v19_structurally_validated"
                        except Exception as exc:
                            item["status"] = "model_signature_present_but_structural_rejected"
                            item["structural_error"] = str(exc)[:500]
                elif path.suffix.casefold() == ".skl":
                    if wesys_meta.get("is_wesys"):
                        probe_path = temp_root / f"{len(results):05d}.skl"
                        probe_path.write_bytes(cpk_decoded)
                        try:
                            skl = parse_skl(probe_path)
                            skl_header = skl.get("header", {})
                            skl_records = skl.get("records", [])
                            skl_names = [r.get("name") for r in skl_records]
                            item["skeleton"] = {
                                "bone_count": skl_header.get("bone_count"),
                                "record_size_bytes": skl_header.get("record_size_bytes"),
                                "decoded_sha256": skl.get("decoded_sha256"),
                                "root_count": (skl.get("validation") or {}).get("root_count"),
                                "bone_names": skl_names,
                                "hierarchy": [
                                    {
                                        "index": record.get("index"),
                                        "name": record.get("name"),
                                        "parent_index": record.get("parent_index"),
                                        "raw_float_payload_12": record.get("raw_float_payload_12"),
                                        "parent_name": (
                                            skl_names[record["parent_index"]]
                                            if isinstance(record.get("parent_index"), int)
                                            and record["parent_index"] >= 0
                                            and record["parent_index"] < len(skl_names)
                                            else None
                                        ),
                                    }
                                    for record in skl_records
                                ],
                            }
                            item["status"] = "skl_structurally_validated"
                        except Exception as exc:
                            item["status"] = "skl_wrapper_present_but_structural_rejected"
                            item["structural_error"] = str(exc)[:500]
                    else:
                        item["status"] = "skl_not_wesys_wrapped"
                else:
                    probe_path = temp_root / f"{len(results):05d}.fmdl"
                    probe_path.write_bytes(wesys_decoded)
                    try:
                        fmdl = inspect_fmdl(probe_path, temp_root)
                        mesh_rows = fmdl.get("meshes", [])
                        item["fmdl"] = {
                            "version_hex": fmdl.get("version_hex"),
                            "section0_blocks": fmdl.get("section0_blocks", {}),
                            "mesh_count": fmdl.get("mesh_count", 0),
                            "vertex_count_sum": sum(
                                int(mesh.get("vertex_count", 0)) for mesh in mesh_rows
                            ),
                            "vertex_format_ids": sorted({
                                mesh.get("vertex_format_id") for mesh in mesh_rows
                                if mesh.get("vertex_format_id") is not None
                            }),
                        }
                        item["status"] = "fmdl_descriptor_inventory_passed"
                    except Exception as exc:
                        item["status"] = "fmdl_signature_or_descriptor_rejected"
                        item["structural_error"] = str(exc)[:500]
            except (CensusError, CrilaylaError, OSError, ValueError) as exc:
                item["status"] = "candidate_rejected"
                item["error"] = str(exc)[:500]
            results.append(item)
            status_counts[item["status"]] += 1

    model_rows = [
        row for row in results
        if row.get("status") == "model_v19_structurally_validated"
    ]
    body_skl_rows = [
        row for row in results
        if row.get("status") == "skl_structurally_validated"
    ]
    body_skl_selection = select_body_skeleton(body_skl_rows, body_skl_path)
    selected_body_skeleton = body_skl_selection.get("skeleton") or {}
    body_skl_names = set(selected_body_skeleton.get("bone_names", []))
    body_skl_records = list(selected_body_skeleton.get("hierarchy", []))

    torso_candidates = []
    body_core_rig_candidates = []
    for row in model_rows:
        bone_names = set(row.get("bone_names", []))
        active = set()
        for geometry in row.get("geometries", []):
            for histogram in geometry.get("active_bone_index_histograms", []):
                for key, count in histogram.get("active_local_to_global_bone_counts", {}).items():
                    if count > 0:
                        parts = key.split(":", 2)
                        if len(parts) == 3:
                            active.add(parts[2])

        torso_names = {
            "sk_belly", "sk_chest", "sk_spine", "sk_pelvis",
            "sk_waist", "sk_abdomen", "sk_upperbody", "sk_lowerbody",
        }
        weighted = sorted(active & torso_names)
        mesh_groups = [
            index for index, mesh in enumerate(row.get("meshes", []))
            if set(mesh.get("bone_group_names", [])) & torso_names
        ]
        row["torso_bones_with_active_vertex_weights"] = weighted
        row["meshes_with_torso_bone_groups"] = mesh_groups
        if weighted or mesh_groups:
            torso_candidates.append(row["path"])

        model_matrices = row.pop("bone_matrices_in_file_order", [])
        row["active_bone_names"] = sorted(active)
        core_evidence = core_rig_evidence(
            bone_names, active, body_skl_names, row.get("path_category")
        )
        row.update(core_evidence)
        row["body_skl_raw_numeric_payload_comparison"] = compare_bone_payloads(
            model_matrices, body_skl_records,
            include_values=core_evidence["full_body_rig_coverage_candidate"],
        ) if body_skl_records else {
            "compared_bone_count": 0,
            "interpretation": "No unambiguous selected body.skl reference; no other SKL was substituted.",
            "body_skl_selection_status": body_skl_selection["status"],
        }
        if row["full_body_rig_coverage_candidate"]:
            body_core_rig_candidates.append(row["path"])

        # Record companion MTL/XML/texture inventory without extracting or assigning it.
        model_path = PurePosixPath(row["path"])
        prefix = model_path.stem.casefold()
        companions = []
        for entry in directory_entries:
            other = safe_cpk_path(entry.get("path"))
            if other.parent != model_path.parent:
                continue
            if other.suffix.casefold() not in {".mtl", ".xml", ".dds", ".ftex"}:
                continue
            if other.stem.casefold() == prefix or other.stem.casefold().startswith(prefix + "_"):
                companions.append({
                    "path": other.as_posix(),
                    "file_size": entry.get("file_size"),
                    "extract_size": entry.get("extract_size"),
                    "extension": other.suffix.casefold(),
                })
        row["material_companion_assets"] = sorted(companions, key=lambda x: x["path"].casefold())

    companion_read_bytes = 0
    companion_total_budget = 32 * 1024 * 1024
    companion_entry_by_path = {
        safe_cpk_path(entry.get("path")).as_posix(): entry
        for entry in directory_entries
    }
    with cpk_path.open("rb") as companion_source:
        for row in model_rows:
            if not row.get("full_body_rig_coverage_candidate"):
                continue
            details = []
            for companion in row.get("material_companion_assets", []):
                entry = companion_entry_by_path.get(companion["path"])
                if not entry:
                    details.append({"path": companion["path"], "status": "toc_entry_missing"})
                    continue
                size = entry.get("file_size")
                if not isinstance(size, int) or companion_read_bytes + size > companion_total_budget:
                    details.append({"path": companion["path"], "status": "companion_read_budget_reached"})
                    continue
                try:
                    detail = companion_asset_detail(
                        companion_source, entry, header, cpk_path.stat().st_size
                    )
                    companion_read_bytes += size
                except (CensusError, CrilaylaError, OSError, ValueError) as exc:
                    detail = {"path": companion["path"], "status": "companion_rejected", "error": str(exc)[:500]}
                details.append(detail)
            row["material_companion_details"] = details

    source_hash = hashlib.sha256()
    with cpk_path.open("rb") as source:
        for block in iter(lambda: source.read(8 * 1024 * 1024), b""):
            source_hash.update(block)

    return {
        "source_cpk": cpk_path.name,
        "source_size_bytes": cpk_path.stat().st_size,
        "source_sha256": source_hash.hexdigest(),
        "source_title_id": header.get("CpkId"),
        "cpk_content_base": content_base,
        "directory_entry_count": len(directory_entries),
        "extension_counts": dict(sorted(extension_counts.items())),
        "model_asset_candidate_count": len(candidates),
        "candidates_read_bytes": total_read,
        "candidate_decoded_output_bytes": total_decoded,
        "candidate_decoded_output_budget_bytes": max_total_decoded_bytes,
        "body_skl_selection": {key: value for key, value in body_skl_selection.items() if key != "skeleton"},
        "file_crc_evidence": {
            "enable_file_crc": header.get("EnableFileCrc"),
            "crc_mode": header.get("CrcMode"),
            "toc_entries_with_crc": sum(type(row.get("crc")) is int for row in directory_entries),
            "status": "not_checked_by_model_census",
            "note": "This inventory/census path does not independently validate CPK TOC file CRCs.",
        },
        "companion_read_bytes": companion_read_bytes,
        "status_counts": dict(sorted(status_counts.items())),
        "path_category_counts": dict(sorted(category_counts.items())),
        "model_v19_structurally_validated_count": len(model_rows),
        "fmdl_descriptor_inventory_passed_count": sum(
            row.get("status") == "fmdl_descriptor_inventory_passed" for row in results
        ),
        "skl_structurally_validated_count": sum(
            row.get("status") == "skl_structurally_validated" for row in results
        ),
        "body_skl_bone_count": len(body_skl_names),
        "full_body_rig_coverage_candidate_count": len(body_core_rig_candidates),
        "full_body_rig_coverage_candidates": body_core_rig_candidates,
        "torso_candidate_count": len(torso_candidates),
        "torso_candidates": torso_candidates,
        "entries": results,
        "limitations": [
            "Path-agnostic by extension, but still limited to directory entries in this CPK.",
            "MODEL v19 validation is structural evidence only, not proof of a complete player or production rig.",
            "FMDL entries are inventoried and hashed but not promoted to player models.",
            "No source bytes are modified and no production asset or player identity is assigned.",
        ],
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("cpk", type=Path)
    parser.add_argument("report", type=Path, help="validated cpk_utf_inventory.py JSON report")
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--max-file-mb", type=int, default=128)
    parser.add_argument("--max-total-mb", type=int, default=512)
    parser.add_argument("--max-total-decoded-mb", type=int, default=512)
    parser.add_argument("--body-skl-path", help="explicit validated body.skl CPK path; otherwise require one unique canonical */body/body.skl")
    args = parser.parse_args()
    inventory = json.loads(args.report.read_text(encoding="utf-8"))
    report = census_cpk(
        args.cpk,
        inventory,
        max_file_bytes=args.max_file_mb * 1024 * 1024,
        max_total_bytes=args.max_total_mb * 1024 * 1024,
        max_total_decoded_bytes=args.max_total_decoded_mb * 1024 * 1024,
        body_skl_path=args.body_skl_path,
    )
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(
        json.dumps(report, indent=2, ensure_ascii=False) + "\n",
        encoding="utf-8",
    )
    print(json.dumps({
        "source_cpk": report["source_cpk"],
        "model_asset_candidate_count": report["model_asset_candidate_count"],
        "candidate_decoded_output_bytes": report["candidate_decoded_output_bytes"],
        "body_skl_selection": report["body_skl_selection"],
        "status_counts": report["status_counts"],
        "model_v19_structurally_validated_count": report["model_v19_structurally_validated_count"],
        "fmdl_descriptor_inventory_passed_count": report["fmdl_descriptor_inventory_passed_count"],
        "skl_structurally_validated_count": report["skl_structurally_validated_count"],
        "torso_candidate_count": report["torso_candidate_count"],
    }, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
