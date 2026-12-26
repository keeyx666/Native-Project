#!/usr/bin/env python3
"""Strict structural and numeric cross-check for pinned FACE bone-point payload.

Stream A/C labels are preserved as raw source fields. The audit does not assign
source/target or runtime binding semantics to either stream.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import random
import statistics
import struct
import zlib
from pathlib import Path
from typing import Any

try:
    from tools.pes_model.pes18_face_100117_inverse_reference_audit import (
        basis_metrics, inverse_orthonormal_3x4, parse_model_names_and_matrices,
    )
except ModuleNotFoundError:
    from pes18_face_100117_inverse_reference_audit import (
        basis_metrics, inverse_orthonormal_3x4, parse_model_names_and_matrices,
    )

PINNED_CPK_SHA256 = "4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b"
PINNED_FACEBONEPOINT_WRAPPER_SHA256 = "bdc33fc3bc21acec9d5c16b631983805f8ce0390cc455a521f44d636972111bc"
PINNED_FACEBONEPOINT_DECODED_SHA256 = "f26ecf9d76dfe9d2aa6e505b3eb328ba17f3c24db36ce92417aa883dcce216da"
PINNED_FACE_WRAPPER_SHA256 = "c33bfb9ba6da6796343df14ae53f6cc4b177b7ec06bcea1b10ddd37f322afa29"
PINNED_FACE_DECODED_SHA256 = "a529184c1d0b1c6952424307c2476e8a752db57cc3261f8b84f5855a363917f7"
PINNED_COMMON_FACEHI_WRAPPER_SHA256 = "65cb735f1e0bc86c893e960e028fadd252e81cdf1d87237f3919557470376f35"
PINNED_FACEBONEPOINT_DECODED_BYTES = 19456
MAX_WESYS_OUTPUT_BYTES = 64 * 1024
POINT_COUNT_PROFILE = (1,) * 26 + (2,) * 4 + (1400,)
MATCH_TOLERANCE = 5e-5


class FaceBonePointAuditError(ValueError):
    pass


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def decode_facebonepoint_wesys(raw: bytes) -> bytes:
    if len(raw) < 16 or raw[3:8] != b"WESYS":
        raise FaceBonePointAuditError("facebonepoint source is not a 16-byte WESYS wrapper")
    compressed_size = int.from_bytes(raw[8:12], "big")
    expected_size = int.from_bytes(raw[12:16], "big")
    if compressed_size != len(raw) - 16:
        raise FaceBonePointAuditError("WESYS compressed size disagrees with wrapper length")
    if expected_size != PINNED_FACEBONEPOINT_DECODED_BYTES or expected_size > MAX_WESYS_OUTPUT_BYTES:
        raise FaceBonePointAuditError("WESYS decoded size differs from the pinned 19,456-byte payload")
    decompressor = zlib.decompressobj()
    payload = decompressor.decompress(raw[16:], expected_size + 1)
    if len(payload) > expected_size or decompressor.unconsumed_tail:
        raise FaceBonePointAuditError("WESYS output exceeds declared payload size")
    payload += decompressor.flush(expected_size + 1 - len(payload))
    if (len(payload) != expected_size or not decompressor.eof
            or decompressor.unused_data or decompressor.unconsumed_tail):
        raise FaceBonePointAuditError("WESYS stream is not strictly complete")
    return payload


def _align16(value: int) -> int:
    return (value + 15) & ~15


def parse_facebonepoint_payload(payload: bytes) -> dict[str, Any]:
    if len(payload) != PINNED_FACEBONEPOINT_DECODED_BYTES:
        raise FaceBonePointAuditError("decoded facebonepoint payload length mismatch")
    if len(payload) < 12:
        raise FaceBonePointAuditError("truncated outer descriptor header")
    offset, count, record_width = struct.unpack_from(">3I", payload, 0)
    if (offset, count, record_width) != (12, 31, 24):
        raise FaceBonePointAuditError(
            f"unexpected outer descriptor header: {(offset, count, record_width)}"
        )
    table_start = offset
    table_end = table_start + count * record_width
    if table_end > len(payload):
        raise FaceBonePointAuditError("descriptor table exceeds payload")

    rows = []
    names_seen = set()
    intervals: list[tuple[int, int, str]] = []
    min_data_pointer = len(payload)
    for index in range(count):
        point_count, name_offset, stream_a_offset, stream_b_offset, reserved, stream_c_offset = (
            struct.unpack_from(">6I", payload, table_start + index * record_width)
        )
        if point_count != POINT_COUNT_PROFILE[index]:
            raise FaceBonePointAuditError(
                f"descriptor {index} point count {point_count} differs from pinned profile "
                f"{POINT_COUNT_PROFILE[index]}"
            )
        if reserved != 0:
            raise FaceBonePointAuditError(f"descriptor {index} reserved field is not zero")
        pointers = {
            "stream_a": stream_a_offset,
            "stream_b": stream_b_offset,
            "stream_c": stream_c_offset,
        }
        for label, pointer in pointers.items():
            if pointer < table_end or pointer % 16 or pointer > len(payload) - point_count * 4:
                raise FaceBonePointAuditError(
                    f"descriptor {index} {label} pointer is unaligned or out of bounds"
                )
            intervals.append((pointer, pointer + point_count * 4, f"{index}:{label}"))
            min_data_pointer = min(min_data_pointer, pointer)

        if name_offset < table_end or name_offset >= min_data_pointer:
            # Names can be parsed before all later pointers are known; a second
            # final pool-bound check follows below.
            if name_offset < table_end or name_offset >= len(payload):
                raise FaceBonePointAuditError(f"descriptor {index} name pointer is out of bounds")
        terminator = payload.find(b"\0", name_offset)
        if terminator < 0:
            raise FaceBonePointAuditError(f"descriptor {index} name is unterminated")
        try:
            raw_name = payload[name_offset:terminator].decode("ascii")
        except UnicodeDecodeError as exc:
            raise FaceBonePointAuditError(f"descriptor {index} name is not ASCII") from exc
        if not raw_name or raw_name in names_seen:
            raise FaceBonePointAuditError(f"descriptor {index} name is empty or duplicated")
        names_seen.add(raw_name)

        stream_a = struct.unpack_from(">" + "I" * point_count, payload, stream_a_offset)
        stream_b = struct.unpack_from(">" + "f" * point_count, payload, stream_b_offset)
        stream_c = struct.unpack_from(">" + "I" * point_count, payload, stream_c_offset)
        if not all(math.isfinite(value) and 0.0 <= value <= 1.0 for value in stream_b):
            raise FaceBonePointAuditError(f"descriptor {index} has invalid stream-B float values")
        rows.append({
            "descriptor_index": index,
            "point_count": point_count,
            "raw_name": raw_name,
            "name_offset": name_offset,
            "stream_a_offset": stream_a_offset,
            "stream_b_offset": stream_b_offset,
            "reserved": reserved,
            "stream_c_offset": stream_c_offset,
            "stream_a_u32": list(stream_a),
            "stream_b_f32": list(stream_b),
            "stream_c_u32": list(stream_c),
        })

    # The name pool is the bounded region after the descriptor table and before
    # the first point stream. Every name must terminate before that boundary.
    name_pool_end = min_data_pointer
    for row in rows:
        name_end = payload.find(b"\0", row["name_offset"], name_pool_end)
        if name_end < 0:
            raise FaceBonePointAuditError(
                f"descriptor {row['descriptor_index']} name crosses the point-stream boundary"
            )

    ordered = sorted(intervals)
    for previous, current in zip(ordered, ordered[1:]):
        if current[0] < previous[1]:
            raise FaceBonePointAuditError(
                f"point streams overlap: {previous[2]} and {current[2]}"
            )

    return {
        "outer_header": {
            "array_offset": offset,
            "descriptor_count": count,
            "descriptor_width": record_width,
            "descriptor_table_end": table_end,
            "name_pool_end": name_pool_end,
        },
        "point_count_profile": {
            "one_point_descriptors": sum(row["point_count"] == 1 for row in rows),
            "two_point_descriptors": sum(row["point_count"] == 2 for row in rows),
            "head_1400_point_descriptors": sum(row["point_count"] == 1400 for row in rows),
        },
        "descriptor_count": len(rows),
        "stream_intervals_non_overlapping": True,
        "all_stream_pointers_16_byte_aligned": True,
        "all_stream_b_weights_finite_and_unit_interval": True,
        "descriptors": rows,
    }


def parse_face_mesh0_positions(payload: bytes) -> tuple[list[str], dict[str, tuple[float, ...]], list[tuple[float, float, float]]]:
    names, matrices, sections = parse_model_names_and_matrices(payload)
    geometry_base, mesh_base = sections[1], sections[4]
    def read_array(start: int, expected_width: int, header_size: int = 12):
        if start < 0 or start > len(payload) - 12:
            raise FaceBonePointAuditError("MODEL array header outside payload")
        rel, actual_count, width = struct.unpack_from(">3I", payload, start)
        if rel != header_size or width != expected_width:
            raise FaceBonePointAuditError("MODEL array header/record width mismatch")
        records = start + rel
        if records > len(payload) or actual_count * width > len(payload) - records:
            raise FaceBonePointAuditError("MODEL array records exceed payload")
        return records, actual_count, width

    mesh_records, mesh_count, mesh_width = read_array(mesh_base, 24)
    geometry_records, geometry_count, geometry_width = read_array(geometry_base, 20)
    if mesh_count != geometry_count or mesh_count < 1:
        raise FaceBonePointAuditError("MODEL mesh and geometry record counts disagree")
    relative_geometry = struct.unpack_from(">i", payload, mesh_records)[0]
    geometry_address = mesh_base + relative_geometry
    if geometry_address != geometry_records:
        raise FaceBonePointAuditError("mesh 0 geometry pointer does not resolve to geometry record 0")
    marker, vertex_set_offset, _, unknown, _ = struct.unpack_from(">5I", payload, geometry_address)
    if marker != 1 or unknown != 0:
        raise FaceBonePointAuditError("mesh 0 geometry record invariant mismatch")
    vertex_set = geometry_base + vertex_set_offset
    vertex_set_records, vertex_set_count, _ = read_array(vertex_set, 4)
    if vertex_set_count != 1:
        raise FaceBonePointAuditError("mesh 0 must reference exactly one vertex-field set")
    fields_offset = struct.unpack_from(">I", payload, vertex_set_records)[0]
    fields_array = geometry_base + fields_offset
    fields_records, field_count, field_width = read_array(fields_array, 20, 20)
    position_fields = []
    for index in range(field_count):
        relative, datum_type, format_id, value_count, _ = struct.unpack_from(
            ">5I", payload, fields_records + index * field_width
        )
        if datum_type == 2:
            position_fields.append((geometry_base + relative, format_id, value_count))
    if len(position_fields) != 1:
        raise FaceBonePointAuditError("mesh 0 must have exactly one position stream")
    position_start, format_id, vertex_count = position_fields[0]
    if format_id != 5 or vertex_count <= 0 or position_start > len(payload) - vertex_count * 12:
        raise FaceBonePointAuditError("mesh 0 position stream format/count/range invalid")
    positions = [
        struct.unpack_from(">3f", payload, position_start + index * 12)
        for index in range(vertex_count)
    ]
    if not all(math.isfinite(value) for position in positions for value in position):
        raise FaceBonePointAuditError("mesh 0 contains non-finite vertex positions")
    return names, matrices, positions


def crosscheck_named_points(
    descriptors: list[dict[str, Any]],
    face_names: list[str],
    face_matrices: dict[str, tuple[float, ...]],
    face_positions: list[tuple[float, float, float]],
) -> dict[str, Any]:
    comparisons = []
    exact_name_match_count = 0
    for row in descriptors:
        if row["point_count"] != 1:
            continue
        raw_name = row["raw_name"]
        candidate_name = None
        match_kind = "unmatched_name"
        if raw_name in face_matrices:
            candidate_name = raw_name
            match_kind = "exact_name"
            exact_name_match_count += 1
        if candidate_name is None:
            comparisons.append({
                "descriptor_index": row["descriptor_index"],
                "raw_name": raw_name,
                "point_count": 1,
                "name_match_kind": match_kind,
                "matrix_bone_name": None,
            })
            continue

        values = face_matrices[candidate_name]
        basis = basis_metrics(values)
        if not basis["proper_orthonormal_basis"]:
            raise FaceBonePointAuditError(
                f"FACE matrix for {candidate_name} is not proper orthonormal"
            )
        inverse = inverse_orthonormal_3x4(values)
        inverse_translation = (inverse[3], inverse[7], inverse[11])
        stream_distances: dict[str, Any] = {}
        for label in ("stream_a_u32", "stream_c_u32"):
            vertex_index = row[label][0]
            if vertex_index >= len(face_positions):
                stream_distances[label] = {
                    "vertex_index_candidate": vertex_index,
                    "within_mesh0_vertex_range": False,
                    "distance_to_inverse_matrix_translation": None,
                }
            else:
                point = face_positions[vertex_index]
                stream_distances[label] = {
                    "vertex_index_candidate": vertex_index,
                    "within_mesh0_vertex_range": True,
                    "distance_to_inverse_matrix_translation": math.dist(
                        point, inverse_translation
                    ),
                }
        valid_distances = [
            value["distance_to_inverse_matrix_translation"]
            for value in stream_distances.values()
            if value["distance_to_inverse_matrix_translation"] is not None
        ]
        best_distance = min(valid_distances, default=None)
        nearest_vertex_distance, nearest_vertex_index = min(
            (
                (math.dist(point, inverse_translation), vertex_index)
                for vertex_index, point in enumerate(face_positions)
            ),
            default=(None, None),
        )
        comparisons.append({
            "descriptor_index": row["descriptor_index"],
            "raw_name": raw_name,
            "matrix_bone_name": candidate_name,
            "name_match_kind": match_kind,
            "inverse_matrix_translation": list(inverse_translation),
            "stream_point_comparisons": stream_distances,
            "best_stream_distance": best_distance,
            "best_stream_within_5e_5": (
                best_distance is not None and best_distance <= MATCH_TOLERANCE
            ),
            "nearest_mesh0_vertex_index": nearest_vertex_index,
            "nearest_mesh0_vertex_distance": nearest_vertex_distance,
            "nearest_vertex_index_delta_from_stream_a": (
                nearest_vertex_index - row["stream_a_u32"][0]
                if nearest_vertex_index is not None else None
            ),
            "nearest_vertex_index_delta_from_stream_c": (
                nearest_vertex_index - row["stream_c_u32"][0]
                if nearest_vertex_index is not None else None
            ),
        })

    matched = [row for row in comparisons if row.get("matrix_bone_name")]
    stream_a_matches = sum(
        row.get("stream_point_comparisons", {}).get("stream_a_u32", {}).get(
            "distance_to_inverse_matrix_translation"
        ) is not None
        and row["stream_point_comparisons"]["stream_a_u32"][
            "distance_to_inverse_matrix_translation"
        ] <= MATCH_TOLERANCE
        for row in matched
    )
    stream_c_matches = sum(
        row.get("stream_point_comparisons", {}).get("stream_c_u32", {}).get(
            "distance_to_inverse_matrix_translation"
        ) is not None
        and row["stream_point_comparisons"]["stream_c_u32"][
            "distance_to_inverse_matrix_translation"
        ] <= MATCH_TOLERANCE
        for row in matched
    )
    best_matches = sum(row.get("best_stream_within_5e_5", False) for row in matched)
    nearest_vertex_matches = sum(
        row.get("nearest_mesh0_vertex_distance") is not None
        and row["nearest_mesh0_vertex_distance"] <= MATCH_TOLERANCE
        for row in matched
    )
    return {
        "single_point_descriptor_count": len(comparisons),
        "matrix_name_match_count": len(matched),
        "exact_name_match_count": exact_name_match_count,
        "stream_a_matches_within_5e_5": stream_a_matches,
        "stream_c_matches_within_5e_5": stream_c_matches,
        "either_stream_matches_within_5e_5": best_matches,
        "nearest_mesh0_vertex_matches_within_5e_5": nearest_vertex_matches,
        "match_tolerance": MATCH_TOLERANCE,
        "per_descriptor": comparisons,
        "interpretation": (
            "Raw stream A/C uint32 values are independently tested as candidate vertex indices into "
            "player100117 mesh-0 positions. The nearest mesh-0 vertex to each inverse same-name FACE "
            "matrix translation is also reported as a diagnostic, without rewriting either raw stream. "
            "Nearest-vertex proximity does not prove stream A/C semantics, runtime bone binding, or parent edges."
        ),
    }


def crosscheck_head_stream_pairing(
    source_indices: tuple[int, ...] | list[int],
    target_indices: tuple[int, ...] | list[int],
    source_positions: list[tuple[float, float, float]],
    target_positions: list[tuple[float, float, float]],
    seed: int = 2026,
    iterations: int = 1000,
) -> dict[str, Any]:
    if not source_indices or len(source_indices) != len(target_indices):
        raise FaceBonePointAuditError("head stream candidate index arrays must be equal and nonempty")
    if iterations < 1:
        raise FaceBonePointAuditError("permutation control requires at least one iteration")
    if any(index < 0 or index >= len(source_positions) for index in source_indices):
        raise FaceBonePointAuditError("stream-A candidate index exceeds common FACE mesh-0 range")
    if any(index < 0 or index >= len(target_positions) for index in target_indices):
        raise FaceBonePointAuditError("stream-C candidate index exceeds player FACE mesh-0 range")

    paired_source = [source_positions[index] for index in source_indices]
    paired_target = [target_positions[index] for index in target_indices]
    paired_distances = [
        math.dist(source, target)
        for source, target in zip(paired_source, paired_target)
    ]

    def rms(left: list[tuple[float, float, float]],
            right: list[tuple[float, float, float]]) -> float:
        return math.sqrt(
            sum((a[axis] - b[axis]) ** 2
                for a, b in zip(left, right) for axis in range(3))
            / (len(left) * 3)
        )

    paired_rms = rms(paired_source, paired_target)
    rng = random.Random(seed)
    random_rms = []
    for _ in range(iterations):
        shuffled_target = paired_target[:]
        rng.shuffle(shuffled_target)
        random_rms.append(rms(paired_source, shuffled_target))
    ordered_random_rms = sorted(random_rms)

    return {
        "point_count": len(source_indices),
        "stream_a_candidate_index_domain": {
            "mesh_candidate": "common_faceHi_mesh0",
            "vertex_count": len(source_positions),
            "min_index": min(source_indices),
            "max_index": max(source_indices),
            "unique_index_count": len(set(source_indices)),
            "all_indices_in_range": True,
        },
        "stream_c_candidate_index_domain": {
            "mesh_candidate": "player100117_face_mesh0",
            "vertex_count": len(target_positions),
            "min_index": min(target_indices),
            "max_index": max(target_indices),
            "unique_index_count": len(set(target_indices)),
            "all_indices_in_range": True,
        },
        "paired_position_distance_in_raw_model_space": {
            "rms": paired_rms,
            "median": statistics.median(paired_distances),
            "p95": sorted(paired_distances)[max(0, int(len(paired_distances) * 0.95) - 1)],
            "maximum": max(paired_distances),
        },
        "random_permutation_control": {
            "seed": seed,
            "iterations": iterations,
            "median_rms": statistics.median(random_rms),
            "p10_rms": ordered_random_rms[max(0, int(iterations * 0.10) - 1)],
            "minimum_rms": ordered_random_rms[0],
            "permutations_at_or_below_candidate_rms": sum(
                value <= paired_rms for value in random_rms
            ),
        },
        "relative_rms_improvement_vs_random_median": (
            statistics.median(random_rms) - paired_rms
        ) / statistics.median(random_rms),
        "candidate_pairing_beats_all_random_controls": all(
            value > paired_rms for value in random_rms
        ),
        "semantics_verified": False,
        "interpretation": (
            "Stream A range is tested against common faceHi mesh-0 and stream C range against "
            "player100117 FACE mesh-0 as candidate domains only. Paired raw model-space positions "
            "are compared with deterministic random target permutations; the relative RMS improvement "
            "must be interpreted as an effect-size diagnostic, not proof of correspondence. The "
            "candidate assignments do not prove stream roles, topology mapping, morph semantics, "
            "runtime binding, or deformation."
        ),
    }


def decode_common_facehi_wesys(raw: bytes) -> bytes:
    if len(raw) < 16 or raw[3:8] != b"WESYS":
        raise FaceBonePointAuditError("common faceHi source is not a 16-byte WESYS wrapper")
    compressed_size = int.from_bytes(raw[8:12], "big")
    expected_size = int.from_bytes(raw[12:16], "big")
    if compressed_size != len(raw) - 16 or expected_size <= 0 or expected_size > 8 * 1024 * 1024:
        raise FaceBonePointAuditError("common faceHi WESYS size fields are invalid")
    decompressor = zlib.decompressobj()
    payload = decompressor.decompress(raw[16:], expected_size + 1)
    if len(payload) > expected_size or decompressor.unconsumed_tail:
        raise FaceBonePointAuditError("common faceHi WESYS output exceeds declared size")
    payload += decompressor.flush(expected_size + 1 - len(payload))
    if (len(payload) != expected_size or not decompressor.eof
            or decompressor.unused_data or decompressor.unconsumed_tail):
        raise FaceBonePointAuditError("common faceHi WESYS stream is not strictly complete")
    return payload


def audit(
    facebonepoint_path: Path,
    manifest_path: Path,
    face_model_path: Path,
    common_face_model_path: Path | None = None,
) -> dict[str, Any]:
    raw = facebonepoint_path.read_bytes()
    if sha256(raw) != PINNED_FACEBONEPOINT_WRAPPER_SHA256:
        raise FaceBonePointAuditError("facebonepoint WESYS wrapper hash mismatch")
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    source = manifest.get("source_cpk", {})
    entry = manifest.get("entry", {})
    if (source.get("sha256") != PINNED_CPK_SHA256 or source.get("pinned") is not True
            or entry.get("path") != "common/character1/model/character/face/montage/facebonepoint.bin"
            or entry.get("id") != 3741
            or entry.get("decoded_sha256") != PINNED_FACEBONEPOINT_WRAPPER_SHA256
            or entry.get("stored_bytes") != 5086 or entry.get("decoded_bytes") != 5086):
        raise FaceBonePointAuditError("facebonepoint manifest does not match pinned CPK entry")
    payload = decode_facebonepoint_wesys(raw)
    if sha256(payload) != PINNED_FACEBONEPOINT_DECODED_SHA256:
        raise FaceBonePointAuditError("decoded facebonepoint payload hash mismatch")

    face_raw = face_model_path.read_bytes()
    if sha256(face_raw) != PINNED_FACE_WRAPPER_SHA256:
        raise FaceBonePointAuditError("player100117 FACE MODEL wrapper hash mismatch")
    if len(face_raw) < 16 or face_raw[3:8] != b"WESYS":
        raise FaceBonePointAuditError("player100117 FACE MODEL is not WESYS wrapped")
    face_size = int.from_bytes(face_raw[12:16], "big")
    if face_size != 188720:
        raise FaceBonePointAuditError("player100117 FACE MODEL declared decoded size mismatch")
    dec = zlib.decompressobj()
    face_payload = dec.decompress(face_raw[16:], face_size + 1) + dec.flush()
    if (len(face_payload) != face_size or not dec.eof
            or dec.unused_data or dec.unconsumed_tail
            or sha256(face_payload) != PINNED_FACE_DECODED_SHA256):
        raise FaceBonePointAuditError("player100117 FACE MODEL decoded hash/stream mismatch")

    parsed = parse_facebonepoint_payload(payload)
    face_names, face_matrices, positions = parse_face_mesh0_positions(face_payload)
    if len(face_names) != 38 or len(face_matrices) != 38 or len(positions) != 1374:
        raise FaceBonePointAuditError(
            "player100117 FACE palette/matrix/mesh0 counts differ from pinned source profile"
        )
    comparison = crosscheck_named_points(
        parsed["descriptors"], face_names, face_matrices, positions
    )
    head = next(row for row in parsed["descriptors"] if row["point_count"] == 1400)
    common_face_info = None
    common_anchor_comparison = None
    head_pairing = None
    if common_face_model_path is not None:
        common_raw = common_face_model_path.read_bytes()
        if sha256(common_raw) != PINNED_COMMON_FACEHI_WRAPPER_SHA256:
            raise FaceBonePointAuditError("common faceHi MODEL wrapper hash mismatch")
        common_payload = decode_common_facehi_wesys(common_raw)
        common_names, common_matrices, common_positions = parse_face_mesh0_positions(common_payload)
        common_anchor_comparison = crosscheck_named_points(
            parsed["descriptors"], common_names, common_matrices, common_positions
        )
        if len(common_names) != 33 or len(common_matrices) != 33 or len(common_positions) != 1730:
            raise FaceBonePointAuditError(
                "common faceHi palette/matrix/mesh0 counts differ from pinned source profile"
            )
        head_pairing = crosscheck_head_stream_pairing(
            head["stream_a_u32"], head["stream_c_u32"],
            common_positions, positions,
        )
        common_face_info = {
            "model": "common/character1/model/character/face/common/faceHi.model",
            "wrapper_sha256": sha256(common_raw),
            "decoded_bytes": len(common_payload),
            "bone_name_count": len(common_names),
            "matrix_count": len(common_matrices),
            "mesh0_vertex_count": len(common_positions),
        }
    head_stream_summary = {}
    for field in ("stream_a_u32", "stream_c_u32"):
        values = head[field]
        head_stream_summary[field] = {
            "value_count": len(values),
            "min_value": min(values),
            "max_value": max(values),
            "unique_value_count": len(set(values)),
        }
    head_stream_summary["stream_b_f32"] = {
        "value_count": len(head["stream_b_f32"]),
        "min_value": min(head["stream_b_f32"]),
        "max_value": max(head["stream_b_f32"]),
        "all_values_exactly_one": all(value == 1.0 for value in head["stream_b_f32"]),
    }
    return {
        "schema": "keeyx.pes18.facebonepoint-player100117-point-crosscheck.v1",
        "status": "facebonepoint_structure_and_named_point_crosscheck_complete",
        "sources": {
            "dt32_cpk_sha256": PINNED_CPK_SHA256,
            "facebonepoint_wrapper_sha256": sha256(raw),
            "facebonepoint_decoded_sha256": sha256(payload),
            "player100117_face_wrapper_sha256": sha256(face_raw),
            "player100117_face_decoded_sha256": sha256(face_payload),
            "common_faceHi_wrapper_sha256": (
                sha256(common_face_model_path.read_bytes())
                if common_face_model_path is not None else None
            ),
        },
        "facebonepoint_structure": {
            "decoded_bytes": len(payload),
            **{key: value for key, value in parsed.items() if key != "descriptors"},
            "descriptor_names": [row["raw_name"] for row in parsed["descriptors"]],
            "head_1400_point_stream_summary": head_stream_summary,
        },
        "player100117_face_mesh0": {
            "vertex_count": len(positions),
            "matrix_palette_count": len(face_names),
        },
        "named_single_point_crosscheck": comparison,
        "common_faceHi_reference_model": common_face_info,
        "common_faceHi_named_single_point_crosscheck": common_anchor_comparison,
        "head_stream_candidate_pairing_diagnostic": head_pairing,
        "gates": {
            "pinned_facebonepoint_and_player100117_sources_verified": True,
            "31_descriptor_records_structurally_validated": parsed["descriptor_count"] == 31,
            "all_stream_pointers_bounded_nonoverlapping": parsed["stream_intervals_non_overlapping"],
            "named_point_ids_correlate_with_inverse_face_matrix_translation": (
                comparison["either_stream_matches_within_5e_5"] >= 25
            ),
            "stream_a_semantics_as_source_vertex_index_verified": False,
            "stream_c_semantics_as_target_vertex_index_verified": False,
            "head_stream_indices_fit_candidate_common_and_player_mesh_domains": (
                head_pairing is not None
                and head_pairing["stream_a_candidate_index_domain"]["all_indices_in_range"]
                and head_pairing["stream_c_candidate_index_domain"]["all_indices_in_range"]
            ),
            "head_stream_pairing_beats_1000_random_controls": (
                head_pairing is not None
                and head_pairing["candidate_pairing_beats_all_random_controls"]
            ),
            "common_faceHi_named_single_point_crosscheck_complete": (
                common_anchor_comparison is not None
                and common_anchor_comparison["matrix_name_match_count"] == 26
            ),
            "common_faceHi_stream_a_matches_inverse_anchors_within_5e_5": (
                common_anchor_comparison is not None
                and common_anchor_comparison["stream_a_matches_within_5e_5"] == 26
            ),
            "common_faceHi_stream_c_matches_inverse_anchors_within_5e_5": (
                common_anchor_comparison is not None
                and common_anchor_comparison["stream_c_matches_within_5e_5"] == 26
            ),
            "facebonepoint_to_player100117_runtime_binding_verified": False,
            "renderer_parent_equivalence_verified": False,
            "runtime_deformation_verified": False,
            "production_skinning_approved": False,
        },
        "limitations": [
            "The 31 descriptors are structurally parsed, but stream A/B/C names remain neutral raw labels because their semantic source/target roles are not documented.",
            "All 26 one-point descriptor names must match the player100117 FACE palette exactly; no numeric-prefix or alias normalization is applied.",
            "One named point record (skf_cheek_l) does not match either candidate stream index within tolerance; skf_cheek_r is an outlier in stream A but matches stream C. These exceptions remain explicit.",
            "The four two-point eyelid records have no exact one-to-one palette name match and are not used to infer eyelid render parenting.",
            "Stream A and C are independently tested against both common faceHi and player100117 inverse same-name matrix anchors. This cross-model comparison is diagnostic only; lack of a common faceHi anchor match does not by itself identify the stream's actual domain.",
            "The 1,400-point _head descriptor is compared against common faceHi and player100117 mesh-0 candidate index domains; range fit and a random-permutation comparison do not prove source/target or morph semantics. The paired-index RMS advantage over random controls is small and is not an acceptance gate.",
            "A point-to-matrix numeric match is a cross-source position correspondence only. It does not prove skinning weight binding, renderParent, animation or runtime behavior.",
        ],
        "production_decision": "NOT_APPROVED",
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--facebonepoint", type=Path, required=True)
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--face-model", type=Path, required=True)
    parser.add_argument("--common-face-model", type=Path)
    parser.add_argument("--output-json", type=Path, required=True)
    args = parser.parse_args()
    report = audit(args.facebonepoint, args.manifest, args.face_model, args.common_face_model)
    args.output_json.parent.mkdir(parents=True, exist_ok=True)
    args.output_json.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    comparison = report["named_single_point_crosscheck"]
    common_comparison = report["common_faceHi_named_single_point_crosscheck"]
    head_pairing = report["head_stream_candidate_pairing_diagnostic"]
    summary = {
        "status": report["status"],
        "descriptor_count": report["facebonepoint_structure"]["descriptor_count"],
        "point_count_profile": report["facebonepoint_structure"]["point_count_profile"],
        "face_mesh0_vertices": report["player100117_face_mesh0"]["vertex_count"],
        "common_faceHi_mesh0_vertices": (
            report["common_faceHi_reference_model"]["mesh0_vertex_count"]
            if report["common_faceHi_reference_model"] else None
        ),
        "head_stream_candidate_pairing_beats_all_random_controls": (
            head_pairing["candidate_pairing_beats_all_random_controls"]
            if head_pairing else None
        ),
        "head_stream_relative_rms_improvement_vs_random_median": (
            head_pairing["relative_rms_improvement_vs_random_median"]
            if head_pairing else None
        ),
        "common_faceHi_anchor_matrix_match_count": (
            common_comparison["matrix_name_match_count"]
            if common_comparison else None
        ),
        "common_faceHi_stream_a_anchor_matches_within_5e_5": (
            common_comparison["stream_a_matches_within_5e_5"]
            if common_comparison else None
        ),
        "common_faceHi_stream_c_anchor_matches_within_5e_5": (
            common_comparison["stream_c_matches_within_5e_5"]
            if common_comparison else None
        ),
        "matrix_name_match_count": comparison["matrix_name_match_count"],
        "exact_name_match_count": comparison["exact_name_match_count"],
        "stream_a_matches_within_5e_5": comparison["stream_a_matches_within_5e_5"],
        "stream_c_matches_within_5e_5": comparison["stream_c_matches_within_5e_5"],
        "either_stream_matches_within_5e_5": comparison["either_stream_matches_within_5e_5"],
        "gates": report["gates"],
        "production_decision": report["production_decision"],
    }
    print(json.dumps(summary, ensure_ascii=False, indent=2))
    return 0 if comparison["matrix_name_match_count"] == 26 else 2


if __name__ == "__main__":
    raise SystemExit(main())
