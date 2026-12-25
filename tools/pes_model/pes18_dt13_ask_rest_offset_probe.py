#!/usr/bin/env python3
"""Extract source XYZ rest-offset vectors from the two pinned PES18 Face ASK v2 payloads.

Auxiliary per-bone byte ranges are bounds-checked and hashed, but not decoded as
rotations, bind matrices, or renderer transforms.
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

FORMAT = "keeyx-pes18-dt13-face-ask-rest-offset-crosswalk-v1"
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

RECORD_START = 0x30
RECORD_STRIDE = 28
RECORD_COUNT = 31
DATA_END_OFFSET = 0x14
ROOT_PARENT_OFFSET = 0x18
EXPECTED_DATA_END = 0x55C
NAME_START = 0x570


class AskProbeError(ValueError):
    """Invalid or unsupported pinned Face ASK structure."""


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def read_name_table(data: bytes) -> list[str]:
    names = []
    pos = NAME_START
    for _ in range(RECORD_COUNT):
        end = data.find(b"\0", pos)
        if end < 0:
            raise AskProbeError("truncated ASK bone-name string table")
        try:
            name = data[pos:end].decode("ascii")
        except UnicodeDecodeError as exc:
            raise AskProbeError("non-ASCII ASK bone name") from exc
        if not name:
            raise AskProbeError("empty ASK bone name")
        names.append(name)
        pos = end + 1
    if pos != len(data) or tuple(names) != BONE_NAMES:
        raise AskProbeError("ASK bone-name table differs from the pinned 31-name Phase399 contract")
    return names


def parse_ask_payload(data: bytes, variant: str) -> dict[str, Any]:
    if variant not in {"animation", "render"}:
        raise AskProbeError(f"unsupported Face ASK variant: {variant!r}")
    if len(data) != 1827:
        raise AskProbeError(f"{variant}: unexpected ASK size {len(data)}")
    version, count = struct.unpack_from(">II", data, 0)
    data_end = struct.unpack_from(">I", data, DATA_END_OFFSET)[0]
    root_parent = struct.unpack_from(">I", data, ROOT_PARENT_OFFSET)[0]
    if version != 2 or count != RECORD_COUNT:
        raise AskProbeError(f"{variant}: expected ASK v2 with 31 bones")
    if data_end != EXPECTED_DATA_END or data_end + 20 != NAME_START:
        raise AskProbeError(f"{variant}: unsupported auxiliary/name-table boundary")
    if root_parent != 0xFFFFFFFF:
        raise AskProbeError(f"{variant}: root parent sentinel is not -1")

    names = read_name_table(data)
    table_end = RECORD_START + RECORD_COUNT * RECORD_STRIDE
    if table_end > data_end:
        raise AskProbeError(f"{variant}: ASK record table overlaps auxiliary data")

    rows = []
    child_pointers = []
    for row_index in range(RECORD_COUNT):
        offset = RECORD_START + row_index * RECORD_STRIDE
        pointer, parent, x, y, z, tail_a, tail_b = struct.unpack_from(">II3fII", data, offset)
        vector = [float(x), float(y), float(z)]
        if not all(math.isfinite(value) for value in vector):
            raise AskProbeError(f"{variant}: non-finite XYZ rest offset in record {row_index}")

        if row_index < 30:
            bone_index = row_index + 1
            name = names[bone_index]
            expected_parent = PARENT_INDEX[name]
            if parent != expected_parent:
                raise AskProbeError(
                    f"{variant}: {name} parent {parent} does not match Phase399 parent {expected_parent}"
                )
            if pointer <= 0 or pointer >= data_end:
                raise AskProbeError(f"{variant}: invalid auxiliary data pointer for {name}")
            child_pointers.append(pointer)
        else:
            bone_index, name = 0, names[0]
            if pointer != 0 or vector != [0.0, 0.0, 0.0]:
                raise AskProbeError(f"{variant}: unexpected root record pointer/XYZ")
            # The root parent is stored in the header sentinel, not the record parent word.
            parent = -1

        rows.append({
            "bone_index": bone_index,
            "bone_name": name,
            "parent_index": parent,
            "parent_name": None if parent < 0 else PARENT_NAME[parent],
            "rest_offset_xyz": vector,
            "rest_offset_raw_hex": data[offset + 8:offset + 20].hex(),
            "record_tail_hex": data[offset + 20:offset + 28].hex(),
            "auxiliary_data_offset": pointer or None,
        })

    if any(left <= right for left, right in zip(child_pointers, child_pointers[1:])):
        raise AskProbeError(f"{variant}: child auxiliary offsets are not strictly descending")
    if child_pointers[-1] < table_end:
        raise AskProbeError(f"{variant}: auxiliary region overlaps ASK records")

    for index, row in enumerate(rows[:30]):
        start = child_pointers[index]
        end = data_end if index == 0 else child_pointers[index - 1]
        if end <= start:
            raise AskProbeError(f"{variant}: invalid auxiliary block for {row['bone_name']}")
        block = data[start:end]
        row["auxiliary_data_range"] = [start, end]
        row["auxiliary_data_size"] = len(block)
        row["auxiliary_data_sha256"] = sha256(block)
    rows[-1].update({
        "auxiliary_data_range": None,
        "auxiliary_data_size": 0,
        "auxiliary_data_sha256": None,
    })

    return {
        "variant": variant,
        "source_size_bytes": len(data),
        "source_sha256": sha256(data),
        "version": version,
        "bone_count": count,
        "record_table": {"offset": RECORD_START, "stride": RECORD_STRIDE, "count": RECORD_COUNT, "end": table_end},
        "auxiliary_data_end_offset": data_end,
        "root_parent_sentinel": -1,
        "bone_names_offset": NAME_START,
        "record_order": "ASK bone indices 1..30 followed by root index 0",
        "record_to_name_parent_crosscheck": True,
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
            "anim_rest_offset_xyz": a["rest_offset_xyz"],
            "render_rest_offset_xyz": r["rest_offset_xyz"],
            "render_minus_anim_delta_xyz": delta,
            "delta_length_source_units": distance,
            "anim_auxiliary_data_size": a["auxiliary_data_size"],
            "render_auxiliary_data_size": r["auxiliary_data_size"],
            "anim_auxiliary_data_sha256": a["auxiliary_data_sha256"],
            "render_auxiliary_data_sha256": r["auxiliary_data_sha256"],
        }
        comparisons.append(row)
        if distance > 1e-9:
            changed.append(row)

    if {row["bone_name"] for row in changed} != {"skf_lip_b_l", "skf_lip_b_r", "skf_lip_b_c"}:
        raise AskProbeError("animation/render rest-offset difference set changed from pinned Phase399 evidence")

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
        },
        "animation_render_offset_differences": changed,
        "bones": comparisons,
        "gates": {
            "pinned_ask_payloads_verified": True,
            "ask_v2_record_layout_validated_for_pinned_sources": True,
            "ask_name_order_and_parent_relationships_crosschecked": True,
            "full_xyz_rest_offset_vectors_extracted": True,
            "animation_render_ask_offset_differences_identified": True,
            "auxiliary_rotation_payloads_semantically_decoded": False,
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
            "The three inline float32 fields are preserved as an ASK rest-offset XYZ vector; coordinate basis and engine-unit interpretation remain unverified.",
            "Variable-sized per-bone auxiliary payload blocks are bounded and SHA-256 hashed only; they are not decoded as quaternions, matrices, or bind transforms.",
            "The root parent sentinel is stored in the ASK header; its per-record auxiliary pointer is zero.",
            "No vector is treated as an X360 face-mesh bind matrix.",
            "No real face-mesh skinning, renderer hierarchy, runtime timing, or production asset approval is established.",
        ],
    }


def write_csv(path: Path, report: dict[str, Any]) -> None:
    fields = [
        "bone_index", "bone_name", "parent_index", "anim_x", "anim_y", "anim_z",
        "render_x", "render_y", "render_z", "delta_x", "delta_y", "delta_z",
        "delta_length_source_units", "anim_auxiliary_data_size", "render_auxiliary_data_size",
        "anim_auxiliary_data_sha256", "render_auxiliary_data_sha256",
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
                "anim_x": format(a[0], ".9g"), "anim_y": format(a[1], ".9g"), "anim_z": format(a[2], ".9g"),
                "render_x": format(r[0], ".9g"), "render_y": format(r[1], ".9g"), "render_z": format(r[2], ".9g"),
                "delta_x": format(d[0], ".9g"), "delta_y": format(d[1], ".9g"), "delta_z": format(d[2], ".9g"),
                "delta_length_source_units": format(row["delta_length_source_units"], ".9g"),
                "anim_auxiliary_data_size": row["anim_auxiliary_data_size"],
                "render_auxiliary_data_size": row["render_auxiliary_data_size"],
                "anim_auxiliary_data_sha256": row["anim_auxiliary_data_sha256"],
                "render_auxiliary_data_sha256": row["render_auxiliary_data_sha256"],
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
