#!/usr/bin/env python3
"""Read-only FACE v19 section-0 type-1 u16 index-map crosswalk to section-5 names."""
from __future__ import annotations
import argparse, hashlib, json, math, struct, zlib
from pathlib import Path


def decode_wesys(raw: bytes) -> bytes:
    if len(raw) < 16 or raw[3:8] != b"WESYS":
        raise ValueError("not a byte-zero 16-byte WESYS wrapper")
    compressed_size = int.from_bytes(raw[8:12], "big")
    expected_size = int.from_bytes(raw[12:16], "big")
    if compressed_size != len(raw) - 16:
        raise ValueError("WESYS compressed-size mismatch")
    dec = zlib.decompressobj()
    payload = dec.decompress(raw[16:]) + dec.flush()
    if not dec.eof or dec.unused_data or dec.unconsumed_tail:
        raise ValueError("WESYS zlib stream is not strict and complete")
    if len(payload) != expected_size or payload[:5] != b"MODEL":
        raise ValueError("WESYS decoded size or MODEL magic mismatch")
    if int.from_bytes(payload[12:16], "big") != 19:
        raise ValueError("not MODEL v19")
    return payload


def root_sections(payload: bytes) -> list[int]:
    root = int.from_bytes(payload[8:12], "big") + 8
    if root < 0 or root > len(payload) - 12:
        raise ValueError("root directory outside payload")
    off, count, width = struct.unpack_from(">3I", payload, root)
    if (off, count, width) != (12, 11, 4):
        raise ValueError("unexpected root section directory")
    records = root + off
    if records > len(payload) or count * width > len(payload) - records:
        raise ValueError("root section pointers outside payload")
    bases = [root + struct.unpack_from(">I", payload, records + i * 4)[0]
             for i in range(count)]
    if any(b < 0 or b > len(payload) - 12 for b in bases):
        raise ValueError("root section target outside payload")
    return bases


def section5_names(payload: bytes, base: int) -> list[str]:
    off, count, width = struct.unpack_from(">3I", payload, base)
    if (off, count, width) != (12, 40, 4):
        raise ValueError("unexpected section-5 name table")
    records = base + off
    if records > len(payload) or count * width > len(payload) - records:
        raise ValueError("section-5 records outside payload")
    names = []
    for i in range(count):
        rel = struct.unpack_from(">I", payload, records + i * width)[0]
        start = base + rel
        if start < base or start >= len(payload):
            raise ValueError(f"name target {i} outside payload")
        end = payload.find(b"\\0", start)
        if end < 0:
            raise ValueError(f"name {i} is unterminated")
        names.append(payload[start:end].decode("ascii"))
    if len(set(names)) != 40:
        raise ValueError("section-5 names are not unique")
    return names


def inspect(path: Path) -> dict:
    payload = decode_wesys(path.read_bytes())
    sections = root_sections(payload)
    names = section5_names(payload, sections[5])
    sec0 = sections[0]
    off, count, width = struct.unpack_from(">3I", payload, sec0)
    if (off, count, width) != (12, 5, 4):
        raise ValueError("unexpected section-0 pointer table")
    ptr_records = sec0 + off
    if ptr_records > len(payload) or count * width > len(payload) - ptr_records:
        raise ValueError("section-0 pointer records outside payload")
    arrays = []
    for slot in range(1, 5):
        rel = struct.unpack_from(">I", payload, ptr_records + slot * 4)[0]
        descriptor = sec0 + rel
        if descriptor < sec0 or descriptor > len(payload) - 28:
            raise ValueError(f"section-0 pointer {slot} descriptor outside payload")
        array_off, descriptor_count, descriptor_width = struct.unpack_from(">3I", payload, descriptor)
        if (array_off, descriptor_count, descriptor_width) != (16, 1, 12):
            raise ValueError(f"unexpected section-0 pointer {slot} descriptor")
        data_rel, entry_type, entry_count = struct.unpack_from(">3I", payload, descriptor + 16)
        if entry_type != 1 or entry_count <= 0:
            raise ValueError(f"section-0 pointer {slot} is not a non-empty type-1 list")
        data_start = descriptor + data_rel
        byte_count = entry_count * 2
        if data_start < descriptor or data_start > len(payload) or byte_count > len(payload) - data_start:
            raise ValueError(f"section-0 pointer {slot} data outside payload")
        indices = list(struct.unpack_from(">" + "H" * entry_count, payload, data_start))
        if any(index >= len(names) for index in indices):
            raise ValueError(f"section-0 pointer {slot} has an index outside section-5 names")
        if len(set(indices)) != len(indices):
            raise ValueError(f"section-0 pointer {slot} contains duplicate name indices")
        arrays.append({
            "pointer_slot": slot, "descriptor_offset": f"0x{descriptor:X}",
            "data_offset": f"0x{data_start:X}", "entry_type": entry_type,
            "entry_count": entry_count, "element_width_bytes": 2,
            "indices": indices, "resolved_names": [names[index] for index in indices],
            "all_indices_resolve_to_section5_names": True
        })
    return {
        "player_id": path.parent.name,
        "source": path.as_posix(),
        "payload_sha256": hashlib.sha256(payload).hexdigest(),
        "section0_pointer_table": {"record_count": count, "record_width": width},
        "section5_name_count": len(names),
        "section0_type1_index_maps": arrays,
        "hierarchy_status": "still_unresolved_no_parent_child_relation_proven"
    }


def build_report(root: Path) -> dict:
    accepted, rejected = [], []
    for path in sorted(root.rglob("face_high_x360.model")):
        try:
            accepted.append(inspect(path))
        except Exception as exc:
            rejected.append({"source": path.as_posix(), "reason": str(exc)})
    if len(accepted) < 2:
        raise ValueError("fewer than two strict complete FACE v19 samples")
    first, second = accepted[0], accepted[1]
    a = [x["indices"] for x in first["section0_type1_index_maps"]]
    b = [x["indices"] for x in second["section0_type1_index_maps"]]
    return {
        "tool": "FACE v19 section-0 type-1 index-map to section-5 bone-name crosswalk",
        "scope": "FACE-only; strict WESYS/MODEL v19; read-only; no parent inference",
        "accepted_complete_models": len(accepted),
        "rejected_or_incomplete_models": len(rejected),
        "cross_sample": {
            "sample_ids": [first["player_id"], second["player_id"]],
            "all_four_index_maps_identical": a == b,
            "entry_counts": [len(x) for x in a]
        },
        "interpretation": (
            "Four section-0 type-1 lists contain big-endian 16-bit indices that all resolve "
            "within the 40-entry section-5 bone-name table. These are proven name-index maps; "
            "their higher-level role (for example, mesh palette/group usage) is not assigned here."
        ),
        "hierarchy_gate": (
            "Index-to-name mapping is established, but no parent-child relationships are "
            "established. Do not treat index order or list membership as hierarchy."
        ),
        "models": accepted,
        "rejected": rejected
    }


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("root", type=Path)
    ap.add_argument("--output", type=Path, required=True)
    args = ap.parse_args()
    report = build_report(args.root)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + "\\n", encoding="utf-8")
    print(json.dumps({k: report[k] for k in
                      ("accepted_complete_models", "rejected_or_incomplete_models",
                       "cross_sample", "interpretation", "hierarchy_gate")}, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
