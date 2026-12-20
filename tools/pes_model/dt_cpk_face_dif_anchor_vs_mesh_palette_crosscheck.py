#!/usr/bin/env python3
"""Compare FACE DIF facial-anchor candidate names with face mesh bone palette."""
from __future__ import annotations
import argparse
import base64
import json
import struct
import zlib
from pathlib import Path
import xml.etree.ElementTree as ET

from dt_cpk_face_dif_known_eye_mouth_offset_audit import inspect_dif
from dt_cpk_face_dif_facial_anchor_name_crosscheck import (
    REFERENCE_ORDER,
    decode_wesys_model,
    read_bone_names,
    reconcile_reference_names,
)


def read_face_mesh_palette(payload: bytes, bone_names: list[str]) -> list[str]:
    root_base = int.from_bytes(payload[8:12], "big") + 8
    root_offset, root_count, root_width = struct.unpack_from(">3I", payload, root_base)
    if (root_offset, root_count, root_width) != (12, 11, 4):
        raise ValueError("unexpected root directory")
    root_records = root_base + root_offset
    mesh_base = root_base + struct.unpack_from(">I", payload, root_records + 4 * 4)[0]
    mesh_offset, mesh_count, mesh_width = struct.unpack_from(">3I", payload, mesh_base)
    if (mesh_offset, mesh_count, mesh_width) != (12, 4, 24):
        raise ValueError("unexpected section-4 mesh array")
    mesh_records = mesh_base + mesh_offset
    mesh0 = mesh_records
    group_pointer_offset = struct.unpack_from(">I", payload, mesh0 + 4)[0]
    pointer_array = mesh_base + group_pointer_offset
    if struct.unpack_from(">3I", payload, pointer_array) != (12, 1, 4):
        raise ValueError("unexpected mesh-0 bone-group pointer array")
    relative_group = struct.unpack_from(">i", payload, pointer_array + 12)[0]
    group_base = mesh_base + relative_group
    if struct.unpack_from(">3I", payload, group_base) != (16, 1, 12):
        raise ValueError("unexpected mesh-0 bone-group data array")
    extension = struct.unpack_from(">I", payload, group_base + 12)[0]
    entry_offset, entry_type, group_size = struct.unpack_from(">3I", payload, group_base + 16)
    if extension != 2 or entry_type != 1 or group_size != 33:
        raise ValueError("mesh-0 palette is not the expected 33-entry uint16 group")
    ids_start = group_base + entry_offset
    if ids_start > len(payload) - group_size * 2:
        raise ValueError("mesh-0 palette IDs outside payload")
    global_ids = struct.unpack_from(">" + "H" * group_size, payload, ids_start)
    if max(global_ids) >= len(bone_names):
        raise ValueError("mesh-0 palette references unknown global bone ID")
    return [bone_names[index] for index in global_ids]


def compare_name_sets(palette_names: list[str], facial_anchor_names: set[str]) -> dict:
    palette = set(palette_names)
    if len(palette_names) != 33 or len(palette) != 33:
        raise ValueError("expected 33 unique mesh-0 palette names")
    return {
        "palette_count": len(palette_names),
        "facial_anchor_candidate_count": len(facial_anchor_names),
        "intersection": sorted(palette & facial_anchor_names),
        "palette_only": sorted(palette - facial_anchor_names),
        "facial_anchor_only": sorted(facial_anchor_names - palette),
        "same_set": palette == facial_anchor_names,
    }


def inspect_pair(xml_path: Path) -> dict:
    raw_xml = xml_path.read_bytes()
    if len(raw_xml) < 16 or raw_xml[4:8] != b"ESYS":
        raise ValueError("invalid face.xml WESYS wrapper")
    compressed_size = int.from_bytes(raw_xml[8:12], "big")
    decoded_size = int.from_bytes(raw_xml[12:16], "big")
    if compressed_size != len(raw_xml) - 16:
        raise ValueError("face.xml compressed-size mismatch")
    dec = zlib.decompressobj()
    xml_bytes = dec.decompress(raw_xml[16:]) + dec.flush()
    if not dec.eof or dec.unused_data or dec.unconsumed_tail or len(xml_bytes) != decoded_size:
        raise ValueError("face.xml stream incomplete")
    root = ET.fromstring(xml_bytes)
    dif_nodes = [node for node in root.iter() if node.tag.split("}")[-1].lower() == "dif"]
    if len(dif_nodes) != 1:
        raise ValueError("expected one DIF element")
    dif = base64.b64decode("".join((dif_nodes[0].text or "").split()), validate=True)
    dif_report = inspect_dif(dif)

    model = decode_wesys_model(xml_path.with_name("face_high_x360.model").read_bytes())
    names = read_bone_names(model)
    facial_names = [name for name in names if name.startswith("skf_")]
    reconciliation = reconcile_reference_names(facial_names)
    candidate_names = set(facial_names) | {"skf_eye_r", "skf_eye_l"}
    palette_names = read_face_mesh_palette(model, names)
    comparison = compare_name_sets(palette_names, candidate_names)
    if set(comparison["intersection"]) != set(facial_names):
        raise ValueError("mesh-0 palette and facial anchor candidate do not share exactly the 31 skf names")
    if set(comparison["palette_only"]) != {"sk_head", "sk_neck"}:
        raise ValueError("unexpected palette-only entries")
    if set(comparison["facial_anchor_only"]) != {"skf_eye_r", "skf_eye_l"}:
        raise ValueError("unexpected facial-anchor-only entries")

    return {
        "player_id": xml_path.parent.name,
        "dif_sha256": dif_report["dif_sha256"],
        "dif_record_count": dif_report["repeated_record_count"],
        "section5_facial_bone_count": len(facial_names),
        "mesh0_palette_count": len(palette_names),
        "mesh0_palette_names_in_order": palette_names,
        "reference_missing_name_from_set_closure": reconciliation["missing_name_from_set_closure"],
        "eye_records": {
            "right_eye_record_index": dif_report["eye_offset_to_record_crosswalk"]["right_eye"]["record_index"],
            "left_eye_record_index": dif_report["eye_offset_to_record_crosswalk"]["left_eye"]["record_index"],
        },
        "set_comparison": comparison,
    }


def build_report(root: Path) -> dict:
    accepted, rejected = [], []
    for xml_path in sorted(root.rglob("face.xml")):
        try:
            accepted.append(inspect_pair(xml_path))
        except Exception as exc:
            rejected.append({"xml_path": xml_path.as_posix(), "reason": str(exc)})
    if not accepted:
        raise ValueError("no complete FACE DIF/model pairs accepted")
    baseline = accepted[0]["set_comparison"]
    for sample in accepted[1:]:
        if sample["set_comparison"] != baseline:
            raise ValueError("DIF candidate / mesh palette set comparison differs across samples")
    return {
        "tool": "FACE DIF facial-anchor candidate vs mesh-0 palette comparison",
        "scope": "FACE-only; strict complete WESYS/MODEL v19 pairs; read-only",
        "accepted_complete_pairs": len(accepted),
        "rejected_or_incomplete_pairs": len(rejected),
        "stable_set_comparison": baseline,
        "result": (
            "Both structures contain 33 entries but are not the same set. The 31 section-5 "
            "skf facial bones are shared; mesh-0 palette additionally contains sk_head and "
            "sk_neck, while the DIF facial-anchor candidate additionally contains skf_eye_r "
            "and skf_eye_l. This disproves a one-to-one set identity based on count alone."
        ),
        "gate": "33-count coincidence resolved; DIF remains a separate facial-anchor dataset; full record order and coordinate semantics remain provisional",
        "samples": accepted,
        "rejected": rejected,
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("root", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    report = build_report(args.root)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({key: value for key, value in report.items()
                      if key not in ("samples", "rejected")}, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
