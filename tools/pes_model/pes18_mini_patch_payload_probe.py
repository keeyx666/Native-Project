#!/usr/bin/env python3
"""Extract and inspect a bounded set of PES18 payloads from verified MINI patch STFS/CPK layers.

This is a read-only research probe. Every outer ZIP member is CRC-checked by zipfile,
every STFS read checks block SHA-1, and inner CPK containers are pinned by SHA-256.
No payload is copied into Android production assets.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
from pathlib import Path, PurePosixPath
import shutil
import struct
import tempfile
import zipfile

try:
    from .cpk_sparse_utf_inventory import has_usable_cpk_directory, inventory_cpk_reader
    from .crilayla import CrilaylaError, extract_cpk_payload
    from .pes18_release_zip_metadata_inventory import HttpRangeReader, fetch_release_manifest
    from .stfs_cpk_audit import CONTENT_DLC, TITLE_ID, StfsPackage
    from .pes18_x360_database_extract import cpk_content_base
    from .pes2018_wesys_asset_decoder import decode_wesys_payload
    from .pes2018_model_structarray_probe import inspect as inspect_model
    from .pes18_x360_database_extract import cpk_entry_absolute_range
except ImportError:
    from cpk_sparse_utf_inventory import has_usable_cpk_directory, inventory_cpk_reader
    from crilayla import CrilaylaError, extract_cpk_payload
    from pes18_release_zip_metadata_inventory import HttpRangeReader, fetch_release_manifest
    from stfs_cpk_audit import CONTENT_DLC, TITLE_ID, StfsPackage
    from pes18_x360_database_extract import cpk_content_base
    from pes2018_wesys_asset_decoder import decode_wesys_payload
    from pes2018_model_structarray_probe import inspect as inspect_model
    from pes18_x360_database_extract import cpk_entry_absolute_range


RELEASE_ASSET = "MINI.PATCH.PES18.V1.zip"
MIB = 1024 * 1024
MAX_OUTER_STFS_BYTES = 600 * MIB
MAX_EXTRACTED_ENTRY_BYTES = 16 * MIB
MAX_SINGLE_NESTED_CPK_BYTES = 64 * MIB
MAX_TOTAL_NESTED_CPK_BYTES = 384 * MIB

TARGETS = [
    {
        "zip_member": "PATCH/etc",
        "cpk_entry": "common/character1/model/character/body/body.skl",
        "output_name": "etc-body.skl",
        "role": "body-skeleton-candidate",
    },
    {
        "zip_member": "PATCH/kit",
        "cpk_entry": "common/character1/model/character/body/body.skl",
        "output_name": "kit-body.skl",
        "role": "body-skeleton-candidate",
    },
    {
        "zip_member": "PATCH/kit",
        "cpk_entry": "common/character0/model/character/uniform/team/100/100_DEF_1st_realUni.bin",
        "output_name": "kit-team-100-DEF-1st-realUni.bin",
        "role": "uniform-kit-descriptor-sample",
    },
    {
        "zip_member": "PATCH/emblema",
        "cpk_entry": "common/render/symbol/flag/emblem_0100_f.png",
        "output_name": "team-100-emblem-f.png",
        "role": "club-team-flag-sample",
    },
    {
        "zip_member": "PATCH/emblema",
        "cpk_entry": "common/render/symbol/flag/emblem_0101_r.png",
        "output_name": "team-101-emblem-r.png",
        "role": "club-team-flag-sample",
    },
    {
        "zip_member": "PATCH/emblema",
        "cpk_entry": "common/render/symbol/emblemLc/emb_0001.png",
        "output_name": "emblem-0001.png",
        "role": "emblem-lc-payload-sample",
    },
    {
        "zip_member": "PATCH/face",
        "cpk_entry": "common/character0/model/character/face/real/105029/face.xml",
        "output_name": "face-105029.xml",
        "role": "face-model-metadata",
    },
    {
        "zip_member": "PATCH/face",
        "cpk_entry": "common/character0/model/character/face/real/105029/face_high_x360.model",
        "output_name": "face-105029.model",
        "role": "face-mesh-model",
    },
    {
        "zip_member": "PATCH/face",
        "cpk_entry": "common/character0/model/character/face/real/105029/hair_d_x360.model",
        "output_name": "face-105029-hair-d.model",
        "role": "face-hair-model",
    },
    {
        "zip_member": "PATCH/face",
        "cpk_entry": "common/character0/model/character/face/real/105029/hair_high_x360.model",
        "output_name": "face-105029-hair-high.model",
        "role": "face-hair-model",
    },
    {
        "zip_member": "PATCH/face",
        "cpk_entry": "common/character0/model/character/face/real/105029/oral_x360.model",
        "output_name": "face-105029-oral.model",
        "role": "face-oral-model",
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/demo/anime/FoxAnim/FixDemo/Animations/dml_mobH_audi_yell_fence_03.gani",
        "output_name": "demo-dml_mobH_audi_yell_fence_03.gani",
        "role": "demo-animation-clip",
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/demo/anime/FoxAnim/FixDemo/Animations/dml_mobH_audi_yell_southAmerica_08.gani",
        "output_name": "demo-dml_mobH_audi_yell_southAmerica_08.gani",
        "role": "demo-animation-clip",
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/demo/anime/FoxAnim/FixDemo/Animations/dml_mobH_audi_yell_southAmerica_09.gani",
        "output_name": "demo-dml_mobH_audi_yell_southAmerica_09.gani",
        "role": "demo-animation-clip",
    },
    {
        "zip_member": "PATCH/etc",
        "cpk_entry": "common/etc/pesdb/Player.Bin",
        "output_name": "etc-Player.Bin",
        "role": "pesdb-player-candidate",
        "database_logical_key": "Player.bin",
        "record_stride_candidate": 192
    },
    {
        "zip_member": "PATCH/etc",
        "cpk_entry": "common/etc/pesdb/PlayerAssignment.bin",
        "output_name": "etc-PlayerAssignment.bin",
        "role": "pesdb-player-assignment-candidate",
        "database_logical_key": "PlayerAssignment.bin",
        "record_stride_candidate": 16
    },
    {
        "zip_member": "PATCH/etc",
        "cpk_entry": "common/etc/pesdb/SpecialPlayerAssignment.bin",
        "output_name": "etc-SpecialPlayerAssignment.bin",
        "role": "pesdb-special-player-assignment-candidate",
        "database_logical_key": "SpecialPlayerAssignment.bin",
        "record_stride_candidate": 16
    },
    {
        "zip_member": "PATCH/etc",
        "cpk_entry": "common/etc/pesdb/Stadium.bin",
        "output_name": "etc-Stadium.bin",
        "role": "pesdb-stadium-candidate",
        "database_logical_key": "Stadium.bin"
    },
    {
        "zip_member": "PATCH/etc",
        "cpk_entry": "common/etc/pesdb/StadiumOrder.bin",
        "output_name": "etc-StadiumOrder.bin",
        "role": "pesdb-stadium-order-candidate",
        "database_logical_key": "StadiumOrder.bin"
    },
    {
        "zip_member": "PATCH/etc",
        "cpk_entry": "common/etc/pesdb/Team.bin",
        "output_name": "etc-Team.bin",
        "role": "pesdb-team-candidate",
        "database_logical_key": "Team.bin",
        "record_stride_candidate": 1400
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/etc/pesdb/Player.bin",
        "output_name": "dt80-Player.bin",
        "role": "pesdb-player-candidate",
        "database_logical_key": "Player.bin",
        "record_stride_candidate": 192
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/etc/pesdb/PlayerAssignment.bin",
        "output_name": "dt80-PlayerAssignment.bin",
        "role": "pesdb-player-assignment-candidate",
        "database_logical_key": "PlayerAssignment.bin",
        "record_stride_candidate": 16
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/etc/pesdb/SpecialPlayerAssignment.bin",
        "output_name": "dt80-SpecialPlayerAssignment.bin",
        "role": "pesdb-special-player-assignment-candidate",
        "database_logical_key": "SpecialPlayerAssignment.bin",
        "record_stride_candidate": 16
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/etc/pesdb/Stadium.bin",
        "output_name": "dt80-Stadium.bin",
        "role": "pesdb-stadium-candidate",
        "database_logical_key": "Stadium.bin"
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/etc/pesdb/StadiumOrder.bin",
        "output_name": "dt80-StadiumOrder.bin",
        "role": "pesdb-stadium-order-candidate",
        "database_logical_key": "StadiumOrder.bin"
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/etc/pesdb/Team.bin",
        "output_name": "dt80-Team.bin",
        "role": "pesdb-team-candidate",
        "database_logical_key": "Team.bin",
        "record_stride_candidate": 1400
    },
    {
        "zip_member": "PATCH/nicho_fix",
        "cpk_entry": "common/etc/pesdb/Player.bin",
        "output_name": "nicho-fix-Player.bin",
        "role": "pesdb-player-candidate",
        "database_logical_key": "Player.bin",
        "record_stride_candidate": 192
    },
    {
        "zip_member": "PATCH/nicho_fix",
        "cpk_entry": "common/etc/pesdb/Team.bin",
        "output_name": "nicho-fix-Team.bin",
        "role": "pesdb-team-candidate",
        "database_logical_key": "Team.bin",
        "record_stride_candidate": 1400
    },
]

SKELETON_OR_CLIP_SUFFIXES = {".skl", ".ask", ".frig", ".gani", ".mtar", ".mot", ".anm", ".anim", ".motion"}


class ProbeError(ValueError):
    pass


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def probe_candidate_record_stride(payload: bytes, candidate_stride: int | None) -> dict:
    """Report arithmetic fit against a candidate stride without claiming the DB schema is parsed."""
    if candidate_stride is None:
        return {"status": "not_checked_no_confirmed_stride", "payload_bytes": len(payload)}
    if candidate_stride <= 0:
        raise ProbeError("candidate record stride must be positive")
    quotient, remainder = divmod(len(payload), candidate_stride)
    return {
        "status": "exact_stride_multiple" if remainder == 0 else "not_evenly_divisible_raw_payload",
        "payload_bytes": len(payload),
        "candidate_stride_bytes": candidate_stride,
        "whole_records_if_unprefixed": quotient,
        "trailing_bytes_if_unprefixed": remainder,
        "schema_validated": False,
    }


def decode_database_payload(payload: bytes) -> tuple[bytes, dict]:
    """Decode a WESYS database wrapper before any record-stride or table validation."""
    if len(payload) >= 8 and payload[3:8] == b"WESYS":
        decoded, details = decode_wesys_payload(
            payload, max_output_size=MAX_EXTRACTED_ENTRY_BYTES
        )
        if decoded is None:
            raise ProbeError(
                "WESYS database payload could not be decoded: "
                + str(details.get("error") or details.get("status") or "unknown reason")
            )
        return decoded, details
    return payload, {"status": "not_wesys", "format": "raw"}


def decode_cpk_entry(stored: bytes, expected_size: int, *, max_output_bytes: int) -> tuple[bytes, str]:
    """Decode a CPK entry using the project's strict raw/CRILAYLA rules."""
    if expected_size < 0 or expected_size > max_output_bytes:
        raise ProbeError(f"declared extract size {expected_size} exceeds cap {max_output_bytes}")
    try:
        return extract_cpk_payload(
            stored,
            stored_size=len(stored),
            extract_size=expected_size,
            max_output_size=max_output_bytes,
        )
    except CrilaylaError as exc:
        raise ProbeError(str(exc)) from exc


def validate_database_variant_tables(database_payloads: list[dict], output_dir: Path) -> dict:
    """Validate decoded Player/Team tables and, where present, assignment cross-references."""
    try:
        from .pes18_pesdb import (
            parse_player_bin, parse_team_bin, parse_player_assignment_bin,
        )
    except ImportError:
        from pes18_pesdb import (
            parse_player_bin, parse_team_bin, parse_player_assignment_bin,
        )

    grouped: dict[str, dict[str, Path]] = {}
    duplicate_keys: dict[str, list[str]] = {}
    for row in database_payloads:
        member = str(row.get("zip_member") or "")
        logical_key = str(row.get("database_logical_key") or "")
        output_name = str(row.get("output_file") or "")
        if not member or not logical_key or not output_name or Path(output_name).name != output_name:
            continue
        variant = grouped.setdefault(member, {})
        if logical_key in variant:
            duplicate_keys.setdefault(member, []).append(logical_key)
        else:
            variant[logical_key] = output_dir / output_name

    reports: dict[str, dict[str, Any]] = {}
    for member, variant in sorted(grouped.items()):
        row: dict[str, Any] = {
            "status": "partial",
            "available_tables": sorted(variant),
            "duplicate_table_keys": sorted(set(duplicate_keys.get(member, []))),
        }
        try:
            player_path = variant.get("Player.bin")
            team_path = variant.get("Team.bin")
            if player_path is None or team_path is None:
                raise ProbeError("Player.bin and Team.bin are both required for primary schema validation")
            players = parse_player_bin(player_path.read_bytes())
            teams = parse_team_bin(team_path.read_bytes())
            row["player_table"] = {
                key: value for key, value in players.items() if key != "ids"
            }
            row["team_table"] = {
                key: value for key, value in teams.items() if key != "ids"
            }
            assignment_path = variant.get("PlayerAssignment.bin")
            if assignment_path is not None:
                assignments = parse_player_assignment_bin(
                    assignment_path.read_bytes(), players["ids"], teams["ids"]
                )
                row["player_assignment_table"] = assignments
                row["assignment_cross_reference_status"] = "valid"
            else:
                row["assignment_cross_reference_status"] = "not_present_in_this_patch_group"
            row["status"] = (
                "schema_validated"
                if not row["duplicate_table_keys"]
                else "partial_duplicate_table_keys"
            )
        except Exception as exc:
            row["status"] = "schema_validation_failed"
            row["error"] = str(exc)[:1200]
        reports[member] = row

    return {
        "status": "complete" if reports and all(
            row.get("status") in {"schema_validated", "partial_duplicate_table_keys"}
            for row in reports.values()
        ) else "partial",
        "variant_count": len(reports),
        "variants": reports,
        "limitations": [
            "The PES18 Player.bin, Team.bin and PlayerAssignment.bin parsers validate only fields/strides already established by the project.",
            "SpecialPlayerAssignment.bin, Stadium.bin and stadium ordering tables remain separately classified; their record schemas are not inferred here.",
        ],
    }


def probe_payload_signature(payload: bytes) -> dict:
    """Use the shared strict WESYS decoder before classifying a decoded sample."""
    result = {
        "prefix_hex": payload[:16].hex(),
        "wesys_marker_at_offset_3": len(payload) >= 8 and payload[3:8] == b"WESYS",
    }
    if not result["wesys_marker_at_offset_3"]:
        result["classification"] = "unrecognized_header"
        return result

    decoded, details = decode_wesys_payload(payload, max_output_size=16 * MIB)
    result["wesys_decode"] = details
    if decoded is None:
        result["classification"] = "wesys_decode_rejected"
        return result

    stripped = decoded.lstrip()
    if stripped.startswith(b"<materialset"):
        result["classification"] = "wesys_materialset_xml"
    elif stripped.startswith((b"<?xml", b"<")):
        result["classification"] = "wesys_xml_payload"
    else:
        result["classification"] = "wesys_binary_payload"
    result["decoded_size_bytes"] = len(decoded)
    result["decoded_sha256"] = sha256_bytes(decoded)
    result["decoded_prefix_hex"] = decoded[:32].hex()
    return result


def summarize_evidence(results: list[dict]) -> dict:
    """Keep successful extraction execution separate from unresolved source evidence."""
    payload_rows = [
        payload
        for member in results
        for payload in member.get("selected_payloads", [])
    ]
    nested_rows = [
        child
        for member in results
        for child in (member.get("nested_cpk_probe") or {}).get("children", [])
    ]
    face_samples = [
        sample
        for child in nested_rows
        for candidate in child.get("candidates", [])
        for sample in candidate.get("face_model_samples", [])
    ]
    payload_extracted = sum(row.get("status") == "extracted" for row in payload_rows)
    nested_parsed = sum(row.get("status") in {"parsed", "embedded_cpk_parsed"} for row in nested_rows)
    nested_opaque = sum(
        row.get("status") in {"opaque_no_cpk_marker", "opaque_non_cpk_magic"}
        for row in nested_rows
    )
    nested_partial = sum(row.get("status") == "partial" for row in nested_rows)
    nested_failed = sum(row.get("status") in {"failed", "invalid_size"} for row in nested_rows)
    nested_skipped = sum(str(row.get("status", "")).startswith("skipped_") for row in nested_rows)
    nested_incomplete_scan = sum(
        bool(row.get("marker_scan_truncated"))
        or int(row.get("embedded_cpk_partial_count", 0)) > 0
        or (
            int(row.get("marker_count", 0)) > 0
            and int(row.get("embedded_cpk_parsed_count", 0)) == 0
        )
        for row in nested_rows
    )
    unresolved_payloads = len(payload_rows) - payload_extracted
    unresolved_members = sum(row.get("status") != "parsed" for row in results)
    unresolved_face_samples = sum(
        row.get("status") != "model_v19_validated" for row in face_samples
    )
    unresolved_children = (
        nested_opaque + nested_partial + nested_failed + nested_skipped
        + nested_incomplete_scan + unresolved_face_samples
    )
    status = "complete" if not (
        unresolved_payloads or unresolved_members or unresolved_children
    ) else "partial"
    return {
        "status": status,
        "selected_payload_count": len(payload_rows),
        "selected_payload_extracted_count": payload_extracted,
        "selected_payload_unresolved_count": unresolved_payloads,
        "nested_cpk_count": len(nested_rows),
        "nested_cpk_parsed_count": nested_parsed,
        "nested_cpk_opaque_no_marker_count": nested_opaque,
        "nested_cpk_partial_count": nested_partial,
        "nested_cpk_failed_count": nested_failed,
        "nested_cpk_skipped_count": nested_skipped,
        "nested_cpk_incomplete_scan_count": nested_incomplete_scan,
        "face_model_sample_count": len(face_samples),
        "face_model_v19_validated_count": sum(
            row.get("status") == "model_v19_validated" for row in face_samples
        ),
        "face_model_unresolved_count": unresolved_face_samples,
        "unresolved_member_count": unresolved_members,
        "unresolved_nested_cpk_count": unresolved_children,
    }


def summarize_cpk_report(report: dict) -> dict:
    rows = report.get("directory_entries")
    if not isinstance(rows, list):
        raise ProbeError("CPK parser did not return complete directory entries")
    extensions: dict[str, int] = {}
    nested_cpks: list[dict] = []
    skeleton_clips: list[dict] = []
    model_assets: list[dict] = []
    for row in rows:
        path = str(row.get("path", ""))
        suffix = PurePosixPath(path).suffix.lower()
        extensions[suffix or "<no-extension>"] = extensions.get(suffix or "<no-extension>", 0) + 1
        compact = {
            "path": path,
            "file_size": row.get("file_size"),
            "extract_size": row.get("extract_size"),
            "file_offset": row.get("file_offset"),
            "id": row.get("id"),
        }
        if suffix == ".cpk":
            nested_cpks.append(compact)
        if suffix in {".model", ".fmdl", ".skl", ".ask", ".frig"}:
            model_assets.append(compact)
        if suffix in SKELETON_OR_CLIP_SUFFIXES:
            skeleton_clips.append(compact)
    return {
        "directory_entry_count": len(rows),
        "extension_counts": dict(sorted(extensions.items())),
        "nested_cpk_count": len(nested_cpks),
        "nested_cpk_candidates": nested_cpks,
        "model_asset_count": len(model_assets),
        "model_asset_candidates": model_assets,
        "skeleton_clip_count": len(skeleton_clips),
        "skeleton_clip_candidates": skeleton_clips,
        "header_values": report.get("header_values", {}),
        "tables": report.get("tables", []),
        "directory_table_validation": report.get("directory_table_validation", {}),
        "packets": report.get("packets", []),
        "limitations": report.get("limitations", []),
        "usable_directory": has_usable_cpk_directory(report),
    }


FACE_MODEL_SAMPLE_NAMES = frozenset({
    "face_high_x360.model",
    "hair_d_x360.model",
    "hair_high_x360.model",
    "oral_x360.model",
})
MAX_FACE_MODEL_SAMPLE_BYTES = 32 * MIB
MAX_FACE_MODEL_SAMPLE_TOTAL_BYTES = 256 * MIB


def _extract_face_model_samples(
    candidate_payload: bytes,
    child_report: dict,
    *,
    child_path: str,
    source_package: str,
    marker_offset: int,
    output_dir: Path,
    remaining_budget_bytes: int,
) -> tuple[list[dict], int]:
    child_rel = PurePosixPath(child_path)
    player_id = child_rel.stem
    if (
        child_rel.parent.as_posix() != "common/character0/model/character/face/real"
        or not player_id.isdigit()
    ):
        return [], 0
    header = child_report.get("header_values")
    rows = child_report.get("directory_entries")
    if not isinstance(header, dict) or not isinstance(rows, list):
        return [{"status": "rejected", "reason": "missing validated CPK header or directory rows"}], 0
    output_dir.mkdir(parents=True, exist_ok=True)
    results = []
    consumed = 0
    for row in rows:
        rel = str(row.get("path", ""))
        name = PurePosixPath(rel).name
        if name not in FACE_MODEL_SAMPLE_NAMES:
            continue
        stored_size = row.get("file_size")
        extract_size = row.get("extract_size")
        if not isinstance(stored_size, int) or not isinstance(extract_size, int):
            results.append({"path": rel, "status": "invalid_size_metadata"})
            continue
        if stored_size <= 0 or extract_size <= 0:
            results.append({"path": rel, "status": "empty_placeholder"})
            continue
        if stored_size > MAX_FACE_MODEL_SAMPLE_BYTES or extract_size > MAX_FACE_MODEL_SAMPLE_BYTES:
            results.append({"path": rel, "status": "skipped_single_file_limit"})
            continue
        charge = max(stored_size, extract_size)
        if consumed + charge > remaining_budget_bytes:
            results.append({"path": rel, "status": "skipped_sample_budget"})
            continue
        try:
            absolute, checked_stored, checked_extract = cpk_entry_absolute_range(
                header, row, len(candidate_payload)
            )
            if checked_stored != stored_size or checked_extract != extract_size:
                raise ProbeError("child CPK range validator disagrees with TOC sizes")
            stored = candidate_payload[absolute:absolute + stored_size]
            if len(stored) != stored_size:
                raise ProbeError("short read for face model entry")
            cpk_decoded, cpk_codec = decode_cpk_entry(
                stored, extract_size, max_output_bytes=MAX_FACE_MODEL_SAMPLE_BYTES
            )
            wesys_decoded, wesys_details = decode_wesys_payload(
                cpk_decoded, max_output_size=MAX_FACE_MODEL_SAMPLE_BYTES
            )
            row_result = {
                "path": rel,
                "status": "extracted",
                "player_id": player_id,
                "source_package": source_package,
                "embedded_cpk_marker_offset": marker_offset,
                "file_size": stored_size,
                "extract_size": extract_size,
                "absolute_offset": absolute,
                "cpk_codec": cpk_codec,
                "stored_sha256": sha256_bytes(stored),
                "cpk_decoded_sha256": sha256_bytes(cpk_decoded),
                "wesys": wesys_details,
            }
            if wesys_decoded is None:
                row_result["status"] = "wesys_decode_rejected"
                row_result["error"] = wesys_details.get("error")
                results.append(row_result)
                consumed += charge
                continue
            sample_path = output_dir / f"{source_package}-{player_id}-{marker_offset:x}-{name}"
            sample_path.write_bytes(wesys_decoded)
            row_result["decoded_sha256"] = sha256_bytes(wesys_decoded)
            row_result["decoded_size"] = len(wesys_decoded)
            row_result["output_file"] = sample_path.name
            try:
                model = inspect_model(
                    sample_path,
                    include_buffers=False,
                    allow_incomplete_skinning=True,
                )
                row_result["model_validation"] = {
                    "validated": model.get("validated"),
                    "model_version": model.get("model_version"),
                    "bone_name_count": model.get("bone_name_count"),
                    "bone_names": model.get("bone_names", []),
                    "geometry_count": model.get("geometry_count"),
                    "mesh_count": model.get("mesh_count"),
                    "geometries": [
                        {
                            "vertex_count": item.get("vertex_count"),
                            "triangle_count": item.get("triangle_count"),
                            "skinning_present": item.get("skinning_present"),
                            "skinning_descriptor_status": item.get("skinning_descriptor_status"),
                            "weight_sum_min": item.get("weight_sum_min"),
                            "weight_sum_max": item.get("weight_sum_max"),
                        }
                        for item in model.get("geometries", [])
                    ],
                }
                row_result["status"] = "model_v19_validated"
            except (OSError, ValueError, struct.error) as exc:
                row_result["status"] = "wesys_decoded_model_rejected"
                row_result["model_error"] = str(exc)[:700]
            results.append(row_result)
            consumed += charge
        except (OSError, ValueError, RuntimeError, ProbeError) as exc:
            results.append({"path": rel, "status": "failed", "error": str(exc)[:700]})
            consumed += charge
    return results, consumed


MAX_CPK_MARKERS_PER_CHILD = 256


def _embedded_cpk_candidates(
    payload: bytes,
    *,
    display_name: str,
    sample_output_dir: Path | None = None,
    sample_budget_bytes: int = MAX_FACE_MODEL_SAMPLE_TOTAL_BYTES,
) -> dict:
    """Find CPK signatures inside one exact child-entry boundary and validate each TOC."""
    offsets = []
    cursor = 0
    while len(offsets) < MAX_CPK_MARKERS_PER_CHILD:
        marker = payload.find(b"CPK ", cursor)
        if marker < 0:
            break
        offsets.append(marker)
        cursor = marker + 4

    candidates = []
    for marker_offset in offsets:
        candidate_payload = payload[marker_offset:]
        candidate_size = len(candidate_payload)

        def read_at(offset: int, length: int, data=candidate_payload) -> bytes:
            if offset < 0 or length < 0 or offset + length > len(data):
                raise ProbeError(
                    f"embedded CPK read out of bounds: offset={offset}, length={length}, size={len(data)}"
                )
            return data[offset:offset + length]

        item = {
            "marker_offset": marker_offset,
            "candidate_size": candidate_size,
            "candidate_sha256": sha256_bytes(candidate_payload),
        }
        try:
            report = inventory_cpk_reader(
                read_at,
                candidate_size,
                f"{display_name}+0x{marker_offset:x}",
            )
            summary = summarize_cpk_report(report)
            item.update({
                "status": "parsed" if summary["usable_directory"] else "partial",
                "header_values": summary.get("header_values"),
                "directory_entry_count": summary["directory_entry_count"],
                "extension_counts": summary["extension_counts"],
                "nested_cpk_count": summary["nested_cpk_count"],
                "model_asset_count": summary["model_asset_count"],
                "model_asset_candidates": summary["model_asset_candidates"],
                "skeleton_clip_count": summary["skeleton_clip_count"],
                "skeleton_clip_candidates": summary["skeleton_clip_candidates"],
                "directory_table_validation": summary.get("directory_table_validation"),
                "packets": summary.get("packets"),
                "limitations": summary.get("limitations"),
            })
            child_path = display_name.rsplit("!/", 1)[-1]
            if (
                summary["usable_directory"]
                and sample_output_dir is not None
                and PurePosixPath(child_path).parent.as_posix()
                == "common/character0/model/character/face/real"
                and PurePosixPath(child_path).stem.isdigit()
            ):
                sample_rows, sample_bytes = _extract_face_model_samples(
                    candidate_payload,
                    report,
                    child_path=child_path,
                    source_package=display_name.split("::", 1)[0].rsplit("/", 1)[-1],
                    marker_offset=marker_offset,
                    output_dir=sample_output_dir,
                    remaining_budget_bytes=sample_budget_bytes,
                )
                item["face_model_samples"] = sample_rows
                item["face_model_sample_bytes_charged"] = sample_bytes
        except (OSError, ValueError, RuntimeError, ProbeError) as exc:
            item.update({"status": "rejected", "error": str(exc)[:700]})
        candidates.append(item)

    return {
        "marker_count": len(offsets),
        "marker_scan_truncated": len(offsets) == MAX_CPK_MARKERS_PER_CHILD,
        "marker_offsets": offsets,
        "embedded_cpk_parsed_count": sum(row["status"] == "parsed" for row in candidates),
        "embedded_cpk_partial_count": sum(row["status"] == "partial" for row in candidates),
        "embedded_cpk_rejected_count": sum(row["status"] == "rejected" for row in candidates),
        "candidates": candidates,
    }


def inspect_nested_cpks(
    parent_read_at,
    parent_rows: list[dict],
    *,
    display_name: str,
    total_budget: int = MAX_TOTAL_NESTED_CPK_BYTES,
    sample_output_dir: Path | None = None,
) -> dict:
    """Inspect bounded .cpk entries, including CPK headers embedded after a prefix."""
    result = []
    budget_used = 0
    stored_bytes_read = 0
    sample_bytes_used = 0
    for row in parent_rows:
        path = str(row.get("path", ""))
        if PurePosixPath(path).suffix.lower() != ".cpk":
            continue
        stored_size = int(row.get("file_size") or 0)
        extract_size = int(row.get("extract_size") or stored_size)
        offset = int(row.get("file_offset") or 0)
        base = {
            "path": path,
            "stored_size": stored_size,
            "extract_size": extract_size,
            "file_offset": offset,
        }
        if stored_size <= 0 or extract_size <= 0:
            result.append({**base, "status": "invalid_size"})
            continue
        if stored_size > MAX_SINGLE_NESTED_CPK_BYTES or extract_size > MAX_SINGLE_NESTED_CPK_BYTES:
            result.append({**base, "status": "skipped_single_nested_cpk_limit"})
            continue
        budget_charge = max(stored_size, extract_size)
        if budget_used + budget_charge > total_budget:
            result.append({
                **base,
                "status": "skipped_nested_cpk_budget",
                "budget_charge_bytes": budget_charge,
            })
            continue
        stored = parent_read_at(offset, stored_size)
        budget_used += budget_charge
        stored_bytes_read += stored_size
        try:
            payload, codec = decode_cpk_entry(
                stored, extract_size, max_output_bytes=MAX_SINGLE_NESTED_CPK_BYTES
            )
            embedded = _embedded_cpk_candidates(
                payload,
                display_name=f"{display_name}!/{path}",
                sample_output_dir=sample_output_dir,
                sample_budget_bytes=max(0, MAX_FACE_MODEL_SAMPLE_TOTAL_BYTES - sample_bytes_used),
            )
            child_sample_bytes = sum(
                int(candidate.get("face_model_sample_bytes_charged", 0))
                for candidate in embedded.get("candidates", [])
            )
            sample_bytes_used += child_sample_bytes
            if embedded["embedded_cpk_parsed_count"]:
                status = "embedded_cpk_parsed"
            elif embedded["marker_count"]:
                status = "partial"
            else:
                status = "opaque_no_cpk_marker"
            result.append({
                **base,
                "status": status,
                "codec": codec,
                "payload_sha256": sha256_bytes(payload),
                "payload_prefix_hex": payload[:32].hex(),
                **embedded,
                "face_model_sample_bytes_charged": child_sample_bytes,
            })
        except (OSError, ValueError, RuntimeError, ProbeError) as exc:
            result.append({**base, "status": "failed", "error": str(exc)[:700]})
    return {
        "nested_cpk_count": len(result),
        "nested_cpk_parsed_count": sum(row["status"] == "embedded_cpk_parsed" for row in result),
        "nested_cpk_partial_count": sum(row["status"] == "partial" for row in result),
        "nested_cpk_failed_count": sum(row["status"] in {"failed", "invalid_size"} for row in result),
        "nested_cpk_skipped_count": sum(str(row["status"]).startswith("skipped_") for row in result),
        "nested_cpk_opaque_no_marker_count": sum(row["status"] == "opaque_no_cpk_marker" for row in result),
        "embedded_cpk_marker_total": sum(row.get("marker_count", 0) for row in result),
        "embedded_cpk_parsed_total": sum(row.get("embedded_cpk_parsed_count", 0) for row in result),
        "embedded_cpk_partial_total": sum(row.get("embedded_cpk_partial_count", 0) for row in result),
        "embedded_cpk_rejected_total": sum(row.get("embedded_cpk_rejected_count", 0) for row in result),
        "stored_bytes_read": stored_bytes_read,
        "budget_bytes_charged": budget_used,
        "face_model_sample_bytes_charged": sample_bytes_used,
        "face_model_sample_count": sum(
            len(candidate.get("face_model_samples", []))
            for child in result
            for candidate in child.get("candidates", [])
        ),
        "face_model_v19_validated_count": sum(
            sample.get("status") == "model_v19_validated"
            for child in result
            for candidate in child.get("candidates", [])
            for sample in candidate.get("face_model_samples", [])
        ),
        "face_model_unresolved_count": sum(
            sample.get("status") != "model_v19_validated"
            for child in result
            for candidate in child.get("candidates", [])
            for sample in candidate.get("face_model_samples", [])
        ),
        "children": result,
    }


def _inner_cpk_entry_reader(package, inner_entry: dict, inner_size: int, header_values: dict):
    """Read a TOC FileOffset relative to the CPK content base, with file bounds."""
    content_base = cpk_content_base(header_values, inner_size)

    def read_at(offset: int, length: int) -> bytes:
        if offset < 0 or length < 0:
            raise ProbeError("inner CPK entry range has a negative offset or length")
        absolute_offset = content_base + offset
        if absolute_offset + length > inner_size:
            raise ProbeError(
                "content-base-adjusted inner CPK entry range is outside declared bounds"
            )
        return package.read_entry_range(inner_entry, absolute_offset, length)

    return read_at, content_base


def probe_one_stfs_member(archive: zipfile.ZipFile, info: zipfile.ZipInfo, output_dir: Path) -> dict:
    if info.flag_bits & 0x1:
        raise ProbeError(f"encrypted ZIP member is not supported: {info.filename}")
    if info.file_size <= 0 or info.file_size > MAX_OUTER_STFS_BYTES:
        raise ProbeError(f"outer STFS size outside limits: {info.file_size}")
    output_dir.mkdir(parents=True, exist_ok=True)

    with tempfile.TemporaryDirectory(prefix="keeyx-mini-patch-stfs-") as scratch:
        stfs_path = Path(scratch) / "selected.stfs"
        outer_sha = hashlib.sha256()
        written = 0
        with archive.open(info, "r") as source, stfs_path.open("wb") as sink:
            while True:
                chunk = source.read(1024 * 1024)
                if not chunk:
                    break
                written += len(chunk)
                if written > info.file_size or written > MAX_OUTER_STFS_BYTES:
                    raise ProbeError("decompressed STFS member exceeded declared size or limit")
                outer_sha.update(chunk)
                sink.write(chunk)
        if written != info.file_size:
            raise ProbeError(f"short STFS extraction: {written}/{info.file_size}")

        with StfsPackage(stfs_path) as package:
            if package.title_id != TITLE_ID:
                raise ProbeError(f"wrong PES18 title ID 0x{package.title_id:08X}")
            if package.content_type != CONTENT_DLC:
                raise ProbeError(f"unexpected STFS content type 0x{package.content_type:X}")
            if package.layout != "persistent":
                raise ProbeError(f"unexpected STFS layout {package.layout}")
            files = [entry for entry in package.entries if not entry.get("directory")]
            inner_cpks = [
                entry for entry in files
                if str(entry.get("name", "")).lower().endswith(".cpk")
            ]
            if len(inner_cpks) != 1:
                raise ProbeError(f"expected one inner CPK, found {len(inner_cpks)}")
            inner = inner_cpks[0]
            inner_size = int(inner.get("size", 0))
            if inner_size <= 0:
                raise ProbeError("inner CPK is empty")
            inner_hash = package.hash_entry(inner)
            inner_name = str(inner["name"])

            def read_inner_cpk_at(offset: int, length: int) -> bytes:
                if offset < 0 or length < 0 or offset + length > inner_size:
                    raise ProbeError("raw inner CPK range is outside declared bounds")
                return package.read_entry_range(inner, offset, length)

            cpk_report = inventory_cpk_reader(
                read_inner_cpk_at, inner_size, inner_name
            )
            if not has_usable_cpk_directory(cpk_report):
                raise ProbeError("inner CPK does not have a usable directory schema")
            summary = summarize_cpk_report(cpk_report)
            parent_header = cpk_report.get("header_values")
            if not isinstance(parent_header, dict):
                raise ProbeError("inner CPK report has no validated header values")
            read_inner_entry_at, content_base = _inner_cpk_entry_reader(
                package, inner, inner_size, parent_header
            )
            selected = [
                target for target in TARGETS
                if target["zip_member"] == info.filename
            ]
            extracted = []
            for target in selected:
                matches = [
                    row for row in cpk_report["directory_entries"]
                    if str(row.get("path", "")) == target["cpk_entry"]
                ]
                if len(matches) != 1:
                    extracted.append({
                        **target,
                        "status": "missing" if not matches else "duplicate_path",
                        "match_count": len(matches),
                    })
                    continue
                row = matches[0]
                stored_size = int(row.get("file_size") or 0)
                extract_size = int(row.get("extract_size") or stored_size)
                offset = int(row.get("file_offset") or 0)
                if stored_size <= 0 or stored_size > MAX_EXTRACTED_ENTRY_BYTES:
                    extracted.append({**target, "status": "skipped_stored_size_limit", "stored_size": stored_size})
                    continue
                if extract_size > MAX_EXTRACTED_ENTRY_BYTES:
                    extracted.append({**target, "status": "skipped_extract_size_limit", "extract_size": extract_size})
                    continue
                stored = read_inner_entry_at(offset, stored_size)
                if len(stored) != stored_size:
                    raise ProbeError(f"short CPK entry read for {target['cpk_entry']}")
                try:
                    payload, codec = decode_cpk_entry(
                        stored, extract_size, max_output_bytes=MAX_EXTRACTED_ENTRY_BYTES
                    )
                except ProbeError as exc:
                    extracted.append({
                        **target,
                        "status": "decode_failed",
                        "stored_size": stored_size,
                        "extract_size": extract_size,
                        "stored_sha256": sha256_bytes(stored),
                        "stored_prefix_hex": stored[:32].hex(),
                        "stored_suffix_hex": stored[-16:].hex(),
                        "error": str(exc),
                    })
                    continue
                output_name = str(target["output_name"])
                if Path(output_name).name != output_name:
                    raise ProbeError("unsafe output filename in built-in target")
                is_database = str(target.get("role", "")).startswith("pesdb-")
                database_payload = payload
                wesys_info = {"status": "not_applicable", "format": "not_database"}
                if is_database:
                    database_payload, wesys_info = decode_database_payload(payload)
                target_path = output_dir / output_name
                target_path.write_bytes(database_payload)
                extracted.append({
                    **target,
                    "status": "extracted",
                    "file_offset": offset,
                    "stored_size": stored_size,
                    "extract_size": extract_size,
                    "codec": codec,
                    "stored_sha256": sha256_bytes(stored),
                    "payload_sha256": sha256_bytes(payload),
                    "database_payload_bytes": len(database_payload) if is_database else None,
                    "database_payload_sha256": sha256_bytes(database_payload) if is_database else None,
                    "wesys_decode": wesys_info if is_database else None,
                    "format_probe": probe_payload_signature(payload),
                    "record_stride_probe": probe_candidate_record_stride(
                        database_payload, target.get("record_stride_candidate")
                    ) if is_database else None,
                    "output_file": output_name,
                })

            nested = inspect_nested_cpks(
                read_inner_entry_at,
                cpk_report["directory_entries"],
                display_name=f"{info.filename}::{inner_name}",
                sample_output_dir=output_dir / "face-model-samples",
            )
            return {
                "status": "parsed",
                "zip_member": info.filename,
                "zip_member_size": info.file_size,
                "zip_crc32": f"{info.CRC:08x}",
                "zip_crc_verified": True,
                "outer_stfs_sha256": outer_sha.hexdigest(),
                "stfs_magic": package.magic,
                "stfs_title_id": f"0x{package.title_id:08X}",
                "stfs_content_type": package.content_type,
                "stfs_layout": package.layout,
                "stfs_display_name": package.display_name,
                "inner_cpk_name": inner_name,
                "inner_cpk_size": inner_size,
                "inner_cpk_sha256": inner_hash["sha256"],
                "inner_cpk_crc32": inner_hash["crc32"],
                "inner_cpk_blocks_verified": inner_hash["blocks_read"],
                "cpk_header_values": parent_header,
                "cpk_content_base": content_base,
                **summary,
                "selected_payloads": extracted,
                "nested_cpk_probe": nested,
            }


def build_probe(output_dir: Path, output_report: Path) -> dict:
    manifest = fetch_release_manifest()
    assets = [
        item for item in manifest.get("assets", [])
        if isinstance(item, dict) and item.get("name") == RELEASE_ASSET
    ]
    if len(assets) != 1:
        raise ProbeError(f"expected one release asset {RELEASE_ASSET}, found {len(assets)}")
    asset = assets[0]
    asset_size = int(asset["size"])
    asset_url = str(asset["browser_download_url"])
    asset_digest = str(asset.get("digest") or "")
    selected_members = {target["zip_member"] for target in TARGETS}

    reader = HttpRangeReader(asset_url, asset_size)
    try:
        with zipfile.ZipFile(reader) as archive:
            results = []
            for member_name in sorted(selected_members):
                matches = [info for info in archive.infolist() if info.filename == member_name and not info.is_dir()]
                if len(matches) != 1:
                    results.append({
                        "zip_member": member_name,
                        "status": "missing" if not matches else "duplicate_member",
                        "match_count": len(matches),
                    })
                    continue
                try:
                    results.append(probe_one_stfs_member(archive, matches[0], output_dir))
                except (OSError, ValueError, RuntimeError, zipfile.BadZipFile, ProbeError) as exc:
                    results.append({
                        "zip_member": member_name,
                        "status": "failed",
                        "error": str(exc),
                    })
        evidence = summarize_evidence(results)
        database_payloads = [
            payload
            for member in results
            for payload in member.get("selected_payloads", [])
            if str(payload.get("role", "")).startswith("pesdb-")
        ]
        database_groups: dict[str, list[dict]] = {}
        for payload in database_payloads:
            logical_key = str(payload.get("database_logical_key") or payload.get("cpk_entry"))
            database_groups.setdefault(logical_key, []).append({
                "zip_member": payload.get("zip_member"),
                "cpk_entry": payload.get("cpk_entry"),
                "status": payload.get("status"),
                "cpk_payload_sha256": payload.get("payload_sha256"),
                "database_payload_sha256": payload.get("database_payload_sha256"),
                "cpk_extract_size": payload.get("extract_size"),
                "payload_bytes": payload.get("database_payload_bytes"),
                "wesys_decode": payload.get("wesys_decode"),
                "record_stride_probe": payload.get("record_stride_probe"),
                "output_file": payload.get("output_file"),
            })
        database_variant_comparison = {
            key: {
                "variants": rows,
                "unique_payload_hash_count": len({
                    row.get("database_payload_sha256")
                    for row in rows if row.get("database_payload_sha256")
                }),
                "identical_across_all_extracted_variants": (
                    len({
                        row.get("database_payload_sha256")
                        for row in rows if row.get("database_payload_sha256")
                    }) == 1
                    and all(row.get("status") == "extracted" for row in rows)
                ),
            }
            for key, rows in sorted(database_groups.items())
        }
        database_schema_validation = validate_database_variant_tables(
            database_payloads, output_dir
        )
        report = {
            "format": "keeyx-pes18-mini-patch-payload-probe-v1",
            "status": evidence["status"],
            "execution_status": "complete",
            "evidence_summary": evidence,
            "database_payload_count": len(database_payloads),
            "database_payloads": database_payloads,
            "database_variant_comparison": database_variant_comparison,
            "database_schema_validation": database_schema_validation,
            "source_asset": RELEASE_ASSET,
            "release_tag": manifest.get("tag_name"),
            "release_asset_size": asset_size,
            "release_asset_digest": asset_digest,
            "release_asset_provenance": "User-provided GitHub release overlay; not proven to be the original retail base-game dt13_x36 or base CPK set.",
            "http_range_requests": reader.request_count,
            "http_metadata_bytes_fetched": reader.bytes_requested,
            "selected_stfs_members": results,
            "limitations": [
                "ZIP CRC is verified while each selected STFS member is fully streamed.",
                "STFS data-block SHA-1 is checked by the independent STFS reader for every requested range.",
                "Inner CPK SHA-256/CRC32 is recomputed before selected entries are read.",
                "Only the built-in bounded payload list and bounded nested .cpk children are extracted/inspected.",
                "Entries named .cpk without a CPK header are reported as opaque; encryption or codec is not inferred.",
                "Database-role payloads are WESYS-decoded before record-stride checks and are written decoded; non-database samples retain their CPK-extracted bytes.",
                "Demo GANI files remain classified as demo clips and are not treated as player-face animation.",
                "No payload from this probe is installed into Android production assets.",
            ],
        }
    finally:
        reader.close()

    output_report.parent.mkdir(parents=True, exist_ok=True)
    output_report.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return report


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--output-dir", type=Path, required=True)
    parser.add_argument("--output-report", type=Path, required=True)
    args = parser.parse_args()
    try:
        report = build_probe(args.output_dir, args.output_report)
    except Exception as exc:
        report = {
            "format": "keeyx-pes18-mini-patch-payload-probe-v1",
            "status": "rejected",
            "execution_status": "rejected",
            "error": str(exc),
        }
        args.output_report.parent.mkdir(parents=True, exist_ok=True)
        args.output_report.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        print(json.dumps(report))
        return 2
    summary = []
    for row in report.get("selected_stfs_members", []):
        summary.append({
            "zip_member": row.get("zip_member"),
            "status": row.get("status"),
            "inner_cpk_sha256": row.get("inner_cpk_sha256"),
            "directory_entry_count": row.get("directory_entry_count"),
            "selected_payload_statuses": [item.get("status") for item in row.get("selected_payloads", [])],
            "nested_cpk_count": (row.get("nested_cpk_probe") or {}).get("nested_cpk_count"),
            "nested_cpk_parsed": (row.get("nested_cpk_probe") or {}).get("nested_cpk_parsed_count"),
            "nested_cpk_partial": (row.get("nested_cpk_probe") or {}).get("nested_cpk_partial_count"),
            "nested_cpk_failed": (row.get("nested_cpk_probe") or {}).get("nested_cpk_failed_count"),
        })
    print(json.dumps({
        "status": report["status"],
        "execution_status": report.get("execution_status"),
        "evidence_summary": report.get("evidence_summary"),
        "release_tag": report.get("release_tag"),
        "selected_member_count": len(report.get("selected_stfs_members", [])),
        "selected_members": summary,
        "output_report": str(args.output_report),
        "output_dir": str(args.output_dir),
    }, ensure_ascii=False))
    return 0 if report.get("execution_status") == "complete" else 2


if __name__ == "__main__":
    raise SystemExit(main())

        "output_name": "emblem-0001.png",
        "role": "club-emblem-payload-sample",
    },
    {
        "zip_member": "PATCH/face",
        "cpk_entry": "common/character0/model/character/face/real/105029/face.xml",
        "output_name": "face-105029.xml",
        "role": "face-model-metadata",
    },
    {
        "zip_member": "PATCH/face",
        "cpk_entry": "common/character0/model/character/face/real/105029/face_high_x360.model",
        "output_name": "face-105029.model",
        "role": "face-mesh-model",
    },
    {
        "zip_member": "PATCH/face",
        "cpk_entry": "common/character0/model/character/face/real/105029/hair_d_x360.model",
        "output_name": "face-105029-hair-d.model",
        "role": "face-hair-model",
    },
    {
        "zip_member": "PATCH/face",
        "cpk_entry": "common/character0/model/character/face/real/105029/hair_high_x360.model",
        "output_name": "face-105029-hair-high.model",
        "role": "face-hair-model",
    },
    {
        "zip_member": "PATCH/face",
        "cpk_entry": "common/character0/model/character/face/real/105029/oral_x360.model",
        "output_name": "face-105029-oral.model",
        "role": "face-oral-model",
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/demo/anime/FoxAnim/FixDemo/Animations/dml_mobH_audi_yell_fence_03.gani",
        "output_name": "demo-dml_mobH_audi_yell_fence_03.gani",
        "role": "demo-animation-clip",
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/demo/anime/FoxAnim/FixDemo/Animations/dml_mobH_audi_yell_southAmerica_08.gani",
        "output_name": "demo-dml_mobH_audi_yell_southAmerica_08.gani",
        "role": "demo-animation-clip",
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/demo/anime/FoxAnim/FixDemo/Animations/dml_mobH_audi_yell_southAmerica_09.gani",
        "output_name": "demo-dml_mobH_audi_yell_southAmerica_09.gani",
        "role": "demo-animation-clip",
    },
    {
        "zip_member": "PATCH/etc",
        "cpk_entry": "common/etc/pesdb/Player.Bin",
        "output_name": "etc-Player.Bin",
        "role": "pesdb-player-candidate",
        "database_logical_key": "Player.bin",
        "record_stride_candidate": 192
    },
    {
        "zip_member": "PATCH/etc",
        "cpk_entry": "common/etc/pesdb/PlayerAssignment.bin",
        "output_name": "etc-PlayerAssignment.bin",
        "role": "pesdb-player-assignment-candidate",
        "database_logical_key": "PlayerAssignment.bin",
        "record_stride_candidate": 16
    },
    {
        "zip_member": "PATCH/etc",
        "cpk_entry": "common/etc/pesdb/SpecialPlayerAssignment.bin",
        "output_name": "etc-SpecialPlayerAssignment.bin",
        "role": "pesdb-special-player-assignment-candidate",
        "database_logical_key": "SpecialPlayerAssignment.bin",
        "record_stride_candidate": 16
    },
    {
        "zip_member": "PATCH/etc",
        "cpk_entry": "common/etc/pesdb/Stadium.bin",
        "output_name": "etc-Stadium.bin",
        "role": "pesdb-stadium-candidate",
        "database_logical_key": "Stadium.bin"
    },
    {
        "zip_member": "PATCH/etc",
        "cpk_entry": "common/etc/pesdb/StadiumOrder.bin",
        "output_name": "etc-StadiumOrder.bin",
        "role": "pesdb-stadium-order-candidate",
        "database_logical_key": "StadiumOrder.bin"
    },
    {
        "zip_member": "PATCH/etc",
        "cpk_entry": "common/etc/pesdb/Team.bin",
        "output_name": "etc-Team.bin",
        "role": "pesdb-team-candidate",
        "database_logical_key": "Team.bin",
        "record_stride_candidate": 1400
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/etc/pesdb/Player.bin",
        "output_name": "dt80-Player.bin",
        "role": "pesdb-player-candidate",
        "database_logical_key": "Player.bin",
        "record_stride_candidate": 192
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/etc/pesdb/PlayerAssignment.bin",
        "output_name": "dt80-PlayerAssignment.bin",
        "role": "pesdb-player-assignment-candidate",
        "database_logical_key": "PlayerAssignment.bin",
        "record_stride_candidate": 16
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/etc/pesdb/SpecialPlayerAssignment.bin",
        "output_name": "dt80-SpecialPlayerAssignment.bin",
        "role": "pesdb-special-player-assignment-candidate",
        "database_logical_key": "SpecialPlayerAssignment.bin",
        "record_stride_candidate": 16
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/etc/pesdb/Stadium.bin",
        "output_name": "dt80-Stadium.bin",
        "role": "pesdb-stadium-candidate",
        "database_logical_key": "Stadium.bin"
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/etc/pesdb/StadiumOrder.bin",
        "output_name": "dt80-StadiumOrder.bin",
        "role": "pesdb-stadium-order-candidate",
        "database_logical_key": "StadiumOrder.bin"
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/etc/pesdb/Team.bin",
        "output_name": "dt80-Team.bin",
        "role": "pesdb-team-candidate",
        "database_logical_key": "Team.bin",
        "record_stride_candidate": 1400
    },
    {
        "zip_member": "PATCH/nicho_fix",
        "cpk_entry": "common/etc/pesdb/Player.bin",
        "output_name": "nicho-fix-Player.bin",
        "role": "pesdb-player-candidate",
        "database_logical_key": "Player.bin",
        "record_stride_candidate": 192
    },
    {
        "zip_member": "PATCH/nicho_fix",
        "cpk_entry": "common/etc/pesdb/Team.bin",
        "output_name": "nicho-fix-Team.bin",
        "role": "pesdb-team-candidate",
        "database_logical_key": "Team.bin",
        "record_stride_candidate": 1400
    },
]

SKELETON_OR_CLIP_SUFFIXES = {".skl", ".ask", ".frig", ".gani", ".mtar", ".mot", ".anm", ".anim", ".motion"}


class ProbeError(ValueError):
    pass


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def probe_candidate_record_stride(payload: bytes, candidate_stride: int | None) -> dict:
    """Report arithmetic fit against a candidate stride without claiming the DB schema is parsed."""
    if candidate_stride is None:
        return {"status": "not_checked_no_confirmed_stride", "payload_bytes": len(payload)}
    if candidate_stride <= 0:
        raise ProbeError("candidate record stride must be positive")
    quotient, remainder = divmod(len(payload), candidate_stride)
    return {
        "status": "exact_stride_multiple" if remainder == 0 else "not_evenly_divisible_raw_payload",
        "payload_bytes": len(payload),
        "candidate_stride_bytes": candidate_stride,
        "whole_records_if_unprefixed": quotient,
        "trailing_bytes_if_unprefixed": remainder,
        "schema_validated": False,
    }


def decode_database_payload(payload: bytes) -> tuple[bytes, dict]:
    """Decode a WESYS database wrapper before any record-stride or table validation."""
    if len(payload) >= 8 and payload[3:8] == b"WESYS":
        decoded, details = decode_wesys_payload(
            payload, max_output_size=MAX_EXTRACTED_ENTRY_BYTES
        )
        if decoded is None:
            raise ProbeError(
                "WESYS database payload could not be decoded: "
                + str(details.get("error") or details.get("status") or "unknown reason")
            )
        return decoded, details
    return payload, {"status": "not_wesys", "format": "raw"}


def decode_cpk_entry(stored: bytes, expected_size: int, *, max_output_bytes: int) -> tuple[bytes, str]:
    """Decode a CPK entry using the project's strict raw/CRILAYLA rules."""
    if expected_size < 0 or expected_size > max_output_bytes:
        raise ProbeError(f"declared extract size {expected_size} exceeds cap {max_output_bytes}")
    try:
        return extract_cpk_payload(
            stored,
            stored_size=len(stored),
            extract_size=expected_size,
            max_output_size=max_output_bytes,
        )
    except CrilaylaError as exc:
        raise ProbeError(str(exc)) from exc


def validate_database_variant_tables(database_payloads: list[dict], output_dir: Path) -> dict:
    """Validate decoded Player/Team tables and, where present, assignment cross-references."""
    try:
        from .pes18_pesdb import (
            parse_player_bin, parse_team_bin, parse_player_assignment_bin,
        )
    except ImportError:
        from pes18_pesdb import (
            parse_player_bin, parse_team_bin, parse_player_assignment_bin,
        )

    grouped: dict[str, dict[str, Path]] = {}
    duplicate_keys: dict[str, list[str]] = {}
    for row in database_payloads:
        member = str(row.get("zip_member") or "")
        logical_key = str(row.get("database_logical_key") or "")
        output_name = str(row.get("output_file") or "")
        if not member or not logical_key or not output_name or Path(output_name).name != output_name:
            continue
        variant = grouped.setdefault(member, {})
        if logical_key in variant:
            duplicate_keys.setdefault(member, []).append(logical_key)
        else:
            variant[logical_key] = output_dir / output_name

    reports: dict[str, dict[str, Any]] = {}
    for member, variant in sorted(grouped.items()):
        row: dict[str, Any] = {
            "status": "partial",
            "available_tables": sorted(variant),
            "duplicate_table_keys": sorted(set(duplicate_keys.get(member, []))),
        }
        try:
            player_path = variant.get("Player.bin")
            team_path = variant.get("Team.bin")
            if player_path is None or team_path is None:
                raise ProbeError("Player.bin and Team.bin are both required for primary schema validation")
            players = parse_player_bin(player_path.read_bytes())
            teams = parse_team_bin(team_path.read_bytes())
            row["player_table"] = {
                key: value for key, value in players.items() if key != "ids"
            }
            row["team_table"] = {
                key: value for key, value in teams.items() if key != "ids"
            }
            assignment_path = variant.get("PlayerAssignment.bin")
            if assignment_path is not None:
                assignments = parse_player_assignment_bin(
                    assignment_path.read_bytes(), players["ids"], teams["ids"]
                )
                row["player_assignment_table"] = assignments
                row["assignment_cross_reference_status"] = "valid"
            else:
                row["assignment_cross_reference_status"] = "not_present_in_this_patch_group"
            row["status"] = (
                "schema_validated"
                if not row["duplicate_table_keys"]
                else "partial_duplicate_table_keys"
            )
        except Exception as exc:
            row["status"] = "schema_validation_failed"
            row["error"] = str(exc)[:1200]
        reports[member] = row

    return {
        "status": "complete" if reports and all(
            row.get("status") in {"schema_validated", "partial_duplicate_table_keys"}
            for row in reports.values()
        ) else "partial",
        "variant_count": len(reports),
        "variants": reports,
        "limitations": [
            "The PES18 Player.bin, Team.bin and PlayerAssignment.bin parsers validate only fields/strides already established by the project.",
            "SpecialPlayerAssignment.bin, Stadium.bin and stadium ordering tables remain separately classified; their record schemas are not inferred here.",
        ],
    }


def probe_payload_signature(payload: bytes) -> dict:
    """Use the shared strict WESYS decoder before classifying a decoded sample."""
    result = {
        "prefix_hex": payload[:16].hex(),
        "wesys_marker_at_offset_3": len(payload) >= 8 and payload[3:8] == b"WESYS",
    }
    if not result["wesys_marker_at_offset_3"]:
        result["classification"] = "unrecognized_header"
        return result

    decoded, details = decode_wesys_payload(payload, max_output_size=16 * MIB)
    result["wesys_decode"] = details
    if decoded is None:
        result["classification"] = "wesys_decode_rejected"
        return result

    stripped = decoded.lstrip()
    if stripped.startswith(b"<materialset"):
        result["classification"] = "wesys_materialset_xml"
    elif stripped.startswith((b"<?xml", b"<")):
        result["classification"] = "wesys_xml_payload"
    else:
        result["classification"] = "wesys_binary_payload"
    result["decoded_size_bytes"] = len(decoded)
    result["decoded_sha256"] = sha256_bytes(decoded)
    result["decoded_prefix_hex"] = decoded[:32].hex()
    return result


def summarize_evidence(results: list[dict]) -> dict:
    """Keep successful extraction execution separate from unresolved source evidence."""
    payload_rows = [
        payload
        for member in results
        for payload in member.get("selected_payloads", [])
    ]
    nested_rows = [
        child
        for member in results
        for child in (member.get("nested_cpk_probe") or {}).get("children", [])
    ]
    face_samples = [
        sample
        for child in nested_rows
        for candidate in child.get("candidates", [])
        for sample in candidate.get("face_model_samples", [])
    ]
    payload_extracted = sum(row.get("status") == "extracted" for row in payload_rows)
    nested_parsed = sum(row.get("status") in {"parsed", "embedded_cpk_parsed"} for row in nested_rows)
    nested_opaque = sum(
        row.get("status") in {"opaque_no_cpk_marker", "opaque_non_cpk_magic"}
        for row in nested_rows
    )
    nested_partial = sum(row.get("status") == "partial" for row in nested_rows)
    nested_failed = sum(row.get("status") in {"failed", "invalid_size"} for row in nested_rows)
    nested_skipped = sum(str(row.get("status", "")).startswith("skipped_") for row in nested_rows)
    nested_incomplete_scan = sum(
        bool(row.get("marker_scan_truncated"))
        or int(row.get("embedded_cpk_partial_count", 0)) > 0
        or (
            int(row.get("marker_count", 0)) > 0
            and int(row.get("embedded_cpk_parsed_count", 0)) == 0
        )
        for row in nested_rows
    )
    unresolved_payloads = len(payload_rows) - payload_extracted
    unresolved_members = sum(row.get("status") != "parsed" for row in results)
    unresolved_face_samples = sum(
        row.get("status") != "model_v19_validated" for row in face_samples
    )
    unresolved_children = (
        nested_opaque + nested_partial + nested_failed + nested_skipped
        + nested_incomplete_scan + unresolved_face_samples
    )
    status = "complete" if not (
        unresolved_payloads or unresolved_members or unresolved_children
    ) else "partial"
    return {
        "status": status,
        "selected_payload_count": len(payload_rows),
        "selected_payload_extracted_count": payload_extracted,
        "selected_payload_unresolved_count": unresolved_payloads,
        "nested_cpk_count": len(nested_rows),
        "nested_cpk_parsed_count": nested_parsed,
        "nested_cpk_opaque_no_marker_count": nested_opaque,
        "nested_cpk_partial_count": nested_partial,
        "nested_cpk_failed_count": nested_failed,
        "nested_cpk_skipped_count": nested_skipped,
        "nested_cpk_incomplete_scan_count": nested_incomplete_scan,
        "face_model_sample_count": len(face_samples),
        "face_model_v19_validated_count": sum(
            row.get("status") == "model_v19_validated" for row in face_samples
        ),
        "face_model_unresolved_count": unresolved_face_samples,
        "unresolved_member_count": unresolved_members,
        "unresolved_nested_cpk_count": unresolved_children,
    }


def summarize_cpk_report(report: dict) -> dict:
    rows = report.get("directory_entries")
    if not isinstance(rows, list):
        raise ProbeError("CPK parser did not return complete directory entries")
    extensions: dict[str, int] = {}
    nested_cpks: list[dict] = []
    skeleton_clips: list[dict] = []
    model_assets: list[dict] = []
    for row in rows:
        path = str(row.get("path", ""))
        suffix = PurePosixPath(path).suffix.lower()
        extensions[suffix or "<no-extension>"] = extensions.get(suffix or "<no-extension>", 0) + 1
        compact = {
            "path": path,
            "file_size": row.get("file_size"),
            "extract_size": row.get("extract_size"),
            "file_offset": row.get("file_offset"),
            "id": row.get("id"),
        }
        if suffix == ".cpk":
            nested_cpks.append(compact)
        if suffix in {".model", ".fmdl", ".skl", ".ask", ".frig"}:
            model_assets.append(compact)
        if suffix in SKELETON_OR_CLIP_SUFFIXES:
            skeleton_clips.append(compact)
    return {
        "directory_entry_count": len(rows),
        "extension_counts": dict(sorted(extensions.items())),
        "nested_cpk_count": len(nested_cpks),
        "nested_cpk_candidates": nested_cpks,
        "model_asset_count": len(model_assets),
        "model_asset_candidates": model_assets,
        "skeleton_clip_count": len(skeleton_clips),
        "skeleton_clip_candidates": skeleton_clips,
        "header_values": report.get("header_values", {}),
        "tables": report.get("tables", []),
        "directory_table_validation": report.get("directory_table_validation", {}),
        "packets": report.get("packets", []),
        "limitations": report.get("limitations", []),
        "usable_directory": has_usable_cpk_directory(report),
    }


FACE_MODEL_SAMPLE_NAMES = frozenset({
    "face_high_x360.model",
    "hair_d_x360.model",
    "hair_high_x360.model",
    "oral_x360.model",
})
MAX_FACE_MODEL_SAMPLE_BYTES = 32 * MIB
MAX_FACE_MODEL_SAMPLE_TOTAL_BYTES = 256 * MIB


def _extract_face_model_samples(
    candidate_payload: bytes,
    child_report: dict,
    *,
    child_path: str,
    source_package: str,
    marker_offset: int,
    output_dir: Path,
    remaining_budget_bytes: int,
) -> tuple[list[dict], int]:
    child_rel = PurePosixPath(child_path)
    player_id = child_rel.stem
    if (
        child_rel.parent.as_posix() != "common/character0/model/character/face/real"
        or not player_id.isdigit()
    ):
        return [], 0
    header = child_report.get("header_values")
    rows = child_report.get("directory_entries")
    if not isinstance(header, dict) or not isinstance(rows, list):
        return [{"status": "rejected", "reason": "missing validated CPK header or directory rows"}], 0
    output_dir.mkdir(parents=True, exist_ok=True)
    results = []
    consumed = 0
    for row in rows:
        rel = str(row.get("path", ""))
        name = PurePosixPath(rel).name
        if name not in FACE_MODEL_SAMPLE_NAMES:
            continue
        stored_size = row.get("file_size")
        extract_size = row.get("extract_size")
        if not isinstance(stored_size, int) or not isinstance(extract_size, int):
            results.append({"path": rel, "status": "invalid_size_metadata"})
            continue
        if stored_size <= 0 or extract_size <= 0:
            results.append({"path": rel, "status": "empty_placeholder"})
            continue
        if stored_size > MAX_FACE_MODEL_SAMPLE_BYTES or extract_size > MAX_FACE_MODEL_SAMPLE_BYTES:
            results.append({"path": rel, "status": "skipped_single_file_limit"})
            continue
        charge = max(stored_size, extract_size)
        if consumed + charge > remaining_budget_bytes:
            results.append({"path": rel, "status": "skipped_sample_budget"})
            continue
        try:
            absolute, checked_stored, checked_extract = cpk_entry_absolute_range(
                header, row, len(candidate_payload)
            )
            if checked_stored != stored_size or checked_extract != extract_size:
                raise ProbeError("child CPK range validator disagrees with TOC sizes")
            stored = candidate_payload[absolute:absolute + stored_size]
            if len(stored) != stored_size:
                raise ProbeError("short read for face model entry")
            cpk_decoded, cpk_codec = decode_cpk_entry(
                stored, extract_size, max_output_bytes=MAX_FACE_MODEL_SAMPLE_BYTES
            )
            wesys_decoded, wesys_details = decode_wesys_payload(
                cpk_decoded, max_output_size=MAX_FACE_MODEL_SAMPLE_BYTES
            )
            row_result = {
                "path": rel,
                "status": "extracted",
                "player_id": player_id,
                "source_package": source_package,
                "embedded_cpk_marker_offset": marker_offset,
                "file_size": stored_size,
                "extract_size": extract_size,
                "absolute_offset": absolute,
                "cpk_codec": cpk_codec,
                "stored_sha256": sha256_bytes(stored),
                "cpk_decoded_sha256": sha256_bytes(cpk_decoded),
                "wesys": wesys_details,
            }
            if wesys_decoded is None:
                row_result["status"] = "wesys_decode_rejected"
                row_result["error"] = wesys_details.get("error")
                results.append(row_result)
                consumed += charge
                continue
            sample_path = output_dir / f"{source_package}-{player_id}-{marker_offset:x}-{name}"
            sample_path.write_bytes(wesys_decoded)
            row_result["decoded_sha256"] = sha256_bytes(wesys_decoded)
            row_result["decoded_size"] = len(wesys_decoded)
            row_result["output_file"] = sample_path.name
            try:
                model = inspect_model(
                    sample_path,
                    include_buffers=False,
                    allow_incomplete_skinning=True,
                )
                row_result["model_validation"] = {
                    "validated": model.get("validated"),
                    "model_version": model.get("model_version"),
                    "bone_name_count": model.get("bone_name_count"),
                    "bone_names": model.get("bone_names", []),
                    "geometry_count": model.get("geometry_count"),
                    "mesh_count": model.get("mesh_count"),
                    "geometries": [
                        {
                            "vertex_count": item.get("vertex_count"),
                            "triangle_count": item.get("triangle_count"),
                            "skinning_present": item.get("skinning_present"),
                            "skinning_descriptor_status": item.get("skinning_descriptor_status"),
                            "weight_sum_min": item.get("weight_sum_min"),
                            "weight_sum_max": item.get("weight_sum_max"),
                        }
                        for item in model.get("geometries", [])
                    ],
                }
                row_result["status"] = "model_v19_validated"
            except (OSError, ValueError, struct.error) as exc:
                row_result["status"] = "wesys_decoded_model_rejected"
                row_result["model_error"] = str(exc)[:700]
            results.append(row_result)
            consumed += charge
        except (OSError, ValueError, RuntimeError, ProbeError) as exc:
            results.append({"path": rel, "status": "failed", "error": str(exc)[:700]})
            consumed += charge
    return results, consumed


MAX_CPK_MARKERS_PER_CHILD = 256


def _embedded_cpk_candidates(
    payload: bytes,
    *,
    display_name: str,
    sample_output_dir: Path | None = None,
    sample_budget_bytes: int = MAX_FACE_MODEL_SAMPLE_TOTAL_BYTES,
) -> dict:
    """Find CPK signatures inside one exact child-entry boundary and validate each TOC."""
    offsets = []
    cursor = 0
    while len(offsets) < MAX_CPK_MARKERS_PER_CHILD:
        marker = payload.find(b"CPK ", cursor)
        if marker < 0:
            break
        offsets.append(marker)
        cursor = marker + 4

    candidates = []
    for marker_offset in offsets:
        candidate_payload = payload[marker_offset:]
        candidate_size = len(candidate_payload)

        def read_at(offset: int, length: int, data=candidate_payload) -> bytes:
            if offset < 0 or length < 0 or offset + length > len(data):
                raise ProbeError(
                    f"embedded CPK read out of bounds: offset={offset}, length={length}, size={len(data)}"
                )
            return data[offset:offset + length]

        item = {
            "marker_offset": marker_offset,
            "candidate_size": candidate_size,
            "candidate_sha256": sha256_bytes(candidate_payload),
        }
        try:
            report = inventory_cpk_reader(
                read_at,
                candidate_size,
                f"{display_name}+0x{marker_offset:x}",
            )
            summary = summarize_cpk_report(report)
            item.update({
                "status": "parsed" if summary["usable_directory"] else "partial",
                "header_values": summary.get("header_values"),
                "directory_entry_count": summary["directory_entry_count"],
                "extension_counts": summary["extension_counts"],
                "nested_cpk_count": summary["nested_cpk_count"],
                "model_asset_count": summary["model_asset_count"],
                "model_asset_candidates": summary["model_asset_candidates"],
                "skeleton_clip_count": summary["skeleton_clip_count"],
                "skeleton_clip_candidates": summary["skeleton_clip_candidates"],
                "directory_table_validation": summary.get("directory_table_validation"),
                "packets": summary.get("packets"),
                "limitations": summary.get("limitations"),
            })
            child_path = display_name.rsplit("!/", 1)[-1]
            if (
                summary["usable_directory"]
                and sample_output_dir is not None
                and PurePosixPath(child_path).parent.as_posix()
                == "common/character0/model/character/face/real"
                and PurePosixPath(child_path).stem.isdigit()
            ):
                sample_rows, sample_bytes = _extract_face_model_samples(
                    candidate_payload,
                    report,
                    child_path=child_path,
                    source_package=display_name.split("::", 1)[0].rsplit("/", 1)[-1],
                    marker_offset=marker_offset,
                    output_dir=sample_output_dir,
                    remaining_budget_bytes=sample_budget_bytes,
                )
                item["face_model_samples"] = sample_rows
                item["face_model_sample_bytes_charged"] = sample_bytes
        except (OSError, ValueError, RuntimeError, ProbeError) as exc:
            item.update({"status": "rejected", "error": str(exc)[:700]})
        candidates.append(item)

    return {
        "marker_count": len(offsets),
        "marker_scan_truncated": len(offsets) == MAX_CPK_MARKERS_PER_CHILD,
        "marker_offsets": offsets,
        "embedded_cpk_parsed_count": sum(row["status"] == "parsed" for row in candidates),
        "embedded_cpk_partial_count": sum(row["status"] == "partial" for row in candidates),
        "embedded_cpk_rejected_count": sum(row["status"] == "rejected" for row in candidates),
        "candidates": candidates,
    }


def inspect_nested_cpks(
    parent_read_at,
    parent_rows: list[dict],
    *,
    display_name: str,
    total_budget: int = MAX_TOTAL_NESTED_CPK_BYTES,
    sample_output_dir: Path | None = None,
) -> dict:
    """Inspect bounded .cpk entries, including CPK headers embedded after a prefix."""
    result = []
    budget_used = 0
    stored_bytes_read = 0
    sample_bytes_used = 0
    for row in parent_rows:
        path = str(row.get("path", ""))
        if PurePosixPath(path).suffix.lower() != ".cpk":
            continue
        stored_size = int(row.get("file_size") or 0)
        extract_size = int(row.get("extract_size") or stored_size)
        offset = int(row.get("file_offset") or 0)
        base = {
            "path": path,
            "stored_size": stored_size,
            "extract_size": extract_size,
            "file_offset": offset,
        }
        if stored_size <= 0 or extract_size <= 0:
            result.append({**base, "status": "invalid_size"})
            continue
        if stored_size > MAX_SINGLE_NESTED_CPK_BYTES or extract_size > MAX_SINGLE_NESTED_CPK_BYTES:
            result.append({**base, "status": "skipped_single_nested_cpk_limit"})
            continue
        budget_charge = max(stored_size, extract_size)
        if budget_used + budget_charge > total_budget:
            result.append({
                **base,
                "status": "skipped_nested_cpk_budget",
                "budget_charge_bytes": budget_charge,
            })
            continue
        stored = parent_read_at(offset, stored_size)
        budget_used += budget_charge
        stored_bytes_read += stored_size
        try:
            payload, codec = decode_cpk_entry(
                stored, extract_size, max_output_bytes=MAX_SINGLE_NESTED_CPK_BYTES
            )
            embedded = _embedded_cpk_candidates(
                payload,
                display_name=f"{display_name}!/{path}",
                sample_output_dir=sample_output_dir,
                sample_budget_bytes=max(0, MAX_FACE_MODEL_SAMPLE_TOTAL_BYTES - sample_bytes_used),
            )
            child_sample_bytes = sum(
                int(candidate.get("face_model_sample_bytes_charged", 0))
                for candidate in embedded.get("candidates", [])
            )
            sample_bytes_used += child_sample_bytes
            if embedded["embedded_cpk_parsed_count"]:
                status = "embedded_cpk_parsed"
            elif embedded["marker_count"]:
                status = "partial"
            else:
                status = "opaque_no_cpk_marker"
            result.append({
                **base,
                "status": status,
                "codec": codec,
                "payload_sha256": sha256_bytes(payload),
                "payload_prefix_hex": payload[:32].hex(),
                **embedded,
                "face_model_sample_bytes_charged": child_sample_bytes,
            })
        except (OSError, ValueError, RuntimeError, ProbeError) as exc:
            result.append({**base, "status": "failed", "error": str(exc)[:700]})
    return {
        "nested_cpk_count": len(result),
        "nested_cpk_parsed_count": sum(row["status"] == "embedded_cpk_parsed" for row in result),
        "nested_cpk_partial_count": sum(row["status"] == "partial" for row in result),
        "nested_cpk_failed_count": sum(row["status"] in {"failed", "invalid_size"} for row in result),
        "nested_cpk_skipped_count": sum(str(row["status"]).startswith("skipped_") for row in result),
        "nested_cpk_opaque_no_marker_count": sum(row["status"] == "opaque_no_cpk_marker" for row in result),
        "embedded_cpk_marker_total": sum(row.get("marker_count", 0) for row in result),
        "embedded_cpk_parsed_total": sum(row.get("embedded_cpk_parsed_count", 0) for row in result),
        "embedded_cpk_partial_total": sum(row.get("embedded_cpk_partial_count", 0) for row in result),
        "embedded_cpk_rejected_total": sum(row.get("embedded_cpk_rejected_count", 0) for row in result),
        "stored_bytes_read": stored_bytes_read,
        "budget_bytes_charged": budget_used,
        "face_model_sample_bytes_charged": sample_bytes_used,
        "face_model_sample_count": sum(
            len(candidate.get("face_model_samples", []))
            for child in result
            for candidate in child.get("candidates", [])
        ),
        "face_model_v19_validated_count": sum(
            sample.get("status") == "model_v19_validated"
            for child in result
            for candidate in child.get("candidates", [])
            for sample in candidate.get("face_model_samples", [])
        ),
        "face_model_unresolved_count": sum(
            sample.get("status") != "model_v19_validated"
            for child in result
            for candidate in child.get("candidates", [])
            for sample in candidate.get("face_model_samples", [])
        ),
        "children": result,
    }


def _inner_cpk_entry_reader(package, inner_entry: dict, inner_size: int, header_values: dict):
    """Read a TOC FileOffset relative to the CPK content base, with file bounds."""
    content_base = cpk_content_base(header_values, inner_size)

    def read_at(offset: int, length: int) -> bytes:
        if offset < 0 or length < 0:
            raise ProbeError("inner CPK entry range has a negative offset or length")
        absolute_offset = content_base + offset
        if absolute_offset + length > inner_size:
            raise ProbeError(
                "content-base-adjusted inner CPK entry range is outside declared bounds"
            )
        return package.read_entry_range(inner_entry, absolute_offset, length)

    return read_at, content_base


def probe_one_stfs_member(archive: zipfile.ZipFile, info: zipfile.ZipInfo, output_dir: Path) -> dict:
    if info.flag_bits & 0x1:
        raise ProbeError(f"encrypted ZIP member is not supported: {info.filename}")
    if info.file_size <= 0 or info.file_size > MAX_OUTER_STFS_BYTES:
        raise ProbeError(f"outer STFS size outside limits: {info.file_size}")
    output_dir.mkdir(parents=True, exist_ok=True)

    with tempfile.TemporaryDirectory(prefix="keeyx-mini-patch-stfs-") as scratch:
        stfs_path = Path(scratch) / "selected.stfs"
        outer_sha = hashlib.sha256()
        written = 0
        with archive.open(info, "r") as source, stfs_path.open("wb") as sink:
            while True:
                chunk = source.read(1024 * 1024)
                if not chunk:
                    break
                written += len(chunk)
                if written > info.file_size or written > MAX_OUTER_STFS_BYTES:
                    raise ProbeError("decompressed STFS member exceeded declared size or limit")
                outer_sha.update(chunk)
                sink.write(chunk)
        if written != info.file_size:
            raise ProbeError(f"short STFS extraction: {written}/{info.file_size}")

        with StfsPackage(stfs_path) as package:
            if package.title_id != TITLE_ID:
                raise ProbeError(f"wrong PES18 title ID 0x{package.title_id:08X}")
            if package.content_type != CONTENT_DLC:
                raise ProbeError(f"unexpected STFS content type 0x{package.content_type:X}")
            if package.layout != "persistent":
                raise ProbeError(f"unexpected STFS layout {package.layout}")
            files = [entry for entry in package.entries if not entry.get("directory")]
            inner_cpks = [
                entry for entry in files
                if str(entry.get("name", "")).lower().endswith(".cpk")
            ]
            if len(inner_cpks) != 1:
                raise ProbeError(f"expected one inner CPK, found {len(inner_cpks)}")
            inner = inner_cpks[0]
            inner_size = int(inner.get("size", 0))
            if inner_size <= 0:
                raise ProbeError("inner CPK is empty")
            inner_hash = package.hash_entry(inner)
            inner_name = str(inner["name"])

            def read_inner_cpk_at(offset: int, length: int) -> bytes:
                if offset < 0 or length < 0 or offset + length > inner_size:
                    raise ProbeError("raw inner CPK range is outside declared bounds")
                return package.read_entry_range(inner, offset, length)

            cpk_report = inventory_cpk_reader(
                read_inner_cpk_at, inner_size, inner_name
            )
            if not has_usable_cpk_directory(cpk_report):
                raise ProbeError("inner CPK does not have a usable directory schema")
            summary = summarize_cpk_report(cpk_report)
            parent_header = cpk_report.get("header_values")
            if not isinstance(parent_header, dict):
                raise ProbeError("inner CPK report has no validated header values")
            read_inner_entry_at, content_base = _inner_cpk_entry_reader(
                package, inner, inner_size, parent_header
            )
            selected = [
                target for target in TARGETS
                if target["zip_member"] == info.filename
            ]
            extracted = []
            for target in selected:
                matches = [
                    row for row in cpk_report["directory_entries"]
                    if str(row.get("path", "")) == target["cpk_entry"]
                ]
                if len(matches) != 1:
                    extracted.append({
                        **target,
                        "status": "missing" if not matches else "duplicate_path",
                        "match_count": len(matches),
                    })
                    continue
                row = matches[0]
                stored_size = int(row.get("file_size") or 0)
                extract_size = int(row.get("extract_size") or stored_size)
                offset = int(row.get("file_offset") or 0)
                if stored_size <= 0 or stored_size > MAX_EXTRACTED_ENTRY_BYTES:
                    extracted.append({**target, "status": "skipped_stored_size_limit", "stored_size": stored_size})
                    continue
                if extract_size > MAX_EXTRACTED_ENTRY_BYTES:
                    extracted.append({**target, "status": "skipped_extract_size_limit", "extract_size": extract_size})
                    continue
                stored = read_inner_entry_at(offset, stored_size)
                if len(stored) != stored_size:
                    raise ProbeError(f"short CPK entry read for {target['cpk_entry']}")
                try:
                    payload, codec = decode_cpk_entry(
                        stored, extract_size, max_output_bytes=MAX_EXTRACTED_ENTRY_BYTES
                    )
                except ProbeError as exc:
                    extracted.append({
                        **target,
                        "status": "decode_failed",
                        "stored_size": stored_size,
                        "extract_size": extract_size,
                        "stored_sha256": sha256_bytes(stored),
                        "stored_prefix_hex": stored[:32].hex(),
                        "stored_suffix_hex": stored[-16:].hex(),
                        "error": str(exc),
                    })
                    continue
                output_name = str(target["output_name"])
                if Path(output_name).name != output_name:
                    raise ProbeError("unsafe output filename in built-in target")
                is_database = str(target.get("role", "")).startswith("pesdb-")
                database_payload = payload
                wesys_info = {"status": "not_applicable", "format": "not_database"}
                if is_database:
                    database_payload, wesys_info = decode_database_payload(payload)
                target_path = output_dir / output_name
                target_path.write_bytes(database_payload)
                extracted.append({
                    **target,
                    "status": "extracted",
                    "file_offset": offset,
                    "stored_size": stored_size,
                    "extract_size": extract_size,
                    "codec": codec,
                    "stored_sha256": sha256_bytes(stored),
                    "payload_sha256": sha256_bytes(payload),
                    "database_payload_bytes": len(database_payload) if is_database else None,
                    "database_payload_sha256": sha256_bytes(database_payload) if is_database else None,
                    "wesys_decode": wesys_info if is_database else None,
                    "format_probe": probe_payload_signature(payload),
                    "record_stride_probe": probe_candidate_record_stride(
                        database_payload, target.get("record_stride_candidate")
                    ) if is_database else None,
                    "output_file": output_name,
                })

            nested = inspect_nested_cpks(
                read_inner_entry_at,
                cpk_report["directory_entries"],
                display_name=f"{info.filename}::{inner_name}",
                sample_output_dir=output_dir / "face-model-samples",
            )
            return {
                "status": "parsed",
                "zip_member": info.filename,
                "zip_member_size": info.file_size,
                "zip_crc32": f"{info.CRC:08x}",
                "zip_crc_verified": True,
                "outer_stfs_sha256": outer_sha.hexdigest(),
                "stfs_magic": package.magic,
                "stfs_title_id": f"0x{package.title_id:08X}",
                "stfs_content_type": package.content_type,
                "stfs_layout": package.layout,
                "stfs_display_name": package.display_name,
                "inner_cpk_name": inner_name,
                "inner_cpk_size": inner_size,
                "inner_cpk_sha256": inner_hash["sha256"],
                "inner_cpk_crc32": inner_hash["crc32"],
                "inner_cpk_blocks_verified": inner_hash["blocks_read"],
                "cpk_header_values": parent_header,
                "cpk_content_base": content_base,
                **summary,
                "selected_payloads": extracted,
                "nested_cpk_probe": nested,
            }


def build_probe(output_dir: Path, output_report: Path) -> dict:
    manifest = fetch_release_manifest()
    assets = [
        item for item in manifest.get("assets", [])
        if isinstance(item, dict) and item.get("name") == RELEASE_ASSET
    ]
    if len(assets) != 1:
        raise ProbeError(f"expected one release asset {RELEASE_ASSET}, found {len(assets)}")
    asset = assets[0]
    asset_size = int(asset["size"])
    asset_url = str(asset["browser_download_url"])
    asset_digest = str(asset.get("digest") or "")
    selected_members = {target["zip_member"] for target in TARGETS}

    reader = HttpRangeReader(asset_url, asset_size)
    try:
        with zipfile.ZipFile(reader) as archive:
            results = []
            for member_name in sorted(selected_members):
                matches = [info for info in archive.infolist() if info.filename == member_name and not info.is_dir()]
                if len(matches) != 1:
                    results.append({
                        "zip_member": member_name,
                        "status": "missing" if not matches else "duplicate_member",
                        "match_count": len(matches),
                    })
                    continue
                try:
                    results.append(probe_one_stfs_member(archive, matches[0], output_dir))
                except (OSError, ValueError, RuntimeError, zipfile.BadZipFile, ProbeError) as exc:
                    results.append({
                        "zip_member": member_name,
                        "status": "failed",
                        "error": str(exc),
                    })
        evidence = summarize_evidence(results)
        database_payloads = [
            payload
            for member in results
            for payload in member.get("selected_payloads", [])
            if str(payload.get("role", "")).startswith("pesdb-")
        ]
        database_groups: dict[str, list[dict]] = {}
        for payload in database_payloads:
            logical_key = str(payload.get("database_logical_key") or payload.get("cpk_entry"))
            database_groups.setdefault(logical_key, []).append({
                "zip_member": payload.get("zip_member"),
                "cpk_entry": payload.get("cpk_entry"),
                "status": payload.get("status"),
                "cpk_payload_sha256": payload.get("payload_sha256"),
                "database_payload_sha256": payload.get("database_payload_sha256"),
                "cpk_extract_size": payload.get("extract_size"),
                "payload_bytes": payload.get("database_payload_bytes"),
                "wesys_decode": payload.get("wesys_decode"),
                "record_stride_probe": payload.get("record_stride_probe"),
                "output_file": payload.get("output_file"),
            })
        database_variant_comparison = {
            key: {
                "variants": rows,
                "unique_payload_hash_count": len({
                    row.get("database_payload_sha256")
                    for row in rows if row.get("database_payload_sha256")
                }),
                "identical_across_all_extracted_variants": (
                    len({
                        row.get("database_payload_sha256")
                        for row in rows if row.get("database_payload_sha256")
                    }) == 1
                    and all(row.get("status") == "extracted" for row in rows)
                ),
            }
            for key, rows in sorted(database_groups.items())
        }
        database_schema_validation = validate_database_variant_tables(
            database_payloads, output_dir
        )
        report = {
            "format": "keeyx-pes18-mini-patch-payload-probe-v1",
            "status": evidence["status"],
            "execution_status": "complete",
            "evidence_summary": evidence,
            "database_payload_count": len(database_payloads),
            "database_payloads": database_payloads,
            "database_variant_comparison": database_variant_comparison,
            "database_schema_validation": database_schema_validation,
            "source_asset": RELEASE_ASSET,
            "release_tag": manifest.get("tag_name"),
            "release_asset_size": asset_size,
            "release_asset_digest": asset_digest,
            "release_asset_provenance": "User-provided GitHub release overlay; not proven to be the original retail base-game dt13_x36 or base CPK set.",
            "http_range_requests": reader.request_count,
            "http_metadata_bytes_fetched": reader.bytes_requested,
            "selected_stfs_members": results,
            "limitations": [
                "ZIP CRC is verified while each selected STFS member is fully streamed.",
                "STFS data-block SHA-1 is checked by the independent STFS reader for every requested range.",
                "Inner CPK SHA-256/CRC32 is recomputed before selected entries are read.",
                "Only the built-in bounded payload list and bounded nested .cpk children are extracted/inspected.",
                "Entries named .cpk without a CPK header are reported as opaque; encryption or codec is not inferred.",
                "Database-role payloads are WESYS-decoded before record-stride checks and are written decoded; non-database samples retain their CPK-extracted bytes.",
                "Demo GANI files remain classified as demo clips and are not treated as player-face animation.",
                "No payload from this probe is installed into Android production assets.",
            ],
        }
    finally:
        reader.close()

    output_report.parent.mkdir(parents=True, exist_ok=True)
    output_report.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return report


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--output-dir", type=Path, required=True)
    parser.add_argument("--output-report", type=Path, required=True)
    args = parser.parse_args()
    try:
        report = build_probe(args.output_dir, args.output_report)
    except Exception as exc:
        report = {
            "format": "keeyx-pes18-mini-patch-payload-probe-v1",
            "status": "rejected",
            "execution_status": "rejected",
            "error": str(exc),
        }
        args.output_report.parent.mkdir(parents=True, exist_ok=True)
        args.output_report.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        print(json.dumps(report))
        return 2
    summary = []
    for row in report.get("selected_stfs_members", []):
        summary.append({
            "zip_member": row.get("zip_member"),
            "status": row.get("status"),
            "inner_cpk_sha256": row.get("inner_cpk_sha256"),
            "directory_entry_count": row.get("directory_entry_count"),
            "selected_payload_statuses": [item.get("status") for item in row.get("selected_payloads", [])],
            "nested_cpk_count": (row.get("nested_cpk_probe") or {}).get("nested_cpk_count"),
            "nested_cpk_parsed": (row.get("nested_cpk_probe") or {}).get("nested_cpk_parsed_count"),
            "nested_cpk_partial": (row.get("nested_cpk_probe") or {}).get("nested_cpk_partial_count"),
            "nested_cpk_failed": (row.get("nested_cpk_probe") or {}).get("nested_cpk_failed_count"),
        })
    print(json.dumps({
        "status": report["status"],
        "execution_status": report.get("execution_status"),
        "evidence_summary": report.get("evidence_summary"),
        "release_tag": report.get("release_tag"),
        "selected_member_count": len(report.get("selected_stfs_members", [])),
        "selected_members": summary,
        "output_report": str(args.output_report),
        "output_dir": str(args.output_dir),
    }, ensure_ascii=False))
    return 0 if report.get("execution_status") == "complete" else 2


if __name__ == "__main__":
    raise SystemExit(main())
