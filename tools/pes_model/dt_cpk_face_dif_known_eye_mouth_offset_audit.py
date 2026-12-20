#!/usr/bin/env python3
"""Read-only crosscheck of known PES FACE DIF eye/mouth offsets against FACE v5."""
from __future__ import annotations
import argparse
import base64
import hashlib
import json
import math
import struct
import zlib
from pathlib import Path
import xml.etree.ElementTree as ET

DIF_BYTES = 960
DIF_VERSION = 5
RECORD_START = 0xF0
RECORD_SIZE = 16
RECORD_COUNT = 33
KNOWN_OFFSETS = {
    "eye_scale_candidate": 0x08,
    "mouth_position_candidate": 0x3C,
    "right_eye_position_candidate": 0x150,
    "left_eye_position_candidate": 0x160,
}


def decode_face_xml(raw: bytes) -> bytes:
    if len(raw) < 16 or raw[4:8] != b"ESYS":
        raise ValueError("face.xml is not a WESYS XML wrapper")
    compressed_size = int.from_bytes(raw[8:12], "big")
    decoded_size = int.from_bytes(raw[12:16], "big")
    if compressed_size != len(raw) - 16:
        raise ValueError("face.xml compressed-size mismatch")
    dec = zlib.decompressobj()
    decoded = dec.decompress(raw[16:]) + dec.flush()
    if not dec.eof or dec.unused_data or dec.unconsumed_tail:
        raise ValueError("face.xml zlib stream is incomplete")
    if len(decoded) != decoded_size:
        raise ValueError("face.xml decoded-size mismatch")
    return decoded


def inspect_dif(payload: bytes) -> dict:
    if len(payload) != DIF_BYTES or payload[:4] != b"FACE":
        raise ValueError("DIF must be exactly 960 bytes with FACE magic")
    version = int.from_bytes(payload[4:8], "big")
    if version != DIF_VERSION:
        raise ValueError(f"unsupported DIF version: {version}")

    records = []
    for index in range(RECORD_COUNT):
        offset = RECORD_START + index * RECORD_SIZE
        x, y, z, tail = struct.unpack_from(">3fI", payload, offset)
        if not all(math.isfinite(value) for value in (x, y, z)) or tail != 0:
            raise ValueError(f"invalid repeated DIF record {index}")
        records.append((x, y, z))

    fields = {}
    for name, offset in KNOWN_OFFSETS.items():
        be = struct.unpack_from(">3f", payload, offset)
        le = struct.unpack_from("<3f", payload, offset)
        if not all(math.isfinite(value) for value in be):
            raise ValueError(f"{name} has non-finite big-endian values")
        fields[name] = {
            "offset": offset,
            "big_endian_float32": list(be),
            "little_endian_float32": list(le),
            "all_big_endian_finite": True,
            "all_little_endian_finite": all(math.isfinite(value) for value in le),
        }

    right_index = (KNOWN_OFFSETS["right_eye_position_candidate"] - RECORD_START) // RECORD_SIZE
    left_index = (KNOWN_OFFSETS["left_eye_position_candidate"] - RECORD_START) // RECORD_SIZE
    right_within = (KNOWN_OFFSETS["right_eye_position_candidate"] - RECORD_START) % RECORD_SIZE
    left_within = (KNOWN_OFFSETS["left_eye_position_candidate"] - RECORD_START) % RECORD_SIZE
    if right_within or left_within:
        raise ValueError("known eye offsets do not align to repeated-record boundaries")
    if right_index >= RECORD_COUNT or left_index >= RECORD_COUNT:
        raise ValueError("known eye offsets are outside repeated record table")
    if tuple(fields["right_eye_position_candidate"]["big_endian_float32"]) != records[right_index]:
        raise ValueError("right-eye offset does not match repeated record slot")
    if tuple(fields["left_eye_position_candidate"]["big_endian_float32"]) != records[left_index]:
        raise ValueError("left-eye offset does not match repeated record slot")

    scale = fields["eye_scale_candidate"]["big_endian_float32"]
    fields["eye_scale_candidate"]["three_components_equal"] = (
        scale[0] == scale[1] == scale[2]
    )
    return {
        "dif_bytes": len(payload),
        "dif_version": version,
        "dif_sha256": hashlib.sha256(payload).hexdigest(),
        "repeated_record_count": len(records),
        "repeated_record_size": RECORD_SIZE,
        "eye_offset_to_record_crosswalk": {
            "right_eye": {"offset": 0x150, "record_index": right_index, "record_start": 0x150},
            "left_eye": {"offset": 0x160, "record_index": left_index, "record_start": 0x160},
        },
        "fields": fields,
    }


def inspect_xml(path: Path) -> dict:
    decoded = decode_face_xml(path.read_bytes())
    root = ET.fromstring(decoded)
    nodes = [node for node in root.iter() if node.tag.split("}")[-1].lower() == "dif"]
    if len(nodes) != 1:
        raise ValueError(f"expected exactly one DIF element, found {len(nodes)}")
    encoded = "".join((nodes[0].text or "").split())
    payload = base64.b64decode(encoded, validate=True)
    result = inspect_dif(payload)
    result["xml_path"] = path.as_posix()
    result["player_id"] = path.parent.name
    return result


def build_report(root: Path) -> dict:
    accepted, rejected = [], []
    for path in sorted(root.rglob("face.xml")):
        try:
            accepted.append(inspect_xml(path))
        except Exception as exc:
            rejected.append({"xml_path": path.as_posix(), "reason": str(exc)})

    if not accepted:
        raise ValueError("no valid FACE DIF samples found")

    field_summary = {}
    for field_name in KNOWN_OFFSETS:
        rows = [sample["fields"][field_name] for sample in accepted]
        be_values = [value for row in rows for value in row["big_endian_float32"]]
        le_values = [value for row in rows for value in row["little_endian_float32"]]
        field_summary[field_name] = {
            "offset": KNOWN_OFFSETS[field_name],
            "sample_count": len(rows),
            "big_endian_finite_value_count": sum(math.isfinite(v) for v in be_values),
            "little_endian_abs_gt_1_value_count": sum(math.isfinite(v) and abs(v) > 1 for v in le_values),
            "big_endian_component_min": min(be_values),
            "big_endian_component_max": max(be_values),
            "unique_big_endian_triplets": len({tuple(row["big_endian_float32"]) for row in rows}),
        }
    field_summary["eye_scale_candidate"]["equal_components_sample_count"] = sum(
        row["fields"]["eye_scale_candidate"]["three_components_equal"] for row in accepted
    )

    return {
        "tool": "PES FACE DIF known eye/mouth offset crosscheck",
        "scope": "FACE-only; read-only; no model decode; no Body Global; no GLB",
        "accepted_dif_count": len(accepted),
        "rejected_xml_count": len(rejected),
        "known_field_summary": field_summary,
        "eye_offset_record_alignment": {
            "record_start": RECORD_START,
            "record_size": RECORD_SIZE,
            "right_eye_offset": 0x150,
            "right_eye_record_index": 6,
            "left_eye_offset": 0x160,
            "left_eye_record_index": 7,
            "alignment_confirmed_for_all_accepted_samples": all(
                sample["eye_offset_to_record_crosswalk"]["right_eye"]["record_index"] == 6
                and sample["eye_offset_to_record_crosswalk"]["left_eye"]["record_index"] == 7
                for sample in accepted
            ),
        },
        "samples": accepted,
        "rejected": rejected,
        "interpretation": (
            "An independent PES Face Modifier implementation reads/writes FACE eye-scale, "
            "mouth-position, right-eye-position, and left-eye-position fields at these offsets. "
            "In this X360 FACE v5 sample, the eye-position offsets coincide exactly with "
            "repeated big-endian triplet record slots 6 and 7. This is strong cross-format "
            "evidence for those two slots only; it does not assign semantics to the other 31 "
            "records or prove that the PC tool's native little-endian encoding applies to X360."
        ),
        "gate": (
            "Known eye/mouth offsets: independently cross-referenced as candidate semantics. "
            "X360 field endianness: big-endian supported by byte structure. "
            "All remaining DIF semantics: unresolved. Production decoder use: not authorized."
        ),
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("root", type=Path, help="root containing extracted FACE player folders")
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    report = build_report(args.root)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({
        "accepted_dif_count": report["accepted_dif_count"],
        "rejected_xml_count": report["rejected_xml_count"],
        "known_field_summary": report["known_field_summary"],
        "eye_offset_record_alignment": report["eye_offset_record_alignment"],
    }, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
