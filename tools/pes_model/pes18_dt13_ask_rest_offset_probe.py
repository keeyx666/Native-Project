#!/usr/bin/env python3
"""Extract inline XYZ positions from the two pinned PES2018 X360 Face ASK v2 files.

The 30 record-pointer targets are retained as opaque, bounded byte spans and hashed;
their runtime semantics are not inferred.
"""
from __future__ import annotations

import argparse
import csv
import hashlib
import json
import math
import struct
from pathlib import Path
from typing import Any

FORMAT = "keeyx-pes18-x360-ask-v2-inline-position-crosswalk-v2"
EXPECTED_SOURCES = {
    "face_anim_skel.ask": {
        "size_bytes": 1827,
        "sha256": "742d55c3c467bfc5c618e071b307e73745435c6277d00561a8027f419d4499ad",
        "variant": "animation",
    },
    "face_render_skel.ask": {
        "size_bytes": 1827,
        "sha256": "81db41cc0197328492c9d79a25a44728240da631475158cb9536f5e1b02714c1",
        "variant": "render",
    },
}
BONE_NAMES = (
    "skf_head", "skf_jaw", "skf_brow_o_l", "skf_brow_o_r", "skf_brow_i_l",
    "skf_brow_i_r", "skf_nasolabialfold_t_l", "skf_nasolabialfold_t_r",
    "skf_orbicularisoculi_b_r", "skf_orbicularisoculi_b_l", "skf_lip_b_l",
    "skf_lip_b_r", "skf_lip_b_c", "skf_glabella", "skf_eyelid_t_r",
    "skf_eyelid_t_l", "skf_eyelid_b_r", "skf_eyelid_b_l", "skf_nose",
    "skf_nosewing_l", "skf_nosewing_r", "skf_cheek_l", "skf_cheek_r",
    "skf_cheek_s_l", "skf_cheek_s_r", "skf_lip_t_l", "skf_lip_t_c",
    "skf_lip_t_r", "skf_lip_s_l", "skf_lip_s_r", "NMdriverB",
)
PARENT_INDEX = {name: 0 for name in BONE_NAMES[1:]}
PARENT_INDEX.update({"skf_lip_b_l": 1, "skf_lip_b_r": 1, "skf_lip_b_c": 1})
PARENT_NAME = {0: "skf_head", 1: "skf_jaw"}

HEADER_SIZE = 0x30
RECORD_START = 0x30
RECORD_STRIDE = 28
RECORD_COUNT = 31
DATA_END_OFFSET = 0x14
ROOT_PARENT_OFFSET = 0x18
NAME_OFFSET_GAP = 0x14
EXPECTED_DATA_END = 0x55C
EXPECTED_NAME_START = 0x570


class AskProbeError(ValueError):
    """Invalid or unsupported pinned PES2018 X360 ASK v2 structure."""


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def read_name_table(data: bytes, name_start: int) -> list[str]:
    names = []
    pos = name_start
    for _ in range(RECORD_COUNT):
        end = data.find(b"\0", pos)
        if end < 0:
            raise AskProbeError("truncated X360 ASK bone-name string table")
        try:
            name = data[pos:end].decode("ascii")
        except UnicodeDecodeError as exc:
            raise AskProbeError("non-ASCII X360 ASK bone name") from exc
        if not name:
            raise AskProbeError("empty X360 ASK bone name")
        names.append(name)
        pos = end + 1
    if pos != len(data) or tuple(names) != BONE_NAMES:
        raise AskProbeError("X360 ASK name table differs from the pinned 31-name Phase399 contract")
    return names


def parse_ask_payload(data: bytes, variant: str) -> dict[str, Any]:
    """Parse the hash-pinned PES2018 X360 ASK v2 layout, not the LE 44-byte PC layout."""
    if variant not in {"animation", "render"}:
        raise AskProbeError(f"unsupported Face ASK variant: {variant!r}")
    if len(data) != 1827:
        raise AskProbeError(f"{variant}: unexpected X360 ASK size {len(data)}")

    header = struct.unpack_from(">12I", data, 0)
    version, count = header[0], header[1]
    data_end = header[5]
    root_parent = header[6]
    if version != 2 or count != RECORD_COUNT:
        raise AskProbeError(f"{variant}: expected big-endian X360 ASK v2 with 31 bones")
    if header[2:5] != (0, 0, 0) or header[7:] != (0, 0, 0, 0, 0):
        raise AskProbeError(f"{variant}: X360 ASK reserved header fields changed")
    if data_end != EXPECTED_DATA_END or root_parent != 0xFFFFFFFF:
        raise AskProbeError(f"{variant}: X360 ASK data-end/root-parent header mismatch")

    name_start = data_end + NAME_OFFSET_GAP
    if name_start != EXPECTED_NAME_START or name_start >= len(data):
        raise AskProbeError(f"{variant}: X360 ASK name-table boundary changed")
    names = read_name_table(data, name_start)

    table_end = RECORD_START + RECORD_COUNT * RECORD_STRIDE
    if table_end > data_end:
        raise AskProbeError(f"{variant}: X360 ASK 28-byte record table overlaps pointer data")
    if table_end != 0x394:
        raise AskProbeError(f"{variant}: unexpected X360 ASK record-table end")

    rows = []
    child_pointers = []
    for row_index in range(RECORD_COUNT):
        offset = RECORD_START + row_index * RECORD_STRIDE
        pointer, record_parent, x, y, z, tail_a, tail_b = struct.unpack_from(">II3fII", data, offset)
        vector = [float(x), float(y), float(z)]
        if not all(math.isfinite(value) for value in vector):
            raise AskProbeError(f"{variant}: non-finite inline position XYZ in record {row_index}")

        if row_index < RECORD_COUNT - 1:
            bone_index = row_index + 1
            name = names[bone_index]
            expected_parent = PARENT_INDEX[name]
            if record_parent != expected_parent:
                raise AskProbeError(
                    f"{variant}: {name} parent field {record_parent} does not match Phase399 parent {expected_parent}"
                )
            if not table_end <= pointer < data_end:
                raise AskProbeError(f"{variant}: invalid pointer target for {name}")
            child_pointers.append(pointer)
            parent_index = record_parent
        else:
            bone_index, name = 0, names[0]
            if pointer != 0 or record_parent != 0 or vector != [0.0, 0.0, 0.0]:
                raise AskProbeError(f"{variant}: X360 ASK root record pointer/parent/position changed")
            # Root parent is stored in the big-endian header sentinel, not the root record.
            parent_index = -1

        rows.append({
            "bone_index": bone_index,
            "bone_name": name,
            "record_parent_field": record_parent,
            "parent_index": parent_index,
            "parent_name": None if parent_index < 0 else PARENT_NAME[parent_index],
            "rest_offset_xyz": vector,
            "rest_offset_raw_hex": data[offset + 8:offset + 20].hex(),
            "record_tail_u32_be": [tail_a, tail_b],
            "record_tail_hex": data[offset + 20:offset + 28].hex(),
            "pointer_target_offset": pointer or None,
        })

    if any(left <= right for left, right in zip(child_pointers, child_pointers[1:])):
        raise AskProbeError(f"{variant}: X360 ASK pointer targets are not strictly descending")
    if not child_pointers or child_pointers[-1] <= table_end or child_pointers[0] >= data_end:
        raise AskProbeError(f"{variant}: X360 ASK pointer-target region is outside its bounds")

    # Pointer-delimited byte spans are retained as opaque data. The pointer field's
    # precise runtime semantics are not inferred from the offset pattern alone.
    for index, row in enumerate(rows[:RECORD_COUNT - 1]):
        span_start = child_pointers[index]
        span_end = data_end if index == 0 else child_pointers[index - 1]
        if span_end <= span_start or span_end > data_end:
            raise AskProbeError(f"{variant}: invalid pointer-delimited span for {row['bone_name']}")
        span = data[span_start:span_end]
        row["pointer_span_range"] = [span_start, span_end]
        row["pointer_span_size_bytes"] = len(span)
        row["pointer_span_sha256"] = sha256(span)
    rows[-1].update({
        "pointer_span_range": None,
        "pointer_span_size_bytes": 0,
        "pointer_span_sha256": None,
    })

    return {
        "variant": variant,
        "format_variant": "PES2018_X360_big_endian_v2",
        "source_size_bytes": len(data),
        "source_sha256": sha256(data),
        "version": version,
        "bone_count": count,
        "header_size_bytes": HEADER_SIZE,
        "header_byte_order": "big_endian",
        "record_table": {
            "offset": RECORD_START, "stride": RECORD_STRIDE,
            "count": RECORD_COUNT, "end": table_end,
        },
        "pointer_data_end_offset": data_end,
        "pointer_target_count": len(child_pointers),
        "pointer_targets_strictly_descending": True,
        "root_parent_sentinel": -1,
        "bone_names_offset": name_start,
        "bone_name_table_end": len(data),
        "record_order": "child bone indices 1..30 followed by the root record for bone index 0",
        "record_name_parent_crosscheck": True,
        "bones": rows,
    }


def audit_face_ask_paths(anim_path: Path, render_path: Path) -> dict[str, Any]:
    parsed = {}
    for path in (anim_path, render_path):
        pin = EXPECTED_SOURCES.get(path.name)
        if pin is None:
            raise AskProbeError(f"unrecognized Face ASK source filename: {path.name}")
        try:
            if path.stat().st_size != pin["size_bytes"]:
                raise AskProbeError(f"{path.name}: pinned source size mismatch")
            with path.open("rb") as stream:
                data = stream.read(pin["size_bytes"] + 1)
        except OSError as exc:
            raise AskProbeError(f"{path.name}: cannot read pinned source: {exc}") from exc
        if len(data) != pin["size_bytes"] or sha256(data) != pin["sha256"]:
            raise AskProbeError(f"{path.name}: pinned source size/SHA-256 mismatch")
        parsed[pin["variant"]] = parse_ask_payload(data, pin["variant"])

    if set(parsed) != {"animation", "render"}:
        raise AskProbeError("both animation and render ASK variants are required")
    anim_by_name = {row["bone_name"]: row for row in parsed["animation"]["bones"]}
    render_by_name = {row["bone_name"]: row for row in parsed["render"]["bones"]}
    if set(anim_by_name) != set(render_by_name):
        raise AskProbeError("animation/render ASK bone-name sets do not match")

    comparisons, changed = [], []
    for name in BONE_NAMES:
        a, r = anim_by_name[name], render_by_name[name]
        if a["parent_index"] != r["parent_index"]:
            raise AskProbeError(f"animation/render parent mismatch for {name}")
        delta = [r["rest_offset_xyz"][i] - a["rest_offset_xyz"][i] for i in range(3)]
        distance = math.sqrt(sum(value * value for value in delta))
        row = {
            "bone_index": a["bone_index"],
            "bone_name": name,
            "parent_index": a["parent_index"],
            "anim_record_parent_field": a["record_parent_field"],
            "render_record_parent_field": r["record_parent_field"],
            "anim_record_tail_u32_be": a["record_tail_u32_be"],
            "render_record_tail_u32_be": r["record_tail_u32_be"],
            "anim_pointer_target_offset": a["pointer_target_offset"],
            "render_pointer_target_offset": r["pointer_target_offset"],
            "anim_rest_offset_xyz": a["rest_offset_xyz"],
            "render_rest_offset_xyz": r["rest_offset_xyz"],
            "render_minus_anim_delta_xyz": delta,
            "delta_length_source_units": distance,
            "anim_pointer_span_size_bytes": a["pointer_span_size_bytes"],
            "render_pointer_span_size_bytes": r["pointer_span_size_bytes"],
            "anim_pointer_span_sha256": a["pointer_span_sha256"],
            "render_pointer_span_sha256": r["pointer_span_sha256"],
        }
        comparisons.append(row)
        if distance > 1e-9:
            changed.append(row)

    if {row["bone_name"] for row in changed} != {"skf_lip_b_l", "skf_lip_b_r", "skf_lip_b_c"}:
        raise AskProbeError("animation/render rest-offset difference set changed from pinned Phase399 evidence")

    pointer_span_rows = [
        row for row in comparisons
        if row["bone_name"] != "skf_head"
    ]
    pointer_spans_identical = sum(
        row["anim_pointer_span_size_bytes"] == row["render_pointer_span_size_bytes"]
        and row["anim_pointer_span_sha256"] == row["render_pointer_span_sha256"]
        for row in pointer_span_rows
    )
    return {
        "format": FORMAT,
        "status": "3d_rest_offset_vectors_extracted_and_compared",
        "sources": {
            "face_anim_skel_ask": {"size_bytes": parsed["animation"]["source_size_bytes"], "sha256": parsed["animation"]["source_sha256"]},
            "face_render_skel_ask": {"size_bytes": parsed["render"]["source_size_bytes"], "sha256": parsed["render"]["source_sha256"]},
        },
        "counts": {
            "bones": 31,
            "parent_records_crosschecked": 30,
            "rest_offset_vectors_per_variant": 31,
            "animation_render_offset_vectors_equal": 28,
            "animation_render_offset_vectors_different": 3,
            "pointer_delimited_spans_compared": len(pointer_span_rows),
            "pointer_delimited_spans_byte_identical": pointer_spans_identical,
            "pointer_delimited_spans_different": len(pointer_span_rows) - pointer_spans_identical,
        },
        "animation_render_offset_differences": changed,
        "bones": comparisons,
        "gates": {
            "pinned_ask_payloads_verified": True,
            "x360_big_endian_v2_header_and_record_layout_validated": True,
            "ask_name_order_and_parent_relationships_crosschecked": True,
            "full_xyz_rest_offset_vectors_extracted": True,
            "animation_render_ask_offset_differences_identified": True,
            "pointer_delimited_data_semantics_decoded": False,
            "full_3d_rest_orientation_verified": False,
            "bind_matrices_verified": False,
            "coordinate_basis_and_engine_units_verified": False,
            "face_model_bind_transform_to_ask_verified": False,
            "renderer_parent_equivalence_verified": False,
            "actual_face_mesh_skinning_validated": False,
            "animation_timing_runtime_verified": False,
            "production_asset_approved": False,
        },
        "limitations": [
            "The three inline big-endian float32 fields are preserved as the X360 ASK local-position/rest-offset XYZ vector; coordinate basis and engine-unit interpretation remain unverified.",
            "The X360 v2 file layout is a 0x30-byte big-endian header followed by 31 28-byte records and a trailing ordered name table; this is not the little-endian 44-byte PES19/21 PC reader layout.",
            "The 30 record pointers define bounded pointer-delimited byte spans; these spans are SHA-256 hashed only and are not asserted to be standalone bones, quaternions, matrices, or bind transforms.",
            "The root parent sentinel is stored in the ASK header; the root record has a zero pointer field and a separate raw parent field.",
            "No vector is treated as an X360 face-mesh bind matrix.",
            "No real face-mesh skinning, renderer hierarchy, runtime timing, or production asset approval is established.",
        ],
    }


def write_csv(path: Path, report: dict[str, Any]) -> None:
    fields = [
        "bone_index", "bone_name", "parent_index",
        "anim_record_parent_field", "render_record_parent_field",
        "anim_record_tail_u32_be", "render_record_tail_u32_be",
        "anim_pointer_target_offset", "render_pointer_target_offset",
        "anim_x", "anim_y", "anim_z",
        "render_x", "render_y", "render_z", "delta_x", "delta_y", "delta_z",
        "delta_length_source_units", "anim_pointer_span_size_bytes", "render_pointer_span_size_bytes",
        "anim_pointer_span_sha256", "render_pointer_span_sha256",
    ]
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=fields)
        writer.writeheader()
        for row in report["bones"]:
            a, r, d = row["anim_rest_offset_xyz"], row["render_rest_offset_xyz"], row["render_minus_anim_delta_xyz"]
            writer.writerow({
                "bone_index": row["bone_index"], "bone_name": row["bone_name"],
                "parent_index": row["parent_index"],
                "anim_record_parent_field": row["anim_record_parent_field"],
                "render_record_parent_field": row["render_record_parent_field"],
                "anim_record_tail_u32_be": ";".join(f"0x{value:08x}" for value in row["anim_record_tail_u32_be"]),
                "render_record_tail_u32_be": ";".join(f"0x{value:08x}" for value in row["render_record_tail_u32_be"]),
                "anim_pointer_target_offset": "" if row["anim_pointer_target_offset"] is None else hex(row["anim_pointer_target_offset"]),
                "render_pointer_target_offset": "" if row["render_pointer_target_offset"] is None else hex(row["render_pointer_target_offset"]),
                "anim_x": format(a[0], ".9g"), "anim_y": format(a[1], ".9g"), "anim_z": format(a[2], ".9g"),
                "render_x": format(r[0], ".9g"), "render_y": format(r[1], ".9g"), "render_z": format(r[2], ".9g"),
                "delta_x": format(d[0], ".9g"), "delta_y": format(d[1], ".9g"), "delta_z": format(d[2], ".9g"),
                "delta_length_source_units": format(row["delta_length_source_units"], ".9g"),
                "anim_pointer_span_size_bytes": row["anim_pointer_span_size_bytes"],
                "render_pointer_span_size_bytes": row["render_pointer_span_size_bytes"],
                "anim_pointer_span_sha256": row["anim_pointer_span_sha256"],
                "render_pointer_span_sha256": row["render_pointer_span_sha256"],
            })


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--face-anim-ask", type=Path, required=True)
    parser.add_argument("--face-render-ask", type=Path, required=True)
    parser.add_argument("--output-json", type=Path, required=True)
    parser.add_argument("--output-csv", type=Path, required=True)
    args = parser.parse_args()
    report = audit_face_ask_paths(args.face_anim_ask, args.face_render_ask)
    args.output_json.parent.mkdir(parents=True, exist_ok=True)
    args.output_json.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    write_csv(args.output_csv, report)
    print(json.dumps({"status": report["status"], "counts": report["counts"], "gates": report["gates"]}, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
