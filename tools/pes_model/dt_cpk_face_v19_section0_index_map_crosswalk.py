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
        end = payload.find(b"\0", start)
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
    descriptors = []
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
        descriptors.append(descriptor)
        arrays.append({
            "pointer_slot": slot, "descriptor_offset": f"0x{descriptor:X}",
            "data_offset": f"0x{data_start:X}", "entry_type": entry_type,
            "entry_count": entry_count, "element_width_bytes": 2,
            "indices": indices, "resolved_names": [names[index] for index in indices],
            "all_indices_resolve_to_section5_names": True
        })

    # Independently follow each section-4 mesh's bone-group pointer back to
    # the matching section-0 descriptor. This proves the index lists are the
    # mesh-specific palettes, not merely coincidental u16 sequences.
    mesh_base = sections[4]
    mesh_off, mesh_count, mesh_width = struct.unpack_from(">3I", payload, mesh_base)
    if (mesh_off, mesh_count, mesh_width) != (12, 4, 24):
        raise ValueError("unexpected section-4 mesh array")
    mesh_records = mesh_base + mesh_off
    if mesh_records > len(payload) or mesh_count * mesh_width > len(payload) - mesh_records:
        raise ValueError("section-4 mesh records outside payload")
    mesh_palettes = []
    for mesh_index in range(mesh_count):
        mesh_record = mesh_records + mesh_index * mesh_width
        group_pointer_offset = struct.unpack_from(">I", payload, mesh_record + 4)[0]
        pointer_array = mesh_base + group_pointer_offset
        if pointer_array < mesh_base or pointer_array > len(payload) - 16:
            raise ValueError(f"mesh {mesh_index} bone-group pointer array outside payload")
        if struct.unpack_from(">3I", payload, pointer_array) != (12, 1, 4):
            raise ValueError(f"mesh {mesh_index} bone-group pointer array header mismatch")
        relative_group = struct.unpack_from(">i", payload, pointer_array + 12)[0]
        group_base = mesh_base + relative_group
        expected_descriptor = descriptors[mesh_index]
        if group_base != expected_descriptor:
            raise ValueError(f"mesh {mesh_index} bone-group pointer does not resolve to section-0 index map")
        item = arrays[mesh_index]
        mesh_palettes.append({
            "mesh_index": mesh_index,
            "bone_group_descriptor": f"0x{group_base:X}",
            "section0_pointer_slot": item["pointer_slot"],
            "entry_count": item["entry_count"],
            "resolved_names": item["resolved_names"],
            "pointer_chain_resolved": True
        })
    facial_names = {name for name in names if name.startswith("skf_")}
    expected_mesh0 = facial_names | {"sk_head", "sk_neck"}
    mesh0_names = set(mesh_palettes[0]["resolved_names"])
    if len(facial_names) != 31 or len(mesh0_names) != 33 or mesh0_names != expected_mesh0:
        raise ValueError("mesh-0 palette does not equal 31 FACE skf names plus sk_head/sk_neck")

    return {
        "player_id": path.parent.name,
        "source": path.as_posix(),
        "payload_sha256": hashlib.sha256(payload).hexdigest(),
        "section0_pointer_table": {"record_count": count, "record_width": width},
        "section5_name_count": len(names),
        "section0_type1_index_maps": arrays,
        "section4_mesh_palette_crosswalk": mesh_palettes,
        "mesh0_palette_set_matches_31_face_skf_plus_head_neck": True,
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
    palette_a = first["section4_mesh_palette_crosswalk"]
    palette_b = second["section4_mesh_palette_crosswalk"]
    return {
        "tool": "FACE v19 section-0 index maps to section-4 mesh palettes and section-5 bone names",
        "scope": "FACE-only; strict WESYS/MODEL v19; read-only; no parent inference",
        "accepted_complete_models": len(accepted),
        "rejected_or_incomplete_models": len(rejected),
        "cross_sample": {
            "sample_ids": [first["player_id"], second["player_id"]],
            "all_four_index_maps_identical": a == b,
            "all_four_mesh_pointer_chains_resolve": all(
                all(item["pointer_chain_resolved"] for item in model["section4_mesh_palette_crosswalk"])
                for model in (first, second)
            ),
            "all_four_mesh_palettes_identical": [
                x["resolved_names"] for x in palette_a
            ] == [
                x["resolved_names"] for x in palette_b
            ],
            "entry_counts": [len(x) for x in a],
            "mesh0_palette_set_matches_31_face_skf_plus_head_neck": all(
                model["mesh0_palette_set_matches_31_face_skf_plus_head_neck"]
                for model in (first, second)
            )
        },
        "interpretation": (
            "All four section-0 type-1 big-endian uint16 index lists are independently reached "
            "through the four section-4 mesh bone-group pointer chains and resolve to section-5 "
            "bone names. The four list sizes are 33, 9, 9, and 10. Mesh 0 contains the 31 FACE "
            "skf names plus sk_head and sk_neck. This establishes per-mesh bone palette mapping, "
            "not parent-child hierarchy."
        ),
        "hierarchy_gate": (
            "Per-mesh index-to-name palettes are established, but no parent-child relationships "
            "are established. Do not treat palette order or membership as hierarchy."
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
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({k: report[k] for k in
                      ("accepted_complete_models", "rejected_or_incomplete_models",
                       "cross_sample", "interpretation", "hierarchy_gate")}, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
