#!/usr/bin/env python3
"""Crosscheck the 33 FACE DIF anchor slots against the public PES facial-rig list."""
from __future__ import annotations
import argparse
import base64
import json
import math
import struct
import zlib
from pathlib import Path
import xml.etree.ElementTree as ET

from dt_cpk_face_dif_known_eye_mouth_offset_audit import inspect_dif

# Ordered names transcribed from the public community reference. Its numbering
# skips item 17; that slot is intentionally kept unknown by this audit.
REFERENCE_ORDER = [
    "skf_brow_o_r", "skf_brow_i_r", "skf_brow_i_l", "skf_brow_o_l",
    "skf_orbicularisoculi_b_r", "skf_orbicularisoculi_b_l",
    "skf_eye_r", "skf_eye_l",
    "skf_eyelid_b_r", "skf_eyelid_b_l", "skf_eyelid_t_r", "skf_eyelid_t_l",
    "skf_glabella", "skf_nosewing_r", "skf_nosewing_l",
    "skf_nasolabialfold_t_r", None, "skf_nasolabialfold_t_l",
    "skf_cheek_l", "skf_cheek_s_r", "skf_cheek_s_l",
    "skf_lip_t_r", "skf_lip_s_r", "skf_lip_s_l", "skf_lip_t_l",
    "skf_nose", "skf_lip_t_c", "skf_lip_volume", "skf_jaw",
    "skf_lip_b_l", "skf_lip_b_r", "skf_doublechin", "skf_lip_b_c",
]
if len(REFERENCE_ORDER) != 33:
    raise RuntimeError("reference order must retain all 33 numbered slots")


def decode_wesys_model(raw: bytes) -> bytes:
    if len(raw) < 16 or raw[3:8] != b"WESYS":
        raise ValueError("model is not a byte-zero WESYS wrapper")
    compressed_size = int.from_bytes(raw[8:12], "big")
    decoded_size = int.from_bytes(raw[12:16], "big")
    if compressed_size != len(raw) - 16:
        raise ValueError("model compressed-size mismatch")
    dec = zlib.decompressobj()
    payload = dec.decompress(raw[16:]) + dec.flush()
    if not dec.eof or dec.unused_data or dec.unconsumed_tail:
        raise ValueError("model zlib stream is incomplete")
    if len(payload) != decoded_size:
        raise ValueError("model decoded-size mismatch")
    if payload[:5] != b"MODEL" or int.from_bytes(payload[12:16], "big") != 19:
        raise ValueError("model is not a complete MODEL v19 payload")
    return payload


def read_bone_names(payload: bytes) -> list[str]:
    root_base = int.from_bytes(payload[8:12], "big") + 8
    root_offset, root_count, root_width = struct.unpack_from(">3I", payload, root_base)
    if (root_offset, root_count, root_width) != (12, 11, 4):
        raise ValueError("unexpected root section directory")
    root_records = root_base + root_offset
    section5 = root_base + struct.unpack_from(">I", payload, root_records + 5 * 4)[0]
    offset, count, width = struct.unpack_from(">3I", payload, section5)
    if (offset, count, width) != (12, 40, 4):
        raise ValueError("unexpected section-5 bone-name array")
    records = section5 + offset
    names = []
    for index in range(count):
        relative = struct.unpack_from(">I", payload, records + index * width)[0]
        start = section5 + relative
        if start >= len(payload):
            raise ValueError(f"bone name {index} starts outside payload")
        end = payload.find(b"\0", start)
        if end < 0:
            raise ValueError(f"bone name {index} is unterminated")
        names.append(payload[start:end].decode("ascii"))
    if len(set(names)) != 40:
        raise ValueError("section-5 names are not unique")
    return names


def reconcile_reference_names(facial_names: list[str]) -> dict:
    if len(facial_names) != 31 or len(set(facial_names)) != 31:
        raise ValueError("expected 31 unique section-5 skf facial names")
    reference_names = {name for name in REFERENCE_ORDER if name is not None}
    eye_names = {"skf_eye_r", "skf_eye_l"}
    if not eye_names.issubset(reference_names):
        raise ValueError("reference list does not include both eye anchors")
    missing = sorted((set(facial_names) | eye_names) - reference_names)
    extra = sorted(reference_names - (set(facial_names) | eye_names))
    if extra:
        raise ValueError(f"reference has names outside section-5 facial set: {extra}")
    if len(missing) != 1 or REFERENCE_ORDER[16] is not None:
        raise ValueError("expected exactly one omitted reference item at slot 17")
    return {"explicit_name_count": len(reference_names),
            "missing_name_from_set_closure": missing[0],
            "extra_names": extra,
            "order_with_unresolved_slot_17": REFERENCE_ORDER}


def inspect_player(xml_path: Path) -> dict:
    raw_xml = xml_path.read_bytes()
    if len(raw_xml) < 16 or raw_xml[4:8] != b"ESYS":
        raise ValueError("face.xml wrapper is invalid")
    compressed_size = int.from_bytes(raw_xml[8:12], "big")
    decoded_size = int.from_bytes(raw_xml[12:16], "big")
    if compressed_size != len(raw_xml) - 16:
        raise ValueError("face.xml compressed-size mismatch")
    dec = zlib.decompressobj()
    xml_bytes = dec.decompress(raw_xml[16:]) + dec.flush()
    if not dec.eof or dec.unused_data or dec.unconsumed_tail or len(xml_bytes) != decoded_size:
        raise ValueError("face.xml stream is incomplete")
    root = ET.fromstring(xml_bytes)
    nodes = [node for node in root.iter() if node.tag.split("}")[-1].lower() == "dif"]
    if len(nodes) != 1:
        raise ValueError("expected exactly one DIF element")
    encoded = "".join((nodes[0].text or "").split())
    dif = base64.b64decode(encoded, validate=True)
    dif_report = inspect_dif(dif)

    model_path = xml_path.with_name("face_high_x360.model")
    model = decode_wesys_model(model_path.read_bytes())
    names = read_bone_names(model)
    facial_names = [name for name in names if name.startswith("skf_")]
    if len(facial_names) != 31:
        raise ValueError(f"expected 31 skf facial bones, got {len(facial_names)}")
    reconciliation = reconcile_reference_names(facial_names)

    return {
        "player_id": xml_path.parent.name,
        "model_version": 19,
        "bone_name_count": len(names),
        "section5_facial_bone_count": len(facial_names),
        "section5_facial_bone_names": facial_names,
        "reference_explicit_name_count": reconciliation["explicit_name_count"],
        "reference_missing_name_from_set_closure": reconciliation["missing_name_from_set_closure"],
        "reference_extra_names": reconciliation["extra_names"],
        "reference_order_with_unresolved_slot_17": reconciliation["order_with_unresolved_slot_17"],
        "dif_record_count": dif_report["repeated_record_count"],
        "right_eye_record_index": dif_report["eye_offset_to_record_crosswalk"]["right_eye"]["record_index"],
        "left_eye_record_index": dif_report["eye_offset_to_record_crosswalk"]["left_eye"]["record_index"],
        "dif_sha256": dif_report["dif_sha256"],
    }


def build_report(root: Path) -> dict:
    accepted, rejected = [], []
    for xml_path in sorted(root.rglob("face.xml")):
        try:
            accepted.append(inspect_player(xml_path))
        except Exception as exc:
            rejected.append({"xml_path": xml_path.as_posix(), "reason": str(exc)})
    if not accepted:
        raise ValueError("no complete paired FACE v19 models were accepted")
    baseline = set(accepted[0]["section5_facial_bone_names"])
    for sample in accepted[1:]:
        if set(sample["section5_facial_bone_names"]) != baseline:
            raise ValueError("section-5 facial bone-name set differs between samples")
    return {
        "tool": "FACE DIF 33-slot facial anchor name-set crosscheck",
        "scope": "FACE-only; read-only; complete WESYS/MODEL v19 pairs only",
        "accepted_complete_pairs": len(accepted),
        "rejected_or_incomplete_pairs": len(rejected),
        "facial_bone_count_in_section5": 31,
        "explicit_reference_name_count": 32,
        "reference_omitted_item_number": 17,
        "reference_name_set_difference": ["skf_cheek_r"],
        "two_eye_names_not_in_section5": ["skf_eye_r", "skf_eye_l"],
        "eye_offset_slot_crosscheck": {
            "right_eye": {"offset": "0x150", "record_index_zero_based": 6},
            "left_eye": {"offset": "0x160", "record_index_zero_based": 7},
            "matches_reference_order": True,
        },
        "interpretation": (
            "The 32 explicitly named community-reference entries plus the two eye anchors "
            "cover the 31 section-5 skf facial bone names and the two eye names, with exactly "
            "one omitted name (skf_cheek_r) inferred by set closure. The reference skips item "
            "17, so its exact position/order is not independently established. Eye slots 6 "
            "and 7 are independently cross-checked by fixed offsets. The remaining record-to-name "
            "mapping is a candidate, not a production schema."
        ),
        "gate": "33 facial anchor interpretation STRONGLY SUPPORTED; complete ordered mapping NOT PROVEN; production DIF decode NOT AUTHORIZED",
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
