#!/usr/bin/env python3
"""Read-only inventory of FACE v19 bone-name and transform records."""
from __future__ import annotations
import argparse, hashlib, json, math, struct
from pathlib import Path
from dt_cpk_face_v19_mesh_geometry_audit import decode_wesys


def parse_name_table(payload: bytes, section5: int) -> list[str]:
    if section5 < 0 or section5 > len(payload) - 12:
        raise ValueError("section-5 header outside payload")
    offset, count, width = struct.unpack_from(">3I", payload, section5)
    if (offset, count, width) != (12, 40, 4):
        raise ValueError(f"unexpected section-5 name table header: {(offset, count, width)}")
    records = section5 + offset
    if records > len(payload) or count * width > len(payload) - records:
        raise ValueError("section-5 name offsets outside payload")
    names = []
    for index in range(count):
        relative = struct.unpack_from(">I", payload, records + index * width)[0]
        start = section5 + relative
        if start < section5 or start >= len(payload):
            raise ValueError(f"bone name {index} target outside payload")
        end = payload.find(bytes([0]), start)
        if end < 0:
            raise ValueError(f"bone name {index} is unterminated")
        try:
            name = payload[start:end].decode("ascii")
        except UnicodeDecodeError as exc:
            raise ValueError(f"bone name {index} is not ASCII") from exc
        if not name or not name.isprintable():
            raise ValueError(f"bone name {index} is not printable")
        names.append(name)
    if len(set(names)) != 40:
        raise ValueError("bone names are not unique")
    return names


def parse_transform_array(payload: bytes, section0: int) -> list[tuple[float, ...]]:
    if section0 < 0 or section0 > len(payload) - 12:
        raise ValueError("section-0 header outside payload")
    offset, count, width = struct.unpack_from(">3I", payload, section0)
    if (offset, count, width) != (12, 5, 4):
        raise ValueError(f"unexpected section-0 pointer table header: {(offset, count, width)}")
    pointer_records = section0 + offset
    if pointer_records > len(payload) or count * width > len(payload) - pointer_records:
        raise ValueError("section-0 pointers outside payload")
    matrix_array_relative = struct.unpack_from(">I", payload, pointer_records)[0]
    matrix_array = section0 + matrix_array_relative
    if matrix_array < section0 or matrix_array > len(payload) - 12:
        raise ValueError("matrix array target outside payload")
    array_offset, matrix_count, record_width = struct.unpack_from(">3I", payload, matrix_array)
    if (array_offset, matrix_count, record_width) != (16, 40, 12):
        raise ValueError(f"unexpected transform array header: {(array_offset, matrix_count, record_width)}")
    records = matrix_array + array_offset
    if records > len(payload) or matrix_count * record_width > len(payload) - records:
        raise ValueError("transform array records outside payload")
    matrices = []
    for index in range(matrix_count):
        relative, entry_type, entry_count = struct.unpack_from(">3I", payload, records + index * record_width)
        if entry_type != 7 or entry_count != 1:
            raise ValueError(f"transform record {index} is not a single type-7 matrix")
        start = matrix_array + relative
        if start < matrix_array or start > len(payload) - 48:
            raise ValueError(f"transform matrix {index} outside payload")
        values = struct.unpack_from(">12f", payload, start)
        if not all(math.isfinite(value) for value in values):
            raise ValueError(f"transform matrix {index} contains non-finite values")
        matrices.append(values)
    return matrices


def inspect_model(path: Path) -> dict:
    payload = decode_wesys(path.read_bytes())
    if len(payload) < 16 or payload[:5] != b"MODEL":
        raise ValueError("missing MODEL payload")
    if int.from_bytes(payload[12:16], "big") != 19:
        raise ValueError("not MODEL v19")
    root_base = int.from_bytes(payload[8:12], "big") + 8
    if root_base > len(payload) - 12:
        raise ValueError("root section directory outside payload")
    root_offset, root_count, root_width = struct.unpack_from(">3I", payload, root_base)
    if (root_offset, root_count, root_width) != (12, 11, 4):
        raise ValueError("unexpected root section directory")
    root_records = root_base + root_offset
    if root_records > len(payload) or root_count * root_width > len(payload) - root_records:
        raise ValueError("root section pointers outside payload")
    sections = [root_base + struct.unpack_from(">I", payload, root_records + i * 4)[0]
                for i in range(root_count)]
    names = parse_name_table(payload, sections[5])
    matrices = parse_transform_array(payload, sections[0])
    if len(names) != len(matrices):
        raise ValueError("bone-name and transform counts differ")
    hashes = [hashlib.sha256(struct.pack(">12f", *matrix)).hexdigest() for matrix in matrices]
    return {
        "player_id": path.parent.name, "source": path.as_posix(),
        "payload_sha256": hashlib.sha256(payload).hexdigest(),
        "root_section_count": root_count,
        "section0_pointer_table": {"record_count": 5, "record_width": 4},
        "transform_array": {"record_count": len(matrices), "record_width": 12,
                            "entry_type": 7, "entry_count_per_record": 1,
                            "values_per_matrix": 12, "matrix_sha256_by_index": hashes},
        "bone_name_table": {"record_count": len(names), "record_width": 4, "names": names},
        "matrix_and_name_count_match": True,
        "parent_index_field_in_parsed_name_or_matrix_records": False,
        "hierarchy_status": "unresolved_no_parent_child_relation_proven",
        "scope_note": ("Parsed name records are string-relative offsets and parsed transform records "
                       "are type-7 12-float matrices. This does not rule out hierarchy data in "
                       "another section or external skeleton asset.")
    }


def build_report(root: Path) -> dict:
    accepted, rejected = [], []
    for path in sorted(root.rglob("face_high_x360.model")):
        try:
            accepted.append(inspect_model(path))
        except Exception as exc:
            rejected.append({"source": path.as_posix(), "reason": str(exc)})
    if len(accepted) < 2:
        raise ValueError("fewer than two complete FACE v19 samples")
    first, second = accepted[0], accepted[1]
    first_names, second_names = first["bone_name_table"]["names"], second["bone_name_table"]["names"]
    first_hashes = first["transform_array"]["matrix_sha256_by_index"]
    second_hashes = second["transform_array"]["matrix_sha256_by_index"]
    return {
        "tool": "FACE v19 bone-name/transform hierarchy evidence inventory",
        "scope": "FACE-only; strict WESYS/MODEL v19; read-only; no inferred parent links",
        "accepted_complete_models": len(accepted), "rejected_or_incomplete_models": len(rejected),
        "cross_sample": {
            "sample_ids": [first["player_id"], second["player_id"]],
            "bone_name_order_identical": first_names == second_names,
            "matrix_record_count_compared": min(len(first_hashes), len(second_hashes)),
            "identical_matrix_records_at_same_index": sum(a == b for a, b in zip(first_hashes, second_hashes)),
            "different_matrix_records_at_same_index": sum(a != b for a, b in zip(first_hashes, second_hashes))
        },
        "hierarchy_gate": ("No parent-child hierarchy is established by the parsed section-5 name table "
                           "or section-0 transform array. Do not synthesize parent indices from names, "
                           "palette order, or spatial proximity."),
        "models": accepted, "rejected": rejected
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("root", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    report = build_report(args.root)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + chr(10), encoding="utf-8")
    print(json.dumps({k: report[k] for k in
                      ("accepted_complete_models", "rejected_or_incomplete_models", "cross_sample", "hierarchy_gate")},
                     indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
