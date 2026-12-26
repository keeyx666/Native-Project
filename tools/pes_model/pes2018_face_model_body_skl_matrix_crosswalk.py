#!/usr/bin/env python3
"""Read-only MODEL v19 FACE palette/matrix crosswalk against exact dt32 body.skl.

The affine calculation is diagnostic only. It never labels matrices as bind or
inverse-bind matrices and never creates a production asset.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import struct
from pathlib import Path
from typing import Any

MODEL_MAGIC = b"MODEL\0\0\0"
BASIS_TOLERANCE = 1e-4
RECIPROCAL_TOLERANCE = 1e-4
EXPECTED_BODY_SKL_SOURCE_SHA256 = "114e3d397e5c381047888627c0ec1fa643059c2f172753c37ae09215933b3e6e"
EXPECTED_BODY_SKL_DECODED_SHA256 = "e9ed0332585e3f150ef7c3282bdb899d1227a89173de6888854374f7ab5cd81a"


class CrosswalkError(ValueError):
    """Invalid MODEL or body.skl audit input."""


def _u32(data: bytes, offset: int) -> int:
    if offset < 0 or offset + 4 > len(data):
        raise CrosswalkError(f"u32 outside payload at {offset}")
    return struct.unpack_from(">I", data, offset)[0]


def _array(data: bytes, base: int, *, record_size: int | None = None,
           count: int | None = None, header_bytes: int | None = None) -> dict[str, int]:
    if base < 0 or base + 12 > len(data):
        raise CrosswalkError(f"array header outside payload at {base}")
    relative, actual_count, actual_size = struct.unpack_from(">3I", data, base)
    actual_header_bytes = relative - 12
    if actual_header_bytes < 0:
        raise CrosswalkError(f"invalid array relative offset at {base}: {relative}")
    if record_size is not None and actual_size != record_size:
        raise CrosswalkError(f"array record size mismatch at {base}: {actual_size} != {record_size}")
    if count is not None and actual_count != count:
        raise CrosswalkError(f"array count mismatch at {base}: {actual_count} != {count}")
    if header_bytes is not None and actual_header_bytes != header_bytes:
        raise CrosswalkError(f"array header-byte count mismatch at {base}: {actual_header_bytes} != {header_bytes}")
    records = base + relative
    if records > len(data) or actual_count * actual_size > len(data) - records:
        raise CrosswalkError(f"array records exceed payload at {base}")
    return {"relative": relative, "count": actual_count, "record_size": actual_size,
            "records": records, "header_bytes": actual_header_bytes}


def _cstring(data: bytes, offset: int, limit: int) -> str:
    if offset < 0 or offset >= limit or limit > len(data):
        raise CrosswalkError(f"string target outside permitted range: {offset}..{limit}")
    end = data.find(b"\0", offset, limit)
    if end < 0:
        raise CrosswalkError(f"unterminated string at {offset}")
    try:
        value = data[offset:end].decode("ascii")
    except UnicodeDecodeError as exc:
        raise CrosswalkError(f"non-ASCII name at {offset}") from exc
    if not value or not value.isprintable():
        raise CrosswalkError(f"empty or non-printable name at {offset}")
    return value


def _matrix3x4(values: list[float] | tuple[float, ...]) -> list[list[float]]:
    if len(values) != 12 or not all(math.isfinite(float(v)) for v in values):
        raise CrosswalkError("expected twelve finite matrix floats")
    v = [float(x) for x in values]
    return [v[0:4], v[4:8], v[8:12]]


def _det3(m: list[list[float]]) -> float:
    a, b, c = m[0][:3], m[1][:3], m[2][:3]
    return (a[0] * (b[1] * c[2] - b[2] * c[1])
            - a[1] * (b[0] * c[2] - b[2] * c[0])
            + a[2] * (b[0] * c[1] - b[1] * c[0]))


def basis_metrics(matrix: list[list[float]]) -> dict[str, float | bool]:
    rows = [row[:3] for row in matrix]
    norms = [math.sqrt(sum(x * x for x in row)) for row in rows]
    dots = [sum(rows[a][k] * rows[b][k] for k in range(3))
            for a, b in ((0, 1), (0, 2), (1, 2))]
    determinant = _det3(matrix)
    norm_deviation = max(abs(value - 1.0) for value in norms)
    max_abs_dot = max(abs(value) for value in dots)
    proper = (norm_deviation <= BASIS_TOLERANCE
              and max_abs_dot <= BASIS_TOLERANCE
              and abs(determinant - 1.0) <= BASIS_TOLERANCE)
    return {"max_row_norm_deviation": norm_deviation,
            "max_abs_row_dot": max_abs_dot,
            "determinant": determinant,
            "proper_orthonormal_basis": proper}


def inverse_orthonormal_affine(matrix: list[list[float]]) -> list[list[float]]:
    """Candidate row-major affine inverse; use only after the basis gate passes."""
    r = [row[:3] for row in matrix]
    t = [row[3] for row in matrix]
    rt = [[r[col][row] for col in range(3)] for row in range(3)]
    it = [-sum(rt[row][col] * t[col] for col in range(3)) for row in range(3)]
    return [[*rt[row], it[row]] for row in range(3)]


def _compose_affine(a: list[list[float]], b: list[list[float]]) -> list[list[float]]:
    r = [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]
    t = [sum(a[i][k] * b[k][3] for k in range(3)) + a[i][3] for i in range(3)]
    return [[*r[i], t[i]] for i in range(3)]


def _identity_error(matrix: list[list[float]]) -> float:
    target = [[1.0, 0.0, 0.0, 0.0],
              [0.0, 1.0, 0.0, 0.0],
              [0.0, 0.0, 1.0, 0.0]]
    return max(abs(matrix[i][j] - target[i][j]) for i in range(3) for j in range(4))


def parse_model(path: Path) -> dict[str, Any]:
    data = path.read_bytes()
    if len(data) < 36 or data[:8] != MODEL_MAGIC:
        raise CrosswalkError("invalid decoded MODEL header")
    unknown, version, unknown2, flags = struct.unpack_from(">HHII", data, 12)
    if unknown != 0 or version != 19 or flags not in (0, 4):
        raise CrosswalkError(f"unsupported MODEL header: unknown={unknown}, version={version}, flags={flags}")

    root = _u32(data, 8) + 8
    root_array = _array(data, root, record_size=4, count=11, header_bytes=0)
    sections = [root + _u32(data, root_array["records"] + i * 4) for i in range(11)]
    if any(section < 0 or section + 12 > len(data) for section in sections):
        raise CrosswalkError("root section pointer outside payload")

    name_array = _array(data, sections[5], record_size=4, count=40, header_bytes=0)
    names = [_cstring(data, sections[5] + _u32(data, name_array["records"] + i * 4), sections[6])
             for i in range(name_array["count"])]
    if len(set(names)) != len(names):
        raise CrosswalkError("face bone-name table contains duplicates")

    section0 = _array(data, sections[0], record_size=4, count=5, header_bytes=0)
    matrices: list[list[float]] = []
    groups: dict[int, list[int]] = {}
    section0_children = []
    for slot in range(section0["count"]):
        child = sections[0] + _u32(data, section0["records"] + slot * 4)
        child_array = _array(data, child, record_size=12, header_bytes=4)
        if _u32(data, child + 12) != 2:
            raise CrosswalkError(f"Section 0 child {slot} has unexpected marker")
        child_types = []
        for index in range(child_array["count"]):
            entry_offset, entry_type, entry_count = struct.unpack_from(
                ">3I", data, child_array["records"] + index * 12)
            target = child + entry_offset
            if entry_type == 7:
                if entry_count != 1 or target < child or target + 48 > sections[1]:
                    raise CrosswalkError(f"invalid Section 0 matrix record {slot}:{index}")
                values = list(struct.unpack_from(">12f", data, target))
                if not all(math.isfinite(value) for value in values):
                    raise CrosswalkError(f"non-finite Section 0 matrix {slot}:{index}")
                matrices.append(values)
            elif entry_type == 1:
                end = target + entry_count * 2
                if target < child or end > sections[1]:
                    raise CrosswalkError(f"invalid Section 0 bone-index array {slot}:{index}")
                ids = list(struct.unpack_from(">" + "H" * entry_count, data, target)) if entry_count else []
                if any(value >= len(names) for value in ids):
                    raise CrosswalkError(f"Section 0 group {slot}:{index} has out-of-range global ID")
                groups[child] = ids
            else:
                raise CrosswalkError(f"unsupported Section 0 record type {entry_type}")
            child_types.append({"type": entry_type, "count": entry_count})
        section0_children.append({"slot": slot, "base": child,
                                  "record_count": child_array["count"],
                                  "record_size": child_array["record_size"],
                                  "entries": child_types})
    if len(matrices) != len(names):
        raise CrosswalkError(f"face names/matrices mismatch: {len(names)}/{len(matrices)}")
    if len(groups) != 4:
        raise CrosswalkError(f"expected four face mesh bone groups, got {len(groups)}")

    mesh_array = _array(data, sections[4], record_size=24, count=4, header_bytes=0)
    meshes = []
    for mesh_index in range(mesh_array["count"]):
        record = mesh_array["records"] + mesh_index * mesh_array["record_size"]
        geometry_rel, group_pointer_rel, annotation, material_rel, section10_rel = struct.unpack_from(
            ">iIIii", data, record)
        if geometry_rel == 0:
            raise CrosswalkError(f"mesh {mesh_index} has null geometry offset")
        group_ids: list[int] = []
        if group_pointer_rel:
            pointer = sections[4] + group_pointer_rel
            pointer_array = _array(data, pointer, record_size=4, count=1, header_bytes=0)
            group_relative = struct.unpack_from(">i", data, pointer_array["records"])[0]
            group_base = sections[4] + group_relative
            if group_base not in groups:
                raise CrosswalkError(f"mesh {mesh_index} cannot resolve Section 0 group")
            group_ids = groups[group_base]
        meshes.append({"mesh_index": mesh_index,
                       "bone_group_global_ids": group_ids,
                       "bone_group_names": [names[value] for value in group_ids],
                       "bone_group_size": len(group_ids) if group_pointer_rel else None,
                       "has_group_pointer": bool(group_pointer_rel),
                       "annotation_field": annotation,
                       "material_pointer_nonzero": material_rel != 0})

    section2 = _array(data, sections[2], record_size=8, count=5, header_bytes=0)
    section2_strings = []
    for index in range(section2["count"]):
        relative, reserved = struct.unpack_from(">2I", data, section2["records"] + index * 8)
        if reserved != 0:
            raise CrosswalkError(f"Section 2 string record {index} has non-zero reserved word")
        section2_strings.append(_cstring(data, sections[2] + relative, sections[3]))

    section3 = _array(data, sections[3], record_size=28, count=6, header_bytes=0)
    section3_words = [list(struct.unpack_from(">7I", data, section3["records"] + i * 28))
                      for i in range(section3["count"])]

    section6 = _array(data, sections[6], record_size=4, count=4, header_bytes=0)
    section6_strings = [_cstring(data, sections[6] + _u32(data, section6["records"] + i * 4), sections[7])
                        for i in range(section6["count"])]

    section7 = _array(data, sections[7], record_size=4, count=2, header_bytes=0)
    section7_targets = [sections[7] + _u32(data, section7["records"] + i * 4)
                        for i in range(section7["count"])]
    if any(target < sections[7] or target >= len(data) for target in section7_targets):
        raise CrosswalkError("Section 7 opaque-block pointer outside payload")
    section7_opaque_blocks = []
    for index, start in enumerate(section7_targets):
        later = [target for target in section7_targets if target > start]
        end = min(later) if later else len(data)
        if end <= start:
            raise CrosswalkError(f"Section 7 opaque block {index} has invalid range")
        block = data[start:end]
        section7_opaque_blocks.append({"index": index, "relative_offset": start - sections[7],
                                       "size_bytes": len(block), "sha256": hashlib.sha256(block).hexdigest(),
                                       "raw_hex": block.hex()})

    section_layouts = []
    for index, base in enumerate(sections):
        relative, count, width = struct.unpack_from(">3I", data, base)
        section_layouts.append({"section": index, "base_offset": base, "relative_offset": relative,
                                "record_count": count, "record_width": width})

    face_basis = [basis_metrics(_matrix3x4(values)) for values in matrices]
    return {
        "model_file": path.name,
        "model_size_bytes": len(data),
        "model_sha256": hashlib.sha256(data).hexdigest(),
        "model_version": version,
        "root_section_count": len(sections),
        "bone_name_count": len(names),
        "bone_names": names,
        "bone_matrix_count": len(matrices),
        "bone_matrices_12f": matrices,
        "face_basis_metrics": face_basis,
        "section_layouts": section_layouts,
        "section0_children": section0_children,
        "mesh_bone_groups": meshes,
        "section2_strings": section2_strings,
        "section3_raw_u32_records": section3_words,
        "section6_strings": section6_strings,
        "section7_opaque_blocks": section7_opaque_blocks,
        "section3_records_all_same": all(row == section3_words[0] for row in section3_words),
        "hierarchy_status": "no parent-child relation parsed from Section 0, Section 3 or Section 5 by this tool",
    }


def validate_body_skl_audit(audit: dict[str, Any]) -> tuple[dict[str, dict[str, Any]], dict[int, dict[str, Any]]]:
    if audit.get("format") != "keeyx-pes2018-wesys-skl-v1":
        raise CrosswalkError("unexpected body.skl audit format")
    if audit.get("source_sha256") != EXPECTED_BODY_SKL_SOURCE_SHA256:
        raise CrosswalkError("body.skl wrapper SHA-256 does not match the pinned dt32 source")
    if audit.get("decoded_sha256") != EXPECTED_BODY_SKL_DECODED_SHA256:
        raise CrosswalkError("decoded body.skl SHA-256 does not match the pinned dt32 source")
    if audit.get("source_size_bytes") != 3246 or audit.get("decoded_size_bytes") != 5240:
        raise CrosswalkError("body.skl source/decoded sizes do not match the pinned dt32 source")
    header = audit.get("header", {})
    validation = audit.get("validation", {})
    records = audit.get("records", [])
    if (header.get("endianness") != "big" or header.get("magic") != 12
            or header.get("record_size_bytes") != 56 or header.get("bone_count") != 76):
        raise CrosswalkError("body.skl header does not match the pinned 76-record layout")
    if not isinstance(records, list) or not records:
        raise CrosswalkError("body.skl audit has no records")
    if header.get("bone_count") != len(records) or validation.get("record_count_matches_header") is not True:
        raise CrosswalkError("body.skl record count does not match its header")
    if validation.get("bone_names_unique") is not True or validation.get("parent_chains_acyclic") is not True:
        raise CrosswalkError("body.skl name/parent validation did not pass")
    by_name: dict[str, dict[str, Any]] = {}
    by_index: dict[int, dict[str, Any]] = {}
    for row in records:
        name = str(row.get("name", ""))
        index = int(row.get("index", -1))
        parent = int(row.get("parent_index", -2))
        values = row.get("raw_float_payload_12")
        if not name or name in by_name or index in by_index:
            raise CrosswalkError("body.skl has empty/duplicate name or index")
        if parent < -1 or parent >= len(records) or parent == index:
            raise CrosswalkError(f"body.skl parent index invalid for {name}")
        if not isinstance(values, list) or len(values) != 12 or not all(math.isfinite(float(v)) for v in values):
            raise CrosswalkError(f"body.skl transform payload invalid for {name}")
        by_name[name] = row
        by_index[index] = row
    for index in range(len(records)):
        if index not in by_index:
            raise CrosswalkError("body.skl record indexes are not contiguous")
        seen: set[int] = set()
        current = index
        while current >= 0:
            if current in seen:
                raise CrosswalkError("body.skl parent graph contains a cycle")
            seen.add(current)
            current = int(by_index[current]["parent_index"])
    return by_name, by_index


def build_crosswalk(model_path: Path, body_audit_path: Path) -> dict[str, Any]:
    face = parse_model(model_path)
    body_audit = json.loads(body_audit_path.read_text(encoding="utf-8"))
    body_by_name, body_by_index = validate_body_skl_audit(body_audit)
    matches = []
    missing = []
    for face_index, name in enumerate(face["bone_names"]):
        body_row = body_by_name.get(name)
        if body_row is None:
            missing.append(name)
            continue
        face_matrix = _matrix3x4(face["bone_matrices_12f"][face_index])
        body_matrix = _matrix3x4(body_row["raw_float_payload_12"])
        face_metrics = face["face_basis_metrics"][face_index]
        body_metrics = basis_metrics(body_matrix)
        parent_index = int(body_row["parent_index"])
        parent = body_by_index[parent_index]["name"] if parent_index >= 0 else None
        result: dict[str, Any] = {
            "face_palette_index": face_index,
            "bone_name": name,
            "body_skl_record_index": int(body_row["index"]),
            "body_skl_parent_index": parent_index,
            "body_skl_parent_name": parent,
            "face_basis": face_metrics,
            "body_skl_basis": body_metrics,
            "candidate_affine_3x4": None,
        }
        if face_metrics["proper_orthonormal_basis"] and body_metrics["proper_orthonormal_basis"]:
            inverse_face = inverse_orthonormal_affine(face_matrix)
            inverse_body = inverse_orthonormal_affine(body_matrix)
            f_times_b = _compose_affine(face_matrix, body_matrix)
            b_times_f = _compose_affine(body_matrix, face_matrix)
            error = max(_identity_error(f_times_b), _identity_error(b_times_f))
            result["candidate_affine_3x4"] = {
                "face_vs_inverse_body_max_abs": max(
                    abs(face_matrix[i][j] - inverse_body[i][j]) for i in range(3) for j in range(4)),
                "inverse_face_vs_body_max_abs": max(
                    abs(inverse_face[i][j] - body_matrix[i][j]) for i in range(3) for j in range(4)),
                "face_times_body_max_identity_error": _identity_error(f_times_b),
                "body_times_face_max_identity_error": _identity_error(b_times_f),
                "max_bidirectional_identity_error": error,
                "passes_reciprocal_tolerance_1e_4": error <= RECIPROCAL_TOLERANCE,
            }
        matches.append(result)

    face_basis = face["face_basis_metrics"]
    all_face_basis_pass = all(row["proper_orthonormal_basis"] for row in face_basis)
    compared_errors = [row["candidate_affine_3x4"]["max_bidirectional_identity_error"]
                       for row in matches if row["candidate_affine_3x4"] is not None]
    all_reciprocal = len(compared_errors) == len(matches) and all(
        value <= RECIPROCAL_TOLERANCE for value in compared_errors)
    hierarchy_chain = []
    for name in ("sk_chest", "sk_neck", "sk_head"):
        row = body_by_name.get(name)
        if row is not None:
            parent_index = int(row["parent_index"])
            parent_name = body_by_index[parent_index]["name"] if parent_index >= 0 else None
            hierarchy_chain.append({
                "bone_name": name,
                "parent_index": parent_index,
                "parent_name": parent_name,
                "parent_present_in_face_palette": (
                    parent_name in face["bone_names"] if parent_name is not None else None),
            })
    dsk_roots = [{"bone_name": row["bone_name"], "body_skl_record_index": row["body_skl_record_index"]}
                 for row in matches if row["bone_name"].startswith("dsk_")
                 and row["body_skl_parent_index"] == -1]
    return {
        "format": "keeyx-pes18-face-model-v19-body-skl-matrix-crosswalk-v1",
        "source": {
            "face_model_file": face["model_file"],
            "face_model_size_bytes": face["model_size_bytes"],
            "face_model_sha256": face["model_sha256"],
            "body_skl_file": body_audit.get("source_file"),
            "body_skl_wrapper_size_bytes": body_audit.get("source_size_bytes"),
            "body_skl_wrapper_sha256": body_audit.get("source_sha256"),
            "body_skl_decoded_size_bytes": body_audit.get("decoded_size_bytes"),
            "body_skl_decoded_sha256": body_audit.get("decoded_sha256"),
        },
        "face_model": {
            "version": face["model_version"],
            "root_section_count": face["root_section_count"],
            "bone_name_count": face["bone_name_count"],
            "bone_matrix_count": face["bone_matrix_count"],
            "all_40_face_matrix_bases_pass_orthonormal_proper_rotation_check": all_face_basis_pass,
            "max_row_norm_deviation": max(row["max_row_norm_deviation"] for row in face_basis),
            "max_abs_row_dot": max(row["max_abs_row_dot"] for row in face_basis),
            "determinant_min": min(row["determinant"] for row in face_basis),
            "determinant_max": max(row["determinant"] for row in face_basis),
            "section_layouts": face["section_layouts"],
            "section0_children": face["section0_children"],
            "mesh_bone_groups": face["mesh_bone_groups"],
            "section2_strings": face["section2_strings"],
            "section3_records_all_same": face["section3_records_all_same"],
            "section3_raw_u32_records": face["section3_raw_u32_records"],
            "section6_strings": face["section6_strings"],
            "section7_opaque_blocks": face["section7_opaque_blocks"],
            "hierarchy_status": face["hierarchy_status"],
        },
        "body_skl": {
            "bone_count": len(body_by_name),
            "root_count": body_audit.get("validation", {}).get("root_count"),
            "parent_indices_validated": body_audit.get("validation", {}).get("parent_indices_in_range"),
            "parent_chains_acyclic": body_audit.get("validation", {}).get("parent_chains_acyclic"),
        },
        "summary": {
            "same_name_match_count": len(matches),
            "face_palette_names_missing_from_body_skl_count": len(missing),
            "face_palette_names_missing_from_body_skl": missing,
            "matched_names": [row["bone_name"] for row in matches],
            "matched_matrix_pairs_with_proper_basis_count": len(compared_errors),
            "all_matched_matrix_pairs_reciprocal_under_candidate_affine_convention": all_reciprocal,
            "max_bidirectional_matrix_identity_error": max(compared_errors) if compared_errors else None,
            "reciprocal_tolerance": RECIPROCAL_TOLERANCE,
            "candidate_convention": (
                "row-major 3x4 affine representation with the three basis rows in columns 0..2 "
                "and offset in column 3; inverse computed as R-transpose and -R-transpose*t "
                "only after both 3x3 bases pass the proper-orthonormal check"
            ),
            "face_body_structural_parent_chain": hierarchy_chain,
            "matched_dsk_roots_in_body_skl": dsk_roots,
            "face_hierarchy_proven": False,
            "matrix_semantics_proven": False,
            "inverse_bind_semantics_proven": False,
            "runtime_coordinate_space_proven": False,
            "row_vs_column_vector_runtime_convention_proven": False,
            "animation_tracks_mapped": False,
            "posed_deformation_validated": False,
            "production_asset_approved": False,
        },
        "matches": matches,
        "evidence_limits": [
            "Same-name matrix reciprocity is a numerical finding under one tested affine interpretation, not proof of bind or inverse-bind semantics.",
            "The 31 skf_* face deformation names are not present in the exact dt32 body.skl name table.",
            "The body.skl parent table supplies only partial hierarchy for matching structural bones; it does not define the missing face-specific parent links.",
            "The parsed Section 0 palette/index maps, Section 3 records, and Section 5 name table do not provide a proven face parent-child graph.",
            "Section 2 and Section 6 pointers resolve to strings; Section 7 pointers resolve to opaque numeric blocks whose semantics are not assigned.",
            "Hierarchy absence across the entire MODEL/package is not proven.",
            "No animation channels, runtime transform evaluation, posed deformation, or renderer validation is included.",
        ],
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("model", type=Path, help="decoded MODEL v19 payload")
    parser.add_argument("body_skl_audit", type=Path, help="JSON produced by pes2018_wesys_skl_parser.py")
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    report = build_crosswalk(args.model, args.body_skl_audit)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({"source": report["source"], "face_model": report["face_model"],
                      "body_skl": report["body_skl"], "summary": report["summary"],
                      "output": str(args.output)}, indent=2, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
